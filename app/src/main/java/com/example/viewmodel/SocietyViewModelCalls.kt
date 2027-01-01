package com.example.viewmodel

import androidx.lifecycle.viewModelScope
import com.example.calling.WebRtcCallClient
import com.example.data.CallSessionRecord
import com.example.data.Member
import com.example.data.UserAccessState
import com.example.data.addCallIceCandidate
import com.example.data.answerCallSession
import com.example.data.classifyFirestoreError
import com.example.data.createCallSessionOffer
import com.example.data.getCallSessionOnce
import com.example.data.observeCallSessionById
import com.example.data.observeIceCandidates
import com.example.data.updateCallSessionStatus
import com.example.messaging.SomitiNotificationHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.webrtc.EglBase
import org.webrtc.IceCandidate
import org.webrtc.PeerConnection
import org.webrtc.VideoTrack

data class ActiveCallUiState(
    val session: CallSessionRecord? = null,
    val isOutgoing: Boolean = false,
    val isMuted: Boolean = false,
    val isCameraEnabled: Boolean = true,
    val isSpeakerOn: Boolean = false,
    val isFrontCamera: Boolean = true,
    val connectionLabelBn: String = "",
    val isConnected: Boolean = false,
    val elapsedSeconds: Long = 0L,
    val eglBaseContext: EglBase.Context? = null,
    val localVideoTrack: VideoTrack? = null,
    val remoteVideoTrack: VideoTrack? = null
)

internal fun resolveIncomingRingingCall(
    sessions: List<CallSessionRecord>,
    deepLinked: CallSessionRecord?,
    activeCallCode: String,
    dismissedCodes: Set<String>,
    currentUid: String,
    isAdmin: Boolean,
    nowMillis: Long = System.currentTimeMillis()
): CallSessionRecord? {
    if (currentUid.isBlank()) return null
    val merged = buildList {
        if (deepLinked != null) add(deepLinked)
        addAll(sessions)
    }.distinctBy { it.callCode.ifBlank { it.id } }

    return merged.firstOrNull { call ->
        val code = call.callCode.ifBlank { call.id }
        if (code.isBlank() || code == activeCallCode || code in dismissedCodes) return@firstOrNull false
        if (call.status != "RINGING") return@firstOrNull false
        if (call.callerUid == currentUid) return@firstOrNull false
        if (call.offerSdp.isBlank()) return@firstOrNull false

        val createdMillis = call.createdAt?.toDate()?.time
        if (createdMillis != null && (nowMillis - createdMillis) > 120_000L) {
            return@firstOrNull false
        }

        if (isAdmin) {
            call.calleeRole == "SUPER_ADMIN" || call.callerRole == "MEMBER"
        } else {
            call.memberUserId == currentUid && call.callerRole == "ADMIN"
        }
    }
}

internal fun SocietyViewModel.handleIncomingCallAlertCheck(
    sessions: List<CallSessionRecord>,
    isAdmin: Boolean
) {
    val context = appContext ?: return
    val ringing = resolveIncomingRingingCall(
        sessions = sessions,
        deepLinked = null,
        activeCallCode = _activeCallUiState.value.session?.callCode.orEmpty(),
        dismissedCodes = _dismissedIncomingCallIds.value,
        currentUid = currentUserId,
        isAdmin = isAdmin
    ) ?: return

    val alertKey = "incoming_call_${ringing.callCode}"
    if (!SomitiNotificationHelper.wasAlreadyAlerted(context, alertKey)) {
        SomitiNotificationHelper.markAlerted(context, alertKey)
        SomitiNotificationHelper.showIncomingCallNotification(
            context = context,
            callId = ringing.callCode,
            callerName = ringing.callerName.ifBlank { ringing.memberName },
            callType = ringing.callType
        )
    }
}

