<div align="center">

<img src="https://cdn.jsdelivr.net/gh/twitter/twemoji@14.0.2/assets/svg/1f1e9-1f1ea.svg" width="18" alt="DE"> <a href="README.md">Deutsch</a> &nbsp;·&nbsp; <img src="https://cdn.jsdelivr.net/gh/twitter/twemoji@14.0.2/assets/svg/1f1ec-1f1e7.svg" width="18" alt="GB"> <b>English</b>

<img src="docs/icon.png" width="112" alt="Gimbo Galerie">

# Gimbo Galerie

**Gallery. Editor. Your ideas.**

![Version](https://img.shields.io/badge/Version-2.28.0-5b6cff)
![Android](https://img.shields.io/badge/Android-10%2B-3ddc84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack_Compose-7f52ff?logo=kotlin&logoColor=white)
![License](https://img.shields.io/badge/License-MIT-f5a623)

[**Download APK**](../../releases/latest) · [**All versions**](../../releases) · [**Changelog**](CHANGELOG.en.md)

<sub>If Play Protect warns while installing: <i>Install anyway</i></sub>

</div>

---

Local photo and video gallery with a built-in editor. All media stays on your device.

### Sort out with a swipe

The fastest way to tidy up your gallery: swipe photo by photo, like a deck of cards.

- **Left** marks for deletion, **right** keeps, **up** makes it a favorite; what left and right do can be changed
- Its own start page with stacks: newest, blurry photos, screenshots, old screenshots, videos, largest files, "On this day", oldest, random or any album; space hogs show right away how much room they take
- Stamps, a short vibration and a counter for the space you free up; videos play with sound; undo at any time or "Continue later" right where you left off
- Nothing is deleted until you confirm the list at the end

<div align="center">

| Sort out | Photos | Albums | Editor |
| :---: | :---: | :---: | :---: |
| <img src=".github/screenshots/aussortieren.webp" width="200" alt="Sort out"> | <img src=".github/screenshots/fotos.webp" width="200" alt="Photos"> | <img src=".github/screenshots/alben.webp" width="200" alt="Albums"> | <img src=".github/screenshots/editor.webp" width="200" alt="Editor"> |

</div>

## Features

| Area | Content |
| :--- | :--- |
| **Gallery** | Zoomable grid with "Today", "Yesterday" and a date that follows the scroll, a handle at the edge to jump through the whole library with a month label, top bar hides while scrolling, search with suggestions (also finds albums and folders), favorites, archive, trash with undo; full-screen view with a photo strip and slideshow, swipe down to close; "On this day" widget |
| **Albums** | Custom albums and device folders with one large cover (the newest photo or one you pick); their own sort order by newest, name, count or custom order; quick access with tiles you can show, hide, reorder and pin your own albums to; every section collapsible |
| **Sort out** | Card deck with swipes left, right and up; stacks by newest, blurry photos, screenshots, videos, largest files, "On this day", oldest, shuffle or album; videos with sound (can be turned off); undo, "Continue later", summary at the end; controls left and right in landscape |
| **Photo editor** | Light, color, tone curves, HSL, masks, details, crop with perspective, text, brush, shapes and arrows, pixelate and cover, clone and repair brush, content-aware repair, layers, filters; batch editing; export as JPEG or PNG up to 16384 px, with or without camera and location data |
| **Video editor** | Trimming, multiple clips with crossfades, fade in and out, speed, volume and music, text and overlays, crop, rotate and flip, color; export up to 4K |
| **Tidy up and storage** | Duplicates (identical files and similar photos, optionally keeping the sharpest), storage overview with used space, file tools to copy, move and rename folders; collages, memories, color moods |
| **Security** | Encrypted vault with device lock, also straight from other apps via "Share"; share photos without location; safe overwrite that declines lossy cases (HDR, motion photos, wide gamut); project backups, ZIP archive with locations, optional cloud or folder backup |
| **Appearance** | Light, dark or pure black for OLED, accent or system colors, compact, standard or airy thumbnails, text size, bottom bar labels, video length and date headers on or off; tablet and landscape with a side rail, nothing hidden by the notch or system bars; settings with search |
| **Gestures** | Your choice: swiping up and down and double tapping in the viewer, swiping up while sorting out; pinching the columns and drag-select can each be turned off |
| **Android** | Works as the default gallery for "Open with", "Share to", photo picking and "Use as" (wallpaper, contact photo); background tasks with progress and notifications; all permissions asked once on first start, delete and overwrite without asking from Android 12 |
| **Updates** | Checks for new versions on request and installs them without asking from Android 12; "What's new" for the current version in the settings; the update file is deleted afterwards (or kept in Downloads/Gimbo if you like) |
| **Languages** | German and English, selectable in the app under Settings → Language; other system languages show English |

Completely free: no ads, no purchases, no accounts, no telemetry. The app only asks GitHub for updates, which can be turned off under Settings → Updates; "What's new" lives there too.

## Build

Requirements: JDK 17 to 24 (Gradle 8.13 does not run on newer versions), Android SDK 36 with Build Tools 36.0.0, SDK path in `local.properties`.

```sh
./gradlew assembleDebug
./gradlew testDebugUnitTest lintDebug
python3 scripts/package_release.py
```

| Variant | Command |
| :--- | :--- |
| Debug APK | `./gradlew assembleDebug` |
| Release bundle | `./gradlew bundleRelease` |
| Check translations | `python3 scripts/check_translations.py` |

## Project

- App ID: `dev.hiarni.gimbo.gallery`
- Kotlin, Jetpack Compose, Material 3, Room, WorkManager, Media3

<p align="center"><img src="docs/banner.png" width="760" alt="Gimbo Galerie"></p>

## License and legal

- **License:** [MIT](LICENSE) © 2026 Hiarni
- **Third parties:** [THIRD-PARTY-NOTICES.txt](THIRD-PARTY-NOTICES.txt), license texts in [LICENSES](LICENSES); in the app under Settings → Open-source licenses
- **Privacy:** [PRIVACY.en.md](PRIVACY.en.md)
- Android is a trademark of Google LLC.

<div align="center">

© 2026 Hiarni

</div>
