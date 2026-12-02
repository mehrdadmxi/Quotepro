package com.example.core.util

/**
 * نتیجه ارزیابی قدرت رمز عبور بر اساس قواعد امنیتی QuotePro.
 */
data class PasswordStrengthEvaluation(
    val hasMinLength: Boolean,
    val hasUppercase: Boolean,
    val hasLowercase: Boolean,
    val hasDigit: Boolean,
    val hasSpecialChar: Boolean,
    val hasNoWhitespace: Boolean
) {
    val metCriteriaCount: Int
        get() = listOf(
            hasMinLength,
            hasUppercase,
            hasLowercase,
            hasDigit,
            hasSpecialChar
        ).count { it }

    val isStrong: Boolean
        get() = hasMinLength &&
            hasUppercase &&
            hasLowercase &&
            hasDigit &&
            hasSpecialChar &&
            hasNoWhitespace

    val strengthLabelFa: String
        get() = when {
            !hasNoWhitespace -> "نامعتبر (دارای فاصله)"
            metCriteriaCount <= 2 -> "ضعیف"
            metCriteriaCount <= 4 -> "متوسط"
            else -> "قوی"
        }

    val firstErrorFa: String?
        get() = when {
            !hasNoWhitespace -> "رمز عبور نباید شامل فاصله خالی باشد."
            !hasMinLength -> "رمز عبور باید حداقل ۸ کاراکتر باشد."
            !hasUppercase -> "رمز عبور باید حداقل یک حرف بزرگ انگلیسی (A-Z) داشته باشد."
            !hasLowercase -> "رمز عبور باید حداقل یک حرف کوچک انگلیسی (a-z) داشته باشد."
            !hasDigit -> "رمز عبور باید حداقل یک عدد (0-9) داشته باشد."
            !hasSpecialChar -> "رمز عبور باید حداقل یک کاراکتر خاص (مثل @ # $ ! %) داشته باشد."
            else -> null
        }
}

/**
 * اعتبارسنجی رمز عبور قوی جهت ثبت‌نام و ورود کاربران در QuotePro.
 */
object PasswordStrengthValidator {
    const val MIN_PASSWORD_LENGTH = 8

    fun evaluate(password: String): PasswordStrengthEvaluation {
        val hasMinLength = password.length >= MIN_PASSWORD_LENGTH
        val hasUppercase = password.any { it in 'A'..'Z' }
        val hasLowercase = password.any { it in 'a'..'z' }
        val hasDigit = password.any { it in '0'..'9' }
        val hasSpecialChar = password.any { ch ->
            !ch.isWhitespace() &&
                ch !in 'A'..'Z' &&
                ch !in 'a'..'z' &&
                ch !in '0'..'9'
        }
        val hasNoWhitespace = password.none { it.isWhitespace() }

        return PasswordStrengthEvaluation(
            hasMinLength = hasMinLength,
            hasUppercase = hasUppercase,
            hasLowercase = hasLowercase,
            hasDigit = hasDigit,
            hasSpecialChar = hasSpecialChar,
            hasNoWhitespace = hasNoWhitespace
        )
    }

    fun validate(password: String): Result<Unit> {
        if (password.isEmpty()) {
            return Result.failure(IllegalArgumentException("لطفاً رمز عبور را وارد کنید."))
        }
        val eval = evaluate(password)
        val err = eval.firstErrorFa
        return if (err != null) {
            Result.failure(IllegalArgumentException(err))
        } else {
            Result.success(Unit)
        }
    }
}
