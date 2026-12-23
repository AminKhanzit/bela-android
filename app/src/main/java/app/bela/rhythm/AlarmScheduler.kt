package app.bela.rhythm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build

/**
 * Schedules exact wake-up alarms, reminders, and prayer notifications offline.
 * Persists metadata in MODE_PRIVATE preferences for reboot recovery.
 */
object AlarmScheduler {
    private const val PREFS_NAME = "bela_private_prefs"

    fun schedule(
        context: Context,
        requestCode: Int,
        triggerAtMillis: Long,
        title: String,
        body: String,
        channelId: String,
        skipOnOffDay: Boolean = true
    ): Boolean {
        if (triggerAtMillis <= System.currentTimeMillis()) return false
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !am.canScheduleExactAlarms()) {
            return false
        }

        val intent = Intent(context, AlarmReceiver::class.java).apply {
            putExtra("id", requestCode)
            putExtra("title", title)
            putExtra("body", body)
            putExtra("channelId", channelId)
            putExtra("skipOnOffDay", skipOnOffDay)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
        return true
    }

    fun cancel(context: Context, requestCode: Int) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, AlarmReceiver::class.java)
        val pi = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pi != null) {
            am.cancel(pi)
            pi.cancel()
        }
    }

    fun saveWeekendDaysCsv(context: Context, csv: String) {
        val sanitized = csv.split(",")
            .mapNotNull { it.trim().toIntOrNull() }
            .filter { it in 1..7 }
            .distinct()
            .joinToString(",")
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString("weekend_days", sanitized).apply()
    }

    fun getWeekendDays(context: Context): Set<Int> {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString("weekend_days", "") ?: ""
        return raw.split(",").mapNotNull { it.trim().toIntOrNull() }.toSet()
    }
}
