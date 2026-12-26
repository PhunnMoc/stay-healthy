package com.stayhealthy.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.stayhealthy.app.domain.DateTimeUtils
import com.stayhealthy.app.domain.WorkoutPlanLogic
import com.stayhealthy.app.model.UserProfile
import com.stayhealthy.app.model.WorkoutLog
import com.stayhealthy.app.model.WorkoutPlan
import com.stayhealthy.app.services.WorkoutPlanRepository
import com.stayhealthy.app.sync.WatchSyncBridge
import com.stayhealthy.app.ui.theme.MonoTypography
import com.stayhealthy.app.ui.theme.StayHealthyColors
import com.stayhealthy.shared.ExerciseItem
import com.stayhealthy.shared.ExerciseType
import com.stayhealthy.shared.SyncJson
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.UUID

private enum class HistoryFilter(val label: String) {
    ALL("Tất cả"),
    COMPLETED("Hoàn thành"),
    ABORTED("Bỏ dở"),
}

@OptIn(ExperimentalMaterial3Api::class)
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
    var logs by remember { mutableStateOf<List<WorkoutLog>>(emptyList()) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var editingPlan by remember { mutableStateOf<WorkoutPlan?>(null) }
    var showEditorSheet by remember { mutableStateOf(false) }
    var showHistorySheet by remember { mutableStateOf(false) }
    val syncStatusByPlanId = remember { mutableStateMapOf<String, String>() }

    LaunchedEffect(profile.userId) {
        launch {
            workoutPlanRepository.observePlans(profile.userId)
                .catch { err -> loadError = "Không tải được giáo án: ${err.message}" }
                .collect {
                    loadError = null
                    plans = it
                }
        }
        launch {
            workoutPlanRepository.observeWorkoutLogs(profile.userId)
                .catch { /* non-blocking history fetch */ }
                .collect { logs = it }
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Stitch action header: Watch status pill + Lịch sử + Tạo giáo án (replaces overlapping FAB)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = CircleShape,
                    color = StayHealthyColors.SurfaceContainerLow,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = "Đồng hồ: Wear OS",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    )
                }

                OutlinedButton(
                    onClick = { showHistorySheet = true },
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                ) {
                    Text("Lịch sử (${logs.size})")
                }

                Button(
                    onClick = {
                        editingPlan = null
                        showEditorSheet = true
                    },
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                ) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Text("Tạo")
                }
            }
        }

        if (loadError != null) {
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = loadError.orEmpty(),
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }
        }

        if (plans.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = StayHealthyColors.SurfaceContainerLowest),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "Chưa có giáo án tập luyện",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = "Tạo giáo án đầu tiên để đẩy sang đồng hồ hoặc check-in nhanh trên điện thoại.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Button(
                            onClick = {
                                editingPlan = null
                                showEditorSheet = true
                            },
                            shape = CircleShape,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("+ Tạo giáo án mới")
                        }
                    }
                }
            }
        } else {
            items(plans, key = { it.planId }) { plan ->
                WorkoutPlanCard(
                    plan = plan,
                    lastSyncLabel = syncStatusByPlanId[plan.planId],
                    onEdit = {
                        editingPlan = plan
                        showEditorSheet = true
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
                                        onShowMessage("Đã check-in hoàn thành '${plan.name}'!")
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
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }

    if (showEditorSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showEditorSheet = false },
            sheetState = sheetState,
            containerColor = StayHealthyColors.SurfaceContainerLowest,
        ) {
            WorkoutPlanEditorSheetContent(
                initialPlan = editingPlan,
                onDismiss = { showEditorSheet = false },
                onSave = { name, exercises ->
                    scope.launch {
                        workoutPlanRepository.savePlan(
                            userId = profile.userId,
                            planId = editingPlan?.planId,
                            name = name,
                            exercises = exercises,
                        ).onSuccess {
                            showEditorSheet = false
                            onShowMessage("Đã lưu giáo án '${it.name}'.")
                        }.onFailure { err ->
                            onShowMessage(err.message ?: "Không thể lưu giáo án.")
                        }
                    }
                },
            )
        }
    }

    if (showHistorySheet) {
        val historySheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showHistorySheet = false },
            sheetState = historySheetState,
            containerColor = MaterialTheme.colorScheme.background,
        ) {
            WorkoutHistorySheetContent(
                logs = logs,
                timezone = profile.timezone,
            )
        }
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
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = StayHealthyColors.SurfaceContainerLowest),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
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
                        text = "${plan.exercises.size} bài · ${plan.exercises.sumOf { it.sets }} hiệp",
                        style = MonoTypography.small,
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

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                plan.exercises.forEachIndexed { idx, ex ->
                    val detail = when (ex.type) {
                        ExerciseType.TIME -> "${ex.sets}×${ex.durationSec}s · nghỉ ${ex.restSec}s"
                        ExerciseType.REP -> {
                            val repsText = ex.targetReps?.let { "×$it rep" }.orEmpty()
                            "${ex.sets} hiệp$repsText · nghỉ ${ex.restSec}s"
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = StayHealthyColors.SurfaceContainerLow,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${idx + 1}. ${ex.name}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                )
                                Text(
                                    text = detail,
                                    style = MonoTypography.small,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceVariant,
                            ) {
                                Text(
                                    text = ex.type.name,
                                    style = MonoTypography.small,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                )
                            }
                        }
                    }
                }
            }

            if (lastSyncLabel != null) {
                Text(
                    text = "Đồng bộ: $lastSyncLabel",
                    style = MonoTypography.small,
                    color = MaterialTheme.colorScheme.secondary,
                )
            }

            // Full-width Stitch primary pill + secondary fallback pill
            Button(
                onClick = onSendToWatch,
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Send,
                    contentDescription = null,
                    modifier = Modifier.padding(end = 8.dp),
                )
                Text("Gửi sang đồng hồ")
            }

            OutlinedButton(
                onClick = onQuickCheckIn,
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = null,
                    modifier = Modifier.padding(end = 6.dp),
                )
                Text("Hoàn thành trên điện thoại (Check-in nhanh)")
            }
        }
    }
}

