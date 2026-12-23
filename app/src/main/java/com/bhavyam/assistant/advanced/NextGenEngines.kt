package com.bhavyam.assistant.advanced

import java.util.Locale
import kotlin.math.sqrt

/**
 * §13 Next-Gen Local Advanced Engines (100% on-device, zero cloud dependency, opt-in & safe):
 * - Smart Inbox classifier (urgent / normal / promo / otp / personal)
 * - Smart Reply Engine (3 context-aware draft chips; tap-to-insert only, never auto-send)
 * - Phone-Wide RAG ("Ask My Phone") local keyword/cosine retriever with citations
 * - Smart Locks / Auto-Rules evaluator (exam countdown, low battery, library Wi-Fi)
 * - Explain Like I'm 10 / 15 / College depth adapter
 * - Predictive distraction window analyzer
 * - Face-Down Deep Work accelerometer check
 * - Urge tracker & Post-Exam Debrief prompts
 */
enum class InboxCategory(val label: String) {
    OTP("OTP / Security"),
    URGENT("Urgent"),
    PERSONAL("Personal"),
    PROMO("Promo / Offer"),
    NORMAL("Normal")
}

data class SmartInboxItem(
    val id: String,
    val sender: String,
    val sourceApp: String,
    val text: String,
    val category: InboxCategory
)

data class RagDocument(
    val id: String,
    val sourceTitle: String,
    val text: String
)

data class RagHit(
    val document: RagDocument,
    val score: Double,
    val snippet: String
)

enum class ExplanationDepth(val label: String, val instruction: String) {
    AGE_10("10-Year-Old", "Explain like to a 10-year-old using simple everyday analogies and zero heavy jargon."),
    AGE_15("15-Year-Old", "Explain clearly for a Class 10 student with intuition, short steps, and one example."),
    COLLEGE("College / Exam", "Give rigorous technical depth with formulas, edge cases, and exam traps.")
}

data class AutoRuleContext(
    val daysToExam: Int? = null,
    val batteryPercent: Int = 100,
    val wifiSsid: String = "",
    val focusLibrarySsids: Set<String> = setOf("library", "study-hall")
)

data class SmartLockAction(
    val ruleName: String,
    val actionSummary: String
)

data class DistractionEvent(
    val hourOfDay: Int, // 0..23
    val appPackage: String
)

object NextGenEngines {

    /** Local Smart Inbox classifier — message stays strictly on device. */
    fun classifyMessage(sender: String, text: String): InboxCategory {
        val lower = "$sender $text".lowercase(Locale.ROOT)
        return when {
            Regex("\\b(otp|one time password|verification code|2fa|login code)\\b").containsMatchIn(lower) -> InboxCategory.OTP
            Regex("\\b(urgent|asap|emergency|deadline|exam tomorrow|hospital|call back immediately)\\b").containsMatchIn(lower) -> InboxCategory.URGENT
            Regex("\\b(sale|discount|offer|cashback|coupon|unsubscribe|promo|limited time|% off)\\b").containsMatchIn(lower) -> InboxCategory.PROMO
            Regex("\\b(bhai|bro|mom|dad|amma|papa|kal milte|dinner|ghar|kaise ho|kya haal)\\b").containsMatchIn(lower) -> InboxCategory.PERSONAL
            else -> InboxCategory.NORMAL
        }
    }

    /** Generates 3 concise context-aware reply drafts (user inserts & sends manually). */
    fun suggestReplies(incomingText: String, hinglish: Boolean = true): List<String> {
        val lower = incomingText.lowercase(Locale.ROOT)
        return when {
            lower.contains("kal") || lower.contains("tomorrow") || lower.contains("meet") -> {
                if (hinglish) listOf("Haan, kal milte hain!", "Time confirm karo na?", "Abhi focus me hoon, shaam ko batata hoon.")
                else listOf("Sounds good, see you tomorrow!", "What time works best?", "I'm focusing now, will confirm shortly.")
            }
            lower.contains("call") -> {
                if (hinglish) listOf("Abhi busy hoon, thodi der me call karta hoon.", "Kya urgent hai? Message kar do.", "10 min me free hoke call karta hoon.")
                else listOf("Busy right now, I'll call you back soon.", "Is it urgent? Please text me.", "Calling you in 10 minutes.")
            }
            lower.contains("?") -> {
                if (hinglish) listOf("Check karke batata hoon.", "Abhi thoda busy hoon, baad me reply karta hoon.", "Haan, bilkul!")
                else listOf("Let me check and get back to you.", "I'll reply after my focus session.", "Yes, sure!")
            }
            else -> {
                if (hinglish) listOf("Okay bhai!", "Samajh gaya, thanks.", "Abhi padhai me hoon, baad me baat karte hain.")
                else listOf("Got it, thanks!", "Okay!", "In a study session, will chat later.")
            }
        }
    }

