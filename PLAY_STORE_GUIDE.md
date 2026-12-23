# Google Play Store Publishing Guide — BHAVYAM (`com.bhavyam.assistant` `v2.6.0-merged-all`)

## 1. Deliverables Produced by CI & Local Build
- **Install on phone right now:** `BHAVYAM-2.6.0-debug.apk`
- **Upload to Google Play Console:** `BHAVYAM-2.6.0-release.aab` (signed with permanent upload keystore when `keystore.properties` is present)

## 2. Accessibility API Declaration (Mandatory on Google Play)
- In Play Console → **App content → Accessibility API declaration**
- Explain clearly: *"Digital wellbeing, study-focus, and personal assistant app. Uses AccessibilityService only after prominent in-app consent to detect user-selected distracting apps, Shorts/Reels, and browser URLs on-device to enforce self-set study blocks. Calls, emergency dialers, permission dialogs, and Android Settings stay accessible. Zero screen content leaves the device."*
- Record a short real-phone video showing: disclosure → user consent → enabling Accessibility → opening a blocked distraction → returning Home cleanly.

## 3. Data Safety Form (Play Console)
- Local-only data: App usage stats, study minutes, rewards, journal, and OCR stay on-device (not collected).
- Optional Firebase Study Groups (only if configured by user): display name, daily study minutes, streak, subject, level over HTTPS. Zero ads, zero tracking SDKs.

## 4. Optional Firebase Study Groups Setup
1. Firebase Console → Create project → Enable **Authentication → Anonymous**.
2. Create **Realtime Database** → Paste rules from root `database.rules.json` → **Publish**.
3. Open **BHAVYAM → AI Hub → Study Groups** → Paste Web API Key + HTTPS DB URL → **Save Securely** (AES-256-GCM Keystore) → **Test Connection**.

## 5. Real-Phone Test Checklist (Samsung SM-X115 Android 16)
- [ ] **AI Hub → Diagnostics & Privacy Policy** → Test Sound Chime (528Hz) & Test Notification
- [ ] **Home** → Test circular timer, `Pomodoro 25/5`, `50/10`, `Exam 3h`, **Deep Work Stopwatch** (Save credits coins + min!), **Ambient Sounds** (auto-pause on call)
- [ ] **Blocks** → Test **YouTube Gatekeeper** ("Aaj kitne minute dekhoge?" — confirm no loop on `Not now`), **8 Target Budgets**, **Block ALL apps (keep Calls/Settings/Study Apps)**, **Daily Schedule hours**
- [ ] **Stats** → Verify **28-Day Heatmap**, **Coins & Level**, **Daily/Weekly Challenges**, **5 Badges**, **+5m Shorts Redeem** (locked during Focus/Strict), **Custom Rewards**
- [ ] **AI Hub → Exam, Journal & Backup** → Pick Exam Date, add journal entry, add custom subject, pick Study Apps, Export JSON / 30-day CSV
- [ ] **Strict Mode** → Confirm no cancel/abort while running; Dialer/Calls & Android Settings ALWAYS open!
