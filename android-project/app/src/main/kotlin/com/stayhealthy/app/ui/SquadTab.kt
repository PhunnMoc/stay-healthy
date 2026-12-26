package com.stayhealthy.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.stayhealthy.app.domain.DateTimeUtils
import com.stayhealthy.app.domain.InviteCodeGenerator
import com.stayhealthy.app.domain.MemberDisciplineStats
import com.stayhealthy.app.domain.NutritionCalculator
import com.stayhealthy.app.model.DailySummary
import com.stayhealthy.app.model.SQUAD_MAX_MEMBERS
import com.stayhealthy.app.model.UserProfile
import com.stayhealthy.app.services.NutritionRepository
import com.stayhealthy.app.services.SquadDashboard
import com.stayhealthy.app.services.SquadRepository
import com.stayhealthy.app.ui.theme.MonoTypography
import com.stayhealthy.app.ui.theme.StayHealthyColors
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

private enum class LeaderboardPeriod(val label: String) {
    WEEK("Tuần này"),
    TODAY("Hôm nay"),
}

/**
 * Stitch "Android — Trang chủ & Đua kỷ luật": combines Today's Summary + Squad Kiểu 3 Leaderboard.
 */
@Composable
fun SquadTab(
    profile: UserProfile,
    squadRepository: SquadRepository,
    nutritionRepository: NutritionRepository,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val todayIso = remember(profile.timezone) {
        DateTimeUtils.isoDateForEpochMillis(System.currentTimeMillis(), profile.timezone)
    }

    var todaySummary by remember { mutableStateOf<DailySummary?>(null) }
    var dashboard by remember { mutableStateOf<SquadDashboard?>(null) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var refreshTrigger by remember { mutableIntStateOf(0) }
    var selectedPeriod by remember { mutableStateOf(LeaderboardPeriod.WEEK) }

    var showCreateDialog by remember { mutableStateOf(false) }
    var showJoinDialog by remember { mutableStateOf(false) }
    var showLeaveConfirm by remember { mutableStateOf(false) }

    val groupId = profile.groupId

    LaunchedEffect(profile.userId, todayIso) {
        nutritionRepository.observeDailySummary(profile.userId, todayIso)
            .catch { /* keep existing summary if listener errors */ }
            .collect { todaySummary = it }
    }

    LaunchedEffect(groupId, refreshTrigger) {
        if (groupId.isNullOrBlank()) {
            dashboard = null
            errorMessage = null
            isLoading = false
        } else {
            isLoading = true
            errorMessage = null
            squadRepository.loadSquadDashboard(groupId, profile.timezone)
                .onSuccess {
                    dashboard = it
                    isLoading = false
                }
                .onFailure { err ->
                    errorMessage = err.message ?: "Không tải được dữ liệu Squad."
                    isLoading = false
                }
        }
    }

    val budget = remember(todaySummary, profile) {
        NutritionCalculator.calculateCalorieBudget(todaySummary, profile)
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Section 1: Today's Summary Card
        item {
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
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Tóm tắt hôm nay",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = todayIso,
                            style = MonoTypography.small,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        SummaryMetricTile(
                            label = if (budget.isOverBudget) "Vượt ngân sách" else "Calo còn lại",
                            value = if (budget.isOverBudget) {
                                "+${formatKcal(budget.overBudgetCalories)}"
                            } else {
                                formatKcal(budget.remainingCalories)
                            },
                            unit = "kcal",
                            isAlert = budget.isOverBudget,
                            modifier = Modifier.weight(1f),
                        )
                        SummaryMetricTile(
                            label = "Buổi tập hôm nay",
                            value = "${todaySummary?.workoutsCompleted ?: 0}",
                            unit = "mục tiêu ${profile.weeklyWorkoutTarget}/tuần",
                            isAlert = false,
                            modifier = Modifier.weight(1f),
                        )
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "Protein hôm nay",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = "${budget.proteinConsumed}/${budget.proteinTarget}g (${budget.proteinPercent}%)",
                                style = MonoTypography.small,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        LinearProgressIndicator(
                            progress = { budget.proteinProgressFraction },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(CircleShape),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = StayHealthyColors.SurfaceContainerLow,
                        )
                    }
                }
            }
        }

        // Section 2: Squad Kiểu 3 Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Đua kỷ luật nhóm",
                    style = MaterialTheme.typography.headlineSmall,
                )
                if (!groupId.isNullOrBlank()) {
                    IconButton(onClick = { refreshTrigger++ }) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Làm mới bảng xếp hạng",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        if (groupId.isNullOrBlank()) {
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = StayHealthyColors.SurfaceContainerLowest),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = "Chưa tham gia nhóm nào",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = "Lập nhóm 3–$SQUAD_MAX_MEMBERS người bạn để cùng đua chuỗi tuần hoàn thành mục tiêu tập và % bám sát dinh dưỡng mỗi ngày.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Button(
                            onClick = { showCreateDialog = true },
                            shape = CircleShape,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                        ) {
                            Text("Tạo nhóm & Lấy mã mời")
                        }
                        OutlinedButton(
                            onClick = { showJoinDialog = true },
                            shape = CircleShape,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                        ) {
                            Text("Nhập mã mời từ bạn bè")
                        }
                    }
                }
            }
        } else {
            if (isLoading && dashboard == null) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator()
                    }
                }
            }

            if (errorMessage != null) {
                item {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = errorMessage.orEmpty(),
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                }
            }

            dashboard?.let { data ->
                item {
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = StayHealthyColors.SurfaceContainerLowest),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = data.group.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Text(
                                        text = "${data.group.memberIds.size}/$SQUAD_MAX_MEMBERS thành viên · ${data.weekStartIso} → ${data.weekEndIso}",
                                        style = MonoTypography.small,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                TextButton(onClick = { showLeaveConfirm = true }) {
                                    Text("Rời nhóm", color = MaterialTheme.colorScheme.error)
                                }
                            }

                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(CircleShape)
                                    .clickable {
                                        copyInviteCode(context, data.group.inviteCode)
                                        onShowMessage("Đã copy mã mời: ${data.group.inviteCode}")
                                    },
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = "Mã mời: ${data.group.inviteCode}",
                                        style = MonoTypography.medium,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Share,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                        )
                                        Text(
                                            text = "Copy",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                }
                            }

                            // Stitch segmented toggle: Tuần này / Hôm nay
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(CircleShape)
                                    .background(StayHealthyColors.SurfaceContainerLow)
                                    .padding(4.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                LeaderboardPeriod.entries.forEach { period ->
                                    val active = selectedPeriod == period
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(CircleShape)
                                            .background(
                                                if (active) {
                                                    StayHealthyColors.SurfaceContainerLowest
                                                } else {
                                                    StayHealthyColors.SurfaceContainerLow
                                                },
                                            )
                                            .clickable { selectedPeriod = period }
                                            .padding(vertical = 8.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = period.label,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = if (active) {
                                                MaterialTheme.colorScheme.onSurface
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                itemsIndexed(data.leaderboard, key = { _, stat -> stat.userId }) { index, stat ->
                    MemberLeaderboardCard(
                        rank = index + 1,
                        stat = stat,
                        period = selectedPeriod,
                        isCurrentUser = stat.userId == profile.userId,
                    )
                }
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }

    if (showCreateDialog) {
        CreateSquadDialog(
            onDismiss = { showCreateDialog = false },
            onCreate = { groupName ->
                scope.launch {
                    squadRepository.createSquad(profile, groupName)
                        .onSuccess { created ->
                            showCreateDialog = false
                            onShowMessage("Đã tạo nhóm '${created.name}' — Mã mời: ${created.inviteCode}")
                        }
                        .onFailure { err ->
                            onShowMessage(err.message ?: "Không tạo được nhóm.")
                        }
                }
            },
        )
    }

    if (showJoinDialog) {
        JoinSquadDialog(
            onDismiss = { showJoinDialog = false },
            onJoin = { code ->
                scope.launch {
                    squadRepository.joinSquadByCode(profile, code)
                        .onSuccess { joined ->
                            showJoinDialog = false
                            onShowMessage("Đã tham gia nhóm '${joined.name}'!")
                        }
                        .onFailure { err ->
                            onShowMessage(err.message ?: "Không tham gia được nhóm.")
                        }
                }
            },
        )
    }

    if (showLeaveConfirm && !groupId.isNullOrBlank()) {
        AlertDialog(
            onDismissRequest = { showLeaveConfirm = false },
            title = { Text("Rời khỏi nhóm?") },
            text = { Text("Bạn sẽ rời khỏi nhóm hiện tại và có thể tham gia nhóm khác bất cứ lúc nào.") },
            confirmButton = {
                Button(
                    onClick = {
                        scope.launch {
                            squadRepository.leaveSquad(profile, groupId)
                                .onSuccess {
                                    showLeaveConfirm = false
                                    dashboard = null
                                    onShowMessage("Đã rời khỏi nhóm.")
                                }
                                .onFailure { err ->
                                    showLeaveConfirm = false
                                    onShowMessage("Lỗi rời nhóm: ${err.message}")
                                }
                        }
                    },
                    shape = CircleShape,
                ) {
                    Text("Rời nhóm")
                }
            },
            dismissButton = {
                TextButton(onClick = { showLeaveConfirm = false }) { Text("Hủy") }
            },
        )
    }
}

@Composable
private fun SummaryMetricTile(
    label: String,
    value: String,
    unit: String,
    isAlert: Boolean,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (isAlert) MaterialTheme.colorScheme.errorContainer else StayHealthyColors.SurfaceContainerLow,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (isAlert) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = value,
                style = MonoTypography.large,
                color = if (isAlert) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = unit,
                style = MaterialTheme.typography.labelMedium,
                color = if (isAlert) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun MemberLeaderboardCard(
    rank: Int,
    stat: MemberDisciplineStats,
    period: LeaderboardPeriod,
    isCurrentUser: Boolean,
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isCurrentUser) {
                MaterialTheme.colorScheme.surfaceVariant
            } else {
                StayHealthyColors.SurfaceContainerLowest
            },
        ),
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
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        shape = CircleShape,
                        color = if (rank == 1) MaterialTheme.colorScheme.primary else StayHealthyColors.SurfaceContainerLow,
                    ) {
                        Text(
                            text = "#$rank",
                            style = MonoTypography.small,
                            color = if (rank == 1) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                    Text(
                        text = "${stat.displayName}${if (isCurrentUser) " (Bạn)" else ""}",
                        style = MaterialTheme.typography.titleMedium,
                    )
                }

                Surface(
                    shape = CircleShape,
                    color = StayHealthyColors.SurfaceContainerLow,
                ) {
                    Text(
                        text = "${stat.weeklyStreak} tuần streak",
                        style = MonoTypography.small,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = StayHealthyColors.SurfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (period == LeaderboardPeriod.WEEK) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "Tập tuần: ${stat.workoutsThisWeek}/${stat.weeklyWorkoutTarget} buổi",
                            style = MonoTypography.small,
                        )
                        Text(
                            text = "${stat.workoutProgressPercent}%",
                            style = MonoTypography.small,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "Protein: ${stat.proteinAdherencePercent}% (${stat.todayProtein}g)",
                            style = MonoTypography.small,
                        )
                        Text(
                            text = "Calo: ${stat.calorieAdherencePercent}%",
                            style = MonoTypography.small,
                            color = if (stat.calorieAdherencePercent > 105) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.primary
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CreateSquadDialog(
    onDismiss: () -> Unit,
    onCreate: (String) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Lập nhóm mới (3–10 người)") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        error = null
                    },
                    label = { Text("VD: Team 6h Sáng") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (error != null) {
                    Text(
                        text = error.orEmpty(),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.trim().isEmpty()) {
                        error = "Vui lòng nhập tên nhóm."
                    } else {
                        onCreate(name.trim())
                    }
                },
                shape = CircleShape,
            ) {
                Text("Tạo nhóm")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Hủy") }
        },
    )
}

@Composable
private fun JoinSquadDialog(
    onDismiss: () -> Unit,
    onJoin: (String) -> Unit,
) {
    var code by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Nhập mã mời từ bạn bè") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = code,
                    onValueChange = {
                        code = it.uppercase().take(InviteCodeGenerator.CODE_LENGTH)
                        error = null
                    },
                    label = { Text("Mã 6 ký tự (VD: A7K9M2)") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (error != null) {
                    Text(
                        text = error.orEmpty(),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val normalized = InviteCodeGenerator.normalize(code)
                    if (!InviteCodeGenerator.isValidFormat(normalized)) {
                        error = "Mã mời phải gồm 6 ký tự hợp lệ."
                    } else {
                        onJoin(normalized)
                    }
                },
                shape = CircleShape,
            ) {
                Text("Tham gia")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Hủy") }
        },
    )
}

private fun copyInviteCode(context: Context, inviteCode: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText("Stay Healthy Squad Invite Code", inviteCode))
}

internal fun formatKcal(value: Int): String {
    val str = value.toString()
    val sb = StringBuilder()
    var count = 0
    for (i in str.length - 1 downTo 0) {
        sb.append(str[i])
        count++
        if (count % 3 == 0 && i > 0) sb.append('.')
    }
    return sb.reverse().toString()
}
