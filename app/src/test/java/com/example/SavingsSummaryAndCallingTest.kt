package com.example

import com.example.data.CallSessionRecord
import com.example.data.SavingsTransaction
import com.example.data.SocietyConstants
import com.example.data.SocietySettings
import com.example.util.BengaliFormatters
import com.example.util.SavingsSummaryCalculator
import com.example.viewmodel.resolveIncomingRingingCall
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Date

class SavingsSummaryAndCallingTest {

    @Test
    fun savingsSummaryCalculator_handlesEmptyLedgerAndDeduplication() {
        val empty = SavingsSummaryCalculator.calculate(emptyList(), todayIso = "2026-12-09")
        assertEquals(0.0, empty.totalDeposits, 0.001)
        assertEquals(0, empty.depositCount)
        assertEquals(0.0, empty.todayDeposits, 0.001)
        assertEquals(0.0, empty.totalWithdrawals, 0.001)
        assertEquals(0.0, empty.netSavings, 0.001)

        val duplicateTx = SavingsTransaction(
            id = "tx_1",
            transactionCode = "SAV-101",
            memberId = "m_1",
            type = "DEPOSIT",
            amount = 1500.0,
            depositDate = "2026-12-09"
        )
        val priorDeposit = SavingsTransaction(
            id = "tx_2",
            transactionCode = "SAV-102",
            memberId = "m_1",
            type = "DEPOSIT",
            amount = 2000.0,
            depositDate = "2026-12-01"
        )
        val withdrawal = SavingsTransaction(
            id = "tx_3",
            transactionCode = "WDR-101",
            memberId = "m_1",
            type = "WITHDRAWAL",
            amount = 500.0,
            depositDate = "2026-12-05"
        )

        val summary = SavingsSummaryCalculator.calculate(
            transactions = listOf(duplicateTx, duplicateTx, priorDeposit, withdrawal),
            todayIso = "2026-12-09"
        )
        assertEquals(3500.0, summary.totalDeposits, 0.001)
        assertEquals(2, summary.depositCount)
        assertEquals(1500.0, summary.todayDeposits, 0.001)
        assertEquals(500.0, summary.totalWithdrawals, 0.001)
        assertEquals(3000.0, summary.netSavings, 0.001)
    }

    @Test
    fun savingsSummaryCalculator_reflectsEditDeleteReverseAndMemberScoping() {
        val original = listOf(
            SavingsTransaction(id = "a1", memberId = "m_a", type = "DEPOSIT", amount = 1000.0, depositDate = "2026-12-09"),
            SavingsTransaction(id = "a2", memberId = "m_a", type = "DEPOSIT", amount = 500.0, depositDate = "2026-12-08"),
            SavingsTransaction(id = "b1", memberId = "m_b", type = "DEPOSIT", amount = 2500.0, depositDate = "2026-12-09"),
            SavingsTransaction(id = "a3", memberId = "m_a", type = "WITHDRAWAL", amount = 300.0, depositDate = "2026-12-09")
        )

        // Member A scoped summary
        val memberASummary = SavingsSummaryCalculator.calculate(
            transactions = original.filter { it.memberId == "m_a" },
            todayIso = "2026-12-09"
        )
        assertEquals(1500.0, memberASummary.totalDeposits, 0.001)
        assertEquals(2, memberASummary.depositCount)
        assertEquals(1000.0, memberASummary.todayDeposits, 0.001)
        assertEquals(300.0, memberASummary.totalWithdrawals, 0.001)
        assertEquals(1200.0, memberASummary.netSavings, 0.001)

        // Simulate editing a1 from 1000 -> 1200 and reversing/deleting b1
        val afterEditAndReverse = original.mapNotNull {
            when (it.id) {
                "a1" -> it.copy(amount = 1200.0)
                "b1" -> null
                else -> it
            }
        }
        val adminAfterEdit = SavingsSummaryCalculator.calculate(afterEditAndReverse, todayIso = "2026-12-09")
        assertEquals(1700.0, adminAfterEdit.totalDeposits, 0.001)
        assertEquals(2, adminAfterEdit.depositCount)
        assertEquals(1200.0, adminAfterEdit.todayDeposits, 0.001)
        assertEquals(300.0, adminAfterEdit.totalWithdrawals, 0.001)
        assertEquals(1400.0, adminAfterEdit.netSavings, 0.001)
    }

