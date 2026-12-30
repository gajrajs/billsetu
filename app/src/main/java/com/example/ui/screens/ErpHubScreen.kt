package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Store
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.Warehouse
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.AgeingRow
import com.example.data.model.AuditLogEntry
import com.example.data.model.BusinessProfile
import com.example.data.model.BusinessVertical
import com.example.data.model.ComplianceRules
import com.example.data.model.DataUiState
import com.example.data.model.FeatureFlags
import com.example.data.model.Godown
import com.example.data.model.GstSummary
import com.example.data.model.ProfitLossSummary
import com.example.data.model.ReconciliationRow
import com.example.data.model.ReconciliationStatus
import com.example.data.model.StaffMember
import com.example.data.model.UserRole
import com.example.data.model.formatInr
import com.example.ui.components.SmallMetaPill
import com.example.ui.theme.AmountMediumStyle
import com.example.ui.theme.ForestTeal
import com.example.ui.theme.LedgerAmber
import com.example.ui.theme.LedgerBlue
import com.example.ui.theme.LedgerIn
import com.example.ui.theme.LedgerOut
import com.example.ui.theme.SaffronAmber
import kotlin.math.abs

private enum class ErpSection(val label: String) {
    GST("GST & 43B(h)"),
    REPORTS("Reports & Ageing"),
    AI_RECON("OCR & Recon"),
    OPS("Godowns & Payroll"),
    SETTINGS("Settings & Audit")
}

