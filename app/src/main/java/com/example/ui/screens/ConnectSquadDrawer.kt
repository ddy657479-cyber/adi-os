package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.rounded.DoubleArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ConnectFriend
import com.example.data.SQUAD_MAX_SLOTS
import com.example.data.SquadMember
import com.example.ui.theme.AdiThemePurple
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlin.math.roundToInt

/**
 * Inline collapsible Squad drawer placed INSIDE the screen layout (never an overlay).
 *
 * - Collapsed (hidden) by default so chats occupy full vertical height.
 * - Prominent handle tab anchored flush to the physical RIGHT edge of the screen.
 * - Drag LEFT (or tap handle) -> smoothly expands inline, pushing chats/messages downward.
 * - Drag RIGHT (or tap handle / system Back) -> smoothly collapses inline, returning space to chats.
 */
@Composable
fun InlineSwipeableSquadDrawer(
    members: List<SquadMember>,
    editable: Boolean,
    title: String = "السكواد الرباعي",
    friends: List<ConnectFriend> = emptyList(),
    busy: Boolean = false,
    hasSquadGroup: Boolean = false,
    squadGroupMemberCount: Int = 0,
    onCreateOrOpenSquadGroup: () -> Unit = {},
    onOpenMemberProfile: (String) -> Unit = {},
    onSaveSlot: (slotIndex: Int, name: String, photoUrl: String, emoji: String, memberUid: String, onDone: () -> Unit) -> Unit = { _, _, _, _, _, _ -> },
    onDeleteSlot: (slotIndex: Int, onDone: () -> Unit) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    var isOpen by remember { mutableStateOf(false) }
    var dragAccumPx by remember { mutableFloatStateOf(0f) }

    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val primary = MaterialTheme.colorScheme.primary
    val thresholdPx = remember(density) { with(density) { 36.dp.toPx() } }
    val maxFeedbackShiftPx = remember(density) { with(density) { 26.dp.toPx() } }

    val filledCount = remember(members) { members.count { it.name.isNotBlank() } }

    val arrowRotation by animateFloatAsState(
        targetValue = if (isOpen) 0f else 180f,
        animationSpec = spring(
            dampingRatio = 0.78f,
            stiffness = Spring.StiffnessMedium
        ),
        label = "inline_squad_arrow_rotation"
    )

    val handleShiftPx by animateFloatAsState(
        targetValue = dragAccumPx.coerceIn(-maxFeedbackShiftPx, maxFeedbackShiftPx * 0.6f),
        animationSpec = spring(
            dampingRatio = 0.72f,
            stiffness = Spring.StiffnessHigh
        ),
        label = "inline_squad_handle_shift"
    )

    BackHandler(enabled = isOpen) {
        isOpen = false
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clipToBounds()
            .animateContentSize(
                animationSpec = spring(
                    dampingRatio = 0.85f,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
            .testTag(if (editable) "inline_squad_drawer" else "inline_peer_squad_drawer")
    ) {
        // Right-edge physical handle row (always anchored to the physical RIGHT edge)
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val handleShape = RoundedCornerShape(topStart = 20.dp, bottomStart = 20.dp)
                val pillDragModifier = Modifier.pointerInput(isOpen, thresholdPx) {
                    detectHorizontalDragGestures(
                        onDragStart = { dragAccumPx = 0f },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            dragAccumPx += dragAmount
                        },
                        onDragCancel = { dragAccumPx = 0f },
                        onDragEnd = {
                            val total = dragAccumPx
                            dragAccumPx = 0f
                            val nextOpen = when {
                                !isOpen && total < -thresholdPx -> true
                                isOpen && total > thresholdPx -> false
                                else -> isOpen
                            }
                            if (nextOpen != isOpen) {
                                isOpen = nextOpen
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        }
                    )
                }

                // Visual cue text tucked left of the handle only when collapsed and user drags? No — sleek & minimal right-edge handle.
                Surface(
                    shape = handleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f),
                    tonalElevation = 4.dp,
                    shadowElevation = if (isOpen) 4.dp else 2.dp,
                    border = BorderStroke(
                        width = 1.dp,
                        brush = Brush.horizontalGradient(
                            listOf(
                                primary.copy(alpha = if (isOpen) 0.88f else 0.65f),
                                AdiThemePurple.copy(alpha = if (isOpen) 0.78f else 0.55f)
                            )
                        )
                    ),
                    modifier = Modifier
                        .offset { IntOffset(x = handleShiftPx.roundToInt(), y = 0) }
                        .height(48.dp)
                        .clip(handleShape)
                        .then(pillDragModifier)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {
                                isOpen = !isOpen
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        )
                        .testTag(if (editable) "squad_edge_handle" else "peer_squad_edge_handle")
                ) {
                    Row(
                        modifier = Modifier
                            .background(
                                Brush.horizontalGradient(
                                    listOf(
                                        primary.copy(alpha = 0.14f),
                                        Color.Transparent,
                                        AdiThemePurple.copy(alpha = 0.14f)
                                    )
                                )
                            )
                            .padding(start = 10.dp, end = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DoubleArrow,
                            contentDescription = if (isOpen) "اسحب لليمين لإغلاق السكواد" else "اسحب لليسار لفتح السكواد",
                            tint = primary,
                            modifier = Modifier
                                .size(24.dp)
                                .rotate(arrowRotation)
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(primary.copy(alpha = 0.16f))
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "$filledCount/$SQUAD_MAX_SLOTS",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp
                                ),
                                color = primary
                            )
                        }
                        if (isOpen) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            imageVector = Icons.Default.Groups,
                            contentDescription = if (isOpen) "إغلاق $title" else "فتح $title",
                            tint = primary,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }
        }

        // Inline collapsible Squad panel: pushes chats/messages smoothly downward when open
        AnimatedVisibility(
            visible = isOpen,
            enter = expandVertically(
                animationSpec = spring(
                    dampingRatio = 0.85f,
                    stiffness = Spring.StiffnessMediumLow
                ),
                expandFrom = Alignment.Top
            ) + slideInHorizontally(
                animationSpec = spring(
                    dampingRatio = 0.85f,
                    stiffness = Spring.StiffnessMediumLow
                ),
                initialOffsetX = { fullWidth -> fullWidth / 4 }
            ) + fadeIn(animationSpec = tween(220)),
            exit = shrinkVertically(
                animationSpec = spring(
                    dampingRatio = 0.9f,
                    stiffness = Spring.StiffnessMedium
                ),
                shrinkTowards = Alignment.Top
            ) + slideOutHorizontally(
                animationSpec = spring(
                    dampingRatio = 0.9f,
                    stiffness = Spring.StiffnessMedium
                ),
                targetOffsetX = { fullWidth -> fullWidth / 4 }
            ) + fadeOut(animationSpec = tween(160))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 6.dp)
                    .pointerInput(isOpen, thresholdPx) {
                        detectHorizontalDragGestures(
                            onDragStart = { dragAccumPx = 0f },
                            onHorizontalDrag = { change, dragAmount ->
                                change.consume()
                                dragAccumPx += dragAmount
                            },
                            onDragCancel = { dragAccumPx = 0f },
                            onDragEnd = {
                                val total = dragAccumPx
                                dragAccumPx = 0f
                                if (total > thresholdPx && isOpen) {
                                    isOpen = false
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                            }
                        )
                    }
                    .testTag(if (editable) "squad_drawer_panel" else "peer_squad_drawer_panel")
            ) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    ConnectSquadSection(
                        members = members,
                        editable = editable,
                        title = title,
                        friends = friends,
                        busy = busy,
                        hasSquadGroup = hasSquadGroup,
                        squadGroupMemberCount = squadGroupMemberCount,
                        onCreateOrOpenSquadGroup = onCreateOrOpenSquadGroup,
                        onOpenMemberProfile = onOpenMemberProfile,
                        onSaveSlot = onSaveSlot,
                        onDeleteSlot = onDeleteSlot
                    )
                }
            }
        }
        if (isOpen) {
            Spacer(modifier = Modifier.height(2.dp))
        }
    }
}
