package com.healthsync.app.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.healthsync.app.HealthSyncApp
import com.healthsync.app.health.SyncOutcome

class HealthSyncWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    companion object {
        const val KEY_IS_MANUAL = "is_manual"
        const val KEY_FORCE_FULL_RESYNC = "force_full_resync"
    }

    override suspend fun doWork(): Result {
        val app = applicationContext as HealthSyncApp
        val isManual = inputData.getBoolean(KEY_IS_MANUAL, false)
        val forceFull = inputData.getBoolean(KEY_FORCE_FULL_RESYNC, false)

        return when (app.syncEngine.runSync(isBackground = !isManual, forceFullResync = forceFull)) {
            is SyncOutcome.Success -> Result.success()
            is SyncOutcome.Skipped -> Result.success()
            is SyncOutcome.PermanentError -> Result.success()
            is SyncOutcome.RetryableError -> {
                if (runAttemptCount >= 3) Result.failure() else Result.retry()
            }
        }
    }
}
