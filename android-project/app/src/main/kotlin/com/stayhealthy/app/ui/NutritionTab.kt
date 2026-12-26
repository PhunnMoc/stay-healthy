package com.stayhealthy.app.ui

import android.content.ActivityNotFoundException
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.stayhealthy.app.domain.DateTimeUtils
import com.stayhealthy.app.domain.NutritionCalculator
import com.stayhealthy.app.model.DailySummary
import com.stayhealthy.app.model.MealLog
import com.stayhealthy.app.model.UserProfile
import com.stayhealthy.app.services.NutritionRepository
import com.stayhealthy.app.services.SharedGemConfig
import com.stayhealthy.app.services.SharedGemNutritionService
import com.stayhealthy.shared.MacroParser
import com.stayhealthy.shared.MealMacroInput
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NutritionTab(
    profile: UserProfile,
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
    var todayMeals by remember { mutableStateOf<List<MealLog>>(emptyList()) }
    var loadError by remember { mutableStateOf<String?>(null) }

    var pendingMealDraft by remember { mutableStateOf<MealMacroInput?>(null) }
    var showConfirmSheet by remember { mutableStateOf(false) }

    LaunchedEffect(profile.userId, todayIso) {
        launch {
            nutritionRepository.observeDailySummary(profile.userId, todayIso)
                .catch { err -> loadError = "Không tải được tổng hợp ngày: ${err.message}" }
                .collect {
                    loadError = null
                    todaySummary = it
                }
        }
        launch {
            nutritionRepository.observeMealsForDate(profile.userId, todayIso)
                .catch { err -> loadError = "Không tải được danh sách bữa ăn: ${err.message}" }
                .collect {
                    loadError = null
                    todayMeals = it
                }
        }
    }

    val budget = remember(todaySummary, profile) {
        NutritionCalculator.calculateCalorieBudget(todaySummary, profile)
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (loadError != null) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = loadError.orEmpty(),
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }
        }

        // Daily Calorie & Macro Budget Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = if (budget.isOverBudget) {
                        MaterialTheme.colorScheme.errorContainer
                    } else {
                        MaterialTheme.colorScheme.primaryContainer
                    },
                ),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "Hôm nay ($todayIso)",
                        style = MaterialTheme.typography.labelLarge,
                    )
                    Text(
                        text = if (budget.isOverBudget) {
                            "Vượt ${budget.overBudgetCalories} kcal"
                        } else {
                            "Còn ${budget.remainingCalories} kcal"
                        },
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (budget.isOverBudget) {
                            MaterialTheme.colorScheme.onErrorContainer
                        } else {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        },
                    )
                    Text(
                        text = "Đã nạp: ${budget.consumedCalories} / ${budget.targetCalories} kcal",
                        style = MaterialTheme.typography.bodyMedium,
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "Protein: ${budget.proteinConsumed}g / ${budget.proteinTarget}g",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            text = "${budget.proteinPercent}%",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    LinearProgressIndicator(
                        progress = { budget.proteinProgressFraction },
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "Carbs: ${budget.totalCarbs}g",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Text(
                            text = "Fat: ${budget.totalFat}g",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        }

        // 1-tap Shared Gem + Clipboard + Manual actions
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        val gemService = SharedGemNutritionService(SharedGemConfig.getUrl(context))
                        try {
                            context.startActivity(gemService.buildOpenGemIntent())
                        } catch (_: ActivityNotFoundException) {
                            onShowMessage("Không tìm thấy ứng dụng Gemini hoặc trình duyệt. Bạn có thể bấm 'Nhập tay'.")
                        } catch (err: Exception) {
                            onShowMessage("Không mở được Shared Gem: ${err.message}")
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Quét bữa ăn (Mở Shared Gem)")
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = {
                            val gemService = SharedGemNutritionService(SharedGemConfig.getUrl(context))
                            val parsed = gemService.readAndParseClipboard(context)
                            if (parsed == null) {
                                onShowMessage(
                                    "Clipboard rỗng hoặc chưa đúng định dạng MACRO|Tên món|P:..|C:..|F:.. Hãy copy kết quả từ Gemini hoặc bấm 'Nhập tay'.",
                                )
                            } else {
                                pendingMealDraft = parsed
                                showConfirmSheet = true
                            }
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Dán kết quả từ Gemini")
                    }

                    OutlinedButton(
                        onClick = {
                            pendingMealDraft = MealMacroInput(
                                mealName = "",
                                protein = 0,
                                carbs = 0,
                                fat = 0,
                                calories = 0,
                            )
                            showConfirmSheet = true
                        },
                        modifier = Modifier.weight(0.65f),
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null)
                        Text("Nhập tay")
                    }
                }
            }
        }

        item {
            HorizontalDivider()
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Bữa ăn đã ghi nhận (${todayMeals.size})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
        }

        if (todayMeals.isEmpty()) {
            item {
                Text(
                    text = "Chưa có bữa ăn nào hôm nay. Quét ảnh qua Shared Gem hoặc nhập tay để theo dõi quỹ Calo.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            items(todayMeals, key = { it.mealId }) { meal ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = meal.mealName,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = "${meal.calories} kcal • P:${meal.protein}g  C:${meal.carbs}g  F:${meal.fat}g",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(
                            onClick = {
                                scope.launch {
                                    nutritionRepository.deleteMeal(profile, meal)
                                        .onSuccess { onShowMessage("Đã xóa '${meal.mealName}'.") }
                                        .onFailure { onShowMessage("Lỗi xóa bữa ăn: ${it.message}") }
                                }
                            },
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = "Xóa bữa ăn")
                        }
                    }
                }
            }
        }
    }

    if (showConfirmSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showConfirmSheet = false },
            sheetState = sheetState,
        ) {
            MealConfirmBottomSheetContent(
                initialInput = pendingMealDraft,
                onConfirm = { input ->
                    scope.launch {
                        nutritionRepository.logMeal(
                            profile = profile,
                            isoDate = todayIso,
                            mealInput = input,
                        ).onSuccess { saved ->
                            showConfirmSheet = false
                            onShowMessage("Đã lưu '${saved.mealName}' (${saved.calories} kcal).")
                        }.onFailure { err ->
                            onShowMessage(err.message ?: "Không thể lưu bữa ăn.")
                        }
                    }
                },
                onCancel = { showConfirmSheet = false },
            )
        }
    }
}

