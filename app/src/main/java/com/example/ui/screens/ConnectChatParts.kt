package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Forward
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.outlined.EmojiEmotions
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.core.ConnectSticker
import com.example.core.ConnectStickers
import com.example.core.ConnectVoiceRecorder
import com.example.core.RecordedVoiceClip
import com.example.core.RoomThemeConfig
import com.example.core.VoicePlaybackState
import com.example.data.ConnectMessage
import com.example.data.ConnectMessageType
import com.example.ui.theme.AdiEmeraldPrimary
import com.example.ui.theme.AdiEmeraldGlow
import com.example.ui.theme.AdiThemePurple
import com.example.ui.theme.AdiVioletGlow
import com.example.ui.theme.JetBrainsMonoFontFamily
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt

private val QuickEmojis = listOf(
    "😄", "❤️", "🔥", "👍", "😎", "👋", "👏", "🤝", "💯", "✨",
    "🎮", "👑", "😈", "🎉", "🙏", "😅", "🚀", "💪", "🫡", "💚", "💜"
)

private val WaveformHeights = listOf(
    0.35f, 0.65f, 0.45f, 0.9f, 0.55f, 0.8f, 0.4f, 1.0f, 0.7f, 0.5f,
    0.85f, 0.45f, 0.75f, 0.6f, 0.95f, 0.4f, 0.7f, 0.55f, 0.85f, 0.35f
)

@Composable
internal fun ConnectChatWallpaper(
    themeConfig: RoomThemeConfig,
    modifier: Modifier = Modifier
) {
    val previewWallpaper = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_connect_wallpaper)
    } else null
    val emerald = MaterialTheme.colorScheme.primary
    val violet = MaterialTheme.colorScheme.secondary
    val customFile = themeConfig.wallpaperPath?.let { path ->
        runCatching { File(path).takeIf { it.exists() } }.getOrNull()
    }
    val imageModel: Any = customFile ?: R.drawable.img_connect_wallpaper

    Box(modifier = modifier.fillMaxSize()) {
        AsyncImage(
            model = imageModel,
            contentDescription = null,
            placeholder = previewWallpaper,
            error = previewWallpaper,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Black.copy(alpha = (themeConfig.dimAlpha + 0.08f).coerceAtMost(0.92f)),
                            Color.Black.copy(alpha = themeConfig.dimAlpha),
                            Color.Black.copy(alpha = (themeConfig.dimAlpha + 0.12f).coerceAtMost(0.92f))
                        )
                    )
                )
        )
        // Show subtle ADI OS crown watermark only on default wallpaper
        if (customFile == null) {
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Canvas(modifier = Modifier.size(width = 110.dp, height = 56.dp)) {
                    val w = size.width
                    val h = size.height
                    val crown = Path().apply {
                        moveTo(w * 0.14f, h * 0.88f)
                        lineTo(w * 0.08f, h * 0.34f)
                        lineTo(w * 0.34f, h * 0.58f)
                        lineTo(w * 0.50f, h * 0.12f)
                        lineTo(w * 0.66f, h * 0.58f)
                        lineTo(w * 0.92f, h * 0.34f)
                        lineTo(w * 0.86f, h * 0.88f)
                        close()
                    }
                    drawPath(path = crown, color = emerald.copy(alpha = 0.09f))
                    drawPath(
                        path = crown,
                        brush = Brush.horizontalGradient(
                            listOf(emerald.copy(alpha = 0.18f), violet.copy(alpha = 0.16f))
                        ),
                        style = Stroke(width = 2.5f)
                    )
                }
                Spacer(modifier = Modifier.height(2.dp))
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Text(
                        text = "ADI",
                        style = MaterialTheme.typography.displayLarge.copy(
                            fontSize = 44.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 6.sp
                        ),
                        color = emerald.copy(alpha = 0.09f)
                    )
                    Text(
                        text = "OS",
                        style = MaterialTheme.typography.headlineLarge.copy(
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 8.sp
                        ),
                        color = violet.copy(alpha = 0.10f)
                    )
                }
            }
        }
    }
}

