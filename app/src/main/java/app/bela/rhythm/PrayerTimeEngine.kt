package app.bela.rhythm

import com.batoulapps.adhan2.CalculationMethod
import com.batoulapps.adhan2.Coordinates
import com.batoulapps.adhan2.Madhab
import com.batoulapps.adhan2.PrayerTimes
import com.batoulapps.adhan2.data.DateComponents
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * 100% offline prayer time calculator using batoulapps/adhan2.
 * Defaults to Dhaka (23.8103, 90.4125), Karachi (18°/18°), and user-chosen Madhab.
 */
object PrayerTimeEngine {
    fun getTodayTimesJson(
        latitude: Double = 23.8103,
        longitude: Double = 90.4125,
        hanafi: Boolean = true,
        tzId: String = "Asia/Dhaka"
    ): String {
        val cal = Calendar.getInstance(TimeZone.getTimeZone(tzId))
        val dateComponents = DateComponents(
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH)
        )
        val params = CalculationMethod.KARACHI.parameters.copy(
            madhab = if (hanafi) Madhab.HANAFI else Madhab.SHAFI
        )
        val times = PrayerTimes(Coordinates(latitude, longitude), dateComponents, params)
        val fmt = SimpleDateFormat("h:mm a", Locale.US).apply {
            timeZone = TimeZone.getTimeZone(tzId)
        }
        return JSONObject().apply {
            put("fajr", fmt.format(Date(times.fajr.toEpochMilliseconds())))
            put("sunrise", fmt.format(Date(times.sunrise.toEpochMilliseconds())))
            put("dhuhr", fmt.format(Date(times.dhuhr.toEpochMilliseconds())))
            put("asr", fmt.format(Date(times.asr.toEpochMilliseconds())))
            put("maghrib", fmt.format(Date(times.maghrib.toEpochMilliseconds())))
            put("isha", fmt.format(Date(times.isha.toEpochMilliseconds())))
            put("method", "Karachi")
            put("madhab", if (hanafi) "hanafi" else "shafi")
        }.toString()
    }
}
