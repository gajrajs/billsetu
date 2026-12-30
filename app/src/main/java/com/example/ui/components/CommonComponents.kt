package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.TrendingDown
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.ShoppingCart
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.AiTransactionDraft
import com.example.data.model.ComplianceRules
import com.example.data.model.DocType
import com.example.data.model.FeatureFlags
import com.example.data.model.LedgerTransaction
import com.example.data.model.PartyType
import com.example.data.model.PaymentMode
import com.example.data.model.TxSource
import com.example.data.model.TxType
import com.example.data.model.formatInr
import com.example.data.model.formatQty
import java.util.Locale
import com.example.ui.theme.AmountMediumStyle
import com.example.ui.theme.LedgerAmber
import com.example.ui.theme.LedgerAmberBg
import com.example.ui.theme.LedgerAmberDarkBg
import com.example.ui.theme.LedgerBlue
import com.example.ui.theme.LedgerBlueBg
import com.example.ui.theme.LedgerBlueDarkBg
import com.example.ui.theme.LedgerIn
import com.example.ui.theme.LedgerInBg
import com.example.ui.theme.LedgerInDarkBg
import com.example.ui.theme.LedgerOut
import com.example.ui.theme.LedgerOutBg
import com.example.ui.theme.LedgerOutDarkBg

data class TxVisuals(
    val icon: ImageVector,
    val tint: Color,
    val containerBg: Color,
    val isInflow: Boolean
)

@Composable
fun txVisualsFor(txType: TxType): TxVisuals {
    val dark = isSystemInDarkTheme()
    return when (txType) {
        TxType.SALE -> TxVisuals(
            icon = Icons.AutoMirrored.Rounded.TrendingUp,
            tint = LedgerIn,
            containerBg = if (dark) LedgerInDarkBg else LedgerInBg,
            isInflow = true
        )
        TxType.PAYMENT_IN -> TxVisuals(
            icon = Icons.Rounded.AccountBalanceWallet,
            tint = LedgerBlue,
            containerBg = if (dark) LedgerBlueDarkBg else LedgerBlueBg,
            isInflow = true
        )
        TxType.PURCHASE -> TxVisuals(
            icon = Icons.Rounded.ShoppingCart,
            tint = LedgerAmber,
            containerBg = if (dark) LedgerAmberDarkBg else LedgerAmberBg,
            isInflow = false
        )
        TxType.PAYMENT_OUT -> TxVisuals(
            icon = Icons.AutoMirrored.Rounded.TrendingDown,
            tint = LedgerOut,
            containerBg = if (dark) LedgerOutDarkBg else LedgerOutBg,
            isInflow = false
        )
        TxType.EXPENSE -> TxVisuals(
            icon = Icons.Rounded.ReceiptLong,
            tint = LedgerOut,
            containerBg = if (dark) LedgerOutDarkBg else LedgerOutBg,
            isInflow = false
        )
    }
}