@Composable
fun ErpHubScreen(
    gstSummary: GstSummary,
    profitLoss: ProfitLossSummary,
    ageingRows: List<AgeingRow>,
    reconRows: List<ReconciliationRow>,
    godownsState: DataUiState<List<Godown>>,
    staffState: DataUiState<List<StaffMember>>,
    auditLogsState: DataUiState<List<AuditLogEntry>>,
    verticalPreset: BusinessVertical,
    featureFlags: FeatureFlags,
    activeRole: UserRole,
    businessProfile: BusinessProfile,
    onExportGstJson: () -> String,
    onOpenOcrScanner: () -> Unit,
    onReconcileCsv: (csvText: String, mode: String) -> Unit,
    onAddGodown: (name: String, loc: String, mgr: String, onDone: (Boolean) -> Unit) -> Unit,
    onAddStaff: (name: String, role: String, salary: Double, phone: String, onDone: (Boolean) -> Unit) -> Unit,
    onUpdateAttendance: (staffId: String, days: Int) -> Unit,
    onSelectVertical: (BusinessVertical) -> Unit,
    onUpdateFlags: (FeatureFlags) -> Unit,
    onSelectRole: (UserRole) -> Unit,
    onUpdateProfile: (BusinessProfile) -> Unit
) {
    val context = LocalContext.current
    var section by remember { mutableStateOf(ErpSection.GST) }
    var gstinCheck by remember { mutableStateOf("") }
    var reconMode by remember { mutableStateOf("BANK") }
    var showAddGodown by remember { mutableStateOf(false) }
    var showAddStaff by remember { mutableStateOf(false) }

    val csvPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull()?.let { csv -> onReconcileCsv(csv, reconMode) }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column {
                Text("GST & ERP Hub", style = MaterialTheme.typography.headlineMedium)
                Text(
                    "Compliance, reports, OCR, multi-godown, payroll & controls",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ErpSection.entries.forEach { sec ->
                    FilterChip(
                        selected = section == sec,
                        onClick = { section = sec },
                        label = { Text(sec.label) },
                        modifier = Modifier.testTag("erp_sec_${sec.name.lowercase()}")
                    )
                }
            }
        }

        when (section) {
            ErpSection.GST -> {
                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth().border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("GSTR-1 & GSTR-3B Live Summary", style = MaterialTheme.typography.titleMedium)
                            SummaryKV("B2B Taxable Sales", formatInr(gstSummary.b2bTaxable))
                            SummaryKV("B2C Taxable Sales", formatInr(gstSummary.b2cTaxable))
                            HorizontalDivider()
                            SummaryKV("Output CGST / SGST / IGST", "${formatInr(gstSummary.outputCgst)} / ${formatInr(gstSummary.outputSgst)} / ${formatInr(gstSummary.outputIgst)}")
                            SummaryKV("Input Tax Credit (ITC)", formatInr(gstSummary.totalInputTax), LedgerIn)
                            SummaryKV("Net GST Payable", formatInr(gstSummary.netGstPayable), if (gstSummary.netGstPayable > 0) LedgerOut else ForestTeal)
                            SummaryKV("e-Way Bill Eligible (≥ ₹50k)", "${gstSummary.eWayEligibleCount} invoices")
                            Spacer(Modifier.height(4.dp))
                            Button(
                                onClick = {
                                    val json = onExportGstJson()
                                    val intent = Intent(Intent.ACTION_SEND).apply {
                                        type = "application/json"
                                        putExtra(Intent.EXTRA_TEXT, json)
                                        putExtra(Intent.EXTRA_SUBJECT, "BillSetu-GSTR1-3B.json")
                                    }
                                    context.startActivity(Intent.createChooser(intent, "Export GSTR JSON"))
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = ForestTeal),
                                modifier = Modifier.fillMaxWidth().height(48.dp)
                            ) {
                                Icon(Icons.Rounded.Download, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Export GSTR-1 / 3B JSON")
                            }
                        }
                    }
                }

                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth().border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Rounded.Verified, null, tint = ForestTeal, modifier = Modifier.size(18.dp))
                                Text("Real-Time GSTIN Checksum Validator", style = MaterialTheme.typography.titleMedium)
                            }
                            OutlinedTextField(
                                value = gstinCheck,
                                onValueChange = { gstinCheck = it.uppercase().take(15) },
                                label = { Text("Enter 15-character GSTIN") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            if (gstinCheck.isNotEmpty()) {
                                val ok = ComplianceRules.isValidGstin(gstinCheck)
                                Text(
                                    text = if (ok) "Valid GSTIN format & checksum ✓" else "Invalid GSTIN format or checksum",
                                    color = if (ok) LedgerIn else LedgerOut,
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                    }
                }

                item {
                    val msmeRows = ageingRows.filter { it.balance < 0 }
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth().border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("MSME Section 43B(h) Vendor Tracker (45-Day Limit)", style = MaterialTheme.typography.titleMedium)
                            if (msmeRows.isEmpty()) {
                                Text("No pending vendor payables right now.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            } else {
                                msmeRows.forEach { row ->
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Column {
                                            Text(row.partyName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                            Text("${row.daysOld} days pending (${row.bucket}d)", style = MaterialTheme.typography.labelSmall, color = if (row.msmeOverdue) LedgerOut else MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        Text(formatInr(abs(row.balance)), style = AmountMediumStyle, color = if (row.msmeOverdue) LedgerOut else LedgerAmber)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            ErpSection.REPORTS -> {
                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth().border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Profit & Loss Statement (Live)", style = MaterialTheme.typography.titleMedium)
                            SummaryKV("Total Revenue (Sales)", formatInr(profitLoss.totalRevenue), LedgerIn)
                            SummaryKV("Purchases / COGS", formatInr(profitLoss.totalPurchases))
                            SummaryKV("Gross Profit", formatInr(profitLoss.grossProfit), if (profitLoss.grossProfit >= 0) LedgerIn else LedgerOut)
                            SummaryKV("Operating Expenses", formatInr(profitLoss.totalExpenses), LedgerOut)
                            HorizontalDivider()
                            SummaryKV("Net Profit / Loss", formatInr(profitLoss.netProfit), if (profitLoss.netProfit >= 0) ForestTeal else LedgerOut)
                        }
                    }
                }

                item {
                    Text("Receivables Ageing & Payment Reminders", style = MaterialTheme.typography.titleMedium)
                }

                val receivables = ageingRows.filter { it.balance > 0 }
                if (receivables.isEmpty()) {
                    item {
                        Text("No overdue customer receivables!", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else {
                    items(receivables, key = { it.partyId }) { row ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.fillMaxWidth().border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(row.partyName, style = MaterialTheme.typography.titleMedium)
                                    Text("${row.daysOld} days • Bucket ${row.bucket}d", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(formatInr(row.balance), style = AmountMediumStyle, color = LedgerIn)
                                }
                                OutlinedButton(
                                    onClick = {
                                        val msg = "Namaste ${row.partyName}, gentle reminder from ${businessProfile.businessName} for pending balance of ${formatInr(row.balance)}. Please pay via UPI ${businessProfile.upiId.ifBlank { "" }}."
                                        val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_TEXT, msg)
                                        }
                                        context.startActivity(Intent.createChooser(sendIntent, "Send Payment Reminder"))
                                    },
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Icon(Icons.Rounded.Share, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Remind")
                                }
                            }
                        }
                    }
                }
            }

            ErpSection.AI_RECON -> {
                item {
                    Surface(
                        onClick = onOpenOcrScanner,
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier.fillMaxWidth().testTag("erp_ocr_card")
                    ) {
                        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Icon(Icons.Rounded.DocumentScanner, null, tint = SaffronAmber, modifier = Modifier.size(30.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Scan Purchase Bill (Gemini Vision OCR)", style = MaterialTheme.typography.titleMedium)
                                Text("Extract supplier, GSTIN, HSN, GST% & grand total automatically.", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }

                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth().border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Automated Bank / GSTR-2B Reconciliation", style = MaterialTheme.typography.titleMedium)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(selected = reconMode == "BANK", onClick = { reconMode = "BANK" }, label = { Text("Bank Statement CSV") })
                                FilterChip(selected = reconMode == "GSTR2B", onClick = { reconMode = "GSTR2B" }, label = { Text("GSTR-2B ITC CSV") })
                            }
                            Button(
                                onClick = { csvPicker.launch(arrayOf("text/*", "text/csv", "application/vnd.ms-excel")) },
                                colors = ButtonDefaults.buttonColors(containerColor = LedgerBlue),
                                modifier = Modifier.fillMaxWidth().height(48.dp)
                            ) {
                                Icon(Icons.Rounded.UploadFile, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Import $reconMode CSV & Auto-Match")
                            }
                        }
                    }
                }

                if (reconRows.isNotEmpty()) {
                    items(reconRows) { row ->
                        val (bg, fg) = when (row.status) {
                            ReconciliationStatus.MATCHED -> MaterialTheme.colorScheme.primaryContainer to LedgerIn
                            ReconciliationStatus.MISMATCHED -> MaterialTheme.colorScheme.secondaryContainer to LedgerAmber
                            else -> MaterialTheme.colorScheme.errorContainer to LedgerOut
                        }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.fillMaxWidth().border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
                        ) {
                            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(row.description.ifBlank { row.reference }, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                    Text("${row.date} • Ext: ${formatInr(row.externalAmount)} | Book: ${row.bookAmount?.let { formatInr(it) } ?: "-"}", style = MaterialTheme.typography.labelSmall)
                                }
                                SmallMetaPill(row.status.label, bg, fg)
                            }
                        }
                    }
                }
            }

            ErpSection.OPS -> {
                item {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Rounded.Warehouse, null, tint = ForestTeal)
                            Text("Multi-Godown / Branches", style = MaterialTheme.typography.titleMedium)
                        }
                        OutlinedButton(onClick = { showAddGodown = true }, modifier = Modifier.height(48.dp)) {
                            Icon(Icons.Rounded.Add, null, modifier = Modifier.size(16.dp))
                            Text("Add")
                        }
                    }
                }

                when (godownsState) {
                    is DataUiState.Success -> {
                        if (godownsState.data.isEmpty()) {
                            item { Text("No godowns yet. Add your main store or warehouse.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        } else {
                            items(godownsState.data, key = { it.id }) { gd ->
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    modifier = Modifier.fillMaxWidth().border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
                                ) {
                                    Column(Modifier.padding(14.dp)) {
                                        Text(gd.name, style = MaterialTheme.typography.titleMedium)
                                        Text("${gd.location.ifBlank { "No address" }} • Manager: ${gd.managerName.ifBlank { "-" }}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                    else -> Unit
                }

                item {
                    Spacer(Modifier.height(6.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Rounded.Badge, null, tint = ForestTeal)
                            Text("Payroll & Attendance (PF/ESI/PT)", style = MaterialTheme.typography.titleMedium)
                        }
                        OutlinedButton(onClick = { showAddStaff = true }, modifier = Modifier.height(48.dp)) {
                            Icon(Icons.Rounded.Add, null, modifier = Modifier.size(16.dp))
                            Text("Add")
                        }
                    }
                }

                when (staffState) {
                    is DataUiState.Success -> {
                        if (staffState.data.isEmpty()) {
                            item { Text("No staff added yet. Add employees to auto-calculate PF, ESI & net payslip.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        } else {
                            items(staffState.data, key = { it.id }) { st ->
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    modifier = Modifier.fillMaxWidth().border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
                                ) {
                                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text("${st.name} (${st.roleTitle})", style = MaterialTheme.typography.titleMedium)
                                            Text(formatInr(st.netPayable), style = AmountMediumStyle, color = ForestTeal)
                                        }
                                        Text(
                                            "Gross ${formatInr(st.earnedGross)} • PF ${formatInr(st.pfDeduction)} • ESI ${formatInr(st.esiDeduction)} • PT ${formatInr(st.ptDeduction)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Text("Present: ${st.daysPresent}/${st.workingDays} days", style = MaterialTheme.typography.bodySmall)
                                            TextButton(onClick = { onUpdateAttendance(st.id, (st.daysPresent - 1).coerceAtLeast(0)) }) { Text("-1d") }
                                            TextButton(onClick = { onUpdateAttendance(st.id, (st.daysPresent + 1).coerceAtMost(st.workingDays)) }) { Text("+1d") }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    else -> Unit
                }
            }

            ErpSection.SETTINGS -> {
                item {
                    var bName by remember(businessProfile.businessName) { mutableStateOf(businessProfile.businessName) }
                    var bGstin by remember(businessProfile.gstin) { mutableStateOf(businessProfile.gstin) }
                    var bUpi by remember(businessProfile.upiId) { mutableStateOf(businessProfile.upiId) }
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth().border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Rounded.Store, null, tint = ForestTeal)
                                Text("Business Profile & Dynamic UPI ID", style = MaterialTheme.typography.titleMedium)
                            }
                            OutlinedTextField(value = bName, onValueChange = { bName = it }, label = { Text("Business Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(value = bGstin, onValueChange = { bGstin = it.uppercase().take(15) }, label = { Text("Your GSTIN") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(value = bUpi, onValueChange = { bUpi = it }, label = { Text("UPI ID (e.g. store@okicici)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            Button(
                                onClick = { onUpdateProfile(businessProfile.copy(businessName = bName.trim(), gstin = bGstin.trim(), upiId = bUpi.trim())) },
                                colors = ButtonDefaults.buttonColors(containerColor = ForestTeal),
                                modifier = Modifier.fillMaxWidth().height(48.dp)
                            ) { Text("Save Profile") }
                        }
                    }
                }

                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth().border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Business Vertical Presets", style = MaterialTheme.typography.titleMedium)
                            BusinessVertical.entries.forEach { preset ->
                                FilterChip(
                                    selected = verticalPreset == preset,
                                    onClick = { onSelectVertical(preset) },
                                    label = { Text("${preset.title} (${preset.defaultGstRate.toInt()}% GST)") },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            HorizontalDivider()
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("Batch & Expiry Tracking", style = MaterialTheme.typography.bodyMedium)
                                Switch(checked = featureFlags.enableBatchExpiry, onCheckedChange = { onUpdateFlags(featureFlags.copy(enableBatchExpiry = it)) })
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("Serial / IMEI Tracking", style = MaterialTheme.typography.bodyMedium)
                                Switch(checked = featureFlags.enableSerialImei, onCheckedChange = { onUpdateFlags(featureFlags.copy(enableSerialImei = it)) })
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("Pro Plan Features (GSTR / e-Way)", style = MaterialTheme.typography.bodyMedium)
                                Switch(checked = featureFlags.proPlanEnabled, onCheckedChange = { onUpdateFlags(featureFlags.copy(proPlanEnabled = it)) })
                            }
                        }
                    }
                }

                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth().border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Rounded.Security, null, tint = ForestTeal)
                                Text("Role-Based Access Control (RBAC)", style = MaterialTheme.typography.titleMedium)
                            }
                            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                UserRole.entries.forEach { role ->
                                    FilterChip(selected = activeRole == role, onClick = { onSelectRole(role) }, label = { Text(role.title) })
                                }
                            }
                            Text(
                                "Can Delete: ${activeRole.canDelete} • File GST: ${activeRole.canFileGst}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                item {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Rounded.History, null, tint = ForestTeal)
                        Text("Immutable Audit Trail", style = MaterialTheme.typography.titleMedium)
                    }
                }

                when (auditLogsState) {
                    is DataUiState.Success -> {
                        if (auditLogsState.data.isEmpty()) {
                            item { Text("No audit events yet.", style = MaterialTheme.typography.bodySmall) }
                        } else {
                            items(auditLogsState.data.take(30), key = { it.id }) { log ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    modifier = Modifier.fillMaxWidth().border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
                                ) {
                                    Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Column(Modifier.weight(1f)) {
                                            Text("${log.action} • ${log.entityType} (${log.entityName})", style = MaterialTheme.typography.labelLarge)
                                            Text(log.details, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        SmallMetaPill(log.actorRole, MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                    else -> Unit
                }
            }
        }
    }

    if (showAddGodown) {
        var name by remember { mutableStateOf("") }
        var loc by remember { mutableStateOf("") }
        var mgr by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddGodown = false },
            title = { Text("Add Godown / Branch") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name *") }, singleLine = true)
                    OutlinedTextField(value = loc, onValueChange = { loc = it }, label = { Text("Location") }, singleLine = true)
                    OutlinedTextField(value = mgr, onValueChange = { mgr = it }, label = { Text("Manager") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = { if (name.isNotBlank()) onAddGodown(name, loc, mgr) { if (it) showAddGodown = false } }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showAddGodown = false }) { Text("Cancel") } }
        )
    }

    if (showAddStaff) {
        var name by remember { mutableStateOf("") }
        var role by remember { mutableStateOf("Sales Staff") }
        var salary by remember { mutableStateOf("") }
        var phone by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddStaff = false },
            title = { Text("Add Staff Member") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Employee Name *") }, singleLine = true)
                    OutlinedTextField(value = role, onValueChange = { role = it }, label = { Text("Role / Designation") }, singleLine = true)
                    OutlinedTextField(value = salary, onValueChange = { salary = it }, label = { Text("Monthly Salary ₹") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
                    OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("Phone") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    val sal = salary.toDoubleOrNull() ?: 0.0
                    if (name.isNotBlank() && sal > 0) onAddStaff(name, role, sal, phone) { if (it) showAddStaff = false }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showAddStaff = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun SummaryKV(
    label: String,
    value: String,
    valueColor: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = valueColor)
    }
}
