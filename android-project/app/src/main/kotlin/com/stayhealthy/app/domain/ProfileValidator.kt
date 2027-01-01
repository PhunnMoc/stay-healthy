package com.stayhealthy.app.domain

import com.stayhealthy.app.model.DEFAULT_TIMEZONE
import java.time.ZoneId

data class ValidationResult(
    val isValid: Boolean,
    val errorMessage: String? = null,
) {
    companion object {
        fun ok(): ValidationResult = ValidationResult(isValid = true)
        fun error(message: String): ValidationResult = ValidationResult(isValid = false, errorMessage = message)
    }
}

data class ProfileInput(
    val displayName: String,
    val dailyCalorieTarget: Int,
    val dailyProteinTarget: Int,
    val weeklyWorkoutTarget: Int,
    val timezone: String = DEFAULT_TIMEZONE,
)

object ProfileValidator {
    private val EMAIL_REGEX = Regex("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")
    const val MIN_PASSWORD_LENGTH = 6
    const val MIN_WEEKLY_WORKOUT_TARGET = 1
    const val MAX_WEEKLY_WORKOUT_TARGET = 14

    fun validateAuthInput(email: String, password: String): ValidationResult {
        val trimmedEmail = email.trim()
        if (trimmedEmail.isEmpty()) {
            return ValidationResult.error("Vui lòng nhập email.")
        }
        if (!EMAIL_REGEX.matches(trimmedEmail)) {
            return ValidationResult.error("Email không đúng định dạng.")
        }
        if (password.length < MIN_PASSWORD_LENGTH) {
            return ValidationResult.error("Mật khẩu phải có ít nhất $MIN_PASSWORD_LENGTH ký tự.")
        }
        return ValidationResult.ok()
    }

    fun validateProfile(input: ProfileInput): ValidationResult {
        if (input.displayName.trim().isEmpty()) {
            return ValidationResult.error("Vui lòng nhập tên hiển thị.")
        }
        if (input.dailyCalorieTarget <= 0) {
            return ValidationResult.error("Mục tiêu Calo ngày phải lớn hơn 0.")
        }
        if (input.dailyProteinTarget <= 0) {
            return ValidationResult.error("Mục tiêu Protein ngày phải lớn hơn 0.")
        }
        if (input.weeklyWorkoutTarget !in MIN_WEEKLY_WORKOUT_TARGET..MAX_WEEKLY_WORKOUT_TARGET) {
            return ValidationResult.error(
                "Mục tiêu buổi tập/tuần phải từ $MIN_WEEKLY_WORKOUT_TARGET đến $MAX_WEEKLY_WORKOUT_TARGET.",
            )
        }
        val tz = input.timezone.trim()
        if (tz.isEmpty() || !isValidTimezone(tz)) {
            return ValidationResult.error("Múi giờ không hợp lệ (ví dụ: $DEFAULT_TIMEZONE).")
        }
        return ValidationResult.ok()
    }

    fun isValidTimezone(timezone: String): Boolean =
        runCatching { ZoneId.of(timezone) }.isSuccess

    fun mapAuthErrorCodeToVietnamese(errorCode: String?, rawMessage: String?): String {
        val normalizedMessage = rawMessage.orEmpty().lowercase()
        if (normalizedMessage.contains("network") || normalizedMessage.contains("timeout") || normalizedMessage.contains("unable to resolve host")) {
            return "Không có kết nối mạng. Vui lòng kiểm tra internet và thử lại."
        }
        return when (errorCode) {
            "ERROR_INVALID_EMAIL" -> "Email không đúng định dạng."
            "ERROR_WEAK_PASSWORD" -> "Mật khẩu quá yếu (cần ít nhất 6 ký tự)."
            "ERROR_EMAIL_ALREADY_IN_USE" -> "Email này đã được đăng ký."
            "ERROR_USER_NOT_FOUND", "ERROR_WRONG_PASSWORD", "ERROR_INVALID_CREDENTIAL" ->
                "Email hoặc mật khẩu không chính xác."
            "ERROR_TOO_MANY_REQUESTS" -> "Bạn thử quá nhiều lần. Vui lòng đợi một lát rồi thử lại."
            "ERROR_USER_DISABLED" -> "Tài khoản này đã bị vô hiệu hóa."
            else -> "Đăng nhập/Đăng ký thất bại: ${rawMessage ?: "Lỗi không xác định"}"
        }
    }
}
