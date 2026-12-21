package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.LockFlowApplication
import com.example.core.LockFlowViewModel
import com.example.core.theme.LockFlowTheme
import com.example.core.theme.LockFlowTokens
import com.example.editor.LockScreenCanvas
import com.example.settings.OnboardingScreen
import com.example.settings.SettingsScreen

enum class StudioDestination {
    LOCK_CANVAS,
    SETTINGS,
    ONBOARDING
}

class MainActivity : ComponentActivity() {

    private lateinit var viewModel: LockFlowViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val container = LockFlowApplication.from(this)
        viewModel = ViewModelProvider(
            this,
            LockFlowViewModel.Factory(application, container)
        )[LockFlowViewModel::class.java]

        setContent {
            LockFlowTheme(darkTheme = true) {
                val state by viewModel.uiState.collectAsStateWithLifecycle()
                val tilt by viewModel.parallaxTilt.collectAsStateWithLifecycle()
                var destination by remember { mutableStateOf(StudioDestination.LOCK_CANVAS) }
                val snackbarHostState = remember { SnackbarHostState() }

                LaunchedEffect(state.toastMessage) {
                    val msg = state.toastMessage
                    if (!msg.isNullOrBlank()) {
                        snackbarHostState.showSnackbar(msg)
                        viewModel.consumeToast()
                    }
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    when (destination) {
                        StudioDestination.LOCK_CANVAS -> {
                            BackHandler(enabled = state.isEditMode || state.showFullMusicPlayer || state.notificationsExpanded) {
                                when {
                                    state.showFullMusicPlayer -> viewModel.closeFullMusicPlayer()
                                    state.showBrushEditor -> viewModel.closeBrushEditor()
                                    state.isEditMode -> viewModel.cancelEditMode()
                                    state.notificationsExpanded -> viewModel.toggleNotificationsExpanded()
                                }
                            }
                            LockScreenCanvas(
                                state = state,
                                viewModel = viewModel,
                                parallaxTilt = tilt,
                                isRealLockActivity = false,
                                onUnlockSwipe = { viewModel.showToast("Swipe up dismisses system keyguard when locked") },
                                onOpenSettings = { destination = StudioDestination.SETTINGS },
                                onOpenOnboarding = { destination = StudioDestination.ONBOARDING },
                                onDoubleTapSleep = { viewModel.showToast("Double-tap sleep triggered") }
                            )
                        }

                        StudioDestination.SETTINGS -> {
                            BackHandler { destination = StudioDestination.LOCK_CANVAS }
                            AnimatedVisibility(visible = true, enter = fadeIn(), exit = fadeOut()) {
                                SettingsScreen(
                                    state = state,
                                    viewModel = viewModel,
                                    onBack = { destination = StudioDestination.LOCK_CANVAS },
                                    onOpenOnboarding = { destination = StudioDestination.ONBOARDING }
                                )
                            }
                        }

                        StudioDestination.ONBOARDING -> {
                            BackHandler { destination = StudioDestination.LOCK_CANVAS }
                            AnimatedVisibility(visible = true, enter = fadeIn(), exit = fadeOut()) {
                                OnboardingScreen(
                                    state = state,
                                    viewModel = viewModel,
                                    onBack = { destination = StudioDestination.LOCK_CANVAS },
                                    onFinish = {
                                        viewModel.completeOnboarding()
                                        destination = StudioDestination.LOCK_CANVAS
                                    }
                                )
                            }
                        }
                    }

                    SnackbarHost(
                        hostState = snackbarHostState,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 96.dp)
                    ) { data ->
                        Snackbar(
                            snackbarData = data,
                            containerColor = LockFlowTokens.DeepNight,
                            contentColor = androidx.compose.ui.graphics.Color.White
                        )
                    }
                }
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
}
