/*
 * Copyright 2026 Madhu Project Contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.madhumangal.toggles

import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.Toast
import java.io.InputStream
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Shared Quick Settings TileService backing slots 1..8.
 * Refreshes state strictly in onStartListening() and onClick() with zero polling daemons.
 */
abstract class BaseCustomToggleTileService : TileService() {

    abstract val slotIndex: Int

    private val mainHandler = Handler(Looper.getMainLooper())

    override fun onStartListening() {
        super.onStartListening()
        val repo = ToggleRepository(SharedPrefsToggleStore(this))
        val entry = repo.getSlot(slotIndex)
        if (!entry.enabled) {
            applyTileUi(entry, ToggleState.OFF)
            return
        }
        if (entry.mode == ToggleMode.STANDARD) {
            val router = buildRouter(this, repo)
            val state = router.probeState(entry)
            applyTileUi(entry, state)
        } else {
            // Do not touch Shizuku binder eagerly on panel expand; probe only if already ready or on tap.
            tileWorker.execute {
                val router = buildRouter(applicationContext, repo)
                val state = router.probeState(entry)
                mainHandler.post { applyTileUi(entry, state) }
            }
        }
    }

    override fun onClick() {
        super.onClick()
        val repo = ToggleRepository(SharedPrefsToggleStore(this))
        val entry = repo.getSlot(slotIndex)
        if (!entry.enabled) {
            Toast.makeText(this, "Slot $slotIndex is disabled; configure in Madhu Toggles.", Toast.LENGTH_SHORT).show()
            applyTileUi(entry, ToggleState.OFF)
            return
        }
        val router = buildRouter(applicationContext, repo)
        if (entry.mode == ToggleMode.STANDARD) {
            val outcome = router.executeToggle(entry) { synced ->
                applyTileUi(entry, synced)
            }
            maybeShowFeedback(entry, outcome)
            return
        }
        tileWorker.execute {
            val outcome = router.executeToggle(entry) { synced ->
                mainHandler.post { applyTileUi(entry, synced) }
            }
            mainHandler.post {
                val finalState = when (outcome) {
                    is ToggleExecutionOutcome.Applied -> outcome.state
                    is ToggleExecutionOutcome.NoOp -> outcome.state
                    is ToggleExecutionOutcome.Failed -> ToggleState.OFF
                }
                applyTileUi(entry, finalState)
                maybeShowFeedback(entry, outcome)
            }
        }
    }

    private fun applyTileUi(entry: ToggleEntry, state: ToggleState) {
        val tile = qsTile ?: return
        if (!entry.enabled) {
            tile.state = Tile.STATE_UNAVAILABLE
            tile.label = entry.label.ifBlank { "Slot $slotIndex" }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                tile.subtitle = "Disabled"
            }
            tile.updateTile()
            return
        }
        tile.label = entry.label.ifBlank { "Slot $slotIndex" }
        tile.state = when {
            !entry.actionType.isStateful -> Tile.STATE_INACTIVE
            state == ToggleState.ON -> Tile.STATE_ACTIVE
            else -> Tile.STATE_INACTIVE
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = entry.subtitle.ifBlank { entry.actionType.displayName }
        }
        tile.updateTile()
    }

    private fun maybeShowFeedback(entry: ToggleEntry, outcome: ToggleExecutionOutcome) {
        when (outcome) {
            is ToggleExecutionOutcome.Failed -> {
                Toast.makeText(this, outcome.reason, Toast.LENGTH_SHORT).show()
            }
            is ToggleExecutionOutcome.Applied -> {
                if (!entry.silent) {
                    Toast.makeText(this, outcome.detail, Toast.LENGTH_SHORT).show()
                }
            }
            is ToggleExecutionOutcome.NoOp -> {
                if (!entry.silent) {
                    Toast.makeText(this, outcome.detail, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    companion object {
        private val tileWorker: ExecutorService = Executors.newSingleThreadExecutor()

        fun buildRouter(context: Context, repo: ToggleRepository): ToggleExecutionRouter {
            val standardHandler = StandardToggleHandler(context, repo)
            val shizukuHandler = ShizukuToggleExecutor(
                gateway = AndroidShizukuGateway(context.applicationContext),
                safStreamOpener = { uriString -> openSafApkStream(context, uriString) },
            )
            return ToggleExecutionRouter(standardHandler, shizukuHandler)
        }

        fun openSafApkStream(context: Context, uriString: String): Pair<Long, InputStream>? {
            val uri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return null
            val cr = context.contentResolver
            val size = cr.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: -1L
            if (size <= 0L) return null
            val stream = cr.openInputStream(uri) ?: return null
            return size to stream
        }
    }
}
