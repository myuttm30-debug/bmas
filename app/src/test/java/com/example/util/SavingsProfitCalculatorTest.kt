package com.example.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SavingsProfitCalculatorTest {

    @Test
    fun `reference example 1000 taka per month for 3 years gives 36000 principal and 10 and 20 percent profit`() {
        val result = SavingsProfitCalculator.calculate(
            monthlySavings = 1000.0,
            durationValue = 3,
            durationUnit = SavingsDurationUnit.YEARS,
            selectedRatePercent = 10.0
        )

        assertEquals(36, result.totalMonths)
        assertEquals(36000.0, result.totalPrincipal, 0.001)

        assertEquals(10.0, result.planPrimary.ratePercent, 0.001)
        assertEquals(3600.0, result.planPrimary.profitAmount, 0.001)
        assertEquals(39600.0, result.planPrimary.totalMaturityAmount, 0.001)

        assertEquals(20.0, result.planSecondary.ratePercent, 0.001)
        assertEquals(7200.0, result.planSecondary.profitAmount, 0.001)
        assertEquals(43200.0, result.planSecondary.totalMaturityAmount, 0.001)
    }

    @Test
    fun `supports arbitrary month and year durations beyond 3 years without cap`() {
        val sixMonths = SavingsProfitCalculator.calculate(
            monthlySavings = 2500.0,
            durationValue = 6,
            durationUnit = SavingsDurationUnit.MONTHS
        )
        assertEquals(6, sixMonths.totalMonths)
        assertEquals(15000.0, sixMonths.totalPrincipal, 0.001)
        assertEquals(1500.0, sixMonths.planPrimary.profitAmount, 0.001)
        assertEquals(3000.0, sixMonths.planSecondary.profitAmount, 0.001)

        val sevenYears = SavingsProfitCalculator.calculate(
            monthlySavings = 1500.0,
            durationValue = 7,
            durationUnit = SavingsDurationUnit.YEARS
        )
        assertEquals(84, sevenYears.totalMonths)
        assertEquals(126000.0, sevenYears.totalPrincipal, 0.001)
        assertEquals(12600.0, sevenYears.planPrimary.profitAmount, 0.001)
        assertEquals(25200.0, sevenYears.planSecondary.profitAmount, 0.001)

        val fortyEightMonths = SavingsProfitCalculator.calculate(
            monthlySavings = 500.0,
            durationValue = 48,
            durationUnit = SavingsDurationUnit.MONTHS
        )
        assertEquals(48, fortyEightMonths.totalMonths)
        assertEquals(24000.0, fortyEightMonths.totalPrincipal, 0.001)
    }

    @Test
    fun `admin custom rates and share summary text include both plans and disclaimer`() {
        val customNote = "বিশেষ নির্দেশনা: কাস্টম মুনাফা নীতিমালা প্রযোজ্য।"
        val result = SavingsProfitCalculator.calculate(
            monthlySavings = 2000.0,
            durationValue = 5,
            durationUnit = SavingsDurationUnit.YEARS,
            selectedRatePercent = 18.0,
            primaryRatePercent = 12.0,
            secondaryRatePercent = 18.0,
            disclaimerNoteBn = customNote
        )

        assertEquals(60, result.totalMonths)
        assertEquals(120000.0, result.totalPrincipal, 0.001)
        assertEquals(14400.0, result.planPrimary.profitAmount, 0.001)
        assertEquals(134400.0, result.planPrimary.totalMaturityAmount, 0.001)
        assertEquals(21600.0, result.planSecondary.profitAmount, 0.001)
        assertEquals(141600.0, result.planSecondary.totalMaturityAmount, 0.001)
        assertEquals(customNote, result.disclaimerNoteBn)

        val shareText = SavingsProfitCalculator.buildShareSummaryText(
            societyNameBn = "বন্ধু মহল আস্থা সমিতি",
            result = result,
            currencySymbol = "৳"
        )
        assertTrue(shareText.contains("বন্ধু মহল আস্থা সমিতি"))
        assertTrue(shareText.contains("সঞ্চয় ও মুনাফার হিসাব রিপোর্ট"))
        assertTrue(shareText.contains("১২%"))
        assertTrue(shareText.contains("১৮%"))
        assertTrue(shareText.contains(customNote))
    }

    @Test
    fun `localized bengali digits parse cleanly for calculator inputs`() {
        assertEquals(1000.0, PhoneAndInputValidator.parseLocalizedDouble("১০০০")!!, 0.001)
        assertEquals(36, PhoneAndInputValidator.parseLocalizedInt("৩৬"))
    }

    @Test
    fun `custom profit rate supports 5 12 12_5 15 25 and 30 percent cleanly`() {
        val rates = listOf(5.0, 12.0, 12.5, 15.0, 25.0, 30.0)
        rates.forEach { rate ->
            val result = SavingsProfitCalculator.calculate(
                monthlySavings = 1000.0,
                durationValue = 3,
                durationUnit = SavingsDurationUnit.YEARS,
                rateMode = SavingsProfitRateMode.CUSTOM,
                customRatePercent = rate
            )
            val expectedProfit = 36000.0 * (rate / 100.0)
            val custom = result.planCustom!!
            assertEquals(rate, custom.ratePercent, 0.001)
            assertEquals(expectedProfit, custom.profitAmount, 0.001)
            assertEquals(36000.0 + expectedProfit, custom.totalMaturityAmount, 0.001)
            assertEquals(custom, result.selectedPlan)
        }
    }

    @Test
    fun `custom profit rate validation rejects blank zero negative and over max`() {
        assertEquals(null, SavingsProfitCalculator.validateCustomRatePercent(""))
        assertEquals(null, SavingsProfitCalculator.validateCustomRatePercent("   "))
        assertEquals(null, SavingsProfitCalculator.validateCustomRatePercent("0"))
        assertEquals(null, SavingsProfitCalculator.validateCustomRatePercent("০"))
        assertEquals(null, SavingsProfitCalculator.validateCustomRatePercent("-5"))
        assertEquals(null, SavingsProfitCalculator.validateCustomRatePercent("205"))
        assertEquals(12.5, SavingsProfitCalculator.validateCustomRatePercent("12.5")!!, 0.001)
        assertEquals(12.5, SavingsProfitCalculator.validateCustomRatePercent("১২.৫")!!, 0.001)
    }

    @Test
    fun `formatPercentBn and share text format custom decimals accurately`() {
        assertEquals("১২%", SavingsProfitCalculator.formatPercentBn(12.0))
        assertEquals("১২.৫%", SavingsProfitCalculator.formatPercentBn(12.5))
        assertEquals("১২.৭৫%", SavingsProfitCalculator.formatPercentBn(12.75))

        val result = SavingsProfitCalculator.calculate(
            monthlySavings = 1000.0,
            durationValue = 3,
            durationUnit = SavingsDurationUnit.YEARS,
            rateMode = SavingsProfitRateMode.CUSTOM,
            customRatePercent = 12.5
        )
        val shareText = SavingsProfitCalculator.buildShareSummaryText(
            societyNameBn = "বন্ধু মহল আস্থা সমিতি",
            result = result,
            currencySymbol = "৳"
        )
        assertTrue(shareText.contains("নিজের নির্ধারিত ১২.৫%"))
    }

    @Test
    fun `computePlanMetrics calculates months principal and multiple profit rate tiers accurately`() {
        val computed = SavingsProfitCalculator.computePlanMetrics(
            monthlySavings = 2000.0,
            durationValue = 5,
            durationUnit = SavingsDurationUnit.YEARS,
            primaryRatePercent = 15.0,
            additionalRates = listOf(10.0, 20.0, 15.0, 25.0)
        )

        assertEquals(60, computed.totalMonths)
        assertEquals(120000.0, computed.totalPrincipal, 0.001)
        assertEquals(15.0, computed.primaryRatePercent, 0.001)
        assertEquals(18000.0, computed.primaryProfitAmount, 0.001)
        assertEquals(138000.0, computed.primaryMaturityAmount, 0.001)

        // Primary 15% + deduplicated extras 10%, 20%, 25% = 4 tiers
        assertEquals(4, computed.rateTiers.size)
        assertEquals(12000.0, computed.rateTiers[1].profitAmount, 0.001)
        assertEquals(24000.0, computed.rateTiers[2].profitAmount, 0.001)
        assertEquals(30000.0, computed.rateTiers[3].profitAmount, 0.001)
        assertEquals(150000.0, computed.rateTiers[3].totalMaturityAmount, 0.001)
    }

    @Test
    fun `buildPlanRateTiers formatPlanDurationBn and buildPublishedPlanShareText format plan cleanly`() {
        assertEquals("৬ মাস", SavingsProfitCalculator.formatPlanDurationBn(6, "MONTHS"))
        assertEquals("৩ বছর (৩৬ মাস)", SavingsProfitCalculator.formatPlanDurationBn(3, "YEARS"))

        val plan = com.example.data.SavingsProfitPlan(
            id = "SPP-001",
            planCode = "SPP-001",
            planName = "মাসিক ১,০০০ টাকা ৩ বছর মেয়াদী পরিকল্পনা",
            monthlySavings = 1000.0,
            durationValue = 3,
            durationUnit = "YEARS",
            totalMonths = 36,
            totalPrincipal = 36000.0,
            profitRatePercent = 10.0,
            profitAmount = 3600.0,
            totalMaturityAmount = 39600.0,
            additionalRates = listOf(20.0),
            notes = "নিয়মিত সঞ্চয়কারীদের জন্য প্রযোজ্য",
            published = true,
            status = "PUBLISHED"
        )

        val tiers = SavingsProfitCalculator.buildPlanRateTiers(plan)
        assertEquals(2, tiers.size)
        assertEquals(10.0, tiers[0].ratePercent, 0.001)
        assertEquals(7200.0, tiers[1].profitAmount, 0.001)
        assertEquals(43200.0, tiers[1].totalMaturityAmount, 0.001)

        val shareText = SavingsProfitCalculator.buildPublishedPlanShareText(
            societyNameBn = "বন্ধু মহল আস্থা সমিতি",
            plan = plan
        )
        assertTrue(shareText.contains("মাসিক ১,০০০ টাকা ৩ বছর মেয়াদী পরিকল্পনা"))
        assertTrue(shareText.contains("৩৬ মাস"))
        assertTrue(shareText.contains("মূল হার (১০%)"))
        assertTrue(shareText.contains("অতিরিক্ত হার (২০%)"))
        assertTrue(shareText.contains("নিয়মিত সঞ্চয়কারীদের জন্য প্রযোজ্য"))
    }
}

