package com.stayhealthy.wear

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.wear.compose.material.Button
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.Text
import com.stayhealthy.shared.SyncJson
import com.stayhealthy.wear.service.WorkoutTimerService
import com.stayhealthy.wear.session.OngoingStatusFormatter
import com.stayhealthy.wear.session.WorkoutSessionState
import com.stayhealthy.wear.sync.LocalWatchPlanStore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                WearStarterScreen()
            }
        }
    }
}

@Composable
private fun WearStarterScreen() {
    val context = LocalContext.current
    val plan = remember(context) { LocalWatchPlanStore(context).loadLatestPlan() }
    val sessionState by WorkoutTimerService.sessionState.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
    ) {
        Text(
            text = OngoingStatusFormatter.format(sessionState),
            style = MaterialTheme.typography.title3,
            textAlign = TextAlign.Center,
        )
        when (sessionState) {
            WorkoutSessionState.Idle -> {
                Button(
                    enabled = plan != null,
                    onClick = {
                        plan?.let {
                            val intent = WorkoutTimerService.startWorkoutIntent(context, SyncJson.encodePlan(it))
                            ContextCompat.startForegroundService(context, intent)
                        }
                    },
                ) {
                    Text(if (plan != null) "Bắt đầu" else "Chưa có giáo án")
                }
            }

            is WorkoutSessionState.WorkingRep -> {
                Button(
                    onClick = {
                        context.startService(
                            WorkoutTimerService.commandIntent(context, WorkoutTimerService.ACTION_COMPLETE_REP_SET),
                        )
                    },
                ) {
                    Text("Xong hiệp")
                }
            }

            is WorkoutSessionState.WorkingTime -> {
                Button(
                    onClick = {
                        context.startService(
                            WorkoutTimerService.commandIntent(context, WorkoutTimerService.ACTION_ABORT_WORKOUT),
                        )
                    },
                ) {
                    Text("Dừng")
                }
            }

            is WorkoutSessionState.Resting -> {
                Button(
                    onClick = {
                        context.startService(
                            WorkoutTimerService.commandIntent(context, WorkoutTimerService.ACTION_SKIP_REST),
                        )
                    },
                ) {
                    Text("Bỏ qua nghỉ")
                }
            }

            is WorkoutSessionState.Finished -> {
                Button(
                    onClick = {
                        context.startService(
                            WorkoutTimerService.commandIntent(context, WorkoutTimerService.ACTION_RESET),
                        )
                    },
                ) {
                    Text("Xong")
                }
            }
        }
    }
}
