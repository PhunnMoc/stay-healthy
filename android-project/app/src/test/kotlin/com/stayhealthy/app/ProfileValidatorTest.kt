package com.stayhealthy.app

import com.stayhealthy.app.domain.ProfileInput
import com.stayhealthy.app.domain.ProfileValidator
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfileValidatorTest {
    @Test
    fun acceptsValidProfileInput() {
        val result = ProfileValidator.validateProfile(
            ProfileInput(
                displayName = "Minh Anh",
                dailyCalorieTarget = 2100,
                dailyProteinTarget = 140,
                weeklyWorkoutTarget = 4,
                timezone = "Asia/Ho_Chi_Minh",
            ),
        )
        assertTrue(result.isValid)
    }

    @Test
    fun rejectsBlankDisplayName() {
        val result = ProfileValidator.validateProfile(
            ProfileInput(
                displayName = "   ",
                dailyCalorieTarget = 2000,
                dailyProteinTarget = 130,
                weeklyWorkoutTarget = 4,
            ),
        )
        assertFalse(result.isValid)
    }

    @Test
    fun rejectsNonPositiveCalorieAndProteinTargets() {
        assertFalse(
            ProfileValidator.validateProfile(
                ProfileInput("An", 0, 120, 4),
            ).isValid,
        )
        assertFalse(
            ProfileValidator.validateProfile(
                ProfileInput("An", 1800, -10, 4),
            ).isValid,
        )
    }

    @Test
    fun rejectsWeeklyWorkoutTargetOutOfRange() {
        assertFalse(
            ProfileValidator.validateProfile(
                ProfileInput("An", 2000, 130, 0),
            ).isValid,
        )
        assertFalse(
            ProfileValidator.validateProfile(
                ProfileInput("An", 2000, 130, 15),
            ).isValid,
        )
        assertTrue(
            ProfileValidator.validateProfile(
                ProfileInput("An", 2000, 130, 1),
            ).isValid,
        )
        assertTrue(
            ProfileValidator.validateProfile(
                ProfileInput("An", 2000, 130, 14),
            ).isValid,
        )
    }

    @Test
    fun rejectsInvalidTimezone() {
        assertFalse(
            ProfileValidator.validateProfile(
                ProfileInput("An", 2000, 130, 4, "Invalid/Zone"),
            ).isValid,
        )
    }

    @Test
    fun validatesAuthEmailAndPassword() {
        assertTrue(ProfileValidator.validateAuthInput("dev@stayhealthy.vn", "123456").isValid)
        assertFalse(ProfileValidator.validateAuthInput("not-an-email", "123456").isValid)
        assertFalse(ProfileValidator.validateAuthInput("dev@stayhealthy.vn", "12345").isValid)
    }

    @Test
    fun mapsAuthErrorsToVietnamese() {
        val networkMsg = ProfileValidator.mapAuthErrorCodeToVietnamese(null, "A network error occurred")
        assertTrue(networkMsg.contains("mạng", ignoreCase = true))

        val wrongPassMsg = ProfileValidator.mapAuthErrorCodeToVietnamese("ERROR_WRONG_PASSWORD", null)
        assertTrue(wrongPassMsg.contains("không chính xác", ignoreCase = true))
    }
}
