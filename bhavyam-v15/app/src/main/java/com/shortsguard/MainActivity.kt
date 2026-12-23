package com.shortsguard

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.*
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDate
import java.util.Locale

class MainActivity : Activity() {
    private lateinit var store: Store
    private lateinit var rules: Rules
    private lateinit var page: LinearLayout
    private var tab = "Home"
    private var chosen = 25
    private var board = ""
    private var query = ""
    private var tts: TextToSpeech? = null
    private val dark get() = rules.num("theme") == 1
    private fun c(night: String, day: String) = Color.parseColor(if (dark) night else day)
    private val bg get() = c("#121212", "#EEF9F8")
    private val cardColor get() = c("#1E1E1E", "#FFFFFF")
    private val fg get() = c("#FFFFFF", "#16324F")
    private val muted get() = c("#B0B0B0", "#757575")
    private val primary get() = c("#3CC8C8", "#1593A0")
    private val subjects get() = listOf("Physics", "Chemistry", "Maths", "Biology", "Other") + rules.set("subjects").sorted()
    private fun round(color: Int) = android.graphics.drawable.GradientDrawable().apply { setColor(color); cornerRadius = 48f }
    private fun gap() = LinearLayout.LayoutParams(-1, -2).apply { topMargin = 24 }
    private val locked get() = rules.strict() || rules.focus()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = runCatching { TextToSpeech(this) { s -> if (s == TextToSpeech.SUCCESS) runCatching { tts?.language = Locale("en", "IN") } } }.getOrNull()
    }

    override fun onDestroy() {
        runCatching { tts?.shutdown() }
        AmbientSound.stop(this)
        super.onDestroy()
    }

    override fun onResume() {
        super.onResume()
        store = Store(this); rules = Rules(this)
        rules.credit()
        draw()
        report()
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 404 && resultCode == RESULT_OK) {
            val heard = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull().orEmpty()
            handleVoiceCommand(heard)
        }
    }

    private fun handleVoiceCommand(raw: String) {
        val text = raw.lowercase(Locale.ROOT)
        val reply = when {
            text.contains("stop focus") && !rules.focus() -> "Focus timer is already stopped."
            text.contains("stop focus") -> "Strict focus cannot be stopped until timer ends."
            text.contains("start focus") || text.contains("study") -> {
                val m = Regex("(\\d{1,3})").find(text)?.groupValues?.get(1)?.toIntOrNull()?.coerceIn(1, 240) ?: 25
                rules.start("Other", m); Cloud(this).sync {}; tab = "Focus"; draw()
                "Started strict focus for $m minutes."
            }
            text.contains("block shorts") || text.contains("shorts") -> {
                TARGETS.filter { it.pkg == "com.google.android.youtube" || it.pkg == "com.instagram.android" }.forEach { store.setEnabled(it, true) }
                "Shorts and Reels blocker enabled."
            }
            text.contains("status") -> "Today ${rules.studied(0)} minutes studied, ${rules.streak()} day streak, ${rules.num("coins")} coins."
            else -> "Try: Start focus 25 min, Block shorts, Status."
        }
        toast(reply)
        runCatching { tts?.speak(reply, TextToSpeech.QUEUE_FLUSH, null, "study_v15") }
    }

    private fun draw() {
        @Suppress("DEPRECATION")
        window.statusBarColor = bg
        @Suppress("DEPRECATION")
        window.navigationBarColor = bg
        if (Build.VERSION.SDK_INT >= 30) {
            window.insetsController?.setSystemBarsAppearance(
                if (dark) 0 else android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS,
                android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
            )
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = if (dark) 0 else 0x2010
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = Ui.back(dark)
            setPadding(40, 88, 40, 28)
            setOnApplyWindowInsetsListener { v, insets ->
                if (Build.VERSION.SDK_INT >= 30) {
                    val bars = insets.getInsets(android.view.WindowInsets.Type.systemBars())
                    v.setPadding(40 + bars.left, maxOf(bars.top + 16, 48), 40 + bars.right, maxOf(bars.bottom + 16, 24))
                }
                insets
            }
        }
        page = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(ScrollView(this).apply { addView(page) }, LinearLayout.LayoutParams(-1, 0, 1f))
        val nav = LinearLayout(this).apply { background = round(cardColor) }
        for ((name, icon) in listOf("Home" to "⌂", "Block" to "▦", "Stats" to "▥")) {
            nav.addView(TextView(this).apply {
                text = "$icon\n${if (name == "Block") "Apps" else name}"
                gravity = Gravity.CENTER; textSize = 12f
                setTextColor(if (name == tab) primary else muted); setPadding(0, 20, 0, 20)
                setOnClickListener { tab = name; draw() }
            }, LinearLayout.LayoutParams(0, -2, 1f))
        }
        root.addView(nav)
        setContentView(root)
        if (Cloud(this).name.isEmpty()) return welcome()
        if (!rules.flag("wizardShown")) {
            rules.setFlag("wizardShown", true)
            startActivity(Intent(this, PermissionWizardActivity::class.java))
        }
        when (tab) {
            "Home" -> home()
            "Focus" -> focus()
            "Block" -> blocks()
            "Stats" -> stats()
            "Group" -> group()
            "Schedule" -> schedule()
            "Strict" -> strict()
            else -> more()
        }
    }

    private fun input(hintText: String) = EditText(this).apply {
        hint = hintText; setTextColor(fg); setHintTextColor(muted)
        page.addView(this)
    }

    private fun card(title: String, value: String) = page.addView(TextView(this).apply {
        text = "$title\n$value"; textSize = 18f; setTextColor(fg)
        background = round(cardColor); setPadding(48, 36, 48, 36)
    }, gap())

    private fun welcome() {
        label("🛡\nBhavyam", 34f)
        label("Focus Without Distractions\n✓ 100% free, no ads, no login\n✓ Strict rules till the timer ends\n✓ Calls always work")
        val name = input("Your name")
        label("Choose your daily target")
        for (h in listOf(1, 2, 4, 6, 8)) button("$h hours a day") {
            val n = name.text.toString().trim().take(20)
            if (n.isEmpty()) toast("Enter your name")
            else { Cloud(this).name = n; rules.setNum("goal", h * 60); draw() }
        }
    }

    private fun home() {
        label("Focus Home Screen", 22f)
        label("Hello, ${Cloud(this).name} 👋", 14f)
        val clock = {
            val t = if (rules.focus()) maxOf(rules.time("focusUntil") - System.currentTimeMillis(), 0L) / 1000 else chosen * 60L
            "%02d:%02d:%02d".format(t / 3600, t / 60 % 60, t % 60)
        }
        val target = rules.num("goal").takeIf { it > 0 } ?: 120
        page.addView(
            Ring(
                this, rules.studied(0).toFloat() / target, clock,
                if (rules.focus()) "Focus chal raha hai" else "Study time", fg
            ), LinearLayout.LayoutParams(-1, 640)
        )
        if (!rules.focus()) {
            val chips = LinearLayout(this)
            for (m in listOf(15, 25, 45, 60)) chips.addView(TextView(this).apply {
                text = "${m}m"; gravity = Gravity.CENTER; setPadding(0, 24, 0, 24)
                setTextColor(if (m == chosen) Color.WHITE else fg)
                background = if (m == chosen) Ui.gradient() else round(cardColor)
                setOnClickListener { chosen = m; draw() }
            }, LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(8, 0, 8, 0) })
            page.addView(chips)
            button("START FOCUS") { begin(chosen) }
        }
        button("⚙  Custom time, presets, break") { tab = "Focus"; draw() }
        button("☰  Settings aur tools") { tab = "More"; draw() }
        val goal = rules.num("goal").takeIf { it > 0 } ?: 120
        val done = rules.studied(0)
        card("Today's progress", "$done / $goal min")
        page.addView(ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = goal; progress = done
            progressTintList = android.content.res.ColorStateList.valueOf(primary)
        }, gap())
        if (rules.streak() > rules.num("best")) rules.setNum("best", rules.streak())
        card("🔥 Streak", "${rules.streak()} days · best ${rules.num("best")}")
        card("🪙 Coins", "${rules.num("coins")}")
        val quotes = listOf("Small steps every day.", "Start before you feel ready.", "Focus beats talent.", "One chapter at a time.")
        card("Today's thought", quotes[(LocalDate.now().toEpochDay() % quotes.size).toInt()])

        label("Exam countdown", 20f)
        val days = rules.num("examDay") - LocalDate.now().toEpochDay()
        if (rules.num("examDay") > 0 && days >= 0) card("Next exam", "$days days left")
        button("Set exam date") {
            val now = LocalDate.now()
            android.app.DatePickerDialog(this, { _, y, m, d ->
                rules.setNum("examDay", LocalDate.of(y, m + 1, d).toEpochDay().toInt()); draw()
            }, now.year, now.monthValue - 1, now.dayOfMonth).show()
        }

        label("Tasks (tap when done)", 20f)
        for (t in rules.set("tasks").sorted()) button("☐  $t") { rules.setSet("tasks", rules.set("tasks") - t); draw() }
        val task = input("New task")
        button("Add task") {
            val t = task.text.toString().trim()
            if (t.isNotEmpty()) { rules.setSet("tasks", rules.set("tasks") + t); draw() }
        }
    }

    private fun row(name: String, pkg: String, info: String, action: () -> Unit) = page.addView(TextView(this).apply {
        text = name + info; textSize = 15f; setTextColor(fg)
        background = round(cardColor); setPadding(36, 28, 36, 28)
        gravity = Gravity.CENTER_VERTICAL
        val icon = runCatching { packageManager.getApplicationIcon(pkg) }.getOrNull()
        icon?.setBounds(0, 0, 90, 90)
        setCompoundDrawables(icon, null, null, null); compoundDrawablePadding = 32
        setOnClickListener { action() }
    }, gap())

    private fun tiles(vararg items: Pair<String, String>) {
        val line = LinearLayout(this)
        for ((title, value) in items) line.addView(TextView(this).apply {
            text = "$title\n$value"; textSize = 16f; setTextColor(fg); gravity = Gravity.CENTER
            background = round(cardColor); setPadding(12, 32, 12, 32)
        }, LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(8, 0, 8, 0) })
        page.addView(line, gap())
    }

    private fun more() {
        label("More", 26f)
        for ((name, title) in listOf("Schedule" to "🗓  Schedule", "Strict" to "🔒  Strict mode", "Group" to "👥  Study groups"))
            button(title) { tab = name; draw() }
        button("✅  Permissions") { startActivity(Intent(this, PermissionWizardActivity::class.java)) }
        button("📚  Study apps chuno") {
            val all = apps()
            val mine = rules.set("studyApps")
            pick("Tap to add/remove", all.map { (if (it.second in mine) "✓ " else "") + it.first }) {
                val p = all[it].second
                rules.setSet("studyApps", if (p in mine) mine - p else mine + p)
            }
        }
        button("🎧  Focus Sound: ${AmbientSound.active().label}") {
            val list = AmbientSound.Preset.entries
            pick("Ambient Sound (calls auto-pause)", list.map { it.label }) { i ->
                AmbientSound.start(this, list[i])
            }
        }
        page.addView(SeekBar(this).apply {
            max = 90; progress = 35
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, f: Boolean) { AmbientSound.setVolume((p + 5) / 100f) }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        }, gap())
        button("🔔  Test Sound Chime (528Hz)") { AmbientSound.playTestChime(); toast("Playing chime!") }
        button("🎤  Study Voice Command (offline)") {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN")
            runCatching {
                @Suppress("DEPRECATION")
                startActivityForResult(intent, 404)
            }.onFailure { toast("Speech recognizer unavailable") }
        }
        toggle("👁  20-20-20 Eye Care reminder", rules.flag("eyeCare"), true) { rules.setFlag("eyeCare", it) }
        button("🎨  Theme (${if (dark) "Dark" else "Light"})") {
            pick("Theme", listOf("Light (Mint)", "Dark (#121212)")) { rules.setNum("theme", it) }
        }
        button("💾  Backup JSON export") { copyShare("Bhavyam Backup JSON", rules.exportJson()) }
        button("📥  Restore Backup JSON") {
            val box = EditText(this).apply { hint = "Paste backup JSON" }
            AlertDialog.Builder(this).setTitle("Restore backup").setView(box)
                .setPositiveButton("Restore") { _, _ -> toast(rules.importJson(box.text.toString())); draw() }
                .setNegativeButton("Cancel", null).show()
        }
        button("📊  30-Day CSV export") { copyShare("Bhavyam 30-Day CSV", rules.exportCsv30Days()) }
        button("📄  PDF Study Report save karo") { exportPdf() }
        button("🛡  Privacy Policy") {
            AlertDialog.Builder(this).setTitle("Privacy Policy")
                .setMessage("• 100% local, zero ads, zero VPN, zero PRO locks.\n• AccessibilityService reads app names/Shorts/URLs strictly on-device.\n• Calls, emergency dialers & Android Settings always stay open.\n• Firebase Study Groups stay OFF until you add your own API key & HTTPS DB URL (AES-256-GCM encrypted).")
                .setPositiveButton("OK", null).show()
        }

        label("Study journal", 20f)
        val note = input("Aaj kya padha?")
        button("Save entry") {
            val text = note.text.toString().trim()
            if (text.isNotEmpty()) { rules.setSet("journal", rules.set("journal") + "${LocalDate.now()}  $text"); draw() }
        }
        for (entry in rules.set("journal").sortedDescending().take(10)) label(entry, 14f)
        button("➕  Add subject") {
            val box = EditText(this)
            AlertDialog.Builder(this).setTitle("Subject name").setView(box)
                .setPositiveButton("Add") { _, _ ->
                    val n = box.text.toString().trim()
                    if (n.isNotEmpty() && n !in subjects) rules.setSet("subjects", rules.set("subjects") + n)
                }.show()
        }
    }

    private fun copyShare(title: String, text: String) {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(title, text))
        runCatching { startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), title)) }
        toast("Copied & ready to share!")
    }

    private fun exportPdf() = runCatching {
        val doc = PdfDocument()
        val p = doc.startPage(PdfDocument.PageInfo.Builder(595, 842, 1).create())
        val cv = p.canvas
        val tp = Paint().apply { textSize = 20f; isFakeBoldText = true; color = Color.BLACK }
        val bp = Paint().apply { textSize = 13f; color = Color.DKGRAY }
        cv.drawText("Bhavyam Study Report (${LocalDate.now()})", 40f, 60f, tp)
        cv.drawText("Today: ${rules.studied(0)} min | Streak: ${rules.streak()}d (best ${rules.num("best")}d)", 40f, 95f, bp)
        cv.drawText("Total: ${rules.num("total")} min | Coins: ${rules.num("coins")} | Blocked: ${rules.num("blocked")}", 40f, 120f, bp)
        var y = 160f
        for (n in subjects) { cv.drawText("• $n: ${rules.num("sub:$n")} min", 40f, y, bp); y += 22f }
        doc.finishPage(p)
        val dir = getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS) ?: filesDir
        dir.mkdirs()
        val out = File(dir, "Bhavyam_Report_${LocalDate.now()}.pdf")
        FileOutputStream(out).use { doc.writeTo(it) }
        doc.close()
        toast("Saved: ${out.name}")
    }.onFailure { toast("PDF export failed") }

    private fun label(s: String, size: Float = 16f) = page.addView(TextView(this).apply {
        text = s; textSize = size; setTextColor(fg); setPadding(0, 32, 0, 8)
    })

    private fun button(s: String, action: () -> Unit) = page.addView(Button(this).apply {
        text = s; isAllCaps = false; textSize = 15f
        setTextColor(Color.WHITE); background = Ui.gradient(); stateListAnimator = null
        setOnClickListener { action() }
    }, gap())

    private fun toggle(s: String, on: Boolean, enabled: Boolean, change: (Boolean) -> Unit) =
        page.addView(Switch(this).apply {
            text = s; textSize = 16f; setTextColor(fg); setPadding(0, 32, 0, 0)
            isChecked = on; isEnabled = enabled
            setOnCheckedChangeListener { _, v -> change(v) }
        })

    private fun pick(title: String, items: List<String>, chosen: (Int) -> Unit) {
        AlertDialog.Builder(this).setTitle(title)
            .setItems(items.toTypedArray()) { _, i -> chosen(i); draw() }.show()
    }

    private fun apps(): List<Pair<String, String>> {
        val main = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return runCatching { packageManager.queryIntentActivities(main, 0) }.getOrDefault(emptyList())
            .map { it.loadLabel(packageManager).toString() to it.activityInfo.packageName }
            .filter { (_, p) -> p != packageName && listOf("settings", "dialer", "contacts", "emergency").none { it in p } }
            .distinctBy { it.second }.sortedBy { it.first.lowercase() }
    }

    private fun blocks() {
        label("Apps to Block", 24f)
        button("Turn on blocker (Accessibility)") { consent() }

        val gate = rules.flag("gate")
        toggle("YouTube kholte hi time poochho", gate, !(gate && locked)) { rules.setFlag("gate", it) }

        label("Shorts and Reels", 20f)
        for (t in TARGETS) {
            val over = store.limit(t) > 0 && store.used(t) >= store.limit(t)
            toggle(t.name, store.enabled(t), !(over || locked) || !store.enabled(t)) { store.setEnabled(t, it) }
            label("${store.used(t) / 60} min used today · ${store.blocks(t)} blocks", 13f)
        }

        label("App limits and block list", 20f)
        val list = rules.set("blocklist")
        val search = input("Search apps")
        search.setText(query)
        button("🔍 Search") { query = search.text.toString().trim(); draw() }
        for ((name, pkg) in apps().filter { it.first.contains(query, true) }) {
            val limit = rules.num("limit:$pkg")
            val info = (if (limit > 0) " · ${rules.used(pkg) / 60}/$limit min" else "") +
                (if (pkg in list) " · blocklist" else "")
            row(name, pkg, info) {
                val mins = listOf(15, 30, 60, 100, 140)
                val options = mins.map { "Daily limit $it min" } +
                    listOf("Add to blocklist", "Remove all blocks")
                pick(name, options) { i ->
                    val loosens = i == options.lastIndex || (i < mins.size && limit > 0 && mins[i] > limit)
                    if (locked && loosens) toast("Locked right now")
                    else if (i < mins.size) rules.setNum("limit:$pkg", mins[i])
                    else if (i == mins.size) rules.setSet("blocklist", list + pkg)
                    else { rules.setNum("limit:$pkg", 0); rules.setSet("blocklist", list - pkg) }
                }
            }
        }

        label("Blocked websites", 20f)
        val siteBox = EditText(this).apply { hint = "example.com"; setTextColor(fg); setHintTextColor(muted) }
        page.addView(siteBox)
        button("Add website") {
            val host = siteBox.text.toString().trim().lowercase()
                .substringAfter("://").substringBefore("/").removePrefix("www.")
            if ("." in host) { rules.setSet("sites", rules.set("sites") + host); draw() }
        }
        for (site in rules.set("sites")) button("$site  ✕") {
            if (locked) toast("Locked right now")
            else { rules.setSet("sites", rules.set("sites") - site); draw() }
        }
    }

    private fun focus() {
        label("Study timer", 24f)
        val rest = rules.time("breakUntil") - System.currentTimeMillis()
        if (rest > 0) page.addView(Chronometer(this).apply {
            base = android.os.SystemClock.elapsedRealtime() + rest
            isCountDown = true; textSize = 32f; setTextColor(primary); format = "Break %s"; start()
        }, gap())
        else if (!rules.focus()) for (m in listOf(5, 15)) button("$m min break") {
            rules.setTime("breakUntil", System.currentTimeMillis() + m * 60000L)
            rules.setNum("breaks", rules.num("breaks") + 1); draw()
        }
        label("Blocks apps while you study. It cannot be stopped early.")
        toggle("Block ALL apps (calls stay on)", rules.flag("blockAll"), !rules.focus()) {
            rules.setFlag("blockAll", it)
        }
        if (rules.focus()) {
            page.addView(Chronometer(this).apply {
                base = android.os.SystemClock.elapsedRealtime() + rules.time("focusUntil") - System.currentTimeMillis()
                isCountDown = true; textSize = 56f; gravity = Gravity.CENTER
                setTextColor(primary); background = round(cardColor); setPadding(0, 80, 0, 80)
                start()
            }, gap())
            button("Refresh") { rules.credit(); draw() }
        } else {
            for (m in listOf(15, 25, 45, 60)) button("Study $m minutes") { begin(m) }
            button("⏱ Custom time") { timePicker() }
            label("Focus presets", 20f)
            for (p in rules.set("presets").sortedBy { it.toIntOrNull() ?: 0 }) button("⭐ My preset · $p min") { begin(p.toIntOrNull() ?: 25) }
            button("📝 Exam Prep · 2 hours, all apps blocked") { rules.setFlag("blockAll", true); begin(120) }
            button("🌙 Night Study · 90 min") { begin(90) }
            button("🍅 Pomodoro Sprint · 25 min") { begin(25) }
        }
        quickToggles()
    }

    private fun begin(minutes: Int) = pick("Subject", subjects) {
        val subject = subjects[it]
        val end = java.time.LocalTime.now().plusMinutes(minutes.toLong()).toString().take(5)
        AlertDialog.Builder(this).setTitle("Start strict focus?")
            .setMessage("$subject · $minutes min · ends at $end (total ${minutes / 60} h ${minutes % 60} min)\n\n✓ No cancel or pause\n✓ No emergency bypass\n✓ Phone calls & Settings stay open")
            .setPositiveButton("Start") { _, _ -> rules.start(subject, minutes); Cloud(this).sync {}; draw() }
            .setNegativeButton("Back", null).show()
    }

    private fun timePicker() {
        val h = NumberPicker(this).apply { maxValue = 11 }
        val m = NumberPicker(this).apply { maxValue = 59; value = 30 }
        val row = LinearLayout(this).apply { gravity = Gravity.CENTER; addView(h); addView(m) }
        AlertDialog.Builder(this).setTitle("Hours : Minutes").setView(row)
            .setNeutralButton("Save as preset") { _, _ ->
                h.clearFocus(); m.clearFocus()
                val total = h.value * 60 + m.value
                if (total > 0) { rules.setSet("presets", rules.set("presets") + "$total"); draw() }
            }
            .setPositiveButton("Next") { _, _ ->
                h.clearFocus(); m.clearFocus()
                val total = h.value * 60 + m.value
                if (total > 0) begin(total)
            }.show()
    }

    private fun report() {
        val m = rules.num("report")
        if (m == 0) return
        rules.setNum("report", 0)
        AlertDialog.Builder(this).setTitle("Focus Completed! 🎉")
            .setMessage("$m min focused\nApps blocked: ${rules.num("blocked") - rules.num("blocked:start")}\nBreaks: ${rules.num("breaks") - rules.num("breaks:start")}\nStudy switches: ${rules.num("switches") - rules.num("switches:start")}\n\nDid you finish your target?")
            .setPositiveButton("Yes") { _, _ -> rules.setNum("done", rules.num("done") + 1) }
            .setNeutralButton("Partially", null).setNegativeButton("No", null).show()
    }

    private fun quickToggles() {
        label("Study ke time block karo", 20f)
        val popular = listOf(
            "com.google.android.youtube", "com.instagram.android", "com.facebook.katana",
            "com.snapchat.android", "com.whatsapp", "org.telegram.messenger"
        )
        for ((name, pkg) in apps().filter { it.second in popular }) {
            val on = pkg in rules.set("blocklist")
            toggle(name, on, !(on && locked)) {
                val list = rules.set("blocklist")
                rules.setSet("blocklist", if (it) list + pkg else list - pkg)
            }
        }
        val warn = rules.flag("warnOnly")
        toggle("Warning only mode (block nahi)", warn, warn || !locked) { rules.setFlag("warnOnly", it) }
    }

    private fun stats() {
        label("Your progress", 24f)
        val goal = rules.num("goal").takeIf { it > 0 } ?: 120
        label("Today: ${rules.studied(0)} / $goal min\nStreak: ${rules.streak()} days")
        val total = rules.num("total")
        val blocked = rules.num("blocked")
        val score = if (total == 0) 0 else total * 100 / (total + blocked * 2)
        page.addView(Ring(this, score / 100f, { "$score/100" }, "Focus score", fg), LinearLayout.LayoutParams(-1, 520))
        tiles("Total focus" to "${total / 60}h ${total % 60}m", "Sessions" to "${rules.num("sessions")}")
        tiles("Blocked" to "$blocked", "Switches" to "${rules.num("switches")}", "Targets" to "${rules.num("done")}")
        label("Focus vs distraction", 20f)
        page.addView(Graph(this, rules, primary, fg), LinearLayout.LayoutParams(-1, 360))
        card("Recommendation", if (blocked > rules.num("sessions") * 3) "Zyada distractions: 25 min Pomodoro try karo." else "Accha chal raha hai. Session thoda lamba karke dekho.")
        button("Change daily goal") {
            val goals = listOf(60, 120, 240, 360, 480)
            pick("Daily goal", goals.map { "$it min" }) { rules.setNum("goal", goals[it]) }
        }
        label("Last 7 days", 20f)
        for (d in 6L downTo 0L) {
            val m = rules.studied(d)
            label("${LocalDate.now().minusDays(d).dayOfWeek.name.take(3)}  ${"█".repeat(minOf(m / 30, 16))} $m min", 14f)
        }
        rewards()
        screenTime()
        button("📤  Report share karo") {
            val text = "Bhavyam report\nAaj: ${rules.studied(0)} min\nLast 7 days: ${(0L..6L).sumOf { rules.studied(it) }} min\nStreak: ${rules.streak()} days"
            startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), "Share"))
        }
        label("Subjects", 20f)
        for (n in subjects) label("$n: ${rules.num("sub:$n")} min", 14f)
    }

    private fun history(entry: String) =
        rules.setSet("history", rules.set("history") + "${java.time.LocalDateTime.now().toString().take(16)}  $entry")

    private fun challenge(title: String, done: Int, target: Int, coins: Int, key: String) {
        val claimed = rules.flag(key)
        button(if (claimed) "✅ $title" else "$title · ${minOf(done, target)}/$target min · +$coins") {
            if (claimed) toast("Already claimed")
            else if (done < target) toast("${target - done} min to go")
            else {
                rules.setFlag(key, true)
                rules.setNum("coins", rules.num("coins") + coins)
                history("$title +$coins"); draw()
            }
        }
    }

    private fun rewards() {
        label("Rewards", 20f)
        val total = rules.num("total")
        card("Level ${total / 300 + 1}", "${300 - total % 300} min to next level")
        val today = LocalDate.now()
        challenge("Daily challenge", rules.studied(0), 90, 50, "daily:$today")
        val monday = today.with(java.time.DayOfWeek.MONDAY)
        val week = (0 until today.dayOfWeek.value).sumOf { rules.studied(it.toLong()) }
        challenge("Weekly challenge", week, 600, 300, "weekly:$monday")
        label("🪙 ${rules.num("coins")} coins\n1 per study minute, plus goal and streak bonus")
        for ((hours, badge) in listOf(1 to "🥉 Starter", 10 to "🥈 Focused", 50 to "🥇 Topper", 100 to "💎 Master", 300 to "👑 Legend")) {
            val got = rules.num("total") >= hours * 60
            label("${if (got) badge else "🔒 " + Cloud.badgeLabel(badge)} · $hours hours", 14f)
        }
        val key = "redeem:${LocalDate.now()}"
        button("+5 min Shorts/Reels (200 coins)") {
            val open = TARGETS.filter { store.limit(it) > 0 }
            if (locked) toast("Locked during focus or strict mode")
            else if (rules.num(key) >= 2) toast("Only 2 times a day")
            else if (rules.num("coins") < 200) toast("Not enough coins")
            else if (open.isEmpty()) toast("Open Shorts/Reels and set a time first")
            else pick("Add 5 minutes to", open.map { it.name }) {
                store.setLimit(open[it], store.limit(open[it]) / 60 + 5)
                rules.setNum("coins", rules.num("coins") - 200)
                rules.setNum(key, rules.num(key) + 1)
                history("+5 min Shorts/Reels -200")
            }
        }
        val prize = EditText(this).apply { hint = "My reward, e.g. Movie night"; setTextColor(fg); setHintTextColor(muted) }
        page.addView(prize)
        button("Add my reward (500 coins)") {
            val text = prize.text.toString().trim().replace("|", "")
            if (text.isNotEmpty()) { rules.setSet("prizes", rules.set("prizes") + text); draw() }
        }
        for (item in rules.set("prizes")) button("Claim: $item") {
            if (rules.num("coins") < 500) toast("Not enough coins")
            else {
                rules.setNum("coins", rules.num("coins") - 500)
                history("$item -500"); toast("Enjoy: $item"); draw()
            }
        }
        label("Reward history", 16f)
        for (h in rules.set("history").sortedDescending().take(10)) label(h, 13f)
    }

    private fun screenTime() {
        label("Aaj ka screen time", 20f)
        if (!FocusPermissionManager.isGranted(this, FocusPermission.USAGE_STATS)) {
            label("Usage Access allow karo (More → Permissions).", 14f); return
        }
        val start = LocalDate.now().atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        val stats = runCatching {
            getSystemService(android.app.usage.UsageStatsManager::class.java)
                ?.queryAndAggregateUsageStats(start, System.currentTimeMillis())
        }.getOrNull().orEmpty()
        val names = apps().associate { it.second to it.first }
        for (u in stats.values.filter { it.packageName in names }.sortedByDescending { it.totalTimeInForeground }.take(5))
            label("${names[u.packageName]}: ${u.totalTimeInForeground / 60000} min", 14f)
    }

    private fun group() {
        label("Study Live", 24f)
        val cloud = Cloud(this)
        label("Firebase Setup (AES-256-GCM encrypted)", 14f)
        val apiBox = EditText(this).apply { hint = "Web API Key"; inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD; setText(cloud.apiKey); setTextColor(fg); setHintTextColor(muted) }
        val urlBox = EditText(this).apply { hint = "https://your-project-default-rtdb.firebaseio.com"; setText(cloud.dbUrl); setTextColor(fg); setHintTextColor(muted) }
        page.addView(apiBox); page.addView(urlBox)
        button("Save Firebase Keys") {
            cloud.apiKey = apiBox.text.toString()
            cloud.dbUrl = urlBox.text.toString()
            toast(if (cloud.ready) "Saved securely!" else "Use HTTPS .firebaseio.com / .firebasedatabase.app")
        }
        button("Test Firebase Connection") {
            cloud.apiKey = apiBox.text.toString(); cloud.dbUrl = urlBox.text.toString()
            cloud.testConnection { toast(it); board = it; if (tab == "Group") draw() }
        }
        val name = EditText(this).apply { hint = "Your name"; setText(cloud.name); setTextColor(fg); setHintTextColor(muted) }
        val code = EditText(this).apply { hint = "Group code (8 chars)"; setText(cloud.code); setTextColor(fg); setHintTextColor(muted) }
        page.addView(name); page.addView(code)
        fun join(groupCode: String) {
            cloud.name = name.text.toString().trim().take(20)
            cloud.code = groupCode
            if (cloud.name.isEmpty() || !Cloud.isValidGroupCode(groupCode)) return toast("Enter a name and 8-letter code")
            toast("Syncing…")
            cloud.sync { board = it; if (tab == "Group") draw() }
        }
        button("Join / refresh") { join(code.text.toString().trim().uppercase()) }
        button("Create new group") {
            val fresh = java.util.UUID.randomUUID().toString().replace("-", "").take(8).uppercase()
            join(fresh)
        }
        if (cloud.code.isNotEmpty()) button("Copy invite code (${cloud.code})") {
            (getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("Group", cloud.code))
            toast("Copied ${cloud.code}")
        }
        button("Leave / Disconnect Firebase") { cloud.disconnect(); board = "Disconnected."; draw() }
        label(board)
    }

    private fun schedule() {
        label("Daily schedule", 24f)
        label("Blocklist apps stay blocked between these hours.")
        val hours = (0..23).map { "%02d:00".format(it) }
        for ((key, title) in listOf("from" to "From", "to" to "To")) {
            button("$title ${hours[rules.num(key)]}") {
                if (locked) toast("Locked right now")
                else pick(title, hours) { rules.setNum(key, it) }
            }
        }
        label("Same start and end means off.", 13f)
    }

    private fun strict() {
        label("Strict mode", 24f)
        val on = rules.strict()
        for ((key, title) in listOf(
            "noUninstall" to "Block uninstall (while strict)",
            "noSplit" to "Block split screen",
            "noFloat" to "Block floating window"
        )) {
            toggle(title, rules.flag(key), !on || !rules.flag(key)) { rules.setFlag(key, it) }
        }
        val adminOn = FocusDeviceAdmin.isEnabled(this)
        button(if (adminOn) "✅ Device Admin Active" else "🛡 Enable Device Admin (uninstall guard)") {
            runCatching { startActivity(FocusDeviceAdmin.requestIntent(this)) }
        }
        if (on) label("Active until ${java.util.Date(rules.time("strictUntil"))}")
        else for (h in listOf(1, 6, 24)) button("Lock for $h hours") {
            AlertDialog.Builder(this).setMessage("You cannot undo this for $h hours. Phone calls & Settings stay open. Continue?")
                .setPositiveButton("Lock") { _, _ ->
                    rules.setTime("strictUntil", System.currentTimeMillis() + h * 3600000L); draw()
                }
                .setNegativeButton("Cancel", null).show()
        }
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()

    private fun consent() {
        AlertDialog.Builder(this)
            .setTitle("Accessibility permission")
            .setMessage("Bhavyam reads your screen and browser address bar only to apply your blocks. Screen data never leaves your phone. Calls, emergency dialers & Android Settings always stay open. Study groups share only your name and study time.")
            .setPositiveButton("I agree") { _, _ -> runCatching { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) } }
            .setNegativeButton("Cancel", null)
            .show()
    }
}
