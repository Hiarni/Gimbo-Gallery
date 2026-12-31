<div align="center">

<img src="https://cdn.jsdelivr.net/gh/twitter/twemoji@14.0.2/assets/svg/1f1e9-1f1ea.svg" width="18" alt="DE"> <a href="CHANGELOG.md">Deutsch</a> &nbsp;·&nbsp; <img src="https://cdn.jsdelivr.net/gh/twitter/twemoji@14.0.2/assets/svg/1f1ec-1f1e7.svg" width="18" alt="GB"> <b>English</b>

<img src="docs/icon.png" width="72" alt="Gimbo Galerie">

# Changelog

**Everything new in Gimbo Galerie, latest version first.**

[**Download APK**](../../releases/latest) · [**README**](README.en.md)

</div>

## 2.55.0

- Saving, overwriting, video export and collages work again on Android 15 and 16
- Photo editor rebuilt: four areas instead of a long tab bar, round tools with a single slider and a larger picture
- Video editor with the same layout: clips, crop, adjust, filters and audio always in the same place, preview for one clip or the whole video
- One save button: as a copy or over the original, with format, size and metadata only when you need them
- The light design is now the default; your own choice stays

<details>
<summary><picture><img align="absmiddle" src="https://cdn.jsdelivr.net/gh/Hiarni/Gimbo-Gallery@main/docs/badges/fix-en-13.svg" alt="13 bug fixes – Show list"></picture></summary>

<br>

| Area | What is better now |
|:--|:--|
| <picture><img src="https://img.shields.io/badge/Export-3B82F6?style=flat-square" alt="Export"></picture> | A failed export no longer blocks new ones; if one is still waiting, the editor offers to resume or discard it |
| <picture><img src="https://img.shields.io/badge/Export-3B82F6?style=flat-square" alt="Export"></picture> | When an export fails, the message states the reason and no longer covers the tools |
| <picture><img src="https://img.shields.io/badge/Export-3B82F6?style=flat-square" alt="Export"></picture> | Resuming an interrupted overwrite notices if the project was edited in the meantime |
| <picture><img src="https://img.shields.io/badge/Export-3B82F6?style=flat-square" alt="Export"></picture> | If overwriting an original fails, the open project keeps saving every change afterwards |
| <picture><img src="https://img.shields.io/badge/Photo_editor-F59E0B?style=flat-square" alt="Photo editor"></picture> | The crop frame turns with the picture, and its corners can be grabbed completely |
| <picture><img src="https://img.shields.io/badge/Photo_editor-F59E0B?style=flat-square" alt="Photo editor"></picture> | A PNG can be overwritten even if JPEG is selected for copies |
| <picture><img src="https://img.shields.io/badge/Video_editor-EC4899?style=flat-square" alt="Video editor"></picture> | The preview is no longer cut off or black when the video is paused and the area or orientation changes |
| <picture><img src="https://img.shields.io/badge/Video_editor-EC4899?style=flat-square" alt="Video editor"></picture> | Fading sound in and out also applies to music and extra audio tracks |
| <picture><img src="https://img.shields.io/badge/Video_editor-EC4899?style=flat-square" alt="Video editor"></picture> | Added clips, music and pictures are no longer lost when you turn the phone while they load; saving waits until they are ready |
| <picture><img src="https://img.shields.io/badge/Video_editor-EC4899?style=flat-square" alt="Video editor"></picture> | Transitions, music, layers, keyframes and boosted sound always show up in the preview |
| <picture><img src="https://img.shields.io/badge/Video_editor-EC4899?style=flat-square" alt="Video editor"></picture> | When a video used as a clip in the open project is overwritten, the project keeps the uncut original |
| <picture><img src="https://img.shields.io/badge/Video_editor-EC4899?style=flat-square" alt="Video editor"></picture> | If a clip is missing or a video is too short, the editor says so, and the preview recovers by itself |
| <picture><img src="https://img.shields.io/badge/Controls-6366F1?style=flat-square" alt="Controls"></picture> | The permission request on first start uses the colors and typeface of the app |

</details>

## 2.54.1
- Duplicates: a copy that only lacks where it was taken no longer counts as identical and is no longer marked for deletion

<details>
<summary><picture><img align="absmiddle" src="https://cdn.jsdelivr.net/gh/Hiarni/Gimbo-Gallery@main/docs/badges/fix-en-2.svg" alt="2 bug fixes – Show list"></picture></summary>

<br>

| Area | What is better now |
|:--|:--|
| <picture><img src="https://img.shields.io/badge/Duplicates-F97316?style=flat-square" alt="Duplicates"></picture> | If location access is missing, the search asks for it. Without it, nothing is marked by itself, and a note explains why |
| <picture><img src="https://img.shields.io/badge/Gallery-8B5CF6?style=flat-square" alt="Gallery"></picture> | If another app rotates a photo inside the file unnoticed, the overview shows the new orientation after a day at the latest |

</details>

## 2.54.0

- Scrub videos while sorting: a bar to drag and 10-second jumps, without the card swiping along
- Duplicates are found several times faster: each further search only checks what is new or changed
- Clearing duplicates is easier: surplus identical copies are already marked, two taps are enough, and every file shows its folder
- A bar at the edge for fast scrolling in every long list, including duplicates

<details>
<summary><picture><img align="absmiddle" src="https://cdn.jsdelivr.net/gh/Hiarni/Gimbo-Gallery@main/docs/badges/fix-en-11.svg" alt="11 bug fixes – Show list"></picture></summary>

<br>

| Area | What is better now |
|:--|:--|
| <picture><img src="https://img.shields.io/badge/Gallery-8B5CF6?style=flat-square" alt="Gallery"></picture> | If another app rotates a photo and keeps its date and size, the overview shows the new orientation right away |
| <picture><img src="https://img.shields.io/badge/Gallery-8B5CF6?style=flat-square" alt="Gallery"></picture> | Previews of photos deleted by another app are removed within about a day, even while the gallery stays closed |
| <picture><img src="https://img.shields.io/badge/Controls-6366F1?style=flat-square" alt="Controls"></picture> | Buttons and bars sit exactly above the Android navigation bar everywhere, neither beneath it nor with a doubled gap |
| <picture><img src="https://img.shields.io/badge/Vault-EF4444?style=flat-square" alt="Vault"></picture> | Vault errors stay visible after locking, truncated shared files are refused, photos taken out keep their date |
| <picture><img src="https://img.shields.io/badge/Move-14B8A6?style=flat-square" alt="Move"></picture> | A changed file no longer holds up the others while moving; interrupted moves resume cleanly and only report completion once the originals are gone |
| <picture><img src="https://img.shields.io/badge/Photo_editor-F59E0B?style=flat-square" alt="Photo editor"></picture> | Overwriting the original keeps newer versions, carries over time zone and XMP data, and projects keep their source |
| <picture><img src="https://img.shields.io/badge/Photo_editor-F59E0B?style=flat-square" alt="Photo editor"></picture> | Projects whose image was chosen through “Downloads” also keep their source when overwriting; an interrupted overwrite can always be resumed or discarded |
| <picture><img src="https://img.shields.io/badge/Duplicates-F97316?style=flat-square" alt="Duplicates"></picture> | Favorites are never marked for deletion, deleted copies leave the list right away, and a cancelled selection stays cancelled |
| <picture><img src="https://img.shields.io/badge/Backup-10B981?style=flat-square" alt="Backup"></picture> | New project backups find the right photos on another phone and never show someone else's; favorites, archived photos and dates come along |
| <picture><img src="https://img.shields.io/badge/Backup-10B981?style=flat-square" alt="Backup"></picture> | If access to photos or their location is missing, the backup says so instead of just reporting success |
| <picture><img src="https://img.shields.io/badge/Move-14B8A6?style=flat-square" alt="Move"></picture> | After an interruption all moved photos keep favorite, album and project, even with thousands |

</details>

## 2.53.0
- New "photo stack" app icon in the style of the Gimbo family
- Photo overview is faster and uses less power: finished previews are kept, so scrolling back and reopening no longer read the large originals every time
- The app starts faster

<details>
<summary><picture><img align="absmiddle" src="https://cdn.jsdelivr.net/gh/Hiarni/Gimbo-Gallery@main/docs/badges/fix-en-4.svg" alt="4 bug fixes – Show list"></picture></summary>

<br>

| Area | What is better now |
|:--|:--|
| <picture><img src="https://img.shields.io/badge/Background-0F766E?style=flat-square" alt="Background"></picture> | Exports, transfers, backups and vault imports reliably remember their progress even while the app is reading it |
| <picture><img src="https://img.shields.io/badge/Vault-EF4444?style=flat-square" alt="Vault"></picture> | Files shared to the vault no longer leave an unencrypted copy behind if the app is closed before importing |
| <picture><img src="https://img.shields.io/badge/Vault-EF4444?style=flat-square" alt="Vault"></picture> | A second share to the vault fully replaces the first one, even after rotating |
| <picture><img src="https://img.shields.io/badge/Sharing-DB2777?style=flat-square" alt="Sharing"></picture> | Copies made for sharing are deleted after a day even if nothing else is shared |

</details>

## 2.52.1
- Permanent deletion checks before every step what is still in the trash: anything restored in the meantime is kept
- Moving deletes the original only once the copy is safely written to storage, and asks if something goes wrong
- Sharing into the vault keeps the location

<details>
<summary><picture><img align="absmiddle" src="https://cdn.jsdelivr.net/gh/Hiarni/Gimbo-Gallery@main/docs/badges/fix-en-17.svg" alt="17 bug fixes – Show list"></picture></summary>

<br>

| Area | What is better now |
|:--|:--|
| <picture><img src="https://img.shields.io/badge/Trash-E5A00D?style=flat-square" alt="Trash"></picture> | A photo restored from the trash while the delete question is still open is no longer deleted along with the rest |
| <picture><img src="https://img.shields.io/badge/Trash-E5A00D?style=flat-square" alt="Trash"></picture> | Trash viewer: after deleting a zoomed photo you can keep swiping, even if a video follows |
| <picture><img src="https://img.shields.io/badge/Trash-E5A00D?style=flat-square" alt="Trash"></picture> | Videos without a preview image are no longer shown as unavailable in the trash |
| <picture><img src="https://img.shields.io/badge/Trash-E5A00D?style=flat-square" alt="Trash"></picture> | The trash keeps its header and menu while reloading |
| <picture><img src="https://img.shields.io/badge/Trash-E5A00D?style=flat-square" alt="Trash"></picture> | The trash reminder is no longer lost while the editor or vault is open |
| <picture><img src="https://img.shields.io/badge/Trash-E5A00D?style=flat-square" alt="Trash"></picture> | When deleting more than 2000 items, anything restored in between is kept as well |
| <picture><img src="https://img.shields.io/badge/Trash-E5A00D?style=flat-square" alt="Trash"></picture> | If a deletion does not happen because the device was rotated or nothing is left in the trash, the app says so |
| <picture><img src="https://img.shields.io/badge/Move-14B8A6?style=flat-square" alt="Move"></picture> | Moving deletes the original only once the copy is safely written to storage |
| <picture><img src="https://img.shields.io/badge/Move-14B8A6?style=flat-square" alt="Move"></picture> | Copying folders: resuming or discarding no longer deletes a finished copy whose original is already gone |
| <picture><img src="https://img.shields.io/badge/Move-14B8A6?style=flat-square" alt="Move"></picture> | If the check or the delete request fails while moving, the app asks instead of silently just copying |
| <picture><img src="https://img.shields.io/badge/Files-14B8A6?style=flat-square" alt="Files"></picture> | If the media library does not respond while deleting a folder, the app stops instead of only offering permanent deletion |
| <picture><img src="https://img.shields.io/badge/Files-14B8A6?style=flat-square" alt="Files"></picture> | Renaming in “Files” keeps the remembered capture date |
| <picture><img src="https://img.shields.io/badge/Vault-EF4444?style=flat-square" alt="Vault"></picture> | Sharing into the vault keeps the location; if the permission is missing, the app asks first |
| <picture><img src="https://img.shields.io/badge/Gallery-8B5CF6?style=flat-square" alt="Gallery"></picture> | Android 10: when only some items were deleted, only the matching message appears |
| <picture><img src="https://img.shields.io/badge/Settings-64748B?style=flat-square" alt="Settings"></picture> | Gesture choices no longer squeeze their title on narrow screens or with large text |
| <picture><img src="https://img.shields.io/badge/Settings-64748B?style=flat-square" alt="Settings"></picture> | Settings open again without the last search and with groups collapsed |
| <picture><img src="https://img.shields.io/badge/Settings-64748B?style=flat-square" alt="Settings"></picture> | On large screens in landscape, the space beside the camera is no longer doubled |

</details>

## 2.52.0
- Deleting now always asks: with the "Manage media" permission Android no longer asks, so the gallery shows its own short question with a preview
- Settings reorganized: four topics instead of twelve separate cards, only one group is open, its content scrolls into view by itself, and search still finds every option
- The bottom bar stays visible in the settings, and on tablets and in landscape the settings have their own entry in the side bar
- A short tick when switching pages and choosing options in the settings, and pages fade in gently

