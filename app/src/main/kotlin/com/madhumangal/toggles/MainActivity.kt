/*
 * Copyright 2026 Madhu Project Contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.madhumangal.toggles

import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import java.nio.charset.StandardCharsets
import java.util.concurrent.Executors

/**
 * Minimal Tooler-style console for configuring the 8 Quick Settings tile slots,
 * exporting/importing JSON backups via SAF, and accessing offline Suggestions Box feedback.
 */
class MainActivity : ComponentActivity() {

    private lateinit var repository: ToggleRepository
    private lateinit var router: ToggleExecutionRouter
    private lateinit var slotsContainer: LinearLayout
    private lateinit var statusBanner: TextView
    private lateinit var settingsSection: LinearLayout
    private lateinit var rootScroll: ScrollView

    private val exportBackupLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) exportToUri(uri)
    }

    private val importBackupLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) importFromUri(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        repository = ToggleRepository(SharedPrefsToggleStore(this))
        router = BaseCustomToggleTileService.buildRouter(this, repository)
        buildUi()
        renderSlots()
    }

    private fun buildUi() {
        rootScroll = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#07090E"))
        }
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(36, 48, 36, 48)
        }

        val header = TextView(this).apply {
            text = "${getString(R.string.app_name)} v${BuildConfig.VERSION_NAME}"
            textSize = 22f
            setTextColor(Color.parseColor("#F8FAFC"))
        }
        val subheader = TextView(this).apply {
            text = "8 Quick Settings Tile Slots • Standard & Shizuku • Zero INTERNET"
            textSize = 13f
            setTextColor(Color.parseColor("#94A3B8"))
            setPadding(0, 6, 0, 14)
        }
        statusBanner = TextView(this).apply {
            text = "Tap any slot to Edit or Test. Shizuku is queried only on SHIZUKU slots."
            textSize = 12f
            setTextColor(Color.parseColor("#38BDF8"))
            setPadding(0, 0, 0, 16)
        }

        val toolbarRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 0, 0, 20)
        }
        val exportBtn = Button(this).apply {
            text = "Export JSON"
            textSize = 12f
            setBackgroundColor(Color.parseColor("#1E293B"))
            setTextColor(Color.parseColor("#F8FAFC"))
            setOnClickListener { exportBackupLauncher.launch("madhu-toggles-backup.json") }
        }
        val importBtn = Button(this).apply {
            text = "Import JSON"
            textSize = 12f
            setBackgroundColor(Color.parseColor("#1E293B"))
            setTextColor(Color.parseColor("#F8FAFC"))
            setOnClickListener { importBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) }
        }
        val settingsBtn = Button(this).apply {
            text = "Settings"
            textSize = 12f
            setBackgroundColor(Color.parseColor("#38BDF8"))
            setTextColor(Color.parseColor("#07090E"))
            setOnClickListener {
                settingsSection.visibility =
                    if (settingsSection.visibility == View.VISIBLE) View.GONE else View.VISIBLE
                if (settingsSection.visibility == View.VISIBLE) {
                    rootScroll.post { rootScroll.fullScroll(View.FOCUS_DOWN) }
                }
            }
        }
        for (btn in listOf(exportBtn, importBtn, settingsBtn)) {
            toolbarRow.addView(btn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        }

        slotsContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        settingsSection = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(0, 18, 0, 0)
        }
        val stealthCard = TextView(this).apply {
            text = "Stealth & Hygiene: Zero INTERNET, zero AccessibilityService, zero polling daemons. " +
                "Tile state refreshes only in onStartListening() and onClick()."
            textSize = 12f
            setTextColor(Color.parseColor("#94A3B8"))
            setPadding(24, 18, 24, 18)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#0F141C"))
                cornerRadius = 18f
                setStroke(2, Color.parseColor("#222F3E"))
            }
        }
        settingsSection.addView(stealthCard)
        val spacer = View(this).apply { minimumHeight = 16 }
        settingsSection.addView(spacer)
        settingsSection.addView(SuggestionsBoxView.build(this))

        column.addView(header)
        column.addView(subheader)
        column.addView(statusBanner)
        column.addView(toolbarRow)
        column.addView(slotsContainer)
        column.addView(settingsSection)
        rootScroll.addView(column)
        setContentView(rootScroll)
    }

    private fun renderSlots() {
        slotsContainer.removeAllViews()
        for (entry in repository.getAllSlots()) {
            slotsContainer.addView(buildSlotCard(entry))
        }
    }

    private fun buildSlotCard(entry: ToggleEntry): View {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(28, 22, 28, 22)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#0F141C"))
                cornerRadius = 20f
                setStroke(2, Color.parseColor(if (entry.enabled) "#222F3E" else "#151B24"))
            }
        }
        val params = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT,
        ).apply { bottomMargin = 16 }
        card.layoutParams = params

        val modeTag = if (entry.mode == ToggleMode.SHIZUKU) "SHIZUKU" else "STANDARD"
        val enabledTag = if (entry.enabled) "ENABLED" else "DISABLED"
        val title = TextView(this).apply {
            text = "Slot ${entry.slotIndex}: ${entry.label}  [$modeTag • $enabledTag]"
            textSize = 15f
            setTextColor(Color.parseColor(if (entry.enabled) "#F8FAFC" else "#64748B"))
        }
        val meta = TextView(this).apply {
            val sub = entry.subtitle.ifBlank { entry.actionType.displayName }
            text = "$sub (${entry.actionType.name})"
            textSize = 12f
            setTextColor(Color.parseColor(if (entry.mode == ToggleMode.SHIZUKU) "#FBBF24" else "#94A3B8"))
            setPadding(0, 6, 0, 12)
        }

        val btnRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val editBtn = Button(this).apply {
            text = "Edit"
            textSize = 12f
            setBackgroundColor(Color.parseColor("#1E293B"))
            setTextColor(Color.parseColor("#F8FAFC"))
            setOnClickListener {
                ToggleEditorDialog.show(this@MainActivity, entry) { updated ->
                    repository.saveSlot(updated)
                    statusBanner.text = "Saved Slot ${updated.slotIndex}: ${updated.label}"
                    renderSlots()
                }
            }
        }
        val testBtn = Button(this).apply {
            text = "Run"
            textSize = 12f
            setBackgroundColor(Color.parseColor("#38BDF8"))
            setTextColor(Color.parseColor("#07090E"))
            setOnClickListener { runSlotFromUi(entry) }
        }
        val resetBtn = Button(this).apply {
            text = "Reset"
            textSize = 12f
            setBackgroundColor(Color.parseColor("#1E293B"))
            setTextColor(Color.parseColor("#94A3B8"))
            setOnClickListener {
                repository.resetSlot(entry.slotIndex)
                statusBanner.text = "Reset Slot ${entry.slotIndex} to default"
                renderSlots()
            }
        }
        for (btn in listOf(editBtn, testBtn, resetBtn)) {
            btnRow.addView(btn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        }

        card.addView(title)
        card.addView(meta)
        card.addView(btnRow)
        return card
    }

    private val uiWorker = Executors.newSingleThreadExecutor()

    private fun runSlotFromUi(entry: ToggleEntry) {
        if (entry.mode == ToggleMode.STANDARD) {
            applyRunOutcome(entry, router.executeToggle(entry))
            return
        }
        statusBanner.text = "Slot ${entry.slotIndex}: Running via Shizuku..."
        uiWorker.execute {
            val outcome = router.executeToggle(entry)
            runOnUiThread { applyRunOutcome(entry, outcome) }
        }
    }

    private fun applyRunOutcome(entry: ToggleEntry, outcome: ToggleExecutionOutcome) {
        val message = when (outcome) {
            is ToggleExecutionOutcome.Applied -> outcome.detail
            is ToggleExecutionOutcome.NoOp -> outcome.detail
            is ToggleExecutionOutcome.Failed -> outcome.reason
        }
        statusBanner.text = "Slot ${entry.slotIndex}: $message"
        if (!entry.silent || outcome is ToggleExecutionOutcome.Failed) {
            Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
        }
    }

    private fun exportToUri(uri: Uri) {
        runCatching {
            contentResolver.openOutputStream(uri)?.use { out ->
                out.write(repository.exportBackupJson().toByteArray(StandardCharsets.UTF_8))
            } ?: error("Cannot open output stream")
        }.onSuccess {
            statusBanner.text = "Exported 8-slot backup JSON."
            Toast.makeText(this, "Backup exported", Toast.LENGTH_SHORT).show()
        }.onFailure { err ->
            Toast.makeText(this, "Export failed: ${err.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun importFromUri(uri: Uri) {
        runCatching {
            val raw = contentResolver.openInputStream(uri)?.bufferedReader(StandardCharsets.UTF_8)
                ?.use { it.readText() } ?: error("Cannot open backup file")
            repository.importBackupJson(raw)
        }.onSuccess { count ->
            renderSlots()
            statusBanner.text = "Imported $count slot(s) from backup JSON."
            Toast.makeText(this, "Imported $count slot(s)", Toast.LENGTH_SHORT).show()
        }.onFailure { err ->
            Toast.makeText(this, "Import failed: ${err.message}", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
    }
}