    @Test
    fun resolveIncomingRingingCall_respectsRoleScopingTimeoutOwnCallAndDismissed() {
        val now = 1_750_000_000_000L
        val recentTs = Timestamp(Date(now - 5_000L))
        val staleTs = Timestamp(Date(now - 180_000L))

        val memberToAdminCall = CallSessionRecord(
            id = "CALL-1001",
            callCode = "CALL-1001",
            memberId = "m_1",
            memberUserId = "uid_member_1",
            callerUid = "uid_member_1",
            callerRole = "MEMBER",
            calleeRole = "SUPER_ADMIN",
            callType = "AUDIO",
            status = "RINGING",
            offerSdp = "v=0\r\no=- 1 1 IN IP4 127.0.0.1\r\n",
            createdAt = recentTs
        )

        val adminToMember2Call = CallSessionRecord(
            id = "CALL-1002",
            callCode = "CALL-1002",
            memberId = "m_2",
            memberUserId = "uid_member_2",
            callerUid = "uid_admin",
            callerRole = "ADMIN",
            calleeUid = "uid_member_2",
            calleeRole = "MEMBER",
            callType = "VIDEO",
            status = "RINGING",
            offerSdp = "v=0\r\no=- 2 2 IN IP4 127.0.0.1\r\n",
            createdAt = recentTs
        )

        val staleCall = memberToAdminCall.copy(
            id = "CALL-OLD",
            callCode = "CALL-OLD",
            createdAt = staleTs
        )

        val sessions = listOf(staleCall, memberToAdminCall, adminToMember2Call)

        // Admin sees memberToAdminCall, ignores staleCall & own adminToMember2Call
        val adminIncoming = resolveIncomingRingingCall(
            sessions = sessions,
            deepLinked = null,
            activeCallCode = "",
            dismissedCodes = emptySet(),
            currentUid = "uid_admin",
            isAdmin = true,
            nowMillis = now
        )
        assertNotNull(adminIncoming)
        assertEquals("CALL-1001", adminIncoming?.callCode)

        // Dismissed call is ignored
        val dismissedResult = resolveIncomingRingingCall(
            sessions = sessions,
            deepLinked = null,
            activeCallCode = "",
            dismissedCodes = setOf("CALL-1001"),
            currentUid = "uid_admin",
            isAdmin = true,
            nowMillis = now
        )
        assertNull(dismissedResult)

        // Member 1 should NOT see Member 2's call or own outgoing call
        val member1Result = resolveIncomingRingingCall(
            sessions = sessions,
            deepLinked = null,
            activeCallCode = "",
            dismissedCodes = emptySet(),
            currentUid = "uid_member_1",
            isAdmin = false,
            nowMillis = now
        )
        assertNull(member1Result)

        // Member 2 DOES see adminToMember2Call
        val member2Result = resolveIncomingRingingCall(
            sessions = sessions,
            deepLinked = null,
            activeCallCode = "",
            dismissedCodes = emptySet(),
            currentUid = "uid_member_2",
            isAdmin = false,
            nowMillis = now
        )
        assertNotNull(member2Result)
        assertEquals("CALL-1002", member2Result?.callCode)
    }

    @Test
    fun callModelsSettingsAndBengaliFormatters_haveValidDefaults() {
        val code = BengaliFormatters.generateCallCode()
        assertTrue(code.startsWith("CALL-"))
        assertEquals("অনলাইন অডিও কল", BengaliFormatters.callTypeLabel("AUDIO"))
        assertEquals("অনলাইন ভিডিও কল", BengaliFormatters.callTypeLabel("VIDEO"))
        assertEquals("মিসড কল", BengaliFormatters.callStatusLabel("MISSED"))
        assertEquals("সম্পন্ন", BengaliFormatters.callStatusLabel("ENDED"))
        assertEquals("০২:০৫", BengaliFormatters.formatDurationSecondsBn(125L))
        assertEquals("মিসড অনলাইন কল", BengaliFormatters.adminNotifCategoryLabel("MISSED_CALL"))

        val defaultSettings = SocietySettings()
        assertTrue(defaultSettings.onlineCallEnabled)
        assertEquals("", defaultSettings.turnServerUrl)
        assertTrue(SocietyConstants.DEFAULT_ADMIN_NOTIFICATION_PREFS["missedCall"] == true)
        assertTrue(SocietyConstants.ADMIN_NOTIFICATION_PREF_LABELS.any { it.first == "missedCall" })

        val updatedSettings = defaultSettings.copy(
            onlineCallEnabled = false,
            turnServerUrl = "turn:relay.example.com:3478",
            turnUsername = "somiti",
            turnPassword = "secret"
        )
        assertFalse(updatedSettings.onlineCallEnabled)
        assertEquals("turn:relay.example.com:3478", updatedSettings.turnServerUrl)
    }

