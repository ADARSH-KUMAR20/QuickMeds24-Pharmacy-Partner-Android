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
import com.quickmeds24.pharmacy.util.PermissionHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Astrotalk / Uber style Foreground Service that keeps the pharmacy counter phone active
 * in the background or when the app is minimized.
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
                try {
                    if (com.quickmeds24.pharmacy.data.api.PartnerTokenManager.hasSession()) {
                        repository.refreshAll()
                        val newestPending = repository.orders.value.firstOrNull {
                            it.status == com.quickmeds24.pharmacy.data.model.OrderRequestStatus.PENDING
                        }
                        if (newestPending == null) {
                            OrderAlertManager.stopAlertSoundAndVibration(this@PharmacyForegroundService)
                        } else if (OrderAlertManager.shouldAlert(newestPending.id, newestPending.waveNumber, newestPending.orderId)) {
                            wakeUpScreenAndLaunchOrderAlert(newestPending.id)
                        }
                    }
                } catch (_: Exception) {
                }
                delay(4_000L)
            }
        }
    }

    private fun wakeUpScreenAndLaunchOrderAlert(orderId: String) {
        // 1. Physically turn screen ON and wake CPU
        val powerManager = getSystemService(Context.POWER_SERVICE) as? PowerManager
        @Suppress("DEPRECATION")
        val wakeLock = powerManager?.newWakeLock(
            PowerManager.SCREEN_BRIGHT_WAKE_LOCK or
            PowerManager.ACQUIRE_CAUSES_WAKEUP or
            PowerManager.ON_AFTER_RELEASE,
            "QuickMeds24:IncomingOrderWakeLock"
        )
        wakeLock?.acquire(30_000)

        // 2. Stop previous alert & post replacement system heads-up notification
        val order = repository.orders.value.find { it.id == orderId || it.orderId == orderId }
        if (order != null) {
            OrderAlertManager.showOrderNotification(this, order)
        } else {
            OrderAlertManager.stopAlertSoundAndVibration(this)
        }

        // 3. Play looping Rapido/Uber-style chime and vibrate
        OrderAlertManager.startAlertSoundAndVibration(this)

        // 4. If overlay permission is enabled or on screen, launch directly over other apps
        val alertIntent = IncomingOrderAlertActivity.createIntent(this, orderId).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
            )
        }
        try {
            startActivity(alertIntent)
        } catch (_: Exception) {}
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
            .setContentText("Listening for rapid customer orders (5-min SLA dispatch)")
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
