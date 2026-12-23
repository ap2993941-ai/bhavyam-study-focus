# BHAVYAM Study & Focus (`v10.0.0-pure-study`)

A clean, **100% free, offline-first, AMOLED Android Study & Focus app** (`com.bhavyam.assistant`) with strict app/Shorts/website blocking (**zero VPN**, **zero ads**, **zero PRO locks**).

## Download & Play Store Links
- **Latest Release:** [v10.0.0-pure-study](https://github.com/ap2993941-ai/bhavyam-study-focus/releases/tag/v10.0.0-pure-study)
- **Android APK (Install directly):** [BHAVYAM-10.0-debug.apk](https://github.com/ap2993941-ai/bhavyam-study-focus/releases/download/v10.0.0-pure-study/BHAVYAM-10.0-debug.apk)
- **Google Play Bundle (`.aab`):** [BHAVYAM-10.0-release.aab](https://github.com/ap2993941-ai/bhavyam-study-focus/releases/download/v10.0.0-pure-study/BHAVYAM-10.0-release.aab)
- **Public Privacy Policy (for Google Play Console):** https://ap2993941-ai.github.io/bhavyam-study-focus/privacy-policy.html

## Highlights
- **AMOLED Pure Black (`#000000`) + Dark Grey (`#121212`)** Material 3 UI (`Focus | Schedule | Study | Blocks | Stats` + `Settings`)
- **Strict Mode Blocker (Hard Rules):** Locked until `00:00:00` — phone calls, emergency dialers, permission dialogs, and **Android Settings** always stay accessible
- **Shorts / Reels / Spotlight / Adult Blocker (NO VPN):** Accessibility-only (`GLOBAL_ACTION_BACK` → `400ms` fallback → `GLOBAL_ACTION_HOME` + Blocked Overlay)
- **YouTube Gatekeeper + 8 Short-Form Budgets:** Linked YT Video→Shorts budget, screen-on/locked guard, 1-min warning toast
- **Complete Study Suite:** SM-2 Flashcards, Quiz Generator, Error Notebook, Revision Planner, Study Notebook Studio (RAG + Audio/Video Overview + HTML/SVG/CSV), Lecture Recorder, ML Kit OCR (Latin + Devanagari)
- **Rewards & Analytics:** Single `AGENTS.md` Rewards system (coins, daily/weekly challenges, 5 badges, levels, +5m redeem, custom prizes, reward history), **28-day Consistency Heatmap**, **Deep Work Stopwatch**, 5-tab Analytics, **My Tree Forest**, **AMOLED 4x2 Widget**
- **Offline Focus Soundscapes:** Rain, Thunderstorm, Brown Noise, White Noise, Lo-Fi Focus, 40Hz Gamma with live volume slider, `AudioFocus` call-pause, and 528Hz chime test
- **Optional Encrypted Firebase Study Groups:** Android Keystore AES-256-GCM credentials + hardened [`database.rules.json`](database.rules.json)
- **Well-Being & Reports:** 20-20-20 Eye-Care, Hydration (45m), Stretch (60m), Bedtime Wind-Down, JSON Backup/Restore, 30-day CSV export, **Local PDF Progress Report**
- **Simple Study Voice Commands:** Persona-free Android `SpeechRecognizer` + `TextToSpeech` (no API key)

## Build & Test Locally
```bash
gradle --no-daemon testDebugUnitTest assembleDebug bundleRelease
```
Unit tests: **24/24 passed across 7 pure Study & Focus suites** (see [`TEST_REPORT.md`](TEST_REPORT.md)).

## Docs
- [`PLAY_STORE_GUIDE.md`](PLAY_STORE_GUIDE.md)
- [`PRIVACY_POLICY.md`](PRIVACY_POLICY.md)
- [`OEM_SETUP_GUIDE.md`](OEM_SETUP_GUIDE.md)
- [`HONEST_LIMITATIONS.md`](HONEST_LIMITATIONS.md)
- [`database.rules.json`](database.rules.json)
