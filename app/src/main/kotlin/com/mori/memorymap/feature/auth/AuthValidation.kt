package com.mori.memorymap.feature.auth

/** Field-level problems; screens map them to strings. */
enum class FieldError { Required, InvalidEmail, PasswordTooShort, PasswordTooLong, PasswordMismatch }

/**
 * Pure form rules. Names and emails are trimmed for checking and sending; passwords are checked exactly as typed.
 * New passwords use a length range measured in Unicode code points. Existing passwords still sign in as typed.
 */
object AuthValidation {
    const val MIN_PASSWORD_LENGTH = 15
    const val MAX_PASSWORD_LENGTH = 128

    // Deliberately permissive (local@domain.tld, no spaces); the provider remains the authority.
    private val emailPattern = Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")

    fun normalizedEmail(raw: CharSequence): String = raw.toString().trim()

    fun email(raw: CharSequence): FieldError? {
        val value = normalizedEmail(raw)
        return when {
            value.isEmpty() -> FieldError.Required
            !emailPattern.matches(value) -> FieldError.InvalidEmail
            else -> null
        }
    }

    fun name(raw: CharSequence): FieldError? = if (raw.isBlank()) FieldError.Required else null

    fun newPassword(password: CharSequence): FieldError? {
        val length = Character.codePointCount(password, 0, password.length)
        return when (length) {
            0 -> FieldError.Required
            in 1 until MIN_PASSWORD_LENGTH -> FieldError.PasswordTooShort
            in MIN_PASSWORD_LENGTH..MAX_PASSWORD_LENGTH -> null
            else -> FieldError.PasswordTooLong
        }
    }

    fun confirmation(password: CharSequence, confirmation: CharSequence): FieldError? = when {
        confirmation.isEmpty() -> FieldError.Required
        !password.contentEquals(confirmation) -> FieldError.PasswordMismatch
        else -> null
    }

    fun existingPassword(password: CharSequence): FieldError? = if (password.isEmpty()) FieldError.Required else null
}
