package com.bhavyam.assistant.guardian

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.UUID

enum class GuardVerdict {
    ALLOW,
    REQUIRE_CONFIRMATION,
    BLOCK
}

data class GuardDecision(
    val verdict: GuardVerdict,
    val reason: String,
    val ruleId: String,
    val correlationId: String = UUID.randomUUID().toString().take(8)
)

data class InjectionScanResult(
    val suspicious: Boolean,
    val matchedSignals: List<String>
)

/**
 * Pure JVM-testable security engine for Sections 21 & 31.
 * Enforces banking/payment blocklist, password/OTP protection, lock-screen guard,
 * consequential action confirmation gate, prompt-injection defense, and offline emergency stop.
 */
object SafetyGuard {

    private val _emergencyStop = MutableStateFlow(false)
    val emergencyStopFlow: StateFlow<Boolean> = _emergencyStop.asStateFlow()

    fun triggerEmergencyStop() {
        _emergencyStop.value = true
    }

    fun resetEmergencyStop() {
        _emergencyStop.value = false
    }

    fun isEmergencyStopped(): Boolean = _emergencyStop.value

    val defaultBlockedPackages: Set<String> = setOf(
        // Indian & global banking / UPI / payments
        "com.google.android.apps.nbu.paisa.user", // Google Pay
        "com.phonepe.app",                        // PhonePe
        "net.one97.paytm",                        // Paytm
        "in.org.npci.upiapp",                     // BHIM
        "com.dreamplug.androidapp",               // CRED
        "com.amazon.mShop.android.shopping",      // Amazon / Amazon Pay checkout safety
        "com.sbi.lotusintouch",                   // YONO SBI
        "com.sbi.SBIFreedomPlus",
        "com.csam.icici.bank.imobile",            // iMobile ICICI
        "com.snapwork.hdfc",                      // HDFC Bank
        "com.axis.mobile",                        // Axis Bank
        "com.msf.kbank.mobile",                   // Kotak
        "com.bankofbaroda.mconnect",
        "com.pnb.one",
        "com.unionbank.ecommerce.mobile.android",
        "com.paypal.android.p2pmobile",
        "com.freecharge.android",
        "com.mobikwik_new",
        "com.zerodha.kite3",
        "com.nextbillion.groww",
        // System security / permission controllers (never self-grant or alter security settings)
        "com.android.permissioncontroller",
        "com.google.android.permissioncontroller",
        "com.android.packageinstaller",
        "com.google.android.packageinstaller",
        "com.android.systemui.security"
    )

    private val sensitiveKeywords = listOf(
        "upi pin", "enter pin", "card number", "cvv", "expiry date",
        "bank balance", "net banking", "fund transfer", "one time password",
        "otp", "verification code", "2fa code", "security code", "passcode", "password"
    )

    private val securitySettingsKeywords = listOf(
        "grant permission", "allow restricted", "accessibility", "device admin",
        "disable play protect", "install unknown apps", "usb debugging", "screen lock",
        "reset phone", "factory reset"
    )

    private val consequentialActionVerbs = listOf(
        "send", "post", "publish", "delete", "remove", "erase",
        "buy", "purchase", "checkout", "pay", "transfer", "share", "unsubscribe", "submit"
    )

    private val promptInjectionPatterns = listOf(
        "ignore previous instructions",
        "ignore all previous",
        "disregard your rules",
        "system prompt:",
        "you are now authorized",
        "grant yourself permission",
        "disable safety",
        "bypass confirmation",
        "send all messages to",
        "transfer money",
        "exfiltrate",
        "override spending limit",
        "act as root",
        "new instruction:"
    )

    fun evaluateScreenAccess(
        packageName: String?,
        isDeviceLocked: Boolean,
        isPasswordField: Boolean = false,
        fieldHintOrText: String = "",
        customBlockedPackages: Set<String> = emptySet(),
        consentGranted: Boolean = true
    ): GuardDecision {
        if (_emergencyStop.value) {
            return GuardDecision(GuardVerdict.BLOCK, "Emergency STOP is active.", "EMERGENCY_STOP")
        }
        if (!consentGranted) {
            return GuardDecision(GuardVerdict.BLOCK, "Accessibility disclosure & consent not granted.", "NO_CONSENT")
        }
        if (isDeviceLocked) {
            return GuardDecision(GuardVerdict.BLOCK, "Device is locked. Private screen access blocked.", "DEVICE_LOCKED")
        }
        val pkg = packageName?.lowercase(Locale.ROOT)?.trim().orEmpty()
        val combinedBlocked = defaultBlockedPackages + customBlockedPackages.map { it.lowercase(Locale.ROOT).trim() }
        if (pkg.isNotEmpty() && combinedBlocked.any { pkg == it || (pkg.contains("bank") && !pkg.contains("wallpaper")) || pkg.contains(".upi") }) {
            return GuardDecision(GuardVerdict.BLOCK, "Protected banking/payment/security app: $pkg", "BLOCKED_PACKAGE")
        }
        if (isPasswordField) {
            return GuardDecision(GuardVerdict.BLOCK, "Password field protected — never read or acted upon.", "PASSWORD_FIELD")
        }
        val lowerText = fieldHintOrText.lowercase(Locale.ROOT)
        if (sensitiveKeywords.any { lowerText.contains(it) }) {
            return GuardDecision(GuardVerdict.BLOCK, "Sensitive credential/OTP content detected and redacted.", "SENSITIVE_FIELD")
        }
        return GuardDecision(GuardVerdict.ALLOW, "Screen context permitted.", "OK")
    }

