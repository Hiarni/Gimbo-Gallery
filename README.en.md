<div align="center">

<img src="https://cdn.jsdelivr.net/gh/twitter/twemoji@14.0.2/assets/svg/1f1e9-1f1ea.svg" width="18" alt="DE"> <a href="README.md">Deutsch</a> &nbsp;·&nbsp; <img src="https://cdn.jsdelivr.net/gh/twitter/twemoji@14.0.2/assets/svg/1f1ec-1f1e7.svg" width="18" alt="GB"> <b>English</b>

<img src="docs/icon.png" width="112" alt="Gimbo Galerie">

# Gimbo Galerie

**Gallery. Editor. Your ideas.**

![Version](https://img.shields.io/github/v/release/Hiarni/Gimbo-Gallery?label=Version&color=5b6cff)
![Android](https://img.shields.io/badge/Android-10%2B-3ddc84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack_Compose-7f52ff?logo=kotlin&logoColor=white)
![License](https://img.shields.io/badge/License-GPL--3.0-f5a623)

[**Download APK**](../../releases/latest) · [**All versions**](../../releases) · [**Changelog**](CHANGELOG.en.md)

<sub>If Play Protect warns while installing: <i>Install anyway</i></sub>

</div>

---

Local photo and video gallery with an editor. All media stay on the device.

## Quick start

1. Download and install the [APK](../../releases/latest).
2. On first start, allow all permissions once; after that the app does not ask again.
3. The app tells you about new versions on its own and installs them without asking from Android 12.

## Highlight: sort out by swiping

Swipe photo by photo like a card deck: **left** marks for deletion, **right** keeps, **up** makes a favorite, every direction can be set freely.

- **Burst shots as one card:** the sharpest photo is already picked, the rest goes with one swipe
- **Scrub through videos:** a bar to drag and 10-second jumps, without the card swiping along
- Stacks by newest, oldest, random, month, blurry photos, screenshots, videos, largest files, "On this day" or album, showing how much space you free
- A tally of how much space you freed each month; start right from the status bar with the quick settings tile
- Undo and "Continue later" at any time; nothing is deleted until you confirm at the end

<div align="center">

| Sort out | Bursts | Scrub videos | Duplicates | Photos |
| :---: | :---: | :---: | :---: | :---: |
| <img src=".github/screenshots/aussortieren.webp" width="160" alt="Sort out"> | <img src=".github/screenshots/serien.webp" width="160" alt="Bursts"> | <img src=".github/screenshots/aussortieren-video.webp" width="160" alt="Scrub a video while sorting"> | <img src=".github/screenshots/duplikate.webp" width="160" alt="Duplicates"> | <img src=".github/screenshots/fotos.webp" width="160" alt="Photos"> |

| Photo editor | Crop | Video editor | Save | Projects |
| :---: | :---: | :---: | :---: | :---: |
| <img src=".github/screenshots/editor.webp" width="160" alt="Photo editor: adjust with a single slider"> | <img src=".github/screenshots/zuschneiden.webp" width="160" alt="Photo editor: crop"> | <img src=".github/screenshots/videoeditor.webp" width="160" alt="Video editor with two clips"> | <img src=".github/screenshots/speichern.webp" width="160" alt="Save as a copy or over the original"> | <img src=".github/screenshots/projekte.webp" width="160" alt="Projects"> |

| Albums | Large view | Creative | Files | Settings |
| :---: | :---: | :---: | :---: | :---: |
| <img src=".github/screenshots/alben.webp" width="160" alt="Albums"> | <img src=".github/screenshots/grossansicht.webp" width="160" alt="Large view"> | <img src=".github/screenshots/kreativ.webp" width="160" alt="Creative"> | <img src=".github/screenshots/dateien.webp" width="160" alt="Files"> | <img src=".github/screenshots/einstellungen.webp" width="160" alt="Settings"> |

<img src=".github/screenshots/querformat.webp" width="560" alt="Landscape: trash with the confirmation before emptying">

</div>

## Features

| Area | What it does |
| :--- | :--- |
| **Gallery** | Zoomable grid with sharp previews that are kept for fast scrolling, month overview by pinching, search by name, album and date, favorites, archive, single files linked in from elsewhere, trash with large view, groups by expiry and sorting |
| **Fast scrolling** | A bar at the edge in every long list: photos, albums, duplicates, files, projects, trash and vault; with the date in the photo overview |
| **Large view** | Zoom, slideshow, Motion Photo playback, HDR photos at full brightness (from Android 14), videos with a bar and 10-second jumps, details on file, camera and format |
| **Albums** | Custom albums and device folders, own sort order and covers, quick access |
| **Photo editor** | Four areas below the picture: crop, adjust, filters and mark up, with round tools and a single slider. Light, color, curves, masks, crop with perspective, text, brush, pixelate, retouch and layers; hold the picture to see the original; edit up to 100 photos at once with the same template |
| **Video editor** | Same layout as the photo editor, with a preview for one clip or the whole video. Trimming, up to 20 clips with transitions, speed, music and further audio tracks, text and images over the video, motion by keyframes, color and filters, save a still image as a photo |
| **Saving** | One button for both editors: as a copy or over the original; format, size and metadata or resolution and quality unfold when needed |
| **Projects** | Edits save themselves and can be continued later, renamed and used as a template |
| **Creative** | Collages of 2 to 9 photos, look-backs by month and "On this day", photos by color mood and moodboards made from them |
| **Duplicates** | Find identical and, if you like, similar photos: surplus identical copies are already marked, two taps are enough, every file shows its folder, favorites always stay. A copy that only lacks where it was taken counts as similar, not identical. Each further search only checks what is new or changed |
| **Tidy up** | A file view of its own for folders: create, copy, move, rename, delete; change the capture date (also from the file name) |
| **Security** | Encrypted vault, also directly via "Share" from other apps, share without location and shrunk |
| **Backup** | Projects, albums and favorites as a small file, also for another phone; everything including originals as a ZIP; photos and videos into a cloud folder on their own, if you like only on unmetered connections or while charging |
| **Handling** | Configurable gestures, light (default), dark or black, accent color, text size, tablet and landscape including notches, searchable settings sorted by topic, notices for updates and problems |
| **Android** | Default gallery for "Open with", "Share", photo picking and "Use as"; "On this day" and "Random photo" widgets; German and English |

## What works, what doesn't

- **Android 10 or newer**, phone and tablet.
- Photos as JPEG or PNG up to 16384 px, videos up to 4K.
- Overwriting refuses photos that would lose data (HDR, motion photos, wide color gamut); save as a copy instead.
- The capture date can be changed for JPEG, PNG, WebP and MP4, not for HEIC or GIF.
- A custom order exists for albums, not for the photo overview.
- No cloud service of its own: backups go to a folder Android offers, such as Google Drive or an SD card.

## You can rely on it

- Nothing is deleted without confirmation: you see the count and size first and can check every item and deselect single ones. Deleted items go to the trash first, whole folders included, and can be undone right afterwards.
- Overwriting backs up the original first and restores it after an error.
- When moving, the original is only deleted once the copy is safely stored.
- Export, copying, moving, backup and vault continue where they stopped after an interruption or restart. A full storage pauses the task instead of leaving anything half done.
- Updates carry two signatures: the app only installs packages whose checksum is signed with the Gimbo release key, and Android also checks the APK signature. An update waits until export, copying, backup or vault work is done. More than 1000 automated tests run on every change.
- No account, no ads, no telemetry. The app only connects to GitHub (updates), which you can turn off under Settings → Update & info.

<p align="center"><img src="docs/banner.png" width="760" alt="Gimbo Gallery"></p>

## License

[GPL-3.0](LICENSE), without warranty: modified versions may only be shared with their source code and under the same license. Versions up to 2.31.0 remain MIT. Includes AndroidX, Jetpack Compose, Media3, Coil and other libraries (Apache-2.0) and the Inter typeface (OFL-1.1), whose terms apply; list in [THIRD-PARTY-NOTICES.txt](THIRD-PARTY-NOTICES.txt). Use only with your own media or with permission. [Privacy](PRIVACY.en.md). Android is a trademark of Google LLC.

## Building

JDK 17 to 24, Android SDK 36 with Build Tools 36.0.0, SDK path in `local.properties`:

```sh
./gradlew assembleDebug testDebugUnitTest lintDebug
python3 scripts/check_translations.py
```

<div align="center">

© 2026 Hiarni

</div>
