package com.stayhealthy.wear.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.wear.ongoing.OngoingActivity
import androidx.wear.ongoing.Status
import com.stayhealthy.wear.MainActivity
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

/**
 * Foreground Service + Ongoing Activity + PARTIAL_WAKE_LOCK engine for Wear OS.
 * Prevents Wear OS Doze mode from freezing the countdown or delaying 3-2-1 haptic cues
 * when the user lowers their wrist.
 */
class WorkoutTimerService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var timerJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START_COUNTDOWN -> {
                val seconds = intent.getIntExtra(EXTRA_DURATION_SEC, 60).coerceAtLeast(1)
                val label = intent.getStringExtra(EXTRA_LABEL) ?: "Workout"
                startForegroundWithOngoing(label)
                startCountdown(seconds)
            }
            ACTION_ADD_SECONDS -> {
                val delta = intent.getIntExtra(EXTRA_DURATION_SEC, 15)
                _remainingSeconds.value = (_remainingSeconds.value + delta).coerceAtLeast(1)
            }
            ACTION_STOP -> {
                stopTimerAndSelf()
            }
        }
        return START_NOT_STICKY
    }

    private fun startForegroundWithOngoing(label: String) {
        val manager = getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Workout Timer",
            NotificationManager.IMPORTANCE_LOW,
        )
        manager.createNotificationChannel(channel)

        val launchIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notificationBuilder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Stay Healthy")
            .setContentText(label)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_WORKOUT)
            .setContentIntent(launchIntent)

        val ongoingStatus = Status.Builder()
            .addTemplate(label)
            .build()

        val ongoingActivity = OngoingActivity.Builder(applicationContext, NOTIFICATION_ID, notificationBuilder)
            .setStaticIcon(android.R.drawable.ic_media_play)
            .setTouchIntent(launchIntent)
            .setStatus(ongoingStatus)
            .build()
        ongoingActivity.apply(applicationContext)

        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notificationBuilder.build(), fgsType)
        acquireWakeLock()
    }

    private fun startCountdown(initialSeconds: Int) {
        timerJob?.cancel()
        _remainingSeconds.value = initialSeconds
        _isRunning.value = true

        timerJob = serviceScope.launch {
            while (_remainingSeconds.value > 0) {
                val current = _remainingSeconds.value
                if (current in 1..3) {
                    vibrateTick()
                }
                delay(1_000L)
                _remainingSeconds.value = (_remainingSeconds.value - 1).coerceAtLeast(0)
            }
            vibrateComplete()
            _isRunning.value = false
            stopTimerAndSelf()
        }
    }

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        val powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = powerManager.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "StayHealthy:WorkoutTimerWakeLock",
        ).apply {
            // Safety timeout (2 hours max) so wake lock can never leak indefinitely.
            acquire(2 * 60 * 60 * 1000L)
        }
    }

    private fun releaseWakeLock() {
        wakeLock?.let {
            if (it.isHeld) it.release()
        }
        wakeLock = null
    }

    private fun vibrateTick() {
        getVibrator().vibrate(VibrationEffect.createOneShot(60L, VibrationEffect.DEFAULT_AMPLITUDE))
    }

    private fun vibrateComplete() {
        getVibrator().vibrate(VibrationEffect.createOneShot(450L, VibrationEffect.DEFAULT_AMPLITUDE))
    }

    @Suppress("DEPRECATION")
    private fun getVibrator(): Vibrator =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val manager = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
            manager.defaultVibrator
        } else {
            getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }

    private fun stopTimerAndSelf() {
        timerJob?.cancel()
        _isRunning.value = false
        releaseWakeLock()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        releaseWakeLock()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val CHANNEL_ID = "stay_healthy_workout_timer"
        const val NOTIFICATION_ID = 1001
        const val ACTION_START_COUNTDOWN = "com.stayhealthy.wear.START_COUNTDOWN"
        const val ACTION_ADD_SECONDS = "com.stayhealthy.wear.ADD_SECONDS"
        const val ACTION_STOP = "com.stayhealthy.wear.STOP"
        const val EXTRA_DURATION_SEC = "extra_duration_sec"
        const val EXTRA_LABEL = "extra_label"

        private val _remainingSeconds = MutableStateFlow(0)
        val remainingSeconds: StateFlow<Int> = _remainingSeconds.asStateFlow()

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()
    }
}