@Composable
private fun WorkoutPlanEditorSheetContent(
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

    var exName by remember { mutableStateOf("") }
    var exType by remember { mutableStateOf(ExerciseType.REP) }
    var exSets by remember { mutableStateOf("3") }
    var exReps by remember { mutableStateOf("10") }
    var exDuration by remember { mutableStateOf("60") }
    var exRest by remember { mutableStateOf("60") }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = if (initialPlan == null) "Tạo giáo án mới" else "Chỉnh sửa giáo án",
            style = MaterialTheme.typography.headlineSmall,
        )

        OutlinedTextField(
            value = planName,
            onValueChange = {
                planName = it
                validationError = null
            },
            label = { Text("Tên giáo án (VD: Calisthenics & Core 40p)") },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth(),
        )

        Text(
            text = "Thứ tự bài tập (${exercises.size})",
            style = MaterialTheme.typography.titleSmall,
        )

        exercises.forEachIndexed { index, item ->
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = StayHealthyColors.SurfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${index + 1}. ${item.name} (${item.type.name})",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                        )
                        val subtitle = if (item.type == ExerciseType.TIME) {
                            "${item.sets} hiệp · ${item.durationSec}s · nghỉ ${item.restSec}s"
                        } else {
                            "${item.sets} hiệp · ${item.targetReps?.let { "$it rep · " }.orEmpty()}nghỉ ${item.restSec}s"
                        }
                        Text(
                            text = subtitle,
                            style = MonoTypography.small,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(
                        onClick = { exercises = WorkoutPlanLogic.reorderExercises(exercises, index, index - 1) },
                        enabled = index > 0,
                    ) {
                        Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Lên")
                    }
                    IconButton(
                        onClick = { exercises = WorkoutPlanLogic.reorderExercises(exercises, index, index + 1) },
                        enabled = index < exercises.lastIndex,
                    ) {
                        Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Xuống")
                    }
                    IconButton(
                        onClick = { exercises = exercises.filterIndexed { i, _ -> i != index } },
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = "Xóa bài")
                    }
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Text(text = "Thêm bài tập", style = MaterialTheme.typography.titleSmall)

        OutlinedTextField(
            value = exName,
            onValueChange = {
                exName = it
                validationError = null
            },
            label = { Text("Tên bài tập") },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth(),
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = exType == ExerciseType.REP,
                onClick = { exType = ExerciseType.REP },
                shape = CircleShape,
                label = { Text("REP (Tạ/Máy)") },
            )
            FilterChip(
                selected = exType == ExerciseType.TIME,
                onClick = { exType = ExerciseType.TIME },
                shape = CircleShape,
                label = { Text("TIME (Đếm giờ)") },
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = exSets,
                onValueChange = { exSets = it.filter(Char::isDigit) },
                label = { Text("Hiệp") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f),
            )
            if (exType == ExerciseType.REP) {
                OutlinedTextField(
                    value = exReps,
                    onValueChange = { exReps = it.filter(Char::isDigit) },
                    label = { Text("Rep") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f),
                )
            } else {
                OutlinedTextField(
                    value = exDuration,
                    onValueChange = { exDuration = it.filter(Char::isDigit) },
                    label = { Text("Giây") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f),
                )
            }
            OutlinedTextField(
                value = exRest,
                onValueChange = { exRest = it.filter(Char::isDigit) },
                label = { Text("Nghỉ (s)") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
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
            shape = CircleShape,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(Icons.Default.Add, contentDescription = null)
            Text("Thêm bài")
        }

        if (validationError != null) {
            Text(
                text = validationError.orEmpty(),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(
                onClick = onDismiss,
                shape = CircleShape,
                modifier = Modifier.weight(1f),
            ) {
                Text("Hủy")
            }
            Button(
                onClick = {
                    val check = WorkoutPlanLogic.validatePlan(planName, exercises)
                    if (!check.isValid) {
                        validationError = check.errorMessage
                    } else {
                        onSave(planName, exercises)
                    }
                },
                shape = CircleShape,
                modifier = Modifier.weight(1f),
            ) {
                Text("Lưu giáo án")
            }
        }

        Spacer(modifier = Modifier.height(20.dp))
    }
}

@Composable
private fun WorkoutHistorySheetContent(
    logs: List<WorkoutLog>,
    timezone: String,
) {
    var filter by remember { mutableStateOf(HistoryFilter.ALL) }
    val filteredLogs = remember(logs, filter) {
        when (filter) {
            HistoryFilter.ALL -> logs
            HistoryFilter.COMPLETED -> logs.filter { it.status == "COMPLETED" }
            HistoryFilter.ABORTED -> logs.filter { it.status != "COMPLETED" }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = "Lịch sử tập (${logs.size})",
            style = MaterialTheme.typography.headlineSmall,
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(CircleShape)
                .background(StayHealthyColors.SurfaceContainerLow)
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            HistoryFilter.entries.forEach { tab ->
                val active = filter == tab
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(CircleShape)
                        .background(
                            if (active) StayHealthyColors.SurfaceContainerLowest else StayHealthyColors.SurfaceContainerLow,
                        )
                        .clickable { filter = tab }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = tab.label,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (active) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        if (filteredLogs.isEmpty()) {
            Text(
                text = "Chưa có buổi tập nào trong mục này.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 20.dp),
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(380.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(filteredLogs, key = { it.sessionId }) { log ->
                    val isDone = log.status == "COMPLETED"
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = StayHealthyColors.SurfaceContainerLowest),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = log.planName,
                                        style = MaterialTheme.typography.titleMedium,
                                    )
                                    val timeStr = if (log.startedAt > 0L) {
                                        "${log.date} · ${formatTimeHHmm(log.startedAt, timezone)} · ${sourceLabel(log.source)}"
                                    } else {
                                        "${log.date} · ${sourceLabel(log.source)}"
                                    }
                                    Text(
                                        text = timeStr,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Surface(
                                    shape = CircleShape,
                                    color = if (isDone) MaterialTheme.colorScheme.surfaceVariant else StayHealthyColors.SurfaceContainerLow,
                                ) {
                                    Text(
                                        text = if (isDone) "Hoàn thành" else "Bỏ dở",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (isDone) StayHealthyColors.Success else StayHealthyColors.Warning,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    )
                                }
                            }

                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = StayHealthyColors.SurfaceContainerLow,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = "${log.completedSets}/${log.totalSets} hiệp",
                                        style = MonoTypography.small,
                                    )
                                    Text(
                                        text = formatDurationMmSs(log.totalDurationSec),
                                        style = MonoTypography.small,
                                        color = if (isDone) MaterialTheme.colorScheme.primary else StayHealthyColors.Warning,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
    }
}

private fun sourceLabel(source: String): String = when (source) {
    "WEAR_OS" -> "Wear OS"
    "HUAWEI_WATCH" -> "Huawei Watch"
    else -> "Điện thoại"
}

private fun formatDurationMmSs(totalSec: Int): String {
    val safe = totalSec.coerceAtLeast(0)
    val mins = safe / 60
    val secs = safe % 60
    return "%02d:%02d".format(mins, secs)
}

private fun formatTimeHHmm(epochMillis: Long, timezone: String): String {
    val zoneId = DateTimeUtils.resolveZoneId(timezone)
    return Instant.ofEpochMilli(epochMillis)
        .atZone(zoneId)
        .format(DateTimeFormatter.ofPattern("HH:mm"))
}
