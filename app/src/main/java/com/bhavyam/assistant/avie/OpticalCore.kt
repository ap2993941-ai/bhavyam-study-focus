package com.bhavyam.assistant.avie

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin

/**
 * Section 18: Original BHAVYAM Optical Core rendered procedurally via Compose Canvas.
 * - STANDARD: calm 3-segment geometric form for routine dialogue and listening.
 * - ADVANCED: articulated multi-ring aperture transformation used ONLY when
 *   deep reasoning or complex multi-step routing is genuinely active.
 * - Resting states rest cleanly; respects reducedMotion.
 */
@Composable
fun OpticalCore(
    modifier: Modifier = Modifier,
    size: Dp = 156.dp,
    isActive: Boolean = false,
    isAdvanced: Boolean = false,
    audioEnergy: Float = 0f,
    reducedMotion: Boolean = false
) {
    val morph by animateFloatAsState(
        targetValue = if (isAdvanced) 1f else 0f,
        animationSpec = tween(
            durationMillis = if (reducedMotion) 0 else 580,
            easing = FastOutSlowInEasing
        ),
        label = "coreMorph"
    )
    val energyScale by animateFloatAsState(
        targetValue = if (isActive) (audioEnergy * 4f).coerceIn(0f, 1f) else 0f,
        animationSpec = tween(if (reducedMotion) 0 else 120),
        label = "coreEnergy"
    )

    val phase = if (!reducedMotion && (isActive || isAdvanced)) {
        val inf = rememberInfiniteTransition(label = "coreRot")
        val v by inf.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(if (isAdvanced) 9000 else 18000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "coreAngle"
        )
        v
    } else 0f

    Canvas(modifier = modifier.size(size)) {
        val cx = this.size.width / 2f
        val cy = this.size.height / 2f
        val baseR = (this.size.minDimension / 2f) * 0.86f
        val strokeOuter = this.size.minDimension * 0.045f

        // Subtle resting outer reference ring
        drawCircle(
            color = BhavyamColors.Border,
            radius = baseR,
            center = Offset(cx, cy),
            style = Stroke(width = strokeOuter * 0.4f)
        )

        // STANDARD: 3 calm primary segments transforming outward slightly in ADVANCED mode
        val segRadius = baseR * (0.78f + morph * 0.12f)
        val segSweep = 68f - morph * 22f
        val segTopLeft = Offset(cx - segRadius, cy - segRadius)
        val segSize = Size(segRadius * 2f, segRadius * 2f)

        rotate(degrees = phase * (0.5f + morph * 0.5f), pivot = Offset(cx, cy)) {
            for (i in 0 until 3) {
                val startAngle = i * 120f - 90f - segSweep / 2f
                val color = when {
                    i == 2 && morph < 0.5f -> BhavyamColors.IceWhite.copy(alpha = 0.85f)
                    isActive -> BhavyamColors.Cyan
                    else -> BhavyamColors.Cyan.copy(alpha = 0.55f)
                }
                drawArc(
                    color = color,
                    startAngle = startAngle,
                    sweepAngle = segSweep,
                    useCenter = false,
                    topLeft = segTopLeft,
                    size = segSize,
                    style = Stroke(width = strokeOuter * (1f + energyScale * 0.25f), cap = StrokeCap.Round)
                )
            }
        }

        // ADVANCED: Articulated 6-blade inner optical aperture emerges cleanly via morph
        if (morph > 0.02f) {
            val innerR = baseR * (0.56f * morph + 0.15f)
            val innerSize = Size(innerR * 2f, innerR * 2f)
            val innerTopLeft = Offset(cx - innerR, cy - innerR)
            rotate(degrees = -phase * 1.15f, pivot = Offset(cx, cy)) {
                for (i in 0 until 6) {
                    drawArc(
                        color = if (i % 2 == 0) {
                            BhavyamColors.OpticalRed.copy(alpha = 0.85f * morph)
                        } else {
                            BhavyamColors.IceWhite.copy(alpha = 0.7f * morph)
                        },
                        startAngle = i * 60f,
                        sweepAngle = 30f,
                        useCenter = false,
                        topLeft = innerTopLeft,
                        size = innerSize,
                        style = Stroke(width = strokeOuter * 0.65f, cap = StrokeCap.Round)
                    )
                }
                // Radial alignment ticks
                for (i in 0 until 6) {
                    val rad = Math.toRadians((i * 60.0))
                    val x1 = cx + cos(rad).toFloat() * (innerR - strokeOuter)
                    val y1 = cy + sin(rad).toFloat() * (innerR - strokeOuter)
                    val x2 = cx + cos(rad).toFloat() * (segRadius - strokeOuter * 0.9f)
                    val y2 = cy + sin(rad).toFloat() * (segRadius - strokeOuter * 0.9f)
                    drawLine(
                        color = BhavyamColors.Cyan.copy(alpha = 0.45f * morph),
                        start = Offset(x1, y1),
                        end = Offset(x2, y2),
                        strokeWidth = strokeOuter * 0.28f
                    )
                }
            }
        }

        // Controlled optical iris core
        val coreR = baseR * (0.20f + energyScale * 0.08f + morph * 0.04f)
        drawCircle(
            color = if (isActive || isAdvanced) BhavyamColors.OpticalRed else Color(0x99EF4444),
            radius = coreR,
            center = Offset(cx, cy)
        )
        drawCircle(
            color = BhavyamColors.IceWhite,
            radius = coreR * 0.36f,
            center = Offset(cx, cy)
        )
    }
}
