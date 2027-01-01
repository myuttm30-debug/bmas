package com.example.calling

import android.content.Context
import android.media.AudioManager
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.Camera1Enumerator
import org.webrtc.Camera2Enumerator
import org.webrtc.CameraEnumerator
import org.webrtc.CameraVideoCapturer
import org.webrtc.DefaultVideoDecoderFactory
import org.webrtc.DefaultVideoEncoderFactory
import org.webrtc.EglBase
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpTransceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.SurfaceTextureHelper
import org.webrtc.VideoSource
import org.webrtc.VideoTrack
import org.webrtc.audio.JavaAudioDeviceModule

/**
 * Self-contained WebRTC peer connection wrapper using Stream's WebRTC Android build.
 * Supports 1-to-1 encrypted Audio & Video calls via STUN + optional TURN server,
 * microphone mute, camera toggle, front/back camera switching, and speaker routing.
 */
class WebRtcCallClient(
    context: Context,
    private val isVideoCall: Boolean,
    turnServerUrl: String = "",
    turnUsername: String = "",
    turnPassword: String = "",
    private val onLocalIceCandidate: (IceCandidate) -> Unit,
    private val onRemoteVideoTrack: (VideoTrack) -> Unit,
    private val onConnectionStateChanged: (PeerConnection.PeerConnectionState) -> Unit,
    private val onError: (String) -> Unit
) {
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val previousAudioMode: Int = audioManager?.mode ?: AudioManager.MODE_NORMAL
    private val previousSpeakerphoneOn: Boolean = audioManager?.isSpeakerphoneOn ?: false

    val eglBase: EglBase = EglBase.create()

    private val factory: PeerConnectionFactory
    private var peerConnection: PeerConnection? = null
    private var audioSource: AudioSource? = null
    private var localAudioTrack: AudioTrack? = null
    private var videoSource: VideoSource? = null
    var localVideoTrack: VideoTrack? = null
        private set
    private var videoCapturer: CameraVideoCapturer? = null
    private var surfaceTextureHelper: SurfaceTextureHelper? = null

    private val candidateLock = Any()
    private val pendingRemoteCandidates = mutableListOf<IceCandidate>()
    private var remoteDescriptionSet = false
    @Volatile
    private var released = false

    companion object {
        @Volatile
        private var initialized = false

        private fun ensureInitialized(context: Context) {
            if (initialized) return
            synchronized(this) {
                if (!initialized) {
                    PeerConnectionFactory.initialize(
                        PeerConnectionFactory.InitializationOptions.builder(context)
                            .setEnableInternalTracer(false)
                            .createInitializationOptions()
                    )
                    initialized = true
                }
            }
        }
    }

    init {
        ensureInitialized(appContext)
        configureAudioForCall(enableSpeaker = isVideoCall)

        val audioDeviceModule = JavaAudioDeviceModule.builder(appContext)
            .setUseHardwareAcousticEchoCanceler(true)
            .setUseHardwareNoiseSuppressor(true)
            .createAudioDeviceModule()

        val encoderFactory = DefaultVideoEncoderFactory(eglBase.eglBaseContext, true, true)
        val decoderFactory = DefaultVideoDecoderFactory(eglBase.eglBaseContext)

        factory = PeerConnectionFactory.builder()
            .setAudioDeviceModule(audioDeviceModule)
            .setVideoEncoderFactory(encoderFactory)
            .setVideoDecoderFactory(decoderFactory)
            .createPeerConnectionFactory()

        audioDeviceModule.release()

        val iceServers = buildIceServers(turnServerUrl, turnUsername, turnPassword)
        val rtcConfig = PeerConnection.RTCConfiguration(iceServers).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
            iceTransportsType = PeerConnection.IceTransportsType.ALL
        }

        peerConnection = factory.createPeerConnection(rtcConfig, object : PeerConnection.Observer {
            override fun onSignalingChange(newState: PeerConnection.SignalingState?) = Unit
            override fun onIceConnectionChange(newState: PeerConnection.IceConnectionState?) = Unit
            override fun onIceConnectionReceivingChange(receiving: Boolean) = Unit
            override fun onIceGatheringChange(newState: PeerConnection.IceGatheringState?) = Unit
            override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) = Unit
            override fun onAddStream(stream: MediaStream?) {
                val track = stream?.videoTracks?.firstOrNull()
                if (track != null) onRemoteVideoTrack(track)
            }
            override fun onRemoveStream(stream: MediaStream?) = Unit
            override fun onDataChannel(dc: org.webrtc.DataChannel?) = Unit
            override fun onRenegotiationNeeded() = Unit
            override fun onIceCandidate(candidate: IceCandidate?) {
                if (!released && candidate != null) {
                    onLocalIceCandidate(candidate)
                }
            }
            override fun onTrack(transceiver: RtpTransceiver?) {
                val track = transceiver?.receiver?.track()
                if (!released && track is VideoTrack) {
                    onRemoteVideoTrack(track)
                }
            }
            override fun onConnectionChange(newState: PeerConnection.PeerConnectionState?) {
                if (!released && newState != null) {
                    onConnectionStateChanged(newState)
                }
            }
        })

        if (peerConnection == null) {
            onError("WebRTC সংযোগ তৈরি করা যায়নি।")
        } else {
            attachLocalMediaTracks()
        }
    }

    private fun buildIceServers(
        turnUrl: String,
        turnUsername: String,
        turnPassword: String
    ): List<PeerConnection.IceServer> {
        val list = mutableListOf(
            PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun1.l.google.com:19302").createIceServer()
        )
        val cleanTurn = turnUrl.trim()
        if (cleanTurn.isNotBlank()) {
            runCatching {
                val builder = PeerConnection.IceServer.builder(cleanTurn)
                if (turnUsername.isNotBlank()) builder.setUsername(turnUsername.trim())
                if (turnPassword.isNotBlank()) builder.setPassword(turnPassword.trim())
                list.add(builder.createIceServer())
            }
        }
        return list
    }

    private fun attachLocalMediaTracks() {
        val pc = peerConnection ?: return
        val audioConstraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("googEchoCancellation", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("googNoiseSuppression", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("googAutoGainControl", "true"))
        }
        val aSource = factory.createAudioSource(audioConstraints)
        audioSource = aSource
        val aTrack = factory.createAudioTrack("somiti_audio_0", aSource)
        aTrack.setEnabled(true)
        localAudioTrack = aTrack
        pc.addTrack(aTrack, listOf("somiti_stream"))

        if (isVideoCall) {
            runCatching {
                val enumerator: CameraEnumerator = if (Camera2Enumerator.isSupported(appContext)) {
                    Camera2Enumerator(appContext)
                } else {
                    Camera1Enumerator(false)
                }
                val deviceNames = enumerator.deviceNames
                val selectedDevice = deviceNames.firstOrNull { enumerator.isFrontFacing(it) }
                    ?: deviceNames.firstOrNull()
                if (selectedDevice != null) {
                    val capturer = enumerator.createCapturer(selectedDevice, null)
                    if (capturer != null) {
                        videoCapturer = capturer
                        val texHelper = SurfaceTextureHelper.create("SomitiCaptureThread", eglBase.eglBaseContext)
                        surfaceTextureHelper = texHelper
                        val vSource = factory.createVideoSource(capturer.isScreencast)
                        videoSource = vSource
                        capturer.initialize(texHelper, appContext, vSource.capturerObserver)
                        capturer.startCapture(640, 480, 24)
                        val vTrack = factory.createVideoTrack("somiti_video_0", vSource)
                        vTrack.setEnabled(true)
                        localVideoTrack = vTrack
                        pc.addTrack(vTrack, listOf("somiti_stream"))
                    }
                }
            }
        }
    }

    fun createOffer(onOfferCreated: (SessionDescription) -> Unit) {
        val pc = peerConnection ?: run {
            onError("কল ইঞ্জিন প্রস্তুত নয়।")
            return
        }
        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", if (isVideoCall) "true" else "false"))
        }
        pc.createOffer(object : SimpleSdpObserver() {
            override fun onCreateSuccess(desc: SessionDescription?) {
                if (released || desc == null) return
                pc.setLocalDescription(object : SimpleSdpObserver() {
                    override fun onSetSuccess() {
                        if (!released) onOfferCreated(desc)
                    }
                    override fun onSetFailure(error: String?) {
                        onError("লোকাল SDP সেট করা যায়নি: ${error.orEmpty()}")
                    }
                }, desc)
            }
            override fun onCreateFailure(error: String?) {
                onError("কল অফার তৈরি করা যায়নি: ${error.orEmpty()}")
            }
        }, constraints)
    }

    fun handleRemoteOfferAndCreateAnswer(
        offerSdp: String,
        onAnswerCreated: (SessionDescription) -> Unit
    ) {
        val pc = peerConnection ?: run {
            onError("কল ইঞ্জিন প্রস্তুত নয়।")
            return
        }
        val remoteDesc = SessionDescription(SessionDescription.Type.OFFER, offerSdp)
        pc.setRemoteDescription(object : SimpleSdpObserver() {
            override fun onSetSuccess() {
                if (released) return
                markRemoteDescriptionReadyAndDrain()
                val constraints = MediaConstraints().apply {
                    mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
                    mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", if (isVideoCall) "true" else "false"))
                }
                pc.createAnswer(object : SimpleSdpObserver() {
                    override fun onCreateSuccess(desc: SessionDescription?) {
                        if (released || desc == null) return
                        pc.setLocalDescription(object : SimpleSdpObserver() {
                            override fun onSetSuccess() {
                                if (!released) onAnswerCreated(desc)
                            }
                            override fun onSetFailure(error: String?) {
                                onError("উত্তর SDP সেট করা যায়নি: ${error.orEmpty()}")
                            }
                        }, desc)
                    }
                    override fun onCreateFailure(error: String?) {
                        onError("কল উত্তর তৈরি করা যায়নি: ${error.orEmpty()}")
                    }
                }, constraints)
            }
            override fun onSetFailure(error: String?) {
                onError("ইনকামিং কল প্রস্তাব গ্রহণ করা যায়নি: ${error.orEmpty()}")
            }
        }, remoteDesc)
    }

    fun setRemoteAnswer(answerSdp: String) {
        val pc = peerConnection ?: return
        if (released || answerSdp.isBlank()) return
        val remoteDesc = SessionDescription(SessionDescription.Type.ANSWER, answerSdp)
        pc.setRemoteDescription(object : SimpleSdpObserver() {
            override fun onSetSuccess() {
                if (!released) markRemoteDescriptionReadyAndDrain()
            }
            override fun onSetFailure(error: String?) {
                onError("রিমোট উত্তর সেট করা যায়নি: ${error.orEmpty()}")
            }
        }, remoteDesc)
    }

    fun addRemoteIceCandidate(sdpMid: String, sdpMLineIndex: Int, candidateSdp: String) {
        if (released || candidateSdp.isBlank()) return
        val ice = IceCandidate(sdpMid, sdpMLineIndex, candidateSdp)
        synchronized(candidateLock) {
            if (!remoteDescriptionSet) {
                pendingRemoteCandidates.add(ice)
                return
            }
        }
        peerConnection?.addIceCandidate(ice)
    }

    private fun markRemoteDescriptionReadyAndDrain() {
        val buffered: List<IceCandidate>
        synchronized(candidateLock) {
            remoteDescriptionSet = true
            buffered = pendingRemoteCandidates.toList()
            pendingRemoteCandidates.clear()
        }
        val pc = peerConnection ?: return
        buffered.forEach { pc.addIceCandidate(it) }
    }

    fun setMicEnabled(enabled: Boolean) {
        localAudioTrack?.setEnabled(enabled)
    }

    fun setCameraEnabled(enabled: Boolean) {
        localVideoTrack?.setEnabled(enabled)
    }

    fun switchCamera(onDone: (Boolean) -> Unit = {}) {
        val capturer = videoCapturer ?: run {
            onDone(false)
            return
        }
        capturer.switchCamera(object : CameraVideoCapturer.CameraSwitchHandler {
            override fun onCameraSwitchDone(isFrontCamera: Boolean) {
                onDone(isFrontCamera)
            }
            override fun onCameraSwitchError(errorDescription: String?) {
                onDone(false)
            }
        })
    }

    fun setSpeakerEnabled(enabled: Boolean) {
        configureAudioForCall(enableSpeaker = enabled)
    }

    private fun configureAudioForCall(enableSpeaker: Boolean) {
        runCatching {
            audioManager?.let { am ->
                am.mode = AudioManager.MODE_IN_COMMUNICATION
                @Suppress("DEPRECATION")
                am.isSpeakerphoneOn = enableSpeaker
            }
        }
    }

    fun release() {
        if (released) return
        released = true
        runCatching { videoCapturer?.stopCapture() }
        runCatching { videoCapturer?.dispose() }
        videoCapturer = null
        runCatching { surfaceTextureHelper?.dispose() }
        surfaceTextureHelper = null
        runCatching { localVideoTrack?.dispose() }
        localVideoTrack = null
        runCatching { videoSource?.dispose() }
        videoSource = null
        runCatching { localAudioTrack?.dispose() }
        localAudioTrack = null
        runCatching { audioSource?.dispose() }
        audioSource = null
        runCatching { peerConnection?.close() }
        runCatching { peerConnection?.dispose() }
        peerConnection = null
        runCatching { factory.dispose() }
        runCatching { eglBase.release() }
        runCatching {
            audioManager?.let { am ->
                @Suppress("DEPRECATION")
                am.isSpeakerphoneOn = previousSpeakerphoneOn
                am.mode = previousAudioMode
            }
        }
    }

    private open class SimpleSdpObserver : SdpObserver {
        override fun onCreateSuccess(desc: SessionDescription?) = Unit
        override fun onSetSuccess() = Unit
        override fun onCreateFailure(error: String?) = Unit
        override fun onSetFailure(error: String?) = Unit
    }
}
