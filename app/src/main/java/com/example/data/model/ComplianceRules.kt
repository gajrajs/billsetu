package com.example.data.model

import java.util.Locale

enum class AppMode(val labelEn: String, val labelHi: String) {
    SIMPLE("Simple", "सरल"),
    ACCOUNTANT("Accountant", "अकाउंटेंट")
}

enum class AppLanguage(val code: String, val label: String) {
    EN("en", "EN"),
    HI("hi", "हिन्दी")
}

enum class BusinessVertical(
    val title: String,
    val description: String,
    val enableBatchExpiry: Boolean,
    val enableSerialImei: Boolean,
    val enableMrpBilling: Boolean,
    val enableSchemes: Boolean,
    val defaultGstRate: Double
) {
    GENERAL_RETAIL(
        title = "General Retail",
        description = "Kirana, electronics, garments & fast POS billing",
        enableBatchExpiry = false,
        enableSerialImei = true,
        enableMrpBilling = true,
        enableSchemes = false,
        defaultGstRate = 18.0
    ),
    PHARMA_FMCG(
        title = "Pharma / FMCG",
        description = "Batch numbers, expiry alerts & MRP-based billing",
        enableBatchExpiry = true,
        enableSerialImei = false,
        enableMrpBilling = true,
        enableSchemes = true,
        defaultGstRate = 12.0
    ),
    WHOLESALE_DIST(
        title = "Wholesale / Distribution",
        description = "Multi-godown transfers, distributor schemes & bulk orders",
        enableBatchExpiry = true,
        enableSerialImei = false,
        enableMrpBilling = false,
        enableSchemes = true,
        defaultGstRate = 18.0
    ),
    SERVICES_STARTUP(
        title = "Services / Startup",
        description = "Quotes, recurring invoices, TDS & client retainers",
        enableBatchExpiry = false,
        enableSerialImei = false,
        enableMrpBilling = false,
        enableSchemes = false,
        defaultGstRate = 18.0
    )
}

enum class UserRole(val title: String, val canDelete: Boolean, val canManageSettings: Boolean, val canFileGst: Boolean) {
    OWNER("Owner", true, true, true),
    ACCOUNTANT("Accountant", true, false, true),
    CA("Chartered Accountant", false, false, true),
    STAFF("Staff", false, false, false)
}

data class FeatureFlags(
    val proPlanEnabled: Boolean = true,
    val enableEinvoicing: Boolean = true,
    val enableMultiGodown: Boolean = true,
    val enablePayroll: Boolean = true,
    val enableAiOcr: Boolean = true,
    val enableBatchExpiry: Boolean = false,
    val enableSerialImei: Boolean = true
)

object ComplianceRules {
    val GST_SLABS = listOf(0.0, 5.0, 12.0, 18.0, 28.0)
    const val E_INVOICE_THRESHOLD_INR = 50_000_000.0 // ₹5 Cr turnover guideline
    const val E_WAY_BILL_THRESHOLD_INR = 50_000.0 // ₹50,000 consignment value
    const val MSME_43BH_LIMIT_DAYS = 45
    const val MSME_43BH_WARNING_DAYS = 30
    const val TDS_DEFAULT_RATE = 10.0 // Sec 194J/194C configurable baseline
    const val TCS_DEFAULT_RATE = 0.1
    const val PF_EMPLOYEE_RATE = 0.12
    const val ESI_EMPLOYEE_RATE = 0.0075
    const val PROFESSIONAL_TAX_MONTHLY = 200.0

    private val GSTIN_REGEX = Regex("^[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z]{1}[1-9A-Z]{1}Z[0-9A-Z]{1}$")
    private val HSN_REGEX = Regex("^[0-9]{4,8}$")

    fun isValidGstin(raw: String): Boolean {
        val gstin = raw.trim().uppercase(Locale.ROOT)
        if (!GSTIN_REGEX.matches(gstin)) return false
        return verifyGstinChecksum(gstin)
    }

    fun isValidHsn(raw: String): Boolean {
        val hsn = raw.trim()
        return hsn.isEmpty() || HSN_REGEX.matches(hsn)
    }

    private fun verifyGstinChecksum(gstin: String): Boolean {
        val chars = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ"
        var factor = 2
        var sum = 0
        for (i in 13 downTo 0) {
            val codePoint = chars.indexOf(gstin[i])
            if (codePoint < 0) return false
            var addend = factor * codePoint
            factor = if (factor == 2) 1 else 2
            addend = (addend / 36) + (addend % 36)
            sum += addend
        }
        val checkCodePoint = (36 - (sum % 36)) % 36
        return chars[checkCodePoint] == gstin[14]
    }

    data class GstBreakdown(
        val taxableValue: Double,
        val cgst: Double,
        val sgst: Double,
        val igst: Double,
        val roundOff: Double,
        val grandTotal: Double
    )

    fun calculateGst(
        taxableAmount: Double,
        gstRatePercent: Double,
        interState: Boolean
    ): GstBreakdown {
        val tax = taxableAmount * (gstRatePercent / 100.0)
        val cgst = if (!interState) tax / 2.0 else 0.0
        val sgst = if (!interState) tax / 2.0 else 0.0
        val igst = if (interState) tax else 0.0
        val rawTotal = taxableAmount + tax
        val rounded = kotlin.math.round(rawTotal)
        return GstBreakdown(
            taxableValue = taxableAmount,
            cgst = cgst,
            sgst = sgst,
            igst = igst,
            roundOff = rounded - rawTotal,
            grandTotal = rounded
        )
    }
}
