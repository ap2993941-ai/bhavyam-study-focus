# TEST REPORT — BHAVYAM Study & Focus (`v10.0.0-pure-study`, `versionCode 15`)

## Scope Verified
Pure Study & Focus Edition — **removed** Skydive/Opensky, Jarvis/ITACHI multi-persona TTS, wake-word services, Gemini Live, Call Screening, Messaging automation, Cloud Connectors, and VPN.  
**Kept 100%** of every feature from `Bhavyam-v10-ueg5vt.zip` (`ShortsGuard` v3.1.0), all Study/Notebook/OCR/Lecture features, and AMOLED Focus Suite.

## Automated Unit Tests
**Result:** **24 / 24 passed, 0 failed, 0 skipped across 7 pure Study & Focus suites.**
- `app-debug.apk`: `127M` (SHA-256: `a06a42ff41ed0b93ed547335dd8114968f5df317159ef35a0d5645edf1a7f608`)
- `app-release.aab` (signed locally): `40M` (SHA-256: `1088a173742dc68227f5030fe8cbd7556cd1ad459b5e92a1b45cdc6c9d59898a`)

### Key Suites Kept & Added
- `PureStudyV10Tests.kt` (study voice command router without personas, well-being & soundscape persistence, Strict Mode protected apps)
- `MergedV10FeaturesTests.kt` (single `AGENTS.md` Rewards system, daily/weekly challenges, 5 badges, +5m redeem caps, custom prizes, YouTube video→Shorts linking, `studyApps` in Block ALL, YouTube Gatekeeper non-looping, Firebase rules helper, JSON backup & 30-day CSV)
- `FreeUnlockedFeaturesTests.kt` (zero PRO locks, YouTube/Browser Study Modes, onboarding defaults, launcher bypass, notification blocking)
- `RegainStrictModeAndTreeTests.kt` (exact Strict Mode hard rules, tree levels, zero abort/120-char/90s during Strict)
- `NoVpnBlockerAndOfflineVoiceTests.kt` (Accessibility-only adult/Shorts/browser blocking, zero VPN)
- `FocusSuiteTests.kt` (package-keyed rules, daily limits, schedules, streaks, Pomodoro)
- `StudyAndAiTests.kt` (SM-2 flashcards, mock test, revision plan, optional provider adapters)

## Still Requires Real-Phone Testing (Samsung SM-X115 Android 16)
- Live Accessibility blocking + 400ms BACK→HOME Shorts fallback
- YouTube & Browser Study Modes on real Chrome / Samsung Internet / YouTube
- Procedural soundscapes + live volume slider + phone call auto-pause (`AudioFocus`)
- Optional Firebase Study Group sync (requires pasting your own Web API Key & HTTPS DB URL)
- PDF export file inspection on phone storage
