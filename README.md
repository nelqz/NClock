# NClock

A minimalist black-and-white Android clock app with a clock, alarms, a timer,
and a stopwatch — written in plain Java with custom Android Views and
**no third-party dependencies**.

## Features

### 🕐 Clock

- Custom analog clock face (`AnalogClockView`) with hour, minute, and a
  smoothly sweeping second hand
- Digital time display with seconds, plus date (`EEE, MMM d`) and the
  device time zone name
- Toggle between 12-hour (with AM/PM) and 24-hour formats; the choice is
  remembered and defaults to the system setting on first launch
- Screen stays on while the app is open

### ⏰ Alarm

- Multiple alarms in a list, each showing its time, whether it next rings
  **today**, **tomorrow**, or on a weekday, and an on/off switch
- Add alarms with the **+** button using a wheel-picker dialog (hour/minute
  wheels, AM/PM segment in 12-hour mode, live time preview); tap an alarm to
  edit it, **long-press to delete it**
- "Test in 1 minute" button to rehearse an alarm quickly
- One-time alarms with sound and vibration that ring even when the app is
  closed, using exact `AlarmManager` alarms (with an inexact fallback and a
  one-time exact-alarm permission prompt on Android 12+)
- Full-screen ringing screen (shows over the lock screen, wakes the screen)
  with **Stop** and **Snooze 5 min** actions, backed by a high-priority
  ongoing notification with a Stop action
- Alarms are automatically rescheduled after a reboot, after the time or time
  zone changes, and after the app is updated

### ⏲️ Timer

- Set duration with hour/minute/second wheel pickers, or tap a preset:
  **1m, 5m, 10m, 20m, 30m**
- Circular progress ring (`TimerRingView`) with remaining time while running
- Start, pause/resume, and reset controls
- Optional finish sound (bell toggle); timer alerts use the same full-screen
  notification flow as alarms
- The timer is persisted and scheduled with `AlarmManager`, so it still fires
  on time if you leave the app, and a running or paused timer is restored
  when you return

### ⏱️ Stopwatch

- Start, pause/resume, and reset, with a centisecond display (`MM:SS.cc`)
  and a per-minute progress ring
- **Lap** button records split times (newest first), showing both the lap
  split and the total elapsed time
- State (including laps) survives configuration changes such as rotation

### Design & technical notes

- Single-activity, four-tab layout (Clock · Alarm · Timer · Stopwatch) in a
  dark, minimalist black-and-white theme
- Hand-built custom views: `AnalogClockView`, `TimerRingView`, and
  `WheelPickerView` (drag, fling, and snap-to-value scrolling)
- Settings and state (alarms, 12/24-hour preference, timer, sound toggle) are
  stored locally in `SharedPreferences` — no network, no account, no tracking
- Uses the system default alarm ringtone with vibration

## Permissions

| Permission | Why |
| --- | --- |
| `POST_NOTIFICATIONS` | Alarm/timer alert notifications |
| `SCHEDULE_EXACT_ALARM` / `USE_EXACT_ALARM` | Fire alarms and timers at the exact time |
| `USE_FULL_SCREEN_INTENT` | Show the ringing screen over other apps / the lock screen |
| `WAKE_LOCK` | Wake the device for an alarm |
| `VIBRATE` | Vibration pattern while ringing |
| `RECEIVE_BOOT_COMPLETED` | Reschedule alarms/timers after reboot |

## Requirements

- Android **API 21 (Android 5.0)** or higher (`minSdk 21`)
- `compileSdk 36`, `targetSdk 34`
- **Java 17**, Android Gradle Plugin **8.13.0**

## Building

Open the project in Android Studio and run the `app` configuration, or build
from the command line with a Gradle installation:

```bash
./gradlew assembleDebug
# APK is produced at app/build/outputs/apk/debug/app-debug.apk
```

> Note: this project does not currently include a Gradle wrapper — if you
> cloned it without one, run `gradle wrapper` once, or just open it in
> Android Studio, which will set things up for you.

- Application ID: `com.n.clock`
- Version: `1.0` (`versionCode 1`)

## Project structure

```
app/src/main/java/com/n/clock/
├── MainActivity.java      All four tabs (clock, alarm, timer, stopwatch)
├── AlarmScheduler.java    Alarm/timer scheduling + SharedPreferences storage
├── AlarmReceiver.java     Fires alerts: sound, notification, ringing screen
├── AlarmActivity.java     Full-screen ringing screen (Stop / Snooze)
├── BootReceiver.java      Reschedules after boot / time / timezone changes
├── RingingPlayer.java     Alarm ringtone + vibration playback
├── AnalogClockView.java   Custom analog clock face
├── TimerRingView.java     Circular progress ring (timer & stopwatch)
└── WheelPickerView.java   Custom scrolling wheel picker
```

## License

MIT — see [LICENSE](LICENSE).
