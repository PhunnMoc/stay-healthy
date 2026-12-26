package com.stayhealthy.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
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
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
    userId: String,
    userEmail: String?,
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
        topBar = {
            TopAppBar(
                title = {
                    Text(if (isOnboarding) "Thiết lập Hồ sơ & Mục tiêu" else "Hồ sơ & Mục tiêu")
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
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (!userEmail.isNullOrBlank()) {
                Text(
                    text = "Tài khoản: $userEmail",
                    style = MaterialTheme.typography.bodySmall,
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
                modifier = Modifier.fillMaxWidth(),
                enabled = !isSaving,
            )

            OutlinedTextField(
                value = calorieTargetText,
                onValueChange = {
                    calorieTargetText = it.filter(Char::isDigit)
                    errorMessage = null
                },
                label = { Text("Mục tiêu Calo mỗi ngày (kcal)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(),
                enabled = !isSaving,
            )

            OutlinedTextField(
                value = proteinTargetText,
                onValueChange = {
                    proteinTargetText = it.filter(Char::isDigit)
                    errorMessage = null
                },
                label = { Text("Mục tiêu Protein mỗi ngày (g)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(),
                enabled = !isSaving,
            )

            OutlinedTextField(
                value = weeklyWorkoutTargetText,
                onValueChange = {
                    weeklyWorkoutTargetText = it.filter(Char::isDigit)
                    errorMessage = null
                },
                label = { Text("Mục tiêu buổi tập/tuần (1–14)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(),
                enabled = !isSaving,
            )

            OutlinedTextField(
                value = timezone,
                onValueChange = {
                    timezone = it
                    errorMessage = null
                },
                label = { Text("Múi giờ (mặc định Asia/Ho_Chi_Minh)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                enabled = !isSaving,
            )

            OutlinedTextField(
                value = sharedGemUrl,
                onValueChange = { sharedGemUrl = it },
                label = { Text("Shared Gem URL (Gemini cho tab Dinh dưỡng)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                enabled = !isSaving,
            )

            if (errorMessage != null) {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                    ),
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

            Spacer(modifier = Modifier.height(4.dp))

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
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                } else {
                    Text(if (isOnboarding) "Lưu & Bắt đầu" else "Lưu thay đổi")
                }
            }

            OutlinedButton(
                onClick = onSignOut,
                enabled = !isSaving,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Đăng xuất")
            }
        }
    }
}
