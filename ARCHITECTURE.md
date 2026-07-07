# Architecture

A single Android module (`app/`), Kotlin, no multi-module split -- this is intentionally a small project. The code is organized into three packages under `com.jchoate.lunawidgets`.

## `data/` -- everything that reads or writes state

- **`LunataskApi.kt`** -- a thin OkHttp wrapper around the public [Lunatask API](https://lunatask.app/api/overview): `ping()` to validate a token, `fetchTasksScheduledOn(date)` to pull today's tasks, and `trackHabit(habitId, date)` to POST a habit completion. Every call isolates its own failures (a bad token, a network error, or one malformed record in a list) so one failure degrades gracefully to an empty result instead of crashing a widget. `fetchTasksScheduledOn` treats a task as "today" if either its `scheduled_on` date matches, or its `status` is `next`/`started` -- the latter is how Lunatask's own UI actually represents "move this to today" (confirmed by inspecting real API responses; `scheduled_on` was null even on tasks the user had just moved to today).
- **`CalendarRepository.kt`** -- reads today's events directly from Android's `CalendarContract` (`Instances` for events in the day's time range, `Calendars` for the list of calendars to show in settings). This has zero dependency on Lunatask: Lunatask's own Android app also just reads/writes this same system calendar (it bundles `expo-calendar` and requests `READ_CALENDAR`/`WRITE_CALENDAR`), rather than exposing calendar data through its own API.
- **`PrefsRepository.kt`** -- Jetpack DataStore-backed storage for the access token, the manually-configured habit list (`id` + display `name`, since Lunatask's habit API can't list habits), and the set of calendar IDs the user has chosen to show (null = show all, until the user customizes it in settings).
- **`HabitCheckStore.kt`** -- a separate local-only DataStore that tracks which habits have been marked done "today" on this device. This is the only source of truth for the habit widget's checkmarks, because Lunatask's habit endpoint is POST-only (no read-back of completion history exists at all). The read-modify-write on toggle happens inside a single DataStore `edit {}` transaction so two near-simultaneous taps can't race and drop one.
- **`Models.kt`** -- plain data classes shared across the above (`HabitConfig`, `CalendarInfo`, `CalendarEventItem`, `TaskBlockItem`).

## `widget/` -- the two home-screen widgets, built with Jetpack Glance

- **`DayTimelineWidget.kt`** -- fetches today's calendar events and scheduled tasks in `provideGlance`, then renders them as two sections in a `LazyColumn`: real events (title, 24-hour start time, calendar color) and task blocks (priority-colored, duration-only, since task names/times aren't available -- see the README). Tapping an event opens Android's Calendar app to that exact event via a `content://` intent; tapping a task opens `lunatask://tasks/<id>` (a real deep link into the Lunatask app, confirmed by inspecting its installed APK's manifest and testing it live); tapping the header opens bare `lunatask://`. A small refresh glyph re-runs the fetch on demand.
- **`HabitWidget.kt`** -- renders the configured habit list with a checkbox per habit. Tapping an unchecked habit POSTs a track-activity call and, on success, marks it checked in `HabitCheckStore`; once checked, the row becomes non-interactive for the rest of the day (there's no "untrack" endpoint to reverse it). The header opens `lunatask://habits` directly.
- Both widgets use `updateAll()` (not per-instance `update()`) after any state change, since the underlying data (habit-checked state, tokens, calendar selection) is shared across every placed instance of a given widget.

## `work/RefreshWorker.kt`

A `CoroutineWorker` scheduled as unique periodic work (30 minutes, the practical floor for `WorkManager` periodic jobs) from `LunaWidgetsApp.onCreate()`. It just calls `updateAll()` on both widgets. The `AppWidgetProviderInfo` XML files (`res/xml/day_timeline_widget_info.xml`, `habit_widget_info.xml`) intentionally set `updatePeriodMillis="0"` so there's exactly one refresh scheduler, not two racing ones.

## `MainActivity.kt`

The only screen in the app: a single Compose settings form for the access token (with a "Test connection" button that calls `ping()`), the calendar-permission request, the per-calendar checkboxes (populated from `CalendarRepository.listCalendars`), and the habit list editor (add/remove name+UUID pairs). "Save" persists everything to `PrefsRepository` and immediately calls `updateAll()` on both widgets so changes show up without waiting for the next periodic refresh.

## Known constraints (by design, not oversights)

- No calendar/events API exists on Lunatask's side at all -- confirmed against the public API docs and independently against the `lune` community CLI/MCP tool, which hits the same API and has the same gap.
- Task and habit names are never retrievable -- Lunatask end-to-end encrypts all free text, and the API explicitly only returns metadata.
- Habit "checked" state is local-only and per-device; it does not sync from Lunatask's servers (there is no read endpoint) or from the Lunatask app itself.
- Tasks have no start-time field in Lunatask's schema, only a duration (`estimate`) and a date-or-status signal for "today."
