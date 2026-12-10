package com.healthsync.app

import android.app.Application
import com.healthsync.app.data.HydrationRepository
import com.healthsync.app.data.SyncSettingsRepository
import com.healthsync.app.data.WorkoutRepository
import com.healthsync.app.health.HealthSyncEngine
import com.healthsync.app.health.HydrationManager
import com.healthsync.app.network.SyncApiClient

/**
 * Lightweight Application container with lazy singletons so background WorkManager
 * wakeups consume minimal CPU and memory.
 */
class HealthSyncApp : Application() {

    val settingsRepository: SyncSettingsRepository by lazy {
        SyncSettingsRepository(applicationContext)
    }

    val hydrationRepository: HydrationRepository by lazy {
        HydrationRepository(applicationContext)
    }

    val workoutRepository: WorkoutRepository by lazy {
        WorkoutRepository(applicationContext)
    }

    val hydrationManager: HydrationManager by lazy {
        HydrationManager(
            context = applicationContext,
            repository = hydrationRepository,
        )
    }

    val apiClient: SyncApiClient by lazy {
        SyncApiClient()
    }

    val syncEngine: HealthSyncEngine by lazy {
        HealthSyncEngine(
            context = applicationContext,
            settingsRepo = settingsRepository,
            apiClient = apiClient,
            hydrationManager = hydrationManager,
            workoutRepository = workoutRepository,
        )
    }
}