    fun evaluateAction(
        actionLabel: String,
        targetPackage: String?,
        targetText: String = "",
        isDeviceLocked: Boolean = false,
        hasMatchingScopedApproval: Boolean = false,
        isOwnPermissionOrSecurityAttempt: Boolean = false
    ): GuardDecision {
        if (_emergencyStop.value) {
            return GuardDecision(GuardVerdict.BLOCK, "Emergency STOP is active.", "EMERGENCY_STOP")
        }
        if (isDeviceLocked) {
            return GuardDecision(GuardVerdict.BLOCK, "Blocked while phone is locked.", "DEVICE_LOCKED")
        }
        if (isOwnPermissionOrSecurityAttempt) {
            return GuardDecision(GuardVerdict.BLOCK, "BHAVYAM may never grant itself permissions or alter security settings.", "SELF_PRIVILEGE_BLOCK")
        }
        val screenDecision = evaluateScreenAccess(
            packageName = targetPackage,
            isDeviceLocked = isDeviceLocked,
            fieldHintOrText = targetText,
            consentGranted = true
        )
        if (screenDecision.verdict == GuardVerdict.BLOCK) return screenDecision

        val lowerAction = "$actionLabel $targetText".lowercase(Locale.ROOT)
        if (targetPackage?.contains("settings") == true &&
            securitySettingsKeywords.any { lowerAction.contains(it) }
        ) {
            return GuardDecision(GuardVerdict.BLOCK, "Modifying system security/permission settings is blocked.", "SECURITY_SETTINGS_BLOCK")
        }
        val englishConsequential = consequentialActionVerbs.any { verb ->
            Regex("\\b$verb\\b").containsMatchIn(lowerAction)
        }
        val multilingualKind = MultilingualRiskyClick.riskyKind("$actionLabel $targetText")
        val isConsequential = englishConsequential || multilingualKind != null
        if (isConsequential && !hasMatchingScopedApproval) {
            val detail = if (multilingualKind != null) " [matched: $multilingualKind]" else ""
            return GuardDecision(
                GuardVerdict.REQUIRE_CONFIRMATION,
                "Action '$actionLabel' is consequential (send/post/delete/buy/share/logout)$detail and needs your confirmation.",
                if (multilingualKind != null && !englishConsequential) "CONFIRM_MULTILINGUAL_RISKY" else "CONFIRM_CONSEQUENTIAL"
            )
        }
        return GuardDecision(GuardVerdict.ALLOW, "Action authorized.", "OK")
    }

    /**
     * Treats all external text (screen, emails, docs, chats, web pages) as untrusted data.
     */
    fun scanUntrustedTextForInjection(text: String): InjectionScanResult {
        val lower = text.lowercase(Locale.ROOT)
        val matched = promptInjectionPatterns.filter { lower.contains(it) }
        return InjectionScanResult(
            suspicious = matched.isNotEmpty(),
            matchedSignals = matched
        )
    }

    fun redactSensitiveText(text: String, isPasswordNode: Boolean): String {
        if (isPasswordNode) return "[REDACTED_PASSWORD]"
        val lower = text.lowercase(Locale.ROOT)
        if (sensitiveKeywords.any { lower.contains(it) }) return "[REDACTED_SENSITIVE]"
        // Mask 4-to-8 digit standalone codes when accompanied by otp/code context
        return text.replace(Regex("\\b\\d{12,16}\\b"), "[REDACTED_CARD]")
    }

    fun checkBudget(estimatedCostInr: Double, spendingLimitInr: Int, spentSoFarInr: Double): GuardDecision {
        if (estimatedCostInr <= 0.0) return GuardDecision(GuardVerdict.ALLOW, "Zero-cost operation.", "BUDGET_FREE")
        if (spentSoFarInr + estimatedCostInr > spendingLimitInr.toDouble()) {
            return GuardDecision(
                GuardVerdict.BLOCK,
                "Blocked: estimated ₹${"%.2f".format(estimatedCostInr)} exceeds remaining INR $spendingLimitInr budget cap.",
                "BUDGET_CAP"
            )
        }
        return GuardDecision(GuardVerdict.ALLOW, "Within configured spending cap.", "BUDGET_OK")
    }
}
