package com.stayhealthy.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.stayhealthy.app.sync.WearOsBridge
import com.stayhealthy.shared.ExerciseItem
import com.stayhealthy.shared.ExerciseType
import com.stayhealthy.shared.SyncJson
import com.stayhealthy.shared.WorkoutPlanPayload
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    StayHealthyStarterScreen()
                }
            }
        }
    }
}

@Composable
private fun StayHealthyStarterScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val wearBridge = remember(context) { WearOsBridge(context) }
    var syncStatus by remember { mutableStateOf("Sẵn sàng đồng bộ giáo án sang đồng hồ") }

    Scaffold { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Stay Healthy — Phase 1A",
                style = MaterialTheme.typography.headlineSmall,
            )
            Text(
                text = "Khung dự án Android (:app) đã sẵn sàng cho Dev 1 (Firebase, Dinh dưỡng Shared Gem, Squad Kiểu 3) và WearOsBridge.",
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(text = syncStatus, style = MaterialTheme.typography.bodySmall)
            Button(
                onClick = {
                    val samplePlan = WorkoutPlanPayload(
                        planId = "sample_push_day",
                        planName = "Push Day (Sample)",
                        updatedAt = System.currentTimeMillis(),
                        exercises = listOf(
                            ExerciseItem("ex_1", "Bench Press", ExerciseType.REP, sets = 4, targetReps = 10, restSec = 90),
                            ExerciseItem("ex_2", "Plank", ExerciseType.TIME, sets = 3, durationSec = 60, restSec = 45),
                        ),
                    )
                    scope.launch {
                        syncStatus = "Đang gửi giáo án mẫu sang Samsung Watch..."
                        wearBridge.sendWorkoutPlan(SyncJson.encodePlan(samplePlan))
                            .onSuccess { syncStatus = "Đã đẩy giáo án mẫu lên Wearable Data Layer." }
                            .onFailure { syncStatus = "Lỗi đồng bộ: ${it.message}" }
                    }
                },
            ) {
                Text("Gửi giáo án mẫu sang Samsung Watch")
            }
        }
    }
}
