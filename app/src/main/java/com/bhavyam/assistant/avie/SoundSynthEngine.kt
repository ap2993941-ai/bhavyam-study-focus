package com.bhavyam.assistant.avie

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

enum class SoundCue(val label: String) {
    STARTUP("Startup Assembly"),
    LISTENING("Listening"),
    OPTICAL_LOCK("Optical Activation"),
    ADVANCED_TRANSFORM("Advanced Transform"),
    TASK_START("Task Start"),
    SUCCESS("Verified Success"),
    WARNING("Warning"),
    ERROR("Error"),
    DISMISS("Dismiss")
}

/**
 * Section 19: Original procedural PCM audio synthesis.
 * Zero copyrighted assets — generated live in RAM via AudioTrack with smooth envelopes.
 */
object SoundSynthEngine {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private const val SAMPLE_RATE = 44100

    fun play(
        context: Context,
        cue: SoundCue,
        volume: Float = 0.65f,
        hapticsEnabled: Boolean = true,
        suppressSpeech: Boolean = false
    ) {
        if (suppressSpeech || volume <= 0.01f) return
        if (hapticsEnabled) {
            triggerHaptic(context, cue)
        }
        scope.launch {
            runCatching {
                val samples = synthesize(cue, volume.coerceIn(0f, 1f))
                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(SAMPLE_RATE)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(samples.size * 2)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()
                track.write(samples, 0, samples.size)
                track.play()
                val durationMs = (samples.size * 1000L) / SAMPLE_RATE + 60L
                kotlinx.coroutines.delay(durationMs)
                track.stop()
                track.release()
            }
        }
    }

    private fun synthesize(cue: SoundCue, volume: Float): ShortArray {
        return when (cue) {
            SoundCue.STARTUP -> renderSweep(listOf(220.0 to 440.0, 440.0 to 660.0), 0.58f, volume * 0.45f)
            SoundCue.LISTENING -> renderTone(587.33, 0.14f, volume * 0.35f, harmonic = 0.15)
            SoundCue.OPTICAL_LOCK -> renderChime(listOf(523.25, 783.99), 0.22f, volume * 0.4f)
            SoundCue.ADVANCED_TRANSFORM -> renderSweep(listOf(180.0 to 520.0, 360.0 to 720.0), 0.48f, volume * 0.42f)
            SoundCue.TASK_START -> renderTone(440.0, 0.09f, volume * 0.32f, harmonic = 0.2)
            SoundCue.SUCCESS -> renderChime(listOf(523.25, 659.25, 783.99), 0.34f, volume * 0.4f)
            SoundCue.WARNING -> renderTone(330.0, 0.24f, volume * 0.4f, harmonic = 0.3)
            SoundCue.ERROR -> renderSweep(listOf(300.0 to 165.0), 0.26f, volume * 0.45f)
            SoundCue.DISMISS -> renderSweep(listOf(440.0 to 240.0), 0.16f, volume * 0.28f)
        }
    }

    private fun renderTone(freqHz: Double, durationSec: Float, amp: Float, harmonic: Double = 0.0): ShortArray {
        val count = (SAMPLE_RATE * durationSec).toInt()
        val out = ShortArray(count)
        for (i in 0 until count) {
            val t = i.toDouble() / SAMPLE_RATE
            val env = sin(PI * i / count) * exp(-t * 5.0)
            val s = sin(2 * PI * freqHz * t) + harmonic * sin(2 * PI * freqHz * 2.0 * t)
            out[i] = (s * env * amp * Short.MAX_VALUE * 0.7).toInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        return out
    }

    private fun renderChime(freqs: List<Double>, durationSec: Float, amp: Float): ShortArray {
        val count = (SAMPLE_RATE * durationSec).toInt()
        val out = ShortArray(count)
        val step = count / freqs.size.coerceAtLeast(1)
        for (i in 0 until count) {
            val idx = (i / step).coerceAtMost(freqs.lastIndex)
            val local = (i - idx * step).toDouble() / SAMPLE_RATE
            val f = freqs[idx]
            val env = (1.0 - exp(-local * 120.0)) * exp(-local * 8.0)
            val s = sin(2 * PI * f * local) + 0.15 * sin(2 * PI * f * 1.5 * local)
            out[i] = (s * env * amp * Short.MAX_VALUE * 0.75).toInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        return out
    }

    private fun renderSweep(pairs: List<Pair<Double, Double>>, durationSec: Float, amp: Float): ShortArray {
        val count = (SAMPLE_RATE * durationSec).toInt()
        val out = ShortArray(count)
        val phase = DoubleArray(pairs.size)
        for (i in 0 until count) {
            val progress = i.toDouble() / count
            val env = sin(PI * progress)
            var sum = 0.0
            pairs.forEachIndexed { idx, (f0, f1) ->
                val f = f0 + (f1 - f0) * progress
                phase[idx] += 2 * PI * f / SAMPLE_RATE
                sum += sin(phase[idx])
            }
            out[i] = ((sum / pairs.size) * env * amp * Short.MAX_VALUE * 0.7).toInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        return out
    }

    private fun triggerHaptic(context: Context, cue: SoundCue) {
        runCatching {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            } ?: return
            val ms = when (cue) {
                SoundCue.OPTICAL_LOCK, SoundCue.ADVANCED_TRANSFORM -> 28L
                SoundCue.ERROR, SoundCue.WARNING -> 35L
                else -> 14L
            }
            vibrator.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
        }
    }
}
