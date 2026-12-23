package com.shortsguard

import android.content.Context
import android.os.Handler
import android.os.Looper
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.LocalDate
import java.util.Locale
import kotlin.concurrent.thread

/** Hardened zero-SDK Firebase REST client with Android Keystore AES-256-GCM runtime config. */
class Cloud(private val c: Context) {
    private val p = c.getSharedPreferences("cloud", Context.MODE_PRIVATE)
    private val rules = Rules(c)

    var name: String
        get() = p.getString("name", "").orEmpty()
        set(v) = p.edit().putString("name", v.trim().take(20)).apply()
    var code: String
        get() = p.getString("code", "").orEmpty()
        set(v) = p.edit().putString("code", v.trim().uppercase(Locale.ROOT)).apply()

    var apiKey: String
        get() = SecureStore.get(c, "apiKey").ifBlank { Config.API_KEY }
        set(v) = SecureStore.put(c, "apiKey", v.trim())

    var dbUrl: String
        get() = SecureStore.get(c, "dbUrl").ifBlank { Config.DB_URL }
        set(v) = SecureStore.put(c, "dbUrl", normalizeDbUrl(v).orEmpty())

    val ready get() = apiKey.isNotEmpty() && normalizeDbUrl(dbUrl) != null

    fun disconnect() {
        SecureStore.clear(c)
        code = ""
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    private fun call(url: String, method: String, body: String? = null, type: String = "application/json"): Pair<Int, String> {
        val con = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 10000
            readTimeout = 10000
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", type)
                outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            }
        }
        val status = con.responseCode
        val stream = if (status in 200..299) con.inputStream else con.errorStream
        val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
        con.disconnect()
        return status to text
    }

    private fun login(): Pair<String, String> {
        val key = apiKey
        val saved = SecureStore.get(c, "refresh").ifBlank { p.getString("refresh", "").orEmpty() }
        if (saved.isNotEmpty()) {
            val (st, txt) = call(
                "https://securetoken.googleapis.com/v1/token?key=${enc(key)}", "POST",
                "grant_type=refresh_token&refresh_token=${enc(saved)}", "application/x-www-form-urlencoded"
            )
            if (st in 200..299) {
                val r = JSONObject(txt)
                r.optString("refresh_token").takeIf { it.isNotEmpty() }?.let { SecureStore.put(c, "refresh", it) }
                return r.getString("user_id") to r.getString("id_token")
            }
        }
        val (st, txt) = call(
            "https://identitytoolkit.googleapis.com/v1/accounts:signUp?key=${enc(key)}",
            "POST", """{"returnSecureToken":true}"""
        )
        check(st in 200..299) { "Auth HTTP $st" }
        val r = JSONObject(txt)
        SecureStore.put(c, "refresh", r.getString("refreshToken"))
        p.edit().remove("refresh").apply() // migrate away from legacy plaintext
        return r.getString("localId") to r.getString("idToken")
    }

    fun testConnection(done: (String) -> Unit) {
        if (!ready) { done("Enter Web API Key & HTTPS Firebase DB URL first."); return }
        thread {
            val msg = runCatching {
                val (uid, token) = login()
                val base = normalizeDbUrl(dbUrl)!!
                val (st, _) = call("$base/.json?auth=${enc(token)}&shallow=true", "GET")
                if (st in 200..299 || st == 401 || st == 403) "Connected! UID ${uid.take(6)}… (HTTP $st)"
                else "DB returned HTTP $st"
            }.getOrElse { "Failed: ${it.message?.take(80)}" }
            Handler(Looper.getMainLooper()).post { done(msg) }
        }
    }

    fun sync(done: (String) -> Unit) {
        if (!ready || !isValidGroupCode(code) || name.isEmpty()) return
        if (System.currentTimeMillis() - lastSyncAt < 3500L) return
        lastSyncAt = System.currentTimeMillis()
        thread {
            val result = runCatching {
                val (uid, token) = login()
                val today = LocalDate.now().toString()
                val total = rules.num("total")
                val me = JSONObject()
                    .put("name", name.take(20))
                    .put("minutes", rules.studied(0).coerceIn(0, 1440))
                    .put("date", today)
                    .put("until", rules.time("focusUntil"))
                    .put("streak", rules.streak().coerceIn(0, 3650))
                    .put("level", (total / 300 + 1).coerceIn(1, 1000))
                val base = "${normalizeDbUrl(dbUrl)!!}/groups/$code"
                val (pst, _) = call("$base/$uid.json?auth=${enc(token)}", "PUT", me.toString())
                check(pst in 200..299) { "Sync HTTP $pst" }
                val (gst, gtxt) = call("$base.json?auth=${enc(token)}", "GET")
                check(gst in 200..299) { "Read HTTP $gst" }
                val all = if (gtxt == "null" || gtxt.isBlank()) JSONObject() else JSONObject(gtxt)
                val rows = all.keys().asSequence().mapNotNull { all.optJSONObject(it) }
                    .sortedByDescending { if (it.optString("date") == today) it.optInt("minutes") else 0 }
                    .toList()
                "Group $code\n\n" + rows.mapIndexed { i, m ->
                    val mins = if (m.optString("date") == today) m.optInt("minutes") else 0
                    val lv = m.optInt("level", 1)
                    val st = m.optInt("streak", 0)
                    val live = if (m.optLong("until") > System.currentTimeMillis()) " 🟢 studying" else ""
                    "${i + 1}. ${m.optString("name")} (Lv$lv · ${st}d)  $mins min$live"
                }.joinToString("\n")
            }.getOrElse { "Sync failed: ${it.message?.take(80) ?: "check internet & Firebase rules"}" }
            Handler(Looper.getMainLooper()).post { done(result) }
        }
    }

    companion object {
        @Volatile private var lastSyncAt = 0L
        private val codeRegex = Regex("^[A-Z0-9]{8}$")

        fun isValidGroupCode(c: String) = codeRegex.matches(c.trim().uppercase(Locale.ROOT))

        fun normalizeDbUrl(raw: String): String? {
            val t = raw.trim().trimEnd('/')
            if (!t.startsWith("https://")) return null
            val host = t.removePrefix("https://").substringBefore('/').lowercase(Locale.ROOT)
            return if (host.endsWith(".firebaseio.com") || host.endsWith(".firebasedatabase.app")) "https://$host" else null
        }

        fun badgeLabel(badge: String): String = badge.substringAfter(' ').ifBlank { badge }
    }
}
