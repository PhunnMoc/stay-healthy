package com.stayhealthy.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.stayhealthy.app.domain.ProfileInput
import com.stayhealthy.app.domain.ProfileValidator
import com.stayhealthy.app.model.DEFAULT_DAILY_CALORIE_TARGET
import com.stayhealthy.app.model.DEFAULT_DAILY_PROTEIN_TARGET
import com.stayhealthy.app.model.DEFAULT_TIMEZONE
import com.stayhealthy.app.model.DEFAULT_WEEKLY_WORKOUT_TARGET
import com.stayhealthy.app.model.UserProfile
import com.stayhealthy.app.services.SharedGemConfig
import com.stayhealthy.app.services.UserProfileRepository
import com.stayhealthy.app.ui.theme.StayHealthyColors
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
    userId: String,
    userEmail: String?,
    initialDisplayName: String? = null,
    existingProfile: UserProfile?,
    isOnboarding: Boolean,
    profileRepository: UserProfileRepository,
    onSaved: (UserProfile) -> Unit,
    onSignOut: () -> Unit,
    onBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var displayName by remember(existingProfile) {
        mutableStateOf(
            existingProfile?.displayName
                ?: initialDisplayName?.takeIf { it.isNotBlank() }
                ?: userEmail?.substringBefore("@").orEmpty(),
        )
    }
    var calorieTargetText by remember(existingProfile) {
        mutableStateOf((existingProfile?.dailyCalorieTarget ?: DEFAULT_DAILY_CALORIE_TARGET).toString())
    }
    var proteinTargetText by remember(existingProfile) {
        mutableStateOf((existingProfile?.dailyProteinTarget ?: DEFAULT_DAILY_PROTEIN_TARGET).toString())
    }
    var weeklyWorkoutTargetText by remember(existingProfile) {
        mutableStateOf((existingProfile?.weeklyWorkoutTarget ?: DEFAULT_WEEKLY_WORKOUT_TARGET).toString())
    }
    var timezone by remember(existingProfile) {
        mutableStateOf(existingProfile?.timezone ?: DEFAULT_TIMEZONE)
    }
    var sharedGemUrl by remember {
        mutableStateOf(SharedGemConfig.getUrl(context))
    }

    var isSaving by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
                title = {
                    Text(
                        text = if (isOnboarding) "Thiết lập Hồ sơ" else "Hồ sơ & Mục tiêu",
                        style = MaterialTheme.typography.headlineSmall,
                    )
                },
                navigationIcon = {
                    if (!isOnboarding && onBack != null) {
                        TextButton(onClick = onBack) {
                            Text("Đóng")
                        }
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (isOnboarding) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    StepBadge(label = "1. Đăng nhập", active = false, modifier = Modifier.weight(1f))
                    StepBadge(label = "2. Hồ sơ & Nhóm", active = true, modifier = Modifier.weight(1f))
                }
            }

            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = StayHealthyColors.SurfaceContainerLowest),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (!userEmail.isNullOrBlank()) {
                        Text(
                            text = "Tài khoản: $userEmail",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    OutlinedTextField(
                        value = displayName,
                        onValueChange = {
                            displayName = it
                            errorMessage = null
                        },
                        label = { Text("Tên hiển thị") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !isSaving,
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedTextField(
                            value = calorieTargetText,
                            onValueChange = {
                                calorieTargetText = it.filter(Char::isDigit)
                                errorMessage = null
                            },
                            label = { Text("Calo/ngày") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                            enabled = !isSaving,
                        )
                        OutlinedTextField(
                            value = proteinTargetText,
                            onValueChange = {
                                proteinTargetText = it.filter(Char::isDigit)
                                errorMessage = null
                            },
                            label = { Text("Protein (g)") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                            enabled = !isSaving,
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedTextField(
                            value = weeklyWorkoutTargetText,
                            onValueChange = {
                                weeklyWorkoutTargetText = it.filter(Char::isDigit)
                                errorMessage = null
                            },
                            label = { Text("Buổi/tuần (1–14)") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                            enabled = !isSaving,
                        )
                        OutlinedTextField(
                            value = timezone,
                            onValueChange = {
                                timezone = it
                                errorMessage = null
                            },
                            label = { Text("Múi giờ") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1.2f),
                            enabled = !isSaving,
                        )
                    }

                    OutlinedTextField(
                        value = sharedGemUrl,
                        onValueChange = { sharedGemUrl = it },
                        label = { Text("Shared Gem URL (Gemini)") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !isSaving,
                    )

                    if (errorMessage != null) {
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
            }

            Button(
                onClick = {
                    val cal = calorieTargetText.toIntOrNull() ?: 0
                    val pro = proteinTargetText.toIntOrNull() ?: 0
                    val weekly = weeklyWorkoutTargetText.toIntOrNull() ?: 0
                    val input = ProfileInput(
                        displayName = displayName,
                        dailyCalorieTarget = cal,
                        dailyProteinTarget = pro,
                        weeklyWorkoutTarget = weekly,
                        timezone = timezone.ifBlank { DEFAULT_TIMEZONE },
                    )
                    val validation = ProfileValidator.validateProfile(input)
                    if (!validation.isValid) {
                        errorMessage = validation.errorMessage
                        return@Button
                    }

                    scope.launch {
                        isSaving = true
                        errorMessage = null
                        SharedGemConfig.saveUrl(context, sharedGemUrl)
                        val result = profileRepository.saveProfile(
                            userId = userId,
                            input = input,
                            existingProfile = existingProfile,
                        )
                        isSaving = false
                        result.onSuccess(onSaved)
                            .onFailure { err ->
                                errorMessage = err.message ?: "Không thể lưu hồ sơ. Vui lòng thử lại."
                            }
                    }
                },
                enabled = !isSaving,
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                } else {
                    Text(if (isOnboarding) "Lưu & Vào Trang chủ" else "Lưu thay đổi")
                }
            }

            OutlinedButton(
                onClick = onSignOut,
                enabled = !isSaving,
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
            ) {
                Text("Đăng xuất", color = MaterialTheme.colorScheme.error)
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}
