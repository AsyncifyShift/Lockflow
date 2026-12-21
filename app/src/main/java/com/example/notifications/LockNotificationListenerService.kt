package com.example.notifications

import android.app.Notification
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationManagerCompat
import com.example.core.LockFlowApplication
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class LiveLockNotification(
    val key: String,
    val packageName: String,
    val appLabel: String,
    val title: String,
    val text: String,
    val postTimeMillis: Long,
    val isPrivate: Boolean,
    val contentIntent: PendingIntent?,
    val actions: List<NotificationActionItem> = emptyList()
)

data class NotificationActionItem(
    val title: String,
    val pendingIntent: PendingIntent
)

class LockNotificationListenerService : NotificationListenerService() {

    override fun onListenerConnected() {
        super.onListenerConnected()
        instance = this
        _isConnected.value = true
        refreshAllActive()
        LockFlowApplication.from(this).mediaSessionController.refreshSessions()
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        _isConnected.value = false
        if (instance === this) instance = null
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        if (shouldIgnore(sbn)) return
        val mapped = mapNotification(sbn)
        val container = LockFlowApplication.from(this)
        container.appScope.launch {
            container.notificationRepository.recordNotification(
                NotificationHistoryEntity(
                    key = mapped.key,
                    packageName = mapped.packageName,
                    appLabel = mapped.appLabel,
                    title = mapped.title,
                    text = mapped.text,
                    postTimeMillis = mapped.postTimeMillis,
                    isPrivate = mapped.isPrivate
                )
            )
        }
        refreshAllActive()
        container.mediaSessionController.refreshSessions()
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        refreshAllActive()
        LockFlowApplication.from(this).mediaSessionController.refreshSessions()
    }

    fun dismissByKey(key: String) {
        runCatching { cancelNotification(key) }
        val container = LockFlowApplication.from(this)
        container.appScope.launch { container.notificationRepository.dismiss(key) }
        _liveNotifications.value = _liveNotifications.value.filterNot { it.key == key }
    }

    fun clearAllVisible() {
        _liveNotifications.value.forEach { n ->
            runCatching { cancelNotification(n.key) }
        }
        val container = LockFlowApplication.from(this)
        container.appScope.launch { container.notificationRepository.clearAll() }
        _liveNotifications.value = emptyList()
    }

    fun refreshAllActive() {
        val list = runCatching {
            activeNotifications
                ?.filterNot { shouldIgnore(it) }
                ?.map { mapNotification(it) }
                ?.sortedByDescending { it.postTimeMillis }
                .orEmpty()
        }.getOrDefault(emptyList())
        _liveNotifications.value = list
    }

    private fun shouldIgnore(sbn: StatusBarNotification): Boolean {
        if (sbn.packageName == packageName) return true
        val flags = sbn.notification.flags
        val isOngoing = (flags and Notification.FLAG_ONGOING_EVENT) != 0
        val isGroupSummary = (flags and Notification.FLAG_GROUP_SUMMARY) != 0
        val isMedia = sbn.notification.category == Notification.CATEGORY_TRANSPORT
        return isOngoing || isGroupSummary || isMedia
    }

    private fun mapNotification(sbn: StatusBarNotification): LiveLockNotification {
        val extras = sbn.notification.extras
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()
            ?: extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
            ?: ""
        val appLabel = runCatching {
            val ai = packageManager.getApplicationInfo(sbn.packageName, 0)
            packageManager.getApplicationLabel(ai).toString()
        }.getOrDefault(sbn.packageName)

        val isPrivate = sbn.notification.visibility == Notification.VISIBILITY_PRIVATE ||
            sbn.notification.visibility == Notification.VISIBILITY_SECRET

        val actions = sbn.notification.actions
            ?.mapNotNull { action ->
                val pi = action.actionIntent ?: return@mapNotNull null
                val t = action.title?.toString()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                NotificationActionItem(title = t, pendingIntent = pi)
            }.orEmpty()

        return LiveLockNotification(
            key = sbn.key,
            packageName = sbn.packageName,
            appLabel = appLabel,
            title = title.ifBlank { appLabel },
            text = text,
            postTimeMillis = sbn.postTime,
            isPrivate = isPrivate,
            contentIntent = sbn.notification.contentIntent,
            actions = actions
        )
    }

    companion object {
        private val _liveNotifications = MutableStateFlow<List<LiveLockNotification>>(emptyList())
        val liveNotifications: StateFlow<List<LiveLockNotification>> = _liveNotifications.asStateFlow()

        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

        @Volatile
        var instance: LockNotificationListenerService? = null
            private set

        fun componentName(context: Context): ComponentName {
            return ComponentName(context, LockNotificationListenerService::class.java)
        }

        fun hasAccess(context: Context): Boolean {
            return NotificationManagerCompat.getEnabledListenerPackages(context)
                .contains(context.packageName)
        }
    }
}
