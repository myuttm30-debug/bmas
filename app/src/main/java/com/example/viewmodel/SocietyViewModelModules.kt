package com.example.viewmodel

import android.net.Uri
import androidx.lifecycle.viewModelScope
import com.example.data.*
import com.example.media.MediaStorageManager
import com.example.offline.OfflineEntityTypes
import com.example.offline.OfflineOpTypes
import com.example.offline.OfflineSnapshotSerializer
import com.example.offline.OfflineSyncStatuses
import com.example.offline.PendingOperationEntity
import com.example.util.BengaliFormatters
import com.example.util.PhoneAndInputValidator
import com.example.util.PhoneAuthValidator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.util.UUID

internal fun SocietyViewModel.enqueueOfflineOp(
    entityType: String,
    operationType: String,
    entityId: String,
    displayTitle: String,
    amountDelta: Double = 0.0,
    payloadJson: String,
    baseUpdatedAtMillis: Long = 0L
) {
    val dao = offlineDao ?: return
    val txId = "${entityType}_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}"
    val op = PendingOperationEntity(
        operationId = txId,
        transactionId = txId,
        entityType = entityType,
        operationType = operationType,
        entityId = entityId,
        displayTitle = displayTitle,
        amountDelta = amountDelta,
        payloadJson = payloadJson,
        syncStatus = OfflineSyncStatuses.PENDING,
        baseUpdatedAtMillis = baseUpdatedAtMillis,
        createdAtMillis = System.currentTimeMillis()
    )
    viewModelScope.launch(Dispatchers.IO) {
        runCatching { dao.upsertOperation(op) }
    }
    _snackbarEvents.tryEmit("অফলাইনে সংরক্ষিত হয়েছে — ইন্টারনেট এলে স্বয়ংক্রিয়ভাবে সিঙ্ক হবে।")
}

// -----------------------------------------------------------------------------
// Comprehensive Customer/Member Registration, Section Edit & Audited Adjustments
// -----------------------------------------------------------------------------

