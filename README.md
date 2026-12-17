<div align="center">

<img src="https://cdn.jsdelivr.net/gh/twitter/twemoji@14.0.2/assets/svg/1f1e9-1f1ea.svg" width="18" alt="DE"> <b>Deutsch</b> &nbsp;·&nbsp; <img src="https://cdn.jsdelivr.net/gh/twitter/twemoji@14.0.2/assets/svg/1f1ec-1f1e7.svg" width="18" alt="GB"> <a href="README.en.md">English</a>

<img src="docs/icon.png" width="112" alt="Gimbo Galerie">

# Gimbo Galerie

**Galerie. Editor. Deine Ideen.**

![Version](https://img.shields.io/badge/Version-2.25.0-5b6cff)
![Android](https://img.shields.io/badge/Android-10%2B-3ddc84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack_Compose-7f52ff?logo=kotlin&logoColor=white)
![Lizenz](https://img.shields.io/badge/Lizenz-MIT-f5a623)

[**APK herunterladen**](../../releases/latest) · [**Alle Versionen**](../../releases) · [**Änderungen**](CHANGELOG.md)

<sub>Warnt Play Protect beim Installieren: <i>Trotzdem installieren</i></sub>

</div>

---

Lokale Foto- und Videogalerie mit integriertem Editor. Alle Medien bleiben auf dem Gerät.

### Aussortieren per Wischgeste

Die schnellste Art, Ordnung in die Galerie zu bringen: Foto für Foto wischen, wie bei einem Kartenstapel.

- **Links** zum Löschen vormerken, **rechts** behalten, **nach oben** als Favorit; was links und rechts passiert, ist einstellbar
- Eigene Startseite mit Stapeln: Neueste, unscharfe Fotos, Screenshots, alte Screenshots, Videos, größte Dateien, „An diesem Tag“, Älteste, Zufall oder ein Album; Speicherfresser zeigen gleich, wie viel Platz sie belegen
- Stempel, kurzes Vibrieren und Zähler, wie viel Speicher frei wird; jederzeit Rückgängig, Pause und später weitermachen
- Nichts wird gelöscht, bis du am Ende die Liste bestätigst

<div align="center">

| Aussortieren | Fotos | Alben | Editor |
| :---: | :---: | :---: | :---: |
| <img src=".github/screenshots/aussortieren.webp" width="200" alt="Aussortieren"> | <img src=".github/screenshots/fotos.webp" width="200" alt="Fotos"> | <img src=".github/screenshots/alben.webp" width="200" alt="Alben"> | <img src=".github/screenshots/editor.webp" width="200" alt="Editor"> |

</div>

## Funktionen

| Bereich | Inhalt |
| :--- | :--- |
| **Galerie** | Zoombares Raster mit „Heute“, „Gestern“ und mitlaufendem Datum, Suche mit Vorschlägen, Favoriten, Archiv, Papierkorb mit Rückgängig, eigene Alben, Geräteordner; Vollansicht mit Fotoleiste und Diashow, Schließen per Wischen nach unten; Widget „An diesem Tag“; als Standard-Galerie für „Öffnen mit“ und „Teilen an“; Tablet-Ansicht |
| **Fotoeditor** | Zuschnitt, Filter, Tonwertkurven, Text, Zeichnen, Stapelbearbeitung |
| **Videoeditor** | Schnitt, mehrere Clips, Musik, Overlays, Export |
| **Aussortieren** | Kartenstapel mit Wischgesten nach links, rechts und oben, Startseite mit Stapeln und Alben, Rückgängig, Weitermachen, Bilanz am Ende |
| **Extras** | Collagen, Erinnerungen, Farbstimmungen, Duplikate (gleiche Dateien und ähnliche Fotos, auf Wunsch bleibt das schärfste), anpassbarer, aus- und zuklappbarer Schnellzugriff mit eigenen Alben |
| **Sicherheit** | Verschlüsselter Tresor mit Gerätesperre, auch direkt über „Teilen“ aus anderen Apps; Fotos ohne Standort teilen; lokale Projektsicherungen, optionale Cloudsicherung |
| **Darstellung** | Hell, dunkel oder Tiefschwarz für OLED, Akzentfarbe oder Systemfarben, Vorschaubilder kompakt, standard oder luftig, Videolänge und Datumsüberschriften ein- und ausblendbar, Alben mit großem Titelbild |
| **Sprachen** | Deutsch und Englisch, in der App unter Einstellungen → Sprache wählbar; andere Systemsprachen zeigen Englisch |

Komplett kostenlos: keine Werbung, keine Käufe, keine Konten, keine Telemetrie. Nach Updates fragt die App nur GitHub, abschaltbar unter Einstellungen → Updates; dort steht auch „Was ist neu“.

## Bauen

Voraussetzungen: JDK 17 bis 24 (Gradle 8.13 läuft nicht mit neueren Versionen), Android SDK 36 mit Build Tools 36.0.0, SDK-Pfad in `local.properties`.

```sh
./gradlew assembleDebug
./gradlew testDebugUnitTest lintDebug
python3 scripts/package_release.py
```

| Variante | Befehl |
| :--- | :--- |
| Debug-APK | `./gradlew assembleDebug` |
| Release-Bundle | `./gradlew bundleRelease` |
| Übersetzungen prüfen | `python3 scripts/check_translations.py` |

## Projekt

- App-ID: `dev.hiarni.gimbo.gallery`
- Kotlin, Jetpack Compose, Material 3, Room, WorkManager, Media3

<p align="center"><img src="docs/banner.png" width="760" alt="Gimbo Galerie"></p>

## Lizenz und Rechtliches

- **Lizenz:** [MIT](LICENSE) © 2026 Hiarni
- **Drittanbieter:** [THIRD-PARTY-NOTICES.txt](THIRD-PARTY-NOTICES.txt), Lizenztexte in [LICENSES](LICENSES); in der App unter Einstellungen → Open-Source-Lizenzen
- **Datenschutz:** [PRIVACY.md](PRIVACY.md)
- Android ist eine Marke von Google LLC.

<div align="center">

© 2026 Hiarni

</div>
