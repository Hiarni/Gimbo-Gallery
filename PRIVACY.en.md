<div align="center">

<img src="https://cdn.jsdelivr.net/gh/twitter/twemoji@14.0.2/assets/svg/1f1e9-1f1ea.svg" width="18" alt="DE"> <a href="PRIVACY.md">Deutsch</a> &nbsp;·&nbsp; <img src="https://cdn.jsdelivr.net/gh/twitter/twemoji@14.0.2/assets/svg/1f1ec-1f1e7.svg" width="18" alt="GB"> <b>English</b>

</div>

# Privacy

Gimbo Galerie processes all photos, videos and settings exclusively on your device.

## Summary

- No ads, no analytics or tracking services
- Internet only for the update check: the app asks GitHub for the latest version (can be turned off under Settings → Update & info); photos and personal data never leave the device
- No account, no sign-up, nothing is sent to the developer
- Edits, albums, favorites and projects are stored in private app storage
- Reduced-size previews are kept in the app cache; the app removes those of deleted photos, at the latest the next time it opens
- The checksums of the duplicate search are kept in private app storage
- App data is excluded from Android device backups

## Permissions

| Permission | Purpose |
| :--- | :--- |
| Read photos and videos | Display, edit and manage your media |
| Media location | Show or keep the capture location only on request; compare complete files when searching for duplicates, so a missing capture location is noticed |
| Manage media | Delete and move without an extra Android prompt, the app asks itself |
| Notifications | Progress of exports, backups and transfers |
| Foreground service, wake lock | Finish long tasks while the screen is off |
| Biometrics | Unlock the vault via the Android device lock |
| Internet, install apps | Download and install new versions from GitHub |

## Vault

Vault content is encrypted with AES-256-GCM and stored in private app storage. The key is protected by the Android Keystore. The app neither reads nor stores biometric data or the device PIN. Uninstalling the app deletes the vault content.

## Project backup

The backup file is only created when you make one, and it stays where you save it. It contains projects, albums, favorites and archive marks with the name and size of the related photos, but no images. It also holds a shortened checksum of the Android device ID, so that the app can tell on restore whether it is the same device. Only pass the file on to people who may see this.

## Optional cloud and folder backup

Backup is off by default. If you choose a location through Android (for example a cloud provider), files are copied there. The terms and privacy policy of the chosen provider apply to that data.

## Your rights

Since the developer receives no personal data, there is no stored data to disclose, correct or delete. You remove local data by clearing the app data or uninstalling the app.

## Contact

Hiarni · [github.com/Hiarni](https://github.com/Hiarni)

Last updated: December 2026
