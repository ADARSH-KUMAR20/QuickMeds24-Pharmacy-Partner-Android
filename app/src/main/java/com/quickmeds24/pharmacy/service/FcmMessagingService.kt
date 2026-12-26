package com.quickmeds24.pharmacy.service

import android.content.Context
import android.os.PowerManager
import android.util.Log
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.quickmeds24.pharmacy.IncomingOrderAlertActivity
import com.quickmeds24.pharmacy.data.api.PartnerApiClient
import com.quickmeds24.pharmacy.data.api.PartnerTokenManager
import com.quickmeds24.pharmacy.data.api.RegisterDeviceTokenRequest
import com.quickmeds24.pharmacy.data.model.Order
import com.quickmeds24.pharmacy.data.model.OrderRequestStatus
import com.quickmeds24.pharmacy.data.model.OrderStatus
import com.quickmeds24.pharmacy.util.OrderAlertManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Receives high-priority FCM data pushes even when the Partner App is killed or locked.
 * Wakes the screen, replaces any previous ringing alert (never stacks!), plays the
 * Rapido/Uber-style chime (R.raw.order_chime), and launches IncomingOrderAlertActivity.
 */
class FcmMessagingService : FirebaseMessagingService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        Log.i(TAG, "New FCM token received (len=${token.length})")
        PartnerTokenManager.init(applicationContext)
        if (PartnerTokenManager.hasSession()) {
            scope.launch {
                try {
                    PartnerApiClient.api.registerDeviceToken(
                        RegisterDeviceTokenRequest(
                            fcmToken = token,
                            deviceId = android.os.Build.MODEL
                        )
                    )
                    Log.i(TAG, "FCM token synced to backend")
                } catch (e: Exception) {
                    Log.w(TAG, "Failed syncing FCM token: ${e.message}")
                }
            }
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        val data = message.data
        if (data.isEmpty()) return

        val type = data["type"] ?: return
        if (type != "NEW_ORDER") return

        val orderId = data["orderId"].orEmpty()
        val orderCode = data["orderCode"] ?: orderId.take(8)
        val requestId = data["requestId"]?.ifBlank { orderId } ?: orderId
        val waveNumber = data["waveNumber"]?.toIntOrNull() ?: 1
        val amount = data["amount"]?.toDoubleOrNull() ?: 0.0
        val deliveryArea = data["deliveryArea"] ?: "Customer Location"
        val distanceKm = data["distanceKm"]?.toDoubleOrNull() ?: 0.0

        if (!OrderAlertManager.shouldAlert(requestId, waveNumber, orderCode)) {
            Log.d(TAG, "Skipping duplicate alert for $requestId ($orderCode) wave=$waveNumber")
            return
        }

        // 1. Wake CPU & screen so locked counter phone lights up immediately
        try {
            val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
            @Suppress("DEPRECATION")
            val wl = pm?.newWakeLock(
                PowerManager.SCREEN_BRIGHT_WAKE_LOCK or
                    PowerManager.ACQUIRE_CAUSES_WAKEUP or
                    PowerManager.ON_AFTER_RELEASE,
                "QuickMeds24:FcmOrderWakeLock"
            )
            wl?.acquire(30_000L)
        } catch (_: Exception) {
        }

        val now = System.currentTimeMillis()
        val order = Order(
            id = requestId,
            orderId = orderCode,
            customerArea = deliveryArea,
            distanceKm = distanceKm,
            itemsCount = 1,
            estimatedTotal = amount,
            requestedAtEpochMs = now,
            expiresAtEpochMs = now + 180_000L,
            status = OrderRequestStatus.PENDING,
            orderStatus = OrderStatus.NEW,
            items = emptyList(),
            waveNumber = waveNumber
        )

        // 2. Replace any previous notification first (never stack!), then ring the new chime!
        OrderAlertManager.showOrderNotification(this, order)
        OrderAlertManager.startAlertSoundAndVibration(this)

        // 3. Pop open the full-screen incoming order screen over lockscreen
        try {
            val alertIntent = IncomingOrderAlertActivity.createIntent(this, requestId).apply {
                addFlags(
                    android.content.Intent.FLAG_ACTIVITY_NEW_TASK or
                        android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        android.content.Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
                )
            }
            startActivity(alertIntent)
        } catch (_: Exception) {
        }
    }

    companion object {
        private const val TAG = "PartnerFCM"
    }
}
