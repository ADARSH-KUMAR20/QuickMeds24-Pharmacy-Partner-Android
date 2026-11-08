package com.quickmeds24.pharmacy.receiver

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import android.util.Log
import com.quickmeds24.pharmacy.IncomingOrderAlertActivity
import com.quickmeds24.pharmacy.MainActivity
import com.quickmeds24.pharmacy.data.repository.PharmacyRepository
import com.quickmeds24.pharmacy.util.OrderAlertManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Astrotalk / AlarmClock style BroadcastReceiver.
 * Uses setAlarmClock() to guarantee that even if the app was completely killed / swiped away,
 * the Linux kernel / Android OS physically wakes up the device, turns the screen on,
 * sounds the siren, and launches the full-screen order accept screen over other apps.
 */
class OrderAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()

        // 1. Physically turn the screen ON and wake CPU
        val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        @Suppress("DEPRECATION")
        val wakeLock = powerManager?.newWakeLock(
            PowerManager.SCREEN_BRIGHT_WAKE_LOCK or
            PowerManager.ACQUIRE_CAUSES_WAKEUP or
            PowerManager.ON_AFTER_RELEASE,
            "QuickMeds24:KilledAppAlarmWakeLock"
        )
        try {
            wakeLock?.acquire(30_000)
        } catch (_: Exception) {}

        // 2. Play emergency alarm tone and vibrate immediately
        try {
            OrderAlertManager.startAlertSoundAndVibration(context)
        } catch (_: Exception) {}

        // 3. Generate the incoming order & launch full screen UI
        CoroutineScope(Dispatchers.Main).launch {
            try {
                val repository = PharmacyRepository.instance
                val result = repository.simulateIncomingCustomerOrder()
                val newOrder = result.getOrNull()

                val orderId = newOrder?.orderId ?: "QM-8830"

                // Post notification with fullScreenIntent
                if (newOrder != null) {
                    try {
                        OrderAlertManager.showOrderNotification(context, newOrder)
                    } catch (_: Exception) {}
                }

                // Launch full-screen alert over other apps / lock screen
                val alertIntent = IncomingOrderAlertActivity.createIntent(context, orderId).apply {
                    addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
                    )
                }
                context.startActivity(alertIntent)
            } catch (e: Exception) {
                Log.e("OrderAlarmReceiver", "Error processing alarm wakeup", e)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        private const val REQUEST_CODE = 8824

        /**
         * Safely schedules an alarm with fallback mechanism so it NEVER crashes on any Android version.
         */
        fun scheduleAlarm(context: Context, delayMillis: Long = 15_000) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val triggerAt = System.currentTimeMillis() + delayMillis

            val receiverIntent = Intent(context, OrderAlarmReceiver::class.java)
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                REQUEST_CODE,
                receiverIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            // Show intent: opened if the user clicks the alarm clock icon in status bar
            val showIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val showPendingIntent = PendingIntent.getActivity(
                context,
                0,
                showIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    if (alarmManager.canScheduleExactAlarms()) {
                        val alarmClockInfo = AlarmManager.AlarmClockInfo(triggerAt, showPendingIntent)
                        alarmManager.setAlarmClock(alarmClockInfo, pendingIntent)
                    } else {
                        // Fallback when exact alarm permission is restricted
                        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
                    }
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                    val alarmClockInfo = AlarmManager.AlarmClockInfo(triggerAt, showPendingIntent)
                    alarmManager.setAlarmClock(alarmClockInfo, pendingIntent)
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
                } else {
                    alarmManager.set(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
                }
            } catch (secEx: SecurityException) {
                // In case exact alarm permission is missing, fallback to setAndAllowWhileIdle
                try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
                    } else {
                        alarmManager.set(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
                    }
                } catch (e: Exception) {
                    Log.e("OrderAlarmReceiver", "Failed to schedule fallback alarm", e)
                }
            } catch (e: Exception) {
                Log.e("OrderAlarmReceiver", "Failed to schedule alarm", e)
            }
        }

        fun cancelAlarm(context: Context) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val intent = Intent(context, OrderAlarmReceiver::class.java)
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                REQUEST_CODE,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            try {
                alarmManager.cancel(pendingIntent)
            } catch (_: Exception) {}
        }
    }
}
