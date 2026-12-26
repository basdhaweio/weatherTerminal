# Weather Terminal — Android app

A native Android app around the Environmental Bulletin dashboard
(`../index.html`), with home-screen widgets. Builds from `main` load the
dashboard live from GitHub Pages
(https://basdhaweio.github.io/weatherTerminal/), so pushes to `main`
reach the installed app on the next launch/refresh with no APK update.
The build also copies the repo-root `index.html` and `vendor/` into the
APK's assets (`syncWebAssets` task) as an offline fallback.

## What the native shell provides

- **Home-screen widgets** (long-press the home screen → Widgets → Weather
  Terminal):
  - *Current conditions* (2×2) — temperature, sky, high/low, rain chance,
    active NWS alert.
  - *5-day forecast* (4×2) — now plus the next days.
  - *Environmental bulletin* (4×3) — now, then four drawn pictures, each over
    its number (a compass arrow along the wind, a drop filled to the chance of
    rain, an aurora that grows with Kp, the moon lit as it is tonight), the
    tide as a curve with a dot for now, and the coming five days; the aurora
    and moon pictures open those tabs. Drawn in `widget/Icons.kt`.

  Widgets follow the location and °F/°C choice made in the dashboard (open
  the app once after installing). They refresh every 30 minutes through
  WorkManager when the phone is online; tap the "↻ time" button on a widget to refresh
  now. Data comes straight from Open-Meteo, NWS, NOAA SWPC and NOAA CO-OPS —
  no keys, no server of ours.
- Loads the dashboard; falls back to the bundled copy (served over
  `https://appassets.androidplatform.net` via WebViewAssetLoader) when
  offline or if Pages is unreachable. Charts, maps and the astronomy engine
  are bundled too (`../vendor/`), so the offline copy is fully functional.
- Fetches the NASA/JPL asteroid and fireball feeds and the NHC storm feed
  natively. Those servers send no CORS header, so a plain web page cannot
  read them; inside the app they work.
- **Locate** reads the phone's position in the app itself (`MainActivity.locate`: a recent fix if there is one, else
  every location source at once, first answer wins) instead of leaving it to the WebView, which often times out
  indoors. After a tap on Locate the dashboard *follows* the phone: the position is read again each time the app
  is opened or brought back, and the widgets move with it. Picking a place by search stops following. Nothing is
  read in the background, so a widget catches up with a journey when the app is next opened.
- Bridges the browser geolocation prompt to Android's runtime location
  permission dialog.
- Opens external links in the system browser.
- Dark system bars and launcher icon matching the dashboard's theme.

## Updates

Every time the app comes to the front (at most once in ten minutes) it checks `latest.json` in debug-latest release;
CI writes it beside the APK with the build number. If a newer build exists it shows **Update available** with
Install and Later. Install downloads the APK and opens Android's installer, which asks before installing (and, the
first time, asks you to allow this app to install updates). Later keeps quiet about that build for a day.
**Check for app update** in the foot of the dashboard asks right away and always says what it found, including the installed
build number. The build that first has this still has to be installed by hand.

## Building

CI runs the widget tests and builds a debug APK on every push touching
`android/`, `index.html` or `vendor/` (see
`.github/workflows/android-build.yml`). The newest build is always at a
rolling release URL (phone-friendly):

- `main`: https://github.com/basdhaweio/weatherTerminal/releases/download/debug-latest/weather-terminal.apk
- any other branch: https://github.com/basdhaweio/weatherTerminal/releases/download/debug-preview/weather-terminal-preview.apk

Builds from `main` load the live dashboard from GitHub Pages. Builds from
other branches (and local builds) open their own bundled copy, so a preview
APK shows exactly the code it was built from.

It is also attached to each workflow run as an artifact, along with PNG
renders of the widgets (`widget-previews`).

Locally, with the Android SDK installed (set `ANDROID_HOME` or
`android/local.properties`):

```sh
cd android
./gradlew assembleDebug
# → app/build/outputs/apk/debug/app-debug.apk
```

Install on a connected device with `adb install`.

Debug builds are signed with the committed `app/debug.keystore`
(standard well-known debug credentials, as with any Android debug
build), so a newer APK always installs over an older one. An APK from
before this keystore existed must be uninstalled once first. Native
shell changes (new permissions, widgets, notifications) still require
installing a new APK; dashboard changes do not.

## Tests

```sh
cd android
./gradlew testDebugUnitTest
```

Robolectric tests inflate every widget layout through `RemoteViews`, check
the parsers against responses captured from the real NOAA/NWS services, and
write PNG renders to `app/build/widget-previews/`.

## Possible next steps

- Push/local notifications for new NWS alerts
- Widget configuration screen (a different location per widget)
