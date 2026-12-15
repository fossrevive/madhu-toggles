/*
 * Copyright 2026 Madhu Project Contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.madhumangal.toggles

import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Context
import android.graphics.drawable.Icon
import android.os.Build

/**
 * 1-tap Quick Settings tile pinning on Android 13+ (API 33+) for Slots 1..8,
 * plus clean manual guide callback for API 26-32.
 */
object ToggleTilePinHelper {

    private val slotClasses = listOf(
        ToggleSlotTile1::class.java,
        ToggleSlotTile2::class.java,
        ToggleSlotTile3::class.java,
        ToggleSlotTile4::class.java,
        ToggleSlotTile5::class.java,
        ToggleSlotTile6::class.java,
        ToggleSlotTile7::class.java,
        ToggleSlotTile8::class.java,
    )

    fun requestPinSlotTile(
        context: Context,
        entry: ToggleEntry,
        onStatusMessage: (String) -> Unit,
        onShowManualGuide: (Int) -> Unit,
    ) {
        val serviceCls = slotClasses.getOrNull(entry.slotIndex - 1) ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val sbm = context.getSystemService(StatusBarManager::class.java)
            if (sbm == null) {
                onShowManualGuide(entry.slotIndex)
                return
            }
            val label = entry.label.ifBlank { "Toggle Slot ${entry.slotIndex}" }
            sbm.requestAddTileService(
                ComponentName(context, serviceCls),
                label,
                Icon.createWithResource(context, R.drawable.ic_toggle_tile),
                context.mainExecutor,
            ) { code ->
                val msg = when (code) {
                    StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED ->
                        "Pinned \"$label\" to Quick Settings."
                    StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED ->
                        "\"$label\" (Slot ${entry.slotIndex}) is already pinned."
                    else ->
                        "Tile add dismissed; edit Quick Settings to drag Toggle Slot ${entry.slotIndex}."
                }
                onStatusMessage(msg)
            }
        } else {
            onShowManualGuide(entry.slotIndex)
        }
    }
}
