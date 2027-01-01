package com.example.data

import android.content.Context
import android.net.Uri
import com.example.media.MediaStorageManager
import com.example.util.BengaliFormatters
import com.example.util.FdrCalculator
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.tasks.await

// -----------------------------------------------------------------------------
// FDR Offers & Member Interest Requests Repository Module
// Strictly separate from fdr_accounts financial records.
// -----------------------------------------------------------------------------

object FdrOfferAudienceHelper {

    fun normalizeAudienceType(raw: String): String =
        SavingsPlanAudienceHelper.normalizeAudienceType(raw)

    fun resolveAudience(
        audienceType: String,
        selectedMemberIds: List<String>,
        targetGroupId: String,
        targetGroupName: String,
        allMembers: List<Member>,
        allAreas: List<AreaRecord>,
        publishedAndActive: Boolean
    ): ResolvedSavingsPlanAudience {
        return SavingsPlanAudienceHelper.resolveAudience(
            audienceType = audienceType,
            selectedMemberIds = selectedMemberIds,
            targetGroupId = targetGroupId,
            targetGroupName = targetGroupName,
            allMembers = allMembers,
            allAreas = allAreas,
            published = publishedAndActive
        )
    }

    fun isOfferVisibleToMember(
        offer: FdrOffer,
        uid: String,
        memberId: String = "",
        memberAreaId: String = ""
    ): Boolean {
        if (!offer.published || offer.status != "PUBLISHED") return false
        val type = normalizeAudienceType(offer.audienceType)
        if ("ALL" in offer.publishedAudienceKeys) return true
        if (uid.isNotBlank() && uid in offer.publishedAudienceKeys) return true
        return when (type) {
            "ALL" -> offer.publishedAudienceKeys.isEmpty() || "ALL" in offer.publishedAudienceKeys
            "SINGLE_MEMBER", "SELECTED_MEMBERS" ->
                (uid.isNotBlank() && uid in offer.targetMemberUids) ||
                    (memberId.isNotBlank() && memberId in offer.targetMemberIds)
            "GROUP" ->
                (uid.isNotBlank() && uid in offer.targetMemberUids) ||
                    (memberId.isNotBlank() && memberId in offer.targetMemberIds) ||
                    (memberAreaId.isNotBlank() && offer.targetGroupId == memberAreaId)
            else -> false
        }
    }

    fun audienceSummaryBn(offer: FdrOffer): String {
        return when (normalizeAudienceType(offer.audienceType)) {
            "ALL" -> "সকল সদস্য"
            "SINGLE_MEMBER" -> {
                val first = offer.targetMemberNames.firstOrNull()?.takeIf { it.isNotBlank() }
                val code = offer.targetMemberCodes.firstOrNull()?.takeIf { it.isNotBlank() }
                if (first != null && code != null) "নির্দিষ্ট সদস্য: $first ($code)"
                else if (first != null) "নির্দিষ্ট সদস্য: $first"
                else "নির্দিষ্ট একজন সদস্য"
            }
            "SELECTED_MEMBERS" -> {
                val count = maxOf(offer.targetMemberIds.size, offer.targetMemberNames.size)
                val preview = offer.targetMemberNames.take(2).joinToString(", ")
                if (preview.isNotBlank() && count > 2) {
                    "$preview সহ ${BengaliFormatters.formatCount(count)} জন"
                } else if (preview.isNotBlank()) {
                    "নির্বাচিত (${BengaliFormatters.formatCount(count)} জন): $preview"
                } else {
                    "নির্বাচিত ${BengaliFormatters.formatCount(count)} জন সদস্য"
                }
            }
            "GROUP" -> {
                val grp = offer.targetGroupName.ifBlank { "নির্দিষ্ট গ্রুপ/এলাকা" }
                val cnt = maxOf(offer.targetMemberIds.size, offer.targetMemberUids.size)
                "গ্রুপ/এলাকা: $grp (${BengaliFormatters.formatCount(cnt)} জন)"
            }
            else -> "সকল সদস্য"
        }
    }

