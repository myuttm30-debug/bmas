package com.example

import com.example.data.LoanRecord
import com.example.data.NomineeRecord
import com.example.data.SocietySettings
import com.example.offline.OfflineBaseSnapshot
import com.example.offline.OfflineEntityTypes
import com.example.offline.OfflineOpTypes
import com.example.offline.OfflineStateMerger
import com.example.offline.PendingOperationEntity
import com.example.util.PhoneAndInputValidator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NomineeAndIdValidatorTest {

    @Test
    fun validateNominees_allowsZeroOneOrTwoSummingTo100Percent() {
        assertTrue(PhoneAndInputValidator.validateNominees(emptyList()).isSuccess)

        val oneFull = listOf(NomineeRecord(id = "n1", fullName = "আয়েশা", sharePercentage = 100.0))
        assertTrue(PhoneAndInputValidator.validateNominees(oneFull).isSuccess)

        val onePartial = listOf(NomineeRecord(id = "n1", fullName = "আয়েশা", sharePercentage = 60.0))
        assertTrue(PhoneAndInputValidator.validateNominees(onePartial).isSuccess)

        val twoValid = listOf(
            NomineeRecord(id = "n1", fullName = "আয়েশা", sharePercentage = 50.0),
            NomineeRecord(id = "n2", fullName = "রফিক", sharePercentage = 50.0)
        )
        assertTrue(PhoneAndInputValidator.validateNominees(twoValid).isSuccess)
    }

    @Test
    fun validateNominees_rejectsMoreThanTwoOrBadShareTotals() {
        val twoBadSum = listOf(
            NomineeRecord(id = "n1", fullName = "আয়েশা", sharePercentage = 40.0),
            NomineeRecord(id = "n2", fullName = "রফিক", sharePercentage = 50.0)
        )
        assertTrue(PhoneAndInputValidator.validateNominees(twoBadSum).isFailure)

        val zeroShare = listOf(NomineeRecord(id = "n1", fullName = "আয়েশা", sharePercentage = 0.0))
        assertTrue(PhoneAndInputValidator.validateNominees(zeroShare).isFailure)

        val threeNominees = listOf(
            NomineeRecord(id = "n1", fullName = "১", sharePercentage = 40.0),
            NomineeRecord(id = "n2", fullName = "২", sharePercentage = 30.0),
            NomineeRecord(id = "n3", fullName = "৩", sharePercentage = 30.0)
        )
        assertTrue(PhoneAndInputValidator.validateNominees(threeNominees).isFailure)
    }

    @Test
    fun isValidCustomCode_acceptsValidCodesAndRejectsInvalidOnes() {
        assertTrue(PhoneAndInputValidator.isValidCustomCode("SAV-2026-0099"))
        assertTrue(PhoneAndInputValidator.isValidCustomCode("LPY_001"))
        assertTrue(PhoneAndInputValidator.isValidCustomCode("POL2026"))

        assertFalse(PhoneAndInputValidator.isValidCustomCode(""))
        assertFalse(PhoneAndInputValidator.isValidCustomCode("AB"))
        assertFalse(PhoneAndInputValidator.isValidCustomCode("SAV 2026"))
        assertFalse(PhoneAndInputValidator.isValidCustomCode("SAV/2026"))
        assertFalse(PhoneAndInputValidator.isValidCustomCode("A".repeat(41)))
    }

    @Test
    fun offlineStateMerger_mergesOverdueLoanPolicyAndNewSettingsFields() {
        val base = OfflineBaseSnapshot(
            settings = SocietySettings(),
            loans = listOf(
                LoanRecord(
                    id = "l1",
                    loanCode = "LN-2026-0001",
                    memberId = "m1",
                    memberName = "করিম",
                    principalAmount = 10000.0,
                    totalPayable = 11000.0,
                    remainingBalance = 6000.0,
                    status = "ACTIVE"
                )
            )
        )

        val loanOverdueOp = PendingOperationEntity(
            operationId = "op_loan_overdue",
            transactionId = "tx_loan_overdue",
            entityType = OfflineEntityTypes.LOAN,
            operationType = OfflineOpTypes.UPDATE_STATUS,
            entityId = "l1",
            displayTitle = "মেয়াদোত্তীর্ণ ঋণ",
            payloadJson = """{"newStatus":"OVERDUE","policyNumber":"POL-9001","disbursementMethod":"BKASH","disbursementReference":"BK-7788","disbursementDate":"2026-01-10","endDate":"2026-12-10"}""",
            createdAtMillis = 100L
        )

        val settingsOp = PendingOperationEntity(
            operationId = "op_settings",
            transactionId = "tx_settings",
            entityType = OfflineEntityTypes.SETTINGS,
            operationType = OfflineOpTypes.UPDATE,
            entityId = "society_settings",
            displayTitle = "সেটিংস হালনাগাদ",
            payloadJson = """{"adminMobileBankingNumber":"01791052364","bkashEnabled":true,"nagadEnabled":true,"rocketEnabled":false,"bankDepositEnabled":true,"bankDepositAccounts":[{"bankName":"Islami Bank","accountHolderName":"বন্ধু মহল আস্থা সমিতি","accountNumber":"2050123456","branchName":"Mirpur","routingNumber":"125262988","accountType":"CURRENT","active":true}],"adminNotificationPrefs":{"new_loan":true,"media_comment":false}}""",
            createdAtMillis = 200L
        )

        val merged = OfflineStateMerger.merge(base, listOf(loanOverdueOp, settingsOp))

        val mergedLoan = merged.snapshot.loans.first { it.id == "l1" }
        assertEquals("OVERDUE", mergedLoan.status)
        assertEquals("POL-9001", mergedLoan.policyNumber)
        assertEquals("BKASH", mergedLoan.disbursementMethod)
        assertEquals("BK-7788", mergedLoan.disbursementReference)

        val s = merged.snapshot.settings
        assertEquals("01791052364", s.adminMobileBankingNumber)
        assertTrue(s.bkashEnabled)
        assertTrue(s.nagadEnabled)
        assertFalse(s.rocketEnabled)
        assertTrue(s.bankDepositEnabled)
        assertEquals(1, s.bankDepositAccounts.size)
        assertEquals("Islami Bank", s.bankDepositAccounts.first().bankName)
        assertEquals("2050123456", s.bankDepositAccounts.first().accountNumber)
        assertEquals(true, s.adminNotificationPrefs["new_loan"])
        assertEquals(false, s.adminNotificationPrefs["media_comment"])
    }
}
