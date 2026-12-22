package com.example.editor

import android.graphics.Color as AndroidColor
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.clock.ClockPreset
import com.example.clock.ClockRenderer
import com.example.core.LockFlowUiState
import com.example.core.LockFlowViewModel
import com.example.core.model.ClockBlendMode
import com.example.core.model.ClockColorMode
import com.example.core.model.ClockConfig
import com.example.core.model.ClockEffect
import com.example.core.model.ClockLayoutMode
import com.example.core.model.ClockStyleId
import com.example.core.model.ShortcutAction
import com.example.core.model.WallpaperFilter
import com.example.core.model.WidgetItemConfig
import com.example.core.model.WidgetType
import com.example.core.theme.LockFlowFonts
import com.example.core.theme.LockFlowTokens
import com.example.core.ui.FrostedGlassSurface
import com.example.core.ui.FrostedPillButton
import com.example.wallpaper.WallpaperResources
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomizeBottomSheet(
    state: LockFlowUiState,
    viewModel: LockFlowViewModel,
    initialTab: Int = 0,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var tab by remember { mutableIntStateOf(initialTab) }
    val tabs = listOf("Clock", "Depth", "Wallpaper", "Widgets")
    val page = state.activePage

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) viewModel.pickGalleryWallpaper(uri)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = LockFlowTokens.DeepNight.copy(alpha = 0.96f),
        contentColor = Color.White,
        shape = RoundedCornerShape(topStart = LockFlowTokens.RadiusSheet, topEnd = LockFlowTokens.RadiusSheet)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 580.dp)
                .navigationBarsPadding()
        ) {
            TabRow(
                selectedTabIndex = tab,
                containerColor = Color.Transparent,
                contentColor = LockFlowTokens.ElectricIce
            ) {
                tabs.forEachIndexed { index, title ->
                    Tab(
                        selected = tab == index,
                        onClick = { tab = index },
                        text = { Text(title, style = MaterialTheme.typography.labelLarge) },
                        modifier = Modifier.testTag("customize_tab_${title.lowercase()}")
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                when (tab) {
                    0 -> ClockSettingsTab(
                        clock = page.clock,
                        currentTimeMillis = state.currentTimeMillis,
                        autoPaletteColor = state.palette?.lightAccentColor,
                        viewModel = viewModel
                    )
                    1 -> DepthSettingsTab(state, viewModel) {
                        onDismiss()
                        viewModel.openBrushEditor()
                    }
                    2 -> WallpaperSettingsTab(
                        wallpaper = page.wallpaper,
                        onPickPhoto = {
                            photoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        onSelectBundled = { viewModel.selectBundledWallpaper(it) },
                        onUpdateFilter = { f -> viewModel.updateWallpaperConfig { it.copy(filter = f) } },
                        onUpdateDuotone = { hex -> viewModel.updateWallpaperConfig { it.copy(duotoneTintHex = hex) } },
                        onUpdateBlur = { r -> viewModel.updateWallpaperConfig { it.copy(blurRadius = r) } },
                        onUpdateDim = { a -> viewModel.updateWallpaperConfig { it.copy(dimAlpha = a) } },
                        onResetCrop = {
                            viewModel.updateWallpaperConfig { it.copy(scale = 1f, offsetX = 0f, offsetY = 0f) }
                        },
                        onDuplicatePage = { viewModel.duplicateCurrentPage() }
                    )
                    3 -> WidgetsAndShortcutsTab(
                        widgets = page.widgets,
                        leftShortcut = page.leftShortcut,
                        rightShortcut = page.rightShortcut,
                        preferAlbumArtMode = page.preferAlbumArtMode,
                        viewModel = viewModel
                    )
                }
            }
        }
    }
}

@Composable
private fun ClockSettingsTab(
    clock: ClockConfig,
    currentTimeMillis: Long,
    autoPaletteColor: Color?,
    viewModel: LockFlowViewModel
) {
    var activeGradientStop by remember { mutableIntStateOf(0) } // 0 = start, 1 = mid, 2 = end

    // Live instant preview card right inside the bottom sheet
    FrostedGlassSurface(
        modifier = Modifier
            .fillMaxWidth()
            .height(116.dp)
            .testTag("clock_live_preview"),
        shape = RoundedCornerShape(24.dp),
        fillColor = Color(0x55080D18)
    ) {
        Box(modifier = Modifier.fillMaxWidth().height(116.dp), contentAlignment = Alignment.Center) {
            ClockRenderer(
                config = clock.copy(sizeSp = (clock.sizeSp * 0.56f).coerceIn(36f, 70f)),
                currentTimeMillis = currentTimeMillis,
                autoPaletteColor = autoPaletteColor,
                weatherSummary = null,
                isEditMode = false,
                enableBreathing = false,
                showDateAndWeather = false
            )
        }
    }

    Text("Clock Style", style = MaterialTheme.typography.titleMedium)
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        ClockStyleId.entries.forEach { style ->
            val selected = clock.style == style
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(18.dp))
                    .background(if (selected) LockFlowTokens.ElectricIce.copy(alpha = 0.25f) else LockFlowTokens.MidnightSlate)
                    .border(
                        width = if (selected) 1.5.dp else 1.dp,
                        color = if (selected) LockFlowTokens.ElectricIce else Color.White.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(18.dp)
                    )
                    .clickable { viewModel.updateClockConfig { it.copy(style = style) } }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "10:40",
                        fontFamily = LockFlowFonts.forClockStyle(style),
                        fontWeight = if (style == ClockStyleId.THIN) FontWeight.Thin else FontWeight.Bold,
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White
                    )
                    Text(
                        text = style.displayName,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.72f)
                    )
                }
            }
        }
    }

    Text("Layout & Presets", style = MaterialTheme.typography.titleMedium)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
        ClockLayoutMode.entries.forEach { mode ->
            FilterChip(
                selected = clock.layout == mode,
                onClick = { viewModel.updateClockConfig { it.copy(layout = mode) } },
                label = { Text(mode.displayName) }
            )
        }
        ClockPreset.entries.forEach { preset ->
            FilterChip(
                selected = false,
                onClick = { viewModel.updateClockConfig { it.copy(offsetYFraction = preset.offsetYFraction) } },
                label = { Text(preset.label) }
            )
        }
    }

    // Independent Height & Width sliders + Lock Aspect Ratio toggle
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text("Dimensions", style = MaterialTheme.typography.titleMedium)
        FilterChip(
            selected = clock.lockAspectRatio,
            onClick = { viewModel.updateClockConfig { it.copy(lockAspectRatio = !it.lockAspectRatio) } },
            leadingIcon = {
                Icon(
                    imageVector = if (clock.lockAspectRatio) Icons.Rounded.Link else Icons.Rounded.LinkOff,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
            },
            label = { Text("Lock aspect") },
            modifier = Modifier.testTag("clock_lock_aspect_toggle")
        )
    }
    LabeledSlider(
        label = "Width scale",
        value = clock.widthScale,
        range = 0.55f..1.65f,
        format = "%.2fx",
        testTag = "clock_width_slider"
    ) { v ->
        viewModel.updateClockConfig {
            if (it.lockAspectRatio) it.copy(widthScale = v, heightScale = v) else it.copy(widthScale = v)
        }
    }
    LabeledSlider(
        label = "Height scale",
        value = clock.heightScale,
        range = 0.55f..1.85f,
        format = "%.2fx",
        testTag = "clock_height_slider"
    ) { v ->
        viewModel.updateClockConfig {
            if (it.lockAspectRatio) it.copy(heightScale = v, widthScale = v) else it.copy(heightScale = v)
        }
    }
    LabeledSlider("Base size", clock.sizeSp, 56f..148f, "%.0f sp") { v ->
        viewModel.updateClockConfig { it.copy(sizeSp = v) }
    }
    LabeledSlider("Weight", clock.weight.toFloat(), 200f..900f, "%.0f") { v ->
        viewModel.updateClockConfig { it.copy(weight = v.toInt()) }
    }
    LabeledSlider("Letter spacing", clock.letterSpacing, -8f..8f, "%.1f") { v ->
        viewModel.updateClockConfig { it.copy(letterSpacing = v) }
    }
    LabeledSlider(
        label = "Opacity",
        value = clock.opacity,
        range = 0.15f..1f,
        format = { "${(it * 100).toInt()}%" },
        testTag = "clock_opacity_slider"
    ) { v ->
        viewModel.updateClockConfig { it.copy(opacity = v) }
    }

    // Color mode selector
    Text("Color", style = MaterialTheme.typography.titleMedium)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ClockColorMode.entries.forEach { mode ->
            FilterChip(
                selected = clock.colorMode == mode,
                onClick = { viewModel.updateClockConfig { it.copy(colorMode = mode) } },
                label = {
                    Text(if (mode == ClockColorMode.AUTO_WALLPAPER) "Auto (Palette)" else mode.displayName)
                },
                modifier = Modifier.testTag("clock_color_mode_${mode.name.lowercase()}")
            )
        }
    }

    fun applyColorToActiveTarget(argb: Long) {
        viewModel.updateClockConfig { current ->
            val updatedRecents = (listOf(argb) + current.recentColors.filterNot { it == argb }).take(8)
            when (current.colorMode) {
                ClockColorMode.GRADIENT -> when (activeGradientStop) {
                    1 -> current.copy(gradientMidArgb = argb, recentColors = updatedRecents)
                    2 -> current.copy(gradientEndArgb = argb, recentColors = updatedRecents)
                    else -> current.copy(gradientStartArgb = argb, recentColors = updatedRecents)
                }
                else -> current.copy(solidColorArgb = argb, recentColors = updatedRecents)
            }
        }
    }

    if (clock.colorMode == ClockColorMode.GRADIENT) {
        ToggleRow("Three-stop gradient", clock.useThreeStopGradient) { v ->
            viewModel.updateClockConfig { it.copy(useThreeStopGradient = v) }
            if (!v && activeGradientStop == 1) activeGradientStop = 0
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GradientStopChip("Start", Color(clock.gradientStartArgb), activeGradientStop == 0) { activeGradientStop = 0 }
            if (clock.useThreeStopGradient) {
                GradientStopChip("Middle", Color(clock.gradientMidArgb), activeGradientStop == 1) { activeGradientStop = 1 }
            }
            GradientStopChip("End", Color(clock.gradientEndArgb), activeGradientStop == 2) { activeGradientStop = 2 }
        }
        LabeledSlider("Gradient angle", clock.gradientAngleDeg, 0f..360f, "%.0f°") { v ->
            viewModel.updateClockConfig { it.copy(gradientAngleDeg = v) }
        }
    } else if (clock.colorMode == ClockColorMode.AUTO_WALLPAPER) {
        Text(
            text = "Picked automatically from your wallpaper using Palette and contrast-checked for readability behind the clock.",
            style = MaterialTheme.typography.bodySmall,
            color = Color.White.copy(alpha = 0.72f)
        )
    }

    // Full HSV Wheel + Brightness + Hex input (for Solid and Gradient stops)
    if (clock.colorMode != ClockColorMode.AUTO_WALLPAPER) {
        val currentArgb = when (clock.colorMode) {
            ClockColorMode.GRADIENT -> when (activeGradientStop) {
                1 -> clock.gradientMidArgb
                2 -> clock.gradientEndArgb
                else -> clock.gradientStartArgb
            }
            else -> clock.solidColorArgb
        }
        HsvColorPicker(
            selectedArgb = currentArgb,
            onColorSelected = { argb -> applyColorToActiveTarget(argb) }
        )
    }

    // Preset swatches
    Text("Presets", style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.72f))
    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.horizontalScroll(rememberScrollState())
    ) {
        LockFlowTokens.ClockColorPresets.forEach { argb ->
            ColorSwatchCircle(
                argb = argb,
                selected = clock.solidColorArgb == argb && clock.colorMode == ClockColorMode.SOLID,
                onClick = { applyColorToActiveTarget(argb) }
            )
        }
    }

    // Recent colors row
    if (clock.recentColors.isNotEmpty()) {
        Text("Recent Colors", style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.72f))
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.horizontalScroll(rememberScrollState())
        ) {
            clock.recentColors.forEach { argb ->
                ColorSwatchCircle(
                    argb = argb,
                    selected = clock.solidColorArgb == argb,
                    onClick = { applyColorToActiveTarget(argb) }
                )
            }
        }
    }

    Text("Effect & Blend Mode", style = MaterialTheme.typography.titleMedium)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
        ClockEffect.entries.forEach { ef ->
            FilterChip(
                selected = clock.effect == ef,
                onClick = { viewModel.updateClockConfig { it.copy(effect = ef) } },
                label = { Text(ef.displayName) }
            )
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
        ClockBlendMode.entries.forEach { bm ->
            FilterChip(
                selected = clock.blendMode == bm,
                onClick = { viewModel.updateClockConfig { it.copy(blendMode = bm) } },
                label = { Text(bm.displayName) }
            )
        }
    }

    ToggleRow("24-hour format", clock.use24Hour) { v ->
        viewModel.updateClockConfig { it.copy(use24Hour = v) }
    }
    ToggleRow("Show seconds", clock.showSeconds) { v ->
        viewModel.updateClockConfig { it.copy(showSeconds = v) }
    }
    ToggleRow("Show weather line", clock.showWeatherLine) { v ->
        viewModel.updateClockConfig { it.copy(showWeatherLine = v) }
    }
}

