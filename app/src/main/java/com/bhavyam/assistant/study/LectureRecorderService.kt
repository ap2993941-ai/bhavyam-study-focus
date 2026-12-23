package com.bhavyam.assistant.study

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.MediaRecorder
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.bhavyam.assistant.BhavyamApp
import com.bhavyam.assistant.MainActivity
import com.bhavyam.assistant.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Step 2.4: Foreground Lecture Recorder Service.
 * Saves AAC .m4a lecture recordings strictly locally and lets the owner attach
 * STT transcripts right into the Study Notebook (StudyStore).
 */
class LectureRecorderService : Service() {

    private var recorder: MediaRecorder? = null
    private var currentFile: File? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopRecording()
                return START_NOT_STICKY
            }
            else -> {
                val title = intent?.getStringExtra(EXTRA_TITLE).orEmpty().ifBlank { "Lecture" }
                startRecording(title)
                return START_STICKY
            }
        }
    }

    private fun startRecording(title: String) {
        if (_recording.value) return
        val dir = File(filesDir, "lectures").apply { mkdirs() }
        val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.ROOT).format(Date())
        val safeTitle = title.replace(Regex("[^A-Za-z0-9_-]"), "_").take(24)
        val file = File(dir, "${safeTitle}_$ts.m4a")
        currentFile = file

        val notif = buildNotification("Recording: $title")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        } else {
            startForeground(NOTIF_ID, notif)
        }

        val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(this) else @Suppress("DEPRECATION") MediaRecorder()
        runCatching {
            mr.setAudioSource(MediaRecorder.AudioSource.MIC)
            mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            mr.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            mr.setAudioSamplingRate(16000)
            mr.setAudioEncodingBitRate(64000)
            mr.setOutputFile(file.absolutePath)
            mr.prepare()
            mr.start()
            recorder = mr
            _recording.value = true
            _lastSavedPath.value = file.absolutePath
            _status.value = "Recording locally to ${file.name}"
        }.onFailure {
            _status.value = "Recorder error: ${it.message}"
            runCatching { mr.release() }
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun stopRecording() {
        runCatching {
            recorder?.stop()
            recorder?.release()
        }
        recorder = null
        _recording.value = false
        val name = currentFile?.name.orEmpty()
        _status.value = if (name.isNotBlank()) "Saved locally: $name" else "Stopped"
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        if (_recording.value) stopRecording()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun buildNotification(text: String): Notification {
        val openIntent = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, BhavyamApp.CHANNEL_ALERTS)
            .setSmallIcon(R.drawable.ic_bhavyam_mono)
            .setContentTitle("Lecture Recorder")
            .setContentText(text)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .build()
    }

    companion object {
        const val ACTION_START = "com.bhavyam.lecture.START"
        const val ACTION_STOP = "com.bhavyam.lecture.STOP"
        const val EXTRA_TITLE = "extra_title"
        private const val NOTIF_ID = 4412

        private val _recording = MutableStateFlow(false)
        val recordingFlow: StateFlow<Boolean> = _recording.asStateFlow()

        private val _status = MutableStateFlow("Idle")
        val statusFlow: StateFlow<String> = _status.asStateFlow()

        private val _lastSavedPath = MutableStateFlow("")
        val lastSavedPathFlow: StateFlow<String> = _lastSavedPath.asStateFlow()

        fun start(context: Context, title: String) {
            val intent = Intent(context, LectureRecorderService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_TITLE, title)
            }
            context.startForegroundService(intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, LectureRecorderService::class.java).apply { action = ACTION_STOP }
            context.startService(intent)
        }

        fun saveTranscriptToNotebook(context: Context, title: String, transcript: String) {
            if (transcript.isBlank()) return
            val store = StudyStore(context)
            val state = store.load()
            store.save(
                state.copy(
                    notes = state.notes + StudyNote(
                        title = title.ifBlank { "Lecture Note" },
                        subject = "Lecture",
                        body = transcript.trim()
                    )
                )
            )
        }
    }
}
