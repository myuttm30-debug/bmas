package com.example

import com.example.data.*
import com.example.offline.*
import org.junit.Assert.*
import org.junit.Test

class OfflineStateMergerTest {

    @Test
    fun emptyQueue_returnsBaseSnapshotUnchanged() {
        val base = OfflineBaseSnapshot(
            members = listOf(Member(id = "m1", name = "রহিম", totalSavings = 1000.0))
        )
        val merged = OfflineStateMerger.merge(base, emptyList())
        assertEquals(0, merged.pendingOperationsCount)
        assertFalse(merged.hasPendingFinancialBalance)
        assertTrue(merged.pendingEntityIds.isEmpty())
        assertEquals(1, merged.snapshot.members.size)
        assertEquals(1000.0, merged.snapshot.members.first().totalSavings, 0.01)
    }

    @Test
    fun offlineMemberCreate_recordsInitialDepositAndAdmissionFeeAtomically() {
        val base = OfflineBaseSnapshot()
        val op = PendingOperationEntity(
            operationId = "op_m1",
            transactionId = "tx_m1",
            entityType = OfflineEntityTypes.MEMBER,
            operationType = OfflineOpTypes.CREATE,
            entityId = "m_new",
            displayTitle = "সদস্য নিবন্ধন",
            amountDelta = 3000.0,
            payloadJson = """{"memberCode":"BMAS-1055","name":"আরিফ","initialDeposit":2500.0,"admissionFee":500.0,"areaId":"a1","areaName":"মিরপুর"}""",
            createdAtMillis = 1_700_000_000_000L
        )

        val result = OfflineStateMerger.merge(base, listOf(op))
        assertTrue(result.hasPendingFinancialBalance)
        assertEquals(1, result.pendingOperationsCount)
        assertTrue(result.pendingEntityIds.contains("m_new"))
        assertEquals(1, result.snapshot.members.size)
        assertEquals(2500.0, result.snapshot.members.first().totalSavings, 0.01)
        assertEquals("মিরপুর", result.snapshot.members.first().areaName)
        assertEquals(1, result.snapshot.savings.size)
        assertEquals("DEPOSIT", result.snapshot.savings.first().type)
        assertEquals(2500.0, result.snapshot.savings.first().amount, 0.01)
        assertEquals(1, result.snapshot.expenses.size)
        assertEquals("INCOME", result.snapshot.expenses.first().entryType)
        assertEquals("ADMISSION_FEE", result.snapshot.expenses.first().category)
        assertEquals(500.0, result.snapshot.expenses.first().amount, 0.01)
    }

    @Test
    fun offlineSavingsDepositAndWithdrawal_updateMemberSavingsWithoutDoubleCounting() {
        val base = OfflineBaseSnapshot(
            members = listOf(Member(id = "m1", name = "করিম", memberCode = "BMAS-1001", totalSavings = 2000.0)),
            savings = listOf(SavingsTransaction(id = "s_server", memberId = "m1", type = "DEPOSIT", amount = 2000.0))
        )
        val depositOp = PendingOperationEntity(
            operationId = "op_s1",
            transactionId = "tx_s1",
            entityType = OfflineEntityTypes.SAVINGS,
            operationType = OfflineOpTypes.CREATE,
            entityId = "s_local_1",
            displayTitle = "সঞ্চয় জমা",
            amountDelta = 1500.0,
            payloadJson = """{"memberId":"m1","type":"DEPOSIT","amount":1500.0}""",
            createdAtMillis = 100L
        )
        val withdrawOp = PendingOperationEntity(
            operationId = "op_s2",
            transactionId = "tx_s2",
            entityType = OfflineEntityTypes.SAVINGS,
            operationType = OfflineOpTypes.CREATE,
            entityId = "s_local_2",
            displayTitle = "সঞ্চয় উত্তোলন",
            amountDelta = 500.0,
            payloadJson = """{"memberId":"m1","type":"WITHDRAWAL","amount":500.0}""",
            createdAtMillis = 200L
        )
        // Duplicate server-already-synced item must be skipped cleanly
        val duplicateServerOp = PendingOperationEntity(
            operationId = "op_dup",
            transactionId = "tx_dup",
            entityType = OfflineEntityTypes.SAVINGS,
            operationType = OfflineOpTypes.CREATE,
            entityId = "s_server",
            displayTitle = "ডুপ্লিকেট",
            amountDelta = 2000.0,
            payloadJson = """{"memberId":"m1","type":"DEPOSIT","amount":2000.0}""",
            createdAtMillis = 50L
        )

        val result = OfflineStateMerger.merge(base, listOf(withdrawOp, depositOp, duplicateServerOp))
        val updatedMember = result.snapshot.members.first { it.id == "m1" }
        assertEquals(3000.0, updatedMember.totalSavings, 0.01) // 2000 + 1500 - 500
        assertEquals(3, result.snapshot.savings.size)
    }

