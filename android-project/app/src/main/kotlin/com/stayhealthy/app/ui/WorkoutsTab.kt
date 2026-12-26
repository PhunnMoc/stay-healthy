package com.stayhealthy.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.stayhealthy.app.domain.DateTimeUtils
import com.stayhealthy.app.domain.WorkoutPlanLogic
import com.stayhealthy.app.model.UserProfile
import com.stayhealthy.app.model.WorkoutPlan
import com.stayhealthy.app.services.WorkoutPlanRepository
import com.stayhealthy.app.sync.WatchSyncBridge
import com.stayhealthy.shared.ExerciseItem
import com.stayhealthy.shared.ExerciseType
import com.stayhealthy.shared.SyncJson
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.UUID

@Composable
fun WorkoutsTab(
    profile: UserProfile,
    workoutPlanRepository: WorkoutPlanRepository,
    watchSyncBridge: WatchSyncBridge,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    var plans by remember { mutableStateOf<List<WorkoutPlan>>(emptyList()) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var editingPlan by remember { mutableStateOf<WorkoutPlan?>(null) }
    var showEditor by remember { mutableStateOf(false) }
    val syncStatusByPlanId = remember { mutableStateMapOf<String, String>() }

    LaunchedEffect(profile.userId) {
        workoutPlanRepository.observePlans(profile.userId)
            .catch { err -> loadError = "Không tải được giáo án: ${err.message}" }
            .collect {
                loadError = null
                plans = it
            }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    editingPlan = null
                    showEditor = true
                },
            ) {
                Icon(Icons.Default.Add, contentDescription = "Tạo giáo án")
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            if (loadError != null) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Text(
                        text = loadError.orEmpty(),
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }

            if (plans.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = "Chưa có giáo án tập luyện",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Bấm nút + để tạo giáo án đầu tiên, sau đó gửi sang đồng hồ hoặc check-in trực tiếp trên điện thoại.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(plans, key = { it.planId }) { plan ->
                        WorkoutPlanCard(
                            plan = plan,
                            lastSyncLabel = syncStatusByPlanId[plan.planId],
                            onEdit = {
                                editingPlan = plan
                                showEditor = true
                            },
                            onDelete = {
                                scope.launch {
                                    workoutPlanRepository.deletePlan(plan.planId)
                                        .onSuccess { onShowMessage("Đã xóa giáo án '${plan.name}'.") }
                                        .onFailure { onShowMessage("Lỗi xóa giáo án: ${it.message}") }
                                }
                            },
                            onSendToWatch = {
                                scope.launch {
                                    val payload = WorkoutPlanLogic.toPayload(plan)
                                    val json = SyncJson.encodePlan(payload)
                                    watchSyncBridge.sendWorkoutPlan(json)
                                        .onSuccess {
                                            val timeStr = formatTimeHHmm(
                                                System.currentTimeMillis(),
                                                profile.timezone,
                                            )
                                            val msg = "Đã gửi lúc $timeStr"
                                            syncStatusByPlanId[plan.planId] = msg
                                            onShowMessage("Đã gửi '${plan.name}' sang đồng hồ ($timeStr).")
                                        }
                                        .onFailure { err ->
                                            val msg = "Lỗi đồng bộ: ${err.message}"
                                            syncStatusByPlanId[plan.planId] = msg
                                            onShowMessage(msg)
                                        }
                                }
                            },
                            onQuickCheckIn = {
                                scope.launch {
                                    val resultPayload = WorkoutPlanLogic.buildPhoneCheckInResult(plan)
                                    workoutPlanRepository.recordWorkoutResult(profile, resultPayload)
                                        .onSuccess { recorded ->
                                            if (recorded) {
                                                onShowMessage("Đã check-in hoàn thành '${plan.name}' trên điện thoại!")
                                            } else {
                                                onShowMessage("Buổi tập này đã được ghi nhận trước đó.")
                                            }
                                        }
                                        .onFailure { err ->
                                            onShowMessage("Lỗi ghi nhận buổi tập: ${err.message}")
                                        }
                                }
                            },
                        )
                    }
                    item { Spacer(modifier = Modifier.height(72.dp)) }
                }
            }
        }
    }

    if (showEditor) {
        WorkoutPlanEditorDialog(
            initialPlan = editingPlan,
            onDismiss = { showEditor = false },
            onSave = { name, exercises ->
                scope.launch {
                    workoutPlanRepository.savePlan(
                        userId = profile.userId,
                        planId = editingPlan?.planId,
                        name = name,
                        exercises = exercises,
                    ).onSuccess {
                        showEditor = false
                        onShowMessage("Đã lưu giáo án '${it.name}'.")
                    }.onFailure { err ->
                        onShowMessage(err.message ?: "Không thể lưu giáo án.")
                    }
                }
            },
        )
    }
}

