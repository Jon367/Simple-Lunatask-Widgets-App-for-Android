# Simple Lunatask Widgets App for Android

> **Disclaimer:** This app was coded using [Claude](https://claude.com/claude-code) (Anthropic's AI coding assistant), working from a human's requirements, live on-device testing, and iteration.

**[⬇ Download the latest release (SLWA v1 APK)](https://github.com/Jon367/Simple-Lunatask-Widgets-App-for-Android/releases/tag/v1)** -- a signed, universal APK (works on arm64-v8a, armeabi-v7a, x86, and x86_64 devices). It isn't on the Play Store, so sideload it directly.

## Vision

Lunatask doesn't have an official Android widget, and the community workaround documented in [Lunatask's Tasker integration guide](https://lunatask.app/docs/features/integrations/community-tools#tasker) requires installing and configuring the separate Tasker app plus its HTTP Request plugin just to track a habit or glance at your day. This project is a lighter, purpose-built alternative: two native home-screen widgets that talk to Lunatask (and your phone's calendar) directly, with no intermediary automation app required. One widget shows a single day's calendar events and scheduled tasks in one glanceable list; the other is a one-tap habit tracker for the day.

## How it works

The day-view widget doesn't get calendar events from Lunatask at all -- Lunatask has no calendar/events API. Instead it reads the phone's own system Calendar Provider (`CalendarContract`), the same calendar store that Google/Outlook/etc. sync into and that Lunatask's own app reads from for its "imported calendar events." Habit tracking uses Lunatask's habits API, which is intentionally simple: a single write-only endpoint (`POST /v1/habits/<id>/track`) that records a completion for a given date, with no endpoint to list habits or read back past completions. Because of that, habits are configured once by hand (name + UUID copied from the Lunatask app) and "checked today" state is cached locally on the device.

For scheduled tasks, duration comes from Lunatask's `estimate` field (in minutes) on each task. There is no field anywhere in the Lunatask task schema for a task's start time -- scheduling in Lunatask is either a bare date (`scheduled_on`, no time-of-day) or a status transition (moving a task to "next"/"started", which is what the app's own UI treats as "today"). The widget uses both signals to decide which tasks count as scheduled for today, but neither one carries a clock time.

> [!IMPORTANT]
> Task **names** and task **start times** are never available through this app, and this isn't a bug -- Lunatask end-to-end encrypts all free text (task/habit/note names), so its API can only ever return metadata (IDs, status, priority, estimate, timestamps), never the text itself. And since the task schema has no start-time field at all, scheduled tasks render as generic, priority-colored, duration-only blocks rather than named, timed entries the way real calendar events do.

## Development

Issues and feature requests are welcome. Pull requests are welcome too, as long as they come with an adequate description of what changed and why. For a full walkthrough of how the app is put together -- the widget/data-layer split, the Glance widgets, the local habit-check cache, and so on -- see [ARCHITECTURE.md](ARCHITECTURE.md).
