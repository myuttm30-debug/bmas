package com.example.sms

import com.example.data.SavingsLoanReconciliation
import com.example.util.BengaliFormatters

/**
 * Pure formatting and deterministic ID helpers for automatic Member Transaction SMS
 * sent directly from Admin's Android SIM card.
 */
object MemberTransactionSmsFormatter {

    private const val DEFAULT_SOCIETY_NAME = "বন্ধু মহল আস্থা সমিতি"

    fun formatCompactTaka(amount: Double, currencySymbol: String = "৳"): String {
        val safeAmount = SavingsLoanReconciliation.round2(amount.coerceAtLeast(0.0))
        val formattedDigits = BengaliFormatters.formatTaka(safeAmount, symbol = "").trim()
        val sym = currencySymbol.trim().ifBlank { "৳" }
        return "$sym$formattedDigits"
    }

    fun buildSmsDocCode(transactionId: String): String {
        val clean = transactionId.trim()
            .replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
            .take(44)
        return "MEM_$clean".take(48)
    }

    fun buildAccountActivationSmsKey(memberIdOrCode: String): String {
        val raw = memberIdOrCode.trim().ifBlank { "MEMBER" }
        val sanitized = raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
        val body = if (sanitized.length <= 36) {
            sanitized
        } else {
            val suffix = Integer.toHexString(raw.hashCode()).take(8)
            "${sanitized.take(27)}_$suffix"
        }
        return "ACC_$body".take(44)
    }

    fun buildAccountActivationSmsDocCode(memberIdOrCode: String): String =
        buildSmsDocCode(buildAccountActivationSmsKey(memberIdOrCode))

    fun isAccountActivationSmsCode(smsCode: String): Boolean =
        smsCode.trim().startsWith("MEM_ACC_", ignoreCase = true)

    fun extractTransactionKeyFromSmsCode(smsCode: String): String {
        val clean = smsCode.trim()
        return if (clean.startsWith("MEM_")) clean.removePrefix("MEM_") else clean
    }

    fun buildSavingsTransactionSms(
        type: String,
        amount: Double,
        updatedTotalSavings: Double,
        transactionId: String,
        societyName: String = DEFAULT_SOCIETY_NAME,
        currencySymbol: String = "৳"
    ): String {
        val org = societyName.trim().ifBlank { DEFAULT_SOCIETY_NAME }
        val amt = formatCompactTaka(amount, currencySymbol)
        val total = formatCompactTaka(updatedTotalSavings, currencySymbol)
        val tx = transactionId.trim().ifBlank { "N/A" }
        return if (type.trim().equals("WITHDRAWAL", ignoreCase = true)) {
            "প্রিয় সদস্য, আপনার সঞ্চয় হিসাব থেকে $amt উত্তোলন হয়েছে। আপনার বর্তমান মোট সঞ্চয় $total। Transaction ID: $tx। $org।"
        } else {
            "প্রিয় সদস্য, আপনার সঞ্চয় হিসাবে $amt জমা হয়েছে। আপনার বর্তমান মোট সঞ্চয় $total। Transaction ID: $tx। $org।"
        }
    }

    fun buildLoanGrantedSms(
        principalAmount: Double,
        totalPayable: Double,
        monthlyInstallment: Double,
        loanCode: String,
        societyName: String = DEFAULT_SOCIETY_NAME,
        currencySymbol: String = "৳"
    ): String {
        val org = societyName.trim().ifBlank { DEFAULT_SOCIETY_NAME }
        val principal = formatCompactTaka(principalAmount, currencySymbol)
        val total = formatCompactTaka(totalPayable, currencySymbol)
        val monthly = formatCompactTaka(monthlyInstallment, currencySymbol)
        val code = loanCode.trim().ifBlank { "N/A" }
        return "প্রিয় সদস্য, আপনার নামে $principal ঋণ অনুমোদিত ও প্রদান করা হয়েছে (মোট পরিশোধ্য: $total, কিস্তি: $monthly)। Transaction ID: $code। $org।"
    }

    fun buildLoanRepaymentSms(
        loanCode: String,
        paidAmount: Double,
        remainingBalance: Double,
        repaymentCode: String,
        societyName: String = DEFAULT_SOCIETY_NAME,
        currencySymbol: String = "৳"
    ): String {
        val org = societyName.trim().ifBlank { DEFAULT_SOCIETY_NAME }
        val paid = formatCompactTaka(paidAmount, currencySymbol)
        val remaining = formatCompactTaka(remainingBalance, currencySymbol)
        val repCode = repaymentCode.trim().ifBlank { "N/A" }
        val cleanLoan = loanCode.trim().ifBlank { "ঋণ" }
        return "প্রিয় সদস্য, আপনার ঋণের ($cleanLoan) কিস্তি বাবদ $paid জমা হয়েছে। আপনার অবশিষ্ট বকেয়া $remaining। Transaction ID: $repCode। $org।"
    }

    /**
     * Exact Bengali welcome SMS sent automatically after a new member account is created
     * or an applicant's membership request is approved by Super Admin.
     * Never includes any password or secret credential.
     */
    fun buildMemberAccountActivatedSms(
        memberName: String,
        memberCode: String
    ): String {
        val cleanName = memberName.trim().ifBlank { "সদস্য" }
        val cleanCode = memberCode.trim().ifBlank { "প্রযোজ্য নয়" }
        return "প্রিয় $cleanName, বন্ধু মহল আস্থা ক্ষুদ্র ব্যবসায়ী সমিতিতে আপনার অ্যাকাউন্ট সফলভাবে তৈরি ও সক্রিয় হয়েছে। আপনার সদস্য আইডি: $cleanCode। আপনি এখন অ্যাপে লগইন করতে পারবেন। ধন্যবাদ।"
    }
}
