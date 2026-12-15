/*
 * Copyright 2026 Madhu Project Contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.madhumangal.toggles.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.madhumangal.toggles.ToggleActionType
import com.madhumangal.toggles.ToggleEntry
import com.madhumangal.toggles.ToggleMode
import com.madhumangal.toggles.TogglePresets

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ToggleEditorSheet(
    initial: ToggleEntry,
    onDismiss: () -> Unit,
    onSave: (ToggleEntry) -> Unit,
) {
    var mode by remember(initial.slotIndex) { mutableStateOf(initial.mode) }
    var actionType by remember(initial.slotIndex) { mutableStateOf(initial.actionType) }
    var label by remember(initial.slotIndex) { mutableStateOf(initial.label) }
    var subtitle by remember(initial.slotIndex) { mutableStateOf(initial.subtitle) }
    var payload by remember(initial.slotIndex) { mutableStateOf(initial.payloadJson) }
    var silent by remember(initial.slotIndex) { mutableStateOf(initial.silent) }
    var enabled by remember(initial.slotIndex) { mutableStateOf(initial.enabled) }

    val availableActions = ToggleActionType.forMode(mode)

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Configure Tile Slot ${initial.slotIndex}",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )

            Text("Quick Presets", style = MaterialTheme.typography.labelLarge)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                TogglePresets.allCuratedPresets(initial.slotIndex).forEach { preset ->
                    FilterChip(
                        selected = label == preset.label && actionType == preset.actionType,
                        onClick = {
                            mode = preset.mode
                            actionType = preset.actionType
                            label = preset.label
                            subtitle = preset.subtitle
                            payload = preset.payloadJson
                            silent = preset.silent
                            enabled = true
                        },
                        label = { Text(preset.label) },
                    )
                }
            }

            OutlinedTextField(
                value = label,
                onValueChange = { label = it },
                label = { Text("Tile Label") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = subtitle,
                onValueChange = { subtitle = it },
                label = { Text("Subtitle") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            Text("Execution Mode", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ToggleMode.entries.forEach { candidate ->
                    FilterChip(
                        selected = mode == candidate,
                        onClick = {
                            if (mode != candidate) {
                                mode = candidate
                                val actions = ToggleActionType.forMode(candidate)
                                if (actionType !in actions) {
                                    actionType = actions.first()
                                    payload = "{}"
                                }
                            }
                        },
                        label = { Text(candidate.displayName) },
                    )
                }
            }

            Text("Action Type", style = MaterialTheme.typography.labelLarge)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                availableActions.forEach { action ->
                    FilterChip(
                        selected = actionType == action,
                        onClick = { actionType = action },
                        label = { Text(action.displayName) },
                    )
                }
            }

            OutlinedTextField(
                value = payload,
                onValueChange = { payload = it },
                label = { Text("Payload JSON") },
                textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                minLines = 2,
                maxLines = 5,
                modifier = Modifier.fillMaxWidth(),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Silent mode (no toast feedback)", modifier = Modifier.weight(1f))
                Switch(checked = silent, onCheckedChange = { silent = it })
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Slot enabled", modifier = Modifier.weight(1f))
                Switch(checked = enabled, onCheckedChange = { enabled = it })
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                    Text("Cancel")
                }
                Button(
                    onClick = {
                        onSave(
                            initial.copy(
                                label = label.trim().ifEmpty { "Slot ${initial.slotIndex}" },
                                subtitle = subtitle.trim(),
                                mode = mode,
                                actionType = actionType,
                                payloadJson = payload.trim().ifEmpty { "{}" },
                                silent = silent,
                                enabled = enabled,
                            ),
                        )
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Save Slot")
                }
            }
        }
    }
}
