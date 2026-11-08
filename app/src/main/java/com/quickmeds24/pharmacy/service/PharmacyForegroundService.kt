package com.quickmeds24.pharmacy.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import com.quickmeds24.pharmacy.IncomingOrderAlertActivity
import com.quickmeds24.pharmacy.MainActivity
import com.quickmeds24.pharmacy.R
import com.quickmeds24.pharmacy.data.repository.PharmacyRepository
import com.quickmeds24.pharmacy.util.OrderAlertManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * High-reliability Foreground Service that keeps the pharmacy counter phone active
 * in the background or when the app is swiped away.
 * Emulates Uber Driver / Swiggy partner background order listener.
 */
class PharmacyForegroundService : Service() {

    private val serviceScope = CoroutineScope(Dispatchers.Default + Job())
    private var orderListenerJob: Job? = null
    private val repository = PharmacyRepository.instance

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createPersistentNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val notification = buildPersistentNotification()
        startForeground(PERSISTENT_NOTIFICATION_ID, notification)

        startBackgroundOrderListener()

        return START_STICKY // Relaunch if killed by OS
    }

    private fun startBackgroundOrderListener() {
        orderListenerJob?.cancel()
        orderListenerJob = serviceScope.launch {
            while (isActive) {
                // Listen every 35 seconds for incoming rapid orders (Mock / API event simulator)
                delay(35_000)

                // Simulate or fetch incoming order
                val result = repository.simulateIncomingCustomerOrder()
                result.onSuccess { newOrder ->
                    wakeUpScreenAndLaunchOrderAlert(newOrder.orderId)
                }
            }
        }
    }

    private fun wakeUpScreenAndLaunchOrderAlert(orderId: String) {
        // 1. Acquire partial wake lock to guarantee CPU execution
        val powerManager = getSystemService(Context.POWER_SERVICE) as? PowerManager
        val wakeLock = powerManager?.newWakeLock(
            PowerManager.FULL_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP or PowerManager.ON_AFTER_RELEASE,
            "QuickMeds24:IncomingOrderWakeLock"
        )
        wakeLock?.acquire(15_000) // 15 seconds

        // 2. Launch full-screen alert over lock screen / background apps
        val alertIntent = IncomingOrderAlertActivity.createIntent(this, orderId)
        startActivity(alertIntent)

        // 3. Post system notification
        repository.orders.value.find { it.id == orderId || it.orderId == orderId }?.let { order ->
            OrderAlertManager.showOrderNotification(this, order)
        }
    }

    private fun createPersistentNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                SERVICE_CHANNEL_ID,
                "QuickMeds24 Counter Service",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Runs in background to immediately wake phone when an urgent order arrives"
                setShowBadge(false)
            }
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }
    }

    private fun buildPersistentNotification(): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, SERVICE_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_quickmeds_emblem)
            .setContentTitle("QuickMeds24 Partner Service: ONLINE")
            .setContentText("Listening for 5-min rapid orders • Direct 90% UPI payouts active")
            .setOngoing(true)
            .setContentIntent(pendingIntent)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    override fun onDestroy() {
        super.onDestroy()
        orderListenerJob?.cancel()
    }

    companion object {
        private const val PERSISTENT_NOTIFICATION_ID = 2401
        private const val SERVICE_CHANNEL_ID = "qm_background_service_channel"

        fun start(context: Context) {
            val intent = Intent(context, PharmacyForegroundService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, PharmacyForegroundService::class.java)
            context.stopService(intent)
        }
    }
}
