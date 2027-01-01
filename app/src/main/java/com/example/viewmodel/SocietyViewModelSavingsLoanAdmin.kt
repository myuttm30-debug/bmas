package com.example.viewmodel

import androidx.lifecycle.viewModelScope
import com.example.data.*
import kotlinx.coroutines.launch

fun SocietyViewModel.editSavingsTransactionByAdmin(
    existingTx: SavingsTransaction,
    newMember: Member,
    newType: String,
    newAmount: Double,
    newPaymentMethod: String,
    newDepositDate: String,
    newTransactionCode: String,
    newDescription: String,
    newSavingsType: String = existingTx.savingsType,
    newDurationCount: Int = existingTx.durationCount,
    newStartDate: String = existingTx.startDate,
    newEndDate: String = existingTx.endDate,
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    if (accessState.value != UserAccessState.SUPER_ADMIN) {
        onResult(false, "শুধুমাত্র সুপার এডমিন সঞ্চয় লেনদেন সম্পাদনা করতে পারবেন।")
        return
    }
    if (!_isOnline.value) {
        val msg = "সঞ্চয় লেনদেন সম্পাদনা করতে ইন্টারনেট সংযোগ প্রয়োজন।"
        _snackbarEvents.tryEmit(msg)
        onResult(false, msg)
        return
    }
    viewModelScope.launch {
        _isBusy.value = true
        try {
            repository.editSavingsTransactionByAdmin(
                existingTx = existingTx,
                newMember = newMember,
                newType = newType,
                newAmount = newAmount,
                newPaymentMethod = newPaymentMethod,
                newDepositDate = newDepositDate,
                newTransactionCode = newTransactionCode,
                newDescription = newDescription,
                newSavingsType = newSavingsType,
                newDurationCount = newDurationCount,
                newStartDate = newStartDate,
                newEndDate = newEndDate
            ).fold(
                onSuccess = { code ->
                    _snackbarEvents.tryEmit("সঞ্চয় লেনদেন হালনাগাদ হয়েছে ($code)।")
                    onResult(true, null)
                },
                onFailure = { err ->
                    val msg = err.localizedMessage?.takeIf { it.isNotBlank() } ?: "সঞ্চয় লেনদেন সম্পাদনা ব্যর্থ হয়েছে।"
                    _snackbarEvents.tryEmit(msg)
                    onResult(false, msg)
                }
            )
        } finally {
            _isBusy.value = false
        }
    }
}

fun SocietyViewModel.deleteSavingsTransactionByAdmin(
    txRecord: SavingsTransaction,
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    if (accessState.value != UserAccessState.SUPER_ADMIN) {
        onResult(false, "শুধুমাত্র সুপার এডমিন সঞ্চয় লেনদেন মুছে ফেলতে পারবেন।")
        return
    }
    if (!_isOnline.value) {
        val msg = "সঞ্চয় লেনদেন মুছে ফেলতে ইন্টারনেট সংযোগ প্রয়োজন।"
        _snackbarEvents.tryEmit(msg)
        onResult(false, msg)
        return
    }
    viewModelScope.launch {
        _isBusy.value = true
        try {
            repository.deleteSavingsTransactionByAdmin(txRecord).fold(
                onSuccess = {
                    _snackbarEvents.tryEmit("সঞ্চয় রেকর্ড মুছে ফেলা হয়েছে এবং ব্যালেন্স সমন্বিত হয়েছে।")
                    onResult(true, null)
                },
                onFailure = { err ->
                    val msg = err.localizedMessage?.takeIf { it.isNotBlank() } ?: "সঞ্চয় রেকর্ড মুছে ফেলা যায়নি।"
                    _snackbarEvents.tryEmit(msg)
                    onResult(false, msg)
                }
            )
        } finally {
            _isBusy.value = false
        }
    }
}

fun SocietyViewModel.reverseOnlineSavingsTransactionByAdmin(
    txRecord: SavingsTransaction,
    reversalAmount: Double,
    reason: String,
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    if (accessState.value != UserAccessState.SUPER_ADMIN) {
        onResult(false, "শুধুমাত্র সুপার এডমিন পেমেন্ট রিভার্স/সমন্বয় করতে পারবেন।")
        return
    }
    if (!_isOnline.value) {
        val msg = "রিভার্স বা সমন্বয় করতে ইন্টারনেট সংযোগ প্রয়োজন।"
        _snackbarEvents.tryEmit(msg)
        onResult(false, msg)
        return
    }
    viewModelScope.launch {
        _isBusy.value = true
        try {
            repository.reverseOnlineSavingsTransactionByAdmin(
                txRecord = txRecord,
                reversalAmount = reversalAmount,
                reason = reason
            ).fold(
                onSuccess = { revCode ->
                    _snackbarEvents.tryEmit("MFS রিভার্স ও ব্যালেন্স সমন্বয় সম্পন্ন ($revCode)।")
                    onResult(true, null)
                },
                onFailure = { err ->
                    val msg = err.localizedMessage?.takeIf { it.isNotBlank() } ?: "সমন্বয় ব্যর্থ হয়েছে।"
                    _snackbarEvents.tryEmit(msg)
                    onResult(false, msg)
                }
            )
        } finally {
            _isBusy.value = false
        }
    }
}

