package com.example.viewmodel

import androidx.lifecycle.viewModelScope
import com.example.data.DirectMessageThread
import com.example.data.Member
import com.example.data.UserAccessState
import com.example.data.classifyFirestoreError
import com.example.data.markDirectThreadAsRead
import com.example.data.observeDirectMessagesForThread
import com.example.data.sendDirectChatMessage
import com.example.messaging.SomitiNotificationHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

// -----------------------------------------------------------------------------
// ViewModel Extension Actions for Two-Way Admin <-> Member Direct Chat
// -----------------------------------------------------------------------------

fun SocietyViewModel.openDirectChat(memberId: String) {
    val cleanId = memberId.trim()
    if (cleanId.isBlank()) return
    if (_activeDirectChatMemberId.value == cleanId && activeChatListenerJob?.isActive == true) {
        markActiveDirectChatRead()
        return
    }
    activeChatListenerJob?.cancel()
    _activeDirectChatMemberId.value = cleanId
    _activeChatMessages.value = emptyList()

    val isAdmin = accessState.value == UserAccessState.SUPER_ADMIN
    activeChatListenerJob = viewModelScope.launch {
        repository.observeDirectMessagesForThread(
            isAdmin = isAdmin,
            uid = currentUserId,
            memberId = cleanId
        )
            .catch { error ->
                val classified = classifyFirestoreError(error, "মেসেজ লোড করা যায়নি।")
                _snackbarEvents.tryEmit(classified.userMessageBn)
            }
            .collect { messages ->
                _activeChatMessages.value = messages
                val hasUnreadForViewer = if (isAdmin) {
                    messages.any { !it.readByAdmin && it.senderRole == "MEMBER" }
                } else {
                    messages.any { !it.readByMember && it.senderRole == "ADMIN" }
                }
                val threadUnread = directThreads.value.firstOrNull { it.memberId == cleanId }?.let {
                    if (isAdmin) it.unreadForAdmin else it.unreadForMember
                } ?: 0
                if (hasUnreadForViewer || threadUnread > 0) {
                    repository.markDirectThreadAsRead(
                        viewerRole = if (isAdmin) "ADMIN" else "MEMBER",
                        memberId = cleanId,
                        unreadMessages = messages
                    )
                }
            }
    }
}

fun SocietyViewModel.closeDirectChat() {
    activeChatListenerJob?.cancel()
    activeChatListenerJob = null
    _activeDirectChatMemberId.value = ""
    _activeChatMessages.value = emptyList()
}

fun SocietyViewModel.markActiveDirectChatRead() {
    val cleanId = _activeDirectChatMemberId.value.trim()
    if (cleanId.isBlank()) return
    val isAdmin = accessState.value == UserAccessState.SUPER_ADMIN
    val msgs = _activeChatMessages.value
    viewModelScope.launch {
        repository.markDirectThreadAsRead(
            viewerRole = if (isAdmin) "ADMIN" else "MEMBER",
            memberId = cleanId,
            unreadMessages = msgs
        )
    }
}

fun SocietyViewModel.sendDirectChatMessage(
    targetMember: Member,
    text: String,
    onSent: () -> Unit = {}
) {
    val state = accessState.value
    val isAdmin = state == UserAccessState.SUPER_ADMIN
    if (!isAdmin && state != UserAccessState.ACTIVE_MEMBER) {
        _snackbarEvents.tryEmit("মেসেজ পাঠানোর অনুমতি নেই।")
        return
    }
    if (!isAdmin && !settings.value.memberDirectChatEnabled) {
        _snackbarEvents.tryEmit("এডমিন কর্তৃক সরাসরি মেসেজ পাঠানো সাময়িকভাবে বন্ধ আছে।")
        return
    }
    if (_directChatSending.value) return

    viewModelScope.launch {
        _directChatSending.value = true
        try {
            val senderRole = if (isAdmin) "ADMIN" else "MEMBER"
            val senderName = if (isAdmin) {
                currentUserDisplayName?.takeIf { it.isNotBlank() } ?: "সুপার এডমিন"
            } else {
                targetMember.name.ifBlank { currentUserDisplayName.orEmpty() }
            }
            val result = repository.sendDirectChatMessage(
                senderRole = senderRole,
                targetMember = targetMember,
                rawText = text,
                senderDisplayName = senderName
            )
            result.fold(
                onSuccess = {
                    onSent()
                },
                onFailure = { err ->
                    val classified = classifyFirestoreError(err, "মেসেজ পাঠানো যায়নি।")
                    _snackbarEvents.tryEmit(classified.userMessageBn)
                }
            )
        } catch (e: CancellationException) {
            throw e
        } finally {
            _directChatSending.value = false
        }
    }
}

internal fun SocietyViewModel.handleIncomingDirectThreads(
    threads: List<DirectMessageThread>,
    isAdmin: Boolean
) {
    val context = appContext ?: return
    val openThreadId = _activeDirectChatMemberId.value
    threads.forEach { t ->
        val unread = if (isAdmin) t.unreadForAdmin else t.unreadForMember
        val expectedSender = if (isAdmin) "MEMBER" else "ADMIN"
        if (unread > 0 && t.lastSenderRole == expectedSender && t.memberId != openThreadId) {
            val alertKey = "dchat_${t.memberId}_${t.totalMessages}"
            if (!SomitiNotificationHelper.wasAlreadyAlerted(context, alertKey)) {
                val title = if (isAdmin) {
                    "নতুন মেসেজ: ${t.memberName.ifBlank { "সদস্য" }}"
                } else {
                    "এডমিনের নতুন মেসেজ"
                }
                SomitiNotificationHelper.showMessageNotification(
                    context = context,
                    notificationCode = alertKey,
                    messageId = t.memberId,
                    title = title,
                    preview = t.lastMessageText.ifBlank { "নতুন বার্তা এসেছে।" }.take(140),
                    senderName = t.lastSenderName.ifBlank { if (isAdmin) t.memberName else "সুপার এডমিন" },
                    sentDateTime = t.lastMessageAtIso
                )
            }
        }
    }
}
