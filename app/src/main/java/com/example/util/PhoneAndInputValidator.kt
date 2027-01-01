package com.example.util

/**
 * Normalizes and validates Bangladesh phone numbers (+8801XXXXXXXXX),
 * email addresses, and sanitizes user comments against HTML/script injection.
 */
object PhoneAndInputValidator {

    private val BANGLA_DIGIT_MAP = mapOf(
        '০' to '0', '১' to '1', '২' to '2', '৩' to '3', '৪' to '4',
        '৫' to '5', '৬' to '6', '৭' to '7', '৮' to '8', '৯' to '9'
    )

    private val BD_E164_REGEX = Regex("^\\+8801[3-9]\\d{8}$")
    private val UNSAFE_MARKUP_REGEX = Regex(
        "(<|>|javascript:|vbscript:|data\\s*:|on\\w+\\s*=|<\\s*script|<\\s*iframe|<\\s*img)",
        RegexOption.IGNORE_CASE
    )

    fun toEnglishDigits(input: String): String {
        if (input.isEmpty()) return ""
        val sb = StringBuilder(input.length)
        for (ch in input) {
            sb.append(BANGLA_DIGIT_MAP[ch] ?: ch)
        }
        return sb.toString()
    }

    fun parseLocalizedDouble(raw: String): Double? {
        val cleaned = toEnglishDigits(raw)
            .replace(",", "")
            .replace("৳", "")
            .replace(" ", "")
            .trim()
        return if (cleaned.isEmpty()) null else cleaned.toDoubleOrNull()
    }

    fun parseLocalizedInt(raw: String): Int? {
        val cleaned = toEnglishDigits(raw)
            .replace(",", "")
            .replace(" ", "")
            .trim()
        return if (cleaned.isEmpty()) null else cleaned.toIntOrNull()
    }

    /**
     * Consistently normalizes Bangladesh mobile numbers into strict E.164 (+8801XXXXXXXXX).
     * Accepts inputs like "01836326564", "+8801836326564", "8801836326564", "008801836326564",
     * "+88001836326564", "+880+8801836326564", "01836-326 564", "০১৮৩৬৩২৬৫৬৪", or "1836326564".
     * Guarantees no duplicate country code is ever added.
     * Returns empty string if input cannot be parsed as a valid Bangladesh mobile number.
     */
    fun normalizeBangladeshPhone(raw: String): String {
        val ascii = toEnglishDigits(raw).trim()
        if (ascii.isEmpty()) return ""

        // Remove common formatting separators (spaces, hyphens, parentheses, dots)
        val cleaned = ascii.replace(Regex("[\\s\\-().]"), "")
        if (cleaned.isEmpty()) return ""

        // Allow '+' only at start or before repeated '880' prefixes; reject any non-digit/non-plus chars
        if (!cleaned.all { it.isDigit() || it == '+' }) return ""

        var digits = cleaned.replace("+", "")
        if (digits.isEmpty()) return ""

        // Handle international dialing prefix "00880..."
        if (digits.startsWith("00880")) {
            digits = digits.removePrefix("00")
        }

        // Prevent accidental duplicate country codes such as "+880+8801836326564" or "8808801836326564"
        while (digits.startsWith("880880")) {
            digits = digits.removePrefix("880")
        }

        // Handle common Bangladesh mistake of keeping leading '0' after 880 (e.g. "+88001836326564")
        if (digits.startsWith("88001") && digits.length == 14) {
            digits = "880" + digits.substring(4)
        }

        val candidate = when {
            digits.startsWith("8801") && digits.length == 13 -> "+$digits"
            digits.startsWith("01") && digits.length == 11 -> "+88$digits"
            digits.startsWith("1") && digits.length == 10 -> "+880$digits"
            else -> return ""
        }
        return if (BD_E164_REGEX.matches(candidate)) candidate else ""
    }

    fun isValidBangladeshPhone(raw: String): Boolean {
        return normalizeBangladeshPhone(raw).isNotEmpty()
    }

