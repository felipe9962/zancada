# Zancada

**A free home screen and workout app for NordicTrack treadmill consoles, with no account and no cloud.**

Zancada replaces the console's stock software with something a family actually wants to use:
pick your profile, press play, and the app drives the belt's speed and incline through a
program, keeps your history and levels you up as you go. Between workouts the console is
just an Android tablet again, with YouTube, Netflix or whatever you install, one tap away.

No account, no subscription, no cloud. The only thing Zancada fetches from the internet is a
program's walking video from YouTube.

![Who's training? The profile picker](.github/screenshots/picker.png)

> [!WARNING]
> **Zancada controls a real treadmill motor.** Always clip the safety key to your clothes.
> Try every new build with nobody on the belt and a hand on the key first. The physical STOP
> button is handled by the motor board itself and always works. Use it at your own risk:
> this software comes with no warranty (see [LICENSE](LICENSE)), and modifying your console
> may void the manufacturer's warranty.

## Features

- **"Who's training?"** A profile picker in the spirit of a streaming app. Each profile is a
  name, an animal and a color. A **guest** can train without saving anything.
- **Levels.** One XP per full minute on the belt, plus a bonus the day you pass ten minutes.
  Each level costs a bit more than the last.
- **Healthy rivalry.** A weekly household ranking by minutes and days trained, and a streak
  for every week with at least two trained days. No guilt trips, no pressure.
- **Programs that move the belt.** Quick start, plus four routes: *Beach walk*, *Mountain
  walk*, *Lighthouse climb* and *Seafront run*. Speed and incline change on their own, and
  the on-screen buttons or the console's own always override them.
- **Usual values one tap away.** Next to `−`/`+`, buttons for 2, 3, 4, 5, 6 and 8 km/h and
  for 0, 1, 3, 5, 7 and 10 % take the belt straight there, and the chosen value carries on
  through the rest of the program.
- **A walk to watch.** Each route plays a first-person walk filmed on YouTube, muted and
  without controls, faster or slower with the belt and stopped while it is paused. Without
  a connection, the route's hill shows instead.
- **Pulse and calories.** Pair a Bluetooth heart rate strap from the workout screen. With a
  weight in the profile, active kcal are estimated with the ACSM equations.
- **History.** Every session per profile, with time, distance, kcal, pulse and the program it
  followed.
- **It is the home screen.** A "Just watching?" row with YouTube, Netflix, Prime Video,
  TikTok, YouTube Music and Spotify when they are installed, plus every other app and
  Android's settings. Nothing is locked down: no kiosk mode, no device owner.
- **English and Spanish**, following the system language.

| Profile home | Workout |
|---|---|
| ![Profile home](.github/screenshots/home.png) | ![Workout on the Mountain walk](.github/screenshots/workout.png) |
| **Results** | **History** |
| ![Results](.github/screenshots/results.png) | ![History](.github/screenshots/history.png) |

*Screenshots from the emulator with demo data, where the belt is simulated.*

## Compatibility

| | |
|---|---|
| **Tested on** | NordicTrack Commercial 1250 with the Android 13 console (MediaTek MT8390, 1280×800) |
| **Motor board** | USB device `0x213C:0003`, which speaks the FitPro2 protocol |
| **Android** | 13 (API 33) or newer |

Other treadmills from the same family with the same USB board may work, but they are
untested. Without a board, Zancada runs in **simulation mode**: everything works except the
belt, which is how the screenshots above were taken.

## Privacy

- The `INTERNET` permission is used only to play a program's walking video in YouTube's
  embedded player. Nothing about the household leaves the console: no profiles, no history,
  no workouts, no pulse. YouTube sees what it sees for any embedded video, and it may show
  an ad before the walk.
- No accounts, no analytics, and no ads of Zancada's own.
- Profiles and history live in a local database on the console, excluded from backups.

The apps you open from Zancada (YouTube, Netflix…) are separate apps with their own
policies. They all run as the same Android user, so you sign in to each one once and the
whole household shares that session.

## Installing on the console

You need a computer with [`adb`](https://developer.android.com/tools/adb) on the same Wi-Fi
as the treadmill.

1. **Get to Android's settings on the console.** On these consoles the stock software hides
   them behind a "privileged mode"; search for your model's current method.
2. **Turn on wireless debugging:** *Settings → About tablet*, tap *Build number* seven times,
   then *Settings → System → Developer options → Wireless debugging*.
3. **Pair and connect** with the code and ports that screen shows:

   ```sh
   adb pair <console-ip>:<pairing-port>
   adb connect <console-ip>:<port>
   ```

4. **Build and install:**

   ```sh
   ./gradlew :app:assembleDebug
   adb install -r app/build/outputs/apk/debug/app-debug.apk
   ```

5. **Make Zancada the home screen:**

   ```sh
   adb shell cmd package set-home-activity app.zancada/.HomeAlias
   ```

6. **Disable the stock apps.** They start at boot and talk to the same USB board, which only
   one app can hold. Disable them, never uninstall them, so the change can be undone:

   ```sh
   adb shell pm list packages | grep -i ifit           # see what is there
   adb shell pm disable-user --user 0 <package>        # for each one
   adb shell pm enable <package>                       # to undo
   ```

7. **Reboot.** The first time, Android asks whether Zancada may open the motor board (it
   shows the board's own name): tick *always* and allow it. From then on Zancada takes the
   board at every boot.

If you have more than one device connected (an emulator, say), add `-s <serial>` to every
`adb` command.

## Building

You need JDK 17 or newer and the Android SDK (platform 36).

```sh
./gradlew testDebugUnitTest    # the JVM test suite, with Robolectric
./gradlew :app:assembleDebug   # the APK
./gradlew :app:lintDebug       # Android lint
```

To try it on an emulator with sample profiles, a debug build seeds demo data on first launch:

```sh
adb shell am start -n app.zancada/.MainActivity --ez demo true
```

## How it works

Zancada is a single-module Kotlin app built with Jetpack Compose and Room.

| Package | What lives there |
|---|---|
| `treadmill` | The `Treadmill` interface the app talks to, and a simulated belt for when there is no board |
| `treadmill.fitpro` | The FitPro2 protocol: frames, the board session and its safety rules |
| `treadmill.usb` | The USB transport, the foreground service that keeps the board, and the boot-time attach |
| `workout` | Plays a program's stages against the belt and sums up the session |
| `programs` | The programs (`assets/programs.json`) and the speed and incline caps |
| `progress` | Levels, XP, the weekly ranking and streaks |
| `data` | The Room database: profiles and sessions |
| `ui` | Every screen, in Compose |

The motor board talks over USB in small frames: requests to read, write or subscribe to
numbered *features* (target speed, target grade, workout state…) and events whenever a
value changes. `BoardSession` keeps one request in flight and enforces the safety rules:

- A control write with no answer within one second, any error frame, a motor controller
  error, or a running clock that stops counting **pauses the belt** and shows the fault.
- A belt that starts moving while a fault is showing is paused again.
- The physical STOP is handled by the board itself; the app only reflects it.
- Every speed and incline is clamped to the range the board reports, to a per-profile
  maximum speed, and to 10 km/h and 10 % for guests.

## Roadmap

Ideas for what comes next, in no particular order:

- A floating strip with speed, incline and STOP over streaming apps
- Sending a workout to Apple Health or Health Connect with a QR code

## License

Zancada is free software under the [GNU General Public License v3.0](LICENSE).

The bundled fonts keep their own licenses: Bricolage Grotesque and Roboto under the SIL Open
Font License, and Material Symbols under Apache 2.0 (see `app/src/main/assets/licenses`).

Zancada is an independent project. It is not affiliated with, endorsed by or connected to
iFIT Health & Fitness or NordicTrack. Their names appear here only to say which hardware
Zancada works with, and they are trademarks of their respective owners.
