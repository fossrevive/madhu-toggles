/*
 * Copyright 2026 Madhu Project Contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.madhumangal.toggles

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ShizukuCommandBuilderTest {

    @Test
    fun `builds install and uninstall commands for apk path and install-existing`() {
        assertEquals(
            listOf("pm", "install", "-r", "/data/local/tmp/shizuku-stub.apk"),
            ShizukuCommandBuilder.buildPackageInstallCommand("moe.shizuku.stub", "/data/local/tmp/shizuku-stub.apk"),
        )
        assertEquals(
            listOf("pm", "install-existing", "moe.shizuku.stub"),
            ShizukuCommandBuilder.buildPackageInstallCommand("moe.shizuku.stub", null),
        )
        assertEquals(
            listOf("pm", "uninstall", "--user", "0", "moe.shizuku.stub"),
            ShizukuCommandBuilder.buildPackageUninstallCommand("moe.shizuku.stub"),
        )
        assertEquals(
            listOf("pm", "path", "moe.shizuku.stub"),
            ShizukuCommandBuilder.buildPackageProbeCommand("moe.shizuku.stub"),
        )
    }

    @Test
    fun `builds package freeze and system settings commands`() {
        assertEquals(
            listOf("pm", "enable", "com.example.app"),
            ShizukuCommandBuilder.buildPackageFreezeApplyCommand("com.example.app", enable = true),
        )
        assertEquals(
            listOf("pm", "disable-user", "--user", "0", "com.example.app"),
            ShizukuCommandBuilder.buildPackageFreezeApplyCommand("com.example.app", enable = false),
        )
        assertEquals(
            listOf("settings", "put", "global", "private_dns_mode", "opportunistic"),
            ShizukuCommandBuilder.buildSystemSettingPutCommand("global", "private_dns_mode", "opportunistic"),
        )
        assertEquals(
            listOf("settings", "get", "secure", "accessibility_enabled"),
            ShizukuCommandBuilder.buildSystemSettingProbeCommand("secure", "accessibility_enabled"),
        )
        assertEquals(
            listOf("sh", "-c", "svc wifi disable"),
            ShizukuCommandBuilder.buildCustomShellCommand("svc wifi disable"),
        )
    }

    @Test
    fun `rejects unsafe or malformed arguments`() {
        assertThrows(IllegalArgumentException::class.java) {
            ShizukuCommandBuilder.validatePackageName("com.bad;rm -rf /")
        }
        assertThrows(IllegalArgumentException::class.java) {
            ShizukuCommandBuilder.validatePackageName("singleword")
        }
        assertThrows(IllegalArgumentException::class.java) {
            ShizukuCommandBuilder.validateSettingNamespace("vendor")
        }
        assertThrows(IllegalArgumentException::class.java) {
            ShizukuCommandBuilder.validateSettingKey("bad key;whoami")
        }
        assertThrows(IllegalArgumentException::class.java) {
            ShizukuCommandBuilder.validateSettingValue("1\nrm -rf")
        }
        assertThrows(IllegalArgumentException::class.java) {
            ShizukuCommandBuilder.validateApkPath("relative/path.apk")
        }
        assertThrows(IllegalArgumentException::class.java) {
            ShizukuCommandBuilder.buildCustomShellCommand("   ")
        }
    }

    @Test
    fun `interprets probe outputs accurately without prefix collisions`() {
        assertEquals(
            ToggleState.ON,
            ShizukuCommandBuilder.interpretPackageInstalledProbe(0, "package:/data/app/moe.shizuku.stub/base.apk\n"),
        )
        assertEquals(
            ToggleState.OFF,
            ShizukuCommandBuilder.interpretPackageInstalledProbe(1, ""),
        )
        assertEquals(
            ToggleState.OFF,
            ShizukuCommandBuilder.interpretPackageEnabledProbe("com.foo.bar", 0, "package:com.foo.bar2\n"),
        )
        assertEquals(
            ToggleState.ON,
            ShizukuCommandBuilder.interpretPackageEnabledProbe("com.foo.bar", 0, "package:com.foo.bar\n"),
        )
        assertEquals(
            ToggleState.ON,
            ShizukuCommandBuilder.interpretSystemSettingProbe(0, "opportunistic\n", "opportunistic", "off"),
        )
        assertEquals(
            ToggleState.OFF,
            ShizukuCommandBuilder.interpretSystemSettingProbe(0, "off\n", "opportunistic", "off"),
        )
        assertEquals(
            ToggleState.ON,
            ShizukuCommandBuilder.interpretCustomShellProbe(0, "enabled\n", "enabled"),
        )
    }
}
