package com.healthsync.app.worker

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.healthsync.app.data.SyncSettings
import java.util.concurrent.TimeUnit

object SyncScheduler {

    private const val PERIODIC_WORK_NAME = "healthsync_periodic_delta_sync"
    private const val MANUAL_WORK_NAME = "healthsync_manual_sync"

    fun applySchedule(context: Context, settings: SyncSettings) {
        val wm = WorkManager.getInstance(context)
        if (!settings.autoSyncEnabled) {
            wm.cancelUniqueWork(PERIODIC_WORK_NAME)
            return
        }

        val intervalMinutes = settings.syncIntervalMinutes.coerceAtLeast(15L)
        // Flex window lets Android JobScheduler coalesce wakeups with other system jobs,
        // significantly reducing CPU + cellular/Wi-Fi radio wakeups.
        val flexMinutes = when {
            intervalMinutes <= 15L -> 5L
            intervalMinutes <= 30L -> 5L
            else -> (intervalMinutes / 4L).coerceIn(10L, 30L)
        }

        val constraints = Constraints.Builder()
            .setRequiredNetworkType(
                if (settings.wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED
            )
            .setRequiresBatteryNotLow(settings.requireBatteryNotLow)
            .setRequiresCharging(settings.requireCharging)
            .build()

        val request = PeriodicWorkRequestBuilder<HealthSyncWorker>(
            repeatInterval = intervalMinutes,
            repeatIntervalTimeUnit = TimeUnit.MINUTES,
            flexTimeInterval = flexMinutes,
            flexTimeIntervalUnit = TimeUnit.MINUTES,
        )
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 5L, TimeUnit.MINUTES)
            .build()

        wm.enqueueUniquePeriodicWork(
            PERIODIC_WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request,
        )
    }

    fun triggerImmediateSync(context: Context, forceFullResync: Boolean = false) {
        val input = Data.Builder()
            .putBoolean(HealthSyncWorker.KEY_IS_MANUAL, true)
            .putBoolean(HealthSyncWorker.KEY_FORCE_FULL_RESYNC, forceFullResync)
            .build()

        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val request = OneTimeWorkRequestBuilder<HealthSyncWorker>()
            .setInputData(input)
            .setConstraints(constraints)
            .build()

        WorkManager.getInstance(context).enqueueUniqueWork(
            MANUAL_WORK_NAME,
            ExistingWorkPolicy.KEEP,
            request,
        )
    }
}
