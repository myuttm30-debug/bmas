package com.example.sms

data class SmsEncodingMetrics(
    val characterCount: Int,
    val encodingName: String,
    val isUnicode: Boolean,
    val segmentCount: Int,
    val maxCharsPerSegment: Int,
    val remainingInCurrentSegment: Int
)

object SmsSegmentCalculator {

    private val gsm7BasicChars: Set<Char> = buildSet {
        addAll("@£\$¥èéùìòÇ\nØø\rÅåΔ_ΦΓΛΩΠΨΣΘΞÆæßÉ !\"#¤%&'()*+,-./0123456789:;<=>?¡ABCDEFGHIJKLMNOPQRSTUVWXYZÄÖÑÜ§¿abcdefghijklmnopqrstuvwxyzäöñüà".toList())
    }

    private val gsm7ExtendedChars: Set<Char> = setOf('^', '{', '}', '\\', '[', '~', ']', '|', '€')

    private val bengaliToAsciiDigits = mapOf(
        '০' to '0', '১' to '1', '২' to '2', '৩' to '3', '৪' to '4',
        '৫' to '5', '৬' to '6', '৭' to '7', '৮' to '8', '৯' to '9'
    )

    fun calculateMetrics(text: String): SmsEncodingMetrics {
        if (text.isEmpty()) {
            return SmsEncodingMetrics(
                characterCount = 0,
                encodingName = "GSM-7 (ইংরেজি)",
                isUnicode = false,
                segmentCount = 0,
                maxCharsPerSegment = 160,
                remainingInCurrentSegment = 160
            )
        }

        var isUnicode = false
        var gsmSeptetLength = 0

        for (ch in text) {
            when {
                ch in gsm7BasicChars -> gsmSeptetLength += 1
                ch in gsm7ExtendedChars -> gsmSeptetLength += 2
                else -> {
                    isUnicode = true
                    break
                }
            }
        }

        return if (isUnicode) {
            val charLen = text.length
            val segments = if (charLen <= 70) 1 else (charLen + 66) / 67
            val perSegment = if (segments == 1) 70 else 67
            val capacity = if (segments == 1) 70 else segments * 67
            SmsEncodingMetrics(
                characterCount = charLen,
                encodingName = "ইউনিকোড (বাংলা)",
                isUnicode = true,
                segmentCount = segments.coerceAtMost(30),
                maxCharsPerSegment = perSegment,
                remainingInCurrentSegment = (capacity - charLen).coerceAtLeast(0)
            )
        } else {
            val segments = if (gsmSeptetLength <= 160) 1 else (gsmSeptetLength + 152) / 153
            val perSegment = if (segments == 1) 160 else 153
            val capacity = if (segments == 1) 160 else segments * 153
            SmsEncodingMetrics(
                characterCount = text.length,
                encodingName = "GSM-7 (ইংরেজি)",
                isUnicode = false,
                segmentCount = segments.coerceAtMost(30),
                maxCharsPerSegment = perSegment,
                remainingInCurrentSegment = (capacity - gsmSeptetLength).coerceAtLeast(0)
            )
        }
    }

    /**
     * Normalizes phone number by converting Bengali digits to ASCII and keeping leading '+' and digits.
     */
    fun normalizePhoneNumber(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        val sb = StringBuilder()
        var hasLeadingPlus = false
        for ((idx, ch) in trimmed.withIndex()) {
            val mapped = bengaliToAsciiDigits[ch] ?: ch
            when {
                idx == 0 && mapped == '+' -> {
                    hasLeadingPlus = true
                    sb.append('+')
                }
                mapped in '0'..'9' -> sb.append(mapped)
            }
        }
        val normalized = sb.toString()
        if (hasLeadingPlus && normalized.length == 1) return ""
        return normalized
    }

    /**
     * Validates mobile phone numbers (supports Bangladeshi 01XXXXXXXXX, +8801XXXXXXXXX, and international 6-15 digit numbers).
     */
    fun isValidPhoneNumber(raw: String): Boolean {
        val normalized = normalizePhoneNumber(raw)
        if (normalized.isEmpty()) return false
        val digitsOnly = normalized.removePrefix("+")
        if (digitsOnly.length !in 6..15) return false
        if (digitsOnly.all { it == '0' }) return false
        return true
    }

    /**
     * Personalizes message template placeholders for individual members.
     */
    fun personalizeMessage(
        template: String,
        recipientName: String,
        memberCode: String
    ): String {
        val safeName = recipientName.ifBlank { "সদস্য" }
        val safeCode = memberCode.ifBlank { "—" }
        return template
            .replace("{name}", safeName, ignoreCase = true)
            .replace("{নাম}", safeName)
            .replace("{memberId}", safeCode, ignoreCase = true)
            .replace("{আইডি}", safeCode)
    }
}
