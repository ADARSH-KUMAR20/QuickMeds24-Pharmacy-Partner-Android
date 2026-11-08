package com.quickmeds24.pharmacy.data.api

import com.quickmeds24.pharmacy.data.model.KpiSummary
import com.quickmeds24.pharmacy.data.model.Order
import com.quickmeds24.pharmacy.data.model.OrderItem
import com.quickmeds24.pharmacy.data.model.OrderRequestStatus
import com.quickmeds24.pharmacy.data.model.OrderStatus
import com.quickmeds24.pharmacy.data.model.PharmacyProfile
import com.quickmeds24.pharmacy.data.model.SoftwareVendor
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID
import kotlin.random.Random

/**
 * Thread-safe Mock Implementation with realistic Indian pharmacy seed data.
 * Emulates the QuickMeds24 backend order dispatch and 5-minute SLAs.
 */
class MockPharmacyApiServiceImpl : PharmacyApiService {

    private val mutex = Mutex()

    private var profile = PharmacyProfile(
        id = "pharm_blr_104",
        storeName = "QuickMeds Care Chemist",
        partnerCode = "QM-KA-BLR-104",
        drugLicenseNumber = "KA-BLR-20B-184920 / 21B-184921",
        gstin = "29AABCU9603R1ZM",
        contactPerson = "Ramesh Gupta (Head Pharmacist)",
        contactPhone = "+91 98450 12345",
        address = "Shop #4, 1st Cross, Koramangala 4th Block, Bengaluru, Karnataka",
        pincode = "560034",
        isOnline = true,
        upiId = "quickmeds.care@okhdfcbank",
        upiHolderName = "QuickMeds Care Chemist Pvt Ltd",
        commissionRatePct = 10.0,
        partnerPayoutRatePct = 90.0,
        activeSoftwareVendor = SoftwareVendor.MARG_ERP,
        vendorApiKey = "qm_live_marg_krm_8832a",
        autoAcceptVerifiedStock = false
    )

    private val orders = mutableListOf<Order>()

