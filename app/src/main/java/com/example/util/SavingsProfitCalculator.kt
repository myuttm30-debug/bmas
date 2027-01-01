package com.example.util

import java.util.Locale
import kotlin.math.roundToLong

enum class SavingsDurationUnit(val labelBn: String) {
    MONTHS("মাস"),
    YEARS("বছর")
}

enum class SavingsProfitRateMode {
    PRIMARY,
    SECONDARY,
    CUSTOM
}

data class SavingsProfitPlanSummary(
    val ratePercent: Double,
    val profitAmount: Double,
    val totalMaturityAmount: Double
)

data class SavingsProfitCalculationResult(
    val monthlySavings: Double,
    val durationValue: Int,
    val durationUnit: SavingsDurationUnit,
    val totalMonths: Int,
    val durationDisplayBn: String,
    val totalPrincipal: Double,
    val selectedProfitRatePercent: Double,
    val rateMode: SavingsProfitRateMode = SavingsProfitRateMode.PRIMARY,
    val planPrimary: SavingsProfitPlanSummary,
    val planSecondary: SavingsProfitPlanSummary,
    val planCustom: SavingsProfitPlanSummary? = null,
    val selectedPlan: SavingsProfitPlanSummary,
    val disclaimerNoteBn: String
)

object SavingsProfitCalculator {

    const val DEFAULT_MONTHLY_SAVINGS = 1000.0
    const val DEFAULT_DURATION_VALUE = 3
    val DEFAULT_DURATION_UNIT = SavingsDurationUnit.YEARS
    const val DEFAULT_PRIMARY_RATE = 10.0
    const val DEFAULT_SECONDARY_RATE = 20.0
    const val MIN_CUSTOM_RATE_PERCENT = 0.01
    const val MAX_CUSTOM_RATE_PERCENT = 200.0
    const val DEFAULT_DISCLAIMER_BN =
        "বিশেষ নির্দেশনা: লাভের হিসাবটি এখানে মোট জমাকৃত আসলের ওপর সরল ১০%, ২০% বা নির্ধারিত হার হিসেবে দেখানো হয়েছে। এটি প্রকৃত চুক্তিভিত্তিক মুনাফার নিশ্চয়তা নয়।"

    fun validateCustomRatePercent(rawInput: String): Double? {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return null
        val parsed = PhoneAndInputValidator.parseLocalizedDouble(trimmed) ?: return null
        if (parsed.isNaN() || parsed.isInfinite()) return null
        if (parsed <= 0.0 || parsed > MAX_CUSTOM_RATE_PERCENT) return null
        return round2(parsed)
    }

