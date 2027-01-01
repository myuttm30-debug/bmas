package com.example

import com.example.sms.SmsSegmentCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SmsSegmentCalculatorUnitTest {

    @Test
    fun gsm7SingleAndMultiSegmentCalculation() {
        val shortMsg = "Hello Bondhu Mohol Astha Somiti"
        val shortMetrics = SmsSegmentCalculator.calculateMetrics(shortMsg)
        assertFalse(shortMetrics.isUnicode)
        assertEquals(1, shortMetrics.segmentCount)
        assertEquals(160, shortMetrics.maxCharsPerSegment)

        val exact160 = "A".repeat(160)
        assertEquals(1, SmsSegmentCalculator.calculateMetrics(exact160).segmentCount)

        val multi161 = "A".repeat(161)
        val multiMetrics = SmsSegmentCalculator.calculateMetrics(multi161)
        assertEquals(2, multiMetrics.segmentCount)
        assertEquals(153, multiMetrics.maxCharsPerSegment)
    }

    @Test
    fun bengaliUnicodeSingleAndMultiSegmentCalculation() {
        val bnShort = "বন্ধু মহল আস্থা সমিতির মাসিক সঞ্চয় জমা দিন।"
        val bnMetrics = SmsSegmentCalculator.calculateMetrics(bnShort)
        assertTrue(bnMetrics.isUnicode)
        assertEquals(1, bnMetrics.segmentCount)
        assertEquals(70, bnMetrics.maxCharsPerSegment)

        val bnLong = "আ".repeat(71)
        val bnLongMetrics = SmsSegmentCalculator.calculateMetrics(bnLong)
        assertTrue(bnLongMetrics.isUnicode)
        assertEquals(2, bnLongMetrics.segmentCount)
        assertEquals(67, bnLongMetrics.maxCharsPerSegment)
    }

    @Test
    fun phoneNormalizationHandlesBengaliDigitsAndFormatting() {
        assertEquals("01712345678", SmsSegmentCalculator.normalizePhoneNumber("০১৭১২-৩৪৫-৬৭৮"))
        assertEquals("+8801812345678", SmsSegmentCalculator.normalizePhoneNumber("+৮৮০ ১৮১২-৩৪৫৬৭৮"))
        assertTrue(SmsSegmentCalculator.isValidPhoneNumber("০১৭১২৩৪৫৬৭৮"))
        assertTrue(SmsSegmentCalculator.isValidPhoneNumber("+8801712345678"))
        assertFalse(SmsSegmentCalculator.isValidPhoneNumber("123"))
        assertFalse(SmsSegmentCalculator.isValidPhoneNumber("00000000000"))
    }

    @Test
    fun personalizationReplacesBengaliAndEnglishPlaceholders() {
        val template = "প্রিয় {নাম} ({আইডি}), Hello {name} - {memberId}"
        val rendered = SmsSegmentCalculator.personalizeMessage(template, "রহিম উদ্দিন", "BMAS-1005")
        assertEquals("প্রিয় রহিম উদ্দিন (BMAS-1005), Hello রহিম উদ্দিন - BMAS-1005", rendered)
    }
}
