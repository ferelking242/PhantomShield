# Phantom Shield

Phantom Shield blocks **phantom (ghost) touches** on Android phones without breaking the inputs you
actually want: S Pen stylus strokes and scrcpy / ADB-injected touches keep working.

It is aimed at Samsung devices (and any other panel) that register touches nobody made — typically
after a drop, a bad digitiser, or a failing screen protector. Instead of replacing the digitiser you
draw the unreliable regions of the screen and Phantom Shield swallows only the touches that land
there.

> Derived from [mhdzumair/Ghost-Touch-Blocker](https://github.com/mhdzumair/Ghost-Touch-Blocker).
> The application id (`com.ghosttouch.blocker`) is intentionally unchanged so existing installs keep
> their saved dead zones and settings.

## Features

- **Dead zones** — draw rectangular regions that swallow touches, either all touches or finger
  touches only (so an S Pen can still be used on top of the zone).
- **Four blocking modes** — global vs. zones-only, and static (block everything) vs. dynamic
  (finger only, let the stylus through).
- **Ghost touch detection** — records touches, flags rapid unintended ones, and renders a live
  heatmap so you can see *where* the panel misbehaves before you draw a zone.
- **Per-zone orientation** — a zone drawn in portrait does not get applied in landscape, and vice
  versa.
- **Foreground service** with notification controls (toggle / stop) and start-on-boot.
- **In-app log viewer** with export, for diagnosing why a touch was or was not blocked.

## Blocking modes

| Mode | Scope | What is blocked |
| --- | --- | --- |
| `STATIC_GLOBAL` | Whole screen | Every touch |
| `STATIC_ZONES` | Defined zones | Every touch inside a zone |
| `DYNAMIC_GLOBAL` | Whole screen | Finger touches only — stylus and virtual (scrcpy) devices pass through |
| `DYNAMIC_ZONES` | Defined zones | Finger touches inside a zone — stylus and virtual devices pass through |

Dynamic modes need an `AccessibilityService` (`TrustAnchorAccessibilityService`) in addition to the
overlay: the overlay window is what consumes touches, the accessibility service is what makes the
window a trusted one on Android 12+ and lets the app dismiss the notification shade while blocking
is active.

## Requirements

- Android 6.0 (API 23) or newer, arm64 device.
- `SYSTEM_ALERT_WINDOW` — required, the overlay is what intercepts touches.
- `POST_NOTIFICATIONS` (Android 13+) — required for the foreground-service notification.
- Accessibility service — required for the dynamic modes.

## Install

Grab the APK from the [Releases](https://github.com/ferelking242/PhantomShield/releases) page, or from
the artifacts of the latest *Build Android armv8 only* workflow run.

```bash
adb install -r PhantomShield-v1.2-arm64-v8a.apk
```

The APK is signed with the CI key (see below), so installing it over a build signed with a different
key requires `adb uninstall com.ghosttouch.blocker` first.

## Build locally

JDK 17 and the Android SDK (platform 34, build-tools 34.0.0) are required.

```bash
# point Gradle at your SDK
echo "sdk.dir=$ANDROID_HOME" > local.properties

./gradlew :app:assembleDebug      # debug build
./gradlew :app:assembleRelease    # release build
```

The release APK lands in `app/build/outputs/apk/release/app-release.apk`.

### Signing

`app/build.gradle.kts` reads `keystore.properties` from the repository root when it exists:

```properties
storeFile=release.jks
storePassword=…
keyAlias=…
keyPassword=…
```

Without that file the release build falls back to the debug key, so CI (and anyone cloning the
repository) still gets an installable APK. Never commit `keystore.properties` or `release.jks`.

## CI — *Build Android armv8 only*

`.github/workflows/build-android-armv8.yml` runs on every push, pull request and manual dispatch:

1. JDK 17 (Temurin) + Android SDK + Gradle cache.
2. `./gradlew :app:assembleRelease`, with `ndk.abiFilters = ["arm64-v8a"]` pinning the build to armv8.
3. The APK is renamed `PhantomShield-v<versionName>-arm64-v8a.apk` and uploaded as a workflow artifact.
4. Pushing a `v*` tag also attaches that APK to the GitHub release.

## Project layout

```
app/src/main/java/com/ghosttouch/blocker/
├── data/        DeadZone, TouchEvent, BlockingMode
├── receiver/    BootReceiver
├── service/     TouchBlockerService (overlay + foreground service),
│                TrustAnchorAccessibilityService, TouchDetectorAccessibilityService
├── ui/          MainActivityCompose + Jetpack Compose screens
│                (main, detection, area manager, settings, log viewer)
└── utils/       PreferencesManager, PermissionHelper, LogManager, AppStateManager
```

The UI is 100% Jetpack Compose; there are no XML layouts.

## Notes and limitations

- The overlay consumes touches globally in the global modes: while blocking is active, nothing on
  the screen responds to a blocked finger until the service is paused.
- Zones are stored as percentages of the screen, so they survive resolution changes but not a
  rotation into the other orientation (by design, see above).
- Detection data lives in memory only; export it before leaving the detection screen.
- Side-loaded app: Play Protect may warn on install. That is expected for a build not distributed
  through Play.

## Credits

Original project: [mhdzumair/Ghost-Touch-Blocker](https://github.com/mhdzumair/Ghost-Touch-Blocker).
