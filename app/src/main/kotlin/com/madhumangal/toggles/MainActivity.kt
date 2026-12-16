/*
 * Copyright 2026 Madhu Project Contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.madhumangal.toggles

import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import com.madhumangal.toggles.ui.MadhuTogglesTheme
import com.madhumangal.toggles.ui.TileFilter
import com.madhumangal.toggles.ui.TogglesHomeScreen
import com.madhumangal.toggles.ui.TogglesTab
import com.madhumangal.toggles.ui.TogglesThemePrefs
import com.madhumangal.toggles.ui.TogglesUiState
import dev.madhu.contract.EcosystemPackages
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku
import java.nio.charset.StandardCharsets

internal class BackPressExitTracker(
    private val windowMs: Long = DEFAULT_EXIT_WINDOW_MS,
) {
    private var lastBackPressMs: Long = Long.MIN_VALUE

    fun onBackPressed(nowMs: Long): Boolean {
        val elapsed = nowMs - lastBackPressMs
        if (lastBackPressMs != Long.MIN_VALUE && elapsed in 0..windowMs) {
            lastBackPressMs = Long.MIN_VALUE
            return true
        }
        lastBackPressMs = nowMs
        return false
    }

    companion object {
        const val DEFAULT_EXIT_WINDOW_MS = 2_000L
    }
}

/**
 * Material 3 Jetpack Compose console for configuring 8 Quick Settings tile slots,
 * probing live Standard/Shizuku tile states, pinning QS tiles, and JSON backup/restore.
 */
class MainActivity : ComponentActivity() {

    private lateinit var repository: ToggleRepository
    private lateinit var router: ToggleExecutionRouter
    private lateinit var shizukuResolver: ShizukuAvailabilityResolver
    private val snackbarHostState = SnackbarHostState()
    private var uiState by mutableStateOf(TogglesUiState())
    private val tabBackStack = mutableListOf<TogglesTab>()
    private val exitTracker = BackPressExitTracker()

