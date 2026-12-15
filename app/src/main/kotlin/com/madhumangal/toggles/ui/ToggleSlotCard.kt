/*
 * Copyright 2026 Madhu Project Contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.madhumangal.toggles.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddToQueue
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.madhumangal.toggles.ShizukuAvailability
import com.madhumangal.toggles.ToggleEntry
import com.madhumangal.toggles.ToggleMode
import com.madhumangal.toggles.ToggleState

@Composable
internal fun ShizukuHealthCard(availability: ShizukuAvailability, onClick: () -> Unit) {
    val (dot, title, sub) = when (availability) {
        ShizukuAvailability.INSTALLED_ALIVE_GRANTED -> Triple(Color(0xFF10B981), "Shizuku Ready", "Authorized for privileged & package tiles")
        ShizukuAvailability.INSTALLED_ALIVE_UNGRANTED -> Triple(Color(0xFFF59E0B), "Shizuku Permission Needed", "Running • Tap here to grant permission")
        ShizukuAvailability.INSTALLED_STOPPED -> Triple(MaterialTheme.colorScheme.onSurfaceVariant, "Shizuku Stopped", "Start Shizuku app for privileged tiles")
        ShizukuAvailability.NOT_INSTALLED -> Triple(MaterialTheme.colorScheme.outline, "Standard Mode Active", "Shizuku optional • Standard tiles work without it")
    }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(14.dp)) {
            Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(dot))
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
internal fun ToggleSlotCard(
    entry: ToggleEntry,
    liveState: ToggleState,
    onRun: () -> Unit,
    onPin: () -> Unit,
    onEdit: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onReset: () -> Unit,
) {
    ElevatedCard(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "S${entry.slotIndex} • ${entry.label}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${entry.subtitle.ifBlank { entry.actionType.displayName }} (${if (entry.mode == ToggleMode.SHIZUKU) "Shizuku" else "Standard"})",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                LiveStateBadge(entry = entry, liveState = liveState)
                Spacer(modifier = Modifier.width(6.dp))
                Switch(checked = entry.enabled, onCheckedChange = onToggleEnabled)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(onClick = onRun, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 8.dp)) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Run")
                }
                FilledTonalButton(onClick = onPin, contentPadding = PaddingValues(horizontal = 10.dp)) {
                    Icon(Icons.Rounded.AddToQueue, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Pin QS")
                }
                IconButton(onClick = onEdit) { Icon(Icons.Rounded.Edit, contentDescription = "Edit") }
                IconButton(onClick = onReset) { Icon(Icons.Rounded.Refresh, contentDescription = "Reset") }
            }
        }
    }
}

@Composable
private fun LiveStateBadge(entry: ToggleEntry, liveState: ToggleState) {
    val label = when {
        !entry.enabled -> "OFF"
        !entry.actionType.isStateful -> "ACTION"
        liveState == ToggleState.ON -> "ON"
        liveState == ToggleState.OFF -> "IDLE"
        else -> "READY"
    }
    val active = entry.enabled && liveState == ToggleState.ON
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = if (active) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}