<details>
<summary><picture><img align="absmiddle" src="https://cdn.jsdelivr.net/gh/Hiarni/Gimbo-Gallery@main/docs/badges/fix-en-2.svg" alt="2 bug fixes – Show list"></picture></summary>

<br>

| Area | What is better now |
|:--|:--|
| <picture><img src="https://img.shields.io/badge/Vault-EF4444?style=flat-square" alt="Vault"></picture> | “Discard task” now asks before shared copies are deleted |
| <picture><img src="https://img.shields.io/badge/Settings-64748B?style=flat-square" alt="Settings"></picture> | Sliders for days and hours show whole numbers instead of “30.00” |

</details>

## 2.51.0
- Change the capture date, for one photo or video or for many at once, optionally from the file name; the date is stored in the file and applies in other apps too
- Save a still image from a video as a photo, in full resolution
- New trash: grouped by "Expiring soon" and "Later", a tap opens the picture large, a long press selects, "Empty" sits at the top
- Deleting asks briefly and clearly, with preview, count and size, and can be undone after sorting out and for duplicates too
- Deleting a folder moves photos and videos to the trash, other files are only removed if you tick them
- Light design is clearer and easier to read, labels and bars also fit small phones and tablets
- Trash, archive and duplicates show how many items they hold in the shortcuts, the menu and the settings
- Moving takes projects, unfinished edits, favorites, albums and the date along, even after an interruption
- Very large libraries stay smooth, and the cloud backup keeps track of up to 100,000 photos and videos

<details>
<summary><picture><img align="absmiddle" src="https://cdn.jsdelivr.net/gh/Hiarni/Gimbo-Gallery@main/docs/badges/fix-en-43.svg" alt="43 bug fixes – Show list"></picture></summary>

<br>

| Area | What is better now |
|:--|:--|
| <picture><img src="https://img.shields.io/badge/Gallery-8B5CF6?style=flat-square" alt="Gallery"></picture> | Very large libraries sort in the background, filters and leaving the full view respond at once |
| <picture><img src="https://img.shields.io/badge/Gallery-8B5CF6?style=flat-square" alt="Gallery"></picture> | Sorting from the settings no longer stalls very large libraries |
| <picture><img src="https://img.shields.io/badge/Full_view-0EA5E9?style=flat-square" alt="Full view"></picture> | A tile or notification over an externally opened image no longer closes the app, open errors are always shown |
| <picture><img src="https://img.shields.io/badge/Full_view-0EA5E9?style=flat-square" alt="Full view"></picture> | Motion photos pause while the app is in the background |
| <picture><img src="https://img.shields.io/badge/Full_view-0EA5E9?style=flat-square" alt="Full view"></picture> | Clock and battery are readable over the full view in the light theme |
| <picture><img src="https://img.shields.io/badge/Albums-10B981?style=flat-square" alt="Albums"></picture> | Long press works at tile edges, an emptied folder returns to albums, selection is announced |
| <picture><img src="https://img.shields.io/badge/Duplicates-F97316?style=flat-square" alt="Duplicates"></picture> | Duplicates and color moods can be analysed at the same time |
| <picture><img src="https://img.shields.io/badge/Duplicates-F97316?style=flat-square" alt="Duplicates"></picture> | A duplicate check interrupted by rotation is reported |
| <picture><img src="https://img.shields.io/badge/Sorting_out-D946EF?style=flat-square" alt="Sorting out"></picture> | “Favorite” never removes an existing favorite |
| <picture><img src="https://img.shields.io/badge/Sorting_out-D946EF?style=flat-square" alt="Sorting out"></picture> | A sharpness suggestion during a swipe no longer freezes the card or swaps the photo |
| <picture><img src="https://img.shields.io/badge/Ideas-A855F7?style=flat-square" alt="Ideas"></picture> | Very large collections no longer reopen as an untitled page |
| <picture><img src="https://img.shields.io/badge/Editor-F59E0B?style=flat-square" alt="Editor"></picture> | Overwriting: cancelling right after resuming always restores the original first |
| <picture><img src="https://img.shields.io/badge/Editor-F59E0B?style=flat-square" alt="Editor"></picture> | Open dialogs, typed text and the file picker result survive rotation |
| <picture><img src="https://img.shields.io/badge/Editor-F59E0B?style=flat-square" alt="Editor"></picture> | Thick strokes only disappear on crop once their edge is outside too |
| <picture><img src="https://img.shields.io/badge/Editor-F59E0B?style=flat-square" alt="Editor"></picture> | Filter strength blends with the original look, not the previous filter |
| <picture><img src="https://img.shields.io/badge/Editor-F59E0B?style=flat-square" alt="Editor"></picture> | The slider number input and collage dialogs stay open when rotating |
| <picture><img src="https://img.shields.io/badge/Editor-F59E0B?style=flat-square" alt="Editor"></picture> | Repair at partial opacity is even along long strokes |
| <picture><img src="https://img.shields.io/badge/Editor-F59E0B?style=flat-square" alt="Editor"></picture> | Repair in large exports no longer fills from the object being removed, even when outlining it first |
| <picture><img src="https://img.shields.io/badge/Videos-EC4899?style=flat-square" alt="Videos"></picture> | Audio fades run evenly across cuts, mirrored videos rotate the right way, audio tracks keep their length while dragging, the last crossfade frame is no longer black |
| <picture><img src="https://img.shields.io/badge/Videos-EC4899?style=flat-square" alt="Videos"></picture> | Imports continue when switching tools; tapping a keyframe again jumps back to it |
| <picture><img src="https://img.shields.io/badge/Sharing-DB2777?style=flat-square" alt="Sharing"></picture> | Sharing without location also works with very long file names |
| <picture><img src="https://img.shields.io/badge/Sharing-DB2777?style=flat-square" alt="Sharing"></picture> | The hint when picking photos for other apps stays readable with large text |
| <picture><img src="https://img.shields.io/badge/Sharing-DB2777?style=flat-square" alt="Sharing"></picture> | The title is fully readable when picking photos for other apps |
| <picture><img src="https://img.shields.io/badge/Files-14B8A6?style=flat-square" alt="Files"></picture> | Projects, unfinished edits, favorites and albums follow moved media, even after an interrupted move |
| <picture><img src="https://img.shields.io/badge/Files-14B8A6?style=flat-square" alt="Files"></picture> | Copying a folder can resume even if files were deleted meanwhile or the target reports another file type |
| <picture><img src="https://img.shields.io/badge/Files-14B8A6?style=flat-square" alt="Files"></picture> | Cloud folders that are still loading no longer look empty and complete by themselves |
| <picture><img src="https://img.shields.io/badge/Files-14B8A6?style=flat-square" alt="Files"></picture> | Save and confirm are no longer silently lost while loading |
| <picture><img src="https://img.shields.io/badge/Files-14B8A6?style=flat-square" alt="Files"></picture> | Declining Android's delete dialog now asks what to do with the copies |
| <picture><img src="https://img.shields.io/badge/Files-14B8A6?style=flat-square" alt="Files"></picture> | Declining midway through deletion on Android 10 now asks about the remaining originals |
| <picture><img src="https://img.shields.io/badge/Files-14B8A6?style=flat-square" alt="Files"></picture> | A project that is open while its media move follows along and stays editable |
| <picture><img src="https://img.shields.io/badge/Files-14B8A6?style=flat-square" alt="Files"></picture> | Pictures without a capture date keep their date when moved instead of jumping to today, in the widgets too |
| <picture><img src="https://img.shields.io/badge/Vault-EF4444?style=flat-square" alt="Vault"></picture> | Screenshots work again after closing the vault, running tasks no longer report false errors |
| <picture><img src="https://img.shields.io/badge/Vault-EF4444?style=flat-square" alt="Vault"></picture> | The list is complete even if a task ends right while unlocking |
| <picture><img src="https://img.shields.io/badge/Vault-EF4444?style=flat-square" alt="Vault"></picture> | Other apps can no longer point the gallery at its internal files |
| <picture><img src="https://img.shields.io/badge/Cloud_backup-0284C7?style=flat-square" alt="Cloud backup"></picture> | Cloud backup no longer treats moved files as deleted |
| <picture><img src="https://img.shields.io/badge/Cloud_backup-0284C7?style=flat-square" alt="Cloud backup"></picture> | Copies in a backup folder on the device or SD card are no longer backed up again each time |
| <picture><img src="https://img.shields.io/badge/Cloud_backup-0284C7?style=flat-square" alt="Cloud backup"></picture> | Backup without photo access reports an error instead of success |
| <picture><img src="https://img.shields.io/badge/Cloud_backup-0284C7?style=flat-square" alt="Cloud backup"></picture> | The deletion review stays open when rotating |
| <picture><img src="https://img.shields.io/badge/Cloud_backup-0284C7?style=flat-square" alt="Cloud backup"></picture> | Backup keeps track of up to 100,000 photos and videos instead of 30,000 |
| <picture><img src="https://img.shields.io/badge/Cloud_backup-0284C7?style=flat-square" alt="Cloud backup"></picture> | Copies renamed or changed outside the app are kept and no longer block the deletion review |
| <picture><img src="https://img.shields.io/badge/Cloud_backup-0284C7?style=flat-square" alt="Cloud backup"></picture> | After switching the backup folder, old copies on the device are not backed up again |
| <picture><img src="https://img.shields.io/badge/Backup-6366F1?style=flat-square" alt="Backup"></picture> | The import limit also applies when restoring to a USB stick |
| <picture><img src="https://img.shields.io/badge/Updates-2563EB?style=flat-square" alt="Updates"></picture> | A cancelled old installation no longer disturbs the new one |

</details>

## 2.50.2
- “Share without location” now fully removes the location from PNG and WebP images too
- Moving through “Files” keeps favourites, archive, albums, album covers and the cloud copy
- Archive, backup and vault carry on or report the reason with full storage, unreadable or very large files instead of failing

<details>
<summary><picture><img align="absmiddle" src="https://cdn.jsdelivr.net/gh/Hiarni/Gimbo-Gallery@main/docs/badges/fix-en-39.svg" alt="39 bug fixes – Show list"></picture></summary>

<br>

