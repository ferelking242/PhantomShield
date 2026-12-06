# Phantom Shield

Blocks **phantom (ghost) touches** on Android without breaking the inputs you actually want: S Pen
strokes and scrcpy / ADB-injected touches keep working.

Aimed at phones whose digitiser registers touches nobody made — after a drop, a bad panel, or a
failing screen protector. Instead of replacing the digitiser, you record where the ghosts appear and
Phantom Shield swallows the touches that land there.

> Derived from [mhdzumair/Ghost-Touch-Blocker](https://github.com/mhdzumair/Ghost-Touch-Blocker).

## What is new in 2.2

- **Quiet interface.** One accent colour, neutral surfaces, no gradient blocks. The only colour left
  is the red that marks a ghost touch, so the marks that matter are the only thing that stands out.
- **The detection page is the map.** No app bar, no dock, no footer: the heatmap runs edge to edge
  under the status and navigation bars, with a small HUD pill, floating controls and a floating dock
  that appears only on the other pages.
- **A real analysis.** Suspicious touches are stamped into a mask, dilated so a broken strip becomes
  one region, labelled, and scored on four signals: touch strength, number of touches, share of
  outright ghosts, and **burstiness** (how many landed inside a 3 s window - a fault fires in bursts,
  a user tapping over ten minutes does not). Each zone is described before you block it:
  `Edge strip · 4 touches · 92%`.
- **Floating centred dock** with an animated label for the selected page.

## What is new in 2.1

- **The session is the screen.** Detection is no longer a screen inside the app: the overlay
  covers the whole display, edge to edge, with no header and no footer. Every gesture is drawn as a
  coloured trail and every touch as a dot, so "is it detecting?" is answered by looking at the
  screen. The only chrome is a HUD pill and a stop pill, painted on the same surface.
- **One tap from anywhere.** The *Detect ghosts* quick action starts a session immediately (it used
  to just open a screen - that is why nothing was ever recorded), and a **Quick Settings tile** does
  the same from the notification shade.
- **Detect, analyse, block.** Stopping a session clusters the suspicious touches, saves them as dead
  zones and - with auto-block on, the default - starts the blocker right away.
- **Fewer false positives.** A touch that carries every sign of a real finger (tool type, pressure,
  contact area) is capped at SUSPECT, a zone needs at least two suspicious touches, and the zone
  builder drops clusters that are either noise or most of the screen.
- **New icon set and motion**: the whole UI now uses the same hand-picked line/filled icon set as
  [watchtower](https://github.com/ferelking242/watchtower) instead of Material icons, plus animated
  tab transitions, springy tiles, a pulsing record button and a live scanline on the heatmap.

## What is new in 2.0

- **New identity** - *Phantom Shield* everywhere, new adaptive icon (shield + interrupted touch
  line), new package `com.phantomshield.app`.
- **Modern UI** - dark-first Material 3, gradient hero with a live status ring, bottom navigation.
- **Ghost scoring** - each touch is scored from duration, travel, pressure, contact size, tool type,
  edge position and repetition; the score drives a NORMAL / SUSPECT / GHOST verdict.
- **One-tap left edge guard** for the S21-style fault (grey squares and coloured streaks down the
  left edge, then a press).
- **Shizuku integration** - grant `WRITE_SECURE_SETTINGS`, enable the accessibility service and
  inspect the touch devices from a shell-backed helper.
- **Unit tests** for the scoring and the zone builder, run in CI before the APK is built.

## How detection works

An Android app can only receive touches aimed at its own window. Phantom touches fire while your
launcher or another app is in front, so no ordinary screen can see them.

`TouchMonitorService` therefore adds a full-screen, touchable overlay and records every `MotionEvent`
that reaches it — down time, travel, pressure, contact size, tool type, device, position. While a
session is running **the screen is fully captured**: your own taps are recorded too and nothing
behind the overlay reacts. That is the trade-off that makes phantom touches observable at all. Start
a session, put the phone down, and the ghosts land on the recorder instead of your home screen.

When the session ends, every cell touched three times or more becomes a candidate; connected groups
of cells are merged into rectangles and can be saved as dead zones (or applied immediately).

## Blocking modes

| Mode | Scope | What is blocked |
| --- | --- | --- |
| `STATIC_GLOBAL` | Whole screen | Every touch |
| `STATIC_ZONES` | Defined zones | Every touch inside a zone |
| `DYNAMIC_GLOBAL` | Whole screen | Everything that is not a stylus/eraser or a virtual (scrcpy) device |
| `DYNAMIC_ZONES` | Defined zones | Same rule, restricted to the zones |

Dynamic modes treat `TOOL_TYPE_UNKNOWN` as a finger: failing panels often report phantom touches
with no tool type, and those used to slip through. The overlay window consumes the touch; the
`TrustAnchorAccessibilityService` makes it a trusted window on Android 12+.

## Shizuku (optional)

Install [Shizuku](https://shizuku.rikka.app) and start it from ADB or wireless debugging, then open
**Settings → Privileged access**. From there Phantom Shield can:

- grant itself `WRITE_SECURE_SETTINGS`,
- enable `TouchDetectorAccessibilityService` without a trip through system settings,
- dump the touchscreen devices reported by `dumpsys input`.

Shizuku cannot filter input events — the overlay does that. It only removes the manual setup steps.

## Requirements

- Android 7.0 (API 24) or newer, arm64 device.
- `SYSTEM_ALERT_WINDOW` — the overlay is what intercepts touches.
- `POST_NOTIFICATIONS` (Android 13+) for the foreground-service notification.
- Accessibility service for the dynamic modes.

## Install

Grab the APK from [Releases](https://github.com/ferelking242/PhantomShield/releases) or from the
latest *Build Android armv8 only* run.

```bash
adb install -r PhantomShield-v2.0-arm64-v8a.apk
```

The package changed in 2.0, so this installs alongside the old `com.ghosttouch.blocker` build.
Uninstall the old app once you have redrawn your zones. The APK is signed with the CI debug key.

## Build locally

JDK 17 and Android SDK 34 are required.

```bash
echo "sdk.dir=$ANDROID_HOME" > local.properties
./gradlew :app:testDebugUnitTest    # ghost scoring tests
./gradlew :app:assembleRelease      # APK in app/build/outputs/apk/release/
```

`app/build.gradle.kts` reads `keystore.properties` from the repository root when present and falls
back to the debug key otherwise, so CI always produces an installable APK.

## CI — *Build Android armv8 only*

`.github/workflows/build-android-armv8.yml` runs on every push, pull request, `v*` tag and manual
dispatch:

1. JDK 17 + Android SDK 34 + Gradle cache.
2. `:app:testDebugUnitTest`.
3. `:app:assembleRelease` with `ndk.abiFilters = ["arm64-v8a"]`.
4. APK renamed `PhantomShield-v<versionName>-arm64-v8a.apk`, uploaded as an artifact.
5. A `v*` tag also attaches that APK to the GitHub release.

## Project layout

```
app/src/main/java/com/phantomshield/app/
├── data/        DeadZone, TouchEvent, BlockingMode
├── monitor/     TouchMonitor (state + ghost scoring), HotspotZones
├── receiver/    BootReceiver
├── service/     TouchBlockerService, TouchMonitorService,
│                TrustAnchorAccessibilityService, TouchDetectorAccessibilityService
├── shizuku/     ShizukuManager
├── ui/          MainActivityCompose, Compose screens, theme, components
└── utils/       PreferencesManager, PermissionHelper, LogManager, AppStateManager
```

100% Jetpack Compose; no XML layouts.

## Limitations

- Global modes consume the whole screen: while blocking is active, a blocked finger does nothing.
- Zones are stored as screen percentages and are per-orientation.
- A monitor session captures your own touches too — it is a diagnostic, not a daily driver.
- Side-loaded builds may trigger a Play Protect warning.

## Credits

Original project: [mhdzumair/Ghost-Touch-Blocker](https://github.com/mhdzumair/Ghost-Touch-Blocker).
