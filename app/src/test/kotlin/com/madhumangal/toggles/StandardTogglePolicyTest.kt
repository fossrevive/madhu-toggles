/*
 * Copyright 2026 Madhu Project Contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.madhumangal.toggles

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.InputStream

class StandardTogglePolicyTest {

    private class RecordingStandardHandler : ToggleHandler {
        var probeCalls = 0
        var applyCalls = 0

        override fun probeState(entry: ToggleEntry): ToggleState {
            probeCalls++
            return ToggleState.OFF
        }

        override fun applyState(entry: ToggleEntry, desiredState: ToggleState): ToggleExecutionOutcome {
            applyCalls++
            return ToggleExecutionOutcome.Applied(desiredState, "Standard applied")
        }
    }

    private class RecordingShizukuGateway(
        private val status: ShizukuStatus = ShizukuStatus.UNAVAILABLE,
    ) : ShizukuGateway {
        var statusQueries = 0
        var permissionRequests = 0
        var commandExecutions = 0

        override fun queryStatus(): ShizukuStatus {
            statusQueries++
            return status
        }

        override fun requestPermission(requestCode: Int): Boolean {
            permissionRequests++
            return false
        }

        override fun execute(argv: List<String>, stdinStream: InputStream?): ShizukuCommandResult {
            commandExecutions++
            return ShizukuCommandResult(0, "")
        }
    }

    @Test
    fun `standard mode tiles never query or request Shizuku API`() {
        val standardHandler = RecordingStandardHandler()
        val gateway = RecordingShizukuGateway(ShizukuStatus.UNAVAILABLE)
        val router = ToggleExecutionRouter(standardHandler, ShizukuToggleExecutor(gateway))

        val standardEntries = listOf(
            TogglePresets.caffeine(1, enabled = true),
            TogglePresets.flashlight(2, enabled = true),
            TogglePresets.ringerMode(3, enabled = true),
            TogglePresets.privateDnsDeeplink(4, enabled = true),
            ToggleEntry("s6", 6, "Rotate", "", ToggleMode.STANDARD, ToggleActionType.AUTO_ROTATE, "{}"),
            ToggleEntry("s7", 7, "Launch", "", ToggleMode.STANDARD, ToggleActionType.APP_LAUNCHER, """{"packageName":"com.android.settings"}"""),
            ToggleEntry("s8", 8, "Intent", "", ToggleMode.STANDARD, ToggleActionType.CUSTOM_INTENT, """{"action":"android.settings.SETTINGS"}"""),
        )

        for (entry in standardEntries) {
            assertFalse(StandardTogglePolicy.isShizukuAllowed(entry))
            router.probeState(entry)
            val outcome = router.executeToggle(entry)
            assertTrue(outcome is ToggleExecutionOutcome.Applied)
        }

        assertEquals(0, gateway.statusQueries)
        assertEquals(0, gateway.permissionRequests)
        assertEquals(0, gateway.commandExecutions)
        assertEquals(standardEntries.size, standardHandler.applyCalls)
    }

    @Test
    fun `mismatched standard mode on privileged action fails without touching Shizuku`() {
        val standardHandler = RecordingStandardHandler()
        val gateway = RecordingShizukuGateway(ShizukuStatus.READY)
        val router = ToggleExecutionRouter(standardHandler, ShizukuToggleExecutor(gateway))

        val tampered = ToggleEntry(
            id = "tampered",
            slotIndex = 5,
            label = "Tampered",
            subtitle = "",
            mode = ToggleMode.STANDARD,
            actionType = ToggleActionType.PACKAGE_INSTALL_UNINSTALL,
            payloadJson = """{"packageName":"moe.shizuku.stub"}""",
        )

        val outcome = router.executeToggle(tampered)
        assertTrue(outcome is ToggleExecutionOutcome.Failed)
        assertEquals(0, gateway.statusQueries)
        assertEquals(0, gateway.commandExecutions)
    }

    @Test
    fun `shizuku tile gracefully reports unavailable only when executed`() {
        val standardHandler = RecordingStandardHandler()
        val gateway = RecordingShizukuGateway(ShizukuStatus.UNAVAILABLE)
        val router = ToggleExecutionRouter(standardHandler, ShizukuToggleExecutor(gateway))

        val shizukuEntry = TogglePresets.shizukuStubInstallUninstall(5, enabled = true)
        assertTrue(StandardTogglePolicy.isShizukuAllowed(shizukuEntry))

        val outcome = router.executeToggle(shizukuEntry)
        assertTrue(outcome is ToggleExecutionOutcome.Failed)
        val failed = outcome as ToggleExecutionOutcome.Failed
        assertTrue(failed.shizukuUnavailable)
        assertTrue(gateway.statusQueries > 0)
        assertEquals(0, standardHandler.applyCalls)
    }
}
