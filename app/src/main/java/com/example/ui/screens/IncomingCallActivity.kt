package com.example.ui.screens

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.MainActivity
import com.example.core.AdiCallRingtoneManager
import com.example.core.AdiFirebaseProvider
import com.example.core.AdiOneSignalManager
import com.example.core.ConnectLocalStore
import com.example.core.ConnectNotificationHelper
import com.example.data.CallStatus
import com.example.ui.components.AdiBadgePill
import com.example.ui.theme.AdiEmeraldGlow
import com.example.ui.theme.AdiEmeraldPrimary
import com.example.ui.theme.AdiOsTheme
import com.example.ui.theme.AdiVioletGlow
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.ListenerRegistration

/**
 * Full-screen incoming call screen shown over the lock screen via Full-Screen Intent
 * or directly when a call wakes the device.
 */
class IncomingCallActivity : ComponentActivity() {
    private var callListener: ListenerRegistration? = null
    private var callId: String = ""
    private var roomId: String = ""
    private var callerUid: String = ""
    private var isVideo: Boolean = false
    private var isGroup: Boolean = false
    private var callerNameState = mutableStateOf("مكالمة واردة")
    private var callerPhotoState = mutableStateOf("")
    private var roomTitleState = mutableStateOf("")
    private var actionTaken = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        configureLockScreenFlags()

        extractExtras(intent)
        if (callId.isBlank()) {
            finish()
            return
        }

        AdiCallRingtoneManager.start(this, callId)
        attachCallStatusObserver()

