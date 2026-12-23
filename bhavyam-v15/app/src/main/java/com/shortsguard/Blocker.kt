package com.shortsguard

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import android.widget.Button
import android.widget.HorizontalScrollView
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/**
 * Exact Bhavyam-v15 Accessibility Blocker with bug fixes & crash guards:
 * - Screen-off & lock guard (never drains budgets while locked/off!)
 * - Always-on adult filter (browsers, YT, IG)
 * - YouTube Gatekeeper with non-looping "Not now" & 2-min break
 * - Exact Ai.studyVideo() EN+HI detector (study videos free all day; Shorts never study)
 * - 400ms BACK -> HOME Shorts/Reels fallback
 * - Exact Focus Shield overlay (+5 coins on Padhai pe chalo, max 5/day)
 * - Optional 20-20-20 Eye-Care reminder during active focus
 * - Safe runCatching around WindowManager/windows/notify
 */
class Blocker : AccessibilityService() {
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var store: Store
    private lateinit var rules: Rules
    private var popup: View? = null
    private var popupFor: Target? = null
    private var shieldView: View? = null
    private var lastBack = 0L
    private var noticeFor = 0L
    private var studying = false
    private var focusTicks = 0

    private val gate = Target("YouTube", "com.google.android.youtube", null)
    private val urlBars = mapOf(
        "com.android.chrome" to "url_bar",
        "com.brave.browser" to "url_bar",
        "com.microsoft.emmx" to "url_bar",
        "com.sec.android.app.sbrowser" to "location_bar_edit_text",
        "org.mozilla.firefox" to "mozac_browser_toolbar_url_view"
    )

    private val ticker = object : Runnable {
        override fun run() {
            val pending = rules.num("pending")
            rules.credit()
            if (pending > 0 && rules.num("pending") == 0) finished(pending)
            timerNotice()
            if (rules.focus()) {
                focusTicks++
                if (rules.flag("eyeCare") && focusTicks % 1200 == 0) eyeCareNotice()
            } else {
                focusTicks = 0
            }
            Ai.apply(this@Blocker, store, rules)
            check(count = true)
            handler.postDelayed(this, 1000)
        }
    }

    private fun timerNotice() {
        val until = rules.time("focusUntil")
        if (!rules.focus() || noticeFor == until) return
        noticeFor = until
        runCatching {
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(NotificationChannel("timer", "Focus timer", NotificationManager.IMPORTANCE_LOW))
            nm.notify(
                2,
                Notification.Builder(this, "timer")
                    .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                    .setContentTitle("Focus session on")
                    .setWhen(until).setUsesChronometer(true).setChronometerCountDown(true)
                    .setOngoing(true).setTimeoutAfter(maxOf(until - System.currentTimeMillis(), 1000L))
                    .build()
            )
        }
    }

