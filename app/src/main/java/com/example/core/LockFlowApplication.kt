package com.example.core

import android.app.Application
import android.content.Context
import android.util.Log
import com.example.core.data.LockFlowPreferences
import com.example.core.perf.LockCompositeCache
import com.example.core.perf.LockPerfMetrics
import com.example.depth.DepthCutoutCache
import com.example.depth.DepthSegmenter
import com.example.depth.ParallaxSensorController
import com.example.music.MediaSessionController
import com.example.notifications.NotificationDatabase
import com.example.notifications.NotificationRepository
import com.example.widgets.WeatherRepository
import com.example.widgets.WidgetDataProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Lightweight constructor-injection container keeping LockFlow free of heavy plugin overhead
 * while preserving clean MVVM separation and testability.
 */
class LockFlowContainer(context: Context) {
    val appContext: Context = context.applicationContext
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val preferences = LockFlowPreferences(appContext)
    val depthCutoutCache = DepthCutoutCache(appContext)
    val depthSegmenter = DepthSegmenter(appContext, depthCutoutCache)
    val parallaxSensorController = ParallaxSensorController(appContext)

    val compositeCache = LockCompositeCache(appContext)
    val perfMetrics = LockPerfMetrics()

    val notificationDatabase: NotificationDatabase = NotificationDatabase.build(appContext)
    val notificationRepository = NotificationRepository(notificationDatabase.notificationDao())

    val mediaSessionController = MediaSessionController(appContext)
    val weatherRepository = WeatherRepository(appContext)
    val widgetDataProvider = WidgetDataProvider(appContext, weatherRepository)
}

class LockFlowApplication : Application() {

    lateinit var container: LockFlowContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = LockFlowContainer(this)

        // Safe-mode crash guard: if lock screen components crash twice in a row, disable automatically.
        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            Log.e("LockFlowCrashGuard", "Uncaught exception on ${thread.name}", throwable)
            val isLockRelated = throwable.stackTrace.any {
                it.className.contains("LockScreenActivity") ||
                    it.className.contains("LockScreenService") ||
                    it.className.contains("LockAccessibilityService")
            }
            if (isLockRelated) {
                try {
                    container.appScope.launch {
                        container.preferences.recordLockCrash()
                    }
                    Thread.sleep(150)
                } catch (_: Throwable) {
                }
            }
            previousHandler?.uncaughtException(thread, throwable)
        }
    }

    companion object {
        fun from(context: Context): LockFlowContainer {
            return (context.applicationContext as LockFlowApplication).container
        }
    }
}
