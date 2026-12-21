package com.example.service

import android.app.KeyguardManager
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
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
import com.example.core.theme.LockFlowTheme
import com.example.editor.LockScreenCanvas

/**
 * Custom lock screen activity shown over the system keyguard via
 * setShowWhenLocked(true) and setTurnScreenOn(true).
 * Never reads or replaces the real PIN/pattern/biometric lock.
 * Safe-mode escape: hold Volume Up + Volume Down together for ~2 seconds.
 */
class LockScreenActivity : ComponentActivity() {

    private lateinit var viewModel: LockFlowViewModel
    private var volUpPressed = false
    private var volDownPressed = false
    private val escapeHandler = Handler(Looper.getMainLooper())
    private val escapeRunnable = Runnable {
        if (volUpPressed && volDownPressed) {
            viewModel.setSafeMode(true)
            dismissAndFinish()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        configureLockWindowFlags()

        val container = LockFlowApplication.from(this)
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
                    onUnlockSwipe = { dismissAndFinish() },
                    onDoubleTapSleep = { finish() }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.startParallax()
        viewModel.refreshMedia()
        viewModel.refreshWidgets()
    }

    override fun onPause() {
        super.onPause()
        viewModel.stopParallax()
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
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    private fun dismissAndFinish() {
        val km = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        if (km != null && km.isKeyguardLocked && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            km.requestDismissKeyguard(
                this,
                object : KeyguardManager.KeyguardDismissCallback() {
                    override fun onDismissSucceeded() = finish()
                    override fun onDismissCancelled() = Unit
                }
            )
        } else {
            finish()
        }
    }
}
