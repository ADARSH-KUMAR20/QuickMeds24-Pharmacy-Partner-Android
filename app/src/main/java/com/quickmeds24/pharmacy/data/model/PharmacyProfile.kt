package com.quickmeds24.pharmacy.data.model

enum class SoftwareVendor(val displayName: String, val description: String) {
    MARG_ERP("Marg ERP 9+", "Automated billing & local inventory sync via Marg API connector"),
    EVITAL_RX("eVitalRx Cloud", "Cloud pharmacy management with auto stock deduction"),
    GENERIC_CSV_API("Direct API / Custom ERP", "REST Webhooks & daily CSV inventory sync")
}

data class PharmacyProfile(
    val id: String,
    val storeName: String,
    val partnerCode: String,
    val drugLicenseNumber: String,
    val gstin: String,
    val contactPerson: String,
    val contactPhone: String,
    val address: String,
    val pincode: String,
    val isOnline: Boolean,
    val upiId: String,
    val upiHolderName: String,
    val commissionRatePct: Double = 10.0, // QuickMeds24 Flat 10%
    val partnerPayoutRatePct: Double = 90.0, // 90% direct to pharmacy
    val activeSoftwareVendor: SoftwareVendor = SoftwareVendor.MARG_ERP,
    val vendorApiKey: String = "qm_live_marg_krm_8832a",
    val autoAcceptVerifiedStock: Boolean = false
)

data class KpiSummary(
    val todayOrdersCount: Int,
    val todayGrossRevenue: Double,
    val partnerNetPayout: Double, // 90% of gross
    val avgFulfillmentMins: Double,
    val slaAdherencePct: Double,
    val pendingActionCount: Int
)

