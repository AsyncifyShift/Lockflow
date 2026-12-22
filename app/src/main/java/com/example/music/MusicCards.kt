package com.example.music

import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.rounded.CloseFullscreen
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.theme.LockFlowTokens
import com.example.core.ui.FrostedGlassSurface
import com.example.core.ui.LocalReduceEffects
import kotlinx.coroutines.delay

/**
 * Top-of-stack collapsible music slot:
 * - Collapsed (default): single frosted liquid pill showing small album art/icon, title,
 *   and a tiny animated waveform + progress sliver.
 * - Expanded: morphs smoothly in place via AnimatedContent + spring SizeTransform into
 *   the full mini-player card. Auto-collapses after LockFlowTokens.MusicAutoCollapseMs
 *   when idle.
 */
@Composable
fun ExpandableMusicSlot(
    mediaState: NowPlayingState,
    expanded: Boolean,
    blurStrength: Float,
    lastInteractionToken: Long,
    onExpand: () -> Unit,
    onCollapse: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSeek: (Float) -> Unit,
    onOutputClick: () -> Unit,
    onOpenFullPlayer: () -> Unit,
    modifier: Modifier = Modifier
) {
    // Auto-collapse back to the hidden pill after a quiet period
    LaunchedEffect(expanded, lastInteractionToken) {
        if (expanded) {
            delay(LockFlowTokens.MusicAutoCollapseMs)
            onCollapse()
        }
    }

    val reduceEffects = LocalReduceEffects.current
    AnimatedContent(
        targetState = expanded,
        transitionSpec = {
            if (reduceEffects) {
                fadeIn(tween(120)) togetherWith fadeOut(tween(100))
            } else {
                (fadeIn(tween(220)) + scaleIn(initialScale = 0.90f))
                    .togetherWith(fadeOut(tween(160)) + scaleOut(targetScale = 0.92f))
                    .using(
                        SizeTransform(clip = false) { _, _ ->
                            androidx.compose.animation.core.spring(
                                dampingRatio = 0.76f,
                                stiffness = androidx.compose.animation.core.Spring.StiffnessMediumLow
                            )
                        }
                    )
            }
        },
        modifier = modifier.fillMaxWidth(),
        label = "music_pill_morph"
    ) { isExpanded ->
        if (!isExpanded) {
            HiddenMusicPill(
                mediaState = mediaState,
                blurStrength = blurStrength,
                onClick = onExpand
            )
        } else {
            CompactMusicCard(
                mediaState = mediaState,
                blurStrength = blurStrength,
                onCollapse = onCollapse,
                onTogglePlayPause = onTogglePlayPause,
                onPrevious = onPrevious,
                onNext = onNext,
                onSeek = onSeek,
                onOutputClick = onOutputClick,
                onOpenFullPlayer = onOpenFullPlayer
            )
        }
    }
}

/**
 * Single collapsed frosted pill occupying the top slot of the notification stack.
 * Shows small album art, track title, and tiny waveform + progress sliver.
 */
@Composable
fun HiddenMusicPill(
    mediaState: NowPlayingState,
    blurStrength: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val reduceEffects = LocalReduceEffects.current
    val view = LocalView.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scaleX by animateFloatAsState(
        targetValue = if (pressed) 1.03f else 1f,
        animationSpec = LockFlowTokens.SquashStretchSpring,
        label = "music_pill_sx"
    )
    val scaleY by animateFloatAsState(
        targetValue = if (pressed) 0.91f else 1f,
        animationSpec = LockFlowTokens.SquashStretchSpring,
        label = "music_pill_sy"
    )

    FrostedGlassSurface(
        modifier = modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .graphicsLayer {
                this.scaleX = scaleX
                this.scaleY = scaleY
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null
            ) {
                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                onClick()
            }
            .testTag("hidden_music_pill"),
        shape = RoundedCornerShape(LockFlowTokens.RadiusPill),
        fillColor = LockFlowTokens.GlassFillStrong,
        tintOverlay = mediaState.dominantColor,
        blurStrength = blurStrength,
        contentPadding = PaddingValues(start = 8.dp, end = 14.dp, top = 7.dp, bottom = 7.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                ) {
                    AlbumArtImage(mediaState.albumArt)
                }
                Text(
                    text = mediaState.title.ifBlank { "Now Playing" },
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                TinyWaveformBars(
                    isPlaying = mediaState.isPlaying && !reduceEffects,
                    accentColor = mediaState.accentColor
                )
            }
            // Progress sliver along the bottom inside edge
            if (mediaState.durationMs > 0L) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp)
                        .height(2.dp)
                        .clip(RoundedCornerShape(99.dp))
                        .background(Color.White.copy(alpha = 0.16f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(mediaState.progress.coerceIn(0f, 1f))
                            .height(2.dp)
                            .clip(RoundedCornerShape(99.dp))
                            .background(mediaState.accentColor.copy(alpha = 0.9f))
                    )
                }
            }
        }
    }
}

