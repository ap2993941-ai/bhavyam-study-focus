package com.shortsguard

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.view.View
import java.time.LocalDate

// Bars = focus minutes, orange line = blocked attempts, last 7 days
class Graph(c: Context, private val rules: Rules, private val bar: Int, private val text: Int) : View(c) {
    override fun onDraw(canvas: Canvas) {
        val days = (6L downTo 0L).toList()
        val mins = days.map { rules.studied(it) }
        val blocks = days.map { rules.num("blk:${LocalDate.now().minusDays(it)}") }
        val w = width / 7f
        val h = height - 48f
        val maxM = maxOf(mins.maxOrNull() ?: 0, 1)
        val maxB = maxOf(blocks.maxOrNull() ?: 0, 1)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 30f; textAlign = Paint.Align.CENTER }
        days.forEachIndexed { i, d ->
            val x = w * i + w / 2
            p.color = bar
            canvas.drawRect(x - w / 4, h - h * 0.9f * mins[i] / maxM, x + w / 4, h, p)
            p.color = text
            canvas.drawText(LocalDate.now().minusDays(d).dayOfWeek.name.take(3), x, height - 8f, p)
            if (i > 0) {
                p.color = 0xFFFF8A50.toInt(); p.strokeWidth = 6f
                canvas.drawLine(x - w, h - h * 0.9f * blocks[i - 1] / maxB, x, h - h * 0.9f * blocks[i] / maxB, p)
            }
        }
    }
}