    init {
        val now = System.currentTimeMillis()

        // 1. Pending incoming order with ~4m 30s remaining
        orders.add(
            Order(
                id = "ord_001",
                orderId = "QM-8821",
                customerArea = "Koramangala 5th Block",
                distanceKm = 1.4,
                itemsCount = 4,
                estimatedTotal = 485.50,
                requestedAtEpochMs = now - 30_000,
                expiresAtEpochMs = now + 270_000, // 4.5 minutes remaining
                status = OrderRequestStatus.PENDING,
                orderStatus = OrderStatus.NEW,
                customerNote = "Please deliver urgent, high fever.",
                items = listOf(
                    OrderItem(
                        id = "item_1",
                        medicineName = "Dolo 650mg Tablet",
                        composition = "Paracetamol 650mg",
                        strength = "15 Tablets strip",
                        quantityRequested = 2,
                        quantityConfirmed = 2,
                        mrp = 33.60,
                        sellingPrice = 30.50
                    ),
                    OrderItem(
                        id = "item_2",
                        medicineName = "Augmentin 625 Duo Tablet",
                        composition = "Amoxycillin (500mg) + Clavulanic Acid (125mg)",
                        strength = "10 Tablets strip",
                        quantityRequested = 1,
                        quantityConfirmed = 1,
                        mrp = 223.50,
                        sellingPrice = 205.00
                    ),
                    OrderItem(
                        id = "item_3",
                        medicineName = "Pan-D Capsule",
                        composition = "Pantoprazole (40mg) + Domperidone (30mg)",
                        strength = "15 Capsules strip",
                        quantityRequested = 1,
                        quantityConfirmed = 1,
                        mrp = 199.00,
                        sellingPrice = 180.00
                    ),
                    OrderItem(
                        id = "item_4",
                        medicineName = "Cetirizine 10mg (Cetzine)",
                        composition = "Cetirizine Hydrochloride 10mg",
                        strength = "10 Tablets strip",
                        quantityRequested = 1,
                        quantityConfirmed = 1,
                        mrp = 44.00,
                        sellingPrice = 39.50
                    )
                )
            )
        )

        // 2. Preparing order (Accepted 8 mins ago)
        orders.add(
            Order(
                id = "ord_002",
                orderId = "QM-8819",
                customerArea = "Ejipura Main Road",
                distanceKm = 2.1,
                itemsCount = 2,
                estimatedTotal = 312.00,
                requestedAtEpochMs = now - 480_000,
                expiresAtEpochMs = now + 600_000,
                status = OrderRequestStatus.ACCEPTED,
                orderStatus = OrderStatus.PREPARING,
                customerNote = "Ring bell on 2nd floor",
                items = listOf(
                    OrderItem(
                        id = "item_5",
                        medicineName = "Azithral 500mg Tablet",
                        composition = "Azithromycin 500mg",
                        strength = "5 Tablets strip",
                        quantityRequested = 2,
                        quantityConfirmed = 2,
                        mrp = 132.00,
                        sellingPrice = 120.00
                    ),
                    OrderItem(
                        id = "item_6",
                        medicineName = "ORS Electral Sachet",
                        composition = "Oral Rehydration Salts 21.8g",
                        strength = "Pack of 3",
                        quantityRequested = 3,
                        quantityConfirmed = 3,
                        mrp = 24.00,
                        sellingPrice = 24.00
                    )
                )
            )
        )

        // 3. Out for delivery (Rider picked up)
        orders.add(
            Order(
                id = "ord_003",
                orderId = "QM-8814",
                customerArea = "HSR Layout Sector 4",
                distanceKm = 3.6,
                itemsCount = 3,
                estimatedTotal = 620.00,
                requestedAtEpochMs = now - 1200_000,
                expiresAtEpochMs = now + 600_000,
                status = OrderRequestStatus.ACCEPTED,
                orderStatus = OrderStatus.OUT_FOR_DELIVERY,
                customerNote = "Leave with security if not reachable",
                items = listOf(
                    OrderItem(
                        id = "item_7",
                        medicineName = "Glycomet-GP 1 Tablet PR",
                        composition = "Glimepiride (1mg) + Metformin (500mg)",
                        strength = "15 Tablets strip",
                        quantityRequested = 2,
                        quantityConfirmed = 2,
                        mrp = 145.00,
                        sellingPrice = 132.00
                    ),
                    OrderItem(
                        id = "item_8",
                        medicineName = "Telma 40 Tablet",
                        composition = "Telmisartan 40mg",
                        strength = "30 Tablets strip",
                        quantityRequested = 1,
                        quantityConfirmed = 1,
                        mrp = 250.00,
                        sellingPrice = 230.00
                    ),
                    OrderItem(
                        id = "item_9",
                        medicineName = "Shelcal 500mg Tablet",
                        composition = "Calcium 500mg + Vitamin D3 250 IU",
                        strength = "15 Tablets strip",
                        quantityRequested = 1,
                        quantityConfirmed = 1,
                        mrp = 135.00,
                        sellingPrice = 126.00
                    )
                )
            )
        )

        // 4. Completed order
        orders.add(
            Order(
                id = "ord_004",
                orderId = "QM-8802",
                customerArea = "Sony World Signal, Koramangala",
                distanceKm = 0.9,
                itemsCount = 1,
                estimatedTotal = 185.00,
                requestedAtEpochMs = now - 3600_000,
                expiresAtEpochMs = now - 3000_000,
                status = OrderRequestStatus.ACCEPTED,
                orderStatus = OrderStatus.COMPLETED,
                customerNote = "Thank you for fast delivery!",
                items = listOf(
                    OrderItem(
                        id = "item_10",
                        medicineName = "Volini Pain Relief Gel",
                        composition = "Diclofenac Diethylamine + Virgin Linseed Oil",
                        strength = "50g Tube",
                        quantityRequested = 1,
                        quantityConfirmed = 1,
                        mrp = 195.00,
                        sellingPrice = 185.00
                    )
                )
            )
        )
    }

    override suspend fun getOrders(): Result<List<Order>> = mutex.withLock {
        Result.success(orders.toList())
    }

    override suspend fun getOrderById(orderId: String): Result<Order?> = mutex.withLock {
        Result.success(orders.find { it.id == orderId || it.orderId == orderId })
    }

    override suspend fun acceptOrder(orderId: String, confirmedItems: List<OrderItem>): Result<Order> = mutex.withLock {
        val index = orders.indexOfFirst { it.id == orderId || it.orderId == orderId }
        if (index == -1) return Result.failure(Exception("Order $orderId not found"))

        val existing = orders[index]
        val updatedTotal = confirmedItems.sumOf { it.quantityConfirmed * it.sellingPrice }
        val updated = existing.copy(
            status = OrderRequestStatus.ACCEPTED,
            orderStatus = OrderStatus.PREPARING,
            estimatedTotal = updatedTotal,
            items = confirmedItems
        )
        orders[index] = updated
        Result.success(updated)
    }

