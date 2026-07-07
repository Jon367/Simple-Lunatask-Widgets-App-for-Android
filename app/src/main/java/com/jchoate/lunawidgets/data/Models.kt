package com.jchoate.lunawidgets.data

/** A single configured habit: its Lunatask UUID plus a human-readable name the user typed in once. */
data class HabitConfig(val id: String, val name: String)

data class CalendarInfo(val id: Long, val displayName: String, val accountName: String)

data class CalendarEventItem(
    val eventId: Long,
    val calendarId: Long,
    val title: String,
    val startMillis: Long,
    val endMillis: Long,
    val allDay: Boolean,
    val color: Int
)

/**
 * A Lunatask task scheduled for today. Title/notes are never available here -- Lunatask's
 * end-to-end encryption means the API only ever returns metadata (id, status, priority, estimate).
 */
data class TaskBlockItem(
    val id: String,
    val estimateMinutes: Int?,
    val priority: Int,
    val status: String
)
