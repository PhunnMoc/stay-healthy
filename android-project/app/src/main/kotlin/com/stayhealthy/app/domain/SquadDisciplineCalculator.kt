package com.stayhealthy.app.domain

import com.stayhealthy.app.model.DEFAULT_TIMEZONE
import com.stayhealthy.app.model.DailySummary
import com.stayhealthy.app.model.UserProfile
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import kotlin.math.roundToInt
import kotlin.random.Random

object InviteCodeGenerator {
    // Excludes ambiguous characters O, 0, I, 1
    const val ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    const val CODE_LENGTH = 6

    fun generate(random: Random = Random.Default): String = buildString(CODE_LENGTH) {
        repeat(CODE_LENGTH) {
            append(ALPHABET[random.nextInt(ALPHABET.length)])
        }
    }

    fun normalize(raw: String): String = raw.trim().uppercase()

    fun isValidFormat(code: String): Boolean {
        val normalized = normalize(code)
        return normalized.length == CODE_LENGTH && normalized.all { it in ALPHABET }
    }
}

data class MemberDisciplineStats(
    val userId: String,
    val displayName: String,
    val workoutsThisWeek: Int,
    val weeklyWorkoutTarget: Int,
    val workoutProgressPercent: Int,
    val weeklyStreak: Int,
    val todayCalories: Int,
    val dailyCalorieTarget: Int,
    val calorieAdherencePercent: Int,
    val todayProtein: Int,
    val dailyProteinTarget: Int,
    val proteinAdherencePercent: Int,
)

object SquadDisciplineCalculator {
    fun weekStartMonday(date: LocalDate): LocalDate =
        date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

    fun weekRange(date: LocalDate): Pair<LocalDate, LocalDate> {
        val monday = weekStartMonday(date)
        return monday to monday.plusDays(6)
    }

    fun todayInTimezone(
        nowMillis: Long = System.currentTimeMillis(),
        timezone: String = DEFAULT_TIMEZONE,
    ): LocalDate = DateTimeUtils.localDateForEpochMillis(nowMillis, timezone)

    fun calculatePercent(actual: Int, target: Int): Int {
        if (actual <= 0 || target <= 0) return 0
        return ((actual.toDouble() / target.toDouble()) * 100.0).roundToInt()
    }

    fun calculateMemberStats(
        profile: UserProfile,
        memberSummaries: List<DailySummary>,
        today: LocalDate,
    ): MemberDisciplineStats {
        val currentWeekMonday = weekStartMonday(today)
        val currentWeekSunday = currentWeekMonday.plusDays(6)
        val todayIso = DateTimeUtils.formatIsoDate(today)

        val workoutsByWeekStart = mutableMapOf<LocalDate, Int>()
        var todaySummary: DailySummary? = null

        for (summary in memberSummaries) {
            if (summary.date == todayIso) {
                todaySummary = summary
            }
            val summaryDate = DateTimeUtils.parseIsoDateOrNull(summary.date) ?: continue
            if (summaryDate.isAfter(currentWeekSunday)) continue
            val monday = weekStartMonday(summaryDate)
            workoutsByWeekStart[monday] = (workoutsByWeekStart[monday] ?: 0) +
                summary.workoutsCompleted.coerceAtLeast(0)
        }

        val workoutsThisWeek = workoutsByWeekStart[currentWeekMonday] ?: 0
        val weeklyTarget = profile.weeklyWorkoutTarget.coerceAtLeast(1)
        val workoutProgressPercent = calculatePercent(workoutsThisWeek, weeklyTarget)

        val weeklyStreak = calculateWeeklyStreak(
            workoutsByWeekStart = workoutsByWeekStart,
            currentWeekMonday = currentWeekMonday,
            weeklyTarget = weeklyTarget,
        )

        val todayCalories = (todaySummary?.totalCalories ?: 0).coerceAtLeast(0)
        val todayProtein = (todaySummary?.totalProtein ?: 0).coerceAtLeast(0)
        val calorieTarget = profile.dailyCalorieTarget.coerceAtLeast(0)
        val proteinTarget = profile.dailyProteinTarget.coerceAtLeast(0)

        return MemberDisciplineStats(
            userId = profile.userId,
            displayName = profile.displayName,
            workoutsThisWeek = workoutsThisWeek,
            weeklyWorkoutTarget = weeklyTarget,
            workoutProgressPercent = workoutProgressPercent,
            weeklyStreak = weeklyStreak,
            todayCalories = todayCalories,
            dailyCalorieTarget = calorieTarget,
            calorieAdherencePercent = calculatePercent(todayCalories, calorieTarget),
            todayProtein = todayProtein,
            dailyProteinTarget = proteinTarget,
            proteinAdherencePercent = calculatePercent(todayProtein, proteinTarget),
        )
    }

    fun calculateWeeklyStreak(
        workoutsByWeekStart: Map<LocalDate, Int>,
        currentWeekMonday: LocalDate,
        weeklyTarget: Int,
    ): Int {
        if (weeklyTarget <= 0) return 0
        var streak = 0
        val currentWeekHit = (workoutsByWeekStart[currentWeekMonday] ?: 0) >= weeklyTarget
        var cursorWeek = if (currentWeekHit) {
            streak = 1
            currentWeekMonday.minusWeeks(1)
        } else {
            // If current week is still in progress and target not hit yet, preserve prior consecutive streak.
            currentWeekMonday.minusWeeks(1)
        }

        while ((workoutsByWeekStart[cursorWeek] ?: 0) >= weeklyTarget) {
            streak += 1
            cursorWeek = cursorWeek.minusWeeks(1)
        }
        return streak
    }

    fun rankMembers(stats: List<MemberDisciplineStats>): List<MemberDisciplineStats> =
        stats.sortedWith(
            compareByDescending<MemberDisciplineStats> { it.weeklyStreak }
                .thenByDescending { it.workoutProgressPercent }
                .thenByDescending { it.proteinAdherencePercent }
                .thenBy { it.displayName.lowercase() },
        )
}
