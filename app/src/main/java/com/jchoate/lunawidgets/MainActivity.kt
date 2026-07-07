package com.jchoate.lunawidgets

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.jchoate.lunawidgets.data.CalendarInfo
import com.jchoate.lunawidgets.data.CalendarRepository
import com.jchoate.lunawidgets.data.HabitConfig
import com.jchoate.lunawidgets.data.LunataskApi
import androidx.glance.appwidget.updateAll
import com.jchoate.lunawidgets.data.PrefsRepository
import com.jchoate.lunawidgets.widget.DayTimelineWidget
import com.jchoate.lunawidgets.widget.HabitWidget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {

    private lateinit var prefs: PrefsRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = PrefsRepository(applicationContext)

        setContent {
            MaterialTheme {
                SettingsScreen(prefs = prefs)
            }
        }
    }
}

private enum class ConnectionState { UNKNOWN, CHECKING, OK, FAILED }

@Composable
private fun SettingsScreen(prefs: PrefsRepository) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()

    var token by remember { mutableStateOf("") }
    var habits by remember { mutableStateOf(listOf<HabitConfig>()) }
    var newHabitName by remember { mutableStateOf("") }
    var newHabitId by remember { mutableStateOf("") }
    var connectionState by remember { mutableStateOf(ConnectionState.UNKNOWN) }
    var saveMessage by remember { mutableStateOf<String?>(null) }

    var hasCalendarPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var calendars by remember { mutableStateOf(listOf<CalendarInfo>()) }
    var selectedCalendarIds by remember { mutableStateOf(setOf<Long>()) }

    val permissionLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> hasCalendarPermission = granted }

    LaunchedEffect(Unit) {
        token = prefs.accessToken() ?: ""
        habits = prefs.habits()
    }

    // Reloads whenever permission is (newly) granted, so the list populates right after the
    // user taps "Grant calendar permission" without needing to reopen the screen.
    LaunchedEffect(hasCalendarPermission) {
        if (hasCalendarPermission) {
            val loaded = withContext(Dispatchers.IO) { CalendarRepository.listCalendars(context) }
            calendars = loaded
            // No saved selection yet means "show all" -- default every checkbox to checked.
            selectedCalendarIds = prefs.selectedCalendarIds() ?: loaded.map { it.id }.toSet()
        }
    }

    fun persistAndRefreshWidgets() {
        scope.launch {
            prefs.setAccessToken(token)
            prefs.setHabits(habits)
            if (hasCalendarPermission) {
                prefs.setSelectedCalendarIds(selectedCalendarIds)
            }
            DayTimelineWidget().updateAll(context)
            HabitWidget().updateAll(context)
            saveMessage = "Saved"
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("Luna Widgets Setup", style = MaterialTheme.typography.headlineSmall)

        Text(
            "Generate an access token in the Lunatask app under Settings → Access tokens, " +
                "then paste it below.",
            style = MaterialTheme.typography.bodyMedium
        )

        OutlinedTextField(
            value = token,
            onValueChange = { token = it; connectionState = ConnectionState.UNKNOWN },
            label = { Text("Access token") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth()
        )

        Row(verticalAlignment = Alignment.CenterVertically) {
            Button(onClick = {
                connectionState = ConnectionState.CHECKING
                scope.launch {
                    val ok = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        LunataskApi(token.trim()).ping()
                    }
                    connectionState = if (ok) ConnectionState.OK else ConnectionState.FAILED
                }
            }) {
                Text("Test connection")
            }
            Spacer(Modifier.width(12.dp))
            when (connectionState) {
                ConnectionState.CHECKING -> CircularProgressIndicator(modifier = Modifier.size(20.dp))
                ConnectionState.OK -> Text("✓ Connected", color = MaterialTheme.colorScheme.primary)
                ConnectionState.FAILED -> Text("✗ Couldn't connect", color = MaterialTheme.colorScheme.error)
                ConnectionState.UNKNOWN -> {}
            }
        }

        HorizontalDivider()

        Text("Calendar events", style = MaterialTheme.typography.titleMedium)
        Text(
            "The day widget reads today's events from your phone's calendar app (the one your " +
                "Google/Outlook account syncs into) -- the same source Lunatask itself reads from.",
            style = MaterialTheme.typography.bodySmall
        )
        if (hasCalendarPermission) {
            Text("✓ Calendar permission granted", color = MaterialTheme.colorScheme.primary)
        } else {
            Button(onClick = { permissionLauncher.launch(Manifest.permission.READ_CALENDAR) }) {
                Text("Grant calendar permission")
            }
        }

        if (hasCalendarPermission && calendars.isNotEmpty()) {
            Text(
                "Choose which calendars to show (mirrors the picker in Lunatask's own settings, " +
                    "since that preference lives inside Lunatask and isn't readable from outside it):",
                style = MaterialTheme.typography.bodySmall
            )
            calendars.forEach { cal ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = selectedCalendarIds.contains(cal.id),
                        onCheckedChange = { checked ->
                            selectedCalendarIds = if (checked) {
                                selectedCalendarIds + cal.id
                            } else {
                                selectedCalendarIds - cal.id
                            }
                        }
                    )
                    Column {
                        Text(cal.displayName, style = MaterialTheme.typography.bodyLarge)
                        Text(cal.accountName, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }

        HorizontalDivider()

        Text("Habits", style = MaterialTheme.typography.titleMedium)
        Text(
            "Lunatask's API can't list your habits or their names (write-only tracking, no " +
                "read-back). Copy each habit's ID from the Lunatask app and give it a label here.",
            style = MaterialTheme.typography.bodySmall
        )

        habits.forEachIndexed { index, habit ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(habit.name, style = MaterialTheme.typography.bodyLarge)
                    Text(habit.id, style = MaterialTheme.typography.labelSmall)
                }
                IconButton(onClick = {
                    habits = habits.toMutableList().also { it.removeAt(index) }
                }) {
                    Icon(Icons.Default.Delete, contentDescription = "Remove habit")
                }
            }
        }

        OutlinedTextField(
            value = newHabitName,
            onValueChange = { newHabitName = it },
            label = { Text("Habit name") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = newHabitId,
            onValueChange = { newHabitId = it },
            label = { Text("Habit UUID") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
            modifier = Modifier.fillMaxWidth()
        )
        Button(
            onClick = {
                if (newHabitName.isNotBlank() && newHabitId.isNotBlank()) {
                    habits = habits + HabitConfig(id = newHabitId.trim(), name = newHabitName.trim())
                    newHabitName = ""
                    newHabitId = ""
                }
            },
            modifier = Modifier.align(Alignment.End)
        ) {
            Text("Add habit")
        }

        HorizontalDivider()

        Button(onClick = { persistAndRefreshWidgets() }, modifier = Modifier.fillMaxWidth()) {
            Text("Save")
        }
        saveMessage?.let {
            Text(it, color = MaterialTheme.colorScheme.primary)
        }
    }
}
