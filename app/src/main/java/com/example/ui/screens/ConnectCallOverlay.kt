package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import com.example.ui.components.AdiTopBanner
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.example.core.ActiveCallUiState
import com.example.core.AdiTimeFormatter
import com.example.data.ConnectCall
import com.example.ui.components.AdiBadgePill
import com.example.ui.theme.JetBrainsMonoFontFamily
import org.webrtc.EglBase
import org.webrtc.RendererCommon
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoTrack

@Composable
fun ConnectCallOverlay(
    incomingCall: ConnectCall?,
    activeCallState: ActiveCallUiState?,
    currentUserId: String,
    onAnswer: (ConnectCall) -> Unit,
    onDecline: (ConnectCall) -> Unit,
    onToggleMute: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onToggleVideo: () -> Unit = {},
    onSwitchCamera: () -> Unit = {},
    onEndCall: () -> Unit
) {
    if (activeCallState != null) {
        if (activeCallState.isVideoCall || activeCallState.call.isVideoCall) {
            VideoCallFullOverlay(
                state = activeCallState,
                currentUserId = currentUserId,
                onToggleMute = onToggleMute,
                onToggleSpeaker = onToggleSpeaker,
                onToggleVideo = onToggleVideo,
                onSwitchCamera = onSwitchCamera,
                onEndCall = onEndCall
            )
        } else {
            AudioCallFullOverlay(
                state = activeCallState,
                currentUserId = currentUserId,
                onToggleMute = onToggleMute,
                onToggleSpeaker = onToggleSpeaker,
                onEndCall = onEndCall
            )
        }
    } else if (incomingCall != null) {
        IncomingCallFullOverlay(
            call = incomingCall,
            onAnswer = { onAnswer(incomingCall) },
            onDecline = { onDecline(incomingCall) }
        )
    }
}

@Composable
private fun IncomingCallFullOverlay(
    call: ConnectCall,
    onAnswer: () -> Unit,
    onDecline: () -> Unit
) {
    val context = LocalContext.current
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val isGroup = call.isGroupCall
    val isVideo = call.isVideoCall

    val multiPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val micGranted = grants[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (micGranted) {
            if (isVideo) {
                val camGranted = grants[Manifest.permission.CAMERA] == true ||
                    ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
                if (!camGranted) {
                    AdiTopBanner.show("تم رفض إذن الكاميرا؛ سيتم الرد بدون بث الفيديو.", isError = true)
                }
            }
            onAnswer()
        } else {
            AdiTopBanner.show("يرجى السماح بإذن الميكروفون للرد على المكالمة.", isError = true)
        }
    }

    val pulseTransition = rememberInfiniteTransition(label = "incoming_call_pulse")
    val pulseScale by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.18f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_scale"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = if (isVideo) {
                        listOf(Color(0xF7080412), Color(0xF70D0A22), Color(0xF7041214))
                    } else {
                        listOf(Color(0xF5030709), Color(0xF7071A15), Color(0xF5090412))
                    }
                )
            )
            .safeDrawingPadding()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(Modifier.height(24.dp))
                AdiBadgePill(
                    text = when {
                        isGroup && isVideo -> "مكالمة فيديو جماعية واردة"
                        isGroup -> "مكالمة صوتية جماعية واردة"
                        isVideo -> "مكالمة فيديو واردة"
                        else -> "مكالمة صوتية واردة"
                    },
                    color = if (isVideo) secondary else primary
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = if (isGroup) call.roomTitle else call.callerName.ifBlank { "مستخدم ADI" },
                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (isGroup && call.callerName.isNotBlank()) {
                    Text(
                        text = "بدأها ${call.callerName}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                call.createdAt?.toDate()?.let { startedAt ->
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Text(
                            text = AdiTimeFormatter.formatTime12h(startedAt),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.82f)
                        )
                    }
                }
            }

            Box(contentAlignment = Alignment.Center) {
                Box(
                    modifier = Modifier
                        .size(164.dp)
                        .scale(pulseScale)
                        .clip(CircleShape)
                        .background((if (isVideo) secondary else primary).copy(alpha = 0.14f))
                        .border(1.dp, (if (isVideo) secondary else primary).copy(alpha = 0.4f), CircleShape)
                )
                GlowingConnectAvatar(
                    displayName = if (isGroup) call.roomTitle else call.callerName,
                    photoUrl = call.callerPhotoUrl,
                    size = 112.dp,
                    ringColor = if (isGroup || isVideo) secondary else primary
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 32.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    IconButton(
                        onClick = onDecline,
                        modifier = Modifier
                            .size(68.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.error)
                            .testTag("call_decline_button")
                    ) {
                        Icon(Icons.Default.CallEnd, contentDescription = "رفض المكالمة", tint = Color.White, modifier = Modifier.size(30.dp))
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("رفض", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.error)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    IconButton(
                        onClick = {
                            val micOk = ContextCompat.checkSelfPermission(
                                context, Manifest.permission.RECORD_AUDIO
                            ) == PackageManager.PERMISSION_GRANTED
                            val camOk = !isVideo || ContextCompat.checkSelfPermission(
                                context, Manifest.permission.CAMERA
                            ) == PackageManager.PERMISSION_GRANTED
                            if (micOk && camOk) {
                                onAnswer()
                            } else {
                                val needed = buildList {
                                    if (!micOk) add(Manifest.permission.RECORD_AUDIO)
                                    if (isVideo && !camOk) add(Manifest.permission.CAMERA)
                                }.toTypedArray()
                                multiPermLauncher.launch(needed)
                            }
                        },
                        modifier = Modifier
                            .size(68.dp)
                            .clip(CircleShape)
                            .background(if (isVideo) secondary else primary)
                            .testTag("call_answer_button")
                    ) {
                        Icon(
                            imageVector = if (isVideo) Icons.Default.Videocam else Icons.Default.Call,
                            contentDescription = if (isVideo) "الرد بمكالمة فيديو" else "الرد على المكالمة",
                            tint = Color.Black,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        if (isVideo) "رد فيديو" else "رد",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (isVideo) secondary else primary
                    )
                }
            }
        }
    }
}

