/*
 * Copyright 2026 Madhu Project Contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.madhumangal.toggles

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IdempotentToggleRunnerTest {

    private class FakeToggleHandler(
        var currentState: ToggleState,
        var nextProbeAfterApply: ToggleState? = null,
    ) : ToggleHandler {
        var probeCount = 0
        var applyCount = 0
        val appliedStates = mutableListOf<ToggleState>()

        override fun probeState(entry: ToggleEntry): ToggleState {
            probeCount++
            return currentState
        }

        override fun applyState(entry: ToggleEntry, desiredState: ToggleState): ToggleExecutionOutcome {
            applyCount++
            appliedStates.add(desiredState)
            currentState = nextProbeAfterApply ?: desiredState
            return ToggleExecutionOutcome.Applied(currentState, "Applied $desiredState")
        }
    }

    private val sampleEntry = TogglePresets.shizukuStubInstallUninstall(slotIndex = 5, enabled = true)

    @Test
    fun `already ON returns clean NO_OP without duplicate apply and resyncs tile`() {
        val handler = FakeToggleHandler(currentState = ToggleState.ON)
        val resynced = mutableListOf<ToggleState>()

        val outcome = IdempotentToggleRunner.run(
            entry = sampleEntry,
            desiredState = ToggleState.ON,
            handler = handler,
            onResyncTile = { resynced.add(it) },
        )

        assertTrue(outcome is ToggleExecutionOutcome.NoOp)
        assertEquals(ToggleState.ON, (outcome as ToggleExecutionOutcome.NoOp).state)
        assertEquals(1, handler.probeCount)
        assertEquals(0, handler.applyCount)
        assertEquals(listOf(ToggleState.ON), resynced)
    }

    @Test
    fun `already OFF returns clean NO_OP without duplicate apply and resyncs tile`() {
        val handler = FakeToggleHandler(currentState = ToggleState.OFF)
        val resynced = mutableListOf<ToggleState>()

        val outcome = IdempotentToggleRunner.run(
            entry = sampleEntry,
            desiredState = ToggleState.OFF,
            handler = handler,
            onResyncTile = { resynced.add(it) },
        )

        assertTrue(outcome is ToggleExecutionOutcome.NoOp)
        assertEquals(ToggleState.OFF, (outcome as ToggleExecutionOutcome.NoOp).state)
        assertEquals(1, handler.probeCount)
        assertEquals(0, handler.applyCount)
        assertEquals(listOf(ToggleState.OFF), resynced)
    }

    @Test
    fun `state mismatch executes apply then re-probes and resyncs tile`() {
        val handler = FakeToggleHandler(currentState = ToggleState.OFF)
        val resynced = mutableListOf<ToggleState>()

        val outcome = IdempotentToggleRunner.run(
            entry = sampleEntry,
            desiredState = ToggleState.ON,
            handler = handler,
            onResyncTile = { resynced.add(it) },
        )

        assertTrue(outcome is ToggleExecutionOutcome.Applied)
        assertEquals(ToggleState.ON, (outcome as ToggleExecutionOutcome.Applied).state)
        assertEquals(2, handler.probeCount)
        assertEquals(1, handler.applyCount)
        assertEquals(listOf(ToggleState.ON), handler.appliedStates)
        assertEquals(listOf(ToggleState.ON), resynced)
    }

    @Test
    fun `disabled slot fails safely without probing or applying`() {
        val disabled = sampleEntry.copy(enabled = false)
        val handler = FakeToggleHandler(currentState = ToggleState.OFF)

        val outcome = IdempotentToggleRunner.run(disabled, ToggleState.ON, handler)

        assertTrue(outcome is ToggleExecutionOutcome.Failed)
        assertEquals(0, handler.probeCount)
        assertEquals(0, handler.applyCount)
    }

    @Test
    fun `repository export and import JSON roundtrip preserves all 8 slots`() {
        val repo1 = ToggleRepository(InMemoryToggleStore())
        val custom = TogglePresets.shizukuStubInstallUninstall(5, enabled = true).copy(silent = false)
        repo1.saveSlot(custom)
        val backupJson = repo1.exportBackupJson()

        val repo2 = ToggleRepository(InMemoryToggleStore())
        val importedCount = repo2.importBackupJson(backupJson)

        assertEquals(8, importedCount)
        val restored = repo2.getSlot(5)
        assertEquals("Shizuku Stub", restored.label)
        assertEquals(ToggleMode.SHIZUKU, restored.mode)
        assertTrue(restored.enabled)
        assertFalse(restored.silent)
    }
}
