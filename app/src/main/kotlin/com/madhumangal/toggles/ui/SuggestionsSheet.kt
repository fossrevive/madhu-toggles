/*
 * Copyright 2026 Madhu Project Contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.madhumangal.toggles.ui

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.madhumangal.toggles.BuildConfig
import com.madhumangal.toggles.FeedbackCategory
import com.madhumangal.toggles.FeedbackEmailTrigger
import com.madhumangal.toggles.FeedbackLaunchResult

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TogglesSuggestionsSheet(onDismiss: () -> Unit) {
    val context = LocalContext.current
    var category by rememberSaveable { mutableStateOf(FeedbackCategory.BUG) }
    var message by rememberSaveable { mutableStateOf("") }
    var includeDiagnostics by rememberSaveable { mutableStateOf(true) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Suggestions Box", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(
                text = "Offline handoff to ${BuildConfig.FEEDBACK_EMAIL} • Zero INTERNET",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                FeedbackCategory.entries.forEach { cat ->
                    FilterChip(
                        selected = category == cat,
                        onClick = { category = cat },
                        label = { Text(cat.label) },
                    )
                }
            }
            OutlinedTextField(
                value = message,
                onValueChange = { message = it },
                label = { Text("Describe toggle preset idea or Shizuku edge case") },
                minLines = 3,
                maxLines = 6,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Include non-PII device diagnostics", modifier = Modifier.weight(1f))
                Switch(checked = includeDiagnostics, onCheckedChange = { includeDiagnostics = it })
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        handleResult(context, FeedbackEmailTrigger.launchEmail(context, category, message, includeDiagnostics), onDismiss)
                    },
                    modifier = Modifier.weight(1f),
                ) { Text("Email") }
                OutlinedButton(
                    onClick = {
                        handleResult(context, FeedbackEmailTrigger.launchTelegramHandoff(context, category, message, includeDiagnostics), onDismiss)
                    },
                    modifier = Modifier.weight(1f),
                ) { Text("Telegram") }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        handleResult(context, FeedbackEmailTrigger.launchGitHubIssues(context), onDismiss)
                    },
                    modifier = Modifier.weight(1f),
                ) { Text("GitHub") }
                OutlinedButton(
                    onClick = {
                        val copied = FeedbackEmailTrigger.copySuggestionDraft(context, category, message, includeDiagnostics)
                        Toast.makeText(context, if (copied) "Draft copied" else "Enter text first", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.weight(1f),
                ) { Text("Copy") }
            }
        }
    }
}

private fun handleResult(context: Context, result: FeedbackLaunchResult, onDismiss: () -> Unit) {
    when (result) {
        FeedbackLaunchResult.Launched -> onDismiss()
        FeedbackLaunchResult.EmptyMessage -> Toast.makeText(context, "Please enter feedback first.", Toast.LENGTH_SHORT).show()
        FeedbackLaunchResult.NoHandlerFound -> Toast.makeText(context, "No handler found; use Copy.", Toast.LENGTH_SHORT).show()
    }
}
