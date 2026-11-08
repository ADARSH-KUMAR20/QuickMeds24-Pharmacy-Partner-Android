package com.quickmeds24.pharmacy.ui.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.quickmeds24.pharmacy.data.model.KpiSummary
import com.quickmeds24.pharmacy.data.model.Order
import com.quickmeds24.pharmacy.data.model.OrderItem
import com.quickmeds24.pharmacy.data.model.OrderRequestStatus
import com.quickmeds24.pharmacy.data.model.OrderStatus
import com.quickmeds24.pharmacy.data.repository.PharmacyRepository
import com.quickmeds24.pharmacy.receiver.OrderAlarmReceiver
import com.quickmeds24.pharmacy.service.PharmacyForegroundService
import com.quickmeds24.pharmacy.util.OrderAlertManager
import kotlinx.coroutines.Job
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

    // Uber-Style incoming order alert modal
    private val _incomingUberAlert = MutableStateFlow<Order?>(null)
    val incomingUberAlert: StateFlow<Order?> = _incomingUberAlert.asStateFlow()

    // Background service running status
    private val _isForegroundServiceActive = MutableStateFlow(false)
    val isForegroundServiceActive: StateFlow<Boolean> = _isForegroundServiceActive.asStateFlow()

    // Status message for killed app alarm test
    private val _killedAppTestStatus = MutableStateFlow<String?>(null)
    val killedAppTestStatus: StateFlow<String?> = _killedAppTestStatus.asStateFlow()

    // Auto-order timer simulator
    private val _isAutoTimerRunning = MutableStateFlow(false)
    val isAutoTimerRunning: StateFlow<Boolean> = _isAutoTimerRunning.asStateFlow()
    private var autoTimerJob: Job? = null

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

    fun dismissUberAlert() {
        _incomingUberAlert.value = null
    }

    fun acceptFromUberAlert(order: Order) {
        _incomingUberAlert.value = null
        _orderToConfirm.value = order
    }

    fun declineFromUberAlert(order: Order) {
        _incomingUberAlert.value = null
        _orderToReject.value = order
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

    /**
     * Simulates an incoming customer order, triggers Android system notification,
     * and awakens the Uber-style high urgency alert overlay on screen.
     */
    fun simulateCustomerOrder(context: Context? = null) {
        viewModelScope.launch {
            val result = repository.simulateIncomingCustomerOrder()
            result.onSuccess { newOrder ->
                _incomingUberAlert.value = newOrder
                _selectedTab.value = OrderFilterTab.PENDING

                context?.let {
                    OrderAlertManager.showOrderNotification(it, newOrder)
                }
            }
        }
    }

    /**
     * Toggles the background Foreground Service like Uber Driver / Swiggy Partner.
     * Keeps running when minimized or screen off.
     */
    fun toggleForegroundService(context: Context) {
        if (_isForegroundServiceActive.value) {
            PharmacyForegroundService.stop(context)
            _isForegroundServiceActive.value = false
        } else {
            PharmacyForegroundService.start(context)
            _isForegroundServiceActive.value = true
        }
    }

    /**
     * Tests app killed scenario: Schedules an Alarm via Android's AlarmManager for 15 seconds.
     * Pharmacist can swipe away / kill the app and lock the screen.
     * When 15 seconds hit, the system wakes the phone, turns on the screen, and launches the alert!
     */
    fun scheduleKilledAppTest(context: Context, delaySeconds: Int = 15) {
        try {
            OrderAlarmReceiver.scheduleAlarm(context, delaySeconds * 1000L)
            _killedAppTestStatus.value = "Alarm scheduled in ${delaySeconds}s! Kill/swipe app away & lock screen now."
        } catch (e: Exception) {
            _killedAppTestStatus.value = "Failed: ${e.message}"
        }

        viewModelScope.launch {
            delay(10_000)
            _killedAppTestStatus.value = null
        }
    }

    /**
     * Toggles an automated timer that generates customer orders every 35 seconds.
     */
    fun toggleAutoTimer(context: Context) {
        if (_isAutoTimerRunning.value) {
            autoTimerJob?.cancel()
            autoTimerJob = null
            _isAutoTimerRunning.value = false
        } else {
            _isAutoTimerRunning.value = true
            autoTimerJob = viewModelScope.launch {
                while (isActive) {
                    delay(35_000)
                    simulateCustomerOrder(context)
                }
            }
        }
    }

    fun refresh() {
        viewModelScope.launch {
            repository.refreshAll()
        }
    }
}
