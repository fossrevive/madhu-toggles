/*
 * Copyright 2026 Madhu Project Contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.madhumangal.toggles

/**
 * Pure-Kotlin command builder and safe argument validator for Shizuku privileged toggles.
 */
object ShizukuCommandBuilder {

    private val PACKAGE_REGEX = Regex("^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z0-9_]+)+$")
    private val SETTING_KEY_REGEX = Regex("^[a-zA-Z0-9_.-]+$")
    private val ALLOWED_NAMESPACES = setOf("system", "global", "secure")

    fun validatePackageName(packageName: String): String {
        val trimmed = packageName.trim()
        require(PACKAGE_REGEX.matches(trimmed)) {
            "Invalid Android package name: '$trimmed'"
        }
        return trimmed
    }

    fun validateSettingNamespace(namespace: String): String {
        val normalized = namespace.trim().lowercase()
        require(normalized in ALLOWED_NAMESPACES) {
            "Invalid settings namespace '$namespace'; expected system, global, or secure"
        }
        return normalized
    }

    fun validateSettingKey(key: String): String {
        val trimmed = key.trim()
        require(trimmed.isNotEmpty() && SETTING_KEY_REGEX.matches(trimmed)) {
            "Invalid setting key: '$trimmed'"
        }
        return trimmed
    }

    fun validateSettingValue(value: String): String {
        val trimmed = value.trim()
        require(trimmed.isNotEmpty() && !trimmed.contains('\n') && !trimmed.contains('\r') && !trimmed.contains('\u0000')) {
            "Invalid setting value"
        }
        return trimmed
    }

    fun validateApkPath(apkPath: String): String {
        val trimmed = apkPath.trim()
        require(trimmed.isNotEmpty() && !trimmed.contains('\n') && !trimmed.contains('\r') && !trimmed.contains('\u0000')) {
            "Invalid APK path"
        }
        require(trimmed.startsWith("/")) {
            "Local APK path must be absolute: '$trimmed'"
        }
        return trimmed
    }

    fun buildPackageProbeCommand(packageName: String): List<String> =
        listOf("pm", "path", validatePackageName(packageName))

    fun buildPackageInstallCommand(packageName: String, apkPath: String? = null): List<String> {
        val cleanPath = apkPath?.trim().orEmpty()
        return if (cleanPath.isNotEmpty()) {
            listOf("pm", "install", "-r", validateApkPath(cleanPath))
        } else {
            listOf("pm", "install-existing", validatePackageName(packageName))
        }
    }

    fun buildPackageStreamInstallCommand(byteSize: Long): List<String> {
        require(byteSize > 0L) { "APK stream size must be positive" }
        return listOf("pm", "install", "-r", "-S", byteSize.toString())
    }

    fun buildPackageUninstallCommand(packageName: String): List<String> =
        listOf("pm", "uninstall", "--user", "0", validatePackageName(packageName))

    fun buildPackageFreezeProbeCommand(packageName: String): List<String> =
        listOf("pm", "list", "packages", "-e", validatePackageName(packageName))

    fun buildPackageFreezeApplyCommand(packageName: String, enable: Boolean): List<String> {
        val pkg = validatePackageName(packageName)
        return if (enable) {
            listOf("pm", "enable", pkg)
        } else {
            listOf("pm", "disable-user", "--user", "0", pkg)
        }
    }

    fun buildSystemSettingProbeCommand(namespace: String, key: String): List<String> =
        listOf("settings", "get", validateSettingNamespace(namespace), validateSettingKey(key))

    fun buildSystemSettingPutCommand(namespace: String, key: String, value: String): List<String> =
        listOf(
            "settings",
            "put",
            validateSettingNamespace(namespace),
            validateSettingKey(key),
            validateSettingValue(value),
        )

    fun buildCustomShellCommand(script: String): List<String> {
        val trimmed = script.trim()
        require(trimmed.isNotEmpty() && !trimmed.contains('\u0000')) {
            "Shell command cannot be blank"
        }
        return listOf("sh", "-c", trimmed)
    }

    fun interpretPackageInstalledProbe(exitCode: Int, stdout: String): ToggleState {
        if (exitCode != 0) return ToggleState.OFF
        val hasPath = stdout.lineSequence().any { it.trim().startsWith("package:") }
        return if (hasPath) ToggleState.ON else ToggleState.OFF
    }

    fun interpretPackageEnabledProbe(packageName: String, exitCode: Int, stdout: String): ToggleState {
        if (exitCode != 0) return ToggleState.UNKNOWN
        val pkg = validatePackageName(packageName)
        val isEnabled = stdout.lineSequence().any { it.trim() == "package:$pkg" }
        return if (isEnabled) ToggleState.ON else ToggleState.OFF
    }

    fun interpretSystemSettingProbe(
        exitCode: Int,
        stdout: String,
        onValue: String,
        offValue: String,
    ): ToggleState {
        if (exitCode != 0) return ToggleState.UNKNOWN
        val actual = stdout.trim()
        return when {
            actual == onValue.trim() -> ToggleState.ON
            actual == offValue.trim() -> ToggleState.OFF
            actual == "null" && offValue.trim().equals("null", ignoreCase = true) -> ToggleState.OFF
            else -> ToggleState.UNKNOWN
        }
    }

    fun interpretCustomShellProbe(
        exitCode: Int,
        stdout: String,
        expectedOnOutput: String,
    ): ToggleState {
        val expected = expectedOnOutput.trim()
        return if (expected.isNotEmpty()) {
            if (exitCode == 0 && stdout.trim() == expected) ToggleState.ON else ToggleState.OFF
        } else {
            if (exitCode == 0) ToggleState.ON else ToggleState.OFF
        }
    }
}
