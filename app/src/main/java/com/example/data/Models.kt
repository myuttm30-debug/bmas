package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

@Keep
@IgnoreExtraProperties
data class AdminRecord(
    @DocumentId val id: String = "",
    val uid: String = "",
    val username: String = "",
    val email: String = "",
    val phone: String = "",
    val name: String = "",
    val grantedBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MembershipValidityHistoryEntry(
    val actionType: String = "INITIAL", // INITIAL | RENEW | EDIT | AUTO_EXPIRE | DEACTIVATE
    val validityType: String = "NONE",  // NONE | MONTHS | YEARS | CUSTOM_DATE
    val durationValue: Int = 0,
    val startDate: String = "",
    val previousExpiryDate: String = "",
    val newExpiryDate: String = "",
    val changedBy: String = "",
    val changedByName: String = "",
    val changedAt: String = "",
    val notes: String = ""
)

@Keep
@IgnoreExtraProperties
data class Member(
    @DocumentId val id: String = "",
    val userId: String = "",
    val memberCode: String = "",
    val name: String = "",
    val username: String = "",
    val email: String = "",
    val phone: String = "",
    val address: String = "",
    val role: String = "MEMBER",
    val status: String = "PENDING",
    val mustChangePassword: Boolean = false,
    val loginEnabled: Boolean = true,
    val joiningDate: String = "",
    val totalSavings: Double = 0.0,
    val totalLoanTaken: Double = 0.0,
    val totalLoanRepaid: Double = 0.0,
    val photoUrl: String? = null,
    val normalizedPhone: String = "",
    val normalizedEmail: String = "",
    val preCreated: Boolean = false,
    val accountLinked: Boolean = true,
    val commentsDisabled: Boolean = false,
    val nameEn: String = "",
    val fatherName: String = "",
    val motherName: String = "",
    val dateOfBirth: String = "",
    val gender: String = "",
    val bloodGroup: String = "",
    val occupation: String = "",
    val nidNumber: String = "",
    val presentAddress: String = "",
    val permanentAddress: String = "",
    val areaId: String = "",
    val areaName: String = "",
    val accountNumber: String = "",
    val admissionFee: Double = 0.0,
    val initialDeposit: Double = 0.0,
    val notes: String = "",
    val permissions: Map<String, Boolean> = emptyMap(),
    val updatedBy: String = "",
    val clientMutationId: String = "",
    val policyNumber: String = "",
    val policyStartDate: String = "",
    val policyEndDate: String = "",
    val policyStatus: String = "ACTIVE",
    val nomineesCount: Long = 0L,
    val scheduledSavingsDue: Double = 0.0,
    val pendingFineAmount: Double = 0.0,
    val fineReason: String = "",
    val specialPayableEnabled: Boolean = false,
    val specialPayableAmount: Double = 0.0,
    val membershipValidityType: String = "",
    val membershipDurationValue: Int = 0,
    val membershipStartDate: String = "",
    val membershipExpiryDate: String = "",
    val membershipRenewedCount: Int = 0,
    val membershipLastRenewedAt: String = "",
    val membershipHistory: List<MembershipValidityHistoryEntry> = emptyList(),
    val rejectionReason: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val outstandingLoan: Double
        get() = (totalLoanTaken - totalLoanRepaid).coerceAtLeast(0.0)

    fun effectiveMemberStatus(todayIso: String = com.example.util.BengaliFormatters.todayIsoDate()): String =
        com.example.util.MembershipValidityCalculator.evaluate(this, todayIso).effectiveStatus
}

@Keep
@IgnoreExtraProperties
data class MemberApplication(
    @DocumentId val id: String = "",
    val applicationCode: String = "",
    val applicantUid: String = "",
    val fullName: String = "",
    val username: String = "",
    val normalizedUsername: String = "",
    val email: String = "",
    val normalizedEmail: String = "",
    val phone: String = "",
    val normalizedPhone: String = "",
    val photoUrl: String = "",
    val authProvider: String = "GOOGLE",
    val address: String = "",
    val occupation: String = "",
    val notes: String = "",
    val status: String = "PENDING",
    val rejectionReason: String = "",
    val approvedMemberUid: String = "",
    val approvedMemberCode: String = "",
    val reviewedBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PasswordResetRequest(
    @DocumentId val id: String = "",
    val requestCode: String = "",
    val targetUid: String = "",
    val memberCode: String = "",
    val fullName: String = "",
    val username: String = "",
    val normalizedUsername: String = "",
    val phone: String = "",
    val normalizedPhone: String = "",
    val identityNote: String = "",
    val status: String = "PENDING",
    val rejectionReason: String = "",
    val handledBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SavingsTransaction(
    @DocumentId val id: String = "",
    val transactionCode: String = "",
    val memberId: String = "",
    val memberUserId: String = "",
    val memberName: String = "",
    val memberCode: String = "",
    val type: String = "DEPOSIT",
    val amount: Double = 0.0,
    val paymentMethod: String = "CASH",
    val depositDate: String = "",
    val description: String = "",
    val recordedBy: String = "",
    val recordedByName: String = "",
    val receiptNumber: String = "",
    val paymentRecordId: String = "",
    val clientMutationId: String = "",
    val status: String = "COMPLETED",
    val savingsType: String = "",
    val durationCount: Int = 0,
    val durationUnit: String = "",
    val startDate: String = "",
    val endDate: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class LoanRecord(
    @DocumentId val id: String = "",
    val loanCode: String = "",
    val memberId: String = "",
    val memberUserId: String = "",
    val memberName: String = "",
    val memberCode: String = "",
    val principalAmount: Double = 0.0,
    val interestRate: Double = 5.0,
    val durationMonths: Long = 12L,
    val monthlyInstallment: Double = 0.0,
    val totalPayable: Double = 0.0,
    val paidAmount: Double = 0.0,
    val remainingBalance: Double = 0.0,
    val purpose: String = "",
    val remarks: String = "",
    val status: String = "PENDING",
    val applicationDate: String = "",
    val approvedBy: String? = null,
    val policyNumber: String = "",
    val disbursementMethod: String = "CASH",
    val disbursementReference: String = "",
    val disbursementDate: String = "",
    val endDate: String = "",
    val disbursementRemarks: String = "",
    val memberReceiptConfirmed: Boolean = false,
    val memberReceiptConfirmedAt: String = "",
    val clientMutationId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class LoanRepayment(
    @DocumentId val id: String = "",
    val repaymentCode: String = "",
    val loanId: String = "",
    val memberId: String = "",
    val memberUserId: String = "",
    val memberName: String = "",
    val amount: Double = 0.0,
    val paymentMethod: String = "CASH",
    val paymentDate: String = "",
    val remarks: String = "",
    val recordedBy: String = "",
    val receiptNumber: String = "",
    val policyNumber: String = "",
    val clientMutationId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Expense(
    @DocumentId val id: String = "",
    val expenseCode: String = "",
    val category: String = "OTHER",
    val amount: Double = 0.0,
    val expenseDate: String = "",
    val description: String = "",
    val recordedBy: String = "",
    val recordedByName: String = "",
    val entryType: String = "EXPENSE",
    val source: String = "",
    val clientMutationId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MemberRequest(
    @DocumentId val id: String = "",
    val requestCode: String = "",
    val memberId: String = "",
    val memberUserId: String = "",
    val memberName: String = "",
    val memberCode: String = "",
    val requestType: String = "LOAN",
    val amount: Double = 0.0,
    val durationMonths: Long = 0L,
    val reason: String = "",
    val status: String = "PENDING",
    val adminComment: String = "",
    val reviewedBy: String? = null,
    val requestDate: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class NotificationItem(
    @DocumentId val id: String = "",
    val title: String = "",
    val message: String = "",
    val targetType: String = "ALL",
    val targetUserId: String = "ALL",
    val targetMemberName: String = "সকল সদস্য",
    val category: String = "ANNOUNCEMENT",
    val deepLinkType: String = "",
    val deepLinkId: String = "",
    val readByUids: List<String> = emptyList(),
    val createdBy: String = "",
    val createdByName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SocietyUpdate(
    @DocumentId val id: String = "",
    val title: String = "",
    val content: String = "",
    val category: String = "NOTICE",
    val published: Boolean = true,
    val authorId: String = "",
    val authorName: String = "",
    val imageUrl: String? = null,
    val storagePath: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SocietySettings(
    @DocumentId val id: String = "general",
    val societyNameBn: String = "বন্ধু মহল আস্থা সমিতি",
    val societyNameEn: String = "Bondhu Mohol Astha Somiti",
    val logoUri: String = "",
    val contactPhone: String = "+880 1700-000000",
    val contactEmail: String = "contact@asthasomiti.org",
    val address: String = "ঢাকা, বাংলাদেশ",
    val currencyCode: String = "BDT",
    val currencySymbol: String = "৳",
    val defaultInterestRate: Double = 5.0,
    val monthlySavingsTarget: Double = 1000.0,
    val allowMemberLoanRequests: Boolean = true,
    val allowMemberWithdrawals: Boolean = true,
    val memberHomepageEnabled: Boolean = false,
    val mediaCommentsEnabled: Boolean = true,
    val logoHistory: List<String> = emptyList(),
    val iconPreset: String = "DEFAULT",
    val appTaglineBn: String = "একতা, সঞ্চয় ও পারস্পরিক আস্থার নির্ভরযোগ্য প্রতীক",
    val adminMobileBankingNumber: String = "01791052364",
    val bkashEnabled: Boolean = true,
    val nagadEnabled: Boolean = false,
    val rocketEnabled: Boolean = false,
    val bankDepositEnabled: Boolean = false,
    val bankDepositAccounts: List<AdminBankDepositInfo> = emptyList(),
    val adminNotificationPrefs: Map<String, Boolean> = SocietyConstants.DEFAULT_ADMIN_NOTIFICATION_PREFS,
    val adminOnlineNotificationEnabled: Boolean = true,
    val adminSmsNotificationEnabled: Boolean = false,
    val memberAutoSmsEnabled: Boolean = false,
    val savingsProfitRatePrimary: Double = 10.0,
    val savingsProfitRateSecondary: Double = 20.0,
    val savingsCalculatorRuleNote: String = "বিশেষ নির্দেশনা: লাভের হিসাবটি এখানে মোট জমাকৃত আসলের ওপর সরল ১০% বা ২০% হিসেবে দেখানো হয়েছে। এটি প্রকৃত চুক্তিভিত্তিক মুনাফার নিশ্চয়তা নয়।",
    val memberCallEnabled: Boolean = true,
    val memberDirectChatEnabled: Boolean = true,
    val adminContactHoursNote: String = "প্রতিদিন সকাল ৯:০০ – রাত ৯:০০ পর্যন্ত",
    val onlineCallEnabled: Boolean = true,
    val turnServerUrl: String = "",
    val turnUsername: String = "",
    val turnPassword: String = "",
    val updatedBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ActivityLog(
    @DocumentId val id: String = "",
    val action: String = "",
    val entityType: String = "",
    val entityId: String = "",
    val details: String = "",
    val actorId: String = "",
    val actorName: String = "",
    val actorRole: String = "SUPER_ADMIN",
    @ServerTimestamp val createdAt: Timestamp? = null
)

data class DashboardStats(
    val totalMembers: Int = 0,
    val activeMembers: Int = 0,
    val pendingMembers: Int = 0,
    val totalSavings: Double = 0.0,
    val totalDeposits: Double = 0.0,
    val totalWithdrawals: Double = 0.0,
    val totalLoanDistribution: Double = 0.0,
    val totalLoanRepaid: Double = 0.0,
    val totalOutstandingLoans: Double = 0.0,
    val totalExpenses: Double = 0.0,
    val availableBalance: Double = 0.0,
    val pendingRequestsCount: Int = 0,
    val pendingLoansCount: Int = 0,
    val monthlyDeposits: Double = 0.0,
    val monthlyWithdrawals: Double = 0.0,
    val monthlyLoansDisbursed: Double = 0.0,
    val monthlyRepayments: Double = 0.0,
    val monthlyExpenses: Double = 0.0,
    val totalOtherIncome: Double = 0.0,
    val monthlyOtherIncome: Double = 0.0,
    val isPendingLocalBalance: Boolean = false,
    val pendingSyncCount: Int = 0
)

enum class UserAccessState {
    LOADING,
    SUPER_ADMIN,
    ACTIVE_MEMBER,
    WAITING_HOMEPAGE_ACTIVATION,
    MEMBER_APPLICATION_FORM,
    NEEDS_REGISTRATION,
    PENDING_APPROVAL,
    APPLICATION_REJECTED,
    ACCOUNT_INACTIVE,
    ERROR
}

enum class MemberGateFailureReason {
    NONE,
    NOT_FOUND,
    DUPLICATE_EMAIL,
    EMAIL_NOT_VERIFIED,
    ALREADY_LINKED_OTHER_UID,
    PERMISSION_DENIED,
    NETWORK_ERROR
}

data class MemberGateDiagnostic(
    val reason: MemberGateFailureReason = MemberGateFailureReason.NONE,
    val signedInEmail: String = "",
    val matchingCodes: List<String> = emptyList(),
    val linkedMemberCode: String = "",
    val detailMessage: String = ""
)

object SocietyConstants {
    val PAYMENT_METHODS = listOf("CASH", "BKASH", "NAGAD", "ROCKET", "BANK")
    val EXPENSE_CATEGORIES = listOf(
        "OFFICE_RENT", "UTILITIES", "STATIONERY", "TRANSPORT",
        "EVENT", "SALARY", "MAINTENANCE", "OTHER"
    )
    val INCOME_CATEGORIES = listOf(
        "MEMBER_FEE", "ADMISSION_FEE", "DONATION",
        "SERVICE_CHARGE", "INVESTMENT_RETURN", "FINE", "OTHER"
    )
    val ALL_FINANCE_CATEGORIES = (EXPENSE_CATEGORIES + INCOME_CATEGORIES).distinct()
    val ENTRY_TYPES = listOf("EXPENSE", "INCOME")
    val UPDATE_CATEGORIES = listOf("NOTICE", "MEETING", "POLICY", "DIVIDEND", "EVENT")
    val LOAN_STATUSES = listOf("PENDING", "APPROVED", "ACTIVE", "OVERDUE", "COMPLETED", "REJECTED")
    val REQUEST_TYPES = listOf("LOAN", "WITHDRAWAL", "OTHER")
    val ONLINE_PAYMENT_PROVIDERS = listOf("BKASH", "NAGAD", "ROCKET", "BANK")
    val PAYMENT_STATUSES = listOf("INITIATED", "PENDING_VERIFICATION", "SUCCESS", "FAILED", "CANCELLED", "REFUNDED")
    val DISBURSEMENT_METHODS = listOf("CASH", "BKASH", "NAGAD", "ROCKET", "BANK")
    val DEFAULT_ADMIN_NOTIFICATION_PREFS = mapOf(
        "savingsDeposit" to true,
        "savingsWithdrawal" to true,
        "loanApplication" to true,
        "mediaComment" to true,
        "mediaReply" to true,
        "memberApplication" to true,
        "savingsPaymentRequest" to true,
        "onlinePaymentSuccess" to true,
        "complaintOrMessage" to true,
        "directMessage" to true,
        "memberProfileUpdate" to true,
        "fdrOfferInterest" to true,
        "missedCall" to true,
        "otherRequests" to true
    )
    val ADMIN_NOTIFICATION_PREF_LABELS = listOf(
        "savingsDeposit" to "নতুন সঞ্চয় জমা লেনদেন",
        "savingsWithdrawal" to "নতুন সঞ্চয় উত্তোলন লেনদেন",
        "loanApplication" to "নতুন ঋণের আবেদন / ঋণ লেনদেন",
        "mediaComment" to "নতুন ছবি/মিডিয়া কমেন্ট",
        "mediaReply" to "কমেন্টের নতুন রিপ্লাই",
        "memberApplication" to "নতুন সদস্য নিবন্ধন আবেদন",
        "savingsPaymentRequest" to "নতুন সঞ্চয় পেমেন্ট অনুরোধ",
        "onlinePaymentSuccess" to "অনলাইন পেমেন্ট সম্পন্ন",
        "complaintOrMessage" to "নতুন অভিযোগ বা সহায়তা বার্তা",
        "directMessage" to "সদস্য-এডমিন সরাসরি চ্যাট মেসেজ",
        "memberProfileUpdate" to "সদস্য প্রোফাইল পরিবর্তন",
        "fdrOfferInterest" to "নতুন FDR অফার আগ্রহ অনুরোধ",
        "missedCall" to "মিসড অনলাইন কল",
        "otherRequests" to "অন্যান্য অনুরোধ ও পাসওয়ার্ড রিসেট"
    )
    val CALL_TYPES = listOf("AUDIO", "VIDEO")
    val CALL_STATUSES = listOf("RINGING", "ACTIVE", "ENDED", "REJECTED", "MISSED", "CANCELLED")
    val FDR_STATUSES = listOf("ACTIVE", "MATURED", "CLOSED", "CANCELLED")
    val FDR_PROFIT_METHODS = listOf(
        "SIMPLE",
        "COMPOUND_YEARLY",
        "COMPOUND_HALF_YEARLY",
        "COMPOUND_QUARTERLY",
        "COMPOUND_MONTHLY"
    )
    val FDR_OFFER_PROFIT_RATE_TYPES = listOf("FIXED", "RANGE")
    val FDR_OFFER_DURATION_UNITS = listOf("MONTHS", "YEARS")
    val FDR_OFFER_STATUSES = listOf("PUBLISHED", "UNPUBLISHED", "CANCELLED")
    val FDR_OFFER_INTEREST_STATUSES = listOf("PENDING", "APPROVED", "REJECTED", "CONVERTED")
    val SMS_STATUSES = listOf("PENDING", "SENDING", "SENT_TO_NETWORK", "DELIVERED", "FAILED")
    val MESSAGE_TARGET_TYPES = listOf("INDIVIDUAL", "GROUP", "ALL_ACTIVE")
    val MESSAGE_DELIVERY_MODES = listOf("SIM_SMS_ONLY", "INTERNET_ONLY", "BOTH")
    val DELIVERY_CHANNELS = listOf("INTERNET_INBOX", "FCM_PUSH", "SIM_SMS")
    val MEDIA_CATEGORIES = listOf("PHOTO", "POSTER", "NOTICE", "EVENT", "ANNOUNCEMENT", "DOCUMENT")
    val MEDIA_STATUSES = listOf("PUBLISHED", "DRAFT")
    val MEDIA_AUDIENCE_TYPES = listOf("ALL", "SELECTED")
    val GENDERS = listOf("পুরুষ", "মহিলা", "অন্যান্য")
    val BLOOD_GROUPS = listOf("A+", "A-", "B+", "B-", "O+", "O-", "AB+", "AB-")
    val PRODUCT_TYPES = listOf("SAVINGS", "LOAN", "FDR", "DPS")
    val LOGO_ICON_PRESETS = listOf("DEFAULT", "SHIELD_HANDS", "CRESCENT_STAR", "BANK_VAULT", "COMMUNITY_TREE")
    val USER_PERMISSION_KEYS = listOf(
        "collect_savings", "manage_loans", "manage_expenses",
        "manage_areas", "manage_members", "view_reports"
    )
    val MEMBERSHIP_VALIDITY_TYPES = listOf("MONTHS", "YEARS", "CUSTOM_DATE", "NONE")
    val SAVINGS_PLAN_STATUSES = listOf("PUBLISHED", "UNPUBLISHED")
    val SAVINGS_PLAN_AUDIENCE_TYPES = listOf("ALL", "SELECTED_MEMBERS", "SINGLE_MEMBER", "GROUP")
}

@Keep
@IgnoreExtraProperties
data class FdrAccount(
    @DocumentId val id: String = "",
    val fdrAccountNumber: String = "",
    val memberId: String = "",
    val memberUserId: String = "",
    val memberCode: String = "",
    val memberName: String = "",
    val depositAmount: Double = 0.0,
    val openingDate: String = "",
    val maturityDate: String = "",
    val durationMonths: Long = 12L,
    val annualInterestRate: Double = 10.0,
    val profitCalculationMethod: String = "SIMPLE",
    val expectedProfit: Double = 0.0,
    val maturityAmount: Double = 0.0,
    val paymentMethod: String = "CASH",
    val notes: String = "",
    val status: String = "ACTIVE",
    val closedDate: String? = null,
    val closureRemarks: String = "",
    val closedBy: String? = null,
    val createdBy: String = "",
    val createdByName: String = "",
    val clientMutationId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    /**
     * Dynamically reflects MATURED status once maturityDate is reached for an ACTIVE account.
     */
    fun effectiveStatus(todayIso: String = com.example.util.BengaliFormatters.todayIsoDate()): String {
        return if (status == "ACTIVE" && maturityDate.isNotBlank() && maturityDate <= todayIso) {
            "MATURED"
        } else {
            status
        }
    }
}

data class FdrSummaryStats(
    val totalAccounts: Int = 0,
    val activeAccounts: Int = 0,
    val maturedAccounts: Int = 0,
    val closedAccounts: Int = 0,
    val cancelledAccounts: Int = 0,
    val totalDeposits: Double = 0.0,
    val totalExpectedProfit: Double = 0.0,
    val totalMaturityAmount: Double = 0.0
)

@Keep
@IgnoreExtraProperties
data class SmsLogRecord(
    @DocumentId val id: String = "",
    val smsCode: String = "",
    val batchId: String = "",
    val recipientMemberId: String = "",
    val recipientMemberCode: String = "",
    val recipientName: String = "",
    val phoneNumber: String = "",
    val subject: String = "",
    val message: String = "",
    val simSlotIndex: Int = 0,
    val simDisplayName: String = "ডিফল্ট সিম",
    val segmentCount: Int = 1,
    val status: String = "PENDING",
    val errorMessage: String = "",
    val attemptCount: Int = 0,
    val sentDateTime: String = "",
    val sentBy: String = "",
    val sentByName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
    @get:com.google.firebase.firestore.Exclude val isSyncedToCloud: Boolean = true,
    @get:com.google.firebase.firestore.Exclude val localCreatedAtMs: Long = 0L
) {
    fun effectiveSortMillis(): Long {
        return createdAt?.toDate()?.time?.takeIf { it > 0L }
            ?: localCreatedAtMs.takeIf { it > 0L }
            ?: 0L
    }
}

data class SimCardInfo(
    val subscriptionId: Int = -1,
    val slotIndex: Int = 0,
    val displayName: String = "ডিফল্ট সিম (SIM 1)",
    val carrierName: String = "",
    val isDefault: Boolean = true
)

data class SmsRecipientDraft(
    val recipientMemberId: String = "",
    val recipientMemberCode: String = "",
    val recipientName: String,
    val phoneNumber: String
)

data class SmsBulkProgress(
    val isRunning: Boolean = false,
    val batchId: String = "",
    val totalCount: Int = 0,
    val processedCount: Int = 0,
    val sentCount: Int = 0,
    val failedCount: Int = 0,
    val currentRecipientName: String = "",
    val cancelled: Boolean = false
)

@Keep
@IgnoreExtraProperties
data class SocietyMessage(
    @DocumentId val id: String = "",
    val messageCode: String = "",
    val title: String = "",
    val body: String = "",
    val targetType: String = "INDIVIDUAL",
    val deliveryMode: String = "INTERNET_ONLY",
    val recipientCount: Int = 1,
    val recipientUids: List<String> = emptyList(),
    val attachmentName: String = "",
    val attachmentDataUri: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val sentDateTime: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class UserInboxNotification(
    @DocumentId val id: String = "",
    val notificationCode: String = "",
    val messageId: String = "",
    val recipientUserId: String = "",
    val recipientMemberId: String = "",
    val recipientMemberCode: String = "",
    val recipientName: String = "",
    val title: String = "",
    val body: String = "",
    val preview: String = "",
    val attachmentName: String = "",
    val attachmentDataUri: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val targetType: String = "INDIVIDUAL",
    val deliveryMode: String = "INTERNET_ONLY",
    val read: Boolean = false,
    val readAtDateTime: String = "",
    val sentDateTime: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DeviceTokenRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val memberCode: String = "",
    val userName: String = "",
    val userRole: String = "MEMBER",
    val fcmToken: String = "",
    val platform: String = "ANDROID",
    val deviceModel: String = "",
    val notificationsEnabled: Boolean = true,
    val active: Boolean = true,
    val lastRefreshedDateTime: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MessageDeliveryStatus(
    @DocumentId val id: String = "",
    val deliveryId: String = "",
    val messageId: String = "",
    val recipientUserId: String = "",
    val recipientMemberId: String = "",
    val recipientMemberCode: String = "",
    val recipientName: String = "",
    val phoneNumber: String = "",
    val channel: String = "INTERNET_INBOX",
    val status: String = "STORED_ON_SERVER",
    val detailMessage: String = "",
    val fcmTokenAvailable: Boolean = false,
    val updatedDateTime: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class MessagingAnalyticsSummary(
    val totalCampaigns: Int = 0,
    val totalInboxDeliveries: Int = 0,
    val readCount: Int = 0,
    val unreadCount: Int = 0,
    val pushAcceptedOrQueued: Int = 0,
    val pushDisplayedCount: Int = 0,
    val pushFailedOrNoToken: Int = 0,
    val simDispatchedCount: Int = 0,
    val simFailedCount: Int = 0,
    val activeRegisteredDevices: Int = 0
)

@Keep
@IgnoreExtraProperties
data class MediaGalleryPost(
    @DocumentId val id: String = "",
    val mediaCode: String = "",
    val title: String = "",
    val description: String = "",
    val category: String = "PHOTO",
    val status: String = "PUBLISHED",
    val published: Boolean = true,
    val pinned: Boolean = false,
    val audienceType: String = "ALL",
    val targetMemberUids: List<String> = emptyList(),
    val publishedAudienceKeys: List<String> = emptyList(),
    val mediaUrls: List<String> = emptyList(),
    val storagePaths: List<String> = emptyList(),
    val fileNames: List<String> = emptyList(),
    val mimeTypes: List<String> = emptyList(),
    val storageBackend: String = "FIREBASE_STORAGE",
    val sendAnnouncement: Boolean = false,
    val authorId: String = "",
    val authorName: String = "",
    val uploadDate: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class MediaUploadProgress(
    val isUploading: Boolean = false,
    val currentFileIndex: Int = 0,
    val totalFiles: Int = 0,
    val fraction: Float = 0f,
    val statusLabel: String = ""
)

@Keep
@IgnoreExtraProperties
data class MediaComment(
    @DocumentId val id: String = "",
    val commentCode: String = "",
    val mediaId: String = "",
    val mediaTitle: String = "",
    val authorId: String = "",
    val authorMemberDocId: String = "",
    val authorName: String = "",
    val authorMemberCode: String = "",
    val authorRole: String = "MEMBER",
    val text: String = "",
    val edited: Boolean = false,
    val parentCommentId: String = "",
    val replyToAuthorName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class FinancialResetPreview(
    val savingsCount: Int = 0,
    val loansCount: Int = 0,
    val repaymentsCount: Int = 0,
    val fdrCount: Int = 0,
    val expensesCount: Int = 0,
    val financialRequestsCount: Int = 0,
    val allRequestsCount: Int = 0,
    val membersWithNonZeroBalance: Int = 0,
    val preservedMembersCount: Int = 0,
    val regularMembersCount: Int = 0,
    val preservedSuperAdminsCount: Int = 1,
    val memberNotificationsCount: Int = 0,
    val inboxNotificationsCount: Int = 0,
    val deliveryStatusCount: Int = 0,
    val nonAdminTokensCount: Int = 0,
    val nonAdminCommentsCount: Int = 0
) {
    val totalFinancialDocuments: Int
        get() = savingsCount + loansCount + repaymentsCount + fdrCount + expensesCount + financialRequestsCount

    val totalCompleteResetDocuments: Int
        get() = regularMembersCount + savingsCount + loansCount + repaymentsCount + fdrCount +
            expensesCount + allRequestsCount + memberNotificationsCount + inboxNotificationsCount +
            deliveryStatusCount + nonAdminTokensCount + nonAdminCommentsCount
}

data class MemberDeletionPreview(
    val memberId: String = "",
    val memberUserId: String = "",
    val memberCode: String = "",
    val memberName: String = "",
    val savingsCount: Int = 0,
    val loansCount: Int = 0,
    val repaymentsCount: Int = 0,
    val fdrCount: Int = 0,
    val requestsCount: Int = 0,
    val notificationsCount: Int = 0,
    val inboxNotificationsCount: Int = 0,
    val deliveryStatusCount: Int = 0,
    val deviceTokensCount: Int = 0,
    val commentsCount: Int = 0,
    val sampleRecords: List<String> = emptyList()
) {
    val totalRelatedRecords: Int
        get() = savingsCount + loansCount + repaymentsCount + fdrCount + requestsCount +
            notificationsCount + inboxNotificationsCount + deliveryStatusCount +
            deviceTokensCount + commentsCount
}

data class CascadeCleanupReport(
    val operationTitle: String = "",
    val success: Boolean = false,
    val totalDeletedCount: Int = 0,
    val deletedByCollection: Map<String, Int> = emptyMap(),
    val failedCollections: List<String> = emptyList(),
    val remainingCountAfterVerify: Int = 0,
    val remainingDetails: List<String> = emptyList(),
    val summaryMessage: String = ""
)

data class StorageHealthStatus(
    val isChecking: Boolean = false,
    val isReady: Boolean = false,
    val bucketName: String = "gen-lang-client-0960187539.firebasestorage.app",
    val statusTitle: String = "যাচাই করা হয়নি",
    val detailMessage: String = ""
)

data class LoadingStageState(
    val stepIndex: Int = 0,
    val titleBn: String = "বন্ধু মহল আস্থা সমিতিতে স্বাগতম",
    val subtitleEn: String = "Welcome to Bondhu Mohol Astha Somiti",
    val progress: Float = 0.18f
)

enum class SyncIndicatorState {
    OFFLINE,
    SYNCING,
    SYNC_PENDING,
    ONLINE_ALL_SYNCED
}

@Keep
@IgnoreExtraProperties
data class AreaRecord(
    @DocumentId val id: String = "",
    val areaCode: String = "",
    val name: String = "",
    val upazilaOrZone: String = "",
    val description: String = "",
    val collectorName: String = "",
    val active: Boolean = true,
    val createdBy: String = "",
    val updatedBy: String = "",
    val clientMutationId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CommitteeMemberRecord(
    @DocumentId val id: String = "",
    val committeeCode: String = "",
    val memberId: String = "",
    val memberCode: String = "",
    val name: String = "",
    val designation: String = "",
    val phone: String = "",
    val termStart: String = "",
    val termEnd: String = "",
    val responsibilities: String = "",
    val active: Boolean = true,
    val createdBy: String = "",
    val clientMutationId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SocietyProductRecord(
    @DocumentId val id: String = "",
    val productCode: String = "",
    val productType: String = "SAVINGS",
    val name: String = "",
    val interestOrProfitRate: Double = 0.0,
    val minAmount: Double = 0.0,
    val maxAmount: Double = 0.0,
    val durationMonths: Long = 12L,
    val active: Boolean = true,
    val description: String = "",
    val createdBy: String = "",
    val clientMutationId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class WelfareTransaction(
    @DocumentId val id: String = "",
    val txCode: String = "",
    val entryType: String = "CONTRIBUTION", // CONTRIBUTION | GRANT
    val memberId: String = "",
    val memberName: String = "",
    val memberCode: String = "",
    val amount: Double = 0.0,
    val paymentMethod: String = "CASH",
    val entryDate: String = "",
    val purpose: String = "",
    val recordedBy: String = "",
    val recordedByName: String = "",
    val clientMutationId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BankAccountRecord(
    @DocumentId val id: String = "",
    val accountCode: String = "",
    val bankName: String = "",
    val branchName: String = "",
    val accountNumber: String = "",
    val accountHolderName: String = "",
    val accountType: String = "CURRENT", // SAVINGS | CURRENT | FDR
    val currentBalance: Double = 0.0,
    val active: Boolean = true,
    val notes: String = "",
    val updatedBy: String = "",
    val clientMutationId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BankTransactionRecord(
    @DocumentId val id: String = "",
    val txCode: String = "",
    val bankAccountId: String = "",
    val bankName: String = "",
    val accountNumber: String = "",
    val entryType: String = "DEPOSIT", // DEPOSIT | WITHDRAWAL
    val amount: Double = 0.0,
    val entryDate: String = "",
    val referenceNumber: String = "",
    val description: String = "",
    val recordedBy: String = "",
    val clientMutationId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class StaffSalaryRecord(
    @DocumentId val id: String = "",
    val salaryCode: String = "",
    val staffName: String = "",
    val designation: String = "",
    val phone: String = "",
    val salaryMonth: String = "",
    val baseAmount: Double = 0.0,
    val bonusAmount: Double = 0.0,
    val deductionAmount: Double = 0.0,
    val netAmount: Double = 0.0,
    val paymentMethod: String = "CASH",
    val paymentDate: String = "",
    val status: String = "PAID", // PAID | PENDING
    val notes: String = "",
    val recordedBy: String = "",
    val clientMutationId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FinancialAdjustmentRecord(
    @DocumentId val id: String = "",
    val adjustmentCode: String = "",
    val memberId: String = "",
    val memberUserId: String = "",
    val memberName: String = "",
    val memberCode: String = "",
    val targetBucket: String = "SAVINGS", // SAVINGS | LOAN_TAKEN | LOAN_REPAID
    val direction: String = "INCREASE", // INCREASE | DECREASE
    val amount: Double = 0.0,
    val reason: String = "",
    val adjustedDate: String = "",
    val approvedBy: String = "",
    val approvedByName: String = "",
    val clientMutationId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AdminBankDepositInfo(
    val bankName: String = "",
    val accountHolderName: String = "",
    val accountNumber: String = "",
    val branchName: String = "",
    val routingNumber: String = "",
    val accountType: String = "CURRENT",
    val active: Boolean = true
)

@Keep
@IgnoreExtraProperties
data class PaymentTransactionRecord(
    @DocumentId val id: String = "",
    val paymentId: String = "",
    val memberId: String = "",
    val memberUserId: String = "",
    val memberName: String = "",
    val memberCode: String = "",
    val memberPhone: String = "",
    val amount: Double = 0.0,
    val provider: String = "BKASH",
    val methodType: String = "MOBILE_BANKING",
    val flowType: String = "MANUAL",
    val senderAccount: String = "",
    val receiverAccount: String = "",
    val bankName: String = "",
    val transactionId: String = "",
    val gatewaySessionId: String = "",
    val gatewayValidationId: String = "",
    val checkoutUrl: String = "",
    val proofImageDataUri: String = "",
    val status: String = "PENDING_VERIFICATION",
    val failureOrRejectReason: String = "",
    val reviewedBy: String = "",
    val reviewedByName: String = "",
    val receiptNumber: String = "",
    val savingsTransactionId: String = "",
    val loanRepaymentId: String = "",
    val fineTransactionId: String = "",
    val savingsAmount: Double = 0.0,
    val loanRepaymentAmount: Double = 0.0,
    val fineAmount: Double = 0.0,
    val targetLoanId: String = "",
    val targetLoanCode: String = "",
    val fineReason: String = "",
    val specialPayableApplied: Boolean = false,
    val credited: Boolean = false,
    val dateKey: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
    @ServerTimestamp val completedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FinePaymentRecord(
    @DocumentId val id: String = "",
    val fineCode: String = "",
    val memberId: String = "",
    val memberUserId: String = "",
    val memberName: String = "",
    val memberCode: String = "",
    val amount: Double = 0.0,
    val paymentMethod: String = "BKASH",
    val paymentDate: String = "",
    val reason: String = "",
    val remarks: String = "",
    val recordedBy: String = "",
    val recordedByName: String = "",
    val receiptNumber: String = "",
    val paymentRecordId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class MemberPayableBreakdown(
    val savingsDue: Double = 0.0,
    val configuredSavingsDue: Double = 0.0,
    val loanDue: Double = 0.0,
    val configuredLoanDue: Double = 0.0,
    val fineDue: Double = 0.0,
    val configuredFineDue: Double = 0.0,
    val fineReason: String = "",
    val specialPayableEnabled: Boolean = false,
    val specialPayableAmount: Double = 0.0,
    val totalPayable: Double = 0.0,
    val hasPayableDue: Boolean = false,
    val targetLoanId: String = "",
    val targetLoanCode: String = "",
    val targetLoanRemaining: Double = 0.0
)

@Keep
@IgnoreExtraProperties
data class EReceiptRecord(
    @DocumentId val id: String = "",
    val receiptNumber: String = "",
    val memberId: String = "",
    val memberUserId: String = "",
    val memberName: String = "",
    val memberCode: String = "",
    val category: String = "SAVINGS_DEPOSIT",
    val transactionId: String = "",
    val paymentMethod: String = "CASH",
    val amount: Double = 0.0,
    val approvedByAdminName: String = "",
    val status: String = "CONFIRMED",
    val notes: String = "",
    val issuedAtText: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class NomineeRecord(
    @DocumentId val id: String = "",
    val nomineeCode: String = "",
    val memberId: String = "",
    val memberUserId: String = "",
    val memberCode: String = "",
    val memberName: String = "",
    val fullName: String = "",
    val relation: String = "",
    val phone: String = "",
    val address: String = "",
    val nidNumber: String = "",
    val photoDataUri: String = "",
    val sharePercentage: Double = 100.0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AdminNotificationRecord(
    @DocumentId val id: String = "",
    val notificationId: String = "",
    val category: String = "",
    val prefKey: String = "",
    val title: String = "",
    val body: String = "",
    val targetType: String = "DASHBOARD",
    val targetId: String = "",
    val actorName: String = "",
    val amount: Double = 0.0,
    val read: Boolean = false,
    val pushSent: Boolean = true,
    val dateKey: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class AdminPaymentSummary(
    val totalOnlineAmount: Double = 0.0,
    val todayAmount: Double = 0.0,
    val monthlyAmount: Double = 0.0,
    val bkashTotal: Double = 0.0,
    val nagadTotal: Double = 0.0,
    val rocketTotal: Double = 0.0,
    val bankTotal: Double = 0.0,
    val pendingCount: Int = 0,
    val successCount: Int = 0,
    val failedOrCancelledCount: Int = 0,
    val refundedCount: Int = 0
)

@Keep
@IgnoreExtraProperties
data class MemberLedgerEntry(
    @DocumentId val id: String = "",
    val entryCode: String = "",
    val memberId: String = "",
    val memberUserId: String = "",
    val memberName: String = "",
    val memberCode: String = "",
    val entryKind: String = "OTHER", // DEPOSIT | WITHDRAWAL | INSTALLMENT | LOAN | OTHER
    val direction: String = "CREDIT", // CREDIT | DEBIT
    val amount: Double = 0.0,
    val paymentMethod: String = "CASH",
    val entryDate: String = "",
    val description: String = "",
    val referenceId: String = "",
    val recordedBy: String = "",
    val recordedByName: String = "",
    val updatedBy: String = "",
    val updatedByName: String = "",
    val editHistory: List<String> = emptyList(),
    val clientMutationId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SavingsProfitPlan(
    @DocumentId val id: String = "",
    val planCode: String = "",
    val planName: String = "",
    val monthlySavings: Double = 0.0,
    val durationValue: Int = 1,
    val durationUnit: String = "YEARS", // MONTHS | YEARS
    val totalMonths: Int = 12,
    val totalPrincipal: Double = 0.0,
    val profitRatePercent: Double = 10.0,
    val profitAmount: Double = 0.0,
    val totalMaturityAmount: Double = 0.0,
    val additionalRates: List<Double> = emptyList(),
    val notes: String = "",
    val audienceType: String = "ALL", // ALL | SELECTED_MEMBERS | SINGLE_MEMBER | GROUP
    val targetMemberIds: List<String> = emptyList(),
    val targetMemberUids: List<String> = emptyList(),
    val targetMemberCodes: List<String> = emptyList(),
    val targetMemberNames: List<String> = emptyList(),
    val targetGroupId: String = "",
    val targetGroupName: String = "",
    val publishedAudienceKeys: List<String> = emptyList(),
    val published: Boolean = false,
    val status: String = "UNPUBLISHED", // PUBLISHED | UNPUBLISHED
    val createdBy: String = "",
    val createdByName: String = "",
    val updatedBy: String = "",
    val updatedByName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FdrOffer(
    @DocumentId val id: String = "",
    val offerCode: String = "",
    val title: String = "",
    val description: String = "",
    val minDepositAmount: Double = 0.0,
    val maxDepositAmount: Double = 0.0,
    val durationValue: Int = 12,
    val durationUnit: String = "MONTHS", // MONTHS | YEARS
    val durationMonths: Int = 12,
    val profitRateType: String = "FIXED", // FIXED | RANGE
    val profitRatePercent: Double = 10.0,
    val profitRateMin: Double = 10.0,
    val profitRateMax: Double = 10.0,
    val profitCalculationMethod: String = "SIMPLE",
    val startDate: String = "",
    val endDate: String = "",
    val termsAndConditions: String = "",
    val bannerUrl: String = "",
    val bannerStoragePath: String = "",
    val audienceType: String = "ALL", // ALL | SINGLE_MEMBER | SELECTED_MEMBERS | GROUP
    val targetMemberIds: List<String> = emptyList(),
    val targetMemberUids: List<String> = emptyList(),
    val targetMemberCodes: List<String> = emptyList(),
    val targetMemberNames: List<String> = emptyList(),
    val targetGroupId: String = "",
    val targetGroupName: String = "",
    val publishedAudienceKeys: List<String> = emptyList(),
    val published: Boolean = false,
    val status: String = "UNPUBLISHED", // PUBLISHED | UNPUBLISHED | CANCELLED
    val cancelReason: String = "",
    val createdBy: String = "",
    val createdByName: String = "",
    val updatedBy: String = "",
    val updatedByName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FdrOfferInterest(
    @DocumentId val id: String = "",
    val interestCode: String = "",
    val offerId: String = "",
    val offerCode: String = "",
    val offerTitle: String = "",
    val offerRateSummary: String = "",
    val offerDurationMonths: Int = 12,
    val offerProfitMethod: String = "SIMPLE",
    val memberId: String = "",
    val memberUserId: String = "",
    val memberCode: String = "",
    val memberName: String = "",
    val memberPhone: String = "",
    val intendedDepositAmount: Double = 0.0,
    val memberNote: String = "",
    val status: String = "PENDING", // PENDING | APPROVED | REJECTED | CONVERTED
    val adminNote: String = "",
    val openedFdrAccountNumber: String = "",
    val reviewedBy: String = "",
    val reviewedByName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DirectMessageThread(
    @DocumentId val id: String = "",
    val threadCode: String = "",
    val memberId: String = "",
    val memberUserId: String = "",
    val memberCode: String = "",
    val memberName: String = "",
    val memberPhone: String = "",
    val memberPhotoUrl: String = "",
    val lastMessageText: String = "",
    val lastSenderRole: String = "MEMBER", // ADMIN | MEMBER
    val lastSenderName: String = "",
    val lastMessageAtIso: String = "",
    val unreadForAdmin: Int = 0,
    val unreadForMember: Int = 0,
    val adminLastReadAtIso: String = "",
    val memberLastReadAtIso: String = "",
    val totalMessages: Int = 0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DirectChatMessage(
    @DocumentId val id: String = "",
    val messageCode: String = "",
    val threadId: String = "",
    val memberId: String = "",
    val memberUserId: String = "",
    val memberCode: String = "",
    val memberName: String = "",
    val senderUid: String = "",
    val senderRole: String = "MEMBER", // ADMIN | MEMBER
    val senderName: String = "",
    val text: String = "",
    val sentDateTimeIso: String = "",
    val readByAdmin: Boolean = false,
    val readByMember: Boolean = false,
    val readAtIso: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CallSessionRecord(
    @DocumentId val id: String = "",
    val callCode: String = "",
    val memberId: String = "",
    val memberUserId: String = "",
    val memberCode: String = "",
    val memberName: String = "",
    val callerUid: String = "",
    val callerRole: String = "MEMBER", // ADMIN | MEMBER
    val callerName: String = "",
    val calleeUid: String = "",
    val calleeRole: String = "SUPER_ADMIN", // SUPER_ADMIN | MEMBER
    val calleeName: String = "",
    val callType: String = "AUDIO", // AUDIO | VIDEO
    val status: String = "RINGING", // RINGING | ACTIVE | ENDED | REJECTED | MISSED | CANCELLED
    val offerSdp: String = "",
    val offerType: String = "",
    val answerSdp: String = "",
    val answerType: String = "",
    val startedAtIso: String = "",
    val connectedAtIso: String = "",
    val endedAtIso: String = "",
    val durationSeconds: Long = 0L,
    val endReason: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CallIceCandidateRecord(
    @DocumentId val id: String = "",
    val callId: String = "",
    val memberUserId: String = "",
    val senderUid: String = "",
    val sdpMid: String = "",
    val sdpMLineIndex: Int = 0,
    val candidate: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

object AdminAlertChannel {
    const val ONLINE_FCM = "ONLINE_FCM"
    const val OFFLINE_SMS = "OFFLINE_SMS"
}

object AdminAlertStatus {
    const val SENT_ONLINE = "SENT_ONLINE"
    const val PENDING_ONLINE = "PENDING_ONLINE"
    const val SENDING_SMS = "SENDING_SMS"
    const val SENT_SMS = "SENT_SMS"
    const val DELIVERED_SMS = "DELIVERED_SMS"
    const val PENDING_SMS = "PENDING_SMS"
    const val FAILED_SMS = "FAILED_SMS"
    const val FAILED_ONLINE = "FAILED_ONLINE"
    const val SKIPPED_DISABLED = "SKIPPED_DISABLED"
}

object AdminTransactionAlertType {
    const val SAVINGS_DEPOSIT = "SAVINGS_DEPOSIT"
    const val SAVINGS_WITHDRAWAL = "SAVINGS_WITHDRAWAL"
    const val LOAN = "LOAN"
}

@Keep
@IgnoreExtraProperties
data class AdminTransactionAlertRecord(
    @DocumentId val id: String = "",
    val alertId: String = "",
    val transactionId: String = "",
    val entityDocId: String = "",
    val memberName: String = "",
    val memberCode: String = "",
    val transactionType: String = AdminTransactionAlertType.SAVINGS_DEPOSIT,
    val amount: Double = 0.0,
    val dateTimeText: String = "",
    val channel: String = AdminAlertChannel.ONLINE_FCM,
    val status: String = AdminAlertStatus.SENT_ONLINE,
    val smsAttempted: Boolean = false,
    val needsOnlineDispatch: Boolean = false,
    val errorMessage: String = "",
    val recipientPhoneMasked: String = "",
    val createdAtMs: Long = 0L,
    val updatedAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun isPendingBucket(): Boolean =
        status == AdminAlertStatus.PENDING_ONLINE ||
            status == AdminAlertStatus.PENDING_SMS ||
            status == AdminAlertStatus.SENDING_SMS

    fun isFailedBucket(): Boolean =
        status == AdminAlertStatus.FAILED_SMS ||
            status == AdminAlertStatus.FAILED_ONLINE

    fun isHistorySentBucket(): Boolean =
        status == AdminAlertStatus.SENT_ONLINE ||
            status == AdminAlertStatus.SENT_SMS ||
            status == AdminAlertStatus.DELIVERED_SMS ||
            status == AdminAlertStatus.SKIPPED_DISABLED
}



