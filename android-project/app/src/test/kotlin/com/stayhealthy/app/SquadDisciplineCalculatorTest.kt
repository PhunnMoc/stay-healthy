package com.stayhealthy.app

import com.stayhealthy.app.domain.InviteCodeGenerator
import com.stayhealthy.app.domain.SquadDisciplineCalculator
import com.stayhealthy.app.model.DailySummary
import com.stayhealthy.app.model.UserProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import kotlin.random.Random

class SquadDisciplineCalculatorTest {
    @Test
    fun generatesValidSixCharInviteCodeWithoutAmbiguousChars() {
        val random = Random(42)
        repeat(50) {
            val code = InviteCodeGenerator.generate(random)
            assertEquals(6, code.length)
            assertTrue(InviteCodeGenerator.isValidFormat(code))
            assertFalse(code.contains('O'))
            assertFalse(code.contains('0'))
            assertFalse(code.contains('I'))
            assertFalse(code.contains('1'))
        }
    }

    @Test
    fun computesMondayToSundayWeekRange() {
        // Saturday 2026-12-26 -> Monday 2026-12-21 to Sunday 2026-12-27
        val (start, end) = SquadDisciplineCalculator.weekRange(LocalDate.of(2026, 12, 26))
        assertEquals(LocalDate.of(2026, 12, 21), start)
        assertEquals(LocalDate.of(2026, 12, 27), end)

        // Sunday 2026-12-27 stays in the same week
        val (sunStart, sunEnd) = SquadDisciplineCalculator.weekRange(LocalDate.of(2026, 12, 27))
        assertEquals(LocalDate.of(2026, 12, 21), sunStart)
        assertEquals(LocalDate.of(2026, 12, 27), sunEnd)
    }

    @Test
    fun calculatesWeeklyStreakAndPercentagesIncludingZeroAndOverTarget() {
        val today = LocalDate.of(2026, 12, 26) // Week starts 2026-12-21
        val user = UserProfile(
            userId = "u1",
            displayName = "Linh",
            groupId = "g1",
            dailyCalorieTarget = 1800,
            dailyProteinTarget = 120,
            weeklyWorkoutTarget = 3,
        )

        val summaries = listOf(
            // Current week (2026-12-21..2026-12-27): 3 workouts + over-target nutrition today
            DailySummary("u1", "g1", "2026-12-22", workoutsCompleted = 1),
            DailySummary("u1", "g1", "2026-12-24", workoutsCompleted = 1),
            DailySummary("u1", "g1", "2026-12-26", totalCalories = 2160, totalProtein = 150, workoutsCompleted = 1),
            // Last week (2026-12-14..2026-12-20): 3 workouts
            DailySummary("u1", "g1", "2026-12-15", workoutsCompleted = 2),
            DailySummary("u1", "g1", "2026-12-18", workoutsCompleted = 1),
            // Two weeks ago (2026-12-07..2026-12-13): only 2 workouts (breaks streak)
            DailySummary("u1", "g1", "2026-12-09", workoutsCompleted = 2),
            // Three weeks ago: 3 workouts (should not be counted after gap)
            DailySummary("u1", "g1", "2026-12-02", workoutsCompleted = 3),
        )

        val stats = SquadDisciplineCalculator.calculateMemberStats(user, summaries, today)
        assertEquals(3, stats.workoutsThisWeek)
        assertEquals(100, stats.workoutProgressPercent)
        assertEquals(2, stats.weeklyStreak)
        assertEquals(120, stats.calorieAdherencePercent) // 2160 / 1800 = 120%
        assertEquals(125, stats.proteinAdherencePercent) // 150 / 120 = 125%
    }

    @Test
    fun preservesPriorStreakMidWeekAndHandlesZeroLogsSafely() {
        val today = LocalDate.of(2026, 12, 23) // Wednesday of 2026-12-21 week
        val user = UserProfile(
            userId = "u2",
            displayName = "Nam",
            groupId = "g1",
            dailyCalorieTarget = 2000,
            dailyProteinTarget = 140,
            weeklyWorkoutTarget = 4,
        )

        // Zero logs this week, 4 workouts last week
        val summaries = listOf(
            DailySummary("u2", "g1", "2026-12-15", workoutsCompleted = 2),
            DailySummary("u2", "g1", "2026-12-19", workoutsCompleted = 2),
        )

        val stats = SquadDisciplineCalculator.calculateMemberStats(user, summaries, today)
        assertEquals(0, stats.workoutsThisWeek)
        assertEquals(0, stats.workoutProgressPercent)
        assertEquals(1, stats.weeklyStreak)
        assertEquals(0, stats.calorieAdherencePercent)
        assertEquals(0, stats.proteinAdherencePercent)

        // Member with completely empty summaries and zero targets does not divide by zero
        val zeroTargetUser = user.copy(dailyCalorieTarget = 0, dailyProteinTarget = 0, weeklyWorkoutTarget = 0)
        val zeroStats = SquadDisciplineCalculator.calculateMemberStats(zeroTargetUser, emptyList(), today)
        assertEquals(0, zeroStats.workoutProgressPercent)
        assertEquals(0, zeroStats.calorieAdherencePercent)
        assertEquals(0, zeroStats.proteinAdherencePercent)
    }
}
