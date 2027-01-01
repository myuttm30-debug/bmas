package com.example

import com.example.data.AreaRecord
import com.example.data.FdrAccount
import com.example.data.FdrOffer
import com.example.data.FdrOfferAudienceHelper
import com.example.data.FdrOfferInterest
import com.example.data.Member
import com.example.util.BengaliFormatters
import com.example.util.FdrCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FdrOfferAndPrivacyTest {

    private val members = listOf(
        Member(
            id = "mem_1",
            memberCode = "BMAS-101",
            name = "আব্দুর রহমান",
            userId = "uid_1",
            areaId = "area_north",
            areaName = "উত্তর পাড়া"
        ),
        Member(
            id = "mem_2",
            memberCode = "BMAS-102",
            name = "কামরুল হাসান",
            userId = "uid_2",
            areaId = "area_north",
            areaName = "উত্তর পাড়া"
        ),
        Member(
            id = "mem_3",
            memberCode = "BMAS-103",
            name = "সাইফুল ইসলাম",
            userId = "uid_3",
            areaId = "area_south",
            areaName = "দক্ষিণ পাড়া"
        ),
        Member(
            id = "admin_1",
            memberCode = "ADMIN-1",
            name = "সুপার এডমিন",
            userId = "uid_admin",
            role = "SUPER_ADMIN",
            areaId = "area_north",
            areaName = "উত্তর পাড়া"
        )
    )

    private val areas = listOf(
        AreaRecord(id = "area_north", name = "উত্তর পাড়া"),
        AreaRecord(id = "area_south", name = "দক্ষিণ পাড়া")
    )

    @Test
    fun offerCalculator_resolvesDurationsAndEstimatesForFixedAndRangeRates() {
        assertEquals(24, FdrCalculator.resolveDurationMonths(2, "YEARS"))
        assertEquals(6, FdrCalculator.resolveDurationMonths(6, "MONTHS"))
        assertEquals(1, FdrCalculator.resolveDurationMonths(0, "MONTHS"))
        assertEquals(240, FdrCalculator.resolveDurationMonths(25, "YEARS"))

        val fixed = FdrCalculator.calculateOfferEstimate(
            principal = 100_000.0,
            durationMonths = 12,
            profitRateType = "FIXED",
            profitRatePercent = 12.0,
            profitRateMin = 12.0,
            profitRateMax = 12.0,
            method = "SIMPLE"
        )
        assertFalse(fixed.isRange)
        assertEquals(12.0, fixed.minRate, 0.01)
        assertEquals(12.0, fixed.maxRate, 0.01)
        assertEquals(12_000.0, fixed.minEstimatedProfit, 0.01)
        assertEquals(112_000.0, fixed.minEstimatedMaturity, 0.01)

        val range = FdrCalculator.calculateOfferEstimate(
            principal = 50_000.0,
            durationMonths = 24,
            profitRateType = "RANGE",
            profitRatePercent = 10.0,
            profitRateMin = 10.0,
            profitRateMax = 14.0,
            method = "COMPOUND_YEARLY"
        )
        assertTrue(range.isRange)
        assertEquals(10.0, range.minRate, 0.01)
        assertEquals(14.0, range.maxRate, 0.01)
        assertEquals(10_500.0, range.minEstimatedProfit, 0.05) // 50k * (1.1^2 - 1)
        assertEquals(14_980.0, range.maxEstimatedProfit, 0.05) // 50k * (1.14^2 - 1)
        assertEquals(64_980.0, range.maxEstimatedMaturity, 0.05)
    }

    @Test
    fun offerLifecycle_evaluatesActiveUpcomingExpiredCancelledAndUnpublished() {
        val active = FdrCalculator.evaluateOfferLifecycle(
            published = true,
            status = "PUBLISHED",
            startDate = "2026-01-01",
            endDate = "2026-12-31",
            todayIso = "2026-06-15"
        )
        assertEquals(FdrCalculator.OfferLifecycleState.ACTIVE, active.state)
        assertTrue(active.canAcceptInterest)

        val upcoming = FdrCalculator.evaluateOfferLifecycle(
            published = true,
            status = "PUBLISHED",
            startDate = "2026-08-01",
            endDate = "2026-12-31",
            todayIso = "2026-06-15"
        )
        assertEquals(FdrCalculator.OfferLifecycleState.UPCOMING, upcoming.state)
        assertFalse(upcoming.canAcceptInterest)

        val expired = FdrCalculator.evaluateOfferLifecycle(
            published = true,
            status = "PUBLISHED",
            startDate = "2026-01-01",
            endDate = "2026-05-31",
            todayIso = "2026-06-15"
        )
        assertEquals(FdrCalculator.OfferLifecycleState.EXPIRED, expired.state)
        assertFalse(expired.canAcceptInterest)

        val cancelled = FdrCalculator.evaluateOfferLifecycle(
            published = true,
            status = "CANCELLED",
            startDate = "2026-01-01",
            endDate = "2026-12-31",
            todayIso = "2026-06-15"
        )
        assertEquals(FdrCalculator.OfferLifecycleState.CANCELLED, cancelled.state)
        assertFalse(cancelled.canAcceptInterest)

        val unpublished = FdrCalculator.evaluateOfferLifecycle(
            published = false,
            status = "UNPUBLISHED",
            startDate = "2026-01-01",
            endDate = "2026-12-31",
            todayIso = "2026-06-15"
        )
        assertEquals(FdrCalculator.OfferLifecycleState.UNPUBLISHED, unpublished.state)
        assertFalse(unpublished.canAcceptInterest)
    }

    @Test
    fun offerAudience_enforcesAllFourModesAndPrivacyIsolation() {
        val allAud = FdrOfferAudienceHelper.resolveAudience(
            audienceType = "ALL",
            selectedMemberIds = emptyList(),
            targetGroupId = "",
            targetGroupName = "",
            allMembers = members,
            allAreas = areas,
            publishedAndActive = true
        )
        assertEquals(listOf("ALL"), allAud.publishedAudienceKeys)
        assertEquals(3, allAud.resolvedRecipients.size)

        val singleAud = FdrOfferAudienceHelper.resolveAudience(
            audienceType = "SINGLE_MEMBER",
            selectedMemberIds = listOf("mem_2", "mem_3"),
            targetGroupId = "",
            targetGroupName = "",
            allMembers = members,
            allAreas = areas,
            publishedAndActive = true
        )
        assertEquals(listOf("mem_2"), singleAud.targetMemberIds)
        assertEquals(listOf("uid_2"), singleAud.publishedAudienceKeys)

        val selectedAud = FdrOfferAudienceHelper.resolveAudience(
            audienceType = "SELECTED_MEMBERS",
            selectedMemberIds = listOf("mem_1", "mem_3"),
            targetGroupId = "",
            targetGroupName = "",
            allMembers = members,
            allAreas = areas,
            publishedAndActive = true
        )
        assertEquals(listOf("uid_1", "uid_3"), selectedAud.publishedAudienceKeys)

        val groupAud = FdrOfferAudienceHelper.resolveAudience(
            audienceType = "GROUP",
            selectedMemberIds = emptyList(),
            targetGroupId = "area_north",
            targetGroupName = "উত্তর পাড়া",
            allMembers = members,
            allAreas = areas,
            publishedAndActive = true
        )
        assertEquals(listOf("mem_1", "mem_2"), groupAud.targetMemberIds)
        assertEquals(listOf("uid_1", "uid_2"), groupAud.publishedAudienceKeys)
        assertFalse("uid_admin" in groupAud.publishedAudienceKeys)

        val groupOffer = FdrOffer(
            id = "FDRO-101",
            offerCode = "FDRO-101",
            title = "উত্তর পাড়া বিশেষ FDR অফার",
            audienceType = "GROUP",
            targetMemberIds = groupAud.targetMemberIds,
            targetMemberUids = groupAud.targetMemberUids,
            targetGroupId = "area_north",
            targetGroupName = "উত্তর পাড়া",
            publishedAudienceKeys = groupAud.publishedAudienceKeys,
            published = true,
            status = "PUBLISHED"
        )
        assertTrue(FdrOfferAudienceHelper.isOfferVisibleToMember(groupOffer, uid = "uid_1", memberId = "mem_1", memberAreaId = "area_north"))
        assertFalse(FdrOfferAudienceHelper.isOfferVisibleToMember(groupOffer, uid = "uid_3", memberId = "mem_3", memberAreaId = "area_south"))
        assertFalse(FdrOfferAudienceHelper.isOfferVisibleToMember(groupOffer.copy(published = false, status = "UNPUBLISHED"), uid = "uid_1", memberId = "mem_1", memberAreaId = "area_north"))
        assertFalse(FdrOfferAudienceHelper.isOfferVisibleToMember(groupOffer.copy(status = "CANCELLED"), uid = "uid_1", memberId = "mem_1", memberAreaId = "area_north"))
    }

    @Test
    fun fdrAccountCalculatorAndOfferInterestModel_preserveExistingFdrIsolation() {
        val accountCalc = FdrCalculator.calculate(
            depositAmount = 200_000.0,
            annualInterestRate = 11.0,
            durationMonths = 12,
            method = "SIMPLE"
        )
        assertEquals(22_000.0, accountCalc.expectedProfit, 0.01)
        assertEquals(222_000.0, accountCalc.maturityAmount, 0.01)

        val existingAccount = FdrAccount(
            id = "fdr_1",
            fdrAccountNumber = "FDR-2026-001",
            memberId = "mem_1",
            memberUserId = "uid_1",
            depositAmount = 200_000.0,
            status = "ACTIVE",
            maturityDate = "2027-06-01"
        )
        assertEquals("ACTIVE", existingAccount.effectiveStatus(todayIso = "2026-06-15"))

        val pendingInterest = FdrOfferInterest(
            id = "FOI-1001",
            interestCode = "FOI-1001",
            offerId = "FDRO-101",
            memberId = "mem_1",
            memberUserId = "uid_1",
            intendedDepositAmount = 100_000.0
        )
        assertEquals("PENDING", pendingInterest.status)
        assertEquals("", pendingInterest.openedFdrAccountNumber)
        assertEquals("অপেক্ষমাণ", BengaliFormatters.fdrOfferInterestStatusLabel(pendingInterest.status))
        assertEquals("FDR অফার", BengaliFormatters.notificationCategoryLabel("FDR_OFFER"))
        assertEquals("FDR অফার আগ্রহ", BengaliFormatters.adminNotifCategoryLabel("FDR_OFFER_INTEREST"))
    }
}
