package com.example.data

import com.example.data.firebase.BillSetuRepository
import com.example.data.model.AiTransactionDraft
import com.example.data.model.AuditLogEntry
import com.example.data.model.ComplianceRules
import com.example.data.model.DocType
import com.example.data.model.Godown
import com.example.data.model.InventoryItem
import com.example.data.model.LedgerTransaction
import com.example.data.model.Party
import com.example.data.model.PartyType
import com.example.data.model.StaffMember
import com.example.data.model.TxType
import com.example.data.model.UserRole
import com.example.data.model.computePartyBalanceDelta
import com.example.data.model.computeStockDelta
import com.example.data.model.todayIsoDate
import com.google.firebase.Timestamp
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import java.util.Locale
import java.util.UUID

interface BillSetuStore {
    fun observeParties(uid: String): Flow<List<Party>>
    fun observeItems(uid: String): Flow<List<InventoryItem>>
    fun observeTransactions(uid: String): Flow<List<LedgerTransaction>>
    fun observeGodowns(uid: String): Flow<List<Godown>>
    fun observeStaff(uid: String): Flow<List<StaffMember>>
    fun observeAuditLogs(uid: String): Flow<List<AuditLogEntry>>

    suspend fun addParty(
        name: String,
        partyType: PartyType,
        phone: String,
        gstin: String,
        msmeRegistered: Boolean,
        openingBalance: Double,
        role: UserRole
    ): Result<String>

    suspend fun deleteParty(partyId: String, partyName: String, role: UserRole): Result<Unit>

    suspend fun addItem(
        name: String,
        unit: String,
        salePrice: Double,
        purchasePrice: Double,
        stockQty: Double,
        lowStockAlert: Double,
        hsnCode: String,
        gstRate: Double,
        mrp: Double,
        batchNo: String,
        expiryDate: String,
        serialNo: String,
        godownId: String,
        role: UserRole
    ): Result<String>

    suspend fun adjustItemStock(itemId: String, delta: Double): Result<Unit>

    suspend fun deleteItem(itemId: String, itemName: String, role: UserRole): Result<Unit>

    suspend fun addGodown(name: String, location: String, manager: String, role: UserRole): Result<String>

    suspend fun addStaff(
        name: String,
        roleTitle: String,
        monthlySalary: Double,
        phone: String,
        role: UserRole
    ): Result<String>

    suspend fun updateStaffAttendance(staffId: String, daysPresent: Int): Result<Unit>

    suspend fun commitTransactionDraft(
        draft: AiTransactionDraft,
        existingParties: List<Party>,
        existingItems: List<InventoryItem>,
        role: UserRole
    ): Result<String>

    suspend fun convertQuoteToInvoice(
        tx: LedgerTransaction,
        existingParties: List<Party>,
        existingItems: List<InventoryItem>,
        role: UserRole
    ): Result<Unit>

    suspend fun deleteTransaction(
        tx: LedgerTransaction,
        existingParties: List<Party>,
        existingItems: List<InventoryItem>,
        role: UserRole
    ): Result<Unit>
}

class FirestoreBillSetuStore(private val repository: BillSetuRepository) : BillSetuStore {
    override fun observeParties(uid: String) = repository.observeParties(uid)
    override fun observeItems(uid: String) = repository.observeItems(uid)
    override fun observeTransactions(uid: String) = repository.observeTransactions(uid)
    override fun observeGodowns(uid: String) = repository.observeGodowns(uid)
    override fun observeStaff(uid: String) = repository.observeStaff(uid)
    override fun observeAuditLogs(uid: String) = repository.observeAuditLogs(uid)

    override suspend fun addParty(
        name: String, partyType: PartyType, phone: String, gstin: String,
        msmeRegistered: Boolean, openingBalance: Double, role: UserRole
    ) = repository.addParty(name, partyType, phone, gstin, msmeRegistered, openingBalance, role)

    override suspend fun deleteParty(partyId: String, partyName: String, role: UserRole) =
        repository.deleteParty(partyId, partyName, role)