| Area | What is better now |
|:--|:--|
| <picture><img src="https://img.shields.io/badge/Gallery-8B5CF6?style=flat-square" alt="Gallery"></picture> | Sorting, album choice, custom colour and the start page are fully usable in landscape |
| <picture><img src="https://img.shields.io/badge/Full_view-0EA5E9?style=flat-square" alt="Full view"></picture> | Swipe gestures for favourite and archive also work if the picture was touched before the library had loaded |
| <picture><img src="https://img.shields.io/badge/Albums-10B981?style=flat-square" alt="Albums"></picture> | A chosen album cover is kept after its photo is moved |
| <picture><img src="https://img.shields.io/badge/Albums-10B981?style=flat-square" alt="Albums"></picture> | Large albums no longer slow down the interface |
| <picture><img src="https://img.shields.io/badge/Duplicates-F97316?style=flat-square" alt="Duplicates"></picture> | A copy in the trash no longer counts as the kept one when removing duplicates, so the last photo is always preserved |
| <picture><img src="https://img.shields.io/badge/Duplicates-F97316?style=flat-square" alt="Duplicates"></picture> | Marks are kept when Android ends the app in the background |
| <picture><img src="https://img.shields.io/badge/Duplicates-F97316?style=flat-square" alt="Duplicates"></picture> | The selection buttons only affect what the filter shows and keep other marks |
| <picture><img src="https://img.shields.io/badge/Duplicates-F97316?style=flat-square" alt="Duplicates"></picture> | The search also starts if you rotate while being asked about notifications |
| <picture><img src="https://img.shields.io/badge/Ideas-A855F7?style=flat-square" alt="Ideas"></picture> | A chosen collection opens in front of trash, settings and files instead of behind them |
| <picture><img src="https://img.shields.io/badge/Ideas-A855F7?style=flat-square" alt="Ideas"></picture> | An open collage is kept when a widget opens a photo on top of it |
| <picture><img src="https://img.shields.io/badge/Editor-F59E0B?style=flat-square" alt="Editor"></picture> | Overwriting PNG images keeps the capture date, location and camera |
| <picture><img src="https://img.shields.io/badge/Editor-F59E0B?style=flat-square" alt="Editor"></picture> | Arrows keep their direction when resized, and straight arrows no longer vanish |
| <picture><img src="https://img.shields.io/badge/Editor-F59E0B?style=flat-square" alt="Editor"></picture> | A PNG export no longer changes the remembered metadata choice |
| <picture><img src="https://img.shields.io/badge/Editor-F59E0B?style=flat-square" alt="Editor"></picture> | Project, text and trim dialogs keep their input when the device is rotated |
| <picture><img src="https://img.shields.io/badge/Videos-EC4899?style=flat-square" alt="Videos"></picture> | Edits made while clips or music are being imported are no longer lost |
| <picture><img src="https://img.shields.io/badge/Videos-EC4899?style=flat-square" alt="Videos"></picture> | A changed keyframe is replaced instead of duplicated |
| <picture><img src="https://img.shields.io/badge/Videos-EC4899?style=flat-square" alt="Videos"></picture> | The first keyframe keeps its other values when saved |
| <picture><img src="https://img.shields.io/badge/Sharing-DB2777?style=flat-square" alt="Sharing"></picture> | “Share without location” now fully removes the location from WebP images too |
| <picture><img src="https://img.shields.io/badge/Sharing-DB2777?style=flat-square" alt="Sharing"></picture> | “Share without location” also removes the location from text data in PNG images |
| <picture><img src="https://img.shields.io/badge/Sharing-DB2777?style=flat-square" alt="Sharing"></picture> | A picture with the wrong file extension no longer makes sharing fail |
| <picture><img src="https://img.shields.io/badge/Sharing-DB2777?style=flat-square" alt="Sharing"></picture> | With full storage a message appears instead of a truncated picture being shared |
| <picture><img src="https://img.shields.io/badge/Files-14B8A6?style=flat-square" alt="Files"></picture> | Moving into the same folder leaves the file alone instead of creating a “(2)” copy and deleting the original |
| <picture><img src="https://img.shields.io/badge/Files-14B8A6?style=flat-square" alt="Files"></picture> | A missing memory card no longer blocks transfers from internal storage |
| <picture><img src="https://img.shields.io/badge/Files-14B8A6?style=flat-square" alt="Files"></picture> | “New folder” only creates in the folder that is shown |
| <picture><img src="https://img.shields.io/badge/Files-14B8A6?style=flat-square" alt="Files"></picture> | Moving through “Files” keeps favourites, archive, albums and album covers |
| <picture><img src="https://img.shields.io/badge/Files-14B8A6?style=flat-square" alt="Files"></picture> | The folder stays visible after rotating in the target picker |
| <picture><img src="https://img.shields.io/badge/Vault-EF4444?style=flat-square" alt="Vault"></picture> | “Remove originals” no longer crashes when a photo is in the vault twice |
| <picture><img src="https://img.shields.io/badge/Vault-EF4444?style=flat-square" alt="Vault"></picture> | Restoring again brings the original back even if the earlier file has been overwritten since |
| <picture><img src="https://img.shields.io/badge/Vault-EF4444?style=flat-square" alt="Vault"></picture> | Pausing with full storage no longer crashes the app |
| <picture><img src="https://img.shields.io/badge/Backup-6366F1?style=flat-square" alt="Backup"></picture> | A single unreadable file no longer blocks the whole media archive; it is skipped and reported |
| <picture><img src="https://img.shields.io/badge/Backup-6366F1?style=flat-square" alt="Backup"></picture> | A full storage now shows a message instead of crashing the app |
| <picture><img src="https://img.shields.io/badge/Backup-6366F1?style=flat-square" alt="Backup"></picture> | A video with an implausible duration no longer blocks the media archive |
| <picture><img src="https://img.shields.io/badge/Backup-6366F1?style=flat-square" alt="Backup"></picture> | Pausing at the last moment no longer puts the finished backup at risk |
| <picture><img src="https://img.shields.io/badge/Backup-6366F1?style=flat-square" alt="Backup"></picture> | A file over 20 GB no longer blocks the media archive; it is skipped and reported |
| <picture><img src="https://img.shields.io/badge/Cloud_backup-0284C7?style=flat-square" alt="Cloud backup"></picture> | Partial copies left by a disconnected target are cleaned up by the next run |
| <picture><img src="https://img.shields.io/badge/Cloud_backup-0284C7?style=flat-square" alt="Cloud backup"></picture> | Moved photos keep their copy instead of being uploaded again |
| <picture><img src="https://img.shields.io/badge/Widgets-EAB308?style=flat-square" alt="Widgets"></picture> | An archived or deleted photo disappears from the widget even when no other one takes its place |
| <picture><img src="https://img.shields.io/badge/Background-0F766E?style=flat-square" alt="Background"></picture> | The task list no longer opens by itself |
| <picture><img src="https://img.shields.io/badge/Settings-64748B?style=flat-square" alt="Settings"></picture> | Rotating during a request no longer opens it twice |

</details>

## 2.50.1
- Signed updates: the app only installs updates with a valid Gimbo signature and waits until export, copying, backup or vault work is done
- Much faster: large photo exports many times over, smoother masks and retouching, start, search and grid without stutter even in large libraries
- Copying, moving and overwriting resume cleanly after an interruption; favourites, archive and albums follow moved files
- Cloud backup: “Back up now” shows when it waits for a suitable connection and can be cancelled, small files go first
- Vault, backup and sharing: a full storage pauses instead of crashing, one unreadable file no longer stops the whole task

<details>
<summary><picture><img align="absmiddle" src="https://cdn.jsdelivr.net/gh/Hiarni/Gimbo-Gallery@main/docs/badges/fix-en-184.svg" alt="184 bug fixes – Show list"></picture></summary>

<br>

