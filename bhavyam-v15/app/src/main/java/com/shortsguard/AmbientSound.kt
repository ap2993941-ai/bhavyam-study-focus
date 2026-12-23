package com.shortsguard

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import kotlin.concurrent.thread
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/** Zero-dep procedural offline focus soundscapes (Rain, Storm, Brown, White, Lo-Fi, 40Hz) + AudioFocus call-pause + 528Hz chime. */
object AmbientSound {
    enum class Preset(val label: String) {
        OFF("Off"), RAIN("Rain"), STORM("Thunderstorm"), BROWN("Brown Noise"),
        WHITE("White Noise"), LOFI("Lo-Fi"), GAMMA40("40Hz Gamma")
    }

    @Volatile private var running = false
    @Volatile private var paused = false
    @Volatile private var volume = 0.4f
    @Volatile private var current = Preset.OFF
    private var track: AudioTrack? = null
    private var req: AudioFocusRequest? = null

    fun active(): Preset = current
    fun setVolume(v: Float) { volume = v.coerceIn(0.05f, 0.95f) }

    fun start(c: Context, preset: Preset) {
        stop(c)
        if (preset == Preset.OFF) return
        val attrs = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
        val am = c.getSystemService(AudioManager::class.java)
        val fr = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setAudioAttributes(attrs).setOnAudioFocusChangeListener { ch ->
            when (ch) {
                AudioManager.AUDIOFOCUS_LOSS -> stop(c)
                AudioManager.AUDIOFOCUS_LOSS_TRANSIENT, AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> { paused = true; runCatching { track?.pause() } }
                AudioManager.AUDIOFOCUS_GAIN -> { paused = false; runCatching { track?.play() } }
            }
        }.build()
        req = fr
        if (runCatching { am?.requestAudioFocus(fr) }.getOrDefault(AudioManager.AUDIOFOCUS_REQUEST_GRANTED) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) return

        val sr = 24000
        val frames = 2048
        val stereo = preset == Preset.GAMMA40
        val mask = if (stereo) AudioFormat.CHANNEL_OUT_STEREO else AudioFormat.CHANNEL_OUT_MONO
        val min = AudioTrack.getMinBufferSize(sr, mask, AudioFormat.ENCODING_PCM_16BIT)
        val t = runCatching {
            AudioTrack.Builder().setAudioAttributes(attrs)
                .setAudioFormat(AudioFormat.Builder().setSampleRate(sr).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(mask).build())
                .setBufferSizeInBytes(maxOf(min, frames * 4)).setTransferMode(AudioTrack.MODE_STREAM).build()
        }.getOrNull() ?: return
        track = t; current = preset; running = true; paused = false
        t.play()
        thread {
            val buf = ShortArray(if (stereo) frames * 2 else frames)
            val rng = Random(42)
            var brown = 0.0; var rumble = 0.0; var env = 0.0; var p1 = 0.0; var p2 = 0.0; var p3 = 0.0
            while (running) {
                if (paused) { Thread.sleep(150); continue }
                val vol = volume
                when (preset) {
                    Preset.BROWN -> for (i in 0 until frames) { brown = (brown + 0.02 * rng.nextDouble(-1.0, 1.0)).coerceIn(-1.0, 1.0) * 0.995; buf[i] = (brown * 3.0 * vol * 16000).toInt().coerceIn(-32000, 32000).toShort() }
                    Preset.WHITE -> for (i in 0 until frames) { buf[i] = (rng.nextDouble(-1.0, 1.0) * vol * 7000).toInt().toShort() }
                    Preset.RAIN -> for (i in 0 until frames) { val w = rng.nextDouble(-1.0, 1.0); brown = (brown + 0.08 * w).coerceIn(-1.0, 1.0) * 0.94; val d = if (rng.nextInt(1200) == 0) rng.nextDouble(-0.7, 0.7) else 0.0; buf[i] = ((brown * 0.7 + w * 0.12 + d * 0.45) * vol * 14000).toInt().coerceIn(-32000, 32000).toShort() }
                    Preset.STORM -> for (i in 0 until frames) { val w = rng.nextDouble(-1.0, 1.0); brown = (brown + 0.09 * w).coerceIn(-1.0, 1.0) * 0.94; if (rng.nextInt(180000) == 0) env = 1.0; env *= 0.99994; rumble = rumble * 0.985 + w * 0.015; buf[i] = ((brown * 0.55 + w * 0.1 + rumble * 5.0 * env) * vol * 14500).toInt().coerceIn(-32000, 32000).toShort() }
                    Preset.LOFI -> for (i in 0 until frames) { p1 += 2 * PI * 130.81 / sr; p2 += 2 * PI * 196.0 / sr; p3 += 2 * PI * 246.94 / sr; val c = (sin(p1) * 0.45 + sin(p2) * 0.35 + sin(p3) * 0.2) * 0.65; buf[i] = (c * vol * 10500).toInt().coerceIn(-32000, 32000).toShort() }
                    Preset.GAMMA40 -> for (i in 0 until frames) { p1 += 2 * PI * 200.0 / sr; p2 += 2 * PI * 240.0 / sr; buf[i * 2] = (sin(p1) * vol * 9000).toInt().toShort(); buf[i * 2 + 1] = (sin(p2) * vol * 9000).toInt().toShort() }
                    Preset.OFF -> break
                }
                runCatching { t.write(buf, 0, buf.size) }
            }
        }
    }

    fun playTestChime() = thread {
        val sr = 24000; val n = (sr * 0.35).toInt(); val buf = ShortArray(n)
        for (i in 0 until n) { val t = i.toDouble() / sr; buf[i] = (sin(2 * PI * 528.0 * t) * exp(-t * 8.0) * 16000).toInt().coerceIn(-32000, 32000).toShort() }
        val tr = runCatching {
            AudioTrack.Builder()
                .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT).build())
                .setAudioFormat(AudioFormat.Builder().setSampleRate(sr).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setBufferSizeInBytes(buf.size * 2).setTransferMode(AudioTrack.MODE_STATIC).build()
        }.getOrNull() ?: return@thread
        runCatching { tr.write(buf, 0, buf.size); tr.play(); Thread.sleep(450); tr.release() }
    }

    fun stop(c: Context) {
        running = false; paused = false; current = Preset.OFF
        runCatching { track?.pause(); track?.flush(); track?.release() }
        track = null
        req?.let { r -> runCatching { c.getSystemService(AudioManager::class.java)?.abandonAudioFocusRequest(r) } }
        req = null
    }
}