fun SocietyViewModel.openIncomingCallById(callId: String) {
    val cleanId = callId.trim()
    if (cleanId.isBlank()) return
    viewModelScope.launch {
        val call = repository.getCallSessionOnce(cleanId)
        if (call == null) {
            _snackbarEvents.tryEmit("কল সেশনটি খুঁজে পাওয়া যায়নি।")
            return@launch
        }
        if (call.status == "RINGING" && call.callerUid != currentUserId) {
            _deepLinkedIncomingCall.value = call
        } else {
            val statusMsg = when (call.status) {
                "MISSED" -> "কলটি মিস হয়েছে।"
                "ENDED" -> "কলটি ইতোমধ্যে শেষ হয়েছে।"
                "REJECTED" -> "কলটি প্রত্যাখ্যান করা হয়েছিল।"
                "CANCELLED" -> "কলটি বাতিল করা হয়েছিল।"
                else -> "কলটি বর্তমানে সক্রিয় নয়।"
            }
            _snackbarEvents.tryEmit(statusMsg)
        }
    }
}

fun SocietyViewModel.startOnlineCall(
    targetMember: Member?,
    callType: String
) {
    val ctx = appContext ?: run {
        _snackbarEvents.tryEmit("কল ইঞ্জিন প্রস্তুত করা যায়নি।")
        return
    }
    val access = accessState.value
    val isAdmin = access == UserAccessState.SUPER_ADMIN
    if (!isAdmin && access != UserAccessState.ACTIVE_MEMBER) {
        _snackbarEvents.tryEmit("অনলাইন কল করার অনুমতি নেই।")
        return
    }
    if (!isOnline.value) {
        _snackbarEvents.tryEmit("অনলাইন কলের জন্য ইন্টারনেট সংযোগ প্রয়োজন। চাইলে অফলাইন সিম কল ব্যবহার করুন।")
        return
    }
    if (_activeCallUiState.value.session != null) {
        _snackbarEvents.tryEmit("বর্তমানে একটি কল চালু রয়েছে।")
        return
    }
    if (!isAdmin && !settings.value.onlineCallEnabled) {
        _snackbarEvents.tryEmit("এডমিন কর্তৃক অনলাইন কল সেবা সাময়িকভাবে বন্ধ আছে।")
        return
    }

    val resolvedMember = if (isAdmin) targetMember else _currentMember.value
    if (resolvedMember == null || resolvedMember.id.isBlank()) {
        _snackbarEvents.tryEmit("সদস্যের তথ্য পাওয়া যায়নি।")
        return
    }
    if (isAdmin && resolvedMember.userId.isBlank()) {
        _snackbarEvents.tryEmit("সদস্য এখনো Google অ্যাকাউন্ট দিয়ে অ্যাপে সাইন-ইন করেননি। অনুগ্রহ করে অফলাইন সিম কল ব্যবহার করুন।")
        return
    }

    val cleanType = if (callType.equals("VIDEO", ignoreCase = true)) "VIDEO" else "AUDIO"
    val isVideo = cleanType == "VIDEO"
    val curSettings = settings.value

    releaseActiveCallResources(resetUi = true)
    callEndingInProgress = false
    remoteAnswerApplied = false
    currentCallIsOutgoing = true
    currentSignalingCallId = ""
    currentCallMemberUid = resolvedMember.userId.trim()

    val callerName = if (isAdmin) {
        currentUserDisplayName?.takeIf { it.isNotBlank() } ?: "সুপার এডমিন"
    } else {
        resolvedMember.name.ifBlank { currentUserDisplayName.orEmpty() }.ifBlank { "সদস্য" }
    }
    val draftSession = CallSessionRecord(
        memberId = resolvedMember.id,
        memberUserId = resolvedMember.userId.trim(),
        memberCode = resolvedMember.memberCode,
        memberName = resolvedMember.name,
        callerUid = currentUserId,
        callerRole = if (isAdmin) "ADMIN" else "MEMBER",
        callerName = callerName,
        calleeUid = if (isAdmin) resolvedMember.userId.trim() else "",
        calleeRole = if (isAdmin) "MEMBER" else "SUPER_ADMIN",
        calleeName = if (isAdmin) resolvedMember.name else "সুপার এডমিন",
        callType = cleanType,
        status = "RINGING"
    )

    val client = WebRtcCallClient(
        context = ctx,
        isVideoCall = isVideo,
        turnServerUrl = curSettings.turnServerUrl,
        turnUsername = curSettings.turnUsername,
        turnPassword = curSettings.turnPassword,
        onLocalIceCandidate = { cand ->
            enqueueOrSendLocalIceCandidate(cand, isCaller = true)
        },
        onRemoteVideoTrack = { track ->
            _activeCallUiState.update { it.copy(remoteVideoTrack = track) }
        },
        onConnectionStateChanged = { state ->
            handlePeerConnectionStateChange(state)
        },
        onError = { msg ->
            viewModelScope.launch {
                _snackbarEvents.tryEmit(msg)
                endCurrentCall("WEBRTC_ERROR")
            }
        }
    )
    activeWebRtcClient = client

    _activeCallUiState.value = ActiveCallUiState(
        session = draftSession,
        isOutgoing = true,
        isMuted = false,
        isCameraEnabled = isVideo,
        isSpeakerOn = isVideo,
        isFrontCamera = true,
        connectionLabelBn = "সংযোগ প্রস্তুত হচ্ছে...",
        isConnected = false,
        elapsedSeconds = 0L,
        eglBaseContext = client.eglBase.eglBaseContext,
        localVideoTrack = client.localVideoTrack
    )

    client.createOffer { offerDesc ->
        viewModelScope.launch {
            val createResult = repository.createCallSessionOffer(
                targetMember = resolvedMember,
                callerRole = if (isAdmin) "ADMIN" else "MEMBER",
                callerDisplayName = callerName,
                callType = cleanType,
                offerSdp = offerDesc.description,
                offerType = offerDesc.type.canonicalForm()
            )
            createResult.fold(
                onSuccess = { created ->
                    currentSignalingCallId = created.callCode
                    currentCallMemberUid = created.memberUserId
                    _activeCallUiState.update {
                        it.copy(
                            session = created,
                            connectionLabelBn = "রিং হচ্ছে..."
                        )
                    }
                    flushPendingLocalIceCandidates(isCaller = true)
                    startCallSignalingObservers(callId = created.callCode, observeCallerCandidates = false)
                    startOutgoingRingTimeout(created.callCode)
                },
                onFailure = { err ->
                    val classified = classifyFirestoreError(err, "অনলাইন কল শুরু করা যায়নি।")
                    _snackbarEvents.tryEmit(classified.userMessageBn)
                    releaseActiveCallResources(resetUi = true)
                }
            )
        }
    }
}

