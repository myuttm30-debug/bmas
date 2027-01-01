package com.example.util

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.pow
import kotlin.math.roundToLong

data class FdrCalculationBreakdown(
    val depositAmount: Double,
    val annualInterestRate: Double,
    val durationMonths: Int,
    val method: String,
    val expectedProfit: Double,
    val maturityAmount: Double,
    val monthlyAverageProfit: Double,
    val effectiveYieldPercent: Double
)

object FdrCalculator {

    private val isoFormat: SimpleDateFormat
        get() = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }

    /**
     * Computes exact FDR expected profit and maturity payout using the chosen method.
     * Ensures depositAmount + expectedProfit == maturityAmount rounded to 2 decimal places.
     */
    fun calculate(
        depositAmount: Double,
        annualInterestRate: Double,
        durationMonths: Int,
        method: String
    ): FdrCalculationBreakdown {
        val safePrincipal = depositAmount.coerceAtLeast(0.0)
        val safeRate = annualInterestRate.coerceIn(0.0, 100.0)
        val safeMonths = durationMonths.coerceIn(1, 240)
        val years = safeMonths / 12.0
        val rateDecimal = safeRate / 100.0

        val rawProfit = when (method) {
            "COMPOUND_YEARLY" -> safePrincipal * ((1.0 + rateDecimal).pow(years) - 1.0)
            "COMPOUND_HALF_YEARLY" -> safePrincipal * ((1.0 + rateDecimal / 2.0).pow(2.0 * years) - 1.0)
            "COMPOUND_QUARTERLY" -> safePrincipal * ((1.0 + rateDecimal / 4.0).pow(4.0 * years) - 1.0)
            "COMPOUND_MONTHLY" -> safePrincipal * ((1.0 + rateDecimal / 12.0).pow(safeMonths.toDouble()) - 1.0)
            else -> safePrincipal * rateDecimal * years // SIMPLE
        }.coerceAtLeast(0.0)

        val expectedProfit = roundTwoDecimals(rawProfit)
        val maturityAmount = roundTwoDecimals(safePrincipal + expectedProfit)
        val monthlyAverageProfit = roundTwoDecimals(expectedProfit / safeMonths.toDouble())
        val effectiveYieldPercent = if (safePrincipal > 0.0) {
            roundTwoDecimals((expectedProfit / safePrincipal) * 100.0)
        } else {
            0.0
        }

        return FdrCalculationBreakdown(
            depositAmount = roundTwoDecimals(safePrincipal),
            annualInterestRate = safeRate,
            durationMonths = safeMonths,
            method = method,
            expectedProfit = expectedProfit,
            maturityAmount = maturityAmount,
            monthlyAverageProfit = monthlyAverageProfit,
            effectiveYieldPercent = effectiveYieldPercent
        )
    }

    /**
     * Adds [durationMonths] to [openingDateIso] (YYYY-MM-DD) to produce maturity date (YYYY-MM-DD).
     */
    fun calculateMaturityDate(openingDateIso: String, durationMonths: Int): String {
        val baseDate = parseIsoDateOrNull(openingDateIso) ?: Date()
        val cal = Calendar.getInstance().apply {
            time = baseDate
            add(Calendar.MONTH, durationMonths.coerceIn(1, 240))
        }
        return isoFormat.format(cal.time)
    }

    /**
     * Returns true if [dateIso] is a valid YYYY-MM-DD string.
     */
    fun isValidIsoDate(dateIso: String): Boolean {
        if (!Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(dateIso.trim())) return false
        return parseIsoDateOrNull(dateIso.trim()) != null
    }

    /**
     * Returns days remaining until [maturityDateIso] from [todayIso].
     * Negative or zero means matured on or before today.
     */
    fun daysUntilMaturity(
        maturityDateIso: String,
        todayIso: String = BengaliFormatters.todayIsoDate()
    ): Long {
        val mat = parseIsoDateOrNull(maturityDateIso) ?: return 0L
        val today = parseIsoDateOrNull(todayIso) ?: Date()
        val diffMs = mat.time - today.time
        return diffMs / (1000L * 60L * 60L * 24L)
    }

    private fun parseIsoDateOrNull(value: String): Date? {
        return try {
            isoFormat.parse(value.trim())
        } catch (_: Exception) {
            null
        }
    }

    private fun roundTwoDecimals(value: Double): Double {
        return (value * 100.0).roundToLong() / 100.0
    }

    enum class OfferLifecycleState {
        ACTIVE,
        UPCOMING,
        EXPIRED,
        CANCELLED,
        UNPUBLISHED
    }

    data class OfferLifecycleEvaluation(
        val state: OfferLifecycleState,
        val statusKey: String,
        val labelBn: String,
        val canAcceptInterest: Boolean
    )

    data class OfferProfitEstimate(
        val samplePrincipal: Double,
        val durationMonths: Int,
        val minRate: Double,
        val maxRate: Double,
        val minEstimatedProfit: Double,
        val maxEstimatedProfit: Double,
        val minEstimatedMaturity: Double,
        val maxEstimatedMaturity: Double,
        val isRange: Boolean
    )

    fun resolveDurationMonths(durationValue: Int, durationUnit: String): Int {
        val cleanVal = durationValue.coerceAtLeast(1)
        val months = if (durationUnit.trim().equals("YEARS", ignoreCase = true)) {
            cleanVal * 12
        } else {
            cleanVal
        }
        return months.coerceIn(1, 240)
    }

    fun formatOfferDurationBn(durationValue: Int, durationUnit: String, durationMonths: Int): String {
        val valSafe = durationValue.coerceAtLeast(1)
        return if (durationUnit.trim().equals("YEARS", ignoreCase = true)) {
            "${BengaliFormatters.formatCount(valSafe)} বছর (${BengaliFormatters.formatCount(durationMonths)} মাস)"
        } else {
            "${BengaliFormatters.formatCount(durationMonths)} মাস"
        }
    }

    fun evaluateOfferLifecycle(
        published: Boolean,
        status: String,
        startDate: String,
        endDate: String,
        todayIso: String = BengaliFormatters.todayIsoDate()
    ): OfferLifecycleEvaluation {
        val cleanStatus = status.trim().uppercase()
        if (cleanStatus == "CANCELLED") {
            return OfferLifecycleEvaluation(
                state = OfferLifecycleState.CANCELLED,
                statusKey = "CANCELLED",
                labelBn = "বাতিল",
                canAcceptInterest = false
            )
        }
        if (!published || cleanStatus == "UNPUBLISHED") {
            return OfferLifecycleEvaluation(
                state = OfferLifecycleState.UNPUBLISHED,
                statusKey = "UNPUBLISHED",
                labelBn = "অপ্রকাশিত (খসড়া)",
                canAcceptInterest = false
            )
        }
        val start = startDate.trim()
        val end = endDate.trim()
        if (end.isNotBlank() && isValidIsoDate(end) && end < todayIso) {
            return OfferLifecycleEvaluation(
                state = OfferLifecycleState.EXPIRED,
                statusKey = "EXPIRED",
                labelBn = "মেয়াদোত্তীর্ণ",
                canAcceptInterest = false
            )
        }
        if (start.isNotBlank() && isValidIsoDate(start) && start > todayIso) {
            return OfferLifecycleEvaluation(
                state = OfferLifecycleState.UPCOMING,
                statusKey = "UPCOMING",
                labelBn = "আসন্ন",
                canAcceptInterest = false
            )
        }
        return OfferLifecycleEvaluation(
            state = OfferLifecycleState.ACTIVE,
            statusKey = "ACTIVE",
            labelBn = "চলমান (Active)",
            canAcceptInterest = true
        )
    }

    fun calculateOfferEstimate(
        principal: Double,
        durationMonths: Int,
        profitRateType: String,
        profitRatePercent: Double,
        profitRateMin: Double,
        profitRateMax: Double,
        method: String
    ): OfferProfitEstimate {
        val safeMonths = durationMonths.coerceIn(1, 240)
        val safePrincipal = principal.coerceAtLeast(0.0)
        val isRange = profitRateType.trim().equals("RANGE", ignoreCase = true)
        val lowRate = if (isRange) {
            minOf(profitRateMin, profitRateMax).coerceIn(0.0, 100.0)
        } else {
            profitRatePercent.coerceIn(0.0, 100.0)
        }
        val highRate = if (isRange) {
            maxOf(profitRateMin, profitRateMax).coerceIn(0.0, 100.0)
        } else {
            lowRate
        }
        val lowBreakdown = calculate(safePrincipal, lowRate, safeMonths, method)
        val highBreakdown = if (isRange && highRate != lowRate) {
            calculate(safePrincipal, highRate, safeMonths, method)
        } else {
            lowBreakdown
        }
        return OfferProfitEstimate(
            samplePrincipal = lowBreakdown.depositAmount,
            durationMonths = safeMonths,
            minRate = lowRate,
            maxRate = highRate,
            minEstimatedProfit = lowBreakdown.expectedProfit,
            maxEstimatedProfit = highBreakdown.expectedProfit,
            minEstimatedMaturity = lowBreakdown.maturityAmount,
            maxEstimatedMaturity = highBreakdown.maturityAmount,
            isRange = isRange && highRate > lowRate
        )
    }
}

