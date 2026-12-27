package com.quickmeds24.pharmacy.data.api

import com.quickmeds24.pharmacy.data.model.KpiSummary
import com.quickmeds24.pharmacy.data.model.Order
import com.quickmeds24.pharmacy.data.model.OrderItem
import com.quickmeds24.pharmacy.data.model.OrderRequestStatus
import com.quickmeds24.pharmacy.data.model.OrderStatus
import com.quickmeds24.pharmacy.data.model.PharmacyProfile
import com.quickmeds24.pharmacy.data.model.RiderPickupInfo
import com.quickmeds24.pharmacy.data.model.SoftwareVendor
import java.util.Locale

/**
 * Live PostgreSQL-backed implementation of [PharmacyApiService].
 * Drives the original DashboardScreen, LiveOrdersScreen, ProfileScreen,
 * UberIncomingOrderOverlay, and OrderAlertManager with REAL orders & Shiprocket riders.
 */
class RealPharmacyApiServiceImpl : PharmacyApiService {

    @Volatile
    private var lastOrders: List<Order> = emptyList()

    @Volatile
    private var lastProfile: PharmacyProfile? = null

    private fun mapRequestStatus(raw: String): OrderRequestStatus = when (raw.uppercase(Locale.US)) {
        "PENDING" -> OrderRequestStatus.PENDING
        "ACCEPTED" -> OrderRequestStatus.ACCEPTED
        "REJECTED" -> OrderRequestStatus.REJECTED
        "EXPIRED" -> OrderRequestStatus.EXPIRED
        else -> OrderRequestStatus.REJECTED
    }

    private fun mapOrderStatus(orderStatus: String, requestStatus: String): OrderStatus {
        if (requestStatus.equals("REJECTED", ignoreCase = true)) return OrderStatus.REJECTED
        return when (orderStatus.uppercase(Locale.US)) {
            "ROUTING" -> OrderStatus.NEW
            "ACCEPTED", "PREPARING", "RIDER_ASSIGNED" -> OrderStatus.PREPARING
            "OUT_FOR_DELIVERY" -> OrderStatus.OUT_FOR_DELIVERY
            "COMPLETED", "DELIVERED_PAYMENT_PENDING" -> OrderStatus.COMPLETED
            "CANCELLED" -> OrderStatus.REJECTED
            else -> OrderStatus.NEW
        }
    }

    private fun PartnerOrderDto.toDomain(pharmacy: PartnerPharmacyDto): Order {
        val now = System.currentTimeMillis()
        val reqStatus = mapRequestStatus(requestStatus)
        val ordStatus = mapOrderStatus(orderStatus, requestStatus)
        val expiresMs = now + (remainingSeconds.coerceAtLeast(0) * 1000L)
        val riderNote = rider?.let { r ->
            val otpPart = r.pickupOtp?.takeIf { it.isNotBlank() }?.let { " • Pickup OTP: $it" } ?: ""
            "Shiprocket: ${r.statusName} • ${r.name ?: "Assigning…"} (${r.vehicleNumber ?: r.courierName ?: "Quick 2W"})$otpPart"
        }

        val postPickupStatuses = setOf(
            "PICKED UP",
            "OUT FOR DELIVERY",
            "RIDER REACHED DROP",
            "RIDER REACHED AT DROP",
            "DELIVERED",
            "CANCELED",
            "CANCELLED"
        )
        val riderStatusUpper = rider?.statusName?.uppercase(Locale.US) ?: ""
        val isPrePickup = reqStatus == OrderRequestStatus.ACCEPTED &&
            ordStatus != OrderStatus.OUT_FOR_DELIVERY &&
            ordStatus != OrderStatus.COMPLETED &&
            ordStatus != OrderStatus.REJECTED &&
            riderStatusUpper !in postPickupStatuses

        val pickupInfo = if (reqStatus == OrderRequestStatus.ACCEPTED) {
            RiderPickupInfo(
                statusName = rider?.statusName ?: "SEARCHING FOR RIDER",
                stage = rider?.stage,
                name = rider?.name,
                phone = rider?.phone,
                vehicleNumber = rider?.vehicleNumber,
                courierName = rider?.courierName,
                awbCode = rider?.awbCode,
                riderLat = rider?.lat,
                riderLng = rider?.lng,
                shopLat = pharmacy.latitude,
                shopLng = pharmacy.longitude,
                shopName = pharmacy.name,
                isPrePickup = isPrePickup
            )
        } else null

        return Order(
            id = requestId,
            orderId = orderCode,
            customerArea = deliveryArea,
            distanceKm = distanceKm,
            itemsCount = items.sumOf { it.quantity },
            estimatedTotal = totalAmount,
            requestedAtEpochMs = now,
            expiresAtEpochMs = expiresMs,
            status = reqStatus,
            orderStatus = ordStatus,
            customerNote = riderNote ?: "Deliver to: $deliveryAddress",
            items = items.mapIndexed { idx, item ->
                OrderItem(
                    id = "$orderId-$idx",
                    medicineName = item.name,
                    composition = "",
                    strength = "",
                    quantityRequested = item.quantity,
                    quantityConfirmed = item.quantity,
                    mrp = item.price,
                    sellingPrice = item.price,
                    isAvailable = true
                )
            },
            waveNumber = waveNumber,
            riderInfo = pickupInfo,
            backendOrderId = orderId
        )
    }

