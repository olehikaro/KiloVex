package dev.oleghikaro.kilovex.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import dev.oleghikaro.kilovex.MainActivity
import dev.oleghikaro.kilovex.domain.TrainingMath
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class RestTimerSnapshot(
    val remainingSeconds: Int = 0,
    val totalSeconds: Int = 0,
    val exerciseName: String = "",
    val isRunning: Boolean = false
)

object RestTimerBus {
    private val _state = MutableStateFlow(RestTimerSnapshot())
    val state: StateFlow<RestTimerSnapshot> = _state.asStateFlow()

    internal fun update(snapshot: RestTimerSnapshot) {
        _state.value = snapshot
    }

    fun start(context: Context, seconds: Int, exerciseName: String = "") {
        val intent = Intent(context, RestTimerService::class.java).apply {
            action = RestTimerService.ACTION_START
            putExtra(RestTimerService.EXTRA_SECONDS, seconds.coerceAtLeast(5))
            putExtra(RestTimerService.EXTRA_NAME, exerciseName)
        }
        ContextCompat.startForegroundService(context, intent)
    }

    fun adjust(context: Context, deltaSeconds: Int) {
        val intent = Intent(context, RestTimerService::class.java).apply {
            action = RestTimerService.ACTION_ADJUST
            putExtra(RestTimerService.EXTRA_DELTA, deltaSeconds)
        }
        context.startService(intent)
    }

    fun skip(context: Context) {
        val intent = Intent(context, RestTimerService::class.java).apply {
            action = RestTimerService.ACTION_SKIP
        }
        context.startService(intent)
    }
}

