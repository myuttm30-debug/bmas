package com.example.util

import com.google.firebase.Timestamp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong
import kotlin.random.Random

object BengaliFormatters {
    private val bnDigits = charArrayOf('০', '১', '২', '৩', '৪', '৫', '৬', '৭', '৮', '৯')
    private val bnMonths = arrayOf(
        "জানুয়ারি", "ফেব্রুয়ারি", "মার্চ", "এপ্রিল", "মে", "জুন",
        "জুলাই", "আগস্ট", "সেপ্টেম্বর", "অক্টোবর", "নভেম্বর", "ডিসেম্বর"
    )

    fun toBengaliDigits(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            if (ch in '0'..'9') {
                sb.append(bnDigits[ch - '0'])
            } else {
                sb.append(ch)
            }
        }
        return sb.toString()
    }

    fun formatCount(value: Int): String = toBengaliDigits(value.toString())

    fun formatLongCount(value: Long): String = toBengaliDigits(value.toString())

    /**
     * Formats BDT currency using standard Bangladeshi comma grouping (e.g., ৳ ১,২৫,৫০০).
     */
    fun formatTaka(amount: Double, symbol: String = "৳", showDecimals: Boolean = false): String {
        val negative = amount < 0
        val absVal = abs(amount)
        val wholePart = if (showDecimals) absVal.toLong() else absVal.roundToLong()
        val formattedWhole = formatSouthAsianGrouping(wholePart)
        val result = if (showDecimals) {
            val decimals = ((absVal - wholePart) * 100).roundToLong().coerceIn(0, 99)
            val decStr = decimals.toString().padStart(2, '0')
            "$formattedWhole.$decStr"
        } else {
            formattedWhole
        }
        val sign = if (negative) "-" else ""
        return "$sign$symbol ${toBengaliDigits(result)}"
    }

    private fun formatSouthAsianGrouping(value: Long): String {
        val digits = value.toString()
        if (digits.length <= 3) return digits
        val lastThree = digits.takeLast(3)
        val remaining = digits.dropLast(3)
        val sb = StringBuilder()
        var count = 0
        for (i in remaining.length - 1 downTo 0) {
            sb.append(remaining[i])
            count++
            if (count == 2 && i != 0) {
                sb.append(',')
                count = 0
            }
        }
        return sb.reverse().toString() + "," + lastThree
    }

    fun todayIsoDate(): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        return sdf.format(Date())
    }

    fun currentYearMonth(): String {
        val sdf = SimpleDateFormat("yyyy-MM", Locale.US)
        return sdf.format(Date())
    }

    fun formatIsoDateBn(isoDate: String): String {
        if (isoDate.isBlank()) return "—"
        val parts = isoDate.split("-")
        if (parts.size == 3) {
            val year = parts[0]
            val monthIdx = (parts[1].toIntOrNull() ?: 1) - 1
            val day = parts[2].toIntOrNull() ?: 1
            val monthName = bnMonths.getOrElse(monthIdx) { parts[1] }
            return "${toBengaliDigits(day.toString())} $monthName ${toBengaliDigits(year)}"
        }
        return toBengaliDigits(isoDate)
    }

    fun formatTimestampBn(timestamp: Timestamp?): String {
        val date = timestamp?.toDate() ?: return "এইমাত্র"
        val cal = java.util.Calendar.getInstance().apply { time = date }
        val day = cal.get(java.util.Calendar.DAY_OF_MONTH)
        val month = bnMonths.getOrElse(cal.get(java.util.Calendar.MONTH)) { "" }
        val year = cal.get(java.util.Calendar.YEAR)
        val hour24 = cal.get(java.util.Calendar.HOUR_OF_DAY)
        val minute = cal.get(java.util.Calendar.MINUTE).toString().padStart(2, '0')
        val period = when {
            hour24 < 6 -> "রাত"
            hour24 < 12 -> "সকাল"
            hour24 < 16 -> "দুপুর"
            hour24 < 19 -> "বিকেল"
            else -> "রাত"
        }
        val hour12 = when {
            hour24 == 0 -> 12
            hour24 > 12 -> hour24 - 12
            else -> hour24
        }
        return "${toBengaliDigits(day.toString())} $month ${toBengaliDigits(year.toString())}, $period ${toBengaliDigits(hour12.toString())}:${toBengaliDigits(minute)}"
    }

    fun generateCode(prefix: String): String {
        val datePart = SimpleDateFormat("yyMMdd", Locale.US).format(Date())
        val randPart = Random.nextInt(1000, 9999)
        return "$prefix-$datePart-$randPart"
    }

    fun generateMemberCode(existingCount: Int): String {
        val seq = (1001 + existingCount + Random.nextInt(0, 50)).toString()
        return "BMAS-$seq"
    }

    // Enum Bengali Labels
    fun memberStatusLabel(status: String): String = when (status) {
        "ACTIVE" -> "সক্রিয়"
        "PENDING" -> "অপেক্ষমাণ"
        "INACTIVE" -> "নিষ্ক্রিয়"
        "REJECTED" -> "প্রত্যাখ্যাত"
        "EXPIRED" -> "মেয়াদ শেষ"
        else -> status
    }

    fun roleLabel(role: String): String = when (role) {
        "SUPER_ADMIN" -> "সুপার এডমিন"
        "MEMBER" -> "সদস্য"
        else -> role
    }

    fun paymentMethodLabel(method: String): String = when (method) {
        "CASH" -> "নগদ"
        "BKASH" -> "বিকাশ"
        "NAGAD" -> "নগদ (Nagad)"
        "ROCKET" -> "রকেট"
        "BANK" -> "ব্যাংক ট্রান্সফার"
        else -> method
    }

    fun txTypeLabel(type: String): String = when (type) {
        "DEPOSIT" -> "সঞ্চয় জমা"
        "WITHDRAWAL" -> "সঞ্চয় উত্তোলন"
        else -> type
    }

    fun loanStatusLabel(status: String): String = when (status) {
        "PENDING" -> "অপেক্ষমাণ"
        "APPROVED" -> "অনুমোদিত"
        "REJECTED" -> "প্রত্যাখ্যাত"
        "ACTIVE" -> "চলমান"
        "OVERDUE" -> "মেয়াদোত্তীর্ণ / বকেয়া"
        "COMPLETED" -> "পরিশোধিত"
        else -> status
    }

    fun expenseCategoryLabel(category: String): String = when (category) {
        "OFFICE_RENT" -> "অফিস ভাড়া"
        "UTILITIES" -> "বিদ্যুৎ ও বিল"
        "STATIONERY" -> "স্টেশনারি"
        "TRANSPORT" -> "যাতায়াত"
        "EVENT" -> "সভা ও অনুষ্ঠান"
        "SALARY" -> "সম্মানী ও বেতন"
        "MAINTENANCE" -> "রক্ষণাবেক্ষণ"
        "MEMBER_FEE" -> "সদস্য ফি"
        "ADMISSION_FEE" -> "ভর্তি ফি"
        "DONATION" -> "অনুদান"
        "SERVICE_CHARGE" -> "সার্ভিস চার্জ"
        "INVESTMENT_RETURN" -> "বিনিয়োগ মুনাফা"
        "FINE" -> "জরিমানা"
        "OTHER" -> "অন্যান্য"
        else -> category
    }

    fun productTypeLabel(type: String): String = when (type) {
        "SAVINGS" -> "সঞ্চয় স্কিম"
        "LOAN" -> "ঋণ পণ্য"
        "FDR" -> "এফডিআর / স্থায়ী আমানত"
        "DPS" -> "ডিপিএস / মাসিক স্কিম"
        else -> type
    }

    fun adjustmentBucketLabel(bucket: String): String = when (bucket) {
        "SAVINGS" -> "মোট সঞ্চয়"
        "LOAN_TAKEN" -> "গৃহীত ঋণ"
        "LOAN_REPAID" -> "ঋণ পরিশোধ"
        else -> bucket
    }

    fun permissionLabel(key: String): String = when (key) {
        "collect_savings" -> "সঞ্চয় ও উত্তোলন সংগ্রহ"
        "manage_loans" -> "ঋণ ও কিস্তি পরিচালনা"
        "manage_expenses" -> "আয়-ব্যয় হিসাব"
        "manage_areas" -> "এলাকা ব্যবস্থাপনা"
        "manage_members" -> "সদস্য তথ্য সম্পাদনা"
        "view_reports" -> "আর্থিক রিপোর্ট দেখা"
        else -> key
    }

    fun requestTypeLabel(type: String): String = when (type) {
        "LOAN" -> "ঋণের আবেদন"
        "WITHDRAWAL" -> "উত্তোলনের আবেদন"
        "OTHER" -> "অন্যান্য আবেদন"
        else -> type
    }

    fun requestStatusLabel(status: String): String = when (status) {
        "PENDING" -> "অপেক্ষমাণ"
        "APPROVED" -> "অনুমোদিত"
        "REJECTED" -> "প্রত্যাখ্যাত"
        else -> status
    }

    fun updateCategoryLabel(category: String): String = when (category) {
        "MEETING" -> "সভা"
        "POLICY" -> "নীতিমালা"
        "DIVIDEND" -> "মুনাফা"
        "EVENT" -> "অনুষ্ঠান"
        "NOTICE" -> "বিজ্ঞপ্তি"
        else -> category
    }

    fun notificationCategoryLabel(category: String): String = when (category) {
        "ANNOUNCEMENT" -> "ঘোষণা"
        "REQUEST_UPDATE" -> "আবেদন আপডেট"
        "LOAN" -> "ঋণ সংক্রান্ত"
        "SAVINGS" -> "সঞ্চয় সংক্রান্ত"
        "FDR" -> "এফডিআর সংক্রান্ত"
        "FDR_OFFER" -> "FDR অফার"
        "SAVINGS_PLAN" -> "সঞ্চয় পরিকল্পনা"
        "DIRECT_MESSAGE" -> "সরাসরি মেসেজ"
        "MISSED_CALL", "CALL" -> "অনলাইন কল"
        "GENERAL" -> "সাধারণ"
        else -> category
    }

    fun fdrOfferInterestStatusLabel(status: String): String = when (status.uppercase()) {
        "PENDING" -> "অপেক্ষমাণ"
        "APPROVED" -> "অনুমোদিত"
        "REJECTED" -> "বাতিল / প্রত্যাখ্যাত"
        "CONVERTED" -> "এফডিআর খোলা হয়েছে"
        else -> status
    }

    fun generateFdrAccountNumber(): String {
        val datePart = SimpleDateFormat("yyMMdd", Locale.US).format(Date())
        val randPart = Random.nextInt(10000, 99999)
        return "FDR-$datePart-$randPart"
    }

    fun fdrStatusLabel(status: String): String = when (status) {
        "ACTIVE" -> "চলমান"
        "MATURED" -> "মেয়াদোত্তীর্ণ"
        "CLOSED" -> "বন্ধ"
        "CANCELLED" -> "বাতিল"
        else -> status
    }

    fun fdrProfitMethodLabel(method: String): String = when (method) {
        "SIMPLE" -> "সরল মুনাফা"
        "COMPOUND_YEARLY" -> "বার্ষিক চক্রবৃদ্ধি"
        "COMPOUND_HALF_YEARLY" -> "ষান্মাসিক চক্রবৃদ্ধি"
        "COMPOUND_QUARTERLY" -> "ত্রৈমাসিক চক্রবৃদ্ধি"
        "COMPOUND_MONTHLY" -> "মাসিক চক্রবৃদ্ধি"
        else -> method
    }

    fun formatPercentBn(rate: Double): String {
        val formatted = if (rate % 1.0 == 0.0) {
            rate.toLong().toString()
        } else {
            String.format(Locale.US, "%.2f", rate).trimEnd('0').trimEnd('.')
        }
        return "${toBengaliDigits(formatted)}%"
    }

    fun generateSmsCode(): String {
        val datePart = SimpleDateFormat("yyMMddHHmmss", Locale.US).format(Date())
        val randPart = Random.nextInt(1000, 9999)
        return "SMS-$datePart-$randPart"
    }

    fun generateBatchId(): String {
        val datePart = SimpleDateFormat("yyMMddHHmm", Locale.US).format(Date())
        val randPart = Random.nextInt(100, 999)
        return "BATCH-$datePart-$randPart"
    }

    fun currentIsoDateTime(): String {
        return SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
    }

    fun formatIsoDateTimeBn(isoDateTime: String): String {
        if (isoDateTime.isBlank()) return "—"
        val parts = isoDateTime.trim().split(" ")
        val datePart = formatIsoDateBn(parts.firstOrNull().orEmpty())
        val timePart = parts.getOrNull(1)?.take(5)
        return if (!timePart.isNullOrBlank()) {
            "$datePart, ${toBengaliDigits(timePart)}"
        } else {
            datePart
        }
    }

    fun smsStatusLabel(status: String): String = when (status.uppercase()) {
        "PENDING" -> "অপেক্ষমাণ"
        "SENDING" -> "পাঠানো হচ্ছে"
        "SENT_TO_NETWORK" -> "পাঠানো হয়েছে"
        "DELIVERED" -> "পাঠানো হয়েছে (ডেলিভারড)"
        "FAILED" -> "ব্যর্থ"
        else -> status
    }

    fun generateMessageCode(): String {
        val datePart = SimpleDateFormat("yyMMddHHmmss", Locale.US).format(Date())
        val randPart = Random.nextInt(1000, 9999)
        return "MSG-$datePart-$randPart"
    }

    fun generateDirectChatMessageCode(): String {
        val datePart = SimpleDateFormat("yyMMddHHmmss", Locale.US).format(Date())
        val randPart = Random.nextInt(1000, 9999)
        return "DCM-$datePart-$randPart"
    }

    fun deliveryModeLabel(mode: String): String = when (mode.uppercase()) {
        "SIM_SMS_ONLY" -> "শুধু সিম এসএমএস"
        "INTERNET_ONLY" -> "শুধু ইন্টারনেট নোটিফিকেশন"
        "BOTH" -> "সিম এসএমএস + ইন্টারনেট উভয়"
        else -> mode
    }

    fun targetTypeLabel(targetType: String): String = when (targetType.uppercase()) {
        "INDIVIDUAL" -> "একক সদস্য"
        "GROUP" -> "নির্বাচিত গ্রুপ"
        "ALL_ACTIVE" -> "সকল সক্রিয় সদস্য"
        else -> targetType
    }

    fun deliveryChannelLabel(channel: String): String = when (channel.uppercase()) {
        "INTERNET_INBOX" -> "অ্যাপ ইনবক্স"
        "FCM_PUSH" -> "পুশ নোটিফিকেশন (FCM)"
        "SIM_SMS" -> "সিম এসএমএস"
        else -> channel
    }

    fun deliveryStatusLabel(status: String): String = when (status.uppercase()) {
        "STORED_ON_SERVER" -> "সার্ভারে সংরক্ষিত"
        "DELIVERED_TO_APP" -> "অ্যাপে পৌঁছেছে"
        "READ" -> "পঠিত"
        "NO_APP_ACCOUNT" -> "অ্যাপ অ্যাকাউন্ট নেই"
        "QUEUED_FOR_PUSH" -> "পুশ কিউতে আছে"
        "FCM_ACCEPTED" -> "FCM গৃহীত"
        "PUSH_DISPLAYED" -> "নোটিফিকেশন প্রদর্শিত"
        "PUSH_FAILED" -> "পুশ ব্যর্থ"
        "NO_FCM_TOKEN" -> "FCM টোকেন নেই"
        "NO_PHONE" -> "ফোন নম্বর নেই"
        else -> smsStatusLabel(status)
    }

    fun paymentStatusLabel(status: String): String = when (status.uppercase()) {
        "INITIATED" -> "শুরু হয়েছে"
        "PENDING" -> "অপেক্ষমাণ"
        "PENDING_VERIFICATION" -> "যাচাই অপেক্ষমাণ"
        "SUCCESS" -> "সফল"
        "FAILED" -> "ব্যর্থ"
        "CANCELLED" -> "বাতিল"
        "REFUNDED" -> "রিফান্ডকৃত"
        else -> status
    }

    fun receiptCategoryLabel(category: String): String = when (category.uppercase()) {
        "SAVINGS_DEPOSIT" -> "সঞ্চয় জমা"
        "LOAN_INSTALLMENT", "LOAN_REPAYMENT" -> "ঋণের কিস্তি"
        "FINE_PAYMENT" -> "জরিমানা পরিশোধ"
        "COMBINED_ONLINE_PAYMENT" -> "সমন্বিত অনলাইন পেমেন্ট"
        "OTHER" -> "অন্যান্য জমা"
        else -> category
    }

    fun adminNotifCategoryLabel(category: String): String = when (category.uppercase()) {
        "SAVINGS_DEPOSIT" -> "সঞ্চয় জমা"
        "SAVINGS_WITHDRAWAL" -> "সঞ্চয় উত্তোলন"
        "LOAN_APPLICATION" -> "ঋণ লেনদেন / আবেদন"
        "MEDIA_COMMENT" -> "ছবিতে মন্তব্য"
        "MEDIA_REPLY" -> "মন্তব্যের উত্তর"
        "MEMBER_APPLICATION" -> "সদস্য আবেদন"
        "SAVINGS_PAYMENT_REQUEST" -> "সঞ্চয় পেমেন্ট"
        "ONLINE_PAYMENT_SUCCESS" -> "সফল পেমেন্ট"
        "COMPLAINT_OR_MESSAGE", "COMPLAINT_MESSAGE" -> "অভিযোগ / বার্তা"
        "DIRECT_MESSAGE" -> "সদস্য চ্যাট মেসেজ"
        "MEMBER_PROFILE_UPDATE" -> "প্রোফাইল পরিবর্তন"
        "FDR_OFFER_INTEREST" -> "FDR অফার আগ্রহ"
        "MISSED_CALL" -> "মিসড অনলাইন কল"
        "OTHER_REQUEST" -> "অন্যান্য অনুরোধ"
        "TEST_PUSH" -> "টেস্ট পুশ"
        else -> "সাধারণ"
    }

    fun generateCallCode(): String {
        val datePart = SimpleDateFormat("yyMMddHHmmss", Locale.US).format(Date())
        val randPart = Random.nextInt(100, 999)
        return "CALL-$datePart-$randPart"
    }

    fun callTypeLabel(callType: String): String = when (callType.uppercase()) {
        "VIDEO" -> "অনলাইন ভিডিও কল"
        "AUDIO" -> "অনলাইন অডিও কল"
        else -> callType
    }

    fun callStatusLabel(status: String): String = when (status.uppercase()) {
        "RINGING" -> "রিং হচ্ছে"
        "ACTIVE" -> "সংযুক্ত"
        "ENDED" -> "সম্পন্ন"
        "REJECTED" -> "প্রত্যাখ্যাত"
        "MISSED" -> "মিসড কল"
        "CANCELLED" -> "বাতিল"
        else -> status
    }

    fun formatDurationSecondsBn(seconds: Long): String {
        val safe = seconds.coerceAtLeast(0L)
        val mins = safe / 60L
        val secs = safe % 60L
        val formatted = if (mins > 0) {
            "${mins.toString().padStart(2, '0')}:${secs.toString().padStart(2, '0')}"
        } else {
            "00:${secs.toString().padStart(2, '0')}"
        }
        return toBengaliDigits(formatted)
    }
}


