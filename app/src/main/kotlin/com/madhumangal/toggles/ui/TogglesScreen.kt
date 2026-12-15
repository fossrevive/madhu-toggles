/*
 * Copyright 2026 Madhu Project Contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.madhumangal.toggles.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Feedback
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.madhumangal.toggles.BuildConfig
import com.madhumangal.toggles.ShizukuAvailability
import com.madhumangal.toggles.ToggleEntry
import com.madhumangal.toggles.ToggleMode
import com.madhumangal.toggles.ToggleState

enum class TogglesTab(val title: String) {
    TILES("Tiles"),
    PRESETS("Presets"),
    SETTINGS("Settings"),
}

enum class TileFilter(val label: String) {
    ALL("All"),
    STANDARD("Standard"),
    SHIZUKU("Shizuku"),
    ACTIVE("Enabled"),
}

data class TogglesUiState(
    val selectedTab: TogglesTab = TogglesTab.TILES,
    val selectedFilter: TileFilter = TileFilter.ALL,
    val slots: List<ToggleEntry> = emptyList(),
    val liveStates: Map<Int, ToggleState> = emptyMap(),
    val shizukuState: ShizukuAvailability = ShizukuAvailability.NOT_INSTALLED,
    val statusBanner: String = "Tap Run to test any tile, or Pin to add to Android Quick Settings.",
    val themeMode: TogglesThemeMode = TogglesThemeMode.MATERIAL_YOU,
    val editingSlot: ToggleEntry? = null,
    val assigningPreset: ToggleEntry? = null,
    val manualPinSlotGuide: Int? = null,
    val showSuggestions: Boolean = false,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TogglesHomeScreen(
    state: TogglesUiState,
    snackbarHostState: SnackbarHostState,
    onSelectTab: (TogglesTab) -> Unit,
    onSelectFilter: (TileFilter) -> Unit,
    onShizukuCardClick: () -> Unit,
    onRunSlot: (ToggleEntry) -> Unit,
    onPinSlot: (ToggleEntry) -> Unit,
    onEditSlot: (ToggleEntry) -> Unit,
    onToggleEnabled: (ToggleEntry, Boolean) -> Unit,
    onResetSlot: (Int) -> Unit,
    onSaveSlot: (ToggleEntry) -> Unit,
    onDismissEditor: () -> Unit,
    onStartAssignPreset: (ToggleEntry) -> Unit,
    onConfirmAssignPreset: (Int, ToggleEntry) -> Unit,
    onDismissAssignPreset: () -> Unit,
    onSelectTheme: (TogglesThemeMode) -> Unit,
    onExportJson: () -> Unit,
    onImportJson: () -> Unit,
    onOpenAssistantApp: () -> Unit,
    onOpenSuggestions: () -> Unit,
    onDismissSuggestions: () -> Unit,
    onDismissManualPinGuide: () -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
                title = {
                    Column {
                        Text("Madhu Toggles", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text(
                            text = "v${BuildConfig.VERSION_NAME} • ${state.themeMode.label} • Zero INTERNET",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                actions = {
                    IconButton(onClick = onOpenSuggestions) {
                        Icon(Icons.Rounded.Feedback, contentDescription = "Suggestions Box")
                    }
                },
            )
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = state.selectedTab == TogglesTab.TILES,
                    onClick = { onSelectTab(TogglesTab.TILES) },
                    icon = { Icon(Icons.Rounded.Widgets, contentDescription = null) },
                    label = { Text(TogglesTab.TILES.title) },
                )
                NavigationBarItem(
                    selected = state.selectedTab == TogglesTab.PRESETS,
                    onClick = { onSelectTab(TogglesTab.PRESETS) },
                    icon = { Icon(Icons.Rounded.Tune, contentDescription = null) },
                    label = { Text(TogglesTab.PRESETS.title) },
                )
                NavigationBarItem(
                    selected = state.selectedTab == TogglesTab.SETTINGS,
                    onClick = { onSelectTab(TogglesTab.SETTINGS) },
                    icon = { Icon(Icons.Rounded.Settings, contentDescription = null) },
                    label = { Text(TogglesTab.SETTINGS.title) },
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        when (state.selectedTab) {
            TogglesTab.TILES -> TilesTabContent(
                state = state,
                modifier = Modifier.fillMaxSize().padding(padding),
                onSelectFilter = onSelectFilter,
                onShizukuCardClick = onShizukuCardClick,
                onRunSlot = onRunSlot,
                onPinSlot = onPinSlot,
                onEditSlot = onEditSlot,
                onToggleEnabled = onToggleEnabled,
                onResetSlot = onResetSlot,
            )
            TogglesTab.PRESETS -> PresetsTabContent(
                modifier = Modifier.fillMaxSize().padding(padding),
                onAssignPreset = onStartAssignPreset,
            )
            TogglesTab.SETTINGS -> SettingsTabContent(
                state = state,
                modifier = Modifier.fillMaxSize().padding(padding),
                onSelectTheme = onSelectTheme,
                onExportJson = onExportJson,
                onImportJson = onImportJson,
                onOpenAssistantApp = onOpenAssistantApp,
                onOpenSuggestions = onOpenSuggestions,
            )
        }
    }

    state.editingSlot?.let { entry ->
        ToggleEditorSheet(initial = entry, onDismiss = onDismissEditor, onSave = onSaveSlot)
    }

    state.assigningPreset?.let { preset ->
        AlertDialog(
            onDismissRequest = onDismissAssignPreset,
            title = { Text("Assign \"${preset.label}\"") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Pick which Quick Settings slot (1–8) to overwrite:", style = MaterialTheme.typography.bodySmall)
                    (1..ToggleEntry.MAX_SLOTS).chunked(4).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                            row.forEach { slotIdx ->
                                OutlinedButton(
                                    onClick = { onConfirmAssignPreset(slotIdx, preset) },
                                    modifier = Modifier.weight(1f),
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                                ) { Text("S$slotIdx") }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = onDismissAssignPreset) { Text("Cancel") } },
        )
    }

    state.manualPinSlotGuide?.let { slotIdx ->
        AlertDialog(
            onDismissRequest = onDismissManualPinGuide,
            title = { Text("Pin Toggle Slot $slotIdx") },
            text = { Text("Swipe down twice to Quick Settings -> tap Edit -> drag \"Toggle Slot $slotIdx\" into active tiles.") },
            confirmButton = { TextButton(onClick = onDismissManualPinGuide) { Text("Got it") } },
        )
    }

    if (state.showSuggestions) {
        TogglesSuggestionsSheet(onDismiss = onDismissSuggestions)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TilesTabContent(
    state: TogglesUiState,
    modifier: Modifier,
    onSelectFilter: (TileFilter) -> Unit,
    onShizukuCardClick: () -> Unit,
    onRunSlot: (ToggleEntry) -> Unit,
    onPinSlot: (ToggleEntry) -> Unit,
    onEditSlot: (ToggleEntry) -> Unit,
    onToggleEnabled: (ToggleEntry, Boolean) -> Unit,
    onResetSlot: (Int) -> Unit,
) {
    val visibleSlots = state.slots.filter { entry ->
        when (state.selectedFilter) {
            TileFilter.ALL -> true
            TileFilter.STANDARD -> entry.mode == ToggleMode.STANDARD
            TileFilter.SHIZUKU -> entry.mode == ToggleMode.SHIZUKU
            TileFilter.ACTIVE -> entry.enabled
        }
    }

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = state.statusBanner,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(12.dp),
                )
            }
        }
        item { ShizukuHealthCard(state.shizukuState, onClick = onShizukuCardClick) }
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TileFilter.entries.forEach { filter ->
                    FilterChip(
                        selected = state.selectedFilter == filter,
                        onClick = { onSelectFilter(filter) },
                        label = { Text(filter.label) },
                    )
                }
            }
        }
        items(visibleSlots, key = { it.slotIndex }) { entry ->
            ToggleSlotCard(
                entry = entry,
                liveState = state.liveStates[entry.slotIndex] ?: ToggleState.UNKNOWN,
                onRun = { onRunSlot(entry) },
                onPin = { onPinSlot(entry) },
                onEdit = { onEditSlot(entry) },
                onToggleEnabled = { onToggleEnabled(entry, it) },
                onReset = { onResetSlot(entry.slotIndex) },
            )
        }
    }
}
