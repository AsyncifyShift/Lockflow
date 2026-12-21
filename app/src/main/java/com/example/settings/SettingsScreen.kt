package com.example.settings

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.LockFlowUiState
import com.example.core.LockFlowViewModel
import com.example.core.model.NotificationPrivacy
import com.example.core.theme.LockFlowTokens
import com.example.core.ui.FrostedGlassSurface
import com.example.core.ui.FrostedPillButton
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
            .background(
                Brush.verticalGradient(listOf(Color(0xFF0A1120), Color(0xFF060911)))
            )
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
                Text("Settings", style = MaterialTheme.typography.titleLarge, color = Color.White)
                Spacer(modifier = Modifier.size(48.dp))
            }

            Spacer(modifier = Modifier.height(10.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Core activation + Safe Mode
                FrostedGlassSurface(shape = RoundedCornerShape(24.dp)) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        SettingsSwitch(
                            title = "Enable LockFlow lock screen",
                            subtitle = "Starts foreground listener for screen wake events",
                            checked = settings.enabled && !settings.safeMode,
                            onCheckedChange = { viewModel.setLockScreenEnabled(it) }
                        )
                        SettingsSwitch(
                            title = "Safe mode (instant escape)",
                            subtitle = "Pauses LockFlow immediately. Also hold Volume Up + Down for 2s on lock screen.",
                            checked = settings.safeMode,
                            onCheckedChange = { viewModel.setSafeMode(it) }
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FrostedPillButton(
                                text = "Test Lock Screen",
                                leadingIcon = Icons.Rounded.PlayArrow,
                                emphasized = true,
                                onClick = {
                                    runCatching {
                                        context.startActivity(Intent(context, LockScreenActivity::class.java))
                                    }
                                },
                                modifier = Modifier.weight(1f),
                                testTag = "settings_test_lock"
                            )
                            FrostedPillButton(
                                text = "Permissions",
                                leadingIcon = Icons.Rounded.Security,
                                onClick = onOpenOnboarding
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

                // JSON Backup / Restore
                FrostedGlassSurface(shape = RoundedCornerShape(24.dp)) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Backup & Restore (JSON)", style = MaterialTheme.typography.titleMedium, color = Color.White)
                        Text(
                            "Exports all pages, clock styles, depth settings, and cached cutout mask file references.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.72f)
                        )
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

                // OEM Battery Guidance
                FrostedGlassSurface(shape = RoundedCornerShape(24.dp)) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("OEM Background Reliability", style = MaterialTheme.typography.titleMedium, color = Color.White)
                        Text(
                            "• Xiaomi / HyperOS: Enable Autostart and set Battery Saver to No Restrictions.\n" +
                                "• Samsung One UI: Set LockFlow to Unrestricted and exclude from Deep Sleeping Apps.\n" +
                                "• Oppo / Realme / ColorOS: Allow Auto-launch and Background Activity.\n" +
                                "• Vivo / OriginOS: Enable High Background Power Consumption.\n" +
                                "• Huawei / EMUI: Disable Manage Automatically in App Launch.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.75f)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
            }
        }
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
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.68f))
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
