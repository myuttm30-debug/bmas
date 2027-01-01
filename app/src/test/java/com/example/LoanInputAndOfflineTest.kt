package com.example

import com.example.data.LoanRecord
import com.example.offline.OfflineBaseSnapshot
import com.example.offline.OfflineEntityTypes
import com.example.offline.OfflineOpTypes
import com.example.offline.OfflineStateMerger
import com.example.offline.PendingOperationEntity
import com.example.util.PhoneAndInputValidator
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class LoanInputAndOfflineTest {

    @Test
    fun localizedNumberParsingHandlesBanglaAndFormattedAmounts() {
        assertEquals(15000.0, PhoneAndInputValidator.parseLocalizedDouble("১৫০০০")!!, 0.001)
        assertEquals(25500.5, PhoneAndInputValidator.parseLocalizedDouble("৳ ২৫,৫০০.৫")!!, 0.001)
        assertEquals(12, PhoneAndInputValidator.parseLocalizedInt("১২"))
        assertEquals(24, PhoneAndInputValidator.parseLocalizedInt("24"))
        assertNull(PhoneAndInputValidator.parseLocalizedDouble("   "))
        assertNull(PhoneAndInputValidator.parseLocalizedInt("abc"))
    }

    @Test
    fun offlinePendingLoanAppearsAndPersistsAcrossMerge() {
        val existingLoan = LoanRecord(
            id = "old-loan-1",
            loanCode = "LN-261123-1917",
            memberId = "m1",
            memberUserId = "u1",
            memberName = "Abubakarking28",
            memberCode = "BMAS-JEAROQ",
            principalAmount = 12216.0,
            status = "COMPLETED"
        )
        val json = """
            {
              "loanCode": "LN-261125-8821",
              "memberId": "m1",
              "memberUserId": "u1",
              "memberName": "Abubakarking28",
              "memberCode": "BMAS-JEAROQ",
              "principalAmount": 20000.0,
              "interestRate": 5.0,
              "durationMonths": 12,
              "monthlyInstallment": 1750.0,
              "totalPayable": 21000.0,
              "purpose": "ব্যবসা",
              "remarks": "",
              "initialStatus": "PENDING",
              "isAdminCreating": false,
              "applicationDate": "2026-11-25",
              "policyNumber": "LPOL-261125-4411"
            }
        """.trimIndent()

        val op = PendingOperationEntity(
            operationId = "op-loan-1",
            transactionId = "tx-loan-1",
            entityType = OfflineEntityTypes.LOAN,
            operationType = OfflineOpTypes.CREATE,
            entityId = "LN-1764070000000",
            displayTitle = "Abubakarking28 • নতুন ঋণ",
            amountDelta = 20000.0,
            payloadJson = json,
            createdAtMillis = 1764070000000L
        )

        val merged = OfflineStateMerger.merge(
            base = OfflineBaseSnapshot(loans = listOf(existingLoan)),
            pendingOperations = listOf(op)
        )

        assertEquals(2, merged.snapshot.loans.size)
        val newLoan = merged.snapshot.loans.first()
        assertEquals("PENDING", newLoan.status)
        assertEquals("LN-261125-8821", newLoan.loanCode)
        assertNotNull(newLoan.createdAt)
    }
}
