package com.example.settings

import android.Manifest
import android.annotation.SuppressLint
import android.app.KeyguardManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.example.core.LockFlowUiState
import com.example.core.LockFlowViewModel
import com.example.core.model.LockMode
import com.example.core.theme.LockFlowTokens
import com.example.core.ui.FrostedGlassSurface
import com.example.core.ui.FrostedPillButton
import com.example.notifications.LockNotificationListenerService
import com.example.service.LockAccessibilityService
import com.example.service.LockScreenActivity

private data class PermissionCheckItem(
    val id: String,
    val title: String,
    val reason: String,
    val icon: ImageVector,
    val granted: Boolean,
    val onGrant: () -> Unit
)

@SuppressLint("BatteryLife")
@Composable
fun OnboardingScreen(
    state: LockFlowUiState,
    viewModel: LockFlowViewModel,
    onBack: () -> Unit,
    onFinish: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var refreshTick by remember { mutableIntStateOf(0) }
    var replaceWarningAccepted by remember { mutableStateOf(state.settings.replaceModeConfirmed) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refreshTick++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val locationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { refreshTick++ }
    val calendarLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { refreshTick++ }
    val notificationPostLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { refreshTick++ }

    val isDeviceSecure = remember(refreshTick) {
        val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        km?.isDeviceSecure == true
    }

    val items = remember(refreshTick) {
        val hasAccessibility = LockAccessibilityService.isEnabledInSettings(context) ||
            LockAccessibilityService.instance != null
        val hasOverlay = Settings.canDrawOverlays(context)
        val hasNotifAccess = LockNotificationListenerService.hasAccess(context)
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val hasBattery = pm?.isIgnoringBatteryOptimizations(context.packageName) == true
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        val hasFullScreen = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            nm?.canUseFullScreenIntent() == true
        } else true
        val hasLocation = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val hasCalendar = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CALENDAR
        ) == PackageManager.PERMISSION_GRANTED

        listOf(
            PermissionCheckItem(
                id = "accessibility",
                title = "Instant Lock Overlay (Accessibility)",
                reason = "Fastest zero-flash path. Keeps a hidden overlay pre-attached so SCREEN_OFF covers before wake. Never reads passwords.",
                icon = Icons.Rounded.AccessibilityNew,
                granted = hasAccessibility,
                onGrant = {
                    runCatching { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
                }
            ),
            PermissionCheckItem(
                id = "overlay",
                title = "Display over other apps",
                reason = "Backup path when Accessibility is off. Exempts fallback lock activity launch on Android 10–15.",
                icon = Icons.Rounded.Layers,
                granted = hasOverlay,
                onGrant = {
                    val intent = Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:${context.packageName}")
                    )
                    runCatching { context.startActivity(intent) }
                }
            ),
            PermissionCheckItem(
                id = "notif",
                title = "Notification & Media access",
                reason = "Shows grouped notifications and detects active music sessions with album art controls.",
                icon = Icons.Rounded.NotificationsActive,
                granted = hasNotifAccess,
                onGrant = {
                    runCatching { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
                }
            ),
            PermissionCheckItem(
                id = "battery",
                title = "Battery optimization exemption",
                reason = "Prevents aggressive OEM background killing so your lock screen stays pre-warmed.",
                icon = Icons.Rounded.BatteryChargingFull,
                granted = hasBattery,
                onGrant = {
                    val intent = Intent(
                        Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                        Uri.parse("package:${context.packageName}")
                    )
                    runCatching { context.startActivity(intent) }
                }
            ),
            PermissionCheckItem(
                id = "fullscreen",
                title = "Full-screen intents",
                reason = "System-approved fallback notification if direct background launch is restricted.",
                icon = Icons.Rounded.OpenInFull,
                granted = hasFullScreen,
                onGrant = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                        val intent = Intent(
                            Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                            Uri.parse("package:${context.packageName}")
                        )
                        runCatching { context.startActivity(intent) }
                    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        notificationPostLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
            ),
            PermissionCheckItem(
                id = "location",
                title = "Coarse location (Weather)",
                reason = "Optional. Fetches cached Open-Meteo weather in background (no API key).",
                icon = Icons.Rounded.LocationOn,
                granted = hasLocation,
                onGrant = { locationLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION) }
            ),
            PermissionCheckItem(
                id = "calendar",
                title = "Calendar read (Next event)",
                reason = "Optional. Displays your next upcoming event in the widgets row.",
                icon = Icons.Rounded.CalendarMonth,
                granted = hasCalendar,
                onGrant = { calendarLauncher.launch(Manifest.permission.READ_CALENDAR) }
            )
        )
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
                IconButton(onClick = onBack, modifier = Modifier.testTag("onboarding_back")) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White)
                }
                Text("Setup & Lock Mode", style = MaterialTheme.typography.titleLarge, color = Color.White)
                Spacer(modifier = Modifier.size(48.dp))
            }

            Spacer(modifier = Modifier.height(6.dp))

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Platform Truth banner
                FrostedGlassSurface(
                    shape = RoundedCornerShape(22.dp),
                    tintOverlay = LockFlowTokens.ElectricIce
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            "How Android Lock Screen Replacement Works",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = Color.White
                        )
                        Text(
                            "Apps cannot delete the system keyguard. LockFlow makes it invisible either by covering it instantly before wake (Fast Cover) or while system lock is set to None/Swipe (Replace Mode). LockFlow never reads your real PIN.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.8f)
                        )
                    }
                }

                // Mode comparison cards
                Text("Choose Your Mode", style = MaterialTheme.typography.titleMedium, color = Color.White)
                LockMode.entries.forEach { mode ->
                    val selected = state.settings.lockMode == mode
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .background(if (selected) LockFlowTokens.ElectricIce.copy(alpha = 0.16f) else LockFlowTokens.MidnightSlate)
                            .border(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) LockFlowTokens.ElectricIce else Color.White.copy(alpha = 0.12f),
                                shape = RoundedCornerShape(20.dp)
                            )
                            .clickable {
                                if (mode == LockMode.REPLACE) {
                                    viewModel.setLockMode(mode, replaceConfirmed = replaceWarningAccepted)
                                } else {
                                    viewModel.setLockMode(mode)
                                }
                            }
                            .padding(14.dp)
                            .testTag("mode_${mode.name.lowercase()}")
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(mode.displayName, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = Color.White)
                                Text(
                                    text = when (mode) {
                                        LockMode.FAST_COVER -> "Secure • Recommended"
                                        LockMode.REPLACE -> "Cosmetic Only"
                                        LockMode.ADVANCED -> "Root / Shizuku"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = when (mode) {
                                        LockMode.FAST_COVER -> LockFlowTokens.MintOk
                                        LockMode.REPLACE -> LockFlowTokens.WarmAmber
                                        LockMode.ADVANCED -> LockFlowTokens.SoftIndigo
                                    }
                                )
                            }
                            Text(mode.summary, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.74f))
                        }
                    }
                }

                // Guided Replace Mode section when selected
                if (state.settings.lockMode == LockMode.REPLACE) {
                    FrostedGlassSurface(
                        shape = RoundedCornerShape(22.dp),
                        tintOverlay = LockFlowTokens.WarmAmber
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Rounded.Warning, contentDescription = null, tint = LockFlowTokens.WarmAmber)
                                Text("Replace Mode Setup", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = Color.White)
                            }
                            Text(
                                "Your phone is no longer protected by a system PIN. Anyone can bypass this screen.",
                                style = MaterialTheme.typography.bodySmall,
                                color = LockFlowTokens.WarmAmber
                            )
                            Text(
                                if (isDeviceSecure) "System lock detected: SECURE (PIN/Pattern/Biometric active). Set to None or Swipe for seamless Replace Mode."
                                else "System lock detected: NONE / SWIPE. Ready for seamless Replace Mode.",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isDeviceSecure) Color.White else LockFlowTokens.MintOk
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(
                                    checked = replaceWarningAccepted,
                                    onCheckedChange = {
                                        replaceWarningAccepted = it
                                        viewModel.setLockMode(LockMode.REPLACE, replaceConfirmed = it)
                                    }
                                )
                                Text(
                                    "I understand Replace Mode is not device security.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FrostedPillButton(
                                    text = "Security Settings",
                                    leadingIcon = Icons.Rounded.Security,
                                    onClick = {
                                        runCatching { context.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS)) }
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                                FrostedPillButton(
                                    text = "Lock & Check",
                                    leadingIcon = Icons.Rounded.PlayArrow,
                                    emphasized = true,
                                    onClick = {
                                        runCatching { context.startActivity(Intent(context, LockScreenActivity::class.java)) }
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                Text("Permissions Checklist", style = MaterialTheme.typography.titleMedium, color = Color.White)
                items.forEach { item ->
                    FrostedGlassSurface(
                        shape = RoundedCornerShape(22.dp),
                        modifier = Modifier.fillMaxWidth(),
                        tintOverlay = if (item.granted) LockFlowTokens.MintOk else Color.Transparent
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.1f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(item.icon, contentDescription = null, tint = LockFlowTokens.ElectricIce)
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.title, style = MaterialTheme.typography.titleSmall, color = Color.White)
                                Text(item.reason, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.72f))
                            }
                            if (item.granted) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = "Granted", tint = LockFlowTokens.MintOk)
                            } else {
                                FrostedPillButton(text = "Grant", onClick = item.onGrant, testTag = "grant_${item.id}")
                            }
                        }
                    }
                }

                // OEM autostart guidance
                FrostedGlassSurface(shape = RoundedCornerShape(22.dp)) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text("OEM Autostart & Wake Speed Tips", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = Color.White)
                        Text(
                            "• Xiaomi / HyperOS: Enable Autostart, lock in Recents, Battery = No Restrictions.\n" +
                                "• Oppo / Realme / ColorOS: Enable Auto-launch and Allow Background Activity.\n" +
                                "• Vivo / OriginOS: Enable High Background Power Consumption & Autostart.\n" +
                                "• Samsung One UI: Set Battery to Unrestricted & remove from Sleeping Apps.\n" +
                                "• Huawei / EMUI: Disable Manage Automatically in App Launch.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.76f)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            FrostedPillButton(
                text = "Continue to LockFlow",
                emphasized = true,
                onClick = onFinish,
                modifier = Modifier.fillMaxWidth(),
                testTag = "onboarding_done_button"
            )
        }
    }
}
