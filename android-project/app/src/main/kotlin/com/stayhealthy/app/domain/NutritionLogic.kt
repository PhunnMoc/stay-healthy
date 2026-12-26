package com.stayhealthy.app.domain

import com.stayhealthy.app.model.DEFAULT_TIMEZONE
import com.stayhealthy.app.model.DailySummary
import com.stayhealthy.app.model.MealLog
import com.stayhealthy.app.model.UserProfile
import com.stayhealthy.shared.MacroParser
import com.stayhealthy.shared.MealMacroInput
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

object DateTimeUtils {
    private val ISO_DATE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE

    fun resolveZoneId(timezone: String?): ZoneId =
        runCatching {
            val tz = timezone?.trim().orEmpty()
            if (tz.isEmpty()) ZoneId.of(DEFAULT_TIMEZONE) else ZoneId.of(tz)
        }.getOrElse {
            ZoneId.of(DEFAULT_TIMEZONE)
        }

    fun localDateForEpochMillis(epochMillis: Long, timezone: String? = DEFAULT_TIMEZONE): LocalDate =
        Instant.ofEpochMilli(epochMillis).atZone(resolveZoneId(timezone)).toLocalDate()

    fun isoDateForEpochMillis(epochMillis: Long, timezone: String? = DEFAULT_TIMEZONE): String =
        localDateForEpochMillis(epochMillis, timezone).format(ISO_DATE_FORMATTER)

    fun formatIsoDate(date: LocalDate): String = date.format(ISO_DATE_FORMATTER)

    fun parseIsoDateOrNull(isoDate: String): LocalDate? =
        runCatching { LocalDate.parse(isoDate, ISO_DATE_FORMATTER) }.getOrNull()
}

data class CalorieBudgetState(
    val targetCalories: Int,
    val consumedCalories: Int,
    val remainingCalories: Int,
    val overBudgetCalories: Int,
    val isOverBudget: Boolean,
    val proteinConsumed: Int,
    val proteinTarget: Int,
    val proteinProgressFraction: Float,
    val proteinPercent: Int,
    val totalCarbs: Int,
    val totalFat: Int,
)

object NutritionCalculator {
    fun validateMealInput(input: MealMacroInput): ValidationResult {
        if (input.mealName.trim().isEmpty()) {
            return ValidationResult.error("Vui lòng nhập tên món ăn.")
        }
        if (input.protein < 0 || input.carbs < 0 || input.fat < 0) {
            return ValidationResult.error("Protein, Carbs và Fat không được là số âm.")
        }
        return ValidationResult.ok()
    }

    fun normalizeMealInput(input: MealMacroInput): MealMacroInput {
        val protein = input.protein.coerceAtLeast(0)
        val carbs = input.carbs.coerceAtLeast(0)
        val fat = input.fat.coerceAtLeast(0)
        return MealMacroInput(
            mealName = input.mealName.trim(),
            protein = protein,
            carbs = carbs,
            fat = fat,
            calories = MacroParser.calculateCalories(protein, carbs, fat),
        )
    }

    fun calculateCalorieBudget(summary: DailySummary?, profile: UserProfile): CalorieBudgetState {
        val targetCalories = profile.dailyCalorieTarget.coerceAtLeast(0)
        val consumedCalories = (summary?.totalCalories ?: 0).coerceAtLeast(0)
        val diff = targetCalories - consumedCalories
        val isOverBudget = diff < 0
        val remainingCalories = if (isOverBudget) 0 else diff
        val overBudgetCalories = if (isOverBudget) -diff else 0

        val proteinTarget = profile.dailyProteinTarget.coerceAtLeast(0)
        val proteinConsumed = (summary?.totalProtein ?: 0).coerceAtLeast(0)
        val proteinFraction = if (proteinTarget > 0) {
            (proteinConsumed.toFloat() / proteinTarget.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
        val proteinPercent = if (proteinTarget > 0) {
            ((proteinConsumed * 100.0) / proteinTarget).toInt()
        } else {
            0
        }

        return CalorieBudgetState(
            targetCalories = targetCalories,
            consumedCalories = consumedCalories,
            remainingCalories = remainingCalories,
            overBudgetCalories = overBudgetCalories,
            isOverBudget = isOverBudget,
            proteinConsumed = proteinConsumed,
            proteinTarget = proteinTarget,
            proteinProgressFraction = proteinFraction,
            proteinPercent = proteinPercent,
            totalCarbs = (summary?.totalCarbs ?: 0).coerceAtLeast(0),
            totalFat = (summary?.totalFat ?: 0).coerceAtLeast(0),
        )
    }

    fun addMealToSummary(
        existing: DailySummary?,
        profile: UserProfile,
        isoDate: String,
        meal: MealMacroInput,
        updatedAt: Long,
    ): DailySummary {
        val normalized = normalizeMealInput(meal)
        val base = existing ?: DailySummary(
            userId = profile.userId,
            groupId = profile.groupId,
            date = isoDate,
            calorieTarget = profile.dailyCalorieTarget,
            proteinTarget = profile.dailyProteinTarget,
            updatedAt = updatedAt,
        )
        return base.copy(
            groupId = profile.groupId,
            totalCalories = (base.totalCalories + normalized.calories).coerceAtLeast(0),
            totalProtein = (base.totalProtein + normalized.protein).coerceAtLeast(0),
            totalCarbs = (base.totalCarbs + normalized.carbs).coerceAtLeast(0),
            totalFat = (base.totalFat + normalized.fat).coerceAtLeast(0),
            calorieTarget = profile.dailyCalorieTarget,
            proteinTarget = profile.dailyProteinTarget,
            updatedAt = updatedAt,
        )
    }

    fun subtractMealFromSummary(
        existing: DailySummary,
        meal: MealLog,
        profile: UserProfile,
        updatedAt: Long,
    ): DailySummary = existing.copy(
        groupId = profile.groupId,
        totalCalories = (existing.totalCalories - meal.calories).coerceAtLeast(0),
        totalProtein = (existing.totalProtein - meal.protein).coerceAtLeast(0),
        totalCarbs = (existing.totalCarbs - meal.carbs).coerceAtLeast(0),
        totalFat = (existing.totalFat - meal.fat).coerceAtLeast(0),
        calorieTarget = profile.dailyCalorieTarget,
        proteinTarget = profile.dailyProteinTarget,
        updatedAt = updatedAt,
    )
}
