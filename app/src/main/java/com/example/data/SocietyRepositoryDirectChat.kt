package com.example.data

import com.example.util.BengaliFormatters
import com.example.util.PhoneAndInputValidator
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

// -----------------------------------------------------------------------------
// Two-Way Admin <-> Member Direct Chat Repository Module
// Collections:
//   - direct_threads/{memberId}   (1 deterministic thread per member)
//   - direct_messages/{messageId} (messages in threadId == memberId)
// -----------------------------------------------------------------------------

fun SocietyRepository.observeDirectThreads(
    isAdmin: Boolean,
    uid: String
): Flow<List<DirectMessageThread>> {
    val path = "direct_threads"
    val query = if (isAdmin) {
        db.collection(path)
    } else {
        db.collection(path).whereEqualTo("memberUserId", uid)
    }
    return query.snapshots().map { snap ->
        snap.toObjects(DirectMessageThread::class.java, estimate).sortedWith(
            compareByDescending<DirectMessageThread> {
                it.updatedAt?.toDate()?.time ?: 0L
            }.thenByDescending { it.lastMessageAtIso }
        )
    }
}

fun SocietyRepository.observeDirectMessagesForThread(
    isAdmin: Boolean,
    uid: String,
    memberId: String
): Flow<List<DirectChatMessage>> {
    val cleanMemberId = memberId.trim()
    val path = "direct_messages"
    val query = if (isAdmin) {
        db.collection(path).whereEqualTo("threadId", cleanMemberId)
    } else {
        // Strict equality filter matches Firestore allow-list rule: existing().memberUserId == request.auth.uid
        db.collection(path)
            .whereEqualTo("threadId", cleanMemberId)
            .whereEqualTo("memberUserId", uid)
    }
    return query.snapshots().map { snap ->
        snap.toObjects(DirectChatMessage::class.java, estimate).sortedWith(
            compareBy<DirectChatMessage> {
                it.createdAt?.toDate()?.time ?: 0L
            }.thenBy { it.sentDateTimeIso }
                .thenBy { it.id }
        )
    }
}

