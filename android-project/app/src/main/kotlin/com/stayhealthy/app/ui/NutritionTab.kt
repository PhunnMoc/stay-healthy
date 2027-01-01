package com.stayhealthy.app.ui

import android.content.ActivityNotFoundException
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.clip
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
import com.stayhealthy.app.ui.theme.MonoTypography
import com.stayhealthy.app.ui.theme.StayHealthyColors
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
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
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

        // Stitch Hero Card: Ngân sách Calo hôm nay
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (budget.isOverBudget) {
                        MaterialTheme.colorScheme.errorContainer
                    } else {
                        StayHealthyColors.SurfaceContainerLowest
                    },
                ),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (budget.isOverBudget) "Vượt ngân sách Calo" else "Ngân sách Calo còn lại",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (budget.isOverBudget) {
                                MaterialTheme.colorScheme.onErrorContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                        Text(
                            text = todayIso,
                            style = MonoTypography.small,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    Text(
                        text = if (budget.isOverBudget) {
                            "Vượt ${formatKcal(budget.overBudgetCalories)} kcal"
                        } else {
                            "${formatKcal(budget.remainingCalories)} kcal"
                        },
                        style = MonoTypography.large,
                        color = if (budget.isOverBudget) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                    )

                    Text(
                        text = "Đã nạp ${formatKcal(budget.consumedCalories)} / ${formatKcal(budget.targetCalories)} kcal",
                        style = MonoTypography.small,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "Protein",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = "${budget.proteinConsumed}g / ${budget.proteinTarget}g (${budget.proteinPercent}%)",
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

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = StayHealthyColors.SurfaceContainerLow,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "Carbs: ${budget.totalCarbs}g",
                                style = MonoTypography.small,
                            )
                            Text(
                                text = "Fat: ${budget.totalFat}g",
                                style = MonoTypography.small,
                            )
                        }
                    }
                }
            }
        }

        // Stitch Shared Gem 1-tap Card with stacked pill buttons (no clipping on 390dp)
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = StayHealthyColors.SurfaceContainerLowest),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "Ước lượng nhanh bằng Gemini",
                        style = MaterialTheme.typography.titleMedium,
                    )

                    Button(
                        onClick = {
                            val gemUrl = SharedGemConfig.getUrl(context)
                            if (!SharedGemConfig.isCustomGemConfigured(gemUrl)) {
                                copyTextToClipboard(
                                    context = context,
                                    label = "Stay Healthy Nutrition Prompt",
                                    text = SharedGemConfig.DEFAULT_NUTRITION_PROMPT,
                                )
                                onShowMessage("Đã copy sẵn prompt mẫu — dán kèm ảnh bữa ăn vào Gemini!")
                            }
                            val gemService = SharedGemNutritionService(gemUrl)
                            try {
                                context.startActivity(gemService.buildOpenGemIntent())
                            } catch (_: ActivityNotFoundException) {
                                onShowMessage("Không tìm thấy ứng dụng Gemini hoặc trình duyệt. Bạn có thể bấm 'Nhập tay'.")
                            } catch (err: Exception) {
                                onShowMessage("Không mở được Shared Gem: ${err.message}")
                            }
                        },
                        shape = CircleShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                    ) {
                        Text("1. Quét bữa ăn (Mở Shared Gem)")
                    }

                    FilledTonalButton(
                        onClick = {
                            val gemService = SharedGemNutritionService(SharedGemConfig.getUrl(context))
                            val parsed = gemService.readAndParseClipboard(context)
                            if (parsed == null) {
                                onShowMessage(
                                    "Clipboard rỗng hoặc chưa đúng định dạng MACRO|Tên món|P:..|C:..|F:.. Hãy copy từ Gemini hoặc bấm 'Nhập tay'.",
                                )
                            } else {
                                pendingMealDraft = parsed
                                showConfirmSheet = true
                            }
                        },
                        shape = CircleShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                    ) {
                        Text("2. Dán kết quả từ Gemini")
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        TextButton(
                            onClick = {
                                copyTextToClipboard(
                                    context = context,
                                    label = "Stay Healthy Nutrition Prompt",
                                    text = SharedGemConfig.DEFAULT_NUTRITION_PROMPT,
                                )
                                onShowMessage("Đã copy prompt mẫu để dán vào Gemini hoặc tạo Shared Gem.")
                            },
                        ) {
                            Text("Copy prompt mẫu")
                        }
                        TextButton(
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
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null)
                            Text("Nhập tay")
                        }
                    }
                }
            }
        }

        item {
            Text(
                text = "Đã nạp hôm nay (${todayMeals.size})",
                style = MaterialTheme.typography.headlineSmall,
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
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = StayHealthyColors.SurfaceContainerLowest),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = meal.mealName,
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                text = "${formatKcal(meal.calories)} kcal · P:${meal.protein}g  C:${meal.carbs}g  F:${meal.fat}g",
                                style = MonoTypography.small,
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

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }

    if (showConfirmSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showConfirmSheet = false },
            sheetState = sheetState,
            containerColor = StayHealthyColors.SurfaceContainerLowest,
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
                            onShowMessage("Đã lưu '${saved.mealName}' (${formatKcal(saved.calories)} kcal).")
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
            style = MaterialTheme.typography.headlineSmall,
        )

        OutlinedTextField(
            value = mealName,
            onValueChange = {
                mealName = it
                errorMessage = null
            },
            label = { Text("Tên món ăn") },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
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
                shape = RoundedCornerShape(12.dp),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
                value = carbsText,
                onValueChange = { carbsText = it.filter(Char::isDigit) },
                label = { Text("Carbs (g)") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
                value = fatText,
                onValueChange = { fatText = it.filter(Char::isDigit) },
                label = { Text("Fat (g)") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f),
            )
        }

        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Tổng Calo (P×4 + C×4 + F×9)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "${formatKcal(liveCalories)} kcal",
                    style = MonoTypography.medium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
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
                shape = CircleShape,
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
                shape = CircleShape,
                modifier = Modifier.weight(1f),
            ) {
                Text("Xác nhận lưu")
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}

private fun copyTextToClipboard(context: Context, label: String, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
}