    @Test
    fun perMemberNetTotals_isolatesMembersDeduplicatesAndComputesCorrectly() {
        val ledger = listOf(
            SavingsTransaction(
                id = "sav_1",
                transactionCode = "SAV-1001",
                memberId = "m_rahim",
                memberName = "রহিম",
                type = "DEPOSIT",
                amount = 1500.0,
                depositDate = "2026-12-01"
            ),
            // Duplicate with same transactionCode but different doc id must be ignored
            SavingsTransaction(
                id = "sav_1_dup",
                transactionCode = "SAV-1001",
                memberId = "m_rahim",
                memberName = "রহিম",
                type = "DEPOSIT",
                amount = 1500.0,
                depositDate = "2026-12-01"
            ),
            SavingsTransaction(
                id = "sav_2",
                transactionCode = "SAV-1002",
                memberId = "m_rahim",
                memberName = "রহিম",
                type = "DEPOSIT",
                amount = 15800.0,
                depositDate = "2026-12-05"
            ),
            SavingsTransaction(
                id = "wdr_1",
                transactionCode = "WDR-1001",
                memberId = "m_rahim",
                memberName = "রহিম",
                type = "WITHDRAWAL",
                amount = 500.0,
                depositDate = "2026-12-06"
            ),
            SavingsTransaction(
                id = "sav_3",
                transactionCode = "SAV-2001",
                memberId = "m_karim",
                memberName = "করিম",
                type = "DEPOSIT",
                amount = 4200.0,
                depositDate = "2026-12-07"
            ),
            SavingsTransaction(
                id = "wdr_2",
                transactionCode = "WDR-2001",
                memberId = "m_karim",
                memberName = "করিম",
                type = "WITHDRAWAL",
                amount = 5000.0,
                depositDate = "2026-12-08"
            )
        )

        val totals = SavingsSummaryCalculator.calculatePerMemberNetTotals(ledger)
        assertEquals(16800.0, SavingsSummaryCalculator.resolveMemberNetTotal(ledger[0], totals), 0.001)
        assertEquals(16800.0, SavingsSummaryCalculator.resolveMemberNetTotal(ledger[2], totals), 0.001)
        assertEquals(16800.0, SavingsSummaryCalculator.resolveMemberNetTotal(ledger[3], totals), 0.001)
        // Karim's withdrawals exceed deposits -> clamped cleanly to 0, completely isolated from Rahim
        assertEquals(0.0, SavingsSummaryCalculator.resolveMemberNetTotal(ledger[4], totals), 0.001)

        val loanTotals = com.example.data.SavingsLoanReconciliation.computeLoanTotals(
            principalAmount = 10000.0,
            interestRate = 10.0,
            durationMonths = 10,
            customMonthlyInstallment = null,
            paidAmount = 3300.0
        )
        assertEquals(11000.0, loanTotals.totalPayable, 0.001)
        assertEquals(1100.0, loanTotals.monthlyInstallment, 0.001)
        assertEquals(7700.0, loanTotals.remainingBalance, 0.001)
    }

    @Test
    fun perMemberNetTotals_excludesFailedPendingCancelledAndShowsSameTotalAcrossMemberCards() {
        val rahimCard1 = SavingsTransaction(
            id = "s1",
            transactionCode = "SAV-301",
            memberId = "m_rahim",
            type = "DEPOSIT",
            amount = 200.0,
            status = "COMPLETED"
        )
        val rahimCard2 = SavingsTransaction(
            id = "s2",
            transactionCode = "SAV-302",
            memberId = "m_rahim",
            type = "DEPOSIT",
            amount = 16600.0,
            status = "COMPLETED"
        )
        val rahimPending = SavingsTransaction(
            id = "s3",
            transactionCode = "SAV-303",
            memberId = "m_rahim",
            type = "DEPOSIT",
            amount = 5000.0,
            status = "PENDING"
        )
        val rahimFailed = SavingsTransaction(
            id = "s4",
            transactionCode = "SAV-304",
            memberId = "m_rahim",
            type = "DEPOSIT",
            amount = 3000.0,
            status = "FAILED"
        )
        val rahimCancelled = SavingsTransaction(
            id = "s5",
            transactionCode = "SAV-305",
            memberId = "m_rahim",
            type = "WITHDRAWAL",
            amount = 800.0,
            status = "CANCELLED"
        )
        val karimDeposit = SavingsTransaction(
            id = "s6",
            transactionCode = "SAV-401",
            memberId = "m_karim",
            type = "DEPOSIT",
            amount = 50.0,
            status = "COMPLETED"
        )

        val all = listOf(rahimCard1, rahimCard2, rahimPending, rahimFailed, rahimCancelled, karimDeposit)
        val totals = SavingsSummaryCalculator.calculatePerMemberNetTotals(all)
        val summary = SavingsSummaryCalculator.calculate(all)

        // Both completed cards for Rahim resolve the exact same ৳16,800 net total (pending/failed/cancelled excluded)
        assertEquals(16800.0, SavingsSummaryCalculator.resolveMemberNetTotal(rahimCard1, totals), 0.001)
        assertEquals(16800.0, SavingsSummaryCalculator.resolveMemberNetTotal(rahimCard2, totals), 0.001)
        // Karim stays completely isolated at ৳50
        assertEquals(50.0, SavingsSummaryCalculator.resolveMemberNetTotal(karimDeposit, totals), 0.001)
        // Overall ledger summary also excludes failed/pending/cancelled
        assertEquals(16850.0, summary.totalDeposits, 0.001)
        assertEquals(3, summary.depositCount)
        assertEquals(0.0, summary.totalWithdrawals, 0.001)
        assertEquals(16850.0, summary.netSavings, 0.001)
    }
}
