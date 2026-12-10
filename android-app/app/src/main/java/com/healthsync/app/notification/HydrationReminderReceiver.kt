package com.healthsync.app.notification

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import com.healthsync.app.HealthSyncApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.ZonedDateTime

/**
 * Handles:
 * 1. Scheduled inexact water reminder alarms (ACTION_TRIGGER_REMINDER)
 * 2. Direct quick-log button taps from OPPO phone notification shade & OPPO Watch S (ACTION_LOG_WATER)
 * 3. Device reboot / timezone changes to restore scheduled reminders cleanly
 */
class HydrationReminderReceiver : BroadcastReceiver() {

    companion object {
        private val mainHandler = Handler(Looper.getMainLooper())
    }

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val appContext = context.applicationContext
        val pendingResult = goAsync()

        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val app = appContext as? HealthSyncApp ?: return@launch
                when (action) {
                    HydrationReminderManager.ACTION_TRIGGER_REMINDER -> {
                        handleReminderTrigger(appContext, app)
                    }
                    HydrationReminderManager.ACTION_LOG_WATER -> {
                        val ml = intent.getIntExtra(HydrationReminderManager.EXTRA_VOLUME_ML, 250)
                        val result = app.hydrationManager.logWater(ml)
                        mainHandler.post {
                            Toast.makeText(
                                appContext,
                                "已通过通知记录 +${ml}ml（今日 ${result.todayTotalMl}ml）",
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                    }
                    Intent.ACTION_BOOT_COMPLETED,
                    Intent.ACTION_TIMEZONE_CHANGED,
                    Intent.ACTION_TIME_CHANGED -> {
                        val state = app.hydrationRepository.getState()
                        if (state.reminderEnabled) {
                            HydrationReminderManager.applySchedule(appContext, state)
                        }
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    private suspend fun handleReminderTrigger(appContext: Context, app: HealthSyncApp) {
        val state = app.hydrationRepository.getState()
        if (!state.reminderEnabled) return

        // Always arm the next reminder window first
        HydrationReminderManager.applySchedule(appContext, state)

        val now = ZonedDateTime.now()
        if (!HydrationReminderManager.isInsideActiveHours(now, state.reminderStartHour, state.reminderEndHour)) {
            return
        }

        // Smart skip #1: daily goal already met
        if (state.skipReminderWhenGoalMet && state.todayTotalMl() >= state.dailyGoalMl) {
            return
        }

        // Smart skip #2: user already drank water recently (avoid annoying watch buzz right after drinking)
        val lastEntry = state.lastTodayEntry()
        if (lastEntry != null) {
            val quietAfterDrinkMs = (state.reminderIntervalMinutes / 2).coerceIn(15, 30) * 60_000L
            if (System.currentTimeMillis() - lastEntry.epochMillis < quietAfterDrinkMs) {
                return
            }
        }

        HydrationReminderManager.showReminderNotification(appContext, state, isTest = false)
    }
}