@Composable
private fun WorkoutPlanCard(
    plan: WorkoutPlan,
    lastSyncLabel: String?,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onSendToWatch: () -> Unit,
    onQuickCheckIn: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = plan.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "${plan.exercises.size} bài tập • ${plan.exercises.sumOf { it.sets }} hiệp",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onEdit) {
                    Icon(Icons.Default.Edit, contentDescription = "Sửa giáo án")
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Default.Delete, contentDescription = "Xóa giáo án")
                }
            }

            plan.exercises.forEachIndexed { idx, ex ->
                val detail = when (ex.type) {
                    ExerciseType.TIME -> "${ex.sets} hiệp × ${ex.durationSec}s (nghỉ ${ex.restSec}s)"
                    ExerciseType.REP -> {
                        val repsText = ex.targetReps?.let { " × $it rep" }.orEmpty()
                        "${ex.sets} hiệp$repsText (nghỉ ${ex.restSec}s)"
                    }
                }
                Text(
                    text = "${idx + 1}. ${ex.name} [${ex.type.name}] — $detail",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }

            if (lastSyncLabel != null) {
                Text(
                    text = "Đồng hồ: $lastSyncLabel",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }

            HorizontalDivider()

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = onSendToWatch,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.padding(end = 6.dp))
                    Text("Gửi đồng hồ")
                }
                OutlinedButton(
                    onClick = onQuickCheckIn,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.padding(end = 6.dp))
                    Text("Check-in nhanh")
                }
            }
        }
    }
}

