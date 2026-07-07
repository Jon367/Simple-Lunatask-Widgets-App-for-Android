package com.jchoate.lunawidgets.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.dataStore by preferencesDataStore(name = "luna_widgets_prefs")

/** Holds the user's Lunatask access token and the manually-configured habit list. */
class PrefsRepository(private val context: Context) {

    private object Keys {
        val ACCESS_TOKEN = stringPreferencesKey("access_token")
        val HABITS_JSON = stringPreferencesKey("habits_json")
        val SELECTED_CALENDAR_IDS_JSON = stringPreferencesKey("selected_calendar_ids_json")
    }

    val accessTokenFlow: Flow<String?> =
        context.dataStore.data.map { it[Keys.ACCESS_TOKEN] }

    val habitsFlow: Flow<List<HabitConfig>> =
        context.dataStore.data.map { prefs -> parseHabits(prefs[Keys.HABITS_JSON]) }

    /** Null means "no selection made yet" -- callers should treat that as "show all calendars". */
    val selectedCalendarIdsFlow: Flow<Set<Long>?> =
        context.dataStore.data.map { prefs -> parseCalendarIds(prefs[Keys.SELECTED_CALENDAR_IDS_JSON]) }

    suspend fun accessToken(): String? = accessTokenFlow.first()

    suspend fun habits(): List<HabitConfig> = habitsFlow.first()

    suspend fun selectedCalendarIds(): Set<Long>? = selectedCalendarIdsFlow.first()

    suspend fun setAccessToken(token: String) {
        context.dataStore.edit { it[Keys.ACCESS_TOKEN] = token.trim() }
    }

    suspend fun setHabits(habits: List<HabitConfig>) {
        val arr = JSONArray()
        habits.forEach { h ->
            arr.put(JSONObject().put("id", h.id).put("name", h.name))
        }
        context.dataStore.edit { it[Keys.HABITS_JSON] = arr.toString() }
    }

    suspend fun setSelectedCalendarIds(ids: Set<Long>) {
        context.dataStore.edit { it[Keys.SELECTED_CALENDAR_IDS_JSON] = JSONArray(ids).toString() }
    }

    private fun parseCalendarIds(json: String?): Set<Long>? {
        if (json.isNullOrBlank()) return null
        return try {
            val arr = JSONArray(json)
            (0 until arr.length()).map { arr.getLong(it) }.toSet()
        } catch (e: Exception) {
            null
        }
    }

    private fun parseHabits(json: String?): List<HabitConfig> {
        if (json.isNullOrBlank()) return emptyList()
        return try {
            val arr = JSONArray(json)
            (0 until arr.length()).map { i ->
                val obj = arr.getJSONObject(i)
                HabitConfig(id = obj.getString("id"), name = obj.getString("name"))
            }
        } catch (e: Exception) {
            emptyList()
        }
    }
}