fun SocietyViewModel.createMemberFull(
    name: String,
    nameEn: String = "",
    customMemberCode: String,
    email: String = "",
    phone: String = "",
    fatherName: String = "",
    motherName: String = "",
    dateOfBirth: String = "",
    gender: String = "",
    bloodGroup: String = "",
    occupation: String = "",
    nidNumber: String = "",
    presentAddress: String = "",
    permanentAddress: String = "",
    areaId: String = "",
    areaName: String = "",
    joiningDate: String = "",
    accountNumber: String = "",
    admissionFee: Double = 0.0,
    initialDeposit: Double = 0.0,
    status: String = "ACTIVE",
    notes: String = "",
    permissions: Map<String, Boolean> = emptyMap(),
    photoUri: Uri? = null,
    membershipValidityType: String = "",
    membershipDurationValue: Int = 0,
    membershipStartDate: String = "",
    membershipExpiryDate: String = ""
) {
    val cleanName = name.trim()
    if (cleanName.length < 2) {
        _snackbarEvents.tryEmit("সদস্যের পূর্ণ নাম কমপক্ষে ২ অক্ষরের লিখুন।")
        return
    }
    val cleanEmail = email.trim().take(120)
    if (cleanEmail.isNotBlank() && !PhoneAndInputValidator.isValidEmail(cleanEmail)) {
        _snackbarEvents.tryEmit("সঠিক Google ইমেইল ঠিকানা লিখুন।")
        return
    }
    val normEmail = PhoneAndInputValidator.normalizeEmail(cleanEmail)
    val cleanPhone = phone.trim()
    if (cleanPhone.isNotBlank() && !PhoneAndInputValidator.isValidBangladeshPhone(cleanPhone)) {
        _snackbarEvents.tryEmit("সঠিক ১১ সংখ্যার বাংলাদেশি মোবাইল নম্বর লিখুন।")
        return
    }
    val safeJoining = joiningDate.trim().ifBlank { BengaliFormatters.todayIsoDate() }
    val memberCode = customMemberCode.trim()
        .ifBlank { "BMAS-${(System.currentTimeMillis() % 100000).toString().padStart(4, '0')}" }
        .take(32)
    val safeInitDeposit = initialDeposit.coerceIn(0.0, 100_000_000.0)
    val safeAdmissionFee = admissionFee.coerceIn(0.0, 10_000_000.0)

    if (!_isOnline.value && offlineDao != null) {
        val docId = "MEM-${System.currentTimeMillis()}"
        val payload = JSONObject().apply {
            put("name", cleanName)
            put("nameEn", nameEn.trim())
            put("memberCode", memberCode)
            put("username", "")
            put("email", cleanEmail)
            put("normalizedEmail", normEmail)
            put("phone", cleanPhone)
            put("normalizedPhone", PhoneAndInputValidator.normalizeBangladeshPhone(cleanPhone))
            put("address", presentAddress.trim())
            put("presentAddress", presentAddress.trim())
            put("permanentAddress", permanentAddress.trim())
            put("fatherName", fatherName.trim())
            put("motherName", motherName.trim())
            put("dateOfBirth", dateOfBirth.trim())
            put("gender", gender.trim())
            put("bloodGroup", bloodGroup.trim())
            put("occupation", occupation.trim())
            put("nidNumber", nidNumber.trim())
            put("areaId", areaId.trim())
            put("areaName", areaName.trim())
            put("joiningDate", safeJoining)
            put("accountNumber", accountNumber.trim())
            put("admissionFee", safeAdmissionFee)
            put("initialDeposit", safeInitDeposit)
            put("status", status)
            put("notes", notes.trim())
            put("preCreated", true)
            put("accountLinked", false)
            put("loginEnabled", true)
            val safeVType = membershipValidityType.trim().uppercase()
            val safeVStart = if (safeVType.isNotBlank() && safeVType != "NONE") {
                membershipStartDate.trim().ifBlank { safeJoining }
            } else ""
            val safeVExpiry = when {
                safeVType == "" || safeVType == "NONE" -> ""
                membershipExpiryDate.trim().isNotBlank() -> membershipExpiryDate.trim()
                else -> com.example.util.MembershipValidityCalculator.calculateExpiryDate(
                    safeVStart,
                    safeVType,
                    membershipDurationValue
                )
            }
            put("membershipValidityType", safeVType)
            put("membershipDurationValue", if (safeVType in listOf("MONTHS", "YEARS")) membershipDurationValue else 0)
            put("membershipStartDate", safeVStart)
            put("membershipExpiryDate", safeVExpiry)
            put("membershipRenewedCount", 0)
            put("membershipLastRenewedAt", "")
            put("permissions", JSONObject().apply {
                permissions.forEach { (k, v) -> put(k, v) }
            })
        }.toString()
        enqueueOfflineOp(
            entityType = OfflineEntityTypes.MEMBER,
            operationType = OfflineOpTypes.CREATE,
            entityId = docId,
            displayTitle = "নতুন সদস্য: $cleanName ($memberCode)",
            amountDelta = safeInitDeposit + safeAdmissionFee,
            payloadJson = payload
        )
        if (status.equals("ACTIVE", ignoreCase = true)) {
            triggerMemberAccountActivatedSms(
                Member(
                    id = docId,
                    memberCode = memberCode,
                    name = cleanName,
                    phone = cleanPhone,
                    normalizedPhone = PhoneAndInputValidator.normalizeBangladeshPhone(cleanPhone),
                    status = "ACTIVE"
                )
            )
        }
        return
    }

    viewModelScope.launch {
        _isBusy.value = true
        _errorBanner.value = null
        try {
            var uploadedPhotoUrl: String? = null
            if (photoUri != null && appContext != null) {
                val photoRes = MediaStorageManager.uploadMemberProfilePhoto(
                    context = appContext,
                    uri = photoUri,
                    memberKey = memberCode
                )
                if (photoRes.isFailure) {
                    val msg = photoRes.exceptionOrNull()?.localizedMessage
                        ?: "সদস্যের ছবি আপলোড ব্যর্থ হয়েছে।"
                    _errorBanner.value = msg
                    _snackbarEvents.tryEmit(msg)
                    return@launch
                }
                uploadedPhotoUrl = photoRes.getOrNull()
            }

            val createRes = repository.createMemberByAdmin(
                name = cleanName,
                customMemberCode = memberCode,
                email = cleanEmail,
                phone = cleanPhone,
                address = presentAddress,
                status = status,
                userId = "",
                preCreated = true,
                accountLinked = false,
                photoUrl = uploadedPhotoUrl,
                nameEn = nameEn,
                fatherName = fatherName,
                motherName = motherName,
                dateOfBirth = dateOfBirth,
                gender = gender,
                bloodGroup = bloodGroup,
                occupation = occupation,
                nidNumber = nidNumber,
                presentAddress = presentAddress,
                permanentAddress = permanentAddress,
                areaId = areaId,
                areaName = areaName,
                joiningDate = safeJoining,
                accountNumber = accountNumber,
                admissionFee = safeAdmissionFee,
                initialDeposit = safeInitDeposit,
                notes = notes,
                permissions = permissions,
                membershipValidityType = membershipValidityType,
                membershipDurationValue = membershipDurationValue,
                membershipStartDate = membershipStartDate,
                membershipExpiryDate = membershipExpiryDate
            )
            createRes.fold(
                onSuccess = { created ->
                    _snackbarEvents.tryEmit("নতুন সদস্য সংরক্ষিত হয়েছে (${created.memberCode})")
                    if (created.status.equals("ACTIVE", ignoreCase = true)) {
                        triggerMemberAccountActivatedSms(created)
                    }
                },
                onFailure = { err ->
                    val msg = err.localizedMessage ?: "নতুন সদস্য তৈরি ব্যর্থ হয়েছে।"
                    _errorBanner.value = msg
                    _snackbarEvents.tryEmit(msg)
                }
            )
        } finally {
            _isBusy.value = false
        }
    }
}