fun SocietyViewModel.acceptIncomingCall(call: CallSessionRecord) {
    val ctx = appContext ?: run {
        _snackbarEvents.tryEmit("কল ইঞ্জিন প্রস্তুত করা যায়নি।")
        return
    }
    val callId = call.callCode.ifBlank { call.id }
    if (callId.isBlank()) return
    SomitiNotificationHelper.cancelCallNotification(ctx, callId)
    _deepLinkedIncomingCall.value = null

    if (_activeCallUiState.value.session != null) {
        _snackbarEvents.tryEmit("বর্তমানে আরেকটি কল চালু রয়েছে।")
        return
    }
    if (call.offerSdp.isBlank()) {
        _snackbarEvents.tryEmit("কল সংযোগের তথ্য পাওয়া যায়নি।")
        return
    }

    val isAdmin = accessState.value == UserAccessState.SUPER_ADMIN
    val isVideo = call.callType.equals("VIDEO", ignoreCase = true)
    val curSettings = settings.value
    val myDisplayName = if (isAdmin) {
        currentUserDisplayName?.takeIf { it.isNotBlank() } ?: "সুপার এডমিন"
    } else {
        _currentMember.value?.name?.takeIf { it.isNotBlank() }
            ?: currentUserDisplayName?.takeIf { it.isNotBlank() }
            ?: "সদস্য"
    }

    releaseActiveCallResources(resetUi = true)
    callEndingInProgress = false
    remoteAnswerApplied = true
    currentCallIsOutgoing = false
    currentSignalingCallId = callId
    currentCallMemberUid = call.memberUserId

    val client = WebRtcCallClient(
        context = ctx,
        isVideoCall = isVideo,
        turnServerUrl = curSettings.turnServerUrl,
        turnUsername = curSettings.turnUsername,
        turnPassword = curSettings.turnPassword,
        onLocalIceCandidate = { cand ->
            enqueueOrSendLocalIceCandidate(cand, isCaller = false)
        },
        onRemoteVideoTrack = { track ->
            _activeCallUiState.update { it.copy(remoteVideoTrack = track) }
        },
        onConnectionStateChanged = { state ->
            handlePeerConnectionStateChange(state)
        },
        onError = { msg ->
            viewModelScope.launch {
                _snackbarEvents.tryEmit(msg)
                endCurrentCall("WEBRTC_ERROR")
            }
        }
    )
    activeWebRtcClient = client

    _activeCallUiState.value = ActiveCallUiState(
        session = call.copy(status = "ACTIVE"),
        isOutgoing = false,
        isMuted = false,
        isCameraEnabled = isVideo,
        isSpeakerOn = isVideo,
        isFrontCamera = true,
        connectionLabelBn = "সংযুক্ত হচ্ছে...",
        isConnected = false,
        elapsedSeconds = 0L,
        eglBaseContext = client.eglBase.eglBaseContext,
        localVideoTrack = client.localVideoTrack
    )

    client.handleRemoteOfferAndCreateAnswer(call.offerSdp) { answerDesc ->
        viewModelScope.launch {
            val res = repository.answerCallSession(
                callId = callId,
                isAdmin = isAdmin,
                calleeDisplayName = myDisplayName,
                answerSdp = answerDesc.description,
                answerType = answerDesc.type.canonicalForm()
            )
            res.fold(
                onSuccess = {
                    startCallSignalingObservers(callId = callId, observeCallerCandidates = true)
                    startCallDurationTimer()
                },
                onFailure = { err ->
                    val classified = classifyFirestoreError(err, "কল গ্রহণ করা যায়নি।")
                    _snackbarEvents.tryEmit(classified.userMessageBn)
                    releaseActiveCallResources(resetUi = true)
                }
            )
        }
    }
}

