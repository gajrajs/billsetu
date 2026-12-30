package com.example.data.firebase

import android.content.Context
import com.example.R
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
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.Locale

class BillSetuRepository(private val db: FirebaseFirestore) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google to access your ledger.")
    }

    private fun userDoc(uid: String) = db.collection("users").document(uid)

    private suspend fun recordAudit(
        uid: String,
        action: String,
        entityType: String,
        entityName: String,
        details: String,
        role: UserRole = UserRole.OWNER
    ) {
        try {
            val ref = userDoc(uid).collection("auditLogs").document()
            ref.set(
                mapOf(
                    "userId" to uid,
                    "action" to action.take(40),
                    "entityType" to entityType.take(40),
                    "entityName" to entityName.take(120),
                    "details" to details.take(300),
                    "actorRole" to role.name,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "users/$uid/auditLogs")
        }
    }

    // --- Real-Time Streams ---

    private inline fun <reified T : Any> observeSubcollection(
        uid: String,
        collectionName: String,
        orderField: String,
        direction: Query.Direction
    ): Flow<List<T>> = flow {
        require(uid.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$uid/$collectionName"
        emitAll(
            userDoc(uid).collection(collectionName)
                .orderBy(orderField, direction)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(T::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeParties(uid: String): Flow<List<Party>> =
        observeSubcollection(uid, "parties", "nameLower", Query.Direction.ASCENDING)

    fun observeItems(uid: String): Flow<List<InventoryItem>> =
        observeSubcollection(uid, "items", "nameLower", Query.Direction.ASCENDING)

    fun observeTransactions(uid: String): Flow<List<LedgerTransaction>> =
        observeSubcollection(uid, "transactions", "createdAt", Query.Direction.DESCENDING)

    fun observeGodowns(uid: String): Flow<List<Godown>> =
        observeSubcollection(uid, "godowns", "name", Query.Direction.ASCENDING)

    fun observeStaff(uid: String): Flow<List<StaffMember>> =
        observeSubcollection(uid, "staff", "name", Query.Direction.ASCENDING)

    fun observeAuditLogs(uid: String): Flow<List<AuditLogEntry>> =
        observeSubcollection(uid, "auditLogs", "createdAt", Query.Direction.DESCENDING)

    // --- Party CRUD ---

    suspend fun addParty(
        name: String,
        partyType: PartyType,
        phone: String,
        gstin: String = "",
        msmeRegistered: Boolean = false,
        openingBalance: Double = 0.0,
        role: UserRole = UserRole.OWNER
    ): Result<String> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/parties"
        return try {
            val uid = requireUserId()
            val trimmedName = name.trim().take(100)
            require(trimmedName.isNotEmpty()) { "Party name is required." }
            val ref = userDoc(uid).collection("parties").document()
            path = ref.path
            val trimmedPhone = phone.trim().take(24)
            val trimmedGstin = gstin.trim().uppercase(Locale.ROOT).take(20)
            val payload = mutableMapOf<String, Any?>(
                "userId" to uid,
                "name" to trimmedName,
                "nameLower" to trimmedName.lowercase(Locale.ROOT),
                "partyType" to partyType.name,
                "msmeRegistered" to msmeRegistered,
                "balance" to openingBalance.coerceIn(-1_000_000_000.0, 1_000_000_000.0),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (trimmedPhone.isNotEmpty()) payload["phone"] = trimmedPhone
            if (trimmedGstin.isNotEmpty()) payload["gstin"] = trimmedGstin
            ref.set(payload.filterValues { it != null }).await()
            recordAudit(uid, "CREATE", "PARTY", trimmedName, "Type: ${partyType.name}, MSME: $msmeRegistered", role)
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteParty(partyId: String, partyName: String = "", role: UserRole = UserRole.OWNER): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/parties/$partyId"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid).collection("parties").document(partyId)
            path = ref.path
            ref.delete().await()
            recordAudit(uid, "DELETE", "PARTY", partyName.ifBlank { partyId }, "Removed party", role)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Inventory Item CRUD ---

    suspend fun addItem(
        name: String,
        unit: String,
        salePrice: Double,
        purchasePrice: Double,
        stockQty: Double,
        lowStockAlert: Double,
        hsnCode: String = "",
        gstRate: Double = 0.0,
        mrp: Double = 0.0,
        batchNo: String = "",
        expiryDate: String = "",
        serialNo: String = "",
        godownId: String = "",
        role: UserRole = UserRole.OWNER
    ): Result<String> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/items"
        return try {
            val uid = requireUserId()
            val trimmedName = name.trim().take(100)
            val trimmedUnit = unit.trim().ifEmpty { "pcs" }.take(20)
            require(trimmedName.isNotEmpty()) { "Item name is required." }
            val ref = userDoc(uid).collection("items").document()
            path = ref.path
            val payload = mutableMapOf<String, Any?>(
                "userId" to uid,
                "name" to trimmedName,
                "nameLower" to trimmedName.lowercase(Locale.ROOT),
                "unit" to trimmedUnit,
                "gstRate" to gstRate.coerceIn(0.0, 100.0),
                "mrp" to mrp.coerceIn(0.0, 100_000_000.0),
                "salePrice" to salePrice.coerceIn(0.0, 100_000_000.0),
                "purchasePrice" to purchasePrice.coerceIn(0.0, 100_000_000.0),
                "stockQty" to stockQty.coerceIn(-1_000_000.0, 100_000_000.0),
                "lowStockAlert" to lowStockAlert.coerceIn(0.0, 10_000_000.0),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            hsnCode.trim().take(16).takeIf { it.isNotEmpty() }?.let { payload["hsnCode"] = it }
            batchNo.trim().take(40).takeIf { it.isNotEmpty() }?.let { payload["batchNo"] = it }
            expiryDate.trim().take(16).takeIf { it.isNotEmpty() }?.let { payload["expiryDate"] = it }
            serialNo.trim().take(64).takeIf { it.isNotEmpty() }?.let { payload["serialNo"] = it }
            godownId.trim().take(128).takeIf { it.isNotEmpty() }?.let { payload["godownId"] = it }

            ref.set(payload.filterValues { it != null }).await()
            recordAudit(uid, "CREATE", "ITEM", trimmedName, "Opening qty $stockQty $trimmedUnit", role)
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun adjustItemStock(itemId: String, delta: Double): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/items/$itemId"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid).collection("items").document(itemId)
            path = ref.path
            ref.update(
                mapOf(
                    "stockQty" to FieldValue.increment(delta),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun assignItemGodown(itemId: String, godownId: String, role: UserRole = UserRole.OWNER): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/items/$itemId"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid).collection("items").document(itemId)
            path = ref.path
            ref.update(
                mapOf(
                    "godownId" to godownId.take(128),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            recordAudit(uid, "TRANSFER", "ITEM", itemId, "Transferred to godown $godownId", role)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteItem(itemId: String, itemName: String = "", role: UserRole = UserRole.OWNER): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/items/$itemId"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid).collection("items").document(itemId)
            path = ref.path
            ref.delete().await()
            recordAudit(uid, "DELETE", "ITEM", itemName.ifBlank { itemId }, "Deleted item", role)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Godown CRUD ---

    suspend fun addGodown(name: String, location: String, manager: String, role: UserRole = UserRole.OWNER): Result<String> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/godowns"
        return try {
            val uid = requireUserId()
            val cleanName = name.trim().take(80)
            require(cleanName.isNotEmpty()) { "Godown name is required." }
            val ref = userDoc(uid).collection("godowns").document()
            path = ref.path
            val payload = mutableMapOf<String, Any?>(
                "userId" to uid,
                "name" to cleanName,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            location.trim().take(120).takeIf { it.isNotEmpty() }?.let { payload["location"] = it }
            manager.trim().take(80).takeIf { it.isNotEmpty() }?.let { payload["managerName"] = it }
            ref.set(payload.filterValues { it != null }).await()
            recordAudit(uid, "CREATE", "GODOWN", cleanName, location.trim(), role)
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    // --- Staff Payroll CRUD ---

    suspend fun addStaff(
        name: String,
        roleTitle: String,
        monthlySalary: Double,
        phone: String,
        role: UserRole = UserRole.OWNER
    ): Result<String> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/staff"
        return try {
            val uid = requireUserId()
            val cleanName = name.trim().take(80)
            val cleanRole = roleTitle.trim().ifEmpty { "Staff" }.take(60)
            require(cleanName.isNotEmpty()) { "Staff name is required." }
            val ref = userDoc(uid).collection("staff").document()
            path = ref.path
            val payload = mutableMapOf<String, Any?>(
                "userId" to uid,
                "name" to cleanName,
                "roleTitle" to cleanRole,
                "monthlySalary" to monthlySalary.coerceIn(0.0, 10_000_000.0),
                "daysPresent" to 26,
                "workingDays" to 26,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            phone.trim().take(24).takeIf { it.isNotEmpty() }?.let { payload["phone"] = it }
            ref.set(payload.filterValues { it != null }).await()
            recordAudit(uid, "CREATE", "STAFF", cleanName, "Salary ₹$monthlySalary", role)
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateStaffAttendance(staffId: String, daysPresent: Int): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/staff/$staffId"
        return try {
            val uid = requireUserId()
            val ref = userDoc(uid).collection("staff").document(staffId)
            path = ref.path
            ref.update(
                mapOf(
                    "daysPresent" to daysPresent.coerceIn(0, 31),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- Atomic Transaction Recording ---

    suspend fun commitTransactionDraft(
        draft: AiTransactionDraft,
        existingParties: List<Party>,
        existingItems: List<InventoryItem>,
        role: UserRole = UserRole.OWNER
    ): Result<String> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/transactions"
        return try {
            val uid = requireUserId()
            val total = draft.totalAmount.coerceAtLeast(0.0)
            require(total >= 0.01) { "Transaction amount must be greater than zero." }

            val cleanDate = if (Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(draft.txDate)) {
                draft.txDate
            } else {
                todayIsoDate()
            }

            // GST Breakdown back-calculated cleanly if gstRate > 0
            val gstRate = draft.gstRate.coerceIn(0.0, 100.0)
            val taxable = if (gstRate > 0.0) total / (1.0 + gstRate / 100.0) else total
            val gst = ComplianceRules.calculateGst(taxable, gstRate, draft.interState)

            val batch = db.batch()
            val balanceDelta = computePartyBalanceDelta(draft.txType, draft.paymentMode, total, draft.docType)
            val stockDelta = computeStockDelta(draft.txType, draft.quantity, draft.docType)

            // 1. Resolve or auto-create Party
            val trimmedPartyName = draft.partyName.trim().take(100)
            var resolvedPartyId = draft.matchedPartyId?.takeIf { it.isNotBlank() }
            if (resolvedPartyId == null && trimmedPartyName.isNotEmpty()) {
                val found = existingParties.firstOrNull {
                    it.nameLower == trimmedPartyName.lowercase(Locale.ROOT)
                }
                if (found != null) {
                    resolvedPartyId = found.id
                } else {
                    val newPartyRef = userDoc(uid).collection("parties").document()
                    resolvedPartyId = newPartyRef.id
                    val pType = when (draft.txType) {
                        TxType.PURCHASE, TxType.PAYMENT_OUT -> PartyType.SUPPLIER
                        else -> PartyType.CUSTOMER
                    }
                    val partyPayload = mutableMapOf<String, Any?>(
                        "userId" to uid,
                        "name" to trimmedPartyName,
                        "nameLower" to trimmedPartyName.lowercase(Locale.ROOT),
                        "partyType" to pType.name,
                        "msmeRegistered" to false,
                        "balance" to balanceDelta,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    draft.partyGstin.trim().uppercase(Locale.ROOT).take(20).takeIf { it.isNotEmpty() }?.let {
                        partyPayload["gstin"] = it
                    }
                    batch.set(newPartyRef, partyPayload.filterValues { it != null })
                }
            }
            val alreadyCreatedParty = resolvedPartyId != null &&
                existingParties.none { it.id == resolvedPartyId }
            if (resolvedPartyId != null && !alreadyCreatedParty && balanceDelta != 0.0) {
                val pRef = userDoc(uid).collection("parties").document(resolvedPartyId)
                batch.update(
                    pRef,
                    mapOf(
                        "balance" to FieldValue.increment(balanceDelta),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            // 2. Resolve or auto-create Inventory Item
            val trimmedItemName = draft.itemName.trim().take(100)
            val cleanUnit = draft.unit.trim().ifEmpty { "pcs" }.take(20)
            var resolvedItemId = draft.matchedItemId?.takeIf { it.isNotBlank() }
            if (resolvedItemId == null && trimmedItemName.isNotEmpty() &&
                (draft.txType == TxType.SALE || draft.txType == TxType.PURCHASE)
            ) {
                val foundItem = existingItems.firstOrNull {
                    it.nameLower == trimmedItemName.lowercase(Locale.ROOT)
                }
                if (foundItem != null) {
                    resolvedItemId = foundItem.id
                } else {
                    val newItemRef = userDoc(uid).collection("items").document()
                    resolvedItemId = newItemRef.id
                    val itemPayload = mutableMapOf<String, Any?>(
                        "userId" to uid,
                        "name" to trimmedItemName,
                        "nameLower" to trimmedItemName.lowercase(Locale.ROOT),
                        "unit" to cleanUnit,
                        "gstRate" to gstRate,
                        "salePrice" to (if (draft.txType == TxType.SALE) draft.rate else 0.0).coerceAtLeast(0.0),
                        "purchasePrice" to (if (draft.txType == TxType.PURCHASE) draft.rate else 0.0).coerceAtLeast(0.0),
                        "stockQty" to stockDelta,
                        "lowStockAlert" to 5.0,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    draft.hsnCode.trim().take(16).takeIf { it.isNotEmpty() }?.let {
                        itemPayload["hsnCode"] = it
                    }
                    batch.set(newItemRef, itemPayload.filterValues { it != null })
                }
            }
            val alreadyCreatedItem = resolvedItemId != null &&
                existingItems.none { it.id == resolvedItemId }
            if (resolvedItemId != null && !alreadyCreatedItem && stockDelta != 0.0) {
                val iRef = userDoc(uid).collection("items").document(resolvedItemId)
                batch.update(
                    iRef,
                    mapOf(
                        "stockQty" to FieldValue.increment(stockDelta),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            // 3. Create Transaction document
            val txRef = userDoc(uid).collection("transactions").document()
            path = txRef.path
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
            }.take(40)

            val txPayload = mutableMapOf<String, Any?>(
                "userId" to uid,
                "txType" to draft.txType.name,
                "docType" to draft.docType.name,
                "invoiceNo" to invoiceNo,
                "quantity" to draft.quantity.coerceIn(0.0, 10_000_000.0),
                "rate" to draft.rate.coerceIn(0.0, 100_000_000.0),
                "gstRate" to gstRate,
                "cgst" to gst.cgst,
                "sgst" to gst.sgst,
                "igst" to gst.igst,
                "interState" to draft.interState,
                "totalAmount" to total.coerceIn(0.01, 1_000_000_000.0),
                "paymentMode" to draft.paymentMode.name,
                "txDate" to cleanDate,
                "source" to draft.source.name,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            resolvedPartyId?.let { txPayload["partyId"] = it }
            trimmedPartyName.takeIf { it.isNotEmpty() }?.let { txPayload["partyName"] = it }
            draft.partyGstin.trim().uppercase(Locale.ROOT).take(20).takeIf { it.isNotEmpty() }?.let {
                txPayload["partyGstin"] = it
            }
            resolvedItemId?.let { txPayload["itemId"] = it }
            trimmedItemName.takeIf { it.isNotEmpty() }?.let {
                txPayload["itemName"] = it
                txPayload["unit"] = cleanUnit
            }
            draft.hsnCode.trim().take(16).takeIf { it.isNotEmpty() }?.let { txPayload["hsnCode"] = it }
            draft.notes.trim().take(300).takeIf { it.isNotEmpty() }?.let { txPayload["notes"] = it }

            batch.set(txRef, txPayload.filterValues { it != null })
            batch.commit().await()
            recordAudit(
                uid = uid,
                action = "CREATE",
                entityType = draft.docType.name,
                entityName = invoiceNo,
                details = "${draft.txType.label} ₹$total via ${draft.paymentMode.name} (${draft.source.name})",
                role = role
            )
            Result.success(txRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun convertQuoteToInvoice(
        tx: LedgerTransaction,
        existingParties: List<Party>,
        existingItems: List<InventoryItem>,
        role: UserRole = UserRole.OWNER
    ): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/transactions/${tx.id}"
        return try {
            val uid = requireUserId()
            val batch = db.batch()
            val txRef = userDoc(uid).collection("transactions").document(tx.id)
            path = txRef.path
            val newInvNo = "INV-${(System.currentTimeMillis() % 100000).toString().padStart(5, '0')}"
            batch.update(
                txRef,
                mapOf(
                    "docType" to DocType.INVOICE.name,
                    "invoiceNo" to newInvNo,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            val balanceDelta = computePartyBalanceDelta(tx.txTypeEnum, tx.paymentModeEnum, tx.totalAmount, DocType.INVOICE)
            if (tx.partyId.isNotBlank() && balanceDelta != 0.0 && existingParties.any { it.id == tx.partyId }) {
                batch.update(
                    userDoc(uid).collection("parties").document(tx.partyId),
                    mapOf("balance" to FieldValue.increment(balanceDelta), "updatedAt" to FieldValue.serverTimestamp())
                )
            }
            val stockDelta = computeStockDelta(tx.txTypeEnum, tx.quantity, DocType.INVOICE)
            if (tx.itemId.isNotBlank() && stockDelta != 0.0 && existingItems.any { it.id == tx.itemId }) {
                batch.update(
                    userDoc(uid).collection("items").document(tx.itemId),
                    mapOf("stockQty" to FieldValue.increment(stockDelta), "updatedAt" to FieldValue.serverTimestamp())
                )
            }
            batch.commit().await()
            recordAudit(uid, "CONVERT", "INVOICE", newInvNo, "Converted from ${tx.docTypeEnum.label} ${tx.invoiceNo}", role)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteTransaction(
        tx: LedgerTransaction,
        existingParties: List<Party>,
        existingItems: List<InventoryItem>,
        role: UserRole = UserRole.OWNER
    ): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/transactions/${tx.id}"
        return try {
            val uid = requireUserId()
            require(tx.id.isNotBlank()) { "Transaction ID missing" }
            val batch = db.batch()
            val txRef = userDoc(uid).collection("transactions").document(tx.id)
            path = txRef.path
            batch.delete(txRef)

            val balanceDelta = computePartyBalanceDelta(tx.txTypeEnum, tx.paymentModeEnum, tx.totalAmount, tx.docTypeEnum)
            if (tx.partyId.isNotBlank() && balanceDelta != 0.0 && existingParties.any { it.id == tx.partyId }) {
                batch.update(
                    userDoc(uid).collection("parties").document(tx.partyId),
                    mapOf(
                        "balance" to FieldValue.increment(-balanceDelta),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            val stockDelta = computeStockDelta(tx.txTypeEnum, tx.quantity, tx.docTypeEnum)
            if (tx.itemId.isNotBlank() && stockDelta != 0.0 && existingItems.any { it.id == tx.itemId }) {
                batch.update(
                    userDoc(uid).collection("items").document(tx.itemId),
                    mapOf(
                        "stockQty" to FieldValue.increment(-stockDelta),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            batch.commit().await()
            recordAudit(uid, "DELETE", tx.docTypeEnum.name, tx.invoiceNo.ifBlank { tx.id }, "Deleted ${tx.txTypeEnum.label} ₹${tx.totalAmount}", role)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}
