package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class PartyType(val label: String) {
    CUSTOMER("Customer"),
    SUPPLIER("Supplier"),
    BOTH("Both");

    companion object {
        fun fromRaw(raw: String?): PartyType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: CUSTOMER
    }
}

enum class TxType(val label: String, val shortLabel: String) {
    SALE("Sale", "Sale"),
    PURCHASE("Purchase", "Purchase"),
    PAYMENT_IN("Payment In", "Pay In"),
    PAYMENT_OUT("Payment Out", "Pay Out"),
    EXPENSE("Expense", "Expense");

    companion object {
        fun fromRaw(raw: String?): TxType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: SALE
    }
}

enum class PaymentMode(val label: String) {
    CASH("Cash"),
    UPI("UPI"),
    BANK("Bank"),
    CREDIT("Credit / Udhaar");

    companion object {
        fun fromRaw(raw: String?): PaymentMode =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: CASH
    }
}

enum class TxSource(val label: String) {
    VOICE_AI("Voice AI"),
    TEXT_AI("Chat AI"),
    OCR_AI("OCR AI"),
    MANUAL("Manual");

    companion object {
        fun fromRaw(raw: String?): TxSource =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: MANUAL
    }
}

@Keep
@IgnoreExtraProperties
data class Party(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val nameLower: String = "",
    val partyType: String = PartyType.CUSTOMER.name,
    val phone: String = "",
    val gstin: String = "",
    val msmeRegistered: Boolean = false,
    val balance: Double = 0.0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val partyTypeEnum: PartyType get() = PartyType.fromRaw(partyType)
}

@Keep
@IgnoreExtraProperties
data class InventoryItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val nameLower: String = "",
    val unit: String = "pcs",
    val hsnCode: String = "",
    val gstRate: Double = 0.0,
    val mrp: Double = 0.0,
    val salePrice: Double = 0.0,
    val purchasePrice: Double = 0.0,
    val stockQty: Double = 0.0,
    val lowStockAlert: Double = 5.0,
    val batchNo: String = "",
    val expiryDate: String = "",
    val serialNo: String = "",
    val godownId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val needsRestock: Boolean get() = stockQty <= lowStockAlert
}

@Keep
@IgnoreExtraProperties
data class LedgerTransaction(
    @DocumentId val id: String = "",
    val userId: String = "",
    val txType: String = TxType.SALE.name,
    val docType: String = DocType.INVOICE.name,
    val invoiceNo: String = "",
    val partyId: String = "",
    val partyName: String = "",
    val partyGstin: String = "",
    val itemId: String = "",
    val itemName: String = "",
    val hsnCode: String = "",
    val quantity: Double = 0.0,
    val rate: Double = 0.0,
    val unit: String = "pcs",
    val gstRate: Double = 0.0,
    val cgst: Double = 0.0,
    val sgst: Double = 0.0,
    val igst: Double = 0.0,
    val interState: Boolean = false,
    val totalAmount: Double = 0.0,
    val paymentMode: String = PaymentMode.CASH.name,
    val txDate: String = todayIsoDate(),
    val notes: String = "",
    val source: String = TxSource.MANUAL.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val txTypeEnum: TxType get() = TxType.fromRaw(txType)
    val docTypeEnum: DocType get() = DocType.fromRaw(docType)
    val paymentModeEnum: PaymentMode get() = PaymentMode.fromRaw(paymentMode)
    val sourceEnum: TxSource get() = TxSource.fromRaw(source)
    val taxableAmount: Double get() = (totalAmount - cgst - sgst - igst).coerceAtLeast(0.0)
}

sealed interface DataUiState<out T> {
    data object Loading : DataUiState<Nothing>
    data class Success<T>(val data: T) : DataUiState<T>
    data class Error(val message: String) : DataUiState<Nothing>
}

data class DashboardSummary(
    val todaySales: Double = 0.0,
    val todayPurchases: Double = 0.0,
    val todayExpenses: Double = 0.0,
    val todayPaymentIn: Double = 0.0,
    val todayPaymentOut: Double = 0.0,
    val totalSales: Double = 0.0,
    val totalExpenses: Double = 0.0,
    val totalReceivable: Double = 0.0,
    val totalPayable: Double = 0.0,
    val cashInHand: Double = 0.0,
    val upiCollected: Double = 0.0,
    val bankCollected: Double = 0.0,
    val creditSales: Double = 0.0,
    val lowStockCount: Int = 0,
    val totalStockValue: Double = 0.0,
    val todayTxCount: Int = 0,
    val msmeOverdueCount: Int = 0,
    val msmeOverdueAmount: Double = 0.0,
    val nearExpiryCount: Int = 0
)

