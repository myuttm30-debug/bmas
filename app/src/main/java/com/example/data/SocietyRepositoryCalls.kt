package com.example.data

import com.example.util.BengaliFormatters
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

// -----------------------------------------------------------------------------
// Online WebRTC Audio/Video Call Signaling & History Repository Module
// Collections:
//   - call_sessions/{callCode}
//   - call_sessions/{callCode}/caller_candidates/{candId}
//   - call_sessions/{callCode}/callee_candidates/{candId}
// -----------------------------------------------------------------------------

fun SocietyRepository.observeCallSessions(
    isAdmin: Boolean,
    uid: String
): Flow<List<CallSessionRecord>> {
    val path = "call_sessions"
    val query = if (isAdmin) {
        db.collection(path)
    } else {
        db.collection(path).whereEqualTo("memberUserId", uid)
    }
    return query.snapshots()
        .map { snap ->
            snap.toObjects(CallSessionRecord::class.java, estimate)
                .sortedWith(
                    compareByDescending<CallSessionRecord> {
                        it.createdAt?.toDate()?.time ?: 0L
                    }.thenByDescending { it.startedAtIso }
                )
                .take(150)
        }
        .resilientStream(OperationType.LIST, path)
}

fun SocietyRepository.observeCallSessionById(callId: String): Flow<CallSessionRecord?> {
    val cleanId = callId.trim()
    val path = "call_sessions/$cleanId"
    return db.collection("call_sessions")
        .document(cleanId)
        .snapshots()
        .map { snap ->
            if (snap.exists()) snap.toObject(CallSessionRecord::class.java, estimate) else null
        }
        .resilientStream(OperationType.GET, path)
}

fun SocietyRepository.observeIceCandidates(
    callId: String,
    fromCaller: Boolean
): Flow<List<CallIceCandidateRecord>> {
    val cleanId = callId.trim()
    val subCol = if (fromCaller) "caller_candidates" else "callee_candidates"
    val path = "call_sessions/$cleanId/$subCol"
    return db.collection("call_sessions")
        .document(cleanId)
        .collection(subCol)
        .snapshots()
        .map { snap ->
            snap.toObjects(CallIceCandidateRecord::class.java, estimate)
                .sortedBy { it.createdAt?.toDate()?.time ?: 0L }
        }
        .resilientStream(OperationType.LIST, path)
}

suspend fun SocietyRepository.getCallSessionOnce(callId: String): CallSessionRecord? {
    val cleanId = callId.trim()
    if (cleanId.isBlank()) return null
    return runCatching {
        db.collection("call_sessions")
            .document(cleanId)
            .get()
            .await()
            .toObject(CallSessionRecord::class.java, estimate)
    }.getOrNull()
}

suspend fun SocietyRepository.createCallSessionOffer(
    targetMember: Member,
    callerRole: String,
    callerDisplayName: String,
    callType: String,
    offerSdp: String,
    offerType: String = "offer"
): Result<CallSessionRecord> {
    val cleanRole = callerRole.trim().uppercase()
    require(cleanRole == "ADMIN" || cleanRole == "MEMBER") { "অবৈধ কল প্রেরক ভূমিকা।" }
    val cleanType = callType.trim().uppercase()
    require(cleanType == "AUDIO" || cleanType == "VIDEO") { "অবৈধ কলের ধরন।" }
    val memberId = targetMember.id.trim()
    require(memberId.isNotBlank()) { "সদস্যের তথ্য পাওয়া যায়নি।" }
    require(offerSdp.length >= 10) { "কল সংযোগ প্রস্তাব (SDP) তৈরি হয়নি।" }

    val callCode = BengaliFormatters.generateCallCode()
    val docPath = "call_sessions/$callCode"
    return try {
        val callerUid = requireUserId()
        val nowIso = BengaliFormatters.currentIsoDateTime()
        val resolvedMemberUid = if (cleanRole == "MEMBER") callerUid else targetMember.userId.trim()
        val resolvedCallerName = callerDisplayName.trim()
            .ifBlank { if (cleanRole == "ADMIN") currentActorName().ifBlank { "সুপার এডমিন" } else targetMember.name.ifBlank { "সদস্য" } }
            .take(100)
        val calleeRole = if (cleanRole == "ADMIN") "MEMBER" else "SUPER_ADMIN"
        val resolvedCalleeName = if (cleanRole == "ADMIN") {
            targetMember.name.trim().ifBlank { "সদস্য" }.take(100)
        } else {
            "সুপার এডমিন"
        }
        val memberName = targetMember.name.trim().ifBlank { "সদস্য" }.take(120)
        val memberCode = targetMember.memberCode.trim().take(40)

        val payload = hashMapOf<String, Any>(
            "callCode" to callCode,
            "memberId" to memberId,
            "memberUserId" to resolvedMemberUid,
            "memberCode" to memberCode,
            "memberName" to memberName,
            "callerUid" to callerUid,
            "callerRole" to cleanRole,
            "callerName" to resolvedCallerName,
            "calleeUid" to (if (cleanRole == "ADMIN") resolvedMemberUid else ""),
            "calleeRole" to calleeRole,
            "calleeName" to resolvedCalleeName,
            "callType" to cleanType,
            "status" to "RINGING",
            "offerSdp" to offerSdp.take(39_500),
            "offerType" to offerType.trim().ifBlank { "offer" }.take(24),
            "answerSdp" to "",
            "answerType" to "",
            "startedAtIso" to nowIso,
            "connectedAtIso" to "",
            "endedAtIso" to "",
            "durationSeconds" to 0L,
            "endReason" to "",
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )

        db.collection("call_sessions").document(callCode).set(payload).await()
        Result.success(
            CallSessionRecord(
                id = callCode,
                callCode = callCode,
                memberId = memberId,
                memberUserId = resolvedMemberUid,
                memberCode = memberCode,
                memberName = memberName,
                callerUid = callerUid,
                callerRole = cleanRole,
                callerName = resolvedCallerName,
                calleeUid = if (cleanRole == "ADMIN") resolvedMemberUid else "",
                calleeRole = calleeRole,
                calleeName = resolvedCalleeName,
                callType = cleanType,
                status = "RINGING",
                offerSdp = offerSdp,
                offerType = offerType,
                startedAtIso = nowIso
            )
        )
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.WRITE, docPath)
        Result.failure(e)
    }
}