/**
 * Dedicated fullscreen Video Call interface.
 * Shows live local camera preview fullscreen while connecting/ringing, then switches
 * to remote video fullscreen + local camera PiP once the remote track arrives.
 */
@Composable
private fun VideoCallFullOverlay(
    state: ActiveCallUiState,
    currentUserId: String,
    onToggleMute: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onToggleVideo: () -> Unit,
    onSwitchCamera: () -> Unit,
    onEndCall: () -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val call = state.call
    val isGroup = call.isGroupCall
    val timerText = "%02d:%02d".format(state.durationSec / 60, state.durationSec % 60)

    val eglCtx = state.eglBaseContext
    val primaryRemoteVideo = state.remoteVideoTracks.values.firstOrNull()
    val hasRemoteVideo = eglCtx != null && primaryRemoteVideo != null
    val hasLocalVideo = eglCtx != null && state.videoEnabled && state.localVideoTrack != null

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF05070B))
            .testTag("video_call_screen")
    ) {
        // Background layer: remote video when connected, otherwise live local camera preview fullscreen
        when {
            hasRemoteVideo -> {
                WebRtcVideoView(
                    key = "remote_${primaryRemoteVideo.id()}",
                    videoTrack = primaryRemoteVideo,
                    eglBaseContext = eglCtx,
                    mirror = false,
                    overlay = false,
                    modifier = Modifier.fillMaxSize()
                )
            }
            hasLocalVideo -> {
                WebRtcVideoView(
                    key = "local_full_${state.localVideoTrack.id()}",
                    videoTrack = state.localVideoTrack,
                    eglBaseContext = eglCtx,
                    mirror = state.usingFrontCamera,
                    overlay = false,
                    modifier = Modifier.fillMaxSize()
                )
            }
            else -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color(0xFF0B0718), Color(0xFF081418), Color(0xFF050609))
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        GlowingConnectAvatar(
                            displayName = call.roomTitle.ifBlank { call.callerName },
                            photoUrl = call.callerPhotoUrl,
                            size = 112.dp,
                            ringColor = secondary
                        )
                        Text(
                            text = state.cameraError ?: if (!state.videoEnabled) "الكاميرا متوقفة حالياً" else "جاري تشغيل الكاميرا...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.85f)
                        )
                    }
                }
            }
        }

        // Readability gradient scrims
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Black.copy(alpha = 0.68f),
                            Color.Transparent,
                            Color.Transparent,
                            Color.Black.copy(alpha = 0.78f)
                        )
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 20.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top header bar
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(Modifier.height(6.dp))
                AdiBadgePill(
                    text = if (isGroup) "مكالمة فيديو جماعية · ${call.participantUids.size}" else "مكالمة فيديو",
                    color = secondary
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = call.roomTitle.ifBlank { call.callerName },
                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = if (!hasRemoteVideo && hasLocalVideo) "في انتظار رد الطرف الآخر..." else state.connectionLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = primary
                )
                Spacer(Modifier.height(4.dp))
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Text(
                        text = timerText,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 20.sp,
                            letterSpacing = 2.sp
                        ),
                        color = Color.White
                    )
                }
            }

            // Bottom video control dock
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 18.dp)
                    .clip(RoundedCornerShape(28.dp))
                    .background(Color.Black.copy(alpha = 0.55f))
                    .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(28.dp))
                    .padding(horizontal = 10.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                CallControlCircle(
                    icon = if (state.micMuted) Icons.Default.MicOff else Icons.Default.Mic,
                    label = if (state.micMuted) "إلغاء الكتم" else "كتم",
                    container = if (state.micMuted) MaterialTheme.colorScheme.error.copy(alpha = 0.30f) else Color.White.copy(alpha = 0.16f),
                    contentTint = if (state.micMuted) MaterialTheme.colorScheme.error else Color.White,
                    sizeDp = 50,
                    testTag = "video_call_mute_button",
                    onClick = onToggleMute
                )
                CallControlCircle(
                    icon = if (state.videoEnabled) Icons.Default.Videocam else Icons.Default.VideocamOff,
                    label = if (state.videoEnabled) "إيقاف" else "تشغيل",
                    container = if (state.videoEnabled) secondary.copy(alpha = 0.30f) else MaterialTheme.colorScheme.error.copy(alpha = 0.30f),
                    contentTint = if (state.videoEnabled) secondary else MaterialTheme.colorScheme.error,
                    sizeDp = 50,
                    testTag = "video_call_toggle_button",
                    onClick = onToggleVideo
                )
                CallControlCircle(
                    icon = Icons.Default.CallEnd,
                    label = if (isGroup) "مغادرة" else "إنهاء",
                    container = MaterialTheme.colorScheme.error,
                    contentTint = Color.White,
                    sizeDp = 58,
                    testTag = "video_call_end_button",
                    onClick = onEndCall
                )
                CallControlCircle(
                    icon = Icons.Default.Cameraswitch,
                    label = "تبديل",
                    container = Color.White.copy(alpha = if (state.videoEnabled) 0.16f else 0.08f),
                    contentTint = Color.White.copy(alpha = if (state.videoEnabled) 1f else 0.4f),
                    sizeDp = 50,
                    testTag = "video_call_switch_camera_button",
                    onClick = onSwitchCamera
                )
                CallControlCircle(
                    icon = Icons.Default.VolumeUp,
                    label = if (state.speakerOn) "مكبّر" else "السماعة",
                    container = if (state.speakerOn) primary.copy(alpha = 0.30f) else Color.White.copy(alpha = 0.16f),
                    contentTint = if (state.speakerOn) primary else Color.White,
                    sizeDp = 50,
                    testTag = "video_call_speaker_button",
                    onClick = onToggleSpeaker
                )
            }
        }

        // Local camera corner PiP ONLY when remote video is already fullscreen
        if (hasRemoteVideo && hasLocalVideo) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .safeDrawingPadding()
                    .padding(top = 86.dp, end = 14.dp)
                    .size(width = 104.dp, height = 144.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .border(1.5.dp, primary.copy(alpha = 0.9f), RoundedCornerShape(16.dp))
                    .background(Color.Black)
            ) {
                WebRtcVideoView(
                    key = "local_pip_${state.localVideoTrack.id()}",
                    videoTrack = state.localVideoTrack,
                    eglBaseContext = eglCtx,
                    mirror = state.usingFrontCamera,
                    overlay = true,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}

/**
 * Dedicated Audio Call interface (unchanged experience, zero video/camera overhead).
 */
@Composable
private fun AudioCallFullOverlay(
    state: ActiveCallUiState,
    currentUserId: String,
    onToggleMute: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onEndCall: () -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val call = state.call
    val isGroup = call.isGroupCall
    val timerText = "%02d:%02d".format(state.durationSec / 60, state.durationSec % 60)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xF8020507), Color(0xF8061914), Color(0xF80A0614))
                )
            )
            .testTag("audio_call_screen")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 20.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(Modifier.height(16.dp))
                AdiBadgePill(
                    text = if (isGroup) "مكالمة صوتية جماعية · ${call.participantUids.size} مشارك" else "مكالمة صوتية خاصة",
                    color = if (isGroup) secondary else primary
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = call.roomTitle.ifBlank { call.callerName },
                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = state.connectionLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = primary
                )
                Spacer(Modifier.height(6.dp))
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Text(
                        text = timerText,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 24.sp,
                            letterSpacing = 2.sp
                        ),
                        color = Color.White
                    )
                }
            }

            if (isGroup) {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = Color.Black.copy(alpha = 0.45f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, secondary.copy(alpha = 0.35f), RoundedCornerShape(22.dp))
                        .padding(16.dp)
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Default.Groups, null, tint = secondary)
                            Text("المشاركون في المكالمة (${call.participantUids.size})", style = MaterialTheme.typography.titleSmall, color = Color.White)
                        }
                        call.participantUids.chunked(3).forEach { rowUids ->
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                rowUids.forEach { uid ->
                                    val label = when {
                                        uid == currentUserId -> "أنت"
                                        uid == call.callerUid -> call.callerName.ifBlank { "المتصل" }
                                        else -> "عضو ${uid.take(4)}"
                                    }
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        GlowingConnectAvatar(
                                            displayName = label,
                                            photoUrl = if (uid == call.callerUid) call.callerPhotoUrl else "",
                                            size = 54.dp,
                                            ringColor = if (uid == currentUserId) primary else secondary
                                        )
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                GlowingConnectAvatar(
                    displayName = call.roomTitle.ifBlank { call.callerName },
                    photoUrl = call.callerPhotoUrl,
                    size = 112.dp,
                    ringColor = primary
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 24.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                CallControlCircle(
                    icon = if (state.micMuted) Icons.Default.MicOff else Icons.Default.Mic,
                    label = if (state.micMuted) "إلغاء الكتم" else "كتم",
                    container = if (state.micMuted) MaterialTheme.colorScheme.error.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.14f),
                    contentTint = if (state.micMuted) MaterialTheme.colorScheme.error else Color.White,
                    sizeDp = 56,
                    testTag = "call_mute_button",
                    onClick = onToggleMute
                )
                CallControlCircle(
                    icon = Icons.Default.CallEnd,
                    label = if (isGroup) "مغادرة" else "إنهاء",
                    container = MaterialTheme.colorScheme.error,
                    contentTint = Color.White,
                    sizeDp = 66,
                    testTag = "call_end_button",
                    onClick = onEndCall
                )
                CallControlCircle(
                    icon = Icons.Default.VolumeUp,
                    label = if (state.speakerOn) "مكبّر" else "السماعة",
                    container = if (state.speakerOn) primary.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.14f),
                    contentTint = if (state.speakerOn) primary else Color.White,
                    sizeDp = 56,
                    testTag = "call_speaker_button",
                    onClick = onToggleSpeaker
                )
            }
        }
    }
}

