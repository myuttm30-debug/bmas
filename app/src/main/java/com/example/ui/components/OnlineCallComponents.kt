package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.media.RingtoneManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.PhoneInTalk
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.example.data.CallSessionRecord
import com.example.ui.theme.SomitiBlueDeep
import com.example.ui.theme.SomitiBluePrimary
import com.example.ui.theme.SomitiGreenPrimary
import com.example.ui.theme.SomitiRedError
import com.example.ui.theme.SomitiSkyBlue
import com.example.util.BengaliFormatters
import com.example.viewmodel.ActiveCallUiState
import org.webrtc.EglBase
import org.webrtc.RendererCommon
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoTrack

/**
 * Runtime permission requester for WebRTC Online Audio / Video calls.
 * Requests RECORD_AUDIO (always) and CAMERA (for VIDEO calls) strictly at call time.
 */
@Composable
fun rememberCallPermissionRequester(
    onPermissionsGranted: (callType: String) -> Unit
): (callType: String) -> Unit {
    val context = LocalContext.current
    var pendingCallType by remember { mutableStateOf<String?>(null) }
    var deniedMessage by remember { mutableStateOf<String?>(null) }

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val callType = pendingCallType ?: "AUDIO"
        pendingCallType = null
        val micOk = results[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val needsCamera = callType.equals("VIDEO", ignoreCase = true)
        val camOk = !needsCamera ||
            results[Manifest.permission.CAMERA] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

        if (micOk && camOk) {
            onPermissionsGranted(callType)
        } else {
            deniedMessage = if (needsCamera) {
                "অনলাইন ভিডিও কলের জন্য মাইক্রোফোন ও ক্যামেরার অনুমতি (Permission) প্রয়োজন। অনুগ্রহ করে অনুমতি দিন।"
            } else {
                "অনলাইন অডিও কলের জন্য মাইক্রোফোনের অনুমতি (Permission) প্রয়োজন। অনুগ্রহ করে অনুমতি দিন।"
            }
        }
    }

    if (deniedMessage != null) {
        AlertDialog(
            onDismissRequest = { deniedMessage = null },
            title = { Text("কল অনুমতি প্রয়োজন", fontWeight = FontWeight.Bold) },
            text = { Text(deniedMessage!!) },
            confirmButton = {
                TextButton(
                    onClick = { deniedMessage = null },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Text("ঠিক আছে")
                }
            }
        )
    }

    return remember(context, launcher, onPermissionsGranted) {
        { callType: String ->
            val cleanType = if (callType.equals("VIDEO", ignoreCase = true)) "VIDEO" else "AUDIO"
            val missing = mutableListOf<String>()
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                missing.add(Manifest.permission.RECORD_AUDIO)
            }
            if (cleanType == "VIDEO" &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED
            ) {
                missing.add(Manifest.permission.CAMERA)
            }
            if (missing.isEmpty()) {
                onPermissionsGranted(cleanType)
            } else {
                pendingCallType = cleanType
                launcher.launch(missing.toTypedArray())
            }
        }
    }
}

