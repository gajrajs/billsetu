package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.TrendingDown
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AddShoppingCart
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.PointOfSale
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.AppLanguage
import com.example.data.model.AppMode
import com.example.data.model.DashboardSummary
import com.example.data.model.DataUiState
import com.example.data.model.DocType
import com.example.data.model.LedgerTransaction
import com.example.data.model.TxType
import com.example.data.model.formatInr
import com.example.data.model.stringsFor
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.TransactionRowCard
import com.example.ui.theme.AmountDisplayStyle
import com.example.ui.theme.AmountMediumStyle
import com.example.ui.theme.AmountSmallStyle
import com.example.ui.theme.ForestTeal
import com.example.ui.theme.ForestTealDark
import com.example.ui.theme.LedgerAmber
import com.example.ui.theme.LedgerBlue
import com.example.ui.theme.LedgerIn
import com.example.ui.theme.LedgerOut
import com.example.ui.theme.SaffronAmber

@Composable
fun DashboardScreen(
    userEmail: String,
    appMode: AppMode,
    language: AppLanguage,
    summary: DashboardSummary,
    txState: DataUiState<List<LedgerTransaction>>,
    onToggleMode: () -> Unit,
    onToggleLanguage: () -> Unit,
    onOpenVoiceAi: () -> Unit,
    onOpenOcrScanner: () -> Unit,
    onQuickVoucher: (TxType, DocType, String) -> Unit,
    onTryPrompt: (String) -> Unit,
    onOpenInvoice: (LedgerTransaction) -> Unit,
    onNavigateLedger: () -> Unit,
    onNavigateStock: () -> Unit,
    onNavigateParties: () -> Unit,
    onNavigateErp: () -> Unit,
    onSignOut: () -> Unit,
    onDeleteTx: (LedgerTransaction) -> Unit,
    isTestMode: Boolean = false
) {
    val s = stringsFor(language)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Dual-Mode + i18n Top Bar
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (isTestMode) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isTestMode) Icons.Rounded.WarningAmber else Icons.Rounded.CloudDone,
                                        contentDescription = null,
                                        tint = if (isTestMode) LedgerAmber else ForestTeal,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text(
                                        text = if (isTestMode) "Local Test" else s.onlineSynced,
                                        fontSize = 10.sp,
                                        color = if (isTestMode) LedgerAmber else ForestTeal,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                        Text(
                            text = if (appMode == AppMode.SIMPLE) s.simpleModeHint else s.accountantModeHint,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = onSignOut, modifier = Modifier.testTag("sign_out_button")) {
                        Icon(
                            Icons.AutoMirrored.Rounded.Logout,
                            contentDescription = if (isTestMode) "Exit test mode / Sign in" else stringResource(R.string.sign_out)
                        )
                    }
                }

                if (isTestMode) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.65f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Local test mode (not cloud-saved).",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = onSignOut,
                                modifier = Modifier.testTag("test_mode_sign_in_button")
                            ) {
                                Text("Sign In", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                // Mode Switcher & Language Switcher Bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        onClick = onToggleMode,
                        shape = RoundedCornerShape(12.dp),
                        color = if (appMode == AppMode.ACCOUNTANT) ForestTeal else MaterialTheme.colorScheme.surface,
                        modifier = Modifier
                            .weight(1f)
                            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
                            .testTag("dual_mode_toggle")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = if (appMode == AppMode.ACCOUNTANT) Icons.Rounded.Keyboard else Icons.Rounded.SwapHoriz,
                                contentDescription = null,
                                tint = if (appMode == AppMode.ACCOUNTANT) Color.White else ForestTeal,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (language == AppLanguage.HI) {
                                    "${appMode.labelHi} मोड"
                                } else {
                                    "${appMode.labelEn} Mode"
                                },
                                style = MaterialTheme.typography.labelLarge,
                                color = if (appMode == AppMode.ACCOUNTANT) Color.White else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    Surface(
                        onClick = onToggleLanguage,
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier
                            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
                            .testTag("language_toggle")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(Icons.Rounded.Translate, null, tint = SaffronAmber, modifier = Modifier.size(16.dp))
                            Text(language.label, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }

        // Accountant / Tally Keyboard Shortcut Strip
        if (appMode == AppMode.ACCOUNTANT) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(s.voucherShortcuts, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            Triple("F4 Contra", TxType.PAYMENT_OUT, DocType.CONTRA),
                            Triple("F5 Pay", TxType.PAYMENT_OUT, DocType.INVOICE),
                            Triple("F6 Rcpt", TxType.PAYMENT_IN, DocType.INVOICE),
                            Triple("F7 Jrnl", TxType.EXPENSE, DocType.JOURNAL),
                            Triple("F8 Sale", TxType.SALE, DocType.INVOICE),
                            Triple("F9 Purc", TxType.PURCHASE, DocType.INVOICE)
                        ).forEach { (label, tType, dType) ->
                            Surface(
                                onClick = { onQuickVoucher(tType, dType, label) },
                                shape = RoundedCornerShape(10.dp),
                                color = ForestTealDark
                            ) {
                                Text(
                                    text = label,
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Hero Card
        item {
            Surface(
                shape = RoundedCornerShape(24.dp),
                shadowElevation = 4.dp,
                color = ForestTeal,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .background(Brush.linearGradient(listOf(ForestTealDark, ForestTeal, Color(0xFF157664))))
                        .padding(18.dp)
                ) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(s.todaysSales, style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.8f), letterSpacing = 0.8.sp)
                        Surface(shape = RoundedCornerShape(999.dp), color = Color.White.copy(alpha = 0.16f)) {
                            Text("${summary.todayTxCount} entries", style = MaterialTheme.typography.labelSmall, color = Color.White, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(formatInr(summary.todaySales), style = AmountDisplayStyle, color = Color.White)
                    Spacer(Modifier.height(14.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        HeroMiniStat("Pay In", formatInr(summary.todayPaymentIn), Modifier.weight(1f))
                        HeroMiniStat("Purchase", formatInr(summary.todayPurchases), Modifier.weight(1f))
                        HeroMiniStat("Expense", formatInr(summary.todayExpenses), Modifier.weight(1f))
                    }
                }
            }
        }

        // Quick Actions Strip (A. Dashboard Quick Actions)
        item {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                QuickActionPill(s.newSale, Icons.Rounded.PointOfSale, ForestTeal) {
                    onQuickVoucher(TxType.SALE, DocType.INVOICE, s.newSale)
                }
                QuickActionPill(s.newPurchase, Icons.Rounded.AddShoppingCart, LedgerAmber) {
                    onQuickVoucher(TxType.PURCHASE, DocType.INVOICE, s.newPurchase)
                }
                QuickActionPill(s.payInOut, Icons.Rounded.Payments, LedgerBlue) {
                    onQuickVoucher(TxType.PAYMENT_IN, DocType.INVOICE, s.payInOut)
                }
                QuickActionPill(s.expense, Icons.Rounded.ReceiptLong, LedgerOut) {
                    onQuickVoucher(TxType.EXPENSE, DocType.INVOICE, s.expense)
                }
                QuickActionPill(s.scanBillAi, Icons.Rounded.DocumentScanner, SaffronAmber, onOpenOcrScanner)
            }
        }

        // MSME Section 43B(h) Alert Banner
        if (summary.msmeOverdueCount > 0) {
            item {
                Surface(
                    onClick = onNavigateErp,
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Rounded.WarningAmber, null, tint = LedgerOut)
                        Column(Modifier.weight(1f)) {
                            Text(s.msmeAlertTitle, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onErrorContainer)
                            Text("${summary.msmeOverdueCount} vendor(s) • ${formatInr(summary.msmeOverdueAmount)} pending", style = MaterialTheme.typography.bodySmall, color = LedgerOut)
                        }
                        Text("Check", style = MaterialTheme.typography.labelLarge, color = LedgerOut)
                    }
                }
            }
        }

        // Summary 2x2 Metrics
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MetricTile(s.receivables, formatInr(summary.totalReceivable), Icons.AutoMirrored.Rounded.TrendingUp, LedgerIn, onNavigateParties, Modifier.weight(1f))
                    MetricTile(s.payables, formatInr(summary.totalPayable), Icons.AutoMirrored.Rounded.TrendingDown, LedgerOut, onNavigateParties, Modifier.weight(1f))
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MetricTile(s.stockValue, formatInr(summary.totalStockValue), Icons.Rounded.Inventory2, ForestTeal, onNavigateStock, Modifier.weight(1f))
                    MetricTile(s.cashBank, formatInr(summary.cashInHand + summary.upiCollected + summary.bankCollected), Icons.Rounded.AccountBalance, LedgerBlue, onNavigateErp, Modifier.weight(1f))
                }
            }
        }

        // Voice AI Quick Callout
        item {
            Surface(
                onClick = onOpenVoiceAi,
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, SaffronAmber.copy(alpha = 0.35f), RoundedCornerShape(18.dp))
                    .testTag("dashboard_voice_card")
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.size(38.dp).clip(CircleShape).background(SaffronAmber), contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Mic, null, tint = Color.White, modifier = Modifier.size(20.dp))
                        }
                        Column(Modifier.weight(1f)) {
                            Text(s.speakToRecord, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSecondaryContainer)
                            Text("Hindi • Hinglish • English • Live balances", style = MaterialTheme.typography.labelSmall)
                        }
                        Icon(Icons.Rounded.AutoAwesome, null, tint = SaffronAmber, modifier = Modifier.size(18.dp))
                    }
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Aaj ki total sale kitni hai?", "Suresh se 2500 UPI aaya", "Bijli ka bill 1200 cash diya").forEach { chip ->
                            Surface(onClick = { onTryPrompt(chip) }, shape = RoundedCornerShape(999.dp), color = MaterialTheme.colorScheme.surface) {
                                Text(chip, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp))
                            }
                        }
                    }
                }
            }
        }

        // Mode Balances Strip
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth().border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
            ) {
                Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ModeMini("Cash", formatInr(summary.cashInHand), Icons.Rounded.Payments, ForestTeal, Modifier.weight(1f))
                    ModeMini("UPI", formatInr(summary.upiCollected), Icons.Rounded.QrCode2, LedgerBlue, Modifier.weight(1f))
                    ModeMini("Udhaar", formatInr(summary.creditSales), Icons.Rounded.CreditCard, LedgerAmber, Modifier.weight(1f))
                }
            }
        }

        // Recent Transactions
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(s.recentTransactions, style = MaterialTheme.typography.titleLarge)
                TextButton(onClick = onNavigateLedger) { Text(s.seeAll) }
            }
        }

        when (txState) {
            DataUiState.Loading -> item { Box(Modifier.fillMaxWidth().padding(28.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() } }
            is DataUiState.Error -> item { Text(txState.message, color = MaterialTheme.colorScheme.error) }
            is DataUiState.Success -> {
                val recent = txState.data.take(6)
                if (recent.isEmpty()) {
                    item {
                        EmptyStatePanel(
                            icon = Icons.Rounded.Mic,
                            title = "Your ledger is ready",
                            subtitle = "Tap BillSetu AI below, scan a bill with AI OCR, or hit + New Sale above.",
                            actionLabel = "Open Voice AI",
                            onAction = onOpenVoiceAi
                        )
                    }
                } else {
                    items(recent, key = { it.id }) { tx ->
                        TransactionRowCard(
                            tx = tx,
                            onClick = { onOpenInvoice(tx) },
                            onDelete = { onDeleteTx(tx) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroMiniStat(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier.clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = 0.13f)).padding(horizontal = 10.dp, vertical = 7.dp)) {
        Text(label, fontSize = 10.5.sp, color = Color.White.copy(alpha = 0.78f), maxLines = 1)
        Text(value, style = AmountSmallStyle, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun QuickActionPill(label: String, icon: ImageVector, tint: Color, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(18.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun MetricTile(label: String, amount: String, icon: ImageVector, tint: Color, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp)),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Icon(icon, null, tint = tint, modifier = Modifier.size(16.dp))
                Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text(amount, style = AmountMediumStyle, color = tint, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun ModeMini(label: String, value: String, icon: ImageVector, tint: Color, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(17.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = AmountSmallStyle, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