fun SocietyViewModel.rejectIncomingCall(call: CallSessionRecord) {
    val callId = call.callCode.ifBlank { call.id }
    if (callId.isBlank()) return
    appContext?.let { SomitiNotificationHelper.cancelCallNotification(it, callId) }
    _deepLinkedIncomingCall.value = null
    _dismissedIncomingCallIds.update { it + callId }
    viewModelScope.launch {
        repository.updateCallSessionStatus(
            callId = callId,
            status = "REJECTED",
            durationSeconds = 0L,
            endReason = "DECLINED"
        )
    }
}

fun SocietyViewModel.endCurrentCall(reason: String = "HANGUP") {
    if (callEndingInProgress) return
    val currentState = _activeCallUiState.value
    val session = currentState.session ?: run {
        releaseActiveCallResources(resetUi = true)
        return
    }
    callEndingInProgress = true
    val callId = session.callCode.ifBlank { session.id }
    val targetStatus = if (currentState.isOutgoing && session.status == "RINGING" && !currentState.isConnected) {
        if (reason == "NO_ANSWER") "MISSED" else "CANCELLED"
    } else {
        "ENDED"
    }
    val duration = if (targetStatus == "ENDED") currentState.elapsedSeconds else 0L

    appContext?.let { if (callId.isNotBlank()) SomitiNotificationHelper.cancelCallNotification(it, callId) }
    releaseActiveCallResources(resetUi = true)

    if (callId.isNotBlank()) {
        viewModelScope.launch {
            repository.updateCallSessionStatus(
                callId = callId,
                status = targetStatus,
                durationSeconds = duration,
                endReason = reason
            )
            callEndingInProgress = false
        }
    } else {
        callEndingInProgress = false
    }
}

fun SocietyViewModel.toggleCallMute() {
    val nextMuted = !_activeCallUiState.value.isMuted
    activeWebRtcClient?.setMicEnabled(!nextMuted)
    _activeCallUiState.update { it.copy(isMuted = nextMuted) }
}

