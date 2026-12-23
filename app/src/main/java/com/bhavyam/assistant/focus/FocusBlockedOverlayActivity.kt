package com.bhavyam.assistant.focus

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bhavyam.assistant.MainActivity
import com.bhavyam.assistant.avie.BhavyamColors
import com.bhavyam.assistant.avie.BhavyamTheme
import kotlinx.coroutines.delay

/**
 * Un-dismissable full-screen Focus Blocked Overlay & YouTube Gatekeeper Activity
 * (launched by AccessibilityService after GLOBAL_ACTION_HOME / GLOBAL_ACTION_BACK — ZERO VPN).
 *
 * Modes:
 * - Normal / Strict Blocked Overlay: shows live remaining time, blocked target, "Return to Study".
 *   NO emergency abort / NO 120-char / NO 90s cooldown / NO Give up button during active Strict session.
 * - YouTube Gatekeeper Mode (merged from Bhavyam-v10): "Aaj kitne minute dekhoge?" with
 *   15/20/25/30 min, Custom +/-15m (up to 12h), Study Apps strip, Study now, and Not now
 *   (advances youtubeGateUntilMs cleanly so popup NEVER loops!).
 */
class FocusBlockedOverlayActivity : ComponentActivity() {

    @OptIn(ExperimentalLayoutApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                // Intentionally un-dismissable via Back; tap Return to Study or pick gatekeeper time.
            }
        })

        val mode = intent.getStringExtra(EXTRA_MODE).orEmpty()
        val reason = intent.getStringExtra(EXTRA_REASON).orEmpty().ifBlank { "Blocked by Focus Suite." }
        val target = intent.getStringExtra(EXTRA_TARGET).orEmpty()

        setContent {
            BhavyamTheme {
                val store = remember { FocusPreferencesStore(this@FocusBlockedOverlayActivity) }
                var focusState by remember { mutableStateOf(store.load()) }
                var remainingSec by remember { mutableIntStateOf(FocusBlockEngine.remainingSessionSeconds(focusState)) }

                if (mode == MODE_YT_GATE) {
                    var customMinutes by remember { mutableIntStateOf(45) }
                    val quickChoices = listOf(15, 20, 25, 30)

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(BhavyamColors.Background)
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            "Aaj kitne minute dekhoge?",
                            style = MaterialTheme.typography.headlineMedium,
                            color = BhavyamColors.Cyan,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            "Intentional YouTube Gatekeeper · Decide before scrolling",
                            style = MaterialTheme.typography.bodySmall,
                            color = BhavyamColors.Muted,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(18.dp))
                        Card(
                            colors = CardDefaults.cardColors(containerColor = BhavyamColors.Surface),
                            border = BorderStroke(1.dp, BhavyamColors.Cyan.copy(alpha = 0.5f)),
                            shape = RoundedCornerShape(20.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    quickChoices.forEach { mins ->
                                        Button(
                                            onClick = {
                                                store.save(FocusBlockEngine.grantYouTubeGate(store.load(), mins))
                                                finish()
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = BhavyamColors.Cyan, contentColor = BhavyamColors.Background)
                                        ) { Text("${mins}m", fontWeight = FontWeight.Bold) }
                                    }
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    OutlinedButton(onClick = { customMinutes = (customMinutes - 15).coerceAtLeast(15) }) {
                                        Text("-15m")
                                    }
                                    Text(
                                        FocusBlockEngine.formatLimitMinutes(customMinutes),
                                        style = MaterialTheme.typography.titleLarge,
                                        color = BhavyamColors.IceWhite,
                                        fontWeight = FontWeight.Bold
                                    )
                                    OutlinedButton(onClick = { customMinutes = (customMinutes + 15).coerceAtMost(720) }) {
                                        Text("+15m")
                                    }
                                }
                                Button(
                                    onClick = {
                                        store.save(FocusBlockEngine.grantYouTubeGate(store.load(), customMinutes))
                                        finish()
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = ButtonDefaults.buttonColors(containerColor = BhavyamColors.Green, contentColor = BhavyamColors.Background)
                                ) { Text("Allow ${FocusBlockEngine.formatLimitMinutes(customMinutes)} (No Loop)", fontWeight = FontWeight.Bold) }

                                // Quick Study Apps strip
                                if (focusState.studyApps.isNotEmpty()) {
                                    Text("Or open a Study App:", style = MaterialTheme.typography.labelSmall, color = BhavyamColors.Muted)
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        focusState.studyApps.take(4).forEach { studyPkg ->
                                            FilterChip(
                                                selected = false,
                                                onClick = {
                                                    val li = packageManager.getLaunchIntentForPackage(studyPkg)
                                                    if (li != null) runCatching { startActivity(li) }
                                                    finish()
                                                },
                                                label = { Text(studyPkg.substringAfterLast('.').take(12), fontSize = 11.sp) }
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(16.dp))
                        Button(
                            onClick = {
                                startActivity(
                                    Intent(this@FocusBlockedOverlayActivity, MainActivity::class.java).apply {
                                        putExtra(FocusWidgetProvider.EXTRA_OPEN_ROUTE, "home")
                                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                                    }
                                )
                                finish()
                            },
                            modifier = Modifier.fillMaxWidth().height(50.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = BhavyamColors.Cyan, contentColor = BhavyamColors.Background)
                        ) { Text("Study Now (Back to BHAVYAM)", fontWeight = FontWeight.Bold) }

                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = {
                                // Advance gateUntil by 2 min so dismissing "Not now" never triggers an infinite loop!
                                store.save(FocusBlockEngine.grantYouTubeGate(store.load(), 2))
                                val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).apply {
                                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                                }
                                runCatching { startActivity(home) }
                                finish()
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Not now", color = BhavyamColors.Muted) }
                    }
                    return@BhavyamTheme
                }

                LaunchedEffect(Unit) {
                    while (true) {
                        val latest = store.load()
                        focusState = latest
                        remainingSec = FocusBlockEngine.remainingSessionSeconds(latest)
                        if (latest.activeSessionRunning && remainingSec <= 0 && latest.activeSessionPausedRemainingSec == null) {
                            store.save(FocusBlockEngine.completeActiveSession(latest))
                            finish()
                            break
                        }
                        delay(1000L)
                    }
                }

                val strictActive = FocusBlockEngine.isStrictSessionActive(focusState)

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(BhavyamColors.Background)
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = if (strictActive) "STRICT FOCUS ACTIVE" else "APP / SITE BLOCKED",
                        style = MaterialTheme.typography.headlineMedium,
                        color = BhavyamColors.OpticalRed,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(14.dp))
                    Card(
                        colors = CardDefaults.cardColors(containerColor = BhavyamColors.Surface),
                        border = BorderStroke(1.dp, BhavyamColors.OpticalRed.copy(alpha = 0.7f)),
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(22.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (target.isNotBlank()) {
                                Text(
                                    target,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = BhavyamColors.Amber,
                                    textAlign = TextAlign.Center
                                )
                            }
                            Text(
                                reason,
                                style = MaterialTheme.typography.bodyMedium,
                                color = BhavyamColors.IceWhite,
                                textAlign = TextAlign.Center
                            )
                            if (focusState.activeSessionRunning) {
                                Text(
                                    text = FocusBlockEngine.formatTimerFullHms(remainingSec),
                                    fontSize = 44.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = BhavyamColors.Cyan
                                )
                                Text(
                                    text = if (strictActive) {
                                        "${focusState.activeSessionSubject} · Locked until 00:00:00"
                                    } else {
                                        "${focusState.activeSessionSubject} · Session running"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = BhavyamColors.IceWhite,
                                    textAlign = TextAlign.Center
                                )
                            }
                            Text(
                                "Samay wapas nahi aata. Apne study goal par wapas lauto.",
                                style = MaterialTheme.typography.bodySmall,
                                color = BhavyamColors.Green,
                                textAlign = TextAlign.Center
                            )
                        }
                    }

                    Spacer(Modifier.height(20.dp))
                    Button(
                        onClick = {
                            startActivity(
                                Intent(this@FocusBlockedOverlayActivity, MainActivity::class.java).apply {
                                    putExtra(FocusWidgetProvider.EXTRA_OPEN_ROUTE, "home")
                                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                                }
                            )
                            finish()
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = BhavyamColors.Cyan,
                            contentColor = BhavyamColors.Background
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                    ) {
                        Text("Return to Study", fontWeight = FontWeight.Bold)
                    }

                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = {
                            runCatching {
                                startActivity(Intent(Intent.ACTION_DIAL, android.net.Uri.parse("tel:112")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Emergency Call (Always Allowed)", color = BhavyamColors.Green)
                    }

                    Spacer(Modifier.height(10.dp))
                    Text(
                        "Phone calls, emergency dialer, and Android Settings always stay accessible.",
                        style = MaterialTheme.typography.bodySmall,
                        color = BhavyamColors.Muted,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }

    companion object {
        const val EXTRA_REASON = "extra_reason"
        const val EXTRA_TARGET = "extra_target"
        const val EXTRA_MODE = "extra_mode"
        const val MODE_YT_GATE = "yt_gate"

        fun launch(context: Context, target: String, reason: String) {
            val intent = Intent(context, FocusBlockedOverlayActivity::class.java).apply {
                putExtra(EXTRA_TARGET, target)
                putExtra(EXTRA_REASON, reason)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS
            }
            runCatching { context.startActivity(intent) }
        }

        fun launchYouTubeGate(context: Context) {
            val intent = Intent(context, FocusBlockedOverlayActivity::class.java).apply {
                putExtra(EXTRA_MODE, MODE_YT_GATE)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS
            }
            runCatching { context.startActivity(intent) }
        }
    }
}
