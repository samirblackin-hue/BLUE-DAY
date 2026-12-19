# BLUE DAY — Android planner

A native Kotlin + Jetpack Compose personal planner starter project. It includes a monthly calendar, daily task list, notes, progress view, settings, Room persistence, Preferences DataStore, and Android task reminder notifications.

## Open and run

1. Install Android Studio (current stable) and Android SDK Platform 36.
2. Open this `BLUE-DAY` folder in Android Studio.
3. Let Android Studio install/sync the Gradle plugins and dependencies. JDK 17 is required.
4. Connect an Android phone with USB debugging enabled, or start an emulator.
5. Press **Run**. The app id is `com.blueday.planner`.

## Reminder behavior

- Android 13+ notification permission is requested at launch.
- Android 12+ exact-alarm access is not assumed. If it is unavailable, reminders use an inexact idle-compatible alarm.
- Reboot, time and timezone receivers reload upcoming reminders from Room.
- Android can delay alarms due to battery and system policies; exact delivery is not guaranteed.

## Project structure

- `data/PlannerData.kt` — Room entities, DAO, database, DataStore keys.
- `reminders/ReminderManager.kt` — channels, alarm scheduling, notification actions, rescheduling.
- `MainActivity.kt` — Compose screens, theme, ViewModel and interactions.

## Notes / next engineering steps

This is a first complete source implementation, not a store-release build. Before production release, add automated tests, proper recurrence materialization (the rule is currently saved with the task), category editing UI, migration tests, accessibility review, and verify notification behavior on target devices. The app source has not been compiled in this environment because Android SDK and Gradle are not installed here.
