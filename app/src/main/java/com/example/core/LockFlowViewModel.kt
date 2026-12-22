package com.example.core

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.model.ClockConfig
import com.example.core.model.DepthConfig
import com.example.core.model.LockFlowSettings
import com.example.core.model.LockMode
import com.example.core.model.LockScreenPage
import com.example.core.model.ShortcutAction
import com.example.core.model.WallpaperConfig
import com.example.core.model.WallpaperSourceType
import com.example.core.model.WidgetItemConfig
import com.example.core.model.defaultPages
import com.example.core.perf.SwipeHandoffSample
import com.example.core.perf.WakeLatencySample
import com.example.core.security.AppLockSecurity
import com.example.music.NowPlayingState
import com.example.notifications.LiveLockNotification
import com.example.notifications.LockNotificationListenerService
import com.example.service.LockScreenService
import com.example.wallpaper.WallpaperPaletteResult
import com.example.wallpaper.WallpaperResources
import com.example.wallpaper.WallpaperTransform
import com.example.widgets.WidgetLiveSnapshot
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class DepthRuntimeState(
    val isSegmenting: Boolean = false,
    val cutoutBitmap: Bitmap? = null,
    val hasSubject: Boolean = true,
    val usedFallbackHeuristic: Boolean = false,
    val overlapRatio: Float = 0.15f,
    val showMaskOverlay: Boolean = false,
    val statusNotice: String? = null
)

data class LockFlowUiState(
    val pages: List<LockScreenPage> = defaultPages(),
    val activePageIndex: Int = 0,
    val settings: LockFlowSettings = LockFlowSettings(),
    val isEditMode: Boolean = false,
    val showBrushEditor: Boolean = false,
    val showFullMusicPlayer: Boolean = false,
    val musicExpanded: Boolean = false,
    val musicInteractionToken: Long = 0L,
    val showCosmeticPasscode: Boolean = false,
    val isHandingOffToKeyguard: Boolean = false,
    val notificationsExpanded: Boolean = false,
    val torchOn: Boolean = false,
    val currentTimeMillis: Long = System.currentTimeMillis(),
    val wallpaperBitmap: Bitmap? = null,
    val blurredBackdrop: Bitmap? = null,
    val palette: WallpaperPaletteResult? = null,
    val depthState: DepthRuntimeState = DepthRuntimeState(),
    val widgetSnapshot: WidgetLiveSnapshot = WidgetLiveSnapshot(),
    val nowPlaying: NowPlayingState = NowPlayingState(),
    val notifications: List<LiveLockNotification> = emptyList(),
    val preRenderedComposite: Bitmap? = null,
    val replaceContentUnlocked: Boolean = false,
    val toastMessage: String? = null
) {
    val activePage: LockScreenPage
        get() = pages.getOrElse(activePageIndex.coerceIn(0, (pages.size - 1).coerceAtLeast(0))) {
            defaultPages().first()
        }

    val isAlbumArtModeActive: Boolean
        get() = activePage.preferAlbumArtMode && (nowPlaying.isActive || isEditMode)

    val depthEffective: Boolean
        get() = activePage.depth.enabled &&
            !settings.reduceEffects &&
            !isAlbumArtModeActive &&
            depthState.hasSubject &&
            depthState.cutoutBitmap != null
}