@Composable
internal fun GlowingConnectAvatar(
    displayName: String,
    photoUrl: String,
    size: Dp,
    ringColor: Color
) {
    Box(
        modifier = Modifier
            .size(size + 4.dp)
            .clip(CircleShape)
            .background(
                Brush.radialGradient(
                    colors = listOf(ringColor.copy(alpha = 0.38f), Color.Transparent)
                )
            )
            .border(1.5.dp, ringColor.copy(alpha = 0.9f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        ConnectAvatar(
            displayName = displayName,
            photoUrl = photoUrl,
            size = size,
            accent = ringColor
        )
    }
}

@Composable
internal fun ConnectChatHeader(
    roomTitle: String,
    roomPhoto: String,
    subtitle: String,
    isGroup: Boolean,
    isSelfChat: Boolean = false,
    isMuted: Boolean,
    peerOnline: Boolean = false,
    peerVerified: Boolean = false,
    onBack: () -> Unit,
    onStartCall: () -> Unit,
    onStartVideoCall: () -> Unit = {},
    onOpenSearch: () -> Unit,
    onManageGroup: () -> Unit,
    onOpenPeerProfile: (() -> Unit)? = null,
    onShareInvite: (() -> Unit)?,
    menuContent: @Composable () -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val ringAccent = if (isGroup || isSelfChat) primary else secondary

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.94f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("connect_chat_back")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "رجوع",
                        tint = primary
                    )
                }

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(
                            enabled = !isSelfChat && (isGroup || onOpenPeerProfile != null),
                            onClick = { if (isGroup) onManageGroup() else onOpenPeerProfile?.invoke() }
                        )
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (isSelfChat) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(primary.copy(alpha = 0.18f))
                                .border(1.5.dp, primary.copy(alpha = 0.85f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Bookmark,
                                contentDescription = "ملاحظاتي",
                                tint = primary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    } else {
                        GlowingConnectAvatar(
                            displayName = roomTitle,
                            photoUrl = roomPhoto,
                            size = 42.dp,
                            ringColor = ringAccent
                        )
                    }

                    Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(
                            text = roomTitle,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (!isGroup && !isSelfChat && peerVerified) {
                            com.example.ui.components.VerifiedBadge(
                                isVerified = true,
                                size = 16.dp
                            )
                        }
                        if (isMuted) {
                            Icon(
                                imageVector = Icons.Default.NotificationsOff,
                                contentDescription = "الإشعارات مكتومة",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (!isSelfChat) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (peerOnline) Color(0xFF22C55E)
                                        else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                    )
                            )
                        }
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                            color = if (peerOnline && !isSelfChat) Color(0xFF4ADE80) else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    }
                }

                if (!isSelfChat) {
                    IconButton(
                        onClick = onStartCall,
                        modifier = Modifier.testTag("connect_start_call_button")
                    ) {
                        Icon(Icons.Default.Call, contentDescription = "بدء مكالمة صوتية", tint = primary, modifier = Modifier.size(21.dp))
                    }

                    IconButton(
                        onClick = onStartVideoCall,
                        modifier = Modifier.testTag("connect_start_video_call_button")
                    ) {
                        Icon(Icons.Default.Videocam, contentDescription = "بدء مكالمة فيديو", tint = secondary, modifier = Modifier.size(22.dp))
                    }
                }

                menuContent()
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                primary.copy(alpha = 0.08f),
                                primary.copy(alpha = 0.68f),
                                secondary.copy(alpha = 0.45f),
                                primary.copy(alpha = 0.08f)
                            )
                        )
                    )
            )
        }
    }
}