suspend fun SocietyRepository.answerCallSession(
    callId: String,
    isAdmin: Boolean,
    calleeDisplayName: String,
    answerSdp: String,
    answerType: String = "answer"
): Result<Unit> {
    val cleanId = callId.trim()
    require(cleanId.isNotBlank()) { "কল আইডি সঠিক নয়।" }
    val docPath = "call_sessions/$cleanId"
    return try {
        val uid = requireUserId()
        val nowIso = BengaliFormatters.currentIsoDateTime()
        val updateMap = hashMapOf<String, Any>(
            "answerSdp" to answerSdp.take(39_500),
            "answerType" to answerType.trim().ifBlank { "answer" }.take(24),
            "status" to "ACTIVE",
            "connectedAtIso" to nowIso,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        // Strict rules: Member updates are limited to answer/status/timestamps; Admin may also stamp calleeUid/calleeName.
        if (isAdmin) {
            updateMap["calleeUid"] = uid
            if (calleeDisplayName.isNotBlank()) {
                updateMap["calleeName"] = calleeDisplayName.trim().take(100)
            }
        }
        db.collection("call_sessions").document(cleanId).update(updateMap).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, docPath)
        Result.failure(e)
    }
}

suspend fun SocietyRepository.addCallIceCandidate(
    callId: String,
    memberUserId: String,
    isCaller: Boolean,
    sdpMid: String,
    sdpMLineIndex: Int,
    candidate: String
): Result<Unit> {
    val cleanId = callId.trim()
    val cleanCandidate = candidate.trim()
    if (cleanId.isBlank() || cleanCandidate.isBlank()) return Result.success(Unit)
    val subCol = if (isCaller) "caller_candidates" else "callee_candidates"
    val docPath = "call_sessions/$cleanId/$subCol"
    return try {
        val uid = requireUserId()
        val payload = hashMapOf<String, Any>(
            "callId" to cleanId,
            "memberUserId" to memberUserId.trim().take(128),
            "senderUid" to uid,
            "sdpMid" to sdpMid.trim().take(64),
            "sdpMLineIndex" to sdpMLineIndex.coerceIn(0, 32),
            "candidate" to cleanCandidate.take(2000),
            "createdAt" to FieldValue.serverTimestamp()
        )
        db.collection("call_sessions")
            .document(cleanId)
            .collection(subCol)
            .document()
            .set(payload)
            .await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.WRITE, docPath)
        Result.failure(e)
    }
}

suspend fun SocietyRepository.updateCallSessionStatus(
    callId: String,
    status: String,
    durationSeconds: Long = 0L,
    endReason: String = ""
): Result<Unit> {
    val cleanId = callId.trim()
    if (cleanId.isBlank()) return Result.success(Unit)
    val cleanStatus = status.trim().uppercase()
    require(cleanStatus in SocietyConstants.CALL_STATUSES) { "অবৈধ কলের অবস্থা।" }
    val docPath = "call_sessions/$cleanId"
    return try {
        requireUserId()
        val nowIso = BengaliFormatters.currentIsoDateTime()
        val updateMap = hashMapOf<String, Any>(
            "status" to cleanStatus,
            "endedAtIso" to nowIso,
            "durationSeconds" to durationSeconds.coerceIn(0L, 86_400L),
            "endReason" to endReason.trim().take(120),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        db.collection("call_sessions").document(cleanId).update(updateMap).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, docPath)
        Result.failure(e)
    }
}
