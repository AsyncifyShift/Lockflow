package com.example.service

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.provider.MediaStore
import android.provider.Settings
import com.example.core.model.ShortcutAction

object ShortcutExecutor {

    private var torchCameraId: String? = null

    fun toggleTorch(context: Context, currentlyOn: Boolean): Boolean {
        val cm = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return false
        return runCatching {
            val id = torchCameraId ?: cm.cameraIdList.firstOrNull { cid ->
                cm.getCameraCharacteristics(cid)
                    .get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }.also { torchCameraId = it } ?: return false
            val target = !currentlyOn
            cm.setTorchMode(id, target)
            target
        }.getOrDefault(false)
    }

    fun executeAction(
        activity: Activity?,
        context: Context,
        action: ShortcutAction,
        torchOn: Boolean,
        onTorchChanged: (Boolean) -> Unit
    ) {
        when (action) {
            ShortcutAction.FLASHLIGHT -> {
                onTorchChanged(toggleTorch(context, torchOn))
            }
            ShortcutAction.CAMERA -> {
                launchAfterDismiss(activity, context, Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA))
            }
            ShortcutAction.DO_NOT_DISTURB -> {
                launchAfterDismiss(activity, context, Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
            }
            ShortcutAction.CALCULATOR -> {
                val calcIntent = Intent(Intent.ACTION_MAIN).apply {
                    addCategory(Intent.CATEGORY_APP_CALCULATOR)
                }
                launchAfterDismiss(activity, context, calcIntent)
            }
            ShortcutAction.NONE -> Unit
        }
    }

    /**
     * Opens the system emergency dialer using ACTION_DIAL (no CALL_PHONE permission required).
     */
    fun openEmergencyDialer(activity: Activity?, context: Context) {
        val emergencyIntent = Intent("com.android.phone.EmergencyDialer.DIAL").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS)
        }
        val launched = runCatching { context.startActivity(emergencyIntent) }.isSuccess
        if (!launched) {
            val dialIntent = Intent(Intent.ACTION_DIAL).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(dialIntent) }
        }
    }

    fun launchAfterDismiss(activity: Activity?, context: Context, intent: Intent) {
        val launch = {
            runCatching {
                context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
        val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        if (activity != null && km != null && km.isKeyguardLocked &&
            android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O
        ) {
            km.requestDismissKeyguard(
                activity,
                object : KeyguardManager.KeyguardDismissCallback() {
                    override fun onDismissSucceeded() {
                        launch()
                        activity.finish()
                    }
                }
            )
        } else {
            launch()
        }
    }
}