fun SocietyViewModel.editLoanByAdmin(
    existingLoan: LoanRecord,
    newMember: Member,
    principalAmount: Double,
    interestRate: Double,
    durationMonths: Int,
    customMonthlyInstallment: Double?,
    purpose: String,
    remarks: String,
    newStatus: String,
    policyNumber: String,
    disbursementMethod: String,
    disbursementReference: String,
    disbursementDate: String,
    endDate: String,
    disbursementRemarks: String,
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    if (accessState.value != UserAccessState.SUPER_ADMIN) {
        onResult(false, "শুধুমাত্র সুপার এডমিন ঋণের রেকর্ড সম্পাদনা করতে পারবেন।")
        return
    }
    if (!_isOnline.value) {
        val msg = "ঋণের রেকর্ড সম্পাদনা করতে ইন্টারনেট সংযোগ প্রয়োজন।"
        _snackbarEvents.tryEmit(msg)
        onResult(false, msg)
        return
    }
    viewModelScope.launch {
        _isBusy.value = true
        try {
            repository.editLoanByAdmin(
                existingLoan = existingLoan,
                newMember = newMember,
                principalAmount = principalAmount,
                interestRate = interestRate,
                durationMonths = durationMonths,
                customMonthlyInstallment = customMonthlyInstallment,
                purpose = purpose,
                remarks = remarks,
                newStatus = newStatus,
                policyNumber = policyNumber,
                disbursementMethod = disbursementMethod,
                disbursementReference = disbursementReference,
                disbursementDate = disbursementDate,
                endDate = endDate,
                disbursementRemarks = disbursementRemarks
            ).fold(
                onSuccess = {
                    _snackbarEvents.tryEmit("ঋণের তথ্য (${existingLoan.loanCode}) হালনাগাদ হয়েছে।")
                    onResult(true, null)
                },
                onFailure = { err ->
                    val msg = err.localizedMessage?.takeIf { it.isNotBlank() } ?: "ঋণের তথ্য সম্পাদনা ব্যর্থ হয়েছে।"
                    _snackbarEvents.tryEmit(msg)
                    onResult(false, msg)
                }
            )
        } finally {
            _isBusy.value = false
        }
    }
}

fun SocietyViewModel.deleteLoanByAdmin(
    loan: LoanRecord,
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    if (accessState.value != UserAccessState.SUPER_ADMIN) {
        onResult(false, "শুধুমাত্র সুপার এডমিন ঋণের রেকর্ড মুছে ফেলতে পারবেন।")
        return
    }
    if (!_isOnline.value) {
        val msg = "ঋণের রেকর্ড মুছে ফেলতে ইন্টারনেট সংযোগ প্রয়োজন।"
        _snackbarEvents.tryEmit(msg)
        onResult(false, msg)
        return
    }
    viewModelScope.launch {
        _isBusy.value = true
        try {
            repository.deleteLoanByAdmin(loan).fold(
                onSuccess = {
                    _snackbarEvents.tryEmit("ঋণের রেকর্ড (${loan.loanCode}) মুছে ফেলা হয়েছে।")
                    onResult(true, null)
                },
                onFailure = { err ->
                    val msg = err.localizedMessage?.takeIf { it.isNotBlank() } ?: "ঋণের রেকর্ড মুছে ফেলা যায়নি।"
                    _snackbarEvents.tryEmit(msg)
                    onResult(false, msg)
                }
            )
        } finally {
            _isBusy.value = false
        }
    }
}

fun SocietyViewModel.cancelLoanSafelyByAdmin(
    loan: LoanRecord,
    reason: String,
    onResult: (Boolean, String?) -> Unit = { _, _ -> }
) {
    if (accessState.value != UserAccessState.SUPER_ADMIN) {
        onResult(false, "শুধুমাত্র সুপার এডমিন ঋণ বাতিল ও সমন্বয় করতে পারবেন।")
        return
    }
    if (!_isOnline.value) {
        val msg = "ঋণ বাতিল ও সমন্বয় করতে ইন্টারনেট সংযোগ প্রয়োজন।"
        _snackbarEvents.tryEmit(msg)
        onResult(false, msg)
        return
    }
    viewModelScope.launch {
        _isBusy.value = true
        try {
            repository.cancelLoanSafelyByAdmin(loan, reason).fold(
                onSuccess = {
                    _snackbarEvents.tryEmit("ঋণ (${loan.loanCode}) নিরাপদভাবে বাতিল ও সমন্বয় করা হয়েছে।")
                    onResult(true, null)
                },
                onFailure = { err ->
                    val msg = err.localizedMessage?.takeIf { it.isNotBlank() } ?: "ঋণ বাতিল করা যায়নি।"
                    _snackbarEvents.tryEmit(msg)
                    onResult(false, msg)
                }
            )
        } finally {
            _isBusy.value = false
        }
    }
}
