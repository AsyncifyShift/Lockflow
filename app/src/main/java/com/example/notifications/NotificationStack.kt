package com.example.notifications

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ClearAll
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.core.model.NotificationPrivacy
import com.example.core.theme.LockFlowTokens
import com.example.core.ui.FrostedGlassSurface
import com.example.core.ui.FrostedPillButton
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Compact notification count pill shown between the flashlight and camera shortcuts
 * (matches reference layout), expanding into the stacked/grouped notification drawer.
 */
@Composable
fun NotificationCountPill(
    count: Int,
    expanded: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (count <= 0) return
    val label = when {
        expanded -> "Hide"
        count == 1 -> "1 Notification"
        else -> "$count Notifications"
    }
    FrostedPillButton(
        text = label,
        leadingIcon = if (expanded) Icons.Rounded.Close else Icons.Rounded.Notifications,
        onClick = onClick,
        modifier = modifier,
        testTag = "notification_count_pill"
    )
}

/**
 * Stacked frosted notification cards grouped by app, newest on top.
 * Supports tap-to-open (unlock via keyguard), swipe-to-dismiss, long-press actions, and Clear All.
 */
@Composable
fun NotificationStack(
    notifications: List<LiveLockNotification>,
    privacy: NotificationPrivacy,
    mutedPackages: List<String>,
    expanded: Boolean,
    blurStrength: Float,
    onToggleExpanded: () -> Unit,
    onOpenNotification: (LiveLockNotification) -> Unit,
    onDismissNotification: (String) -> Unit,
    onClearAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    val visible = remember(notifications, privacy, mutedPackages) {
        if (privacy == NotificationPrivacy.HIDE_ALL) {
            emptyList()
        } else {
            notifications.filterNot { it.packageName in mutedPackages }
        }
    }

    if (visible.isEmpty()) return

    val grouped = remember(visible) {
        visible.groupBy { it.packageName }
            .entries
            .sortedByDescending { entry -> entry.value.maxOf { it.postTimeMillis } }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        AnimatedContent(
            targetState = expanded,
            transitionSpec = {
                (fadeIn() + expandVertically()).togetherWith(fadeOut() + shrinkVertically())
                    .using(
                        androidx.compose.animation.SizeTransform(clip = false) { _, _ ->
                            androidx.compose.animation.core.spring(
                                dampingRatio = 0.76f,
                                stiffness = androidx.compose.animation.core.Spring.StiffnessMediumLow
                            )
                        }
                    )
            },
            label = "notif_expand"
        ) { isExpanded ->
            if (!isExpanded) {
                // Collapsed stack preview: newest card on top with subtle depth peek underneath
                Box(modifier = Modifier.fillMaxWidth()) {
                    if (visible.size > 1) {
                        FrostedGlassSurface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp)
                                .offset(y = 10.dp),
                            shape = RoundedCornerShape(24.dp),
                            fillColor = LockFlowTokens.GlassFillDark.copy(alpha = 0.25f),
                            blurStrength = blurStrength,
                            shadowElevation = 4.dp
                        ) {
                            Spacer(modifier = Modifier.padding(24.dp))
                        }
                    }
                    NotificationCardItem(
                        item = visible.first(),
                        privacy = privacy,
                        blurStrength = blurStrength,
                        onOpen = { onOpenNotification(visible.first()) },
                        onDismiss = { onDismissNotification(visible.first().key) },
                        onClearAll = onClearAll,
                        badgeCount = if (visible.size > 1) visible.size else 0
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Notifications",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White
                        )
                        FrostedPillButton(
                            text = "Clear all",
                            leadingIcon = Icons.Rounded.ClearAll,
                            onClick = onClearAll,
                            testTag = "notifications_clear_all"
                        )
                    }
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 310.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        grouped.forEach { (_, items) ->
                            items(items, key = { it.key }) { item ->
                                NotificationCardItem(
                                    item = item,
                                    privacy = privacy,
                                    blurStrength = blurStrength,
                                    onOpen = { onOpenNotification(item) },
                                    onDismiss = { onDismissNotification(item.key) },
                                    onClearAll = onClearAll
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NotificationCardItem(
    item: LiveLockNotification,
    privacy: NotificationPrivacy,
    blurStrength: Float,
    onOpen: () -> Unit,
    onDismiss: () -> Unit,
    onClearAll: () -> Unit,
    badgeCount: Int = 0
) {
    var swipeOffsetX by remember { mutableFloatStateOf(0f) }
    var menuOpen by remember { mutableStateOf(false) }

    val hideBody = privacy == NotificationPrivacy.HIDE_CONTENT || item.isPrivate
    val timeLabel = remember(item.postTimeMillis) {
        SimpleDateFormat("h:mm", Locale.getDefault()).format(Date(item.postTimeMillis))
    }

    Box {
        FrostedGlassSurface(
            modifier = Modifier
                .fillMaxWidth()
                .offset { IntOffset(swipeOffsetX.roundToInt(), 0) }
                .pointerInput(item.key) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            if (abs(swipeOffsetX) > 180f) {
                                onDismiss()
                            } else {
                                swipeOffsetX = 0f
                            }
                        },
                        onDragCancel = { swipeOffsetX = 0f },
                        onHorizontalDrag = { _, delta -> swipeOffsetX += delta }
                    )
                }
                .combinedClickable(
                    onClick = onOpen,
                    onLongClick = { menuOpen = true }
                ),
            shape = RoundedCornerShape(24.dp),
            fillColor = LockFlowTokens.GlassFillStrong,
            blurStrength = blurStrength,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(LockFlowTokens.ElectricIce.copy(alpha = 0.2f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = item.appLabel.take(1).uppercase(),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = LockFlowTokens.ElectricIce
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = timeLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.68f)
                        )
                    }
                    if (hideBody) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.65f),
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = "Content hidden while locked",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White.copy(alpha = 0.72f)
                            )
                        }
                    } else if (item.text.isNotBlank()) {
                        Text(
                            text = item.text,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.82f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (badgeCount > 1) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.22f))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "+${badgeCount - 1}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White
                        )
                    }
                }
            }
        }

        DropdownMenu(
            expanded = menuOpen,
            onDismissRequest = { menuOpen = false }
        ) {
            item.actions.forEach { action ->
                DropdownMenuItem(
                    text = { Text(action.title) },
                    onClick = {
                        menuOpen = false
                        runCatching { action.pendingIntent.send() }
                    }
                )
            }
            DropdownMenuItem(
                text = { Text("Dismiss") },
                onClick = {
                    menuOpen = false
                    onDismiss()
                }
            )
            DropdownMenuItem(
                text = { Text("Clear all notifications") },
                onClick = {
                    menuOpen = false
                    onClearAll()
                }
            )
        }
    }
}
