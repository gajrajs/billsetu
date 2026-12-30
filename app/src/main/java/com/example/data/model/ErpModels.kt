package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class DocType(val label: String) {
    INVOICE("Tax Invoice"),
    QUOTE("Quotation"),
    PURCHASE_ORDER("Purchase Order"),
    CHALLAN("Delivery Challan"),
    CONTRA("Contra"),
    JOURNAL("Journal");

    companion object {
        fun fromRaw(raw: String?): DocType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: INVOICE
    }
}

@Keep
@IgnoreExtraProperties
data class Godown(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val location: String = "",
    val managerName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class StaffMember(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val roleTitle: String = "",
    val monthlySalary: Double = 0.0,
    val daysPresent: Int = 26,
    val workingDays: Int = 26,
    val phone: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val earnedGross: Double
        get() = if (workingDays > 0) (monthlySalary * daysPresent) / workingDays else 0.0
    val pfDeduction: Double
        get() = earnedGross * ComplianceRules.PF_EMPLOYEE_RATE
    val esiDeduction: Double
        get() = if (monthlySalary <= 21_000.0) earnedGross * ComplianceRules.ESI_EMPLOYEE_RATE else 0.0
    val ptDeduction: Double
        get() = if (earnedGross >= 10_000.0) ComplianceRules.PROFESSIONAL_TAX_MONTHLY else 0.0
    val netPayable: Double
        get() = (earnedGross - pfDeduction - esiDeduction - ptDeduction).coerceAtLeast(0.0)
}

@Keep
@IgnoreExtraProperties
data class AuditLogEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val action: String = "",
    val entityType: String = "",
    val entityName: String = "",
    val details: String = "",
    val actorRole: String = UserRole.OWNER.name,
    @ServerTimestamp val createdAt: Timestamp? = null
)

data class BusinessProfile(
    val businessName: String = "My Business",
    val gstin: String = "",
    val stateCode: String = "27", // Maharashtra default
    val upiId: String = "",
    val phone: String = "",
    val address: String = ""
)

data class GstSummary(
    val b2bTaxable: Double = 0.0,
    val b2cTaxable: Double = 0.0,
    val outputCgst: Double = 0.0,
    val outputSgst: Double = 0.0,
    val outputIgst: Double = 0.0,
    val inputCgst: Double = 0.0,
    val inputSgst: Double = 0.0,
    val inputIgst: Double = 0.0,
    val eWayEligibleCount: Int = 0
) {
    val totalOutputTax: Double get() = outputCgst + outputSgst + outputIgst
    val totalInputTax: Double get() = inputCgst + inputSgst + inputIgst
    val netGstPayable: Double get() = totalOutputTax - totalInputTax
}

data class ProfitLossSummary(
    val totalRevenue: Double = 0.0,
    val totalPurchases: Double = 0.0,
    val totalExpenses: Double = 0.0,
    val grossProfit: Double = 0.0,
    val netProfit: Double = 0.0
)

data class AgeingRow(
    val partyId: String,
    val partyName: String,
    val phone: String,
    val balance: Double,
    val daysOld: Int,
    val bucket: String, // "0-30", "31-45", "45+"
    val msmeOverdue: Boolean
)

enum class ReconciliationStatus(val label: String) {
    MATCHED("Matched"),
    MISMATCHED("Mismatched"),
    MISSING_IN_BOOKS("Missing in Books"),
    MISSING_IN_EXTERNAL("Missing in Statement")
}

data class ReconciliationRow(
    val reference: String,
    val description: String,
    val externalAmount: Double,
    val bookAmount: Double?,
    val date: String,
    val status: ReconciliationStatus
)

data class OcrBillDraft(
    val supplierName: String = "",
    val supplierGstin: String = "",
    val invoiceNo: String = "",
    val invoiceDate: String = todayIsoDate(),
    val itemSummary: String = "",
    val hsnCode: String = "",
    val quantity: Double = 1.0,
    val rate: Double = 0.0,
    val gstRate: Double = 18.0,
    val taxableAmount: Double = 0.0,
    val totalAmount: Double = 0.0,
    val notes: String = ""
)