        val themeAccent = ConnectLocalStore(applicationContext).getSavedThemeAccent()
        setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                AdiOsTheme(accent = themeAccent) {
                    BackHandler { /* Require explicit Answer or Decline */ }
                    IncomingCallFullScreenContent(
                        callerName = callerNameState.value,
                        callerPhotoUrl = callerPhotoState.value,
                        roomTitle = roomTitleState.value,
                        isVideo = isVideo,
                        isGroup = isGroup,
                        onAnswer = { handleAnswer() },
                        onDecline = { handleDecline() }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractExtras(intent)
        attachCallStatusObserver()
    }

    private fun extractExtras(src: Intent?) {
        if (src == null) return
        callId = src.getStringExtra(ConnectNotificationHelper.EXTRA_CALL_ID).orEmpty().trim()
        roomId = src.getStringExtra(ConnectNotificationHelper.EXTRA_OPEN_CONNECT_ROOM_ID).orEmpty().trim()
        callerUid = src.getStringExtra(ConnectNotificationHelper.EXTRA_CALL_CALLER_UID).orEmpty().trim()
        val name = src.getStringExtra(ConnectNotificationHelper.EXTRA_CALL_CALLER_NAME).orEmpty().trim()
        val photo = src.getStringExtra(ConnectNotificationHelper.EXTRA_CALL_CALLER_PHOTO).orEmpty().trim()
        val title = src.getStringExtra(ConnectNotificationHelper.EXTRA_CALL_ROOM_TITLE).orEmpty().trim()
        isVideo = src.getBooleanExtra(ConnectNotificationHelper.EXTRA_CALL_IS_VIDEO, false)
        isGroup = src.getBooleanExtra(ConnectNotificationHelper.EXTRA_CALL_IS_GROUP, false)
        if (name.isNotBlank()) callerNameState.value = name
        if (photo.isNotBlank()) callerPhotoState.value = photo
        if (title.isNotBlank()) roomTitleState.value = title
    }

    private fun configureLockScreenFlags() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    private fun attachCallStatusObserver() {
        callListener?.remove()
        val dbId = AdiOneSignalManager.getLastDatabaseId(this)
        if (dbId.isBlank() || callId.isBlank()) return
        val db = runCatching { AdiFirebaseProvider.getFirestore(dbId) }.getOrNull() ?: return

        // Fetch caller profile photo if missing from push payload
        if (callerPhotoState.value.isBlank() && callerUid.isNotBlank()) {
            db.collection("connect_profiles").document(callerUid).get()
                .addOnSuccessListener { snap ->
                    val photo = snap.getString("photoUrl").orEmpty()
                    if (photo.isNotBlank()) callerPhotoState.value = photo
                    val name = snap.getString("displayName").orEmpty()
                    if (callerNameState.value == "مكالمة واردة" && name.isNotBlank()) {
                        callerNameState.value = name
                    }
                }
        }

        callListener = db.collection("connect_calls").document(callId)
            .addSnapshotListener { snap, error ->
                if (error != null || snap == null || !snap.exists()) return@addSnapshotListener
                val status = CallStatus.fromRaw(snap.getString("status"))
                val docPhoto = snap.getString("callerPhotoUrl").orEmpty()
                val docName = snap.getString("callerName").orEmpty()
                val docTitle = snap.getString("roomTitle").orEmpty()
                if (docPhoto.isNotBlank()) callerPhotoState.value = docPhoto
                if (docName.isNotBlank()) callerNameState.value = docName
                if (docTitle.isNotBlank()) roomTitleState.value = docTitle
                if (status != CallStatus.RINGING && !actionTaken) {
                    AdiCallRingtoneManager.stop(callId)
                    ConnectNotificationHelper.cancelCallNotification(this, callId)
                    finishAndRemoveTask()
                }
            }
    }

    private fun handleAnswer() {
        if (actionTaken) return
        actionTaken = true
        AdiCallRingtoneManager.stop(callId)
        ConnectNotificationHelper.cancelCallNotification(this, callId)

        val openMain = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(ConnectNotificationHelper.EXTRA_OPEN_CONNECT_ROOM_ID, roomId)
            putExtra(ConnectNotificationHelper.EXTRA_ANSWER_CALL_ID, callId)
            putExtra(ConnectNotificationHelper.EXTRA_CALL_IS_VIDEO, isVideo)
        }
        val km = getSystemService(KeyguardManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && km?.isKeyguardLocked == true) {
            km.requestDismissKeyguard(
                this,
                object : KeyguardManager.KeyguardDismissCallback() {
                    override fun onDismissSucceeded() {
                        startActivity(openMain)
                        finish()
                    }
                    override fun onDismissCancelled() {
                        startActivity(openMain)
                        finish()
                    }
                    override fun onDismissError() {
                        startActivity(openMain)
                        finish()
                    }
                }
            )
        } else {
            startActivity(openMain)
            finish()
        }
    }

