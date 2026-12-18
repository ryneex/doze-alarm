# DozeAlarm

A lightweight (~1.2 MB release APK), offline-first native Android app (Kotlin + Jetpack Compose) that automatically sets a morning alarm when you accidentally fall asleep using your phone at night.

## Features

- **Night Window**: Active only during your configured night window (default `11:00 PM – 4:00 AM`) with a live 24-hour timeline bar.
- **Screen-Off Sleep Detection**: Listens strictly to OS screen-off and unlock broadcasts—no background polling, no wake locks. Confirms sleep after your delay (default `10 min`) and backdates sleep onset to when the screen turned off. Peeking at the lock screen to check the time never resets the timer.
- **Watching Videos (Screen-On Detection)**: Handles video apps that keep the screen awake:
  - **Touch Only *(default)***: Uses a minimal, privacy-safe Accessibility Service (`canRetrieveWindowContent="false"`) with a `1×1` invisible pass-through overlay (`FLAG_WATCH_OUTSIDE_TOUCH`) to reset the timer on any tap, 2x hold, or scroll (default `20 min`).
  - **Touch + Motion**: Combines touches with an orientation-independent gravity-filtered accelerometer check that works at any hand/chest angle and ignores gentle breathing.
  - **30-Second "Still Awake?" Grace Check**, **Auto-Pause Video** (`AudioFocus`), and **Auto-Lock Screen** (`GLOBAL_ACTION_LOCK_SCREEN`).
- **3-Minute "Back Awake?" Prompt**: If an alarm is already scheduled, brief checks (< 3 min) stay untouched; staying actively unlocked for 3+ minutes pops a banner to **Reset**, **Extend +30m**, or **Keep** the alarm.
- **Configurable Wake-Up Math**: Toggle between **Fixed Hours** (e.g. `7h 30m`) and **Sleep Cycles** (`3–6 × 90 min` + fall-asleep buffer), plus an optional **Latest Wake-Up Cap**.
- **Live Status & Countdown**: Shown in-app, in the notification shade, and on the lock screen with a live ticking countdown and **Reset Timer** / **Cancel Alarm** actions.
- **Alarm Sound & Theme**: Custom ringtone picker, smooth 20s gentle fade-in, vibration toggle, `5m / 10m / 15m` snooze, **Test Alarm (5s)**, and **Auto / Dark / Light** themes.

## Project Structure

```text
app/src/main/java/com/dozealarm/
├── DozeAlarmApp.kt                  # Initializes notification channels
├── MainActivity.kt                  # Compose host, permissions, & ringtone picker
├── domain/
│   ├── AlarmSettings.kt             # Settings & runtime state models
│   ├── MonitorStatus.kt             # Live monitor state holder
│   ├── MotionFilter.kt              # Orientation-agnostic gravity filter
│   └── SleepWindowCalculator.kt     # Pure Kotlin night-window & wake-time math
├── data/
│   └── SettingsRepository.kt        # Jetpack DataStore persistence
├── service/
│   ├── NightMonitorService.kt       # Coordinates screen-off & screen-on detection
│   ├── DozeAccessibilityService.kt  # Privacy-safe touch detector & screen locker
│   └── MotionMonitor.kt             # Low-power accelerometer wrapper
├── alarm/
│   ├── AlarmScheduler.kt            # Exact AlarmManager scheduling
│   ├── InactivityCheckReceiver.kt   # Confirms screen-off sleep after delay
│   ├── AlarmTriggerReceiver.kt      # Starts ringing service when alarm fires
│   ├── AlarmRingService.kt          # Plays alarm audio (USAGE_ALARM) + fade-in
│   ├── AlarmActionReceiver.kt       # Handles Reset / Extend / Cancel / Snooze / Dismiss
│   ├── MediaPauser.kt               # Pauses active video playback via AudioFocus
│   ├── BootReceiver.kt              # Restores monitoring & alarms after reboot
│   └── NotificationHelper.kt        # Notification channels & builders
└── ui/
    ├── DozeAlarmScreen.kt           # Single-screen Compose dashboard
    ├── AlarmRingActivity.kt         # Lock-screen full-screen alarm UI
    └── theme/Theme.kt               # Material 3 Dark & Light color schemes
```

## Building & Running

- **Requirements**: Android Studio (Ladybug or newer) or JDK 17 + Android SDK 35.
- Open the project root in Android Studio or build from the terminal:
  ```bash
  ./gradlew testDebugUnitTest
  ./gradlew assembleRelease
  ```
- Install the release APK via ADB:
  ```bash
  adb install -r app/build/outputs/apk/release/app-release.apk
  ```
