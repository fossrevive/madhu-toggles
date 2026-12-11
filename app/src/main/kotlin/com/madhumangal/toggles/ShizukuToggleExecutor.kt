/*
 * Copyright 2026 Madhu Project Contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.madhumangal.toggles

import android.content.pm.PackageManager
import rikka.shizuku.Shizuku
import java.io.InputStream
import java.nio.charset.StandardCharsets

enum class ShizukuStatus {
    UNAVAILABLE,
    UNAUTHORIZED,
    READY,
}

data class ShizukuCommandResult(
    val exitCode: Int,
    val stdout: String,
    val stderr: String = "",
)

interface ShizukuGateway {
    fun queryStatus(): ShizukuStatus
    fun requestPermission(requestCode: Int = 501): Boolean
    fun execute(argv: List<String>, stdinStream: InputStream? = null): ShizukuCommandResult
}

/**
 * Binder/provider abstraction compatible with Shizuku, Shizuku-Next, and Porter.
 * Only queried or invoked when a SHIZUKU mode tile is explicitly evaluated.
 */
object DefaultShizukuGateway : ShizukuGateway {

    override fun queryStatus(): ShizukuStatus {
        val alive = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
        if (!alive) return ShizukuStatus.UNAVAILABLE
        val granted = runCatching {
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)
        return if (granted) ShizukuStatus.READY else ShizukuStatus.UNAUTHORIZED
    }

    override fun requestPermission(requestCode: Int): Boolean {
        if (queryStatus() != ShizukuStatus.UNAUTHORIZED) return false
        return runCatching {
            Shizuku.requestPermission(requestCode)
            true
        }.getOrDefault(false)
    }

    override fun execute(argv: List<String>, stdinStream: InputStream?): ShizukuCommandResult {
        if (queryStatus() != ShizukuStatus.READY) {
            return ShizukuCommandResult(exitCode = -1, stdout = "", stderr = "Shizuku not ready")
        }
        return runCatching {
            val method = Shizuku::class.java.getDeclaredMethod(
                "newProcess",
                Array<String>::class.java,
                Array<String>::class.java,
                String::class.java,
            )
            method.isAccessible = true
            val process = method.invoke(null, argv.toTypedArray(), null, null) as Process
            if (stdinStream != null) {
                process.outputStream.use { out ->
                    stdinStream.use { input -> input.copyTo(out) }
                }
            } else {
                process.outputStream.close()
            }
            val stdout = process.inputStream.bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
            val stderr = process.errorStream.bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
            val code = process.waitFor()
            ShizukuCommandResult(exitCode = code, stdout = stdout, stderr = stderr)
        }.getOrElse { err ->
            ShizukuCommandResult(exitCode = -1, stdout = "", stderr = err.message ?: "Shizuku execution failed")
        }
    }
}

/**
 * Executes Shizuku-backed privileged toggles (package install/uninstall, freeze/unfreeze,
 * system settings, and custom shell scripts) with pre-execution probe support.
 */
