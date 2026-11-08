package com.quickmeds24.pharmacy

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import com.quickmeds24.pharmacy.data.model.Order
import com.quickmeds24.pharmacy.data.model.OrderRequestStatus
import com.quickmeds24.pharmacy.data.repository.PharmacyRepository
import com.quickmeds24.pharmacy.ui.components.UberIncomingOrderOverlay
import com.quickmeds24.pharmacy.ui.theme.QuickMeds24Theme
import com.quickmeds24.pharmacy.util.OrderAlertManager
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Dedicated Full-Screen Activity that awakens the phone from locked screen
 * or background state when a new order arrives, exactly like an incoming Uber ride / WhatsApp call.
 */
class IncomingOrderAlertActivity : ComponentActivity() {

    private val repository = PharmacyRepository.instance

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        wakeUpDeviceAndShowOnLockScreen()
        enableEdgeToEdge()

        val orderId = intent.getStringExtra(EXTRA_ORDER_ID)

        setContent {
            QuickMeds24Theme {
                val orders by repository.orders.collectAsState()
                val order = orders.find { it.id == orderId || it.orderId == orderId }
                    ?: orders.firstOrNull { it.status == OrderRequestStatus.PENDING }

                var clockMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

                LaunchedEffect(Unit) {
                    while (isActive) {
                        delay(1000)
                        clockMs = System.currentTimeMillis()
                    }
                }

                if (order != null) {
                    UberIncomingOrderOverlay(
                        order = order,
                        clockMs = clockMs,
                        onAccept = {
                            handleAccept(order)
                        },
                        onDecline = {
                            handleDecline(order)
                        }
                    )
                } else {
                    // If order was already handled or cancelled
                    finish()
                }
            }
        }
    }

    private fun wakeUpDeviceAndShowOnLockScreen() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
            val keyguardManager = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
            keyguardManager?.requestDismissKeyguard(this, null)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD or
                WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }

        window.addFlags(
            WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
            WindowManager.LayoutParams.FLAG_ALLOW_LOCK_WHILE_SCREEN_ON
        )
    }

    private fun handleAccept(order: Order) {
        OrderAlertManager.stopAlertSoundAndVibration(this)
        lifecycleScope.launch {
            repository.acceptOrder(order.id, order.items)
            val mainIntent = Intent(this@IncomingOrderAlertActivity, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra("EXTRA_NAVIGATE_TAB", "ORDERS")
                putExtra("EXTRA_ORDER_ID", order.orderId)
            }
            startActivity(mainIntent)
            finish()
        }
    }

    private fun handleDecline(order: Order) {
        OrderAlertManager.stopAlertSoundAndVibration(this)
        lifecycleScope.launch {
            repository.rejectOrder(order.id, "Declined from lockscreen alert")
            finish()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        OrderAlertManager.stopAlertSoundAndVibration(this)
    }

    companion object {
        const val EXTRA_ORDER_ID = "EXTRA_ORDER_ID"

        fun createIntent(context: Context, orderId: String): Intent {
            return Intent(context, IncomingOrderAlertActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(EXTRA_ORDER_ID, orderId)
            }
        }
    }
}
