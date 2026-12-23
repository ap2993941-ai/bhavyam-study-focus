package com.bhavyam.assistant.data

import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Privacy-safe per-day token and request usage ledger (JSONL).
 * Stores counts and timestamps ONLY — never message contents, prompts, or replies.
 *
 * Ported to Kotlin under the GNU Affero General Public License v3.0 (AGPL-3.0) from
 * KenKaiii/Roamies (commit ce779ad68899a3ce0b17afbecf060a8f7885177e):
 *   - showcase/tauri/sidecar/usage.mjs
 *
 * Owner-approved for personal build.
 * Full license: licenses/ROAMIES_AGPL3_LICENSE.txt
 */
data class UsageRecord(
    val timestampMs: Long,
    val inputTokens: Long = 0,
    val cacheReadTokens: Long = 0,
    val cacheWriteTokens: Long = 0,
    val outputTokens: Long = 0
)

data class DayUsage(
    val day: String,
    val requests: Long = 0,
    val tokens: Long = 0,
    val input: Long = 0,
    val cacheRead: Long = 0,
    val cacheWrite: Long = 0,
    val out: Long = 0
)

class UsageTracker(
    private val file: File,
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val zone: ZoneId = ZoneId.systemDefault()
) {
    private val lock = Any()
    private val byDay = LinkedHashMap<String, DayUsage>()

    init {
        load()
    }

    private fun dayKey(epochMs: Long): String =
        Instant.ofEpochMilli(epochMs).atZone(zone).toLocalDate().format(DateTimeFormatter.ISO_LOCAL_DATE)

    fun add(rec: UsageRecord): DayUsage = synchronized(lock) {
        val key = dayKey(rec.timestampMs)
        val prev = byDay[key] ?: DayUsage(day = key)
        val input = prev.input + rec.inputTokens.coerceAtLeast(0)
        val cacheRead = prev.cacheRead + rec.cacheReadTokens.coerceAtLeast(0)
        val cacheWrite = prev.cacheWrite + rec.cacheWriteTokens.coerceAtLeast(0)
        val out = prev.out + rec.outputTokens.coerceAtLeast(0)
        val updated = DayUsage(
            day = key,
            requests = prev.requests + 1,
            tokens = input + cacheWrite + out,
            input = input,
            cacheRead = cacheRead,
            cacheWrite = cacheWrite,
            out = out
        )
        byDay[key] = updated
        updated
    }

    fun record(rec: UsageRecord): DayUsage {
        val updated = add(rec)
        runCatching {
            file.parentFile?.mkdirs()
            val line = "{\"t\":${rec.timestampMs},\"in\":${rec.inputTokens.coerceAtLeast(0)}," +
                "\"cacheRead\":${rec.cacheReadTokens.coerceAtLeast(0)}," +
                "\"cacheWrite\":${rec.cacheWriteTokens.coerceAtLeast(0)}," +
                "\"out\":${rec.outputTokens.coerceAtLeast(0)}}\n"
            synchronized(lock) {
                file.appendText(line, Charsets.UTF_8)
            }
        }
        return updated
    }

    fun today(): DayUsage = synchronized(lock) {
        val key = dayKey(clock())
        byDay[key] ?: DayUsage(day = key)
    }

    /** Oldest first, including zero-usage days. */
    fun history(days: Int = 14): List<DayUsage> = synchronized(lock) {
        val safeDays = days.coerceAtLeast(1)
        val todayDate = Instant.ofEpochMilli(clock()).atZone(zone).toLocalDate()
        val start: LocalDate = todayDate.minusDays((safeDays - 1).toLong())
        (0 until safeDays).map { offset ->
            val key = start.plusDays(offset.toLong()).format(DateTimeFormatter.ISO_LOCAL_DATE)
            byDay[key] ?: DayUsage(day = key)
        }
    }

    fun total(days: Int = 14): DayUsage {
        val slice = history(days)
        return DayUsage(
            day = "last_${days.coerceAtLeast(1)}d",
            requests = slice.sumOf { it.requests },
            tokens = slice.sumOf { it.tokens },
            input = slice.sumOf { it.input },
            cacheRead = slice.sumOf { it.cacheRead },
            cacheWrite = slice.sumOf { it.cacheWrite },
            out = slice.sumOf { it.out }
        )
    }

    private fun load() {
        if (!file.isFile) return
        runCatching {
            file.forEachLine(Charsets.UTF_8) { raw ->
                val line = raw.trim()
                if (line.isEmpty()) return@forEachLine
                parseLine(line)?.let { add(it) } // ignore torn last line safely
            }
        }
    }

    private fun parseLine(line: String): UsageRecord? {
        if (!line.startsWith("{") || !line.endsWith("}")) return null
        fun extractLong(field: String): Long? {
            val match = Regex("\"$field\"\\s*:\\s*(\\d+)").find(line) ?: return null
            return match.groupValues[1].toLongOrNull()
        }
        val t = extractLong("t") ?: return null
        return UsageRecord(
            timestampMs = t,
            inputTokens = extractLong("in") ?: 0L,
            cacheReadTokens = extractLong("cacheRead") ?: 0L,
            cacheWriteTokens = extractLong("cacheWrite") ?: 0L,
            outputTokens = extractLong("out") ?: 0L
        )
    }
}