    fun rateSummaryBn(offer: FdrOffer): String {
        return if (offer.profitRateType.equals("RANGE", ignoreCase = true) &&
            offer.profitRateMax > offer.profitRateMin
        ) {
            "${BengaliFormatters.formatPercentBn(offer.profitRateMin)} – ${BengaliFormatters.formatPercentBn(offer.profitRateMax)}"
        } else {
            val rate = if (offer.profitRateType.equals("RANGE", ignoreCase = true)) offer.profitRateMin else offer.profitRatePercent
            BengaliFormatters.formatPercentBn(rate)
        }
    }
}

fun SocietyRepository.observeFdrOffers(isAdmin: Boolean, uid: String): Flow<List<FdrOffer>> {
    val path = "fdr_offers"
    if (isAdmin) {
        return db.collection(path)
            .snapshots()
            .map { snap ->
                snap.toObjects(FdrOffer::class.java, estimate)
                    .sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
            }
            .resilientStream(OperationType.LIST, path)
    }
    val publicFlow = db.collection(path)
        .whereArrayContains("publishedAudienceKeys", "ALL")
        .snapshots()
        .map { it.toObjects(FdrOffer::class.java, estimate) }
        .resilientStream(OperationType.LIST, path)
        .onStart { emit(emptyList()) }
    val targetedFlow = db.collection(path)
        .whereArrayContains("publishedAudienceKeys", uid)
        .snapshots()
        .map { it.toObjects(FdrOffer::class.java, estimate) }
        .resilientStream(OperationType.LIST, path)
        .onStart { emit(emptyList()) }

    return combine(publicFlow, targetedFlow) { pubList, targetedList ->
        (pubList + targetedList)
            .distinctBy { it.id }
            .filter { it.published && it.status == "PUBLISHED" }
            .sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
    }.resilientStream(OperationType.LIST, path)
}

fun SocietyRepository.observeFdrOfferInterests(isAdmin: Boolean, uid: String): Flow<List<FdrOfferInterest>> {
    val path = "fdr_offer_interests"
    val query = if (isAdmin) db.collection(path)
    else db.collection(path).whereEqualTo("memberUserId", uid)
    return query.snapshots()
        .map { snap ->
            snap.toObjects(FdrOfferInterest::class.java, estimate)
                .sortedByDescending { it.createdAt ?: it.updatedAt ?: Timestamp(0, 0) }
        }
        .resilientStream(OperationType.LIST, path)
}

private suspend fun SocietyRepository.dispatchFdrOfferNotifications(
    offerId: String,
    notificationTitle: String,
    notificationBody: String,
    audience: ResolvedSavingsPlanAudience
) {
    if (audience.audienceType == "ALL") {
        runCatching {
            sendNotificationInternal(
                title = notificationTitle,
                message = notificationBody,
                targetType = "ALL",
                targetUserId = "ALL",
                targetMemberName = "সকল সদস্য",
                category = "FDR_OFFER",
                deepLinkType = "FDR_OFFER",
                deepLinkId = offerId
            )
        }
    } else {
        audience.resolvedRecipients.take(100).forEach { member ->
            runCatching {
                sendNotificationInternal(
                    title = notificationTitle,
                    message = notificationBody,
                    targetType = "MEMBER",
                    targetUserId = member.userId,
                    targetMemberName = member.name,
                    category = "FDR_OFFER",
                    deepLinkType = "FDR_OFFER",
                    deepLinkId = offerId
                )
            }
        }
    }
}

