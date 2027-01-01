package com.example.util

import com.example.data.SavingsTransaction
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.GregorianCalendar
import java.util.Locale

enum class SavingsTermType(
    val code: String,
    val labelBn: String,
    val unitCode: String,
    val unitLabelBn: String,
    val inputLabelBn: String,
    val placeholderBn: String
) {
    DAILY(
        code = "DAILY",
        labelBn = "দৈনিক",
        unitCode = "DAY",
        unitLabelBn = "দিন",
        inputLabelBn = "কত দিন *",
        placeholderBn = "উদাঃ ৩০"
    ),
    WEEKLY(
        code = "WEEKLY",
        labelBn = "সাপ্তাহিক",
        unitCode = "WEEK",
        unitLabelBn = "সপ্তাহ",
        inputLabelBn = "কত সপ্তাহ *",
        placeholderBn = "উদাঃ ৪"
    ),
    MONTHLY(
        code = "MONTHLY",
        labelBn = "মাসিক",
        unitCode = "MONTH",
        unitLabelBn = "মাস",
        inputLabelBn = "কত মাস *",
        placeholderBn = "উদাঃ ২"
    );

    companion object {
        fun fromCodeOrNull(raw: String): SavingsTermType? {
            val clean = raw.trim().uppercase()
            return entries.firstOrNull { it.code == clean }
        }
    }
}

object SavingsTermHelper {

    const val MIN_DURATION = 1
    const val MAX_DURATION = 10_000

    private val isoDateRegex = Regex("^\\d{4}-\\d{2}-\\d{2}$")

    private fun newStrictIsoFormat(): SimpleDateFormat =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            isLenient = false
        }

    fun normalizeType(raw: String): String =
        SavingsTermType.fromCodeOrNull(raw)?.code ?: ""

    fun unitForType(savingsType: String): String =
        SavingsTermType.fromCodeOrNull(savingsType)?.unitCode ?: ""

    fun typeLabelBn(savingsType: String): String =
        SavingsTermType.fromCodeOrNull(savingsType)?.labelBn ?: ""

    fun unitLabelBn(savingsType: String): String =
        SavingsTermType.fromCodeOrNull(savingsType)?.unitLabelBn ?: ""

    fun inputLabelBn(savingsType: String): String =
        SavingsTermType.fromCodeOrNull(savingsType)?.inputLabelBn ?: "মেয়াদ *"

    fun normalizeIsoDate(raw: String): String =
        PhoneAndInputValidator.toEnglishDigits(raw).trim()

    fun isValidIsoDate(raw: String): Boolean {
        val clean = normalizeIsoDate(raw)
        if (!isoDateRegex.matches(clean)) return false
        return parseIsoDateOrNull(clean) != null
    }

    fun parsePositiveDuration(raw: String): Int? {
        val english = PhoneAndInputValidator.toEnglishDigits(raw).trim()
        if (english.isEmpty() || !english.all { it.isDigit() }) return null
        val value = english.toIntOrNull() ?: return null
        return if (value in MIN_DURATION..MAX_DURATION) value else null
    }

    fun calculateEndDate(
        startDateIso: String,
        savingsType: String,
        durationCount: Int
    ): String {
        val termType = SavingsTermType.fromCodeOrNull(savingsType) ?: return ""
        if (durationCount < MIN_DURATION || durationCount > MAX_DURATION) return ""
        val cleanStart = normalizeIsoDate(startDateIso)
        if (!isoDateRegex.matches(cleanStart)) return ""
        val baseDate = parseIsoDateOrNull(cleanStart) ?: return ""
        val cal = GregorianCalendar(Locale.US).apply {
            time = baseDate
            when (termType) {
                SavingsTermType.DAILY -> add(Calendar.DAY_OF_MONTH, durationCount)
                SavingsTermType.WEEKLY -> add(Calendar.DAY_OF_MONTH, durationCount * 7)
                SavingsTermType.MONTHLY -> add(Calendar.MONTH, durationCount)
            }
        }
        return newStrictIsoFormat().format(cal.time)
    }

    /**
     * Formats e.g. "মাসিক · ২ মাস". Returns null when old/legacy records have no term metadata,
     * so nothing is ever guessed for historical records.
     */
    fun formatTypeAndDurationBn(savingsType: String, durationCount: Int): String? {
        val termType = SavingsTermType.fromCodeOrNull(savingsType) ?: return null
        if (durationCount <= 0) return null
        return "${termType.labelBn} · ${BengaliFormatters.formatCount(durationCount)} ${termType.unitLabelBn}"
    }

    fun formatTypeAndDurationBn(tx: SavingsTransaction): String? =
        formatTypeAndDurationBn(tx.savingsType, tx.durationCount)

    fun resolveDisplayStartDate(tx: SavingsTransaction): String {
        if (formatTypeAndDurationBn(tx) == null) return ""
        return tx.startDate.trim().ifBlank { tx.depositDate.trim() }
    }

    fun resolveDisplayEndDate(tx: SavingsTransaction): String {
        if (formatTypeAndDurationBn(tx) == null) return ""
        val stored = tx.endDate.trim()
        if (stored.isNotBlank()) return stored
        val start = resolveDisplayStartDate(tx)
        return calculateEndDate(start, tx.savingsType, tx.durationCount)
    }

    private fun parseIsoDateOrNull(cleanIso: String): Date? = runCatching {
        newStrictIsoFormat().parse(cleanIso)
    }.getOrNull()
}
