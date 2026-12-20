package dev.oleghikaro.kilovex.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dev.oleghikaro.kilovex.MainActivity
import dev.oleghikaro.kilovex.data.KiloVexDatabase
import dev.oleghikaro.kilovex.data.SecurePrefs
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.util.concurrent.TimeUnit

class ReminderWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val prefs = SecurePrefs(applicationContext)
        val settings = prefs.reminders.value
        if (!settings.enabled) return Result.success()

        val today = LocalDate.now()
        val todayKey = today.toString()
        if (prefs.getLastReminderDayKey() == todayKey) return Result.success()

        val now = LocalTime.now()
        val target = LocalTime.of(settings.hour, settings.minute)
        // Fire within the target window (or later the same day after scheduled time)
        if (now.isBefore(target)) return Result.success()

        val dayBit = 1 shl (today.dayOfWeek.value - 1) // Mon=0 .. Sun=6
        val scheduledToday = (settings.daysMask and dayBit) != 0

        val db = KiloVexDatabase.getInstance(applicationContext)
        val lastSession = db.workoutDao().getCompletedSessions().firstOrNull()
        val daysSinceLast = if (lastSession == null) 999L else {
            val lastDate = java.time.Instant.ofEpochMilli(lastSession.startedAt)
                .atZone(java.time.ZoneId.systemDefault()).toLocalDate()
            Duration.between(lastDate.atStartOfDay(), today.atStartOfDay()).toDays()
        }

        val trainedToday = daysSinceLast == 0L
        if (trainedToday) return Result.success()

        val msg = when {
            scheduledToday -> "Сегодня день тренировки по расписанию. Готов побить рекорды?"
            daysSinceLast in settings.smartNudgeDays.toLong()..300L -> "Прошло уже $daysSinceLast дн. без тренировки — самое время вернуться в зал!"
            else -> return Result.success()
        }

        sendNotification(msg)
        prefs.setLastReminderDayKey(todayKey)
        return Result.success()
    }

    private fun sendNotification(body: String) {
        val nm = applicationContext.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Напоминания о тренировках", NotificationManager.IMPORTANCE_DEFAULT)
        )
        val open = PendingIntent.getActivity(
            applicationContext, 0, Intent(applicationContext, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notif = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_my_calendar)
            .setContentTitle("KiloVex — пора в зал")
            .setContentText(body)
            .setAutoCancel(true)
            .setContentIntent(open)
            .build()
        nm.notify(NOTIF_ID, notif)
    }

    companion object {
        private const val WORK_NAME = "kilovex_reminders"
        private const val CHANNEL_ID = "kilovex_reminders_channel"
        private const val NOTIF_ID = 2001

        fun schedule(context: Context, enabled: Boolean) {
            val wm = WorkManager.getInstance(context)
            if (!enabled) {
                wm.cancelUniqueWork(WORK_NAME)
                return
            }
            val req = PeriodicWorkRequestBuilder<ReminderWorker>(1, TimeUnit.HOURS).build()
            wm.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, req)
        }
    }
}
