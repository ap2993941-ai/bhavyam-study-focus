package com.bhavyam.assistant.study

import android.app.Application
import android.content.Context
import android.content.Intent
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Environment
import android.widget.Toast
import com.bhavyam.assistant.focus.FocusBlockEngine
import com.bhavyam.assistant.focus.FocusConfigState
import com.bhavyam.assistant.focus.RewardsEngine
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDate
import java.util.Locale

/**
 * Pure offline Study Voice Command Router (v10.0):
 * ZERO personas, ZERO wake words, ZERO cloud API keys.
 * Supports:
 * - "Start focus 25 min"
 * - "Strict mode on"
 * - "Block shorts"
 * - "Block adult sites"
 * - "Quiz banao"
 * - "Notes summarize karo"
 * - "Revision plan banao"
 * - "Status"
 */
sealed class StudyVoiceIntent {
    data class StartFocus(val minutes: Int, val strict: Boolean = false) : StudyVoiceIntent()
    data object EnableStrictMode : StudyVoiceIntent()
    data object BlockShorts : StudyVoiceIntent()
    data object BlockAdultSites : StudyVoiceIntent()
    data object OpenQuiz : StudyVoiceIntent()
    data object SummarizeNotes : StudyVoiceIntent()
    data object BuildRevisionPlan : StudyVoiceIntent()
    data object Status : StudyVoiceIntent()
    data object StopFocus : StudyVoiceIntent()
    data class Unknown(val raw: String) : StudyVoiceIntent()
}

object StudyCommandRouter {
    fun parse(rawInput: String): StudyVoiceIntent {
        val text = rawInput.trim().lowercase(Locale.ROOT)
        if (text.isBlank()) return StudyVoiceIntent.Unknown(rawInput)
        if (text.contains("stop focus") || text.contains("focus band") || text.contains("pause focus")) {
            return StudyVoiceIntent.StopFocus
        }
        if (text.contains("strict mode on") || text.contains("strict on") || text.contains("strict chalu")) {
            return StudyVoiceIntent.EnableStrictMode
        }
        if (text.contains("block shorts") || text.contains("shorts band") || text.contains("block reels")) {
            return StudyVoiceIntent.BlockShorts
        }
        if (text.contains("block adult") || text.contains("adult block") || text.contains("porn block")) {
            return StudyVoiceIntent.BlockAdultSites
        }
        if (text.contains("quiz") || text.contains("test banao")) {
            return StudyVoiceIntent.OpenQuiz
        }
        if (text.contains("summar") || text.contains("notes")) {
            return StudyVoiceIntent.SummarizeNotes
        }
        if (text.contains("revision plan") || text.contains("plan banao") || text.contains("timetable")) {
            return StudyVoiceIntent.BuildRevisionPlan
        }
        if (text.contains("status") || text.contains("progress") || text.contains("streak")) {
            return StudyVoiceIntent.Status
        }
        if (text.contains("start focus") || text.contains("focus start") || text.contains("padhai shuru") || text.contains("timer")) {
            val mins = Regex("(\\d{1,3})").find(text)?.groupValues?.get(1)?.toIntOrNull()?.coerceIn(1, 240) ?: 25
            val strict = text.contains("strict")
            return StudyVoiceIntent.StartFocus(mins, strict)
        }
        return StudyVoiceIntent.Unknown(rawInput)
    }

    /** Generates an owner-initiated local PDF Study Progress Report (zero cloud upload). */
    fun exportProgressPdf(context: Context, state: FocusConfigState): File? = runCatching {
        val doc = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
        val page = doc.startPage(pageInfo)
        val c = page.canvas
        val titlePaint = Paint().apply { textSize = 20f; isFakeBoldText = true; color = android.graphics.Color.BLACK }
        val bodyPaint = Paint().apply { textSize = 12f; color = android.graphics.Color.DKGRAY }
        val today = LocalDate.now()
        val todayIso = today.toString()
        val streak = FocusBlockEngine.computeStreakDays(state.dailyStats, today)
        val level = RewardsEngine.levelForMinutes(state.totalStudyMinutes)
        val todayMin = RewardsEngine.todayFocusMinutes(state, todayIso)
        val weekMin = RewardsEngine.weeklyFocusMinutes(state, today)
        val blockedTotal = state.dailyStats.sumOf { it.blockedAttempts }

        var y = 60f
        c.drawText("BHAVYAM Study & Focus — Progress Report", 40f, y, titlePaint); y += 28f
        c.drawText("Generated: $todayIso (100% Local Offline Export)", 40f, y, bodyPaint); y += 30f
        c.drawText("• Total Study Time: ${FocusBlockEngine.formatLimitMinutes(state.totalStudyMinutes)}", 40f, y, bodyPaint); y += 20f
        c.drawText("• Today Focus Time: ${FocusBlockEngine.formatLimitMinutes(todayMin)} / Goal ${state.dailyFocusGoalMinutes}m", 40f, y, bodyPaint); y += 20f
        c.drawText("• Last 7 Days Focus: ${FocusBlockEngine.formatLimitMinutes(weekMin)}", 40f, y, bodyPaint); y += 20f
        c.drawText("• Streak: ${streak} days (Best: ${state.bestStreak}d) | Level $level | Coins: ${state.coins}", 40f, y, bodyPaint); y += 20f
        c.drawText("• Distractions Blocked: $blockedTotal attempts", 40f, y, bodyPaint); y += 28f
        c.drawText("Subject Breakdown:", 40f, y, titlePaint.apply { textSize = 14f }); y += 22f
        state.subjectMinutes.entries.sortedByDescending { it.value }.take(12).forEach { (subj, mins) ->
            c.drawText("  - $subj: ${FocusBlockEngine.formatLimitMinutes(mins)}", 40f, y, bodyPaint); y += 18f
        }
        y += 14f
        c.drawText("Recent Journal Entries:", 40f, y, titlePaint); y += 22f
        state.journalEntries.take(8).forEach { line ->
            c.drawText("  • ${line.take(78)}", 40f, y, bodyPaint); y += 18f
        }
        doc.finishPage(page)

        val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS) ?: context.filesDir
        dir.mkdirs()
        val out = File(dir, "BHAVYAM_Study_Report_$todayIso.pdf")
        FileOutputStream(out).use { doc.writeTo(it) }
        doc.close()
        out
    }.getOrNull()
}