suspend fun SocietyRepository.upsertFdrOfferByAdmin(
    appContext: Context?,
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
    targetGroupName: String = existingOffer?.targetGroupName ?: "",
    allMembers: List<Member> = emptyList(),
    allAreas: List<AreaRecord> = emptyList()
): Result<String> {
    val cleanTitle = title.trim().take(120)
    val cleanDesc = description.trim().take(800)
    val cleanTerms = termsAndConditions.trim().take(1000)
    val cleanUnit = if (durationUnit.trim().equals("YEARS", ignoreCase = true)) "YEARS" else "MONTHS"
    val cleanRateType = if (profitRateType.trim().equals("RANGE", ignoreCase = true)) "RANGE" else "FIXED"
    val cleanMethod = if (profitCalculationMethod in SocietyConstants.FDR_PROFIT_METHODS) profitCalculationMethod else "SIMPLE"
    val cleanStart = startDate.trim()
    val cleanEnd = endDate.trim()

    val offerCode = existingOffer?.offerCode?.takeIf { it.isNotBlank() }
        ?: existingOffer?.id?.takeIf { it.isNotBlank() }
        ?: BengaliFormatters.generateCode("FDRO")
    val docId = existingOffer?.id?.takeIf { it.isNotBlank() } ?: offerCode
    val docPath = "fdr_offers/$docId"

    return try {
        val adminUid = requireUserId()
        val actorName = currentActorName().take(100).ifBlank { "সুপার এডমিন" }

        require(cleanTitle.length >= 2) { "FDR অফারের নাম কমপক্ষে ২ অক্ষরের লিখুন।" }
        require(minDepositAmount > 0.0 && minDepositAmount <= 500_000_000.0) {
            "সঠিক ন্যূনতম জমার পরিমাণ লিখুন।"
        }
        require(maxDepositAmount == 0.0 || (maxDepositAmount >= minDepositAmount && maxDepositAmount <= 500_000_000.0)) {
            "সর্বোচ্চ জমার সীমা অবশ্যই ন্যূনতম জমার সমান বা বেশি হতে হবে (সীমা না থাকলে ০ দিন)।"
        }
        if (cleanUnit == "YEARS") {
            require(durationValue in 1..20) { "মেয়াদ ১ থেকে ২০ বছরের মধ্যে হতে হবে।" }
        } else {
            require(durationValue in 1..240) { "মেয়াদ ১ থেকে ২৪০ মাসের মধ্যে হতে হবে।" }
        }
        val durationMonths = FdrCalculator.resolveDurationMonths(durationValue, cleanUnit)

        val resolvedPrimaryRate: Double
        val resolvedMinRate: Double
        val resolvedMaxRate: Double
        if (cleanRateType == "RANGE") {
            require(profitRateMin > 0.0 && profitRateMax >= profitRateMin && profitRateMax <= 100.0) {
                "মুনাফার হার পরিসীমা ০.০১% থেকে ১০০%-এর মধ্যে সঠিকভাবে লিখুন।"
            }
            resolvedMinRate = profitRateMin
            resolvedMaxRate = profitRateMax
            resolvedPrimaryRate = profitRateMin
        } else {
            require(profitRatePercent > 0.0 && profitRatePercent <= 100.0) {
                "মুনাফার হার ০.০১% থেকে ১০০%-এর মধ্যে হতে হবে।"
            }
            resolvedPrimaryRate = profitRatePercent
            resolvedMinRate = profitRatePercent
            resolvedMaxRate = profitRatePercent
        }

        if (cleanStart.isNotBlank()) {
            require(FdrCalculator.isValidIsoDate(cleanStart)) { "অফার শুরুর তারিখ YYYY-MM-DD ফরম্যাটে লিখুন।" }
        }
        if (cleanEnd.isNotBlank()) {
            require(FdrCalculator.isValidIsoDate(cleanEnd)) { "অফার শেষের তারিখ YYYY-MM-DD ফরম্যাটে লিখুন।" }
        }
        if (cleanStart.isNotBlank() && cleanEnd.isNotBlank()) {
            require(cleanEnd >= cleanStart) { "অফার শেষের তারিখ শুরুর তারিখের সমান বা পরের হতে হবে।" }
        }

        val normalizedAudience = FdrOfferAudienceHelper.normalizeAudienceType(audienceType)
        if (normalizedAudience == "SINGLE_MEMBER" || normalizedAudience == "SELECTED_MEMBERS") {
            require(selectedMemberIds.any { it.isNotBlank() }) { "অন্তত একজন সদস্য নির্বাচন করুন।" }
        } else if (normalizedAudience == "GROUP") {
            require(targetGroupId.isNotBlank() || targetGroupName.isNotBlank()) { "একটি গ্রুপ বা এলাকা নির্বাচন করুন।" }
        }

        val effectiveStatus = if (publishImmediately) "PUBLISHED" else "UNPUBLISHED"
        val resolvedAudience = FdrOfferAudienceHelper.resolveAudience(
            audienceType = normalizedAudience,
            selectedMemberIds = selectedMemberIds,
            targetGroupId = targetGroupId,
            targetGroupName = targetGroupName,
            allMembers = allMembers,
            allAreas = allAreas,
            publishedAndActive = publishImmediately
        )

        var resolvedBannerUrl = if (removeExistingBanner) "" else existingOffer?.bannerUrl.orEmpty()
        var resolvedBannerPath = if (removeExistingBanner) "" else existingOffer?.bannerStoragePath.orEmpty()

        if (newBannerUri != null) {
            val ctx = appContext
                ?: throw IllegalStateException("ব্যানার আপলোডের জন্য অ্যাপ কনটেক্সট পাওয়া যায়নি।")
            val uploadAsset = MediaStorageManager.uploadFdrOfferBanner(ctx, newBannerUri, offerCode)
                .getOrElse { throw it }
            if (resolvedBannerPath.isNotBlank() && resolvedBannerPath != uploadAsset.storagePath) {
                runCatching { MediaStorageManager.deleteStoragePaths(listOf(resolvedBannerPath)) }
            }
            resolvedBannerUrl = uploadAsset.downloadUrl
            resolvedBannerPath = uploadAsset.storagePath
        } else if (removeExistingBanner && existingOffer?.bannerStoragePath?.isNotBlank() == true) {
            runCatching { MediaStorageManager.deleteStoragePaths(listOf(existingOffer.bannerStoragePath)) }
        }

        val ref = db.collection("fdr_offers").document(docId)
        val wasAlreadyPublished = existingOffer?.published == true && existingOffer.status == "PUBLISHED"
        val isNewDoc = existingOffer == null
        val snapExists = if (isNewDoc) {
            runCatching { ref.get(Source.CACHE).await().exists() }.getOrDefault(false)
        } else true

        if (isNewDoc || !snapExists) {
            val payload = hashMapOf<String, Any>(
                "offerCode" to offerCode,
                "title" to cleanTitle,
                "description" to cleanDesc,
                "minDepositAmount" to minDepositAmount,
                "maxDepositAmount" to maxDepositAmount,
                "durationValue" to durationValue,
                "durationUnit" to cleanUnit,
                "durationMonths" to durationMonths,
                "profitRateType" to cleanRateType,
                "profitRatePercent" to resolvedPrimaryRate,
                "profitRateMin" to resolvedMinRate,
                "profitRateMax" to resolvedMaxRate,
                "profitCalculationMethod" to cleanMethod,
                "startDate" to cleanStart,
                "endDate" to cleanEnd,
                "termsAndConditions" to cleanTerms,
                "bannerUrl" to resolvedBannerUrl,
                "bannerStoragePath" to resolvedBannerPath,
                "audienceType" to resolvedAudience.audienceType,
                "targetMemberIds" to resolvedAudience.targetMemberIds,
                "targetMemberUids" to resolvedAudience.targetMemberUids,
                "targetMemberCodes" to resolvedAudience.targetMemberCodes,
                "targetMemberNames" to resolvedAudience.targetMemberNames,
                "targetGroupId" to resolvedAudience.targetGroupId,
                "targetGroupName" to resolvedAudience.targetGroupName,
                "publishedAudienceKeys" to resolvedAudience.publishedAudienceKeys,
                "published" to publishImmediately,
                "status" to effectiveStatus,
                "cancelReason" to "",
                "createdBy" to (existingOffer?.createdBy?.ifBlank { adminUid } ?: adminUid),
                "createdByName" to (existingOffer?.createdByName?.ifBlank { actorName } ?: actorName),
                "updatedBy" to adminUid,
                "updatedByName" to actorName,
                "createdAt" to (existingOffer?.createdAt ?: FieldValue.serverTimestamp()),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()
        } else {
            val updates = hashMapOf<String, Any>(
                "title" to cleanTitle,
                "description" to cleanDesc,
                "minDepositAmount" to minDepositAmount,
                "maxDepositAmount" to maxDepositAmount,
                "durationValue" to durationValue,
                "durationUnit" to cleanUnit,
                "durationMonths" to durationMonths,
                "profitRateType" to cleanRateType,
                "profitRatePercent" to resolvedPrimaryRate,
                "profitRateMin" to resolvedMinRate,
                "profitRateMax" to resolvedMaxRate,
                "profitCalculationMethod" to cleanMethod,
                "startDate" to cleanStart,
                "endDate" to cleanEnd,
                "termsAndConditions" to cleanTerms,
                "bannerUrl" to resolvedBannerUrl,
                "bannerStoragePath" to resolvedBannerPath,
                "audienceType" to resolvedAudience.audienceType,
                "targetMemberIds" to resolvedAudience.targetMemberIds,
                "targetMemberUids" to resolvedAudience.targetMemberUids,
                "targetMemberCodes" to resolvedAudience.targetMemberCodes,
                "targetMemberNames" to resolvedAudience.targetMemberNames,
                "targetGroupId" to resolvedAudience.targetGroupId,
                "targetGroupName" to resolvedAudience.targetGroupName,
                "publishedAudienceKeys" to resolvedAudience.publishedAudienceKeys,
                "published" to publishImmediately,
                "status" to effectiveStatus,
                "cancelReason" to "",
                "updatedBy" to adminUid,
                "updatedByName" to actorName,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ref.update(updates).await()
        }

        if (publishImmediately) {
            val durLabel = FdrCalculator.formatOfferDurationBn(durationValue, cleanUnit, durationMonths)
            val rateLabel = if (cleanRateType == "RANGE" && resolvedMaxRate > resolvedMinRate) {
                "${BengaliFormatters.formatPercentBn(resolvedMinRate)}–${BengaliFormatters.formatPercentBn(resolvedMaxRate)}"
            } else {
                BengaliFormatters.formatPercentBn(resolvedPrimaryRate)
            }
            val notiTitle = if (isNewDoc || !wasAlreadyPublished) {
                "নতুন FDR অফার প্রকাশিত হয়েছে"
            } else {
                "FDR অফার হালনাগাদ করা হয়েছে"
            }
            val depositText = if (maxDepositAmount > 0.0) {
                "${BengaliFormatters.formatTaka(minDepositAmount)} – ${BengaliFormatters.formatTaka(maxDepositAmount)}"
            } else {
                "সর্বনিম্ন ${BengaliFormatters.formatTaka(minDepositAmount)}"
            }
            val notiBody = "$cleanTitle • জমা: $depositText • মেয়াদ: $durLabel • সম্ভাব্য মুনাফার হার: $rateLabel। বিস্তারিত দেখতে ট্যাপ করুন।"
            dispatchFdrOfferNotifications(
                offerId = docId,
                notificationTitle = notiTitle,
                notificationBody = notiBody,
                audience = resolvedAudience
            )
        }

        writeActivityLog(
            action = when {
                isNewDoc && publishImmediately -> "FDR_OFFER_PUBLISHED"
                isNewDoc -> "FDR_OFFER_CREATED"
                else -> "FDR_OFFER_UPDATED"
            },
            entityType = "fdr_offers",
            entityId = docId,
            details = "$cleanTitle ($offerCode) — মেয়াদ $durationMonths মাস, সম্ভাব্য হার ${
                if (cleanRateType == "RANGE") "$resolvedMinRate-$resolvedMaxRate%" else "$resolvedPrimaryRate%"
            } [${resolvedAudience.audienceType}]",
            actorRole = "SUPER_ADMIN"
        )
        Result.success(docId)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, if (existingOffer == null) OperationType.CREATE else OperationType.UPDATE, docPath)
        Result.failure(e)
    }
}