class RestTimerService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var tickJob: Job? = null
    private var remaining = 0
    private var endAtElapsedMs = 0L
    private var wakeLock: PowerManager.WakeLock? = null
    private var total = 0
    private var exerciseName = ""

    override fun onCreate() {
        super.onCreate()
        createChannels()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                total = intent.getIntExtra(EXTRA_SECONDS, 90).coerceAtLeast(5)
                remaining = total
                setDeadline(remaining)
                exerciseName = intent.getStringExtra(EXTRA_NAME).orEmpty()
                startForeground(NOTIF_ID, buildOngoingNotification())
                startCountdown()
            }
            ACTION_ADJUST -> {
                if (tickJob?.isActive != true) {
                    // Late tap on a stale button: there is no running countdown to adjust
                    stopTimer()
                    return START_NOT_STICKY
                }
                val delta = intent.getIntExtra(EXTRA_DELTA, 15)
                remaining = (secondsLeft() + delta).coerceAtLeast(0)
                setDeadline(remaining)
                if (remaining > total) total = remaining
                if (remaining == 0) {
                    finishTimer()
                } else {
                    pushState()
                    notifyOngoing()
                }
            }
            ACTION_SKIP -> {
                stopTimer()
            }
        }
        return START_NOT_STICKY
    }

    private fun startCountdown() {
        tickJob?.cancel()
        pushState()
        tickJob = scope.launch {
            while (remaining > 0) {
                // Wake on the next whole-second boundary of the deadline, so delays never accumulate
                val leftMs = (endAtElapsedMs - SystemClock.elapsedRealtime()).coerceAtLeast(0L)
                delay(((leftMs - 1L).coerceAtLeast(0L) % 1000L) + 1L)
                remaining = secondsLeft()
                pushState()
                if (remaining > 0) {
                    notifyOngoing()
                }
            }
            finishTimer()
        }
    }

    private fun secondsLeft(): Int =
        ((endAtElapsedMs - SystemClock.elapsedRealtime() + 999L) / 1000L).toInt().coerceAtLeast(0)

    /** Fixes the finish moment on the monotonic clock and keeps the CPU awake until then. */
    private fun setDeadline(seconds: Int) {
        endAtElapsedMs = SystemClock.elapsedRealtime() + seconds * 1000L
        releaseWakeLock()
        if (seconds > 0) {
            wakeLock = getSystemService(PowerManager::class.java)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "KiloVex:RestTimer")
                .apply {
                    setReferenceCounted(false)
                    acquire(seconds * 1000L + 5_000L)
                }
        }
    }

    private fun releaseWakeLock() {
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
    }

    private fun finishTimer() {
        tickJob?.cancel()
        RestTimerBus.update(RestTimerSnapshot())
        vibrateFinish()
        val nm = getSystemService(NotificationManager::class.java)
        val openIntent = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val doneNotif = NotificationCompat.Builder(this, CHANNEL_DONE)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("Отдых окончен")
            .setContentText(if (exerciseName.isNotBlank()) "Следующий подход: $exerciseName" else "Пора начинать следующий подход!")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION))
            .setContentIntent(openIntent)
            .build()
        nm.notify(NOTIF_DONE_ID, doneNotif)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun stopTimer() {
        tickJob?.cancel()
        RestTimerBus.update(RestTimerSnapshot())
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun pushState() {
        RestTimerBus.update(
            RestTimerSnapshot(
                remainingSeconds = remaining,
                totalSeconds = total,
                exerciseName = exerciseName,
                isRunning = remaining > 0
            )
        )
    }

    private fun notifyOngoing() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.notify(NOTIF_ID, buildOngoingNotification())
    }

    private fun buildOngoingNotification(): Notification {
        val openIntent = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val add15 = PendingIntent.getBroadcast(
            this, 1,
            Intent(this, RestTimerActionReceiver::class.java).setAction(ACTION_ADJUST).putExtra(EXTRA_DELTA, 15),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val skip = PendingIntent.getBroadcast(
            this, 2,
            Intent(this, RestTimerActionReceiver::class.java).setAction(ACTION_SKIP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val label = if (exerciseName.isNotBlank()) "Отдых • $exerciseName" else "Таймер отдыха"
        return NotificationCompat.Builder(this, CHANNEL_TIMER)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(label)
            .setContentText("Осталось ${TrainingMath.formatDuration(remaining.toLong())}")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(total.coerceAtLeast(1), (total - remaining).coerceAtLeast(0), false)
            .setContentIntent(openIntent)
            .addAction(0, "+15 сек", add15)
            .addAction(0, "Пропустить", skip)
            .build()
    }

    private fun vibrateFinish() {
        runCatching {
            val pattern = longArrayOf(0, 220, 120, 220, 120, 320)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                getSystemService(VibratorManager::class.java)?.defaultVibrator
                    ?.vibrate(VibrationEffect.createWaveform(pattern, -1))
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Vibrator::class.java)
                    ?.vibrate(VibrationEffect.createWaveform(pattern, -1))
            }
        }
    }

    private fun createChannels() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_TIMER, "Таймер отдыха", NotificationManager.IMPORTANCE_LOW)
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_DONE, "Окончание отдыха", NotificationManager.IMPORTANCE_HIGH).apply {
                enableVibration(true)
            }
        )
    }

    override fun onDestroy() {
        releaseWakeLock()
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_START = "dev.oleghikaro.kilovex.TIMER_START"
        const val ACTION_ADJUST = "dev.oleghikaro.kilovex.TIMER_ADJUST"
        const val ACTION_SKIP = "dev.oleghikaro.kilovex.TIMER_SKIP"
        const val EXTRA_SECONDS = "seconds"
        const val EXTRA_DELTA = "delta"
        const val EXTRA_NAME = "name"

        private const val CHANNEL_TIMER = "kilovex_rest_timer"
        private const val CHANNEL_DONE = "kilovex_rest_done"
        private const val NOTIF_ID = 1001
        private const val NOTIF_DONE_ID = 1002
    }
}

class RestTimerActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            RestTimerService.ACTION_ADJUST -> RestTimerBus.adjust(context, intent.getIntExtra(RestTimerService.EXTRA_DELTA, 15))
            RestTimerService.ACTION_SKIP -> RestTimerBus.skip(context)
        }
    }
}
