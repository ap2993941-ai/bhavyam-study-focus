package com.bhavyam.assistant.focus

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.bhavyam.assistant.MainActivity
import com.bhavyam.assistant.R
import java.time.LocalDate

/**
 * AMOLED 4x2 Study Focus Home Screen Widget:
 * Shows Today's Focus Time, Streak, Coins, Strict status, and Quick Start button.
 */
class FocusWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        appWidgetIds.forEach { id -> updateWidget(context, manager, id) }
    }

    companion object {
        const val EXTRA_OPEN_ROUTE = "extra_open_route"

        fun updateAll(context: Context) {
            val mgr = AppWidgetManager.getInstance(context)
            val ids = mgr.getAppWidgetIds(ComponentName(context, FocusWidgetProvider::class.java))
            ids.forEach { id -> updateWidget(context, mgr, id) }
        }

        private fun updateWidget(context: Context, manager: AppWidgetManager, widgetId: Int) {
            val state = FocusPreferencesStore(context).load()
            val todayMin = RewardsEngine.todayFocusMinutes(state, LocalDate.now().toString())
            val streak = FocusBlockEngine.computeStreakDays(state.dailyStats)
            val mode = if (FocusBlockEngine.isStrictSessionActive(state)) "Strict LOCKED" else if (state.strictModeGlobal) "Strict Ready" else "Balanced"
            val views = RemoteViews(context.packageName, R.layout.widget_focus)
            views.setTextViewText(R.id.focus_widget_title, "BHAVYAM Study · ${FocusBlockEngine.formatLimitMinutes(todayMin)} today")
            views.setTextViewText(R.id.focus_widget_status, "Streak ${streak}d · ${state.coins} coins · $mode")

            val openIntent = PendingIntent.getActivity(
                context,
                widgetId + 500,
                Intent(context, MainActivity::class.java).apply {
                    putExtra(EXTRA_OPEN_ROUTE, "focus")
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.focus_widget_root, openIntent)
            views.setOnClickPendingIntent(R.id.focus_widget_open_btn, openIntent)
            manager.updateAppWidget(widgetId, views)
        }
    }
}