    private fun eyeCareNotice() = runCatching {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("eye", "Eye Care", NotificationManager.IMPORTANCE_DEFAULT))
        nm.notify(
            4,
            Notification.Builder(this, "eye")
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle("20-20-20 Eye Care")
                .setContentText("Look 20 feet away for 20 seconds and sip water.")
                .setAutoCancel(true).build()
        )
    }

    private fun finished(minutes: Int) = runCatching {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("study", "Study", NotificationManager.IMPORTANCE_DEFAULT))
        nm.notify(
            1,
            Notification.Builder(this, "study")
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle("Session complete 🎉")
                .setContentText("$minutes min padhai poori. Coins mil gaye!")
                .build()
        )
    }

    override fun onServiceConnected() {
        store = Store(this)
        rules = Rules(this)
        handler.removeCallbacks(ticker)
        handler.post(ticker)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (::store.isInitialized) check(count = false)
    }

    private fun screenActive(): Boolean {
        val pm = getSystemService(PowerManager::class.java)
        if (pm != null && !pm.isInteractive) return false
        val km = getSystemService(KeyguardManager::class.java)
        return km == null || !km.isDeviceLocked
    }

    // Adult searches and sites are closed always: no setting, limit or warn-only mode changes this
    private fun adult(): Boolean {
        val root = rootInActiveWindow ?: return false
        val pkg = root.packageName?.toString() ?: return false
        if (pkg == packageName) return false
        val typed = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)?.takeIf { it.isEditable }?.text
        val url = urlBars[pkg]?.let { root.findAccessibilityNodeInfosByViewId("$pkg:id/$it").firstOrNull()?.text }
        if (pkg !in urlBars && pkg != gate.pkg && pkg != "com.instagram.android") return false
        if (!Ai.isAdult("${typed ?: ""} ${url ?: ""}")) return false
        performGlobalAction(GLOBAL_ACTION_HOME)
        toast("18+ content blocked")
        return true
    }

    private fun check(count: Boolean) {
        if (!screenActive()) {
            if (popup != null) hidePopup()
            return
        }
        if (adult() || protect()) return
        val root = rootInActiveWindow
        val pkg = root?.packageName?.toString()
        if (root != null && pkg != null) {
            rules.reason(pkg)?.let {
                if (it == "Daily limit over") rules.setFlag("lock:${java.time.LocalDate.now()}", true)
                leave(it); shield(it); return
            }
            if (count && rules.num("limit:$pkg") > 0) rules.tick(pkg)
            urlBars[pkg]?.let { id ->
                val bar = root.findAccessibilityNodeInfosByViewId("$pkg:id/$id").firstOrNull()
                if (bar != null && !bar.isFocused) {
                    val host = bar.text?.toString().orEmpty().lowercase()
                        .substringAfter("://").substringBefore("/").removePrefix("www.")
                    if (rules.set("sites").any { host == it || host.endsWith(".$it") }) {
                        leave("Website blocked", GLOBAL_ACTION_BACK); return
                    }
                }
            }
        }
        // YouTube gatekeeper: ask before watching, 2 min break after the budget
        val until = rules.time("gateUntil")
        val gated = pkg == gate.pkg && rules.flag("gate") && System.currentTimeMillis() >= until
        if (gated && until > 0L && System.currentTimeMillis() < until + 120000) {
            leave("2 minute break, phir poochunga"); return
        }
        val t = if (gated) gate else current()
        if (popup != null && t != popupFor) hidePopup()
        if (t == null) return
        if (t == gate) { ask(t); return }
        // Study videos are free all day; Shorts never count as study
        if (t.isVideo) {
            rootInActiveWindow?.let { r ->
                Ai.studyVideo(r, resources.displayMetrics.heightPixels)?.let { studying = it } ?: run {
                    if (!studying && resources.displayMetrics.heightPixels > resources.displayMetrics.widthPixels) return
                }
            }
            if (studying) return
        }
        val video = videoBudget(t)
        if (video != null && over(video)) block(video)
        else if (store.limit(t) == 0) ask(t)
        else if (over(t)) block(t)
        else if (count) {
            store.tick(t)
            video?.let { store.tick(it) }
            if (store.limit(t) - store.used(t) == 60) toast("1 minute left")
        }
    }

    // Split screen, floating window and uninstall protection
    private fun protect(): Boolean {
        val screen = resources.displayMetrics
        val apps = runCatching { windows.filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION } }.getOrDefault(emptyList())
        for (w in apps) {
            val pkg = runCatching { w.root?.packageName?.toString() }.getOrNull() ?: continue
            if (rules.reason(pkg) == null && pkg !in rules.set("blocklist")) continue
            val r = Rect().also { runCatching { w.getBoundsInScreen(it) } }
            val small = r.width() < screen.widthPixels * 0.9 || r.height() < screen.heightPixels * 0.7
            val split = apps.size > 1 && rules.flag("noSplit")
            val floating = (small || w.isInPictureInPictureMode) && rules.flag("noFloat")
            if (split || floating) { leave("Not allowed in split or floating window"); return true }
        }
        val root = rootInActiveWindow ?: return false
        val pkg = root.packageName?.toString().orEmpty()
        if ((rules.strict() || rules.flag("lock:${java.time.LocalDate.now()}")) && rules.flag("noUninstall") &&
            (pkg.contains("settings") || pkg.contains("packageinstaller")) &&
            root.findAccessibilityNodeInfosByText("Bhavyam").isNotEmpty()
        ) {
            leave("Strict mode is on", GLOBAL_ACTION_BACK); return true
        }
        return false
    }

    private fun leave(why: String, action: Int = GLOBAL_ACTION_HOME) {
        val now = SystemClock.elapsedRealtime()
        if (now - lastBack < 1500) return
        lastBack = now
        if (rules.flag("warnOnly") && !rules.strict() && !rules.focus()) toast("$why · Padhai pe wapas aao")
        else {
            performGlobalAction(action)
            toast(why)
        }
    }

    private val closeShield = Runnable {
        shieldView?.let { v -> runCatching { getSystemService(WindowManager::class.java).removeView(v) } }
        shieldView = null
    }

    private fun shield(why: String) {
        if (shieldView != null || (rules.flag("warnOnly") && !rules.strict() && !rules.focus())) return
        rules.setNum("blocked", rules.num("blocked") + 1)
        val day = "blk:${java.time.LocalDate.now()}"
        rules.setNum(day, rules.num(day) + 1)
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
            setPadding(64, 64, 64, 64); background = Ui.back(rules.num("theme") == 1)
        }
        val ink = if (rules.num("theme") == 1) Color.WHITE else Ui.ink
        box.addView(TextView(this).apply {
            text = "🛡 FOCUS SHIELD\n\nDon't get distracted!\n$why\n${if (rules.focus()) "${(rules.time("focusUntil") - System.currentTimeMillis()) / 60000 + 1} min left · No emergency exit" else ""}"
            textSize = 22f; gravity = Gravity.CENTER; setTextColor(ink)
        })
        box.addView(Button(this).apply {
            Ui.primary(this)
            text = "📚 Padhai pe chalo"
            setOnClickListener {
                rules.setNum("switches", rules.num("switches") + 1)
                val key = "points:${java.time.LocalDate.now()}"
                if (rules.num(key) < 5) {
                    rules.setNum(key, rules.num(key) + 1)
                    rules.setNum("coins", rules.num("coins") + 5)
                }
                closeShield.run()
                open(packageManager.getLaunchIntentForPackage(rules.set("studyApps").firstOrNull() ?: packageName))
            }
        })
        runCatching {
            getSystemService(WindowManager::class.java).addView(
                box,
                WindowManager.LayoutParams(
                    -1, -1,
                    WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT
                )
            )
            shieldView = box
            handler.postDelayed(closeShield, 4000)
        }
    }

    private fun current(): Target? {
        val root = rootInActiveWindow ?: return null
        val pkg = root.packageName?.toString()
        return TARGETS.filter { it.pkg == pkg && store.enabled(it) }
            .sortedBy { it.isVideo }.firstOrNull { visible(root, it) }
    }

    private fun visible(root: AccessibilityNodeInfo, t: Target): Boolean {
        val id = t.viewId ?: return true
        if (id.startsWith("tab:")) {
            val label = id.removePrefix("tab:")
            return root.findAccessibilityNodeInfosByText(label).any { it.isVisibleToUser && it.isSelected }
        }
        return root.findAccessibilityNodeInfosByViewId("${t.pkg}:id/$id").any { it.isVisibleToUser }
    }

    // When the YouTube video budget is over, Shorts is closed too
    private fun videoBudget(t: Target): Target? =
        TARGETS.find { it.isVideo && it.pkg == t.pkg && it != t && store.enabled(it) && store.limit(it) > 0 }

    private fun over(t: Target) = store.limit(t) > 0 && store.used(t) >= store.limit(t)

    private fun block(t: Target) {
        if (SystemClock.elapsedRealtime() - lastBack < 1500) return
        store.addBlock(t)
        rules.setFlag("lock:${java.time.LocalDate.now()}", true)
        val msg = "${t.name} is blocked until tomorrow"
        if (t.viewId == null) {
            leave(msg, GLOBAL_ACTION_HOME)
        } else {
            leave(msg, GLOBAL_ACTION_BACK)
            // 400ms fallback: if still inside Shorts/Reels, go Home!
            handler.postDelayed({
                val still = current()
                if (still == t) performGlobalAction(GLOBAL_ACTION_HOME)
            }, 400)
        }
    }

    private fun ask(t: Target) {
        if (popup != null) return
        val dark = rules.num("theme") == 1
        val ink = if (dark) Color.WHITE else Ui.ink
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(64, 64, 64, 64)
            background = Ui.back(dark)
        }
        fun text(s: String, size: Float) = TextView(this).apply {
            text = s; textSize = size; gravity = Gravity.CENTER
            setTextColor(ink); setPadding(0, 16, 0, 24)
            box.addView(this)
        }
        fun button(label: String, action: () -> Unit) = box.addView(Button(this).apply {
            Ui.primary(this)
            text = label
            setOnClickListener { action() }
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = 14 })
        fun grant(m: Int) {
            hidePopup()
            if (t == gate) rules.setTime("gateUntil", System.currentTimeMillis() + m * 60000L)
            else store.setLimit(t, m)
        }

        text("${t.name}\nAaj kitne minute dekhoge?", 20f)
        for (m in if (t.isVideo || t == gate) listOf(15, 20, 25, 30) else listOf(10, 15, 30)) button("$m minutes") { grant(m) }
        if (t.isVideo || t == gate) {
            var custom = 60
            fun show() = "${custom / 60} h ${custom % 60} min"
            val value = text(show(), 22f)
            button("+ 15 min") { custom = minOf(custom + 15, 720); value.text = show() }
            button("- 15 min") { custom = maxOf(custom - 15, 15); value.text = show() }
            button("Custom time set karo") { grant(custom) }
        }
        button("📚 Study now") {
            hidePopup()
            open(packageManager.getLaunchIntentForPackage(packageName))
        }
        val strip = LinearLayout(this)
        val words = listOf("notes", "anki", "quiz", "study", "edu", "class", "khan", "coursera", "udemy", "notion", "pdf")
        val main = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        runCatching {
            packageManager.queryIntentActivities(main, 0).map { it.activityInfo }
                .distinctBy { it.packageName }
                .filter { a -> a.packageName != packageName && words.any { a.loadLabel(packageManager).toString().lowercase().contains(it) } }
                .forEach { a ->
                    strip.addView(ImageButton(this).apply {
                        setImageDrawable(a.loadIcon(packageManager))
                        contentDescription = a.loadLabel(packageManager)
                        scaleType = ImageView.ScaleType.FIT_CENTER
                        setBackgroundColor(Color.TRANSPARENT)
                        setOnClickListener { hidePopup(); open(packageManager.getLaunchIntentForPackage(a.packageName)) }
                    }, LinearLayout.LayoutParams(140, 140))
                }
        }
        box.addView(HorizontalScrollView(this).apply { addView(strip) })
        button("Not now") {
            hidePopup()
            if (t == gate) rules.setTime("gateUntil", System.currentTimeMillis() + 5000L)
            performGlobalAction(if (t.viewId == null) GLOBAL_ACTION_HOME else GLOBAL_ACTION_BACK)
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT
        )
        val screen = ScrollView(this).apply { isFillViewport = true; addView(box) }
        runCatching {
            getSystemService(WindowManager::class.java).addView(screen, params)
            popup = screen
            popupFor = t
        }
    }

    private fun open(intent: Intent?) {
        intent?.let { runCatching { startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
    }

    private fun hidePopup() {
        popup?.let { v -> runCatching { getSystemService(WindowManager::class.java).removeView(v) } }
        popup = null
        popupFor = null
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()

    override fun onInterrupt() {}

    override fun onDestroy() {
        handler.removeCallbacks(ticker)
        hidePopup()
        closeShield.run()
        super.onDestroy()
    }
}
