/*
 * Copyright 2026 Madhu Project Contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.madhumangal.toggles.ui

import android.content.Context
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

enum class TogglesThemeMode(val label: String) {
    AUTO("Auto"),
    LIGHT("Light"),
    DARK("Dark"),
    AMOLED("AMOLED"),
    MATERIAL_YOU("Material You"),
    ;

    companion object {
        fun fromKey(raw: String?): TogglesThemeMode =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: MATERIAL_YOU
    }
}

object TogglesThemePrefs {
    private const val PREFS = "madhu_toggles_theme_prefs"
    private const val KEY_MODE = "theme_mode"

    fun load(context: Context): TogglesThemeMode {
        val raw = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_MODE, TogglesThemeMode.MATERIAL_YOU.name)
        return TogglesThemeMode.fromKey(raw)
    }

    fun save(context: Context, mode: TogglesThemeMode) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_MODE, mode.name).apply()
    }
}

private val NordDarkScheme = darkColorScheme(
    primary = Color(0xFF88C0D0),
    onPrimary = Color(0xFF0A1D24),
    primaryContainer = Color(0xFF1E3A47),
    onPrimaryContainer = Color(0xFFD8F3FA),
    secondary = Color(0xFF81A1C1),
    onSecondary = Color(0xFF0C1826),
    secondaryContainer = Color(0xFF233245),
    onSecondaryContainer = Color(0xFFDCE8F7),
    tertiary = Color(0xFFA3BE8C),
    onTertiary = Color(0xFF13220B),
    background = Color(0xFF0E131B),
    onBackground = Color(0xFFECEFF4),
    surface = Color(0xFF141B26),
    onSurface = Color(0xFFECEFF4),
    surfaceVariant = Color(0xFF1E2837),
    onSurfaceVariant = Color(0xFFA5B1C2),
    surfaceContainerLow = Color(0xFF121822),
    surfaceContainer = Color(0xFF18202D),
    surfaceContainerHigh = Color(0xFF212B3B),
    outline = Color(0xFF344256),
    outlineVariant = Color(0xFF232E3E),
    error = Color(0xFFBF616A),
)

private val NordAmoledScheme = NordDarkScheme.copy(
    background = Color(0xFF000000),
    surface = Color(0xFF000000),
    surfaceVariant = Color(0xFF0C0D10),
    surfaceContainerLow = Color(0xFF060608),
    surfaceContainer = Color(0xFF0D0E12),
    surfaceContainerHigh = Color(0xFF15171E),
    outline = Color(0xFF262932),
    outlineVariant = Color(0xFF181A20),
)

private val NordLightScheme = lightColorScheme(
    primary = Color(0xFF0E7490),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFCFFAFE),
    onPrimaryContainer = Color(0xFF083344),
    secondary = Color(0xFF3B82F6),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFDBEAFE),
    onSecondaryContainer = Color(0xFF1E3A8A),
    tertiary = Color(0xFF059669),
    onTertiary = Color(0xFFFFFFFF),
    background = Color(0xFFF8FAFC),
    onBackground = Color(0xFF0F172A),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFE2E8F0),
    onSurfaceVariant = Color(0xFF475569),
    surfaceContainerLow = Color(0xFFF1F5F9),
    surfaceContainer = Color(0xFFE9EFF5),
    surfaceContainerHigh = Color(0xFFE2E8F0),
    outline = Color(0xFFCBD5E1),
    outlineVariant = Color(0xFFE2E8F0),
    error = Color(0xFFDC2626),
)

@Composable
fun MadhuTogglesTheme(
    mode: TogglesThemeMode = TogglesThemeMode.MATERIAL_YOU,
    systemDark: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val effectiveDark = when (mode) {
        TogglesThemeMode.LIGHT -> false
        TogglesThemeMode.DARK, TogglesThemeMode.AMOLED -> true
        TogglesThemeMode.AUTO, TogglesThemeMode.MATERIAL_YOU -> systemDark
    }
    val scheme = when {
        mode == TogglesThemeMode.MATERIAL_YOU && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (effectiveDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        mode == TogglesThemeMode.AMOLED -> NordAmoledScheme
        effectiveDark -> NordDarkScheme
        else -> NordLightScheme
    }
    MaterialTheme(colorScheme = scheme, content = content)
}
