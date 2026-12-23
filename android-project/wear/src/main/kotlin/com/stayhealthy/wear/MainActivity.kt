package com.stayhealthy.wear

import android.content.Context
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.material.MaterialTheme
import com.stayhealthy.shared.SyncJson
import com.stayhealthy.wear.service.WorkoutTimerService
import com.stayhealthy.wear.session.WorkoutSessionState
import com.stayhealthy.wear.sync.LocalWatchPlanStore
import com.stayhealthy.wear.ui.GuidedPlayerActions
import com.stayhealthy.wear.ui.GuidedPlayerApp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                GuidedPlayerRoute()
            }
        }
    }

    /** Hardware stem buttons finish the current REP set, so sweaty fingers don't need the screen. */
    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (event.repeatCount == 0 &&
            keyCode in STEM_KEYS &&
            WorkoutTimerService.sessionState.value is WorkoutSessionState.WorkingRep
        ) {
            sendCommand(this, WorkoutTimerService.ACTION_COMPLETE_REP_SET)
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    private companion object {
        val STEM_KEYS = setOf(
            KeyEvent.KEYCODE_STEM_PRIMARY,
            KeyEvent.KEYCODE_STEM_1,
            KeyEvent.KEYCODE_STEM_2,
            KeyEvent.KEYCODE_STEM_3,
        )
    }
}

@Composable
private fun GuidedPlayerRoute() {
    val context = LocalContext.current
    val store = remember(context) { LocalWatchPlanStore(context) }
    var plan by remember { mutableStateOf(store.loadLatestPlan()) }
    val sessionState by WorkoutTimerService.sessionState.collectAsStateWithLifecycle()

    // Pick up a plan pushed from the phone while the app was in the background.
    LifecycleResumeEffect(store) {
        plan = store.loadLatestPlan()
        onPauseOrDispose { }
    }

    val actions = remember(context) {
        GuidedPlayerActions(
            onStart = {
                store.loadLatestPlan()?.let {
                    ContextCompat.startForegroundService(
                        context,
                        WorkoutTimerService.startWorkoutIntent(context, SyncJson.encodePlan(it)),
                    )
                }
            },
            onCompleteRepSet = { sendCommand(context, WorkoutTimerService.ACTION_COMPLETE_REP_SET) },
            onAddRest = { sendCommand(context, WorkoutTimerService.ACTION_ADD_REST_SECONDS, deltaSec = 15) },
            onSkipRest = { sendCommand(context, WorkoutTimerService.ACTION_SKIP_REST) },
            onNextExercise = { sendCommand(context, WorkoutTimerService.ACTION_NEXT_EXERCISE) },
            onPreviousExercise = { sendCommand(context, WorkoutTimerService.ACTION_PREVIOUS_EXERCISE) },
            onAbort = { sendCommand(context, WorkoutTimerService.ACTION_ABORT_WORKOUT) },
            onReset = { sendCommand(context, WorkoutTimerService.ACTION_RESET) },
        )
    }

    GuidedPlayerApp(state = sessionState, plan = plan, actions = actions)
}

private fun sendCommand(context: Context, action: String, deltaSec: Int? = null) {
    context.startService(WorkoutTimerService.commandIntent(context, action, deltaSec))
}
