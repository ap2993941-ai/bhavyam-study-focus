package com.bhavyam.assistant.control

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast
import com.bhavyam.assistant.BhavyamApp
import com.bhavyam.assistant.focus.FocusBlockEngine
import com.bhavyam.assistant.focus.FocusBlockedOverlayActivity
import com.bhavyam.assistant.focus.FocusConfigState
import com.bhavyam.assistant.focus.FocusPreferencesStore
import com.bhavyam.assistant.focus.FocusScreenTimeHelper
import com.bhavyam.assistant.focus.FocusVerdict
import com.bhavyam.assistant.focus.ShortFormTargets
import com.bhavyam.assistant.memory.FocusUsageEventEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.LocalDate

/**
 * Lightweight screen text snapshot for optional Study OCR / "Quiz from screen" ONLY.
 * Never reads password fields, OTPs, banking, or payment apps.
 */
data class SafeNodeInfo(
    val text: String,
    val contentDescription: String
)

data class SafeScreenSnapshot(
    val packageName: String,
    val blockedReason: String?,
    val nodes: List<SafeNodeInfo>
)

/**
 * Pure Study & Focus Accessibility Blocker (v10.0 — NO VPN, NO Skydive, NO Whole-Phone Commander).
 *
 * Guarantees:
 * - isAccessibilityTool="false" explicitly set in XML.
 * - NEVER blocks Phone calls, emergency dialers, telecom/incallui, permission dialogs, or Android Settings.
 * - NEVER reads password fields, OTPs, banking/UPI apps, or uploads any screen text off-device.
 * - Respects screen-off & locked state (never drains daily budgets while locked/off).
 * - Shorts/Reels/Spotlight blocker: GLOBAL_ACTION_BACK; if still on Shorts after 400ms -> GLOBAL_ACTION_HOME + Blocked Overlay!
 * - Keeps 100% of Bhavyam-v10 (ShortsGuard) features: YouTube Gatekeeper, 8 short-form target budgets
 *   (with YT Video -> Shorts linking), 1-min warning toast, Study Apps allowlist, Warning-only mode.
 */
