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
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.wear.ongoing.OngoingActivity
import androidx.wear.ongoing.Status
import com.stayhealthy.shared.SyncJson
import com.stayhealthy.wear.MainActivity
import com.stayhealthy.wear.session.HapticCue
import com.stayhealthy.wear.session.OngoingStatusFormatter
import com.stayhealthy.wear.session.WorkoutSessionEngine
import com.stayhealthy.wear.session.WorkoutSessionState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * Foreground Service + Ongoing Activity + PARTIAL_WAKE_LOCK host for [WorkoutSessionEngine].
 * Keeps countdowns and 3-2-1 haptic cues reliable when the user lowers their wrist,
 * and automatically releases WakeLock + stops foreground when the workout finishes or aborts.
 */
class WorkoutTimerService : Service() {
    // Runs on Main.immediate so Intent commands and 1-second ticks mutate the engine serially.
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var tickerJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var isForegroundStarted = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START_WORKOUT -> {
                val planJson = intent.getStringExtra(EXTRA_PLAN_JSON)
                val plan = planJson?.let { runCatching { SyncJson.decodePlan(it) }.getOrNull() }
                if (plan == null || !engine.start(plan)) {
                    Log.w(TAG, "Ignoring ACTION_START_WORKOUT with invalid or empty plan")
                    stopForegroundAndSelf()
                    return START_NOT_STICKY
                }
                syncServiceWithEngineState()
            }

            ACTION_COMPLETE_REP_SET -> {
                engine.completeCurrentRepSet()?.let(::playHaptic)
                syncServiceWithEngineState()
            }

            ACTION_ADD_REST_SECONDS -> {
                val delta = intent.getIntExtra(EXTRA_DELTA_SEC, 15)
                if (engine.addRestSeconds(delta)) {
                    syncServiceWithEngineState()
                }
            }

            ACTION_SKIP_REST -> {
                if (engine.skipRest()) {
                    syncServiceWithEngineState()
                }
            }

            ACTION_NEXT_EXERCISE -> {
                if (engine.nextExercise()) {
                    syncServiceWithEngineState()
                }
            }

            ACTION_PREVIOUS_EXERCISE -> {
                if (engine.previousExercise()) {
                    syncServiceWithEngineState()
                }
            }

            ACTION_ABORT_WORKOUT -> {
                engine.abortWorkout()
                syncServiceWithEngineState()
            }

