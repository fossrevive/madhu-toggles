/*
 * Copyright 2026 Madhu Project Contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.madhumangal.toggles

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.InputStream

class ShizukuAvailabilityResolverTest {

    private class FakeShizukuProbe(
        private val installed: Boolean,
        private val alive: Boolean,
        private val granted: Boolean,
    ) : ShizukuProbe {
        var installedChecks = 0
        var pingCalls = 0
        var permissionChecks = 0
        var permissionRequests = 0
        var lastRequestCode: Int? = null

        override fun isShizukuPackageInstalled(): Boolean {
            installedChecks++
            return installed
        }

        override fun pingBinder(): Boolean {
            pingCalls++
            return alive
        }

        override fun isPermissionGranted(): Boolean {
            permissionChecks++
            return granted
        }

        override fun requestPermission(requestCode: Int): Boolean {
            permissionRequests++
            lastRequestCode = requestCode
            return alive && !granted
        }

        fun totalCalls(): Int =
            installedChecks + pingCalls + permissionChecks + permissionRequests
    }

    private class ResolverBackedGateway(
        private val probe: FakeShizukuProbe,
        private val resolver: ShizukuAvailabilityResolver = ShizukuAvailabilityResolver(probe),
        private val probeExitCode: Int = 0,
        private val probeStdout: String = "0",
    ) : ShizukuGateway {
        val executedCommands = mutableListOf<List<String>>()
        var currentSettingValue: String = probeStdout

        override fun queryAvailability(): ShizukuAvailability = resolver.resolve()

        override fun queryStatus(): ShizukuStatus = when (queryAvailability()) {
            ShizukuAvailability.INSTALLED_ALIVE_GRANTED -> ShizukuStatus.READY
            ShizukuAvailability.INSTALLED_ALIVE_UNGRANTED -> ShizukuStatus.UNAUTHORIZED
            ShizukuAvailability.INSTALLED_STOPPED,
            ShizukuAvailability.NOT_INSTALLED -> ShizukuStatus.UNAVAILABLE
        }

        override fun requestPermission(requestCode: Int): Boolean =
            probe.requestPermission(requestCode)

        override fun execute(argv: List<String>, stdinStream: InputStream?): ShizukuCommandResult {
            executedCommands += argv
            return if (argv.contains("get")) {
                ShizukuCommandResult(exitCode = probeExitCode, stdout = currentSettingValue)
            } else {
                if (argv.contains("put") && argv.isNotEmpty()) {
                    currentSettingValue = argv.last()
                }
                ShizukuCommandResult(exitCode = 0, stdout = "")
            }
        }
    }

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

    private fun shizukuSettingEntry(silent: Boolean = true): ToggleEntry = ToggleEntry(
        id = "slot-7",
        slotIndex = 7,
        label = "Demo Setting",
        subtitle = "Shizuku system setting",
        mode = ToggleMode.SHIZUKU,
        actionType = ToggleActionType.SYSTEM_SETTING,
        payloadJson = ToggleEntry.encodePayloadMap(
            mapOf(
                "namespace" to "global",
                "key" to "animator_duration_scale",
                "onValue" to "1",
                "offValue" to "0",
            ),
        ),
        silent = silent,
        enabled = true,
    )

    @Test
    fun `state 1 INSTALLED_ALIVE_GRANTED runs idempotent Shizuku toggle silently`() {
        val probe = FakeShizukuProbe(installed = true, alive = true, granted = true)
        val resolver = ShizukuAvailabilityResolver(probe)
        val entry = shizukuSettingEntry(silent = true)

        assertEquals(ShizukuAvailability.INSTALLED_ALIVE_GRANTED, resolver.resolveForEntry(entry))
        assertEquals(ShizukuActionResolution.Proceed, resolver.evaluateForToggle(entry))
        assertEquals(0, probe.permissionRequests)

        val gateway = ResolverBackedGateway(probe, resolver, probeStdout = "0")
        val router = ToggleExecutionRouter(RecordingStandardHandler(), ShizukuToggleExecutor(gateway))

        val firstOutcome = router.executeToggle(entry)
        assertTrue(firstOutcome is ToggleExecutionOutcome.Applied)
        assertEquals(ToggleState.ON, (firstOutcome as ToggleExecutionOutcome.Applied).state)
        assertTrue(entry.silent)

        val commandsAfterApply = gateway.executedCommands.size
        val noOpOutcome = router.executeToggle(entry, desiredState = ToggleState.ON)
        assertTrue(noOpOutcome is ToggleExecutionOutcome.NoOp)
        assertEquals(ToggleState.ON, (noOpOutcome as ToggleExecutionOutcome.NoOp).state)
        assertEquals(commandsAfterApply + 1, gateway.executedCommands.size)
        assertEquals(0, probe.permissionRequests)
    }

    @Test
    fun `state 2 INSTALLED_ALIVE_UNGRANTED requests Shizuku permission`() {
        val probe = FakeShizukuProbe(installed = true, alive = true, granted = false)
        val resolver = ShizukuAvailabilityResolver(probe)
        val entry = shizukuSettingEntry()

        val resolution = resolver.evaluateForToggle(entry, requestCode = 501)
        assertTrue(resolution is ShizukuActionResolution.PermissionRequested)
        assertEquals(1, probe.permissionRequests)
        assertEquals(501, probe.lastRequestCode)

        val gateway = ResolverBackedGateway(probe, resolver)
        val router = ToggleExecutionRouter(RecordingStandardHandler(), ShizukuToggleExecutor(gateway))
        val outcome = router.executeToggle(entry)

        assertTrue(outcome is ToggleExecutionOutcome.Failed)
        val failed = outcome as ToggleExecutionOutcome.Failed
        assertTrue(failed.needsPermission)
        assertEquals(ShizukuAvailabilityResolver.MSG_PERMISSION_REQUESTED, failed.reason)
        assertEquals(2, probe.permissionRequests)
        assertTrue(gateway.executedCommands.isEmpty())
    }

    @Test
    fun `state 3 INSTALLED_STOPPED returns start Shizuku toast message`() {
        val probe = FakeShizukuProbe(installed = true, alive = false, granted = false)
        val resolver = ShizukuAvailabilityResolver(probe)
        val entry = shizukuSettingEntry()

        val resolution = resolver.evaluateForToggle(entry)
        assertTrue(resolution is ShizukuActionResolution.Unavailable)
        val unavailable = resolution as ShizukuActionResolution.Unavailable
        assertEquals(ShizukuAvailability.INSTALLED_STOPPED, unavailable.state)
        assertEquals(
            "Shizuku is installed but not running. Start Shizuku to run this toggle.",
            unavailable.toastMessage,
        )
        assertEquals(0, probe.permissionRequests)

        val gateway = ResolverBackedGateway(probe, resolver)
        val router = ToggleExecutionRouter(RecordingStandardHandler(), ShizukuToggleExecutor(gateway))
        val outcome = router.executeToggle(entry)

        assertTrue(outcome is ToggleExecutionOutcome.Failed)
        val failed = outcome as ToggleExecutionOutcome.Failed
        assertTrue(failed.shizukuUnavailable)
        assertEquals(
            "Shizuku is installed but not running. Start Shizuku to run this toggle.",
            failed.reason,
        )
        assertTrue(gateway.executedCommands.isEmpty())
    }

    @Test
    fun `state 4 NOT_INSTALLED returns Shizuku not installed toast message`() {
        val probe = FakeShizukuProbe(installed = false, alive = false, granted = false)
        val resolver = ShizukuAvailabilityResolver(probe)
        val entry = shizukuSettingEntry()

        val resolution = resolver.evaluateForToggle(entry)
        assertTrue(resolution is ShizukuActionResolution.Unavailable)
        val unavailable = resolution as ShizukuActionResolution.Unavailable
        assertEquals(ShizukuAvailability.NOT_INSTALLED, unavailable.state)
        assertEquals(
            "This toggle requires Shizuku, which is not installed.",
            unavailable.toastMessage,
        )
        assertEquals(0, probe.permissionRequests)

        val gateway = ResolverBackedGateway(probe, resolver)
        val router = ToggleExecutionRouter(RecordingStandardHandler(), ShizukuToggleExecutor(gateway))
        val outcome = router.executeToggle(entry)

        assertTrue(outcome is ToggleExecutionOutcome.Failed)
        val failed = outcome as ToggleExecutionOutcome.Failed
        assertTrue(failed.shizukuUnavailable)
        assertEquals(
            "This toggle requires Shizuku, which is not installed.",
            failed.reason,
        )
        assertTrue(gateway.executedCommands.isEmpty())
    }

    @Test
    fun `STANDARD mode toggles never check or prompt Shizuku`() {
        val probe = FakeShizukuProbe(installed = false, alive = false, granted = false)
        val resolver = ShizukuAvailabilityResolver(probe)
        val standardHandler = RecordingStandardHandler()
        val gateway = ResolverBackedGateway(probe, resolver)
        val router = ToggleExecutionRouter(standardHandler, ShizukuToggleExecutor(gateway))

        val standardEntries = listOf(
            TogglePresets.caffeine(1, enabled = true),
            TogglePresets.flashlight(2, enabled = true),
            TogglePresets.ringerMode(3, enabled = true),
            TogglePresets.privateDnsDeeplink(4, enabled = true),
        )

        for (entry in standardEntries) {
            assertNull(resolver.resolveForEntry(entry))
            assertEquals(ShizukuActionResolution.NotApplicable, resolver.evaluateForToggle(entry))
            router.probeState(entry)
            val outcome = router.executeToggle(entry)
            assertTrue(outcome is ToggleExecutionOutcome.Applied)
        }

        assertEquals(0, probe.totalCalls())
        assertEquals(standardEntries.size, standardHandler.applyCalls)
        assertTrue(gateway.executedCommands.isEmpty())
    }
}