@Composable
private fun HsvColorPicker(
    selectedArgb: Long,
    onColorSelected: (Long) -> Unit
) {
    val initialHsv = remember(selectedArgb) {
        val hsv = FloatArray(3)
        AndroidColor.colorToHSV(selectedArgb.toInt(), hsv)
        hsv
    }
    var hue by remember(selectedArgb) { mutableFloatStateOf(initialHsv[0]) }
    var sat by remember(selectedArgb) { mutableFloatStateOf(initialHsv[1]) }
    var value by remember(selectedArgb) { mutableFloatStateOf(initialHsv[2]) }
    var hexInput by remember(selectedArgb) {
        mutableStateOf("%06X".format(selectedArgb.toInt() and 0x00FFFFFF))
    }

    fun emitHsv(h: Float, s: Float, v: Float) {
        val intColor = AndroidColor.HSVToColor(0xFF, floatArrayOf(h, s, v))
        val argb = intColor.toLong() and 0xFFFFFFFFL
        hexInput = "%06X".format(intColor and 0x00FFFFFF)
        onColorSelected(argb)
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Hue / Saturation wheel
            Canvas(
                modifier = Modifier
                    .size(136.dp)
                    .clip(CircleShape)
                    .pointerInput(Unit) {
                        detectTapGestures { offset ->
                            val cx = size.width / 2f
                            val cy = size.height / 2f
                            val dx = offset.x - cx
                            val dy = offset.y - cy
                            val radius = minOf(cx, cy)
                            val dist = hypot(dx, dy).coerceAtMost(radius)
                            val angle = ((atan2(dy, dx) * 180f / PI.toFloat()) + 360f) % 360f
                            hue = angle
                            sat = (dist / radius).coerceIn(0f, 1f)
                            emitHsv(hue, sat, value)
                        }
                    }
                    .pointerInput(Unit) {
                        detectDragGestures { change, _ ->
                            change.consume()
                            val cx = size.width / 2f
                            val cy = size.height / 2f
                            val dx = change.position.x - cx
                            val dy = change.position.y - cy
                            val radius = minOf(cx, cy)
                            val dist = hypot(dx, dy).coerceAtMost(radius)
                            val angle = ((atan2(dy, dx) * 180f / PI.toFloat()) + 360f) % 360f
                            hue = angle
                            sat = (dist / radius).coerceIn(0f, 1f)
                            emitHsv(hue, sat, value)
                        }
                    }
            ) {
                val radius = size.minDimension / 2f
                val hueColors = (0..12).map { step ->
                    Color(AndroidColor.HSVToColor(floatArrayOf((step * 30f) % 360f, 1f, value.coerceAtLeast(0.25f))))
                }
                drawCircle(brush = Brush.sweepGradient(hueColors), radius = radius)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(AndroidColor.HSVToColor(floatArrayOf(0f, 0f, value))), Color.Transparent),
                        center = center,
                        radius = radius
                    ),
                    radius = radius
                )
                // Indicator thumb
                val rad = hue * PI.toFloat() / 180f
                val thumbX = center.x + cos(rad) * (sat * radius)
                val thumbY = center.y + sin(rad) * (sat * radius)
                drawCircle(Color.White, radius = 9.dp.toPx(), center = Offset(thumbX, thumbY), style = Stroke(width = 2.5.dp.toPx()))
                drawCircle(Color.Black.copy(alpha = 0.5f), radius = 11.dp.toPx(), center = Offset(thumbX, thumbY), style = Stroke(width = 1.dp.toPx()))
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                LabeledSlider("Brightness", value, 0.1f..1f, { "${(it * 100).toInt()}%" }) { v ->
                    value = v
                    emitHsv(hue, sat, value)
                }
                OutlinedTextField(
                    value = hexInput,
                    onValueChange = { raw ->
                        val clean = raw.uppercase().filter { it in "0123456789ABCDEF" }.take(6)
                        hexInput = clean
                        if (clean.length == 6) {
                            runCatching {
                                val parsed = (0xFF000000L or clean.toLong(16))
                                onColorSelected(parsed)
                            }
                        }
                    },
                    label = { Text("Hex") },
                    prefix = { Text("#") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("clock_hex_input")
                )
            }
        }
    }
}

