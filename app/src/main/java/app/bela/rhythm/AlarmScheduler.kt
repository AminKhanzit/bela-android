package app.bela.rhythm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import org.json.JSONArray
import org.json.JSONObject

/**
 * Schedules exact wake-up alarms (using setAlarmClock for maximum reliability),
 * reminders, and prayer notifications offline. Persists all active schedules in
 * MODE_PRIVATE SharedPreferences so BootReceiver restores them after reboot.
 */
object AlarmScheduler {
    private const val PREFS_NAME = "bela_private_prefs"
    private const val KEY_ALARMS = "saved_alarms_json"

    fun schedule(
        context: Context,
        requestCode: Int,
        triggerAtMillis: Long,
        title: String,
        body: String,
        channelId: String,
        skipOnOffDay: Boolean = false,
        repeatDaily: Boolean = false,
        hour: Int = -1,
        minute: Int = -1,
        ringtoneUri: String = "",
        persist: Boolean = true
    ): Boolean {
        if (triggerAtMillis <= System.currentTimeMillis() - 1000L) return false
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

        val intent = Intent(context, AlarmReceiver::class.java).apply {
            putExtra("id", requestCode)
            putExtra("title", title)
            putExtra("body", body)
            putExtra("channelId", channelId)
            putExtra("skipOnOffDay", skipOnOffDay)
            putExtra("repeatDaily", repeatDaily)
            putExtra("hour", hour)
            putExtra("minute", minute)
            putExtra("ringtoneUri", ringtoneUri)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        try {
            if (channelId == NotificationHelper.CHANNEL_ALARMS) {
                val showIntent = PendingIntent.getActivity(
                    context,
                    requestCode + 10000,
                    Intent(context, MainActivity::class.java),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                am.setAlarmClock(AlarmManager.AlarmClockInfo(triggerAtMillis, showIntent), pi)
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !am.canScheduleExactAlarms()) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
            } else {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
            }
        } catch (_: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
        }

        if (persist) {
            saveAlarmRecord(
                context,
                JSONObject().apply {
                    put("id", requestCode)
                    put("triggerMs", triggerAtMillis)
                    put("title", title)
                    put("body", body)
                    put("channelId", channelId)
                    put("skipOnOffDay", skipOnOffDay)
                    put("repeatDaily", repeatDaily)
                    put("hour", hour)
                    put("minute", minute)
                    put("ringtoneUri", ringtoneUri)
                }
            )
        }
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
        removeAlarmRecord(context, requestCode)
    }

    fun rescheduleAll(context: Context) {
        val arr = readAlarmRecords(context)
        val now = System.currentTimeMillis()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val id = obj.optInt("id")
            var triggerMs = obj.optLong("triggerMs")
            val repeatDaily = obj.optBoolean("repeatDaily", false)
            val hour = obj.optInt("hour", -1)
            val minute = obj.optInt("minute", -1)
            if (repeatDaily && triggerMs <= now && hour in 0..23 && minute in 0..59) {
                triggerMs = nextOccurrenceMillis(hour, minute)
            }
            if (triggerMs > now) {
                schedule(
                    context = context,
                    requestCode = id,
                    triggerAtMillis = triggerMs,
                    title = obj.optString("title", "Bela Alarm"),
                    body = obj.optString("body", ""),
                    channelId = obj.optString("channelId", NotificationHelper.CHANNEL_ALARMS),
                    skipOnOffDay = obj.optBoolean("skipOnOffDay", false),
                    repeatDaily = repeatDaily,
                    hour = hour,
                    minute = minute,
                    ringtoneUri = obj.optString("ringtoneUri", ""),
                    persist = true
                )
            } else if (!repeatDaily) {
                removeAlarmRecord(context, id)
            }
        }
    }

    fun nextOccurrenceMillis(hour: Int, minute: Int): Long {
        val cal = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.HOUR_OF_DAY, hour)
            set(java.util.Calendar.MINUTE, minute)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
            if (timeInMillis <= System.currentTimeMillis() + 5000L) {
                add(java.util.Calendar.DAY_OF_YEAR, 1)
            }
        }
        return cal.timeInMillis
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

    fun setTourModePaused(context: Context, paused: Boolean) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean("tour_mode_paused", paused).apply()
    }

    fun isTourModePaused(context: Context): Boolean {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean("tour_mode_paused", false)
    }

    private fun readAlarmRecords(context: Context): JSONArray {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_ALARMS, "[]") ?: "[]"
        return try { JSONArray(raw) } catch (_: Exception) { JSONArray() }
    }

    private fun saveAlarmRecord(context: Context, record: JSONObject) {
        val id = record.optInt("id")
        val existing = readAlarmRecords(context)
        val out = JSONArray()
        for (i in 0 until existing.length()) {
            val item = existing.optJSONObject(i) ?: continue
            if (item.optInt("id") != id) out.put(item)
        }
        out.put(record)
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_ALARMS, out.toString()).apply()
    }

    private fun removeAlarmRecord(context: Context, id: Int) {
        val existing = readAlarmRecords(context)
        val out = JSONArray()
        for (i in 0 until existing.length()) {
            val item = existing.optJSONObject(i) ?: continue
            if (item.optInt("id") != id) out.put(item)
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putString(KEY_ALARMS, out.toString()).apply()
    }
}
