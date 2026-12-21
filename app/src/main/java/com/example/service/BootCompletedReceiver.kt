package com.example.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.core.LockFlowApplication
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED &&
            intent.action != Intent.ACTION_MY_PACKAGE_REPLACED
        ) return

        val pendingResult = goAsync()
        val container = LockFlowApplication.from(context)
        container.appScope.launch {
            try {
                val settings = container.preferences.settingsFlow.first()
                if (settings.enabled && !settings.safeMode) {
                    LockScreenService.start(context)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