@Composable
fun TransactionRowCard(
    tx: LedgerTransaction,
    onDelete: (() -> Unit)? = null,
    onClick: (() -> Unit)? = null
) {
    val visuals = txVisualsFor(tx.txTypeEnum)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp)),
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(16.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(visuals.containerBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = visuals.icon,
                    contentDescription = tx.txTypeEnum.label,
                    tint = visuals.tint,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                val primaryTitle = when {
                    tx.partyName.isNotBlank() -> tx.partyName
                    tx.itemName.isNotBlank() -> tx.itemName
                    tx.notes.isNotBlank() -> tx.notes
                    else -> tx.txTypeEnum.label
                }
                Text(
                    text = primaryTitle,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                val detailParts = buildList {
                    if (tx.docTypeEnum != DocType.INVOICE) {
                        add(tx.docTypeEnum.label)
                    } else {
                        add(tx.txTypeEnum.shortLabel)
                    }
                    if (tx.invoiceNo.isNotBlank()) {
                        add(tx.invoiceNo)
                    }
                    if (tx.itemName.isNotBlank() && tx.quantity > 0) {
                        add("${formatQty(tx.quantity)} ${tx.unit} ${tx.itemName}")
                    } else if (tx.notes.isNotBlank() && primaryTitle != tx.notes) {
                        add(tx.notes)
                    }
                }.joinToString(" • ")
                Text(
                    text = detailParts,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(5.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SmallMetaPill(
                        text = tx.paymentModeEnum.label,
                        bg = MaterialTheme.colorScheme.surfaceVariant,
                        fg = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (tx.gstRate > 0.0) {
                        SmallMetaPill(
                            text = "GST ${formatQty(tx.gstRate)}%",
                            bg = MaterialTheme.colorScheme.primaryContainer,
                            fg = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    if (tx.sourceEnum != TxSource.MANUAL) {
                        val sourceIcon = when (tx.sourceEnum) {
                            TxSource.VOICE_AI -> Icons.Rounded.Mic
                            TxSource.OCR_AI -> Icons.Rounded.DocumentScanner
                            else -> Icons.Rounded.SmartToy
                        }
                        SmallMetaPill(
                            text = tx.sourceEnum.label,
                            bg = MaterialTheme.colorScheme.secondaryContainer,
                            fg = MaterialTheme.colorScheme.onSecondaryContainer,
                            icon = sourceIcon
                        )
                    }
                    Text(
                        text = tx.txDate,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "${if (visuals.isInflow) "+" else "-"}${formatInr(tx.totalAmount)}",
                    style = AmountMediumStyle,
                    color = if (visuals.isInflow) LedgerIn else LedgerOut
                )
                if (onDelete != null) {
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.testTag("delete_tx_${tx.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = stringResource(R.string.cd_delete),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SmallMetaPill(
    text: String,
    bg: Color,
    fg: Color,
    icon: ImageVector? = null
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(bg)
            .padding(horizontal = 6.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(11.dp)
            )
        }
        Text(
            text = text,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = fg,
            maxLines = 1
        )
    }
}

@Composable
fun EmptyStatePanel(
    icon: ImageVector,
    title: String,
    subtitle: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 28.dp, vertical = 36.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(30.dp)
            )
        }
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
        if (actionLabel != null && onAction != null) {
            Spacer(modifier = Modifier.height(16.dp))
            Button(
                onClick = onAction,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.testTag("empty_state_action")
            ) {
                Text(actionLabel)
            }
        }
    }
}

// --- Dialogs ---

@Composable
fun AddPartyDialog(
    onDismiss: () -> Unit,
    onSave: (
        name: String,
        type: PartyType,
        phone: String,
        gstin: String,
        msmeRegistered: Boolean,
        openingBalance: Double
    ) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var gstin by remember { mutableStateOf("") }
    var msmeRegistered by remember { mutableStateOf(false) }
    var openingStr by remember { mutableStateOf("0") }
    var selectedType by remember { mutableStateOf(PartyType.CUSTOMER) }
    var nameError by remember { mutableStateOf(false) }

    val cleanGstin = gstin.trim().uppercase(Locale.ROOT)
    val gstinChecked = cleanGstin.isNotEmpty()
    val gstinValid = gstinChecked && ComplianceRules.isValidGstin(cleanGstin)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Party") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; nameError = false },
                    label = { Text("Party Name *") },
                    isError = nameError,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("party_name_input")
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PartyType.entries.forEach { type ->
                        FilterChip(
                            selected = selectedType == type,
                            onClick = { selectedType = type },
                            label = { Text(type.label) }
                        )
                    }
                }
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("Phone (optional)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = gstin,
                    onValueChange = { gstin = it.uppercase(Locale.ROOT).take(15) },
                    label = { Text("GSTIN (optional)") },
                    singleLine = true,
                    isError = gstinChecked && !gstinValid,
                    supportingText = {
                        if (gstinChecked) {
                            Text(
                                text = if (gstinValid) "Valid GSTIN checksum" else "Invalid 15-char GSTIN checksum",
                                color = if (gstinValid) LedgerIn else MaterialTheme.colorScheme.error
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth().testTag("party_gstin_input")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("MSME Registered", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        Text(
                            "Sec 43B(h) 45-day payment alerts",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = msmeRegistered,
                        onCheckedChange = { msmeRegistered = it },
                        modifier = Modifier.testTag("party_msme_switch")
                    )
                }
                OutlinedTextField(
                    value = openingStr,
                    onValueChange = { openingStr = it },
                    label = { Text("Opening Balance ₹ (+Lena / -Dena)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.trim().isEmpty()) {
                        nameError = true
                    } else {
                        onSave(
                            name.trim(),
                            selectedType,
                            phone.trim(),
                            cleanGstin,
                            msmeRegistered,
                            openingStr.toDoubleOrNull() ?: 0.0
                        )
                    }
                },
                modifier = Modifier.testTag("save_party_button")
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun AddItemDialog(
    featureFlags: FeatureFlags = FeatureFlags(),
    onDismiss: () -> Unit,
    onSave: (
        name: String,
        unit: String,
        salePrice: Double,
        purchasePrice: Double,
        qty: Double,
        alert: Double,
        hsnCode: String,
        gstRate: Double,
        mrp: Double,
        batchNo: String,
        expiryDate: String,
        serialNo: String
    ) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var unit by remember { mutableStateOf("pcs") }
    var salePrice by remember { mutableStateOf("") }
    var purchasePrice by remember { mutableStateOf("") }
    var mrpStr by remember { mutableStateOf("") }
    var stockQty by remember { mutableStateOf("0") }
    var lowAlert by remember { mutableStateOf("5") }
    var hsnCode by remember { mutableStateOf("") }
    var gstRate by remember { mutableStateOf(18.0) }
    var batchNo by remember { mutableStateOf("") }
    var expiryDate by remember { mutableStateOf("") }
    var serialNo by remember { mutableStateOf("") }
    var nameError by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Stock Item") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; nameError = false },
                    label = { Text("Item Name *") },
                    isError = nameError,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("item_name_input")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = unit,
                        onValueChange = { unit = it },
                        label = { Text("Unit") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = stockQty,
                        onValueChange = { stockQty = it },
                        label = { Text("Opening Qty") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = salePrice,
                        onValueChange = { salePrice = it },
                        label = { Text("Sale Price ₹") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = purchasePrice,
                        onValueChange = { purchasePrice = it },
                        label = { Text("Buy Price ₹") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = hsnCode,
                        onValueChange = { hsnCode = it.take(8) },
                        label = { Text("HSN Code") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = mrpStr,
                        onValueChange = { mrpStr = it },
                        label = { Text("MRP ₹") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                }
                Text("GST Rate %", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ComplianceRules.GST_SLABS.forEach { slab ->
                        FilterChip(
                            selected = gstRate == slab,
                            onClick = { gstRate = slab },
                            label = { Text("${formatQty(slab)}%") }
                        )
                    }
                }
                if (featureFlags.enableBatchExpiry) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = batchNo,
                            onValueChange = { batchNo = it },
                            label = { Text("Batch No") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = expiryDate,
                            onValueChange = { expiryDate = it },
                            label = { Text("Expiry (YYYY-MM-DD)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                if (featureFlags.enableSerialImei) {
                    OutlinedTextField(
                        value = serialNo,
                        onValueChange = { serialNo = it },
                        label = { Text("Serial / IMEI (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                OutlinedTextField(
                    value = lowAlert,
                    onValueChange = { lowAlert = it },
                    label = { Text("Low Stock Alert Qty") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.trim().isEmpty()) {
                        nameError = true
                    } else {
                        onSave(
                            name.trim(),
                            unit.trim().ifEmpty { "pcs" },
                            salePrice.toDoubleOrNull() ?: 0.0,
                            purchasePrice.toDoubleOrNull() ?: 0.0,
                            stockQty.toDoubleOrNull() ?: 0.0,
                            lowAlert.toDoubleOrNull() ?: 5.0,
                            hsnCode.trim(),
                            gstRate,
                            mrpStr.toDoubleOrNull() ?: 0.0,
                            batchNo.trim(),
                            expiryDate.trim(),
                            serialNo.trim()
                        )
                    }
                },
                modifier = Modifier.testTag("save_item_button")
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun EditDraftDialog(
    draft: AiTransactionDraft,
    onDismiss: () -> Unit,
    onSave: (AiTransactionDraft) -> Unit
) {
    var txType by remember { mutableStateOf(draft.txType) }
    var partyName by remember { mutableStateOf(draft.partyName) }
    var itemName by remember { mutableStateOf(draft.itemName) }
    var qtyStr by remember { mutableStateOf(if (draft.quantity > 0) formatQty(draft.quantity) else "") }
    var rateStr by remember { mutableStateOf(if (draft.rate > 0) formatQty(draft.rate) else "") }
    var unit by remember { mutableStateOf(draft.unit.ifBlank { "pcs" }) }
    var totalStr by remember { mutableStateOf(formatQty(draft.totalAmount)) }
    var mode by remember { mutableStateOf(draft.paymentMode) }
    var txDate by remember { mutableStateOf(draft.txDate) }
    var notes by remember { mutableStateOf(draft.notes) }
    var amountError by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Transaction") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Type", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    TxType.entries.forEach { t ->
                        FilterChip(
                            selected = txType == t,
                            onClick = { txType = t },
                            label = { Text(t.shortLabel) }
                        )
                    }
                }
                OutlinedTextField(
                    value = partyName,
                    onValueChange = { partyName = it },
                    label = { Text("Party Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = itemName,
                    onValueChange = { itemName = it },
                    label = { Text("Item Name (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = qtyStr,
                        onValueChange = {
                            qtyStr = it
                            val q = it.toDoubleOrNull() ?: 0.0
                            val r = rateStr.toDoubleOrNull() ?: 0.0
                            if (q > 0 && r > 0) totalStr = formatQty(q * r)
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
                            if (q > 0 && r > 0) totalStr = formatQty(q * r)
                        },
                        label = { Text("Rate ₹") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = unit,
                        onValueChange = { unit = it },
                        label = { Text("Unit") },
                        singleLine = true,
                        modifier = Modifier.weight(0.8f)
                    )
                }
                OutlinedTextField(
                    value = totalStr,
                    onValueChange = { totalStr = it; amountError = false },
                    label = { Text("Total Amount ₹ *") },
                    isError = amountError,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Payment Mode", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    PaymentMode.entries.forEach { m ->
                        FilterChip(
                            selected = mode == m,
                            onClick = { mode = m },
                            label = { Text(m.label) }
                        )
                    }
                }
                OutlinedTextField(
                    value = txDate,
                    onValueChange = { txDate = it },
                    label = { Text("Date (YYYY-MM-DD)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val total = totalStr.toDoubleOrNull() ?: 0.0
                    if (total <= 0.0) {
                        amountError = true
                    } else {
                        onSave(
                            draft.copy(
                                txType = txType,
                                partyName = partyName.trim(),
                                itemName = itemName.trim(),
                                quantity = qtyStr.toDoubleOrNull() ?: 0.0,
                                rate = rateStr.toDoubleOrNull() ?: 0.0,
                                unit = unit.trim().ifEmpty { "pcs" },
                                totalAmount = total,
                                paymentMode = mode,
                                txDate = txDate.trim(),
                                notes = notes.trim()
                            )
                        )
                    }
                },
                modifier = Modifier.testTag("save_edited_draft_button")
            ) {
                Text("Update Card")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
