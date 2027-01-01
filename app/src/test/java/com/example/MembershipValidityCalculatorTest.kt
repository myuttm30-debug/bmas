package com.example

import com.example.data.Member
import com.example.data.MembershipValidityHistoryEntry
import com.example.util.MembershipValidityCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MembershipValidityCalculatorTest {

    @Test
    fun `calculateExpiryDate handles months years and calendar month-end clamping`() {
        assertEquals("2026-08-29", MembershipValidityCalculator.calculateExpiryDate("2026-05-29", "MONTHS", 3))
        assertEquals("2026-11-29", MembershipValidityCalculator.calculateExpiryDate("2026-05-29", "MONTHS", 6))
        assertEquals("2027-05-29", MembershipValidityCalculator.calculateExpiryDate("2026-05-29", "YEARS", 1))
        assertEquals("2028-05-29", MembershipValidityCalculator.calculateExpiryDate("2026-05-29", "YEARS", 2))
        // Month-end clamping: Jan 31 + 1 month in non-leap year -> Feb 28
        assertEquals("2026-02-28", MembershipValidityCalculator.calculateExpiryDate("2026-01-31", "MONTHS", 1))
        // Leap year: Jan 31 + 1 month in 2024 -> Feb 29
        assertEquals("2024-02-29", MembershipValidityCalculator.calculateExpiryDate("2024-01-31", "MONTHS", 1))
        // Leap day + 1 year -> Feb 28
        assertEquals("2025-02-28", MembershipValidityCalculator.calculateExpiryDate("2024-02-29", "YEARS", 1))
        // NONE or zero returns empty
        assertEquals("", MembershipValidityCalculator.calculateExpiryDate("2026-05-29", "NONE", 6))
        assertEquals("", MembershipValidityCalculator.calculateExpiryDate("2026-05-29", "MONTHS", 0))
    }

    @Test
    fun `daysBetweenIso calculates exact signed days across leap years`() {
        assertEquals(0, MembershipValidityCalculator.daysBetweenIso("2026-11-29", "2026-11-29"))
        assertEquals(10, MembershipValidityCalculator.daysBetweenIso("2026-11-29", "2026-12-09"))
        assertEquals(-5, MembershipValidityCalculator.daysBetweenIso("2026-11-29", "2026-11-24"))
        assertEquals(366, MembershipValidityCalculator.daysBetweenIso("2024-01-01", "2025-01-01"))
        assertNull(MembershipValidityCalculator.daysBetweenIso("invalid", "2026-11-29"))
    }

    @Test
    fun `evaluate transitions active member to EXPIRED after expiry date while preserving INACTIVE and PENDING`() {
        val activeMember = Member(
            id = "m1",
            status = "ACTIVE",
            membershipValidityType = "YEARS",
            membershipDurationValue = 1,
            membershipStartDate = "2025-11-29",
            membershipExpiryDate = "2026-11-28"
        )
        val expiredEval = MembershipValidityCalculator.evaluate(activeMember, "2026-11-29")
        assertEquals("EXPIRED", expiredEval.effectiveStatus)
        assertTrue(expiredEval.isExpired)
        assertFalse(expiredEval.isExpiringSoon)
        assertEquals(-1, expiredEval.daysRemaining)

        // Due today is NOT expired yet, but expiring soon
        val dueTodayEval = MembershipValidityCalculator.evaluate(activeMember, "2026-11-28")
        assertEquals("ACTIVE", dueTodayEval.effectiveStatus)
        assertFalse(dueTodayEval.isExpired)
        assertTrue(dueTodayEval.isExpiringSoon)
        assertEquals(0, dueTodayEval.daysRemaining)

        // INACTIVE stays INACTIVE even if expiry date is in the past
        val inactiveMember = activeMember.copy(status = "INACTIVE")
        val inactiveEval = MembershipValidityCalculator.evaluate(inactiveMember, "2026-12-10")
        assertEquals("INACTIVE", inactiveEval.effectiveStatus)
        assertTrue(inactiveEval.isExpired)

        // PENDING stays PENDING
        val pendingMember = activeMember.copy(status = "PENDING")
        val pendingEval = MembershipValidityCalculator.evaluate(pendingMember, "2026-12-10")
        assertEquals("PENDING", pendingEval.effectiveStatus)
    }

    @Test
    fun `computeRenewalStartDate extends from active future expiry or starts from today if expired`() {
        assertEquals("2026-12-15", MembershipValidityCalculator.computeRenewalStartDate("2026-12-15", "2026-11-29"))
        assertEquals("2026-11-29", MembershipValidityCalculator.computeRenewalStartDate("2026-10-01", "2026-11-29"))
        assertEquals("2026-11-29", MembershipValidityCalculator.computeRenewalStartDate("", "2026-11-29"))
    }

    @Test
    fun `appendHistoryBounded preserves renewal records and caps list at maxEntries`() {
        var list = emptyList<MembershipValidityHistoryEntry>()
        for (i in 1..30) {
            val entry = MembershipValidityCalculator.buildHistoryEntry(
                actionType = "RENEW",
                validityType = "MONTHS",
                durationValue = 6,
                startDate = "2026-01-01",
                previousExpiryDate = "2026-01-01",
                newExpiryDate = "2026-07-01",
                changedBy = "admin1",
                changedByName = "Admin",
                changedAt = "2026-01-01T00:00:00Z",
                notes = "Entry $i"
            )
            list = MembershipValidityCalculator.appendHistoryBounded(list, entry, maxEntries = 25)
        }
        assertEquals(25, list.size)
        assertEquals("Entry 6", list.first().notes)
        assertEquals("Entry 30", list.last().notes)
    }
}
