package com.stayhealthy.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.stayhealthy.app.domain.InviteCodeGenerator
import com.stayhealthy.app.domain.MemberDisciplineStats
import com.stayhealthy.app.model.SQUAD_MAX_MEMBERS
import com.stayhealthy.app.model.UserProfile
import com.stayhealthy.app.services.SquadDashboard
import com.stayhealthy.app.services.SquadRepository
import kotlinx.coroutines.launch

@Composable
fun SquadTab(
    profile: UserProfile,
    squadRepository: SquadRepository,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var dashboard by remember { mutableStateOf<SquadDashboard?>(null) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var refreshTrigger by remember { mutableIntStateOf(0) }

    var showCreateDialog by remember { mutableStateOf(false) }
    var showJoinDialog by remember { mutableStateOf(false) }
    var showLeaveConfirm by remember { mutableStateOf(false) }

    val groupId = profile.groupId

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

    if (groupId.isNullOrBlank()) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = "Squad — Đua kỷ luật (Kiểu 3)",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Lập nhóm 3–$SQUAD_MAX_MEMBERS người bạn để cùng đua chuỗi tuần hoàn thành mục tiêu tập luyện và % bám sát Calo/Protein mỗi ngày.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(24.dp))
            Button(
                onClick = { showCreateDialog = true },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Tạo nhóm mới")
            }
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedButton(
                onClick = { showJoinDialog = true },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Nhập mã mời (inviteCode)")
            }
        }
    } else {
        LazyColumn(
            modifier = modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (isLoading && dashboard == null) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        CircularProgressIndicator()
                    }
                }
            }

            if (errorMessage != null) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = errorMessage.orEmpty(),
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                }
            }

            dashboard?.let { data ->
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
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
                                        text = data.group.name,
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Text(
                                        text = "${data.group.memberIds.size}/$SQUAD_MAX_MEMBERS thành viên • Tuần ${data.weekStartIso} → ${data.weekEndIso}",
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                }
                                IconButton(onClick = { refreshTrigger++ }) {
                                    Icon(Icons.Default.Refresh, contentDescription = "Làm mới")
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                AssistChip(
                                    onClick = {
                                        copyInviteCode(context, data.group.inviteCode)
                                        onShowMessage("Đã copy mã mời: ${data.group.inviteCode}")
                                    },
                                    leadingIcon = {
                                        Icon(Icons.Default.Share, contentDescription = null)
                                    },
                                    label = {
                                        Text("Mã mời: ${data.group.inviteCode} (bấm để copy)")
                                    },
                                )

                                TextButton(onClick = { showLeaveConfirm = true }) {
                                    Text("Rời nhóm", color = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }

                item {
                    Text(
                        text = "Bảng xếp hạng Đua kỷ luật",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                }

                itemsIndexed(data.leaderboard, key = { _, stat -> stat.userId }) { index, stat ->
                    MemberLeaderboardCard(
                        rank = index + 1,
                        stat = stat,
                        isCurrentUser = stat.userId == profile.userId,
                    )
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateSquadDialog(
            onDismiss = { showCreateDialog = false },
            onCreate = { groupName ->
                scope.launch {
                    squadRepository.createSquad(profile, groupName)
                        .onSuccess { created ->
                            showCreateDialog = false
                            onShowMessage("Đã tạo Squad '${created.name}' — Mã mời: ${created.inviteCode}")
                        }
                        .onFailure { err ->
                            onShowMessage(err.message ?: "Không tạo được Squad.")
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
                            onShowMessage("Đã tham gia Squad '${joined.name}'!")
                        }
                        .onFailure { err ->
                            onShowMessage(err.message ?: "Không tham gia được Squad.")
                        }
                }
            },
        )
    }

    if (showLeaveConfirm && !groupId.isNullOrBlank()) {
        AlertDialog(
            onDismissRequest = { showLeaveConfirm = false },
            title = { Text("Rời khỏi Squad?") },
            text = { Text("Bạn sẽ rời khỏi nhóm hiện tại và có thể tham gia nhóm khác bất cứ lúc nào.") },
            confirmButton = {
                Button(
                    onClick = {
                        scope.launch {
                            squadRepository.leaveSquad(profile, groupId)
                                .onSuccess {
                                    showLeaveConfirm = false
                                    dashboard = null
                                    onShowMessage("Đã rời khỏi Squad.")
                                }
                                .onFailure { err ->
                                    showLeaveConfirm = false
                                    onShowMessage("Lỗi rời nhóm: ${err.message}")
                                }
                        }
                    },
                ) {
                    Text("Rời nhóm")
                }
            },
            dismissButton = {
                TextButton(onClick = { showLeaveConfirm = false }) {
                    Text("Hủy")
                }
            },
        )
    }
}

@Composable
private fun MemberLeaderboardCard(
    rank: Int,
    stat: MemberDisciplineStats,
    isCurrentUser: Boolean,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (isCurrentUser) {
                MaterialTheme.colorScheme.secondaryContainer
            } else {
                MaterialTheme.colorScheme.surface
            },
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "#$rank  ${stat.displayName}${if (isCurrentUser) " (Bạn)" else ""}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "Streak: ${stat.weeklyStreak} tuần",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                )
            }

            Text(
                text = "Tập tuần này: ${stat.workoutsThisWeek}/${stat.weeklyWorkoutTarget} buổi (${stat.workoutProgressPercent}%)",
                style = MaterialTheme.typography.bodyMedium,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Protein hôm nay: ${stat.proteinAdherencePercent}% (${stat.todayProtein}/${stat.dailyProteinTarget}g)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "Calo: ${stat.calorieAdherencePercent}%",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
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
        title = { Text("Tạo Squad mới") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        error = null
                    },
                    label = { Text("Tên nhóm (VD: Hội Gym 6h sáng)") },
                    singleLine = true,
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
        title = { Text("Tham gia Squad") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = code,
                    onValueChange = {
                        code = it.uppercase().take(InviteCodeGenerator.CODE_LENGTH)
                        error = null
                    },
                    label = { Text("Mã mời 6 ký tự (VD: A7K9M2)") },
                    singleLine = true,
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
