package com.jchoate.lunawidgets.widget

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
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
import com.jchoate.lunawidgets.data.HabitCheckStore
import com.jchoate.lunawidgets.data.HabitConfig
import com.jchoate.lunawidgets.data.LunataskApi
import com.jchoate.lunawidgets.data.PrefsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate

private val HABIT_ID_KEY = ActionParameters.Key<String>("habit_id")

class HabitWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val prefs = PrefsRepository(context)
        val token = prefs.accessToken()
        val habits = prefs.habits()
        val checkedToday = HabitCheckStore(context).checkedToday()

        provideContent {
            GlanceTheme {
                HabitContent(
                    habits = habits,
                    checkedToday = checkedToday,
                    hasToken = !token.isNullOrBlank()
                )
            }
        }
    }
}

class HabitWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = HabitWidget()
}

class ToggleHabitAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        val habitId = parameters[HABIT_ID_KEY] ?: return
        val token = PrefsRepository(context).accessToken()
        if (token.isNullOrBlank()) return

        val success = withContext(Dispatchers.IO) {
            LunataskApi(token).trackHabit(habitId, LocalDate.now())
        }
        if (success) {
            HabitCheckStore(context).markChecked(habitId)
        }
        // updateAll (not update(glanceId)): habit-checked state is shared across every instance
        // of this widget, so a second instance on another home screen must refresh too --
        // otherwise it would keep showing the habit as unchecked and invite a duplicate POST.
        HabitWidget().updateAll(context)
    }
}

private fun openLunataskHabitsIntent(): Intent =
    Intent(Intent.ACTION_VIEW, Uri.parse("lunatask://habits")).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK
    }

@Composable
private fun HabitContent(
    habits: List<HabitConfig>,
    checkedToday: Set<String>,
    hasToken: Boolean
) {
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(GlanceTheme.colors.background)
            .padding(12.dp)
    ) {
        Row(
            modifier = GlanceModifier
                .fillMaxWidth()
                .clickable(actionStartActivity(openLunataskHabitsIntent())),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Today",
                style = TextStyle(fontWeight = FontWeight.Bold, fontSize = 16.sp, color = GlanceTheme.colors.onBackground),
                modifier = GlanceModifier.defaultWeight()
            )
        }

        Spacer(modifier = GlanceModifier.height(8.dp))

        if (!hasToken) {
            Text(
                "Add your Lunatask access token in the app.",
                style = TextStyle(fontSize = 12.sp, color = GlanceTheme.colors.onBackground)
            )
        } else if (habits.isEmpty()) {
            Text(
                "Add habits (name + UUID) in the app to track them here.",
                style = TextStyle(fontSize = 12.sp, color = GlanceTheme.colors.onBackground)
            )
        } else {
            LazyColumn(modifier = GlanceModifier.defaultWeight()) {
                items(items = habits, itemId = { it.id.hashCode().toLong() }) { habit ->
                    HabitRow(habit, checked = checkedToday.contains(habit.id))
                }
            }
        }
    }
}

@Composable
private fun HabitRow(habit: HabitConfig, checked: Boolean) {
    val rowModifier = if (checked) {
        GlanceModifier.fillMaxWidth().padding(vertical = 6.dp)
    } else {
        GlanceModifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .clickable(actionRunCallback<ToggleHabitAction>(actionParametersOf(HABIT_ID_KEY to habit.id)))
    }

    Row(modifier = rowModifier, verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = GlanceModifier
                .width(20.dp)
                .height(20.dp)
                .background(if (checked) GlanceTheme.colors.primary else GlanceTheme.colors.surfaceVariant)
        ) {}
        Spacer(modifier = GlanceModifier.width(10.dp))
        Text(
            text = habit.name,
            style = TextStyle(fontSize = 14.sp, color = GlanceTheme.colors.onBackground),
            modifier = GlanceModifier.defaultWeight()
        )
        if (checked) {
            Text(
                "✓",
                style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Bold, color = GlanceTheme.colors.onBackground)
            )
        }
    }
}
