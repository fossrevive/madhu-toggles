/*
 * Copyright 2026 Madhu Project Contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.madhumangal.toggles

import android.content.Context
import android.content.SharedPreferences

interface ToggleStore {
    fun readSlotsJson(): String?
    fun writeSlotsJson(json: String)
    fun readString(key: String, defaultValue: String = ""): String
    fun writeString(key: String, value: String)
}

class InMemoryToggleStore : ToggleStore {
    private var slotsJson: String? = null
    private val strings = mutableMapOf<String, String>()

    override fun readSlotsJson(): String? = slotsJson

    override fun writeSlotsJson(json: String) {
        slotsJson = json
    }

    override fun readString(key: String, defaultValue: String): String =
        strings[key] ?: defaultValue

    override fun writeString(key: String, value: String) {
        strings[key] = value
    }
}

class SharedPrefsToggleStore(context: Context) : ToggleStore {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override fun readSlotsJson(): String? = prefs.getString(KEY_SLOTS_JSON, null)

    override fun writeSlotsJson(json: String) {
        prefs.edit().putString(KEY_SLOTS_JSON, json).apply()
    }

    override fun readString(key: String, defaultValue: String): String =
        prefs.getString(key, defaultValue) ?: defaultValue

    override fun writeString(key: String, value: String) {
        prefs.edit().putString(key, value).apply()
    }

    companion object {
        private const val PREFS_NAME = "madhu_toggles_prefs"
        private const val KEY_SLOTS_JSON = "toggle_slots_json"
    }
}

/**
 * Persistent repository for the 8 configurable Quick Settings tile slots plus JSON backup/restore.
 */
class ToggleRepository(private val store: ToggleStore) {

    fun getAllSlots(): List<ToggleEntry> {
        val raw = store.readSlotsJson()
        val parsed = if (raw.isNullOrBlank()) {
            emptyList()
        } else {
            parseSlotsArray(raw)
        }
        val bySlot = parsed.associateBy { it.slotIndex }
        val defaults = TogglePresets.defaultEntries().associateBy { it.slotIndex }
        return (1..ToggleEntry.MAX_SLOTS).map { slot ->
            bySlot[slot] ?: defaults.getValue(slot)
        }
    }

    fun getSlot(slotIndex: Int): ToggleEntry {
        require(slotIndex in 1..ToggleEntry.MAX_SLOTS) { "Invalid slotIndex: $slotIndex" }
        return getAllSlots().first { it.slotIndex == slotIndex }
    }

    fun saveSlot(entry: ToggleEntry) {
        val updated = getAllSlots().map { existing ->
            if (existing.slotIndex == entry.slotIndex) entry else existing
        }
        persist(updated)
    }

    fun resetSlot(slotIndex: Int) {
        val defaults = TogglePresets.defaultEntries().associateBy { it.slotIndex }
        saveSlot(defaults.getValue(slotIndex))
    }

    fun exportBackupJson(): String {
        val root = linkedMapOf(
            "schema" to BACKUP_SCHEMA,
            "version" to BACKUP_VERSION,
            "slots" to getAllSlots().map { it.toMap() },
        )
        return SimpleJson.stringify(root, indent = 2)
    }

    fun importBackupJson(rawJson: String): Int {
        val root = SimpleJson.parseObject(rawJson)
        val rawSlots = root["slots"] as? List<*>
            ?: error("Backup JSON missing 'slots' array")
        val importedBySlot = linkedMapOf<Int, ToggleEntry>()
        for (item in rawSlots) {
            @Suppress("UNCHECKED_CAST")
            val map = item as? Map<String, Any?> ?: continue
            val entry = ToggleEntry.fromMap(map) ?: continue
            importedBySlot[entry.slotIndex] = entry
        }
        require(importedBySlot.isNotEmpty()) { "No valid toggle slots found in backup JSON" }
        val merged = getAllSlots().map { current ->
            importedBySlot[current.slotIndex] ?: current
        }
        persist(merged)
        return importedBySlot.size
    }

    fun getSavedCaffeineBaselineTimeout(): Int =
        store.readString(KEY_CAFFEINE_BASELINE, "60000").toIntOrNull()?.coerceIn(15_000, 600_000)
            ?: 60_000

    fun saveCaffeineBaselineTimeout(timeoutMs: Int) {
        store.writeString(KEY_CAFFEINE_BASELINE, timeoutMs.toString())
    }

    private fun persist(entries: List<ToggleEntry>) {
        val encoded = SimpleJson.stringify(entries.map { it.toMap() })
        store.writeSlotsJson(encoded)
    }

    private fun parseSlotsArray(rawJson: String): List<ToggleEntry> {
        return runCatching {
            SimpleJson.parseArray(rawJson).mapNotNull { item ->
                @Suppress("UNCHECKED_CAST")
                val map = item as? Map<String, Any?> ?: return@mapNotNull null
                ToggleEntry.fromMap(map)
            }
        }.getOrDefault(emptyList())
    }

    companion object {
        const val BACKUP_SCHEMA = "com.madhumangal.toggles.backup"
        const val BACKUP_VERSION = 1
        private const val KEY_CAFFEINE_BASELINE = "caffeine_baseline_timeout_ms"
    }
}