@Composable
private fun WorkoutPlanEditorDialog(
    initialPlan: WorkoutPlan?,
    onDismiss: () -> Unit,
    onSave: (String, List<ExerciseItem>) -> Unit,
) {
    var planName by remember(initialPlan) { mutableStateOf(initialPlan?.name.orEmpty()) }
    var exercises by remember(initialPlan) {
        mutableStateOf(
            initialPlan?.exercises ?: listOf(
                ExerciseItem(
                    id = "ex_${UUID.randomUUID().toString().take(8)}",
                    name = "Bench Press",
                    type = ExerciseType.REP,
                    sets = 4,
                    targetReps = 10,
                    durationSec = 0,
                    restSec = 90,
                ),
            ),
        )
    }
    var validationError by remember { mutableStateOf<String?>(null) }

    // Inline form for adding a new exercise
    var exName by remember { mutableStateOf("") }
    var exType by remember { mutableStateOf(ExerciseType.REP) }
    var exSets by remember { mutableStateOf("3") }
    var exReps by remember { mutableStateOf("10") }
    var exDuration by remember { mutableStateOf("60") }
    var exRest by remember { mutableStateOf("60") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initialPlan == null) "Tạo giáo án mới" else "Chỉnh sửa giáo án") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = planName,
                    onValueChange = {
                        planName = it
                        validationError = null
                    },
                    label = { Text("Tên giáo án (VD: Push Day)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                Text(
                    text = "Danh sách bài tập (${exercises.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )

                exercises.forEachIndexed { index, item ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${index + 1}. ${item.name} (${item.type.name})",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                )
                                val subtitle = if (item.type == ExerciseType.TIME) {
                                    "${item.sets} hiệp • ${item.durationSec}s • nghỉ ${item.restSec}s"
                                } else {
                                    "${item.sets} hiệp • ${item.targetReps?.let { "$it rep • " }.orEmpty()}nghỉ ${item.restSec}s"
                                }
                                Text(text = subtitle, style = MaterialTheme.typography.bodySmall)
                            }
                            IconButton(
                                onClick = {
                                    exercises = WorkoutPlanLogic.reorderExercises(exercises, index, index - 1)
                                },
                                enabled = index > 0,
                            ) {
                                Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Lên")
                            }
                            IconButton(
                                onClick = {
                                    exercises = WorkoutPlanLogic.reorderExercises(exercises, index, index + 1)
                                },
                                enabled = index < exercises.lastIndex,
                            ) {
                                Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Xuống")
                            }
                            IconButton(
                                onClick = {
                                    exercises = exercises.filterIndexed { i, _ -> i != index }
                                },
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = "Xóa bài")
                            }
                        }
                    }
                }

                HorizontalDivider()
                Text(
                    text = "Thêm bài tập",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )

                OutlinedTextField(
                    value = exName,
                    onValueChange = {
                        exName = it
                        validationError = null
                    },
                    label = { Text("Tên bài tập") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = exType == ExerciseType.REP,
                        onClick = { exType = ExerciseType.REP },
                        label = { Text("REP (Tạ/Máy)") },
                    )
                    FilterChip(
                        selected = exType == ExerciseType.TIME,
                        onClick = { exType = ExerciseType.TIME },
                        label = { Text("TIME (Đếm giờ)") },
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = exSets,
                        onValueChange = { exSets = it.filter(Char::isDigit) },
                        label = { Text("Số hiệp") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                    if (exType == ExerciseType.REP) {
                        OutlinedTextField(
                            value = exReps,
                            onValueChange = { exReps = it.filter(Char::isDigit) },
                            label = { Text("Rep (tùy chọn)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                        )
                    } else {
                        OutlinedTextField(
                            value = exDuration,
                            onValueChange = { exDuration = it.filter(Char::isDigit) },
                            label = { Text("Giây tập") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                        )
                    }
                    OutlinedTextField(
                        value = exRest,
                        onValueChange = { exRest = it.filter(Char::isDigit) },
                        label = { Text("Nghỉ (s)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                }

                OutlinedButton(
                    onClick = {
                        val candidate = ExerciseItem(
                            id = "ex_${UUID.randomUUID().toString().take(8)}",
                            name = exName.trim(),
                            type = exType,
                            sets = exSets.toIntOrNull() ?: 0,
                            targetReps = if (exType == ExerciseType.REP && exReps.isNotBlank()) {
                                exReps.toIntOrNull()
                            } else {
                                null
                            },
                            durationSec = if (exType == ExerciseType.TIME) {
                                exDuration.toIntOrNull() ?: 0
                            } else {
                                0
                            },
                            restSec = exRest.toIntOrNull() ?: 0,
                        )
                        val check = WorkoutPlanLogic.validateExercise(candidate)
                        if (!check.isValid) {
                            validationError = check.errorMessage
                        } else {
                            exercises = exercises + WorkoutPlanLogic.normalizeExercise(candidate)
                            exName = ""
                            validationError = null
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Text("Thêm vào giáo án")
                }

                if (validationError != null) {
                    Text(
                        text = validationError.orEmpty(),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val check = WorkoutPlanLogic.validatePlan(planName, exercises)
                    if (!check.isValid) {
                        validationError = check.errorMessage
                    } else {
                        onSave(planName, exercises)
                    }
                },
            ) {
                Text("Lưu giáo án")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Hủy")
            }
        },
    )
}

private fun formatTimeHHmm(epochMillis: Long, timezone: String): String {
    val zoneId = DateTimeUtils.resolveZoneId(timezone)
    return Instant.ofEpochMilli(epochMillis)
        .atZone(zoneId)
        .format(DateTimeFormatter.ofPattern("HH:mm"))
}
