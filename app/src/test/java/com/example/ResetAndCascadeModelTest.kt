package com.example

import com.example.data.CascadeCleanupReport
import com.example.data.FinancialResetPreview
import com.example.data.MemberDeletionPreview
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ResetAndCascadeModelTest {

    @Test
    fun `financial reset preview computes total complete reset documents accurately`() {
        val preview = FinancialResetPreview(
            savingsCount = 12,
            loansCount = 3,
            repaymentsCount = 8,
            fdrCount = 2,
            expensesCount = 4,
            financialRequestsCount = 2,
            allRequestsCount = 5,
            membersWithNonZeroBalance = 6,
            preservedMembersCount = 10,
            regularMembersCount = 9,
            preservedSuperAdminsCount = 1,
            memberNotificationsCount = 7,
            inboxNotificationsCount = 15,
            deliveryStatusCount = 15,
            nonAdminTokensCount = 6,
            nonAdminCommentsCount = 4
        )

        assertEquals(31, preview.totalFinancialDocuments)
        assertEquals(90, preview.totalCompleteResetDocuments)
    }

    @Test
    fun `member deletion preview sums all member-related records accurately`() {
        val preview = MemberDeletionPreview(
            memberId = "m1",
            memberUserId = "u1",
            memberCode = "BMAS-1001",
            memberName = "রহিম উদ্দিন",
            savingsCount = 5,
            loansCount = 1,
            repaymentsCount = 3,
            fdrCount = 1,
            requestsCount = 2,
            notificationsCount = 1,
            inboxNotificationsCount = 4,
            deliveryStatusCount = 4,
            deviceTokensCount = 1,
            commentsCount = 2
        )

        assertEquals(24, preview.totalRelatedRecords)
    }

    @Test
    fun `cascade cleanup report surfaces incomplete cleanup honestly`() {
        val partial = CascadeCleanupReport(
            operationTitle = "Test",
            success = false,
            totalDeletedCount = 10,
            failedCollections = listOf("fdr_accounts: permission denied"),
            remainingCountAfterVerify = 2,
            remainingDetails = listOf("fdr_accounts: ২টি অবশিষ্ট"),
            summaryMessage = "Partial failure"
        )

        assertFalse(partial.success)
        assertEquals(2, partial.remainingCountAfterVerify)
        assertTrue(partial.failedCollections.isNotEmpty())
    }
}