    override suspend fun rejectOrder(orderId: String, reason: String): Result<Order> = mutex.withLock {
        val index = orders.indexOfFirst { it.id == orderId || it.orderId == orderId }
        if (index == -1) return Result.failure(Exception("Order $orderId not found"))

        val existing = orders[index]
        val updated = existing.copy(
            status = OrderRequestStatus.REJECTED,
            orderStatus = OrderStatus.REJECTED
        )
        orders[index] = updated
        Result.success(updated)
    }

    override suspend fun updateOrderStatus(orderId: String, newStatus: OrderStatus): Result<Order> = mutex.withLock {
        val index = orders.indexOfFirst { it.id == orderId || it.orderId == orderId }
        if (index == -1) return Result.failure(Exception("Order $orderId not found"))

        val existing = orders[index]
        val updated = existing.copy(orderStatus = newStatus)
        orders[index] = updated
        Result.success(updated)
    }

    override suspend fun getProfile(): Result<PharmacyProfile> = mutex.withLock {
        Result.success(profile)
    }

    override suspend fun updateUpiId(newUpiId: String, holderName: String): Result<PharmacyProfile> = mutex.withLock {
        profile = profile.copy(upiId = newUpiId.trim(), upiHolderName = holderName.trim())
        Result.success(profile)
    }

    override suspend fun updateSoftwareVendor(vendor: SoftwareVendor, apiKey: String?): Result<PharmacyProfile> = mutex.withLock {
        profile = profile.copy(
            activeSoftwareVendor = vendor,
            vendorApiKey = apiKey ?: profile.vendorApiKey
        )
        Result.success(profile)
    }

    override suspend fun toggleOnlineStatus(isOnline: Boolean): Result<PharmacyProfile> = mutex.withLock {
        profile = profile.copy(isOnline = isOnline)
        Result.success(profile)
    }

    override suspend fun getKpiSummary(): Result<KpiSummary> = mutex.withLock {
        val acceptedOrDone = orders.filter { it.status == OrderRequestStatus.ACCEPTED }
        val gross = 18460.0 + acceptedOrDone.sumOf { it.estimatedTotal }
        val netPayout = gross * (profile.partnerPayoutRatePct / 100.0) // 90% direct to partner
        val pendingCount = orders.count { it.status == OrderRequestStatus.PENDING }

        Result.success(
            KpiSummary(
                todayOrdersCount = 24 + acceptedOrDone.size,
                todayGrossRevenue = gross,
                partnerNetPayout = netPayout,
                avgFulfillmentMins = 7.2,
                slaAdherencePct = 98.4,
                pendingActionCount = pendingCount
            )
        )
    }

    override suspend fun simulateIncomingCustomerOrder(): Result<Order> = mutex.withLock {
        val orderNum = Random.nextInt(8830, 8999)
        val areas = listOf("Koramangala 3rd Block", "Indiranagar 100ft Road", "BTM 2nd Stage", "HSR Layout Sector 1", "Bellandur Green Glen")
        val sampleItems = listOf(
            OrderItem(UUID.randomUUID().toString(), "Dolo 650mg", "Paracetamol 650mg", "15 Tablets", 1, 1, 33.60, 31.00),
            OrderItem(UUID.randomUUID().toString(), "Combiflam Tablet", "Ibuprofen + Paracetamol", "20 Tablets", 1, 1, 46.50, 42.00),
            OrderItem(UUID.randomUUID().toString(), "Allegra 120mg", "Fexofenadine HCl", "10 Tablets", 1, 1, 218.00, 198.00),
            OrderItem(UUID.randomUUID().toString(), "Digene Acidity Relief Gel", "Magnesium Hydroxide + Simethicone", "200ml Mint", 1, 1, 142.00, 130.00),
            OrderItem(UUID.randomUUID().toString(), "Benadryl Cough Syrup", "Diphenhydramine HCl", "100ml Syrup", 1, 1, 135.00, 122.00)
        ).shuffled().take(Random.nextInt(1, 4))

        val now = System.currentTimeMillis()
        val total = sampleItems.sumOf { it.sellingPrice * it.quantityRequested }
        val newOrder = Order(
            id = "ord_${UUID.randomUUID().toString().take(8)}",
            orderId = "QM-$orderNum",
            customerArea = areas.random(),
            distanceKm = (Random.nextInt(8, 38) / 10.0),
            itemsCount = sampleItems.size,
            estimatedTotal = total,
            requestedAtEpochMs = now,
            expiresAtEpochMs = now + 300_000, // 5 minutes SLA countdown
            status = OrderRequestStatus.PENDING,
            orderStatus = OrderStatus.NEW,
            customerNote = "Fast 10-min delivery requested by customer",
            items = sampleItems
        )
        orders.add(0, newOrder)
        Result.success(newOrder)
    }
}

