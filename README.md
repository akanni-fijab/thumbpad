# ThumbPad

**ThumbPad is a system-wide, one-handed virtual touchpad for Android.** A floating circular pad sits over any app; sliding your thumb in it steers a precision cursor anywhere on screen — including the far corners you can't reach with one hand — and taps, long-presses, drags, and scrolls are dispatched at the cursor tip.

Turn it on and off from anywhere with a Quick Settings tile, and tune sensitivity, pad size, cursor style, and more from the in-app Control Hub.

## Features

- **Floating touchpad overlay** — a circular pad drawn over other apps, kept alive by a foreground service. Hold the outer rim (or tap *Move Pad*) to reposition it, or snap it to a left/right corner preset.
- **Precision cursor** — two styles: Pointer Arrow and Precision Ring.
- **Two input modes**
  - *Trackpad* — relative thumb movement with smooth velocity scaling.
  - *Joystick* — continuous cursor glide based on thumb distance from the pad centre.
- **Thumb gestures**
  - *Slide to aim* — steer the cursor across the screen.
  - *Tap to click* — dispatch a tap at the cursor tip.
  - *Hold to drag & scroll* — long-press or double-tap-and-hold locks touch-down for scrolling feeds, dragging icons, or pulling down notifications.
- **Quick Settings tile** — pin **Touchpad** in the notification shade to toggle the overlay from any app; the persistent notification offers *Turn Off* and *Center Cursor* actions.
- **Material You theming** — the app UI and the floating overlay/cursor follow Android 12+ dynamic color derived from your wallpaper, light and dark aware. On older Android versions a matching baseline tonal palette is used instead. The UI follows Material 3 Expressive guidance: rounder shapes, a vibrant tonal hero layer, tonal container cards, and a pill-in-pill segmented mode selector.
- **Precision fine movement** — slow drags accumulate instead of being swallowed by a per-event deadzone, with a reduced-gain fine zone at crawl speeds (no acceleration jitter), and a smoothed, near-linear joystick response near centre so small adjustments land accurately.
- **Control Hub** — permission status and guided setup, overlay toggle, cursor recentring, and one-tap tile pinning (Android 13+).
- **Playground** — a built-in test area: top-corner reach targets, a drag-and-drop arena, and a scrollable feed to try gestures safely.
- **Tune settings** — cursor sensitivity (0.5×–3.0×), pad size (Small/Medium/Large), idle opacity (auto-dims after 3 seconds idle), corner preset, cursor style, and haptic feedback. Settings persist on-device via Jetpack DataStore.

## Permissions

ThumbPad needs three permissions to work. The app's setup flow walks you through each one:

| Permission | Why |
|---|---|
| Display over other apps (`SYSTEM_ALERT_WINDOW`) | Draw the floating touchpad on top of any app. |
| Accessibility service | Dispatch taps, long-presses, drags, and scrolls at the cursor coordinates. Enable **ThumbPad** under *Settings → Accessibility → Installed apps*. |
| Notifications (Android 13+) | Show the minimal persistent "ThumbPad Active" notification with quick actions. |

No `INTERNET` permission is declared and there are no accounts: settings are stored only in on-device DataStore preferences.

## Requirements

- Android 7.0 (API 24) or newer (`minSdk 24`, targeting API 37)
- JDK 17 or newer and the Android SDK (platform 37) to build from source

## Build

From the command line:

```bash
git clone https://github.com/akanni-fijab/thumbpad.git
cd thumbpad
./gradlew assembleDebug
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

Install it on a connected device or emulator with:

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

You can also open the project in Android Studio and run the `app` configuration.

### Signing

- **Debug** builds are signed with the project-local `debug.keystore` (gitignored). If you don't have one, copy your standard `~/.android/debug.keystore` to the project root or generate a new debug keystore with `keytool`.
- **Release** builds are signed with an upload keystore supplied through environment variables, so no passwords live in the repo:

  ```bash
  export KEYSTORE_PATH=/path/to/my-upload-key.jks
  export STORE_PASSWORD=...
  export KEY_PASSWORD=...
  ./gradlew assembleRelease
  ```

  Never commit keystores or passwords — `*.keystore` and `*.jks` are gitignored.

### Environment file

The current app makes no API calls and needs no API key. If you add secrets later, copy `.env.example` to `.env` and fill it in; `.env` is gitignored and must not be committed.

## Download

Grab the latest debug-signed APK from the [Releases](../../releases) page, install it, then complete the three setup steps in the app's Control Hub (overlay permission, accessibility service, notification permission) and pin the **Touchpad** Quick Settings tile.

## How it works

- `MainActivity` hosts the Compose UI: **Control Hub**, **Playground**, and **Tune** screens driven by a single `ThumbPadViewModel` (`StateFlow`).
- `TouchpadOverlayService` (foreground service) owns the floating pad and cursor views.
- `TouchpadAccessibilityService` executes the actual taps, long-presses, and drag/scroll gestures at the cursor position, across any app.
- `TouchpadTileService` is the Quick Settings tile that toggles the overlay.
- `PreferencesManager` persists all tuning settings with DataStore Preferences.

## Tech stack

Kotlin · Jetpack Compose (Material 3 + Material You dynamic color) · DataStore Preferences · Coroutines/StateFlow · AndroidX Lifecycle

## Project layout

```
app/src/main/java/com/example/
├── MainActivity.kt          # Single-activity host, permission intents, QS tile request
├── data/                    # PreferencesManager (DataStore) + settings model
├── overlay/                 # TouchpadView, CursorView
├── service/                 # Overlay service, Accessibility service, QS tile service
├── ui/                      # Hub / Playground / Tune screens, ViewModel, theme
└── util/                    # Permission helpers
```

## License

No license file has been added yet; all rights reserved.