@Composable
private fun TinyWaveformBars(
    isPlaying: Boolean,
    accentColor: Color
) {
    val phase = if (isPlaying) {
        val infinite = rememberInfiniteTransition(label = "waveform")
        val p by infinite.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(760, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "waveform_p"
        )
        p
    } else {
        0.35f
    }

    Canvas(modifier = Modifier.width(18.dp).height(14.dp)) {
        val barWidth = 2.6.dp.toPx()
        val gap = (size.width - barWidth * 4) / 3f
        val heights = listOf(
            0.35f + 0.65f * phase,
            0.95f - 0.55f * phase,
            0.45f + 0.50f * (1f - phase),
            0.30f + 0.62f * phase
        )
        heights.forEachIndexed { i, hFrac ->
            val h = (size.height * hFrac.coerceIn(0.22f, 1f))
            drawRoundRect(
                color = accentColor,
                topLeft = Offset(i * (barWidth + gap), (size.height - h) / 2f),
                size = Size(barWidth, h),
                cornerRadius = CornerRadius(barWidth, barWidth)
            )
        }
    }
}

/**
 * Large centered rounded album artwork card used in Album-Art Lock Screen mode
 * (automatically disables depth layering while shown).
 */
@Composable
fun AlbumArtworkHeroCard(
    mediaState: NowPlayingState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val reduceEffects = LocalReduceEffects.current
    val scale by animateFloatAsState(
        targetValue = if (mediaState.isPlaying) 1.0f else 0.94f,
        animationSpec = LockFlowTokens.PanelSpring,
        label = "art_scale"
    )
    Box(
        modifier = modifier
            .fillMaxWidth(0.76f)
            .aspectRatio(1f)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .then(
                if (!reduceEffects) {
                    Modifier.shadow(24.dp, RoundedCornerShape(LockFlowTokens.RadiusArtwork))
                } else Modifier
            )
            .clip(RoundedCornerShape(LockFlowTokens.RadiusArtwork))
            .clickable { onClick() }
            .testTag("album_hero_card")
    ) {
        AlbumArtImage(mediaState.albumArt)
    }
}

/**
 * Frosted glass rounded mini-player card expanded in place from HiddenMusicPill.
 */