class BhavyamAccessibilityService : AccessibilityService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler = Handler(Looper.getMainLooper())
    private var lastOverlayLaunchMs: Long = 0L
    private var lastUsageRefreshMs: Long = 0L
    private var lastBudgetTickMs: Long = 0L
    private var lastToastMs: Long = 0L
    private var cachedUsageMap: Map<String, Int> = emptyMap()
    private var lastLoggedLaunchPkg: String = ""
    private var lastKnownLocked: Boolean = false

    override fun onServiceConnected() {
        super.onServiceConnected()
        _instance = this
        _connected.value = true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val pkg = event?.packageName?.toString() ?: return
        _activePackage.value = pkg

        // Respect screen-off / device lock state (never drain budgets while locked or screen off!)
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
        if (pm != null && !pm.isInteractive) return
        if (isDeviceLocked()) {
            lastKnownLocked = true
            return
        }

        // Record screen unlock transition locally in Room
        val wasLocked = lastKnownLocked
        lastKnownLocked = false
        if (wasLocked) {
            logUsageEvent("SCREEN_UNLOCK", pkg, "Device unlocked")
        }

        // Hard safety: NEVER inspect or block Phone/Dialer/Emergency/Settings/PermissionController/Banking
        if (FocusBlockEngine.isProtectedPackage(pkg) || isSensitiveFinancePackage(pkg)) return

        // Record real App Launch transitions in local Room DB
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED && pkg != lastLoggedLaunchPkg) {
            lastLoggedLaunchPkg = pkg
            logUsageEvent("APP_LAUNCH", pkg, pkg.substringAfterLast('.'))
        }

        val focusStore = FocusPreferencesStore(this)
        val focusState = focusStore.load()
        val todayIso = LocalDate.now().toString()
        val warnOnly = focusState.warnOnlyWhenUnlocked &&
            !focusState.activeSessionRunning &&
            !FocusBlockEngine.isStrictSessionActive(focusState)

        // 1. Optional Home / Launcher bypass guard during active Strict Focus (keeps Dialer & Settings allowed)
        if (FocusBlockEngine.shouldBlockLauncherInStrict(pkg, focusState)) {
            launchBlockedOverlayThrottled("Strict Focus Active", "Home screen paused until 00:00:00. Calls & Settings stay allowed.")
            return
        }

        // 2. Per-app block + daily limit + Study Apps allowlist + schedule enforcement
        val usedToday = getCachedUsageMinutes(pkg)
        val appDecision = FocusBlockEngine.evaluateAppAccess(
            packageName = pkg,
            usedMinutesToday = usedToday,
            state = focusState
        )
        if (appDecision.verdict != FocusVerdict.ALLOW) {
            if (warnOnly) {
                toastThrottled(appDecision.reason)
            } else {
                logUsageEvent("BLOCK_HIT", pkg, appDecision.reason)
                recordBlockIfDue(focusStore, focusState)
                performGlobalAction(GLOBAL_ACTION_HOME)
                launchBlockedOverlayThrottled(pkg.substringAfterLast('.'), appDecision.reason)
                return
            }
        }

        val eventSignals = buildList {
            event.text?.forEach { add(it.toString()) }
            event.contentDescription?.let { add(it.toString()) }
            event.source?.viewIdResourceName?.let { add(it) }
        }

        // 3. YouTube Gatekeeper ("Aaj kitne minute dekhoge?" — non-looping grantUntil window)
        if (pkg == "com.google.android.youtube" &&
            event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
            FocusBlockEngine.shouldShowYouTubeGate(focusState)
        ) {
            val now = System.currentTimeMillis()
            if (now - lastOverlayLaunchMs >= 1500L) {
                lastOverlayLaunchMs = now
                FocusBlockedOverlayActivity.launchYouTubeGate(this)
                return
            }
        }

        // 4. Short-Form Target Daily Budgets (YT Videos/Shorts linked!, IG Reels, Snap Spotlight, FB Reels, TikTok, Moj, Josh)
        val matchedTarget = ShortFormTargets.all.firstOrNull { spec ->
            focusState.targetEnabled[spec.id] == true &&
                spec.packageName == pkg.lowercase() &&
                (spec.id == ShortFormTargets.YT_VIDEOS ||
                    spec.keywords.any { kw -> eventSignals.any { s -> s.lowercase().contains(kw) } })
        }
        if (matchedTarget != null) {
            val linkedExhausted = ShortFormTargets.isYoutubeBudgetLinkedExhausted(focusState, matchedTarget.id)
            val (ticked, warnOneMin) = tickBudgetIfDue(focusStore, focusState, matchedTarget.id, todayIso)
            if (warnOneMin) {
                toastThrottled("1 minute left for ${matchedTarget.label} today!")
            }
            val usedSec = ticked.targetUsedSecToday[matchedTarget.id] ?: 0
            val limitSec = ShortFormTargets.limitSeconds(ticked, matchedTarget.id)
            if (linkedExhausted || (limitSec > 0 && usedSec >= limitSec)) {
                val msg = if (linkedExhausted) {
                    "YouTube video budget ended — Shorts closed automatically too!"
                } else {
                    "${matchedTarget.label} daily budget finished (${limitSec / 60}m). Resets at 00:00."
                }
                if (warnOnly) {
                    toastThrottled(msg)
                } else {
                    focusStore.save(ShortFormTargets.recordTargetBlock(ticked, matchedTarget.id, todayIso))
                    logUsageEvent("BLOCK_HIT", pkg, msg)
                    val isVideo = matchedTarget.id == ShortFormTargets.YT_VIDEOS
                    if (isVideo) {
                        performGlobalAction(GLOBAL_ACTION_HOME)
                        launchBlockedOverlayThrottled(matchedTarget.label, msg)
                    } else {
                        performBackThenHomeIfStillShorts(pkg, matchedTarget.label, msg, focusState)
                    }
                    return
                }
            }
        }

        // 5. Instant Shorts / Reels / Spotlight Blocker with 400ms BACK -> HOME fallback
        val shortDecision = FocusBlockEngine.detectShortFormFeed(pkg, eventSignals, focusState)
        if (shortDecision.verdict != FocusVerdict.ALLOW) {
            if (warnOnly) {
                toastThrottled(shortDecision.reason)
            } else {
                logUsageEvent("BLOCK_HIT", pkg, shortDecision.reason)
                recordBlockIfDue(focusStore, focusState)
                performBackThenHomeIfStillShorts(pkg, pkg.substringAfterLast('.'), shortDecision.reason, focusState)
                return
            }
        }

        // 6. Strict YouTube Study Mode (Shorts/Home/Recommendations -> BACK + 400ms fallback; lectures/search allowed)
        if (pkg == "com.google.android.youtube") {
            val ytDecision = FocusBlockEngine.detectYouTubeStudyViolation(eventSignals, focusState)
            if (ytDecision.verdict != FocusVerdict.ALLOW) {
                logUsageEvent("BLOCK_HIT", pkg, ytDecision.reason)
                recordBlockIfDue(focusStore, focusState)
                performBackThenHomeIfStillShorts(pkg, "YouTube Study Mode", ytDecision.reason, focusState)
                return
            }
        }

        // 7. Browser URL-bar / title / visible text blocker & Browser Study Mode (NO VPN)
        if (pkg in FocusBlockEngine.monitoredBrowserPackages) {
            val (urlText, pageTexts) = extractBrowserSignals(rootInActiveWindow, eventSignals)
            if (urlText.isNotBlank() && event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
                logUsageEvent("BROWSING_HIT", pkg, FocusBlockEngine.extractHost(urlText).ifBlank { urlText.take(60) })
            }
            val siteDecision = FocusBlockEngine.evaluateBrowserContent(urlText, pageTexts, focusState)
            if (siteDecision.verdict != FocusVerdict.ALLOW) {
                logUsageEvent("BLOCK_HIT", pkg, siteDecision.reason)
                recordBlockIfDue(focusStore, focusState)
                performGlobalAction(GLOBAL_ACTION_BACK)
                launchBlockedOverlayThrottled(urlText.ifBlank { "Blocked Page" }, siteDecision.reason)
            }
        }
    }

    /** Exact v10.0 rule: GLOBAL_ACTION_BACK; if still on Shorts/Reels after 400ms -> GLOBAL_ACTION_HOME + Blocked Overlay. */
    private fun performBackThenHomeIfStillShorts(
        pkg: String,
        label: String,
        reason: String,
        state: FocusConfigState
    ) {
        performGlobalAction(GLOBAL_ACTION_BACK)
        mainHandler.postDelayed({
            val activePkg = rootInActiveWindow?.packageName?.toString().orEmpty()
            if (activePkg == pkg) {
                val liveSignals = mutableListOf<String>()
                collectVisibleText(rootInActiveWindow, liveSignals, 0)
                val stillShort = FocusBlockEngine.detectShortFormFeed(activePkg, liveSignals, state).verdict != FocusVerdict.ALLOW ||
                    (activePkg == "com.google.android.youtube" && FocusBlockEngine.detectYouTubeStudyViolation(liveSignals, state).verdict != FocusVerdict.ALLOW)
                if (stillShort) {
                    performGlobalAction(GLOBAL_ACTION_HOME)
                    launchBlockedOverlayThrottled(label, reason)
                }
            }
        }, 400L)
        launchBlockedOverlayThrottled(label, reason)
    }

    /** Reads non-password visible text ONLY when user taps "Explain from screen" or "Quiz from screen" in Study tab. */
    fun captureSafeSnapshot(): SafeScreenSnapshot {
        val root = rootInActiveWindow ?: return SafeScreenSnapshot("", "No active window", emptyList())
        val pkg = root.packageName?.toString().orEmpty()
        if (isDeviceLocked()) return SafeScreenSnapshot(pkg, "Device is locked", emptyList())
        if (isSensitiveFinancePackage(pkg)) return SafeScreenSnapshot(pkg, "Protected banking/payment app", emptyList())
        val nodes = mutableListOf<SafeNodeInfo>()
        fun walk(node: AccessibilityNodeInfo?, depth: Int) {
            if (node == null || depth > 12 || nodes.size >= 80) return
            if (!node.isPassword) {
                val t = node.text?.toString().orEmpty().trim()
                val d = node.contentDescription?.toString().orEmpty().trim()
                if (t.isNotBlank() || d.isNotBlank()) {
                    nodes.add(SafeNodeInfo(t.take(160), d.take(160)))
                }
            }
            for (i in 0 until node.childCount) {
                walk(runCatching { node.getChild(i) }.getOrNull(), depth + 1)
            }
        }
        walk(root, 0)
        return SafeScreenSnapshot(pkg, null, nodes)
    }

    private fun collectVisibleText(node: AccessibilityNodeInfo?, out: MutableList<String>, depth: Int) {
        if (node == null || depth > 6 || out.size >= 30) return
        if (!node.isPassword) {
            node.viewIdResourceName?.let { out.add(it) }
            node.text?.toString()?.takeIf { it.isNotBlank() }?.let { out.add(it.take(80)) }
            node.contentDescription?.toString()?.takeIf { it.isNotBlank() }?.let { out.add(it.take(80)) }
        }
        for (i in 0 until node.childCount) {
            collectVisibleText(runCatching { node.getChild(i) }.getOrNull(), out, depth + 1)
        }
    }

    private fun isSensitiveFinancePackage(pkg: String): Boolean {
        val p = pkg.lowercase()
        return listOf("upi", "paytm", "phonepe", "gpay", "paisa", "bhim", "bank", "hdfc", "icici", "sbi", "axis", "kotak", "authenticator", "bitwarden", "1password").any { p.contains(it) }
    }

    private fun getCachedUsageMinutes(pkg: String): Int {
        val now = System.currentTimeMillis()
        if (now - lastUsageRefreshMs > 20_000L) {
            lastUsageRefreshMs = now
            cachedUsageMap = runCatching { FocusScreenTimeHelper.queryTodayAppMinutes(this) }.getOrDefault(emptyMap())
        }
        return cachedUsageMap[pkg.lowercase()] ?: 0
    }

    private fun logUsageEvent(type: String, pkg: String, label: String) {
        scope.launch {
            val app = application as? BhavyamApp ?: return@launch
            runCatching {
                app.database.dao().insertUsageEvent(
                    FocusUsageEventEntity(
                        dateIso = LocalDate.now().toString(),
                        eventType = type,
                        packageName = pkg,
                        label = label.take(100)
                    )
                )
            }
        }
    }

    private fun recordBlockIfDue(store: FocusPreferencesStore, state: FocusConfigState) {
        val now = System.currentTimeMillis()
        if (now - lastOverlayLaunchMs < 1200L) return
        store.save(FocusBlockEngine.recordBlockedAttempt(state))
    }

    private fun tickBudgetIfDue(
        store: FocusPreferencesStore,
        state: FocusConfigState,
        targetId: String,
        todayIso: String
    ): Pair<FocusConfigState, Boolean> {
        val now = System.currentTimeMillis()
        if (lastBudgetTickMs == 0L) {
            lastBudgetTickMs = now
            return state to false
        }
        val elapsedSec = ((now - lastBudgetTickMs) / 1000L).toInt()
        if (elapsedSec < 5) return state to false
        lastBudgetTickMs = now
        val (updated, warn) = ShortFormTargets.tickTargetUsage(state, targetId, elapsedSec.coerceAtMost(15), todayIso)
        store.save(updated)
        return updated to warn
    }

    private fun toastThrottled(msg: String) {
        val now = System.currentTimeMillis()
        if (now - lastToastMs < 6_000L) return
        lastToastMs = now
        mainHandler.post { runCatching { Toast.makeText(this, msg, Toast.LENGTH_SHORT).show() } }
    }

    private fun launchBlockedOverlayThrottled(target: String, reason: String) {
        val now = System.currentTimeMillis()
        if (now - lastOverlayLaunchMs < 1200L) return
        lastOverlayLaunchMs = now
        FocusBlockedOverlayActivity.launch(this, target, reason)
    }

    private fun extractBrowserSignals(
        root: AccessibilityNodeInfo?,
        eventSignals: List<String>
    ): Pair<String, List<String>> {
        var foundUrl = eventSignals.firstOrNull { it.contains(".") && !it.contains(" ") }.orEmpty()
        val texts = mutableListOf<String>()
        texts.addAll(eventSignals)
        if (root != null) {
            fun scan(node: AccessibilityNodeInfo?, depth: Int) {
                if (node == null || depth > 8 || texts.size >= 40) return
                val id = node.viewIdResourceName.orEmpty().lowercase()
                val t = node.text?.toString().orEmpty().trim()
                if (t.isNotBlank() && !node.isPassword) {
                    if (foundUrl.isEmpty() && FocusBlockEngine.browserUrlViewIds.any { id.contains(it) }) {
                        foundUrl = t
                    }
                    texts.add(t.take(120))
                }
                for (i in 0 until node.childCount) {
                    scan(runCatching { node.getChild(i) }.getOrNull(), depth + 1)
                }
            }
            scan(root, 0)
        }
        return foundUrl to texts
    }

    fun isDeviceLocked(): Boolean {
        val km = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager ?: return false
        return km.isDeviceLocked
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        if (_instance === this) _instance = null
        _connected.value = false
        mainHandler.removeCallbacksAndMessages(null)
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        @Volatile
        private var _instance: BhavyamAccessibilityService? = null
        val instance: BhavyamAccessibilityService? get() = _instance

        private val _connected = MutableStateFlow(false)
        val connectedFlow: StateFlow<Boolean> = _connected.asStateFlow()

        private val _activePackage = MutableStateFlow("")
        val activePackageFlow: StateFlow<String> = _activePackage.asStateFlow()
    }
}
