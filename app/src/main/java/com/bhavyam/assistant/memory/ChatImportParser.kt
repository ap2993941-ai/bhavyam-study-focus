package com.bhavyam.assistant.memory

import com.bhavyam.assistant.guardian.SafetyGuard

/**
 * Section 07: Honest manual import parser for ChatGPT, Claude, or plain-text notes.
 * Distinguishes confirmed decisions from brainstorming, never scrapes private sessions,
 * and flags prompt-injection patterns as untrusted data.
 */
object ChatImportParser {

    private val decisionKeywords = listOf(
        "decided", "confirmed", "agreed", "final:", "decision:", "deadline", "deliverable", "approved", "commit"
    )

    fun parseMarkdownDecisions(
        rawText: String,
        sourceLabel: String = "import:assistant",
        timezone: String = "Asia/Kolkata"
    ): List<MemoryRecord> {
        val lines = rawText.lines()
            .map { it.trim().removePrefix("-").removePrefix("*").removePrefix("•").trim() }
            .filter { it.length >= 12 }
            .take(40)

        return lines.map { line ->
            val lower = line.lowercase()
            val isDecision = decisionKeywords.any { lower.contains(it) }
            val scan = SafetyGuard.scanUntrustedTextForInjection(line)
            val safeContent = if (scan.suspicious) "[FLAGGED_UNTRUSTED_DATA] $line" else line
            MemoryRecord(
                entityType = if (isDecision) "decision" else "conversation",
                title = line.take(44).trimEnd('.', ':'),
                content = safeContent,
                source = sourceLabel,
                timezone = timezone,
                confidence = if (isDecision) 0.85f else 0.55f,
                confirmationStatus = if (isDecision) ConfirmationStatus.SUGGESTED.name else ConfirmationStatus.HYPOTHESIS.name
            )
        }
    }
}