    /** Pure on-device token-overlap / cosine-style RAG retriever with citations (§13 #6). */
    fun askMyPhoneRag(
        query: String,
        documents: List<RagDocument>,
        topK: Int = 3
    ): List<RagHit> {
        val qTokens = tokenize(query)
        if (qTokens.isEmpty() || documents.isEmpty()) return emptyList()
        val qFreq = qTokens.groupingBy { it }.eachCount()

        return documents.mapNotNull { doc ->
            val dTokens = tokenize("${doc.sourceTitle} ${doc.text}")
            if (dTokens.isEmpty()) return@mapNotNull null
            val dFreq = dTokens.groupingBy { it }.eachCount()
            val dot = qFreq.entries.sumOf { (k, v) -> v * (dFreq[k] ?: 0) }.toDouble()
            if (dot <= 0.0) return@mapNotNull null
            val qNorm = sqrt(qFreq.values.sumOf { it * it }.toDouble())
            val dNorm = sqrt(dFreq.values.sumOf { it * it }.toDouble())
            val score = dot / (qNorm * dNorm)
            RagHit(doc, score, doc.text.take(140))
        }.sortedByDescending { it.score }.take(topK)
    }

    private fun tokenize(text: String): List<String> =
        text.lowercase(Locale.ROOT)
            .split(Regex("[^\\p{L}\\p{N}]+"))
            .filter { it.length >= 2 }

    /** Evaluates Smart Locks / local auto-rules (§13 #12). */
    fun evaluateSmartLocks(ctx: AutoRuleContext): List<SmartLockAction> {
        val actions = mutableListOf<SmartLockAction>()
        if (ctx.daysToExam != null && ctx.daysToExam in 0..7) {
            actions.add(SmartLockAction("Exam Countdown", "Exam in ${ctx.daysToExam}d -> suggest Strict Mode ON"))
        }
        if (ctx.batteryPercent in 1..19) {
            actions.add(SmartLockAction("Low Battery Guard", "Battery ${ctx.batteryPercent}% -> pause soundscapes & dim overlay"))
        }
        val ssidLower = ctx.wifiSsid.trim().lowercase(Locale.ROOT)
        if (ssidLower.isNotEmpty() && ctx.focusLibrarySsids.any { ssidLower.contains(it.lowercase(Locale.ROOT)) }) {
            actions.add(SmartLockAction("Library Wi-Fi Trigger", "Connected to '${ctx.wifiSsid}' -> start Deep Work"))
        }
        return actions
    }

    /** Detects likely distraction hours from historical block-attempt events (§13 #8). */
    fun predictPeakDistractionHours(events: List<DistractionEvent>, topN: Int = 3): List<Pair<Int, Int>> =
        events.groupBy { it.hourOfDay.coerceIn(0, 23) }
            .mapValues { (_, list) -> list.size }
            .toList()
            .sortedByDescending { it.second }
            .take(topN)

    /** True when phone screen faces flat downward on a desk (gravity z ≈ -9.8 m/s²). */
    fun isPhoneFaceDown(accelZ: Float): Boolean = accelZ <= -8.5f

    /** Post-exam debrief prompts (§13 #23). */
    val postExamDebriefQuestions: List<String> = listOf(
        "Which 2 topics felt easiest, and why?",
        "Where did you lose the most time or make silly mistakes?",
        "What single change should you make before the next mock test?"
    )

    /** Resilient offline fallback message (§13 #26). */
    fun offlineFallbackBanner(cloudProviderEnabled: Boolean, isOnline: Boolean): String? =
        if (cloudProviderEnabled && !isOnline) {
            "Internet disconnected — switched cleanly to offline local mode (₹0, private)."
        } else null
}
