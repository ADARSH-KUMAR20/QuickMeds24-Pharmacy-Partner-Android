package com.quickmeds24.pharmacy.receiver

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import com.quickmeds24.pharmacy.IncomingOrderAlertActivity
import com.quickmeds24.pharmacy.data.repository.PharmacyRepository
import com.quickmeds24.pharmacy.service.PharmacyForegroundService
import com.quickmeds24.pharmacy.util.OrderAlertManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * BroadcastReceiver triggered by AlarmManager or System Boot.
 * Guarantees that even if the app process was completely killed / wiped from memory,
 * the device wakes up, sounds the alarm, and presents the Uber-style incoming order screen!
 */
class OrderAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val wakeLock = powerManager?.newWakeLock(
            PowerManager.FULL_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP or PowerManager.ON_AFTER_RELEASE,
            "QuickMeds24:AlarmWakeLock"
        )
        wakeLock?.acquire(15_000)

        // Generate incoming order simulation or fetch from backend
        CoroutineScope(Dispatchers.Default).launch {
            val repository = PharmacyRepository.instance
            val result = repository.simulateIncomingCustomerOrder()
            result.onSuccess { newOrder ->
                // 1. Post Heads-up Notification
                OrderAlertManager.showOrderNotification(context, newOrder)

                // 2. Launch full-screen alert over lockscreen
                val alertIntent = IncomingOrderAlertActivity.createIntent(context, newOrder.orderId)
                context.startActivity(alertIntent)
            }
        }
    }

    companion object {
        private const val REQUEST_CODE = 8824

        fun scheduleAlarm(context: Context, delayMillis: Long = 30_000) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val intent = Intent(context, OrderAlarmReceiver::class.java)
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                REQUEST_CODE,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val triggerAt = System.currentTimeMillis() + delayMillis

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAt,
                    pendingIntent
                )
            } else {
                alarmManager.setExact(
                    AlarmManager.RTC_WAKEUP,
                    triggerAt,
                    pendingIntent
                )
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
            alarmManager.cancel(pendingIntent)
        }
    }
}