    override suspend fun addItem(
        name: String, unit: String, salePrice: Double, purchasePrice: Double,
        stockQty: Double, lowStockAlert: Double, hsnCode: String, gstRate: Double,
        mrp: Double, batchNo: String, expiryDate: String, serialNo: String,
        godownId: String, role: UserRole
    ) = repository.addItem(
        name, unit, salePrice, purchasePrice, stockQty, lowStockAlert,
        hsnCode, gstRate, mrp, batchNo, expiryDate, serialNo, godownId, role
    )

    override suspend fun adjustItemStock(itemId: String, delta: Double) =
        repository.adjustItemStock(itemId, delta)

    override suspend fun deleteItem(itemId: String, itemName: String, role: UserRole) =
        repository.deleteItem(itemId, itemName, role)

    override suspend fun addGodown(name: String, location: String, manager: String, role: UserRole) =
        repository.addGodown(name, location, manager, role)

    override suspend fun addStaff(
        name: String, roleTitle: String, monthlySalary: Double, phone: String, role: UserRole
    ) = repository.addStaff(name, roleTitle, monthlySalary, phone, role)

    override suspend fun updateStaffAttendance(staffId: String, daysPresent: Int) =
        repository.updateStaffAttendance(staffId, daysPresent)

    override suspend fun commitTransactionDraft(
        draft: AiTransactionDraft, existingParties: List<Party>,
        existingItems: List<InventoryItem>, role: UserRole
    ) = repository.commitTransactionDraft(draft, existingParties, existingItems, role)

    override suspend fun convertQuoteToInvoice(
        tx: LedgerTransaction, existingParties: List<Party>,
        existingItems: List<InventoryItem>, role: UserRole
    ) = repository.convertQuoteToInvoice(tx, existingParties, existingItems, role)

    override suspend fun deleteTransaction(
        tx: LedgerTransaction, existingParties: List<Party>,
        existingItems: List<InventoryItem>, role: UserRole
    ) = repository.deleteTransaction(tx, existingParties, existingItems, role)
}

/**
 * Purely in-memory session store for local app testing without signing in.
 * Does NOT touch Firestore, Auth, or disk, and starts completely empty.
 */
class InMemoryBillSetuStore : BillSetuStore {
    private val parties = MutableStateFlow<List<Party>>(emptyList())
    private val items = MutableStateFlow<List<InventoryItem>>(emptyList())
    private val txs = MutableStateFlow<List<LedgerTransaction>>(emptyList())
    private val godowns = MutableStateFlow<List<Godown>>(emptyList())
    private val staff = MutableStateFlow<List<StaffMember>>(emptyList())
    private val logs = MutableStateFlow<List<AuditLogEntry>>(emptyList())

    private fun logAudit(action: String, entityType: String, entityName: String, details: String, role: UserRole) {
        val entry = AuditLogEntry(
            id = UUID.randomUUID().toString(),
            userId = "local-test",
            action = action,
            entityType = entityType,
            entityName = entityName,
            details = details,
            actorRole = role.name,
            createdAt = Timestamp.now()
        )
        logs.update { listOf(entry) + it }
    }

    override fun observeParties(uid: String): Flow<List<Party>> = parties
    override fun observeItems(uid: String): Flow<List<InventoryItem>> = items
    override fun observeTransactions(uid: String): Flow<List<LedgerTransaction>> = txs
    override fun observeGodowns(uid: String): Flow<List<Godown>> = godowns
    override fun observeStaff(uid: String): Flow<List<StaffMember>> = staff
    override fun observeAuditLogs(uid: String): Flow<List<AuditLogEntry>> = logs

    override suspend fun addParty(
        name: String, partyType: PartyType, phone: String, gstin: String,
        msmeRegistered: Boolean, openingBalance: Double, role: UserRole
    ): Result<String> {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return Result.failure(IllegalArgumentException("Party name is required."))
        val id = UUID.randomUUID().toString()
        val now = Timestamp.now()
        val party = Party(
            id = id, userId = "local-test", name = trimmed,
            nameLower = trimmed.lowercase(Locale.ROOT), partyType = partyType.name,
            phone = phone.trim(), gstin = gstin.trim().uppercase(Locale.ROOT),
            msmeRegistered = msmeRegistered, balance = openingBalance,
            createdAt = now, updatedAt = now
        )
        parties.update { (it + party).sortedBy { p -> p.nameLower } }
        logAudit("CREATE", "PARTY", trimmed, "Type: ${partyType.name}, MSME: $msmeRegistered", role)
        return Result.success(id)
    }