fun SocietyViewModel.updateOrRenewMemberValidity(
    member: Member,
    actionType: String,
    validityType: String,
    durationValue: Int,
    startDate: String,
    customExpiryDate: String,
    notes: String = "",
    reactivateIfExpired: Boolean = true,
    deactivateMember: Boolean = false
) {
    viewModelScope.launch {
        _isBusy.value = true
        _errorBanner.value = null
        try {
            val useBackend = isPaymentBackendConfigured && _isOnline.value
            val backendResult = if (useBackend) {
                paymentApiClient.updateMemberValidity(
                    memberId = member.id,
                    actionType = actionType,
                    validityType = validityType,
                    durationValue = durationValue,
                    startDate = startDate,
                    expiryDate = customExpiryDate,
                    notes = notes,
                    reactivateIfExpired = reactivateIfExpired,
                    deactivateMember = deactivateMember
                )
            } else null

            val shouldUseRepositoryFallback = backendResult == null || (
                backendResult.isFailure &&
                    (backendResult.exceptionOrNull() as? com.example.payment.PaymentApiException)?.statusCode == 404
                )

            if (backendResult != null && backendResult.isSuccess) {
                val msg = when {
                    deactivateMember -> "${member.name}-কে সাময়িকভাবে নিষ্ক্রিয় করা হয়েছে (সঞ্চয় ও ঋণ অক্ষুণ্ণ)"
                    actionType.equals("RENEW", ignoreCase = true) -> "${member.name}-এর সদস্যপদ নবায়ন সম্পন্ন হয়েছে"
                    else -> "${member.name}-এর সদস্য মেয়াদ হালনাগাদ হয়েছে"
                }
                _snackbarEvents.tryEmit(msg)
                return@launch
            }

            if (!shouldUseRepositoryFallback && backendResult != null && backendResult.isFailure) {
                val msg = backendResult.exceptionOrNull()?.localizedMessage ?: "সদস্যের মেয়াদ হালনাগাদ ব্যর্থ হয়েছে।"
                _errorBanner.value = msg
                _snackbarEvents.tryEmit(msg)
                return@launch
            }

            val repoResult = repository.updateOrRenewMemberValidityByAdmin(
                member = member,
                actionType = actionType,
                validityType = validityType,
                durationValue = durationValue,
                startDate = startDate,
                customExpiryDate = customExpiryDate,
                notes = notes,
                reactivateIfExpired = reactivateIfExpired,
                deactivateMember = deactivateMember
            )
            repoResult.fold(
                onSuccess = {
                    val msg = when {
                        deactivateMember -> "${member.name}-কে সাময়িকভাবে নিষ্ক্রিয় করা হয়েছে (সঞ্চয় ও ঋণ অক্ষুণ্ণ)"
                        actionType.equals("RENEW", ignoreCase = true) -> "${member.name}-এর সদস্যপদ নবায়ন সম্পন্ন হয়েছে"
                        else -> "${member.name}-এর সদস্য মেয়াদ হালনাগাদ হয়েছে"
                    }
                    _snackbarEvents.tryEmit(msg)
                },
                onFailure = { err ->
                    val msg = err.localizedMessage ?: "সদস্যের মেয়াদ হালনাগাদ ব্যর্থ হয়েছে।"
                    _errorBanner.value = msg
                    _snackbarEvents.tryEmit(msg)
                }
            )
        } finally {
            _isBusy.value = false
        }
    }
}

fun SocietyViewModel.temporarilyDeactivateExpiredMember(member: Member) {
    updateOrRenewMemberValidity(
        member = member,
        actionType = com.example.util.MembershipValidityCalculator.ACTION_DEACTIVATE,
        validityType = member.membershipValidityType.ifBlank { "NONE" },
        durationValue = member.membershipDurationValue,
        startDate = member.membershipStartDate,
        customExpiryDate = member.membershipExpiryDate,
        notes = "মেয়াদ শেষ হওয়ায় অ্যাডমিন কর্তৃক সাময়িক নিষ্ক্রিয়",
        reactivateIfExpired = false,
        deactivateMember = true
    )
}

fun SocietyViewModel.updateMemberSectionOfflineAware(
    member: Member,
    sectionTitle: String,
    updates: Map<String, Any?>,
    newPhotoUri: Uri? = null,
    removePhoto: Boolean = false
) {
    if (!_isOnline.value && offlineDao != null) {
        if (newPhotoUri != null) {
            _snackbarEvents.tryEmit("নতুন ছবি আপলোড করতে ইন্টারনেট সংযোগ প্রয়োজন (অন্যান্য তথ্য অফলাইনে আপডেট হবে)।")
        }
        val payload = JSONObject().apply {
            put("_sectionTitle", sectionTitle)
            updates.forEach { (k, v) ->
                when (v) {
                    null -> put(k, JSONObject.NULL)
                    is Map<*, *> -> put(k, JSONObject().apply {
                        v.forEach { (mk, mv) -> if (mk is String) put(mk, mv) }
                    })
                    else -> put(k, v)
                }
            }
            if (removePhoto) put("photoUrl", "")
        }.toString()
        enqueueOfflineOp(
            entityType = OfflineEntityTypes.MEMBER,
            operationType = OfflineOpTypes.UPDATE,
            entityId = member.id,
            displayTitle = "${member.name} • $sectionTitle",
            payloadJson = payload,
            baseUpdatedAtMillis = member.updatedAt?.toDate()?.time ?: 0L
        )
        return
    }

    viewModelScope.launch {
        _isBusy.value = true
        _errorBanner.value = null
        try {
            val finalUpdates = updates.toMutableMap()
            if (newPhotoUri != null && appContext != null) {
                val photoRes = MediaStorageManager.uploadMemberProfilePhoto(
                    context = appContext,
                    uri = newPhotoUri,
                    memberKey = member.id
                )
                if (photoRes.isFailure) {
                    val msg = photoRes.exceptionOrNull()?.localizedMessage ?: "ছবি আপলোড ব্যর্থ হয়েছে।"
                    _errorBanner.value = msg
                    _snackbarEvents.tryEmit(msg)
                    return@launch
                }
                photoRes.getOrNull()?.let { finalUpdates["photoUrl"] = it }
            } else if (removePhoto) {
                finalUpdates["photoUrl"] = null
            }
            repository.updateMemberSection(member.id, sectionTitle, finalUpdates).fold(
                onSuccess = { _snackbarEvents.tryEmit("$sectionTitle সফলভাবে হালনাগাদ হয়েছে!") },
                onFailure = { err ->
                    val msg = err.localizedMessage ?: "হালনাগাদ ব্যর্থ হয়েছে।"
                    _errorBanner.value = msg
                    _snackbarEvents.tryEmit(msg)
                }
            )
        } finally {
            _isBusy.value = false
        }
    }
}

