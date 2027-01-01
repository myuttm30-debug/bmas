package com.example.util

/**
 * Input validation helpers for Username + Password + Role authentication,
 * Customer registration, and Admin-verified password reset requests.
 * Mirrors Trusted Backend validation rules (`functions/src/validation.js`).
 */
object PhoneAuthValidator {

    enum class LoginRole(val apiValue: String, val labelBn: String) {
        ADMIN("ADMIN", "Admin"),
        CUSTOMER("CUSTOMER", "Customer")
    }

    private val USERNAME_REGEX = Regex("^[a-z0-9][a-z0-9_.-]{2,31}$")

    private val WEAK_PASSWORDS = setOf(
        "12345678",
        "123456789",
        "password",
        "password1",
        "qwerty12",
        "admin123"
    )

    fun normalizeUsername(raw: String): String {
        return raw.trim().lowercase()
    }

    fun validateUsername(raw: String): Result<String> {
        val normalized = normalizeUsername(raw)
        if (!USERNAME_REGEX.matches(normalized)) {
            return Result.failure(
                IllegalArgumentException(
                    "ইউজারনেম ৩ থেকে ৩২ অক্ষরের হতে হবে এবং শুধু ছোট হাতের ইংরেজি অক্ষর, সংখ্যা, '.', '_' বা '-' ব্যবহার করা যাবে।"
                )
            )
        }
        return Result.success(normalized)
    }

    /**
     * Kept solely for non-auth member contact profile fields and Direct SMS utilities.
     */
    fun normalizePhone(raw: String): String {
        return PhoneAndInputValidator.normalizeBangladeshPhone(raw)
    }

    fun validateBangladeshPhone(raw: String): Result<String> {
        val normalized = normalizePhone(raw)
        if (normalized.isEmpty()) {
            return Result.failure(
                IllegalArgumentException(
                    "সঠিক ১১ সংখ্যার বাংলাদেশি মোবাইল নম্বর লিখুন (যেমন: 017XXXXXXXX বা +88017XXXXXXXX)।"
                )
            )
        }
        return Result.success(normalized)
    }

    fun validateCustomerPassword(password: String): Result<String> {
        if (password.length < 6 || password.length > 72) {
            return Result.failure(
                IllegalArgumentException("পাসওয়ার্ড কমপক্ষে ৬ থেকে ৭২ অক্ষরের মধ্যে হতে হবে।")
            )
        }
        if (password.any { it.isWhitespace() }) {
            return Result.failure(
                IllegalArgumentException("পাসওয়ার্ডে ফাঁকা স্থান (Space) রাখা যাবে না।")
            )
        }
        return Result.success(password)
    }

    fun validateInitialPassword(password: String): Result<String> {
        if (password.length < 6 || password.length > 72) {
            return Result.failure(
                IllegalArgumentException("প্রাথমিক বা অস্থায়ী পাসওয়ার্ড কমপক্ষে ৬ থেকে ৭২ অক্ষরের মধ্যে হতে হবে।")
            )
        }
        if (password.any { it.isWhitespace() }) {
            return Result.failure(
                IllegalArgumentException("পাসওয়ার্ডে ফাঁকা স্থান (Space) রাখা যাবে না।")
            )
        }
        return Result.success(password)
    }

    fun validateStrongPassword(
        newPassword: String,
        confirmPassword: String,
        identifier: String = "",
        currentPassword: String = ""
    ): Result<String> {
        if (newPassword.length < 8 || newPassword.length > 72) {
            return Result.failure(
                IllegalArgumentException("নতুন পাসওয়ার্ড কমপক্ষে ৮ অক্ষরের (সর্বোচ্চ ৭২) হতে হবে।")
            )
        }
        if (newPassword.any { it.isWhitespace() }) {
            return Result.failure(
                IllegalArgumentException("পাসওয়ার্ডে ফাঁকা স্থান (Space) রাখা যাবে না।")
            )
        }
        val hasUpper = newPassword.any { it in 'A'..'Z' }
        val hasLower = newPassword.any { it in 'a'..'z' }
        val hasDigit = newPassword.any { it in '0'..'9' }
        if (!hasUpper || !hasLower || !hasDigit) {
            return Result.failure(
                IllegalArgumentException(
                    "নিরাপদ পাসওয়ার্ডে কমপক্ষে একটি বড় হাতের অক্ষর (A-Z), একটি ছোট হাতের অক্ষর (a-z) এবং একটি সংখ্যা (0-9) থাকতে হবে।"
                )
            )
        }
        if (currentPassword.isNotEmpty() && newPassword == currentPassword) {
            return Result.failure(
                IllegalArgumentException("নতুন পাসওয়ার্ড অবশ্যই বর্তমান পাসওয়ার্ড থেকে ভিন্ন হতে হবে।")
            )
        }
        val lower = newPassword.lowercase()
        val normId = identifier.trim().lowercase()
        if (lower in WEAK_PASSWORDS || (normId.isNotBlank() && lower == normId)) {
            return Result.failure(
                IllegalArgumentException("সহজ বা অনুমানযোগ্য পাসওয়ার্ড ব্যবহার করা যাবে না। আরও শক্তিশালী পাসওয়ার্ড দিন।")
            )
        }
        if (newPassword != confirmPassword) {
            return Result.failure(
                IllegalArgumentException("নতুন পাসওয়ার্ড ও নিশ্চিতকরণ পাসওয়ার্ড মেলেনি।")
            )
        }
        return Result.success(newPassword)
    }

    fun validateCustomerRegistration(
        fullName: String,
        username: String,
        address: String,
        password: String,
        confirmPassword: String
    ): Result<String> {
        val cleanName = fullName.trim()
        val cleanAddress = address.trim()
        if (cleanName.length !in 2..100 || PhoneAndInputValidator.containsUnsafeMarkup(cleanName)) {
            return Result.failure(
                IllegalArgumentException("অনুগ্রহ করে আপনার সম্পূর্ণ নাম (কমপক্ষে ২ অক্ষর) লিখুন।")
            )
        }
        val validUsername = validateUsername(username)
            .getOrElse { return Result.failure(it) }
        if (cleanAddress.length !in 3..250 || PhoneAndInputValidator.containsUnsafeMarkup(cleanAddress)) {
            return Result.failure(
                IllegalArgumentException("অনুগ্রহ করে আপনার সম্পূর্ণ ঠিকানা লিখুন।")
            )
        }
        validateCustomerPassword(password)
            .getOrElse { return Result.failure(it) }
        if (password != confirmPassword) {
            return Result.failure(
                IllegalArgumentException("পাসওয়ার্ড এবং Confirm Password এক নয়।")
            )
        }
        return Result.success(validUsername)
    }

    fun validatePasswordResetRequest(
        fullName: String,
        username: String,
        identityNote: String = ""
    ): Result<String> {
        val cleanName = fullName.trim()
        if (cleanName.length !in 2..100 || PhoneAndInputValidator.containsUnsafeMarkup(cleanName)) {
            return Result.failure(
                IllegalArgumentException("পরিচয় যাচাইয়ের জন্য আপনার সম্পূর্ণ নাম লিখুন।")
            )
        }
        val validUsername = validateUsername(username)
            .getOrElse { return Result.failure(it) }
        if (PhoneAndInputValidator.containsUnsafeMarkup(identityNote)) {
            return Result.failure(
                IllegalArgumentException("অনুগ্রহ করে কেবল বৈধ সাধারণ লেখা ব্যবহার করুন।")
            )
        }
        return Result.success(validUsername)
    }
}