suspend fun SocietyRepository.sendDirectChatMessage(
    senderRole: String,
    targetMember: Member,
    rawText: String,
    senderDisplayName: String = ""
): Result<String> {
    val cleanRole = senderRole.trim().uppercase()
    require(cleanRole == "ADMIN" || cleanRole == "MEMBER") { "অবৈধ প্রেরক ভূমিকা।" }
    val memberId = targetMember.id.trim()
    require(memberId.isNotBlank()) { "সদস্যের তথ্য পাওয়া যায়নি।" }

    val cleanedText = rawText
        .replace("\r\n", "\n")
        .replace('\r', '\n')
        .trim()
        .replace(Regex("\n{4,}"), "\n\n\n")
    require(cleanedText.isNotEmpty()) { "অনুগ্রহ করে আপনার বার্তা লিখুন।" }
    require(cleanedText.length <= 1500) { "বার্তা সর্বোচ্চ ১৫০০ অক্ষরের মধ্যে হতে হবে।" }
    require(!PhoneAndInputValidator.containsUnsafeMarkup(cleanedText)) {
        "নিরাপত্তার কারণে HTML ট্যাগ বা স্ক্রিপ্ট গ্রহণযোগ্য নয়।"
    }

    val threadPath = "direct_threads/$memberId"
    return try {
        val senderUid = requireUserId()
        val nowIso = BengaliFormatters.currentIsoDateTime()
        val resolvedSenderName = if (cleanRole == "ADMIN") {
            senderDisplayName.trim().ifBlank { currentActorName().ifBlank { "সুপার এডমিন" } }.take(100)
        } else {
            targetMember.name.trim().ifBlank { senderDisplayName.trim().ifBlank { "সদস্য" } }.take(100)
        }
        val resolvedMemberUid = if (cleanRole == "MEMBER") {
            senderUid
        } else {
            targetMember.userId.trim()
        }
        val memberCode = targetMember.memberCode.trim().take(40)
        val memberName = targetMember.name.trim().ifBlank { "সদস্য" }.take(120)
        val memberPhone = targetMember.phone.trim().take(40)
        val memberPhoto = targetMember.photoUrl.orEmpty().trim().take(500)

        val msgRef = db.collection("direct_messages").document()
        val msgCode = BengaliFormatters.generateDirectChatMessageCode()
        val threadRef = db.collection("direct_threads").document(memberId)
        val existingThreadSnap = runCatching { threadRef.get().await() }.getOrNull()

        val msgPayload = hashMapOf<String, Any>(
            "messageCode" to msgCode,
            "threadId" to memberId,
            "memberId" to memberId,
            "memberUserId" to resolvedMemberUid,
            "memberCode" to memberCode,
            "memberName" to memberName,
            "senderUid" to senderUid,
            "senderRole" to cleanRole,
            "senderName" to resolvedSenderName,
            "text" to cleanedText,
            "sentDateTimeIso" to nowIso,
            "readByAdmin" to (cleanRole == "ADMIN"),
            "readByMember" to (cleanRole == "MEMBER"),
            "readAtIso" to "",
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )

        val batch = db.batch()
        batch.set(msgRef, msgPayload)

        if (existingThreadSnap != null && existingThreadSnap.exists()) {
            val existingUnreadAdmin = (existingThreadSnap.getLong("unreadForAdmin") ?: 0L).toInt()
            val existingUnreadMember = (existingThreadSnap.getLong("unreadForMember") ?: 0L).toInt()
            val existingTotal = (existingThreadSnap.getLong("totalMessages") ?: 0L).toInt()
            val updateMap = hashMapOf<String, Any>(
                "memberCode" to memberCode,
                "memberName" to memberName,
                "memberPhone" to memberPhone,
                "memberPhotoUrl" to memberPhoto,
                "lastMessageText" to cleanedText.take(240),
                "lastSenderRole" to cleanRole,
                "lastSenderName" to resolvedSenderName,
                "lastMessageAtIso" to nowIso,
                "totalMessages" to (existingTotal + 1),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (resolvedMemberUid.isNotBlank()) {
                updateMap["memberUserId"] = resolvedMemberUid
            }
            if (cleanRole == "MEMBER") {
                updateMap["unreadForAdmin"] = existingUnreadAdmin + 1
                updateMap["unreadForMember"] = 0
                updateMap["memberLastReadAtIso"] = nowIso
            } else {
                updateMap["unreadForMember"] = existingUnreadMember + 1
                updateMap["unreadForAdmin"] = 0
                updateMap["adminLastReadAtIso"] = nowIso
            }
            batch.update(threadRef, updateMap)
        } else {
            val createMap = hashMapOf<String, Any>(
                "threadCode" to memberId,
                "memberId" to memberId,
                "memberUserId" to resolvedMemberUid,
                "memberCode" to memberCode,
                "memberName" to memberName,
                "memberPhone" to memberPhone,
                "memberPhotoUrl" to memberPhoto,
                "lastMessageText" to cleanedText.take(240),
                "lastSenderRole" to cleanRole,
                "lastSenderName" to resolvedSenderName,
                "lastMessageAtIso" to nowIso,
                "unreadForAdmin" to (if (cleanRole == "MEMBER") 1 else 0),
                "unreadForMember" to (if (cleanRole == "ADMIN") 1 else 0),
                "adminLastReadAtIso" to (if (cleanRole == "ADMIN") nowIso else ""),
                "memberLastReadAtIso" to (if (cleanRole == "MEMBER") nowIso else ""),
                "totalMessages" to 1,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            batch.set(threadRef, createMap)
        }

        batch.commit().await()
        Result.success(msgRef.id)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.WRITE, threadPath)
        Result.failure(e)
    }
}

suspend fun SocietyRepository.markDirectThreadAsRead(
    viewerRole: String,
    memberId: String,
    unreadMessages: List<DirectChatMessage>
): Result<Unit> {
    val cleanRole = viewerRole.trim().uppercase()
    val cleanMemberId = memberId.trim()
    if (cleanMemberId.isBlank()) return Result.success(Unit)
    val threadPath = "direct_threads/$cleanMemberId"
    return try {
        val uid = requireUserId()
        val nowIso = BengaliFormatters.currentIsoDateTime()
        val threadRef = db.collection("direct_threads").document(cleanMemberId)
        val threadSnap = runCatching { threadRef.get().await() }.getOrNull()

        val msgsToMark = if (cleanRole == "ADMIN") {
            unreadMessages.filter { !it.readByAdmin && it.senderRole == "MEMBER" }
        } else {
            unreadMessages.filter { !it.readByMember && it.senderRole == "ADMIN" && it.memberUserId == uid }
        }

        val currentUnread = if (cleanRole == "ADMIN") {
            (threadSnap?.getLong("unreadForAdmin") ?: 0L).toInt()
        } else {
            (threadSnap?.getLong("unreadForMember") ?: 0L).toInt()
        }

        if (msgsToMark.isEmpty() && currentUnread == 0) {
            return Result.success(Unit)
        }

        val batch = db.batch()
        if (threadSnap != null && threadSnap.exists()) {
            val threadUpdate = if (cleanRole == "ADMIN") {
                mapOf(
                    "unreadForAdmin" to 0,
                    "adminLastReadAtIso" to nowIso
                )
            } else {
                mapOf(
                    "unreadForMember" to 0,
                    "memberLastReadAtIso" to nowIso
                )
            }
            batch.update(threadRef, threadUpdate)
        }

        msgsToMark.take(150).forEach { msg ->
            val ref = db.collection("direct_messages").document(msg.id)
            val msgUpdate = if (cleanRole == "ADMIN") {
                mapOf(
                    "readByAdmin" to true,
                    "readAtIso" to nowIso
                )
            } else {
                mapOf(
                    "readByMember" to true,
                    "readAtIso" to nowIso
                )
            }
            batch.update(ref, msgUpdate)
        }

        batch.commit().await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, OperationType.UPDATE, threadPath)
        Result.failure(e)
    }
}
