# DozeAlarm

A lightweight, battery-friendly native Android app (Kotlin + Jetpack Compose) that automatically sets a morning alarm when you accidentally fall asleep using your phone at night.

## How It Works

1. **Night Window**: You set an active window (default `11:00 PM – 4:00 AM`). Outside this window, screen-off events are ignored.
2. **Zero-Polling Inactivity Detection**: `NightMonitorService` listens only to OS `ACTION_SCREEN_OFF` and `ACTION_USER_PRESENT` broadcasts—no background polling, no wake locks, and no continuous sensor drain.
3. **Sleep Confirmation**: When your screen turns off inside the night window, `AlarmManager` schedules a single lightweight check after your configured delay (default `20 min`).
   - If you unlock your phone before then, the timer is immediately cancelled.
   - If your screen is still off, DozeAlarm logs your estimated sleep onset (the original screen-off time) and schedules an exact system alarm via `AlarmManager.setAlarmClock()`.
4. **Configurable Wake-Up Math**:
   - **Fixed Hours**: e.g. `7h 30m` from detected sleep onset.
   - **Sleep Cycles**: `3–6 × 90 min` cycles + configurable fall-asleep buffer (e.g. `15m`).
   - **Optional Latest Wake-Up Cap**: Never schedule the alarm later than a safety deadline (e.g. `9:00 AM`).
5. **Silent Confirmation & Easy Cancel**: Posts a silent notification showing the scheduled alarm time and detected sleep time, with a one-tap **Cancel Alarm** button.

## Project Structure

```text
app/src/main/java/com/dozealarm/
├── DozeAlarmApp.kt                  # Initializes notification channels
├── MainActivity.kt                  # Compose host & runtime permission flow
├── domain/
│   ├── AlarmSettings.kt             # Settings & runtime state models
│   └── SleepWindowCalculator.kt     # Pure Kotlin night-window & wake-time math
├── data/
│   └── SettingsRepository.kt        # Jetpack DataStore persistence
├── service/
│   └── NightMonitorService.kt       # Lightweight screen-off / unlock listener
├── alarm/
│   ├── AlarmScheduler.kt            # Exact AlarmManager scheduling
│   ├── InactivityCheckReceiver.kt   # Confirms sleep after inactivity delay
│   ├── AlarmTriggerReceiver.kt      # Starts ringing service when alarm fires
│   ├── AlarmRingService.kt          # Plays alarm audio (USAGE_ALARM) + vibration
│   ├── AlarmActionReceiver.kt       # Handles Cancel / Dismiss / Snooze actions
│   ├── BootReceiver.kt              # Restores monitoring & alarms after reboot
│   └── NotificationHelper.kt        # Notification channels & builders
└── ui/
    ├── DozeAlarmScreen.kt           # Single-screen night-themed Compose UI
    ├── AlarmRingActivity.kt         # Lock-screen full-screen alarm UI
    └── theme/Theme.kt               # Dark Material 3 color scheme
```

## Building & Running

- **Requirements**: Android Studio (Ladybug or newer) or JDK 17 + Android SDK 35.
- Open `the project root` in Android Studio, let Gradle sync, and click **Run** on an Android 8.0+ (API 26+) device or emulator.
- To run unit tests from the terminal once Gradle/JDK is installed:
  ```bash
  ./gradlew testDebugUnitTest
  ```