    fun calculate(
        monthlySavings: Double,
        durationValue: Int,
        durationUnit: SavingsDurationUnit,
        selectedRatePercent: Double = DEFAULT_PRIMARY_RATE,
        primaryRatePercent: Double = DEFAULT_PRIMARY_RATE,
        secondaryRatePercent: Double = DEFAULT_SECONDARY_RATE,
        disclaimerNoteBn: String = DEFAULT_DISCLAIMER_BN,
        rateMode: SavingsProfitRateMode = SavingsProfitRateMode.PRIMARY,
        customRatePercent: Double? = null
    ): SavingsProfitCalculationResult {
        val safeMonthly = monthlySavings.coerceAtLeast(0.0)
        val safeDuration = durationValue.coerceAtLeast(1)
        val totalMonths = when (durationUnit) {
            SavingsDurationUnit.MONTHS -> safeDuration
            SavingsDurationUnit.YEARS -> safeDuration * 12
        }
        val totalPrincipal = round2(safeMonthly * totalMonths)
        val safePrimaryRate = primaryRatePercent.coerceIn(0.0, MAX_CUSTOM_RATE_PERCENT)
        val safeSecondaryRate = secondaryRatePercent.coerceIn(0.0, MAX_CUSTOM_RATE_PERCENT)
        val validCustomRate = customRatePercent
            ?.takeIf { !it.isNaN() && !it.isInfinite() && it > 0.0 }
            ?.coerceIn(MIN_CUSTOM_RATE_PERCENT, MAX_CUSTOM_RATE_PERCENT)
            ?.let { round2(it) }

        val effectiveSelectedRate = when {
            rateMode == SavingsProfitRateMode.CUSTOM && validCustomRate != null -> validCustomRate
            rateMode == SavingsProfitRateMode.SECONDARY -> safeSecondaryRate
            else -> selectedRatePercent.coerceIn(0.0, MAX_CUSTOM_RATE_PERCENT)
        }

        val primaryProfit = round2(totalPrincipal * (safePrimaryRate / 100.0))
        val secondaryProfit = round2(totalPrincipal * (safeSecondaryRate / 100.0))
        val customPlan = validCustomRate?.let { cRate ->
            val cProfit = round2(totalPrincipal * (cRate / 100.0))
            SavingsProfitPlanSummary(
                ratePercent = cRate,
                profitAmount = cProfit,
                totalMaturityAmount = round2(totalPrincipal + cProfit)
            )
        }

        val planPrimary = SavingsProfitPlanSummary(
            ratePercent = safePrimaryRate,
            profitAmount = primaryProfit,
            totalMaturityAmount = round2(totalPrincipal + primaryProfit)
        )
        val planSecondary = SavingsProfitPlanSummary(
            ratePercent = safeSecondaryRate,
            profitAmount = secondaryProfit,
            totalMaturityAmount = round2(totalPrincipal + secondaryProfit)
        )
        val selectedPlan = when {
            rateMode == SavingsProfitRateMode.CUSTOM && customPlan != null -> customPlan
            rateMode == SavingsProfitRateMode.SECONDARY -> planSecondary
            else -> {
                val selectedProfit = round2(totalPrincipal * (effectiveSelectedRate / 100.0))
                SavingsProfitPlanSummary(
                    ratePercent = effectiveSelectedRate,
                    profitAmount = selectedProfit,
                    totalMaturityAmount = round2(totalPrincipal + selectedProfit)
                )
            }
        }

        val durationDisplayBn = when (durationUnit) {
            SavingsDurationUnit.YEARS ->
                "${BengaliFormatters.formatCount(safeDuration)} বছর (${BengaliFormatters.formatCount(totalMonths)} মাস)"
            SavingsDurationUnit.MONTHS ->
                "${BengaliFormatters.formatCount(totalMonths)} মাস"
        }

        return SavingsProfitCalculationResult(
            monthlySavings = round2(safeMonthly),
            durationValue = safeDuration,
            durationUnit = durationUnit,
            totalMonths = totalMonths,
            durationDisplayBn = durationDisplayBn,
            totalPrincipal = totalPrincipal,
            selectedProfitRatePercent = selectedPlan.ratePercent,
            rateMode = rateMode,
            planPrimary = planPrimary,
            planSecondary = planSecondary,
            planCustom = customPlan,
            selectedPlan = selectedPlan,
            disclaimerNoteBn = disclaimerNoteBn.trim().ifBlank { DEFAULT_DISCLAIMER_BN }
        )
    }

    fun formatPercentBn(rate: Double): String {
        val rounded = round2(rate)
        val clean = if (rounded % 1.0 == 0.0) {
            rounded.toLong().toString()
        } else {
            String.format(Locale.US, "%.2f", rounded)
                .trimEnd('0')
                .trimEnd('.')
        }
        return "${BengaliFormatters.toBengaliDigits(clean)}%"
    }

