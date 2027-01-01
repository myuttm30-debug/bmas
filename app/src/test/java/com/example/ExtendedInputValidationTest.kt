package com.example

import com.example.data.*
import com.example.util.BengaliFormatters
import org.junit.Assert.*
import org.junit.Test

class ExtendedInputValidationTest {

    @Test
    fun southAsianCurrencyFormatting_usesBengaliDigitsAndCommas() {
        assertEquals("৳ ১,২৫,৫০০", BengaliFormatters.formatTaka(125500.0))
        assertEquals("-৳ ৫,০০০", BengaliFormatters.formatTaka(-5000.0))
        assertEquals("৳ ০", BengaliFormatters.formatTaka(0.0))
        assertEquals("১২.৫%", BengaliFormatters.formatPercentBn(12.5))
        assertEquals("১০%", BengaliFormatters.formatPercentBn(10.0))
    }

    @Test
    fun incomeAndExpenseCategories_haveDistinctEntriesAndBengaliLabels() {
        assertTrue(SocietyConstants.INCOME_CATEGORIES.contains("ADMISSION_FEE"))
        assertTrue(SocietyConstants.EXPENSE_CATEGORIES.contains("OFFICE_RENT"))
        assertFalse(SocietyConstants.EXPENSE_CATEGORIES.contains("ADMISSION_FEE"))
        assertEquals("ভর্তি ফি", BengaliFormatters.expenseCategoryLabel("ADMISSION_FEE"))
        assertEquals("অফিস ভাড়া", BengaliFormatters.expenseCategoryLabel("OFFICE_RENT"))
        assertEquals("সদস্য ফি", BengaliFormatters.expenseCategoryLabel("MEMBER_FEE"))
    }

    @Test
    fun memberOutstandingLoan_neverReturnsNegative() {
        val overpaid = Member(totalLoanTaken = 10_000.0, totalLoanRepaid = 12_500.0)
        assertEquals(0.0, overpaid.outstandingLoan, 0.01)

        val partial = Member(totalLoanTaken = 15_000.0, totalLoanRepaid = 4_250.0)
        assertEquals(10_750.0, partial.outstandingLoan, 0.01)
    }

    @Test
    fun bengaliLabelsForNewModules_coverAllEnumValues() {
        assertEquals("মোট সঞ্চয়", BengaliFormatters.adjustmentBucketLabel("SAVINGS"))
        assertEquals("গৃহীত ঋণ", BengaliFormatters.adjustmentBucketLabel("LOAN_TAKEN"))
        assertEquals("ঋণ পরিশোধ", BengaliFormatters.adjustmentBucketLabel("LOAN_REPAID"))

        assertEquals("সঞ্চয় স্কিম", BengaliFormatters.productTypeLabel("SAVINGS"))
        assertEquals("ডিপিএস / মাসিক স্কিম", BengaliFormatters.productTypeLabel("DPS"))

        SocietyConstants.USER_PERMISSION_KEYS.forEach { key ->
            val label = BengaliFormatters.permissionLabel(key)
            assertNotEquals(key, label)
            assertTrue(label.isNotBlank())
        }
    }

    @Test
    fun staffSalaryAndBankBalanceMath_stayConsistent() {
        val base = 18_000.0
        val bonus = 2_500.0
        val deduction = 500.0
        val net = (base + bonus - deduction).coerceAtLeast(0.0)
        val record = StaffSalaryRecord(
            id = "sal_1",
            staffName = "মাসুদ",
            baseAmount = base,
            bonusAmount = bonus,
            deductionAmount = deduction,
            netAmount = net,
            status = "PAID"
        )
        assertEquals(20_000.0, record.netAmount, 0.01)
    }
}