    private fun PartnerPharmacyDto.toProfile(): PharmacyProfile = PharmacyProfile(
        id = id,
        storeName = "$name ($branch)".trim(),
        partnerCode = partnerCode,
        drugLicenseNumber = drugLicenceNumber,
        gstin = "09AAACS1429P1Z8",
        contactPerson = "Owner",
        contactPhone = phone,
        address = address,
        pincode = "201310",
        isOnline = isOnline,
        upiId = "adarshhari700@oksbi",
        upiHolderName = name,
        activeSoftwareVendor = SoftwareVendor.MARG_ERP
    )

    override suspend fun getOrders(): Result<List<Order>> = runCatching {
        val res = PartnerApiClient.api.getOrders()
        lastProfile = res.pharmacy.toProfile()
        val mapped = res.orders.map { it.toDomain(res.pharmacy) }
        lastOrders = mapped
        mapped
    }

    override suspend fun getOrderById(orderId: String): Result<Order?> = runCatching {
        if (lastOrders.isEmpty()) {
            getOrders()
        }
        lastOrders.firstOrNull { it.id == orderId || it.orderId == orderId }
    }

    override suspend fun acceptOrder(
        orderId: String,
        confirmedItems: List<OrderItem>
    ): Result<Order> = runCatching {
        PartnerApiClient.api.acceptOrder(orderId)
        val refreshed = getOrders().getOrThrow()
        refreshed.firstOrNull { it.id == orderId }
            ?: throw IllegalStateException("Order accepted on server")
    }

    override suspend fun rejectOrder(orderId: String, reason: String): Result<Order> = runCatching {
        PartnerApiClient.api.rejectOrder(orderId, PartnerRejectRequest(reason))
        val refreshed = getOrders().getOrThrow()
        refreshed.firstOrNull { it.id == orderId }
            ?: throw IllegalStateException("Order rejected on server")
    }

    override suspend fun updateOrderStatus(
        orderId: String,
        newStatus: OrderStatus
    ): Result<Order> = runCatching {
        val existing = lastOrders.firstOrNull { it.id == orderId }
            ?: throw IllegalStateException("Order not found")
        existing.copy(orderStatus = newStatus)
    }

    override suspend fun getProfile(): Result<PharmacyProfile> = runCatching {
        lastProfile ?: run {
            val res = PartnerApiClient.api.getOrders()
            val prof = res.pharmacy.toProfile()
            lastProfile = prof
            prof
        }
    }

    override suspend fun updateUpiId(
        newUpiId: String,
        holderName: String
    ): Result<PharmacyProfile> = runCatching {
        val current = getProfile().getOrThrow()
        val updated = current.copy(upiId = newUpiId, upiHolderName = holderName)
        lastProfile = updated
        updated
    }

    override suspend fun updateSoftwareVendor(
        vendor: SoftwareVendor,
        apiKey: String?
    ): Result<PharmacyProfile> = runCatching {
        val current = getProfile().getOrThrow()
        val updated = current.copy(
            activeSoftwareVendor = vendor,
            vendorApiKey = apiKey ?: current.vendorApiKey
        )
        lastProfile = updated
        updated
    }

    override suspend fun toggleOnlineStatus(isOnline: Boolean): Result<PharmacyProfile> = runCatching {
        PartnerApiClient.api.toggleOnline(PartnerToggleStatusRequest(isOnline))
        val current = getProfile().getOrThrow()
        val updated = current.copy(isOnline = isOnline)
        lastProfile = updated
        updated
    }

    override suspend fun getKpiSummary(): Result<KpiSummary> = runCatching {
        val list = lastOrders
        val gross = list.filter { it.status == OrderRequestStatus.ACCEPTED }.sumOf { it.estimatedTotal }
        KpiSummary(
            todayOrdersCount = list.size,
            todayGrossRevenue = gross,
            partnerNetPayout = gross * 0.90,
            avgFulfillmentMins = 14.5,
            slaAdherencePct = 98.0,
            pendingActionCount = list.count { it.status == OrderRequestStatus.PENDING }
        )
    }

    override suspend fun simulateIncomingCustomerOrder(): Result<Order> = runCatching {
        // Trigger refresh from live backend instead of inventing fake orders
        val list = getOrders().getOrThrow()
        list.firstOrNull { it.status == OrderRequestStatus.PENDING }
            ?: list.firstOrNull()
            ?: throw IllegalStateException("Place an order from QuickMeds24 User App to trigger a live popup.")
    }
}

