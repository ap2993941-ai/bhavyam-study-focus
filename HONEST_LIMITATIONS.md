# HONEST LIMITATIONS — BHAVYAM Study & Focus (`v10.0.0-pure-study`)

1. **No VPN / No Root HTTPS Blocking:** Website and adult-site blocking runs purely via Android `AccessibilityService` reading visible address bar URLs, titles, and page text on Chrome, Samsung Internet, Brave, Edge, and Firefox. It cannot inspect encrypted HTTPS packet payloads.
2. **Android Is Not a Root Kiosk OS:** Safe mode, factory reset, emergency dialers, phone calls, permission dialogs, and Android Settings (`com.android.settings`) intentionally remain accessible during Strict Mode.
3. **OEM Background Killing (Samsung One UI / Xiaomi HyperOS):** Disable Battery Optimization and enable Autostart / Lock in Recents so Android does not kill the Focus countdown or Accessibility service.
4. **Google Play Protect:** Play Protect is controlled by Google and may show a warning on sideloaded apps that use `AccessibilityService`. Publishing on Play Store requires the Accessibility API declaration form, a demo video, a public Privacy Policy URL, and signing with your permanent upload keystore.
5. **Firebase Study Groups Are Optional:** Disabled until you explicitly configure your own Firebase Web API Key, HTTPS Realtime Database URL, and deploy `database.rules.json`.
6. **Offline Voice & OCR:** Simple study voice commands use Android's built-in `SpeechRecognizer` + `TextToSpeech` (requires Google Speech Services offline EN-IN/HI pack for full airplane-mode voice recognition).
