package com.stayhealthy.wear

import android.content.Intent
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
import com.stayhealthy.wear.service.WorkoutTimerService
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
    val remainingSec by WorkoutTimerService.remainingSeconds.collectAsState()
    val isRunning by WorkoutTimerService.isRunning.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
    ) {
        Text(
            text = plan?.planName ?: "Chưa có giáo án",
            style = MaterialTheme.typography.title3,
            textAlign = TextAlign.Center,
        )
        Text(
            text = if (isRunning) "${remainingSec}s" else "${plan?.exercises?.size ?: 0} bài tập",
            style = MaterialTheme.typography.display2,
            textAlign = TextAlign.Center,
        )
        Button(
            onClick = {
                val intent = Intent(context, WorkoutTimerService::class.java).apply {
                    if (isRunning) {
                        action = WorkoutTimerService.ACTION_STOP
                    } else {
                        action = WorkoutTimerService.ACTION_START_COUNTDOWN
                        putExtra(WorkoutTimerService.EXTRA_DURATION_SEC, 10)
                        putExtra(WorkoutTimerService.EXTRA_LABEL, plan?.planName ?: "Test Timer")
                    }
                }
                if (isRunning) {
                    context.startService(intent)
                } else {
                    ContextCompat.startForegroundService(context, intent)
                }
            },
        ) {
            Text(if (isRunning) "Dừng" else "Test 10s")
        }
    }
}
