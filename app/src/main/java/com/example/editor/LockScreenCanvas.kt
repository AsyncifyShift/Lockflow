package com.example.editor

import android.app.Activity
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.DoNotDisturbOn
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Emergency
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.FlashlightOff
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.clock.ClockRenderer
import com.example.clock.ClockSnapMath
import com.example.core.LockFlowUiState
import com.example.core.LockFlowViewModel
import com.example.core.model.LockMode
import com.example.core.model.ShortcutAction
import com.example.core.security.AppLockSecurity
import com.example.core.theme.LockFlowTokens
import androidx.compose.runtime.CompositionLocalProvider
import com.example.core.ui.FrostedGlassSurface
import com.example.core.ui.FrostedPillButton
import com.example.core.ui.FrostedShortcutCircle
import com.example.core.ui.LocalParallaxTilt
import com.example.core.ui.LocalReduceEffects
import com.example.depth.DepthStack
import com.example.depth.MaskBrushEditor
import com.example.music.AlbumArtworkHeroCard
import com.example.music.ExpandableMusicSlot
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
    onUnlockSwipeStart: () -> Unit = {},
    onCancelUnlock: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onOpenOnboarding: () -> Unit = {},
    onDoubleTapSleep: () -> Unit = {},
    onEmergencyClick: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val view = LocalView.current

    var showCustomizeSheet by remember { mutableStateOf(false) }
    var customizeInitialTab by remember { mutableStateOf(0) }
    var unlockDragY by remember { mutableFloatStateOf(0f) }
    var unlockSwipeTriggered by remember { mutableStateOf(false) }
    var pageSwipeAccum by remember { mutableFloatStateOf(0f) }
    var snappedCenterLine by remember { mutableStateOf(false) }
    var snappedThirdLine by remember { mutableStateOf<Float?>(null) }

    var showAppGateDialog by remember { mutableStateOf(false) }
    var pendingGatedAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    val page = state.activePage
    val isReplaceGated = state.settings.lockMode == LockMode.REPLACE &&
        !state.settings.replacePinHash.isNullOrBlank() &&
        !state.replaceContentUnlocked &&
        !state.isEditMode

    fun runWithOptionalReplaceGate(action: () -> Unit) {
        if (!isReplaceGated) {
            action()
        } else if (state.settings.replaceBiometricEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val prompt = BiometricPrompt.Builder(context)
                .setTitle("Unlock LockFlow content")
                .setSubtitle("App-level gate only — NOT device security")
                .setNegativeButton("Use PIN", context.mainExecutor) { _, _ ->
                    pendingGatedAction = action
                    showAppGateDialog = true
                }
                .build()
            runCatching {
                prompt.authenticate(
                    CancellationSignal(),
                    context.mainExecutor,
                    object : BiometricPrompt.AuthenticationCallback() {
                        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
                            viewModel.markReplaceContentUnlocked()
                            action()
                        }

                        override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                            pendingGatedAction = action
                            showAppGateDialog = true
                        }
                    }
                )
            }.onFailure {
                pendingGatedAction = action
                showAppGateDialog = true
            }
        } else {
            pendingGatedAction = action
            showAppGateDialog = true
        }
    }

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

    CompositionLocalProvider(
        LocalParallaxTilt provides parallaxTilt,
        LocalReduceEffects provides state.settings.reduceEffects
    ) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(LockFlowTokens.Obsidian)
            .graphicsLayer {
                translationY = if (!state.isEditMode && !state.showCosmeticPasscode) unlockDragY else 0f
                alpha = if (!state.isEditMode && !state.showCosmeticPasscode) (1f - (-unlockDragY / 700f)).coerceIn(0.25f, 1f) else 1f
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
                                onTap = {
                                    if (state.musicExpanded) viewModel.collapseMusicPill()
                                },
                                onLongPress = {
                                    view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                    viewModel.enterEditMode()
                                },
                                onDoubleTap = {
                                    if (state.settings.doubleTapToSleep) onDoubleTapSleep()
                                }
                            )
                        }
                        .pointerInput(isRealLockActivity, state.settings.lockMode) {
                            detectVerticalDragGestures(
                                onDragEnd = {
                                    if (unlockDragY < -160f) {
                                        if (isRealLockActivity && state.settings.lockMode != LockMode.REPLACE) {
                                            // Show cosmetic passcode immediately & finish parallel requestDismissKeyguard
                                            viewModel.openCosmeticPasscode()
                                            if (!unlockSwipeTriggered) {
                                                unlockSwipeTriggered = true
                                                onUnlockSwipeStart()
                                            }
                                            onUnlockSwipe()
                                        } else {
                                            onUnlockSwipe()
                                        }
                                    }
                                    unlockDragY = 0f
                                    unlockSwipeTriggered = false
                                },
                                onDragCancel = {
                                    unlockDragY = 0f
                                    unlockSwipeTriggered = false
                                },
                                onVerticalDrag = { _, drag ->
                                    val next = unlockDragY + drag
                                    if (next <= 0f) {
                                        unlockDragY = next
                                        // Start keyguard preparation IMMEDIATELY on swipe-up crossing threshold
                                        if (!unlockSwipeTriggered && next < -64f && isRealLockActivity) {
                                            unlockSwipeTriggered = true
                                            viewModel.openCosmeticPasscode()
                                            onUnlockSwipeStart()
                                        }
                                    }
                                }
                            )
                        }
                }
            )
    ) {
        // Zero-flash underlay from pre-rendered minute composite bitmap
        val pre = state.preRenderedComposite
        if (state.wallpaperBitmap == null && pre != null && !pre.isRecycled) {
            Image(
                bitmap = pre.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }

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
                            text = state.settings.lockMode.displayName,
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
                // Real lock activity / overlay top strip: show Emergency pill if enabled
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (state.settings.showEmergencyShortcut && state.settings.lockMode != LockMode.REPLACE) {
                        FrostedPillButton(
                            text = "Emergency",
                            leadingIcon = Icons.Rounded.Emergency,
                            onClick = {
                                if (onEmergencyClick != null) {
                                    onEmergencyClick()
                                } else {
                                    ShortcutExecutor.openEmergencyDialer(activity, context)
                                }
                            },
                            testTag = "emergency_call_button"
                        )
                    }
                }
            }

            // Middle-to-bottom interactive stack
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (!state.isEditMode && isReplaceGated) {
                    FrostedPillButton(
                        text = "Unlock app content",
                        leadingIcon = if (state.settings.replaceBiometricEnabled) {
                            Icons.Rounded.Fingerprint
                        } else {
                            Icons.Rounded.Lock
                        },
                        onClick = { runWithOptionalReplaceGate { } },
                        testTag = "replace_gate_unlock_button"
                    )
                }

                // Album art hero card (auto-pauses depth while active)
                if (!state.isEditMode && state.isAlbumArtModeActive && !state.notificationsExpanded) {
                    AlbumArtworkHeroCard(
                        mediaState = state.nowPlaying,
                        onClick = { runWithOptionalReplaceGate { viewModel.openFullMusicPlayer() } }
                    )
                }

                // Hidden Music Pill at the TOP of the notification stack — morphs in place into mini-player
                if (!state.isEditMode && (state.nowPlaying.isActive || page.preferAlbumArtMode)) {
                    ExpandableMusicSlot(
                        mediaState = state.nowPlaying,
                        expanded = state.musicExpanded,
                        blurStrength = state.settings.blurStrength,
                        lastInteractionToken = state.musicInteractionToken,
                        onExpand = { runWithOptionalReplaceGate { viewModel.expandMusicPill() } },
                        onCollapse = { viewModel.collapseMusicPill() },
                        onTogglePlayPause = { runWithOptionalReplaceGate { viewModel.togglePlayPause() } },
                        onPrevious = { runWithOptionalReplaceGate { viewModel.skipPrevious() } },
                        onNext = { runWithOptionalReplaceGate { viewModel.skipNext() } },
                        onSeek = { frac -> runWithOptionalReplaceGate { viewModel.seekTo(frac) } },
                        onOutputClick = { runWithOptionalReplaceGate { viewModel.openOutputSwitcher() } },
                        onOpenFullPlayer = { runWithOptionalReplaceGate { viewModel.openFullMusicPlayer() } }
                    )
                }

                // Stacked Notifications
                if (!state.isEditMode && state.notifications.isNotEmpty()) {
                    NotificationStack(
                        notifications = state.notifications,
                        privacy = state.settings.privacy,
                        mutedPackages = state.settings.mutedPackages,
                        expanded = state.notificationsExpanded,
                        blurStrength = state.settings.blurStrength,
                        onToggleExpanded = { runWithOptionalReplaceGate { viewModel.toggleNotificationsExpanded() } },
                        onOpenNotification = { notif ->
                            runWithOptionalReplaceGate {
                                notif.contentIntent?.let { runCatching { it.send() } }
                                onUnlockSwipe()
                            }
                        },
                        onDismissNotification = { viewModel.dismissNotification(it) },
                        onClearAll = { viewModel.clearAllNotifications() }
                    )
                }

                // Edit Mode Depth Toolbar + Page Dots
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

                // Bottom Corner Shortcuts + Center Notification Pill / Unlock Hint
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
                                val exec = {
                                    ShortcutExecutor.executeAction(
                                        activity = activity,
                                        context = context,
                                        action = page.leftShortcut,
                                        torchOn = state.torchOn,
                                        onTorchChanged = { viewModel.setTorchState(it) }
                                    )
                                }
                                if (page.leftShortcut == ShortcutAction.CAMERA) {
                                    runWithOptionalReplaceGate(exec)
                                } else {
                                    exec()
                                }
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
                            onClick = { runWithOptionalReplaceGate { viewModel.toggleNotificationsExpanded() } }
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
                                text = if (isRealLockActivity) "Swipe up to unlock" else "Long-press to customize",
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
                                val exec = {
                                    ShortcutExecutor.executeAction(
                                        activity = activity,
                                        context = context,
                                        action = page.rightShortcut,
                                        torchOn = state.torchOn,
                                        onTorchChanged = { viewModel.setTorchState(it) }
                                    )
                                }
                                if (page.rightShortcut == ShortcutAction.CAMERA) {
                                    runWithOptionalReplaceGate(exec)
                                } else {
                                    exec()
                                }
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

        // Cosmetic Passcode Overlay (no emergency call button; hands off immediately to real system keyguard)
        AnimatedVisibility(
            visible = state.showCosmeticPasscode && !state.isEditMode,
            enter = fadeIn() + slideInVertically { it / 6 },
            exit = fadeOut()
        ) {
            CosmeticPasscodeScreen(
                blurredBackdrop = state.blurredBackdrop,
                wallpaperFallback = state.wallpaperBitmap,
                subtitle = "Device lock ready — tap to continue",
                isHandingOff = state.isHandingOffToKeyguard,
                suspendBlur = state.isHandingOffToKeyguard,
                onKeyTap = {
                    if (!state.isHandingOffToKeyguard) {
                        viewModel.setKeyguardHandoffActive(true)
                        onUnlockSwipeStart()
                    }
                },
                onCosmeticComplete = { onUnlockSwipe() },
                onCancel = {
                    viewModel.restoreFromCancelledUnlock()
                    onCancelUnlock()
                }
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

        // Optional Replace Mode App-Level PIN Gate Dialog
        if (showAppGateDialog) {
            var pinInput by remember { mutableStateOf("") }
            val lockedOut = AppLockSecurity.isLockedOut(state.settings.replaceLockoutUntilMs)
            val waitSec = AppLockSecurity.remainingLockoutSeconds(state.settings.replaceLockoutUntilMs)

            AlertDialog(
                onDismissRequest = { showAppGateDialog = false },
                containerColor = LockFlowTokens.DeepNight,
                title = { Text("Enter App-Level PIN", color = Color.White) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "Gates only LockFlow's own content (notifications, music, camera). This is NOT device security.",
                            style = MaterialTheme.typography.bodySmall,
                            color = LockFlowTokens.WarmAmber
                        )
                        if (lockedOut) {
                            Text(
                                "Too many attempts. Try again in ${waitSec}s.",
                                color = LockFlowTokens.CoralWarn,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                        OutlinedTextField(
                            value = pinInput,
                            onValueChange = { if (it.length <= 12) pinInput = it.filter(Char::isDigit) },
                            label = { Text("PIN") },
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            singleLine = true,
                            enabled = !lockedOut
                        )
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            if (viewModel.verifyReplaceAppPin(pinInput)) {
                                showAppGateDialog = false
                                pendingGatedAction?.invoke()
                                pendingGatedAction = null
                            }
                            pinInput = ""
                        },
                        enabled = !lockedOut && pinInput.length >= 4
                    ) {
                        Text("Unlock")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showAppGateDialog = false }) {
                        Text("Cancel")
                    }
                }
            )
        }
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