| Area | What is better now |
|:--|:--|
| <picture><img src="https://img.shields.io/badge/Gallery-8B5CF6?style=flat-square" alt="Gallery"></picture> | Picking, editing or opening for another app no longer restarts after rotating |
| <picture><img src="https://img.shields.io/badge/Gallery-8B5CF6?style=flat-square" alt="Gallery"></picture> | Selection in albums and vault, folder actions and the vault location prompt survive rotation |
| <picture><img src="https://img.shields.io/badge/Gallery-8B5CF6?style=flat-square" alt="Gallery"></picture> | When another app asks only for photos or videos, nothing else can be returned |
| <picture><img src="https://img.shields.io/badge/Gallery-8B5CF6?style=flat-square" alt="Gallery"></picture> | The grid stays smooth in large libraries when new photos arrive |
| <picture><img src="https://img.shields.io/badge/Gallery-8B5CF6?style=flat-square" alt="Gallery"></picture> | “Select all” and “Remove” only cover visible sections, collapsed custom albums are no longer deleted too |
| <picture><img src="https://img.shields.io/badge/Gallery-8B5CF6?style=flat-square" alt="Gallery"></picture> | Media you unfavorite leave the selection, deleting no longer hits anything hidden |
| <picture><img src="https://img.shields.io/badge/Gallery-8B5CF6?style=flat-square" alt="Gallery"></picture> | On first start via “Open with” or sharing the permission prompt no longer gets in the way |
| <picture><img src="https://img.shields.io/badge/Gallery-8B5CF6?style=flat-square" alt="Gallery"></picture> | When another app asks for a video, the “Videos” tab is selected |
| <picture><img src="https://img.shields.io/badge/Gallery-8B5CF6?style=flat-square" alt="Gallery"></picture> | The month overview puts photos taken just after midnight on the 1st right after a clock change |
| <picture><img src="https://img.shields.io/badge/Gallery-8B5CF6?style=flat-square" alt="Gallery"></picture> | Apps that ask for photos and videos at once, or for specific types, get the matching picker |
| <picture><img src="https://img.shields.io/badge/Gallery-8B5CF6?style=flat-square" alt="Gallery"></picture> | Notifications and the quick tile no longer close an open collage, a paused review shows its current state |
| <picture><img src="https://img.shields.io/badge/Gallery-8B5CF6?style=flat-square" alt="Gallery"></picture> | Back from screenshots or creative collections opened in favorites returns to where you came from |
| <picture><img src="https://img.shields.io/badge/Gallery-8B5CF6?style=flat-square" alt="Gallery"></picture> | Rotating during the vault check or cloud deletion no longer swallows the result |
| <picture><img src="https://img.shields.io/badge/Gallery-8B5CF6?style=flat-square" alt="Gallery"></picture> | After un-favoriting in the viewer opened from favorites you can keep browsing |
| <picture><img src="https://img.shields.io/badge/Gallery-8B5CF6?style=flat-square" alt="Gallery"></picture> | Ejecting or inserting an SD card reloads the library |
| <picture><img src="https://img.shields.io/badge/Gallery-8B5CF6?style=flat-square" alt="Gallery"></picture> | The notice after a vault check interrupted by rotation shows up reliably |
| <picture><img src="https://img.shields.io/badge/Gallery-8B5CF6?style=flat-square" alt="Gallery"></picture> | The viewer keeps its list after rotating and after the editor, "Open with" gets the full list |
| <picture><img src="https://img.shields.io/badge/Gallery-8B5CF6?style=flat-square" alt="Gallery"></picture> | Favorites and archive from a second app instance ("Open with") are no longer overwritten |
| <picture><img src="https://img.shields.io/badge/Gallery-8B5CF6?style=flat-square" alt="Gallery"></picture> | The task pill in the trash opens file transfers visibly |
| <picture><img src="https://img.shields.io/badge/Gallery-8B5CF6?style=flat-square" alt="Gallery"></picture> | Collage and sort-out wait for the library after a process restart instead of showing "unavailable" |
| <picture><img src="https://img.shields.io/badge/Gallery-8B5CF6?style=flat-square" alt="Gallery"></picture> | With limited photo access a changed selection shows up on return |
| <picture><img src="https://img.shields.io/badge/Gallery-8B5CF6?style=flat-square" alt="Gallery"></picture> | Fast scrolling cancels thumbnails that are no longer needed right away |
| <picture><img src="https://img.shields.io/badge/Gallery-8B5CF6?style=flat-square" alt="Gallery"></picture> | Info shows the location for videos as well |
| <picture><img src="https://img.shields.io/badge/Gallery-8B5CF6?style=flat-square" alt="Gallery"></picture> | Search no longer stutters on the first keystrokes |
| <picture><img src="https://img.shields.io/badge/Gallery-8B5CF6?style=flat-square" alt="Gallery"></picture> | Info shows the location of videos from imported folders again |
| <picture><img src="https://img.shields.io/badge/Gallery-8B5CF6?style=flat-square" alt="Gallery"></picture> | Search no longer keeps the previous library in memory |
| <picture><img src="https://img.shields.io/badge/Gallery-8B5CF6?style=flat-square" alt="Gallery"></picture> | TalkBack tells whether the selected photos are already favourites |
| <picture><img src="https://img.shields.io/badge/Gallery-8B5CF6?style=flat-square" alt="Gallery"></picture> | Favourites and archive live in their own settings file, marking is faster with large lists |
| <picture><img src="https://img.shields.io/badge/Gallery-8B5CF6?style=flat-square" alt="Gallery"></picture> | Search no longer briefly shows the whole library after it reloads |
| <picture><img src="https://img.shields.io/badge/Gallery-8B5CF6?style=flat-square" alt="Gallery"></picture> | Long selections (collections, transfers, vault, albums) survive rotation |
| <picture><img src="https://img.shields.io/badge/Gallery-8B5CF6?style=flat-square" alt="Gallery"></picture> | The selection drops media that are no longer shown in the grid |
| <picture><img src="https://img.shields.io/badge/Gallery-8B5CF6?style=flat-square" alt="Gallery"></picture> | Picking for other apps: a hint above 200 items instead of a crash |
| <picture><img src="https://img.shields.io/badge/Gallery-8B5CF6?style=flat-square" alt="Gallery"></picture> | Choice dialogs stay open on rotation; a closed selection no longer comes back pre-filled |
| <picture><img src="https://img.shields.io/badge/Gallery-8B5CF6?style=flat-square" alt="Gallery"></picture> | Other apps can pick up to 1000 items at once again |
| <picture><img src="https://img.shields.io/badge/Gallery-8B5CF6?style=flat-square" alt="Gallery"></picture> | More prompts stay open on rotation; vault imports keep up to 2000 items again |
| <picture><img src="https://img.shields.io/badge/Gallery-8B5CF6?style=flat-square" alt="Gallery"></picture> | Android 10: cancelling mid-delete keeps albums, favorites and archive of photos already moved |
| <picture><img src="https://img.shields.io/badge/Gallery-8B5CF6?style=flat-square" alt="Gallery"></picture> | Moving no longer silently becomes a copy when the system delete dialog fails to open |
| <picture><img src="https://img.shields.io/badge/Gallery-8B5CF6?style=flat-square" alt="Gallery"></picture> | A briefly unavailable media store no longer counts as a complete library |
| <picture><img src="https://img.shields.io/badge/Gallery-8B5CF6?style=flat-square" alt="Gallery"></picture> | Collage: if chosen photos went missing, it no longer continues below the minimum instead of crashing |
| <picture><img src="https://img.shields.io/badge/Gallery-8B5CF6?style=flat-square" alt="Gallery"></picture> | Library refreshes even during continuous changes (burst shots, sync) |
| <picture><img src="https://img.shields.io/badge/Gallery-8B5CF6?style=flat-square" alt="Gallery"></picture> | Faster start: favourites and archive are read in the background |
| <picture><img src="https://img.shields.io/badge/Gallery-8B5CF6?style=flat-square" alt="Gallery"></picture> | Favourites, archive and imports are available even when the library fails to load |
| <picture><img src="https://img.shields.io/badge/Full_view-0EA5E9?style=flat-square" alt="Full view"></picture> | Files from other apps can no longer be saved as favorite, archived or added to albums |
| <picture><img src="https://img.shields.io/badge/Search-06B6D4?style=flat-square" alt="Search"></picture> | A new search term deselects items that are no longer shown |
| <picture><img src="https://img.shields.io/badge/Albums-10B981?style=flat-square" alt="Albums"></picture> | The albums tab no longer recomputes everything on every visit |
| <picture><img src="https://img.shields.io/badge/Albums-10B981?style=flat-square" alt="Albums"></picture> | Folder actions from albums hit exactly the chosen folder, not one with the same name |
| <picture><img src="https://img.shields.io/badge/Sort_out-D946EF?style=flat-square" alt="Sort out"></picture> | “Blurry photos” no longer says “none found” while the library is loading |
| <picture><img src="https://img.shields.io/badge/Sort_out-D946EF?style=flat-square" alt="Sort out"></picture> | Android 10: cancelling midway counts only what was deleted and keeps the other decisions for resuming |
| <picture><img src="https://img.shields.io/badge/Sort_out-D946EF?style=flat-square" alt="Sort out"></picture> | Android 10: a refused second action no longer confuses the running one |
| <picture><img src="https://img.shields.io/badge/Sort_out-D946EF?style=flat-square" alt="Sort out"></picture> | Sorting out starts faster in large libraries |
| <picture><img src="https://img.shields.io/badge/Duplicates-F97316?style=flat-square" alt="Duplicates"></picture> | “Review removal” only takes what the filter shows |
| <picture><img src="https://img.shields.io/badge/Duplicates-F97316?style=flat-square" alt="Duplicates"></picture> | Large duplicate sets no longer crash the app when it goes to the background |
| <picture><img src="https://img.shields.io/badge/Duplicates-F97316?style=flat-square" alt="Duplicates"></picture> | Duplicate view opens and updates faster |
| <picture><img src="https://img.shields.io/badge/Ideas-A855F7?style=flat-square" alt="Ideas"></picture> | The ideas page stays smooth during the mood analysis |
| <picture><img src="https://img.shields.io/badge/Ideas-A855F7?style=flat-square" alt="Ideas"></picture> | Pausing the mood analysis no longer leaves a photo without a result |
| <picture><img src="https://img.shields.io/badge/Editor-F59E0B?style=flat-square" alt="Editor"></picture> | "Long side up to N" applies to the crop, a crop no longer loses resolution |
| <picture><img src="https://img.shields.io/badge/Editor-F59E0B?style=flat-square" alt="Editor"></picture> | Overwriting also protects older Samsung motion photos whose video only sits at the end of the file |
| <picture><img src="https://img.shields.io/badge/Editor-F59E0B?style=flat-square" alt="Editor"></picture> | The collage stays open when its export can't start instead of being lost |
| <picture><img src="https://img.shields.io/badge/Editor-F59E0B?style=flat-square" alt="Editor"></picture> | "Replace clip" in the video editor keeps the choice when the phone is rotated in the file picker |
| <picture><img src="https://img.shields.io/badge/Editor-F59E0B?style=flat-square" alt="Editor"></picture> | The video preview reloads only after a short pause while dragging sliders and no longer flickers |
| <picture><img src="https://img.shields.io/badge/Editor-F59E0B?style=flat-square" alt="Editor"></picture> | Layer sliders show the real value after a crop and no longer cut it off |
| <picture><img src="https://img.shields.io/badge/Editor-F59E0B?style=flat-square" alt="Editor"></picture> | The photo text hint says up to 4 lines, the cloud progress shows the file name |
| <picture><img src="https://img.shields.io/badge/Editor-F59E0B?style=flat-square" alt="Editor"></picture> | A new markup stroke is always visible, even if the last one was hidden |
| <picture><img src="https://img.shields.io/badge/Editor-F59E0B?style=flat-square" alt="Editor"></picture> | An image opened from outside closes the open editor instead of letting it continue with the new image and the old edits |
| <picture><img src="https://img.shields.io/badge/Editor-F59E0B?style=flat-square" alt="Editor"></picture> | Long retouch strokes and brush masks render much faster |
| <picture><img src="https://img.shields.io/badge/Editor-F59E0B?style=flat-square" alt="Editor"></picture> | Long, thin repair strokes across the photo can be exported at full size |
| <picture><img src="https://img.shields.io/badge/Editor-F59E0B?style=flat-square" alt="Editor"></picture> | Brush masks are round instead of oval on landscape and portrait photos |
| <picture><img src="https://img.shields.io/badge/Editor-F59E0B?style=flat-square" alt="Editor"></picture> | Brush and freehand masks stay round after cropping |
| <picture><img src="https://img.shields.io/badge/Editor-F59E0B?style=flat-square" alt="Editor"></picture> | Cancelling an overwrite no longer leaves projects pointing to a hidden copy |
| <picture><img src="https://img.shields.io/badge/Editor-F59E0B?style=flat-square" alt="Editor"></picture> | Overwriting after a restart without write access leaves projects and the original untouched |
| <picture><img src="https://img.shields.io/badge/Editor-F59E0B?style=flat-square" alt="Editor"></picture> | Editor sliders no longer stutter with many projects |
| <picture><img src="https://img.shields.io/badge/Editor-F59E0B?style=flat-square" alt="Editor"></picture> | Freehand and brush masks: preview and export much faster |
| <picture><img src="https://img.shields.io/badge/Videos-EC4899?style=flat-square" alt="Videos"></picture> | Captions in portrait videos have the right size and are no longer cut off |
| <picture><img src="https://img.shields.io/badge/Videos-EC4899?style=flat-square" alt="Videos"></picture> | Video copies no longer keep the source location |
| <picture><img src="https://img.shields.io/badge/Videos-EC4899?style=flat-square" alt="Videos"></picture> | Videos above 24 Mbit/s are saved as a copy instead of overwriting the original at lower quality |
| <picture><img src="https://img.shields.io/badge/Export-3B82F6?style=flat-square" alt="Export"></picture> | Batch export skips and reports an unreadable photo instead of blocking the whole job; a full storage still pauses it for resuming |
| <picture><img src="https://img.shields.io/badge/Export-3B82F6?style=flat-square" alt="Export"></picture> | Discard removes half-written export files |
| <picture><img src="https://img.shields.io/badge/Export-3B82F6?style=flat-square" alt="Export"></picture> | An interrupted overwrite can always be discarded, the original comes back even without write access |
| <picture><img src="https://img.shields.io/badge/Export-3B82F6?style=flat-square" alt="Export"></picture> | Overwriting a video renames the finished file instead of copying it, saving time and space |
| <picture><img src="https://img.shields.io/badge/Export-3B82F6?style=flat-square" alt="Export"></picture> | Very large exports from 8192 px are many times faster |
| <picture><img src="https://img.shields.io/badge/Export-3B82F6?style=flat-square" alt="Export"></picture> | Overwriting after a restart asks for write access again, the message on discard is correct |
| <picture><img src="https://img.shields.io/badge/Export-3B82F6?style=flat-square" alt="Export"></picture> | A new export never replaces an unfinished one |
| <picture><img src="https://img.shields.io/badge/Export-3B82F6?style=flat-square" alt="Export"></picture> | On Android 10 an interrupted project copy no longer blocks resuming |
| <picture><img src="https://img.shields.io/badge/Export-3B82F6?style=flat-square" alt="Export"></picture> | After a restart, resuming only asks for write access to the affected photo and reports a refusal |
| <picture><img src="https://img.shields.io/badge/Export-3B82F6?style=flat-square" alt="Export"></picture> | Cancelling an overwrite no longer leaves projects on a hidden copy |
| <picture><img src="https://img.shields.io/badge/Export-3B82F6?style=flat-square" alt="Export"></picture> | Cancelling while projects are being redirected during an overwrite no longer leaves them on a hidden copy |
| <picture><img src="https://img.shields.io/badge/Export-3B82F6?style=flat-square" alt="Export"></picture> | Large JPEG exports and overwrites are much faster |
| <picture><img src="https://img.shields.io/badge/Export-3B82F6?style=flat-square" alt="Export"></picture> | Overwriting reads the original a second time only when projects were redirected |
| <picture><img src="https://img.shields.io/badge/Export-3B82F6?style=flat-square" alt="Export"></picture> | Large exports of BMP, GIF and DNG no longer fail |
| <picture><img src="https://img.shields.io/badge/Export-3B82F6?style=flat-square" alt="Export"></picture> | Repairing in large exports needs less storage and time |
| <picture><img src="https://img.shields.io/badge/Export-3B82F6?style=flat-square" alt="Export"></picture> | Batch export without location access pauses and can be resumed |
| <picture><img src="https://img.shields.io/badge/Export-3B82F6?style=flat-square" alt="Export"></picture> | Photo export with perspective much faster again |
| <picture><img src="https://img.shields.io/badge/Sharing-DB2777?style=flat-square" alt="Sharing"></picture> | Rotating while sharing without location no longer reports a failure |
| <picture><img src="https://img.shields.io/badge/Sharing-DB2777?style=flat-square" alt="Sharing"></picture> | Re-encoded photos (HEIC and others) keep capture time and camera when shared |
| <picture><img src="https://img.shields.io/badge/Files-14B8A6?style=flat-square" alt="Files"></picture> | Copying a folder no longer fails when the source changes afterwards, and catches a source that changes while copying |
| <picture><img src="https://img.shields.io/badge/Files-14B8A6?style=flat-square" alt="Files"></picture> | Copying a selection no longer creates duplicate "(2)" files after a crash |
| <picture><img src="https://img.shields.io/badge/Files-14B8A6?style=flat-square" alt="Files"></picture> | After a folder transfer, access to the target folder is released again |
| <picture><img src="https://img.shields.io/badge/Files-14B8A6?style=flat-square" alt="Files"></picture> | Moving keeps favorites, archive and album membership |
| <picture><img src="https://img.shields.io/badge/Files-14B8A6?style=flat-square" alt="Files"></picture> | A target folder that would get too full is refused before copying instead of leaving duplicates |
| <picture><img src="https://img.shields.io/badge/Files-14B8A6?style=flat-square" alt="Files"></picture> | Cancelled or discarded folder transfers give back the target access |
| <picture><img src="https://img.shields.io/badge/Files-14B8A6?style=flat-square" alt="Files"></picture> | Copying again into a nearly full backup no longer counts identical existing files twice |
| <picture><img src="https://img.shields.io/badge/Files-14B8A6?style=flat-square" alt="Files"></picture> | Copy or move after the app was closed: the cut-off file is replaced instead of creating a "(2)" copy |
| <picture><img src="https://img.shields.io/badge/Files-14B8A6?style=flat-square" alt="Files"></picture> | A file deleted during copying is skipped and reported instead of blocking the transfer for good |
| <picture><img src="https://img.shields.io/badge/Files-14B8A6?style=flat-square" alt="Files"></picture> | A refused rename or create ends with an error message instead of "Transfer interrupted" |
| <picture><img src="https://img.shields.io/badge/Files-14B8A6?style=flat-square" alt="Files"></picture> | Unreadable sources (offline, card removed) pause the copy instead of being lost for good |
| <picture><img src="https://img.shields.io/badge/Files-14B8A6?style=flat-square" alt="Files"></picture> | Confirming a move checks only the confirmed files and no longer sticks on deleted sources |
| <picture><img src="https://img.shields.io/badge/Files-14B8A6?style=flat-square" alt="Files"></picture> | Transfers no longer restart on every launch after Android's time limit |
| <picture><img src="https://img.shields.io/badge/Files-14B8A6?style=flat-square" alt="Files"></picture> | Transfers no longer revoke access to the folder open in Files |
| <picture><img src="https://img.shields.io/badge/Files-14B8A6?style=flat-square" alt="Files"></picture> | Transfers no longer read the whole backup journal afterwards |
| <picture><img src="https://img.shields.io/badge/Files-14B8A6?style=flat-square" alt="Files"></picture> | Folder copies no longer fail forever on wrongly reported file sizes |
| <picture><img src="https://img.shields.io/badge/Files-14B8A6?style=flat-square" alt="Files"></picture> | Moving only deletes the source after reading it completely |
| <picture><img src="https://img.shields.io/badge/Files-14B8A6?style=flat-square" alt="Files"></picture> | Copying to a folder no longer deletes the user's files with the same name on resume or discard |
| <picture><img src="https://img.shields.io/badge/Files-14B8A6?style=flat-square" alt="Files"></picture> | File actions are disabled while a transfer is interrupted |
| <picture><img src="https://img.shields.io/badge/Files-14B8A6?style=flat-square" alt="Files"></picture> | Partial copies are recognised and cleaned up even after the location permission changed |
| <picture><img src="https://img.shields.io/badge/Files-14B8A6?style=flat-square" alt="Files"></picture> | Copying folders: a foreign file under the planned name is neither overwritten nor deleted |
| <picture><img src="https://img.shields.io/badge/Files-14B8A6?style=flat-square" alt="Files"></picture> | Resumed folder copies no longer create an already created subfolder twice |
| <picture><img src="https://img.shields.io/badge/Vault-EF4444?style=flat-square" alt="Vault"></picture> | Sharing to the vault accepts files without a type and reports skipped files |
| <picture><img src="https://img.shields.io/badge/Vault-EF4444?style=flat-square" alt="Vault"></picture> | Vault and backup no longer restart on every launch after Android's time limit |
| <picture><img src="https://img.shields.io/badge/Vault-EF4444?style=flat-square" alt="Vault"></picture> | Thousands of photos chosen for the vault no longer crash the app |
| <picture><img src="https://img.shields.io/badge/Vault-EF4444?style=flat-square" alt="Vault"></picture> | Without location access the vault stops with the reason and can be resumed |
| <picture><img src="https://img.shields.io/badge/Vault-EF4444?style=flat-square" alt="Vault"></picture> | Sharing to the vault no longer fails on very long file names |
| <picture><img src="https://img.shields.io/badge/Vault-EF4444?style=flat-square" alt="Vault"></picture> | “Resume” asks for location access when it is missing |
| <picture><img src="https://img.shields.io/badge/Vault-EF4444?style=flat-square" alt="Vault"></picture> | “Resume” continues without location access, shared items do not need it |
| <picture><img src="https://img.shields.io/badge/Vault-EF4444?style=flat-square" alt="Vault"></picture> | A full disk pauses the vault task and keeps it for resuming |
| <picture><img src="https://img.shields.io/badge/Vault-EF4444?style=flat-square" alt="Vault"></picture> | Sharing to the vault: an unreadable file is only skipped itself, the others arrive |
| <picture><img src="https://img.shields.io/badge/Vault-EF4444?style=flat-square" alt="Vault"></picture> | Closing the vault no longer stutters with a pending task |
| <picture><img src="https://img.shields.io/badge/Vault-EF4444?style=flat-square" alt="Vault"></picture> | Shared copies are deleted right away when closing the vault |
| <picture><img src="https://img.shields.io/badge/Backup-6366F1?style=flat-square" alt="Backup"></picture> | Archive restore checks the project limit before copying, a backup above the limit names the reason |
| <picture><img src="https://img.shields.io/badge/Backup-6366F1?style=flat-square" alt="Backup"></picture> | After Android's time limit the ZIP backup reports the interruption instead of silently starting over |
| <picture><img src="https://img.shields.io/badge/Backup-6366F1?style=flat-square" alt="Backup"></picture> | A paused backup reads its journal once instead of on every return to the app |
| <picture><img src="https://img.shields.io/badge/Backup-6366F1?style=flat-square" alt="Backup"></picture> | After restoring a ZIP the folder access stays, music in restored video projects is no longer lost |
| <picture><img src="https://img.shields.io/badge/Backup-6366F1?style=flat-square" alt="Backup"></picture> | The folder of a finished restore stays granted, even after later backups, copies or folder changes |
| <picture><img src="https://img.shields.io/badge/Backup-6366F1?style=flat-square" alt="Backup"></picture> | The ZIP archive takes up to 60,000 files, as the message says; older larger archives stay readable |
| <picture><img src="https://img.shields.io/badge/Backup-6366F1?style=flat-square" alt="Backup"></picture> | Restoring from an archive starts and resumes without reading the whole archive again |
| <picture><img src="https://img.shields.io/badge/Backup-6366F1?style=flat-square" alt="Backup"></picture> | The folder of a restore finished with an older version stays granted |
| <picture><img src="https://img.shields.io/badge/Backup-6366F1?style=flat-square" alt="Backup"></picture> | A paused or failed restore can be resumed from the task card, the review dialog no longer covers it |
| <picture><img src="https://img.shields.io/badge/Backup-6366F1?style=flat-square" alt="Backup"></picture> | Tapping next to the archive review no longer discards the read copy |
| <picture><img src="https://img.shields.io/badge/Backup-6366F1?style=flat-square" alt="Backup"></picture> | A restore target chosen after a process restart still starts the restore |
| <picture><img src="https://img.shields.io/badge/Backup-6366F1?style=flat-square" alt="Backup"></picture> | Discarding a failed restore returns to the archive review, the read archive stays for another target |
| <picture><img src="https://img.shields.io/badge/Backup-6366F1?style=flat-square" alt="Backup"></picture> | A media archive chosen while the library is loading now contains all media instead of being empty |
| <picture><img src="https://img.shields.io/badge/Backup-6366F1?style=flat-square" alt="Backup"></picture> | A media archive on the device checks the free space first |
| <picture><img src="https://img.shields.io/badge/Backup-6366F1?style=flat-square" alt="Backup"></picture> | Media archive messages mention the media archive instead of the project backup |
| <picture><img src="https://img.shields.io/badge/Backup-6366F1?style=flat-square" alt="Backup"></picture> | A library too large for the media archive is reported before choosing a file |
| <picture><img src="https://img.shields.io/badge/Backup-6366F1?style=flat-square" alt="Backup"></picture> | Backups only accept video clips from shared sources |
| <picture><img src="https://img.shields.io/badge/Backup-6366F1?style=flat-square" alt="Backup"></picture> | The “Replace backup?” prompt stays open on rotation |
| <picture><img src="https://img.shields.io/badge/Backup-6366F1?style=flat-square" alt="Backup"></picture> | Archive restore to cloud folders no longer stops at an unreadable video |
| <picture><img src="https://img.shields.io/badge/Cloud_backup-0284C7?style=flat-square" alt="Cloud backup"></picture> | Cloud backup asks for location access, replaces photos copied without it, and works in very full folders |
| <picture><img src="https://img.shields.io/badge/Cloud_backup-0284C7?style=flat-square" alt="Cloud backup"></picture> | A large video no longer blocks the automatic cloud backup, small files go first |
| <picture><img src="https://img.shields.io/badge/Cloud_backup-0284C7?style=flat-square" alt="Cloud backup"></picture> | “Cancel” only appears during a run and only stops that run, automatic backup stays on |
| <picture><img src="https://img.shields.io/badge/Cloud_backup-0284C7?style=flat-square" alt="Cloud backup"></picture> | A renamed or changed copy no longer stops deleting the others |
| <picture><img src="https://img.shields.io/badge/Cloud_backup-0284C7?style=flat-square" alt="Cloud backup"></picture> | A full target reports “storage unavailable” once instead of failing every file |
| <picture><img src="https://img.shields.io/badge/Cloud_backup-0284C7?style=flat-square" alt="Cloud backup"></picture> | Confirmed deletion keeps running when rotating or leaving the page |
| <picture><img src="https://img.shields.io/badge/Cloud_backup-0284C7?style=flat-square" alt="Cloud backup"></picture> | A cloud folder listing that is still loading no longer triggers a new upload |
| <picture><img src="https://img.shields.io/badge/Cloud_backup-0284C7?style=flat-square" alt="Cloud backup"></picture> | Cloud folders that are still loading on the first query are waited for up to 10 s instead of failing |
| <picture><img src="https://img.shields.io/badge/Cloud_backup-0284C7?style=flat-square" alt="Cloud backup"></picture> | After a successful deletion the old error message disappears |
| <picture><img src="https://img.shields.io/badge/Cloud_backup-0284C7?style=flat-square" alt="Cloud backup"></picture> | "Back up now" respects "Unmetered only" |
| <picture><img src="https://img.shields.io/badge/Cloud_backup-0284C7?style=flat-square" alt="Cloud backup"></picture> | "Review deletions" is locked during a sync instead of hanging |
| <picture><img src="https://img.shields.io/badge/Cloud_backup-0284C7?style=flat-square" alt="Cloud backup"></picture> | "Back up now" shows when it is waiting for a suitable connection and can be cancelled |
| <picture><img src="https://img.shields.io/badge/Cloud_backup-0284C7?style=flat-square" alt="Cloud backup"></picture> | Cloud copies cut off by a restart or update are replaced; updates wait for a running backup |
| <picture><img src="https://img.shields.io/badge/Trash-E5A00D?style=flat-square" alt="Trash"></picture> | The back arrow clears the selection in trash and duplicates |
| <picture><img src="https://img.shields.io/badge/Widgets-EAB308?style=flat-square" alt="Widgets"></picture> | Widgets no longer keep showing archived, deleted or vaulted photos for hours |
| <picture><img src="https://img.shields.io/badge/Widgets-EAB308?style=flat-square" alt="Widgets"></picture> | Tapping a widget no longer replaces an open collage or edit |
| <picture><img src="https://img.shields.io/badge/Widgets-EAB308?style=flat-square" alt="Widgets"></picture> | Tapping a widget while the gallery is open returns to it on Back; picks for other apps no longer show the gallery's own prompts |
| <picture><img src="https://img.shields.io/badge/Widgets-EAB308?style=flat-square" alt="Widgets"></picture> | A widget photo closes the open vault instead of hiding behind it |
| <picture><img src="https://img.shields.io/badge/Widgets-EAB308?style=flat-square" alt="Widgets"></picture> | Widgets follow the app language on Android 10–12 |
| <picture><img src="https://img.shields.io/badge/Background-0F766E?style=flat-square" alt="Background"></picture> | A full disk no longer crashes the app on every launch |
| <picture><img src="https://img.shields.io/badge/Background-0F766E?style=flat-square" alt="Background"></picture> | A damaged image no longer crashes the analysis on every start |
| <picture><img src="https://img.shields.io/badge/Updates-2563EB?style=flat-square" alt="Updates"></picture> | An update no longer installs in the middle of an export, copy, backup or vault task |
| <picture><img src="https://img.shields.io/badge/Updates-2563EB?style=flat-square" alt="Updates"></picture> | Updates are only installed if their checksum is signed with the Gimbo release key |
| <picture><img src="https://img.shields.io/badge/Updates-2563EB?style=flat-square" alt="Updates"></picture> | A newer update without a valid signature is reported instead of counting as "up to date" |
| <picture><img src="https://img.shields.io/badge/Updates-2563EB?style=flat-square" alt="Updates"></picture> | Unchanged answers save GitHub's request limit, a reached limit is named as such |
| <picture><img src="https://img.shields.io/badge/Updates-2563EB?style=flat-square" alt="Updates"></picture> | Update also waits for work started during the download |
| <picture><img src="https://img.shields.io/badge/Settings-64748B?style=flat-square" alt="Settings"></picture> | With a custom text size, light/dark follows the system again |
| <picture><img src="https://img.shields.io/badge/Settings-64748B?style=flat-square" alt="Settings"></picture> | Editing quick access: up and down only swap with visible tiles |
| <picture><img src="https://img.shields.io/badge/Performance-22C55E?style=flat-square" alt="Performance"></picture> | Running exports or copies reload the library at most every 10 seconds instead of after every file |
| <picture><img src="https://img.shields.io/badge/Performance-22C55E?style=flat-square" alt="Performance"></picture> | Moving no longer reads source and copy twice |
| <picture><img src="https://img.shields.io/badge/Performance-22C55E?style=flat-square" alt="Performance"></picture> | The month overview stays smooth in large libraries |
| <picture><img src="https://img.shields.io/badge/Performance-22C55E?style=flat-square" alt="Performance"></picture> | Memories and search suggestions no longer freeze the screen |
| <picture><img src="https://img.shields.io/badge/Performance-22C55E?style=flat-square" alt="Performance"></picture> | Start and returning to the app load the library only once |
| <picture><img src="https://img.shields.io/badge/Performance-22C55E?style=flat-square" alt="Performance"></picture> | Reloading compares the library in the background, the interface does not stutter |
| <picture><img src="https://img.shields.io/badge/Performance-22C55E?style=flat-square" alt="Performance"></picture> | Returning to the search is instant, even with a large library |
| <picture><img src="https://img.shields.io/badge/Performance-22C55E?style=flat-square" alt="Performance"></picture> | Large exports with text and drawings need much less time and storage |
| <picture><img src="https://img.shields.io/badge/Performance-22C55E?style=flat-square" alt="Performance"></picture> | Duplicate scan and reloads write to storage much less often |
| <picture><img src="https://img.shields.io/badge/Security-DC2626?style=flat-square" alt="Security"></picture> | Other apps and foreign backups can no longer make the gallery open private file paths |

