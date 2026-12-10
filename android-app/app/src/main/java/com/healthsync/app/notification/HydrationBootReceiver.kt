package com.healthsync.app.notification

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.healthsync.app.HealthSyncApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Restores scheduled water reminders cleanly after phone reboot or timezone change.
 */
class HydrationBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED &&
            action != Intent.ACTION_TIMEZONE_CHANGED &&
            action != Intent.ACTION_TIME_CHANGED
        ) {
            return
        }

        val appContext = context.applicationContext
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val app = appContext as? HealthSyncApp ?: return@launch
                val state = app.hydrationRepository.getState()
                if (state.reminderEnabled) {
                    HydrationReminderManager.applySchedule(appContext, state)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
