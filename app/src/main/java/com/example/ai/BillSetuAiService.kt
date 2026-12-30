package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.data.model.AiTransactionDraft
import com.example.data.model.DashboardSummary
import com.example.data.model.InventoryItem
import com.example.data.model.LedgerTransaction
import com.example.data.model.OcrBillDraft
import com.example.data.model.Party
import com.example.data.model.PaymentMode
import com.example.data.model.TxSource
import com.example.data.model.TxType
import com.example.data.model.formatInr
import com.example.data.model.formatQty
import com.example.data.model.todayIsoDate
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.util.Locale

private const val TAG = "BillSetuAiService"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
)

sealed interface BillSetuAiResponse {
    data class TransactionProposal(
        val assistantReply: String,
        val draft: AiTransactionDraft
    ) : BillSetuAiResponse

    data class AnswerReply(
        val assistantReply: String
    ) : BillSetuAiResponse
}

class BillSetuAiService {

    private val systemPrompt = content {
        text(
            """
            You are BillSetu AI, an expert Indian small-business accounting & GST voice assistant inside an Android ERP app.
            You understand Hindi (Devanagari & Romanized), Hinglish, and English fluently.

            Classify each user message into one of three intents:
            1. "RECORD_TRANSACTION": User wants to log a Sale, Purchase, Payment In, Payment Out, or Expense.
            2. "QUICK_QUERY": User asks about today's sales, purchases, expenses, payments, party balance, stock levels, GST, MSME 43B(h), or business summary.
               Answer directly using ONLY the live business data provided in the context. Format rupees clearly with ₹ symbol. Match the user's language.
            3. "CHAT_HELP": General greeting or unclear input. Ask a helpful short follow-up question.

            Entity extraction rules:
            - Match spoken partyName and itemName against Existing Parties and Existing Items lists (case-insensitive, tolerant of Hindi/Hinglish variations).
            - If qty > 0 and rate > 0 and totalAmount is not stated, compute totalAmount = qty * rate.
            - Suggest appropriate Indian HSN code and GST rate (0, 5, 12, 18, 28) when obvious for the item.
            - "udhaar"/"baaki"/"credit" -> CREDIT; "UPI"/"PhonePe"/"GPay"/"Paytm" -> UPI; "bank"/"NEFT"/"IMPS"/"cheque" -> BANK; default CASH.
            - Format txDate as YYYY-MM-DD (default Today's Date from context).
            """.trimIndent()
        )
    }

    private val responseSchema = Schema.obj(
        properties = mapOf(
            "intent" to Schema.enumeration(listOf("RECORD_TRANSACTION", "QUICK_QUERY", "CHAT_HELP")),
            "assistantReply" to Schema.string(),
            "txType" to Schema.enumeration(listOf("SALE", "PURCHASE", "PAYMENT_IN", "PAYMENT_OUT", "EXPENSE")),
            "partyName" to Schema.string(),
            "matchedPartyId" to Schema.string(),
            "itemName" to Schema.string(),
            "matchedItemId" to Schema.string(),
            "hsnCode" to Schema.string(),
            "gstRate" to Schema.double(),
            "quantity" to Schema.double(),
            "rate" to Schema.double(),
            "unit" to Schema.string(),
            "totalAmount" to Schema.double(),
            "paymentMode" to Schema.enumeration(listOf("CASH", "UPI", "BANK", "CREDIT")),
            "txDate" to Schema.string(),
            "notes" to Schema.string()
        ),
        optionalProperties = listOf(
            "txType", "partyName", "matchedPartyId", "itemName", "matchedItemId",
            "hsnCode", "gstRate", "quantity", "rate", "unit", "totalAmount",
            "paymentMode", "txDate", "notes"
        )
    )

    private val ocrSchema = Schema.obj(
        properties = mapOf(
            "supplierName" to Schema.string(description = "Vendor or seller business name"),
            "supplierGstin" to Schema.string(description = "15-char GSTIN if visible, else empty"),
            "invoiceNo" to Schema.string(description = "Invoice or bill number"),
            "invoiceDate" to Schema.string(description = "ISO YYYY-MM-DD date"),
            "itemSummary" to Schema.string(description = "Primary item name or comma-separated summary"),
            "hsnCode" to Schema.string(description = "HSN/SAC code if visible"),
            "quantity" to Schema.double(description = "Total or primary line quantity"),
            "rate" to Schema.double(description = "Unit rate if single line item"),
            "gstRate" to Schema.double(description = "Detected GST rate percent (0, 5, 12, 18, 28)"),
            "taxableAmount" to Schema.double(description = "Subtotal before GST"),
            "totalAmount" to Schema.double(description = "Grand total payable amount in INR"),
            "notes" to Schema.string(description = "Any brief extra note or item breakdown")
        ),
        optionalProperties = listOf("supplierGstin", "hsnCode", "rate", "notes")
    )

    private fun buildConfig(schema: Schema, level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = schema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig { thinkingLevel = level }
    }