@Composable
fun CompactMusicCard(
    mediaState: NowPlayingState,
    blurStrength: Float,
    onCollapse: (() -> Unit)? = null,
    onTogglePlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSeek: (Float) -> Unit,
    onOutputClick: () -> Unit,
    onOpenFullPlayer: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tint by animateColorAsState(
        targetValue = mediaState.dominantColor,
        label = "music_card_tint"
    )

    FrostedGlassSurface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("compact_music_card"),
        shape = RoundedCornerShape(LockFlowTokens.RadiusCard),
        fillColor = LockFlowTokens.GlassFillDark,
        tintOverlay = tint,
        blurStrength = blurStrength,
        contentPadding = PaddingValues(14.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onOpenFullPlayer() }
                        .testTag("music_open_fullscreen"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(12.dp))
                    ) {
                        AlbumArtImage(mediaState.albumArt)
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = mediaState.title.ifBlank { "Not Playing" },
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = mediaState.artist.ifBlank { "No active session" },
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.72f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                IconButton(
                    onClick = onOutputClick,
                    modifier = Modifier.testTag("music_output_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Headphones,
                        contentDescription = "Audio output device",
                        tint = mediaState.accentColor,
                        modifier = Modifier.size(22.dp)
                    )
                }
                if (onCollapse != null) {
                    IconButton(
                        onClick = onCollapse,
                        modifier = Modifier.testTag("music_collapse_pill")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CloseFullscreen,
                            contentDescription = "Collapse music pill",
                            tint = Color.White.copy(alpha = 0.72f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            if (mediaState.durationMs > 0L) {
                Column {
                    Slider(
                        value = mediaState.progress,
                        onValueChange = onSeek,
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = Color.White,
                            inactiveTrackColor = Color.White.copy(alpha = 0.25f)
                        ),
                        modifier = Modifier.height(22.dp)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = formatDuration(mediaState.positionMs),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.70f)
                        )
                        Text(
                            text = "-${formatDuration((mediaState.durationMs - mediaState.positionMs).coerceAtLeast(0L))}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.70f)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onPrevious, modifier = Modifier.testTag("music_prev_button")) {
                    Icon(
                        imageVector = Icons.Rounded.SkipPrevious,
                        contentDescription = "Previous track",
                        tint = Color.White,
                        modifier = Modifier.size(30.dp)
                    )
                }
                IconButton(
                    onClick = onTogglePlayPause,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.16f))
                        .testTag("music_play_pause_button")
                ) {
                    Icon(
                        imageVector = if (mediaState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = "Play or pause",
                        tint = Color.White,
                        modifier = Modifier.size(32.dp)
                    )
                }
                IconButton(onClick = onNext, modifier = Modifier.testTag("music_next_button")) {
                    Icon(
                        imageVector = Icons.Rounded.SkipNext,
                        contentDescription = "Next track",
                        tint = Color.White,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }
        }
    }
}

/**
 * Immersive full-screen music player overlay: huge artwork, blurred background,
 * scrubber, transport controls, volume slider, swipe down to collapse back to the hidden pill.
 */
@Composable
fun FullScreenMusicPlayer(
    mediaState: NowPlayingState,
    onTogglePlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSeek: (Float) -> Unit,
    onVolumeChange: (Float) -> Unit,
    onOutputClick: () -> Unit,
    onClose: () -> Unit
) {
    val reduceEffects = LocalReduceEffects.current
    var dragY by remember { mutableFloatStateOf(0f) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF070A12))
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragEnd = {
                        if (dragY > 140f) onClose()
                        dragY = 0f
                    },
                    onDragCancel = { dragY = 0f },
                    onVerticalDrag = { _, delta ->
                        if (delta > 0f || dragY > 0f) {
                            dragY = (dragY + delta).coerceAtLeast(0f)
                        }
                    }
                )
            }
            .graphicsLayer { translationY = dragY * 0.45f }
    ) {
        val bgModifier = if (!reduceEffects && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Modifier.fillMaxSize().blur(42.dp)
        } else {
            Modifier.fillMaxSize()
        }
        Box(modifier = bgModifier) {
            AlbumArtImage(mediaState.albumArt)
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            mediaState.dominantColor.copy(alpha = 0.56f),
                            Color(0xD4060911)
                        )
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 28.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onClose, modifier = Modifier.testTag("full_player_close")) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "Collapse to music pill",
                        tint = Color.White,
                        modifier = Modifier.size(30.dp)
                    )
                }
                Text(
                    text = "NOW PLAYING",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.7f)
                )
                IconButton(onClick = onOutputClick) {
                    Icon(
                        imageVector = Icons.Rounded.Headphones,
                        contentDescription = "Output device",
                        tint = mediaState.accentColor
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth(0.9f)
                    .aspectRatio(1f)
                    .then(
                        if (!reduceEffects) Modifier.shadow(30.dp, RoundedCornerShape(32.dp)) else Modifier
                    )
                    .clip(RoundedCornerShape(32.dp))
            ) {
                AlbumArtImage(mediaState.albumArt)
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Column {
                    Text(
                        text = mediaState.title.ifBlank { "Ambient Horizon" },
                        style = MaterialTheme.typography.headlineMedium,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = mediaState.artist.ifBlank { "No active media session" },
                        style = MaterialTheme.typography.bodyLarge,
                        color = Color.White.copy(alpha = 0.72f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Column {
                    Slider(
                        value = mediaState.progress,
                        onValueChange = onSeek,
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = Color.White,
                            inactiveTrackColor = Color.White.copy(alpha = 0.25f)
                        )
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(formatDuration(mediaState.positionMs), style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.7f))
                        Text(formatDuration(mediaState.durationMs), style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.7f))
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (mediaState.canShuffle) {
                        IconButton(onClick = { }) {
                            Icon(Icons.Rounded.Shuffle, contentDescription = "Shuffle", tint = Color.White.copy(alpha = 0.8f))
                        }
                    }
                    IconButton(onClick = onPrevious) {
                        Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous", tint = Color.White, modifier = Modifier.size(38.dp))
                    }
                    IconButton(
                        onClick = onTogglePlayPause,
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(Color.White)
                    ) {
                        Icon(
                            imageVector = if (mediaState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = "Play or pause",
                            tint = Color(0xFF0A0F1A),
                            modifier = Modifier.size(36.dp)
                        )
                    }
                    IconButton(onClick = onNext) {
                        Icon(Icons.Rounded.SkipNext, contentDescription = "Next", tint = Color.White, modifier = Modifier.size(38.dp))
                    }
                    if (mediaState.canRepeat) {
                        IconButton(onClick = { }) {
                            Icon(Icons.Rounded.Repeat, contentDescription = "Repeat", tint = Color.White.copy(alpha = 0.8f))
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Rounded.VolumeUp, contentDescription = "Volume", tint = Color.White.copy(alpha = 0.75f))
                    Slider(
                        value = mediaState.volumeFraction,
                        onValueChange = onVolumeChange,
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = Color.White.copy(alpha = 0.9f),
                            inactiveTrackColor = Color.White.copy(alpha = 0.2f)
                        ),
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun AlbumArtImage(art: android.graphics.Bitmap?) {
    if (art != null && !art.isRecycled) {
        Image(
            bitmap = art.asImageBitmap(),
            contentDescription = "Album artwork",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
    } else {
        Image(
            painter = painterResource(id = R.drawable.img_album_sample),
            contentDescription = "Album artwork",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
    }
}

private fun formatDuration(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return "%d:%02d".format(min, sec)
}
