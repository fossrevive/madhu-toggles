/*
 * Copyright 2026 Madhu Project Contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.madhumangal.toggles

enum class ToggleMode(val displayName: String) {
    STANDARD("Standard (No Shizuku)"),
    SHIZUKU("Shizuku Privileged"),
}

enum class ToggleActionType(
    val requiredMode: ToggleMode,
    val displayName: String,
    val isStateful: Boolean,
) {
    CAFFEINE(ToggleMode.STANDARD, "Caffeine (Screen Awake)", true),
    FLASHLIGHT(ToggleMode.STANDARD, "Flashlight Torch", true),
    RINGER_MODE(ToggleMode.STANDARD, "Ringer Mode", true),
    AUTO_ROTATE(ToggleMode.STANDARD, "Auto-Rotate Screen", true),
    APP_LAUNCHER(ToggleMode.STANDARD, "App Launcher", false),
    SETTINGS_DEEPLINK(ToggleMode.STANDARD, "Settings Deeplink", false),
    CUSTOM_INTENT(ToggleMode.STANDARD, "Custom Intent", false),
    PACKAGE_INSTALL_UNINSTALL(ToggleMode.SHIZUKU, "Package Install / Uninstall", true),
    PACKAGE_FREEZE(ToggleMode.SHIZUKU, "Package Freeze / Unfreeze", true),
    SYSTEM_SETTING(ToggleMode.SHIZUKU, "System Setting (put/get)", true),
    CUSTOM_SHELL(ToggleMode.SHIZUKU, "Custom Shell (ON/OFF/Probe)", true),
    ;

    companion object {
        fun forMode(mode: ToggleMode): List<ToggleActionType> =
            entries.filter { it.requiredMode == mode }
    }
}

enum class ToggleState {
    ON,
    OFF,
    UNKNOWN,
    ;

    fun flipped(): ToggleState = when (this) {
        ON -> OFF
        OFF -> ON
        UNKNOWN -> ON
    }
}

enum class DeeplinkTarget(val key: String, val label: String) {
    PRIVATE_DNS("private_dns", "Private DNS"),
    DEVELOPER_OPTIONS("developer_options", "Developer Options"),
    APP_INFO("app_info", "App Info"),
    ;

    companion object {
        fun fromKey(key: String?): DeeplinkTarget =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: PRIVATE_DNS
    }
}

sealed interface ToggleExecutionOutcome {
    data class Applied(val state: ToggleState, val detail: String) : ToggleExecutionOutcome
    data class NoOp(val state: ToggleState, val detail: String) : ToggleExecutionOutcome
    data class Failed(
        val reason: String,
        val shizukuUnavailable: Boolean = false,
        val needsPermission: Boolean = false,
    ) : ToggleExecutionOutcome
}

data class ToggleEntry(
    val id: String,
    val slotIndex: Int,
    val label: String,
    val subtitle: String,
    val mode: ToggleMode,
    val actionType: ToggleActionType,
    val payloadJson: String = "{}",
    val silent: Boolean = true,
    val enabled: Boolean = true,
) {
    init {
        require(slotIndex in 1..MAX_SLOTS) { "slotIndex must be 1..$MAX_SLOTS" }
    }

    fun parsedPayload(): Map<String, String> = parsePayloadMap(payloadJson)

    fun toMap(): Map<String, Any?> = linkedMapOf(
        "id" to id,
        "slotIndex" to slotIndex,
        "label" to label,
        "subtitle" to subtitle,
        "mode" to mode.name,
        "actionType" to actionType.name,
        "payloadJson" to payloadJson,
        "silent" to silent,
        "enabled" to enabled,
    )

    companion object {
        const val MAX_SLOTS = 8

        fun parsePayloadMap(rawJson: String): Map<String, String> {
            if (rawJson.isBlank()) return emptyMap()
            return runCatching {
                SimpleJson.parseObject(rawJson).entries.associate { (k, v) ->
                    k to (v?.toString().orEmpty())
                }
            }.getOrDefault(emptyMap())
        }

        fun encodePayloadMap(values: Map<String, String>): String {
            val cleaned = values.filterValues { it.isNotBlank() }
            return SimpleJson.stringify(cleaned)
        }

        fun fromMap(map: Map<String, Any?>): ToggleEntry? {
            val slot = (map["slotIndex"] as? Number)?.toInt() ?: return null
            if (slot !in 1..MAX_SLOTS) return null
            val actionType = (map["actionType"] as? String)
                ?.let { raw -> ToggleActionType.entries.firstOrNull { it.name == raw } }
                ?: return null
            val mode = (map["mode"] as? String)
                ?.let { raw -> ToggleMode.entries.firstOrNull { it.name == raw } }
                ?: actionType.requiredMode
            val normalizedMode = actionType.requiredMode.takeIf { mode == it } ?: actionType.requiredMode
            val id = (map["id"] as? String)?.takeIf { it.isNotBlank() } ?: "slot-$slot"
            val label = (map["label"] as? String)?.takeIf { it.isNotBlank() } ?: "Slot $slot"
            val subtitle = (map["subtitle"] as? String).orEmpty()
            val payloadJson = (map["payloadJson"] as? String)?.takeIf { it.isNotBlank() } ?: "{}"
            val silent = (map["silent"] as? Boolean) ?: true
            val enabled = (map["enabled"] as? Boolean) ?: true
            return ToggleEntry(
                id = id,
                slotIndex = slot,
                label = label,
                subtitle = subtitle,
                mode = normalizedMode,
                actionType = actionType,
                payloadJson = payloadJson,
                silent = silent,
                enabled = enabled,
            )
        }
    }
}

object TogglePresets {

    fun defaultEntries(): List<ToggleEntry> = listOf(
        caffeine(1, enabled = true),
        flashlight(2, enabled = true),
        ringerMode(3, enabled = true),
        privateDnsDeeplink(4, enabled = true),
        shizukuStubInstallUninstall(5, enabled = false),
        unconfiguredSlot(6, ToggleActionType.AUTO_ROTATE, "Auto-Rotate", "Screen rotation toggle"),
        unconfiguredSlot(7, ToggleActionType.PACKAGE_FREEZE, "Freeze App", "Shizuku pm enable/disable"),
        unconfiguredSlot(8, ToggleActionType.CUSTOM_SHELL, "Custom Shell", "Shizuku ON/OFF/Probe"),
    )

    fun caffeine(slotIndex: Int, enabled: Boolean = true): ToggleEntry = ToggleEntry(
        id = "slot-$slotIndex",
        slotIndex = slotIndex,
        label = "Caffeine",
        subtitle = "Keep screen awake (30m)",
        mode = ToggleMode.STANDARD,
        actionType = ToggleActionType.CAFFEINE,
        payloadJson = ToggleEntry.encodePayloadMap(mapOf("timeoutMs" to "1800000")),
        silent = true,
        enabled = enabled,
    )

    fun flashlight(slotIndex: Int, enabled: Boolean = true): ToggleEntry = ToggleEntry(
        id = "slot-$slotIndex",
        slotIndex = slotIndex,
        label = "Flashlight",
        subtitle = "Camera torch toggle",
        mode = ToggleMode.STANDARD,
        actionType = ToggleActionType.FLASHLIGHT,
        payloadJson = "{}",
        silent = true,
        enabled = enabled,
    )

    fun ringerMode(slotIndex: Int, enabled: Boolean = true): ToggleEntry = ToggleEntry(
        id = "slot-$slotIndex",
        slotIndex = slotIndex,
        label = "Ringer Mode",
        subtitle = "Normal / Vibrate toggle",
        mode = ToggleMode.STANDARD,
        actionType = ToggleActionType.RINGER_MODE,
        payloadJson = ToggleEntry.encodePayloadMap(mapOf("offMode" to "vibrate")),
        silent = true,
        enabled = enabled,
    )

    fun privateDnsDeeplink(slotIndex: Int, enabled: Boolean = true): ToggleEntry = ToggleEntry(
        id = "slot-$slotIndex",
        slotIndex = slotIndex,
        label = "Private DNS",
        subtitle = "Open Private DNS settings",
        mode = ToggleMode.STANDARD,
        actionType = ToggleActionType.SETTINGS_DEEPLINK,
        payloadJson = ToggleEntry.encodePayloadMap(mapOf("target" to DeeplinkTarget.PRIVATE_DNS.key)),
        silent = true,
        enabled = enabled,
    )

    fun shizukuStubInstallUninstall(slotIndex: Int, enabled: Boolean = true): ToggleEntry = ToggleEntry(
        id = "slot-$slotIndex",
        slotIndex = slotIndex,
        label = "Shizuku Stub",
        subtitle = "Install / uninstall stub APK",
        mode = ToggleMode.SHIZUKU,
        actionType = ToggleActionType.PACKAGE_INSTALL_UNINSTALL,
        payloadJson = ToggleEntry.encodePayloadMap(
            mapOf(
                "packageName" to "moe.shizuku.stub",
                "apkPath" to "/data/local/tmp/shizuku-stub.apk",
            )
        ),
        silent = true,
        enabled = enabled,
    )

    fun packageFreezePreset(slotIndex: Int): ToggleEntry = ToggleEntry(
        id = "slot-$slotIndex",
        slotIndex = slotIndex,
        label = "App Freeze",
        subtitle = "Enable / disable package via Shizuku",
        mode = ToggleMode.SHIZUKU,
        actionType = ToggleActionType.PACKAGE_FREEZE,
        payloadJson = ToggleEntry.encodePayloadMap(mapOf("packageName" to "com.example.app")),
        silent = true,
        enabled = true,
    )

    fun systemSettingPreset(slotIndex: Int): ToggleEntry = ToggleEntry(
        id = "slot-$slotIndex",
        slotIndex = slotIndex,
        label = "Private DNS (Shizuku)",
        subtitle = "settings put global private_dns_mode",
        mode = ToggleMode.SHIZUKU,
        actionType = ToggleActionType.SYSTEM_SETTING,
        payloadJson = ToggleEntry.encodePayloadMap(
            mapOf(
                "namespace" to "global",
                "key" to "private_dns_mode",
                "onValue" to "opportunistic",
                "offValue" to "off",
            )
        ),
        silent = true,
        enabled = true,
    )

    fun grayscalePreset(slotIndex: Int): ToggleEntry = ToggleEntry(
        id = "slot-$slotIndex",
        slotIndex = slotIndex,
        label = "Grayscale Bedtime",
        subtitle = "Monochrome reading mode (Shizuku)",
        mode = ToggleMode.SHIZUKU,
        actionType = ToggleActionType.SYSTEM_SETTING,
        payloadJson = ToggleEntry.encodePayloadMap(
            mapOf(
                "namespace" to "secure",
                "key" to "accessibility_display_daltonizer_enabled",
                "onValue" to "1",
                "offValue" to "0",
            )
        ),
        silent = true,
        enabled = true,
    )

    fun autoRotatePreset(slotIndex: Int): ToggleEntry = ToggleEntry(
        id = "slot-$slotIndex",
        slotIndex = slotIndex,
        label = "Auto-Rotate",
        subtitle = "Screen orientation lock toggle",
        mode = ToggleMode.STANDARD,
        actionType = ToggleActionType.AUTO_ROTATE,
        payloadJson = "{}",
        silent = true,
        enabled = true,
    )

    fun devOptionsDeeplink(slotIndex: Int): ToggleEntry = ToggleEntry(
        id = "slot-$slotIndex",
        slotIndex = slotIndex,
        label = "Developer Options",
        subtitle = "Open Android developer settings",
        mode = ToggleMode.STANDARD,
        actionType = ToggleActionType.SETTINGS_DEEPLINK,
        payloadJson = ToggleEntry.encodePayloadMap(mapOf("target" to DeeplinkTarget.DEVELOPER_OPTIONS.key)),
        silent = true,
        enabled = true,
    )

    fun allCuratedPresets(slotIndex: Int): List<ToggleEntry> = listOf(
        caffeine(slotIndex),
        flashlight(slotIndex),
        ringerMode(slotIndex),
        autoRotatePreset(slotIndex),
        privateDnsDeeplink(slotIndex),
        devOptionsDeeplink(slotIndex),
        systemSettingPreset(slotIndex),
        grayscalePreset(slotIndex),
        packageFreezePreset(slotIndex),
        shizukuStubInstallUninstall(slotIndex),
    )

    private fun unconfiguredSlot(
        slotIndex: Int,
        actionType: ToggleActionType,
        label: String,
        subtitle: String,
    ): ToggleEntry = ToggleEntry(
        id = "slot-$slotIndex",
        slotIndex = slotIndex,
        label = label,
        subtitle = subtitle,
        mode = actionType.requiredMode,
        actionType = actionType,
        payloadJson = "{}",
        silent = true,
        enabled = false,
    )
}