fun SocietyViewModel.setMemberPermissionsOfflineAware(
    member: Member,
    permissions: Map<String, Boolean>
) {
    updateMemberSectionOfflineAware(
        member = member,
        sectionTitle = "ব্যবহারকারীর অনুমতি (${member.memberCode})",
        updates = mapOf("permissions" to permissions)
    )
}

fun SocietyViewModel.createFinancialAdjustmentOfflineAware(
    member: Member,
    targetBucket: String,
    direction: String,
    amount: Double,
    reason: String,
    adjustedDate: String = BengaliFormatters.todayIsoDate()
) {
    if (amount <= 0.0 || reason.trim().length < 3) {
        _snackbarEvents.tryEmit("সঠিক পরিমাণ এবং কমপক্ষে ৩ অক্ষরের অডিট কারণ লিখুন।")
        return
    }
    if (!_isOnline.value && offlineDao != null) {
        val docId = "ADJ-${System.currentTimeMillis()}"
        val adjCode = BengaliFormatters.generateCode("ADJ")
        val payload = JSONObject().apply {
            put("adjustmentCode", adjCode)
            put("memberId", member.id)
            put("memberUserId", member.userId)
            put("memberName", member.name)
            put("memberCode", member.memberCode)
            put("targetBucket", targetBucket)
            put("direction", direction)
            put("amount", amount)
            put("reason", reason.trim())
            put("adjustedDate", adjustedDate.ifBlank { BengaliFormatters.todayIsoDate() })
        }.toString()
        enqueueOfflineOp(
            entityType = OfflineEntityTypes.ADJUSTMENT,
            operationType = OfflineOpTypes.CREATE,
            entityId = docId,
            displayTitle = "${member.name} • আর্থিক সমন্বয় (${BengaliFormatters.formatTaka(amount)})",
            amountDelta = if (direction == "DECREASE") -amount else amount,
            payloadJson = payload
        )
        return
    }
    runAction({ code -> "আর্থিক সংশোধন সংরক্ষিত হয়েছে ($code)" }) {
        repository.createFinancialAdjustment(
            member = member,
            targetBucket = targetBucket,
            direction = direction,
            amount = amount,
            reason = reason,
            adjustedDate = adjustedDate
        )
    }
}

// -----------------------------------------------------------------------------
// Dynamic App Branding & Logo
// -----------------------------------------------------------------------------

fun SocietyViewModel.saveBrandingOfflineAware(
    societyNameBn: String,
    societyNameEn: String,
    appTaglineBn: String,
    logoUriToKeep: String,
    newLogoUri: Uri?,
    iconPreset: String
) {
    val cleanBn = societyNameBn.trim()
    val cleanEn = societyNameEn.trim()
    if (cleanBn.length < 2) {
        _snackbarEvents.tryEmit("সমিতির বাংলা নাম কমপক্ষে ২ অক্ষরের হতে হবে।")
        return
    }
    if (!_isOnline.value && offlineDao != null) {
        if (newLogoUri != null) {
            _snackbarEvents.tryEmit("নতুন লোগো ছবি আপলোড করতে ইন্টারনেট সংযোগ প্রয়োজন (নাম ও ট্যাগলাইন অফলাইনে সেভ করা যাবে)।")
            return
        }
        val mergedHistory = buildList {
            if (logoUriToKeep.isNotBlank()) add(logoUriToKeep)
            settings.value.logoHistory.forEach { if (it.isNotBlank() && it != logoUriToKeep) add(it) }
        }.take(10)
        val updated = settings.value.copy(
            societyNameBn = cleanBn,
            societyNameEn = cleanEn,
            appTaglineBn = appTaglineBn.trim(),
            logoUri = logoUriToKeep,
            logoHistory = mergedHistory,
            iconPreset = iconPreset.ifBlank { "DEFAULT" }
        )
        enqueueOfflineOp(
            entityType = OfflineEntityTypes.SETTINGS,
            operationType = OfflineOpTypes.UPDATE,
            entityId = "general",
            displayTitle = "অ্যাপ ব্র্যান্ডিং হালনাগাদ: $cleanBn",
            payloadJson = OfflineSnapshotSerializer.settingsToJson(updated).toString()
        )
        return
    }

    viewModelScope.launch {
        _isBusy.value = true
        _errorBanner.value = null
        try {
            var resolvedLogo = logoUriToKeep
            if (newLogoUri != null && appContext != null) {
                val uploadRes = MediaStorageManager.uploadSocietyBrandingLogo(
                    context = appContext,
                    uri = newLogoUri
                )
                if (uploadRes.isFailure) {
                    val msg = uploadRes.exceptionOrNull()?.localizedMessage ?: "লোগো আপলোড ব্যর্থ হয়েছে।"
                    _errorBanner.value = msg
                    _snackbarEvents.tryEmit(msg)
                    return@launch
                }
                resolvedLogo = uploadRes.getOrNull().orEmpty()
            }
            repository.saveBrandingSettings(
                currentSettings = settings.value,
                societyNameBn = cleanBn,
                societyNameEn = cleanEn,
                appTaglineBn = appTaglineBn.trim(),
                logoUri = resolvedLogo,
                iconPreset = iconPreset
            ).fold(
                onSuccess = { _snackbarEvents.tryEmit("অ্যাপ ব্র্যান্ডিং ও লোগো সফলভাবে সংরক্ষিত হয়েছে!") },
                onFailure = { err ->
                    val msg = err.localizedMessage ?: "ব্র্যান্ডিং সংরক্ষণ ব্যর্থ হয়েছে।"
                    _errorBanner.value = msg
                    _snackbarEvents.tryEmit(msg)
                }
            )
        } finally {
            _isBusy.value = false
        }
    }
}

