# Bela Android v2.0.0 — Release Notes & UAT Sign-Off

**Package:** `app.bela.rhythm` · **Version:** `2.0.0` (`versionCode 3`) · **Min SDK:** Android 8.0 (API 26) · **Target SDK:** Android 15 (API 35)  
**Build System:** Kotlin `2.0.21` · AGP `8.7.2` · `com.batoulapps.adhan:adhan2:0.0.5`

## New Features Added in v2.0.0
1. **Home Screen Widget (`BelaWidgetProvider.kt`)**: Native Android home screen widget showing live weather (`temp + city`), next alarm countdown, smart weather tip, Fajr time, and next holiday countdown—synced automatically from the app.
2. **Prayer Auto-Silent / DND Mode (`PrayerDndHelper.kt`)**: Automatically switches phone to quiet mode for 15 min at each enabled Namaz time and restores the previous interruption filter afterwards (`ACCESS_NOTIFICATION_POLICY` + one-tap **Allow DND Access** button in Controls).
3. **Smart Rain Alarm Shift**: When live Open-Meteo weather forecasts rain (`>= 50%` chance or active rain code), office alarms shift **15 min earlier** automatically with a `Rain -15m` badge and rain-aware alarm message.
4. **WhatsApp / System Share Export**: One-tap **Share** button on **Bridge Holidays** and **Tour Planner** exports formatted itineraries, budgets, and break dates via the native Android share sheet (`Intent.ACTION_SEND`).
5. **Backup & Restore (JSON)**: Full local state export/import (notes with drawings, tasks, alarms, habits, custom holidays, tours, settings) inside **Controls**.
6. **Unified Monthly Calendar View**: Toggle between **List View** and **Calendar View** on the **Holidays** tab—color-coded dots for **Holidays**, **Bridge Breaks**, **Tours**, and **Tasks/Reminders**. Tap any date to inspect that day's items.
7. **Daily Habits & Streak Tracker**: Dedicated **Daily Habits & Streaks** card on **Today** with `🔥 Xd` streak badges, confetti rewards, and full Add/Edit/Delete CRUD.
8. **Bela AI Assistant (`✨ AI` Button)**:
   - **Smart Offline AI** (zero API key required): Summarizes your day, gives live weather advice, finds your next long weekend, reviews habits, and **auto-drafts full 3-day tour plans** straight into the Tour tab.
   - **Optional Live Gemini API Mode**: Enter your own Gemini API key in **Controls** (stored locally only) to enable live conversational AI (`gemini-2.0-flash`) grounded in your live Bela data.

## Automated Verification & UAT Sign-Off
| Check | Result |
|---|---|
| JS Syntax (`node --check`) | PASS (0 errors) |
| Android XML Resources (5 files) | PASS |
| Kotlin Source Balance (11 files) | PASS |
| JS → Kotlin Bridge Parity | PASS (14/14 matched) |
| Rain Alarm Shift (`6:30 → 6:15`) | PASS |
| Native Widget JSON Payload | PASS |
| Prayer Auto-Silent DND (5 windows) | PASS |
| Bela AI Auto Tour Drafting | PASS |
| Unified Monthly Calendar + 4-Tab Render | PASS |
| Habits Streak Increment | PASS |

**On-Device Note:** Build the `.apk` via GitHub Actions (`.github/workflows/build-apk.yml`). After installing, enable **Allow DND Access** and **Open Exact Alarm Settings** inside **Controls** to activate physical Prayer Auto-Silent and guaranteed wake-up alarms.
