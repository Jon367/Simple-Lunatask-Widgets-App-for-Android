package com.jchoate.lunawidgets.widget

import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.CalendarContract
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.GlanceTheme
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.jchoate.lunawidgets.data.CalendarEventItem
import com.jchoate.lunawidgets.data.CalendarRepository
import com.jchoate.lunawidgets.data.LunataskApi
import com.jchoate.lunawidgets.data.PrefsRepository
import com.jchoate.lunawidgets.data.TaskBlockItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

class DayTimelineWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val prefs = PrefsRepository(context)
        val token = prefs.accessToken()
        val selectedCalendarIds = prefs.selectedCalendarIds()

        val events = withContext(Dispatchers.IO) {
            CalendarRepository.fetchTodayEvents(context, selectedCalendarIds)
        }
        val tasks = if (!token.isNullOrBlank()) {
            withContext(Dispatchers.IO) {
                LunataskApi(token).fetchTasksScheduledOn(LocalDate.now())
            }
        } else {
            emptyList()
        }
        val hasCalendarPermission = CalendarRepository.hasPermission(context)
        val hasToken = !token.isNullOrBlank()

        provideContent {
            GlanceTheme {
                TimelineContent(events, tasks, hasToken, hasCalendarPermission)
            }
        }
    }
}

class DayTimelineWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = DayTimelineWidget()
}

class RefreshTimelineAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        DayTimelineWidget().updateAll(context)
    }
}

private fun openLunataskIntent(): Intent =
    Intent(Intent.ACTION_VIEW, Uri.parse("lunatask://")).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK
    }

private fun openLunataskTaskIntent(taskId: String): Intent =
    Intent(Intent.ACTION_VIEW, Uri.parse("lunatask://tasks/$taskId")).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK
    }

private fun openCalendarEventIntent(eventId: Long): Intent {
    val uri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, eventId)
    return Intent(Intent.ACTION_VIEW, uri).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK
    }
}

@Composable
private fun TimelineContent(
    events: List<CalendarEventItem>,
    tasks: List<TaskBlockItem>,
    hasToken: Boolean,
    hasCalendarPermission: Boolean
) {
    val timeFormatter = DateTimeFormatter.ofPattern("HH:mm")

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(GlanceTheme.colors.background)
            .padding(12.dp)
    ) {
        Row(
            modifier = GlanceModifier
                .fillMaxWidth()
                .clickable(actionStartActivity(openLunataskIntent())),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, MMM d")),
                style = TextStyle(fontWeight = FontWeight.Bold, fontSize = 16.sp, color = GlanceTheme.colors.onBackground),
                modifier = GlanceModifier.defaultWeight()
            )
            Text(
                text = "↻",
                style = TextStyle(fontSize = 16.sp, color = GlanceTheme.colors.onBackground),
                modifier = GlanceModifier.clickable(actionRunCallback<RefreshTimelineAction>())
            )
        }

        Spacer(modifier = GlanceModifier.height(8.dp))

        if (!hasCalendarPermission) {
            Text(
                "Grant calendar permission in the app to see events.",
                style = TextStyle(fontSize = 12.sp, color = GlanceTheme.colors.onBackground)
            )
        }
        if (!hasToken) {
            Text(
                "Add your Lunatask access token in the app to see scheduled tasks.",
                style = TextStyle(fontSize = 12.sp, color = GlanceTheme.colors.onBackground)
            )
        }

        LazyColumn(modifier = GlanceModifier.defaultWeight()) {
            if (events.isEmpty() && tasks.isEmpty() && hasCalendarPermission && hasToken) {
                item {
                    Text(
                        "Nothing scheduled today",
                        style = TextStyle(color = GlanceTheme.colors.onBackground)
                    )
                }
            }
            if (events.isNotEmpty()) {
                item { SectionHeader("Events") }
                items(items = events, itemId = { it.eventId }) { event ->
                    EventRow(event, timeFormatter)
                }
            }
            if (tasks.isNotEmpty()) {
                item { SectionHeader("Scheduled tasks") }
                items(items = tasks, itemId = { it.id.hashCode().toLong() }) { task ->
                    TaskRow(task)
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(label: String) {
    Text(
        text = label,
        style = TextStyle(fontWeight = FontWeight.Bold, fontSize = 12.sp, color = GlanceTheme.colors.onSurfaceVariant),
        modifier = GlanceModifier.padding(top = 8.dp, bottom = 4.dp)
    )
}

@Composable
private fun EventRow(event: CalendarEventItem, formatter: DateTimeFormatter) {
    val timeLabel = if (event.allDay) {
        "All day"
    } else {
        Instant.ofEpochMilli(event.startMillis).atZone(ZoneId.systemDefault()).format(formatter)
    }
    val opaqueColor = Color(0xFF000000.toInt() or event.color)

    Row(
        modifier = GlanceModifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .clickable(actionStartActivity(openCalendarEventIntent(event.eventId))),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(modifier = GlanceModifier.width(4.dp).height(20.dp).background(opaqueColor)) {}
        Spacer(modifier = GlanceModifier.width(8.dp))
        Text(
            text = timeLabel,
            modifier = GlanceModifier.width(46.dp),
            style = TextStyle(fontSize = 13.sp, color = GlanceTheme.colors.onBackground)
        )
        Text(
            text = event.title,
            modifier = GlanceModifier.defaultWeight(),
            style = TextStyle(fontSize = 13.sp, color = GlanceTheme.colors.onBackground),
            maxLines = 2
        )
    }
}

@Composable
private fun TaskRow(task: TaskBlockItem) {
    val duration = task.estimateMinutes?.let { "${it}m" } ?: "–"

    Row(
        modifier = GlanceModifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .clickable(actionStartActivity(openLunataskTaskIntent(task.id))),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(modifier = GlanceModifier.width(4.dp).height(20.dp).background(priorityColor(task.priority))) {}
        Spacer(modifier = GlanceModifier.width(8.dp))
        Text(
            text = "Task (${task.status})",
            modifier = GlanceModifier.defaultWeight(),
            style = TextStyle(fontSize = 13.sp, color = GlanceTheme.colors.onBackground)
        )
        Text(
            text = duration,
            style = TextStyle(fontSize = 13.sp, color = GlanceTheme.colors.onBackground)
        )
    }
}

/** Lunatask priority ranges -2 (lowest) to 2 (highest); map it to a red(urgent)-to-gray(low) scale. */
private fun priorityColor(priority: Int): Color = when (priority) {
    2 -> Color(0xFFE57373)   // highest -- red
    1 -> Color(0xFFFFB74D)   // high -- orange
    0 -> Color(0xFF90A4AE)   // normal -- blue-gray
    -1 -> Color(0xFF64B5F6)  // low -- light blue
    else -> Color(0xFF9E9E9E) // lowest -- gray
}