    private val primaryModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildConfig(responseSchema, ThinkingLevel.LOW),
            systemInstruction = systemPrompt
        )
    }

    private val fallbackModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildConfig(responseSchema, ThinkingLevel.MINIMAL),
            systemInstruction = systemPrompt
        )
    }

    private val primaryOcrModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildConfig(ocrSchema, ThinkingLevel.LOW)
        )
    }

    private val fallbackOcrModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildConfig(ocrSchema, ThinkingLevel.MINIMAL)
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase(Locale.ROOT)
            if ("app check" in msg || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg)) return false
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun analyzeMessage(
        userMessage: String,
        source: TxSource,
        parties: List<Party>,
        items: List<InventoryItem>,
        recentTransactions: List<LedgerTransaction>,
        summary: DashboardSummary
    ): BillSetuAiResponse {
        val today = todayIsoDate()
        val partiesContext = if (parties.isEmpty()) "(none yet)" else parties.take(60).joinToString("\n") { p ->
            val side = when {
                p.balance > 0 -> "receivable ${formatInr(p.balance)}"
                p.balance < 0 -> "payable ${formatInr(-p.balance)}"
                else -> "settled"
            }
            "- id=${p.id} | name=\"${p.name}\" | gstin=${p.gstin.ifEmpty { "-" }} | msme=${p.msmeRegistered} | $side"
        }
        val itemsContext = if (items.isEmpty()) "(none yet)" else items.take(60).joinToString("\n") { i ->
            "- id=${i.id} | name=\"${i.name}\" | hsn=${i.hsnCode.ifEmpty { "-" }} | gst=${i.gstRate}% | stock=${formatQty(i.stockQty)} ${i.unit} | sale=${formatInr(i.salePrice)}"
        }
        val txContext = if (recentTransactions.isEmpty()) "(none)" else recentTransactions.take(25).joinToString("\n") { t ->
            "- ${t.txDate} | ${t.docType} ${t.invoiceNo} | ${t.txType} | party=${t.partyName.ifEmpty { "-" }} | item=${t.itemName.ifEmpty { "-" }} | qty=${formatQty(t.quantity)} | total=${formatInr(t.totalAmount)} | mode=${t.paymentMode}"
        }

        val fullPrompt = """
            Today's Date: $today
            Live Summary:
            - Today's Sales: ${formatInr(summary.todaySales)} (${summary.todayTxCount} entries)
            - Today's Purchases: ${formatInr(summary.todayPurchases)} | Expenses: ${formatInr(summary.todayExpenses)}
            - Today's Payment In: ${formatInr(summary.todayPaymentIn)} | Payment Out: ${formatInr(summary.todayPaymentOut)}
            - Receivable (Lena): ${formatInr(summary.totalReceivable)} | Payable (Dena): ${formatInr(summary.totalPayable)}
            - Cash: ${formatInr(summary.cashInHand)} | UPI: ${formatInr(summary.upiCollected)} | Bank: ${formatInr(summary.bankCollected)} | Credit: ${formatInr(summary.creditSales)}
            - MSME 43B(h) Overdue Vendors: ${summary.msmeOverdueCount} (${formatInr(summary.msmeOverdueAmount)})
            - Low Stock: ${summary.lowStockCount} | Near Expiry: ${summary.nearExpiryCount}

            Existing Parties:
            $partiesContext

            Existing Items:
            $itemsContext

            Recent Transactions:
            $txContext

            User Message: "$userMessage"
        """.trimIndent()

        val jsonString = runWithFallback(primaryModel, fallbackModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(fullPrompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        if (jsonString.isBlank()) throw IllegalStateException("BillSetu AI returned an empty response.")

        val json = JSONObject(jsonString)
        val intent = json.optString("intent", "CHAT_HELP")
        val reply = json.optString("assistantReply").ifBlank { "Please review the extracted details below." }

        if (intent != "RECORD_TRANSACTION") return BillSetuAiResponse.AnswerReply(reply)

        val txType = TxType.fromRaw(json.optString("txType"))
        val rawPartyName = json.optString("partyName").trim()
        val rawMatchedPartyId = json.optString("matchedPartyId").trim()
        val rawItemName = json.optString("itemName").trim()
        val rawMatchedItemId = json.optString("matchedItemId").trim()
        val hsnCode = json.optString("hsnCode").trim()
        val gstRate = json.optDouble("gstRate", 0.0).takeIf { !it.isNaN() && it >= 0.0 } ?: 0.0
        val qty = json.optDouble("quantity", 0.0).takeIf { !it.isNaN() && it >= 0.0 } ?: 0.0
        val rate = json.optDouble("rate", 0.0).takeIf { !it.isNaN() && it >= 0.0 } ?: 0.0
        val rawTotal = json.optDouble("totalAmount", 0.0).takeIf { !it.isNaN() && it >= 0.0 } ?: 0.0
        val computedTotal = if (rawTotal > 0.0) rawTotal else qty * rate

        if (computedTotal <= 0.0) {
            return BillSetuAiResponse.AnswerReply(
                "I couldn't find the amount in \"$userMessage\". Please mention an amount, e.g., \"Ramesh ko 10 keyboard 500 ke rate se cash becha\"."
            )
        }

        val paymentMode = PaymentMode.fromRaw(json.optString("paymentMode"))
        val rawDate = json.optString("txDate").trim()
        val txDate = if (Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(rawDate)) rawDate else today
        val unit = json.optString("unit").trim().ifEmpty { "pcs" }
        val notes = json.optString("notes").trim().ifEmpty { userMessage.take(200) }

        val matchedParty = parties.firstOrNull { it.id == rawMatchedPartyId }
            ?: if (rawPartyName.isNotEmpty()) {
                parties.firstOrNull {
                    it.nameLower == rawPartyName.lowercase(Locale.ROOT) ||
                        it.nameLower.contains(rawPartyName.lowercase(Locale.ROOT))
                }
            } else null

        val matchedItem = items.firstOrNull { it.id == rawMatchedItemId }
            ?: if (rawItemName.isNotEmpty()) {
                items.firstOrNull {
                    it.nameLower == rawItemName.lowercase(Locale.ROOT) ||
                        it.nameLower.contains(rawItemName.lowercase(Locale.ROOT))
                }
            } else null

        val finalPartyName = matchedParty?.name ?: rawPartyName
        val finalItemName = matchedItem?.name ?: rawItemName

        return BillSetuAiResponse.TransactionProposal(
            assistantReply = reply,
            draft = AiTransactionDraft(
                txType = txType,
                partyName = finalPartyName,
                partyGstin = matchedParty?.gstin.orEmpty(),
                matchedPartyId = matchedParty?.id,
                partyWillAutoCreate = finalPartyName.isNotEmpty() && matchedParty == null,
                itemName = finalItemName,
                hsnCode = hsnCode.ifEmpty { matchedItem?.hsnCode.orEmpty() },
                matchedItemId = matchedItem?.id,
                itemWillAutoCreate = finalItemName.isNotEmpty() && matchedItem == null &&
                    (txType == TxType.SALE || txType == TxType.PURCHASE),
                quantity = qty,
                rate = if (rate > 0.0) rate else if (qty > 0.0) computedTotal / qty else 0.0,
                unit = matchedItem?.unit ?: unit,
                gstRate = if (gstRate > 0.0) gstRate else matchedItem?.gstRate ?: 0.0,
                totalAmount = computedTotal,
                paymentMode = paymentMode,
                txDate = txDate,
                notes = notes,
                source = source
            )
        )
    }

    suspend fun scanBillImage(bitmap: Bitmap): OcrBillDraft {
        val scaled = scaleBitmapIfNeeded(bitmap, maxDim = 1280)
        val prompt = content {
            image(scaled)
            text(
                "Extract Indian GST purchase bill details from this photo. Return supplier name, GSTIN (if visible), " +
                    "invoice number, invoice date in YYYY-MM-DD (default ${todayIsoDate()}), main item summary, HSN code, " +
                    "quantity, rate, GST rate percent, taxable amount, and grand total amount in INR."
            )
        }

        val jsonString = runWithFallback(primaryOcrModel, fallbackOcrModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        if (jsonString.isBlank()) throw IllegalStateException("Could not read bill details from image.")
        val json = JSONObject(jsonString)
        val rawDate = json.optString("invoiceDate").trim()
        val cleanDate = if (Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(rawDate)) rawDate else todayIsoDate()
        val qty = json.optDouble("quantity", 1.0).takeIf { !it.isNaN() && it > 0.0 } ?: 1.0
        val total = json.optDouble("totalAmount", 0.0).takeIf { !it.isNaN() && it >= 0.0 } ?: 0.0
        val taxable = json.optDouble("taxableAmount", total).takeIf { !it.isNaN() && it >= 0.0 } ?: total
        val rate = json.optDouble("rate", if (qty > 0) taxable / qty else 0.0).takeIf { !it.isNaN() && it >= 0.0 } ?: 0.0

        return OcrBillDraft(
            supplierName = json.optString("supplierName").trim(),
            supplierGstin = json.optString("supplierGstin").trim().uppercase(Locale.ROOT),
            invoiceNo = json.optString("invoiceNo").trim(),
            invoiceDate = cleanDate,
            itemSummary = json.optString("itemSummary").trim(),
            hsnCode = json.optString("hsnCode").trim(),
            quantity = qty,
            rate = rate,
            gstRate = json.optDouble("gstRate", 18.0).takeIf { !it.isNaN() && it >= 0.0 } ?: 18.0,
            taxableAmount = taxable,
            totalAmount = total,
            notes = json.optString("notes").trim()
        )
    }

    private fun scaleBitmapIfNeeded(bitmap: Bitmap, maxDim: Int): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        val largest = maxOf(w, h)
        if (largest <= maxDim) return bitmap
        val ratio = maxDim.toFloat() / largest.toFloat()
        return Bitmap.createScaledBitmap(bitmap, (w * ratio).toInt().coerceAtLeast(1), (h * ratio).toInt().coerceAtLeast(1), true)
    }
}