enum class DraftStatus {
    PENDING,
    SAVING,
    SAVED,
    CANCELLED
}

data class AiTransactionDraft(
    val id: String = java.util.UUID.randomUUID().toString(),
    val txType: TxType = TxType.SALE,
    val docType: DocType = DocType.INVOICE,
    val invoiceNo: String = "",
    val partyName: String = "",
    val partyGstin: String = "",
    val matchedPartyId: String? = null,
    val partyWillAutoCreate: Boolean = false,
    val itemName: String = "",
    val hsnCode: String = "",
    val matchedItemId: String? = null,
    val itemWillAutoCreate: Boolean = false,
    val quantity: Double = 0.0,
    val rate: Double = 0.0,
    val unit: String = "pcs",
    val gstRate: Double = 0.0,
    val interState: Boolean = false,
    val totalAmount: Double = 0.0,
    val paymentMode: PaymentMode = PaymentMode.CASH,
    val txDate: String = todayIsoDate(),
    val notes: String = "",
    val source: TxSource = TxSource.VOICE_AI,
    val status: DraftStatus = DraftStatus.PENDING,
    val errorMessage: String? = null
)

data class ChatMessage(
    val id: String = java.util.UUID.randomUUID().toString(),
    val fromUser: Boolean,
    val text: String,
    val draft: AiTransactionDraft? = null,
    val isVoiceInput: Boolean = false,
    val isError: Boolean = false,
    val timestampLabel: String = currentTimeLabel()
)

enum class VoiceLocale(val tag: String, val chipLabel: String, val fullName: String) {
    EN_IN("en-IN", "EN-IN", "English (India)"),
    HI_IN("hi-IN", "हिन्दी", "Hindi (India)")
}

fun todayIsoDate(): String {
    val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    return sdf.format(Date())
}

fun currentTimeLabel(): String {
    val sdf = SimpleDateFormat("hh:mm a", Locale.US)
    return sdf.format(Date())
}

fun daysSinceIsoDate(isoDate: String): Int {
    return try {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val parsed = sdf.parse(isoDate) ?: return 0
        val diffMs = (Date().time - parsed.time).coerceAtLeast(0L)
        (diffMs / (1000L * 60L * 60L * 24L)).toInt()
    } catch (_: Exception) {
        0
    }
}

fun computePartyBalanceDelta(
    txType: TxType,
    paymentMode: PaymentMode,
    totalAmount: Double,
    docType: DocType = DocType.INVOICE
): Double {
    // Quotes, Purchase Orders, and Challans do NOT affect financial ledger balance until converted
    if (docType == DocType.QUOTE || docType == DocType.PURCHASE_ORDER || docType == DocType.CHALLAN) {
        return 0.0
    }
    return when (txType) {
        TxType.SALE -> if (paymentMode == PaymentMode.CREDIT) totalAmount else 0.0
        TxType.PURCHASE -> if (paymentMode == PaymentMode.CREDIT) -totalAmount else 0.0
        TxType.PAYMENT_IN -> -totalAmount
        TxType.PAYMENT_OUT -> totalAmount
        TxType.EXPENSE -> 0.0
    }
}

fun computeStockDelta(
    txType: TxType,
    quantity: Double,
    docType: DocType = DocType.INVOICE
): Double {
    if (quantity <= 0.0) return 0.0
    if (docType == DocType.QUOTE || docType == DocType.PURCHASE_ORDER) return 0.0
    return when (txType) {
        TxType.SALE -> -quantity
        TxType.PURCHASE -> quantity
        else -> 0.0
    }
}

fun formatInr(amount: Double, showSign: Boolean = false): String {
    val absVal = kotlin.math.abs(amount)
    val nf = java.text.NumberFormat.getCurrencyInstance(Locale("en", "IN"))
    nf.maximumFractionDigits = if (absVal % 1.0 == 0.0) 0 else 2
    val formatted = nf.format(absVal)
    return when {
        amount < 0 -> "-$formatted"
        showSign && amount > 0 -> "+$formatted"
        else -> formatted
    }
}

fun formatQty(qty: Double): String =
    if (qty % 1.0 == 0.0) qty.toLong().toString() else String.format(Locale.US, "%.2f", qty)
