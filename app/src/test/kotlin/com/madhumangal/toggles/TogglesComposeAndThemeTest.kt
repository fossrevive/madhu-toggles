/*
 * Copyright 2026 Madhu Project Contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.madhumangal.toggles

import com.madhumangal.toggles.ui.TogglesThemeMode
import com.madhumangal.toggles.ui.TogglesThemePrefs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TogglesComposeAndThemeTest {

    @Test
    fun `theme prefs persist all 5 theme modes`() {
        val ctx = RuntimeEnvironment.getApplication()
        assertEquals(TogglesThemeMode.MATERIAL_YOU, TogglesThemePrefs.load(ctx))
        for (mode in TogglesThemeMode.entries) {
            TogglesThemePrefs.save(ctx, mode)
            assertEquals(mode, TogglesThemePrefs.load(ctx))
        }
    }

    @Test
    fun `curated presets cover standard and shizuku tooler utilities`() {
        val presets = TogglePresets.allCuratedPresets(slotIndex = 3)
        assertTrue(presets.size >= 8)
        assertTrue(presets.any { it.actionType == ToggleActionType.AUTO_ROTATE })
        assertTrue(presets.any { it.label.contains("Grayscale", ignoreCase = true) })
        assertTrue(presets.all { it.slotIndex == 3 })
    }
}