// -----------------------------------------------------------------------------
// Area Management
// -----------------------------------------------------------------------------

fun SocietyViewModel.upsertAreaOfflineAware(area: AreaRecord) {
    if (area.name.trim().length < 2) {
        _snackbarEvents.tryEmit("এলাকার নাম কমপক্ষে ২ অক্ষরের হতে হবে।")
        return
    }
    val isCreate = area.id.isBlank()
    val docId = area.id.ifBlank { "AREA-${System.currentTimeMillis()}" }
    val code = area.areaCode.ifBlank { BengaliFormatters.generateCode("AREA") }
    if (!_isOnline.value && offlineDao != null) {
        val payload = JSONObject().apply {
            put("areaCode", code)
            put("name", area.name.trim())
            put("upazilaOrZone", area.upazilaOrZone.trim())
            put("description", area.description.trim())
            put("collectorName", area.collectorName.trim())
            put("active", area.active)
        }.toString()
        enqueueOfflineOp(
            entityType = OfflineEntityTypes.AREA,
            operationType = if (isCreate) OfflineOpTypes.CREATE else OfflineOpTypes.UPDATE,
            entityId = docId,
            displayTitle = "এলাকা: ${area.name.trim()}",
            payloadJson = payload,
            baseUpdatedAtMillis = area.updatedAt?.toDate()?.time ?: 0L
        )
        return
    }
    runAction({ "এলাকার তথ্য সংরক্ষিত হয়েছে।" }) {
        repository.upsertArea(area.copy(id = docId, areaCode = code))
    }
}

fun SocietyViewModel.deleteAreaOfflineAware(area: AreaRecord) {
    if (!_isOnline.value && offlineDao != null) {
        enqueueOfflineOp(
            entityType = OfflineEntityTypes.AREA,
            operationType = OfflineOpTypes.DELETE,
            entityId = area.id,
            displayTitle = "এলাকা মুছে ফেলা: ${area.name}",
            payloadJson = JSONObject().apply { put("name", area.name) }.toString()
        )
        return
    }
    runAction({ "এলাকা মুছে ফেলা হয়েছে।" }) {
        repository.deleteArea(area)
    }
}

fun SocietyViewModel.assignMemberToAreaOfflineAware(member: Member, area: AreaRecord?) {
    updateMemberSectionOfflineAware(
        member = member,
        sectionTitle = "এলাকা নির্ধারণ (${member.memberCode})",
        updates = mapOf(
            "areaId" to (area?.id ?: ""),
            "areaName" to (area?.name ?: "")
        )
    )
}

// -----------------------------------------------------------------------------
// Committee Management
// -----------------------------------------------------------------------------

fun SocietyViewModel.upsertCommitteeOfflineAware(record: CommitteeMemberRecord) {
    if (record.name.trim().length < 2 || record.designation.trim().length < 2) {
        _snackbarEvents.tryEmit("কমিটি সদস্যের নাম ও পদবি লিখুন।")
        return
    }
    val isCreate = record.id.isBlank()
    val docId = record.id.ifBlank { "CMT-${System.currentTimeMillis()}" }
    val code = record.committeeCode.ifBlank { BengaliFormatters.generateCode("COM") }
    if (!_isOnline.value && offlineDao != null) {
        val payload = JSONObject().apply {
            put("committeeCode", code)
            put("memberId", record.memberId)
            put("memberCode", record.memberCode)
            put("name", record.name.trim())
            put("designation", record.designation.trim())
            put("phone", record.phone.trim())
            put("termStart", record.termStart.trim())
            put("termEnd", record.termEnd.trim())
            put("responsibilities", record.responsibilities.trim())
            put("active", record.active)
        }.toString()
        enqueueOfflineOp(
            entityType = OfflineEntityTypes.COMMITTEE,
            operationType = if (isCreate) OfflineOpTypes.CREATE else OfflineOpTypes.UPDATE,
            entityId = docId,
            displayTitle = "কমিটি: ${record.name.trim()} (${record.designation.trim()})",
            payloadJson = payload,
            baseUpdatedAtMillis = record.updatedAt?.toDate()?.time ?: 0L
        )
        return
    }
    runAction({ "কমিটি সদস্যের তথ্য সংরক্ষিত হয়েছে।" }) {
        repository.upsertCommitteeMember(record.copy(id = docId, committeeCode = code))
    }
}

fun SocietyViewModel.deleteCommitteeOfflineAware(record: CommitteeMemberRecord) {
    if (!_isOnline.value && offlineDao != null) {
        enqueueOfflineOp(
            entityType = OfflineEntityTypes.COMMITTEE,
            operationType = OfflineOpTypes.DELETE,
            entityId = record.id,
            displayTitle = "কমিটি থেকে অপসারণ: ${record.name}",
            payloadJson = JSONObject().apply { put("name", record.name) }.toString()
        )
        return
    }
    runAction({ "কমিটি সদস্য অপসারণ করা হয়েছে।" }) {
        repository.deleteCommitteeMember(record)
    }
}

// -----------------------------------------------------------------------------
// Products / Schemes Management
// -----------------------------------------------------------------------------

