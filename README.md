# Bela (`app.bela.rhythm`) — Android App

Privacy-first, fast, offline-capable Android rhythm companion combining alarms, manual weekends, yearly auto holiday sync, bridge-to-tour planning, offline Namaz times, animated weather themes, Google Tasks-style tasks/reminders, and Google Keep-style fullscreen notes with drawing.

## Architecture
- **Hybrid Native Kotlin + Hardened WebView**: Renders the approved Liquid Glass UI (`app/src/main/assets/index.html`) via `WebViewAssetLoader` (`https://appassets.androidplatform.net/`), keeping APK size small (~3–5 MB) while executing critical features natively in Kotlin (`app/src/main/java/app/bela/rhythm/`):
  - `MainActivity.kt` — Hardened `WebView`, caching (`LOAD_CACHE_ELSE_NETWORK`), `BelaNative` JS bridge
  - `NotificationHelper.kt` — Native Android `NotificationCompat` + 3 notification channels (heads-up, lock screen, shade)
  - `AlarmScheduler.kt` / `AlarmReceiver.kt` / `BootReceiver.kt` — Exact alarms that survive device reboot
  - `PrayerTimeEngine.kt` — Offline prayer time math (`com.batoulapps.adhan:adhan2:0.0.7`, Karachi 18°/18°, Hanafi/Shafi toggle)
  - `HolidaySyncRepository.kt` — Yearly HTTPS sync (`Nager.Date`) with built-in Bangladesh 2027 Gazette offline fallback

## Security & Privacy Highlights
- `android:allowBackup="false"` (prevents unencrypted backup extraction)
- `android:usesCleartextTraffic="false"` (HTTPS-only network traffic)
- Hardened `WebView`: `allowFileAccess = false`, `allowContentAccess = false`, local assets served only over `https://appassets.androidplatform.net/`
- Local private storage (`MODE_PRIVATE`), zero trackers, zero analytics SDKs
- Minimal Android permissions; Masjid near me launches the system Maps app via `geo:0,0?q=masjid` intent

## Build APK via GitHub Actions
1. Create a new GitHub repository and push the contents of this folder (`bela-android/`).
2. Open the **Actions** tab on GitHub — the `Build Bela Debug APK` workflow (`.github/workflows/build-apk.yml`) runs automatically on push (or click **Run workflow**).
3. When the run turns green, open it and download **`Bela-debug-apk`** from **Artifacts**, unzip it, and install the `.apk` on your Android phone.

## Note on First-Launch Caching
`app/src/main/assets/index.html` references Tailwind CSS, Lucide icons, and `canvas-confetti` via CDN with `WebView` caching enabled (`LOAD_CACHE_ELSE_NETWORK`), so they load on first launch and cache locally afterward. For 100% air-gapped first launches without internet, you can bundle those JS/CSS files locally inside `app/src/main/assets/`.
