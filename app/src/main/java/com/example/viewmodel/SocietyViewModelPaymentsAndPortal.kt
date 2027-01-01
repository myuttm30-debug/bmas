package com.example.viewmodel

import android.net.Uri
import androidx.lifecycle.viewModelScope
import com.example.data.*
import com.example.media.MediaStorageManager
import com.example.util.BengaliFormatters
import kotlinx.coroutines.launch

val SocietyViewModel.isPaymentBackendConfigured: Boolean
    get() = paymentApiClient.isConfigured()

fun SocietyViewModel.loadPaymentGatewayStatus(showFeedback: Boolean = false) {
    if (!paymentApiClient.isConfigured()) {
        if (showFeedback) {
            _snackbarEvents.tryEmit("সার্ভার URL (AUTH_BACKEND_URL) এখনও কনফিগার করা হয়নি।")
        }
        return
    }
    if (!_isOnline.value) {
        if (showFeedback) {
            _snackbarEvents.tryEmit("সার্ভার পরীক্ষা করতে ইন্টারনেট সংযোগ প্রয়োজন।")
        }
        return
    }
    viewModelScope.launch {
        paymentApiClient.fetchGatewayStatus().fold(
            onSuccess = { avail ->
                _gatewayAvailability.value = avail
                if (showFeedback) {
                    val active = avail.autoGatewayProviders.joinToString(", ").ifBlank { "ম্যানুয়াল যাচাই" }
                    _snackbarEvents.tryEmit("সার্ভার সংযুক্ত! সক্রিয় গেটওয়ে: $active")
                }
            },
            onFailure = { err ->
                if (showFeedback) {
                    _snackbarEvents.tryEmit(err.localizedMessage ?: "সার্ভারের সাথে সংযোগ করা যায়নি।")
                }
            }
        )
    }
}

fun SocietyViewModel.clearLastPaymentResults() {
    _lastPaymentInitResult.value = null
    _lastPaymentVerifyResult.value = null
}

fun SocietyViewModel.initiateOnlineDeposit(
    amount: Double,
    provider: String,
    flowType: String,
    senderAccount: String,
    receiverAccount: String = "",
    bankName: String = "",
    transactionId: String = "",
    proofImageUri: Uri? = null,
    targetMemberId: String = ""
) {
    if (!_isOnline.value) {
        _snackbarEvents.tryEmit("অনলাইন পেমেন্ট সম্পন্ন করতে ইন্টারনেট সংযোগ প্রয়োজন।")
        return
    }
    val breakdown = memberPayableBreakdown.value
    val authoritativeAmount = if (accessState.value == UserAccessState.SUPER_ADMIN && targetMemberId.isNotBlank()) {
        amount
    } else {
        breakdown.totalPayable
    }
    if (authoritativeAmount <= 0.0) {
        _snackbarEvents.tryEmit("বর্তমানে আপনার কোনো প্রদেয় টাকা (সঞ্চয়, ঋণের কিস্তি বা জরিমানা) নির্ধারিত নেই।")
        return
    }
    if (authoritativeAmount > 5_000_000.0) {
        _snackbarEvents.tryEmit("সঠিক টাকার পরিমাণ নির্ধারিত নেই।")
        return
    }
    val cleanSender = senderAccount.trim()
    if (cleanSender.length < 4) {
        _snackbarEvents.tryEmit("প্রেরক নম্বর বা অ্যাকাউন্ট নম্বর সঠিকভাবে লিখুন।")
        return
    }
    viewModelScope.launch {
        _isSubmittingPayment.value = true
        _errorBanner.value = null
        try {
            var proofDataUri = ""
            if (proofImageUri != null) {
                val ctx = appContext
                if (ctx == null) {
                    _snackbarEvents.tryEmit("ছবি প্রক্রিয়া করার জন্য অ্যাপ কনটেক্সট পাওয়া যায়নি।")
                    return@launch
                }
                proofDataUri = MediaStorageManager.encodeInlineProofOrNomineePhoto(
                    context = ctx,
                    uri = proofImageUri,
                    maxCharBudget = 115_000
                ).getOrElse { err ->
                    _snackbarEvents.tryEmit(err.localizedMessage ?: "প্রমাণ ছবি প্রক্রিয়া করা যায়নি।")
                    return@launch
                }
            }

            paymentApiClient.initiatePayment(
                amount = authoritativeAmount,
                provider = provider,
                flowType = flowType,
                senderAccount = cleanSender,
                receiverAccount = receiverAccount,
                bankName = bankName,
                transactionId = transactionId,
                proofImageDataUri = proofDataUri,
                memberId = targetMemberId
            ).fold(
                onSuccess = { res ->
                    _lastPaymentInitResult.value = res
                    if (res.message.isNotBlank()) {
                        _snackbarEvents.tryEmit(res.message)
                    } else {
                        _snackbarEvents.tryEmit("পেমেন্ট অনুরোধ তৈরি হয়েছে (${res.paymentId})।")
                    }
                },
                onFailure = { err ->
                    val msg = err.localizedMessage ?: "পেমেন্ট শুরু করা যায়নি।"
                    _errorBanner.value = msg
                    _snackbarEvents.tryEmit(msg)
                }
            )
        } finally {
            _isSubmittingPayment.value = false
        }
    }
}