fun SocietyViewModel.upsertProductOfflineAware(record: SocietyProductRecord) {
    if (record.name.trim().length < 2) {
        _snackbarEvents.tryEmit("স্কিম/পণ্যের নাম লিখুন।")
        return
    }
    val isCreate = record.id.isBlank()
    val docId = record.id.ifBlank { "PRD-${System.currentTimeMillis()}" }
    val code = record.productCode.ifBlank { BengaliFormatters.generateCode("PRD") }
    if (!_isOnline.value && offlineDao != null) {
        val payload = JSONObject().apply {
            put("productCode", code)
            put("productType", record.productType)
            put("name", record.name.trim())
            put("interestOrProfitRate", record.interestOrProfitRate)
            put("minAmount", record.minAmount)
            put("maxAmount", record.maxAmount)
            put("durationMonths", record.durationMonths)
            put("active", record.active)
            put("description", record.description.trim())
        }.toString()
        enqueueOfflineOp(
            entityType = OfflineEntityTypes.PRODUCT,
            operationType = if (isCreate) OfflineOpTypes.CREATE else OfflineOpTypes.UPDATE,
            entityId = docId,
            displayTitle = "পণ্য/স্কিম: ${record.name.trim()}",
            payloadJson = payload,
            baseUpdatedAtMillis = record.updatedAt?.toDate()?.time ?: 0L
        )
        return
    }
    runAction({ "পণ্য/স্কিম সংরক্ষিত হয়েছে।" }) {
        repository.upsertSocietyProduct(record.copy(id = docId, productCode = code))
    }
}

fun SocietyViewModel.deleteProductOfflineAware(record: SocietyProductRecord) {
    if (!_isOnline.value && offlineDao != null) {
        enqueueOfflineOp(
            entityType = OfflineEntityTypes.PRODUCT,
            operationType = OfflineOpTypes.DELETE,
            entityId = record.id,
            displayTitle = "পণ্য মুছে ফেলা: ${record.name}",
            payloadJson = JSONObject().apply { put("name", record.name) }.toString()
        )
        return
    }
    runAction({ "পণ্য/স্কিম মুছে ফেলা হয়েছে।" }) {
        repository.deleteSocietyProduct(record)
    }
}

// -----------------------------------------------------------------------------
// Welfare Fund Management
// -----------------------------------------------------------------------------

fun SocietyViewModel.upsertWelfareOfflineAware(record: WelfareTransaction) {
    if (record.amount <= 0.0 || record.purpose.trim().length < 2) {
        _snackbarEvents.tryEmit("সঠিক পরিমাণ ও উদ্দেশ্য লিখুন।")
        return
    }
    val isCreate = record.id.isBlank()
    val docId = record.id.ifBlank { "WLF-${System.currentTimeMillis()}" }
    val code = record.txCode.ifBlank {
        BengaliFormatters.generateCode(if (record.entryType == "CONTRIBUTION") "WLC" else "WLG")
    }
    if (!_isOnline.value && offlineDao != null) {
        val payload = JSONObject().apply {
            put("txCode", code)
            put("entryType", record.entryType)
            put("memberId", record.memberId)
            put("memberName", record.memberName)
            put("memberCode", record.memberCode)
            put("amount", record.amount)
            put("paymentMethod", record.paymentMethod)
            put("entryDate", record.entryDate.ifBlank { BengaliFormatters.todayIsoDate() })
            put("purpose", record.purpose.trim())
        }.toString()
        enqueueOfflineOp(
            entityType = OfflineEntityTypes.WELFARE,
            operationType = if (isCreate) OfflineOpTypes.CREATE else OfflineOpTypes.UPDATE,
            entityId = docId,
            displayTitle = "কল্যাণ তহবিল (${if (record.entryType == "CONTRIBUTION") "জমা" else "অনুদান"}) • ${BengaliFormatters.formatTaka(record.amount)}",
            amountDelta = if (record.entryType == "CONTRIBUTION") record.amount else -record.amount,
            payloadJson = payload,
            baseUpdatedAtMillis = record.updatedAt?.toDate()?.time ?: 0L
        )
        return
    }
    runAction({ "কল্যাণ তহবিল এন্ট্রি সংরক্ষিত হয়েছে।" }) {
        repository.upsertWelfareTransaction(record.copy(id = docId, txCode = code))
    }
}

fun SocietyViewModel.deleteWelfareOfflineAware(record: WelfareTransaction) {
    if (!_isOnline.value && offlineDao != null) {
        enqueueOfflineOp(
            entityType = OfflineEntityTypes.WELFARE,
            operationType = OfflineOpTypes.DELETE,
            entityId = record.id,
            displayTitle = "কল্যাণ তহবিল মুছে ফেলা: ${record.txCode}",
            payloadJson = JSONObject().apply { put("txCode", record.txCode) }.toString()
        )
        return
    }
    runAction({ "কল্যাণ তহবিল এন্ট্রি মুছে ফেলা হয়েছে।" }) {
        repository.deleteWelfareTransaction(record)
    }
}

// -----------------------------------------------------------------------------
// Banking Accounts & Transactions
// -----------------------------------------------------------------------------