</details>

## 2.33.1
- More reliable and faster: deleting, rotating, backup, vault and copying folders reworked

<details>
<summary><picture><img align="absmiddle" src="https://cdn.jsdelivr.net/gh/Hiarni/Gimbo-Gallery@main/docs/badges/fix-en-11.svg" alt="11 bug fixes – Show list"></picture></summary>

<br>

| Area | What is better now |
|:--|:--|
| <picture><img src="https://img.shields.io/badge/Full_view-0EA5E9?style=flat-square" alt="Full view"></picture> | Delete is no longer offered for files opened from other apps, not even by gesture |
| <picture><img src="https://img.shields.io/badge/Full_view-0EA5E9?style=flat-square" alt="Full view"></picture> | Responds more smoothly in large libraries, as do the collage and the delete prompt |
| <picture><img src="https://img.shields.io/badge/Video_editor-EC4899?style=flat-square" alt="Video editor"></picture> | The save prompt survives rotation, so overwriting is no longer lost |
| <picture><img src="https://img.shields.io/badge/Duplicates-F59E0B?style=flat-square" alt="Duplicates"></picture> | Back clears the selection before leaving |
| <picture><img src="https://img.shields.io/badge/Export-3B82F6?style=flat-square" alt="Export"></picture> | Batch export and the permission assistant keep their state on rotation |
| <picture><img src="https://img.shields.io/badge/Backup-6366F1?style=flat-square" alt="Backup"></picture> | At most 1,000 projects, matching the backup, plus a clear message when projects and albums are too large |
| <picture><img src="https://img.shields.io/badge/Files-14B8A6?style=flat-square" alt="Files"></picture> | Copying and moving folders reads each file far less often and is faster |
| <picture><img src="https://img.shields.io/badge/Gallery-8B5CF6?style=flat-square" alt="Gallery"></picture> | Reloading no longer piles up scans of imported files on slow storage providers |
| <picture><img src="https://img.shields.io/badge/Trash-64748B?style=flat-square" alt="Trash"></picture> | Deadlines are kept while the SD card is ejected |
| <picture><img src="https://img.shields.io/badge/Vault-0F766E?style=flat-square" alt="Vault"></picture> | Reports “interrupted” instead of “finished” when Android stops the task early |
| <picture><img src="https://img.shields.io/badge/Settings-6B7280?style=flat-square" alt="Settings"></picture> | The trash retention and cloud interval sliders save only when released |

