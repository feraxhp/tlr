# TLR (TuLlave Reader)

An open-source Android app to read **TuLlave** NFC transit cards and explore Bogotá's public transport (TransMilenio & SITP) on an interactive map.

Built with Kotlin and Compose Multiplatform (`:sharedUI` + `:androidApp`), styled dynamically with [`ktheme`](https://github.com/feraxhp/ktheme). Currently Android-only (NFC + MapLibre).

| NFC reader | Live map & routes | Trip planner |
| :---: | :---: | :---: |
| <img src="docs/screenshots/home.png" alt="TuLlave NFC reader screen" width="230" /> | <img src="docs/screenshots/map-live.png" alt="Interactive Bogotá map with live GTFS-RT buses" width="230" /> | <img src="docs/screenshots/trip-planner.png" alt="TransMilenio trip planner" width="230" /> |

## Features

- `NFC card reader`: scan a TuLlave card to check current balance, transaction history, and active transfer windows (remaining transfers and countdown).
- `Interactive Bogotá map`: vector map powered by MapLibre and OpenFreeMap tiles, themed to match your Material You / `ktheme` palette, with a 2D/3D buildings toggle, trunk lines, SITP zones, stations, stops, and service badges.
- `Search & trip planner`: search routes, stations, or nearby stops, and plan direct or single-transfer trips.
- `Live bus tracking`: pulls TransMilenio's GTFS-Realtime feeds (`vehiclepositions.pb` & `tripupdates.pb`) to show active buses on the map, approaching-bus segments, status/freshness pills, and routes currently without active buses.
- `Favorites`: long-press routes, stations, or transfer trips to save, rename, or remove them (with route recalculation that doesn't overwrite your saved favorite).
- `Offline cache`: stores stations, stops, zones, and trunk data locally in Room with a bundled GTFS route index and manual update / redownload controls.
- `Settings & previews`: dedicated `ktheme` appearance screen, map layer/opacity/zoom tuning with long-press live previews, GTFS-RT data-saver mode, and custom realtime server / proxy support.

## Requirements

- Android 8.0+ (`minSdk 26`, `targetSdk 36`, `compileSdk 37`)
- NFC hardware (for TuLlave card scanning; map and transit features work without NFC)
- JDK 17+ to build from source

## Build and run

Clone the repository and open it in Android Studio (run the imported `androidApp` configuration), or build from the command line:

```bash
git clone https://github.com/feraxhp/tlr.git
cd tlr

# Build debug APK
./gradlew :androidApp:assembleDebug
```

The generated APK will be at `androidApp/build/outputs/apk/debug/androidApp-debug.apk`.

To run the unit tests:

```bash
./gradlew :sharedUI:testAndroidHostTest
```

## What's next?

- [ ] Self-hosted Bogotá vector tile extract CDN _(instead of relying solely on public tile servers)_

## Credits & license

Source code is licensed under the [GNU General Public License v3.0](LICENSE).

Third-party data, fonts, and tools used by the app remain under their respective licenses (full details in [NOTICE](NOTICE)):

- `MapLibre` — vector map rendering (`BSD-2`)
- `OpenStreetMap` & `OpenFreeMap` — base cartography and vector tiles (`ODbL`)
- `TransMilenio S.A. / Datos Abiertos Bogotá` — stations, stops, GTFS static, and GTFS-Realtime data (`CC BY-SA 4.0`)
- `Geist` & `Indie Flower` — bundled typography (`SIL OFL 1.1`)