fun SocietyViewModel.toggleCallCamera() {
    val nextEnabled = !_activeCallUiState.value.isCameraEnabled
    activeWebRtcClient?.setCameraEnabled(nextEnabled)
    _activeCallUiState.update { it.copy(isCameraEnabled = nextEnabled) }
}

fun SocietyViewModel.switchCallCamera() {
    activeWebRtcClient?.switchCamera { isFront ->
        _activeCallUiState.update { it.copy(isFrontCamera = isFront) }
    }
}

fun SocietyViewModel.toggleCallSpeaker() {
    val nextSpeaker = !_activeCallUiState.value.isSpeakerOn
    activeWebRtcClient?.setSpeakerEnabled(nextSpeaker)
    _activeCallUiState.update { it.copy(isSpeakerOn = nextSpeaker) }
}

private fun SocietyViewModel.enqueueOrSendLocalIceCandidate(
    candidate: IceCandidate,
    isCaller: Boolean
) {
    val callId: String
    synchronized(localIceLock) {
        callId = currentSignalingCallId
        if (callId.isBlank()) {
            pendingLocalIceCandidates.add(candidate)
            return
        }
    }
    val memberUid = currentCallMemberUid
    viewModelScope.launch {
        repository.addCallIceCandidate(
            callId = callId,
            memberUserId = memberUid,
            isCaller = isCaller,
            sdpMid = candidate.sdpMid ?: "0",
            sdpMLineIndex = candidate.sdpMLineIndex,
            candidate = candidate.sdp
        )
    }
}

private fun SocietyViewModel.flushPendingLocalIceCandidates(isCaller: Boolean) {
    val buffered: List<IceCandidate>
    val callId: String
    synchronized(localIceLock) {
        callId = currentSignalingCallId
        if (callId.isBlank()) return
        buffered = pendingLocalIceCandidates.toList()
        pendingLocalIceCandidates.clear()
    }
    val memberUid = currentCallMemberUid
    if (buffered.isEmpty()) return
    viewModelScope.launch {
        buffered.forEach { candidate ->
            repository.addCallIceCandidate(
                callId = callId,
                memberUserId = memberUid,
                isCaller = isCaller,
                sdpMid = candidate.sdpMid ?: "0",
                sdpMLineIndex = candidate.sdpMLineIndex,
                candidate = candidate.sdp
            )
        }
    }
}

private fun SocietyViewModel.startCallSignalingObservers(
    callId: String,
    observeCallerCandidates: Boolean
) {
    activeCallSessionJob?.cancel()
    activeCallSessionJob = viewModelScope.launch {
        repository.observeCallSessionById(callId)
            .catch { _ -> }
            .collect { remote ->
                if (remote == null) return@collect
                _activeCallUiState.update { it.copy(session = remote) }

                if (currentCallIsOutgoing && !remoteAnswerApplied && remote.answerSdp.isNotBlank()) {
                    remoteAnswerApplied = true
                    callRingTimeoutJob?.cancel()
                    activeWebRtcClient?.setRemoteAnswer(remote.answerSdp)
                    _activeCallUiState.update {
                        it.copy(connectionLabelBn = "সংযুক্ত হচ্ছে...")
                    }
                    startCallDurationTimer()
                }

                when (remote.status) {
                    "ENDED", "REJECTED", "MISSED", "CANCELLED" -> {
                        val msg = when (remote.status) {
                            "REJECTED" -> "অপর প্রান্ত কলটি প্রত্যাখ্যান করেছেন।"
                            "MISSED" -> "উত্তর না মেলায় কলটি মিসড হয়েছে।"
                            "CANCELLED" -> "কলটি বাতিল করা হয়েছে।"
                            else -> "কলটি সম্পন্ন হয়েছে।"
                        }
                        _snackbarEvents.tryEmit(msg)
                        appContext?.let { SomitiNotificationHelper.cancelCallNotification(it, callId) }
                        releaseActiveCallResources(resetUi = true)
                    }
                }
            }
    }

    activeIceCandidatesJob?.cancel()
    activeIceCandidatesJob = viewModelScope.launch {
        repository.observeIceCandidates(callId = callId, fromCaller = observeCallerCandidates)
            .catch { _ -> }
            .collect { candidates ->
                candidates.forEach { cand ->
                    val cid = cand.id.ifBlank { "${cand.sdpMid}_${cand.sdpMLineIndex}_${cand.candidate.hashCode()}" }
                    if (processedRemoteIceIds.add(cid)) {
                        activeWebRtcClient?.addRemoteIceCandidate(
                            sdpMid = cand.sdpMid,
                            sdpMLineIndex = cand.sdpMLineIndex,
                            candidateSdp = cand.candidate
                        )
                    }
                }
            }
    }
}

