package com.example.service

import android.app.KeyguardManager
import android.content.Context
import android.graphics.drawable.BitmapDrawable
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Choreographer
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.LockFlowApplication
import com.example.core.LockFlowViewModel
import com.example.core.model.LockMode
import com.example.core.theme.LockFlowTheme
import com.example.editor.LockScreenCanvas

/**
 * Zero-flash fallback lock screen activity shown over the system keyguard via
 * setShowWhenLocked(true) and setTurnScreenOn(true) when the persistent
 * Accessibility overlay is unavailable.
 *
 * Also handles requestDismissKeyguard cleanly when triggered by the overlay in FAST_COVER mode.
 * Safe-mode escape: hold Volume Up + Volume Down together for ~1.8 seconds.
 */
class LockScreenActivity : ComponentActivity() {

    private lateinit var viewModel: LockFlowViewModel
    private var volUpPressed = false
    private var volDownPressed = false
    private val escapeHandler = Handler(Looper.getMainLooper())
    private val escapeRunnable = Runnable {
        if (volUpPressed && volDownPressed) {
            viewModel.setSafeMode(true)
            dismissAndFinish(LockMode.REPLACE)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
        enableEdgeToEdge()
        configureLockWindowFlags()

        val container = LockFlowApplication.from(this)

        // Helper trampoline launched by Accessibility overlay only to call requestDismissKeyguard
        if (intent?.getBooleanExtra(EXTRA_DISMISS_ONLY, false) == true) {
            dismissAndFinish(LockMode.FAST_COVER)
            return
        }

        // Zero-flash startup: paint cached wallpaper JPEG directly onto window background before Compose renders
        val splash = container.compositeCache.loadSplashJpeg()
        if (splash != null) {
            window.setBackgroundDrawable(BitmapDrawable(resources, splash))
        }

        viewModel = ViewModelProvider(
            this,
            LockFlowViewModel.Factory(application, container)
        )[LockFlowViewModel::class.java]

        viewModel.clearCrashStreak()

        setContent {
            LockFlowTheme(darkTheme = true) {
                val state by viewModel.uiState.collectAsStateWithLifecycle()
                val tilt by viewModel.parallaxTilt.collectAsStateWithLifecycle()
                LockScreenCanvas(
                    state = state,
                    viewModel = viewModel,
                    parallaxTilt = tilt,
                    isRealLockActivity = true,
                    onUnlockSwipe = { dismissAndFinish(state.settings.lockMode) },
                    onDoubleTapSleep = { finishWithoutTransition() },
                    onEmergencyClick = {
                        ShortcutExecutor.openEmergencyDialer(this, this)
                    }
                )
            }
        }

        Choreographer.getInstance().postFrameCallback {
            val hit = container.compositeCache.latestComposite != null
            container.perfMetrics.markFirstFrameDrawn("fallback_activity", hit)
        }
    }

    override fun onResume() {
        super.onResume()
        if (::viewModel.isInitialized) {
            viewModel.startParallax()
            viewModel.refreshMedia()
            viewModel.refreshWidgets()
        }
    }

    override fun onPause() {
        super.onPause()
        if (::viewModel.isInitialized) {
            viewModel.stopParallax()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        escapeHandler.removeCallbacks(escapeRunnable)
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_UP) volUpPressed = true
        if (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) volDownPressed = true
        if (volUpPressed && volDownPressed) {
            escapeHandler.removeCallbacks(escapeRunnable)
            escapeHandler.postDelayed(escapeRunnable, 1800L)
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_UP) volUpPressed = false
        if (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) volDownPressed = false
        escapeHandler.removeCallbacks(escapeRunnable)
        return super.onKeyUp(keyCode, event)
    }

    private fun configureLockWindowFlags() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
        window.addFlags(
            WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
        )
    }

    private fun dismissAndFinish(mode: LockMode) {
        if (mode == LockMode.REPLACE) {
            finishWithoutTransition()
            return
        }
        val km = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        if (km != null && km.isKeyguardLocked && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            km.requestDismissKeyguard(
                this,
                object : KeyguardManager.KeyguardDismissCallback() {
                    override fun onDismissSucceeded() = finishWithoutTransition()
                    override fun onDismissCancelled() {
                        if (intent?.getBooleanExtra(EXTRA_DISMISS_ONLY, false) == true) {
                            finishWithoutTransition()
                        }
                    }
                }
            )
        } else {
            finishWithoutTransition()
        }
    }

    private fun finishWithoutTransition() {
        finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
    }

    companion object {
        const val EXTRA_DISMISS_ONLY = "extra_dismiss_only"
    }
}
