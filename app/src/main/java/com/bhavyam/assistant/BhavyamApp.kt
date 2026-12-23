package com.bhavyam.assistant

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import com.bhavyam.assistant.data.ConfigStore
import com.bhavyam.assistant.data.SecretStore
import com.bhavyam.assistant.memory.BhavyamDatabase

class BhavyamApp : Application() {

    lateinit var configStore: ConfigStore
        private set
    lateinit var secretStore: SecretStore
        private set
    lateinit var database: BhavyamDatabase
        private set

    override fun onCreate() {
        super.onCreate()
        configStore = ConfigStore(this)
        secretStore = SecretStore(this)
        database = BhavyamDatabase.getInstance(this)
        createNotificationChannels()
    }

    private fun createNotificationChannels() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val alertsChannel = NotificationChannel(
            CHANNEL_ALERTS,
            getString(R.string.notif_channel_alerts),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Study reminders, 20-20-20 eye care, hydration, and focus alerts."
        }
        nm.createNotificationChannel(alertsChannel)
    }

    companion object {
        const val CHANNEL_ALERTS = "bhavyam_alerts"
    }
}