    override suspend fun deleteParty(partyId: String, partyName: String, role: UserRole): Result<Unit> {
        parties.update { list -> list.filterNot { it.id == partyId } }
        logAudit("DELETE", "PARTY", partyName.ifBlank { partyId }, "Removed party", role)
        return Result.success(Unit)
    }

    override suspend fun addItem(
        name: String, unit: String, salePrice: Double, purchasePrice: Double,
        stockQty: Double, lowStockAlert: Double, hsnCode: String, gstRate: Double,
        mrp: Double, batchNo: String, expiryDate: String, serialNo: String,
        godownId: String, role: UserRole
    ): Result<String> {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return Result.failure(IllegalArgumentException("Item name is required."))
        val id = UUID.randomUUID().toString()
        val now = Timestamp.now()
        val item = InventoryItem(
            id = id, userId = "local-test", name = trimmed,
            nameLower = trimmed.lowercase(Locale.ROOT),
            unit = unit.trim().ifEmpty { "pcs" }, hsnCode = hsnCode.trim(),
            gstRate = gstRate, mrp = mrp, salePrice = salePrice, purchasePrice = purchasePrice,
            stockQty = stockQty, lowStockAlert = lowStockAlert, batchNo = batchNo.trim(),
            expiryDate = expiryDate.trim(), serialNo = serialNo.trim(), godownId = godownId.trim(),
            createdAt = now, updatedAt = now
        )
        items.update { (it + item).sortedBy { x -> x.nameLower } }
        logAudit("CREATE", "ITEM", trimmed, "Opening qty $stockQty ${item.unit}", role)
        return Result.success(id)
    }

    override suspend fun adjustItemStock(itemId: String, delta: Double): Result<Unit> {
        items.update { list ->
            list.map { if (it.id == itemId) it.copy(stockQty = it.stockQty + delta, updatedAt = Timestamp.now()) else it }
        }
        return Result.success(Unit)
    }

    override suspend fun deleteItem(itemId: String, itemName: String, role: UserRole): Result<Unit> {
        items.update { list -> list.filterNot { it.id == itemId } }
        logAudit("DELETE", "ITEM", itemName.ifBlank { itemId }, "Deleted item", role)
        return Result.success(Unit)
    }

    override suspend fun addGodown(name: String, location: String, manager: String, role: UserRole): Result<String> {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return Result.failure(IllegalArgumentException("Godown name is required."))
        val id = UUID.randomUUID().toString()
        val now = Timestamp.now()
        godowns.update {
            (it + Godown(id, "local-test", trimmed, location.trim(), manager.trim(), now, now)).sortedBy { g -> g.name }
        }
        logAudit("CREATE", "GODOWN", trimmed, location.trim(), role)
        return Result.success(id)
    }

    override suspend fun addStaff(
        name: String, roleTitle: String, monthlySalary: Double, phone: String, role: UserRole
    ): Result<String> {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return Result.failure(IllegalArgumentException("Staff name is required."))
        val id = UUID.randomUUID().toString()
        val now = Timestamp.now()
        staff.update {
            (it + StaffMember(id, "local-test", trimmed, roleTitle.trim().ifEmpty { "Staff" }, monthlySalary, 26, 26, phone.trim(), now, now))
                .sortedBy { s -> s.name }
        }
        logAudit("CREATE", "STAFF", trimmed, "Salary ₹$monthlySalary", role)
        return Result.success(id)
    }

    override suspend fun updateStaffAttendance(staffId: String, daysPresent: Int): Result<Unit> {
        staff.update { list ->
            list.map { if (it.id == staffId) it.copy(daysPresent = daysPresent.coerceIn(0, 31), updatedAt = Timestamp.now()) else it }
        }
        return Result.success(Unit)
    }

