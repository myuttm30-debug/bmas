package com.example.viewmodel

import android.net.Uri
import androidx.lifecycle.viewModelScope
import com.example.data.FdrOffer
import com.example.data.FdrOfferInterest
import com.example.data.Member
import com.example.data.UserAccessState
import com.example.data.classifyFirestoreError
import com.example.data.deleteFdrOfferByAdmin
import com.example.data.reviewFdrOfferInterestByAdmin
import com.example.data.setFdrOfferStatusByAdmin
import com.example.data.submitFdrOfferInterest
import com.example.data.upsertFdrOfferByAdmin
import com.example.util.BengaliFormatters
import kotlinx.coroutines.launch

// -----------------------------------------------------------------------------
// ViewModel Extension Actions for FDR Offers & Member Interest Requests
// -----------------------------------------------------------------------------

fun SocietyViewModel.upsertFdrOfferByAdmin(
    existingOffer: FdrOffer?,
    title: String,
    description: String,
    minDepositAmount: Double,
    maxDepositAmount: Double,
    durationValue: Int,
    durationUnit: String,
    profitRateType: String,
    profitRatePercent: Double,
    profitRateMin: Double,
    profitRateMax: Double,
    profitCalculationMethod: String,
    startDate: String,
    endDate: String,
    termsAndConditions: String,
    newBannerUri: Uri?,
    removeExistingBanner: Boolean,
    publishImmediately: Boolean,
    audienceType: String = existingOffer?.audienceType ?: "ALL",
    selectedMemberIds: List<String> = existingOffer?.targetMemberIds ?: emptyList(),
    targetGroupId: String = existingOffer?.targetGroupId ?: "",
    targetGroupName: String = existingOffer?.targetGroupName ?: ""
) {
    if (accessState.value != UserAccessState.SUPER_ADMIN) {
        _snackbarEvents.tryEmit("শুধুমাত্র সুপার এডমিন FDR অফার তৈরি বা সম্পাদনা করতে পারবেন।")
        return
    }
    runAction({
        when {
            existingOffer == null && publishImmediately -> "নতুন FDR অফার তৈরি ও প্রকাশিত হয়েছে!"
            existingOffer == null -> "নতুন FDR অফার খসড়া হিসেবে সংরক্ষিত হয়েছে।"
            publishImmediately -> "FDR অফার হালনাগাদ ও প্রকাশিত হয়েছে!"
            else -> "FDR অফার সফলভাবে আপডেট করা হয়েছে।"
        }
    }) {
        repository.upsertFdrOfferByAdmin(
            appContext = appContext,
            existingOffer = existingOffer,
            title = title,
            description = description,
            minDepositAmount = minDepositAmount,
            maxDepositAmount = maxDepositAmount,
            durationValue = durationValue,
            durationUnit = durationUnit,
            profitRateType = profitRateType,
            profitRatePercent = profitRatePercent,
            profitRateMin = profitRateMin,
            profitRateMax = profitRateMax,
            profitCalculationMethod = profitCalculationMethod,
            startDate = startDate,
            endDate = endDate,
            termsAndConditions = termsAndConditions,
            newBannerUri = newBannerUri,
            removeExistingBanner = removeExistingBanner,
            publishImmediately = publishImmediately,
            audienceType = audienceType,
            selectedMemberIds = selectedMemberIds,
            targetGroupId = targetGroupId,
            targetGroupName = targetGroupName,
            allMembers = members.value,
            allAreas = areas.value
        )
    }
}

fun SocietyViewModel.setFdrOfferStatusByAdmin(
    offer: FdrOffer,
    newStatus: String,
    cancelReason: String = ""
) {
    if (accessState.value != UserAccessState.SUPER_ADMIN) {
        _snackbarEvents.tryEmit("শুধুমাত্র সুপার এডমিন অফার অবস্থা পরিবর্তন করতে পারবেন।")
        return
    }
    runAction({
        when (newStatus.uppercase()) {
            "PUBLISHED" -> "FDR অফার নির্বাচিত সদস্যদের জন্য প্রকাশিত হয়েছে।"
            "CANCELLED" -> "FDR অফার বাতিল করা হয়েছে।"
            else -> "FDR অফার অপ্রকাশিত করা হয়েছে।"
        }
    }) {
        repository.setFdrOfferStatusByAdmin(
            offer = offer,
            newStatus = newStatus,
            cancelReason = cancelReason,
            allMembers = members.value,
            allAreas = areas.value
        )
    }
}

