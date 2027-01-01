package com.example

import com.example.data.AdminAlertChannel
import com.example.data.AdminAlertStatus
import com.example.data.AdminTransactionAlertRecord
import com.example.data.AdminTransactionAlertType
import com.example.data.SocietyConstants
import com.example.data.SocietySettings
import com.example.offline.OfflineEntityTypes
import com.example.offline.OfflineOpTypes
import com.example.offline.OfflineBaseSnapshot
import com.example.offline.OfflineStateMerger
import com.example.offline.PendingOperationEntity
import android.app.Activity
import com.example.sms.AdminAlertLogStore
import com.example.sms.DirectSmsEngine
import com.example.sms.MemberSmsDispatchGuard
import com.example.sms.MemberTransactionSmsFormatter
import com.example.viewmodel.mergeAdminTransactionAlerts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdminTransactionAlertTest {

    @Test
    fun societySettings_notificationDefaultsAndSerializationRoundtrip() {
        val defaults = SocietySettings()
        assertTrue(defaults.adminOnlineNotificationEnabled)
        assertFalse(defaults.adminSmsNotificationEnabled)
        assertFalse(defaults.memberAutoSmsEnabled)
        assertTrue(SocietyConstants.DEFAULT_ADMIN_NOTIFICATION_PREFS["savingsDeposit"] == true)
        assertTrue(SocietyConstants.DEFAULT_ADMIN_NOTIFICATION_PREFS["savingsWithdrawal"] == true)

        // Ensure offline merge preserves toggles cleanly
        val op = PendingOperationEntity(
            operationId = "op_settings",
            transactionId = "tx_settings",
            entityType = OfflineEntityTypes.SETTINGS,
            operationType = OfflineOpTypes.UPDATE,
            entityId = "general",
            displayTitle = "Settings",
            payloadJson = """{"adminOnlineNotificationEnabled":false,"adminSmsNotificationEnabled":true,"memberAutoSmsEnabled":true}""",
            createdAtMillis = 1_750_000_000_000L
        )
        val merged = OfflineStateMerger.merge(OfflineBaseSnapshot(), listOf(op))
        assertFalse(merged.snapshot.settings.adminOnlineNotificationEnabled)
        assertTrue(merged.snapshot.settings.adminSmsNotificationEnabled)
        assertTrue(merged.snapshot.settings.memberAutoSmsEnabled)
    }

    @Test
    fun adminAlertSmsTemplate_containsOnlySingleTransactionMetadataAndNoOtherMemberData() {
        val sms = AdminAlertLogStore.buildAdminTransactionAlertSms(
            memberName = "মোঃ করিম মিয়া",
            memberCode = "BMAS-1007",
            transactionType = AdminTransactionAlertType.SAVINGS_DEPOSIT,
            amount = 2500.0,
            transactionId = "SAV-261215-4411",
            dateTimeText = "2026-12-15 14:30"
        )
        assertTrue(sms.contains("সঞ্চয় জমা"))
        assertTrue(sms.contains("মোঃ করিম মিয়া"))
        assertTrue(sms.contains("BMAS-1007"))
        assertTrue(sms.contains("2500"))
        assertTrue(sms.contains("SAV-261215-4411"))
        assertTrue(sms.contains("2026-12-15 14:30"))
        // Must NOT leak other members or aggregate society totals
        assertFalse(sms.contains("মোট সঞ্চয়"))
        assertFalse(sms.contains("অন্যান্য"))

        val wdrSms = AdminAlertLogStore.buildAdminTransactionAlertSms(
            memberName = "সালমা বেগম",
            memberCode = "BMAS-1012",
            transactionType = AdminTransactionAlertType.SAVINGS_WITHDRAWAL,
            amount = 1200.0,
            transactionId = "WDR-261215-9910",
            dateTimeText = "2026-12-15 15:00"
        )
        assertTrue(wdrSms.contains("উত্তোলন"))
        assertTrue(wdrSms.contains("WDR-261215-9910"))

        val loanSms = AdminAlertLogStore.buildAdminTransactionAlertSms(
            memberName = "রহিম উদ্দিন",
            memberCode = "BMAS-1020",
            transactionType = AdminTransactionAlertType.LOAN,
            amount = 15000.0,
            transactionId = "LN-261215-7721",
            dateTimeText = "2026-12-15 16:00"
        )
        assertTrue(loanSms.contains("ঋণ"))
        assertTrue(loanSms.contains("LN-261215-7721"))
    }

    @Test
    fun adminAlertBuckets_jsonSerialization_andMergeDeduplicationWork() {
        val pending = AdminTransactionAlertRecord(
            id = "TX-1",
            alertId = "TX-1",
            transactionId = "TX-1",
            entityDocId = "SAV_1",
            memberName = "করিম",
            memberCode = "BMAS-1",
            transactionType = AdminTransactionAlertType.SAVINGS_DEPOSIT,
            amount = 1000.0,
            dateTimeText = "2026-12-15 10:00",
            channel = AdminAlertChannel.ONLINE_FCM,
            status = AdminAlertStatus.PENDING_ONLINE,
            smsAttempted = false,
            needsOnlineDispatch = true,
            createdAtMs = 1000L,
            updatedAtMs = 1000L
        )
        val sentSms = pending.copy(
            channel = AdminAlertChannel.OFFLINE_SMS,
            status = AdminAlertStatus.SENT_SMS,
            smsAttempted = true,
            needsOnlineDispatch = false,
            recipientPhoneMasked = AdminAlertLogStore.maskPhone("01711223344"),
            updatedAtMs = 2000L
        )
        val failedOnline = pending.copy(
            id = "TX-2",
            alertId = "TX-2",
            transactionId = "TX-2",
            status = AdminAlertStatus.FAILED_ONLINE,
            errorMessage = "Network timeout"
        )

        assertTrue(pending.isPendingBucket())
        assertFalse(pending.isHistorySentBucket())
        assertTrue(sentSms.isHistorySentBucket())
        assertFalse(sentSms.isFailedBucket())
        assertTrue(failedOnline.isFailedBucket())
        assertEquals("017****3344", sentSms.recipientPhoneMasked)

        val serialized = AdminAlertLogStore.serializeAlertsJson(listOf(sentSms, failedOnline))
        val parsed = AdminAlertLogStore.parseAlertsJson(serialized)
        assertEquals(2, parsed.size)
        assertEquals(AdminAlertStatus.SENT_SMS, parsed[0].status)
        assertTrue(parsed[0].smsAttempted)

        // Merge prefers SENT_SMS (higher progress, needsOnlineDispatch=false) over PENDING_ONLINE
        val merged = mergeAdminTransactionAlerts(local = listOf(sentSms), cloud = listOf(pending, failedOnline))
        assertEquals(2, merged.size)
        val tx1 = merged.first { it.transactionId == "TX-1" }
        assertEquals(AdminAlertStatus.SENT_SMS, tx1.status)
        assertFalse(tx1.needsOnlineDispatch)
    }

    @Test
    fun memberTransactionSmsFormatter_formatsDepositWithdrawalLoanAndRepayment() {
        val depSms = MemberTransactionSmsFormatter.buildSavingsTransactionSms(
            type = "DEPOSIT",
            amount = 1500.0,
            updatedTotalSavings = 16800.0,
            transactionId = "SAV-261216-1001"
        )
        assertTrue(depSms.contains("৳১,৫০০ জমা হয়েছে"))
        assertTrue(depSms.contains("মোট সঞ্চয় ৳১৬,৮০০"))
        assertTrue(depSms.contains("Transaction ID: SAV-261216-1001"))
        assertTrue(depSms.contains("বন্ধু মহল আস্থা সমিতি"))

        val wdrSms = MemberTransactionSmsFormatter.buildSavingsTransactionSms(
            type = "WITHDRAWAL",
            amount = 500.0,
            updatedTotalSavings = 16300.0,
            transactionId = "WDR-261216-1002"
        )
        assertTrue(wdrSms.contains("৳৫০০ উত্তোলন হয়েছে"))
        assertTrue(wdrSms.contains("মোট সঞ্চয় ৳১৬,৩০০"))
        assertTrue(wdrSms.contains("Transaction ID: WDR-261216-1002"))

        val loanSms = MemberTransactionSmsFormatter.buildLoanGrantedSms(
            principalAmount = 20000.0,
            totalPayable = 22000.0,
            monthlyInstallment = 2200.0,
            loanCode = "LN-261216-3001"
        )
        assertTrue(loanSms.contains("৳২০,০০০ ঋণ"))
        assertTrue(loanSms.contains("৳২২,০০০"))
        assertTrue(loanSms.contains("৳২,২০০"))
        assertTrue(loanSms.contains("Transaction ID: LN-261216-3001"))

        val repSms = MemberTransactionSmsFormatter.buildLoanRepaymentSms(
            loanCode = "LN-261216-3001",
            paidAmount = 2200.0,
            remainingBalance = 19800.0,
            repaymentCode = "LPY-261216-4001"
        )
        assertTrue(repSms.contains("৳২,২০০ জমা হয়েছে"))
        assertTrue(repSms.contains("অবশিষ্ট বকেয়া ৳১৯,৮০০"))
        assertTrue(repSms.contains("Transaction ID: LPY-261216-4001"))
    }

    @Test
    fun memberSmsDispatchGuard_preventsDuplicatesAcrossRetriesAndPrefixes() {
        val guard = MemberSmsDispatchGuard(initialSentIds = listOf("SAV-ALREADY-SENT"))
        assertTrue(guard.isAlreadySent("SAV-ALREADY-SENT"))
        assertTrue(guard.isAlreadySent("MEM_SAV-ALREADY-SENT"))
        assertFalse(guard.tryAcquireDispatch("SAV-ALREADY-SENT"))
        assertFalse(guard.tryAcquireDispatch("MEM_SAV-ALREADY-SENT"))

        // Acquire new transaction, reject concurrent duplicate while in-flight
        assertTrue(guard.tryAcquireDispatch("SAV-NEW-1"))
        assertFalse(guard.tryAcquireDispatch("SAV-NEW-1"))

        // On carrier failure, release lock so Admin can manually retry later
        guard.markNotSent("SAV-NEW-1")
        assertFalse(guard.isAlreadySent("SAV-NEW-1"))
        assertTrue(guard.tryAcquireDispatch("MEM_SAV-NEW-1"))

        // Once sent, permanently prevent duplicate sends for the same Transaction ID
        guard.markSent("MEM_SAV-NEW-1")
        assertTrue(guard.isAlreadySent("SAV-NEW-1"))
        assertFalse(guard.tryAcquireDispatch("SAV-NEW-1"))

        // Explicit clearSentForRetry allows manual retry if carrier delivery later fails
        guard.clearSentForRetry("MEM_SAV-NEW-1")
        assertFalse(guard.isAlreadySent("SAV-NEW-1"))
        assertTrue(guard.tryAcquireDispatch("SAV-NEW-1"))
    }

    @Test
    fun accountActivationSms_matchesExactBengaliTemplateAndNeverIncludesPassword() {
        val sms = MemberTransactionSmsFormatter.buildMemberAccountActivatedSms(
            memberName = "মোঃ আরিফ হোসেন",
            memberCode = "BMAS-2045"
        )
        val expected = "প্রিয় মোঃ আরিফ হোসেন, বন্ধু মহল আস্থা ক্ষুদ্র ব্যবসায়ী সমিতিতে আপনার অ্যাকাউন্ট সফলভাবে তৈরি ও সক্রিয় হয়েছে। আপনার সদস্য আইডি: BMAS-2045। আপনি এখন অ্যাপে লগইন করতে পারবেন। ধন্যবাদ।"
        assertEquals(expected, sms)
        assertFalse(sms.contains("পাসওয়ার্ড"))
        assertFalse(sms.contains("password", ignoreCase = true))

        val fallbackSms = MemberTransactionSmsFormatter.buildMemberAccountActivatedSms(
            memberName = "   ",
            memberCode = ""
        )
        assertTrue(fallbackSms.contains("প্রিয় সদস্য,"))
        assertTrue(fallbackSms.contains("প্রযোজ্য নয়"))
    }

    @Test
    fun accountActivationSmsDocCode_isDeterministicAndFirestoreCompliant() {
        val idPattern = Regex("^[a-zA-Z0-9_\\-]{4,48}$")
        val code1 = MemberTransactionSmsFormatter.buildAccountActivationSmsDocCode("MEM-1735459200123")
        val code2 = MemberTransactionSmsFormatter.buildAccountActivationSmsDocCode("MEM-1735459200123")
        assertEquals(code1, code2)
        assertTrue(MemberTransactionSmsFormatter.isAccountActivationSmsCode(code1))
        assertTrue(idPattern.matches(code1))

        val longUid = "MEM-veryLongFirebaseUidWithSpecialChars/1234567890ABCDEFGHIJKLMNOPQRST"
        val longCode = MemberTransactionSmsFormatter.buildAccountActivationSmsDocCode(longUid)
        assertTrue(longCode.length <= 48)
        assertTrue(idPattern.matches(longCode))
        assertTrue(MemberTransactionSmsFormatter.isAccountActivationSmsCode(longCode))

        val longUid2 = "MEM-veryLongFirebaseUidWithSpecialChars/1234567890DIFFERENT_SUFFIX"
        val longCode2 = MemberTransactionSmsFormatter.buildAccountActivationSmsDocCode(longUid2)
        assertFalse(longCode == longCode2)
    }

    @Test
    fun accountActivationSmsDispatchGuard_preventsDuplicatesAndAllowsPendingOrFailedRetry() {
        val docCode = MemberTransactionSmsFormatter.buildAccountActivationSmsDocCode("MEM-9001")
        val txKey = MemberTransactionSmsFormatter.buildAccountActivationSmsKey("MEM-9001")
        val guard = MemberSmsDispatchGuard()

        assertTrue(guard.tryAcquireDispatch(txKey))
        // Concurrent/duplicate dispatch with docCode must be rejected
        assertFalse(guard.tryAcquireDispatch(docCode))

        // Pending / carrier failure releases lock so Admin can retry later
        guard.markNotSent(docCode)
        assertFalse(guard.isAlreadySent(txKey))
        assertTrue(guard.tryAcquireDispatch(docCode))

        // Once sent to network/delivered, duplicate is permanently blocked
        guard.markSent(docCode)
        assertTrue(guard.isAlreadySent(txKey))
        assertTrue(guard.isAlreadySent(docCode))
        assertFalse(guard.tryAcquireDispatch(txKey))
        assertFalse(guard.tryAcquireDispatch(docCode))
    }

    @Test
    fun smsStatusLabel_returnsClearBengaliStatusesForPendingSentAndFailed() {
        assertEquals("অপেক্ষমাণ", com.example.util.BengaliFormatters.smsStatusLabel("PENDING"))
        assertEquals("পাঠানো হচ্ছে", com.example.util.BengaliFormatters.smsStatusLabel("SENDING"))
        assertEquals("পাঠানো হয়েছে", com.example.util.BengaliFormatters.smsStatusLabel("SENT_TO_NETWORK"))
        assertTrue(com.example.util.BengaliFormatters.smsStatusLabel("DELIVERED").startsWith("পাঠানো হয়েছে"))
        assertEquals("ব্যর্থ", com.example.util.BengaliFormatters.smsStatusLabel("FAILED"))
    }

    @Test
    fun deliveryReportEvaluation_neverFalselyReportsDeliveredWhenPhoneOffOrUnreachable() {
        assertEquals("DELIVERED", DirectSmsEngine.evaluateDeliveryReportStatus(Activity.RESULT_OK, 0))
        assertEquals("DELIVERED", DirectSmsEngine.evaluateDeliveryReportStatus(Activity.RESULT_OK, null))
        // 0x20..0x3F (32..63): phone switched off / unreachable while SMSC retries
        assertEquals("PENDING_DELIVERY", DirectSmsEngine.evaluateDeliveryReportStatus(Activity.RESULT_OK, 32))
        assertEquals("PENDING_DELIVERY", DirectSmsEngine.evaluateDeliveryReportStatus(Activity.RESULT_OK, 63))
        // >= 0x40 (64+) or non-OK resultCode: delivery failure
        assertEquals("FAILED", DirectSmsEngine.evaluateDeliveryReportStatus(Activity.RESULT_OK, 64))
        assertEquals("FAILED", DirectSmsEngine.evaluateDeliveryReportStatus(Activity.RESULT_OK, 96))
        assertEquals("FAILED", DirectSmsEngine.evaluateDeliveryReportStatus(Activity.RESULT_CANCELED, 0))
    }
}