    override suspend fun commitTransactionDraft(
        draft: AiTransactionDraft,
        existingParties: List<Party>,
        existingItems: List<InventoryItem>,
        role: UserRole
    ): Result<String> {
        val total = draft.totalAmount.coerceAtLeast(0.0)
        if (total < 0.01) return Result.failure(IllegalArgumentException("Transaction amount must be greater than zero."))
        val cleanDate = if (Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(draft.txDate)) draft.txDate else todayIsoDate()
        val gstRate = draft.gstRate.coerceIn(0.0, 100.0)
        val taxable = if (gstRate > 0.0) total / (1.0 + gstRate / 100.0) else total
        val gst = ComplianceRules.calculateGst(taxable, gstRate, draft.interState)
        val balanceDelta = computePartyBalanceDelta(draft.txType, draft.paymentMode, total, draft.docType)
        val stockDelta = computeStockDelta(draft.txType, draft.quantity, draft.docType)
        val now = Timestamp.now()

        val trimmedPartyName = draft.partyName.trim()
        var resolvedPartyId = draft.matchedPartyId?.takeIf { it.isNotBlank() }
        if (resolvedPartyId == null && trimmedPartyName.isNotEmpty()) {
            val found = parties.value.firstOrNull { it.nameLower == trimmedPartyName.lowercase(Locale.ROOT) }
            if (found != null) {
                resolvedPartyId = found.id
                if (balanceDelta != 0.0) {
                    parties.update { list -> list.map { if (it.id == found.id) it.copy(balance = it.balance + balanceDelta, updatedAt = now) else it } }
                }
            } else {
                val pid = UUID.randomUUID().toString()
                resolvedPartyId = pid
                val pType = if (draft.txType == TxType.PURCHASE || draft.txType == TxType.PAYMENT_OUT) PartyType.SUPPLIER else PartyType.CUSTOMER
                val newP = Party(pid, "local-test", trimmedPartyName, trimmedPartyName.lowercase(Locale.ROOT), pType.name, "", draft.partyGstin.trim().uppercase(Locale.ROOT), false, balanceDelta, now, now)
                parties.update { (it + newP).sortedBy { p -> p.nameLower } }
            }
        } else if (resolvedPartyId != null && balanceDelta != 0.0) {
            parties.update { list -> list.map { if (it.id == resolvedPartyId) it.copy(balance = it.balance + balanceDelta, updatedAt = now) else it } }
        }

        val trimmedItemName = draft.itemName.trim()
        val cleanUnit = draft.unit.trim().ifEmpty { "pcs" }
        var resolvedItemId = draft.matchedItemId?.takeIf { it.isNotBlank() }
        if (resolvedItemId == null && trimmedItemName.isNotEmpty() && (draft.txType == TxType.SALE || draft.txType == TxType.PURCHASE)) {
            val found = items.value.firstOrNull { it.nameLower == trimmedItemName.lowercase(Locale.ROOT) }
            if (found != null) {
                resolvedItemId = found.id
                if (stockDelta != 0.0) {
                    items.update { list -> list.map { if (it.id == found.id) it.copy(stockQty = it.stockQty + stockDelta, updatedAt = now) else it } }
                }
            } else {
                val iid = UUID.randomUUID().toString()
                resolvedItemId = iid
                val newI = InventoryItem(
                    id = iid, userId = "local-test", name = trimmedItemName,
                    nameLower = trimmedItemName.lowercase(Locale.ROOT), unit = cleanUnit,
                    hsnCode = draft.hsnCode.trim(), gstRate = gstRate,
                    salePrice = if (draft.txType == TxType.SALE) draft.rate else 0.0,
                    purchasePrice = if (draft.txType == TxType.PURCHASE) draft.rate else 0.0,
                    stockQty = stockDelta, lowStockAlert = 5.0, createdAt = now, updatedAt = now
                )
                items.update { (it + newI).sortedBy { x -> x.nameLower } }
            }
        } else if (resolvedItemId != null && stockDelta != 0.0) {
            items.update { list -> list.map { if (it.id == resolvedItemId) it.copy(stockQty = it.stockQty + stockDelta, updatedAt = now) else it } }
        }

        val invoiceNo = draft.invoiceNo.ifBlank {
            val prefix = when (draft.docType) {
                DocType.QUOTE -> "QT"
                DocType.PURCHASE_ORDER -> "PO"
                DocType.CHALLAN -> "DC"
                DocType.CONTRA -> "CN"
                DocType.JOURNAL -> "JR"
                DocType.INVOICE -> if (draft.txType == TxType.PURCHASE) "PUR" else "INV"
            }
            "$prefix-${(System.currentTimeMillis() % 100000).toString().padStart(5, '0')}"
        }
        val txId = UUID.randomUUID().toString()
        val tx = LedgerTransaction(
            id = txId, userId = "local-test", txType = draft.txType.name, docType = draft.docType.name,
            invoiceNo = invoiceNo, partyId = resolvedPartyId.orEmpty(), partyName = trimmedPartyName,
            partyGstin = draft.partyGstin.trim().uppercase(Locale.ROOT), itemId = resolvedItemId.orEmpty(),
            itemName = trimmedItemName, hsnCode = draft.hsnCode.trim(), quantity = draft.quantity,
            rate = draft.rate, unit = cleanUnit, gstRate = gstRate, cgst = gst.cgst, sgst = gst.sgst,
            igst = gst.igst, interState = draft.interState, totalAmount = total,
            paymentMode = draft.paymentMode.name, txDate = cleanDate, notes = draft.notes.trim(),
            source = draft.source.name, createdAt = now, updatedAt = now
        )
        txs.update { listOf(tx) + it }
        logAudit("CREATE", draft.docType.name, invoiceNo, "${draft.txType.label} ₹$total via ${draft.paymentMode.name} (${draft.source.name})", role)
        return Result.success(txId)
    }

