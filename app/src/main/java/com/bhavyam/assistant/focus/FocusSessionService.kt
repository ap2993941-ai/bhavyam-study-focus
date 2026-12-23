package com.bhavyam.assistant.focus

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.bhavyam.assistant.MainActivity
import com.bhavyam.assistant.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Transparent persistent foreground notification showing active Focus session status
 * (Strict Mode ON/OFF, remaining time, and clear reminder that Calls & Settings remain allowed).
 * Zero stealth, zero hidden background work.
 */
class FocusSessionService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var tickJob: Job? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureChannel()
        if (intent?.action == ACTION_STOP) {
            val store = FocusPreferencesStore(this)
            val state = store.load()
            if (FocusBlockEngine.isStrictSessionActive(state)) {
                // Exact Strict Mode rule: cannot be stopped until 00:00:00.
                startForegroundCompat(buildNotification(state))
                startTicker()
                return START_STICKY
            }
            tickJob?.cancel()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        val state = FocusPreferencesStore(this).load()
        startForegroundCompat(buildNotification(state))
        startTicker()
        return START_STICKY
    }

    private fun startTicker() {
        tickJob?.cancel()
        tickJob = scope.launch {
            val store = FocusPreferencesStore(this@FocusSessionService)
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            var elapsedSec = 0
            while (isActive) {
                val state = store.load()
                if (!state.activeSessionRunning) {
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                    break
                }
                val rem = FocusBlockEngine.remainingSessionSeconds(state)
                if (rem <= 0 && state.activeSessionPausedRemainingSec == null) {
                    val completed = FocusBlockEngine.completeActiveSession(state)
                    store.save(completed)
                    FocusWidgetProvider.updateAll(this@FocusSessionService)
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                    break
                }
                if (state.activeSessionPausedRemainingSec == null) {
                    elapsedSec++
                    if (state.eyeCare2020Enabled && elapsedSec > 0 && elapsedSec % 1200 == 0) {
                        val eyeNote = NotificationCompat.Builder(this@FocusSessionService, CHANNEL_ID)
                            .setSmallIcon(R.drawable.ic_bhavyam_mono)
                            .setContentTitle("20-20-20 Eye Care Break")
                            .setContentText("Look 20 feet away for 20 seconds and blink slowly.")
                            .setAutoCancel(true)
                            .build()
                        runCatching { nm.notify(NOTIF_ID + 10, eyeNote) }
                    }
                    if (state.hydrationReminderEnabled && elapsedSec > 0 && elapsedSec % 2700 == 0) {
                        val hydNote = NotificationCompat.Builder(this@FocusSessionService, CHANNEL_ID)
                            .setSmallIcon(R.drawable.ic_bhavyam_mono)
                            .setContentTitle("Hydration Reminder")
                            .setContentText("Drink a glass of water to keep focus sharp!")
                            .setAutoCancel(true)
                            .build()
                        runCatching { nm.notify(NOTIF_ID + 11, hydNote) }
                    }
                    if (state.stretchReminderEnabled && elapsedSec > 0 && elapsedSec % 3600 == 0) {
                        val strNote = NotificationCompat.Builder(this@FocusSessionService, CHANNEL_ID)
                            .setSmallIcon(R.drawable.ic_bhavyam_mono)
                            .setContentTitle("Quick Stretch Break")
                            .setContentText("Roll your shoulders, stand up for 30s, and reset posture.")
                            .setAutoCancel(true)
                            .build()
                        runCatching { nm.notify(NOTIF_ID + 12, strNote) }
                    }
                }
                nm.notify(NOTIF_ID, buildNotification(state))
                delay(1000L)
            }
        }
    }

    private fun buildNotification(state: FocusConfigState): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            NOTIF_ID,
            Intent(this, MainActivity::class.java).apply {
                putExtra(FocusWidgetProvider.EXTRA_OPEN_ROUTE, "home")
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val rem = FocusBlockEngine.remainingSessionSeconds(state)
        val strict = FocusBlockEngine.isStrictSessionActive(state)
        val title = if (strict) {
            "Strict Focus Active · ${FocusBlockEngine.formatDurationHms(rem)} left"
        } else {
            "Focus Active · ${FocusBlockEngine.formatDurationHms(rem)} left"
        }
        val body = if (strict) {
            "${state.activeSessionSubject} · Cannot cancel until 00:00:00. Calls & Settings stay allowed."
        } else {
            "${state.activeSessionSubject} · Calls & Settings always allowed."
        }
        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_bhavyam_mono)
            .setContentTitle(title)
            .setContentText(body)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openIntent)

        if (!strict) {
            val stopIntent = PendingIntent.getService(
                this,
                NOTIF_ID + 1,
                Intent(this, FocusSessionService::class.java).apply { action = ACTION_STOP },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(0, "Stop", stopIntent)
        }
        return builder.build()
    }

    private fun startForegroundCompat(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, notification)
        }
    }

    private fun ensureChannel() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val ch = NotificationChannel(
            CHANNEL_ID,
            "BHAVYAM Focus Timer",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Transparent status notification while a focus session is active."
        }
        nm.createNotificationChannel(ch)
    }

    override fun onDestroy() {
        tickJob?.cancel()
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val CHANNEL_ID = "bhavyam_focus_session"
        private const val NOTIF_ID = 6012
        private const val ACTION_STOP = "com.bhavyam.assistant.focus.STOP"

        fun start(context: Context) {
            runCatching {
                ContextCompat.startForegroundService(context, Intent(context, FocusSessionService::class.java))
            }
        }

        fun stopIfAllowed(context: Context) {
            val state = FocusPreferencesStore(context).load()
            if (FocusBlockEngine.isStrictSessionActive(state)) return
            runCatching {
                context.startService(Intent(context, FocusSessionService::class.java).apply { action = ACTION_STOP })
            }
        }
    }
}
