/*
 * Copyright 2026 Madhu Project Contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.madhumangal.toggles

interface ToggleHandler {
    fun probeState(entry: ToggleEntry): ToggleState
    fun applyState(entry: ToggleEntry, desiredState: ToggleState): ToggleExecutionOutcome
}

/**
 * Probes current target state before execution and turns wrong-state requests
 * (already ON or already OFF) into clean NO_OP resyncs without duplicate runs.
 */
object IdempotentToggleRunner {

    fun resolveNextDesiredState(currentState: ToggleState, entry: ToggleEntry): ToggleState =
        if (!entry.actionType.isStateful) ToggleState.ON else currentState.flipped()

    fun run(
        entry: ToggleEntry,
        desiredState: ToggleState,
        handler: ToggleHandler,
        onResyncTile: (ToggleState) -> Unit = {},
    ): ToggleExecutionOutcome {
        if (!entry.enabled) {
            return ToggleExecutionOutcome.Failed("Slot ${entry.slotIndex} is disabled.")
        }

        val currentState = handler.probeState(entry)
        if (entry.actionType.isStateful && currentState != ToggleState.UNKNOWN && currentState == desiredState) {
            onResyncTile(currentState)
            return ToggleExecutionOutcome.NoOp(
                state = currentState,
                detail = "${entry.label} already ${currentState.name}; resynced tile.",
            )
        }

        return when (val outcome = handler.applyState(entry, desiredState)) {
            is ToggleExecutionOutcome.Applied -> {
                val syncedState = if (entry.actionType.isStateful) {
                    val probed = handler.probeState(entry)
                    if (probed != ToggleState.UNKNOWN) probed else outcome.state
                } else {
                    ToggleState.OFF
                }
                onResyncTile(syncedState)
                ToggleExecutionOutcome.Applied(syncedState, outcome.detail)
            }
            is ToggleExecutionOutcome.NoOp -> {
                onResyncTile(outcome.state)
                outcome
            }
            is ToggleExecutionOutcome.Failed -> {
                if (currentState != ToggleState.UNKNOWN) {
                    onResyncTile(currentState)
                }
                outcome
            }
        }
    }
}
