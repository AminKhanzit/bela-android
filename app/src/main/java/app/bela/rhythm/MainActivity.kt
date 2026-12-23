package app.bela.rhythm

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.speech.RecognizerIntent
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.webkit.WebViewAssetLoader
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var webView: WebView

    private val requestPerms = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { /* Permissions handled gracefully inside app */ }

    private val voiceLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
        val spoken = matches?.firstOrNull()?.replace("'", "\\'") ?: return@registerForActivityResult
        webView.evaluateJavascript("if (typeof runCmd === 'function') runCmd('$spoken');", null)
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        NotificationHelper.ensureChannels(this)
        requestRuntimePermissionsIfNeeded()

        val assetLoader = WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(this))
            .build()

        webView = WebView(this).apply {
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                databaseEnabled = true
                // Security hardening: disable local file/content URI access & mixed content
                allowFileAccess = false
                allowContentAccess = false
                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                cacheMode = WebSettings.LOAD_CACHE_ELSE_NETWORK
            }
            webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(
                    view: WebView,
                    request: WebResourceRequest
                ): WebResourceResponse? = assetLoader.shouldInterceptRequest(request.url)
            }
            addJavascriptInterface(BelaNativeBridge(), "BelaNative")
        }

        setContentView(webView)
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
        if (needed.isNotEmpty()) {
            requestPerms.launch(needed.toTypedArray())
        }
    }

    inner class BelaNativeBridge {
        @JavascriptInterface
        fun notifyNow(title: String, body: String, channel: String) {
            val ch = when (channel) {
                "namaz" -> NotificationHelper.CHANNEL_NAMAZ
                "reminder" -> NotificationHelper.CHANNEL_REMINDERS
                else -> NotificationHelper.CHANNEL_ALARMS
            }
            NotificationHelper.showNotification(
                context = this@MainActivity,
                id = (System.currentTimeMillis() and 0x7FFFFFFF).toInt(),
                channelId = ch,
                title = title,
                body = body,
                includeMasjidAction = (channel == "namaz")
            )
        }

        @JavascriptInterface
        fun scheduleExactAlarm(id: Int, triggerMs: Long, title: String, body: String, channel: String): Boolean {
            val ch = when (channel) {
                "namaz" -> NotificationHelper.CHANNEL_NAMAZ
                "reminder" -> NotificationHelper.CHANNEL_REMINDERS
                else -> NotificationHelper.CHANNEL_ALARMS
            }
            return AlarmScheduler.schedule(this@MainActivity, id, triggerMs, title, body, ch)
        }

        @JavascriptInterface
        fun saveWeekendDays(csv: String) {
            AlarmScheduler.saveWeekendDaysCsv(this@MainActivity, csv)
        }

        @JavascriptInterface
        fun getPrayerTimesJson(hanafi: Boolean): String {
            return PrayerTimeEngine.getTodayTimesJson(hanafi = hanafi)
        }

        @JavascriptInterface
        fun openMasjidNearMe() {
            runOnUiThread {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=masjid"))
                startActivity(intent)
            }
        }

        @JavascriptInterface
        fun startVoiceInput(langCode: String) {
            runOnUiThread {
                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(
                        RecognizerIntent.EXTRA_LANGUAGE,
                        if (langCode == "bn") "bn-BD" else Locale.getDefault().toLanguageTag()
                    )
                }
                try {
                    voiceLauncher.launch(intent)
                } catch (_: Exception) {
                }
            }
        }

        @JavascriptInterface
        fun syncHolidays(countryCode: String, year: Int): Boolean {
            return HolidaySyncRepository.syncYearlyHolidays(this@MainActivity, countryCode, year).isSuccess
        }
    }

    override fun onDestroy() {
        webView.destroy()
        super.onDestroy()
    }
}