@Composable
fun IncomingCallOverlay(
    call: CallSessionRecord,
    isAdminViewer: Boolean,
    onAccept: () -> Unit,
    onReject: () -> Unit
) {
    val context = LocalContext.current
    val isVideo = call.callType.equals("VIDEO", ignoreCase = true)
    val requestPermissionsAndAccept = rememberCallPermissionRequester {
        onAccept()
    }

    // Play system default ringtone gently while incoming overlay is visible
    DisposableEffect(call.callCode) {
        val ringtone = runCatching {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            RingtoneManager.getRingtone(context.applicationContext, uri)?.apply { play() }
        }.getOrNull()
        onDispose {
            runCatching { ringtone?.stop() }
        }
    }

    BackHandler(enabled = true) {
        // Require explicit Accept or Reject instead of silent back-dismissal
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF0A1D3D), SomitiBlueDeep, Color(0xFF0F2C59))
                )
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(24.dp)
            .testTag("incoming_call_overlay")
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(top = 24.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color.White.copy(alpha = 0.16f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = if (isVideo) Icons.Rounded.Videocam else Icons.Rounded.PhoneInTalk,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = if (isVideo) "ইনকামিং অনলাইন ভিডিও কল" else "ইনকামিং অনলাইন অডিও কল",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }
                Text(
                    text = "বন্ধু মহল আস্থা সমিতি",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.78f)
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = SomitiSkyBlue.copy(alpha = 0.25f),
                    border = BorderStroke(2.dp, Color.White.copy(alpha = 0.45f)),
                    modifier = Modifier.size(116.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = call.callerName.trim().firstOrNull()?.uppercase() ?: "স",
                            style = MaterialTheme.typography.displayMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }
                Text(
                    text = call.callerName.ifBlank { call.memberName.ifBlank { "সমিতি সদস্য" } },
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = if (isAdminViewer) {
                        "সদস্য${if (call.memberCode.isNotBlank()) " • আইডি: ${call.memberCode}" else ""}"
                    } else {
                        "সুপার এডমিন কল করছেন"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.86f),
                    textAlign = TextAlign.Center
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 28.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledIconButton(
                        onClick = onReject,
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = SomitiRedError,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .size(68.dp)
                            .testTag("incoming_call_reject_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CallEnd,
                            contentDescription = "কল প্রত্যাখ্যান করুন",
                            modifier = Modifier.size(30.dp)
                        )
                    }
                    Text(
                        text = "প্রত্যাখ্যান",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White
                    )
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledIconButton(
                        onClick = { requestPermissionsAndAccept(call.callType) },
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = SomitiGreenPrimary,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .size(68.dp)
                            .testTag("incoming_call_accept_btn")
                    ) {
                        Icon(
                            imageVector = if (isVideo) Icons.Rounded.Videocam else Icons.Rounded.Call,
                            contentDescription = "কল গ্রহণ করুন",
                            modifier = Modifier.size(30.dp)
                        )
                    }
                    Text(
                        text = "গ্রহণ করুন",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White
                    )
                }
            }
        }
    }
}