</details>

## 2.33.0
- Sharper previews: photo tiles in the overview and in albums come straight from the original for JPEG, WebP and PNG
- Landscape reworked: trash, the delete confirmation (image left, details right), photo grid and albums make better use of low screens
- In landscape, controls never sit under the camera cutout
- Large text: labels shrink instead of breaking mid-word

<details>
<summary><picture><img align="absmiddle" src="https://cdn.jsdelivr.net/gh/Hiarni/Gimbo-Gallery@main/docs/badges/fix-en-11.svg" alt="11 bug fixes – Show list"></picture></summary>

<br>

| Area | What is better now |
|:--|:--|
| <picture><img src="https://img.shields.io/badge/Trash-64748B?style=flat-square" alt="Trash"></picture> | “Recently deleted” sorts by deletion time |
| <picture><img src="https://img.shields.io/badge/Trash-64748B?style=flat-square" alt="Trash"></picture> | Back clears the selection first instead of closing the trash |
| <picture><img src="https://img.shields.io/badge/Trash-64748B?style=flat-square" alt="Trash"></picture> | After changing the sort, the list starts at the top |
| <picture><img src="https://img.shields.io/badge/Trash-64748B?style=flat-square" alt="Trash"></picture> | The media strip in the confirmation follows the swiped image |
| <picture><img src="https://img.shields.io/badge/Trash-64748B?style=flat-square" alt="Trash"></picture> | The selection survives when Android closed the app in the background |
| <picture><img src="https://img.shields.io/badge/Trash-64748B?style=flat-square" alt="Trash"></picture> | Large trash folders respond without stutter when selecting |
| <picture><img src="https://img.shields.io/badge/Update-EC4899?style=flat-square" alt="Update"></picture> | The daily update check also starts when notifications are allowed after the first launch |
| <picture><img src="https://img.shields.io/badge/Photo_editor-F59E0B?style=flat-square" alt="Photo editor"></picture> | If a file is deleted elsewhere while being overwritten, the message says the original came back as a new file |
| <picture><img src="https://img.shields.io/badge/Photo_editor-F59E0B?style=flat-square" alt="Photo editor"></picture> | With an unknown storage location, resuming waits instead of creating a duplicate file |
| <picture><img src="https://img.shields.io/badge/Albums-10B981?style=flat-square" alt="Albums"></picture> | Empty albums can be created even with very many old assignments |
| <picture><img src="https://img.shields.io/badge/Gallery-8B5CF6?style=flat-square" alt="Gallery"></picture> | “Sort out” no longer touches the side rail edge and shows in full in the bottom bar even with large text |

</details>

## 2.32.0
- New trash: grid or list in five sizes, also zoomable with two fingers
- Sort the trash by expiry, recently deleted, size or name
- Every tile shows how many days are left, red shortly before expiry
- Restore everything or empty the trash with one button
- Confirmation before deleting with a large swipeable preview and a strip of all items

<details>
<summary><picture><img align="absmiddle" src="https://cdn.jsdelivr.net/gh/Hiarni/Gimbo-Gallery@main/docs/badges/fix-en-1.svg" alt="1 bug fix – Show list"></picture></summary>

<br>

| Area | What is better now |
|:--|:--|
| <picture><img src="https://img.shields.io/badge/Gallery-8B5CF6?style=flat-square" alt="Gallery"></picture> | Messages no longer sit under the Android navigation or over the buttons at the bottom, on any page |

</details>

## 2.31.1
- Gimbo Galerie is now licensed under the GPL-3.0 (previously MIT): modified versions stay open

## 2.31.0
- Notices: a dot on the gear and on the affected setting when something needs your attention
- Quiet notification for a new version or a failed cloud backup, each can be switched off
- Checks for updates once a day in the background
- Viewer: the Android bars appear and hide together with the controls
- Notifications in the app accent color

<details>
<summary><picture><img align="absmiddle" src="https://cdn.jsdelivr.net/gh/Hiarni/Gimbo-Gallery@main/docs/badges/fix-en-27.svg" alt="27 bug fixes – Show list"></picture></summary>

<br>

| Area | What is better now |
|:--|:--|
| <picture><img src="https://img.shields.io/badge/Vault-EF4444?style=flat-square" alt="Vault"></picture> | Without location access the vault no longer secures photos, which would lose the location data of the removed originals |
| <picture><img src="https://img.shields.io/badge/Photo_editor-F59E0B?style=flat-square" alt="Photo editor"></picture> | Cropping no longer shifts or squeezes texts, drawings and masks; pixelation stays complete after cropping back and forth |
| <picture><img src="https://img.shields.io/badge/Photo_editor-F59E0B?style=flat-square" alt="Photo editor"></picture> | Texts completely outside the crop are removed, as the hint says |
| <picture><img src="https://img.shields.io/badge/Photo_editor-F59E0B?style=flat-square" alt="Photo editor"></picture> | If a file was deleted elsewhere while being overwritten, the original comes back as a new file instead of blocking every export |
| <picture><img src="https://img.shields.io/badge/Gallery-8B5CF6?style=flat-square" alt="Gallery"></picture> | After the app restarts, a grid with your own column count stays where it was |
| <picture><img src="https://img.shields.io/badge/Gallery-8B5CF6?style=flat-square" alt="Gallery"></picture> | In a creative collection, actions no longer apply to an earlier, invisible selection |
| <picture><img src="https://img.shields.io/badge/Gallery-8B5CF6?style=flat-square" alt="Gallery"></picture> | Search, sorting by name and drag selection stay smooth in large libraries |
| <picture><img src="https://img.shields.io/badge/Gallery-8B5CF6?style=flat-square" alt="Gallery"></picture> | The month overview only appears when sorting by date |
| <picture><img src="https://img.shields.io/badge/Gallery-8B5CF6?style=flat-square" alt="Gallery"></picture> | Sharing without location: GIFs stay animated, large photos keep their size |
| <picture><img src="https://img.shields.io/badge/Photo_editor-F59E0B?style=flat-square" alt="Photo editor"></picture> | Healing and cloning near the edge no longer produce wrong colours after cropping |
| <picture><img src="https://img.shields.io/badge/Albums-10B981?style=flat-square" alt="Albums"></picture> | The favourites tile no longer counts deleted and archived favourites |
| <picture><img src="https://img.shields.io/badge/Albums-10B981?style=flat-square" alt="Albums"></picture> | Assignments of deleted photos are cleaned up; albums stay within the backup limits |
| <picture><img src="https://img.shields.io/badge/Backup-10B981?style=flat-square" alt="Backup"></picture> | Interrupted folder transfers can be discarded without the stick plugged in, your own files in the target stay untouched |
| <picture><img src="https://img.shields.io/badge/Backup-10B981?style=flat-square" alt="Backup"></picture> | A ZIP backup that is too large is refused before copying instead of after hours |
| <picture><img src="https://img.shields.io/badge/Backup-10B981?style=flat-square" alt="Backup"></picture> | Restoring into a cloud folder checks up front whether the files fit |
| <picture><img src="https://img.shields.io/badge/Cloud_backup-0EA5E9?style=flat-square" alt="Cloud backup"></picture> | If a photo changes during backup, no orphaned copy is left behind |
| <picture><img src="https://img.shields.io/badge/Cloud_backup-0EA5E9?style=flat-square" alt="Cloud backup"></picture> | Deferred photos are reported as “next run”, the stated limit is correct (30,000) |
| <picture><img src="https://img.shields.io/badge/Moving-14B8A6?style=flat-square" alt="Moving"></picture> | Large folders are moved and copied much faster |
| <picture><img src="https://img.shields.io/badge/Moving-14B8A6?style=flat-square" alt="Moving"></picture> | Back while a folder is loading works on the first tap |
| <picture><img src="https://img.shields.io/badge/Analysis-0EA5E9?style=flat-square" alt="Analysis"></picture> | The search for similar photos also finishes in very large libraries |
| <picture><img src="https://img.shields.io/badge/Vault-EF4444?style=flat-square" alt="Vault"></picture> | The vault progress notification no longer strains the system |
| <picture><img src="https://img.shields.io/badge/Notifications-F59E0B?style=flat-square" alt="Notifications"></picture> | All notification channels show up in Android settings right after the first start, in the app language |
| <picture><img src="https://img.shields.io/badge/Notifications-F59E0B?style=flat-square" alt="Notifications"></picture> | The daily update check pauses while notifications are off |
| <picture><img src="https://img.shields.io/badge/Cloud_backup-0EA5E9?style=flat-square" alt="Cloud backup"></picture> | A failed backup was not reported while the app was open |
| <picture><img src="https://img.shields.io/badge/Vault-EF4444?style=flat-square" alt="Vault"></picture> | The vault viewer shows its controls at first, like the gallery |
| <picture><img src="https://img.shields.io/badge/Widget-F97316?style=flat-square" alt="Widget"></picture> | “On this day” no longer shows archived photos |
| <picture><img src="https://img.shields.io/badge/Update-EC4899?style=flat-square" alt="Update"></picture> | Rotating the phone no longer restarts the update check and cleanup |

</details>

## 2.30.0
- Sort out: burst shots as one card, with the sharpest photo already picked
- Sort out: stacks by month and a tally of how much space you freed each month
- Month overview: pinch beyond the smallest grid size
- Press and hold Motion Photos in the viewer to play them
- Shrink photos when sharing (original, large, small)
- "Random photo" widget and "Sort out" quick settings tile
- Settings in the style of Gimbo Calendar
- Faster start and smoother grid thanks to a startup profile and system thumbnails

<details>
<summary><picture><img align="absmiddle" src="https://cdn.jsdelivr.net/gh/Hiarni/Gimbo-Gallery@main/docs/badges/fix-en-3.svg" alt="3 bug fixes – Show list"></picture></summary>

<br>

| Area | What is better now |
|:--|:--|
| <picture><img src="https://img.shields.io/badge/Gallery-8B5CF6?style=flat-square" alt="Gallery"></picture> | With the date handle always shown, it covered the count in the date row |
| <picture><img src="https://img.shields.io/badge/Widget-0EA5E9?style=flat-square" alt="Widget"></picture> | A failed widget update could close the whole app |
| <picture><img src="https://img.shields.io/badge/Startup-3B82F6?style=flat-square" alt="Startup"></picture> | Cleanup at startup ran on the main thread and delayed the first frame |

</details>

## 2.29.0
- Date handle can stay visible permanently (Settings → Gallery & sorting)

<details>
<summary><picture><img align="absmiddle" src="https://cdn.jsdelivr.net/gh/Hiarni/Gimbo-Gallery@main/docs/badges/fix-en-1.svg" alt="1 bug fix – Show list"></picture></summary>

<br>

| Area | What is better now |
|:--|:--|
| <picture><img src="https://img.shields.io/badge/Gallery-14B8A6?style=flat-square" alt="Gallery"></picture> | The date handle disappeared so quickly after scrolling that it was hard to grab |

</details>

## 2.28.0
- Configurable gestures: swipe up and down and double tap in the viewer, swipe up while sorting out
- Column zoom and drag-select in the photo overview can each be turned off
- Quick access in color again
- Sturdier cloud backup, vault, updates and export

<details>
<summary><picture><img align="absmiddle" src="https://cdn.jsdelivr.net/gh/Hiarni/Gimbo-Gallery@main/docs/badges/fix-en-17.svg" alt="17 bug fixes – Show list"></picture></summary>

<br>