suspend fun SocietyRepository.setFdrOfferStatusByAdmin(
    offer: FdrOffer,
    newStatus: String,
    cancelReason: String = "",
    allMembers: List<Member> = emptyList(),
    allAreas: List<AreaRecord> = emptyList()
): Result<Unit> {
    val docPath = "fdr_offers/${offer.id}"
    return try {
        val adminUid = requireUserId()
        val actorName = currentActorName().take(100).ifBlank { "সুপার এডমিন" }
        val cleanStatus = newStatus.trim().uppercase()
        require(cleanStatus in SocietyConstants.FDR_OFFER_STATUSES) { "অবৈধ অফার স্ট্যাটাস।" }

        val shouldPublish = cleanStatus == "PUBLISHED"
        val resolvedAudience = FdrOfferAudienceHelper.resolveAudience(
            audienceType = offer.audienceType,
            selectedMemberIds = offer.targetMemberIds,
            targetGroupId = offer.targetGroupId,
            targetGroupName = offer.targetGroupName,
            allMembers = allMembers,
            allAreas = allAreas,
            publishedAndActive = shouldPublish
        )
        val cleanReason = if (cleanStatus == "CANCELLED") cancelReason.trim().take(300) else ""

        db.collection("fdr_offers").document(offer.id).update(
            mapOf(
                "published" to shouldPublish,
                "status" to cleanStatus,
                "cancelReason" to cleanReason,
                "publishedAudienceKeys" to resolvedAudience.publishedAudienceKeys,
                "updatedBy" to adminUid,
                "updatedByName" to actorName,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()

        if (shouldPublish) {
            val durLabel = FdrCalculator.formatOfferDurationBn(offer.durationValue, offer.durationUnit, offer.durationMonths)
            val rateLabel = FdrOfferAudienceHelper.rateSummaryBn(offer)
            dispatchFdrOfferNotifications(
                offerId = offer.id,
                notificationTitle = "নতুন FDR অফার প্রকাশিত হয়েছে",
                notificationBody = "${offer.title} • মেয়াদ: $durLabel • সম্ভাব্য মুনাফার হার: $rateLabel। বিস্তারিত দেখতে ট্যাপ করুন।",
                audience = resolvedAudience
            )
        } else if (cleanStatus == "CANCELLED" && offer.published) {
            val reasonPart = if (cleanReason.isNotBlank()) " কারণ: $cleanReason" else ""
            dispatchFdrOfferNotifications(
                offerId = offer.id,
                notificationTitle = "FDR অফার বাতিল করা হয়েছে",
                notificationBody = "'${offer.title}' অফারটি এডমিন কর্তৃক বাতিল করা হয়েছে।$reasonPart",
                audience = resolvedAudience
            )
        }

        writeActivityLog(
            action = "FDR_OFFER_$cleanStatus",
            entityType = "fdr_offers",
            entityId = offer.id,
            details = "${offer.title} (${offer.offerCode}) স্ট্যাটাস পরিবর্তন: $cleanStatus",
            actorRole = "SUPER_ADMIN"
        )
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, docPath)
        Result.failure(e)
    }
}

suspend fun SocietyRepository.deleteFdrOfferByAdmin(offer: FdrOffer): Result<Unit> {
    val docPath = "fdr_offers/${offer.id}"
    return try {
        requireUserId()
        if (offer.bannerStoragePath.isNotBlank()) {
            runCatching { MediaStorageManager.deleteStoragePaths(listOf(offer.bannerStoragePath)) }
        }
        db.collection("fdr_offers").document(offer.id).delete().await()
        writeActivityLog(
            action = "FDR_OFFER_DELETED",
            entityType = "fdr_offers",
            entityId = offer.id,
            details = "${offer.title} (${offer.offerCode}) মুছে ফেলা হয়েছে",
            actorRole = "SUPER_ADMIN"
        )
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.DELETE, docPath)
        Result.failure(e)
    }
}

