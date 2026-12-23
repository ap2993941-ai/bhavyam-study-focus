# OEM SETUP GUIDE — Samsung One UI (Android 13–16) & Xiaomi HyperOS

## Samsung One UI (incl. SM-X115 Android 16)
1. Install `BHAVYAM-10.0-debug.apk` (updates cleanly over previous versions).
2. **Allow Restricted Settings (Android 13+):**
   - Open **Settings → Apps → BHAVYAM Study Focus** (or tap **Settings → Open App Info** in-app).
   - Tap the top-right **⋮** menu → **Allow restricted settings** → confirm fingerprint/PIN.
3. **Enable Accessibility:**
   - **Settings → Accessibility → Installed apps → BHAVYAM Study Focus Blocker → ON**.
4. **Battery Unrestricted:**
   - **Settings → Apps → BHAVYAM Study Focus → Battery → Unrestricted**.
5. **Usage Stats & Overlay:**
   - Enable **Usage data access** (for exact app daily limits & 5-tab Analytics).
   - Enable **Appear on top** (for Focus Blocked Overlay & YouTube Gatekeeper).
6. **Optional Device Admin:**
   - Turn ON inside **Blocks → Block BHAVYAM app uninstall** to prevent accidental uninstall during Strict Mode (never uses `force-lock`!).

## Xiaomi HyperOS / MIUI
1. Repeat **Allow restricted settings** + **Accessibility ON**.
2. **Settings → Apps → BHAVYAM Study Focus → Autostart → ON**.
3. **Battery saver → No restrictions**.
4. Open Recents → long-press BHAVYAM Study Focus → tap **Lock** icon.
