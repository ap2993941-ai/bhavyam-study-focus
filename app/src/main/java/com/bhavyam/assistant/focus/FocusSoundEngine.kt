package com.bhavyam.assistant.focus

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * 100% original procedural offline Focus Soundscapes engine (zero copyrighted MP3s):
 * Rain, Thunderstorm, Brown Noise, White Noise, Lo-Fi Focus, Soft Wind, 40Hz Gamma, Warm Drone.
 * Supports live volume updates, AudioFocusRequest (auto-pauses on phone calls!), and 528Hz test chime.
 */
class FocusSoundEngine(private val context: Context? = null) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var playJob: Job? = null
    private var audioTrack: AudioTrack? = null
    private var focusRequest: AudioFocusRequest? = null
    @Volatile private var activePreset: FocusAudioPreset = FocusAudioPreset.SILENCE
    @Volatile private var pausedByFocusLoss: Boolean = false
    @Volatile private var liveVolume: Float = 0.4f

    private val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
        when (change) {
            AudioManager.AUDIOFOCUS_LOSS -> stop()
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                pausedByFocusLoss = true
                runCatching { audioTrack?.pause() }
            }
            AudioManager.AUDIOFOCUS_GAIN -> {
                if (pausedByFocusLoss) {
                    pausedByFocusLoss = false
                    runCatching { audioTrack?.play() }
                }
            }
        }
    }

    fun currentPreset(): FocusAudioPreset = activePreset

    fun setVolume(volume: Float) {
        liveVolume = volume.coerceIn(0.05f, 0.95f)
    }

    fun start(preset: FocusAudioPreset, volume: Float = liveVolume) {
        stop()
        activePreset = preset
        liveVolume = volume.coerceIn(0.05f, 0.95f)
        if (preset == FocusAudioPreset.SILENCE) return

        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()

        context?.let { ctx ->
            val am = ctx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            if (am != null) {
                val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                    .setAudioAttributes(attrs)
                    .setOnAudioFocusChangeListener(focusListener)
                    .build()
                focusRequest = req
                val granted = runCatching { am.requestAudioFocus(req) }.getOrDefault(AudioManager.AUDIOFOCUS_REQUEST_GRANTED)
                if (granted != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
                    activePreset = FocusAudioPreset.SILENCE
                    return
                }
            }
        }

        val sampleRate = 24000
        val frameSamples = 2048
        val isStereo = preset == FocusAudioPreset.BINAURAL_40HZ
        val channelMask = if (isStereo) AudioFormat.CHANNEL_OUT_STEREO else AudioFormat.CHANNEL_OUT_MONO
        val minBuf = AudioTrack.getMinBufferSize(sampleRate, channelMask, AudioFormat.ENCODING_PCM_16BIT)

        val track = runCatching {
            AudioTrack.Builder()
                .setAudioAttributes(attrs)
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(sampleRate)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(channelMask)
                        .build()
                )
                .setBufferSizeInBytes(maxOf(minBuf, frameSamples * 4))
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        }.getOrNull() ?: return

        audioTrack = track
        pausedByFocusLoss = false
        track.play()

        playJob = scope.launch {
            val buf = ShortArray(if (isStereo) frameSamples * 2 else frameSamples)
            var brown = 0.0
            var windLp = 0.0
            var rumble = 0.0
            var rumbleEnv = 0.0
            var phaseL = 0.0
            var phaseR = 0.0
            var lfoPhase = 0.0
            val rng = Random(42)

            while (isActive) {
                if (pausedByFocusLoss) {
                    kotlinx.coroutines.delay(150L)
                    continue
                }
                val vol = liveVolume
                when (preset) {
                    FocusAudioPreset.BROWN_NOISE -> {
                        for (i in 0 until frameSamples) {
                            val w = rng.nextDouble(-1.0, 1.0)
                            brown = (brown + 0.02 * w).coerceIn(-1.0, 1.0) * 0.995
                            buf[i] = (brown * 3.0 * vol * 16000.0).toInt().coerceIn(-32000, 32000).toShort()
                        }
                    }
                    FocusAudioPreset.WHITE_NOISE -> {
                        for (i in 0 until frameSamples) {
                            val w = rng.nextDouble(-1.0, 1.0)
                            buf[i] = (w * vol * 7000.0).toInt().coerceIn(-32000, 32000).toShort()
                        }
                    }
                    FocusAudioPreset.RAIN_WASH -> {
                        for (i in 0 until frameSamples) {
                            val w = rng.nextDouble(-1.0, 1.0)
                            brown = (brown + 0.08 * w).coerceIn(-1.0, 1.0) * 0.94
                            val droplet = if (rng.nextInt(1200) == 0) rng.nextDouble(-0.7, 0.7) else 0.0
                            val sample = (brown * 0.7 + w * 0.12 + droplet * 0.45) * vol * 14000.0
                            buf[i] = sample.toInt().coerceIn(-32000, 32000).toShort()
                        }
                    }
                    FocusAudioPreset.THUNDERSTORM -> {
                        for (i in 0 until frameSamples) {
                            val w = rng.nextDouble(-1.0, 1.0)
                            brown = (brown + 0.09 * w).coerceIn(-1.0, 1.0) * 0.94
                            if (rng.nextInt(180000) == 0) rumbleEnv = 1.0
                            rumbleEnv *= 0.99994
                            rumble = rumble * 0.985 + w * 0.015
                            val sample = (brown * 0.55 + w * 0.1 + rumble * 5.0 * rumbleEnv) * vol * 14500.0
                            buf[i] = sample.toInt().coerceIn(-32000, 32000).toShort()
                        }
                    }
                    FocusAudioPreset.LOFI_HUM -> {
                        val c1 = 2.0 * PI * 130.81 / sampleRate
                        val c2 = 2.0 * PI * 196.00 / sampleRate
                        val c3 = 2.0 * PI * 246.94 / sampleRate
                        for (i in 0 until frameSamples) {
                            phaseL += c1
                            phaseR += c2
                            lfoPhase += c3
                            val crackle = if (rng.nextInt(4000) == 0) rng.nextDouble(-0.5, 0.5) else 0.0
                            val chord = (sin(phaseL) * 0.45 + sin(phaseR) * 0.35 + sin(lfoPhase) * 0.2) * 0.65
                            buf[i] = ((chord + crackle * 0.25) * vol * 10500.0).toInt().coerceIn(-32000, 32000).toShort()
                        }
                    }
                    FocusAudioPreset.SOFT_WIND -> {
                        for (i in 0 until frameSamples) {
                            lfoPhase += 2.0 * PI * 0.12 / sampleRate
                            val swell = 0.45 + 0.45 * (0.5 + 0.5 * sin(lfoPhase))
                            val w = rng.nextDouble(-1.0, 1.0)
                            windLp = windLp * 0.97 + w * 0.03
                            buf[i] = (windLp * 4.5 * swell * vol * 16000.0).toInt().coerceIn(-32000, 32000).toShort()
                        }
                    }
                    FocusAudioPreset.BINAURAL_40HZ -> {
                        val incL = 2.0 * PI * 200.0 / sampleRate
                        val incR = 2.0 * PI * 240.0 / sampleRate
                        for (i in 0 until frameSamples) {
                            phaseL += incL
                            phaseR += incR
                            buf[i * 2] = (sin(phaseL) * vol * 9000.0).toInt().toShort()
                            buf[i * 2 + 1] = (sin(phaseR) * vol * 9000.0).toInt().toShort()
                        }
                    }
                    FocusAudioPreset.WARM_DRONE -> {
                        val inc1 = 2.0 * PI * 110.0 / sampleRate
                        val inc2 = 2.0 * PI * 165.0 / sampleRate
                        for (i in 0 until frameSamples) {
                            phaseL += inc1
                            phaseR += inc2
                            lfoPhase += 2.0 * PI * 0.08 / sampleRate
                            val breath = 0.7 + 0.3 * sin(lfoPhase)
                            val s = (sin(phaseL) * 0.65 + sin(phaseR) * 0.35) * breath * vol * 11000.0
                            buf[i] = s.toInt().coerceIn(-32000, 32000).toShort()
                        }
                    }
                    FocusAudioPreset.SILENCE -> break
                }
                runCatching { track.write(buf, 0, buf.size) }
            }
        }
    }

    fun playTestChime() {
        scope.launch {
            val sr = 24000
            val samples = (sr * 0.35).toInt()
            val buf = ShortArray(samples)
            for (i in 0 until samples) {
                val t = i.toDouble() / sr
                val env = exp(-t * 8.0) * (i.toDouble() / 120.0).coerceAtMost(1.0)
                val wave = sin(2.0 * PI * 528.0 * t) * 0.7 + sin(2.0 * PI * 1056.0 * t) * 0.25
                buf[i] = (wave * env * 18000.0).toInt().coerceIn(-32000, 32000).toShort()
            }
            val track = runCatching {
                AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setSampleRate(sr)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(buf.size * 2)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()
            }.getOrNull() ?: return@launch

            runCatching {
                track.write(buf, 0, buf.size)
                track.play()
                kotlinx.coroutines.delay(450L)
                track.release()
            }
        }
    }

    fun stop() {
        activePreset = FocusAudioPreset.SILENCE
        pausedByFocusLoss = false
        playJob?.cancel()
        playJob = null
        runCatching {
            audioTrack?.pause()
            audioTrack?.flush()
            audioTrack?.release()
        }
        audioTrack = null
        val req = focusRequest
        focusRequest = null
        if (req != null && context != null) {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            runCatching { am?.abandonAudioFocusRequest(req) }
        }
    }
}
