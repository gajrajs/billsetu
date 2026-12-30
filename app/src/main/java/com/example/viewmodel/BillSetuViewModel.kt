package com.example.viewmodel

import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.BillSetuAiResponse
import com.example.ai.BillSetuAiService
import com.example.data.BillSetuStore
import com.example.data.model.AgeingRow
import com.example.data.model.AiTransactionDraft
import com.example.data.model.AppLanguage
import com.example.data.model.AppMode
import com.example.data.model.AuditLogEntry
import com.example.data.model.BusinessProfile
import com.example.data.model.BusinessVertical
import com.example.data.model.ChatMessage
import com.example.data.model.ComplianceRules
import com.example.data.model.DashboardSummary
import com.example.data.model.DataUiState
import com.example.data.model.DocType
import com.example.data.model.DraftStatus
import com.example.data.model.FeatureFlags
import com.example.data.model.Godown
import com.example.data.model.GstSummary
import com.example.data.model.InventoryItem
import com.example.data.model.LedgerTransaction
import com.example.data.model.OcrBillDraft
import com.example.data.model.Party
import com.example.data.model.PartyType
import com.example.data.model.PaymentMode
import com.example.data.model.ProfitLossSummary
import com.example.data.model.ReconciliationRow
import com.example.data.model.ReconciliationStatus
import com.example.data.model.StaffMember
import com.example.data.model.TxSource
import com.example.data.model.TxType
import com.example.data.model.UserRole
import com.example.data.model.VoiceLocale
import com.example.data.model.daysSinceIsoDate
import com.example.data.model.formatInr
import com.example.data.model.todayIsoDate
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import kotlin.math.abs

private const val TAG = "BillSetuViewModel"

data class QuickVoucherRequest(
    val txType: TxType = TxType.SALE,
    val docType: DocType = DocType.INVOICE,
    val title: String = "New Sale Voucher"
)

