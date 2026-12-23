package app.bela.rhythm

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.speech.RecognizerIntent
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.webkit.WebViewAssetLoader
import org.json.JSONObject
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var rootContainer: FrameLayout
    private lateinit var webView: WebView

    private val requestPerms = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { /* Permissions handled gracefully */ }

    private val voiceLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
        val spoken = matches?.firstOrNull() ?: return@registerForActivityResult
        val quoted = JSONObject.quote(spoken)
        webView.post {
            webView.evaluateJavascript("if (typeof window.onNativeVoiceResult === 'function') window.onNativeVoiceResult($quoted);", null)
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = Color.parseColor("#0B2620")
        window.navigationBarColor = Color.parseColor("#0B2620")
        WindowCompat.getInsetsController(window, window.decorView)?.apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }

        NotificationHelper.ensureChannels(this)
        requestRuntimePermissionsIfNeeded()

        rootContainer = FrameLayout(this).apply {
            setBackgroundColor(Color.parseColor("#0B2620"))
        }

        val assetLoader = WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(this))
            .build()

        webView = WebView(this).apply {
            setBackgroundColor(Color.parseColor("#0B2620"))
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                databaseEnabled = true
                // Security hardening: disable local file/content URI access & mixed content
                allowFileAccess = false
                allowContentAccess = false
                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                cacheMode = WebSettings.LOAD_DEFAULT
            }
            webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(
                    view: WebView,
                    request: WebResourceRequest
                ): WebResourceResponse? = assetLoader.shouldInterceptRequest(request.url)
            }
            addJavascriptInterface(BelaNativeBridge(), "BelaNative")
        }

        rootContainer.addView(
            webView,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )
        setContentView(rootContainer)

        // Apply real Android system bar + display cutout insets so top bar NEVER overlaps status bar
        ViewCompat.setOnApplyWindowInsetsListener(rootContainer) { view, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                webView.evaluateJavascript("window.handleBack && window.handleBack()") { res ->
                    if (res != "true") {
                        isEnabled = false
                        onBackPressedDispatcher.onBackPressed()
                        isEnabled = true
                    }
                }
            }
        })

        webView.loadUrl("https://appassets.androidplatform.net/assets/index.html")
    }

    private fun requestRuntimePermissionsIfNeeded() {
        val needed = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            needed.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            needed.add(Manifest.permission.RECORD_AUDIO)
        }
        if (needed.isNotEmpty()) {
            requestPerms.launch(needed.toTypedArray())
        }
    }

    inner class BelaNativeBridge {
        @JavascriptInterface
        fun notifyNow(title: String, body: String, channel: String) {
            val ch = when (channel) {
                "namaz", "bela_namaz" -> NotificationHelper.CHANNEL_NAMAZ
                "reminder", "weather", "bela_weather", "bela_reminders" -> NotificationHelper.CHANNEL_REMINDERS
                else -> NotificationHelper.CHANNEL_ALARMS
            }
            NotificationHelper.showNotification(
                context = this@MainActivity,
                id = (System.currentTimeMillis() and 0x7FFFFFFF).toInt(),
                channelId = ch,
                title = title,
                body = body,
                includeMasjidAction = (ch == NotificationHelper.CHANNEL_NAMAZ)
            )
        }

        @JavascriptInterface
        fun scheduleExactAlarm(id: Int, triggerMs: Long, title: String, body: String, channel: String): Boolean {
            val ch = when (channel) {
                "namaz", "bela_namaz" -> NotificationHelper.CHANNEL_NAMAZ
                "reminder", "weather", "bela_reminders" -> NotificationHelper.CHANNEL_REMINDERS
                else -> NotificationHelper.CHANNEL_ALARMS
            }
            return AlarmScheduler.schedule(
                context = this@MainActivity,
                requestCode = id,
                triggerAtMillis = triggerMs,
                title = title,
                body = body,
                channelId = ch,
                skipOnOffDay = false,
                repeatDaily = false
            )
        }

        @JavascriptInterface
        fun scheduleDailyAlarm(id: Int, hour: Int, minute: Int, title: String, body: String, skipOnOffDay: Boolean): Boolean {
            val nextMs = AlarmScheduler.nextOccurrenceMillis(hour, minute)
            return AlarmScheduler.schedule(
                context = this@MainActivity,
                requestCode = id,
                triggerAtMillis = nextMs,
                title = title,
                body = body,
                channelId = NotificationHelper.CHANNEL_ALARMS,
                skipOnOffDay = skipOnOffDay,
                repeatDaily = true,
                hour = hour,
                minute = minute
            )
        }

        @JavascriptInterface
        fun cancelAlarm(id: Int) {
            AlarmScheduler.cancel(this@MainActivity, id)
            NotificationHelper.cancelNotification(this@MainActivity, id)
        }

        @JavascriptInterface
        fun saveWeekendDays(csv: String) {
            AlarmScheduler.saveWeekendDaysCsv(this@MainActivity, csv)
        }

        @JavascriptInterface
        fun setTourModePaused(paused: Boolean) {
            AlarmScheduler.setTourModePaused(this@MainActivity, paused)
        }

        @JavascriptInterface
        fun getPrayerTimesJson(hanafi: Boolean): String {
            return PrayerTimeEngine.getTodayTimesJson(hanafi = hanafi)
        }

        @JavascriptInterface
        fun getPrayerTimesJsonFor(lat: Double, lon: Double, hanafi: Boolean, tzId: String): String {
            val safeTz = if (tzId.isBlank()) java.util.TimeZone.getDefault().id else tzId
            return PrayerTimeEngine.getTodayTimesJson(latitude = lat, longitude = lon, hanafi = hanafi, tzId = safeTz)
        }

        @JavascriptInterface
        fun openMasjidNearMe() {
            runOnUiThread {
                try {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=masjid"))
                    startActivity(intent)
                } catch (_: Exception) {
                    Toast.makeText(this@MainActivity, "No Maps app found on device", Toast.LENGTH_SHORT).show()
                }
            }
        }

        @JavascriptInterface
        fun openExactAlarmSettings() {
            runOnUiThread {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    try {
                        val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                            data = Uri.parse("package:$packageName")
                        }
                        startActivity(intent)
                    } catch (_: Exception) {
                    }
                }
            }
        }

        @JavascriptInterface
        fun startVoiceInput(langCode: String) {
            runOnUiThread {
                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(
                        RecognizerIntent.EXTRA_LANGUAGE,
                        if (langCode == "bn") "bn-BD" else "en-US"
                    )
                    putExtra(RecognizerIntent.EXTRA_PROMPT, if (langCode == "bn") "বলুন: যেমন কাল সকাল ৭টায় এলার্ম" else "Say: Alarm at 7:30 AM wake up")
                }
                try {
                    voiceLauncher.launch(intent)
                } catch (_: Exception) {
                    Toast.makeText(this@MainActivity, "Voice recognition service not available on this phone.", Toast.LENGTH_LONG).show()
                }
            }
        }

        @JavascriptInterface
        fun syncHolidays(countryCode: String, year: Int): Boolean {
            return HolidaySyncRepository.syncYearlyHolidays(this@MainActivity, countryCode, year).isSuccess
        }


        @JavascriptInterface
        fun updateWidget(json: String) {
            BelaWidgetProvider.saveAndRefresh(this@MainActivity, json)
        }

        @JavascriptInterface
        fun shareText(title: String, body: String) {
            runOnUiThread {
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, title)
                    putExtra(Intent.EXTRA_TEXT, body)
                }
                startActivity(Intent.createChooser(send, title))
            }
        }

        @JavascriptInterface
        fun isDndGranted(): Boolean {
            return PrayerDndHelper.isPermissionGranted(this@MainActivity)
        }

        @JavascriptInterface
        fun openDndSettings() {
            runOnUiThread {
                PrayerDndHelper.openDndSettings(this@MainActivity)
            }
        }

        @JavascriptInterface
        fun schedulePrayerDnd(id: Int, startMs: Long, durationMins: Int, label: String): Boolean {
            return PrayerDndHelper.scheduleSilentWindow(this@MainActivity, id, startMs, durationMins, label)
        }

        @JavascriptInterface
        fun getCachedHolidaysJson(countryCode: String, year: Int): String {
            return HolidaySyncRepository.readCachedJson(this@MainActivity, countryCode, year.toString()) ?: "[]"
        }
    }

    override fun onDestroy() {
        webView.destroy()
        super.onDestroy()
    }
}
