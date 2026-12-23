# Bhavyam
Free study-focus and app-blocker Android app (Kotlin, plain Views, no libraries). No ads, no paid features.

## Build
`gradle assembleDebug` (Gradle 8.9, JDK 17). GitHub Actions: `.github/workflows/apk.yml` uploads the APK.

## Files (app/src/main/java/com/shortsguard)
- Blocker.kt: accessibility service (Shorts/Reels incl. Facebook tab, limits, websites, strict mode)
- Store.kt: saved settings and study data
- MainActivity.kt: UI tabs

## First task
Build the project and fix any compile errors. It has not been built yet.

## Next
- Firebase study groups: Cloud.kt, Config.kt, database.rules.json
- Keep calls and emergency access working; keep strict mode time-limited

## Rewards
Coins, badges and redeemable rewards (Store.kt credit(), MainActivity.kt rewards()).
If any older reward system exists in this project or the one you merge this into, remove it and use this one only. Keep the user's other data.