suspend fun SocietyRepository.submitFdrOfferInterest(
    offer: FdrOffer,
    member: Member,
    intendedDepositAmount: Double,
    memberNote: String
): Result<String> {
    val interestCode = BengaliFormatters.generateCode("FOI")
    val docPath = "fdr_offer_interests/$interestCode"
    return try {
        val uid = requireUserId()
        require(member.id.isNotBlank() && member.userId == uid) {
            "সদস্যের পরিচয় যাচাই করা যায়নি।"
        }
        val lifecycle = FdrCalculator.evaluateOfferLifecycle(
            published = offer.published,
            status = offer.status,
            startDate = offer.startDate,
            endDate = offer.endDate
        )
        require(lifecycle.canAcceptInterest) {
            "এই FDR অফারটি বর্তমানে সক্রিয় নয় (${lifecycle.labelBn})।"
        }
        if (intendedDepositAmount > 0.0) {
            require(intendedDepositAmount >= offer.minDepositAmount) {
                "প্রস্তাবিত জমার পরিমাণ কমপক্ষে ${BengaliFormatters.formatTaka(offer.minDepositAmount)} হতে হবে।"
            }
            if (offer.maxDepositAmount > 0.0) {
                require(intendedDepositAmount <= offer.maxDepositAmount) {
                    "প্রস্তাবিত জমার পরিমাণ সর্বোচ্চ ${BengaliFormatters.formatTaka(offer.maxDepositAmount)}-এর মধ্যে হতে হবে।"
                }
            }
        }

        val cleanNote = memberNote.trim().take(400)
        val payload = hashMapOf<String, Any>(
            "interestCode" to interestCode,
            "offerId" to offer.id.ifBlank { offer.offerCode },
            "offerCode" to offer.offerCode.ifBlank { offer.id },
            "offerTitle" to offer.title.take(120),
            "offerRateSummary" to FdrOfferAudienceHelper.rateSummaryBn(offer).take(60),
            "offerDurationMonths" to offer.durationMonths.coerceIn(1, 240),
            "offerProfitMethod" to offer.profitCalculationMethod,
            "memberId" to member.id,
            "memberUserId" to uid,
            "memberCode" to member.memberCode.take(32),
            "memberName" to member.name.take(100),
            "memberPhone" to member.phone.take(30),
            "intendedDepositAmount" to intendedDepositAmount.coerceAtLeast(0.0),
            "memberNote" to cleanNote,
            "status" to "PENDING",
            "adminNote" to "",
            "openedFdrAccountNumber" to "",
            "reviewedBy" to "",
            "reviewedByName" to "",
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        db.collection("fdr_offer_interests").document(interestCode).set(payload).await()

        writeActivityLog(
            action = "FDR_OFFER_INTEREST_SUBMITTED",
            entityType = "fdr_offer_interests",
            entityId = interestCode,
            details = "${member.name} (${member.memberCode}) '${offer.title}' অফারে FDR নেওয়ার আগ্রহ প্রকাশ করেছেন",
            actorRole = "MEMBER"
        )
        Result.success(interestCode)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, docPath)
        Result.failure(e)
    }
}

