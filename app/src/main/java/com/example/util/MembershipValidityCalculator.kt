package com.example.util

import com.example.data.Member
import com.example.data.MembershipValidityHistoryEntry
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

data class MembershipValidityEvaluation(
    val effectiveStatus: String,
    val hasValidity: Boolean,
    val isExpired: Boolean,
    val isExpiringSoon: Boolean,
    val daysRemaining: Int?,
    val remainingDaysLabelBn: String,
    val validityPeriodLabelBn: String
)

object MembershipValidityCalculator {
    const val VALIDITY_TYPE_NONE = "NONE"
    const val VALIDITY_TYPE_MONTHS = "MONTHS"
    const val VALIDITY_TYPE_YEARS = "YEARS"
    const val VALIDITY_TYPE_CUSTOM_DATE = "CUSTOM_DATE"

    const val ACTION_INITIAL = "INITIAL"
    const val ACTION_RENEW = "RENEW"
    const val ACTION_EDIT = "EDIT"
    const val ACTION_AUTO_EXPIRE = "AUTO_EXPIRE"
    const val ACTION_DEACTIVATE = "DEACTIVATE"

    const val MAX_HISTORY_ENTRIES = 25
    const val EXPIRING_SOON_THRESHOLD_DAYS = 15

    private val ISO_DATE_REGEX = Regex("""^\d{4}-\d{2}-\d{2}$""")

