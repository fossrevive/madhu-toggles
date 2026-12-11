/*
 * Copyright 2026 Madhu Project Contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.madhumangal.toggles

/**
 * Enforces strict isolation between STANDARD and SHIZUKU tiles:
 * a STANDARD mode tile NEVER queries or invokes the Shizuku API/gateway.
 */
object StandardTogglePolicy {

    fun isShizukuAllowed(entry: ToggleEntry): Boolean =
        entry.mode == ToggleMode.SHIZUKU && entry.actionType.requiredMode == ToggleMode.SHIZUKU

    fun validateModeAlignment(entry: ToggleEntry): String? {
        if (entry.mode != entry.actionType.requiredMode) {
            return "Action ${entry.actionType.name} requires ${entry.actionType.requiredMode.name}, not ${entry.mode.name}."
        }
        return null
    }
}

class ToggleExecutionRouter(
    private val standardHandler: ToggleHandler,
    private val shizukuHandler: ToggleHandler,
) {

    fun probeState(entry: ToggleEntry): ToggleState {
        if (!entry.enabled) return ToggleState.OFF
        if (StandardTogglePolicy.validateModeAlignment(entry) != null) {
            return ToggleState.UNKNOWN
        }
        return selectHandler(entry).probeState(entry)
    }

    fun executeToggle(
        entry: ToggleEntry,
        desiredState: ToggleState? = null,
        onResyncTile: (ToggleState) -> Unit = {},
    ): ToggleExecutionOutcome {
        val mismatch = StandardTogglePolicy.validateModeAlignment(entry)
        if (mismatch != null) {
            return ToggleExecutionOutcome.Failed(mismatch)
        }
        val handler = selectHandler(entry)
        val targetState = desiredState ?: IdempotentToggleRunner.resolveNextDesiredState(
            currentState = if (entry.actionType.isStateful) handler.probeState(entry) else ToggleState.OFF,
            entry = entry,
        )
        return IdempotentToggleRunner.run(
            entry = entry,
            desiredState = targetState,
            handler = handler,
            onResyncTile = onResyncTile,
        )
    }

    private fun selectHandler(entry: ToggleEntry): ToggleHandler =
        if (StandardTogglePolicy.isShizukuAllowed(entry)) shizukuHandler else standardHandler
}
