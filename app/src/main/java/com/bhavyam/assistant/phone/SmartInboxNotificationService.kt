package com.bhavyam.assistant.phone

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.bhavyam.assistant.advanced.InboxCategory
import com.bhavyam.assistant.advanced.NextGenEngines
import com.bhavyam.assistant.guardian.SafetyGuard
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

/**
 * Step 2.1: Live NotificationListenerService Smart Inbox.
 * - Strictly local: classifies urgent / normal / promo / OTP / personal on-device.
 * - Redacts OTP/sensitive content from summaries before showing or passing to any model.
 * - Generates one-tap reply draft chips (never auto-sends).
 */
data class LiveInboxEntry(
    val id: String = UUID.randomUUID().toString().take(8),
    val packageName: String,
    val sender: String,
    val body: String,
    val category: InboxCategory,
    val suggestedReplies: List<String>,
    val receivedAtMs: Long = System.currentTimeMillis()
)

class SmartInboxNotificationService : NotificationListenerService() {

    override fun onListenerConnected() {
        super.onListenerConnected()
        _connected.value = true
    }

    override fun onListenerDisconnected() {
        _connected.value = false
        super.onListenerDisconnected()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        val pkg = sbn.packageName ?: return
        if (pkg == packageName || pkg == "android" || pkg == "com.android.systemui") return

        val extras = sbn.notification?.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty().trim()
        val text = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
            ?: extras.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty().trim()
        if (title.isBlank() && text.isBlank()) return

        // Block distracting notifications from blocked apps during an active focus session (never blocks calls/emergency/Settings)
        val focusState = com.bhavyam.assistant.focus.FocusPreferencesStore(this).load()
        if (com.bhavyam.assistant.focus.FocusBlockEngine.shouldBlockNotification(pkg, focusState)) {
            runCatching { cancelNotification(sbn.key) }
            return
        }

        val category = NextGenEngines.classifyMessage(title, text)
        val safeText = if (category == InboxCategory.OTP) {
            "[OTP redacted locally — open app directly]"
        } else {
            SafetyGuard.redactSensitiveText(text.take(240), isPasswordNode = false)
        }
        val entry = LiveInboxEntry(
            packageName = pkg,
            sender = title.ifBlank { pkg.substringAfterLast('.') },
            body = safeText,
            category = category,
            suggestedReplies = if (category == InboxCategory.OTP || category == InboxCategory.PROMO) {
                emptyList()
            } else {
                NextGenEngines.suggestReplies(text, hinglish = true)
            }
        )
        addEntry(entry)
    }

    companion object {
        private const val MAX_ITEMS = 60
        private val _connected = MutableStateFlow(false)
        val connectedFlow: StateFlow<Boolean> = _connected.asStateFlow()

        private val _entries = MutableStateFlow<List<LiveInboxEntry>>(emptyList())
        val entriesFlow: StateFlow<List<LiveInboxEntry>> = _entries.asStateFlow()

        fun addEntry(entry: LiveInboxEntry) {
            val current = _entries.value
            val dedup = current.filterNot { it.packageName == entry.packageName && it.sender == entry.sender && it.body == entry.body }
            _entries.value = (listOf(entry) + dedup).take(MAX_ITEMS)
        }

        fun clearInbox() {
            _entries.value = emptyList()
        }

        fun isPermissionGranted(context: Context): Boolean {
            val cn = ComponentName(context, SmartInboxNotificationService::class.java)
            val flat = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners").orEmpty()
            return flat.contains(cn.flattenToString()) || flat.contains(cn.flattenToShortString())
        }

        fun openSettingsIntent(): Intent =
            Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        fun buildLocalSummary(items: List<LiveInboxEntry>): String {
            if (items.isEmpty()) return "Smart Inbox empty — koi nayi notification nahi hai."
            val counts = items.groupingBy { it.category }.eachCount()
            val urgent = counts[InboxCategory.URGENT] ?: 0
            val personal = counts[InboxCategory.PERSONAL] ?: 0
            val otp = counts[InboxCategory.OTP] ?: 0
            val promo = counts[InboxCategory.PROMO] ?: 0
            val normal = counts[InboxCategory.NORMAL] ?: 0
            return "Total ${items.size}: Urgent $urgent · Personal $personal · OTP $otp · Normal $normal · Promo $promo"
        }
    }
}
