package com.bhavyam.assistant

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.bhavyam.assistant.avie.BhavyamColors
import com.bhavyam.assistant.avie.BhavyamTheme
import com.bhavyam.assistant.focus.BlocksTabScreen
import com.bhavyam.assistant.focus.FocusStatsScreen
import com.bhavyam.assistant.focus.FocusSuiteScreen
import com.bhavyam.assistant.focus.FocusWidgetProvider
import com.bhavyam.assistant.focus.FriendlyOnboardingScreen
import com.bhavyam.assistant.focus.JournalAndExamScreen
import com.bhavyam.assistant.focus.MyTreeScreen
import com.bhavyam.assistant.focus.PureScheduleTabScreen
import com.bhavyam.assistant.focus.PureSettingsScreen
import com.bhavyam.assistant.focus.RegainFocusHomeScreen
import com.bhavyam.assistant.focus.SelectAppsToBlockScreen
import com.bhavyam.assistant.focus.StudyGroupsScreen
import com.bhavyam.assistant.study.StudyAiScreen
import com.bhavyam.assistant.ui.BhavyamViewModel

/**
 * BHAVYAM Study & Focus — Final Pure Study Edition (v10.0)
 * Clean 5-tab AMOLED Bottom Nav: Focus | Schedule | Study | Blocks | Stats (+ Settings)
 * ZERO Skydive, ZERO Jarvis/Persona, ZERO Whole-Phone Commander, ZERO VPN.
 * 100% of Bhavyam-v10 (ShortsGuard) ZIP features preserved!
 */
class MainActivity : ComponentActivity() {

    private val vm: BhavyamViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleIncomingIntent(intent)

        setContent {
            BhavyamTheme {
                val context = LocalContext.current
                val cfg by vm.config.collectAsState()
                val requestedTab by vm.requestedTab.collectAsState()
                val toastMsg by vm.pendingNavToast.collectAsState()

                var currentRoute by rememberSaveable { mutableStateOf("onboarding") }
                var initialRouteResolved by rememberSaveable { mutableStateOf(false) }

                LaunchedEffect(cfg.setupCompleted) {
                    if (!initialRouteResolved && cfg.setupCompleted) {
                        currentRoute = "focus"
                        initialRouteResolved = true
                    }
                }

                LaunchedEffect(requestedTab) {
                    requestedTab?.let {
                        currentRoute = it
                        vm.consumeRequestedTab()
                    }
                }

                LaunchedEffect(toastMsg) {
                    toastMsg?.let {
                        Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
                        vm.clearToast()
                    }
                }

                Scaffold(
                    containerColor = BhavyamColors.Background,
                    bottomBar = {
                        if (currentRoute !in setOf("onboarding", "select_apps")) {
                            NavigationBar(containerColor = BhavyamColors.Surface) {
                                val items = listOf(
                                    Triple("focus", "Focus", Icons.Rounded.Timer),
                                    Triple("schedule", "Schedule", Icons.Rounded.CalendarMonth),
                                    Triple("study", "Study", Icons.Rounded.MenuBook),
                                    Triple("blocks", "Blocks", Icons.Rounded.Block),
                                    Triple("stats", "Stats", Icons.Rounded.BarChart)
                                )
                                items.forEach { (route, label, icon) ->
                                    NavigationBarItem(
                                        selected = currentRoute == route,
                                        onClick = { currentRoute = route },
                                        icon = { Icon(icon, contentDescription = label) },
                                        label = { Text(label) },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = BhavyamColors.Background,
                                            selectedTextColor = BhavyamColors.Cyan,
                                            indicatorColor = BhavyamColors.Cyan,
                                            unselectedIconColor = BhavyamColors.Muted,
                                            unselectedTextColor = BhavyamColors.Muted
                                        )
                                    )
                                }
                            }
                        }
                    }
                ) { padding ->
                    Box(modifier = Modifier.padding(padding)) {
                        when (currentRoute) {
                            "onboarding" -> FriendlyOnboardingScreen(
                                vm = vm,
                                onFinished = {
                                    vm.completeOnboarding()
                                    currentRoute = "focus"
                                }
                            )
                            "schedule" -> PureScheduleTabScreen(
                                vm = vm,
                                onOpenSettings = { currentRoute = "settings" },
                                onOpenStudyGroups = { currentRoute = "study_groups" },
                                onOpenJournalBackup = { currentRoute = "journal_backup" }
                            )
                            "study" -> StudyAiScreen(
                                onBack = { currentRoute = "focus" }
                            )
                            "blocks" -> BlocksTabScreen(
                                onOpenSelectApps = { currentRoute = "select_apps" }
                            )
                            "select_apps" -> SelectAppsToBlockScreen(
                                onContinue = { currentRoute = "blocks" }
                            )
                            "stats" -> FocusStatsScreen(
                                onOpenFocusSuite = { currentRoute = "settings" }
                            )
                            "settings" -> PureSettingsScreen(
                                onBack = { currentRoute = "focus" },
                                onOpenStudyGroups = { currentRoute = "study_groups" },
                                onOpenJournalBackup = { currentRoute = "journal_backup" },
                                onOpenMyTree = { currentRoute = "tree" },
                                onOpenFocusSuite = { currentRoute = "focus_suite" }
                            )
                            "tree" -> MyTreeScreen()
                            "focus_suite" -> FocusSuiteScreen(
                                onBack = { currentRoute = "settings" }
                            )
                            "study_groups" -> StudyGroupsScreen(
                                onBack = { currentRoute = "schedule" }
                            )
                            "journal_backup" -> JournalAndExamScreen(
                                onBack = { currentRoute = "schedule" }
                            )
                            else -> RegainFocusHomeScreen(
                                vm = vm,
                                onOpenApps = { currentRoute = "blocks" },
                                onOpenTree = { currentRoute = "tree" },
                                onOpenSetup = { currentRoute = "settings" },
                                onOpenFocusSuite = { currentRoute = "settings" },
                                onOpenStudyGroups = { currentRoute = "study_groups" },
                                onOpenJournalBackup = { currentRoute = "journal_backup" }
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        vm.refreshDeviceState()
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            val shared = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
            if (shared.isNotBlank()) vm.handleSharedText(shared)
        }
        intent.getStringExtra(FocusWidgetProvider.EXTRA_OPEN_ROUTE)?.let { route ->
            vm.requestTab(route)
        }
    }
}
