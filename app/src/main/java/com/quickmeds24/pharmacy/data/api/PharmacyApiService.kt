package com.quickmeds24.pharmacy.data.api

import com.quickmeds24.pharmacy.data.model.KpiSummary
import com.quickmeds24.pharmacy.data.model.Order
import com.quickmeds24.pharmacy.data.model.OrderItem
import com.quickmeds24.pharmacy.data.model.OrderStatus
import com.quickmeds24.pharmacy.data.model.PharmacyProfile
import com.quickmeds24.pharmacy.data.model.SoftwareVendor

/**
 * Unified Pharmacy API Interface.
 * Implemented by [MockPharmacyApiServiceImpl] for standalone testing and easily
 * swappable with Retrofit / Ktor client against the QuickMeds24 backend.
 */
interface PharmacyApiService {
    suspend fun getOrders(): Result<List<Order>>
    suspend fun getOrderById(orderId: String): Result<Order?>
    suspend fun acceptOrder(orderId: String, confirmedItems: List<OrderItem>): Result<Order>
    suspend fun rejectOrder(orderId: String, reason: String): Result<Order>
    suspend fun updateOrderStatus(orderId: String, newStatus: OrderStatus): Result<Order>
    suspend fun getProfile(): Result<PharmacyProfile>
    suspend fun updateUpiId(newUpiId: String, holderName: String): Result<PharmacyProfile>
    suspend fun updateSoftwareVendor(vendor: SoftwareVendor, apiKey: String?): Result<PharmacyProfile>
    suspend fun toggleOnlineStatus(isOnline: Boolean): Result<PharmacyProfile>
    suspend fun getKpiSummary(): Result<KpiSummary>
    suspend fun simulateIncomingCustomerOrder(): Result<Order>
}