    override suspend fun convertQuoteToInvoice(
        tx: LedgerTransaction, existingParties: List<Party>, existingItems: List<InventoryItem>, role: UserRole
    ): Result<Unit> {
        val now = Timestamp.now()
        val newInvNo = "INV-${(System.currentTimeMillis() % 100000).toString().padStart(5, '0')}"
        txs.update { list ->
            list.map { if (it.id == tx.id) it.copy(docType = DocType.INVOICE.name, invoiceNo = newInvNo, updatedAt = now) else it }
        }
        val balanceDelta = computePartyBalanceDelta(tx.txTypeEnum, tx.paymentModeEnum, tx.totalAmount, DocType.INVOICE)
        if (tx.partyId.isNotBlank() && balanceDelta != 0.0) {
            parties.update { list -> list.map { if (it.id == tx.partyId) it.copy(balance = it.balance + balanceDelta, updatedAt = now) else it } }
        }
        val stockDelta = computeStockDelta(tx.txTypeEnum, tx.quantity, DocType.INVOICE)
        if (tx.itemId.isNotBlank() && stockDelta != 0.0) {
            items.update { list -> list.map { if (it.id == tx.itemId) it.copy(stockQty = it.stockQty + stockDelta, updatedAt = now) else it } }
        }
        logAudit("CONVERT", "INVOICE", newInvNo, "Converted from ${tx.docTypeEnum.label} ${tx.invoiceNo}", role)
        return Result.success(Unit)
    }

    override suspend fun deleteTransaction(
        tx: LedgerTransaction, existingParties: List<Party>, existingItems: List<InventoryItem>, role: UserRole
    ): Result<Unit> {
        val now = Timestamp.now()
        txs.update { list -> list.filterNot { it.id == tx.id } }
        val balanceDelta = computePartyBalanceDelta(tx.txTypeEnum, tx.paymentModeEnum, tx.totalAmount, tx.docTypeEnum)
        if (tx.partyId.isNotBlank() && balanceDelta != 0.0) {
            parties.update { list -> list.map { if (it.id == tx.partyId) it.copy(balance = it.balance - balanceDelta, updatedAt = now) else it } }
        }
        val stockDelta = computeStockDelta(tx.txTypeEnum, tx.quantity, tx.docTypeEnum)
        if (tx.itemId.isNotBlank() && stockDelta != 0.0) {
            items.update { list -> list.map { if (it.id == tx.itemId) it.copy(stockQty = it.stockQty - stockDelta, updatedAt = now) else it } }
        }
        logAudit("DELETE", tx.docTypeEnum.name, tx.invoiceNo.ifBlank { tx.id }, "Deleted ${tx.txTypeEnum.label} ₹${tx.totalAmount}", role)
        return Result.success(Unit)
    }
}
