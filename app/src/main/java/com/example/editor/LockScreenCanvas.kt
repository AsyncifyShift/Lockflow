package com.example.editor

import android.app.Activity
import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.DoNotDisturbOn
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FlashlightOff
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.clock.ClockRenderer
import com.example.clock.ClockSnapMath
import com.example.core.LockFlowUiState
import com.example.core.LockFlowViewModel
import com.example.core.model.ShortcutAction
import com.example.core.theme.LockFlowTokens
import com.example.core.ui.FrostedGlassSurface
import com.example.core.ui.FrostedPillButton
import com.example.core.ui.FrostedShortcutCircle
import com.example.depth.DepthStack
import com.example.depth.MaskBrushEditor
import com.example.music.AlbumArtworkHeroCard
import com.example.music.CompactMusicCard
import com.example.music.FullScreenMusicPlayer
import com.example.notifications.NotificationCountPill
import com.example.notifications.NotificationStack
import com.example.service.ShortcutExecutor
import com.example.widgets.WidgetsRow

@Composable
fun LockScreenCanvas(
    state: LockFlowUiState,
    viewModel: LockFlowViewModel,
    parallaxTilt: Offset,
    isRealLockActivity: Boolean,
    onUnlockSwipe: () -> Unit,
    onOpenSettings: () -> Unit = {},
    onOpenOnboarding: () -> Unit = {},
    onDoubleTapSleep: () -> Unit = {}
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val view = LocalView.current

    var showCustomizeSheet by remember { mutableStateOf(false) }
    var customizeInitialTab by remember { mutableStateOf(0) }
    var unlockDragY by remember { mutableFloatStateOf(0f) }
    var pageSwipeAccum by remember { mutableFloatStateOf(0f) }
    var snappedCenterLine by remember { mutableStateOf(false) }
    var snappedThirdLine by remember { mutableStateOf<Float?>(null) }

    val page = state.activePage

    if (state.showBrushEditor && state.wallpaperBitmap != null) {
        MaskBrushEditor(
            wallpaperBitmap = state.wallpaperBitmap,
            initialCutout = state.depthState.cutoutBitmap,
            wallpaperConfig = page.wallpaper,
            onSaveCutout = { viewModel.saveEditedCutout(it) },
            onCancel = { viewModel.closeBrushEditor() }
        )
        return
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(LockFlowTokens.Obsidian)
            .graphicsLayer {
                translationY = if (!state.isEditMode) unlockDragY else 0f
                alpha = if (!state.isEditMode) (1f - (-unlockDragY / 700f)).coerceIn(0.25f, 1f) else 1f
            }
            .then(
                if (state.isEditMode) {
                    Modifier
                        .pointerInput(Unit) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                viewModel.updateWallpaperConfig { wp ->
                                    wp.copy(
                                        scale = (wp.scale * zoom).coerceIn(1f, 3.6f),
                                        offsetX = wp.offsetX + pan.x,
                                        offsetY = wp.offsetY + pan.y
                                    )
                                }
                            }
                        }
                        .pointerInput(state.pages.size, state.activePageIndex) {
                            detectHorizontalDragGestures(
                                onDragEnd = {
                                    if (pageSwipeAccum < -140f && state.activePageIndex < state.pages.lastIndex) {
                                        viewModel.selectPage(state.activePageIndex + 1)
                                    } else if (pageSwipeAccum > 140f && state.activePageIndex > 0) {
                                        viewModel.selectPage(state.activePageIndex - 1)
                                    }
                                    pageSwipeAccum = 0f
                                },
                                onDragCancel = { pageSwipeAccum = 0f },
                                onHorizontalDrag = { _, drag -> pageSwipeAccum += drag }
                            )
                        }
                } else {
                    Modifier
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onLongPress = {
                                    view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                    viewModel.enterEditMode()
                                },
                                onDoubleTap = {
                                    if (state.settings.doubleTapToSleep) onDoubleTapSleep()
                                }
                            )
                        }
                        .pointerInput(Unit) {
                            detectVerticalDragGestures(
                                onDragEnd = {
                                    if (unlockDragY < -190f) {
                                        onUnlockSwipe()
                                    }
                                    unlockDragY = 0f
                                },
                                onDragCancel = { unlockDragY = 0f },
                                onVerticalDrag = { _, drag ->
                                    val next = unlockDragY + drag
                                    if (next <= 0f) unlockDragY = next
                                }
                            )
                        }
                }
            )
    ) {
        // ─── 3-LAYER DEPTH STACK (Wallpaper → Clock/Widgets → Subject Cutout) ───
        DepthStack(
            page = page,
            wallpaperBitmap = state.wallpaperBitmap,
            cutoutBitmap = state.depthState.cutoutBitmap,
            depthEffective = state.depthEffective,
            showSubjectMaskOverlay = state.depthState.showMaskOverlay,
            parallaxTilt = parallaxTilt,
            reduceEffects = state.settings.reduceEffects,
            onClockBoundsChanged = { l, t, r, b, cw, ch ->
                viewModel.onClockBoundsChanged(l, t, r, b, cw, ch)
            }
        ) { clockModifier ->
            ClockRenderer(
                config = page.clock,
                currentTimeMillis = state.currentTimeMillis,
                autoPaletteColor = state.palette?.lightAccentColor,
                weatherSummary = state.widgetSnapshot.weatherSummaryLine,
                isEditMode = state.isEditMode,
                isSelected = showCustomizeSheet && customizeInitialTab == 0,
                modifier = clockModifier
                    .then(
                        if (state.isEditMode) {
                            Modifier
                                .pointerInput(Unit) {
                                    detectTapGestures(
                                        onTap = {
                                            customizeInitialTab = 0
                                            showCustomizeSheet = true
                                        }
                                    )
                                }
                                .pointerInput(Unit) {
                                    detectVerticalDragGestures(
                                        onDragEnd = {
                                            snappedCenterLine = false
                                            snappedThirdLine = null
                                        },
                                        onDragCancel = {
                                            snappedCenterLine = false
                                            snappedThirdLine = null
                                        },
                                        onVerticalDrag = { change, drag ->
                                            change.consume()
                                            val rawY = page.clock.offsetYFraction + drag / 1400f
                                            val snapped = ClockSnapMath.snapOffset(page.clock.offsetXFraction, rawY)
                                            snappedCenterLine = snapped.snappedVerticalCenter
                                            snappedThirdLine = snapped.snappedHorizontalThird
                                            viewModel.updateClockConfig {
                                                it.copy(
                                                    offsetXFraction = snapped.offsetXFraction,
                                                    offsetYFraction = snapped.offsetYFraction
                                                )
                                            }
                                        }
                                    )
                                }
                        } else Modifier
                    ),
                widgetsContent = {
                    WidgetsRow(
                        widgets = page.widgets,
                        snapshot = state.widgetSnapshot,
                        nowPlayingTitle = if (state.nowPlaying.isActive) state.nowPlaying.title else null,
                        isEditMode = state.isEditMode,
                        tintColor = Color.White,
                        onEditWidgetsClick = {
                            customizeInitialTab = 3
                            showCustomizeSheet = true
                        }
                    )
                }
            )
        }

        // ─── SNAP GUIDES (Edit Mode) ───
        if (state.isEditMode && (snappedCenterLine || snappedThirdLine != null)) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                if (snappedCenterLine) {
                    drawLine(
                        color = LockFlowTokens.SnapGuideColor,
                        start = Offset(size.width / 2f, 0f),
                        end = Offset(size.width / 2f, size.height),
                        strokeWidth = 2.5f
                    )
                }
                snappedThirdLine?.let { frac ->
                    val y = size.height * (0.5f + frac)
                    drawLine(
                        color = LockFlowTokens.SnapGuideColor,
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = 2.5f
                    )
                }
            }
        }

        // ─── ABOVE LAYER 3: TOP CONTROLS, ALBUM ART HERO, MUSIC, NOTIFICATIONS, SHORTCUTS ───
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top bar
            if (state.isEditMode) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FrostedPillButton(
                            text = "Cancel",
                            onClick = { viewModel.cancelEditMode() },
                            testTag = "edit_cancel_button"
                        )
                        FrostedPillButton(
                            text = "Customize",
                            leadingIcon = Icons.Rounded.AutoAwesome,
                            onClick = {
                                customizeInitialTab = 0
                                showCustomizeSheet = true
                            },
                            testTag = "edit_customize_button"
                        )
                        FrostedPillButton(
                            text = "Done",
                            emphasized = true,
                            onClick = { viewModel.commitEditMode() },
                            testTag = "edit_done_button"
                        )
                    }

                    // Depth tools strip in edit mode
                    if (state.depthState.isSegmenting) {
                        FrostedGlassSurface(
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier.padding(top = 4.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(14.dp),
                                    strokeWidth = 2.dp,
                                    color = LockFlowTokens.ElectricIce
                                )
                                Text(
                                    "Detecting subject…",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White
                                )
                            }
                        }
                    } else if (page.depth.enabled && !state.depthState.hasSubject) {
                        StatusChip(
                            icon = Icons.Rounded.Warning,
                            text = "No clear subject — using overlay clock",
                            color = LockFlowTokens.WarmAmber
                        )
                    } else if (state.depthEffective && state.depthState.overlapRatio < 0.03f) {
                        StatusChip(
                            icon = Icons.Rounded.Layers,
                            text = "Move the clock so part of it is behind the subject",
                            color = LockFlowTokens.ElectricIce
                        )
                    }
                }
            } else if (!isRealLockActivity) {
                // Unobtrusive floating studio controls in MainActivity preview
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (state.settings.safeMode) {
                        StatusChip(
                            icon = Icons.Rounded.Security,
                            text = "Safe Mode Active",
                            color = LockFlowTokens.WarmAmber
                        )
                    } else {
                        FrostedPillButton(
                            text = "LockFlow",
                            leadingIcon = Icons.Rounded.Layers,
                            onClick = { viewModel.enterEditMode() },
                            testTag = "studio_edit_trigger"
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        IconButton(
                            onClick = { viewModel.enterEditMode() },
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color(0x450F172A))
                                .testTag("action_edit_icon")
                        ) {
                            Icon(Icons.Rounded.Edit, contentDescription = "Customize lock screen", tint = Color.White)
                        }
                        IconButton(
                            onClick = onOpenOnboarding,
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color(0x450F172A))
                                .testTag("action_setup_icon")
                        ) {
                            Icon(Icons.Rounded.Security, contentDescription = "Permissions setup", tint = Color.White)
                        }
                        IconButton(
                            onClick = onOpenSettings,
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color(0x450F172A))
                                .testTag("action_settings_icon")
                        ) {
                            Icon(Icons.Rounded.Settings, contentDescription = "Settings", tint = Color.White)
                        }
                    }
                }
            } else {
                Spacer(modifier = Modifier.height(4.dp))
            }

            // Middle-to-bottom interactive stack
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Album art hero card (when Album-Art mode active — disables depth automatically!)
                if (!state.isEditMode && state.isAlbumArtModeActive && !state.notificationsExpanded) {
                    AlbumArtworkHeroCard(
                        mediaState = state.nowPlaying,
                        onClick = { viewModel.openFullMusicPlayer() }
                    )
                }

                // Stacked Notifications (hidden in edit mode)
                if (!state.isEditMode && state.notifications.isNotEmpty()) {
                    NotificationStack(
                        notifications = state.notifications,
                        privacy = state.settings.privacy,
                        mutedPackages = state.settings.mutedPackages,
                        expanded = state.notificationsExpanded,
                        blurStrength = state.settings.blurStrength,
                        onToggleExpanded = { viewModel.toggleNotificationsExpanded() },
                        onOpenNotification = { notif ->
                            val intent = notif.contentIntent
                            if (intent != null) {
                                runCatching { intent.send() }
                            }
                            onUnlockSwipe()
                        },
                        onDismissNotification = { viewModel.dismissNotification(it) },
                        onClearAll = { viewModel.clearAllNotifications() }
                    )
                }

                // Music Card (shown when playing/paused OR previewed in album-art page)
                if (!state.isEditMode && (state.nowPlaying.isActive || page.preferAlbumArtMode)) {
                    CompactMusicCard(
                        mediaState = state.nowPlaying,
                        blurStrength = state.settings.blurStrength,
                        onTogglePlayPause = { viewModel.togglePlayPause() },
                        onPrevious = { viewModel.skipPrevious() },
                        onNext = { viewModel.skipNext() },
                        onSeek = { viewModel.seekTo(it) },
                        onOutputClick = { viewModel.openOutputSwitcher() },
                        onOpenFullPlayer = { viewModel.openFullMusicPlayer() }
                    )
                }

                // Edit Mode Quick Depth Toolbar + Style Name + Page Dots
                if (state.isEditMode) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FrostedPillButton(
                            text = if (state.depthState.showMaskOverlay) "Mask On" else "Mask",
                            leadingIcon = Icons.Rounded.Visibility,
                            emphasized = state.depthState.showMaskOverlay,
                            onClick = { viewModel.toggleShowMaskOverlay() },
                            testTag = "edit_toggle_mask"
                        )
                        FrostedPillButton(
                            text = "Brush",
                            leadingIcon = Icons.Rounded.Brush,
                            onClick = { viewModel.openBrushEditor() },
                            testTag = "edit_open_brush"
                        )
                        FrostedPillButton(
                            text = "Re-detect",
                            leadingIcon = Icons.Rounded.Refresh,
                            onClick = { viewModel.redetectSubject() },
                            testTag = "edit_redetect"
                        )
                    }

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = page.name,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            state.pages.forEachIndexed { idx, _ ->
                                val active = idx == state.activePageIndex
                                Box(
                                    modifier = Modifier
                                        .size(if (active) 9.dp else 6.dp)
                                        .clip(CircleShape)
                                        .background(if (active) Color.White else Color.White.copy(alpha = 0.4f))
                                        .clickable { viewModel.selectPage(idx) }
                                )
                            }
                        }
                    }
                }

                // Bottom Corner Shortcuts + Center Notification Pill
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (page.leftShortcut != ShortcutAction.NONE) {
                        FrostedShortcutCircle(
                            icon = shortcutIcon(page.leftShortcut, state.torchOn),
                            contentDescription = page.leftShortcut.displayName,
                            active = page.leftShortcut == ShortcutAction.FLASHLIGHT && state.torchOn,
                            onClick = {
                                ShortcutExecutor.executeAction(
                                    activity = activity,
                                    context = context,
                                    action = page.leftShortcut,
                                    torchOn = state.torchOn,
                                    onTorchChanged = { viewModel.setTorchState(it) }
                                )
                            },
                            testTag = "shortcut_left"
                        )
                    } else {
                        Spacer(modifier = Modifier.size(56.dp))
                    }

                    if (!state.isEditMode && state.notifications.isNotEmpty()) {
                        NotificationCountPill(
                            count = state.notifications.size,
                            expanded = state.notificationsExpanded,
                            onClick = { viewModel.toggleNotificationsExpanded() }
                        )
                    } else if (!state.isEditMode) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(
                                modifier = Modifier
                                    .width(44.dp)
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(99.dp))
                                    .background(Color.White.copy(alpha = 0.55f))
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Long-press to customize",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.65f)
                            )
                        }
                    }

                    if (page.rightShortcut != ShortcutAction.NONE) {
                        FrostedShortcutCircle(
                            icon = shortcutIcon(page.rightShortcut, state.torchOn),
                            contentDescription = page.rightShortcut.displayName,
                            active = page.rightShortcut == ShortcutAction.FLASHLIGHT && state.torchOn,
                            onClick = {
                                ShortcutExecutor.executeAction(
                                    activity = activity,
                                    context = context,
                                    action = page.rightShortcut,
                                    torchOn = state.torchOn,
                                    onTorchChanged = { viewModel.setTorchState(it) }
                                )
                            },
                            testTag = "shortcut_right"
                        )
                    } else {
                        Spacer(modifier = Modifier.size(56.dp))
                    }
                }
            }
        }

        // Full-Screen Music Player Overlay
        AnimatedVisibility(
            visible = state.showFullMusicPlayer,
            enter = fadeIn() + slideInVertically { it / 2 },
            exit = fadeOut() + slideOutVertically { it / 2 }
        ) {
            FullScreenMusicPlayer(
                mediaState = state.nowPlaying,
                onTogglePlayPause = { viewModel.togglePlayPause() },
                onPrevious = { viewModel.skipPrevious() },
                onNext = { viewModel.skipNext() },
                onSeek = { viewModel.seekTo(it) },
                onVolumeChange = { viewModel.setVolume(it) },
                onOutputClick = { viewModel.openOutputSwitcher() },
                onClose = { viewModel.closeFullMusicPlayer() }
            )
        }

        // Customization Bottom Sheet
        if (showCustomizeSheet) {
            CustomizeBottomSheet(
                state = state,
                viewModel = viewModel,
                initialTab = customizeInitialTab,
                onDismiss = { showCustomizeSheet = false }
            )
        }
    }
}

@Composable
private fun StatusChip(
    icon: ImageVector,
    text: String,
    color: Color
) {
    FrostedGlassSurface(
        shape = RoundedCornerShape(999.dp),
        tintOverlay = color
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(16.dp))
            Text(text, style = MaterialTheme.typography.labelMedium, color = Color.White)
        }
    }
}

private fun shortcutIcon(action: ShortcutAction, torchOn: Boolean): ImageVector = when (action) {
    ShortcutAction.FLASHLIGHT -> if (torchOn) Icons.Rounded.FlashlightOn else Icons.Rounded.FlashlightOff
    ShortcutAction.CAMERA -> Icons.Rounded.CameraAlt
    ShortcutAction.DO_NOT_DISTURB -> Icons.Rounded.DoNotDisturbOn
    ShortcutAction.CALCULATOR -> Icons.Rounded.Calculate
    ShortcutAction.NONE -> Icons.Rounded.CameraAlt
}