    private fun newIsoFormatter(): SimpleDateFormat =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            isLenient = false
        }

    private fun parseIsoToCalendar(isoDate: String): Calendar? {
        val trimmed = isoDate.trim()
        if (!ISO_DATE_REGEX.matches(trimmed)) return null
        return try {
            val parsed = newIsoFormatter().parse(trimmed) ?: return null
            Calendar.getInstance(Locale.US).apply {
                time = parsed
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun formatCalendarToIso(cal: Calendar): String =
        newIsoFormatter().format(cal.time)

    fun isValidIsoDate(isoDate: String): Boolean = parseIsoToCalendar(isoDate) != null

    /**
     * Pure calendar calculation compatible with API 24+.
     * Uses Java Calendar clamping automatically (e.g., Jan 31 + 1 month -> Feb 28/29).
     */
    fun calculateExpiryDate(
        startDateIso: String,
        validityType: String,
        durationValue: Int
    ): String {
        val normalizedType = validityType.trim().uppercase()
        if (normalizedType.isBlank() || normalizedType == VALIDITY_TYPE_NONE || durationValue <= 0) {
            return ""
        }
        val cal = parseIsoToCalendar(startDateIso) ?: return ""
        when (normalizedType) {
            VALIDITY_TYPE_MONTHS -> cal.add(Calendar.MONTH, durationValue.coerceIn(1, 1200))
            VALIDITY_TYPE_YEARS -> cal.add(Calendar.YEAR, durationValue.coerceIn(1, 100))
            else -> return ""
        }
        return formatCalendarToIso(cal)
    }

    fun addDays(isoDate: String, days: Int): String {
        val cal = parseIsoToCalendar(isoDate) ?: return ""
        cal.add(Calendar.DAY_OF_MONTH, days)
        return formatCalendarToIso(cal)
    }

    /**
     * Exact calendar day difference (toIso - fromIso) safe across DST transitions.
     */
    fun daysBetweenIso(fromIso: String, toIso: String): Int? {
        val fromCal = parseIsoToCalendar(fromIso) ?: return null
        val toCal = parseIsoToCalendar(toIso) ?: return null
        val fromUtcMidnight = Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"), Locale.US).apply {
            clear()
            set(fromCal.get(Calendar.YEAR), fromCal.get(Calendar.MONTH), fromCal.get(Calendar.DAY_OF_MONTH))
        }
        val toUtcMidnight = Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"), Locale.US).apply {
            clear()
            set(toCal.get(Calendar.YEAR), toCal.get(Calendar.MONTH), toCal.get(Calendar.DAY_OF_MONTH))
        }
        val diffMillis = toUtcMidnight.timeInMillis - fromUtcMidnight.timeInMillis
        return (diffMillis / 86_400_000L).toInt()
    }

    /**
     * For renewals: if the current expiry is still in the future relative to today,
     * extend smoothly from the current expiry date; otherwise start fresh from today.
     */
    fun computeRenewalStartDate(currentExpiryIso: String, todayIso: String): String {
        val cleanToday = if (isValidIsoDate(todayIso)) todayIso.trim() else BengaliFormatters.todayIsoDate()
        val cleanCurrent = currentExpiryIso.trim()
        return if (isValidIsoDate(cleanCurrent) && cleanCurrent >= cleanToday) {
            cleanCurrent
        } else {
            cleanToday
        }
    }

    fun validityTypeLabelBn(validityType: String, durationValue: Int = 0): String {
        return when (validityType.trim().uppercase()) {
            VALIDITY_TYPE_MONTHS -> if (durationValue > 0) "${BengaliFormatters.formatCount(durationValue)} মাস" else "মাসভিত্তিক"
            VALIDITY_TYPE_YEARS -> if (durationValue > 0) "${BengaliFormatters.formatCount(durationValue)} বছর" else "বছরভিত্তিক"
            VALIDITY_TYPE_CUSTOM_DATE -> "নির্দিষ্ট শেষ তারিখ"
            else -> "সীমাহীন (নির্ধারিত নয়)"
        }
    }

    fun actionTypeLabelBn(actionType: String): String {
        return when (actionType.trim().uppercase()) {
            ACTION_INITIAL -> "প্রাথমিক মেয়াদ নির্ধারণ"
            ACTION_RENEW -> "মেয়াদ নবায়ন"
            ACTION_EDIT -> "মেয়াদ সম্পাদনা"
            ACTION_AUTO_EXPIRE -> "মেয়াদ উত্তীর্ণ"
            ACTION_DEACTIVATE -> "সাময়িক নিষ্ক্রিয়"
            else -> actionType
        }
    }

    fun evaluate(
        member: Member,
        todayIso: String = BengaliFormatters.todayIsoDate()
    ): MembershipValidityEvaluation {
        val rawStatus = member.status.trim().uppercase().ifBlank { "ACTIVE" }
        val cleanExpiry = member.membershipExpiryDate.trim()
        val hasValidExpiry = isValidIsoDate(cleanExpiry)
        val cleanToday = if (isValidIsoDate(todayIso)) todayIso.trim() else BengaliFormatters.todayIsoDate()

        val daysRemaining = if (hasValidExpiry) daysBetweenIso(cleanToday, cleanExpiry) else null
        val expiredByDate = daysRemaining != null && daysRemaining < 0

        val effectiveStatus = when {
            rawStatus == "PENDING" || rawStatus == "REJECTED" || rawStatus == "INACTIVE" -> rawStatus
            rawStatus == "EXPIRED" || expiredByDate -> "EXPIRED"
            else -> rawStatus
        }

        val isExpired = effectiveStatus == "EXPIRED" || expiredByDate
        val isExpiringSoon = !isExpired && daysRemaining != null && daysRemaining in 0..EXPIRING_SOON_THRESHOLD_DAYS

        val remainingDaysLabelBn = when {
            daysRemaining == null -> "মেয়াদ নির্ধারিত নয়"
            daysRemaining < 0 -> "মেয়াদ শেষ (${BengaliFormatters.formatCount(-daysRemaining)} দিন আগে)"
            daysRemaining == 0 -> "আজ মেয়াদ শেষ"
            else -> "বাকি ${BengaliFormatters.formatCount(daysRemaining)} দিন"
        }

        val periodLabelBn = validityTypeLabelBn(member.membershipValidityType, member.membershipDurationValue)

        return MembershipValidityEvaluation(
            effectiveStatus = effectiveStatus,
            hasValidity = hasValidExpiry,
            isExpired = isExpired,
            isExpiringSoon = isExpiringSoon,
            daysRemaining = daysRemaining,
            remainingDaysLabelBn = remainingDaysLabelBn,
            validityPeriodLabelBn = periodLabelBn
        )
    }

    fun buildHistoryEntry(
        actionType: String,
        validityType: String,
        durationValue: Int,
        startDate: String,
        previousExpiryDate: String,
        newExpiryDate: String,
        changedBy: String,
        changedByName: String,
        changedAt: String,
        notes: String = ""
    ): MembershipValidityHistoryEntry {
        return MembershipValidityHistoryEntry(
            actionType = actionType.trim().uppercase(),
            validityType = validityType.trim().uppercase().ifBlank { VALIDITY_TYPE_NONE },
            durationValue = durationValue.coerceAtLeast(0),
            startDate = startDate.trim().take(20),
            previousExpiryDate = previousExpiryDate.trim().take(20),
            newExpiryDate = newExpiryDate.trim().take(20),
            changedBy = changedBy.trim().take(128),
            changedByName = changedByName.trim().take(100),
            changedAt = changedAt.trim().take(32),
            notes = notes.trim().take(300)
        )
    }

    fun appendHistoryBounded(
        existing: List<MembershipValidityHistoryEntry>,
        next: MembershipValidityHistoryEntry,
        maxEntries: Int = MAX_HISTORY_ENTRIES
    ): List<MembershipValidityHistoryEntry> {
        val combined = existing + next
        return if (combined.size <= maxEntries) {
            combined
        } else {
            combined.takeLast(maxEntries)
        }
    }
}
