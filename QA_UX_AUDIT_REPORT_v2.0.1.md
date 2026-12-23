# Bela Android v2.0.1 — Sr QA & UX Audit Report + Full Regression

**Scope:** End-to-end journey review across **Today**, **Holidays & Calendar**, **Tour Planner**, **Controls**, **Bela AI**, **Voice**, **Backup/Restore**, and **Native Android Bridge** (`app.bela.rhythm` · `v2.0.1` · `versionCode 4`).

## Bugs Found & Fixed During Audit

| ID | Severity | Area | Finding | Fix Applied | Status |
|---|---|---|---|---|---|
| QA-01 | High | Tour Sheet | `openTourSheet()` used implicit global DOM IDs (`trTitle.value`, `trDest.value`, `trBudget.value`, `trWake.value`) which can throw `ReferenceError` in strict WebView contexts. | Replaced with explicit `document.getElementById('...')` lookups + rounded non-negative budget clamping. | FIXED |
| QA-02 | High | Unified Calendar | Bridge holiday dot plotting called `new Date(b.startDate)`, parsing `YYYY-MM-DD` as UTC midnight and risking a 1-day shift across timezones/DST. | Added `parseLocalIso(iso)` local-date parser and switched Calendar bridge loop to use it. | FIXED |
| QA-03 | Medium | Habits & Streaks | Checking off a habit after missing multiple days still incremented the old streak instead of resetting to `1`. | Added `yesterdayIso()` comparison: consecutive day → `streak + 1`, missed day(s) → reset to `1`. | FIXED |
| QA-04 | Medium | Backup Restore (Negative Path) | `importBackupJson()` used shallow `Object.assign(state, s)` without verifying nested objects or array types; partial/malformed JSON could crash `render()`. | Rebuilt restore with `structuredClone(defaultState)` schema merge, array/object validation, and native re-sync for alarms, reminders, weekends, Tour Mode, and DND. | FIXED |
| QA-05 | Medium | Tasks UX | Mobile search bar had no quick Clear (`✕`) button, forcing users to backspace manually to exit search filtering. | Added inline `✕` Clear Search button that appears whenever text is typed and resets the task list instantly without flicker. | FIXED |
| QA-06 | Low | Runtime Resilience | Uncaught JS exceptions or rejected fetch promises had no global recovery handler. | Added `window.addEventListener('error')` + `unhandledrejection` guard with non-blocking toast recovery. | FIXED |

*(Bonus catch during inspection: removed an accidental stray `syncPrayerDndNative();` call inside `importBackupJson()` indentation and replaced it cleanly after full validated restore.)*

## Full Regression Test Matrix (Positive, Negative & Edge Cases)

| # | Type | Scenario | Result |
|---|---|---|---|
| 1 | Positive | Note edit isolation (editing Note A preserves Note B) | PASS |
| 2 | Positive | Bangla voice command (`কাল সকাল ৬:৩০ এলার্ম`) schedules native alarm | PASS |
| 3 | Positive | English PM voice command (`alarm 9:15 pm medicine`) schedules `21:15` | PASS |
| 4 | Negative | Empty / whitespace voice command safely ignored | PASS |
| 5 | Edge | Rain alarm shift midnight wrap (`00:05 - 15m → 23:50`) | PASS |
| 6 | Edge | `parseLocalIso('2027-03-08')` avoids UTC timezone shift | PASS |
| 7 | Edge | Habit streak resets to `1` after missed day(s) | PASS |
| 8 | Positive | Habit streak increments consecutively from yesterday | PASS |
| 9 | Positive | Holidays (`27` BD 2027) & Bridge Holidays (`12` breaks) auto-detected | PASS |
| 10 | Negative | Past holiday countdown displays `Passed` | PASS |
| 11 | Positive | Tour Mode toggle calls native `setTourModePaused(true)` | PASS |
| 12 | Positive | Home Screen Widget JSON payload contains `weather`, `alarm`, `tip`, `meta` | PASS |
| 13 | Positive | Prayer Auto-Silent DND schedules 5 prayer windows | PASS |
| 14 | Security | XSS escaping neutralizes `<img src=x onerror=...>` | PASS |
| 15 | Positive | All 4 tabs + Unified Calendar View render cleanly | PASS |

**Final Regression Result:** **15 / 15 PASSED** · **JS Syntax (`node --check`):** PASS.

## UX Recommendations for Next Iteration (Optional)
- **Onboarding Checklist Card** (dismissible): First-launch 3-step banner guiding new users to allow **Exact Alarms**, **Notifications**, and **DND Access** without digging into Controls.
- **Undo Toast on Delete**: Replace confirmation modal on low-risk items (packing items, simple tasks) with a 5-second **Undo** toast for even faster thumb flow.
- **Voice Mic Permission Rationale**: Show a one-line pre-prompt before Android's `RECORD_AUDIO` dialog so users immediately understand why the mic is used.
