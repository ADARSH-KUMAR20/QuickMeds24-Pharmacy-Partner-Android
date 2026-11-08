package com.quickmeds24.pharmacy.util

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.quickmeds24.pharmacy.MainActivity
import com.quickmeds24.pharmacy.R
import com.quickmeds24.pharmacy.data.model.Order

/**
 * Handles high-priority Uber-style sound, vibration, and local notifications
 * when an incoming rapid delivery order arrives.
 */
object OrderAlertManager {

    private const val CHANNEL_ID = "qm_high_priority_orders"
    private const val CHANNEL_NAME = "QuickMeds24 Rapid Orders"
    private const val CHANNEL_DESC = "Heads-up alert sound and vibrations for incoming 5-min pharmacy orders"

    private var currentRingtone: Ringtone? = null
    private var isVibrating = false

    fun initChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val audioAttributes = AudioAttributes.Builder()
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                .build()

            val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            val vibrationPattern = longArrayOf(0, 450, 200, 450, 600)

            val channel = NotificationChannel(
                CHANNEL_ID,
                CHANNEL_NAME,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = CHANNEL_DESC
                enableLights(true)
                enableVibration(true)
                this.vibrationPattern = vibrationPattern
                setSound(soundUri, audioAttributes)
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
            }

            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(channel)
        }
    }

    fun showOrderNotification(context: Context, order: Order) {
        initChannel(context)

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("EXTRA_ORDER_ID", order.orderId)
        }

        val pendingIntent = PendingIntent.getActivity(
            context,
            order.orderId.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val netPayout = order.estimatedTotal * 0.90

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_quickmeds_emblem)
            .setContentTitle("⚡ NEW ORDER: ${order.orderId} (₹${"%.0f".format(order.estimatedTotal)})")
            .setContentText("${order.customerArea} • Net Payout: ₹${"%.0f".format(netPayout)} • Accept within 5 mins")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setSound(soundUri)
            .setVibrate(longArrayOf(0, 450, 200, 450, 600))
            .setContentIntent(pendingIntent)
            .setFullScreenIntent(pendingIntent, true) // Heads-up display

        try {
            NotificationManagerCompat.from(context).notify(order.orderId.hashCode(), builder.build())
        } catch (e: SecurityException) {
            // Android 13+ permission not yet granted by user
        }
    }

    fun startAlertSoundAndVibration(context: Context) {
        // 1. Audio tone
        try {
            if (currentRingtone == null || !currentRingtone!!.isPlaying) {
                val alertUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                currentRingtone = RingtoneManager.getRingtone(context.applicationContext, alertUri)
                currentRingtone?.play()
            }
        } catch (_: Exception) {}

        // 2. Continuous alert vibration pattern (Uber style)
        try {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }

            vibrator?.let { v ->
                val timings = longArrayOf(0, 400, 200, 400, 700)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    val effect = VibrationEffect.createWaveform(timings, 0) // 0 = repeat
                    v.vibrate(effect)
                } else {
                    @Suppress("DEPRECATION")
                    v.vibrate(timings, 0)
                }
                isVibrating = true
            }
        } catch (_: Exception) {}
    }

    fun stopAlertSoundAndVibration(context: Context) {
        try {
            if (currentRingtone?.isPlaying == true) {
                currentRingtone?.stop()
            }
            currentRingtone = null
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
}