    @Test
    fun offlineLoanAndFullRepayment_marksLoanCompletedAndUpdatesTotals() {
        val base = OfflineBaseSnapshot(
            members = listOf(Member(id = "m1", name = "জামাল", totalLoanTaken = 0.0, totalLoanRepaid = 0.0))
        )
        val createLoanOp = PendingOperationEntity(
            operationId = "op_l1",
            transactionId = "tx_l1",
            entityType = OfflineEntityTypes.LOAN,
            operationType = OfflineOpTypes.CREATE,
            entityId = "loan_1",
            displayTitle = "ঋণ বিতরণ",
            payloadJson = """{"memberId":"m1","principalAmount":10000.0,"totalPayable":10500.0,"initialStatus":"ACTIVE"}""",
            createdAtMillis = 100L
        )
        val repayOp = PendingOperationEntity(
            operationId = "op_r1",
            transactionId = "tx_r1",
            entityType = OfflineEntityTypes.REPAYMENT,
            operationType = OfflineOpTypes.CREATE,
            entityId = "rep_1",
            displayTitle = "কিস্তি",
            payloadJson = """{"loanId":"loan_1","memberId":"m1","amount":10500.0}""",
            createdAtMillis = 200L
        )

        val result = OfflineStateMerger.merge(base, listOf(repayOp, createLoanOp))
        val loan = result.snapshot.loans.first { it.id == "loan_1" }
        val member = result.snapshot.members.first { it.id == "m1" }
        assertEquals("COMPLETED", loan.status)
        assertEquals(0.0, loan.remainingBalance, 0.01)
        assertEquals(10000.0, member.totalLoanTaken, 0.01)
        assertEquals(10500.0, member.totalLoanRepaid, 0.01)
    }

    @Test
    fun offlineAreaRenameAndMemberPermissionsOverlay_workDeterministically() {
        val base = OfflineBaseSnapshot(
            areas = listOf(AreaRecord(id = "area_1", name = "পুরাতন এলাকা")),
            members = listOf(Member(id = "m1", name = "সালাম", areaId = "area_1", areaName = "পুরাতন এলাকা"))
        )
        val areaOp = PendingOperationEntity(
            operationId = "op_a1",
            transactionId = "tx_a1",
            entityType = OfflineEntityTypes.AREA,
            operationType = OfflineOpTypes.UPDATE,
            entityId = "area_1",
            displayTitle = "এলাকা আপডেট",
            payloadJson = """{"name":"নতুন উত্তর পাড়া"}""",
            createdAtMillis = 100L
        )
        val permOp = PendingOperationEntity(
            operationId = "op_p1",
            transactionId = "tx_p1",
            entityType = OfflineEntityTypes.MEMBER,
            operationType = OfflineOpTypes.UPDATE,
            entityId = "m1",
            displayTitle = "অনুমতি আপডেট",
            payloadJson = """{"commentsDisabled":true,"permissions":{"collect_savings":true,"view_reports":false}}""",
            createdAtMillis = 200L
        )

        val result = OfflineStateMerger.merge(base, listOf(areaOp, permOp))
        val member = result.snapshot.members.first()
        assertEquals("নতুন উত্তর পাড়া", result.snapshot.areas.first().name)
        assertEquals("নতুন উত্তর পাড়া", member.areaName)
        assertTrue(member.commentsDisabled)
        assertEquals(true, member.permissions["collect_savings"])
        assertEquals(false, member.permissions["view_reports"])
    }

    @Test
    fun offlineFinancialAdjustment_clampsNonNegativeBalances() {
        val base = OfflineBaseSnapshot(
            members = listOf(Member(id = "m1", name = "হাসান", totalSavings = 800.0))
        )
        val adjOp = PendingOperationEntity(
            operationId = "op_adj",
            transactionId = "tx_adj",
            entityType = OfflineEntityTypes.ADJUSTMENT,
            operationType = OfflineOpTypes.CREATE,
            entityId = "adj_1",
            displayTitle = "সমন্বয়",
            payloadJson = """{"memberId":"m1","targetBucket":"SAVINGS","direction":"DECREASE","amount":1200.0,"reason":"সংশোধন"}""",
            createdAtMillis = 300L
        )
        val result = OfflineStateMerger.merge(base, listOf(adjOp))
        assertEquals(0.0, result.snapshot.members.first().totalSavings, 0.01)
        assertEquals(1, result.snapshot.financialAdjustments.size)
    }
}