@Composable
private fun WebRtcVideoView(
    key: String,
    videoTrack: VideoTrack,
    eglBaseContext: EglBase.Context,
    mirror: Boolean,
    overlay: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val renderer = remember(key, eglBaseContext, overlay) {
        SurfaceViewRenderer(context).apply {
            init(eglBaseContext, null)
            setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL)
            setEnableHardwareScaler(true)
            setZOrderMediaOverlay(overlay)
        }
    }

    DisposableEffect(renderer, videoTrack) {
        renderer.setMirror(mirror)
        videoTrack.addSink(renderer)
        onDispose {
            runCatching { videoTrack.removeSink(renderer) }
            runCatching { renderer.release() }
        }
    }

    AndroidView(
        factory = { renderer },
        update = { it.setMirror(mirror) },
        modifier = modifier
    )
}

@Composable
private fun CallControlCircle(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    container: Color,
    contentTint: Color,
    sizeDp: Int = 56,
    testTag: String,
    onClick: () -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        IconButton(
            onClick = onClick,
            modifier = Modifier
                .size(sizeDp.dp)
                .clip(CircleShape)
                .background(container)
                .testTag(testTag)
        ) {
            Icon(icon, contentDescription = label, tint = contentTint, modifier = Modifier.size(24.dp))
        }
        Spacer(Modifier.height(5.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.85f))
    }
}