@Composable
private fun MealConfirmBottomSheetContent(
    initialInput: MealMacroInput?,
    onConfirm: (MealMacroInput) -> Unit,
    onCancel: () -> Unit,
) {
    var mealName by remember(initialInput) { mutableStateOf(initialInput?.mealName.orEmpty()) }
    var proteinText by remember(initialInput) {
        mutableStateOf(initialInput?.protein?.takeIf { it > 0 }?.toString().orEmpty())
    }
    var carbsText by remember(initialInput) {
        mutableStateOf(initialInput?.carbs?.takeIf { it > 0 }?.toString().orEmpty())
    }
    var fatText by remember(initialInput) {
        mutableStateOf(initialInput?.fat?.takeIf { it > 0 }?.toString().orEmpty())
    }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val protein = proteinText.toIntOrNull() ?: 0
    val carbs = carbsText.toIntOrNull() ?: 0
    val fat = fatText.toIntOrNull() ?: 0
    val liveCalories = MacroParser.calculateCalories(protein, carbs, fat)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = "Xác nhận bữa ăn",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
        )

        OutlinedTextField(
            value = mealName,
            onValueChange = {
                mealName = it
                errorMessage = null
            },
            label = { Text("Tên món ăn") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = proteinText,
                onValueChange = { proteinText = it.filter(Char::isDigit) },
                label = { Text("Protein (g)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
                value = carbsText,
                onValueChange = { carbsText = it.filter(Char::isDigit) },
                label = { Text("Carbs (g)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
                value = fatText,
                onValueChange = { fatText = it.filter(Char::isDigit) },
                label = { Text("Fat (g)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f),
            )
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = "Tổng Calo tự tính: $liveCalories kcal (P×4 + C×4 + F×9)",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.padding(12.dp),
            )
        }

        if (errorMessage != null) {
            Text(
                text = errorMessage.orEmpty(),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(
                onClick = onCancel,
                modifier = Modifier.weight(1f),
            ) {
                Text("Hủy")
            }
            Button(
                onClick = {
                    val candidate = MealMacroInput(
                        mealName = mealName.trim(),
                        protein = protein,
                        carbs = carbs,
                        fat = fat,
                        calories = liveCalories,
                    )
                    val validation = NutritionCalculator.validateMealInput(candidate)
                    if (!validation.isValid) {
                        errorMessage = validation.errorMessage
                    } else {
                        onConfirm(candidate)
                    }
                },
                modifier = Modifier.weight(1f),
            ) {
                Text("Lưu bữa ăn")
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}