    private fun handleDecline() {
        if (actionTaken) return
        actionTaken = true
        AdiCallRingtoneManager.stop(callId)
        ConnectNotificationHelper.cancelCallNotification(this, callId)
        val dbId = AdiOneSignalManager.getLastDatabaseId(this)
        if (dbId.isNotBlank() && callId.isNotBlank()) {
            val db = runCatching { AdiFirebaseProvider.getFirestore(dbId) }.getOrNull()
            db?.collection("connect_calls")?.document(callId)?.update(
                mapOf(
                    "status" to CallStatus.DECLINED.name,
                    "endedAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        }
        finishAndRemoveTask()
    }

    override fun onDestroy() {
        callListener?.remove()
        callListener = null
        if (!actionTaken) {
            // Keep ringing only if Activity was destroyed transiently; stop when explicitly finishing
            if (isFinishing) {
                AdiCallRingtoneManager.stop(callId)
            }
        }
        super.onDestroy()
    }

    companion object {
        fun buildIntent(
            context: Context,
            callId: String,
            roomId: String,
            callerUid: String,
            callerName: String,
            callerPhotoUrl: String,
            roomTitle: String,
            isVideo: Boolean,
            isGroup: Boolean
        ): Intent = Intent(context, IncomingCallActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(ConnectNotificationHelper.EXTRA_CALL_ID, callId)
            putExtra(ConnectNotificationHelper.EXTRA_OPEN_CONNECT_ROOM_ID, roomId)
            putExtra(ConnectNotificationHelper.EXTRA_CALL_CALLER_UID, callerUid)
            putExtra(ConnectNotificationHelper.EXTRA_CALL_CALLER_NAME, callerName)
            // Guard against TransactionTooLargeException on oversized inline data URIs
            if (callerPhotoUrl.length <= 12_000) {
                putExtra(ConnectNotificationHelper.EXTRA_CALL_CALLER_PHOTO, callerPhotoUrl)
            }
            putExtra(ConnectNotificationHelper.EXTRA_CALL_ROOM_TITLE, roomTitle)
            putExtra(ConnectNotificationHelper.EXTRA_CALL_IS_VIDEO, isVideo)
            putExtra(ConnectNotificationHelper.EXTRA_CALL_IS_GROUP, isGroup)
        }
    }
}

@Composable
private fun IncomingCallFullScreenContent(
    callerName: String,
    callerPhotoUrl: String,
    roomTitle: String,
    isVideo: Boolean,
    isGroup: Boolean,
    onAnswer: () -> Unit,
    onDecline: () -> Unit
) {
    val pulseTransition = rememberInfiniteTransition(label = "fs_call_pulse")
    val pulseScale by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.24f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "fs_call_scale"
    )
    val accent = if (isVideo) AdiVioletGlow else AdiEmeraldGlow
    val displayTitle = if (isGroup && roomTitle.isNotBlank()) roomTitle else callerName.ifBlank { "مستخدم ADI" }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF060812),
                        Color(0xFF0D1422),
                        Color(0xFF150C24)
                    )
                )
            )
            .safeDrawingPadding()
            .padding(24.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(Modifier.height(32.dp))
                AdiBadgePill(
                    text = when {
                        isGroup && isVideo -> "مكالمة فيديو جماعية واردة"
                        isGroup -> "مكالمة صوتية جماعية واردة"
                        isVideo -> "مكالمة فيديو واردة"
                        else -> "مكالمة صوتية واردة"
                    },
                    color = accent
                )
                Spacer(Modifier.height(14.dp))
                Text(
                    text = displayTitle,
                    style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (isGroup && callerName.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "بدأها $callerName",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.72f)
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "يرن الآن...",
                    style = MaterialTheme.typography.bodyMedium,
                    color = accent
                )
            }

            Box(contentAlignment = Alignment.Center) {
                Box(
                    modifier = Modifier
                        .size(188.dp)
                        .scale(pulseScale)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.14f))
                        .border(1.5.dp, accent.copy(alpha = 0.45f), CircleShape)
                )
                Box(
                    modifier = Modifier
                        .size(138.dp)
                        .clip(CircleShape)
                        .border(
                            width = 3.dp,
                            brush = Brush.linearGradient(listOf(AdiEmeraldGlow, AdiVioletGlow)),
                            shape = CircleShape
                        )
                        .padding(4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    ConnectAvatar(
                        displayName = displayTitle,
                        photoUrl = callerPhotoUrl,
                        size = 128.dp,
                        accent = accent
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 36.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    IconButton(
                        onClick = onDecline,
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.error)
                            .testTag("incoming_call_decline_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.CallEnd,
                            contentDescription = "رفض المكالمة",
                            tint = Color.White,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "رفض",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.error
                    )
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    IconButton(
                        onClick = onAnswer,
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.linearGradient(
                                    listOf(AdiEmeraldPrimary, AdiEmeraldGlow)
                                )
                            )
                            .testTag("incoming_call_answer_button")
                    ) {
                        Icon(
                            imageVector = if (isVideo) Icons.Default.Videocam else Icons.Default.Call,
                            contentDescription = if (isVideo) "الرد بمكالمة فيديو" else "الرد على المكالمة",
                            tint = Color.Black,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = if (isVideo) "رد فيديو" else "رد",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = AdiEmeraldGlow
                    )
                }
            }
        }
    }
}
