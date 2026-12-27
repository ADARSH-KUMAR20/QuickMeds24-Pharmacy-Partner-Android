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
    LIVE("Live"),
    ORDERS("Orders")
}

class OrdersViewModel(
    private val repository: PharmacyRepository = PharmacyRepository.instance
) : ViewModel() {

    val orders: StateFlow<List<Order>> = repository.orders
    val kpiSummary: StateFlow<KpiSummary?> = repository.kpiSummary
    val isLoading: StateFlow<Boolean> = repository.isLoading

    private val _selectedTab = MutableStateFlow(OrderFilterTab.LIVE)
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

    // Auto-order timer simulator & live backend polling
    private val _isAutoTimerRunning = MutableStateFlow(false)
    val isAutoTimerRunning: StateFlow<Boolean> = _isAutoTimerRunning.asStateFlow()
    private var autoTimerJob: Job? = null
    private var livePollJob: Job? = null
    private val alertedOrderIds = mutableSetOf<String>()

    private val _orderToConfirm = MutableStateFlow<Order?>(null)
    val orderToConfirm: StateFlow<Order?> = _orderToConfirm.asStateFlow()

    private val _orderToReject = MutableStateFlow<Order?>(null)
    val orderToReject: StateFlow<Order?> = _orderToReject.asStateFlow()

    val filteredOrders: StateFlow<List<Order>> = combine(orders, selectedTab) { list, tab ->
        when (tab) {
            OrderFilterTab.LIVE -> list.filter { it.status == OrderRequestStatus.PENDING }
            OrderFilterTab.ORDERS -> list.filter { it.status != OrderRequestStatus.PENDING }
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

    /**
     * Polls PostgreSQL every 3s for real incoming customer orders.
     * Whenever a new PENDING order arrives, triggers the ORIGINAL:
     * 1. UberIncomingOrderOverlay full-screen alert inside the app
     * 2. OrderAlertManager.showOrderNotification (notification + lockscreen wakeup + siren/vibration)
     */
    fun startLiveOrderPolling(context: Context) {
        if (livePollJob?.isActive == true) return
        livePollJob = viewModelScope.launch {
            while (isActive) {
                repository.refreshAll()
                val newestPending = repository.orders.value.firstOrNull {
                    it.status == OrderRequestStatus.PENDING
                }
                if (newestPending == null) {
                    OrderAlertManager.stopAlertSoundAndVibration(context)
                } else if (OrderAlertManager.shouldAlert(newestPending.id, newestPending.waveNumber, newestPending.orderId)) {
                    // Always stop & replace the previous alert before firing the new one (never stack!)
                    OrderAlertManager.stopAlertSoundAndVibration(context)
                    OrderAlertManager.cancelOrderNotification(context, newestPending.id)
                    _incomingUberAlert.value = null
                    _incomingUberAlert.value = newestPending
                    _selectedTab.value = OrderFilterTab.LIVE
                    OrderAlertManager.showOrderNotification(context, newestPending)
                    OrderAlertManager.startAlertSoundAndVibration(context)
                }
                delay(3000L)
            }
        }
    }

    fun dismissUberAlert(context: Context? = null) {
        _incomingUberAlert.value = null
        context?.let { OrderAlertManager.stopAlertSoundAndVibration(it) }
    }

    fun acceptFromUberAlert(order: Order, context: Context? = null) {
        _incomingUberAlert.value = null
        context?.let { OrderAlertManager.stopAlertSoundAndVibration(it) }
        _orderToConfirm.value = order
    }

    fun declineFromUberAlert(order: Order, context: Context? = null) {
        _incomingUberAlert.value = null
        context?.let { OrderAlertManager.stopAlertSoundAndVibration(it) }
        _orderToReject.value = order
    }

    fun confirmAccept(orderId: String, items: List<OrderItem>, context: Context? = null) {
        viewModelScope.launch {
            val matchedCode = orders.value.firstOrNull { it.id == orderId }?.orderId
            OrderAlertManager.markOrderHandled(orderId, matchedCode)
            context?.let {
                OrderAlertManager.stopAlertSoundAndVibration(it)
                OrderAlertManager.cancelOrderNotification(it, orderId)
            }
            repository.acceptOrder(orderId, items)
            _orderToConfirm.value = null
            // Once accepted & handed to Shiprocket rider, shift user straight to "Orders" tab
            _selectedTab.value = OrderFilterTab.ORDERS
        }
    }

    fun confirmReject(orderId: String, reason: String, context: Context? = null) {
        viewModelScope.launch {
            val matchedCode = orders.value.firstOrNull { it.id == orderId }?.orderId
            OrderAlertManager.markOrderHandled(orderId, matchedCode)
            context?.let {
                OrderAlertManager.stopAlertSoundAndVibration(it)
                OrderAlertManager.cancelOrderNotification(it, orderId)
            }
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
                _selectedTab.value = OrderFilterTab.LIVE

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
