package com.jchoate.lunawidgets.data

import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import java.time.LocalDate
import java.time.ZoneId

/**
 * Reads today's events straight from the Android system Calendar Provider.
 *
 * Lunatask has no Calendar/Events API of its own -- its app bundles `expo-calendar` and requests
 * READ_CALENDAR/WRITE_CALENDAR, meaning the "imported calendar events" it shows are actually the
 * same system calendar (synced by the Google Calendar / Outlook / etc. accounts on this phone).
 * Reading it directly here gives real titles and times with no dependency on Lunatask at all.
 */
object CalendarRepository {

    fun hasPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, android.Manifest.permission.READ_CALENDAR) ==
            PackageManager.PERMISSION_GRANTED

    /** Lists every system calendar (the same set Lunatask's own "which calendars to show" picker draws from). */
    fun listCalendars(context: Context): List<CalendarInfo> {
        if (!hasPermission(context)) return emptyList()

        val projection = arrayOf(
            CalendarContract.Calendars._ID,
            CalendarContract.Calendars.CALENDAR_DISPLAY_NAME,
            CalendarContract.Calendars.ACCOUNT_NAME
        )
        val results = mutableListOf<CalendarInfo>()
        context.contentResolver.query(
            CalendarContract.Calendars.CONTENT_URI,
            projection,
            null,
            null,
            "${CalendarContract.Calendars.ACCOUNT_NAME} ASC"
        )?.use { cursor ->
            val idxId = cursor.getColumnIndex(CalendarContract.Calendars._ID)
            val idxName = cursor.getColumnIndex(CalendarContract.Calendars.CALENDAR_DISPLAY_NAME)
            val idxAccount = cursor.getColumnIndex(CalendarContract.Calendars.ACCOUNT_NAME)
            if (idxId < 0) return@use
            while (cursor.moveToNext()) {
                results += CalendarInfo(
                    id = cursor.getLong(idxId),
                    displayName = if (idxName >= 0) cursor.getString(idxName) ?: "(unnamed)" else "(unnamed)",
                    accountName = if (idxAccount >= 0) cursor.getString(idxAccount) ?: "" else ""
                )
            }
        }
        return results
    }

    /** [selectedCalendarIds] of null or empty means "no restriction configured yet" -- show every calendar. */
    fun fetchTodayEvents(context: Context, selectedCalendarIds: Set<Long>? = null): List<CalendarEventItem> {
        if (!hasPermission(context)) return emptyList()

        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val startMillis = today.atStartOfDay(zone).toInstant().toEpochMilli()
        val endMillis = today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()

        val uriBuilder = CalendarContract.Instances.CONTENT_URI.buildUpon()
        ContentUris.appendId(uriBuilder, startMillis)
        ContentUris.appendId(uriBuilder, endMillis)

        val projection = arrayOf(
            CalendarContract.Instances.EVENT_ID,
            CalendarContract.Instances.CALENDAR_ID,
            CalendarContract.Instances.TITLE,
            CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.END,
            CalendarContract.Instances.ALL_DAY,
            CalendarContract.Instances.DISPLAY_COLOR
        )

        val results = mutableListOf<CalendarEventItem>()
        context.contentResolver.query(
            uriBuilder.build(),
            projection,
            null,
            null,
            "${CalendarContract.Instances.BEGIN} ASC"
        )?.use { cursor ->
            val idxId = cursor.getColumnIndex(CalendarContract.Instances.EVENT_ID)
            val idxCal = cursor.getColumnIndex(CalendarContract.Instances.CALENDAR_ID)
            val idxTitle = cursor.getColumnIndex(CalendarContract.Instances.TITLE)
            val idxBegin = cursor.getColumnIndex(CalendarContract.Instances.BEGIN)
            val idxEnd = cursor.getColumnIndex(CalendarContract.Instances.END)
            val idxAllDay = cursor.getColumnIndex(CalendarContract.Instances.ALL_DAY)
            val idxColor = cursor.getColumnIndex(CalendarContract.Instances.DISPLAY_COLOR)

            // BEGIN/END/EVENT_ID are load-bearing; skip a row instead of crashing the whole
            // widget if a provider ever omits one of the requested projection columns.
            if (idxId < 0 || idxBegin < 0 || idxEnd < 0) return@use

            while (cursor.moveToNext()) {
                results += CalendarEventItem(
                    eventId = cursor.getLong(idxId),
                    calendarId = if (idxCal >= 0) cursor.getLong(idxCal) else -1L,
                    title = if (idxTitle >= 0) cursor.getString(idxTitle) ?: "(untitled)" else "(untitled)",
                    startMillis = cursor.getLong(idxBegin),
                    endMillis = cursor.getLong(idxEnd),
                    allDay = if (idxAllDay >= 0) cursor.getInt(idxAllDay) != 0 else false,
                    color = if (idxColor >= 0) cursor.getInt(idxColor) else 0xFF3388FF.toInt()
                )
            }
        }
        return if (selectedCalendarIds.isNullOrEmpty()) {
            results
        } else {
            results.filter { it.calendarId in selectedCalendarIds }
        }
    }
}
