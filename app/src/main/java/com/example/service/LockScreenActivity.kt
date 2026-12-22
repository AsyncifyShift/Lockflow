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
import android.view.View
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
 * Parallel zero-lag unlock handoff:
 *  - Calls KeyguardManager.requestDismissKeyguard() immediately as swipe-up STARTS
 *    (not after animations finish) so Android prepares the real system PIN screen in parallel.
 *  - Immediately suspends RenderEffect blur and hides the cosmetic decor view (alpha=0, GONE)
 *    before transitioning so two expensive blurred windows never stack.
 *  - Measures swipe-start -> keyguard-visible with Choreographer + Trace dropped-frame tracking.
 *  - On onDismissError/onDismissCancelled, immediately restores clean visible state.
 */
class LockScreenActivity : ComponentActivity() {

    private lateinit var viewModel: LockFlowViewModel
    private var volUpPressed = false
    private var volDownPressed = false
    private var dismissRequested = false
    private var monitoringSwipeFrames = false
    private val escapeHandler = Handler(Looper.getMainLooper())
    private val escapeRunnable = Runnable {
        if (volUpPressed && volDownPressed) {
            viewModel.setSafeMode(true)
            dismissAndFinish(LockMode.REPLACE)
        }
    }

    private val swipeFrameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!monitoringSwipeFrames) return
            val container = LockFlowApplication.from(this@LockScreenActivity)
            container.perfMetrics.recordSwipeFrame(frameTimeNanos)
            Choreographer.getInstance().postFrameCallback(this)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
        enableEdgeToEdge()
        configureLockWindowFlags()

        val container = LockFlowApplication.from(this)

        // Helper trampoline launched by Accessibility overlay after overlay has already been detached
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
                    onUnlockSwipeStart = { beginParallelKeyguardHandoff(state.settings.lockMode) },
                    onUnlockSwipe = { dismissAndFinish(state.settings.lockMode) },
                    onCancelUnlock = { restoreAfterCancelledUnlock() },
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
        stopSwipeFrameMonitor()
        if (::viewModel.isInitialized) {
            viewModel.stopParallax()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        stopSwipeFrameMonitor()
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

    private fun startSwipeFrameMonitor() {
        val container = LockFlowApplication.from(this)
        container.perfMetrics.markSwipeStart()
        monitoringSwipeFrames = true
        Choreographer.getInstance().postFrameCallback(swipeFrameCallback)
    }

    private fun stopSwipeFrameMonitor() {
        monitoringSwipeFrames = false
        Choreographer.getInstance().removeFrameCallback(swipeFrameCallback)
    }

    private fun beginParallelKeyguardHandoff(mode: LockMode) {
        if (mode == LockMode.REPLACE) {
            finishWithoutTransition()
            return
        }
        if (dismissRequested) return
        dismissRequested = true
        startSwipeFrameMonitor()
        if (::viewModel.isInitialized) {
            // Immediately suspend any RenderEffect blur modifier before keyguard transition starts
            viewModel.setKeyguardHandoffActive(true)
        }
        // Call requestDismissKeyguard IMMEDIATELY so Android prepares system PIN screen in parallel
        requestSystemDismiss()
    }

    private fun dismissAndFinish(mode: LockMode) {
        if (mode == LockMode.REPLACE) {
            finishWithoutTransition()
            return
        }
        if (dismissRequested) return
        dismissRequested = true
        startSwipeFrameMonitor()
        if (::viewModel.isInitialized) {
            viewModel.setKeyguardHandoffActive(true)
        }
        requestSystemDismiss()
    }

    private fun requestSystemDismiss() {
        val container = LockFlowApplication.from(this)
        val km = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        if (km != null && km.isKeyguardLocked && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            // Hide cosmetic surface immediately so two heavy windows do not stack while real keyguard draws
            val contentRoot = window.decorView.findViewById<View>(android.R.id.content)
            contentRoot?.apply {
                animate().cancel()
                alpha = 0f
                visibility = View.GONE
            }

            km.requestDismissKeyguard(
                this,
                object : KeyguardManager.KeyguardDismissCallback() {
                    override fun onDismissSucceeded() {
                        stopSwipeFrameMonitor()
                        container.perfMetrics.markKeyguardHandoffComplete("activity")
                        finishWithoutTransition()
                    }

                    override fun onDismissError() {
                        stopSwipeFrameMonitor()
                        container.perfMetrics.cancelSwipeTrace()
                        restoreAfterCancelledUnlock()
                    }

                    override fun onDismissCancelled() {
                        stopSwipeFrameMonitor()
                        container.perfMetrics.cancelSwipeTrace()
                        if (intent?.getBooleanExtra(EXTRA_DISMISS_ONLY, false) == true) {
                            finishWithoutTransition()
                        } else {
                            restoreAfterCancelledUnlock()
                        }
                    }
                }
            )
        } else {
            stopSwipeFrameMonitor()
            container.perfMetrics.markKeyguardHandoffComplete("unlocked")
            finishWithoutTransition()
        }
    }

    private fun restoreAfterCancelledUnlock() {
        dismissRequested = false
        stopSwipeFrameMonitor()
        val contentRoot = window.decorView.findViewById<View>(android.R.id.content)
        contentRoot?.apply {
            animate().cancel()
            visibility = View.VISIBLE
            alpha = 1f
        }
        if (::viewModel.isInitialized) {
            viewModel.restoreFromCancelledUnlock()
        }
    }

    private fun finishWithoutTransition() {
        dismissRequested = false
        finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
    }

    companion object {
        const val EXTRA_DISMISS_ONLY = "extra_dismiss_only"
    }
}
