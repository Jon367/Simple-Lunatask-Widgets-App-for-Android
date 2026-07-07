package com.jchoate.lunawidgets.data

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.time.LocalDate
import java.util.concurrent.TimeUnit

/**
 * Thin client for the public Lunatask API (https://lunatask.app/api/overview).
 *
 * Important limitation baked into the API itself: task/habit/note names and other free text are
 * end-to-end encrypted and are never returned here, regardless of client. Only metadata (ids,
 * status, timestamps, priority, estimate) comes back for tasks, and the habit-tracking endpoint
 * is write-only (no way to list habits or read back completion history).
 */
class LunataskApi(private val accessToken: String) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    private fun requestBuilder(path: String): Request.Builder =
        Request.Builder()
            .url("https://api.lunatask.app/v1$path")
            .header("Authorization", "bearer $accessToken")

    /** Verifies the access token by calling GET /v1/ping. */
    fun ping(): Boolean {
        return try {
            client.newCall(requestBuilder("/ping").build()).execute().use { it.isSuccessful }
        } catch (e: Exception) {
            false
        }
    }

    /**
     * Returns "today's" tasks: those explicitly scheduled_on [date], plus anything Lunatask's own
     * UI treats as actionable today -- status "next" or "started" (the "now" bucket in the app).
     * In practice, moving a task to today in Lunatask usually transitions its status rather than
     * setting scheduled_on (confirmed by inspecting real API responses -- scheduled_on was null on
     * every task, while the two tasks just moved to today both had status "next" with
     * previous_status "later"), so scheduled_on alone misses most of what users mean by "today."
     */
    fun fetchTasksScheduledOn(date: LocalDate): List<TaskBlockItem> {
        return try {
            client.newCall(requestBuilder("/tasks").build()).execute().use { resp ->
                if (!resp.isSuccessful) return emptyList()
                val body = resp.body?.string() ?: return emptyList()
                val tasksArr = JSONObject(body).optJSONArray("tasks") ?: return emptyList()
                val dateStr = date.toString()
                val result = mutableListOf<TaskBlockItem>()
                for (i in 0 until tasksArr.length()) {
                    // Isolate each record: one malformed task shouldn't drop the rest of the day.
                    try {
                        val obj = tasksArr.getJSONObject(i)
                        val status = obj.optString("status")
                        val scheduledToday = !obj.isNull("scheduled_on") && obj.optString("scheduled_on") == dateStr
                        val actionableNow = status == "next" || status == "started"
                        if (!scheduledToday && !actionableNow) continue
                        if (status == "completed") continue
                        result += TaskBlockItem(
                            id = obj.getString("id"),
                            estimateMinutes = if (obj.isNull("estimate")) null else obj.optInt("estimate"),
                            priority = obj.optInt("priority", 0),
                            status = status
                        )
                    } catch (e: Exception) {
                        // skip this record only
                    }
                }
                result
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    /** POSTs a habit completion for [date]. Returns true on success. There is no way to undo this via the API. */
    fun trackHabit(habitId: String, date: LocalDate): Boolean {
        return try {
            val json = JSONObject().put("performed_on", date.toString())
            val body = json.toString().toRequestBody("application/json".toMediaType())
            val req = requestBuilder("/habits/$habitId/track").post(body).build()
            client.newCall(req).execute().use { it.isSuccessful }
        } catch (e: Exception) {
            false
        }
    }
}
