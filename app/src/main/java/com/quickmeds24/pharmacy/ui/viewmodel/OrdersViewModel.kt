package com.quickmeds24.pharmacy.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.quickmeds24.pharmacy.data.model.KpiSummary
import com.quickmeds24.pharmacy.data.model.Order
import com.quickmeds24.pharmacy.data.model.OrderItem
import com.quickmeds24.pharmacy.data.model.OrderRequestStatus
import com.quickmeds24.pharmacy.data.model.OrderStatus
import com.quickmeds24.pharmacy.data.repository.PharmacyRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class OrderFilterTab(val label: String) {
    PENDING("Pending SLA"),
    ALL("All Orders"),
    PREPARING("Preparing"),
    TRANSIT("Out for Delivery"),
    COMPLETED("Completed")
}

class OrdersViewModel(
    private val repository: PharmacyRepository = PharmacyRepository.instance
) : ViewModel() {

    val orders: StateFlow<List<Order>> = repository.orders
    val kpiSummary: StateFlow<KpiSummary?> = repository.kpiSummary
    val isLoading: StateFlow<Boolean> = repository.isLoading

    private val _selectedTab = MutableStateFlow(OrderFilterTab.PENDING)
    val selectedTab: StateFlow<OrderFilterTab> = _selectedTab.asStateFlow()

    // 1-second dynamic clock for real-time SLA countdowns & urgency badges
    private val _currentClockMs = MutableStateFlow(System.currentTimeMillis())
    val currentClockMs: StateFlow<Long> = _currentClockMs.asStateFlow()

    private val _orderToConfirm = MutableStateFlow<Order?>(null)
    val orderToConfirm: StateFlow<Order?> = _orderToConfirm.asStateFlow()

    private val _orderToReject = MutableStateFlow<Order?>(null)
    val orderToReject: StateFlow<Order?> = _orderToReject.asStateFlow()

    val filteredOrders: StateFlow<List<Order>> = combine(orders, selectedTab) { list, tab ->
        when (tab) {
            OrderFilterTab.PENDING -> list.filter { it.status == OrderRequestStatus.PENDING }
            OrderFilterTab.ALL -> list
            OrderFilterTab.PREPARING -> list.filter { it.orderStatus == OrderStatus.PREPARING }
            OrderFilterTab.TRANSIT -> list.filter { it.orderStatus == OrderStatus.OUT_FOR_DELIVERY }
            OrderFilterTab.COMPLETED -> list.filter { it.orderStatus == OrderStatus.COMPLETED }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val pendingCount: StateFlow<Int> = orders.combine(_currentClockMs) { list, _ ->
        list.count { it.status == OrderRequestStatus.PENDING }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    init {
        viewModelScope.launch {
            repository.refreshAll()
        }

        // SLA countdown ticker
        viewModelScope.launch {
            while (isActive) {
                delay(1000)
                _currentClockMs.value = System.currentTimeMillis()
            }
        }
    }

    fun selectTab(tab: OrderFilterTab) {
        _selectedTab.value = tab
    }

    fun promptAcceptOrder(order: Order) {
        _orderToConfirm.value = order
    }

    fun dismissAcceptDialog() {
        _orderToConfirm.value = null
    }

    fun promptRejectOrder(order: Order) {
        _orderToReject.value = order
    }

    fun dismissRejectDialog() {
        _orderToReject.value = null
    }

    fun confirmAccept(orderId: String, items: List<OrderItem>) {
        viewModelScope.launch {
            repository.acceptOrder(orderId, items)
            _orderToConfirm.value = null
        }
    }

    fun confirmReject(orderId: String, reason: String) {
        viewModelScope.launch {
            repository.rejectOrder(orderId, reason)
            _orderToReject.value = null
        }
    }

    fun advanceStatus(orderId: String, nextStatus: OrderStatus) {
        viewModelScope.launch {
            repository.updateOrderStatus(orderId, nextStatus)
        }
    }

    fun simulateCustomerOrder() {
        viewModelScope.launch {
            repository.simulateIncomingCustomerOrder()
            // Auto switch tab to pending if new order arrives
            _selectedTab.value = OrderFilterTab.PENDING
        }
    }

    fun refresh() {
        viewModelScope.launch {
            repository.refreshAll()
        }
    }
}

