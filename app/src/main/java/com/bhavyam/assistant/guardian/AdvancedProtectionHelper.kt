package com.bhavyam.assistant.guardian

import android.content.Context
import android.os.Build

data class AdvancedProtectionStatus(
    val isSupported: Boolean,
    val isEnabled: Boolean,
    val detail: String
)

/**
 * Section 31: Android 17 Advanced Protection Mode detection.
 * Uses safe runtime reflection against android.security.advancedprotection.AdvancedProtectionManager
 * so we compile cleanly on compileSdk 35 and honestly detect/explain restrictions without bypassing.
 */
object AdvancedProtectionHelper {

    fun check(context: Context): AdvancedProtectionStatus {
        return runCatching {
            val service = context.getSystemService("advanced_protection")
                ?: return AdvancedProtectionStatus(
                    isSupported = false,
                    isEnabled = false,
                    detail = if (Build.VERSION.SDK_INT >= 36) {
                        "Advanced Protection service unavailable on this firmware."
                    } else {
                        "Not applicable below Android 16/17 (running API ${Build.VERSION.SDK_INT})."
                    }
                )
            val method = service.javaClass.methods.firstOrNull {
                it.name == "isAdvancedProtectionEnabled" && it.parameterCount == 0
            } ?: return AdvancedProtectionStatus(
                isSupported = false,
                isEnabled = false,
                detail = "Service present, query method unavailable."
            )
            val enabled = (method.invoke(service) as? Boolean) ?: false
            AdvancedProtectionStatus(
                isSupported = true,
                isEnabled = enabled,
                detail = if (enabled) {
                    "Android Advanced Protection Mode is ON. Android 17 restricts AccessibilityService to verified Accessibility Tools, so BHAVYAM's screen-control service is blocked by the OS. BHAVYAM never bypasses this — use Intents, voice commands, and manual controls instead."
                } else {
                    "Advanced Protection Mode is supported and currently OFF."
                }
            )
        }.getOrElse { err ->
            AdvancedProtectionStatus(
                isSupported = false,
                isEnabled = false,
                detail = "Detection unavailable: ${err.javaClass.simpleName}"
            )
        }
    }
}