fun SocietyViewModel.verifyOnlinePayment(
    paymentId: String,
    valId: String = ""
) {
    if (!_isOnline.value) {
        _snackbarEvents.tryEmit("পেমেন্ট যাচাই করতে ইন্টারনেট সংযোগ প্রয়োজন।")
        return
    }
    if (paymentId.isBlank()) return
    viewModelScope.launch {
        _isSubmittingPayment.value = true
        try {
            paymentApiClient.verifyPayment(
                paymentId = paymentId,
                valId = valId
            ).fold(
                onSuccess = { res ->
                    _lastPaymentVerifyResult.value = res
                    if (res.ok) {
                        _lastPaymentInitResult.value = null
                    }
                    _snackbarEvents.tryEmit(
                        res.message.ifBlank {
                            if (res.ok) "পেমেন্ট সফল ও সঞ্চয়ে যুক্ত হয়েছে!"
                            else "পেমেন্ট এখনও যাচাইধীন রয়েছে।"
                        }
                    )
                },
                onFailure = { err ->
                    val msg = err.localizedMessage ?: "পেমেন্ট যাচাই করা যায়নি।"
                    _errorBanner.value = msg
                    _snackbarEvents.tryEmit(msg)
                }
            )
        } finally {
            _isSubmittingPayment.value = false
        }
    }
}

fun SocietyViewModel.reviewPaymentByAdmin(
    paymentId: String,
    action: String,
    reason: String = ""
) {
    if (accessState.value != UserAccessState.SUPER_ADMIN) return
    if (!_isOnline.value) {
        _snackbarEvents.tryEmit("পেমেন্ট পর্যালোচনার জন্য ইন্টারনেট সংযোগ প্রয়োজন।")
        return
    }
    viewModelScope.launch {
        _isBusy.value = true
        try {
            val adminName = _currentMember.value?.name?.takeIf { it.isNotBlank() }
                ?: currentUserDisplayName?.takeIf { it.isNotBlank() }
                ?: "সুপার এডমিন"
            paymentApiClient.adminReviewPayment(
                paymentId = paymentId,
                action = action,
                reason = reason,
                adminName = adminName
            ).fold(
                onSuccess = { res ->
                    _snackbarEvents.tryEmit(res.message.ifBlank { "পেমেন্ট অবস্থা হালনাগাদ হয়েছে।" })
                },
                onFailure = { err ->
                    val msg = err.localizedMessage ?: "পেমেন্ট পর্যালোচনা ব্যর্থ হয়েছে।"
                    _errorBanner.value = msg
                    _snackbarEvents.tryEmit(msg)
                }
            )
        } finally {
            _isBusy.value = false
        }
    }
}