@Composable
private fun ColorSwatchCircle(
    argb: Long,
    selected: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(Color(argb))
            .border(
                width = if (selected) 2.5.dp else 1.dp,
                color = if (selected) LockFlowTokens.ElectricIce else Color.White.copy(alpha = 0.25f),
                shape = CircleShape
            )
            .clickable(onClick = onClick)
    )
}

@Composable
private fun GradientStopChip(
    label: String,
    color: Color,
    selected: Boolean,
    onClick: () -> Unit
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        leadingIcon = {
            Box(
                modifier = Modifier
                    .size(16.dp)
                    .clip(CircleShape)
                    .background(color)
                    .border(1.dp, Color.White.copy(alpha = 0.45f), CircleShape)
            )
        },
        label = { Text(label) }
    )
}

@Composable
private fun DepthSettingsTab(
    state: LockFlowUiState,
    viewModel: LockFlowViewModel,
    onOpenBrush: () -> Unit
) {
    val depth = state.activePage.depth
    ToggleRow(
        label = "Depth effect (clock behind subject)",
        checked = depth.enabled,
        onCheckedChange = { enabled ->
            viewModel.updateDepthConfig { it.copy(enabled = enabled) }
            if (enabled && state.depthState.cutoutBitmap == null) {
                viewModel.redetectSubject()
            }
        }
    )
    ToggleRow(
        label = "Show subject mask overlay",
        checked = state.depthState.showMaskOverlay,
        onCheckedChange = { viewModel.toggleShowMaskOverlay() }
    )
    ToggleRow(
        label = "Device tilt parallax",
        checked = depth.parallaxEnabled,
        onCheckedChange = { v -> viewModel.updateDepthConfig { it.copy(parallaxEnabled = v) } }
    )
    if (depth.parallaxEnabled) {
        LabeledSlider("Parallax intensity", depth.parallaxIntensity, 0f..1f, "%.2f") { v ->
            viewModel.updateDepthConfig { it.copy(parallaxIntensity = v) }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        FrostedPillButton(
            text = "Re-detect subject",
            leadingIcon = Icons.Rounded.Refresh,
            onClick = { viewModel.redetectSubject() },
            modifier = Modifier.weight(1f)
        )
        FrostedPillButton(
            text = "Brush editor",
            leadingIcon = Icons.Rounded.Brush,
            emphasized = true,
            onClick = onOpenBrush,
            modifier = Modifier.weight(1f)
        )
    }
    Text(
        text = "Overlap ratio: ${(state.depthState.overlapRatio * 100).toInt()}% • Cutout runs once on-device and caches as PNG. Disabled automatically when Album-Art music mode is active.",
        style = MaterialTheme.typography.bodyMedium,
        color = Color.White.copy(alpha = 0.72f)
    )
}

@Composable
private fun WallpaperSettingsTab(
    wallpaper: com.example.core.model.WallpaperConfig,
    onPickPhoto: () -> Unit,
    onSelectBundled: (String) -> Unit,
    onUpdateFilter: (WallpaperFilter) -> Unit,
    onUpdateDuotone: (Long) -> Unit,
    onUpdateBlur: (Float) -> Unit,
    onUpdateDim: (Float) -> Unit,
    onResetCrop: () -> Unit,
    onDuplicatePage: () -> Unit
) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        FrostedPillButton(
            text = "Pick from Gallery",
            leadingIcon = Icons.Rounded.PhotoLibrary,
            emphasized = true,
            onClick = onPickPhoto,
            modifier = Modifier.weight(1f)
        )
        FrostedPillButton(
            text = "Reset crop",
            onClick = onResetCrop
        )
    }

    Text("Curated Wallpapers", style = MaterialTheme.typography.titleMedium)
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        WallpaperResources.bundledWallpapers.forEach { (key, title) ->
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.clickable { onSelectBundled(key) }
            ) {
                Image(
                    painter = painterResource(WallpaperResources.drawableForBundled(key)),
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(width = 76.dp, height = 118.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .border(
                            width = if (wallpaper.sourceValue == key) 2.dp else 1.dp,
                            color = if (wallpaper.sourceValue == key) LockFlowTokens.ElectricIce else Color.White.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(16.dp)
                        )
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(title, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.8f))
            }
        }
    }

    Text("Filters", style = MaterialTheme.typography.titleMedium)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
        WallpaperFilter.entries.forEach { f ->
            FilterChip(
                selected = wallpaper.filter == f,
                onClick = { onUpdateFilter(f) },
                label = { Text(f.name.lowercase().replaceFirstChar { it.uppercase() }) }
            )
        }
    }
    if (wallpaper.filter == WallpaperFilter.DUOTONE) {
        val tints = listOf(0xFF4F8CFF, 0xFFFF8C61, 0xFF5CE1B8, 0xFFA28CFF)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            tints.forEach { tint ->
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(Color(tint))
                        .clickable { onUpdateDuotone(tint) }
                )
            }
        }
    }
    if (wallpaper.filter == WallpaperFilter.BLUR) {
        LabeledSlider("Blur strength", wallpaper.blurRadius, 2f..40f, "%.0f", onValueChange = onUpdateBlur)
    }
    if (wallpaper.filter == WallpaperFilter.DIM) {
        LabeledSlider("Dim intensity", wallpaper.dimAlpha, 0.08f..0.75f, { "${(it * 100).toInt()}%" }, onValueChange = onUpdateDim)
    }

    FrostedPillButton(
        text = "Add New Lock Screen Page",
        leadingIcon = Icons.Rounded.Add,
        onClick = onDuplicatePage,
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun WidgetsAndShortcutsTab(
    widgets: List<WidgetItemConfig>,
    leftShortcut: ShortcutAction,
    rightShortcut: ShortcutAction,
    preferAlbumArtMode: Boolean,
    viewModel: LockFlowViewModel
) {
    var customInput by remember { mutableStateOf("Stay focused") }

    ToggleRow(
        label = "Prefer Album-Art Music Mode (auto-pauses depth)",
        checked = preferAlbumArtMode,
        onCheckedChange = { viewModel.setPreferAlbumArtMode(it) }
    )

    Text("Active Widgets", style = MaterialTheme.typography.titleMedium)
    widgets.forEachIndexed { idx, item ->
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(LockFlowTokens.MidnightSlate)
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (item.type == WidgetType.CUSTOM_TEXT) "${item.type.displayName}: ${item.customText}" else item.type.displayName,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium
            )
            IconButton(
                onClick = {
                    if (idx > 0) {
                        val list = widgets.toMutableList()
                        val moved = list.removeAt(idx)
                        list.add(idx - 1, moved)
                        viewModel.updateWidgets(list)
                    }
                }
            ) { Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move up", modifier = Modifier.size(18.dp)) }
            IconButton(
                onClick = {
                    if (idx < widgets.lastIndex) {
                        val list = widgets.toMutableList()
                        val moved = list.removeAt(idx)
                        list.add(idx + 1, moved)
                        viewModel.updateWidgets(list)
                    }
                }
            ) { Icon(Icons.Rounded.ArrowDownward, contentDescription = "Move down", modifier = Modifier.size(18.dp)) }
            IconButton(
                onClick = {
                    viewModel.updateWidgets(widgets.filterNot { it.id == item.id })
                }
            ) { Icon(Icons.Rounded.Delete, contentDescription = "Remove", modifier = Modifier.size(18.dp)) }
        }
    }

    Text("Add Widget", style = MaterialTheme.typography.titleMedium)
    OutlinedTextField(
        value = customInput,
        onValueChange = { customInput = it },
        label = { Text("Custom text widget label") },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
        WidgetType.entries.forEach { type ->
            FilterChip(
                selected = false,
                onClick = {
                    viewModel.updateWidgets(
                        widgets + WidgetItemConfig(
                            id = "w_${System.currentTimeMillis()}_${type.name}",
                            type = type,
                            customText = customInput
                        )
                    )
                },
                label = { Text("+ ${type.displayName}") }
            )
        }
    }

    Text("Bottom Corner Shortcuts", style = MaterialTheme.typography.titleMedium)
    Text("Left", style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.7f))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
        ShortcutAction.entries.forEach { a ->
            FilterChip(
                selected = leftShortcut == a,
                onClick = { viewModel.updateShortcuts(a, rightShortcut) },
                label = { Text(a.displayName) }
            )
        }
    }
    Text("Right", style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.7f))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
        ShortcutAction.entries.forEach { a ->
            FilterChip(
                selected = rightShortcut == a,
                onClick = { viewModel.updateShortcuts(leftShortcut, a) },
                label = { Text(a.displayName) }
            )
        }
    }
}

@Composable
private fun LabeledSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    format: String,
    testTag: String? = null,
    onValueChange: (Float) -> Unit
) = LabeledSlider(label, value, range, { format.format(it) }, testTag, onValueChange)

@Composable
private fun LabeledSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    format: (Float) -> String,
    testTag: String? = null,
    onValueChange: (Float) -> Unit
) {
    Column {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.85f))
            Text(format(value), style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.65f))
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            modifier = if (testTag != null) Modifier.testTag(testTag) else Modifier
        )
    }
}

@Composable
private fun ToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, color = Color.White, modifier = Modifier.weight(1f))
        Spacer(modifier = Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