            ACTION_RESET -> {
                engine.reset()
                syncServiceWithEngineState()
            }
        }
        return START_NOT_STICKY
    }

    private fun syncServiceWithEngineState() {
        val currentState = engine.state.value
        when (currentState) {
            is WorkoutSessionState.WorkingTime,
            is WorkoutSessionState.WorkingRep,
            is WorkoutSessionState.Resting -> {
                updateForegroundOngoing(OngoingStatusFormatter.format(currentState))
                acquireWakeLock()
                if (engine.isTimerTickRequired) {
                    ensureTickerRunning()
                } else {
                    tickerJob?.cancel()
                    tickerJob = null
                }
            }

            is WorkoutSessionState.Finished,
            WorkoutSessionState.Idle -> {
                stopForegroundAndSelf()
            }
        }
    }

    private fun ensureTickerRunning() {
        if (tickerJob?.isActive == true) return
        tickerJob = serviceScope.launch {
            while (engine.isTimerTickRequired) {
                delay(1_000L)
                val cue = engine.onTimerTick()
                if (cue != null) {
                    playHaptic(cue)
                }
                val updated = engine.state.value
                when (updated) {
                    is WorkoutSessionState.WorkingTime,
                    is WorkoutSessionState.WorkingRep,
                    is WorkoutSessionState.Resting -> {
                        updateForegroundOngoing(OngoingStatusFormatter.format(updated))
                    }

                    is WorkoutSessionState.Finished,
                    WorkoutSessionState.Idle -> {
                        stopForegroundAndSelf()
                        return@launch
                    }
                }
            }
            tickerJob = null
        }
    }

    private fun updateForegroundOngoing(statusText: String) {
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
            .setContentText(statusText)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_WORKOUT)
            .setContentIntent(launchIntent)

        val ongoingStatus = Status.Builder()
            .addTemplate(statusText)
            .build()

        val ongoingActivity = OngoingActivity.Builder(applicationContext, NOTIFICATION_ID, notificationBuilder)
            .setStaticIcon(android.R.drawable.ic_media_play)
            .setTouchIntent(launchIntent)
            .setStatus(ongoingStatus)
            .build()
        ongoingActivity.apply(applicationContext)

        val notification = notificationBuilder.build()
        if (!isForegroundStarted) {
            val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            } else {
                0
            }
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgsType)
            isForegroundStarted = true
        } else {
            manager.notify(NOTIFICATION_ID, notification)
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

    private fun playHaptic(cue: HapticCue) {
        val effect = when (cue) {
            HapticCue.COUNTDOWN_TICK ->
                VibrationEffect.createOneShot(60L, VibrationEffect.DEFAULT_AMPLITUDE)
            HapticCue.SET_CONFIRMED ->
                VibrationEffect.createOneShot(100L, VibrationEffect.DEFAULT_AMPLITUDE)
            HapticCue.PHASE_COMPLETE ->
                VibrationEffect.createOneShot(450L, VibrationEffect.DEFAULT_AMPLITUDE)
            HapticCue.WORKOUT_COMPLETE ->
                VibrationEffect.createWaveform(longArrayOf(0L, 200L, 120L, 450L), -1)
        }
        getVibrator().vibrate(effect)
    }

    @Suppress("DEPRECATION")
    private fun getVibrator(): Vibrator =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val manager = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
            manager.defaultVibrator
        } else {
            getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }

    private fun stopForegroundAndSelf() {
        tickerJob?.cancel()
        tickerJob = null
        releaseWakeLock()
        if (isForegroundStarted) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            isForegroundStarted = false
        }
        stopSelf()
    }

    override fun onDestroy() {
        tickerJob?.cancel()
        releaseWakeLock()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "WorkoutTimerService"

        const val CHANNEL_ID = "stay_healthy_workout_timer"
        const val NOTIFICATION_ID = 1001

        const val ACTION_START_WORKOUT = "com.stayhealthy.wear.START_WORKOUT"
        const val ACTION_COMPLETE_REP_SET = "com.stayhealthy.wear.COMPLETE_REP_SET"
        const val ACTION_ADD_REST_SECONDS = "com.stayhealthy.wear.ADD_REST_SECONDS"
        const val ACTION_SKIP_REST = "com.stayhealthy.wear.SKIP_REST"
        const val ACTION_NEXT_EXERCISE = "com.stayhealthy.wear.NEXT_EXERCISE"
        const val ACTION_PREVIOUS_EXERCISE = "com.stayhealthy.wear.PREVIOUS_EXERCISE"
        const val ACTION_ABORT_WORKOUT = "com.stayhealthy.wear.ABORT_WORKOUT"
        const val ACTION_RESET = "com.stayhealthy.wear.RESET"

        const val EXTRA_PLAN_JSON = "extra_plan_json"
        const val EXTRA_DELTA_SEC = "extra_delta_sec"

        private val engine = WorkoutSessionEngine()
        val sessionState: StateFlow<WorkoutSessionState> = engine.state

        fun startWorkoutIntent(context: Context, planJson: String): Intent =
            Intent(context, WorkoutTimerService::class.java).apply {
                action = ACTION_START_WORKOUT
                putExtra(EXTRA_PLAN_JSON, planJson)
            }

        fun commandIntent(context: Context, action: String, deltaSec: Int? = null): Intent =
            Intent(context, WorkoutTimerService::class.java).apply {
                this.action = action
                if (deltaSec != null) {
                    putExtra(EXTRA_DELTA_SEC, deltaSec)
                }
            }
    }
}