| Area | What is better now |
|:--|:--|
| <picture><img src="https://img.shields.io/badge/Viewer-0EA5E9?style=flat-square" alt="Viewer"></picture> | Pulling down and back still closed the viewer |
| <picture><img src="https://img.shields.io/badge/Gallery-14B8A6?style=flat-square" alt="Gallery"></picture> | “Select all” and “Album” with a very large selection crashed the app as soon as it went to the background |
| <picture><img src="https://img.shields.io/badge/Gallery-14B8A6?style=flat-square" alt="Gallery"></picture> | In landscape, pinching the columns caused an error message or jumping columns |
| <picture><img src="https://img.shields.io/badge/Gallery-14B8A6?style=flat-square" alt="Gallery"></picture> | Search stuttered on every keystroke in large libraries |
| <picture><img src="https://img.shields.io/badge/Backup-6366F1?style=flat-square" alt="Backup"></picture> | A single unreadable file stopped the whole cloud backup, nothing after it was ever saved |
| <picture><img src="https://img.shields.io/badge/Backup-6366F1?style=flat-square" alt="Backup"></picture> | From 20,000 photos and videos on, the cloud backup saved nothing at all |
| <picture><img src="https://img.shields.io/badge/Backup-6366F1?style=flat-square" alt="Backup"></picture> | The first cloud backup run and its cleanup took very long in large libraries |
| <picture><img src="https://img.shields.io/badge/Backup-6366F1?style=flat-square" alt="Backup"></picture> | A power loss at the wrong moment while overwriting could cost the original |
| <picture><img src="https://img.shields.io/badge/Vault-0F766E?style=flat-square" alt="Vault"></picture> | Photos shared to the vault stayed unencrypted in app storage while a vault task was paused |
| <picture><img src="https://img.shields.io/badge/Editor-8B5CF6?style=flat-square" alt="Editor"></picture> | Perspective with both sliders near the edge folded the picture |
| <picture><img src="https://img.shields.io/badge/Editor-8B5CF6?style=flat-square" alt="Editor"></picture> | Brush and freehand masks made the preview very slow |
| <picture><img src="https://img.shields.io/badge/Editor-8B5CF6?style=flat-square" alt="Editor"></picture> | A fixed ratio like 1:1 was one pixel off in the export, and did not apply at all before the preview loaded |
| <picture><img src="https://img.shields.io/badge/Editor-8B5CF6?style=flat-square" alt="Editor"></picture> | A photo that crashed the export crashed the app again on every start |
| <picture><img src="https://img.shields.io/badge/Update-EC4899?style=flat-square" alt="Update"></picture> | Leaving the install confirmation with Home got stuck at “Installing” |
| <picture><img src="https://img.shields.io/badge/Update-EC4899?style=flat-square" alt="Update"></picture> | Every install error was called “cancelled”, even a full storage |
| <picture><img src="https://img.shields.io/badge/Update-EC4899?style=flat-square" alt="Update"></picture> | A kept update file could end up incomplete in Downloads, a double tap started two downloads |
| <picture><img src="https://img.shields.io/badge/Widget-EAB308?style=flat-square" alt="Widget"></picture> | With several “On this day” widgets only one refreshed at midnight |

</details>

## 2.27.0
- Searchable settings, collapsed when opened
- Calmer scrolling with a hiding top bar and a date handle
- Albums with their own sort order and a cover of your choice
- Editor rearranged, tools at the bottom within thumb reach
- Sort out with sound, more display options, less battery use

<details>
<summary><picture><img align="absmiddle" src="https://cdn.jsdelivr.net/gh/Hiarni/Gimbo-Gallery@main/docs/badges/fix-en-13.svg" alt="13 bug fixes – Show list"></picture></summary>

<br>

| Area | What is better now |
|:--|:--|
| <picture><img src="https://img.shields.io/badge/Gallery-14B8A6?style=flat-square" alt="Gallery"></picture> | The photo overview jumped back and forth while scrolling and the top bar popped up at random |
| <picture><img src="https://img.shields.io/badge/Gallery-14B8A6?style=flat-square" alt="Gallery"></picture> | After switching back to the previous sort order, pictures spilled out of their tiles |
| <picture><img src="https://img.shields.io/badge/Gallery-14B8A6?style=flat-square" alt="Gallery"></picture> | The date handle at the edge was hard to grab and jumped when touched |
| <picture><img src="https://img.shields.io/badge/Navigation-3B82F6?style=flat-square" alt="Navigation"></picture> | The system navigation bar covered controls on several pages |
| <picture><img src="https://img.shields.io/badge/Navigation-3B82F6?style=flat-square" alt="Navigation"></picture> | In landscape, the side rail sat under the camera cutout (notch) |
| <picture><img src="https://img.shields.io/badge/Albums-10B981?style=flat-square" alt="Albums"></picture> | Move up/down only worked in custom order |
| <picture><img src="https://img.shields.io/badge/Albums-10B981?style=flat-square" alt="Albums"></picture> | After editing or overwriting, albums showed outdated cover pictures |
| <picture><img src="https://img.shields.io/badge/Albums-10B981?style=flat-square" alt="Albums"></picture> | Search did not find albums and folders |
| <picture><img src="https://img.shields.io/badge/Sort_out-F97316?style=flat-square" alt="Sort out"></picture> | Videos always played muted while sorting out |
| <picture><img src="https://img.shields.io/badge/Viewer-0EA5E9?style=flat-square" alt="Viewer"></picture> | Delete, edit and share only appeared after tapping the picture |
| <picture><img src="https://img.shields.io/badge/Viewer-0EA5E9?style=flat-square" alt="Viewer"></picture> | Zoomed-in photos turned blurry because only a screen-sized version was loaded |
| <picture><img src="https://img.shields.io/badge/Settings-64748B?style=flat-square" alt="Settings"></picture> | Settings opened with long expanded sections instead of an overview |
| <picture><img src="https://img.shields.io/badge/Update-EC4899?style=flat-square" alt="Update"></picture> | Downloaded update files stayed in storage after installing |

</details>

## 2.26.0
- All permissions once on first start
- Delete, trash and overwrite without asking from Android 12
- Updates without asking from Android 12
- "On this day" widget switches at midnight

## 2.25.0
- Albums with one large cover instead of four small ones
- New update section with "What's new"
- More display options, including black for OLED
- Continue sorting out later

<details>
<summary><picture><img align="absmiddle" src="https://cdn.jsdelivr.net/gh/Hiarni/Gimbo-Gallery@main/docs/badges/fix-en-13.svg" alt="13 bug fixes – Show list"></picture></summary>

<br>

| Area | What is better now |
|:--|:--|
| <picture><img src="https://img.shields.io/badge/Navigation-3B82F6?style=flat-square" alt="Navigation"></picture> | On tablets and in landscape, selection actions and the task bar sat under the system buttons |
| <picture><img src="https://img.shields.io/badge/Navigation-3B82F6?style=flat-square" alt="Navigation"></picture> | Back from archive, favorites, screenshots or a creative collection landed on a mixed photo view instead of where you came from |
| <picture><img src="https://img.shields.io/badge/Navigation-3B82F6?style=flat-square" alt="Navigation"></picture> | Back on Albums, Sort out or Search closed the app at once; it now goes to Photos first |
| <picture><img src="https://img.shields.io/badge/Gallery-14B8A6?style=flat-square" alt="Gallery"></picture> | The invisible date handle on the right edge caught taps and made the list jump |
| <picture><img src="https://img.shields.io/badge/Gallery-14B8A6?style=flat-square" alt="Gallery"></picture> | Tapping a date header selected the whole day by accident |
| <picture><img src="https://img.shields.io/badge/Gallery-14B8A6?style=flat-square" alt="Gallery"></picture> | “Select all” cleared the selection without changing its label |
| <picture><img src="https://img.shields.io/badge/Vault-EF4444?style=flat-square" alt="Vault"></picture> | Back with items selected closed and locked the vault instead of clearing the selection |
| <picture><img src="https://img.shields.io/badge/Editor-8B5CF6?style=flat-square" alt="Editor"></picture> | Back discarded a collage without asking |
| <picture><img src="https://img.shields.io/badge/Editor-8B5CF6?style=flat-square" alt="Editor"></picture> | Rotating lost typed album, folder, project and photo text along with its dialog |
| <picture><img src="https://img.shields.io/badge/Albums-10B981?style=flat-square" alt="Albums"></picture> | From five columns on, album menus vanished and “Secure in vault” was unreachable |
| <picture><img src="https://img.shields.io/badge/Duplicates-F59E0B?style=flat-square" alt="Duplicates"></picture> | Removing needed up to four confirmations, one of them mislabeled |
| <picture><img src="https://img.shields.io/badge/Files-6366F1?style=flat-square" alt="Files"></picture> | Back did nothing while a folder was loading |
| <picture><img src="https://img.shields.io/badge/Update-EC4899?style=flat-square" alt="Update"></picture> | The update button opened the settings at the top instead of at the update |

</details>

## 2.1.1
- Overwriting refuses lossy cases (HDR, motion photos, large panoramas)
- Sturdier vault when sharing from other apps
- Faster with large libraries
- ZIP archive keeps locations

<details>
<summary><picture><img align="absmiddle" src="https://cdn.jsdelivr.net/gh/Hiarni/Gimbo-Gallery@main/docs/badges/fix-en-13.svg" alt="13 bug fixes – Show list"></picture></summary>

<br>

| Area | What is better now |
|:--|:--|
| <picture><img src="https://img.shields.io/badge/Vault-EF4444?style=flat-square" alt="Vault"></picture> | A paused vault import could lose its files when something was shared again later |
| <picture><img src="https://img.shields.io/badge/Vault-EF4444?style=flat-square" alt="Vault"></picture> | Shared files without an extension got stuck in the vault and could not be restored |
| <picture><img src="https://img.shields.io/badge/Vault-EF4444?style=flat-square" alt="Vault"></picture> | If sharing failed or the vault was closed without importing, unencrypted copies were left behind |
| <picture><img src="https://img.shields.io/badge/Update-3B82F6?style=flat-square" alt="Update"></picture> | The update got stuck at “Installing” if you left the app during the download |
| <picture><img src="https://img.shields.io/badge/Opening-10B981?style=flat-square" alt="Opening"></picture> | A photo pick for another app was lost after Android restarted the app |
| <picture><img src="https://img.shields.io/badge/Files-14B8A6?style=flat-square" alt="Files"></picture> | Rotating inside the folder picker made the file tools forget source and target |
| <picture><img src="https://img.shields.io/badge/Messages-EC4899?style=flat-square" alt="Messages"></picture> | “Source missing” when copying and “Result waiting” disappeared immediately |
| <picture><img src="https://img.shields.io/badge/Widget-F97316?style=flat-square" alt="Widget"></picture> | The widget showed the wrong number of years around New Year |
| <picture><img src="https://img.shields.io/badge/Duplicates-F59E0B?style=flat-square" alt="Duplicates"></picture> | “Keep the sharpest” showed no progress and measured identical files several times |
| <picture><img src="https://img.shields.io/badge/Duplicates-F59E0B?style=flat-square" alt="Duplicates"></picture> | The exact search also read files that can never be duplicates |
| <picture><img src="https://img.shields.io/badge/Backup-6366F1?style=flat-square" alt="Backup"></picture> | A damaged backup file could crash the app on every start |
| <picture><img src="https://img.shields.io/badge/Backup-6366F1?style=flat-square" alt="Backup"></picture> | A project backup could be saved but not restored later; this is now caught when saving |
| <picture><img src="https://img.shields.io/badge/Editor-8B5CF6?style=flat-square" alt="Editor"></picture> | Overwriting shrank very large panoramas and reduced 4K videos to 1080p |

</details>

## 2.1.0
- Find blurry photos and see how much space sorting out frees
- Share without location
- Slideshow, "On this day" widget and "To vault" from other apps
- Album sections can be hidden and collapsed
- Background tasks with progress and notifications

<details>
<summary><picture><img align="absmiddle" src="https://cdn.jsdelivr.net/gh/Hiarni/Gimbo-Gallery@main/docs/badges/fix-en-9.svg" alt="9 bug fixes – Show list"></picture></summary>

<br>

| Area | What is better now |
|:--|:--|
| <picture><img src="https://img.shields.io/badge/Background-3B82F6?style=flat-square" alt="Background"></picture> | A duplicate scan running in the background for more than 4 minutes stopped showing progress on Android 12 and later |
| <picture><img src="https://img.shields.io/badge/Background-3B82F6?style=flat-square" alt="Background"></picture> | Export, backup, vault and transfer reported completion only inside the app, now also as a notification |
| <picture><img src="https://img.shields.io/badge/Duplicates-F59E0B?style=flat-square" alt="Duplicates"></picture> | An old duplicate result could not be discarded |
| <picture><img src="https://img.shields.io/badge/Archive-8B5CF6?style=flat-square" alt="Archive"></picture> | Archiving in the full view happened without a message and without undo |
| <picture><img src="https://img.shields.io/badge/Files-10B981?style=flat-square" alt="Files"></picture> | File tools showed “Delete” as the first button of each row and permanent deletion not in red |
| <picture><img src="https://img.shields.io/badge/Vault-EF4444?style=flat-square" alt="Vault"></picture> | In the vault “Delete” slid out of view in German, long press did not select |
| <picture><img src="https://img.shields.io/badge/Usability-EC4899?style=flat-square" alt="Usability"></picture> | Several switches could only be tapped on the switch itself and had no label for screen readers |
| <picture><img src="https://img.shields.io/badge/Usability-EC4899?style=flat-square" alt="Usability"></picture> | Filmstrip thumbnails in the full view were too small to tap |
| <picture><img src="https://img.shields.io/badge/Texts-6B7280?style=flat-square" alt="Texts"></picture> | “1 files saved” now reads “1 file saved” |

