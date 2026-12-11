package com.example.data

import android.content.Context
import android.content.SharedPreferences
import com.example.domain.CannonOriginVariant
import com.example.domain.FireMode
import com.example.domain.FiringHistoryEntry
import com.example.ui.ScreenMode
import org.json.JSONArray
import org.json.JSONObject

sealed class HistoryLoadResult {
    data class Success(val entries: List<FiringHistoryEntry>) : HistoryLoadResult()
    data class Error(val message: String) : HistoryLoadResult()
}

/**
 * Isolated persistent memory store for a single OSC mode (MK6, MS, or SFC).
 * Handles missing, malformed, or type-mismatched SharedPreferences values safely.
 */
open class ModePreferencesManager(context: Context, private val variant: CannonOriginVariant) {
    private val fileName = when (variant) {
        CannonOriginVariant.OSC_MK6 -> "osc_mk6_prefs"
        CannonOriginVariant.OSC_MS -> "osc_ms_prefs"
        CannonOriginVariant.OSC_SFC -> "osc_sf_prefs"
    }
    private val prefs: SharedPreferences = context.getSharedPreferences(fileName, Context.MODE_PRIVATE)

    private fun safeDouble(key: String, default: Double): Double {
        return try {
            if (!prefs.contains(key)) return default
            val raw = prefs.getFloat(key, default.toFloat()).toDouble()
            if (raw.isFinite()) raw else default
        } catch (_: Exception) {
            default
        }
    }

    private fun putSafeDouble(key: String, value: Double, default: Double) {
        val safe = if (value.isFinite()) value else default
        prefs.edit().putFloat(key, safe.toFloat()).apply()
    }

    private fun safeInt(key: String, default: Int): Int {
        return try {
            if (!prefs.contains(key)) return default
            prefs.getInt(key, default)
        } catch (_: Exception) {
            default
        }
    }

    private fun safeString(key: String, default: String): String {
        return try {
            prefs.getString(key, default) ?: default
        } catch (_: Exception) {
            default
        }
    }

    var originX: Double
        get() = safeDouble(KEY_ORIGIN_X, 0.0)
        set(value) = putSafeDouble(KEY_ORIGIN_X, value, 0.0)

    var originY: Double
        get() = safeDouble(KEY_ORIGIN_Y, 64.0)
        set(value) = putSafeDouble(KEY_ORIGIN_Y, value, 64.0)

    var originZ: Double
        get() = safeDouble(KEY_ORIGIN_Z, 0.0)
        set(value) = putSafeDouble(KEY_ORIGIN_Z, value, 0.0)

    var targetX: Double
        get() = safeDouble(KEY_TARGET_X, if (variant == CannonOriginVariant.OSC_SFC) 100.0 else 1024.0)
        set(value) = putSafeDouble(KEY_TARGET_X, value, if (variant == CannonOriginVariant.OSC_SFC) 100.0 else 1024.0)

    var targetY: Double
        get() = safeDouble(KEY_TARGET_Y, 68.0)
        set(value) = putSafeDouble(KEY_TARGET_Y, value, 68.0)

    var targetZ: Double
        get() = safeDouble(KEY_TARGET_Z, if (variant == CannonOriginVariant.OSC_SFC) 100.0 else -2048.0)
        set(value) = putSafeDouble(KEY_TARGET_Z, value, if (variant == CannonOriginVariant.OSC_SFC) 100.0 else -2048.0)

    var targetName: String
        get() = safeString(KEY_TARGET_NAME, "Target 1")
        set(value) = prefs.edit().putString(KEY_TARGET_NAME, value).apply()

    var passcode: Int
        get() = safeInt(KEY_PASSCODE, 940)
        set(value) = prefs.edit().putInt(KEY_PASSCODE, value).apply()

    var fireMode: FireMode
        get() {
            val id = safeString(KEY_FIRE_MODE, FireMode.NUKE.id)
            return FireMode.entries.find { it.id == id } ?: FireMode.NUKE
        }
        set(value) = prefs.edit().putString(KEY_FIRE_MODE, value.id).apply()

    var nukeSize: Int
        get() = safeInt(KEY_NUKE_SIZE, if (variant == CannonOriginVariant.OSC_SFC) 16 else 10)
        set(value) = prefs.edit().putInt(KEY_NUKE_SIZE, value).apply()