@Composable
fun ActiveOnlineCallOverlay(
    uiState: ActiveCallUiState,
    isAdminViewer: Boolean,
    onToggleMute: () -> Unit,
    onToggleCamera: () -> Unit,
    onSwitchCamera: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onEndCall: () -> Unit
) {
    val session = uiState.session ?: return
    val isVideo = session.callType.equals("VIDEO", ignoreCase = true)
    val peerName = remember(session, isAdminViewer) {
        if (isAdminViewer) {
            session.memberName.ifBlank { session.callerName.ifBlank { "সদস্য" } }
        } else {
            "সুপার এডমিন"
        }
    }
    val statusText = remember(uiState.isConnected, uiState.elapsedSeconds, uiState.connectionLabelBn) {
        if (uiState.isConnected && uiState.elapsedSeconds > 0L) {
            BengaliFormatters.formatDurationSecondsBn(uiState.elapsedSeconds)
        } else {
            uiState.connectionLabelBn.ifBlank { "সংযোগ হচ্ছে..." }
        }
    }

    BackHandler(enabled = true) {
        // Keep active call UI visible until user explicitly ends the call
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF0A192F), SomitiBlueDeep, Color(0xFF0E2954))
                )
            )
            .testTag("active_online_call_overlay")
    ) {
        if (isVideo && uiState.eglBaseContext != null && uiState.remoteVideoTrack != null) {
            WebRtcVideoSurface(
                track = uiState.remoteVideoTrack,
                eglContext = uiState.eglBaseContext,
                mirror = false,
                isOverlay = false,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            // Clean audio call / connecting stage
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = SomitiBluePrimary.copy(alpha = 0.32f),
                    border = BorderStroke(2.dp, Color.White.copy(alpha = 0.35f)),
                    modifier = Modifier.size(118.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = peerName.trim().firstOrNull()?.uppercase() ?: "স",
                            style = MaterialTheme.typography.displayMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }
                Text(
                    text = peerName,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    textAlign = TextAlign.Center
                )
                if (isAdminViewer && session.memberCode.isNotBlank()) {
                    Text(
                        text = "সদস্য আইডি: ${session.memberCode}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.80f)
                    )
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color.White.copy(alpha = 0.16f)
                ) {
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                    )
                }
            }
        }

        // Top Call Info & Privacy Bar
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color.Black.copy(alpha = 0.35f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = peerName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${BengaliFormatters.callTypeLabel(session.callType)} • $statusText",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.86f)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = SomitiGreenPrimary.copy(alpha = 0.25f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = "এনক্রিপ্টেড",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White
                            )
                        }
                    }
                }
            }
        }

        // Local Self-View PiP for Video Calls
        if (isVideo && uiState.isCameraEnabled && uiState.eglBaseContext != null && uiState.localVideoTrack != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(top = 86.dp, end = 16.dp)
                    .size(width = 108.dp, height = 148.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.Black)
            ) {
                WebRtcVideoSurface(
                    track = uiState.localVideoTrack,
                    eglContext = uiState.eglBaseContext,
                    mirror = uiState.isFrontCamera,
                    isOverlay = true,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        // Bottom Controls Dock
        Surface(
            color = Color(0xCC0A1628),
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CallControlTile(
                        icon = if (uiState.isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                        label = if (uiState.isMuted) "আনমিউট" else "মিউট",
                        active = uiState.isMuted,
                        tag = "active_call_mute_btn",
                        onClick = onToggleMute
                    )
                    CallControlTile(
                        icon = if (uiState.isSpeakerOn) Icons.Rounded.VolumeUp else Icons.Rounded.VolumeOff,
                        label = "স্পিকার",
                        active = uiState.isSpeakerOn,
                        tag = "active_call_speaker_btn",
                        onClick = onToggleSpeaker
                    )
                    if (isVideo) {
                        CallControlTile(
                            icon = if (uiState.isCameraEnabled) Icons.Rounded.Videocam else Icons.Rounded.VideocamOff,
                            label = if (uiState.isCameraEnabled) "ক্যামেরা" else "ভিডিও বন্ধ",
                            active = !uiState.isCameraEnabled,
                            tag = "active_call_camera_btn",
                            onClick = onToggleCamera
                        )
                        CallControlTile(
                            icon = Icons.Rounded.Cameraswitch,
                            label = "ঘোরান",
                            active = false,
                            tag = "active_call_switch_camera_btn",
                            onClick = onSwitchCamera
                        )
                    }
                }

                Button(
                    onClick = onEndCall,
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SomitiRedError,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .fillMaxWidth(0.65f)
                        .height(54.dp)
                        .testTag("active_call_end_btn")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CallEnd,
                        contentDescription = "কল শেষ করুন",
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("কল শেষ করুন", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun CallControlTile(
    icon: ImageVector,
    label: String,
    active: Boolean,
    tag: String,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        FilledIconButton(
            onClick = onClick,
            colors = IconButtonDefaults.filledIconButtonColors(
                containerColor = if (active) Color.White else Color.White.copy(alpha = 0.16f),
                contentColor = if (active) SomitiBlueDeep else Color.White
            ),
            modifier = Modifier
                .size(52.dp)
                .testTag(tag)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                modifier = Modifier.size(24.dp)
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.90f),
            maxLines = 1
        )
    }
}

@Composable
private fun WebRtcVideoSurface(
    track: VideoTrack,
    eglContext: EglBase.Context,
    mirror: Boolean,
    isOverlay: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val renderer = remember {
        SurfaceViewRenderer(context).apply {
            setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL)
            setEnableHardwareScaler(true)
            setZOrderMediaOverlay(isOverlay)
        }
    }

    DisposableEffect(renderer, eglContext) {
        runCatching { renderer.init(eglContext, null) }
        onDispose {
            runCatching { renderer.release() }
        }
    }

    DisposableEffect(renderer, track) {
        runCatching { track.addSink(renderer) }
        onDispose {
            runCatching { track.removeSink(renderer) }
        }
    }

    AndroidView(
        factory = { renderer },
        update = { view ->
            view.setMirror(mirror)
            view.setZOrderMediaOverlay(isOverlay)
        },
        modifier = modifier
    )
}