</details>

## 2.0.0
- Sort out as its own tab with stacks by source
- New card deck with swipe up for favorite
- More accurate duplicate search
- Customizable quick access, reorganized settings
- New look, better in landscape and on tablets

<details>
<summary><picture><img align="absmiddle" src="https://cdn.jsdelivr.net/gh/Hiarni/Gimbo-Gallery@main/docs/badges/fix-en-6.svg" alt="6 bug fixes – Show list"></picture></summary>

<br>

| Area | What is better now |
|:--|:--|
| <picture><img src="https://img.shields.io/badge/Duplicates-F59E0B?style=flat-square" alt="Duplicates"></picture> | "Similar photos" grouped different screenshots and photos with similar colors; photos already checked are compared once again |
| <picture><img src="https://img.shields.io/badge/Albums-8B5CF6?style=flat-square" alt="Albums"></picture> | All albums and folders had an accent-colored outline, now only selected ones do |
| <picture><img src="https://img.shields.io/badge/Sort_out-EC4899?style=flat-square" alt="Sort out"></picture> | Rotating the device in the middle of a swipe no longer loses the decision |
| <picture><img src="https://img.shields.io/badge/Sort_out-EC4899?style=flat-square" alt="Sort out"></picture> | "On this day" also finds photos across the turn of a month |
| <picture><img src="https://img.shields.io/badge/Sort_out-EC4899?style=flat-square" alt="Sort out"></picture> | A new round by size, age or random keeps its order, even when it replaces an old draft |
| <picture><img src="https://img.shields.io/badge/Sort_out-EC4899?style=flat-square" alt="Sort out"></picture> | Smoother sorting in large libraries, the counter for freed space no longer slows it down |

</details>

## 1.1.0
- More room: the top bar hides while scrolling
- Day headers and a date that follows the scroll
- Viewer with photo strip, close by swiping
- Trash with undo, search with suggestions

<details>
<summary><picture><img align="absmiddle" src="https://cdn.jsdelivr.net/gh/Hiarni/Gimbo-Gallery@main/docs/badges/fix-en-2.svg" alt="2 bug fixes – Show list"></picture></summary>

<br>

| Area | What is better now |
|:--|:--|
| <picture><img src="https://img.shields.io/badge/Gallery-8B5CF6?style=flat-square" alt="Gallery"></picture> | Folders with the same name on the device and the memory card show up separately ("Camera · Device", "Camera · Memory card") instead of as one |
| <picture><img src="https://img.shields.io/badge/Gallery-8B5CF6?style=flat-square" alt="Gallery"></picture> | The scroll position survives Android restarting the app, also with a custom sort order or column count |

</details>

## 1.0.0
- Important: new signing key and app ID; uninstall 0.97 once (back up vault and projects first)
- Updates right in the app
- Works as the default gallery
- New navigation, side bar on tablets and in landscape
- German and English only, APK 7 instead of 46 MB

## 0.97 Beta
- New app icon: its own color and a large motif, easy to tell apart on the home screen and in notifications

## 0.96 Beta
- Cloud backup only reads new and changed photos and no longer downloads anything, so it also makes progress in the background
- Pending vault tasks can be discarded

<details>
<summary><picture><img align="absmiddle" src="https://cdn.jsdelivr.net/gh/Hiarni/Gimbo-Gallery@main/docs/badges/fix-en-49.svg" alt="49 bug fixes – Show list"></picture></summary>

<br>

| Area | What is better now |
|:--|:--|
| <picture><img src="https://img.shields.io/badge/Gallery-8B5CF6?style=flat-square" alt="Gallery"></picture> | Removing an import reference no longer takes file access away from projects and video clips |
| <picture><img src="https://img.shields.io/badge/Gallery-8B5CF6?style=flat-square" alt="Gallery"></picture> | Very large imports are refused with a hint instead of pushing out older access such as the backup folder |
| <picture><img src="https://img.shields.io/badge/Gallery-8B5CF6?style=flat-square" alt="Gallery"></picture> | Thumbnails no longer reload on every system media change, a slow cloud provider no longer blocks the gallery |
| <picture><img src="https://img.shields.io/badge/Gallery-8B5CF6?style=flat-square" alt="Gallery"></picture> | Confirmation dialogs survive rotation, including deletion on Android 10 |
| <picture><img src="https://img.shields.io/badge/Gallery-8B5CF6?style=flat-square" alt="Gallery"></picture> | Background deletions no longer close the open editor or clear the whole selection |
| <picture><img src="https://img.shields.io/badge/Gallery-8B5CF6?style=flat-square" alt="Gallery"></picture> | Tapping the analysis notification now visibly shows the results |
| <picture><img src="https://img.shields.io/badge/Gallery-8B5CF6?style=flat-square" alt="Gallery"></picture> | A two-finger gesture on a video no longer disables swiping |
| <picture><img src="https://img.shields.io/badge/Gallery-8B5CF6?style=flat-square" alt="Gallery"></picture> | Day headings use the right date format in every language, notifications on Android 10–12 use the chosen app language |
| <picture><img src="https://img.shields.io/badge/Gallery-8B5CF6?style=flat-square" alt="Gallery"></picture> | Viewer controls are reachable with TalkBack, arrows point the right way in Arabic, Hebrew and Persian |
| <picture><img src="https://img.shields.io/badge/Gallery-8B5CF6?style=flat-square" alt="Gallery"></picture> | Sort and import-reference dialogs use the right color scheme, notification settings open without crashing |
| <picture><img src="https://img.shields.io/badge/Gallery-8B5CF6?style=flat-square" alt="Gallery"></picture> | File tools no longer show an old message when opened and give back old folder permissions |
| <picture><img src="https://img.shields.io/badge/Move-14B8A6?style=flat-square" alt="Move"></picture> | The prompt to finish moving appears even after another dialog or export, moving no longer silently turns into a copy |
| <picture><img src="https://img.shields.io/badge/Move-14B8A6?style=flat-square" alt="Move"></picture> | Copying and moving are no longer lost after choosing the folder, cancelling asks first |
| <picture><img src="https://img.shields.io/badge/Move-14B8A6?style=flat-square" alt="Move"></picture> | Files with very long names can be copied and keep their extension |
| <picture><img src="https://img.shields.io/badge/Move-14B8A6?style=flat-square" alt="Move"></picture> | A copy job can be resumed even if an original was edited afterwards |
| <picture><img src="https://img.shields.io/badge/Vault-EF4444?style=flat-square" alt="Vault"></picture> | Rotating now really no longer locks the vault, and the import list is kept |
| <picture><img src="https://img.shields.io/badge/Vault-EF4444?style=flat-square" alt="Vault"></picture> | A lost key leads to the reset option instead of a permanently locked vault, and resetting is crash-safe |
| <picture><img src="https://img.shields.io/badge/Vault-EF4444?style=flat-square" alt="Vault"></picture> | “Remove originals” checks each file separately with progress and reports exactly what was kept |
| <picture><img src="https://img.shields.io/badge/Vault-EF4444?style=flat-square" alt="Vault"></picture> | Vault copies keep the photos' location data |
| <picture><img src="https://img.shields.io/badge/Vault-EF4444?style=flat-square" alt="Vault"></picture> | The error of an aborted task stays visible, a damaged file no longer locks you out of the vault |
| <picture><img src="https://img.shields.io/badge/Vault-EF4444?style=flat-square" alt="Vault"></picture> | Vault thumbnails are cached and orphaned files are cleaned up |
| <picture><img src="https://img.shields.io/badge/Photo_editor-F59E0B?style=flat-square" alt="Photo editor"></picture> | “Overwrite original” keeps full resolution, capture date, location and camera data |
| <picture><img src="https://img.shields.io/badge/Photo_editor-F59E0B?style=flat-square" alt="Photo editor"></picture> | Covers, text, drawings and masks move with the image when cropping |
| <picture><img src="https://img.shields.io/badge/Photo_editor-F59E0B?style=flat-square" alt="Photo editor"></picture> | The HSL sliders no longer tint near-grey shadows and highlights |
| <picture><img src="https://img.shields.io/badge/Photo_editor-F59E0B?style=flat-square" alt="Photo editor"></picture> | Clone, heal and sharpening look the same in the preview and in large exports |
| <picture><img src="https://img.shields.io/badge/Photo_editor-F59E0B?style=flat-square" alt="Photo editor"></picture> | Large exports check free storage first, very large repair strokes show a clear message |
| <picture><img src="https://img.shields.io/badge/Photo_editor-F59E0B?style=flat-square" alt="Photo editor"></picture> | If overwriting is interrupted, both the original and your edits come back |
| <picture><img src="https://img.shields.io/badge/Photo_editor-F59E0B?style=flat-square" alt="Photo editor"></picture> | Undo, redo and overwrite survive rotating the device |
| <picture><img src="https://img.shields.io/badge/Photo_editor-F59E0B?style=flat-square" alt="Photo editor"></picture> | Mask sliders have fitting names and percentages, collages are saved at full sharpness |
| <picture><img src="https://img.shields.io/badge/Video_editor-EC4899?style=flat-square" alt="Video editor"></picture> | Clips with changed speed land at the right time in the export, muted clips with speed no longer hang |
| <picture><img src="https://img.shields.io/badge/Video_editor-EC4899?style=flat-square" alt="Video editor"></picture> | Fades sit at the right place in the preview, captions are no longer doubled during crossfades |
| <picture><img src="https://img.shields.io/badge/Video_editor-EC4899?style=flat-square" alt="Video editor"></picture> | “Replace source” also updates split and duplicated clips, one broken project no longer hides all others |
| <picture><img src="https://img.shields.io/badge/Video_editor-EC4899?style=flat-square" alt="Video editor"></picture> | Clip cards show rounded speed and the real length, the editor works with TalkBack and survives rotation |
| <picture><img src="https://img.shields.io/badge/Video_editor-EC4899?style=flat-square" alt="Video editor"></picture> | The video editor gives back file access it no longer needs |
| <picture><img src="https://img.shields.io/badge/Export-3B82F6?style=flat-square" alt="Export"></picture> | “1080p” means the short side, portrait videos export at 1080×1920 |
| <picture><img src="https://img.shields.io/badge/Export-3B82F6?style=flat-square" alt="Export"></picture> | Video export checks free storage first, an interrupted export no longer loses its source |
| <picture><img src="https://img.shields.io/badge/Backup-10B981?style=flat-square" alt="Backup"></picture> | Cloud backup holds up to 20,000 items and old versions no longer block it |
| <picture><img src="https://img.shields.io/badge/Backup-10B981?style=flat-square" alt="Backup"></picture> | Items on a removed SD card are no longer offered for deletion, local backup folders need no network |
| <picture><img src="https://img.shields.io/badge/Backup-10B981?style=flat-square" alt="Backup"></picture> | Restored archive items no longer appear twice, restoring starts without a long check |
| <picture><img src="https://img.shields.io/badge/Backup-10B981?style=flat-square" alt="Backup"></picture> | A deleted or unreadable item no longer stops the backup, it is skipped and reported |
| <picture><img src="https://img.shields.io/badge/Backup-10B981?style=flat-square" alt="Backup"></picture> | The app asks before overwriting an existing backup file, half-written files are cleaned up |
| <picture><img src="https://img.shields.io/badge/Backup-10B981?style=flat-square" alt="Backup"></picture> | “Back up now” works right away, backup and transfer notifications update more calmly |
| <picture><img src="https://img.shields.io/badge/Analysis-0EA5E9?style=flat-square" alt="Analysis"></picture> | Large duplicate and mood scans run without growing pauses |
| <picture><img src="https://img.shields.io/badge/Analysis-0EA5E9?style=flat-square" alt="Analysis"></picture> | A brief read error or changing the options no longer wipes finished results |
| <picture><img src="https://img.shields.io/badge/Analysis-0EA5E9?style=flat-square" alt="Analysis"></picture> | Deleted files disappear from the duplicate results while the report is kept |
| <picture><img src="https://img.shields.io/badge/Analysis-0EA5E9?style=flat-square" alt="Analysis"></picture> | Duplicate search compares photos including location data, counters read correctly for a single file |
| <picture><img src="https://img.shields.io/badge/Analysis-0EA5E9?style=flat-square" alt="Analysis"></picture> | Color moods no longer show deleted or archived photos |
| <picture><img src="https://img.shields.io/badge/Review-D946EF?style=flat-square" alt="Review"></picture> | An unfinished sort-through is not replaced without asking, archive and favorites apply only after deletion is confirmed |
| <picture><img src="https://img.shields.io/badge/Trash-E5A00D?style=flat-square" alt="Trash"></picture> | Trash deadlines are kept with partial access and survive the app closing during the confirmation |

</details>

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
