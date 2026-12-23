package com.shortsguard

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.view.accessibility.AccessibilityNodeInfo
import java.time.LocalDate
import java.time.ZoneId

// On-device smart rules: no server, no data leaves the phone (exact Bhavyam-v15 Ai.kt + crash guards)
object Ai {
    private const val YT = "com.google.android.youtube"
    private const val INSTA = "com.instagram.android"
    private val social = setOf(
        INSTA, "com.facebook.katana", "com.snapchat.android",
        "com.zhiliaoapp.musically", "in.mohalla.video", "com.eterno.shortvideos"
    )

    private fun midnight() = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

    // Once a day: limit = 70% of the 7 day average, between 15 and 60 minutes
    fun apply(c: Context, store: Store, rules: Rules) {
        val done = "ai:${LocalDate.now()}"
        if (rules.flag(done)) return
        val stats = runCatching {
            c.getSystemService(UsageStatsManager::class.java)
                ?.queryAndAggregateUsageStats(midnight() - 7 * 86400000L, midnight())
        }.getOrNull().orEmpty()
        fun minutes(pkg: String) = ((stats[pkg]?.totalTimeInForeground ?: 0L) / 60000 / 7).toInt()
        fun suggest(pkg: String) = if (minutes(pkg) == 0) 45 else (minutes(pkg) * 7 / 10 / 5 * 5).coerceIn(15, 60)

        val apps = social + stats.keys.filter {
            val cat = runCatching { c.packageManager.getApplicationInfo(it, 0).category }.getOrDefault(-1)
            (cat == ApplicationInfo.CATEGORY_SOCIAL || cat == ApplicationInfo.CATEGORY_GAME) &&
                minutes(it) >= 15 && "whatsapp" !in it
        }
        val report = StringBuilder()
        for (pkg in apps) {
            if (runCatching { c.packageManager.getLaunchIntentForPackage(pkg) }.getOrNull() == null) continue
            val now = rules.num("limit:$pkg")
            if (now != 0 && now != rules.num("aiVal:$pkg")) continue
            val m = suggest(pkg)
            rules.setNum("limit:$pkg", m); rules.setNum("aiVal:$pkg", m)
            report.append("${pkg.substringAfterLast('.')}: $m min, ")
        }
        for (t in TARGETS.filter { it.pkg == YT || it.pkg == INSTA }) {
            if (store.limit(t) != 0) continue
            val m = if (t.pkg == INSTA) rules.num("limit:$INSTA").takeIf { it > 0 } ?: suggest(INSTA)
            else if (t.isVideo) suggest(YT) else minOf(suggest(YT), 30)
            store.setLimit(t, m)
            report.append("${t.name}: $m min, ")
        }
        if (stats.isEmpty()) return
        rules.setFlag(done, true)
        runCatching {
            val nm = c.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(NotificationChannel("ai", "Smart limits", NotificationManager.IMPORTANCE_DEFAULT))
            nm.notify(
                3,
                Notification.Builder(c, "ai")
                    .setSmallIcon(android.R.drawable.ic_dialog_info)
                    .setContentTitle("Aaj ki smart limits set ho gayi")
                    .setStyle(Notification.BigTextStyle().bigText(report.toString().trimEnd(',', ' ')))
                    .build()
            )
        }
    }

    private var cache = mapOf<String, Int>()
    private var cachedAt = 0L

    // Seconds used today as recorded by Android itself, so it survives reinstalling either app
    fun systemUsed(c: Context, pkg: String): Int {
        val now = System.currentTimeMillis()
        if (now - cachedAt > 30000 || cachedAt < midnight()) {
            val total = HashMap<String, Long>()
            runCatching {
                val events = c.getSystemService(UsageStatsManager::class.java)?.queryEvents(midnight(), now)
                if (events != null) {
                    val open = HashMap<String, Long>()
                    val e = UsageEvents.Event()
                    while (events.getNextEvent(e)) {
                        val key = "${e.packageName}/${e.className}"
                        if (e.eventType == UsageEvents.Event.ACTIVITY_RESUMED) open[key] = e.timeStamp
                        else if (e.eventType == UsageEvents.Event.ACTIVITY_PAUSED) open.remove(key)?.let {
                            total.merge(e.packageName, e.timeStamp - it, Long::plus)
                        }
                    }
                    open.forEach { (k, v) -> total.merge(k.substringBefore('/'), now - v, Long::plus) }
                }
            }
            cache = total.mapValues { (it.value / 1000).toInt() }
            cachedAt = now
        }
        return cache[pkg] ?: 0
    }

    private val adult = Regex("porn|xvideos|xnxx|xhamster|redtube|youporn|brazzers|onlyfans|hentai|\\bxxx\\b|\\bnsfw\\b|\\bnudes?\\b|sex ?videos?|blue ?film|chudai")
    fun isAdult(text: String) = adult.containsMatchIn(text.lowercase())

    private val study = Regex("\\b(class|lecture|chapter|ncert|cbse|jee|neet|upsc|ssc|exam|maths?|physics|chemistry|biology|history|geography|economics|english grammar|science|tutorial|course|revision|syllabus|coding|python|java|study)\\b|पढ़ाई|अध्याय|कक्षा|गणित|विज्ञान|इतिहास")
    fun isStudyTitle(text: String) = study.containsMatchIn(text.lowercase())

    // true = study video, false = not study, null = title not visible (loading or full screen)
    fun studyVideo(root: AccessibilityNodeInfo, height: Int): Boolean? {
        val text = StringBuilder()
        val r = android.graphics.Rect()
        var seen = 0
        fun walk(n: AccessibilityNodeInfo) {
            if (seen++ > 400) return
            n.getBoundsInScreen(r)
            if (n.isVisibleToUser && r.top > height * 0.27 && r.top < height * 0.45)
                text.append(n.text ?: n.contentDescription ?: "").append(' ')
            for (i in 0 until n.childCount) n.getChild(i)?.let { walk(it) }
        }
        walk(root)
        return if (text.isBlank()) null else isStudyTitle(text.toString())
    }
}
