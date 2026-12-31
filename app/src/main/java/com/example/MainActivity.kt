package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.ai.BillSetuAiService
import com.example.auth.signOutUser
import com.example.data.FirestoreBillSetuStore
import com.example.data.InMemoryBillSetuStore
import com.example.data.firebase.BillSetuRepository
import com.example.data.firebase.configureAppCheck
import com.example.data.model.DocType
import com.example.data.model.TxType
import com.example.data.model.stringsFor
import com.example.ui.components.BillSetuAssistantOverlay
import com.example.ui.components.BillSetuFloatingFab
import com.example.ui.components.InvoicePreviewDialog
import com.example.ui.components.OcrBillScannerDialog
import com.example.ui.components.QuickVoucherDialog
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.ErpHubScreen
import com.example.ui.screens.InventoryScreen
import com.example.ui.screens.PartiesScreen
import com.example.ui.screens.TransactionsScreen
import com.example.ui.theme.BillSetuTheme
import com.example.viewmodel.BillSetuViewModel
import com.example.viewmodel.QuickVoucherRequest
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth

private enum class AppTab(
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    HOME(Icons.Rounded.Dashboard, Icons.Outlined.Dashboard),
    PARTIES(Icons.Rounded.Groups, Icons.Outlined.Groups),
    STOCK(Icons.Rounded.Inventory2, Icons.Outlined.Inventory2),
    LEDGER(Icons.Rounded.ReceiptLong, Icons.Outlined.ReceiptLong),
    ERP(Icons.Rounded.Analytics, Icons.Outlined.Analytics)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)
        enableEdgeToEdge()
        setContent {
            BillSetuTheme {
                BillSetuRoot()
            }
        }
    }
}

@Composable
private fun BillSetuRoot() {
    val context = LocalContext.current
    val firebaseReady = remember(context) { FirebaseApp.getApps(context).isNotEmpty() }
    var currentUser by remember {
        mutableStateOf(if (firebaseReady) Firebase.auth.currentUser else null)
    }
    var isLocalTestMode by remember { mutableStateOf(!firebaseReady) }

    DisposableEffect(firebaseReady) {
        if (!firebaseReady) {
            onDispose { }
        } else {
            val listener = FirebaseAuth.AuthStateListener { auth ->
                currentUser = auth.currentUser
                if (auth.currentUser != null) isLocalTestMode = false
            }
            Firebase.auth.addAuthStateListener(listener)
            onDispose { Firebase.auth.removeAuthStateListener(listener) }
        }
    }

    when {
        currentUser != null -> {
            val uid = currentUser!!.uid
            val email = currentUser!!.email.orEmpty()
            key("cloud_$uid") {
                BillSetuWorkspace(
                    uid = uid,
                    userEmail = email,
                    isTestMode = false,
                    onExitTestMode = {}
                )
            }
        }
        isLocalTestMode -> {
            key("local_test") {
                BillSetuWorkspace(
                    uid = "local-test",
                    userEmail = "Local Test Mode",
                    isTestMode = true,
                    onExitTestMode = {
                        if (firebaseReady) isLocalTestMode = false
                    }
                )
            }
        }
        else -> {
            AuthScreen(
                onAuthSuccess = {
                    isLocalTestMode = false
                    if (firebaseReady) currentUser = Firebase.auth.currentUser
                },
                onEnterTestMode = { isLocalTestMode = true }
            )
        }
    }
}

