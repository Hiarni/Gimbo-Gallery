<div align="center">

<img src="https://cdn.jsdelivr.net/gh/twitter/twemoji@14.0.2/assets/svg/1f1e9-1f1ea.svg" width="18" alt="DE"> <a href="CHANGELOG.md">Deutsch</a> &nbsp;·&nbsp; <img src="https://cdn.jsdelivr.net/gh/twitter/twemoji@14.0.2/assets/svg/1f1ec-1f1e7.svg" width="18" alt="GB"> <b>English</b>

<img src="docs/icon.png" width="72" alt="Gimbo Galerie">

# Changelog

**Everything new in Gimbo Galerie, latest version first.**

[**Download APK**](../../releases/latest) · [**README**](README.en.md)

</div>

## 2.28.0
- Gestures your way: new "Gestures" section in the settings; in the viewer you choose what swiping up and down and double tapping do (close, info, zoom, favorite, share, edit, archive, trash or nothing)
- Sort out: swiping up can now be set freely too, like left and right
- Photo overview: pinching the columns and selecting by holding and dragging can each be turned off
- Quick access in color again: every tile has its own color, the rest of the app stays calm in the accent tone
- Sturdier: cloud backup, vault, updates and export handle errors, interruptions and large libraries much better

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
- Settings with search: everything collapsed as an overview, a search field finds every option; "What's new" shows only the current version, all changes are on GitHub
- Calmer scrolling: the top bar hides when scrolling down and returns right away when swiping up, the date handle drags comfortably through the whole library
- Albums your way: their own sort order (newest, name, count or custom), separate from the photo overview, and a cover picture of your choice; search now also finds albums and folders
- Editor rearranged: fixed header with undo, compare and export, tools at the bottom within thumb reach, larger preview, side panel in landscape
- Sort out with sound: videos play with sound (can be turned off, also right in the stack), in landscape with controls left and right
- Calmer look: uniform icons in the accent tone instead of colorful tiles; more display options with text size, bottom bar labels; landscape and notched devices without covered controls everywhere
- Less battery: no library reload when returning if nothing changed; sharp zoom version only when needed; the update file is deleted after installing (or kept in Downloads/Gimbo if you like)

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
- Permissions at a glance: on first start the app asks once for everything it needs (photos and videos, photo locations, notifications, media management, updates), with "Allow all"; never again after that. Reopen it under Settings → Privacy
- Manage media without asking: from Android 12, delete, trash and overwrite work without an Android confirmation every time, if you allow it
- Updates without asking: from Android 12 the app installs new versions quietly in the background
- The "On this day" widget switches to the new day shortly after midnight, even in deep sleep, instead of 24 hours after it was placed

## 2.25.0
- Calmer albums: every album and folder shows one large cover (the newest photo) instead of four small ones, with name and count close together below
- New update section like in Gimbo Calendar: version card with status and last check, "What's new" straight from the changelog, all fixes expandable
- More display options: pure black for OLED screens, compact, standard or airy thumbnails, video length on or off, date headers and album columns right in the settings
- Sorting out can be paused: "Continue later" remembers where you were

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
- Safe overwrite: photos and videos that cannot be replaced without loss (panoramas above 16384 px, Ultra HDR, motion photos, wide color gamut, HDR videos) are declined with a hint to save a copy; videos keep the original's resolution and bitrate
- Sturdier vault: files added via "Share" without an extension can be restored, the inbox lives safely in app storage, unencrypted temporary copies are cleaned up, a note about the screen lock
- Faster with large libraries: albums page, search, large collections, copying many files and large exports with many layers
- ZIP archive keeps the photos' locations and asks once for the permission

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
- Find blurry photos: a new source for sorting out checks the newest 500 photos for sharpness; for similar duplicates "Keep the sharpest" keeps the best one
- Storage at a glance: screenshots, old screenshots, videos and largest files show how much space they take
- Share without location: shared photos go out as a copy without GPS data, the original stays unchanged (Settings → Privacy)
- Slideshow in the full view, an "On this day" home screen widget and "Add to vault" straight from other apps via share
- Albums page: quick access and my albums can be hidden, every section collapses and remembers its state
- Background tasks report back: progress as a pill with name and percent, completion and errors as a notification, even with the app closed
- One style for duplicates, files, projects, trash, vault, video editor and search, centered on wide screens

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
- Sorting out is now a main feature: its own tab with a start page and stacks for newest, screenshots, videos, largest files, "On this day", oldest, random or an album
- New card deck: big photo with date and size, swipe up for favorite, stamps and a short vibration, large buttons, a counter for the space you free up
- More accurate duplicates: similar photos are found with a new image comparison, different screenshots and photos with the same colors no longer count as duplicates
- Customizable quick access in Albums: show, hide and reorder tiles, pin your own albums (Albums → Edit or Settings)
- Settings reorganized: expandable groups with an icon and a short description, language under Appearance
- New look: rounded Material icons, colored tiles, colors derived from the accent color, edge-to-edge app icon like Gimbo Air
- Landscape and tablets: buttons beside the photo when sorting out, quick access in one row, settings centered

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
- More room: header without the app name, Photos and Videos sit next to the buttons, the bar hides while scrolling and comes back when scrolling up
- Day headings as "Today", "Yesterday" and weekday, the date follows while scrolling, finer grid
- Full-screen view with a blurred photo background and a photo strip to jump, close by swiping down or with the back gesture
- Trash without a double confirmation, followed by "Undo"
- Search with suggestions: recent searches, months and folders
- Album shortcuts as a grid with counts, a short vibration when selecting
- Splash screen in the chosen theme instead of white

<details>
<summary><picture><img align="absmiddle" src="https://cdn.jsdelivr.net/gh/Hiarni/Gimbo-Gallery@main/docs/badges/fix-en-2.svg" alt="2 bug fixes – Show list"></picture></summary>

<br>

| Area | What is better now |
|:--|:--|
| <picture><img src="https://img.shields.io/badge/Gallery-8B5CF6?style=flat-square" alt="Gallery"></picture> | Folders with the same name on the device and the memory card show up separately ("Camera · Device", "Camera · Memory card") instead of as one |
| <picture><img src="https://img.shields.io/badge/Gallery-8B5CF6?style=flat-square" alt="Gallery"></picture> | The scroll position survives Android restarting the app, also with a custom sort order or column count |

</details>

## 1.0.0
- Important: new signing key and new app ID. Uninstall 0.97 once (back up the vault and projects first), then install 1.0. From now on updates arrive right in the app
- In-app updates: optionally checks for new versions and installs them, can be turned off under Settings → Updates
- Works as the default gallery: "Open with", "Share to", photo picker for other apps and "Use as" for wallpaper and contact photo
- New bottom bar with Photos, Albums and Search, videos as a filter at the top, favorites and sorting in the albums quick access
- Pink as the default color to match the icon, system colors from Android 12
- Editor sliders fill from their zero point, sorting with large buttons at the bottom
- Photos open out of their tile, scroll bar with month and year, smoother transitions when rearranging
- Albums show a mosaic of four photos, headings in the Inter typeface, HDR photos at full brightness
- Tablets and landscape: side rail instead of the bottom bar and more columns
- German and English only, both complete. Other system languages show English
- Smaller APK (7 MB instead of 46 MB)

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