private fun SocietyViewModel.handlePeerConnectionStateChange(state: PeerConnection.PeerConnectionState) {
    viewModelScope.launch {
        when (state) {
            PeerConnection.PeerConnectionState.CONNECTED -> {
                callRingTimeoutJob?.cancel()
                startCallDurationTimer()
                _activeCallUiState.update {
                    it.copy(isConnected = true, connectionLabelBn = "সংযুক্ত")
                }
            }
            PeerConnection.PeerConnectionState.CONNECTING -> {
                _activeCallUiState.update {
                    it.copy(connectionLabelBn = "সংযুক্ত হচ্ছে...")
                }
            }
            PeerConnection.PeerConnectionState.DISCONNECTED -> {
                _activeCallUiState.update {
                    it.copy(connectionLabelBn = "নেটওয়ার্ক পুনরায় সংযুক্ত হচ্ছে...")
                }
            }
            PeerConnection.PeerConnectionState.FAILED -> {
                _snackbarEvents.tryEmit("নেটওয়ার্ক সমস্যায় কল সংযোগ বিচ্ছিন্ন হয়েছে।")
                endCurrentCall("CONNECTION_FAILED")
            }
            PeerConnection.PeerConnectionState.CLOSED -> {
                if (_activeCallUiState.value.session != null && !callEndingInProgress) {
                    releaseActiveCallResources(resetUi = true)
                }
            }
            else -> Unit
        }
    }
}

private fun SocietyViewModel.startOutgoingRingTimeout(callId: String) {
    callRingTimeoutJob?.cancel()
    callRingTimeoutJob = viewModelScope.launch {
        delay(45_000L)
        val cur = _activeCallUiState.value
        if (cur.session?.callCode == callId && cur.session.status == "RINGING" && !cur.isConnected) {
            _snackbarEvents.tryEmit("উত্তর পাওয়া যায়নি — মিসড কল হিসেবে সংরক্ষিত হয়েছে।")
            endCurrentCall("NO_ANSWER")
        }
    }
}

private fun SocietyViewModel.startCallDurationTimer() {
    if (callTimerJob?.isActive == true) return
    callTimerJob = viewModelScope.launch {
        while (true) {
            delay(1_000L)
            _activeCallUiState.update { st ->
                st.copy(
                    isConnected = true,
                    elapsedSeconds = st.elapsedSeconds + 1L
                )
            }
        }
    }
}

internal fun SocietyViewModel.releaseActiveCallResources(resetUi: Boolean) {
    callRingTimeoutJob?.cancel()
    callRingTimeoutJob = null
    callTimerJob?.cancel()
    callTimerJob = null
    activeCallSessionJob?.cancel()
    activeCallSessionJob = null
    activeIceCandidatesJob?.cancel()
    activeIceCandidatesJob = null
    runCatching { activeWebRtcClient?.release() }
    activeWebRtcClient = null
    synchronized(localIceLock) {
        currentSignalingCallId = ""
        currentCallMemberUid = ""
        pendingLocalIceCandidates.clear()
    }
    processedRemoteIceIds.clear()
    currentCallIsOutgoing = false
    remoteAnswerApplied = false
    if (resetUi) {
        _activeCallUiState.value = ActiveCallUiState()
    }
}
