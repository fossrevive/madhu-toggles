/*
 * Copyright 2026 Madhu Project Contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.madhumangal.toggles

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import rikka.shizuku.Shizuku

enum class ShizukuAvailability {
    INSTALLED_ALIVE_GRANTED,
    INSTALLED_ALIVE_UNGRANTED,
    INSTALLED_STOPPED,
    NOT_INSTALLED,
}

interface ShizukuProbe {
    fun isShizukuPackageInstalled(): Boolean
    fun pingBinder(): Boolean
    fun isPermissionGranted(): Boolean
    fun requestPermission(requestCode: Int = DEFAULT_PERMISSION_REQUEST_CODE): Boolean

    companion object {
        const val DEFAULT_PERMISSION_REQUEST_CODE = 501
    }
}

sealed interface ShizukuActionResolution {
    data object Proceed : ShizukuActionResolution
    data class PermissionRequested(val requestCode: Int, val message: String) : ShizukuActionResolution
    data class Unavailable(val state: ShizukuAvailability, val toastMessage: String) : ShizukuActionResolution
    data object NotApplicable : ShizukuActionResolution
}

/**
 * Resolves 4-state Shizuku availability (installed/alive/granted, installed/alive/ungranted,
 * installed/stopped, and not installed) for SHIZUKU-mode toggles.
 *
 * Hard invariant: STANDARD-mode toggles NEVER query or prompt Shizuku.
 */
class ShizukuAvailabilityResolver(
    private val probe: ShizukuProbe,
) {

    fun resolve(): ShizukuAvailability {
        val alive = runCatching { probe.pingBinder() }.getOrDefault(false)
        if (alive) {
            val granted = runCatching { probe.isPermissionGranted() }.getOrDefault(false)
            return if (granted) {
                ShizukuAvailability.INSTALLED_ALIVE_GRANTED
            } else {
                ShizukuAvailability.INSTALLED_ALIVE_UNGRANTED
            }
        }
        val installed = runCatching { probe.isShizukuPackageInstalled() }.getOrDefault(false)
        return if (installed) {
            ShizukuAvailability.INSTALLED_STOPPED
        } else {
            ShizukuAvailability.NOT_INSTALLED
        }
    }

    fun resolveForEntry(entry: ToggleEntry): ShizukuAvailability? {
        if (!StandardTogglePolicy.isShizukuAllowed(entry)) {
            return null
        }
        return resolve()
    }

    fun evaluateForToggle(
        entry: ToggleEntry,
        requestCode: Int = ShizukuProbe.DEFAULT_PERMISSION_REQUEST_CODE,
    ): ShizukuActionResolution {
        val state = resolveForEntry(entry) ?: return ShizukuActionResolution.NotApplicable
        return when (state) {
            ShizukuAvailability.INSTALLED_ALIVE_GRANTED -> ShizukuActionResolution.Proceed
            ShizukuAvailability.INSTALLED_ALIVE_UNGRANTED -> {
                runCatching { probe.requestPermission(requestCode) }
                ShizukuActionResolution.PermissionRequested(
                    requestCode = requestCode,
                    message = MSG_PERMISSION_REQUESTED,
                )
            }
            ShizukuAvailability.INSTALLED_STOPPED -> ShizukuActionResolution.Unavailable(
                state = state,
                toastMessage = MSG_INSTALLED_STOPPED,
            )
            ShizukuAvailability.NOT_INSTALLED -> ShizukuActionResolution.Unavailable(
                state = state,
                toastMessage = MSG_NOT_INSTALLED,
            )
        }
    }

    companion object {
        const val SHIZUKU_PACKAGE_NAME = "moe.shizuku.privileged.api"
        const val MSG_PERMISSION_REQUESTED =
            "Shizuku permission requested; grant access and tap again."
        const val MSG_INSTALLED_STOPPED =
            "Shizuku is installed but not running. Start Shizuku to run this toggle."
        const val MSG_NOT_INSTALLED =
            "This toggle requires Shizuku, which is not installed."

        fun forContext(context: Context): ShizukuAvailabilityResolver =
            ShizukuAvailabilityResolver(AndroidShizukuProbe(context.applicationContext))
    }
}

private class AndroidShizukuProbe(
    private val context: Context,
) : ShizukuProbe {

    override fun isShizukuPackageInstalled(): Boolean {
        return runCatching {
            val pm = context.packageManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(
                    ShizukuAvailabilityResolver.SHIZUKU_PACKAGE_NAME,
                    PackageManager.PackageInfoFlags.of(0L),
                )
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(ShizukuAvailabilityResolver.SHIZUKU_PACKAGE_NAME, 0)
            }
            true
        }.getOrDefault(false)
    }

    override fun pingBinder(): Boolean =
        runCatching { Shizuku.pingBinder() }.getOrDefault(false)

    override fun isPermissionGranted(): Boolean =
        runCatching {
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)

    override fun requestPermission(requestCode: Int): Boolean {
        if (!pingBinder() || isPermissionGranted()) return false
        return runCatching {
            Shizuku.requestPermission(requestCode)
            true
        }.getOrDefault(false)
    }
}
