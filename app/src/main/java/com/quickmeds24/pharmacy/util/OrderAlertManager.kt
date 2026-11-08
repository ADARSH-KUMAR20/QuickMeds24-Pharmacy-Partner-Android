package com.quickmeds24.pharmacy.util

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.quickmeds24.pharmacy.IncomingOrderAlertActivity
import com.quickmeds24.pharmacy.R
import com.quickmeds24.pharmacy.data.model.Order

/**
 * Emergency Order Alert Manager (Astrotalk / Uber style).
 * Uses Alarm Audio Streams, CPU WakeLocks, and Full-Screen Intents to awaken
 * the device over any running app or locked screen.
 */
object OrderAlertManager {

    private const val CHANNEL_ID = "qm_emergency_rapid_orders"
    private const val CHANNEL_NAME = "QuickMeds24 Emergency Orders"
    private const val CHANNEL_DESC = "Emergency audio siren & haptic vibrations for 5-minute rapid medicine deliveries"

    private var mediaPlayer: MediaPlayer? = null
    private var isVibrating = false

    fun initChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val audioAttributes = AudioAttributes.Builder()
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .setUsage(AudioAttributes.USAGE_ALARM)
                .build()

            val alarmSoundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)

            val vibrationPattern = longArrayOf(0, 600, 200, 600, 400)

            val channel = NotificationChannel(
                CHANNEL_ID,
                CHANNEL_NAME,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = CHANNEL_DESC
                enableLights(true)
                enableVibration(true)
                this.vibrationPattern = vibrationPattern
                setSound(alarmSoundUri, audioAttributes)
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
                setBypassDnd(true)
            }

            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(channel)
        }
    }

    /**
     * Wakes the physical screen and displays the notification + heads-up full screen alert.
     */
    fun showOrderNotification(context: Context, order: Order) {
        initChannel(context)

        // Wake the CPU and turn screen ON
        acquireWakeLock(context)

        // The intent MUST target IncomingOrderAlertActivity so Android pops it above other apps / lockscreen
        val fullScreenIntent = IncomingOrderAlertActivity.createIntent(context, order.orderId)
        val pendingIntent = PendingIntent.getActivity(
            context,
            order.orderId.hashCode(),
            fullScreenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)

        val netPayout = order.estimatedTotal * 0.90

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_quickmeds_emblem)
            .setContentTitle("🚨 NEW ORDER: ${order.orderId} (₹${"%.0f".format(order.estimatedTotal)})")
            .setContentText("${order.customerArea} • YOU EARN ₹${"%.0f".format(netPayout)} • 5-min SLA")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setOngoing(true)
            .setSound(soundUri)
            .setVibrate(longArrayOf(0, 600, 200, 600, 400))
            .setContentIntent(pendingIntent)
            .setFullScreenIntent(pendingIntent, true) // Heads-Up / Above Other Apps Display

        try {
            NotificationManagerCompat.from(context).notify(order.orderId.hashCode(), builder.build())
        } catch (_: SecurityException) {}

        // If overlay permission is granted (Astrotalk style), directly launch activity over other apps!
        if (PermissionHelper.canDrawOverlays(context)) {
            try {
                context.startActivity(fullScreenIntent)
            } catch (_: Exception) {}
        }
    }

    /**
     * Starts looping alarm sound through the hardware ALARM audio stream
     * so it sounds loudly even when media is playing in other apps.
     */
    fun startAlertSoundAndVibration(context: Context) {
        // 1. MediaPlayer with USAGE_ALARM (Rings like emergency call / alarm)
        try {
            if (mediaPlayer == null) {
                val alarmUri: Uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

                mediaPlayer = MediaPlayer().apply {
                    setDataSource(context.applicationContext, alarmUri)
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ALARM)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    isLooping = true
                    prepare()
                    start()
                }
            }
        } catch (_: Exception) {}

        // 2. Continuous Emergency Vibration Pattern (Uber / Astrotalk buzz)
        try {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }

            vibrator?.let { v ->
                val timings = longArrayOf(0, 500, 200, 500, 500)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    val effect = VibrationEffect.createWaveform(timings, 0) // 0 = continuous loop
                    v.vibrate(effect)
                } else {
                    @Suppress("DEPRECATION")
                    v.vibrate(timings, 0)
                }
                isVibrating = true
            }
        } catch (_: Exception) {}
    }

    /**
     * Stops the siren and vibration immediately when the pharmacist accepts or declines.
     */
    fun stopAlertSoundAndVibration(context: Context) {
        try {
            mediaPlayer?.let { player ->
                if (player.isPlaying) {
                    player.stop()
                }
                player.reset()
                player.release()
            }
            mediaPlayer = null
        } catch (_: Exception) {}

        try {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            vibrator?.cancel()
            isVibrating = false
        } catch (_: Exception) {}
    }

    private fun acquireWakeLock(context: Context) {
        try {
            val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            @Suppress("DEPRECATION")
            val wakeLock = powerManager?.newWakeLock(
                PowerManager.SCREEN_BRIGHT_WAKE_LOCK or
                PowerManager.ACQUIRE_CAUSES_WAKEUP or
                PowerManager.ON_AFTER_RELEASE,
                "QuickMeds24:EmergencyOrderWakeLock"
            )
            wakeLock?.acquire(15_000)
        } catch (_: Exception) {}
    }
}