fun SocietyViewModel.sendAdminTestPushNotification() {
    if (accessState.value != UserAccessState.SUPER_ADMIN) return
    if (!_isOnline.value) {
        _snackbarEvents.tryEmit("টেস্ট পুশ পাঠাতে ইন্টারনেট সংযোগ প্রয়োজন।")
        return
    }
    viewModelScope.launch {
        _isBusy.value = true
        try {
            paymentApiClient.sendAdminTestPush().fold(
                onSuccess = { count ->
                    _snackbarEvents.tryEmit(
                        if (count > 0) "সুপার এডমিনের ${BengaliFormatters.formatCount(count)}টি ডিভাইসে টেস্ট পুশ পাঠানো হয়েছে!"
                        else "টেস্ট নোটিফিকেশন লগ তৈরি হয়েছে (কোনো সক্রিয় এডমিন FCM টোকেন পাওয়া যায়নি)।"
                    )
                },
                onFailure = { err ->
                    _snackbarEvents.tryEmit(err.localizedMessage ?: "টেস্ট পুশ পাঠানো যায়নি।")
                }
            )
        } finally {
            _isBusy.value = false
        }
    }
}

fun SocietyViewModel.confirmLoanReceiptByMember(loan: LoanRecord) {
    runAction({ "ঋণের টাকা প্রাপ্তি সফলভাবে নিশ্চিত করা হয়েছে।" }) {
        repository.confirmLoanReceiptByMember(loan)
    }
}

fun SocietyViewModel.adminUpdateMemberPayableSettings(
    member: Member,
    scheduledSavingsDue: Double,
    pendingFineAmount: Double,
    fineReason: String,
    specialPayableEnabled: Boolean,
    specialPayableAmount: Double
) {
    if (accessState.value != UserAccessState.SUPER_ADMIN) return
    runAction({ "সদস্যের সঞ্চয় বিল, জরিমানা ও বিশেষ প্রদেয় হালনাগাদ হয়েছে।" }) {
        repository.updateMemberPayableSettings(
            member = member,
            scheduledSavingsDue = scheduledSavingsDue,
            pendingFineAmount = pendingFineAmount,
            fineReason = fineReason,
            specialPayableEnabled = specialPayableEnabled,
            specialPayableAmount = specialPayableAmount
        )
    }
}

fun SocietyViewModel.updateLoanInstallmentByAdmin(
    loan: LoanRecord,
    newMonthlyInstallment: Double,
    newRemainingBalance: Double
) {
    if (accessState.value != UserAccessState.SUPER_ADMIN) return
    runAction({ "ঋণের কিস্তি ও বকেয়া সফলভাবে হালনাগাদ হয়েছে।" }) {
        repository.updateLoanInstallmentByAdmin(
            loan = loan,
            newMonthlyInstallment = newMonthlyInstallment,
            newRemainingBalance = newRemainingBalance
        )
    }
}

fun SocietyViewModel.assignMemberPolicy(
    member: Member,
    policyNumber: String,
    policyStartDate: String,
    policyEndDate: String,
    policyStatus: String
) {
    if (accessState.value != UserAccessState.SUPER_ADMIN) return
    runAction({ "সদস্যের পলিসি নম্বর ও তারিখ সফলভাবে হালনাগাদ হয়েছে।" }) {
        repository.assignMemberPolicyAndDates(
            member = member,
            policyNumber = policyNumber,
            policyStartDate = policyStartDate,
            policyEndDate = policyEndDate,
            policyStatus = policyStatus
        )
    }
}

