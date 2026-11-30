<div align="center">

<img src="https://cdn.jsdelivr.net/gh/twitter/twemoji@14.0.2/assets/svg/1f1e9-1f1ea.svg" width="18" alt="DE"> <a href="CHANGELOG.md">Deutsch</a> &nbsp;·&nbsp; <img src="https://cdn.jsdelivr.net/gh/twitter/twemoji@14.0.2/assets/svg/1f1ec-1f1e7.svg" width="18" alt="GB"> <b>English</b>

<img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher.png" width="72" alt="Gimbo Galerie">

# Changelog

**Everything new in Gimbo Galerie, latest version first.**

[**Download APK**](../../releases/latest) · [**README**](README.en.md)

</div>

## 0.95 Beta
- The vault can be reset when its keys became invalid after a screen lock change

<details>
<summary><picture><img align="absmiddle" src="https://cdn.jsdelivr.net/gh/Hiarni/Gimbo-Gallery@main/docs/badges/fix-en-32.svg" alt="32 bug fixes – Show list"></picture></summary>

<br>

| Area | What is better now |
|:--|:--|
| <picture><img src="https://img.shields.io/badge/Gallery-8B5CF6?style=flat-square" alt="Gallery"></picture> | Rotating the device keeps running delete and move actions, old messages no longer reappear |
| <picture><img src="https://img.shields.io/badge/Gallery-8B5CF6?style=flat-square" alt="Gallery"></picture> | “Select all” selects and deselects exactly the visible items in filtered views |
| <picture><img src="https://img.shields.io/badge/Gallery-8B5CF6?style=flat-square" alt="Gallery"></picture> | Sharing sends videos with the right file type and is disabled above 200 items instead of failing |
| <picture><img src="https://img.shields.io/badge/Gallery-8B5CF6?style=flat-square" alt="Gallery"></picture> | One broken import no longer stops all others, the message says how many files are missing |
| <picture><img src="https://img.shields.io/badge/Gallery-8B5CF6?style=flat-square" alt="Gallery"></picture> | Delete and move explain why they cannot start right now, for example while an export runs |
| <picture><img src="https://img.shields.io/badge/Gallery-8B5CF6?style=flat-square" alt="Gallery"></picture> | Tapping the duplicate or mood search notification opens the results even when the app is already open |
| <picture><img src="https://img.shields.io/badge/Gallery-8B5CF6?style=flat-square" alt="Gallery"></picture> | Folders can be moved up and down reliably again in the album overview |
| <picture><img src="https://img.shields.io/badge/Gallery-8B5CF6?style=flat-square" alt="Gallery"></picture> | Removed imports release their access rights, reloading the library no longer drops changes |
| <picture><img src="https://img.shields.io/badge/Move-14B8A6?style=flat-square" alt="Move"></picture> | Moving asks for location access first so copies keep the original location data |
| <picture><img src="https://img.shields.io/badge/Move-14B8A6?style=flat-square" alt="Move"></picture> | Cancelled delete prompts while moving no longer leave half-finished operations behind |
| <picture><img src="https://img.shields.io/badge/Move-14B8A6?style=flat-square" alt="Move"></picture> | Resuming after a crash also uses the journal backup copy and checks access rights first |
| <picture><img src="https://img.shields.io/badge/Vault-EF4444?style=flat-square" alt="Vault"></picture> | After changing the screen lock a clear message appears instead of an error |
| <picture><img src="https://img.shields.io/badge/Vault-EF4444?style=flat-square" alt="Vault"></picture> | Encrypted copies are fully read and verified before the originals are removed |
| <picture><img src="https://img.shields.io/badge/Vault-EF4444?style=flat-square" alt="Vault"></picture> | A damaged item no longer stops import and export, it is skipped and reported |
| <picture><img src="https://img.shields.io/badge/Vault-EF4444?style=flat-square" alt="Vault"></picture> | Rotating no longer locks the vault, vault videos open their source only once |
| <picture><img src="https://img.shields.io/badge/Photo_editor-F59E0B?style=flat-square" alt="Photo editor"></picture> | Rotating and mirroring carry markups, texts, masks and perspective along |
| <picture><img src="https://img.shields.io/badge/Photo_editor-F59E0B?style=flat-square" alt="Photo editor"></picture> | The HSL sliders no longer tint grey areas |
| <picture><img src="https://img.shields.io/badge/Photo_editor-F59E0B?style=flat-square" alt="Photo editor"></picture> | A filter no longer stays highlighted after the photo was changed further |
| <picture><img src="https://img.shields.io/badge/Photo_editor-F59E0B?style=flat-square" alt="Photo editor"></picture> | Large photos adapt to the free memory, empty masks no longer have an effect |
| <picture><img src="https://img.shields.io/badge/Photo_editor-F59E0B?style=flat-square" alt="Photo editor"></picture> | The crop preview no longer shows masks |
| <picture><img src="https://img.shields.io/badge/Video_editor-EC4899?style=flat-square" alt="Video editor"></picture> | Fade in and out apply only at the start and end of the video and at the right time |
| <picture><img src="https://img.shields.io/badge/Video_editor-EC4899?style=flat-square" alt="Video editor"></picture> | The preview no longer restarts unexpectedly, captions match the preview size |
| <picture><img src="https://img.shields.io/badge/Export-3B82F6?style=flat-square" alt="Export"></picture> | Very large videos are limited to 4096 pixels on the long side instead of failing |
| <picture><img src="https://img.shields.io/badge/Export-3B82F6?style=flat-square" alt="Export"></picture> | An interrupted export can be discarded even when its journal is damaged |
| <picture><img src="https://img.shields.io/badge/Backup-10B981?style=flat-square" alt="Backup"></picture> | Backups include items in the trash and detect a backup folder that is no longer reachable |
| <picture><img src="https://img.shields.io/badge/Backup-10B981?style=flat-square" alt="Backup"></picture> | Failed backups leave no broken files behind, free space is checked first |
| <picture><img src="https://img.shields.io/badge/Backup-10B981?style=flat-square" alt="Backup"></picture> | Background backups keep running even when Android refuses the notification |
| <picture><img src="https://img.shields.io/badge/Analysis-0EA5E9?style=flat-square" alt="Analysis"></picture> | Duplicate and mood search recover from errors on their own and keep running without a notification |
| <picture><img src="https://img.shields.io/badge/Analysis-0EA5E9?style=flat-square" alt="Analysis"></picture> | Cancelling the delete prompt no longer resets the duplicate results |
| <picture><img src="https://img.shields.io/badge/Review-D946EF?style=flat-square" alt="Review"></picture> | Review decisions stay saved until the deletion is actually confirmed |
| <picture><img src="https://img.shields.io/badge/Review-D946EF?style=flat-square" alt="Review"></picture> | Videos in the review preview reliably release their player |
| <picture><img src="https://img.shields.io/badge/Trash-E5A00D?style=flat-square" alt="Trash"></picture> | Expired items are cleaned up when the trash is opened |