    var stabDepth: Int
        get() = safeInt(KEY_STAB_DEPTH, 10)
        set(value) = prefs.edit().putInt(KEY_STAB_DEPTH, value).apply()

    var magazineSlot: Int
        get() = safeInt(KEY_MAGAZINE_SLOT, 0)
        set(value) = prefs.edit().putInt(KEY_MAGAZINE_SLOT, value).apply()

    var screenMode: ScreenMode
        get() {
            val id = safeString(KEY_SCREEN_MODE, ScreenMode.INPUT.name)
            return try {
                ScreenMode.valueOf(id)
            } catch (_: Exception) {
                ScreenMode.INPUT
            }
        }
        set(value) = prefs.edit().putString(KEY_SCREEN_MODE, value.name).apply()

    fun loadHistoryResult(): HistoryLoadResult {
        if (!prefs.contains(KEY_HISTORY)) {
            return HistoryLoadResult.Success(emptyList())
        }
        val raw = try {
            prefs.getString(KEY_HISTORY, null)
        } catch (_: Exception) {
            return HistoryLoadResult.Error("Stored firing history could not be read.")
        } ?: return HistoryLoadResult.Success(emptyList())

        if (raw.isBlank()) {
            return HistoryLoadResult.Success(emptyList())
        }

        return try {
            val array = JSONArray(raw)
            val seenIds = HashSet<Long>()
            var invalidItems = 0
            val parsed = buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i)
                    if (obj == null) {
                        invalidItems++
                        continue
                    }
                    val entryId = obj.optLong("id", -1L)
                    if (entryId <= 0L) {
                        invalidItems++
                        continue
                    }
                    // Skip duplicate stored IDs cleanly instead of creating duplicate rows
                    if (!seenIds.add(entryId)) continue

                    val v = CannonOriginVariant.entries.find { it.id == obj.optString("cannonVariant") }
                        ?: variant
                    val mode = FireMode.entries.find { it.id == obj.optString("fireMode") }
                        ?: FireMode.NUKE
                    val ox = obj.optDouble("originX", 0.0).takeIf { it.isFinite() } ?: 0.0
                    val oy = obj.optDouble("originY", 64.0).takeIf { it.isFinite() } ?: 64.0
                    val oz = obj.optDouble("originZ", 0.0).takeIf { it.isFinite() } ?: 0.0
                    val tx = obj.optDouble("targetX", 0.0).takeIf { it.isFinite() } ?: 0.0
                    val ty = obj.optDouble("targetY", 68.0).takeIf { it.isFinite() } ?: 68.0
                    val tz = obj.optDouble("targetZ", -2048.0).takeIf { it.isFinite() } ?: -2048.0
                    val dist = obj.optDouble("distance", 0.0).takeIf { it.isFinite() } ?: 0.0
                    val azm = obj.optDouble("azimuthDegrees", 0.0).takeIf { it.isFinite() } ?: 0.0
                    add(
                        FiringHistoryEntry(
                            id = entryId,
                            cannonVariant = v,
                            fireMode = mode,
                            originX = ox,
                            originY = oy,
                            originZ = oz,
                            targetX = tx,
                            targetY = ty,
                            targetZ = tz,
                            passcode = obj.optInt("passcode", 940),
                            nukeSize = obj.optInt("nukeSize", 10),
                            stabDepth = obj.optInt("stabDepth", 10),
                            magazineSlot = obj.optInt("magazineSlot", 0),
                            distance = dist,
                            azimuthDegrees = azm,
                            totalTnt = obj.optInt("totalTnt", 0),
                            timeEstimate = obj.optString("timeEstimate", "00:00:00")
                        )
                    )
                }
            }.take(MAX_HISTORY_SIZE)

            if (array.length() > 0 && parsed.isEmpty() && invalidItems > 0) {
                HistoryLoadResult.Error("Stored firing history entries are corrupted.")
            } else {
                HistoryLoadResult.Success(parsed)
            }
        } catch (_: Exception) {
            HistoryLoadResult.Error("Stored firing history data is corrupted.")
        }
    }

    fun getHistory(): List<FiringHistoryEntry> {
        return when (val result = loadHistoryResult()) {
            is HistoryLoadResult.Success -> result.entries
            is HistoryLoadResult.Error -> emptyList()
        }
    }

    fun addHistoryEntry(entry: FiringHistoryEntry): List<FiringHistoryEntry> {
        val existing = getHistory()
        val maxExistingId = existing.maxOfOrNull { it.id } ?: 0L
        val uniqueId = if (entry.id <= maxExistingId || existing.any { it.id == entry.id }) {
            maxExistingId + 1L
        } else {
            entry.id
        }
        val safeEntry = if (uniqueId == entry.id) entry else entry.copy(id = uniqueId)
        val updated = (listOf(safeEntry) + existing.filterNot { it.id == safeEntry.id }).take(MAX_HISTORY_SIZE)
        saveHistory(updated)
        return updated
    }

    fun clearHistory(): List<FiringHistoryEntry> {
        prefs.edit().remove(KEY_HISTORY).apply()
        return emptyList()
    }

    fun resetToDefaults() {
        prefs.edit().clear().apply()
    }

    private fun saveHistory(entries: List<FiringHistoryEntry>) {
        val array = JSONArray()
        entries.take(MAX_HISTORY_SIZE).forEach { e ->
            val obj = JSONObject().apply {
                put("id", e.id)
                put("cannonVariant", e.cannonVariant.id)
                put("fireMode", e.fireMode.id)
                put("originX", e.originX)
                put("originY", e.originY)
                put("originZ", e.originZ)
                put("targetX", e.targetX)
                put("targetY", e.targetY)
                put("targetZ", e.targetZ)
                put("passcode", e.passcode)
                put("nukeSize", e.nukeSize)
                put("stabDepth", e.stabDepth)
                put("magazineSlot", e.magazineSlot)
                put("distance", e.distance)
                put("azimuthDegrees", e.azimuthDegrees)
                put("totalTnt", e.totalTnt)
                put("timeEstimate", e.timeEstimate)
            }
            array.put(obj)
        }
        prefs.edit().putString(KEY_HISTORY, array.toString()).apply()
    }

    companion object {
        const val MAX_HISTORY_SIZE = 5
        private const val KEY_ORIGIN_X = "origin_x"
        private const val KEY_ORIGIN_Y = "origin_y"
        private const val KEY_ORIGIN_Z = "origin_z"
        private const val KEY_TARGET_X = "target_x"
        private const val KEY_TARGET_Y = "target_y"
        private const val KEY_TARGET_Z = "target_z"
        private const val KEY_TARGET_NAME = "target_name"
        private const val KEY_PASSCODE = "passcode"
        private const val KEY_FIRE_MODE = "fire_mode"
        private const val KEY_NUKE_SIZE = "nuke_size"
        private const val KEY_STAB_DEPTH = "stab_depth"
        private const val KEY_MAGAZINE_SLOT = "magazine_slot"
        private const val KEY_SCREEN_MODE = "screen_mode"
        private const val KEY_HISTORY = "firing_history"
    }
}

class MK6Memory(context: Context) : ModePreferencesManager(context, CannonOriginVariant.OSC_MK6)
class MSMemory(context: Context) : ModePreferencesManager(context, CannonOriginVariant.OSC_MS)
class SFMemory(context: Context) : ModePreferencesManager(context, CannonOriginVariant.OSC_SFC)

/**
 * Isolated top-level app selector store. Holds ONLY which OSC variant selector was last active,
 * keeping all mode calculations, inputs, and history strictly isolated inside their mode stores.
 */
class SelectorPreferences(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("osc_selector_prefs", Context.MODE_PRIVATE)

    var activeVariant: CannonOriginVariant
        get() {
            val id = try {
                prefs.getString(KEY_ACTIVE_VARIANT, CannonOriginVariant.OSC_MK6.id)
            } catch (_: Exception) {
                CannonOriginVariant.OSC_MK6.id
            }
            return CannonOriginVariant.entries.find { it.id == id } ?: CannonOriginVariant.OSC_MK6
        }
        set(value) = prefs.edit().putString(KEY_ACTIVE_VARIANT, value.id).apply()

    companion object {
        private const val KEY_ACTIVE_VARIANT = "active_cannon_variant"
    }
}
