# Weather Terminal — Android app

A native Android wrapper around the Environmental Bulletin dashboard
(`../index.html`). The web page is the single source of truth: the build
copies the repo-root `index.html` into the APK's assets on every build
(`syncWebAssets` task), so the app and the web version never drift.

## What the native shell provides

- Serves the dashboard from local assets over
  `https://appassets.androidplatform.net` (WebViewAssetLoader), so
  geolocation and localStorage work as on a real origin.
- Bridges the browser geolocation prompt to Android's runtime location
  permission dialog.
- Opens external links in the system browser; embedded iframes
  (Windy, Ventusky) stay in-app.
- Dark system bars and launcher icon matching the dashboard's theme.

## Building

CI builds a debug APK on every push touching `android/` or `index.html`
(see `.github/workflows/android-build.yml`); download it from the
workflow run's artifacts.

Locally, with the Android SDK installed (set `ANDROID_HOME` or
`android/local.properties`):

```sh
cd android
./gradlew assembleDebug
# → app/build/outputs/apk/debug/app-debug.apk
```

Install on a connected device with `adb install`.

## Planned native additions (hybrid roadmap)

- Home-screen widget with current conditions
- Push/local notifications for NWS alerts
