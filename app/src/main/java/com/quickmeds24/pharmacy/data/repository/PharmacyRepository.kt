package com.quickmeds24.pharmacy.data.repository

import com.quickmeds24.pharmacy.data.api.MockPharmacyApiServiceImpl
import com.quickmeds24.pharmacy.data.api.PharmacyApiService
import com.quickmeds24.pharmacy.data.model.KpiSummary
import com.quickmeds24.pharmacy.data.model.Order
import com.quickmeds24.pharmacy.data.model.OrderItem
import com.quickmeds24.pharmacy.data.model.OrderStatus
import com.quickmeds24.pharmacy.data.model.PharmacyProfile
import com.quickmeds24.pharmacy.data.model.SoftwareVendor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Single source of truth repository managing state flows for the QuickMeds24 Pharmacy App.
 */
class PharmacyRepository(
    private val apiService: PharmacyApiService = MockPharmacyApiServiceImpl()
) {
    private val _orders = MutableStateFlow<List<Order>>(emptyList())
    val orders: StateFlow<List<Order>> = _orders.asStateFlow()

    private val _profile = MutableStateFlow<PharmacyProfile?>(null)
    val profile: StateFlow<PharmacyProfile?> = _profile.asStateFlow()

    private val _kpiSummary = MutableStateFlow<KpiSummary?>(null)
    val kpiSummary: StateFlow<KpiSummary?> = _kpiSummary.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    suspend fun refreshAll() {
        _isLoading.value = true
        try {
            apiService.getOrders().onSuccess { _orders.value = it }
            apiService.getProfile().onSuccess { _profile.value = it }
            apiService.getKpiSummary().onSuccess { _kpiSummary.value = it }
        } finally {
            _isLoading.value = false
        }
    }

    suspend fun acceptOrder(orderId: String, items: List<OrderItem>): Result<Order> {
        val result = apiService.acceptOrder(orderId, items)
        if (result.isSuccess) {
            refreshAll()
        }
        return result
    }

    suspend fun rejectOrder(orderId: String, reason: String): Result<Order> {
        val result = apiService.rejectOrder(orderId, reason)
        if (result.isSuccess) {
            refreshAll()
        }
        return result
    }

    suspend fun updateOrderStatus(orderId: String, newStatus: OrderStatus): Result<Order> {
        val result = apiService.updateOrderStatus(orderId, newStatus)
        if (result.isSuccess) {
            refreshAll()
        }
        return result
    }

    suspend fun updateUpiId(newUpi: String, holderName: String): Result<PharmacyProfile> {
        val result = apiService.updateUpiId(newUpi, holderName)
        if (result.isSuccess) {
            _profile.value = result.getOrNull()
        }
        return result
    }

    suspend fun updateSoftwareVendor(vendor: SoftwareVendor, apiKey: String?): Result<PharmacyProfile> {
        val result = apiService.updateSoftwareVendor(vendor, apiKey)
        if (result.isSuccess) {
            _profile.value = result.getOrNull()
        }
        return result
    }

    suspend fun toggleOnlineStatus(isOnline: Boolean): Result<PharmacyProfile> {
        val result = apiService.toggleOnlineStatus(isOnline)
        if (result.isSuccess) {
            _profile.value = result.getOrNull()
        }
        return result
    }

    suspend fun simulateIncomingCustomerOrder(): Result<Order> {
        val result = apiService.simulateIncomingCustomerOrder()
        if (result.isSuccess) {
            refreshAll()
        }
        return result
    }

    companion object {
        // App-wide singleton instance for simple DI without heavy frameworks
        val instance: PharmacyRepository by lazy {
            PharmacyRepository()
        }
    }
}

