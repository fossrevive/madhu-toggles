/*
 * Copyright 2026 Madhu Project Contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.madhumangal.toggles

import dev.madhu.contract.PluginMetadataContract
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class FeedbackEmailTriggerTest {

    @Test
    fun `uses single BuildConfig FEEDBACK_EMAIL variable across intents`() {
        val intent = FeedbackEmailTrigger.buildEmailIntent(
            category = FeedbackCategory.BUG,
            message = "Slot 5 Shizuku stub toggle did not resync.",
            includeDeviceInfo = true,
        )
        assertEquals("android.intent.action.SENDTO", intent.action)
        val dataString = intent.dataString.orEmpty()
        assertTrue(dataString.startsWith("mailto:${BuildConfig.FEEDBACK_EMAIL}?"))
        assertTrue(dataString.contains("Bug%20Report"))
    }

    @Test
    fun `mailto uri builder preserves at-sign and encodes query parameters`() {
        val uriString = FeedbackEmailTrigger.buildMailtoUriString(
            subject = "Bug Report",
            body = "Line 1\nLine 2",
        )
        assertTrue(BuildConfig.FEEDBACK_EMAIL.contains("@"))
        assertTrue(
            uriString.startsWith(
                "mailto:${BuildConfig.FEEDBACK_EMAIL}?subject=Bug%20Report&body=Line%201%0ALine%202"
            )
        )
    }

    @Test
    fun `non-PII device info excludes user identifiers`() {
        val body = FeedbackEmailTrigger.buildFormattedBody(
            category = FeedbackCategory.FEATURE,
            message = "Add tile icon presets.",
            includeDeviceInfo = true,
        )
        assertTrue(body.contains(BuildConfig.APPLICATION_ID))
        assertTrue(body.contains("Android API:"))
        assertFalse(body.contains("IMEI", ignoreCase = true))
        assertFalse(body.contains("android_id", ignoreCase = true))
    }

    @Test
    fun `madhu contract plugin version constant matches 1`() {
        assertEquals(1, PluginMetadataContract.CURRENT_CONTRACT_VERSION)
    }
}
