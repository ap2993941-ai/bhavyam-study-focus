package com.shortsguard

import android.content.Context
import android.content.Intent
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

// viewId null = the whole app is short videos
data class Target(val name: String, val pkg: String, val viewId: String?) {
    val id get() = "$pkg/$viewId"
    val isVideo get() = viewId == "watch_player"
}

val TARGETS = listOf(
    Target("YouTube Videos", "com.google.android.youtube", "watch_player"),
    Target("YouTube Shorts", "com.google.android.youtube", "reel_recycler"),
    Target("Instagram Reels", "com.instagram.android", "clips_viewer_view_pager"),
    Target("Snapchat Spotlight", "com.snapchat.android", "spotlight_container"),
    Target("Facebook Reels", "com.facebook.katana", "tab:Reels"),
    Target("TikTok", "com.zhiliaoapp.musically", null),
    Target("Moj", "in.mohalla.video", null),
    Target("Josh", "com.eterno.shortvideos", null)
)

class Store(c: Context) {
    private val p = c.getSharedPreferences("guard", Context.MODE_PRIVATE)
    private fun key(k: String, t: Target) = "$k:${t.id}:${LocalDate.now()}"

    fun enabled(t: Target) = p.getBoolean("on:${t.id}", true)
    fun setEnabled(t: Target, v: Boolean) = p.edit().putBoolean("on:${t.id}", v).apply()
    fun limit(t: Target) = p.getInt(key("limit", t), 0)
    fun setLimit(t: Target, minutes: Int) = p.edit().putInt(key("limit", t), minutes * 60).apply()
    fun used(t: Target) = p.getInt(key("used", t), 0)
    fun tick(t: Target) = p.edit().putInt(key("used", t), used(t) + 1).apply()
    fun blocks(t: Target) = p.getInt(key("blocks", t), 0)
    fun addBlock(t: Target) = p.edit().putInt(key("blocks", t), blocks(t) + 1).apply()
}

// Extra settings: limits, lists, focus, schedule, strict mode, backup JSON/CSV
class Rules(private val c: Context) {
    private val p = c.getSharedPreferences("guard", Context.MODE_PRIVATE)

    private fun day(ago: Long) = "study:${LocalDate.now().minusDays(ago)}"
    fun studied(ago: Long) = num(day(ago))
    fun streak(): Int {
        var d = if (studied(0) > 0) 0L else 1L
        var n = 0
        while (studied(d) > 0) { n++; d++ }
        return n
    }

    // Count a session only after it has finished (single AGENTS.md Rewards System!)
    fun credit() {
        val m = num("pending")
        if (m == 0 || focus()) return
        val subject = p.getString("subject", "Other") ?: "Other"
        setNum(day(0), studied(0) + m)
        setNum("sub:$subject", num("sub:$subject") + m)
        setNum("pending", 0)
        setNum("sessions", num("sessions") + 1)
        setNum("report", m)
        var coins = num("coins") + m
        val goal = num("goal").takeIf { it > 0 } ?: 120
        val bonusKey = "goalBonus:${LocalDate.now()}"
        if (studied(0) >= goal && !flag(bonusKey)) {
            coins += 100 + minOf(streak(), 30) * 5
            setFlag(bonusKey, true)
        }
        setNum("coins", coins)
        setNum("total", num("total") + m)
    }

    fun start(subject: String, minutes: Int) {
        p.edit().putString("subject", subject).apply()
        setNum("pending", minutes)
        for (k in listOf("blocked", "switches", "breaks")) setNum("$k:start", num(k))
        setTime("focusUntil", System.currentTimeMillis() + minutes * 60000L)
    }

    private fun blockedByAll(pkg: String): Boolean {
        if (!flag("blockAll") || pkg == c.packageName) return false
        if (listOf("settings", "dialer", "incallui", "telecom", "emergency", "contacts", "launcher", "systemui", "permissioncontroller").any { it in pkg }) return false
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        if (runCatching { c.packageManager.resolveActivity(home, 0)?.activityInfo?.packageName }.getOrNull() == pkg) return false
        return runCatching { c.packageManager.getLaunchIntentForPackage(pkg) }.getOrNull() != null
    }

    fun num(k: String) = p.getInt(k, 0)
    fun setNum(k: String, v: Int) = p.edit().putInt(k, v).apply()
    fun time(k: String) = p.getLong(k, 0L)
    fun setTime(k: String, v: Long) = p.edit().putLong(k, v).apply()
    fun set(k: String): Set<String> = p.getStringSet(k, emptySet()).orEmpty().toSet()
    fun setSet(k: String, v: Set<String>) = p.edit().putStringSet(k, HashSet(v)).apply()
    fun flag(k: String) = p.getBoolean(k, false)
    fun setFlag(k: String, v: Boolean) = p.edit().putBoolean(k, v).apply()

    private fun usedKey(pkg: String) = "app:$pkg:${LocalDate.now()}"
    fun used(pkg: String) = num(usedKey(pkg))
    fun tick(pkg: String) = setNum(usedKey(pkg), used(pkg) + 1)

    fun strict() = System.currentTimeMillis() < time("strictUntil")
    fun focus() = System.currentTimeMillis() < time("focusUntil")
    fun scheduled(): Boolean {
        val s = num("from"); val e = num("to"); val h = java.time.LocalTime.now().hour
        return if (s < e) h in s until e else s > e && (h >= s || h < e)
    }

    // Why this app is blocked right now, or null (Calls, Emergency, Settings ALWAYS allowed!)
    fun reason(pkg: String): String? {
        if (listOf("dialer", "incallui", "telecom", "emergency", "com.android.settings", "permissioncontroller").any { it in pkg }) return null
        val limit = num("limit:$pkg")
        return when {
            limit > 0 && maxOf(used(pkg), Ai.systemUsed(c, pkg)) >= limit * 60 -> "Daily limit over"
            focus() && (pkg in set("blocklist") || (blockedByAll(pkg) && pkg !in set("studyApps"))) -> "Focus session on"
            pkg in set("blocklist") && scheduled() -> "Scheduled block"
            else -> null
        }
    }

    fun exportJson(): String {
        val root = JSONObject()
        p.all.forEach { (k, v) ->
            when (v) {
                is Int, is Long, is Boolean, is String -> root.put(k, v)
                is Set<*> -> root.put(k, JSONArray(v.toList()))
            }
        }
        return root.toString()
    }

    fun importJson(raw: String): String = runCatching {
        val root = JSONObject(raw.trim())
        val ed = p.edit()
        val keys = root.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            if ((focus() || strict()) && k in setOf("focusUntil", "strictUntil")) continue
            when (val v = root.get(k)) {
                is Boolean -> ed.putBoolean(k, v)
                is Int -> ed.putInt(k, v)
                is Long -> ed.putLong(k, v)
                is String -> ed.putString(k, v)
                is JSONArray -> ed.putStringSet(k, (0 until v.length()).map { v.optString(it) }.toSet())
            }
        }
        ed.apply()
        "Backup restored!"
    }.getOrElse { "Invalid JSON backup" }

    fun exportCsv30Days(): String = buildString {
        appendLine("Date,Minutes,Blocked")
        for (d in 29L downTo 0L) {
            val dayStr = LocalDate.now().minusDays(d).toString()
            appendLine("$dayStr,${studied(d)},${num("blk:$dayStr")}")
        }
    }
}
