package com.quickmeds24.pharmacy.data.model

enum class OrderStatus {
    NEW,
    PREPARING,
    OUT_FOR_DELIVERY,
    COMPLETED,
    REJECTED
}

enum class OrderRequestStatus {
    PENDING,
    ACCEPTED,
    REJECTED,
    EXPIRED
}

enum class UrgencyLevel {
    NORMAL,
    WARNING,
    URGENT
}

data class OrderItem(
    val id: String,
    val medicineName: String,
    val composition: String,
    val strength: String,
    val quantityRequested: Int,
    var quantityConfirmed: Int,
    val mrp: Double,
    var sellingPrice: Double,
    val isAvailable: Boolean = true
) {
    val subtotal: Double
        get() = quantityConfirmed * sellingPrice
}

data class Order(
    val id: String,
    val orderId: String,
    val customerArea: String,
    val distanceKm: Double,
    val itemsCount: Int,
    val estimatedTotal: Double,
    val requestedAtEpochMs: Long,
    val expiresAtEpochMs: Long,
    var status: OrderRequestStatus,
    var orderStatus: OrderStatus,
    val customerNote: String? = null,
    val items: List<OrderItem>,
    val waveNumber: Int = 1
) {
    fun getRemainingSeconds(nowEpochMs: Long = System.currentTimeMillis()): Long {
        val diffMs = expiresAtEpochMs - nowEpochMs
        return if (diffMs > 0) diffMs / 1000 else 0
    }

    fun getUrgencyLevel(nowEpochMs: Long = System.currentTimeMillis()): UrgencyLevel {
        val remaining = getRemainingSeconds(nowEpochMs)
        return when {
            remaining <= 60 -> UrgencyLevel.URGENT
            remaining <= 180 -> UrgencyLevel.WARNING
            else -> UrgencyLevel.NORMAL
        }
    }
}

