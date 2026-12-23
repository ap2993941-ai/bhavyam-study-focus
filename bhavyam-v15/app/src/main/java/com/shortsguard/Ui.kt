package com.shortsguard

import android.content.Context
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.widget.Button

// Look taken from the reference video: mint background, white cards, teal to blue buttons
object Ui {
    val teal = Color.parseColor("#20B2AA")
    val blue = Color.parseColor("#2F8FE0")
    val ink = Color.parseColor("#16324F")
    fun back(night: Boolean = false) = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
        if (night) intArrayOf(0xFF121212.toInt(), 0xFF121212.toInt())
        else intArrayOf(0xFFE6F7F4.toInt(), 0xFFF8FBFD.toInt()))
    fun gradient() = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(teal, blue)).apply { cornerRadius = 36f }
    fun primary(b: Button) = b.apply { isAllCaps = false; setTextColor(Color.WHITE); background = gradient(); stateListAnimator = null }
}

class Ring(c: Context, private val progress: Float, private val time: () -> String, private val sub: String, private val ink: Int) : View(c) {
    override fun onDraw(canvas: Canvas) {
        val x = width / 2f
        val y = height / 2f
        val r = minOf(x, y) - 30f
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 24f; strokeCap = Paint.Cap.ROUND; color = 0x3320B2AA }
        canvas.drawCircle(x, y, r, p)
        p.color = Ui.teal
        canvas.drawArc(x - r, y - r, x + r, y + r, -90f, 360f * progress.coerceIn(0f, 1f), false, p)
        p.style = Paint.Style.FILL; p.color = ink; p.textAlign = Paint.Align.CENTER
        p.textSize = r * 0.32f; p.isFakeBoldText = true
        canvas.drawText(time(), x, y + r * 0.05f, p)
        p.textSize = r * 0.13f; p.isFakeBoldText = false
        canvas.drawText(sub, x, y + r * 0.3f, p)
        postInvalidateDelayed(1000)
    }
}
