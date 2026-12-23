# Privacy Policy — BHAVYAM Study & Focus (`com.bhavyam.assistant`)

**Effective Date:** December 23, 2026  
**Version:** `v10.0.0-pure-study` (`com.bhavyam.assistant`)

## 1. Local-First, Free, Zero-VPN Privacy
BHAVYAM Study & Focus works **100% locally on your Android phone**. There are **no ads**, **no tracking SDKs**, **no paywalls/PRO locks**, and **no VPN**.

## 2. AccessibilityService Disclosure (`isAccessibilityTool="false"`)
Uses Android's `AccessibilityService` API **only after your explicit in-app consent** to:
- Detect the foreground app package name to enforce user-selected app blocks, daily limits, Shorts/Reels/Spotlight/TikTok/Moj/Josh budgets, YouTube Gatekeeper, and YouTube/Browser Study Modes.
- Read the browser address bar URL and visible page text on supported browsers strictly on-device to block adult or user-blocked websites.
- Apply `GLOBAL_ACTION_BACK` (and `GLOBAL_ACTION_HOME` after 400ms if still on Shorts/Reels) with a Focus Overlay when a blocked distraction is opened.

**What BHAVYAM Study & Focus NEVER does:**
- Never uploads screen content, browsing history, or text off your device.
- Never reads password fields, banking/UPI apps, or OTPs.
- Never blocks phone calls, emergency dialers, system permission dialogs, or Android Settings.

## 3. Optional Permissions & Integrations
- **Usage Access (`PACKAGE_USAGE_STATS`):** Local screen-time analytics and daily app limits.
- **Display Over Other Apps (`SYSTEM_ALERT_WINDOW`):** Local focus/limit overlay & YouTube Gatekeeper.
- **Notifications (`POST_NOTIFICATIONS`):** Transparent active Focus timer countdown, 20-20-20 eye-care, hydration, and stretch reminders.
- **Device Admin (Optional):** Accidental uninstall prevention during Strict Mode (no `force-lock`, no `wipe-data`).
- **Microphone (`RECORD_AUDIO`):** Only when you explicitly tap Mic (built-in Android `SpeechRecognizer` for study commands) or Lecture Recorder.
- **Firebase Study Groups (Optional):** Disabled until you enter your own Web API Key and HTTPS Realtime Database URL (encrypted with Android Keystore AES-256-GCM). Only display name, today's study minutes, date, live timestamp, streak, subject, and level are synced over HTTPS with anonymous authentication.

## 4. Data Retention & Deletion
All local study data, rewards, journal entries, and analytics stay on your phone. Clearing app storage or uninstalling deletes all local data immediately.

## 5. Contact
Replace this placeholder with your real support email before submitting to Google Play Console.