    private val exportBackupLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri -> if (uri != null) exportToUri(uri) }

    private val importBackupLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) importFromUri(uri) }

    private val shizukuPermissionListener = Shizuku.OnRequestPermissionResultListener { code, result ->
        if (code == ShizukuProbe.DEFAULT_PERMISSION_REQUEST_CODE) {
            refreshState()
            showMessage(
                if (result == PackageManager.PERMISSION_GRANTED) "Shizuku permission granted."
                else "Shizuku permission denied.",
            )
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        repository = ToggleRepository(SharedPrefsToggleStore(this))
        router = BaseCustomToggleTileService.buildRouter(this, repository)
        shizukuResolver = ShizukuAvailabilityResolver.forContext(this)
        uiState = uiState.copy(
            slots = repository.getAllSlots(),
            shizukuState = shizukuResolver.resolve(),
            themeMode = TogglesThemePrefs.load(this),
        )

        setContent {
            MadhuTogglesTheme(mode = uiState.themeMode) {
                BackHandler { handleBackNavigation() }
                TogglesHomeScreen(
                    state = uiState,
                    snackbarHostState = snackbarHostState,
                    onSelectTab = ::navigateToTab,
                    onSelectFilter = { uiState = uiState.copy(selectedFilter = it) },
                    onShizukuCardClick = ::handleShizukuCardClick,
                    onRunSlot = ::runSlotFromUi,
                    onPinSlot = ::pinSlotTile,
                    onEditSlot = { uiState = uiState.copy(editingSlot = it) },
                    onToggleEnabled = { entry, enabled ->
                        repository.saveSlot(entry.copy(enabled = enabled))
                        refreshState()
                    },
                    onResetSlot = { idx ->
                        repository.resetSlot(idx)
                        uiState = uiState.copy(statusBanner = "Reset Slot $idx to default.")
                        refreshState()
                    },
                    onSaveSlot = { updated ->
                        repository.saveSlot(updated)
                        uiState = uiState.copy(
                            editingSlot = null,
                            statusBanner = "Saved Slot ${updated.slotIndex}: ${updated.label}",
                        )
                        refreshState()
                    },
                    onDismissEditor = { uiState = uiState.copy(editingSlot = null) },
                    onStartAssignPreset = { preset -> uiState = uiState.copy(assigningPreset = preset) },
                    onConfirmAssignPreset = { slotIdx, preset ->
                        val assigned = preset.copy(id = "slot-$slotIdx", slotIndex = slotIdx, enabled = true)
                        repository.saveSlot(assigned)
                        tabBackStack.clear()
                        uiState = uiState.copy(
                            assigningPreset = null,
                            selectedTab = TogglesTab.TILES,
                            statusBanner = "Assigned \"${assigned.label}\" to Slot $slotIdx.",
                        )
                        refreshState()
                    },
                    onDismissAssignPreset = { uiState = uiState.copy(assigningPreset = null) },
                    onSelectTheme = { mode ->
                        TogglesThemePrefs.save(this, mode)
                        uiState = uiState.copy(themeMode = mode)
                    },
                    onExportJson = { exportBackupLauncher.launch("madhu-toggles-backup.json") },
                    onImportJson = { importBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                    onOpenAssistantApp = ::openAssistantCompanion,
                    onOpenSuggestions = { uiState = uiState.copy(showSuggestions = true) },
                    onDismissSuggestions = { uiState = uiState.copy(showSuggestions = false) },
                    onDismissManualPinGuide = { uiState = uiState.copy(manualPinSlotGuide = null) },
                )
            }
        }
        refreshState()
    }

    override fun onStart() {
        super.onStart()
        runCatching { Shizuku.addRequestPermissionResultListener(shizukuPermissionListener) }
    }

    override fun onResume() {
        super.onResume()
        refreshState()
    }

    override fun onStop() {
        runCatching { Shizuku.removeRequestPermissionResultListener(shizukuPermissionListener) }
        super.onStop()
    }

    private fun refreshState() {
        val slots = repository.getAllSlots()
        val availability = shizukuResolver.resolve()
        val stdProbes = slots.filter { it.enabled && it.mode == ToggleMode.STANDARD }
            .associate { it.slotIndex to router.probeState(it) }
        uiState = uiState.copy(slots = slots, shizukuState = availability, liveStates = stdProbes)
        if (availability == ShizukuAvailability.INSTALLED_ALIVE_GRANTED) {
            lifecycleScope.launch {
                val shizukuProbes = withContext(Dispatchers.IO) {
                    slots.filter { it.enabled && it.mode == ToggleMode.SHIZUKU }
                        .associate { it.slotIndex to router.probeState(it) }
                }
                uiState = uiState.copy(liveStates = uiState.liveStates + shizukuProbes)
            }
        }
    }

    private fun handleShizukuCardClick() {
        when (val st = shizukuResolver.resolve()) {
            ShizukuAvailability.INSTALLED_ALIVE_UNGRANTED -> {
                runCatching { Shizuku.requestPermission(ShizukuProbe.DEFAULT_PERMISSION_REQUEST_CODE) }
            }
            ShizukuAvailability.INSTALLED_ALIVE_GRANTED -> showMessage("Shizuku is active and granted.")
            ShizukuAvailability.INSTALLED_STOPPED -> showMessage("Start the Shizuku service first.")
            ShizukuAvailability.NOT_INSTALLED -> showMessage("Shizuku is optional; Standard tiles work without it.")
        }
    }

    private fun runSlotFromUi(entry: ToggleEntry) {
        lifecycleScope.launch {
            val outcome = withContext(Dispatchers.IO) { router.executeToggle(entry) }
            val msg = when (outcome) {
                is ToggleExecutionOutcome.Applied -> outcome.detail
                is ToggleExecutionOutcome.NoOp -> outcome.detail
                is ToggleExecutionOutcome.Failed -> outcome.reason
            }
            uiState = uiState.copy(statusBanner = "Slot ${entry.slotIndex}: $msg")
            if (!entry.silent || outcome is ToggleExecutionOutcome.Failed) {
                Toast.makeText(this@MainActivity, msg, Toast.LENGTH_SHORT).show()
            }
            refreshState()
        }
    }

    private fun pinSlotTile(entry: ToggleEntry) {
        ToggleTilePinHelper.requestPinSlotTile(
            context = this,
            entry = entry,
            onStatusMessage = ::showMessage,
            onShowManualGuide = { slotIdx -> uiState = uiState.copy(manualPinSlotGuide = slotIdx) },
        )
    }

    private fun openAssistantCompanion() {
        val candidates = listOf(
            EcosystemPackages.MADHU_ASSISTANT,
            "${EcosystemPackages.MADHU_ASSISTANT}.beta",
            "${EcosystemPackages.MADHU_ASSISTANT}.dev",
            EcosystemPackages.LEGACY_MADHU_ASSISTANT,
        )
        val launchIntent = candidates.firstNotNullOfOrNull { pkg ->
            packageManager.getLaunchIntentForPackage(pkg)?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (launchIntent != null) {
            startActivity(launchIntent)
        } else {
            showMessage("Madhu Assistant is not installed on this device.")
        }
    }

    private fun exportToUri(uri: Uri) {
        runCatching {
            contentResolver.openOutputStream(uri)?.use { out ->
                out.write(repository.exportBackupJson().toByteArray(StandardCharsets.UTF_8))
            } ?: error("Cannot open output stream")
        }.onSuccess { showMessage("Exported 8-slot backup JSON.") }
            .onFailure { showMessage("Export failed: ${it.message}") }
    }

    private fun importFromUri(uri: Uri) {
        runCatching {
            val raw = contentResolver.openInputStream(uri)?.bufferedReader(StandardCharsets.UTF_8)
                ?.use { it.readText() } ?: error("Cannot open backup file")
            repository.importBackupJson(raw)
        }.onSuccess { count ->
            refreshState()
            showMessage("Imported $count slot(s) from backup.")
        }.onFailure { showMessage("Import failed: ${it.message}") }
    }

    private fun navigateToTab(target: TogglesTab) {
        val current = uiState.selectedTab
        if (target == current) return
        if (target == TogglesTab.TILES) {
            tabBackStack.clear()
        } else if (tabBackStack.lastOrNull() != current) {
            tabBackStack.add(current)
        }
        uiState = uiState.copy(selectedTab = target)
    }

    private fun handleBackNavigation() {
        when {
            uiState.editingSlot != null -> uiState = uiState.copy(editingSlot = null)
            uiState.assigningPreset != null -> uiState = uiState.copy(assigningPreset = null)
            uiState.manualPinSlotGuide != null -> uiState = uiState.copy(manualPinSlotGuide = null)
            uiState.showSuggestions -> uiState = uiState.copy(showSuggestions = false)
            tabBackStack.isNotEmpty() -> {
                uiState = uiState.copy(selectedTab = tabBackStack.removeAt(tabBackStack.lastIndex))
            }
            uiState.selectedTab != TogglesTab.TILES -> {
                uiState = uiState.copy(selectedTab = TogglesTab.TILES)
            }
            exitTracker.onBackPressed(SystemClock.elapsedRealtime()) -> finish()
            else -> Toast.makeText(this, "Press back again to exit", Toast.LENGTH_SHORT).show()
        }
    }

    private fun showMessage(msg: String) {
        uiState = uiState.copy(statusBanner = msg)
        lifecycleScope.launch { snackbarHostState.showSnackbar(msg) }
    }
}
