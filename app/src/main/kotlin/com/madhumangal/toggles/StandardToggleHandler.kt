/*
 * Copyright 2026 Madhu Project Contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.madhumangal.toggles

import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Settings

/**
 * Standard Android toggle handlers (zero Shizuku queries or requests).
 */
class StandardToggleHandler(
    private val context: Context,
    private val repository: ToggleRepository,
) : ToggleHandler {

    override fun probeState(entry: ToggleEntry): ToggleState = when (entry.actionType) {
        ToggleActionType.CAFFEINE -> probeCaffeine(entry)
        ToggleActionType.FLASHLIGHT -> TorchStateTracker.probe(context)
        ToggleActionType.RINGER_MODE -> probeRingerMode()
        ToggleActionType.AUTO_ROTATE -> probeAutoRotate()
        ToggleActionType.APP_LAUNCHER,
        ToggleActionType.SETTINGS_DEEPLINK,
        ToggleActionType.CUSTOM_INTENT,
        -> ToggleState.OFF
        else -> ToggleState.UNKNOWN
    }

    override fun applyState(entry: ToggleEntry, desiredState: ToggleState): ToggleExecutionOutcome {
        if (entry.actionType.requiredMode != ToggleMode.STANDARD) {
            return ToggleExecutionOutcome.Failed("Unsupported non-standard action: ${entry.actionType.name}")
        }
        return when (entry.actionType) {
            ToggleActionType.CAFFEINE -> applyCaffeine(entry, desiredState)
            ToggleActionType.FLASHLIGHT -> applyFlashlight(desiredState)
            ToggleActionType.RINGER_MODE -> applyRingerMode(entry, desiredState)
            ToggleActionType.AUTO_ROTATE -> applyAutoRotate(desiredState)
            ToggleActionType.APP_LAUNCHER -> applyAppLauncher(entry)
            ToggleActionType.SETTINGS_DEEPLINK -> applySettingsDeeplink(entry)
            ToggleActionType.CUSTOM_INTENT -> applyCustomIntent(entry)
            else -> ToggleExecutionOutcome.Failed("Unsupported action")
        }
    }

    private fun probeCaffeine(entry: ToggleEntry): ToggleState {
        val targetMs = entry.parsedPayload()["timeoutMs"]?.toIntOrNull()?.coerceAtLeast(120_000)
            ?: DEFAULT_CAFFEINE_MS
        val currentMs = runCatching {
            Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_OFF_TIMEOUT, 60_000)
        }.getOrDefault(60_000)
        return if (currentMs >= targetMs) ToggleState.ON else ToggleState.OFF
    }

    private fun applyCaffeine(entry: ToggleEntry, desiredState: ToggleState): ToggleExecutionOutcome {
        if (!Settings.System.canWrite(context)) {
            openWriteSettingsPermission()
            return ToggleExecutionOutcome.Failed(
                reason = "Grant 'Modify system settings' to toggle Caffeine timeout.",
                needsPermission = true,
            )
        }
        val targetMs = entry.parsedPayload()["timeoutMs"]?.toIntOrNull()?.coerceAtLeast(120_000)
            ?: DEFAULT_CAFFEINE_MS
        val currentMs = Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_OFF_TIMEOUT, 60_000)
        val newTimeout = if (desiredState == ToggleState.ON) {
            if (currentMs < targetMs) repository.saveCaffeineBaselineTimeout(currentMs)
            targetMs
        } else {
            repository.getSavedCaffeineBaselineTimeout()
        }
        val ok = Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_OFF_TIMEOUT, newTimeout)
        return if (ok) {
            ToggleExecutionOutcome.Applied(desiredState, "Screen timeout set to ${newTimeout / 1000}s")
        } else {
            ToggleExecutionOutcome.Failed("Failed to update SCREEN_OFF_TIMEOUT")
        }
    }

    private fun applyFlashlight(desiredState: ToggleState): ToggleExecutionOutcome {
        val cameraManager = context.getSystemService(CameraManager::class.java)
            ?: return ToggleExecutionOutcome.Failed("CameraManager unavailable")
        val cameraId = TorchStateTracker.findTorchCameraId(cameraManager)
            ?: return ToggleExecutionOutcome.Failed("No camera flash hardware found")
        return runCatching {
            val enable = desiredState == ToggleState.ON
            cameraManager.setTorchMode(cameraId, enable)
            TorchStateTracker.recordLocalState(enable)
            ToggleExecutionOutcome.Applied(desiredState, if (enable) "Flashlight ON" else "Flashlight OFF")
        }.getOrElse { err ->
            ToggleExecutionOutcome.Failed("Flashlight error: ${err.message ?: "unavailable"}")
        }
    }

    private fun probeRingerMode(): ToggleState {
        val audio = context.getSystemService(AudioManager::class.java) ?: return ToggleState.UNKNOWN
        return if (audio.ringerMode == AudioManager.RINGER_MODE_NORMAL) ToggleState.ON else ToggleState.OFF
    }

    private fun applyRingerMode(entry: ToggleEntry, desiredState: ToggleState): ToggleExecutionOutcome {
        val audio = context.getSystemService(AudioManager::class.java)
            ?: return ToggleExecutionOutcome.Failed("AudioManager unavailable")
        val offMode = entry.parsedPayload()["offMode"]?.lowercase() ?: "vibrate"
        if (desiredState == ToggleState.OFF && offMode == "silent") {
            val nm = context.getSystemService(NotificationManager::class.java)
            if (nm != null && !nm.isNotificationPolicyAccessGranted) {
                val intent = Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                runCatching { context.startActivity(intent) }
                return ToggleExecutionOutcome.Failed(
                    reason = "Grant Do Not Disturb access for Silent mode.",
                    needsPermission = true,
                )
            }
        }
        val targetMode = when {
            desiredState == ToggleState.ON -> AudioManager.RINGER_MODE_NORMAL
            offMode == "silent" -> AudioManager.RINGER_MODE_SILENT
            else -> AudioManager.RINGER_MODE_VIBRATE
        }
        return runCatching {
            audio.ringerMode = targetMode
            ToggleExecutionOutcome.Applied(desiredState, "Ringer set to ${if (desiredState == ToggleState.ON) "Normal" else offMode}")
        }.getOrElse { err ->
            ToggleExecutionOutcome.Failed("Ringer update failed: ${err.message ?: "denied"}")
        }
    }

    private fun probeAutoRotate(): ToggleState {
        val enabled = runCatching {
            Settings.System.getInt(context.contentResolver, Settings.System.ACCELEROMETER_ROTATION, 0)
        }.getOrDefault(0)
        return if (enabled == 1) ToggleState.ON else ToggleState.OFF
    }

    private fun applyAutoRotate(desiredState: ToggleState): ToggleExecutionOutcome {
        if (!Settings.System.canWrite(context)) {
            openWriteSettingsPermission()
            return ToggleExecutionOutcome.Failed(
                reason = "Grant 'Modify system settings' to toggle Auto-Rotate.",
                needsPermission = true,
            )
        }
        val value = if (desiredState == ToggleState.ON) 1 else 0
        val ok = Settings.System.putInt(context.contentResolver, Settings.System.ACCELEROMETER_ROTATION, value)
        return if (ok) {
            ToggleExecutionOutcome.Applied(desiredState, "Auto-Rotate ${desiredState.name}")
        } else {
            ToggleExecutionOutcome.Failed("Failed to update ACCELEROMETER_ROTATION")
        }
    }

    private fun applyAppLauncher(entry: ToggleEntry): ToggleExecutionOutcome {
        val pkg = entry.parsedPayload()["packageName"]?.trim().orEmpty()
        if (pkg.isEmpty()) {
            return ToggleExecutionOutcome.Failed("App Launcher requires packageName in payload.")
        }
        val launchIntent = context.packageManager.getLaunchIntentForPackage(pkg)
            ?: return ToggleExecutionOutcome.Failed("No launchable activity found for $pkg")
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            context.startActivity(launchIntent)
            ToggleExecutionOutcome.Applied(ToggleState.OFF, "Launched $pkg")
        }.getOrElse { err ->
            ToggleExecutionOutcome.Failed("Failed to launch $pkg: ${err.message}")
        }
    }

    private fun applySettingsDeeplink(entry: ToggleEntry): ToggleExecutionOutcome {
        val payload = entry.parsedPayload()
        val target = DeeplinkTarget.fromKey(payload["target"])
        val intent = when (target) {
            DeeplinkTarget.PRIVATE_DNS -> Intent("android.settings.PRIVATE_DNS_SETTINGS")
            DeeplinkTarget.DEVELOPER_OPTIONS -> Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
            DeeplinkTarget.APP_INFO -> {
                val pkg = payload["packageName"]?.takeIf { it.isNotBlank() } ?: context.packageName
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$pkg"))
            }
        }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        return runCatching {
            context.startActivity(intent)
            ToggleExecutionOutcome.Applied(ToggleState.OFF, "Opened ${target.label}")
        }.getOrElse {
            if (target == DeeplinkTarget.PRIVATE_DNS) {
                runCatching {
                    context.startActivity(
                        Intent(Settings.ACTION_WIRELESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                    ToggleExecutionOutcome.Applied(ToggleState.OFF, "Opened Network Settings")
                }.getOrElse { err ->
                    ToggleExecutionOutcome.Failed("Unable to open settings: ${err.message}")
                }
            } else {
                ToggleExecutionOutcome.Failed("Unable to open ${target.label}")
            }
        }
    }

    private fun applyCustomIntent(entry: ToggleEntry): ToggleExecutionOutcome {
        val payload = entry.parsedPayload()
        val action = payload["action"]?.trim().orEmpty()
        val pkg = payload["packageName"]?.trim().orEmpty()
        val cls = payload["className"]?.trim().orEmpty()
        if (action.isEmpty() && (pkg.isEmpty() || cls.isEmpty())) {
            return ToggleExecutionOutcome.Failed("Custom Intent requires action or package+className.")
        }
        val intent = Intent().apply {
            if (action.isNotEmpty()) setAction(action)
            if (pkg.isNotEmpty() && cls.isNotEmpty()) {
                component = ComponentName(pkg, cls)
            } else if (pkg.isNotEmpty()) {
                setPackage(pkg)
            }
            payload["dataUri"]?.takeIf { it.isNotBlank() }?.let { data = Uri.parse(it) }
            payload["extras"]?.split(';')?.forEach { pair ->
                val idx = pair.indexOf('=')
                if (idx > 0) putExtra(pair.substring(0, idx).trim(), pair.substring(idx + 1).trim())
            }
        }
        val target = payload["intentTarget"]?.lowercase() ?: "activity"
        return runCatching {
            if (target == "broadcast") {
                context.sendBroadcast(intent)
            } else {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
            }
            ToggleExecutionOutcome.Applied(ToggleState.OFF, "Dispatched custom intent")
        }.getOrElse { err ->
            ToggleExecutionOutcome.Failed("Intent dispatch failed: ${err.message}")
        }
    }

    private fun openWriteSettingsPermission() {
        val intent = Intent(
            Settings.ACTION_MANAGE_WRITE_SETTINGS,
            Uri.parse("package:${context.packageName}"),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    companion object {
        private const val DEFAULT_CAFFEINE_MS = 1_800_000
    }
}

private object TorchStateTracker {
    @Volatile
    private var lastKnownTorchOn: Boolean = false

    @Volatile
    private var callbackRegistered: Boolean = false

    fun findTorchCameraId(manager: CameraManager): String? =
        runCatching {
            manager.cameraIdList.firstOrNull { id ->
                manager.getCameraCharacteristics(id)
                    .get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
        }.getOrNull()

    fun probe(context: Context): ToggleState {
        val manager = context.getSystemService(CameraManager::class.java) ?: return ToggleState.UNKNOWN
        val torchId = findTorchCameraId(manager) ?: return ToggleState.UNKNOWN
        if (!callbackRegistered) {
            synchronized(this) {
                if (!callbackRegistered) {
                    runCatching {
                        manager.registerTorchCallback(
                            object : CameraManager.TorchCallback() {
                                override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
                                    if (cameraId == torchId) lastKnownTorchOn = enabled
                                }
                            },
                            Handler(Looper.getMainLooper()),
                        )
                        callbackRegistered = true
                    }
                }
            }
        }
        return if (lastKnownTorchOn) ToggleState.ON else ToggleState.OFF
    }

    fun recordLocalState(enabled: Boolean) {
        lastKnownTorchOn = enabled
    }
}
