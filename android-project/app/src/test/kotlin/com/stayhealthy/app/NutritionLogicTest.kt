package com.stayhealthy.app

import com.stayhealthy.app.domain.DateTimeUtils
import com.stayhealthy.app.domain.NutritionCalculator
import com.stayhealthy.app.model.DailySummary
import com.stayhealthy.app.model.MealLog
import com.stayhealthy.app.model.UserProfile
import com.stayhealthy.shared.MealMacroInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class NutritionLogicTest {
    private val sampleProfile = UserProfile(
        userId = "u1",
        displayName = "Minh",
        groupId = "g1",
        dailyCalorieTarget = 2000,
        dailyProteinTarget = 140,
        weeklyWorkoutTarget = 4,
        timezone = "Asia/Ho_Chi_Minh",
    )

    @Test
    fun calculatesRemainingCalorieBudgetAndProteinProgress() {
        val summary = DailySummary(
            userId = "u1",
            groupId = "g1",
            date = "2026-12-26",
            totalCalories = 1350,
            totalProtein = 70,
            totalCarbs = 150,
            totalFat = 40,
        )

        val budget = NutritionCalculator.calculateCalorieBudget(summary, sampleProfile)
        assertFalse(budget.isOverBudget)
        assertEquals(650, budget.remainingCalories)
        assertEquals(0, budget.overBudgetCalories)
        assertEquals(50, budget.proteinPercent)
        assertEquals(0.5f, budget.proteinProgressFraction, 0.001f)
    }

    @Test
    fun reportsOverBudgetInsteadOfNegativeRemainingCalories() {
        val summary = DailySummary(
            userId = "u1",
            groupId = "g1",
            date = "2026-12-26",
            totalCalories = 2350,
            totalProtein = 160,
            totalCarbs = 240,
            totalFat = 80,
        )

        val budget = NutritionCalculator.calculateCalorieBudget(summary, sampleProfile)
        assertTrue(budget.isOverBudget)
        assertEquals(0, budget.remainingCalories)
        assertEquals(350, budget.overBudgetCalories)
        assertEquals(1f, budget.proteinProgressFraction, 0.001f)
        assertEquals(114, budget.proteinPercent)
    }

    @Test
    fun formatsDateUsingAsiaHoChiMinhTimezoneAcrossUtcMidnight() {
        // 2026-12-25T18:30:00Z is already 2026-12-26 01:30 in Asia/Ho_Chi_Minh (UTC+7)
        val epochMillis = Instant.parse("2026-12-25T18:30:00Z").toEpochMilli()
        assertEquals("2026-12-26", DateTimeUtils.isoDateForEpochMillis(epochMillis, "Asia/Ho_Chi_Minh"))
        assertEquals("2026-12-25", DateTimeUtils.isoDateForEpochMillis(epochMillis, "UTC"))
    }

    @Test
    fun addsAndSubtractsMealWithoutNegativeValues() {
        val added = NutritionCalculator.addMealToSummary(
            existing = null,
            profile = sampleProfile,
            isoDate = "2026-12-26",
            meal = MealMacroInput("Cơm gà", protein = 40, carbs = 60, fat = 10),
            updatedAt = 1000L,
        )
        assertEquals(490, added.totalCalories)
        assertEquals(40, added.totalProtein)

        val largerMeal = MealLog(
            mealId = "m1",
            userId = "u1",
            groupId = "g1",
            date = "2026-12-26",
            mealName = "Bữa lớn",
            protein = 100,
            carbs = 200,
            fat = 50,
            calories = 1650,
            createdAt = 1000L,
        )
        val afterDelete = NutritionCalculator.subtractMealFromSummary(added, largerMeal, sampleProfile, 2000L)
        assertEquals(0, afterDelete.totalCalories)
        assertEquals(0, afterDelete.totalProtein)
        assertEquals(0, afterDelete.totalCarbs)
        assertEquals(0, afterDelete.totalFat)
    }
}