    /**
     * Displays a normalized Bangladesh number in readable local format (+880 17XX-XXXXXX).
     */
    fun formatBangladeshPhoneDisplay(raw: String): String {
        val norm = normalizeBangladeshPhone(raw)
        if (norm.isEmpty()) return raw.trim()
        return "${norm.substring(0, 4)} ${norm.substring(4, 8)}-${norm.substring(8)}"
    }

    /**
     * Converts any Bengali/ASCII phone input to a safe dialable string for Intent.ACTION_DIAL.
     * Prefers strict +8801XXXXXXXXX normalization for Bangladesh mobile numbers, and falls back
     * cleanly to cleaned digits/plus for valid helpline/landline numbers. Returns "" if unusable.
     */
    fun sanitizeDialablePhone(raw: String): String {
        val ascii = toEnglishDigits(raw).trim()
        if (ascii.isBlank()) return ""
        val bd = normalizeBangladeshPhone(ascii)
        if (bd.isNotEmpty()) return bd
        val stripped = ascii.replace(Regex("[\\s\\-().]"), "")
        val hasLeadingPlus = stripped.startsWith("+")
        val digitsOnly = stripped.filter { it.isDigit() }
        if (digitsOnly.length < 6 || digitsOnly.length > 16) return ""
        return if (hasLeadingPlus) "+$digitsOnly" else digitsOnly
    }

    private val SIMPLE_EMAIL_REGEX = Regex("^[A-Za-z0-9+_.%-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")

    fun normalizeEmail(raw: String): String {
        return raw.trim().lowercase()
    }

    fun isValidEmail(raw: String): Boolean {
        val norm = normalizeEmail(raw)
        return norm.length in 5..120 && SIMPLE_EMAIL_REGEX.matches(norm)
    }

    fun containsUnsafeMarkup(text: String): Boolean {
        return UNSAFE_MARKUP_REGEX.containsMatchIn(text)
    }

    /**
     * Validates and cleans a member/admin comment text.
     * Rejects empty text, overly long text (> 500 chars), and HTML/script injection payloads.
     */
    fun validateAndCleanComment(raw: String): Result<String> {
        val cleaned = raw
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .trim()
            .replace(Regex("\n{3,}"), "\n\n")

        if (cleaned.isEmpty()) {
            return Result.failure(IllegalArgumentException("অনুগ্রহ করে আপনার মন্তব্য লিখুন।"))
        }
        if (cleaned.length > 500) {
            return Result.failure(IllegalArgumentException("মন্তব্য সর্বোচ্চ ৫০০ অক্ষরের মধ্যে হতে হবে।"))
        }
        if (containsUnsafeMarkup(cleaned)) {
            return Result.failure(IllegalArgumentException("নিরাপত্তার কারণে HTML ট্যাগ বা স্ক্রিপ্ট মন্তব্যে গ্রহণযোগ্য নয়।"))
        }
        return Result.success(cleaned)
    }

    private val CUSTOM_CODE_REGEX = Regex("^[A-Za-z0-9_-]{3,40}$")

    fun isValidCustomCode(code: String): Boolean {
        val trimmed = code.trim()
        return trimmed.isNotEmpty() && CUSTOM_CODE_REGEX.matches(trimmed)
    }

    fun validateNominees(nominees: List<com.example.data.NomineeRecord>): Result<Unit> {
        if (nominees.size > 2) {
            return Result.failure(IllegalArgumentException("প্রত্যেক সদস্যের জন্য সর্বোচ্চ ২ জন নমিনি যুক্ত করা যাবে।"))
        }
        if (nominees.any { it.sharePercentage <= 0.0 || it.sharePercentage > 100.0 }) {
            return Result.failure(IllegalArgumentException("নমিনির প্রাপ্য অংশ ১% থেকে ১০০% এর মধ্যে হতে হবে।"))
        }
        if (nominees.size == 2) {
            val total = nominees.sumOf { it.sharePercentage }
            if (kotlin.math.abs(total - 100.0) > 0.01) {
                return Result.failure(IllegalArgumentException("২ জন নমিনি থাকলে উভয়ের প্রাপ্য অংশের মোট পরিমাণ ঠিক ১০০% হতে হবে (বর্তমান: $total%)।"))
            }
        }
        return Result.success(Unit)
    }
}