suspend fun SocietyRepository.reviewFdrOfferInterestByAdmin(
    interest: FdrOfferInterest,
    newStatus: String,
    adminNote: String = "",
    openedFdrAccountNumber: String = ""
): Result<Unit> {
    val docId = interest.id.ifBlank { interest.interestCode }
    val docPath = "fdr_offer_interests/$docId"
    return try {
        val adminUid = requireUserId()
        val actorName = currentActorName().take(100).ifBlank { "সুপার এডমিন" }
        val cleanStatus = newStatus.trim().uppercase()
        require(cleanStatus in SocietyConstants.FDR_OFFER_INTEREST_STATUSES) {
            "অবৈধ আগ্রহ অনুরোধ স্ট্যাটাস।"
        }

        val updates = hashMapOf<String, Any>(
            "status" to cleanStatus,
            "adminNote" to adminNote.trim().take(300),
            "openedFdrAccountNumber" to openedFdrAccountNumber.trim().take(40),
            "reviewedBy" to adminUid,
            "reviewedByName" to actorName,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        db.collection("fdr_offer_interests").document(docId).update(updates).await()

        if (interest.memberUserId.isNotBlank() && cleanStatus in listOf("APPROVED", "REJECTED")) {
            val statusBn = BengaliFormatters.fdrOfferInterestStatusLabel(cleanStatus)
            val notePart = adminNote.trim().takeIf { it.isNotBlank() }?.let { " মন্তব্য: $it" }.orEmpty()
            runCatching {
                sendNotificationInternal(
                    title = "FDR অফার আগ্রহ: $statusBn",
                    message = "'${interest.offerTitle}' অফারে আপনার আগ্রহ অনুরোধটি '$statusBn' হিসেবে আপডেট করা হয়েছে।$notePart",
                    targetType = "MEMBER",
                    targetUserId = interest.memberUserId,
                    targetMemberName = interest.memberName,
                    category = "FDR_OFFER",
                    deepLinkType = "FDR_OFFER",
                    deepLinkId = interest.offerId
                )
            }
        }

        writeActivityLog(
            action = "FDR_OFFER_INTEREST_$cleanStatus",
            entityType = "fdr_offer_interests",
            entityId = docId,
            details = "${interest.memberName} এর FDR অফার আগ্রহ (${interest.offerTitle}) -> $cleanStatus",
            actorRole = "SUPER_ADMIN"
        )
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, docPath)
        Result.failure(e)
    }
}
