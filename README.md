# Environmental Bulletin / Weather Terminal

A single-page environmental dashboard (`index.html`) served by GitHub Pages,
plus an Android app with home-screen widgets (`android/`).

Every data source is free and needs **no API key**.

| Tab | What it shows | Sources |
| --- | --- | --- |
| Local | Current conditions, 24-hour and 7-day forecast, air quality, sun and moon times, tides and sea state | Open-Meteo, NOAA CO-OPS; sun/moon computed on-device |
| Regional | Live radar, barometer trend, forecast-model comparison, NWS alerts and forecaster's discussion, Ventusky forecast map | Iowa Mesonet NEXRAD, RainViewer, Open-Meteo, NWS |
| Events | Earthquakes, wildfires, storms, floods, volcanoes, droughts — with distance from you | USGS, NASA EONET, GDACS, NHC |
| Space | Kp index and forecast, solar wind, NOAA scales, flares, sunspot regions, solar cycle | NOAA SWPC |
| Sky | Tonight's observing conditions, planets, retrogrades, eclipse/meteor/opposition calendar, constellations, asteroids, ISS, fireballs | Computed on-device (Astronomy Engine); NASA/JPL, wheretheiss.at |

## Layout

- `index.html` — the whole dashboard (markup, styles, script).
- `vendor/` — third-party libraries, bundled so nothing depends on a CDN:
  Chart.js 4.4.9 (MIT), Leaflet 1.9.4 (BSD-2), Astronomy Engine 2.1.19 (MIT),
  topojson-client 3.1.0 (ISC), and world-atlas `countries-110m.json`
  (Natural Earth, public domain) for the built-in map outline.
- `android/` — the Android app and widgets; see `android/README.md`.

Map tiles are © OpenStreetMap contributors. A few feeds (JPL asteroids and
fireballs, NHC storms) do not allow cross-site requests, so they load only
inside the Android app, which fetches them natively.
