package com.example.service

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.TextUtils
import android.util.Log
import android.view.Choreographer
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.example.core.LockFlowApplication
import com.example.core.LockFlowViewModel
import com.example.core.model.LockMode
import com.example.core.theme.LockFlowTheme
import com.example.editor.LockScreenCanvas
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Persistent zero-launch TYPE_ACCESSIBILITY_OVERLAY service.
 *
 * Reliability & zero-lag guarantees:
 * - Strictly disabled if Accessibility OR overlay permission is revoked (falls back cleanly
 *   to the real system lock screen with no cosmetic overlay).
 * - Before launching the real keyguard dismissal transition, sets alpha=0, View.GONE, AND
 *   detaches the overlay view synchronously via WindowManager.removeViewImmediate so it cannot
 *   force an extra composition pass / stutter during the system PIN screen animation.
 */
class LockAccessibilityService : AccessibilityService() {

    private var windowManager: WindowManager? = null
    private var overlayView: ComposeView? = null
    private var overlayLifecycle: OverlayLifecycleOwner? = null
    private lateinit var viewModel: LockFlowViewModel

    private var volUpDown = false
    private var volDownDown = false
    private val escapeHandler = Handler(Looper.getMainLooper())
    private val escapeRunnable = Runnable {
        if (volUpDown && volDownDown) {
            LockFlowApplication.from(this).appScope.launch {
                LockFlowApplication.from(this@LockAccessibilityService).preferences.activateSafeMode()
            }
            hideOverlay(immediate = true, detachForKeyguard = true)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        _isConnected.value = true
        windowManager = getSystemService(Context.WINDOW_SERVICE) as? WindowManager

        val app = application as LockFlowApplication
        val container = app.container
        overlayLifecycle = OverlayLifecycleOwner().apply {
            onCreate()
            onResume()
        }
        viewModel = ViewModelProvider(
            overlayLifecycle!!.viewModelStore,
            LockFlowViewModel.Factory(app, container)
        )[LockFlowViewModel::class.java]

        if (hasRequiredPermissions()) {
            attachPersistentOverlayIfNeeded()
        }
        Log.i(TAG, "LockAccessibilityService connected (overlayReady=${overlayView != null}).")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() {
        hideOverlay(immediate = true, detachForKeyguard = true)
    }

    override fun onKeyEvent(event: KeyEvent?): Boolean {
        if (event == null || !_isOverlayVisible.value) return false
        if (event.action == KeyEvent.ACTION_DOWN) {
            if (event.keyCode == KeyEvent.KEYCODE_VOLUME_UP) volUpDown = true
            if (event.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) volDownDown = true
            if (volUpDown && volDownDown) {
                escapeHandler.removeCallbacks(escapeRunnable)
                escapeHandler.postDelayed(escapeRunnable, 1800L)
                return true
            }
        } else if (event.action == KeyEvent.ACTION_UP) {
            if (event.keyCode == KeyEvent.KEYCODE_VOLUME_UP) volUpDown = false
            if (event.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) volDownDown = false
            escapeHandler.removeCallbacks(escapeRunnable)
        }
        return false
    }

    override fun onDestroy() {
        super.onDestroy()
        escapeHandler.removeCallbacks(escapeRunnable)
        detachOverlay()
        overlayLifecycle?.onDestroy()
        overlayLifecycle = null
        if (instance === this) instance = null
        _isConnected.value = false
        _isOverlayVisible.value = false
    }

    private fun hasRequiredPermissions(): Boolean {
        return isEnabledInSettings(this) && Settings.canDrawOverlays(this)
    }

    private fun attachPersistentOverlayIfNeeded() {
        if (overlayView != null || windowManager == null) return
        if (!hasRequiredPermissions()) return
        val owner = overlayLifecycle ?: return

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
            windowAnimations = 0
        }

        val view = ComposeView(this).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setViewTreeLifecycleOwner(owner)
            setViewTreeViewModelStoreOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            alpha = 0f
            visibility = View.GONE
            setContent {
                OverlayRootContent()
            }
        }

        runCatching {
            windowManager?.addView(view, params)
            overlayView = view
        }.onFailure { err ->
            Log.e(TAG, "Failed to attach persistent accessibility overlay", err)
        }
    }

    @Composable
    private fun OverlayRootContent() {
        LockFlowTheme(darkTheme = true) {
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            val tilt by viewModel.parallaxTilt.collectAsStateWithLifecycle()
            LockScreenCanvas(
                state = state,
                viewModel = viewModel,
                parallaxTilt = tilt,
                isRealLockActivity = true,
                onUnlockSwipeStart = { handleOverlayUnlock(state.settings.lockMode) },
                onUnlockSwipe = { handleOverlayUnlock(state.settings.lockMode) },
                onCancelUnlock = { viewModel.restoreFromCancelledUnlock() },
                onDoubleTapSleep = { hideOverlay(immediate = false) },
                onEmergencyClick = {
                    hideOverlay(immediate = true, detachForKeyguard = true)
                    ShortcutExecutor.openEmergencyDialer(null, this@LockAccessibilityService)
                }
            )
        }
    }