class BillSetuViewModel(
    private val uid: String,
    private val repository: BillSetuStore,
    private val aiService: BillSetuAiService
) : ViewModel() {

    private fun <T> Flow<List<T>>.asUiState(errorFallback: String): StateFlow<DataUiState<List<T>>> =
        this.map<List<T>, DataUiState<List<T>>> { DataUiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                emit(DataUiState.Error((firestoreError ?: error).message ?: errorFallback))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), DataUiState.Loading)

    val partiesState = repository.observeParties(uid).asUiState("Failed to load parties.")
    val itemsState = repository.observeItems(uid).asUiState("Failed to load stock items.")
    val transactionsState = repository.observeTransactions(uid).asUiState("Failed to load ledger.")
    val godownsState = repository.observeGodowns(uid).asUiState("Failed to load godowns.")
    val staffState = repository.observeStaff(uid).asUiState("Failed to load payroll roster.")
    val auditLogsState = repository.observeAuditLogs(uid).asUiState("Failed to load audit log.")

    val summaryState: StateFlow<DashboardSummary> = combine(
        partiesState, itemsState, transactionsState
    ) { pUi, iUi, tUi ->
        val parties = (pUi as? DataUiState.Success)?.data.orEmpty()
        val items = (iUi as? DataUiState.Success)?.data.orEmpty()
        val txs = (tUi as? DataUiState.Success)?.data.orEmpty()
        computeSummary(parties, items, txs)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), DashboardSummary())

    val gstSummaryState: StateFlow<GstSummary> = transactionsState.map { ui ->
        computeGstSummary((ui as? DataUiState.Success)?.data.orEmpty())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), GstSummary())

    val profitLossState: StateFlow<ProfitLossSummary> = transactionsState.map { ui ->
        computeProfitLoss((ui as? DataUiState.Success)?.data.orEmpty())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), ProfitLossSummary())

    val ageingState: StateFlow<List<AgeingRow>> = combine(partiesState, transactionsState) { pUi, tUi ->
        computeAgeing(
            (pUi as? DataUiState.Success)?.data.orEmpty(),
            (tUi as? DataUiState.Success)?.data.orEmpty()
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    // --- Architectural Dual-Mode / i18n / Preset / RBAC State ---
    private val _appMode = MutableStateFlow(AppMode.SIMPLE)
    val appMode: StateFlow<AppMode> = _appMode.asStateFlow()

    private val _language = MutableStateFlow(AppLanguage.EN)
    val language: StateFlow<AppLanguage> = _language.asStateFlow()

    private val _verticalPreset = MutableStateFlow(BusinessVertical.GENERAL_RETAIL)
    val verticalPreset: StateFlow<BusinessVertical> = _verticalPreset.asStateFlow()

    private val _featureFlags = MutableStateFlow(FeatureFlags())
    val featureFlags: StateFlow<FeatureFlags> = _featureFlags.asStateFlow()

    private val _activeRole = MutableStateFlow(UserRole.OWNER)
    val activeRole: StateFlow<UserRole> = _activeRole.asStateFlow()

    private val _businessProfile = MutableStateFlow(BusinessProfile())
    val businessProfile: StateFlow<BusinessProfile> = _businessProfile.asStateFlow()

    // --- AI Voice Assistant State ---
    private val _isAssistantOpen = MutableStateFlow(false)
    val isAssistantOpen: StateFlow<Boolean> = _isAssistantOpen.asStateFlow()

    private val _voiceLocale = MutableStateFlow(VoiceLocale.EN_IN)
    val voiceLocale: StateFlow<VoiceLocale> = _voiceLocale.asStateFlow()

    private val _aiLoading = MutableStateFlow(false)
    val aiLoading: StateFlow<Boolean> = _aiLoading.asStateFlow()

    private val _chatMessages = MutableStateFlow(listOf(welcomeMessage()))
    val chatMessages: StateFlow<List<ChatMessage>> = _chatMessages.asStateFlow()

    private val _editingDraft = MutableStateFlow<AiTransactionDraft?>(null)
    val editingDraft: StateFlow<AiTransactionDraft?> = _editingDraft.asStateFlow()

    // --- Modal / Sheet State ---
    private val _selectedInvoiceTx = MutableStateFlow<LedgerTransaction?>(null)
    val selectedInvoiceTx: StateFlow<LedgerTransaction?> = _selectedInvoiceTx.asStateFlow()

    private val _quickVoucherRequest = MutableStateFlow<QuickVoucherRequest?>(null)
    val quickVoucherRequest: StateFlow<QuickVoucherRequest?> = _quickVoucherRequest.asStateFlow()

    private val _showOcrScanner = MutableStateFlow(false)
    val showOcrScanner: StateFlow<Boolean> = _showOcrScanner.asStateFlow()

    private val _ocrLoading = MutableStateFlow(false)
    val ocrLoading: StateFlow<Boolean> = _ocrLoading.asStateFlow()

    private val _ocrDraft = MutableStateFlow<OcrBillDraft?>(null)
    val ocrDraft: StateFlow<OcrBillDraft?> = _ocrDraft.asStateFlow()

    private val _ocrError = MutableStateFlow<String?>(null)
    val ocrError: StateFlow<String?> = _ocrError.asStateFlow()

    private val _reconRows = MutableStateFlow<List<ReconciliationRow>>(emptyList())
    val reconRows: StateFlow<List<ReconciliationRow>> = _reconRows.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private fun welcomeMessage() = ChatMessage(
        fromUser = false,
        text = "Namaste! I'm BillSetu AI. Speak or type any sale, purchase, payment, expense, GST question, or balance query in Hindi, Hinglish, or English — I'll always show a Confirmation Card before saving."
    )

    // --- Mode, Language, Preset & RBAC toggles ---
    fun toggleAppMode() {
        _appMode.value = if (_appMode.value == AppMode.SIMPLE) AppMode.ACCOUNTANT else AppMode.SIMPLE
        _snackbarMessage.value = "Switched to ${_appMode.value.labelEn} Mode"
    }

    fun toggleLanguage() {
        _language.value = if (_language.value == AppLanguage.EN) AppLanguage.HI else AppLanguage.EN
    }

    fun selectVertical(vertical: BusinessVertical) {
        _verticalPreset.value = vertical
        _featureFlags.value = _featureFlags.value.copy(
            enableBatchExpiry = vertical.enableBatchExpiry,
            enableSerialImei = vertical.enableSerialImei
        )
        _snackbarMessage.value = "Preset applied: ${vertical.title}"
    }

    fun updateFeatureFlags(flags: FeatureFlags) {
        _featureFlags.value = flags
    }

    fun setActiveRole(role: UserRole) {
        _activeRole.value = role
        _snackbarMessage.value = "Active role: ${role.title}"
    }

    fun updateBusinessProfile(profile: BusinessProfile) {
        _businessProfile.value = profile
        _snackbarMessage.value = "Business profile updated."
    }

    fun setAssistantOpen(open: Boolean) { _isAssistantOpen.value = open }
    fun toggleVoiceLocale() {
        _voiceLocale.value = if (_voiceLocale.value == VoiceLocale.EN_IN) VoiceLocale.HI_IN else VoiceLocale.EN_IN
    }
    fun clearChat() { _chatMessages.value = listOf(welcomeMessage()) }
    fun clearSnackbar() { _snackbarMessage.value = null }
    fun openInvoicePreview(tx: LedgerTransaction?) { _selectedInvoiceTx.value = tx }
    fun openQuickVoucher(req: QuickVoucherRequest?) { _quickVoucherRequest.value = req }
    fun openOcrScanner(open: Boolean) {
        _showOcrScanner.value = open
        if (!open) { _ocrDraft.value = null; _ocrError.value = null; _ocrLoading.value = false }
    }

    // --- Voice & Text AI ---
    fun sendAiMessage(rawText: String, fromVoice: Boolean) {
        val text = rawText.trim()
        if (text.isEmpty() || _aiLoading.value) return
        val source = if (fromVoice) TxSource.VOICE_AI else TxSource.TEXT_AI
        _chatMessages.value = _chatMessages.value + ChatMessage(fromUser = true, text = text, isVoiceInput = fromVoice)
        _aiLoading.value = true

        val parties = (partiesState.value as? DataUiState.Success)?.data.orEmpty()
        val items = (itemsState.value as? DataUiState.Success)?.data.orEmpty()
        val txs = (transactionsState.value as? DataUiState.Success)?.data.orEmpty()

        viewModelScope.launch {
            try {
                when (val response = aiService.analyzeMessage(text, source, parties, items, txs, summaryState.value)) {
                    is BillSetuAiResponse.TransactionProposal -> {
                        _chatMessages.value = _chatMessages.value + ChatMessage(
                            fromUser = false, text = response.assistantReply, draft = response.draft
                        )
                    }
                    is BillSetuAiResponse.AnswerReply -> {
                        _chatMessages.value = _chatMessages.value + ChatMessage(
                            fromUser = false, text = response.assistantReply
                        )
                    }
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI request timed out", e)
                _chatMessages.value = _chatMessages.value + ChatMessage(
                    fromUser = false, text = "AI request timed out. Please try again.", isError = true
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI analysis failed", e)
                _chatMessages.value = _chatMessages.value + ChatMessage(
                    fromUser = false, text = e.localizedMessage ?: "Couldn't process request.", isError = true
                )
            } finally {
                _aiLoading.value = false
            }
        }
    }

    // --- Gemini Vision OCR Bill Scanner ---
    fun scanBillBitmap(bitmap: Bitmap) {
        _ocrLoading.value = true
        _ocrError.value = null
        viewModelScope.launch {
            try {
                val parsed = aiService.scanBillImage(bitmap)
                _ocrDraft.value = parsed
            } catch (e: TimeoutCancellationException) {
                _ocrError.value = "Bill scanning timed out. Please retry with a clearer photo."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "OCR failed", e)
                _ocrError.value = e.localizedMessage ?: "Could not scan bill image."
            } finally {
                _ocrLoading.value = false
            }
        }
    }

    fun saveOcrPurchase(draft: OcrBillDraft, paymentMode: PaymentMode) {
        val total = draft.totalAmount.coerceAtLeast(draft.taxableAmount)
        if (total <= 0.0) {
            _ocrError.value = "Please enter a valid grand total amount."
            return
        }
        val aiDraft = AiTransactionDraft(
            txType = TxType.PURCHASE,
            docType = DocType.INVOICE,
            invoiceNo = draft.invoiceNo,
            partyName = draft.supplierName,
            partyGstin = draft.supplierGstin,
            itemName = draft.itemSummary,
            hsnCode = draft.hsnCode,
            quantity = draft.quantity,
            rate = draft.rate,
            unit = "pcs",
            gstRate = draft.gstRate,
            totalAmount = total,
            paymentMode = paymentMode,
            txDate = draft.invoiceDate,
            notes = draft.notes.ifBlank { "Scanned via Gemini Vision OCR" },
            source = TxSource.OCR_AI
        )
        val parties = (partiesState.value as? DataUiState.Success)?.data.orEmpty()
        val items = (itemsState.value as? DataUiState.Success)?.data.orEmpty()
        viewModelScope.launch {
            repository.commitTransactionDraft(aiDraft, parties, items, _activeRole.value).fold(
                onSuccess = {
                    _snackbarMessage.value = "Purchase bill saved: ${formatInr(total)}"
                    openOcrScanner(false)
                },
                onFailure = { _ocrError.value = it.localizedMessage ?: "Failed to save scanned bill." }
            )
        }
    }

    // --- Draft Editing / Saving ---
    fun startEditingDraft(draft: AiTransactionDraft) { _editingDraft.value = draft }
    fun dismissEditDraft() { _editingDraft.value = null }

    fun applyEditedDraft(updated: AiTransactionDraft) {
        val parties = (partiesState.value as? DataUiState.Success)?.data.orEmpty()
        val items = (itemsState.value as? DataUiState.Success)?.data.orEmpty()
        val mp = parties.firstOrNull { it.nameLower == updated.partyName.trim().lowercase(Locale.ROOT) }
        val mi = items.firstOrNull { it.nameLower == updated.itemName.trim().lowercase(Locale.ROOT) }
        val recomputed = updated.copy(
            partyName = mp?.name ?: updated.partyName.trim(),
            matchedPartyId = mp?.id,
            partyWillAutoCreate = updated.partyName.trim().isNotEmpty() && mp == null,
            itemName = mi?.name ?: updated.itemName.trim(),
            matchedItemId = mi?.id,
            itemWillAutoCreate = updated.itemName.trim().isNotEmpty() && mi == null &&
                (updated.txType == TxType.SALE || updated.txType == TxType.PURCHASE),
            unit = mi?.unit ?: updated.unit.ifBlank { "pcs" },
            errorMessage = null
        )
        updateDraftInChat(recomputed.id) { recomputed }
        _editingDraft.value = null
    }

    fun cancelDraft(draftId: String) {
        updateDraftInChat(draftId) { it.copy(status = DraftStatus.CANCELLED, errorMessage = null) }
    }

    fun confirmAndSaveDraft(draftId: String) {
        val draft = _chatMessages.value.firstOrNull { it.draft?.id == draftId }?.draft ?: return
        if (draft.status == DraftStatus.SAVING || draft.status == DraftStatus.SAVED) return
        updateDraftInChat(draftId) { it.copy(status = DraftStatus.SAVING, errorMessage = null) }
        val parties = (partiesState.value as? DataUiState.Success)?.data.orEmpty()
        val items = (itemsState.value as? DataUiState.Success)?.data.orEmpty()

        viewModelScope.launch {
            repository.commitTransactionDraft(draft, parties, items, _activeRole.value).fold(
                onSuccess = {
                    updateDraftInChat(draftId) { it.copy(status = DraftStatus.SAVED, errorMessage = null) }
                    _chatMessages.value = _chatMessages.value + ChatMessage(
                        fromUser = false,
                        text = "Saved ${draft.txType.label} of ${formatInr(draft.totalAmount)}. Dashboard, GST, ledger & stock are updated."
                    )
                    _snackbarMessage.value = "${draft.txType.label} saved: ${formatInr(draft.totalAmount)}"
                },
                onFailure = { err ->
                    updateDraftInChat(draftId) { it.copy(status = DraftStatus.PENDING, errorMessage = err.localizedMessage) }
                    _snackbarMessage.value = err.localizedMessage ?: "Failed to save transaction."
                }
            )
        }
    }

    private fun updateDraftInChat(draftId: String, transform: (AiTransactionDraft) -> AiTransactionDraft) {
        _chatMessages.value = _chatMessages.value.map { msg ->
            if (msg.draft?.id == draftId) msg.copy(draft = transform(msg.draft)) else msg
        }
    }

    // --- Manual CRUD & ERP Actions ---
    fun addParty(name: String, type: PartyType, phone: String, gstin: String, msme: Boolean, opening: Double, onDone: (Boolean) -> Unit) {
        viewModelScope.launch {
            repository.addParty(name, type, phone, gstin, msme, opening, _activeRole.value).fold(
                onSuccess = { _snackbarMessage.value = "Party \"$name\" added."; onDone(true) },
                onFailure = { _snackbarMessage.value = it.localizedMessage ?: "Could not add party."; onDone(false) }
            )
        }
    }

    fun deleteParty(party: Party) {
        if (!_activeRole.value.canDelete) {
            _snackbarMessage.value = "Permission denied for role ${_activeRole.value.title}."
            return
        }
        viewModelScope.launch {
            repository.deleteParty(party.id, party.name, _activeRole.value).fold(
                onSuccess = { _snackbarMessage.value = "Party removed." },
                onFailure = { _snackbarMessage.value = it.localizedMessage ?: "Could not remove party." }
            )
        }
    }

    fun addItem(
        name: String, unit: String, salePrice: Double, purchasePrice: Double,
        stockQty: Double, lowStockAlert: Double, hsn: String, gstRate: Double,
        mrp: Double, batchNo: String, expiryDate: String, serialNo: String,
        godownId: String, onDone: (Boolean) -> Unit
    ) {
        viewModelScope.launch {
            repository.addItem(
                name, unit, salePrice, purchasePrice, stockQty, lowStockAlert,
                hsn, gstRate, mrp, batchNo, expiryDate, serialNo, godownId, _activeRole.value
            ).fold(
                onSuccess = { _snackbarMessage.value = "Item \"$name\" added."; onDone(true) },
                onFailure = { _snackbarMessage.value = it.localizedMessage ?: "Could not add item."; onDone(false) }
            )
        }
    }

    fun adjustItemStock(itemId: String, delta: Double) {
        viewModelScope.launch {
            repository.adjustItemStock(itemId, delta).onFailure {
                _snackbarMessage.value = it.localizedMessage ?: "Could not update stock."
            }
        }
    }

    fun deleteItem(item: InventoryItem) {
        if (!_activeRole.value.canDelete) {
            _snackbarMessage.value = "Permission denied for role ${_activeRole.value.title}."
            return
        }
        viewModelScope.launch {
            repository.deleteItem(item.id, item.name, _activeRole.value).fold(
                onSuccess = { _snackbarMessage.value = "Item deleted." },
                onFailure = { _snackbarMessage.value = it.localizedMessage ?: "Could not delete item." }
            )
        }
    }

    fun addGodown(name: String, location: String, manager: String, onDone: (Boolean) -> Unit) {
        viewModelScope.launch {
            repository.addGodown(name, location, manager, _activeRole.value).fold(
                onSuccess = { _snackbarMessage.value = "Godown \"$name\" created."; onDone(true) },
                onFailure = { _snackbarMessage.value = it.localizedMessage ?: "Failed to add godown."; onDone(false) }
            )
        }
    }

    fun addStaff(name: String, roleTitle: String, salary: Double, phone: String, onDone: (Boolean) -> Unit) {
        viewModelScope.launch {
            repository.addStaff(name, roleTitle, salary, phone, _activeRole.value).fold(
                onSuccess = { _snackbarMessage.value = "Staff \"$name\" added."; onDone(true) },
                onFailure = { _snackbarMessage.value = it.localizedMessage ?: "Failed to add staff."; onDone(false) }
            )
        }
    }

    fun updateStaffAttendance(staffId: String, daysPresent: Int) {
        viewModelScope.launch {
            repository.updateStaffAttendance(staffId, daysPresent).onFailure {
                _snackbarMessage.value = it.localizedMessage ?: "Could not update attendance."
            }
        }
    }

    fun addManualTransaction(
        txType: TxType,
        docType: DocType,
        partyName: String,
        partyGstin: String,
        itemName: String,
        hsnCode: String,
        quantity: Double,
        rate: Double,
        unit: String,
        gstRate: Double,
        interState: Boolean,
        totalAmount: Double,
        paymentMode: PaymentMode,
        notes: String,
        onDone: (Boolean) -> Unit
    ) {
        val parties = (partiesState.value as? DataUiState.Success)?.data.orEmpty()
        val items = (itemsState.value as? DataUiState.Success)?.data.orEmpty()
        val mp = parties.firstOrNull { it.nameLower == partyName.trim().lowercase(Locale.ROOT) }
        val mi = items.firstOrNull { it.nameLower == itemName.trim().lowercase(Locale.ROOT) }
        val draft = AiTransactionDraft(
            txType = txType,
            docType = docType,
            partyName = mp?.name ?: partyName.trim(),
            partyGstin = partyGstin.trim().ifEmpty { mp?.gstin.orEmpty() },
            matchedPartyId = mp?.id,
            itemName = mi?.name ?: itemName.trim(),
            hsnCode = hsnCode.trim().ifEmpty { mi?.hsnCode.orEmpty() },
            matchedItemId = mi?.id,
            quantity = quantity,
            rate = rate,
            unit = mi?.unit ?: unit.ifBlank { "pcs" },
            gstRate = gstRate,
            interState = interState,
            totalAmount = totalAmount,
            paymentMode = paymentMode,
            txDate = todayIsoDate(),
            notes = notes.trim(),
            source = TxSource.MANUAL
        )
        viewModelScope.launch {
            repository.commitTransactionDraft(draft, parties, items, _activeRole.value).fold(
                onSuccess = {
                    _snackbarMessage.value = "${docType.label} saved: ${formatInr(totalAmount)}"
                    onDone(true)
                },
                onFailure = {
                    _snackbarMessage.value = it.localizedMessage ?: "Could not save voucher."
                    onDone(false)
                }
            )
        }
    }

    fun convertQuoteToInvoice(tx: LedgerTransaction) {
        val parties = (partiesState.value as? DataUiState.Success)?.data.orEmpty()
        val items = (itemsState.value as? DataUiState.Success)?.data.orEmpty()
        viewModelScope.launch {
            repository.convertQuoteToInvoice(tx, parties, items, _activeRole.value).fold(
                onSuccess = {
                    _snackbarMessage.value = "Converted to Tax Invoice!"
                    _selectedInvoiceTx.value = null
                },
                onFailure = { _snackbarMessage.value = it.localizedMessage ?: "Conversion failed." }
            )
        }
    }

    fun deleteTransaction(tx: LedgerTransaction) {
        if (!_activeRole.value.canDelete) {
            _snackbarMessage.value = "Permission denied for role ${_activeRole.value.title}."
            return
        }
        val parties = (partiesState.value as? DataUiState.Success)?.data.orEmpty()
        val items = (itemsState.value as? DataUiState.Success)?.data.orEmpty()
        viewModelScope.launch {
            repository.deleteTransaction(tx, parties, items, _activeRole.value).fold(
                onSuccess = { _snackbarMessage.value = "Entry deleted & balances reversed." },
                onFailure = { _snackbarMessage.value = it.localizedMessage ?: "Could not delete entry." }
            )
        }
    }

    // --- CSV Bank / GSTR-2B Reconciliation ---
    fun reconcileCsvText(csvContent: String, mode: String) {
        val txs = (transactionsState.value as? DataUiState.Success)?.data.orEmpty()
        val lines = csvContent.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.isEmpty()) {
            _snackbarMessage.value = "CSV is empty."
            return
        }

        val candidates = if (mode == "GSTR2B") {
            txs.filter { it.txTypeEnum == TxType.PURCHASE }
        } else {
            txs.filter { it.paymentModeEnum == PaymentMode.BANK || it.paymentModeEnum == PaymentMode.UPI }
        }

        val matchedIds = mutableSetOf<String>()
        val results = mutableListOf<ReconciliationRow>()

        lines.drop(if (lines.first().lowercase(Locale.ROOT).contains("date") || lines.first().lowercase(Locale.ROOT).contains("amount")) 1 else 0)
            .forEach { row ->
                val cols = row.split(",").map { it.trim().removeSurrounding("\"") }
                if (cols.size < 2) return@forEach
                val ref = cols.getOrNull(0).orEmpty()
                val desc = cols.getOrNull(1).orEmpty()
                val amount = cols.firstNotNullOfOrNull { c ->
                    c.replace("₹", "").replace(" ", "").toDoubleOrNull()?.takeIf { it > 0 }
                } ?: return@forEach
                val date = cols.firstOrNull { Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(it) } ?: todayIsoDate()

                val exact = candidates.firstOrNull {
                    it.id !in matchedIds && abs(it.totalAmount - amount) < 1.0
                }
                val near = if (exact == null) {
                    candidates.firstOrNull {
                        it.id !in matchedIds && ref.isNotBlank() && it.invoiceNo.equals(ref, ignoreCase = true)
                    }
                } else null

                when {
                    exact != null -> {
                        matchedIds.add(exact.id)
                        results.add(ReconciliationRow(ref, desc.ifBlank { exact.partyName }, amount, exact.totalAmount, date, ReconciliationStatus.MATCHED))
                    }
                    near != null -> {
                        matchedIds.add(near.id)
                        results.add(ReconciliationRow(ref, desc.ifBlank { near.partyName }, amount, near.totalAmount, date, ReconciliationStatus.MISMATCHED))
                    }
                    else -> {
                        results.add(ReconciliationRow(ref, desc, amount, null, date, ReconciliationStatus.MISSING_IN_BOOKS))
                    }
                }
            }

        candidates.filter { it.id !in matchedIds }.take(15).forEach { tx ->
            results.add(
                ReconciliationRow(
                    reference = tx.invoiceNo,
                    description = tx.partyName.ifBlank { tx.txTypeEnum.label },
                    externalAmount = 0.0,
                    bookAmount = tx.totalAmount,
                    date = tx.txDate,
                    status = ReconciliationStatus.MISSING_IN_EXTERNAL
                )
            )
        }
        _reconRows.value = results
        _snackbarMessage.value = "Reconciled ${results.size} entries ($mode)."
    }

    // --- Export JSON Builders (GSTR-1 / GSTR-3B / e-Way Bill) ---
    fun buildGstReturnJson(): String {
        val g = gstSummaryState.value
        val txs = (transactionsState.value as? DataUiState.Success)?.data.orEmpty()
        val invoices = JSONArray()
        txs.filter { it.txTypeEnum == TxType.SALE && it.docTypeEnum == DocType.INVOICE }.forEach { tx ->
            invoices.put(
                JSONObject().apply {
                    put("inum", tx.invoiceNo)
                    put("idt", tx.txDate)
                    put("ctin", tx.partyGstin)
                    put("val", tx.totalAmount)
                    put("txval", tx.taxableAmount)
                    put("rt", tx.gstRate)
                    put("camt", tx.cgst)
                    put("samt", tx.sgst)
                    put("iamt", tx.igst)
                    put("hsn_sc", tx.hsnCode)
                }
            )
        }
        return JSONObject().apply {
            put("gstin", _businessProfile.value.gstin.ifBlank { "UNREGISTERED" })
            put("fp", todayIsoDate().take(7).replace("-", ""))
            put("gstr1_summary", JSONObject().apply {
                put("b2b_taxable", g.b2bTaxable)
                put("b2c_taxable", g.b2cTaxable)
                put("output_cgst", g.outputCgst)
                put("output_sgst", g.outputSgst)
                put("output_igst", g.outputIgst)
            })
            put("gstr3b_summary", JSONObject().apply {
                put("itc_available", g.totalInputTax)
                put("net_payable", g.netGstPayable)
            })
            put("invoices", invoices)
        }.toString(2)
    }

    fun buildEWayJson(tx: LedgerTransaction): String {
        return JSONObject().apply {
            put("version", "1.0.0621")
            put("billLists", JSONArray().put(
                JSONObject().apply {
                    put("supplyType", if (tx.txTypeEnum == TxType.SALE) "O" else "I")
                    put("docType", "INV")
                    put("docNo", tx.invoiceNo)
                    put("docDate", tx.txDate)
                    put("fromGstin", _businessProfile.value.gstin.ifBlank { "URP" })
                    put("toGstin", tx.partyGstin.ifBlank { "URP" })
                    put("totalValue", tx.taxableAmount)
                    put("cgstValue", tx.cgst)
                    put("sgstValue", tx.sgst)
                    put("igstValue", tx.igst)
                    put("totInvValue", tx.totalAmount)
                    put("hsnCode", tx.hsnCode)
                    put("quantity", tx.quantity)
                }
            ))
        }.toString(2)
    }

    // --- Pure Aggregations ---
    private fun computeSummary(
        parties: List<Party>,
        items: List<InventoryItem>,
        txs: List<LedgerTransaction>
    ): DashboardSummary {
        val today = todayIsoDate()
        var todaySales = 0.0; var todayPurchases = 0.0; var todayExpenses = 0.0
        var todayPayIn = 0.0; var todayPayOut = 0.0; var todayCount = 0
        var totalSales = 0.0; var totalExpenses = 0.0
        var cashInHand = 0.0; var upiCollected = 0.0; var bankCollected = 0.0; var creditSales = 0.0

        txs.filter { it.docTypeEnum != DocType.QUOTE && it.docTypeEnum != DocType.PURCHASE_ORDER }.forEach { tx ->
            val amt = tx.totalAmount
            val isToday = tx.txDate == today
            if (isToday) todayCount++
            when (tx.txTypeEnum) {
                TxType.SALE -> {
                    totalSales += amt
                    if (isToday) todaySales += amt
                    when (tx.paymentModeEnum) {
                        PaymentMode.CASH -> cashInHand += amt
                        PaymentMode.UPI -> upiCollected += amt
                        PaymentMode.BANK -> bankCollected += amt
                        PaymentMode.CREDIT -> creditSales += amt
                    }
                }
                TxType.PURCHASE -> {
                    if (isToday) todayPurchases += amt
                    when (tx.paymentModeEnum) {
                        PaymentMode.CASH -> cashInHand -= amt
                        PaymentMode.UPI -> upiCollected -= amt
                        PaymentMode.BANK -> bankCollected -= amt
                        PaymentMode.CREDIT -> Unit
                    }
                }
                TxType.PAYMENT_IN -> {
                    if (isToday) todayPayIn += amt
                    when (tx.paymentModeEnum) {
                        PaymentMode.CASH -> cashInHand += amt
                        PaymentMode.UPI -> upiCollected += amt
                        PaymentMode.BANK -> bankCollected += amt
                        PaymentMode.CREDIT -> Unit
                    }
                }
                TxType.PAYMENT_OUT -> {
                    if (isToday) todayPayOut += amt
                    when (tx.paymentModeEnum) {
                        PaymentMode.CASH -> cashInHand -= amt
                        PaymentMode.UPI -> upiCollected -= amt
                        PaymentMode.BANK -> bankCollected -= amt
                        PaymentMode.CREDIT -> Unit
                    }
                }
                TxType.EXPENSE -> {
                    totalExpenses += amt
                    if (isToday) todayExpenses += amt
                    when (tx.paymentModeEnum) {
                        PaymentMode.CASH -> cashInHand -= amt
                        PaymentMode.UPI -> upiCollected -= amt
                        PaymentMode.BANK -> bankCollected -= amt
                        PaymentMode.CREDIT -> Unit
                    }
                }
            }
        }

        val ageing = computeAgeing(parties, txs)
        val msmeOverdue = ageing.filter { it.msmeOverdue }
        val nearExpiry = items.count { it.expiryDate.isNotBlank() && daysUntilIso(it.expiryDate) in 0..60 }

        return DashboardSummary(
            todaySales = todaySales,
            todayPurchases = todayPurchases,
            todayExpenses = todayExpenses,
            todayPaymentIn = todayPayIn,
            todayPaymentOut = todayPayOut,
            totalSales = totalSales,
            totalExpenses = totalExpenses,
            totalReceivable = parties.filter { it.balance > 0 }.sumOf { it.balance },
            totalPayable = parties.filter { it.balance < 0 }.sumOf { -it.balance },
            cashInHand = cashInHand,
            upiCollected = upiCollected,
            bankCollected = bankCollected,
            creditSales = creditSales,
            lowStockCount = items.count { it.needsRestock },
            totalStockValue = items.sumOf { it.stockQty.coerceAtLeast(0.0) * it.purchasePrice },
            todayTxCount = todayCount,
            msmeOverdueCount = msmeOverdue.size,
            msmeOverdueAmount = msmeOverdue.sumOf { abs(it.balance) },
            nearExpiryCount = nearExpiry
        )
    }

    private fun daysUntilIso(iso: String): Int {
        return try {
            val sdf = java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val target = sdf.parse(iso) ?: return 999
            val diff = target.time - java.util.Date().time
            (diff / (1000L * 60L * 60L * 24L)).toInt()
        } catch (_: Exception) { 999 }
    }

    private fun computeGstSummary(txs: List<LedgerTransaction>): GstSummary {
        var b2b = 0.0; var b2c = 0.0
        var oCgst = 0.0; var oSgst = 0.0; var oIgst = 0.0
        var iCgst = 0.0; var iSgst = 0.0; var iIgst = 0.0
        var eway = 0

        txs.filter { it.docTypeEnum == DocType.INVOICE }.forEach { tx ->
            if (tx.totalAmount >= ComplianceRules.E_WAY_BILL_THRESHOLD_INR) eway++
            when (tx.txTypeEnum) {
                TxType.SALE -> {
                    if (tx.partyGstin.isNotBlank()) b2b += tx.taxableAmount else b2c += tx.taxableAmount
                    oCgst += tx.cgst; oSgst += tx.sgst; oIgst += tx.igst
                }
                TxType.PURCHASE -> {
                    iCgst += tx.cgst; iSgst += tx.sgst; iIgst += tx.igst
                }
                else -> Unit
            }
        }
        return GstSummary(b2b, b2c, oCgst, oSgst, oIgst, iCgst, iSgst, iIgst, eway)
    }

    private fun computeProfitLoss(txs: List<LedgerTransaction>): ProfitLossSummary {
        val posted = txs.filter { it.docTypeEnum != DocType.QUOTE && it.docTypeEnum != DocType.PURCHASE_ORDER }
        val rev = posted.filter { it.txTypeEnum == TxType.SALE }.sumOf { it.totalAmount }
        val pur = posted.filter { it.txTypeEnum == TxType.PURCHASE }.sumOf { it.totalAmount }
        val exp = posted.filter { it.txTypeEnum == TxType.EXPENSE }.sumOf { it.totalAmount }
        val gross = rev - pur
        return ProfitLossSummary(rev, pur, exp, gross, gross - exp)
    }

    private fun computeAgeing(parties: List<Party>, txs: List<LedgerTransaction>): List<AgeingRow> {
        return parties.filter { abs(it.balance) > 0.01 }.map { p ->
            val oldest = txs.filter { it.partyId == p.id && it.paymentModeEnum == PaymentMode.CREDIT }
                .minOfOrNull { it.txDate }
            val days = if (oldest != null) daysSinceIsoDate(oldest) else 0
            val bucket = when {
                days <= 30 -> "0-30"
                days <= 45 -> "31-45"
                else -> "45+"
            }
            val isMsmeOverdue = p.balance < 0 && (p.msmeRegistered || days > ComplianceRules.MSME_43BH_LIMIT_DAYS) &&
                days > ComplianceRules.MSME_43BH_WARNING_DAYS
            AgeingRow(p.id, p.name, p.phone, p.balance, days, bucket, isMsmeOverdue)
        }.sortedByDescending { it.daysOld }
    }
}