fun SocietyViewModel.upsertNomineeWithPhoto(
    member: Member,
    existingNominee: NomineeRecord?,
    fullName: String,
    relation: String,
    phone: String,
    address: String,
    nidNumber: String,
    sharePercentage: Double,
    selectedPhotoUri: Uri?,
    existingPhotoDataUri: String = ""
) {
    val isAdmin = accessState.value == UserAccessState.SUPER_ADMIN
    viewModelScope.launch {
        _isBusy.value = true
        try {
            var resolvedPhoto = existingPhotoDataUri
            if (selectedPhotoUri != null) {
                val ctx = appContext
                if (ctx == null) {
                    _snackbarEvents.tryEmit("ছবি প্রক্রিয়া করার জন্য অ্যাপ কনটেক্সট পাওয়া যায়নি।")
                    return@launch
                }
                resolvedPhoto = MediaStorageManager.encodeInlineProofOrNomineePhoto(
                    context = ctx,
                    uri = selectedPhotoUri,
                    maxCharBudget = 115_000
                ).getOrElse { err ->
                    _snackbarEvents.tryEmit(err.localizedMessage ?: "নমিনির ছবি প্রক্রিয়া করা যায়নি।")
                    return@launch
                }
            }

            repository.upsertNominee(
                member = member,
                isAdmin = isAdmin,
                existingNominee = existingNominee,
                fullName = fullName,
                relation = relation,
                phone = phone,
                address = address,
                nidNumber = nidNumber,
                sharePercentage = sharePercentage,
                photoDataUri = resolvedPhoto
            ).fold(
                onSuccess = { code ->
                    _snackbarEvents.tryEmit(
                        if (existingNominee != null) "নমিনি তথ্য হালনাগাদ হয়েছে ($code)"
                        else "নমিনি সফলভাবে যুক্ত হয়েছে ($code)"
                    )
                },
                onFailure = { err ->
                    _snackbarEvents.tryEmit(err.localizedMessage ?: "নমিনি সংরক্ষণ করা যায়নি।")
                }
            )
        } finally {
            _isBusy.value = false
        }
    }
}

fun SocietyViewModel.deleteNominee(nominee: NomineeRecord) {
    val isAdmin = accessState.value == UserAccessState.SUPER_ADMIN
    runAction({ "নমিনি সফলভাবে মুছে ফেলা হয়েছে।" }) {
        repository.deleteNominee(nominee = nominee, isAdmin = isAdmin)
    }
}

fun SocietyViewModel.createOtherEReceipt(
    member: Member,
    amount: Double,
    paymentMethod: String,
    transactionId: String,
    notes: String
) {
    if (accessState.value != UserAccessState.SUPER_ADMIN) return
    runAction({ code -> "অন্যান্য ই-রসিদ তৈরি হয়েছে ($code)" }) {
        repository.createOtherEReceipt(
            member = member,
            amount = amount,
            paymentMethod = paymentMethod,
            transactionId = transactionId,
            notes = notes
        )
    }
}

fun SocietyViewModel.markAdminNotificationRead(notificationId: String) {
    if (accessState.value != UserAccessState.SUPER_ADMIN || notificationId.isBlank()) return
    viewModelScope.launch {
        repository.markAdminNotificationRead(notificationId)
    }
}

fun SocietyViewModel.markAllAdminNotificationsRead() {
    if (accessState.value != UserAccessState.SUPER_ADMIN) return
    val unreadIds = _adminNotifications.value.filter { !it.read }.map { it.id }.filter { it.isNotBlank() }
    if (unreadIds.isEmpty()) return
    runAction({ "সবগুলো এডমিন নোটিফিকেশন পঠিত হয়েছে।" }) {
        repository.markAllAdminNotificationsRead(unreadIds)
    }
}

fun SocietyViewModel.deleteAdminNotification(notificationId: String) {
    if (accessState.value != UserAccessState.SUPER_ADMIN || notificationId.isBlank()) return
    runAction({ "নোটিফিকেশন মুছে ফেলা হয়েছে।" }) {
        repository.deleteAdminNotification(notificationId)
    }
}