class LockFlowViewModel(
    application: Application,
    private val container: LockFlowContainer
) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(LockFlowUiState())
    val uiState: StateFlow<LockFlowUiState> = _uiState.asStateFlow()

    val parallaxTilt: StateFlow<Offset> = container.parallaxSensorController.tiltOffset
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(4000), Offset.Zero)

    val lastScreenOffToReadyMs: StateFlow<Long> = container.perfMetrics.lastScreenOffToReadyMs
    val lastScreenOnToFrameMs: StateFlow<Long> = container.perfMetrics.lastScreenOnToFrameMs
    val lastSwipeHandoffMs: StateFlow<Long> = container.perfMetrics.lastSwipeHandoffMs
    val lastSwipeDroppedFrames: StateFlow<Int> = container.perfMetrics.lastSwipeDroppedFrames
    val latencySamples: StateFlow<List<WakeLatencySample>> = container.perfMetrics.samples
    val swipeSamples: StateFlow<List<SwipeHandoffSample>> = container.perfMetrics.swipeSamples

    private var savedPagesBackup: List<LockScreenPage> = emptyList()
    private var loadedWallpaperKey: String? = null

    init {
        viewModelScope.launch {
            container.preferences.pagesFlow.collectLatest { pages ->
                if (!_uiState.value.isEditMode) {
                    val idx = _uiState.value.activePageIndex.coerceIn(0, (pages.size - 1).coerceAtLeast(0))
                    _uiState.value = _uiState.value.copy(pages = pages, activePageIndex = idx)
                    loadWallpaperAndDepthForCurrentPage()
                }
            }
        }

        viewModelScope.launch {
            container.preferences.settingsFlow.collectLatest { settings ->
                val idx = settings.activePageIndex.coerceIn(0, (_uiState.value.pages.size - 1).coerceAtLeast(0))
                _uiState.value = _uiState.value.copy(settings = settings, activePageIndex = idx)
                loadWallpaperAndDepthForCurrentPage()
            }
        }

        viewModelScope.launch {
            LockNotificationListenerService.liveNotifications.collectLatest { list ->
                _uiState.value = _uiState.value.copy(notifications = list)
            }
        }

        viewModelScope.launch {
            container.mediaSessionController.state.collectLatest { media ->
                _uiState.value = _uiState.value.copy(nowPlaying = media)
            }
        }

        startClockTicker()
        refreshWidgets()
    }

    private fun startClockTicker() {
        viewModelScope.launch {
            while (true) {
                val now = System.currentTimeMillis()
                _uiState.value = _uiState.value.copy(currentTimeMillis = now)
                preRenderCurrentComposite()
                val showSeconds = _uiState.value.activePage.clock.showSeconds
                val waitMs = if (showSeconds) {
                    1000L - (now % 1000L)
                } else {
                    60_000L - (now % 60_000L)
                }
                delay(waitMs.coerceAtLeast(250L))
            }
        }
    }

    fun refreshWidgets(forceWeather: Boolean = false) {
        viewModelScope.launch {
            val snap = container.widgetDataProvider.loadSnapshot(forceWeather)
            _uiState.value = _uiState.value.copy(widgetSnapshot = snap)
        }
    }

    fun refreshMedia() {
        container.mediaSessionController.refreshSessions()
    }

    fun startParallax() {
        if (!_uiState.value.settings.reduceEffects) {
            container.parallaxSensorController.start()
        }
    }

    fun stopParallax() {
        container.parallaxSensorController.stop()
    }

    fun selectPage(index: Int) {
        val pages = _uiState.value.pages
        if (pages.isEmpty()) return
        val safeIdx = index.coerceIn(0, pages.lastIndex)
        _uiState.value = _uiState.value.copy(activePageIndex = safeIdx)
        if (!_uiState.value.isEditMode) {
            viewModelScope.launch {
                container.preferences.updateSettings { it.copy(activePageIndex = safeIdx) }
            }
        }
        loadWallpaperAndDepthForCurrentPage(forceReload = true)
    }

    fun enterEditMode() {
        savedPagesBackup = _uiState.value.pages.map { it.copy() }
        _uiState.value = _uiState.value.copy(
            isEditMode = true,
            notificationsExpanded = false,
            showFullMusicPlayer = false
        )
    }

    fun cancelEditMode() {
        val restored = if (savedPagesBackup.isNotEmpty()) savedPagesBackup else _uiState.value.pages
        val safeIdx = _uiState.value.activePageIndex.coerceIn(0, restored.lastIndex)
        _uiState.value = _uiState.value.copy(
            pages = restored,
            activePageIndex = safeIdx,
            isEditMode = false,
            showBrushEditor = false,
            depthState = _uiState.value.depthState.copy(showMaskOverlay = false)
        )
        loadWallpaperAndDepthForCurrentPage(forceReload = true)
    }

    fun commitEditMode() {
        val currentPages = _uiState.value.pages
        val activeIdx = _uiState.value.activePageIndex
        _uiState.value = _uiState.value.copy(
            isEditMode = false,
            showBrushEditor = false,
            depthState = _uiState.value.depthState.copy(showMaskOverlay = false)
        )
        viewModelScope.launch {
            container.preferences.savePages(currentPages)
            container.preferences.updateSettings { it.copy(activePageIndex = activeIdx) }
        }
        showToast("Lock screen saved")
    }

    fun updateActivePage(transform: (LockScreenPage) -> LockScreenPage) {
        val state = _uiState.value
        val updated = state.pages.toMutableList()
        if (state.activePageIndex !in updated.indices) return
        updated[state.activePageIndex] = transform(updated[state.activePageIndex])
        _uiState.value = state.copy(pages = updated)
    }

    fun updateWallpaperConfig(transform: (WallpaperConfig) -> WallpaperConfig) {
        updateActivePage { it.copy(wallpaper = transform(it.wallpaper)) }
    }

    fun updateClockConfig(transform: (ClockConfig) -> ClockConfig) {
        updateActivePage { it.copy(clock = transform(it.clock)) }
    }

    fun updateDepthConfig(transform: (DepthConfig) -> DepthConfig) {
        updateActivePage { it.copy(depth = transform(it.depth)) }
    }

    fun updateWidgets(widgets: List<WidgetItemConfig>) {
        updateActivePage { it.copy(widgets = widgets) }
    }

    fun updateShortcuts(left: ShortcutAction, right: ShortcutAction) {
        updateActivePage { it.copy(leftShortcut = left, rightShortcut = right) }
    }

    fun setPreferAlbumArtMode(enabled: Boolean) {
        updateActivePage { it.copy(preferAlbumArtMode = enabled) }
    }

    fun duplicateCurrentPage() {
        val state = _uiState.value
        val src = state.activePage
        val clone = src.copy(
            id = "page_${System.currentTimeMillis()}",
            name = "${src.name} Copy"
        )
        val newList = state.pages + clone
        _uiState.value = state.copy(pages = newList, activePageIndex = newList.lastIndex)
        showToast("Added new lock screen page")
    }

    fun pickGalleryWallpaper(uri: Uri) {
        runCatching {
            getApplication<Application>().contentResolver.takePersistableUriPermission(
                uri,
                android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }
        updateActivePage { page ->
            page.copy(
                wallpaper = page.wallpaper.copy(
                    sourceType = WallpaperSourceType.URI,
                    sourceValue = uri.toString(),
                    scale = 1f,
                    offsetX = 0f,
                    offsetY = 0f
                ),
                depth = page.depth.copy(maskCacheKey = null)
            )
        }
        loadWallpaperAndDepthForCurrentPage(forceReload = true, forceResegment = true)
    }

    fun selectBundledWallpaper(key: String) {
        updateActivePage { page ->
            page.copy(
                wallpaper = page.wallpaper.copy(
                    sourceType = WallpaperSourceType.BUNDLED,
                    sourceValue = key,
                    scale = 1f,
                    offsetX = 0f,
                    offsetY = 0f
                ),
                depth = page.depth.copy(maskCacheKey = null)
            )
        }
        loadWallpaperAndDepthForCurrentPage(forceReload = true, forceResegment = true)
    }

    fun loadWallpaperAndDepthForCurrentPage(
        forceReload: Boolean = false,
        forceResegment: Boolean = false
    ) {
        val page = _uiState.value.activePage
        val key = "${page.wallpaper.sourceType.name}:${page.wallpaper.sourceValue}"
        if (!forceReload && !forceResegment && loadedWallpaperKey == key && _uiState.value.wallpaperBitmap != null) {
            return
        }
        loadedWallpaperKey = key

        viewModelScope.launch {
            val cachedWp = container.compositeCache.getBitmap(key)
            val bitmap = if (cachedWp != null && !forceReload && !forceResegment) {
                cachedWp
            } else {
                WallpaperResources.decodeWallpaperBitmap(
                    context = getApplication(),
                    config = page.wallpaper,
                    maxDimension = 2048,
                    preferredConfig = Bitmap.Config.RGB_565
                )?.also { decoded ->
                    container.compositeCache.putBitmap(key, decoded)
                    container.compositeCache.saveSplashJpeg(decoded)
                }
            }
            val palette = if (bitmap != null) WallpaperResources.extractPalette(bitmap) else null
            // Pre-render blurred passcode backdrop off main thread so swipe-up has ZERO decode/blur lag
            val blurred = if (bitmap != null) {
                container.compositeCache.preRenderBlurredBackdrop(key, bitmap)
            } else null

            _uiState.value = _uiState.value.copy(
                wallpaperBitmap = bitmap,
                blurredBackdrop = blurred,
                palette = palette,
                depthState = _uiState.value.depthState.copy(
                    isSegmenting = bitmap != null && page.depth.enabled,
                    statusNotice = null
                )
            )

            if (bitmap != null) {
                val segResult = container.depthSegmenter.getOrGenerateCutout(
                    sourceKey = key,
                    wallpaperBitmap = bitmap,
                    forceRegenerate = forceResegment
                )
                updateActivePage { p ->
                    p.copy(
                        depth = p.depth.copy(
                            maskCacheKey = segResult.cacheKey,
                            hasSubject = segResult.hasSubject
                        )
                    )
                }
                _uiState.value = _uiState.value.copy(
                    depthState = _uiState.value.depthState.copy(
                        isSegmenting = false,
                        cutoutBitmap = segResult.cutoutBitmap,
                        hasSubject = segResult.hasSubject,
                        usedFallbackHeuristic = segResult.usedFallbackHeuristic,
                        statusNotice = if (!segResult.hasSubject) {
                            "No clear subject detected — using overlay clock"
                        } else null
                    )
                )
                preRenderCurrentComposite()
            }
        }
    }

    fun preRenderCurrentComposite() {
        val state = _uiState.value
        val dm = getApplication<Application>().resources.displayMetrics
        viewModelScope.launch {
            val rendered = container.compositeCache.preRenderComposite(
                page = state.activePage,
                wallpaper = state.wallpaperBitmap,
                cutout = state.depthState.cutoutBitmap,
                widthPx = dm.widthPixels.coerceAtLeast(720),
                heightPx = dm.heightPixels.coerceAtLeast(1280),
                timeMillis = state.currentTimeMillis,
                reduceEffects = state.settings.reduceEffects
            )
            if (rendered != null) {
                _uiState.value = _uiState.value.copy(preRenderedComposite = rendered)
            }
        }
    }

    fun setLockMode(mode: LockMode, replaceConfirmed: Boolean = false) {
        viewModelScope.launch {
            container.preferences.updateSettings {
                it.copy(
                    lockMode = mode,
                    replaceModeConfirmed = if (mode == LockMode.REPLACE) replaceConfirmed else it.replaceModeConfirmed
                )
            }
            showToast("Mode switched to ${mode.displayName}")
        }
    }

    fun setReplaceAppPin(pin: String) {
        if (pin.length !in 4..12) {
            showToast("PIN must be 4 to 12 digits")
            return
        }
        viewModelScope.launch {
            val record = AppLockSecurity.hashPin(pin)
            container.preferences.updateSettings {
                it.copy(
                    replacePinHash = record.hashBase64,
                    replacePinSalt = record.saltBase64,
                    replaceFailedAttempts = 0,
                    replaceLockoutUntilMs = 0L
                )
            }
            showToast("App-level PIN saved (NOT device security)")
        }
    }

    fun clearReplaceAppPin() {
        viewModelScope.launch {
            container.preferences.updateSettings {
                it.copy(
                    replacePinHash = null,
                    replacePinSalt = null,
                    replaceBiometricEnabled = false,
                    replaceFailedAttempts = 0,
                    replaceLockoutUntilMs = 0L
                )
            }
            _uiState.value = _uiState.value.copy(replaceContentUnlocked = true)
            showToast("App-level PIN cleared")
        }
    }

    fun verifyReplaceAppPin(pin: String): Boolean {
        val s = _uiState.value.settings
        val now = System.currentTimeMillis()
        if (AppLockSecurity.isLockedOut(s.replaceLockoutUntilMs, now)) {
            val secs = AppLockSecurity.remainingLockoutSeconds(s.replaceLockoutUntilMs, now)
            showToast("Locked out — try again in ${secs}s")
            return false
        }
        val ok = AppLockSecurity.verifyPin(pin, s.replacePinHash, s.replacePinSalt)
        if (ok) {
            _uiState.value = _uiState.value.copy(replaceContentUnlocked = true)
            viewModelScope.launch {
                container.preferences.updateSettings {
                    it.copy(replaceFailedAttempts = 0, replaceLockoutUntilMs = 0L)
                }
            }
        } else {
            val attempts = s.replaceFailedAttempts + 1
            val delayMs = AppLockSecurity.lockoutDelayMillis(attempts)
            val until = if (delayMs > 0L) now + delayMs else 0L
            viewModelScope.launch {
                container.preferences.updateSettings {
                    it.copy(replaceFailedAttempts = attempts, replaceLockoutUntilMs = until)
                }
            }
            if (delayMs > 0L) {
                showToast("Wrong PIN — paused ${delayMs / 1000}s")
            } else {
                showToast("Incorrect PIN")
            }
        }
        return ok
    }

    fun markReplaceContentUnlocked() {
        _uiState.value = _uiState.value.copy(replaceContentUnlocked = true)
    }

    fun lockReplaceContent() {
        _uiState.value = _uiState.value.copy(replaceContentUnlocked = false)
    }

    fun redetectSubject() {
        loadWallpaperAndDepthForCurrentPage(forceReload = true, forceResegment = true)
    }

    fun toggleShowMaskOverlay() {
        val cur = _uiState.value.depthState
        _uiState.value = _uiState.value.copy(
            depthState = cur.copy(showMaskOverlay = !cur.showMaskOverlay)
        )
    }

    fun openBrushEditor() {
        _uiState.value = _uiState.value.copy(showBrushEditor = true)
    }

    fun closeBrushEditor() {
        _uiState.value = _uiState.value.copy(showBrushEditor = false)
    }

    fun saveEditedCutout(cutout: Bitmap) {
        val page = _uiState.value.activePage
        val key = "${page.wallpaper.sourceType.name}:${page.wallpaper.sourceValue}"
        val cacheKey = container.depthCutoutCache.buildCacheKey(key)
        viewModelScope.launch {
            container.depthCutoutCache.saveCutout(cacheKey, cutout)
            _uiState.value = _uiState.value.copy(
                showBrushEditor = false,
                depthState = _uiState.value.depthState.copy(
                    cutoutBitmap = cutout,
                    hasSubject = true,
                    statusNotice = null
                )
            )
            updateDepthConfig { it.copy(maskCacheKey = cacheKey, hasSubject = true, enabled = true) }
            showToast("Subject mask saved")
        }
    }

    fun onClockBoundsChanged(
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        containerW: Float,
        containerH: Float
    ) {
        val cutout = _uiState.value.depthState.cutoutBitmap ?: return
        if (cutout.isRecycled || containerW <= 0f || containerH <= 0f) return
        val wp = _uiState.value.activePage.wallpaper
        val crop = WallpaperTransform.computeAlignedCrop(
            srcWidth = cutout.width,
            srcHeight = cutout.height,
            dstWidth = containerW.toInt(),
            dstHeight = containerH.toInt(),
            userScale = wp.scale,
            userOffsetX = wp.offsetX,
            userOffsetY = wp.offsetY
        )
        val norm = WallpaperTransform.mapViewportRectToNormalizedSource(
            rectLeft = left,
            rectTop = top,
            rectRight = right,
            rectBottom = bottom,
            params = crop,
            srcWidth = cutout.width,
            srcHeight = cutout.height
        )
        val ratio = container.depthCutoutCache.computeSubjectOverlapRatio(
            cutout = cutout,
            normLeft = norm.left,
            normTop = norm.top,
            normRight = norm.right,
            normBottom = norm.bottom
        )
        _uiState.value = _uiState.value.copy(
            depthState = _uiState.value.depthState.copy(overlapRatio = ratio)
        )
    }

    fun toggleNotificationsExpanded() {
        _uiState.value = _uiState.value.copy(notificationsExpanded = !_uiState.value.notificationsExpanded)
    }

    fun dismissNotification(key: String) {
        val svc = LockNotificationListenerService.instance
        if (svc != null) {
            svc.dismissByKey(key)
        } else {
            viewModelScope.launch { container.notificationRepository.dismiss(key) }
            _uiState.value = _uiState.value.copy(
                notifications = _uiState.value.notifications.filterNot { it.key == key }
            )
        }
    }

    fun clearAllNotifications() {
        val svc = LockNotificationListenerService.instance
        if (svc != null) {
            svc.clearAllVisible()
        } else {
            viewModelScope.launch { container.notificationRepository.clearAll() }
            _uiState.value = _uiState.value.copy(notifications = emptyList())
        }
    }

    fun expandMusicPill() {
        _uiState.value = _uiState.value.copy(
            musicExpanded = true,
            musicInteractionToken = System.currentTimeMillis()
        )
    }

    fun collapseMusicPill() {
        _uiState.value = _uiState.value.copy(musicExpanded = false)
    }

    fun touchMusicPill() {
        if (_uiState.value.musicExpanded) {
            _uiState.value = _uiState.value.copy(musicInteractionToken = System.currentTimeMillis())
        }
    }

    fun openFullMusicPlayer() {
        _uiState.value = _uiState.value.copy(showFullMusicPlayer = true)
    }

    fun closeFullMusicPlayer() {
        // Collapsing from full-screen player returns cleanly to the single hidden pill at the top
        _uiState.value = _uiState.value.copy(
            showFullMusicPlayer = false,
            musicExpanded = false
        )
    }

    fun openCosmeticPasscode() {
        _uiState.value = _uiState.value.copy(
            showCosmeticPasscode = true,
            isHandingOffToKeyguard = false,
            musicExpanded = false,
            notificationsExpanded = false
        )
    }

    fun setKeyguardHandoffActive(active: Boolean) {
        _uiState.value = _uiState.value.copy(isHandingOffToKeyguard = active)
    }

    fun restoreFromCancelledUnlock() {
        _uiState.value = _uiState.value.copy(
            showCosmeticPasscode = false,
            isHandingOffToKeyguard = false
        )
    }

    fun setTorchState(on: Boolean) {
        _uiState.value = _uiState.value.copy(torchOn = on)
    }

    fun togglePlayPause() {
        touchMusicPill()
        container.mediaSessionController.togglePlayPause()
    }

    fun skipNext() {
        touchMusicPill()
        container.mediaSessionController.skipNext()
    }

    fun skipPrevious() {
        touchMusicPill()
        container.mediaSessionController.skipPrevious()
    }

    fun seekTo(fraction: Float) {
        touchMusicPill()
        container.mediaSessionController.seekTo(fraction)
    }

    fun setVolume(fraction: Float) = container.mediaSessionController.setVolume(fraction)
    fun openOutputSwitcher() {
        touchMusicPill()
        container.mediaSessionController.openMediaOutputSwitcher()
    }

    fun updateSettings(transform: (LockFlowSettings) -> LockFlowSettings) {
        viewModelScope.launch {
            container.preferences.updateSettings(transform)
            val latest = container.preferences.settingsFlow
            latest.collectLatest { s ->
                if (s.enabled && !s.safeMode) {
                    LockScreenService.start(getApplication())
                } else {
                    LockScreenService.stop(getApplication())
                }
                return@collectLatest
            }
        }
    }

    fun setLockScreenEnabled(enabled: Boolean) {
        viewModelScope.launch {
            container.preferences.updateSettings {
                it.copy(enabled = enabled, safeMode = if (enabled) false else it.safeMode)
            }
            if (enabled) {
                LockScreenService.start(getApplication())
                showToast("LockFlow service started")
            } else {
                LockScreenService.stop(getApplication())
                showToast("LockFlow paused")
            }
        }
    }

    fun setSafeMode(safe: Boolean) {
        viewModelScope.launch {
            container.preferences.updateSettings {
                it.copy(safeMode = safe, enabled = if (safe) false else it.enabled)
            }
            if (safe) {
                LockScreenService.stop(getApplication())
                showToast("Safe mode enabled — system lock restored")
            }
        }
    }

    fun completeOnboarding() {
        viewModelScope.launch {
            container.preferences.updateSettings { it.copy(onboardingCompleted = true) }
        }
    }

    suspend fun exportBackupJson(): String {
        val refs = container.depthCutoutCache.listCachedReferences()
        return container.preferences.exportBackupJson(refs)
    }

    fun importBackupJson(json: String) {
        viewModelScope.launch {
            container.preferences.importBackupJson(json)
                .onSuccess { showToast("Backup restored (${it.pages.size} pages)") }
                .onFailure { showToast("Restore failed: ${it.message}") }
        }
    }

    fun showToast(message: String) {
        _uiState.value = _uiState.value.copy(toastMessage = message)
    }

    fun consumeToast() {
        _uiState.value = _uiState.value.copy(toastMessage = null)
    }

    fun clearCrashStreak() {
        viewModelScope.launch {
            container.preferences.clearCrashStreak()
        }
    }

    val autoClockColor: Color?
        get() = _uiState.value.palette?.lightAccentColor

    class Factory(
        private val application: Application,
        private val container: LockFlowContainer
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return LockFlowViewModel(application, container) as T
        }
    }
}
