package com.quickmeds24.pharmacy.util

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.quickmeds24.pharmacy.IncomingOrderAlertActivity
import com.quickmeds24.pharmacy.MainActivity
import com.quickmeds24.pharmacy.R
import com.quickmeds24.pharmacy.data.model.Order
import java.util.Collections

/**
 * Reliable Order Alert Manager with a crisp Rapido/Uber-style ascending chime (R.raw.order_chime).
 * - Deduplicates alerts across foreground UI polling & background ForegroundService via [shouldAlert].
 * - Uses channel ID "qm_order_ring_v2" so Android registers the custom chime sound & HIGH priority cleanly.
 */
object OrderAlertManager {

    private const val CHANNEL_ID = "qm_order_ring_v2"
    private const val CHANNEL_NAME = "Incoming Order Alerts"
    private const val CHANNEL_DESC = "High-priority chime and notification when a new customer order arrives"
    private const val ACTIVE_ALERT_NOTIFICATION_ID = 2500
    private const val MAX_RING_DURATION_MS = 15_000L

    private var mediaPlayer: MediaPlayer? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private var autoStopRunnable: Runnable? = null
    private val alertedKeys: MutableSet<String> = Collections.synchronizedSet(mutableSetOf())
    private val handledOrderIds: MutableSet<String> = Collections.synchronizedSet(mutableSetOf())

    fun shouldAlert(orderId: String, waveNumber: Int, orderCode: String? = null): Boolean {
        if (handledOrderIds.contains(orderId) || (!orderCode.isNullOrBlank() && handledOrderIds.contains(orderCode))) {
            return false
        }
        val key = "$orderId:w$waveNumber"
        val codeKey = if (!orderCode.isNullOrBlank()) "$orderCode:w$waveNumber" else null
        if (alertedKeys.contains(key) || (codeKey != null && alertedKeys.contains(codeKey))) {
            return false
        }
        alertedKeys.add(key)
        if (codeKey != null) alertedKeys.add(codeKey)
        return true
    }

    fun markOrderHandled(vararg ids: String?) {
        ids.filterNotNull().filter { it.isNotBlank() }.forEach { id ->
            handledOrderIds.add(id)
        }
    }

    fun clearAlertedCache() {
        alertedKeys.clear()
        handledOrderIds.clear()
    }

    private fun getChimeUri(context: Context): Uri =
        Uri.parse("android.resource://${context.packageName}/${R.raw.order_chime}")

    fun initChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val audioAttributes = AudioAttributes.Builder()
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                .build()

            val channel = NotificationChannel(
                CHANNEL_ID,
                CHANNEL_NAME,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = CHANNEL_DESC
                enableLights(true)
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 220, 120, 220)
                setSound(getChimeUri(context), audioAttributes)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                setBypassDnd(true)
            }

            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }
    }

    fun showOrderNotification(context: Context, order: Order) {
        initChannel(context)
        acquireWakeLock(context)

        val openOrdersIntent = android.content.Intent(context, MainActivity::class.java).apply {
            flags = android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("EXTRA_NAVIGATE_TAB", "ORDERS")
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            order.orderId.hashCode(),
            openOrdersIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val fullScreenIntent = IncomingOrderAlertActivity.createIntent(context, order.orderId)
        val fullScreenPendingIntent = PendingIntent.getActivity(
            context,
            (order.orderId + "_fs").hashCode(),
            fullScreenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val netPayout = order.estimatedTotal * 0.90
        val waveTag = if (order.waveNumber > 1) " • Reminder #${order.waveNumber}" else ""

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_quickmeds_emblem)
            .setContentTitle("New Order #${order.orderId} • ₹${"%.0f".format(order.estimatedTotal)}")
            .setContentText("${order.customerArea} (${order.distanceKm} km) • Payout ₹${"%.0f".format(netPayout)}$waveTag")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setOngoing(true)
            .setSound(getChimeUri(context))
            .setVibrate(longArrayOf(0, 220, 120, 220))
            .setContentIntent(contentPendingIntent)
            .setFullScreenIntent(fullScreenPendingIntent, true)
            .build()

        // Stop any previous alert chime/notification so alerts never stack on top of each other
        stopAlertSoundAndVibration(context)
        try {
            NotificationManagerCompat.from(context).cancel(ACTIVE_ALERT_NOTIFICATION_ID)
        } catch (_: Exception) {
        }

        try {
            NotificationManagerCompat.from(context).notify(ACTIVE_ALERT_NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
        }
    }

    fun cancelOrderNotification(context: Context, @Suppress("UNUSED_PARAMETER") orderId: String) {
        stopAlertSoundAndVibration(context)
        try {
            NotificationManagerCompat.from(context).cancel(ACTIVE_ALERT_NOTIFICATION_ID)
        } catch (_: Exception) {
        }
    }

    /**
     * Plays the crisp chime (capped at 15s auto-stop) + a single short double-buzz vibration
     * (repeat = -1) so the phone NEVER vibrates continuously or gets stuck ringing!
     */
    fun startAlertSoundAndVibration(context: Context) {
        val appCtx = context.applicationContext
        // Cancel any previous auto-stop timer first
        autoStopRunnable?.let { mainHandler.removeCallbacks(it) }
        try {
            if (mediaPlayer == null) {
                mediaPlayer = MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ALARM)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    setDataSource(appCtx, getChimeUri(appCtx))
                    isLooping = true
                    setVolume(0.90f, 0.90f)
                    prepare()
                    start()
                }
            }
        } catch (_: Exception) {
        }

        // One clean double-buzz (repeat = -1) instead of infinite loop (repeat = 0)
        try {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (appCtx.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                appCtx.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            vibrator?.cancel()
            val timings = longArrayOf(0, 220, 120, 220)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator?.vibrate(VibrationEffect.createWaveform(timings, -1))
            } else {
                @Suppress("DEPRECATION")
                vibrator?.vibrate(timings, -1)
            }
        } catch (_: Exception) {
        }

        // Hard safety auto-stop after 15 seconds so chime/vibration can NEVER run endlessly
        val stopTask = Runnable { stopAlertSoundAndVibration(appCtx) }
        autoStopRunnable = stopTask
        mainHandler.postDelayed(stopTask, MAX_RING_DURATION_MS)
    }

    fun stopAlertSoundAndVibration(context: Context) {
        autoStopRunnable?.let { mainHandler.removeCallbacks(it) }
        autoStopRunnable = null
        try {
            mediaPlayer?.let { p ->
                if (p.isPlaying) p.stop()
                p.reset()
                p.release()
            }
            mediaPlayer = null
        } catch (_: Exception) {
        }

        try {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            vibrator?.cancel()
        } catch (_: Exception) {
        }
    }

    private fun acquireWakeLock(context: Context) {
        try {
            val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            @Suppress("DEPRECATION")
            val wakeLock = powerManager?.newWakeLock(
                PowerManager.SCREEN_BRIGHT_WAKE_LOCK or
                    PowerManager.ACQUIRE_CAUSES_WAKEUP or
                    PowerManager.ON_AFTER_RELEASE,
                "QuickMeds24:OrderAlertWakeLock"
            )
            wakeLock?.acquire(15_000)
        } catch (_: Exception) {
        }
    }
}
