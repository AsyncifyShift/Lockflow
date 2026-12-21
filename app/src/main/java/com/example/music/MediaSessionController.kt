package com.example.music

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.provider.Settings
import androidx.compose.ui.graphics.Color
import androidx.palette.graphics.Palette
import com.example.notifications.LockNotificationListenerService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class NowPlayingState(
    val isActive: Boolean = false,
    val isPlaying: Boolean = false,
    val title: String = "",
    val artist: String = "",
    val albumArt: Bitmap? = null,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val dominantColor: Color = Color(0xFF3E63A8),
    val accentColor: Color = Color(0xFF9AC6FF),
    val canShuffle: Boolean = false,
    val canRepeat: Boolean = false,
    val shuffleEnabled: Boolean = false,
    val repeatEnabled: Boolean = false,
    val lastUpdatedMs: Long = 0L,
    val volumeFraction: Float = 0.65f,
    val packageName: String = ""
) {
    val progress: Float
        get() = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
}

/**
 * Connects to active device MediaSessions via MediaSessionManager using LockNotificationListenerService,
 * exposes reactive NowPlayingState, adapts colors with Palette, and dispatches real transport controls.
 */
class MediaSessionController(private val context: Context) {

    private val sessionManager = context.getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    private val _state = MutableStateFlow(NowPlayingState())
    val state: StateFlow<NowPlayingState> = _state.asStateFlow()

    private var activeController: MediaController? = null

    private val callback = object : MediaController.Callback() {
        override fun onPlaybackStateChanged(state: PlaybackState?) = emitCurrent()
        override fun onMetadataChanged(metadata: MediaMetadata?) = emitCurrent()
        override fun onSessionDestroyed() {
            detachController()
            _state.value = NowPlayingState()
        }
    }

    fun refreshSessions() {
        if (!LockNotificationListenerService.hasAccess(context)) {
            return
        }
        val sessions = runCatching {
            sessionManager?.getActiveSessions(LockNotificationListenerService.componentName(context))
        }.getOrNull().orEmpty()

        val chosen = sessions.firstOrNull {
            it.playbackState?.state == PlaybackState.STATE_PLAYING
        } ?: sessions.firstOrNull {
            val s = it.playbackState?.state
            s == PlaybackState.STATE_PAUSED || s == PlaybackState.STATE_BUFFERING
        }

        if (chosen?.sessionToken != activeController?.sessionToken) {
            detachController()
            activeController = chosen?.also {
                runCatching { it.registerCallback(callback) }
            }
        }
        emitCurrent()
    }

    private fun emitCurrent() {
        val controller = activeController
        if (controller == null) {
            _state.value = NowPlayingState()
            return
        }

        val metadata = controller.metadata
        val pbState = controller.playbackState
        val stateCode = pbState?.state ?: PlaybackState.STATE_NONE
        val isPlaying = stateCode == PlaybackState.STATE_PLAYING
        val isRecentPause = stateCode == PlaybackState.STATE_PAUSED || stateCode == PlaybackState.STATE_BUFFERING

        if (!isPlaying && !isRecentPause) {
            _state.value = NowPlayingState()
            return
        }

        val art = metadata?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: metadata?.getBitmap(MediaMetadata.METADATA_KEY_ART)

        var dominant = Color(0xFF1F2B47)
        var accent = Color(0xFF9AC6FF)
        if (art != null && !art.isRecycled) {
            val palette = runCatching { Palette.from(art).generate() }.getOrNull()
            if (palette != null) {
                dominant = Color(palette.getDarkVibrantColor(palette.getDominantColor(0xFF1F2B47.toInt())))
                accent = Color(palette.getLightVibrantColor(palette.getVibrantColor(0xFF9AC6FF.toInt())))
            }
        }

        val maxVol = audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC)?.coerceAtLeast(1) ?: 15
        val curVol = audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 10

        val actions = pbState?.actions ?: 0L
        _state.value = NowPlayingState(
            isActive = true,
            isPlaying = isPlaying,
            title = metadata?.getString(MediaMetadata.METADATA_KEY_TITLE) ?: "Playing",
            artist = metadata?.getString(MediaMetadata.METADATA_KEY_ARTIST)
                ?: metadata?.getString(MediaMetadata.METADATA_KEY_ALBUM)
                ?: controller.packageName,
            albumArt = art,
            positionMs = pbState?.position ?: 0L,
            durationMs = metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L,
            dominantColor = dominant,
            accentColor = accent,
            canShuffle = (actions and PlaybackState.ACTION_SKIP_TO_QUEUE_ITEM) != 0L,
            canRepeat = (actions and PlaybackState.ACTION_SET_RATING) != 0L,
            lastUpdatedMs = System.currentTimeMillis(),
            volumeFraction = curVol.toFloat() / maxVol.toFloat(),
            packageName = controller.packageName
        )
    }

    fun togglePlayPause() {
        val c = activeController ?: return
        if (_state.value.isPlaying) c.transportControls.pause() else c.transportControls.play()
    }

    fun skipNext() {
        activeController?.transportControls?.skipToNext()
    }

    fun skipPrevious() {
        activeController?.transportControls?.skipToPrevious()
    }

    fun seekTo(fraction: Float) {
        val duration = _state.value.durationMs
        if (duration <= 0L) return
        activeController?.transportControls?.seekTo((fraction.coerceIn(0f, 1f) * duration).toLong())
    }

    fun setVolume(fraction: Float) {
        val am = audioManager ?: return
        val maxVol = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val target = (fraction.coerceIn(0f, 1f) * maxVol).toInt()
        runCatching { am.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0) }
        _state.value = _state.value.copy(volumeFraction = fraction.coerceIn(0f, 1f))
    }

    fun openMediaOutputSwitcher() {
        val intent = Intent("com.android.systemui.action.LAUNCH_MEDIA_OUTPUT_DIALOG").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (_state.value.packageName.isNotBlank()) {
                putExtra("extra_package_name", _state.value.packageName)
            }
        }
        val launched = runCatching { context.startActivity(intent) }.isSuccess
        if (!launched) {
            runCatching {
                context.startActivity(Intent(Settings.ACTION_SOUND_SETTINGS).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                })
            }
        }
    }

    fun release() {
        detachController()
    }

    private fun detachController() {
        activeController?.let {
            runCatching { it.unregisterCallback(callback) }
        }
        activeController = null
    }
}
