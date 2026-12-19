# DozeAlarm

**A tiny (under 2 MB), 100% offline Android app that automatically sets your morning alarm when you accidentally fall asleep using your phone at night.**

![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-2.0-7F52FF?logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4)
![Offline Only](https://img.shields.io/badge/Internet%20Permission-None-10B981)
![License: MIT](https://img.shields.io/badge/License-MIT-F59E0B)

---

## Screenshots

<p align="center">
  <img src="docs/screenshots/home-light.png" alt="DozeAlarm home screen, light mode" width="200" />
  &nbsp;
  <img src="docs/screenshots/home-dark.png" alt="DozeAlarm home screen, dark mode" width="200" />
  &nbsp;
  <img src="docs/screenshots/settings-dark.png" alt="Watching videos and alarm sound settings" width="200" />
  &nbsp;
  <img src="docs/screenshots/alarm-dark.png" alt="Alarm screen with swipe to dismiss or snooze" width="200" />
</p>

---

### Why DozeAlarm?
Most alarm apps require you to manually set an alarm *before* bed. If you accidentally doze off scrolling or watching videos at 2 AM, you either oversleep or wake up to a dead battery with videos still playing all night.

**DozeAlarm** quietly watches your night window with **zero internet permission, zero analytics, and zero background polling**:
- Detects sleep when your screen turns off **or** even while a video app keeps your screen awake.
- Automatically pauses playback, locks your screen, and schedules an exact morning alarm based on when you actually fell asleep.

---

## Features

- **Night Window & 24h Timeline**: Active only during your chosen hours (default `11:00 PM – 4:00 AM`) with a live 24-hour visual timeline.
- **Screen-Off Sleep Detection**: Listens strictly to OS screen-off and unlock events. Confirms sleep after your delay (default `10m`) and backdates sleep onset to when the screen turned off. Peeking at the lock screen to check the time never resets the timer.
- **Watching Videos (Screen-On Detection)**: Handles video apps (shorts, drama apps, YouTube, etc.) that hold `FLAG_KEEP_SCREEN_ON`:
  - **Touch Only *(default)***: Privacy-safe Accessibility Service (`canRetrieveWindowContent="false"`) with a `1×1` invisible pass-through overlay (`FLAG_WATCH_OUTSIDE_TOUCH`) that resets the timer on any tap, 2x hold, or scroll (default `20m`).
  - **Touch + Motion**: Combines touches with an orientation-independent gravity-filtered accelerometer check that works at any hand/chest angle and ignores gentle breathing.
  - **30-Second "Still Awake?" Banner**, **Auto-Pause Video** (`AudioFocus`), and **Auto-Lock Screen** (`GLOBAL_ACTION_LOCK_SCREEN`).
- **3-Minute "Back Awake?" Prompt**: Brief phone checks (< 3m) leave your scheduled alarm untouched; staying actively unlocked for 3+ minutes pops a floating banner to **Reset**, **Extend +30m**, or **Keep** the alarm.
- **Configurable Wake-Up Math**: Toggle between **Fixed Hours** (e.g. `7h 30m`) and **Sleep Cycles** (`3–6 × 90m` + fall-asleep buffer), plus an optional **Latest Wake-Up Cap**.
- **Live Status & Countdown**: Visible in-app, in the notification shade, and on the lock screen with a zero-battery ticking countdown and **Reset Timer** / **Cancel Alarm** actions.
- **Alarm Sound & Theme**: Custom ringtone picker, smooth 20s gentle fade-in, vibration toggle, `5m / 10m / 15m` snooze, **Test Alarm (5s)**, and **Auto / Dark / Light / Material You** themes (dynamic colors on Android 12+).
- **Tonight's Wake-Up Preview**: Outside your night window the dashboard shows the wake-up range you'd get if you fell asleep at the start or end of the window. Times follow your system 12h/24h setting.
- **Draggable Timeline**: Drag the ends of the night window right on the 24-hour timeline (snaps to 15 min), with markers for the projected wake time, the latest wake-up cap, and the current time.
- **Last Night Card**: Fell asleep, woke, time slept and snooze count for your last night, plus a 7-night chart. Stored on-device only.
- **First-Run Setup**: A short skippable walkthrough for your night window, sleep length, permissions and a test alarm.
- **Quick Settings Tile & Home-Screen Widget**: Toggle monitoring and see the alarm time without opening the app.
- **Alarm Screen**: Large live clock with a single swipe control (right to dismiss, left to snooze), haptic feedback when it arms, and TalkBack actions for both.

---

## Privacy & Battery

- **Zero `INTERNET` permission** — DozeAlarm cannot send data anywhere.
- **Cannot read screen content** — `DozeAccessibilityService` sets `canRetrieveWindowContent="false"` and only observes touch timestamps + screen-lock action.
- **Zero overnight sensor drain** — The touch overlay and accelerometer are detached outside your night window, whenever the screen is off, and once an alarm is scheduled.

---

## FAQ

**How do I get an alarm set automatically if I fall asleep watching YouTube, Netflix or TikTok on my phone?**
Turn on DozeAlarm and pick your night window (for example 11 PM – 4 AM). If you stop using your phone during that window, it decides you've fallen asleep and sets an alarm for the amount of sleep you chose, counted from when you actually dozed off. If a video is still playing, it can also pause it and lock the screen.

**Does it work when a video app keeps the screen on?**
Yes. With **Watching Videos** on, it notices when you stop touching the screen (and, optionally, when the phone stops moving), so it works even when the screen never turns off by itself.

**Will checking the time at night reset or cancel my alarm?**
No. Glancing at the lock screen doesn't count as waking up. Only staying unlocked and active for 3+ minutes asks whether you're awake, and you choose to reset, extend or keep the alarm.

**Do I still need to set an alarm before bed?**
No, and that's the point. Regular alarm clocks, bedtime modes and most sleep trackers are built around a bedtime you plan in advance. DozeAlarm is for the nights you didn't plan to fall asleep.

**Does it use the internet or collect data?**
No. The app has no `INTERNET` permission, no analytics and no account. Settings and the 7-night history stay on your phone.

**Why does it ask for Accessibility permission?**
Only to detect touches while a video keeps the screen on, and to lock the screen. It's configured so it can't read what's on your screen (`canRetrieveWindowContent="false"`). It's optional; screen-off detection works without it.

**Accessibility is greyed out with "Restricted setting".**
Android restricts Accessibility for apps installed outside the Play Store. Open **Settings → Apps → DozeAlarm** and look for **Allow restricted settings**. Depending on the phone it is in the **⋮** menu (top right) or shown on the app's info or battery page, and it appears only after you have tried to enable Accessibility once. Allow it, then go back and enable the service.

**Does it drain the battery?**
No noticeable drain. It relies on system screen events, and the touch and motion sensors only run during your night window while the screen is on.

**Does it work on Xiaomi (MIUI / HyperOS), Samsung, OnePlus and other phones with aggressive battery saving?**
Yes, once background restrictions are lifted. The **Permissions** card at the top of the app shows what's missing and opens the right settings page, including MIUI's lock-screen and pop-up permissions.

**Google Play Protect warns or blocks the install. Is the app safe?**
The warning appears because the app is new, is not distributed through Google Play, and uses an Accessibility service. It is open source, has no internet permission, and every release is signed with the same key (certificate SHA-256 `71002338427f488f8bd766b6c6b48120523ec95f1adc2f316735277b70fca606`; check it with `apksigner verify --print-certs`). On the warning, tap **More details** → **Install anyway**. If there is no **Install anyway** option, either tap **Send app for security check** and try again after the scan, or briefly turn off **Scan apps with Play Protect** (Play Store → profile icon → Play Protect → settings), install, then turn it back on.

---

## Installation

### Download APK (Recommended)
1. Download the latest `DozeAlarm-vX.Y.Z.apk` (under 2 MB) from the **Releases** tab (or track updates automatically with **Obtainium**).
2. Install on Android 8.0+ (API 26+). If Play Protect shows a warning, see the FAQ above.
3. Open **DozeAlarm** and grant **Notifications**, **Exact Alarms**, and (for video detection / auto-lock) **Accessibility**. If Accessibility is greyed out, see the FAQ (**Allow restricted settings**).
4. *(MIUI / HyperOS / aggressive OEMs)*: Open the **Permissions** card at the top of the app and allow **No restrictions** (battery), **Autostart**, **Lock screen notifications**, and **Floating notifications**.

### Build from Source
Requirements: JDK 17 + Android SDK 35 (or Android Studio Ladybug+).

```bash
./gradlew testDebugUnitTest
./gradlew assembleRelease
adb install -r app/build/outputs/apk/release/app-release.apk
```

---

## Project Structure

```text
app/src/main/java/com/dozealarm/
├── DozeAlarmApp.kt                  # Notification channel initialization
├── MainActivity.kt                  # Compose host, onboarding gate, permissions, & ringtone picker
├── domain/
│   ├── AlarmSettings.kt             # Settings & runtime state models
│   ├── MonitorStatus.kt             # Live monitor state holder
│   ├── MotionFilter.kt              # Orientation-agnostic gravity filter
│   ├── SleepHistory.kt              # Last-7-nights history model & serialization
│   └── SleepWindowCalculator.kt     # Pure Kotlin night-window & wake-time math
├── data/
│   └── SettingsRepository.kt        # Jetpack DataStore persistence
├── service/
│   ├── NightMonitorService.kt       # Coordinates screen-off & screen-on detection
│   ├── DozeAccessibilityService.kt  # Privacy-safe touch detector & screen locker
│   ├── MonitoringController.kt      # Shared start/stop logic for app, tile & widget
│   ├── MonitorTileService.kt        # Quick Settings tile
│   └── MotionMonitor.kt             # Low-power accelerometer wrapper
├── widget/
│   └── DozeWidgetProvider.kt        # Home-screen widget (RemoteViews)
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
    ├── DozeAlarmScreen.kt           # Dashboard scaffold (list of section cards)
    ├── components/                  # Shared cards, pills, switch rows, pickers
    ├── sections/                    # Header, permissions, status hero, wake-up, window, sound, last night
    ├── onboarding/                  # First-run walkthrough
    ├── AlarmRingActivity.kt         # Lock-screen full-screen alarm UI
    └── theme/Theme.kt               # Material 3 Dark & Light color schemes
```

## License

Licensed under the [MIT License](LICENSE).
