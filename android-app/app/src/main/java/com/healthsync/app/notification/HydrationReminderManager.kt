package com.healthsync.app.notification

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.healthsync.app.MainActivity
import com.healthsync.app.R
import com.healthsync.app.data.HydrationState
import java.time.ZonedDateTime

/**
 * Battery-friendly water reminder scheduler & watch-compatible interactive notification builder.
 *
 * Designed for OPPO phones + OPPO Watch S:
 * - Uses AlarmManager.setWindow (5-minute inexact coalescing window, zero SCHEDULE_EXACT_ALARM needed)
 *   and skips inactive/night hours completely so the device never wakes up while sleeping.
 * - Uses standard NotificationCompat.Action broadcast buttons (+150ml / +250ml / +500ml) with
 *   localOnly=false and VISIBILITY_PUBLIC so OPPO Watch S mirrors the notification and executes
 *   water logging directly from the wrist without unlocking the phone.
 */
object HydrationReminderManager {

    const val CHANNEL_ID = "healthsync_hydration_reminder"
    const val NOTIFICATION_ID = 2001

    const val ACTION_TRIGGER_REMINDER = "com.healthsync.app.notification.ACTION_TRIGGER_REMINDER"
    const val ACTION_LOG_WATER = "com.healthsync.app.notification.ACTION_LOG_WATER"
    const val EXTRA_VOLUME_ML = "extra_volume_ml"

    private const val ALARM_REQUEST_CODE = 3001
    private const val WINDOW_LENGTH_MS = 5 * 60 * 1000L // 5-min inexact coalescing window for battery savings

    fun ensureNotificationChannel(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return
        val existing = manager.getNotificationChannel(CHANNEL_ID)
        if (existing != null) return

        val channel = NotificationChannel(
            CHANNEL_ID,
            "定时喝水提醒",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "定时提醒喝水，支持在通知栏及 OPPO Watch S 手表上直接点击记录饮水量"
            enableVibration(true)
            setShowBadge(true)
        }
        manager.createNotificationChannel(channel)
    }

    fun hasNotificationPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return false
        }
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    fun applySchedule(context: Context, state: HydrationState) {
        val appContext = context.applicationContext
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
            ?: return
        val pendingIntent = buildAlarmPendingIntent(appContext)

        if (!state.reminderEnabled) {
            alarmManager.cancel(pendingIntent)
            cancelActiveNotification(appContext)
            return
        }

        val nextTriggerMillis = computeNextTriggerMillis(
            now = ZonedDateTime.now(),
            intervalMinutes = state.reminderIntervalMinutes,
            startHour = state.reminderStartHour,
            endHour = state.reminderEndHour,
        )

        alarmManager.cancel(pendingIntent)
        alarmManager.setWindow(
            AlarmManager.RTC_WAKEUP,
            nextTriggerMillis,
            WINDOW_LENGTH_MS,
            pendingIntent,
        )
    }

    /**
     * Called after user logs water (via App, Widget, or Watch notification):
     * dismisses any active reminder notification (also clears on Watch S) and pushes
     * the next reminder out by a full fresh interval.
     */
    fun onWaterLogged(context: Context, updatedState: HydrationState) {
        cancelActiveNotification(context)
        if (updatedState.reminderEnabled) {
            applySchedule(context, updatedState)
        }
    }

    fun cancelActiveNotification(context: Context) {
        NotificationManagerCompat.from(context.applicationContext).cancel(NOTIFICATION_ID)
    }

    @SuppressLint("MissingPermission")
    fun showReminderNotification(
        context: Context,
        state: HydrationState,
        isTest: Boolean = false,
    ): Boolean {
        val appContext = context.applicationContext
        ensureNotificationChannel(appContext)
        if (!hasNotificationPermission(appContext)) return false

        val totalMl = state.todayTotalMl()
        val goalMl = state.dailyGoalMl.coerceAtLeast(1)
        val remainingMl = (goalMl - totalMl).coerceAtLeast(0)
        val percent = ((totalMl * 100L) / goalMl).toInt()

        val title = if (isTest) {
            "喝水提醒测试 · 今日 $totalMl/$goalMl ml"
        } else {
            "该喝水啦 · 今日 $totalMl/$goalMl ml"
        }
        val body = if (remainingMl > 0) {
            "已完成 $percent%，还差 $remainingMl ml，可直接点下方按钮记录"
        } else {
            "今日 $goalMl ml 目标已达成（$percent%），再补充一杯也不错"
        }

        val openAppIntent = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openAppPi = PendingIntent.getActivity(
            appContext,
            3100,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val action150 = buildQuickLogAction(appContext, 150, 3101)
        val action250 = buildQuickLogAction(appContext, 250, 3102)
        val action500 = buildQuickLogAction(appContext, 500, 3103)

        val wearableExtender = NotificationCompat.WearableExtender()
            .addAction(action150)
            .addAction(action250)
            .addAction(action500)

        val notification = NotificationCompat.Builder(appContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_water)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setLocalOnly(false) // Allow mirroring to OPPO Watch S / Wear devices
            .setOnlyAlertOnce(false)
            .setAutoCancel(true)
            .setContentIntent(openAppPi)
            .addAction(action150)
            .addAction(action250)
            .addAction(action500)
            .extend(wearableExtender)
            .build()

        return runCatching {
            NotificationManagerCompat.from(appContext).notify(NOTIFICATION_ID, notification)
            true
        }.getOrDefault(false)
    }

    fun isInsideActiveHours(now: ZonedDateTime, startHour: Int, endHour: Int): Boolean {
        val h = now.hour
        return if (startHour < endHour) {
            h in startHour until endHour
        } else {
            h >= startHour || h < endHour
        }
    }

    internal fun computeNextTriggerMillis(
        now: ZonedDateTime,
        intervalMinutes: Int,
        startHour: Int,
        endHour: Int,
    ): Long {
        val safeInterval = intervalMinutes.coerceIn(30, 360).toLong()
        var candidate = now.plusMinutes(safeInterval)

        if (startHour < endHour) {
            when {
                candidate.hour < startHour -> {
                    candidate = candidate.withHour(startHour).withMinute(0).withSecond(0).withNano(0)
                }
                candidate.hour >= endHour -> {
                    candidate = candidate.plusDays(1)
                        .withHour(startHour).withMinute(0).withSecond(0).withNano(0)
                }
            }
        }
        return candidate.toInstant().toEpochMilli()
    }

    private fun buildAlarmPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, HydrationReminderReceiver::class.java).apply {
            action = ACTION_TRIGGER_REMINDER
        }
        return PendingIntent.getBroadcast(
            context,
            ALARM_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun buildQuickLogAction(
        context: Context,
        volumeMl: Int,
        requestCode: Int,
    ): NotificationCompat.Action {
        val intent = Intent(context, HydrationReminderReceiver::class.java).apply {
            action = ACTION_LOG_WATER
            putExtra(EXTRA_VOLUME_ML, volumeMl)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Action.Builder(
            R.drawable.ic_stat_water,
            "+${volumeMl}ml",
            pi,
        )
            .setShowsUserInterface(false)
            .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_MARK_AS_READ)
            .build()
    }
}