fun SocietyViewModel.upsertBankAccountOfflineAware(record: BankAccountRecord) {
    if (record.bankName.trim().length < 2 || record.accountNumber.trim().length < 4 || record.accountHolderName.trim().length < 2) {
        _snackbarEvents.tryEmit("ব্যাংকের নাম, অ্যাকাউন্ট নম্বর এবং হিসাবধারীর নাম সঠিকভাবে লিখুন।")
        return
    }
    val isCreate = record.id.isBlank()
    val docId = record.id.ifBlank { "BNK-${System.currentTimeMillis()}" }
    val code = record.accountCode.ifBlank { BengaliFormatters.generateCode("BNK") }
    if (!_isOnline.value && offlineDao != null) {
        val payload = JSONObject().apply {
            put("accountCode", code)
            put("bankName", record.bankName.trim())
            put("branchName", record.branchName.trim())
            put("accountNumber", record.accountNumber.trim())
            put("accountHolderName", record.accountHolderName.trim())
            put("accountType", record.accountType)
            put("currentBalance", record.currentBalance)
            put("active", record.active)
            put("notes", record.notes.trim())
        }.toString()
        enqueueOfflineOp(
            entityType = OfflineEntityTypes.BANK_ACCOUNT,
            operationType = if (isCreate) OfflineOpTypes.CREATE else OfflineOpTypes.UPDATE,
            entityId = docId,
            displayTitle = "ব্যাংক হিসাব: ${record.bankName.trim()} (${record.accountNumber.trim()})",
            payloadJson = payload,
            baseUpdatedAtMillis = record.updatedAt?.toDate()?.time ?: 0L
        )
        return
    }
    runAction({ "ব্যাংক হিসাব সংরক্ষিত হয়েছে।" }) {
        repository.upsertBankAccount(record.copy(id = docId, accountCode = code))
    }
}

fun SocietyViewModel.deleteBankAccountOfflineAware(record: BankAccountRecord) {
    if (!_isOnline.value && offlineDao != null) {
        enqueueOfflineOp(
            entityType = OfflineEntityTypes.BANK_ACCOUNT,
            operationType = OfflineOpTypes.DELETE,
            entityId = record.id,
            displayTitle = "ব্যাংক হিসাব মুছে ফেলা: ${record.bankName}",
            payloadJson = JSONObject().apply { put("bankName", record.bankName) }.toString()
        )
        return
    }
    runAction({ "ব্যাংক হিসাব মুছে ফেলা হয়েছে।" }) {
        repository.deleteBankAccount(record)
    }
}

fun SocietyViewModel.recordBankTransactionOfflineAware(
    account: BankAccountRecord,
    entryType: String,
    amount: Double,
    entryDate: String,
    referenceNumber: String,
    description: String
) {
    if (amount <= 0.0) {
        _snackbarEvents.tryEmit("সঠিক টাকার পরিমাণ লিখুন।")
        return
    }
    if (entryType == "WITHDRAWAL" && amount > account.currentBalance) {
        _snackbarEvents.tryEmit("ব্যাংক হিসাবে পর্যাপ্ত ব্যালেন্স নেই (বর্তমান: ${BengaliFormatters.formatTaka(account.currentBalance)})।")
        return
    }
    if (!_isOnline.value && offlineDao != null) {
        val docId = "BTX-${System.currentTimeMillis()}"
        val txCode = BengaliFormatters.generateCode(if (entryType == "DEPOSIT") "BDP" else "BWD")
        val payload = JSONObject().apply {
            put("txCode", txCode)
            put("bankAccountId", account.id)
            put("bankName", account.bankName)
            put("accountNumber", account.accountNumber)
            put("entryType", entryType)
            put("amount", amount)
            put("entryDate", entryDate.ifBlank { BengaliFormatters.todayIsoDate() })
            put("referenceNumber", referenceNumber.trim())
            put("description", description.trim())
        }.toString()
        enqueueOfflineOp(
            entityType = OfflineEntityTypes.BANK_TX,
            operationType = OfflineOpTypes.CREATE,
            entityId = docId,
            displayTitle = "${account.bankName} • ${if (entryType == "DEPOSIT") "জমা" else "উত্তোলন"} (${BengaliFormatters.formatTaka(amount)})",
            amountDelta = if (entryType == "DEPOSIT") amount else -amount,
            payloadJson = payload
        )
        return
    }
    runAction({ code -> "ব্যাংক লেনদেন সফল হয়েছে ($code)" }) {
        repository.recordBankTransaction(account, entryType, amount, entryDate, referenceNumber, description)
    }
}

fun SocietyViewModel.deleteBankTransactionOfflineAware(tx: BankTransactionRecord) {
    runAction({ "ব্যাংক লেনদেন মুছে ফেলা হয়েছে।" }) {
        repository.deleteBankTransaction(tx)
    }
}

// -----------------------------------------------------------------------------
// Staff Salaries Management
// -----------------------------------------------------------------------------

fun SocietyViewModel.upsertStaffSalaryOfflineAware(record: StaffSalaryRecord) {
    if (record.staffName.trim().length < 2 || record.designation.trim().length < 2) {
        _snackbarEvents.tryEmit("কর্মচারীর নাম ও পদবি লিখুন।")
        return
    }
    val isCreate = record.id.isBlank()
    val docId = record.id.ifBlank { "SAL-${System.currentTimeMillis()}" }
    val code = record.salaryCode.ifBlank { BengaliFormatters.generateCode("SAL") }
    val net = (record.baseAmount.coerceAtLeast(0.0) + record.bonusAmount.coerceAtLeast(0.0) - record.deductionAmount.coerceAtLeast(0.0)).coerceAtLeast(0.0)
    if (!_isOnline.value && offlineDao != null) {
        val payload = JSONObject().apply {
            put("salaryCode", code)
            put("staffName", record.staffName.trim())
            put("designation", record.designation.trim())
            put("phone", record.phone.trim())
            put("salaryMonth", record.salaryMonth.ifBlank { BengaliFormatters.currentYearMonth() })
            put("baseAmount", record.baseAmount.coerceAtLeast(0.0))
            put("bonusAmount", record.bonusAmount.coerceAtLeast(0.0))
            put("deductionAmount", record.deductionAmount.coerceAtLeast(0.0))
            put("netAmount", net)
            put("paymentMethod", record.paymentMethod)
            put("paymentDate", record.paymentDate.ifBlank { BengaliFormatters.todayIsoDate() })
            put("status", record.status)
            put("notes", record.notes.trim())
        }.toString()
        enqueueOfflineOp(
            entityType = OfflineEntityTypes.STAFF_SALARY,
            operationType = if (isCreate) OfflineOpTypes.CREATE else OfflineOpTypes.UPDATE,
            entityId = docId,
            displayTitle = "বেতন: ${record.staffName.trim()} (${BengaliFormatters.formatTaka(net)})",
            amountDelta = -net,
            payloadJson = payload,
            baseUpdatedAtMillis = record.updatedAt?.toDate()?.time ?: 0L
        )
        return
    }
    runAction({ "কর্মচারীর বেতন সংরক্ষিত হয়েছে।" }) {
        repository.upsertStaffSalary(record.copy(id = docId, salaryCode = code, netAmount = net))
    }
}

