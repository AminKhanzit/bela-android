package app.bela.rhythm

import android.content.Context
import org.json.JSONArray
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Caches yearly public holidays locally in app-private storage (offline-first).
 * Only connects to HTTPS Nager.Date endpoint when user requests a sync or year changes.
 */
object HolidaySyncRepository {
    private const val CACHE_PREFIX = "holidays_"

    private val defaultBd2027 = listOf(
        "2027-01-24", "2027-02-21", "2027-03-05", "2027-03-07",
        "2027-03-08", "2027-03-09", "2027-03-10", "2027-03-11", "2027-03-12",
        "2027-03-26", "2027-04-14", "2027-05-01",
        "2027-05-15", "2027-05-16", "2027-05-17", "2027-05-18", "2027-05-19", "2027-05-20",
        "2027-06-16", "2027-08-05", "2027-08-15", "2027-08-25",
        "2027-10-09", "2027-10-10", "2027-11-07", "2027-12-16", "2027-12-25"
    )

    fun isHoliday(context: Context, isoDate: String, countryCode: String = "BD"): Boolean {
        val year = isoDate.take(4)
        val cached = readCachedJson(context, countryCode, year)
        if (cached != null) {
            return cached.contains("\"$isoDate\"")
        }
        return countryCode == "BD" && year == "2027" && defaultBd2027.contains(isoDate)
    }

    fun readCachedJson(context: Context, countryCode: String, year: String): String? {
        val file = File(context.filesDir, "${CACHE_PREFIX}${countryCode.uppercase()}_$year.json")
        return if (file.exists()) file.readText() else null
    }

    fun syncYearlyHolidays(context: Context, countryCode: String, year: Int): Result<String> {
        val safeCode = countryCode.uppercase().replace(Regex("[^A-Z]"), "").take(2)
        if (safeCode.length != 2) return Result.failure(IllegalArgumentException("Invalid country code"))
        val endpoint = URL("https://date.nager.at/api/v3/PublicHolidays/$year/$safeCode")
        var conn: HttpURLConnection? = null
        return try {
            conn = (endpoint.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8000
                readTimeout = 8000
                setRequestProperty("Accept", "application/json")
            }
            if (conn.responseCode in 200..299) {
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                // Validate JSON structure before caching locally
                JSONArray(body)
                val out = File(context.filesDir, "${CACHE_PREFIX}${safeCode}_$year.json")
                out.writeText(body)
                Result.success(body)
            } else {
                Result.failure(RuntimeException("Sync HTTP ${conn.responseCode}"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            conn?.disconnect()
        }
    }
}