@Composable
internal fun PinnedMessageBanner(
    text: String,
    pinnedBy: String,
    onDismiss: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val primary = MaterialTheme.colorScheme.primary
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(Color.Black.copy(alpha = 0.80f))
            .border(
                1.dp,
                Brush.horizontalGradient(
                    listOf(primary.copy(alpha = 0.72f), MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                ),
                RoundedCornerShape(18.dp)
            )
            .clickable(onClick = onClick)
            .padding(start = 12.dp, end = 4.dp, top = 7.dp, bottom = 7.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Default.PushPin,
                contentDescription = "رسالة مثبتة",
                tint = primary,
                modifier = Modifier.size(18.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (pinnedBy.isNotBlank()) "رسالة مثبتة · $pinnedBy" else "رسالة مثبتة:",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = primary
                )
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("connect_pinned_dismiss")
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "إخفاء أو إلغاء التثبيت",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun ConnectMessageBubble(
    msg: ConnectMessage,
    currentUserId: String,
    isMine: Boolean,
    isGroup: Boolean,
    timestampText: String,
    replySenderPhotoUrl: String = "",
    isSent: Boolean,
    isRead: Boolean,
    isHighlighted: Boolean = false,
    isSelectionMode: Boolean = false,
    isSelected: Boolean = false,
    playbackState: VoicePlaybackState,
    savedVideoPosMs: Int = 0,
    onToggleSelect: () -> Unit = {},
    onSwipeReply: () -> Unit = {},
    onToggleVoicePlay: () -> Unit,
    onCycleVoiceSpeed: () -> Unit = {},
    onOpenMedia: () -> Unit = {},
    onOpenMediaAtIndex: (Int) -> Unit = { onOpenMedia() },
    onDownloadMedia: () -> Unit = {},
    onToggleReaction: (String) -> Unit,
    onOpenReactionsDetail: () -> Unit,
    onJumpToReply: (String) -> Unit = {},
    onOpenSenderProfile: (() -> Unit)? = null,
    onLongClick: () -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val msgType = ConnectMessageType.fromRaw(msg.messageType)
    val senderAccent = if (abs(msg.senderId.hashCode()) % 2 == 0) primary else secondary
    val incomingRing = if (isGroup) senderAccent else secondary
    val density = LocalDensity.current
    val swipeThresholdPx = remember(density) { with(density) { 56.dp.toPx() } }
    val maxSwipePx = remember(density) { with(density) { 78.dp.toPx() } }
    var dragOffsetPx by remember(msg.id) { mutableFloatStateOf(0f) }

    // Force physical alignment: my sent messages strictly LEFT, received messages strictly RIGHT.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (isSelected) Modifier.background(primary.copy(alpha = 0.14f), RoundedCornerShape(12.dp))
                    else Modifier
                )
                .then(
                    if (!msg.deletedForEveryone && !isSelectionMode) {
                        Modifier.pointerInput(msg.id, isMine) {
                            detectHorizontalDragGestures(
                                onDragEnd = {
                                    if (abs(dragOffsetPx) >= swipeThresholdPx) {
                                        onSwipeReply()
                                    }
                                    dragOffsetPx = 0f
                                },
                                onDragCancel = { dragOffsetPx = 0f },
                                onHorizontalDrag = { _, dragAmount ->
                                    // Allow swiping inward for both sent (left->right) and received (right->left)
                                    val next = if (isMine) {
                                        (dragOffsetPx + dragAmount).coerceIn(0f, maxSwipePx)
                                    } else {
                                        (dragOffsetPx + dragAmount).coerceIn(-maxSwipePx, 0f)
                                    }
                                    dragOffsetPx = next
                                }
                            )
                        }
                    } else Modifier
                )
        ) {
            val bubbleMaxWidth = (maxWidth * 0.85f).coerceIn(248.dp, 360.dp)
            if (abs(dragOffsetPx) > 10f) {
                Box(
                    modifier = Modifier
                        .align(if (isMine) Alignment.CenterStart else Alignment.CenterEnd)
                        .padding(horizontal = 14.dp)
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(
                            if (abs(dragOffsetPx) >= swipeThresholdPx) primary.copy(alpha = 0.30f)
                            else Color.Black.copy(alpha = 0.45f)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Reply,
                        contentDescription = "سحب للرد",
                        tint = if (abs(dragOffsetPx) >= swipeThresholdPx) primary else Color.White.copy(alpha = 0.75f),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .offset { IntOffset(dragOffsetPx.roundToInt(), 0) },
                horizontalArrangement = if (isMine) Arrangement.Start else Arrangement.End,
                verticalAlignment = Alignment.Bottom
            ) {
                if (isSelectionMode) {
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .padding(end = 4.dp)
                            .clickable(onClick = onToggleSelect),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isSelected) Icons.Default.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                            contentDescription = if (isSelected) "محدد" else "تحديد",
                            tint = if (isSelected) primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                val violetAccent = AdiThemePurple
                val violetGlow = AdiVioletGlow
                val emeraldAccent = AdiEmeraldPrimary
                val emeraldGlow = AdiEmeraldGlow
                val hasReplyQuote = !msg.deletedForEveryone && msg.replyToText.isNotBlank()
                val isStandaloneVoice = !msg.deletedForEveryone &&
                    msgType == ConnectMessageType.VOICE &&
                    !hasReplyQuote

                // In LTR parent: bottomStart = physical left, bottomEnd = physical right
                val bubbleShape = when {
                    hasReplyQuote -> RoundedCornerShape(
                        topStart = 18.dp,
                        topEnd = 18.dp,
                        bottomStart = 18.dp,
                        bottomEnd = 4.dp
                    )
                    isStandaloneVoice -> RoundedCornerShape(
                        topStart = 18.dp,
                        topEnd = 18.dp,
                        bottomStart = if (isMine) 5.dp else 18.dp,
                        bottomEnd = if (isMine) 18.dp else 5.dp
                    )
                    else -> RoundedCornerShape(
                        topStart = 16.dp,
                        topEnd = 16.dp,
                        bottomStart = if (isMine) 4.dp else 16.dp,
                        bottomEnd = if (isMine) 16.dp else 4.dp
                    )
                }
                val bubbleBackground = when {
                    hasReplyQuote || isStandaloneVoice -> Brush.linearGradient(
                        colors = listOf(
                            Color(0xFF141122).copy(alpha = 0.96f),
                            Color(0xFF0C0A16).copy(alpha = 0.95f)
                        )
                    )
                    isMine -> Brush.linearGradient(
                        colors = listOf(
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.96f),
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.80f)
                        )
                    )
                    else -> Brush.linearGradient(
                        colors = listOf(
                            MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.96f),
                            MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.94f)
                        )
                    )
                }
                val bubbleBorder = when {
                    isSelected -> primary
                    isHighlighted -> Color(0xFFFFD54F)
                    hasReplyQuote || isStandaloneVoice -> violetAccent.copy(alpha = 0.92f)
                    isMine -> primary.copy(alpha = 0.85f)
                    else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)
                }
                val bubbleBorderWidth = when {
                    isHighlighted || isSelected -> 2.dp
                    hasReplyQuote || isStandaloneVoice -> 1.35.dp
                    else -> 1.dp
                }

                Box(
                    modifier = Modifier
                        .then(
                            if (hasReplyQuote || isStandaloneVoice) {
                                Modifier.shadow(
                                    elevation = 7.dp,
                                    shape = bubbleShape,
                                    ambientColor = violetAccent.copy(alpha = 0.65f),
                                    spotColor = violetAccent.copy(alpha = 0.65f)
                                )
                            } else Modifier
                        )
                        .widthIn(min = if (isStandaloneVoice) 224.dp else 74.dp, max = bubbleMaxWidth)
                        .then(
                            if (isStandaloneVoice) Modifier.heightIn(min = 50.dp) else Modifier
                        )
                        .clip(bubbleShape)
                        .background(bubbleBackground)
                        .border(bubbleBorderWidth, bubbleBorder, bubbleShape)
                        .combinedClickable(
                            onClick = {
                                if (isSelectionMode) {
                                    onToggleSelect()
                                } else if (msgType == ConnectMessageType.IMAGE || msgType == ConnectMessageType.VIDEO || msgType == ConnectMessageType.FILE) {
                                    onOpenMedia()
                                } else {
                                    // Single tap intentionally does nothing; long press opens the action menu.
                                }
                            },
                            onLongClick = {
                                if (isSelectionMode) onToggleSelect() else onLongClick()
                            }
                        )
                        .padding(
                            horizontal = when {
                                msgType == ConnectMessageType.IMAGE || msgType == ConnectMessageType.VIDEO -> 6.dp
                                isStandaloneVoice -> 10.dp
                                hasReplyQuote -> 8.dp
                                else -> 12.dp
                            },
                            vertical = when {
                                msgType == ConnectMessageType.IMAGE || msgType == ConnectMessageType.VIDEO -> 6.dp
                                isStandaloneVoice -> 2.dp
                                hasReplyQuote -> 5.dp
                                else -> 7.dp
                            }
                        )
                ) {
                    // Restore proper Arabic RTL reading direction inside each bubble
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                        Column(verticalArrangement = Arrangement.spacedBy(if (hasReplyQuote) 3.dp else 3.dp)) {
                            if (msg.forwarded && !msg.deletedForEveryone) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier.padding(bottom = 1.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Forward,
                                        contentDescription = null,
                                        tint = secondary.copy(alpha = 0.9f),
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text(
                                        text = "تم إعادة التوجيه",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 10.sp,
                                            fontStyle = androidx.compose.ui.text.font.FontStyle.Italic
                                        ),
                                        color = secondary.copy(alpha = 0.92f)
                                    )
                                }
                            }
                            if (!isMine && isGroup && msg.senderName.isNotBlank() && !isStandaloneVoice) {
                                Text(
                                    text = msg.senderName,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontSize = 10.sp),
                                    color = senderAccent,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.clickable(enabled = onOpenSenderProfile != null) { onOpenSenderProfile?.invoke() }
                                )
                            }

                            // Quoted Reply Box (compact): right = avatar + violet sender + light quote, left = violet vertical bar
                            if (hasReplyQuote) {
                                val quotedShape = RoundedCornerShape(10.dp)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(IntrinsicSize.Min)
                                        .clip(quotedShape)
                                        .background(Color(0xFF0A0812).copy(alpha = 0.88f))
                                        .border(1.dp, violetAccent.copy(alpha = 0.58f), quotedShape)
                                        .clickable(enabled = msg.replyToId.isNotBlank()) {
                                            onJumpToReply(msg.replyToId)
                                        }
                                        .padding(start = 6.dp, end = 5.dp, top = 4.dp, bottom = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    // Right side (start in RTL): Compact circular avatar + sender name (violet) + quoted text (light)
                                    GlowingConnectAvatar(
                                        displayName = msg.replyToSenderName.ifBlank { "مستخدم" },
                                        photoUrl = replySenderPhotoUrl,
                                        size = 24.dp,
                                        ringColor = violetAccent
                                    )
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(1.dp)
                                    ) {
                                        Text(
                                            text = msg.replyToSenderName.ifBlank { "رد على رسالة" },
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 10.5.sp,
                                                lineHeight = 12.sp
                                            ),
                                            color = violetGlow,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = msg.replyToText,
                                            style = MaterialTheme.typography.bodySmall.copy(
                                                fontSize = 10.5.sp,
                                                lineHeight = 13.5.sp
                                            ),
                                            color = Color(0xFFE9E6F7),
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    // Left side (end in RTL): Vertical violet accent bar
                                    Box(
                                        modifier = Modifier
                                            .width(3.dp)
                                            .fillMaxHeight()
                                            .clip(RoundedCornerShape(50.dp))
                                            .background(
                                                Brush.verticalGradient(
                                                    colors = listOf(violetGlow, violetAccent)
                                                )
                                            )
                                    )
                                }
                            }

                if (msg.deletedForEveryone) {
                    Text(
                        text = "تم حذف هذه الرسالة",
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontStyle = androidx.compose.ui.text.font.FontStyle.Italic
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f)
                    )
                } else when (msgType) {
                    ConnectMessageType.STICKER -> {
                        val sticker = ConnectStickers.byId(msg.stickerId)
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text(text = sticker?.emoji ?: "✨", fontSize = 40.sp)
                            Text(
                                text = sticker?.labelAr ?: msg.text,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = sticker?.let { Color(it.accentHex) } ?: primary
                            )
                        }
                    }
                    ConnectMessageType.IMAGE -> {
                        val albumUrls = remember(msg.id, msg.mediaUrl, msg.mediaUrls) { msg.allImageUrls() }
                        if (albumUrls.size > 1) {
                            ChatImageAlbumGrid(
                                imageUrls = albumUrls,
                                isSelectionMode = isSelectionMode,
                                onOpenAtIndex = onOpenMediaAtIndex,
                                onToggleSelect = onToggleSelect,
                                onLongClick = onLongClick
                            )
                        } else {
                            val thumbBmp = remember(msg.mediaThumbUrl) {
                                com.example.core.ConnectMediaHelper.decodeDataUriBitmap(msg.mediaThumbUrl)
                            }
                            val imageModel: Any? = albumUrls.firstOrNull() ?: thumbBmp
                            var loadFailed by remember(msg.id, imageModel) { mutableStateOf(false) }
                            Box(
                                modifier = Modifier
                                    .widthIn(min = 168.dp, max = 272.dp)
                                    .height(186.dp)
                                    .clip(RoundedCornerShape(11.dp))
                                    .background(Color.Black.copy(alpha = 0.55f))
                                    .combinedClickable(
                                        onClick = {
                                            if (isSelectionMode) onToggleSelect()
                                            else if (!loadFailed && imageModel != null) onOpenMediaAtIndex(0)
                                        },
                                        onLongClick = { if (isSelectionMode) onToggleSelect() else onLongClick() }
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                if (imageModel != null && !loadFailed) {
                                    AsyncImage(
                                        model = coil.request.ImageRequest.Builder(androidx.compose.ui.platform.LocalContext.current)
                                            .data(imageModel)
                                            .crossfade(true)
                                            .memoryCachePolicy(coil.request.CachePolicy.ENABLED)
                                            .diskCachePolicy(coil.request.CachePolicy.ENABLED)
                                            .build(),
                                        contentDescription = "صورة مرسلة",
                                        contentScale = ContentScale.Crop,
                                        onError = { loadFailed = true },
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                        modifier = Modifier.padding(10.dp)
                                    ) {
                                        Icon(Icons.Default.Image, contentDescription = "الصورة غير متاحة", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(28.dp))
                                        Text(
                                            text = "الصورة غير متاحة",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                    ConnectMessageType.VIDEO -> {
                        val thumbBmp = remember(msg.mediaThumbUrl) {
                            com.example.core.ConnectMediaHelper.decodeDataUriBitmap(msg.mediaThumbUrl)
                        }
                        val posterModel: Any? = thumbBmp ?: remember(msg.mediaUrl) {
                            com.example.core.CloudinaryUploader.deriveVideoPosterUrl(msg.mediaUrl).takeIf { it.isNotBlank() }
                        }
                        val isCloudUrl = msg.mediaUrl.startsWith("https://", ignoreCase = true)
                        val hasPlayableSource = isCloudUrl || msg.hasMediaData
                        Box(
                            modifier = Modifier
                                .widthIn(min = 176.dp, max = 256.dp)
                                .height(148.dp)
                                .clip(RoundedCornerShape(11.dp))
                                .background(Color.Black.copy(alpha = 0.65f))
                                .clickable(enabled = hasPlayableSource && !isSelectionMode, onClick = onOpenMedia),
                            contentAlignment = Alignment.Center
                        ) {
                            if (posterModel != null) {
                                AsyncImage(
                                    model = posterModel,
                                    contentDescription = "فيديو مرسل",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            if (hasPlayableSource) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.68f))
                                        .border(1.3.dp, primary, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = "تشغيل الفيديو", tint = Color.White, modifier = Modifier.size(26.dp))
                                }
                            } else {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = "الفيديو غير متاح", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(28.dp))
                                    Text(
                                        text = "الفيديو غير متاح",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            if (isCloudUrl && !isSelectionMode) {
                                IconButton(
                                    onClick = onDownloadMedia,
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(4.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.62f))
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Download,
                                        contentDescription = "تنزيل الفيديو",
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            if (savedVideoPosMs > 2000) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(6.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(primary.copy(alpha = 0.88f))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = "استئناف",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold),
                                        color = Color.Black
                                    )
                                }
                            }
                            if (msg.mediaDurationSec > 0 || msg.mediaSizeBytes > 0L) {
                                val sizeStr = com.example.core.ConnectMediaHelper.formatFileSize(msg.mediaSizeBytes)
                                val durStr = if (msg.mediaDurationSec > 0) ConnectVoiceRecorder.formatDuration(msg.mediaDurationSec) else "فيديو"
                                val badgeText = if (sizeStr.isNotBlank()) "$durStr · $sizeStr" else durStr
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .padding(6.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color.Black.copy(alpha = 0.74f))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                        Text(
                                            text = badgeText,
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontFamily = JetBrainsMonoFontFamily),
                                            color = Color.White
                                        )
                                    }
                                }
                            }
                        }
                    }
                    ConnectMessageType.FILE -> {
                        val isExternalLink = msg.mediaUrl.startsWith("https://", ignoreCase = true)
                        val typeLabel = com.example.core.ConnectMediaHelper.fileTypeBadge(msg.text, msg.mediaMimeType)
                        val sizeText = com.example.core.ConnectMediaHelper.formatFileSize(msg.mediaSizeBytes)
                        val subtitle = buildString {
                            append(typeLabel)
                            if (sizeText.isNotBlank()) {
                                append(" · ")
                                append(sizeText)
                            }
                        }
                        val accent = when (typeLabel) {
                            "PDF" -> Color(0xFFFF6B81)
                            "ZIP", "RAR", "7Z" -> secondary
                            "APK" -> Color(0xFF4ADE80)
                            "DOC", "DOCX", "TXT" -> Color(0xFF60A5FA)
                            else -> primary
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(min = 210.dp, max = 290.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color.Black.copy(alpha = 0.42f))
                                .border(1.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                                .clickable(enabled = isExternalLink || msg.hasMediaData, onClick = onOpenMedia)
                                .padding(horizontal = 10.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(accent.copy(alpha = 0.18f))
                                    .border(0.8.dp, accent.copy(alpha = 0.4f), RoundedCornerShape(10.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = typeLabel.take(4),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 10.sp
                                    ),
                                    color = accent,
                                    maxLines = 1
                                )
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = msg.text.ifBlank { "ملف مرفق" },
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                    Text(
                                        text = subtitle,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 10.sp
                                        ),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            IconButton(
                                onClick = onDownloadMedia,
                                enabled = !isSelectionMode
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Download,
                                    contentDescription = "تنزيل الملف",
                                    tint = accent,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                    ConnectMessageType.VOICE -> {
                        val voiceKey = "msg_${msg.id}"
                        val isActive = playbackState.activeKey == voiceKey
                        val isPlaying = isActive && playbackState.isPlaying
                        val progress = if (isActive && playbackState.durationMs > 0) {
                            (playbackState.positionMs.toFloat() / playbackState.durationMs.toFloat()).coerceIn(0f, 1f)
                        } else 0f
                        val shownSec = if (isActive && playbackState.positionMs > 0) {
                            playbackState.positionMs / 1000
                        } else msg.audioDurationSec

                        // Strict LTR order: ✓✓ + duration (00:57) + green/violet waveform + violet play circle with black triangle
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.heightIn(min = 46.dp)
                            ) {
                                if (isMine) {
                                    Icon(
                                        imageVector = if (isSent) Icons.Default.DoneAll else Icons.Default.Done,
                                        contentDescription = when {
                                            isRead -> "تمت القراءة"
                                            isSent -> "تم الإرسال والاستلام"
                                            else -> "جاري الإرسال"
                                        },
                                        tint = if (isRead) emeraldGlow else Color(0xFFB8B2CC),
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                                Text(
                                    text = ConnectVoiceRecorder.formatDuration(shownSec),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium
                                    ),
                                    color = Color(0xFFEAE6F8),
                                    maxLines = 1
                                )
                                Canvas(
                                    modifier = Modifier
                                        .width(118.dp)
                                        .height(22.dp)
                                ) {
                                    val barCount = WaveformHeights.size
                                    val step = size.width / barCount
                                    val barW = (step * 0.54f).coerceAtLeast(3f)
                                    WaveformHeights.forEachIndexed { idx, frac ->
                                        val ratio = idx.toFloat() / (barCount - 1).coerceAtLeast(1)
                                        val isPlayed = ratio <= progress && isActive
                                        val barH = (size.height * frac).coerceAtLeast(5f)
                                        val top = (size.height - barH) / 2f
                                        val baseTint = androidx.compose.ui.graphics.lerp(
                                            start = emeraldAccent,
                                            stop = violetAccent,
                                            fraction = ratio
                                        )
                                        val alpha = when {
                                            isPlayed -> 1.0f
                                            isPlaying -> 0.62f
                                            else -> 0.78f
                                        }
                                        drawRoundRect(
                                            color = baseTint.copy(alpha = alpha),
                                            topLeft = Offset(idx * step, top),
                                            size = Size(barW, barH),
                                            cornerRadius = CornerRadius(4f, 4f)
                                        )
                                    }
                                }
                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clickable(enabled = !isSelectionMode, onClick = onToggleVoicePlay),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .shadow(
                                                elevation = 4.dp,
                                                shape = CircleShape,
                                                ambientColor = violetAccent,
                                                spotColor = violetAccent
                                            )
                                            .clip(CircleShape)
                                            .background(violetAccent),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                            contentDescription = if (isPlaying) "إيقاف" else "تشغيل الرسالة الصوتية",
                                            tint = Color.Black,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                    else -> {
                        Text(
                            text = msg.text,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = if (hasReplyQuote) 12.5.sp else 13.sp,
                                lineHeight = if (hasReplyQuote) 16.5.sp else 18.sp
                            ),
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                }

                // Reactions row
                val activeReactions = msg.reactions.entries.filter { it.value.isNotEmpty() }
                if (!msg.deletedForEveryone && activeReactions.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(top = 2.dp)
                    ) {
                        activeReactions.forEach { (emoji, uids) ->
                            val reactedByMe = currentUserId in uids
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(50.dp))
                                    .background(
                                        if (reactedByMe) primary.copy(alpha = 0.24f)
                                        else Color.Black.copy(alpha = 0.45f)
                                    )
                                    .border(
                                        width = 1.dp,
                                        color = if (reactedByMe) primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                                        shape = RoundedCornerShape(50.dp)
                                    )
                                    .combinedClickable(
                                        onClick = { onToggleReaction(emoji) },
                                        onLongClick = onOpenReactionsDetail
                                    )
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Text(emoji, fontSize = 13.sp)
                                Text(
                                    text = "${uids.size}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    color = if (reactedByMe) primary else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }

                // Meta row: hidden on compact standalone voice note; on reply bubbles show "رد" violet arrow on right + 12h time & ✓✓ on left
                if (!isStandaloneVoice) {
                    if (hasReplyQuote) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 1.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable(enabled = !isSelectionMode, onClick = onSwipeReply)
                                    .padding(horizontal = 3.dp, vertical = 1.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Reply,
                                    contentDescription = "رد",
                                    tint = violetGlow,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = "رد",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 10.sp
                                    ),
                                    color = violetGlow
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                if (msg.edited) {
                                    Text(
                                        text = "معدّلة",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.5.sp),
                                        color = Color(0xFFB8B2CC)
                                    )
                                }
                                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                    Text(
                                        text = timestampText,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 9.5.sp
                                        ),
                                        color = Color(0xFFD0CBE3)
                                    )
                                }
                                if (isMine) {
                                    Icon(
                                        imageVector = if (isSent) Icons.Default.DoneAll else Icons.Default.Done,
                                        contentDescription = when {
                                            isRead -> "تمت القراءة"
                                            isSent -> "تم الإرسال والاستلام"
                                            else -> "جاري الإرسال"
                                        },
                                        tint = if (isRead) emeraldGlow else Color(0xFFB8B2CC),
                                        modifier = Modifier.size(12.dp)
                                    )
                                }
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.align(Alignment.End),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (msg.edited) {
                                Text(
                                    text = "معدّلة",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                                )
                            }
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Text(
                                    text = timestampText,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 9.5.sp
                                    ),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f)
                                )
                            }
                            if (isMine) {
                                Icon(
                                    imageVector = if (isSent) Icons.Default.DoneAll else Icons.Default.Done,
                                    contentDescription = when {
                                        isRead -> "تمت القراءة"
                                        isSent -> "تم الإرسال والاستلام"
                                        else -> "جاري الإرسال"
                                    },
                                    tint = if (isRead) primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                                    modifier = Modifier.size(12.dp)
                                )
                            }
                        }
                    }
                }
                    }
                }
                }
                if (!isMine) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable(enabled = onOpenSenderProfile != null) { onOpenSenderProfile?.invoke() }
                    ) {
                        GlowingConnectAvatar(
                            displayName = msg.senderName,
                            photoUrl = msg.senderPhotoUrl,
                            size = 26.dp,
                            ringColor = incomingRing
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun ConnectComposerBar(
    draft: String,
    showEmojiPicker: Boolean,
    replyTarget: ConnectMessage?,
    editTarget: ConnectMessage?,
    isRecording: Boolean,
    isRecordingLocked: Boolean = false,
    recordingSeconds: Int,
    previewClip: RecordedVoiceClip?,
    previewPlaying: Boolean,
    busy: Boolean,
    onDraftChange: (String) -> Unit,
    onToggleEmoji: () -> Unit,
    onSelectSticker: (ConnectSticker) -> Unit,
    onCancelReplyOrEdit: () -> Unit,
    onPickImage: () -> Unit = {},
    onPickVideo: () -> Unit = {},
    onPickFile: () -> Unit = {},
    onSendDirectLink: () -> Unit = {},
    onStartRecording: () -> Unit,
    onToggleLockRecording: () -> Unit = {},
    onStopRecording: () -> Unit,
    onCancelRecording: () -> Unit,
    onTogglePreviewPlay: () -> Unit,
    onDiscardPreview: () -> Unit,
    onSendPreview: () -> Unit,
    onSendText: () -> Unit
) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val canSend = draft.isNotBlank()
    var pickerTab by remember { mutableIntStateOf(0) } // 0 = emoji, 1 = stickers
    var showMediaMenu by remember { mutableStateOf(false) }

    Surface(
        color = Color.Black.copy(alpha = 0.92f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                Color.Transparent,
                                primary.copy(alpha = 0.45f),
                                secondary.copy(alpha = 0.35f),
                                Color.Transparent
                            )
                        )
                    )
            )

            // Reply or Edit context banner
            AnimatedVisibility(
                visible = replyTarget != null || editTarget != null,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                val isEditing = editTarget != null
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.95f))
                        .border(1.dp, (if (isEditing) secondary else primary).copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                        .padding(start = 10.dp, end = 2.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (isEditing) Icons.Default.Edit else Icons.AutoMirrored.Filled.Reply,
                        contentDescription = null,
                        tint = if (isEditing) secondary else primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isEditing) "تعديل الرسالة" else "الرد على ${replyTarget?.senderName.orEmpty()}",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = if (isEditing) secondary else primary
                        )
                        Text(
                            text = (editTarget?.text ?: replyTarget?.text).orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = onCancelReplyOrEdit) {
                        Icon(Icons.Default.Close, contentDescription = "إلغاء", modifier = Modifier.size(18.dp))
                    }
                }
            }

            // Emoji & Sticker picker
            AnimatedVisibility(
                visible = showEmojiPicker && !isRecording && previewClip == null,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = pickerTab == 0,
                            onClick = { pickerTab = 0 },
                            label = { Text("رموز تعبيرية") }
                        )
                        FilterChip(
                            selected = pickerTab == 1,
                            onClick = { pickerTab = 1 },
                            label = { Text("ملصقات ADI") }
                        )
                    }
                    if (pickerTab == 0) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            QuickEmojis.forEach { emoji ->
                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.72f))
                                        .clickable { onDraftChange((draft + emoji).take(2000)) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(text = emoji, fontSize = 20.sp)
                                }
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ConnectStickers.all.forEach { sticker ->
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.85f))
                                        .border(1.dp, Color(sticker.accentHex).copy(alpha = 0.55f), RoundedCornerShape(16.dp))
                                        .clickable { onSelectSticker(sticker) }
                                        .padding(horizontal = 12.dp, vertical = 8.dp)
                                ) {
                                    Text(sticker.emoji, fontSize = 28.sp)
                                    Text(
                                        sticker.labelAr,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(sticker.accentHex)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Main composer row (recording / preview / text+mic+send)
            when {
                isRecording -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        IconButton(onClick = onCancelRecording) {
                            Icon(Icons.Default.Delete, contentDescription = "إلغاء التسجيل", tint = MaterialTheme.colorScheme.error)
                        }
                        IconButton(
                            onClick = onToggleLockRecording,
                            modifier = Modifier.testTag("connect_lock_recording_button")
                        ) {
                            Icon(
                                imageVector = if (isRecordingLocked) Icons.Default.Lock else Icons.Default.LockOpen,
                                contentDescription = if (isRecordingLocked) "التسجيل مقفل" else "قفل التسجيل المستمر",
                                tint = if (isRecordingLocked) primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(24.dp))
                                .background(MaterialTheme.colorScheme.error.copy(alpha = 0.14f))
                                .border(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.65f), RoundedCornerShape(24.dp))
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.error)
                                )
                                Text(
                                    text = if (isRecordingLocked) "مقفل · تحدث بحرية" else "جاري التسجيل...",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    maxLines = 1
                                )
                            }
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Text(
                                    text = "${ConnectVoiceRecorder.formatDuration(recordingSeconds)} / ${ConnectVoiceRecorder.formatDuration(ConnectVoiceRecorder.MAX_DURATION_SEC)}",
                                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                        IconButton(
                            onClick = onStopRecording,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(primary)
                                .testTag("connect_stop_recording_button")
                        ) {
                            Icon(Icons.Default.Stop, contentDescription = "إيقاف ومعاينة", tint = Color.Black)
                        }
                    }
                }

                previewClip != null -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        IconButton(onClick = onDiscardPreview) {
                            Icon(Icons.Default.Delete, contentDescription = "حذف التسجيل", tint = MaterialTheme.colorScheme.error)
                        }
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(24.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                                .border(1.dp, secondary.copy(alpha = 0.72f), RoundedCornerShape(24.dp))
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            IconButton(onClick = onTogglePreviewPlay) {
                                Icon(
                                    imageVector = if (previewPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = if (previewPlaying) "إيقاف المعاينة" else "معاينة التسجيل",
                                    tint = secondary
                                )
                            }
                            Text(
                                text = "معاينة التسجيل (${ConnectVoiceRecorder.formatDuration(previewClip.durationSec)})",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        IconButton(
                            onClick = onSendPreview,
                            enabled = !busy,
                            modifier = Modifier
                                .size(48.dp)
                                .shadow(10.dp, CircleShape, ambientColor = primary, spotColor = primary)
                                .clip(CircleShape)
                                .background(primary)
                                .testTag("connect_send_voice_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "إرسال الصوتية", tint = Color.Black)
                        }
                    }
                }

                else -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box {
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .background(primary.copy(alpha = 0.14f))
                                    .border(1.2.dp, primary.copy(alpha = 0.65f), CircleShape)
                                    .clickable(enabled = !busy) { showMediaMenu = true }
                                    .testTag("connect_quick_media_button"),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.Add, contentDescription = "إرسال صورة أو فيديو", tint = primary, modifier = Modifier.size(22.dp))
                            }
                            DropdownMenu(
                                expanded = showMediaMenu,
                                onDismissRequest = { showMediaMenu = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("إرسال صورة") },
                                    leadingIcon = { Icon(Icons.Default.Image, null, tint = primary) },
                                    onClick = {
                                        showMediaMenu = false
                                        onPickImage()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("إرسال فيديو") },
                                    leadingIcon = { Icon(Icons.Default.Videocam, null, tint = secondary) },
                                    onClick = {
                                        showMediaMenu = false
                                        onPickVideo()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("إرسال ملف") },
                                    leadingIcon = { Icon(Icons.Default.Description, null, tint = primary) },
                                    onClick = {
                                        showMediaMenu = false
                                        onPickFile()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("بطاقة رابط تحميل مباشر") },
                                    leadingIcon = { Icon(Icons.Default.Link, null, tint = secondary) },
                                    onClick = {
                                        showMediaMenu = false
                                        onSendDirectLink()
                                    }
                                )
                            }
                        }

                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(26.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.90f))
                                .border(
                                    width = 1.dp,
                                    color = if (canSend || showEmojiPicker) primary.copy(alpha = 0.72f)
                                    else MaterialTheme.colorScheme.outline.copy(alpha = 0.7f),
                                    shape = RoundedCornerShape(26.dp)
                                )
                                .padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                if (draft.isEmpty()) {
                                    Text(
                                        text = if (editTarget != null) "عدّل الرسالة..." else "اكتب رسالتك...",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                                    )
                                }
                                BasicTextField(
                                    value = draft,
                                    onValueChange = { onDraftChange(it.take(2000)) },
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                                        color = MaterialTheme.colorScheme.onBackground
                                    ),
                                    cursorBrush = SolidColor(primary),
                                    maxLines = 4,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("connect_message_input")
                                )
                            }
                            IconButton(
                                onClick = onToggleEmoji,
                                modifier = Modifier.testTag("connect_emoji_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.EmojiEmotions,
                                    contentDescription = "الرموز والملصقات",
                                    tint = if (showEmojiPicker) primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        if (canSend || editTarget != null) {
                            IconButton(
                                onClick = onSendText,
                                enabled = canSend,
                                modifier = Modifier
                                    .size(48.dp)
                                    .then(
                                        if (canSend) Modifier.shadow(10.dp, CircleShape, ambientColor = primary, spotColor = primary)
                                        else Modifier
                                    )
                                    .clip(CircleShape)
                                    .background(
                                        if (canSend) Brush.linearGradient(listOf(primary, primary.copy(alpha = 0.85f)))
                                        else SolidColor(MaterialTheme.colorScheme.surfaceContainerHigh)
                                    )
                                    .testTag("connect_send_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Send,
                                    contentDescription = "إرسال",
                                    tint = if (canSend) MaterialTheme.colorScheme.onPrimary
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                        } else {
                            // Mic button: tap or long-press starts recording
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .shadow(8.dp, CircleShape, ambientColor = secondary, spotColor = secondary)
                                    .clip(CircleShape)
                                    .background(Brush.linearGradient(listOf(secondary, primary.copy(alpha = 0.85f))))
                                    .pointerInput(Unit) {
                                        detectTapGestures(
                                            onTap = { onStartRecording() },
                                            onLongPress = { onStartRecording() }
                                        )
                                    }
                                    .testTag("connect_mic_button"),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Mic,
                                    contentDescription = "تسجيل رسالة صوتية",
                                    tint = Color.Black,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
