package com.example.settings

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.LockFlowUiState
import com.example.core.LockFlowViewModel
import com.example.core.model.LockMode
import com.example.core.model.NotificationPrivacy
import com.example.core.theme.LockFlowTokens
import com.example.core.ui.FrostedGlassSurface
import com.example.core.ui.FrostedPillButton
import com.example.service.LockAccessibilityService
import com.example.service.LockScreenActivity
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    state: LockFlowUiState,
    viewModel: LockFlowViewModel,
    onBack: () -> Unit,
    onOpenOnboarding: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings = state.settings

    val offToReadyMs by viewModel.lastScreenOffToReadyMs.collectAsStateWithLifecycle()
    val onToFrameMs by viewModel.lastScreenOnToFrameMs.collectAsStateWithLifecycle()
    val swipeHandoffMs by viewModel.lastSwipeHandoffMs.collectAsStateWithLifecycle()
    val swipeDroppedFrames by viewModel.lastSwipeDroppedFrames.collectAsStateWithLifecycle()
    val latencySamples by viewModel.latencySamples.collectAsStateWithLifecycle()
    val swipeSamples by viewModel.swipeSamples.collectAsStateWithLifecycle()

    var showReplaceConfirm by remember { mutableStateOf(false) }
    var showPinSetupDialog by remember { mutableStateOf(false) }
    var debugTapCount by remember { mutableIntStateOf(0) }

    val km = remember { context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager }
    val isDeviceSecure = km?.isDeviceSecure == true
    val a11yEnabled = LockAccessibilityService.isEnabledInSettings(context) || LockAccessibilityService.instance != null

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val json = viewModel.exportBackupJson()
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(json.toByteArray(Charsets.UTF_8))
                }
                viewModel.showToast("Exported LockFlow backup JSON")
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val json = context.contentResolver.openInputStream(uri)?.use { input ->
                    input.readBytes().toString(Charsets.UTF_8)
                }
                if (!json.isNullOrBlank()) viewModel.importBackupJson(json)
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF0A1120), Color(0xFF060911))))
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("settings_back")) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White)
                }
                Text(
                    "Settings",
                    style = MaterialTheme.typography.titleLarge,
                    color = Color.White,
                    modifier = Modifier.clickable {
                        debugTapCount++
                        if (debugTapCount >= 5) {
                            viewModel.updateSettings { it.copy(debugMetricsVisible = !it.debugMetricsVisible) }
                            debugTapCount = 0
                        }
                    }
                )
                Spacer(modifier = Modifier.size(48.dp))
            }

            Spacer(modifier = Modifier.height(10.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Core activation + Safe Mode + Accessibility Overlay status
                FrostedGlassSurface(shape = RoundedCornerShape(24.dp)) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        SettingsSwitch(
                            title = "Enable LockFlow lock screen",
                            subtitle = if (a11yEnabled) "Using instant persistent Accessibility overlay" else "Using zero-flash fallback activity",
                            checked = settings.enabled && !settings.safeMode,
                            onCheckedChange = { viewModel.setLockScreenEnabled(it) }
                        )
                        SettingsSwitch(
                            title = "Safe mode (instant escape)",
                            subtitle = "Pauses LockFlow immediately. Also hold Volume Up + Down for 1.8s on lock screen.",
                            checked = settings.safeMode,
                            onCheckedChange = { viewModel.setSafeMode(it) }
                        )
                        SettingsSwitch(
                            title = "Emergency call shortcut",
                            subtitle = "Always visible in secure modes (opens system dialer via ACTION_DIAL)",
                            checked = settings.showEmergencyShortcut,
                            onCheckedChange = { v -> viewModel.updateSettings { it.copy(showEmergencyShortcut = v) } }
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FrostedPillButton(
                                text = "Test Lock Screen",
                                leadingIcon = Icons.Rounded.PlayArrow,
                                emphasized = true,
                                onClick = {
                                    runCatching { context.startActivity(Intent(context, LockScreenActivity::class.java)) }
                                },
                                modifier = Modifier.weight(1f),
                                testTag = "settings_test_lock"
                            )
                            FrostedPillButton(
                                text = if (a11yEnabled) "Overlay Ready" else "Enable Overlay",
                                leadingIcon = Icons.Rounded.AccessibilityNew,
                                onClick = {
                                    runCatching { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
                                }
                            )
                        }
                    }
                }

                // Three Modes selector
                FrostedGlassSurface(shape = RoundedCornerShape(24.dp)) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Lock Screen Mode", style = MaterialTheme.typography.titleMedium, color = Color.White)
                        LockMode.entries.forEach { mode ->
                            val selected = settings.lockMode == mode
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(if (selected) LockFlowTokens.ElectricIce.copy(alpha = 0.16f) else LockFlowTokens.MidnightSlate)
                                    .border(
                                        width = if (selected) 1.5.dp else 1.dp,
                                        color = if (selected) LockFlowTokens.ElectricIce else Color.White.copy(alpha = 0.1f),
                                        shape = RoundedCornerShape(16.dp)
                                    )
                                    .clickable {
                                        if (mode == LockMode.REPLACE && !settings.replaceModeConfirmed) {
                                            showReplaceConfirm = true
                                        } else {
                                            viewModel.setLockMode(mode)
                                        }
                                    }
                                    .padding(12.dp)
                            ) {
                                Column {
                                    Text(mode.displayName, style = MaterialTheme.typography.labelLarge, color = Color.White)
                                    Text(mode.summary, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.72f))
                                }
                            }
                        }

                        if (settings.lockMode == LockMode.REPLACE) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = if (isDeviceSecure) "System lock is still SECURE. Set to None/Swipe in Security Settings."
                                else "System lock is None/Swipe (Replace Mode active — cosmetic only).",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isDeviceSecure) LockFlowTokens.WarmAmber else LockFlowTokens.MintOk
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FrostedPillButton(
                                    text = if (settings.replacePinHash.isNullOrBlank()) "Set App PIN" else "Change PIN",
                                    onClick = { showPinSetupDialog = true },
                                    modifier = Modifier.weight(1f)
                                )
                                if (!settings.replacePinHash.isNullOrBlank()) {
                                    FrostedPillButton(
                                        text = "Remove PIN",
                                        onClick = { viewModel.clearReplaceAppPin() }
                                    )
                                }
                            }
                            if (!settings.replacePinHash.isNullOrBlank()) {
                                SettingsSwitch(
                                    title = "Use BiometricPrompt for app gate",
                                    subtitle = "Gates only LockFlow's own content (NOT device security)",
                                    checked = settings.replaceBiometricEnabled,
                                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(replaceBiometricEnabled = v) } }
                                )
                            }
                            FrostedPillButton(
                                text = "Open Security Settings",
                                leadingIcon = Icons.Rounded.Security,
                                onClick = { runCatching { context.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS)) } },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        if (settings.lockMode == LockMode.ADVANCED) {
                            Text(
                                "Experimental only: Shizuku grants optional extra ADB-level permissions without root; suppressing SystemUI's keyguard completely requires a separate LSPosed module on rooted devices. See README for setup details.",
                                style = MaterialTheme.typography.bodySmall,
                                color = LockFlowTokens.SoftIndigo
                            )
                        }
                    }
                }

                // Appearance & Motion
                FrostedGlassSurface(shape = RoundedCornerShape(24.dp)) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("Glass & Motion", style = MaterialTheme.typography.titleMedium, color = Color.White)
                        SettingsSlider("Blur strength", settings.blurStrength) { v ->
                            viewModel.updateSettings { it.copy(blurStrength = v) }
                        }
                        SettingsSlider("Animation intensity", settings.animationIntensity) { v ->
                            viewModel.updateSettings { it.copy(animationIntensity = v) }
                        }
                        SettingsSwitch(
                            title = "Reduce effects",
                            subtitle = "Disables parallax and depth cutout, uses plain overlay clock",
                            checked = settings.reduceEffects,
                            onCheckedChange = { v -> viewModel.updateSettings { it.copy(reduceEffects = v) } }
                        )
                        SettingsSwitch(
                            title = "Double-tap to close screen",
                            subtitle = "Closes the custom lock view when double-tapping empty space",
                            checked = settings.doubleTapToSleep,
                            onCheckedChange = { v -> viewModel.updateSettings { it.copy(doubleTapToSleep = v) } }
                        )
                    }
                }

                // Notifications Privacy
                FrostedGlassSurface(shape = RoundedCornerShape(24.dp)) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Notification Privacy", style = MaterialTheme.typography.titleMedium, color = Color.White)
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            NotificationPrivacy.entries.forEach { level ->
                                FilterChip(
                                    selected = settings.privacy == level,
                                    onClick = { viewModel.updateSettings { it.copy(privacy = level) } },
                                    label = { Text(level.displayName) }
                                )
                            }
                        }
                    }
                }

                // Hidden / Toggleable Performance & Latency Debug Screen
                FrostedGlassSurface(shape = RoundedCornerShape(24.dp)) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SettingsSwitch(
                            title = "Performance debug metrics",
                            subtitle = "Show SCREEN_ON → first frame latency (target < 100 ms)",
                            checked = settings.debugMetricsVisible,
                            onCheckedChange = { v -> viewModel.updateSettings { it.copy(debugMetricsVisible = v) } }
                        )
                        if (settings.debugMetricsVisible) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("SCREEN_OFF → ready", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.72f))
                                Text("${offToReadyMs} ms", style = MaterialTheme.typography.labelLarge, color = LockFlowTokens.MintOk)
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("SCREEN_ON → first frame", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.72f))
                                Text(
                                    "${onToFrameMs} ms",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (onToFrameMs <= 100L) LockFlowTokens.MintOk else LockFlowTokens.WarmAmber
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Swipe → keyguard", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.72f))
                                Text(
                                    "${swipeHandoffMs} ms ($swipeDroppedFrames dropped)",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (swipeDroppedFrames <= 1) LockFlowTokens.MintOk else LockFlowTokens.WarmAmber
                                )
                            }
                            if (latencySamples.isNotEmpty()) {
                                Text(
                                    "Recent wakes: " + latencySamples.take(5).joinToString(" • ") {
                                        "${it.firstFrameMs}ms (${it.source.take(5)})"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.65f)
                                )
                            }
                            if (swipeSamples.isNotEmpty()) {
                                Text(
                                    "Recent swipes: " + swipeSamples.take(5).joinToString(" • ") {
                                        "${it.handoffMs}ms/${it.droppedFrames}f"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.65f)
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Rounded.Speed, contentDescription = null, tint = LockFlowTokens.ElectricIce, modifier = Modifier.size(16.dp))
                                Text(
                                    "Composite & blur cache warm: ${state.preRenderedComposite != null} / ${state.blurredBackdrop != null}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.75f)
                                )
                            }
                        }
                    }
                }

                // JSON Backup / Restore
                FrostedGlassSurface(shape = RoundedCornerShape(24.dp)) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Backup & Restore (JSON)", style = MaterialTheme.typography.titleMedium, color = Color.White)
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            FrostedPillButton(
                                text = "Export JSON",
                                leadingIcon = Icons.Rounded.Upload,
                                onClick = { exportLauncher.launch("lockflow-backup.json") },
                                modifier = Modifier.weight(1f)
                            )
                            FrostedPillButton(
                                text = "Restore JSON",
                                leadingIcon = Icons.Rounded.Download,
                                onClick = { importLauncher.launch(arrayOf("application/json")) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                // Platform Truth & Permissions link
                FrostedGlassSurface(shape = RoundedCornerShape(24.dp)) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Platform Truth", style = MaterialTheme.typography.titleMedium, color = Color.White)
                        Text(
                            "Android does not let third-party apps delete or read the system keyguard. LockFlow achieves an invisible transition by pre-warming a persistent overlay before wake (Fast Cover Mode) or operating over None/Swipe system lock (Replace Mode).",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.74f)
                        )
                        FrostedPillButton(
                            text = "Open Setup Checklist",
                            leadingIcon = Icons.Rounded.Security,
                            onClick = onOpenOnboarding,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }

    if (showReplaceConfirm) {
        AlertDialog(
            onDismissRequest = { showReplaceConfirm = false },
            containerColor = LockFlowTokens.DeepNight,
            icon = { Icon(Icons.Rounded.Warning, contentDescription = null, tint = LockFlowTokens.WarmAmber) },
            title = { Text("Enable Replace Mode?", color = Color.White) },
            text = {
                Text(
                    "Your phone is no longer protected by a system PIN if you set Android Screen Lock to None or Swipe. Anyone can bypass this screen. Optional app-level PIN/biometrics protect only LockFlow's own content and are NOT device security.",
                    color = Color.White.copy(alpha = 0.85f)
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.setLockMode(LockMode.REPLACE, replaceConfirmed = true)
                        showReplaceConfirm = false
                    }
                ) { Text("I Understand, Enable") }
            },
            dismissButton = {
                TextButton(onClick = { showReplaceConfirm = false }) { Text("Cancel") }
            }
        )
    }

    if (showPinSetupDialog) {
        var newPin by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showPinSetupDialog = false },
            containerColor = LockFlowTokens.DeepNight,
            title = { Text("Set App-Level PIN", color = Color.White) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Stored only as a salted PBKDF2 hash peppered with Android Keystore. NOT device security.",
                        style = MaterialTheme.typography.bodySmall,
                        color = LockFlowTokens.WarmAmber
                    )
                    OutlinedTextField(
                        value = newPin,
                        onValueChange = { if (it.length <= 12) newPin = it.filter(Char::isDigit) },
                        label = { Text("4–12 digit PIN") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.setReplaceAppPin(newPin)
                        showPinSetupDialog = false
                    },
                    enabled = newPin.length in 4..12
                ) { Text("Save PIN") }
            },
            dismissButton = {
                TextButton(onClick = { showPinSetupDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun SettingsSwitch(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = Color.White)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.68f))
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun SettingsSlider(
    label: String,
    value: Float,
    onValueChange: (Float) -> Unit
) {
    Column {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.85f))
            Text("${(value * 100).toInt()}%", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.65f))
        }
        Slider(value = value, onValueChange = onValueChange)
    }
}