fun SocietyViewModel.deleteFdrOfferByAdmin(offer: FdrOffer) {
    if (accessState.value != UserAccessState.SUPER_ADMIN) {
        _snackbarEvents.tryEmit("শুধুমাত্র সুপার এডমিন অফার মুছে ফেলতে পারবেন।")
        return
    }
    runAction({ "FDR অফার সফলভাবে মুছে ফেলা হয়েছে।" }) {
        repository.deleteFdrOfferByAdmin(offer)
    }
}

fun SocietyViewModel.submitFdrOfferInterestByMember(
    offer: FdrOffer,
    intendedDepositAmount: Double,
    memberNote: String,
    onResult: (Result<String>) -> Unit = {}
) {
    val member = _currentMember.value
    if (member == null || accessState.value != UserAccessState.ACTIVE_MEMBER) {
        val msg = "আগ্রহ অনুরোধ পাঠাতে সক্রিয় সদস্য হিসেবে লগইন থাকা আবশ্যক।"
        _snackbarEvents.tryEmit(msg)
        onResult(Result.failure(IllegalStateException(msg)))
        return
    }
    viewModelScope.launch {
        _isBusy.value = true
        _errorBanner.value = null
        try {
            val res = repository.submitFdrOfferInterest(
                offer = offer,
                member = member,
                intendedDepositAmount = intendedDepositAmount,
                memberNote = memberNote
            )
            res.fold(
                onSuccess = { code ->
                    _snackbarEvents.tryEmit("আপনার FDR নেওয়ার আগ্রহ এডমিনের কাছে পাঠানো হয়েছে ($code)।")
                },
                onFailure = { err ->
                    val msg = err.localizedMessage ?: "আগ্রহ অনুরোধ পাঠানো যায়নি।"
                    _errorBanner.value = msg
                    _snackbarEvents.tryEmit(msg)
                }
            )
            onResult(res)
        } finally {
            _isBusy.value = false
        }
    }
}

fun SocietyViewModel.reviewFdrOfferInterestByAdmin(
    interest: FdrOfferInterest,
    newStatus: String,
    adminNote: String = ""
) {
    if (accessState.value != UserAccessState.SUPER_ADMIN) {
        _snackbarEvents.tryEmit("শুধুমাত্র সুপার এডমিন অনুরোধ পর্যালোচনা করতে পারবেন।")
        return
    }
    runAction({
        "অনুরোধের অবস্থা '${BengaliFormatters.fdrOfferInterestStatusLabel(newStatus)}' হিসেবে সংরক্ষিত হয়েছে।"
    }) {
        repository.reviewFdrOfferInterestByAdmin(
            interest = interest,
            newStatus = newStatus,
            adminNote = adminNote
        )
    }
}

fun SocietyViewModel.approveInterestAndCreateFdrAccount(
    interest: FdrOfferInterest,
    member: Member,
    fdrAccountNumber: String,
    depositAmount: Double,
    openingDate: String,
    maturityDate: String,
    durationMonths: Int,
    annualInterestRate: Double,
    profitCalculationMethod: String,
    paymentMethod: String,
    notes: String
) {
    if (accessState.value != UserAccessState.SUPER_ADMIN) {
        _snackbarEvents.tryEmit("শুধুমাত্র সুপার এডমিন এফডিআর অ্যাকাউন্ট তৈরি করতে পারবেন।")
        return
    }
    viewModelScope.launch {
        _isBusy.value = true
        _errorBanner.value = null
        try {
            val createRes = repository.createFdrAccount(
                member = member,
                fdrAccountNumber = fdrAccountNumber,
                depositAmount = depositAmount,
                openingDate = openingDate,
                maturityDate = maturityDate,
                durationMonths = durationMonths,
                annualInterestRate = annualInterestRate,
                profitCalculationMethod = profitCalculationMethod,
                paymentMethod = paymentMethod,
                notes = notes
            )
            createRes.fold(
                onSuccess = { createdAccNo ->
                    repository.reviewFdrOfferInterestByAdmin(
                        interest = interest,
                        newStatus = "CONVERTED",
                        adminNote = "এফডিআর অ্যাকাউন্ট খোলা হয়েছে ($createdAccNo)",
                        openedFdrAccountNumber = createdAccNo
                    )
                    _snackbarEvents.tryEmit("এফডিআর অ্যাকাউন্ট ($createdAccNo) সফলভাবে তৈরি ও আগ্রহ অনুরোধ সম্পন্ন হয়েছে!")
                },
                onFailure = { err ->
                    val classified = classifyFirestoreError(err, "এফডিআর অ্যাকাউন্ট তৈরি করা যায়নি।")
                    _errorBanner.value = classified.userMessageBn
                    _snackbarEvents.tryEmit(classified.userMessageBn)
                }
            )
        } finally {
            _isBusy.value = false
        }
    }
}
