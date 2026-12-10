package com.healthsync.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.widget.RemoteViews
import android.widget.Toast
import com.healthsync.app.HealthSyncApp
import com.healthsync.app.MainActivity
import com.healthsync.app.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Ultra-low-power desktop widget for one-tap water logging.
 * Uses updatePeriodMillis=0 (zero background polling/alarms); updates only on user tap,
 * app open, or during the existing periodic HealthSyncWorker run.
 */
class HydrationWidgetProvider : AppWidgetProvider() {

    companion object {
        const val ACTION_ADD_WATER = "com.healthsync.app.widget.ACTION_ADD_WATER"
        const val ACTION_UNDO_WATER = "com.healthsync.app.widget.ACTION_UNDO_WATER"
        const val EXTRA_VOLUME_ML = "extra_volume_ml"

        private val TIME_FMT = DateTimeFormatter.ofPattern("HH:mm")
        private val mainHandler = Handler(Looper.getMainLooper())

        fun refreshAllWidgets(context: Context) {
            val appContext = context.applicationContext
            val manager = AppWidgetManager.getInstance(appContext)
            val component = ComponentName(appContext, HydrationWidgetProvider::class.java)
            val ids = manager.getAppWidgetIds(component)
            if (ids.isEmpty()) return

            CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                val app = appContext as? HealthSyncApp ?: return@launch
                val state = app.hydrationRepository.getState()
                val views = buildRemoteViews(appContext, state)
                for (id in ids) {
                    manager.updateAppWidget(id, views)
                }
            }
        }

        fun requestPinWidget(context: Context): Boolean {
            val manager = AppWidgetManager.getInstance(context)
            if (!manager.isRequestPinAppWidgetSupported) return false
            val provider = ComponentName(context, HydrationWidgetProvider::class.java)
            return manager.requestPinAppWidget(provider, null, null)
        }

        private fun buildRemoteViews(
            context: Context,
            state: com.healthsync.app.data.HydrationState,
        ): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_hydration)
            val totalMl = state.todayTotalMl()
            val goalMl = state.dailyGoalMl.coerceAtLeast(1)
            val percent = ((totalMl * 100L) / goalMl).toInt().coerceIn(0, 999)
            val progressBarVal = percent.coerceIn(0, 100)

            views.setTextViewText(R.id.widget_title, "$totalMl / $goalMl ml")
            views.setTextViewText(R.id.widget_subtitle, "$percent%")
            views.setProgressBar(R.id.widget_progress, 100, progressBarVal, false)

            val lastEntry = state.lastTodayEntry()
            val lastText = if (lastEntry != null) {
                val t = TIME_FMT.format(
                    Instant.ofEpochMilli(lastEntry.epochMillis).atZone(ZoneId.systemDefault())
                )
                "今日饮水 · 最近 $t (+${lastEntry.volumeMl}ml)"
            } else {
                "今日饮水 · 点击下方一键记录"
            }
            views.setTextViewText(R.id.widget_last_time, lastText)

            // Tap header to launch MainActivity
            val openAppIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val openAppPi = PendingIntent.getActivity(
                context,
                100,
                openAppIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(R.id.widget_header, openAppPi)

            // Quick-add buttons
            views.setOnClickPendingIntent(R.id.widget_btn_150, buildAddPendingIntent(context, 150, 101))
            views.setOnClickPendingIntent(R.id.widget_btn_250, buildAddPendingIntent(context, 250, 102))
            views.setOnClickPendingIntent(R.id.widget_btn_500, buildAddPendingIntent(context, 500, 103))

            // Undo button
            val undoIntent = Intent(context, HydrationWidgetProvider::class.java).apply {
                action = ACTION_UNDO_WATER
            }
            val undoPi = PendingIntent.getBroadcast(
                context,
                104,
                undoIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(R.id.widget_btn_undo, undoPi)

            return views
        }

        private fun buildAddPendingIntent(context: Context, ml: Int, requestCode: Int): PendingIntent {
            val intent = Intent(context, HydrationWidgetProvider::class.java).apply {
                action = ACTION_ADD_WATER
                putExtra(EXTRA_VOLUME_ML, ml)
            }
            return PendingIntent.getBroadcast(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val app = context.applicationContext as? HealthSyncApp ?: return@launch
                val state = app.hydrationRepository.getState()
                val views = buildRemoteViews(context.applicationContext, state)
                for (id in appWidgetIds) {
                    appWidgetManager.updateAppWidget(id, views)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val action = intent.action ?: return
        if (action != ACTION_ADD_WATER && action != ACTION_UNDO_WATER) return

        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val app = appContext as? HealthSyncApp ?: return@launch
                val toastMsg = when (action) {
                    ACTION_ADD_WATER -> {
                        val ml = intent.getIntExtra(EXTRA_VOLUME_ML, 250)
                        val res = app.hydrationManager.logWater(ml)
                        "已记录 +${ml}ml（今日 ${res.todayTotalMl}ml）"
                    }
                    ACTION_UNDO_WATER -> {
                        val removed = app.hydrationManager.undoLastToday()
                        if (removed != null) {
                            val total = app.hydrationRepository.getState().todayTotalMl()
                            "已撤回 ${removed.volumeMl}ml（今日 ${total}ml）"
                        } else {
                            "今日暂无可撤回的饮水记录"
                        }
                    }
                    else -> null
                }

                if (toastMsg != null) {
                    mainHandler.post {
                        Toast.makeText(appContext, toastMsg, Toast.LENGTH_SHORT).show()
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
