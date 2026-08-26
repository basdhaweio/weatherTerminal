# Weather Terminal — Android app

A native Android wrapper around the Environmental Bulletin dashboard
(`../index.html`). The app loads the dashboard live from GitHub Pages
(https://basdhaweio.github.io/weatherTerminal/), so pushes to `main`
reach the installed app on the next launch/refresh with no APK update.
The build also copies the repo-root `index.html` into the APK's assets
(`syncWebAssets` task) as an offline fallback.

## What the native shell provides

- Loads the live GitHub Pages dashboard; falls back to the bundled
  copy (served over `https://appassets.androidplatform.net` via
  WebViewAssetLoader) when offline or if Pages is unreachable.
- Bridges the browser geolocation prompt to Android's runtime location
  permission dialog.
- Opens external links in the system browser; embedded iframes
  (Windy, Ventusky) stay in-app.
- Dark system bars and launcher icon matching the dashboard's theme.

## Building

CI builds a debug APK on every push touching `android/` or `index.html`
(see `.github/workflows/android-build.yml`). The newest build is always
at the rolling release URL (phone-friendly):

https://github.com/basdhaweio/weatherTerminal/releases/download/debug-latest/weather-terminal.apk

It is also attached to each workflow run as an artifact.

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

## Planned native additions (hybrid roadmap)

- Home-screen widget with current conditions
- Push/local notifications for NWS alerts
