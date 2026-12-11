/*
 * Copyright 2026 Madhu Project Contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.madhumangal.toggles

import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.text.InputType
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView

/**
 * Add/Edit Toggle modal supporting Standard vs Shizuku mode, built-in presets
 * (including Shizuku Stub Install/Uninstall), and structured payload editing.
 */
object ToggleEditorDialog {

    fun show(
        context: Context,
        initial: ToggleEntry,
        onSave: (ToggleEntry) -> Unit,
    ) {
        var selectedMode = initial.mode
        var availableActions = ToggleActionType.forMode(selectedMode)
        var selectedAction = initial.actionType

        val scroll = ScrollView(context)
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 28, 40, 24)
        }

        val presetTitle = labelView(context, "Quick Presets")
        val presetScroll = HorizontalScrollView(context)
        val presetRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }

        val labelInput = styledEdit(context, "Tile Label", initial.label)
        val subtitleInput = styledEdit(context, "Tile Subtitle", initial.subtitle)

        val modeSpinner = Spinner(context).apply {
            adapter = ArrayAdapter(
                context,
                android.R.layout.simple_spinner_dropdown_item,
                ToggleMode.entries.map { it.displayName },
            )
            setSelection(ToggleMode.entries.indexOf(selectedMode))
        }

        val actionSpinner = Spinner(context)
        val payloadHint = TextView(context).apply {
            textSize = 11f
            setTextColor(Color.parseColor("#94A3B8"))
            setPadding(0, 8, 0, 4)
        }
        val payloadInput = styledEdit(context, "Payload JSON", initial.payloadJson).apply {
            minLines = 3
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
        }

        val silentCheck = CheckBox(context).apply {
            text = "Silent mode (notification-free, no toast)"
            isChecked = initial.silent
        }
        val enabledCheck = CheckBox(context).apply {
            text = "Slot enabled"
            isChecked = initial.enabled
        }

        fun refreshActionSpinner(targetAction: ToggleActionType?) {
            availableActions = ToggleActionType.forMode(selectedMode)
            actionSpinner.adapter = ArrayAdapter(
                context,
                android.R.layout.simple_spinner_dropdown_item,
                availableActions.map { it.displayName },
            )
            val idx = availableActions.indexOf(targetAction).takeIf { it >= 0 } ?: 0
            selectedAction = availableActions[idx]
            actionSpinner.setSelection(idx)
            payloadHint.text = hintForAction(selectedAction)
        }

        fun applyPreset(preset: ToggleEntry) {
            selectedMode = preset.mode
            modeSpinner.setSelection(ToggleMode.entries.indexOf(selectedMode))
            refreshActionSpinner(preset.actionType)
            labelInput.setText(preset.label)
            subtitleInput.setText(preset.subtitle)
            payloadInput.setText(preset.payloadJson)
            silentCheck.isChecked = preset.silent
            enabledCheck.isChecked = true
        }

        val presets = listOf(
            "Shizuku Stub" to TogglePresets.shizukuStubInstallUninstall(initial.slotIndex),
            "Caffeine" to TogglePresets.caffeine(initial.slotIndex),
            "Flashlight" to TogglePresets.flashlight(initial.slotIndex),
            "Ringer" to TogglePresets.ringerMode(initial.slotIndex),
            "Private DNS" to TogglePresets.privateDnsDeeplink(initial.slotIndex),
            "Freeze App" to TogglePresets.packageFreezePreset(initial.slotIndex),
            "System Setting" to TogglePresets.systemSettingPreset(initial.slotIndex),
        )
        for ((title, entry) in presets) {
            val btn = Button(context).apply {
                text = title
                textSize = 11f
                setOnClickListener { applyPreset(entry) }
            }
            presetRow.addView(btn)
        }
        presetScroll.addView(presetRow)

        var initializing = true
        modeSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                val chosen = ToggleMode.entries[position]
                if (!initializing && chosen != selectedMode) {
                    selectedMode = chosen
                    refreshActionSpinner(null)
                    if (payloadInput.text.isBlank() || payloadInput.text.toString().trim() == "{}") {
                        payloadInput.setText(defaultPayloadForAction(selectedAction))
                    }
                }
                initializing = false
            }

            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
        }

        actionSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                if (position in availableActions.indices) {
                    selectedAction = availableActions[position]
                    payloadHint.text = hintForAction(selectedAction)
                }
            }

            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
        }

        refreshActionSpinner(initial.actionType)

        root.addView(presetTitle)
        root.addView(presetScroll)
        root.addView(labelView(context, "Label"))
        root.addView(labelInput)
        root.addView(labelView(context, "Subtitle"))
        root.addView(subtitleInput)
        root.addView(labelView(context, "Execution Mode"))
        root.addView(modeSpinner)
        root.addView(labelView(context, "Toggle Action"))
        root.addView(actionSpinner)
        root.addView(payloadHint)
        root.addView(payloadInput)
        root.addView(silentCheck)
        root.addView(enabledCheck)
        scroll.addView(root)

        AlertDialog.Builder(context)
            .setTitle("Configure Slot ${initial.slotIndex}")
            .setView(scroll)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Save") { _, _ ->
                val updated = initial.copy(
                    label = labelInput.text.toString().trim().ifEmpty { "Slot ${initial.slotIndex}" },
                    subtitle = subtitleInput.text.toString().trim(),
                    mode = selectedMode,
                    actionType = selectedAction,
                    payloadJson = payloadInput.text.toString().trim().ifEmpty { "{}" },
                    silent = silentCheck.isChecked,
                    enabled = enabledCheck.isChecked,
                )
                onSave(updated)
            }
            .show()
    }

    private fun labelView(context: Context, text: String): TextView = TextView(context).apply {
        this.text = text
        textSize = 12f
        setPadding(0, 14, 0, 4)
    }

    private fun styledEdit(context: Context, hint: String, value: String): EditText = EditText(context).apply {
        this.hint = hint
        setText(value)
    }

    private fun hintForAction(action: ToggleActionType): String = when (action) {
        ToggleActionType.CAFFEINE -> """Payload JSON: {"timeoutMs":"1800000"}"""
        ToggleActionType.FLASHLIGHT -> """Payload JSON: {}"""
        ToggleActionType.RINGER_MODE -> """Payload JSON: {"offMode":"vibrate"} or "silent""""
        ToggleActionType.AUTO_ROTATE -> """Payload JSON: {}"""
        ToggleActionType.APP_LAUNCHER -> """Payload JSON: {"packageName":"com.example.app"}"""
        ToggleActionType.SETTINGS_DEEPLINK -> """Payload JSON: {"target":"private_dns|developer_options|app_info"}"""
        ToggleActionType.CUSTOM_INTENT -> """Payload JSON: {"action":"...","packageName":"...","className":"...","intentTarget":"activity|broadcast"}"""
        ToggleActionType.PACKAGE_INSTALL_UNINSTALL -> """Payload JSON: {"packageName":"moe.shizuku.stub","apkPath":"/data/local/tmp/shizuku-stub.apk"}"""
        ToggleActionType.PACKAGE_FREEZE -> """Payload JSON: {"packageName":"com.example.app"}"""
        ToggleActionType.SYSTEM_SETTING -> """Payload JSON: {"namespace":"global","key":"private_dns_mode","onValue":"opportunistic","offValue":"off"}"""
        ToggleActionType.CUSTOM_SHELL -> """Payload JSON: {"onCommand":"...","offCommand":"...","probeCommand":"...","probeExpectedOutput":""}"""
    }

    private fun defaultPayloadForAction(action: ToggleActionType): String = when (action) {
        ToggleActionType.CAFFEINE -> """{"timeoutMs":"1800000"}"""
        ToggleActionType.RINGER_MODE -> """{"offMode":"vibrate"}"""
        ToggleActionType.SETTINGS_DEEPLINK -> """{"target":"private_dns"}"""
        ToggleActionType.PACKAGE_INSTALL_UNINSTALL ->
            """{"packageName":"moe.shizuku.stub","apkPath":"/data/local/tmp/shizuku-stub.apk"}"""
        ToggleActionType.PACKAGE_FREEZE -> """{"packageName":"com.example.app"}"""
        ToggleActionType.SYSTEM_SETTING ->
            """{"namespace":"global","key":"private_dns_mode","onValue":"opportunistic","offValue":"off"}"""
        ToggleActionType.CUSTOM_SHELL ->
            """{"onCommand":"echo on","offCommand":"echo off","probeCommand":"true"}"""
        else -> "{}"
    }
}
