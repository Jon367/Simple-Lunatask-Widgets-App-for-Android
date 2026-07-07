package com.jchoate.lunawidgets.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

private val Context.habitCheckDataStore by preferencesDataStore(name = "luna_widgets_habit_checks")

/**
 * Tracks which habits have been marked done "today" on this device.
 *
 * This is local-only: Lunatask's habit API is write-only (POST track-activity), there is no
 * endpoint to read back completion state, so this cache is the only source of truth for the
 * widget's checkmarks. It does not reflect completions made in the Lunatask app itself or on
 * another device. The stored date is compared against today's date on every read, so state
 * rolls over to "all unchecked" automatically at midnight without any scheduled job.
 */
class HabitCheckStore(private val context: Context) {

    private val KEY = stringPreferencesKey("checked_state")

    private fun parse(raw: String?): Set<String> {
        if (raw == null) return emptySet()
        return try {
            val obj = JSONObject(raw)
            if (obj.optString("date") != LocalDate.now().toString()) return emptySet()
            val arr = obj.optJSONArray("checked") ?: return emptySet()
            (0 until arr.length()).map { arr.getString(it) }.toSet()
        } catch (e: Exception) {
            emptySet()
        }
    }

    suspend fun checkedToday(): Set<String> = parse(context.habitCheckDataStore.data.first()[KEY])

    /**
     * Reads the current set and writes the updated one inside a single DataStore [edit]
     * transaction (rather than as two separate suspend calls) so two near-simultaneous taps --
     * e.g. two different habits, or the same habit from two widget instances -- can't race and
     * clobber each other's write.
     */
    suspend fun markChecked(habitId: String) {
        val today = LocalDate.now().toString()
        context.habitCheckDataStore.edit { prefs ->
            val updated = parse(prefs[KEY]) + habitId
            prefs[KEY] = JSONObject()
                .put("date", today)
                .put("checked", JSONArray(updated))
                .toString()
        }
    }
}
