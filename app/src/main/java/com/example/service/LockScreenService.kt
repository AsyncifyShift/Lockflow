package com.example.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.core.LockFlowApplication
import com.example.core.model.LockMode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Foreground service keeping LockFlow warm and ready BEFORE the screen turns on.
 *
 * Registers dynamically for:
 *  - ACTION_SCREEN_OFF: immediately prepares & shows persistent overlay (or fallback activity) while screen is dark.
 *  - ACTION_SCREEN_ON: starts first-frame Choreographer measurement and fades overlay over keyguard if needed.
 *  - ACTION_USER_PRESENT: hides the overlay cleanly once the user unlocks the device.
 *  - ACTION_TIME_TICK: refreshes the pre-rendered minute composite bitmap.
 *  - ACTION_CONFIGURATION_CHANGED: invalidates/refreshes composite on orientation or display changes.
 */
class LockScreenService : Service() {

    private var screenReceiver: BroadcastReceiver? = null

    override fun onCreate() {
        super.onCreate()
        createChannels()
        val notification = buildServiceNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        registerScreenReceiver()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            LockAccessibilityService.instance?.hideOverlay(immediate = true)
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    override fun onDestroy() {
        super.onDestroy()
        LockAccessibilityService.instance?.hideOverlay(immediate = true)
        screenReceiver?.let {
            runCatching { unregisterReceiver(it) }
        }
        screenReceiver = null
        val container = LockFlowApplication.from(this)
        container.mediaSessionController.release()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun registerScreenReceiver() {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                val container = LockFlowApplication.from(this@LockScreenService)
                when (intent?.action) {
                    Intent.ACTION_SCREEN_OFF -> {
                        container.perfMetrics.markScreenOffStart()
                        container.appScope.launch {
                            val settings = container.preferences.settingsFlow.first()
                            if (settings.enabled && !settings.safeMode) {
                                handleScreenOffCover(settings.lockMode)
                            }
                        }
                    }

                    Intent.ACTION_SCREEN_ON -> {
                        container.perfMetrics.markScreenOnStart()
                        container.appScope.launch {
                            val settings = container.preferences.settingsFlow.first()
                            if (settings.enabled && !settings.safeMode) {
                                val a11yEnabled = LockAccessibilityService.isEnabledInSettings(this@LockScreenService)
                                val canOverlay = Settings.canDrawOverlays(this@LockScreenService)
                                if (!a11yEnabled || !canOverlay) {
                                    LockAccessibilityService.instance?.hideOverlay(immediate = true, detachForKeyguard = true)
                                    return@launch
                                }
                                val a11y = LockAccessibilityService.instance
                                if (a11y != null) {
                                    a11y.fadeOverKeyguardOnWake()
                                } else {
                                    launchFallbackActivity()
                                }
                            }
                        }
                    }

                    Intent.ACTION_USER_PRESENT -> {
                        LockAccessibilityService.instance?.hideOverlay(immediate = true)
                    }

                    Intent.ACTION_TIME_TICK,
                    Intent.ACTION_CONFIGURATION_CHANGED -> {
                        LockAccessibilityService.instance?.refreshClockComposite()
                    }
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_CONFIGURATION_CHANGED)
        }
        registerReceiver(receiver, filter)
        screenReceiver = receiver
    }

    private fun handleScreenOffCover(mode: LockMode) {
        val a11yEnabled = LockAccessibilityService.isEnabledInSettings(this)
        val canOverlay = Settings.canDrawOverlays(this)

        // Strict reliability rule: if Accessibility OR overlay permission is off, behave as if
        // LockFlow is completely off — show only the real system lock screen with no cosmetic overlay.
        if (!a11yEnabled || !canOverlay) {
            LockAccessibilityService.instance?.hideOverlay(immediate = true, detachForKeyguard = true)
            postPermissionRevokedNotification()
            return
        }

        val a11y = LockAccessibilityService.instance
        if (a11y != null) {
            a11y.showOverlayOnScreenOff()
        } else {
            launchFallbackActivity()
        }
    }

    private fun launchFallbackActivity() {
        val lockIntent = Intent(this, LockScreenActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_NO_ANIMATION
            )
        }

        val canOverlay = Settings.canDrawOverlays(this)
        if (canOverlay) {
            runCatching { startActivity(lockIntent) }
                .onFailure { postFullScreenFallback(lockIntent) }
        } else {
            postFullScreenFallback(lockIntent)
        }
    }

    private fun postFullScreenFallback(lockIntent: Intent) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val pi = PendingIntent.getActivity(
            this,
            901,
            lockIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val n = NotificationCompat.Builder(this, FULLSCREEN_CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(getString(R.string.fullscreen_notification_title))
            .setContentText(getString(R.string.fullscreen_notification_text))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setFullScreenIntent(pi, true)
            .setAutoCancel(true)
            .build()
        nm.notify(FULLSCREEN_NOTIFICATION_ID, n)
    }

    private fun postPermissionRevokedNotification() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val pi = PendingIntent.getActivity(
            this,
            902,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val n = NotificationCompat.Builder(this, REVOKED_CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(getString(R.string.revoked_notification_title))
            .setContentText(getString(R.string.revoked_notification_text))
            .setStyle(NotificationCompat.BigTextStyle().bigText(getString(R.string.revoked_notification_text)))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()
        nm.notify(REVOKED_NOTIFICATION_ID, n)
    }

    private fun createChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            nm.createNotificationChannel(
                NotificationChannel(
                    SERVICE_CHANNEL_ID,
                    getString(R.string.service_channel_name),
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = getString(R.string.service_channel_desc)
                    setShowBadge(false)
                }
            )
            nm.createNotificationChannel(
                NotificationChannel(
                    FULLSCREEN_CHANNEL_ID,
                    getString(R.string.fullscreen_channel_name),
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = getString(R.string.fullscreen_channel_desc)
                }
            )
            nm.createNotificationChannel(
                NotificationChannel(
                    REVOKED_CHANNEL_ID,
                    getString(R.string.revoked_channel_name),
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = getString(R.string.revoked_channel_desc)
                }
            )
        }
    }

    private fun buildServiceNotification() = NotificationCompat.Builder(this, SERVICE_CHANNEL_ID)
        .setSmallIcon(R.mipmap.ic_launcher)
        .setContentTitle(getString(R.string.service_notification_title))
        .setContentText(getString(R.string.service_notification_text))
        .setOngoing(true)
        .setPriority(NotificationCompat.PRIORITY_LOW)
        .setContentIntent(
            PendingIntent.getActivity(
                this,
                900,
                Intent(this, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        )
        .build()

    companion object {
        const val SERVICE_CHANNEL_ID = "lockflow_service_channel"
        const val FULLSCREEN_CHANNEL_ID = "lockflow_fullscreen_channel"
        const val REVOKED_CHANNEL_ID = "lockflow_revoked_channel"
        const val NOTIFICATION_ID = 4101
        const val FULLSCREEN_NOTIFICATION_ID = 4102
        const val REVOKED_NOTIFICATION_ID = 4103
        const val ACTION_STOP = "com.example.lockflow.ACTION_STOP"

        fun start(context: Context) {
            val intent = Intent(context, LockScreenService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, LockScreenService::class.java).apply { action = ACTION_STOP }
            context.stopService(intent)
        }
    }
}
