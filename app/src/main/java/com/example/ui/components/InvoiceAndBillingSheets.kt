package com.example.ui.components

import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.Payment
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.BusinessProfile
import com.example.data.model.ComplianceRules
import com.example.data.model.DocType
import com.example.data.model.LedgerTransaction
import com.example.data.model.OcrBillDraft
import com.example.data.model.PaymentMode
import com.example.data.model.TxType
import com.example.data.model.formatInr
import com.example.data.model.formatQty
import com.example.ui.theme.AmountDisplayStyle
import com.example.ui.theme.AmountMediumStyle
import com.example.ui.theme.ForestTeal
import com.example.ui.theme.LedgerBlue
import com.example.ui.theme.SaffronAmber
import java.net.URLEncoder

@Composable
fun InvoicePreviewDialog(
    tx: LedgerTransaction,
    business: BusinessProfile,
    eWayJson: String,
    onDismiss: () -> Unit,
    onConvertQuote: () -> Unit
) {
    val context = LocalContext.current
    var thermalMode by remember { mutableStateOf(false) }

    val upiUri = remember(business.upiId, tx.totalAmount, tx.invoiceNo) {
        val pa = business.upiId.trim().ifBlank { "business@upi" }
        val pn = URLEncoder.encode(business.businessName.ifBlank { "BillSetu Store" }, "UTF-8")
        val am = String.format("%.2f", tx.totalAmount)
        "upi://pay?pa=$pa&pn=$pn&am=$am&cu=INR&tn=${URLEncoder.encode(tx.invoiceNo, "UTF-8")}"
    }

    val shareText = buildString {
        append("*${business.businessName.ifBlank { "BillSetu AI" }}*\n")
        if (business.gstin.isNotBlank()) append("GSTIN: ${business.gstin}\n")
        append("${tx.docTypeEnum.label}: ${tx.invoiceNo.ifBlank { "-" }}\n")
        append("Date: ${tx.txDate}\n")
        if (tx.partyName.isNotBlank()) append("Party: ${tx.partyName}\n")
        if (tx.itemName.isNotBlank()) append("Item: ${tx.itemName} (${formatQty(tx.quantity)} ${tx.unit})\n")
        if (tx.gstRate > 0) {
            append("Taxable: ${formatInr(tx.taxableAmount)}\n")
            if (tx.interState) append("IGST (${tx.gstRate}%): ${formatInr(tx.igst)}\n")
            else append("CGST: ${formatInr(tx.cgst)} | SGST: ${formatInr(tx.sgst)}\n")
        }
        append("*Total: ${formatInr(tx.totalAmount)}* (${tx.paymentModeEnum.label})\n")
        if (business.upiId.isNotBlank()) append("Pay via UPI: $upiUri")
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(tx.docTypeEnum.label, style = MaterialTheme.typography.titleLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    FilterChip(
                        selected = !thermalMode,
                        onClick = { thermalMode = false },
                        label = { Text("A4 GST") }
                    )
                    FilterChip(
                        selected = thermalMode,
                        onClick = { thermalMode = true },
                        label = { Text("80mm") }
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
                    .padding(if (thermalMode) 10.dp else 14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(business.businessName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                if (business.gstin.isNotBlank()) {
                    Text("GSTIN: ${business.gstin}", style = MaterialTheme.typography.labelSmall)
                }
                HorizontalDivider()
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("No: ${tx.invoiceNo.ifBlank { "-" }}", style = MaterialTheme.typography.labelMedium)
                    Text(tx.txDate, style = MaterialTheme.typography.labelMedium)
                }
                if (tx.partyName.isNotBlank()) {
                    Text("Bill To: ${tx.partyName}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                }
                if (tx.partyGstin.isNotBlank()) {
                    Text("Party GSTIN: ${tx.partyGstin}", style = MaterialTheme.typography.labelSmall)
                }
                if (tx.itemName.isNotBlank()) {
                    Text(
                        "${tx.itemName}${if (tx.hsnCode.isNotBlank()) " (HSN ${tx.hsnCode})" else ""}",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        "${formatQty(tx.quantity)} ${tx.unit} × ${formatInr(tx.rate)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                HorizontalDivider()
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Taxable Value", style = MaterialTheme.typography.bodySmall)
                    Text(formatInr(tx.taxableAmount), style = MaterialTheme.typography.bodySmall)
                }
                if (tx.gstRate > 0) {
                    if (tx.interState) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("IGST (${tx.gstRate}%)", style = MaterialTheme.typography.bodySmall)
                            Text(formatInr(tx.igst), style = MaterialTheme.typography.bodySmall)
                        }
                    } else {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("CGST (${tx.gstRate / 2}%)", style = MaterialTheme.typography.bodySmall)
                            Text(formatInr(tx.cgst), style = MaterialTheme.typography.bodySmall)
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("SGST (${tx.gstRate / 2}%)", style = MaterialTheme.typography.bodySmall)
                            Text(formatInr(tx.sgst), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Grand Total", style = MaterialTheme.typography.titleMedium)
                    Text(formatInr(tx.totalAmount), style = AmountMediumStyle, color = ForestTeal)
                }
                Text("Mode: ${tx.paymentModeEnum.label}", style = MaterialTheme.typography.labelSmall)

                if (tx.totalAmount >= ComplianceRules.E_WAY_BILL_THRESHOLD_INR) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Eligible for e-Way Bill (≥ ₹50,000)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, shareText)
                            }
                            context.startActivity(Intent.createChooser(sendIntent, "Share Invoice"))
                        },
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Icon(Icons.Rounded.Share, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Share")
                    }
                    Button(
                        onClick = {
                            runCatching {
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(upiUri))
                                context.startActivity(intent)
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = LedgerBlue),
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Icon(Icons.Rounded.Payment, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("UPI Pay")
                    }
                }

                if (tx.totalAmount >= ComplianceRules.E_WAY_BILL_THRESHOLD_INR || tx.partyGstin.isNotBlank()) {
                    OutlinedButton(
                        onClick = {
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "application/json"
                                putExtra(Intent.EXTRA_TEXT, eWayJson)
                                putExtra(Intent.EXTRA_SUBJECT, "eWayBill-${tx.invoiceNo}.json")
                            }
                            context.startActivity(Intent.createChooser(sendIntent, "Export e-Way / IRN JSON"))
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Icon(Icons.Rounded.QrCode2, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Export e-Way / e-Invoice JSON")
                    }
                }

                if (tx.docTypeEnum == DocType.QUOTE || tx.docTypeEnum == DocType.PURCHASE_ORDER) {
                    Button(
                        onClick = onConvertQuote,
                        colors = ButtonDefaults.buttonColors(containerColor = ForestTeal),
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Icon(Icons.Rounded.SwapHoriz, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Convert to Tax Invoice")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
fun OcrBillScannerDialog(
    isLoading: Boolean,
    draft: OcrBillDraft?,
    errorMessage: String?,
    onScanBitmap: (android.graphics.Bitmap) -> Unit,
    onSavePurchase: (OcrBillDraft, PaymentMode) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream)
                }
            }.getOrNull()?.let { bmp -> onScanBitmap(bmp) }
        }
    }

    var supplier by remember(draft) { mutableStateOf(draft?.supplierName.orEmpty()) }
    var gstin by remember(draft) { mutableStateOf(draft?.supplierGstin.orEmpty()) }
    var invNo by remember(draft) { mutableStateOf(draft?.invoiceNo.orEmpty()) }
    var item by remember(draft) { mutableStateOf(draft?.itemSummary.orEmpty()) }
    var hsn by remember(draft) { mutableStateOf(draft?.hsnCode.orEmpty()) }
    var gstRate by remember(draft) { mutableStateOf(draft?.gstRate?.toString() ?: "18") }
    var totalStr by remember(draft) { mutableStateOf(draft?.totalAmount?.takeIf { it > 0 }?.let { formatQty(it) }.orEmpty()) }
    var payMode by remember { mutableStateOf(PaymentMode.CREDIT) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.DocumentScanner, null, tint = SaffronAmber)
                Text("AI Bill Scanner (OCR)")
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = {
                        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ForestTeal),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("pick_bill_photo_button")
                ) {
                    Icon(Icons.Rounded.AutoAwesome, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Pick Bill Photo (Zero Permission)")
                }

                if (isLoading) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(10.dp))
                        Text("Gemini Vision reading bill…")
                    }
                }

                if (errorMessage != null) {
                    Text(errorMessage, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }

                if (draft != null) {
                    HorizontalDivider()
                    Text("Review Extracted Purchase Details", style = MaterialTheme.typography.labelLarge, color = ForestTeal)
                    OutlinedTextField(value = supplier, onValueChange = { supplier = it }, label = { Text("Supplier Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = gstin, onValueChange = { gstin = it }, label = { Text("Supplier GSTIN") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = invNo, onValueChange = { invNo = it }, label = { Text("Invoice No") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = hsn, onValueChange = { hsn = it }, label = { Text("HSN") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    OutlinedTextField(value = item, onValueChange = { item = it }, label = { Text("Items Summary") }, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = gstRate, onValueChange = { gstRate = it },
                            label = { Text("GST %") }, singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = totalStr, onValueChange = { totalStr = it },
                            label = { Text("Total ₹") }, singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1.3f)
                        )
                    }
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        PaymentMode.entries.forEach { m ->
                            FilterChip(selected = payMode == m, onClick = { payMode = m }, label = { Text(m.label) })
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (draft != null) {
                Button(
                    onClick = {
                        val total = totalStr.toDoubleOrNull() ?: 0.0
                        onSavePurchase(
                            draft.copy(
                                supplierName = supplier.trim(),
                                supplierGstin = gstin.trim(),
                                invoiceNo = invNo.trim(),
                                itemSummary = item.trim(),
                                hsnCode = hsn.trim(),
                                gstRate = gstRate.toDoubleOrNull() ?: 18.0,
                                totalAmount = total
                            ),
                            payMode
                        )
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ForestTeal)
                ) {
                    Icon(Icons.Rounded.CheckCircle, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Save Purchase")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
fun QuickVoucherDialog(
    initialTitle: String,
    initialTxType: TxType,
    initialDocType: DocType,
    defaultGstRate: Double,
    onDismiss: () -> Unit,
    onSave: (
        txType: TxType,
        docType: DocType,
        partyName: String,
        partyGstin: String,
        itemName: String,
        hsnCode: String,
        qty: Double,
        rate: Double,
        unit: String,
        gstRate: Double,
        interState: Boolean,
        total: Double,
        mode: PaymentMode,
        notes: String
    ) -> Unit
) {
    var txType by remember { mutableStateOf(initialTxType) }
    var docType by remember { mutableStateOf(initialDocType) }
    var party by remember { mutableStateOf("") }
    var gstin by remember { mutableStateOf("") }
    var item by remember { mutableStateOf("") }
    var hsn by remember { mutableStateOf("") }
    var qtyStr by remember { mutableStateOf("") }
    var rateStr by remember { mutableStateOf("") }
    var unit by remember { mutableStateOf("pcs") }
    var gstRate by remember { mutableStateOf(if (initialTxType == TxType.SALE || initialTxType == TxType.PURCHASE) defaultGstRate else 0.0) }
    var interState by remember { mutableStateOf(false) }
    var subtotalStr by remember { mutableStateOf("") }
    var mode by remember { mutableStateOf(PaymentMode.CASH) }
    var notes by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }

    val subtotal = subtotalStr.toDoubleOrNull() ?: 0.0
    val gstCalc = ComplianceRules.calculateGst(subtotal, gstRate, interState)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(initialTitle) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Voucher Type", style = MaterialTheme.typography.labelSmall)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TxType.entries.forEach { t ->
                        FilterChip(selected = txType == t, onClick = { txType = t }, label = { Text(t.shortLabel) })
                    }
                }
                if (txType == TxType.SALE || txType == TxType.PURCHASE) {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(DocType.INVOICE, DocType.QUOTE, DocType.PURCHASE_ORDER, DocType.CHALLAN).forEach { dt ->
                            FilterChip(selected = docType == dt, onClick = { docType = dt }, label = { Text(dt.label) })
                        }
                    }
                }
                OutlinedTextField(value = party, onValueChange = { party = it }, label = { Text("Party Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                if (txType == TxType.SALE || txType == TxType.PURCHASE) {
                    OutlinedTextField(
                        value = gstin,
                        onValueChange = { gstin = it.uppercase() },
                        label = { Text("Party GSTIN (optional)") },
                        supportingText = {
                            if (gstin.length == 15) {
                                Text(
                                    if (ComplianceRules.isValidGstin(gstin)) "Valid GSTIN checksum ✓" else "Invalid GSTIN checksum",
                                    color = if (ComplianceRules.isValidGstin(gstin)) ForestTeal else MaterialTheme.colorScheme.error
                                )
                            }
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(value = item, onValueChange = { item = it }, label = { Text("Item / Barcode / Service") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = qtyStr,
                            onValueChange = {
                                qtyStr = it
                                val q = it.toDoubleOrNull() ?: 0.0
                                val r = rateStr.toDoubleOrNull() ?: 0.0
                                if (q > 0 && r > 0) subtotalStr = formatQty(q * r)
                            },
                            label = { Text("Qty") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = rateStr,
                            onValueChange = {
                                rateStr = it
                                val q = qtyStr.toDoubleOrNull() ?: 0.0
                                val r = it.toDoubleOrNull() ?: 0.0
                                if (q > 0 && r > 0) subtotalStr = formatQty(q * r)
                            },
                            label = { Text("Rate ₹") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(value = hsn, onValueChange = { hsn = it }, label = { Text("HSN") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ComplianceRules.GST_SLABS.forEach { slab ->
                            FilterChip(selected = gstRate == slab, onClick = { gstRate = slab }, label = { Text("${slab.toInt()}%") })
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text("Inter-state (IGST)", style = MaterialTheme.typography.bodySmall)
                        Switch(checked = interState, onCheckedChange = { interState = it })
                    }
                }
                OutlinedTextField(
                    value = subtotalStr,
                    onValueChange = { subtotalStr = it; error = false },
                    label = { Text(if (gstRate > 0) "Taxable Amount ₹ *" else "Amount ₹ *") },
                    isError = error,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                if (gstRate > 0 && subtotal > 0) {
                    Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(10.dp)) {
                            Text(
                                if (interState) "IGST: ${formatInr(gstCalc.igst)}"
                                else "CGST: ${formatInr(gstCalc.cgst)}  •  SGST: ${formatInr(gstCalc.sgst)}",
                                style = MaterialTheme.typography.labelSmall
                            )
                            Text("Grand Total: ${formatInr(gstCalc.grandTotal)}", style = AmountMediumStyle, color = ForestTeal)
                        }
                    }
                }
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PaymentMode.entries.forEach { m ->
                        FilterChip(selected = mode == m, onClick = { mode = m }, label = { Text(m.label) })
                    }
                }
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Notes / Narration") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(onClick = {
                if (subtotal <= 0.0) { error = true; return@Button }
                onSave(
                    txType, docType, party.trim(), gstin.trim(), item.trim(), hsn.trim(),
                    qtyStr.toDoubleOrNull() ?: 0.0, rateStr.toDoubleOrNull() ?: 0.0,
                    unit, gstRate, interState, gstCalc.grandTotal, mode, notes.trim()
                )
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