</details>

## 0.94 Beta
- New app icon in the style of Gimbo Launcher: white G above a photo tile with mountains and sun

## 0.93 Beta
- New app icon: photo stack with mountains and sun in front

## 0.92 Beta
- Scroll position is kept when going back: full screen, albums, folders, projects, settings

## 0.91 Beta
- Play videos directly while sorting, with sound and progress bar

## 0.90 Beta

<details>
<summary><picture><img align="absmiddle" src="https://cdn.jsdelivr.net/gh/Hiarni/Gimbo-Gallery@main/docs/badges/fix-en-2.svg" alt="2 bug fixes – Show list"></picture></summary>

<br>

| Area | What is better now |
|:--|:--|
| <picture><img src="https://img.shields.io/badge/Video_editor-EC4899?style=flat-square" alt="Video editor"></picture> | No more crash when opening the video editor |
| <picture><img src="https://img.shields.io/badge/Export-3B82F6?style=flat-square" alt="Export"></picture> | 4:1 export at 2160p with correct aspect ratio |

</details>

## 0.89 Beta
- Sorting with large swipe cards and varied feedback
- Delete moved forward in selection and full screen

## 0.88 Beta
- App icon in the style of the Gimbo family

## 0.87 Beta
- New name: Gimbo Galerie
- New exports in `Pictures/Gimbo Galerie` and `Movies/Gimbo Galerie`

## 0.86 Beta
- Sorting in the center of the navigation, favorites as a heart in the top bar

## 0.85 Beta
- Encrypted vault with device lock (AES-256-GCM)
- Duplicate and color mood search keep running in the background

## 0.84 Beta
- Modernized interface: selection, navigation, editor tabs, trash
- Sorting in landscape

## 0.83 Beta
- Select whole days with one tap
- Quick access to trash, archive, screenshots, duplicates and creative area

## 0.82 Beta
- Duplicate detection, collages, memories and color moods
- Sort mode for up to 200 files
- Live preview while editing

## 0.19 Alpha
- Full screen starts without tools, video autoplay can be turned off

## 0.18 Alpha
- Rename, copy, move and delete folders
- Video editor: rotate, mirror, crop, twelve filters, split clips

## 0.17 Alpha
- Extended sorting, album management
- Safely overwrite originals
- 33 languages

## 0.16 Alpha
- New navigation, pinch grid, archive
- Custom accent colors, 16 photo filters
- Optional folder and cloud backup, trash retention periods

## 0.15 Alpha
- Resumable transfers, ZIP archives, masks, tile export
- Video transitions, keyframes, audio tracks and overlays
