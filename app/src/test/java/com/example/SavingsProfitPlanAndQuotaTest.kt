package com.example

import com.example.data.AreaRecord
import com.example.data.Member
import com.example.data.NotificationItem
import com.example.data.SavingsPlanAudienceHelper
import com.example.data.SavingsProfitPlan
import com.example.offline.OfflineSnapshotSerializer
import com.example.util.SavingsDurationUnit
import com.example.util.SavingsProfitCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SavingsProfitPlanAndQuotaTest {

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
    fun computePlanMetrics_buildsMultiRateDpsTiersForYearsAndMonths() {
        val yearly = SavingsProfitCalculator.computePlanMetrics(
            monthlySavings = 1000.0,
            durationValue = 3,
            durationUnit = SavingsDurationUnit.YEARS,
            primaryRatePercent = 10.0,
            additionalRates = listOf(15.0, 20.0, 10.0)
        )
        assertEquals(36, yearly.totalMonths)
        assertEquals(36000.0, yearly.totalPrincipal, 0.01)
        assertEquals(3, yearly.rateTiers.size)
        assertEquals(10.0, yearly.rateTiers[0].ratePercent, 0.01)
        assertEquals(3600.0, yearly.rateTiers[0].profitAmount, 0.01)
        assertEquals(39600.0, yearly.rateTiers[0].totalMaturityAmount, 0.01)
        assertEquals(5400.0, yearly.rateTiers[1].profitAmount, 0.01)
        assertEquals(7200.0, yearly.rateTiers[2].profitAmount, 0.01)

        val monthly = SavingsProfitCalculator.computePlanMetrics(
            monthlySavings = 500.0,
            durationValue = 6,
            durationUnit = SavingsDurationUnit.MONTHS,
            primaryRatePercent = 12.0
        )
        assertEquals(6, monthly.totalMonths)
        assertEquals(3000.0, monthly.totalPrincipal, 0.01)
        assertEquals(360.0, monthly.primaryProfitAmount, 0.01)
        assertEquals(3360.0, monthly.primaryMaturityAmount, 0.01)
    }

    @Test
    fun audienceHelper_resolvesAllFourModesAndExcludesAdmins() {
        val allAud = SavingsPlanAudienceHelper.resolveAudience(
            audienceType = "ALL",
            selectedMemberIds = emptyList(),
            targetGroupId = "",
            targetGroupName = "",
            allMembers = members,
            allAreas = areas,
            published = true
        )
        assertEquals("ALL", allAud.audienceType)
        assertEquals(listOf("ALL"), allAud.publishedAudienceKeys)
        assertEquals(3, allAud.resolvedRecipients.size)

        val singleAud = SavingsPlanAudienceHelper.resolveAudience(
            audienceType = "SINGLE_MEMBER",
            selectedMemberIds = listOf("mem_1", "mem_2"),
            targetGroupId = "",
            targetGroupName = "",
            allMembers = members,
            allAreas = areas,
            published = true
        )
        assertEquals("SINGLE_MEMBER", singleAud.audienceType)
        assertEquals(listOf("mem_1"), singleAud.targetMemberIds)
        assertEquals(listOf("uid_1"), singleAud.publishedAudienceKeys)

        val selectedAud = SavingsPlanAudienceHelper.resolveAudience(
            audienceType = "SELECTED_MEMBERS",
            selectedMemberIds = listOf("mem_1", "mem_3"),
            targetGroupId = "",
            targetGroupName = "",
            allMembers = members,
            allAreas = areas,
            published = true
        )
        assertEquals(listOf("uid_1", "uid_3"), selectedAud.publishedAudienceKeys)

        val groupAud = SavingsPlanAudienceHelper.resolveAudience(
            audienceType = "GROUP",
            selectedMemberIds = emptyList(),
            targetGroupId = "area_north",
            targetGroupName = "উত্তর পাড়া",
            allMembers = members,
            allAreas = areas,
            published = true
        )
        assertEquals("GROUP", groupAud.audienceType)
        assertEquals("area_north", groupAud.targetGroupId)
        assertEquals(listOf("mem_1", "mem_2"), groupAud.targetMemberIds)
        assertEquals(listOf("uid_1", "uid_2"), groupAud.publishedAudienceKeys)
        assertFalse("uid_admin" in groupAud.publishedAudienceKeys)
    }

    @Test
    fun audienceHelper_unpublishedHasEmptyAudienceKeysAndHiddenFromMembers() {
        val draftAud = SavingsPlanAudienceHelper.resolveAudience(
            audienceType = "ALL",
            selectedMemberIds = emptyList(),
            targetGroupId = "",
            targetGroupName = "",
            allMembers = members,
            allAreas = areas,
            published = false
        )
        assertTrue(draftAud.publishedAudienceKeys.isEmpty())

        val targetedPlan = SavingsProfitPlan(
            id = "plan_1",
            planName = "উত্তর পাড়া বিশেষ সঞ্চয়",
            monthlySavings = 1000.0,
            durationValue = 2,
            durationUnit = "YEARS",
            profitRatePercent = 12.0,
            published = true,
            audienceType = "GROUP",
            targetMemberIds = listOf("mem_1", "mem_2"),
            targetMemberUids = listOf("uid_1", "uid_2"),
            targetGroupId = "area_north",
            targetGroupName = "উত্তর পাড়া",
            publishedAudienceKeys = listOf("uid_1", "uid_2")
        )
        assertTrue(SavingsPlanAudienceHelper.isPlanVisibleToMember(targetedPlan, uid = "uid_1", memberId = "mem_1", memberAreaId = "area_north"))
        assertFalse(SavingsPlanAudienceHelper.isPlanVisibleToMember(targetedPlan, uid = "uid_3", memberId = "mem_3", memberAreaId = "area_south"))
        assertFalse(SavingsPlanAudienceHelper.isPlanVisibleToMember(targetedPlan.copy(published = false), uid = "uid_1", memberId = "mem_1", memberAreaId = "area_north"))

        val summary = SavingsPlanAudienceHelper.audienceSummaryBn(targetedPlan)
        assertTrue(summary.contains("উত্তর পাড়া"))
    }

    @Test
    fun notificationItemAndShareText_preserveDeepLinkAndSomitiBranding() {
        val item = NotificationItem(
            id = "noti_1",
            title = "নতুন পরিকল্পনা",
            message = "বিস্তারিত দেখুন",
            targetType = "MEMBER",
            targetUserId = "uid_1",
            category = "SAVINGS_PLAN",
            deepLinkType = "SAVINGS_PLAN",
            deepLinkId = "plan_99"
        )
        assertEquals("SAVINGS_PLAN", item.deepLinkType)
        assertEquals("plan_99", item.deepLinkId)

        val plan = SavingsProfitPlan(
            id = "plan_99",
            planName = "বিশেষ মাসিক সঞ্চয়",
            monthlySavings = 1000.0,
            durationValue = 3,
            durationUnit = "YEARS",
            totalMonths = 36,
            totalPrincipal = 36000.0,
            profitRatePercent = 10.0,
            additionalRates = listOf(15.0)
        )
        val shareText = SavingsProfitCalculator.buildPublishedPlanShareText(
            societyNameBn = "বন্ধু মহল আস্থা ক্ষুদ্র ব্যবসায়ী সমিতি",
            plan = plan,
            currencySymbol = "৳"
        )
        assertTrue(shareText.contains("বন্ধু মহল আস্থা ক্ষুদ্র ব্যবসায়ী সমিতি"))
        assertTrue(shareText.contains("বিশেষ মাসিক সঞ্চয়"))
        assertFalse(shareText.contains("Sonali", ignoreCase = true))
    }
}