    fun buildShareSummaryText(
        societyNameBn: String,
        result: SavingsProfitCalculationResult,
        currencySymbol: String = "৳"
    ): String {
        val p1Rate = formatPercentBn(result.planPrimary.ratePercent)
        val p2Rate = formatPercentBn(result.planSecondary.ratePercent)
        return buildString {
            appendLine(societyNameBn.ifBlank { "বন্ধু মহল আস্থা সমিতি" })
            appendLine("সঞ্চয় ও মুনাফার হিসাব রিপোর্ট")
            appendLine("────────────────────────")
            appendLine("মাসিক সঞ্চয়: ${BengaliFormatters.formatTaka(result.monthlySavings, currencySymbol)}")
            appendLine("নির্বাচিত মেয়াদ: ${result.durationDisplayBn}")
            appendLine("মোট কিস্তি / মাস: ${BengaliFormatters.formatCount(result.totalMonths)}টি")
            appendLine("মোট আসল জমা: ${BengaliFormatters.formatTaka(result.totalPrincipal, currencySymbol)}")
            appendLine()
            appendLine("$p1Rate হিসাবে মোট লাভ: ${BengaliFormatters.formatTaka(result.planPrimary.profitAmount, currencySymbol)}")
            appendLine("$p1Rate হিসাবে আসলসহ মোট: ${BengaliFormatters.formatTaka(result.planPrimary.totalMaturityAmount, currencySymbol)}")
            appendLine()
            appendLine("$p2Rate হিসাবে মোট লাভ: ${BengaliFormatters.formatTaka(result.planSecondary.profitAmount, currencySymbol)}")
            appendLine("$p2Rate হিসাবে আসলসহ মোট: ${BengaliFormatters.formatTaka(result.planSecondary.totalMaturityAmount, currencySymbol)}")
            result.planCustom?.let { custom ->
                val pCustomRate = formatPercentBn(custom.ratePercent)
                appendLine()
                appendLine("নিজের নির্ধারিত $pCustomRate হিসাবে মোট লাভ: ${BengaliFormatters.formatTaka(custom.profitAmount, currencySymbol)}")
                appendLine("নিজের নির্ধারিত $pCustomRate হিসাবে আসলসহ মোট: ${BengaliFormatters.formatTaka(custom.totalMaturityAmount, currencySymbol)}")
            }
            appendLine()
            append(result.disclaimerNoteBn)
        }
    }

    private fun round2(value: Double): Double = (value * 100.0).roundToLong() / 100.0

    data class SavingsProfitPlanComputed(
        val monthlySavings: Double,
        val durationValue: Int,
        val durationUnit: SavingsDurationUnit,
        val totalMonths: Int,
        val durationDisplayBn: String,
        val totalPrincipal: Double,
        val primaryRatePercent: Double,
        val primaryProfitAmount: Double,
        val primaryMaturityAmount: Double,
        val rateTiers: List<SavingsProfitPlanSummary>
    )

    fun formatPlanDurationBn(durationValue: Int, durationUnitRaw: String): String {
        val safeValue = durationValue.coerceAtLeast(1)
        val unit = if (durationUnitRaw.equals("YEARS", ignoreCase = true)) {
            SavingsDurationUnit.YEARS
        } else {
            SavingsDurationUnit.MONTHS
        }
        return when (unit) {
            SavingsDurationUnit.YEARS -> {
                val totalMonths = safeValue * 12
                "${BengaliFormatters.formatCount(safeValue)} বছর (${BengaliFormatters.formatCount(totalMonths)} মাস)"
            }
            SavingsDurationUnit.MONTHS ->
                "${BengaliFormatters.formatCount(safeValue)} মাস"
        }
    }