@Composable
private fun BillSetuWorkspace(
    uid: String,
    userEmail: String,
    isTestMode: Boolean,
    onExitTestMode: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: BillSetuViewModel = viewModel(
        key = if (isTestMode) "local_test_vm" else "cloud_vm_$uid",
        factory = viewModelFactory {
            initializer {
                val store = if (isTestMode) {
                    InMemoryBillSetuStore()
                } else {
                    FirestoreBillSetuStore(BillSetuRepository(context))
                }
                BillSetuViewModel(uid, store, BillSetuAiService())
            }
        }
    )

    val partiesState by viewModel.partiesState.collectAsStateWithLifecycle()
    val itemsState by viewModel.itemsState.collectAsStateWithLifecycle()
    val txState by viewModel.transactionsState.collectAsStateWithLifecycle()
    val godownsState by viewModel.godownsState.collectAsStateWithLifecycle()
    val staffState by viewModel.staffState.collectAsStateWithLifecycle()
    val auditLogsState by viewModel.auditLogsState.collectAsStateWithLifecycle()
    val summary by viewModel.summaryState.collectAsStateWithLifecycle()
    val gstSummary by viewModel.gstSummaryState.collectAsStateWithLifecycle()
    val profitLoss by viewModel.profitLossState.collectAsStateWithLifecycle()
    val ageingRows by viewModel.ageingState.collectAsStateWithLifecycle()
    val reconRows by viewModel.reconRows.collectAsStateWithLifecycle()

    val appMode by viewModel.appMode.collectAsStateWithLifecycle()
    val language by viewModel.language.collectAsStateWithLifecycle()
    val verticalPreset by viewModel.verticalPreset.collectAsStateWithLifecycle()
    val featureFlags by viewModel.featureFlags.collectAsStateWithLifecycle()
    val activeRole by viewModel.activeRole.collectAsStateWithLifecycle()
    val businessProfile by viewModel.businessProfile.collectAsStateWithLifecycle()

    val isAssistantOpen by viewModel.isAssistantOpen.collectAsStateWithLifecycle()
    val voiceLocale by viewModel.voiceLocale.collectAsStateWithLifecycle()
    val aiLoading by viewModel.aiLoading.collectAsStateWithLifecycle()
    val chatMessages by viewModel.chatMessages.collectAsStateWithLifecycle()
    val editingDraft by viewModel.editingDraft.collectAsStateWithLifecycle()
    val selectedInvoiceTx by viewModel.selectedInvoiceTx.collectAsStateWithLifecycle()
    val quickVoucher by viewModel.quickVoucherRequest.collectAsStateWithLifecycle()
    val showOcr by viewModel.showOcrScanner.collectAsStateWithLifecycle()
    val ocrLoading by viewModel.ocrLoading.collectAsStateWithLifecycle()
    val ocrDraft by viewModel.ocrDraft.collectAsStateWithLifecycle()
    val ocrError by viewModel.ocrError.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()

    val strings = stringsFor(language)
    val snackbarHostState = remember { SnackbarHostState() }
    var activeTab by remember { mutableStateOf(AppTab.HOME) }

    fun tabLabel(tab: AppTab) = when (tab) {
        AppTab.HOME -> strings.navHome
        AppTab.PARTIES -> strings.navParties
        AppTab.STOCK -> strings.navStock
        AppTab.LEDGER -> strings.navLedger
        AppTab.ERP -> strings.navErp
    }

    LaunchedEffect(snackbarMessage) {
        snackbarMessage?.let { snackbarHostState.showSnackbar(it); viewModel.clearSnackbar() }
    }

    BackHandler(enabled = isAssistantOpen || activeTab != AppTab.HOME) {
        if (isAssistantOpen) viewModel.setAssistantOpen(false) else activeTab = AppTab.HOME
    }

    // Tally-style hardware keyboard shortcuts for Accountant Mode / tablets / Chromebooks
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .onPreviewKeyEvent { ev ->
                if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when {
                    ev.key == Key.F4 -> { viewModel.openQuickVoucher(QuickVoucherRequest(TxType.PAYMENT_OUT, DocType.CONTRA, "F4 Contra")); true }
                    ev.key == Key.F5 -> { viewModel.openQuickVoucher(QuickVoucherRequest(TxType.PAYMENT_OUT, DocType.INVOICE, "F5 Payment")); true }
                    ev.key == Key.F6 -> { viewModel.openQuickVoucher(QuickVoucherRequest(TxType.PAYMENT_IN, DocType.INVOICE, "F6 Receipt")); true }
                    ev.key == Key.F7 -> { viewModel.openQuickVoucher(QuickVoucherRequest(TxType.EXPENSE, DocType.JOURNAL, "F7 Journal")); true }
                    ev.key == Key.F8 -> { viewModel.openQuickVoucher(QuickVoucherRequest(TxType.SALE, DocType.INVOICE, "F8 Sales Invoice")); true }
                    ev.key == Key.F9 -> { viewModel.openQuickVoucher(QuickVoucherRequest(TxType.PURCHASE, DocType.INVOICE, "F9 Purchase")); true }
                    ev.isAltPressed && ev.key == Key.C -> { viewModel.openQuickVoucher(QuickVoucherRequest(TxType.SALE, DocType.INVOICE, "Quick Create")); true }
                    ev.key == Key.Escape && isAssistantOpen -> { viewModel.setAssistantOpen(false); true }
                    else -> false
                }
            }
    ) {
        val isExpanded = maxWidth >= 840.dp

        Box(Modifier.fillMaxSize()) {
            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                bottomBar = {
                    if (!isExpanded) {
                        NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                            AppTab.entries.forEach { tab ->
                                val selected = activeTab == tab
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { activeTab = tab },
                                    icon = { Icon(if (selected) tab.selectedIcon else tab.unselectedIcon, tabLabel(tab)) },
                                    label = { Text(tabLabel(tab)) }
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(Modifier.fillMaxSize().padding(innerPadding)) {
                    if (isExpanded) {
                        NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                            AppTab.entries.forEach { tab ->
                                val selected = activeTab == tab
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { activeTab = tab },
                                    icon = { Icon(if (selected) tab.selectedIcon else tab.unselectedIcon, tabLabel(tab)) },
                                    label = { Text(tabLabel(tab)) }
                                )
                            }
                        }
                    }

                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                        Box(Modifier.fillMaxSize().widthIn(max = 780.dp)) {
                            when (activeTab) {
                                AppTab.HOME -> DashboardScreen(
                                    userEmail = userEmail,
                                    appMode = appMode,
                                    language = language,
                                    summary = summary,
                                    txState = txState,
                                    onToggleMode = { viewModel.toggleAppMode() },
                                    onToggleLanguage = { viewModel.toggleLanguage() },
                                    onOpenVoiceAi = { viewModel.setAssistantOpen(true) },
                                    onOpenOcrScanner = { viewModel.openOcrScanner(true) },
                                    onQuickVoucher = { ty, dt, title -> viewModel.openQuickVoucher(QuickVoucherRequest(ty, dt, title)) },
                                    onTryPrompt = { p -> viewModel.setAssistantOpen(true); viewModel.sendAiMessage(p, false) },
                                    onOpenInvoice = { viewModel.openInvoicePreview(it) },
                                    onNavigateLedger = { activeTab = AppTab.LEDGER },
                                    onNavigateStock = { activeTab = AppTab.STOCK },
                                    onNavigateParties = { activeTab = AppTab.PARTIES },
                                    onNavigateErp = { activeTab = AppTab.ERP },
                                    onSignOut = {
                                        if (isTestMode) onExitTestMode() else signOutUser(credentialManager, scope)
                                    },
                                    onDeleteTx = { viewModel.deleteTransaction(it) },
                                    isTestMode = isTestMode
                                )
                                AppTab.PARTIES -> PartiesScreen(
                                    partiesState = partiesState,
                                    txState = txState,
                                    onAddParty = { n, t, p, gst, msme, bal, cb -> viewModel.addParty(n, t, p, gst, msme, bal, cb) },
                                    onDeleteParty = { viewModel.deleteParty(it) }
                                )
                                AppTab.STOCK -> InventoryScreen(
                                    itemsState = itemsState,
                                    summary = summary,
                                    featureFlags = featureFlags,
                                    onAddItem = { n, u, sp, bp, qty, al, hsn, gst, mrp, bat, exp, ser, cb ->
                                        viewModel.addItem(n, u, sp, bp, qty, al, hsn, gst, mrp, bat, exp, ser, "", cb)
                                    },
                                    onAdjustStock = { id, delta -> viewModel.adjustItemStock(id, delta) },
                                    onDeleteItem = { viewModel.deleteItem(it) }
                                )
                                AppTab.LEDGER -> TransactionsScreen(
                                    txState = txState,
                                    onOpenQuickVoucher = { viewModel.openQuickVoucher(QuickVoucherRequest(TxType.SALE, DocType.INVOICE, "New GST Entry")) },
                                    onOpenInvoice = { viewModel.openInvoicePreview(it) },
                                    onDeleteTx = { viewModel.deleteTransaction(it) }
                                )
                                AppTab.ERP -> ErpHubScreen(
                                    gstSummary = gstSummary,
                                    profitLoss = profitLoss,
                                    ageingRows = ageingRows,
                                    reconRows = reconRows,
                                    godownsState = godownsState,
                                    staffState = staffState,
                                    auditLogsState = auditLogsState,
                                    verticalPreset = verticalPreset,
                                    featureFlags = featureFlags,
                                    activeRole = activeRole,
                                    businessProfile = businessProfile,
                                    onExportGstJson = { viewModel.buildGstReturnJson() },
                                    onOpenOcrScanner = { viewModel.openOcrScanner(true) },
                                    onReconcileCsv = { csv, mode -> viewModel.reconcileCsvText(csv, mode) },
                                    onAddGodown = { n, l, m, cb -> viewModel.addGodown(n, l, m, cb) },
                                    onAddStaff = { n, r, s, p, cb -> viewModel.addStaff(n, r, s, p, cb) },
                                    onUpdateAttendance = { id, d -> viewModel.updateStaffAttendance(id, d) },
                                    onSelectVertical = { viewModel.selectVertical(it) },
                                    onUpdateFlags = { viewModel.updateFeatureFlags(it) },
                                    onSelectRole = { viewModel.setActiveRole(it) },
                                    onUpdateProfile = { viewModel.updateBusinessProfile(it) }
                                )
                            }
                        }

                        if (!isAssistantOpen) {
                            BillSetuFloatingFab(
                                onClick = { viewModel.setAssistantOpen(true) },
                                modifier = Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = 16.dp)
                            )
                        }
                    }
                }
            }

            BillSetuAssistantOverlay(
                visible = isAssistantOpen,
                messages = chatMessages,
                isLoading = aiLoading,
                voiceLocale = voiceLocale,
                editingDraft = editingDraft,
                onDismiss = { viewModel.setAssistantOpen(false) },
                onToggleLocale = { viewModel.toggleVoiceLocale() },
                onClearChat = { viewModel.clearChat() },
                onSendMessage = { txt, voice -> viewModel.sendAiMessage(txt, voice) },
                onConfirmDraft = { viewModel.confirmAndSaveDraft(it) },
                onEditDraft = { viewModel.startEditingDraft(it) },
                onCancelDraft = { viewModel.cancelDraft(it) },
                onSaveEditedDraft = { viewModel.applyEditedDraft(it) },
                onDismissEditDraft = { viewModel.dismissEditDraft() }
            )

            selectedInvoiceTx?.let { tx ->
                InvoicePreviewDialog(
                    tx = tx,
                    business = businessProfile,
                    eWayJson = viewModel.buildEWayJson(tx),
                    onDismiss = { viewModel.openInvoicePreview(null) },
                    onConvertQuote = { viewModel.convertQuoteToInvoice(tx) }
                )
            }

            if (showOcr) {
                OcrBillScannerDialog(
                    isLoading = ocrLoading,
                    draft = ocrDraft,
                    errorMessage = ocrError,
                    onScanBitmap = { viewModel.scanBillBitmap(it) },
                    onSavePurchase = { d, mode -> viewModel.saveOcrPurchase(d, mode) },
                    onDismiss = { viewModel.openOcrScanner(false) }
                )
            }

            quickVoucher?.let { req ->
                QuickVoucherDialog(
                    initialTitle = req.title,
                    initialTxType = req.txType,
                    initialDocType = req.docType,
                    defaultGstRate = verticalPreset.defaultGstRate,
                    onDismiss = { viewModel.openQuickVoucher(null) },
                    onSave = { ty, dt, p, gstin, i, hsn, q, r, u, gRate, inter, tot, m, n ->
                        viewModel.addManualTransaction(ty, dt, p, gstin, i, hsn, q, r, u, gRate, inter, tot, m, n) { ok ->
                            if (ok) viewModel.openQuickVoucher(null)
                        }
                    }
                )
            }
        }
    }
}