fun SocietyViewModel.deleteStaffSalaryOfflineAware(record: StaffSalaryRecord) {
    if (!_isOnline.value && offlineDao != null) {
        enqueueOfflineOp(
            entityType = OfflineEntityTypes.STAFF_SALARY,
            operationType = OfflineOpTypes.DELETE,
            entityId = record.id,
            displayTitle = "বেতন মুছে ফেলা: ${record.staffName}",
            payloadJson = JSONObject().apply { put("staffName", record.staffName) }.toString()
        )
        return
    }
    runAction({ "বেতন রেকর্ড মুছে ফেলা হয়েছে।" }) {
        repository.deleteStaffSalary(record)
    }
}

// -----------------------------------------------------------------------------
// Digital Money Ledger & Repayment Admin CRUD Actions
// -----------------------------------------------------------------------------

fun SocietyViewModel.upsertMemberLedgerEntryByAdmin(
    existingEntry: MemberLedgerEntry?,
    member: Member,
    entryKind: String,
    direction: String,
    amount: Double,
    paymentMethod: String,
    entryDate: String,
    description: String,
    referenceId: String,
    editReason: String = "",
    onResult: (Result<String>) -> Unit = {}
) {
    viewModelScope.launch {
        _isBusy.value = true
        _errorBanner.value = null
        try {
            val res = repository.upsertMemberLedgerEntryByAdmin(
                existingEntry = existingEntry,
                member = member,
                entryKind = entryKind,
                direction = direction,
                amount = amount,
                paymentMethod = paymentMethod,
                entryDate = entryDate,
                description = description,
                referenceId = referenceId,
                editReason = editReason
            )
            res.fold(
                onSuccess = {
                    val msg = if (existingEntry == null) {
                        "হিসাব খাতায় নতুন লেনদেন সংরক্ষিত হয়েছে।"
                    } else {
                        "হিসাব খাতার লেনদেন হালনাগাদ হয়েছে।"
                    }
                    _snackbarEvents.tryEmit(msg)
                },
                onFailure = { err ->
                    val msg = err.localizedMessage ?: "হিসাব খাতা সংরক্ষণ ব্যর্থ হয়েছে।"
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

fun SocietyViewModel.deleteMemberLedgerEntryByAdmin(
    entry: MemberLedgerEntry,
    onResult: (Result<Unit>) -> Unit = {}
) {
    viewModelScope.launch {
        _isBusy.value = true
        _errorBanner.value = null
        try {
            val res = repository.deleteMemberLedgerEntryByAdmin(entry)
            res.fold(
                onSuccess = { _snackbarEvents.tryEmit("হিসাব খাতার এন্ট্রি মুছে ফেলা হয়েছে।") },
                onFailure = { err ->
                    val msg = err.localizedMessage ?: "এন্ট্রি মুছে ফেলা যায়নি।"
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

fun SocietyViewModel.editLoanRepaymentByAdmin(
    repayment: LoanRepayment,
    newAmount: Double,
    newPaymentMethod: String,
    newPaymentDate: String,
    newRemarks: String,
    onResult: (Result<Unit>) -> Unit = {}
) {
    viewModelScope.launch {
        _isBusy.value = true
        _errorBanner.value = null
        try {
            val res = repository.editLoanRepaymentByAdmin(
                existingRepayment = repayment,
                newAmount = newAmount,
                newPaymentMethod = newPaymentMethod,
                newPaymentDate = newPaymentDate,
                newRemarks = newRemarks
            )
            res.fold(
                onSuccess = { _snackbarEvents.tryEmit("কিস্তি রেকর্ড হালনাগাদ ও সমন্বয় সম্পন্ন হয়েছে।") },
                onFailure = { err ->
                    val msg = err.localizedMessage ?: "কিস্তি সম্পাদনা ব্যর্থ হয়েছে।"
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

fun SocietyViewModel.deleteLoanRepaymentByAdmin(
    repayment: LoanRepayment,
    onResult: (Result<Unit>) -> Unit = {}
) {
    viewModelScope.launch {
        _isBusy.value = true
        _errorBanner.value = null
        try {
            val res = repository.deleteLoanRepaymentByAdmin(repayment)
            res.fold(
                onSuccess = { _snackbarEvents.tryEmit("কিস্তি রেকর্ড মুছে ফেলা ও ঋণ হিসাব সমন্বয় হয়েছে।") },
                onFailure = { err ->
                    val msg = err.localizedMessage ?: "কিস্তি রেকর্ড মুছে ফেলা যায়নি।"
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