    private fun handleOverlayUnlock(mode: LockMode) {
        val container = LockFlowApplication.from(this)
        if (mode == LockMode.REPLACE) {
            // No secure keyguard underneath; hide cleanly.
            viewModel.restoreFromCancelledUnlock()
            hideOverlay(immediate = false, detachForKeyguard = false)
            return
        }

        // Fast Cover / Advanced Mode:
        // 1) Immediately mark swipe trace & suspend blur modifiers
        container.perfMetrics.markSwipeStart()
        viewModel.setKeyguardHandoffActive(true)
        // 2) Set alpha=0, View.GONE AND detach overlay synchronously via WindowManager
        //    so no extra composition pass slows the real keyguard transition!
        hideOverlay(immediate = true, detachForKeyguard = true)
        // 3) Launch trampoline activity solely to invoke requestDismissKeyguard()
        val intent = Intent(this, LockScreenActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_NO_ANIMATION
            )
            putExtra(LockScreenActivity.EXTRA_DISMISS_ONLY, true)
        }
        runCatching { startActivity(intent) }
        container.perfMetrics.markKeyguardHandoffComplete("accessibility_detach")
    }

    fun showOverlayOnScreenOff() {
        // Strict reliability rule: if either Accessibility or Overlay permission is off, stay fully off.
        if (!hasRequiredPermissions()) {
            detachOverlay()
            _isOverlayVisible.value = false
            return
        }

        val view = overlayView ?: run {
            attachPersistentOverlayIfNeeded()
            overlayView
        } ?: return

        val container = LockFlowApplication.from(this)
        viewModel.restoreFromCancelledUnlock()
        viewModel.refreshMedia()
        viewModel.refreshWidgets()
        viewModel.preRenderCurrentComposite()

        Handler(Looper.getMainLooper()).post {
            view.visibility = View.VISIBLE
            view.alpha = 1f
            _isOverlayVisible.value = true
            Choreographer.getInstance().postFrameCallback {
                container.perfMetrics.markScreenOffReady()
            }
        }
    }

    fun fadeOverKeyguardOnWake() {
        if (!hasRequiredPermissions()) {
            detachOverlay()
            _isOverlayVisible.value = false
            return
        }
        val view = overlayView ?: run {
            attachPersistentOverlayIfNeeded()
            overlayView
        } ?: return
        val container = LockFlowApplication.from(this)
        Handler(Looper.getMainLooper()).post {
            if (view.visibility != View.VISIBLE) {
                view.alpha = 0f
                view.visibility = View.VISIBLE
                view.animate().alpha(1f).setDuration(90L).start()
                _isOverlayVisible.value = true
            }
            Choreographer.getInstance().postFrameCallback {
                val hit = container.compositeCache.latestComposite != null
                container.perfMetrics.markFirstFrameDrawn("accessibility_overlay", hit)
            }
        }
    }

    fun hideOverlay(immediate: Boolean = true, detachForKeyguard: Boolean = false) {
        val runHide = {
            overlayView?.let { view ->
                view.animate().cancel()
                if (immediate) {
                    view.alpha = 0f
                    view.visibility = View.GONE
                    _isOverlayVisible.value = false
                    if (detachForKeyguard) {
                        detachOverlay()
                    }
                } else {
                    view.animate()
                        .alpha(0f)
                        .setDuration(140L)
                        .withEndAction {
                            view.visibility = View.GONE
                            _isOverlayVisible.value = false
                            if (detachForKeyguard) {
                                detachOverlay()
                            }
                        }
                        .start()
                }
            }
            Unit
        }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            runHide()
        } else {
            Handler(Looper.getMainLooper()).post(runHide)
        }
    }

    fun refreshClockComposite() {
        if (::viewModel.isInitialized) {
            viewModel.preRenderCurrentComposite()
        }
    }

    private fun detachOverlay() {
        overlayView?.let { v ->
            runCatching {
                v.alpha = 0f
                v.visibility = View.GONE
                windowManager?.removeViewImmediate(v)
            }
        }
        overlayView = null
    }

    private class OverlayLifecycleOwner : LifecycleOwner, ViewModelStoreOwner, SavedStateRegistryOwner {
        private val registry = LifecycleRegistry(this)
        override val viewModelStore = ViewModelStore()
        private val savedStateController = SavedStateRegistryController.create(this)
        override val savedStateRegistry: SavedStateRegistry
            get() = savedStateController.savedStateRegistry
        override val lifecycle: Lifecycle
            get() = registry

        fun onCreate() {
            savedStateController.performRestore(null)
            registry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
            registry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        }

        fun onResume() {
            registry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
        }

        fun onDestroy() {
            registry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
            registry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
            registry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
            viewModelStore.clear()
        }
    }

    companion object {
        private const val TAG = "LockAccessibilitySvc"

        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

        private val _isOverlayVisible = MutableStateFlow(false)
        val isOverlayVisible: StateFlow<Boolean> = _isOverlayVisible.asStateFlow()

        @Volatile
        var instance: LockAccessibilityService? = null
            private set

        fun isEnabledInSettings(context: Context): Boolean {
            val expected = "${context.packageName}/${LockAccessibilityService::class.java.canonicalName}"
            val enabledServices = runCatching {
                Settings.Secure.getString(
                    context.contentResolver,
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
                )
            }.getOrNull() ?: return false
            val splitter = TextUtils.SimpleStringSplitter(':')
            splitter.setString(enabledServices)
            while (splitter.hasNext()) {
                val component = splitter.next()
                if (component.equals(expected, ignoreCase = true) ||
                    component.equals("${context.packageName}/.service.LockAccessibilityService", ignoreCase = true)
                ) {
                    return true
                }
            }
            return false
        }
    }
}