class ShizukuToggleExecutor(
    private val gateway: ShizukuGateway = DefaultShizukuGateway,
    private val safStreamOpener: ((String) -> Pair<Long, InputStream>?)? = null,
) : ToggleHandler {

    override fun probeState(entry: ToggleEntry): ToggleState {
        if (entry.mode != ToggleMode.SHIZUKU) return ToggleState.UNKNOWN
        if (gateway.queryStatus() != ShizukuStatus.READY) return ToggleState.UNKNOWN
        val payload = entry.parsedPayload()
        return runCatching {
            when (entry.actionType) {
                ToggleActionType.PACKAGE_INSTALL_UNINSTALL -> {
                    val pkg = payload["packageName"].orEmpty()
                    val res = gateway.execute(ShizukuCommandBuilder.buildPackageProbeCommand(pkg))
                    ShizukuCommandBuilder.interpretPackageInstalledProbe(res.exitCode, res.stdout)
                }
                ToggleActionType.PACKAGE_FREEZE -> {
                    val pkg = payload["packageName"].orEmpty()
                    val res = gateway.execute(ShizukuCommandBuilder.buildPackageFreezeProbeCommand(pkg))
                    ShizukuCommandBuilder.interpretPackageEnabledProbe(pkg, res.exitCode, res.stdout)
                }
                ToggleActionType.SYSTEM_SETTING -> {
                    val ns = payload["namespace"].orEmpty()
                    val key = payload["key"].orEmpty()
                    val onVal = payload["onValue"].orEmpty()
                    val offVal = payload["offValue"].orEmpty()
                    val res = gateway.execute(ShizukuCommandBuilder.buildSystemSettingProbeCommand(ns, key))
                    ShizukuCommandBuilder.interpretSystemSettingProbe(res.exitCode, res.stdout, onVal, offVal)
                }
                ToggleActionType.CUSTOM_SHELL -> {
                    val probeCmd = payload["probeCommand"].orEmpty()
                    if (probeCmd.isBlank()) return ToggleState.UNKNOWN
                    val expected = payload["probeExpectedOutput"].orEmpty()
                    val res = gateway.execute(ShizukuCommandBuilder.buildCustomShellCommand(probeCmd))
                    ShizukuCommandBuilder.interpretCustomShellProbe(res.exitCode, res.stdout, expected)
                }
                else -> ToggleState.UNKNOWN
            }
        }.getOrDefault(ToggleState.UNKNOWN)
    }

    override fun applyState(entry: ToggleEntry, desiredState: ToggleState): ToggleExecutionOutcome {
        return when (gateway.queryStatus()) {
            ShizukuStatus.UNAVAILABLE -> ToggleExecutionOutcome.Failed(
                reason = "Shizuku / Shizuku-Next / Porter is not running.",
                shizukuUnavailable = true,
            )
            ShizukuStatus.UNAUTHORIZED -> {
                gateway.requestPermission()
                ToggleExecutionOutcome.Failed(
                    reason = "Shizuku permission requested; grant access and tap again.",
                    needsPermission = true,
                )
            }
            ShizukuStatus.READY -> executeReady(entry, desiredState)
        }
    }

    private fun executeReady(entry: ToggleEntry, desiredState: ToggleState): ToggleExecutionOutcome {
        val payload = entry.parsedPayload()
        return runCatching {
            when (entry.actionType) {
                ToggleActionType.PACKAGE_INSTALL_UNINSTALL -> executeInstallUninstall(payload, desiredState)
                ToggleActionType.PACKAGE_FREEZE -> executeFreeze(payload, desiredState)
                ToggleActionType.SYSTEM_SETTING -> executeSystemSetting(payload, desiredState)
                ToggleActionType.CUSTOM_SHELL -> executeCustomShell(payload, desiredState)
                else -> ToggleExecutionOutcome.Failed("Unsupported Shizuku action: ${entry.actionType.name}")
            }
        }.getOrElse { err ->
            ToggleExecutionOutcome.Failed(err.message ?: "Invalid Shizuku toggle configuration")
        }
    }

    private fun executeInstallUninstall(
        payload: Map<String, String>,
        desiredState: ToggleState,
    ): ToggleExecutionOutcome {
        val pkg = payload["packageName"].orEmpty()
        val apkUri = payload["apkUri"]?.trim().orEmpty()
        val apkPath = payload["apkPath"]?.trim().orEmpty()
        if (desiredState == ToggleState.ON && apkUri.isNotEmpty() && safStreamOpener != null) {
            val opened = safStreamOpener.invoke(apkUri)
                ?: return ToggleExecutionOutcome.Failed("Cannot open SAF APK URI: $apkUri")
            val (size, stream) = opened
            val cmd = ShizukuCommandBuilder.buildPackageStreamInstallCommand(size)
            val res = gateway.execute(cmd, stdinStream = stream)
            return toOutcome(res, desiredState, "Installed APK from SAF URI")
        }
        val cmd = if (desiredState == ToggleState.ON) {
            ShizukuCommandBuilder.buildPackageInstallCommand(pkg, apkPath)
        } else {
            ShizukuCommandBuilder.buildPackageUninstallCommand(pkg)
        }
        val res = gateway.execute(cmd)
        val verb = if (desiredState == ToggleState.ON) "Installed" else "Uninstalled"
        return toOutcome(res, desiredState, "$verb $pkg")
    }

    private fun executeFreeze(
        payload: Map<String, String>,
        desiredState: ToggleState,
    ): ToggleExecutionOutcome {
        val pkg = payload["packageName"].orEmpty()
        val enable = desiredState == ToggleState.ON
        val cmd = ShizukuCommandBuilder.buildPackageFreezeApplyCommand(pkg, enable)
        val res = gateway.execute(cmd)
        val verb = if (enable) "Enabled" else "Disabled"
        return toOutcome(res, desiredState, "$verb $pkg")
    }

    private fun executeSystemSetting(
        payload: Map<String, String>,
        desiredState: ToggleState,
    ): ToggleExecutionOutcome {
        val ns = payload["namespace"].orEmpty()
        val key = payload["key"].orEmpty()
        val value = if (desiredState == ToggleState.ON) {
            payload["onValue"].orEmpty()
        } else {
            payload["offValue"].orEmpty()
        }
        val cmd = ShizukuCommandBuilder.buildSystemSettingPutCommand(ns, key, value)
        val res = gateway.execute(cmd)
        return toOutcome(res, desiredState, "Set $ns/$key = $value")
    }

    private fun executeCustomShell(
        payload: Map<String, String>,
        desiredState: ToggleState,
    ): ToggleExecutionOutcome {
        val script = if (desiredState == ToggleState.ON) {
            payload["onCommand"].orEmpty()
        } else {
            payload["offCommand"].orEmpty()
        }
        val cmd = ShizukuCommandBuilder.buildCustomShellCommand(script)
        val res = gateway.execute(cmd)
        return toOutcome(res, desiredState, "Shell ${desiredState.name} completed")
    }

    private fun toOutcome(
        res: ShizukuCommandResult,
        desiredState: ToggleState,
        successDetail: String,
    ): ToggleExecutionOutcome {
        if (res.exitCode == 0) {
            return ToggleExecutionOutcome.Applied(desiredState, successDetail)
        }
        val detail = res.stderr.trim().ifEmpty { res.stdout.trim() }.ifEmpty { "exit=${res.exitCode}" }
        return ToggleExecutionOutcome.Failed("Shizuku command failed: $detail")
    }
}