    fun computePlanMetrics(
        monthlySavings: Double,
        durationValue: Int,
        durationUnit: SavingsDurationUnit,
        primaryRatePercent: Double,
        additionalRates: List<Double> = emptyList()
    ): SavingsProfitPlanComputed {
        val safeMonthly = round2(monthlySavings.coerceAtLeast(0.0))
        val safeDuration = durationValue.coerceAtLeast(1)
        val totalMonths = when (durationUnit) {
            SavingsDurationUnit.MONTHS -> safeDuration
            SavingsDurationUnit.YEARS -> safeDuration * 12
        }
        val totalPrincipal = round2(safeMonthly * totalMonths)
        val safePrimaryRate = round2(primaryRatePercent.coerceIn(MIN_CUSTOM_RATE_PERCENT, MAX_CUSTOM_RATE_PERCENT))
        val distinctRates = buildList {
            add(safePrimaryRate)
            additionalRates.forEach { extra ->
                if (!extra.isNaN() && !extra.isInfinite() && extra > 0.0 && extra <= MAX_CUSTOM_RATE_PERCENT) {
                    val clean = round2(extra)
                    if (none { kotlin.math.abs(it - clean) < 0.001 }) {
                        add(clean)
                    }
                }
            }
        }.take(6)

        val tiers = distinctRates.map { rate ->
            val profit = round2(totalPrincipal * (rate / 100.0))
            SavingsProfitPlanSummary(
                ratePercent = rate,
                profitAmount = profit,
                totalMaturityAmount = round2(totalPrincipal + profit)
            )
        }
        val primaryTier = tiers.first()
        val durationDisplayBn = formatPlanDurationBn(safeDuration, durationUnit.name)

        return SavingsProfitPlanComputed(
            monthlySavings = safeMonthly,
            durationValue = safeDuration,
            durationUnit = durationUnit,
            totalMonths = totalMonths,
            durationDisplayBn = durationDisplayBn,
            totalPrincipal = totalPrincipal,
            primaryRatePercent = primaryTier.ratePercent,
            primaryProfitAmount = primaryTier.profitAmount,
            primaryMaturityAmount = primaryTier.totalMaturityAmount,
            rateTiers = tiers
        )
    }

    fun buildPlanRateTiers(plan: com.example.data.SavingsProfitPlan): List<SavingsProfitPlanSummary> {
        val unit = if (plan.durationUnit.equals("YEARS", ignoreCase = true)) {
            SavingsDurationUnit.YEARS
        } else {
            SavingsDurationUnit.MONTHS
        }
        return computePlanMetrics(
            monthlySavings = plan.monthlySavings,
            durationValue = plan.durationValue,
            durationUnit = unit,
            primaryRatePercent = plan.profitRatePercent.takeIf { it > 0.0 } ?: DEFAULT_PRIMARY_RATE,
            additionalRates = plan.additionalRates
        ).rateTiers
    }

    fun buildPublishedPlanShareText(
        societyNameBn: String,
        plan: com.example.data.SavingsProfitPlan,
        currencySymbol: String = "৳"
    ): String {
        val tiers = buildPlanRateTiers(plan)
        val durationText = formatPlanDurationBn(plan.durationValue, plan.durationUnit)
        val totalMonths = plan.totalMonths.takeIf { it > 0 } ?: if (plan.durationUnit.equals("YEARS", true)) plan.durationValue * 12 else plan.durationValue
        return buildString {
            appendLine(societyNameBn.ifBlank { "বন্ধু মহল আস্থা সমিতি" })
            appendLine("সঞ্চয় ও মুনাফার পরিকল্পনা: ${plan.planName}")
            appendLine("────────────────────────")
            appendLine("মাসিক সঞ্চয়: ${BengaliFormatters.formatTaka(plan.monthlySavings, currencySymbol)}")
            appendLine("মেয়াদ: $durationText")
            appendLine("মোট জমার মাস: ${BengaliFormatters.formatCount(totalMonths)} মাস")
            appendLine("মোট আসল টাকা: ${BengaliFormatters.formatTaka(plan.totalPrincipal, currencySymbol)}")
            tiers.forEachIndexed { idx, tier ->
                val rateLabel = formatPercentBn(tier.ratePercent)
                val prefix = if (idx == 0) "মূল হার" else "অতিরিক্ত হার"
                appendLine()
                appendLine("$prefix ($rateLabel) হিসাবে মোট লাভ: ${BengaliFormatters.formatTaka(tier.profitAmount, currencySymbol)}")
                appendLine("$prefix ($rateLabel) হিসাবে আসলসহ মোট: ${BengaliFormatters.formatTaka(tier.totalMaturityAmount, currencySymbol)}")
            }
            if (plan.notes.isNotBlank()) {
                appendLine()
                appendLine("বিশেষ নোট: ${plan.notes}")
            }
        }
    }
}

