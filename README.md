<div align="center">

<img src="https://cdn.jsdelivr.net/gh/twitter/twemoji@14.0.2/assets/svg/1f1e9-1f1ea.svg" width="18" alt="DE"> <b>Deutsch</b> &nbsp;·&nbsp; <img src="https://cdn.jsdelivr.net/gh/twitter/twemoji@14.0.2/assets/svg/1f1ec-1f1e7.svg" width="18" alt="GB"> <a href="README.en.md">English</a>

<img src="docs/icon.png" width="112" alt="Gimbo Galerie">

# Gimbo Galerie

**Galerie. Editor. Deine Ideen.**

![Version](https://img.shields.io/github/v/release/Hiarni/Gimbo-Gallery?label=Version&color=5b6cff)
![Android](https://img.shields.io/badge/Android-10%2B-3ddc84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack_Compose-7f52ff?logo=kotlin&logoColor=white)
![Lizenz](https://img.shields.io/badge/Lizenz-GPL--3.0-f5a623)

[**APK herunterladen**](../../releases/latest) · [**Alle Versionen**](../../releases) · [**Änderungen**](CHANGELOG.md)

<sub>Warnt Play Protect beim Installieren: <i>Trotzdem installieren</i></sub>

</div>

---

Lokale Foto- und Videogalerie mit Editor. Alle Medien bleiben auf dem Gerät.

## Schnellstart

1. [APK](../../releases/latest) laden und installieren.
2. Beim ersten Start einmal alle Berechtigungen erlauben, danach fragt die App nicht mehr.
3. Neue Versionen meldet die App von selbst, installiert wird ab Android 12 ohne Rückfrage.

## Highlight: Aussortieren per Wischgeste

Foto für Foto wischen wie bei einem Kartenstapel: **links** zum Löschen vormerken, **rechts** behalten, **nach oben** Favorit, jede Richtung frei belegbar.

- **Serienbilder als eine Karte:** das schärfste Foto ist schon gewählt, der Rest geht mit einem Wisch
- Stapel nach Neueste, Monat, unscharfen Fotos, Screenshots, Videos, größten Dateien, „An diesem Tag“ oder Album, mit Anzeige, wie viel Platz frei wird
- Bilanz, wie viel Platz du je Monat frei geräumt hast; per Schnelleinstellung direkt aus der Statusleiste starten
- Rückgängig und „Später fortsetzen“ jederzeit; gelöscht wird erst, wenn du am Ende bestätigst

<div align="center">

| Aussortieren | Serien | Fotos | Alben | Editor | Einstellungen |
| :---: | :---: | :---: | :---: | :---: | :---: |
| <img src=".github/screenshots/aussortieren.webp" width="160" alt="Aussortieren"> | <img src=".github/screenshots/serien.webp" width="160" alt="Serien"> | <img src=".github/screenshots/fotos.webp" width="160" alt="Fotos"> | <img src=".github/screenshots/alben.webp" width="160" alt="Alben"> | <img src=".github/screenshots/editor.webp" width="160" alt="Editor"> | <img src=".github/screenshots/einstellungen.webp" width="160" alt="Einstellungen"> |

<img src=".github/screenshots/querformat.webp" width="560" alt="Querformat: Papierkorb mit der Rückfrage vor dem Leeren">

</div>

## Funktionen

| Bereich | Was es tut |
| :--- | :--- |
| **Galerie** | Zoombares Raster mit scharfen Vorschaubildern, die für schnelles Scrollen aufgehoben werden, Datum und Ziehgriff, Monatsübersicht per Zusammenziehen, Motion Photos abspielen, Suche, Favoriten, Archiv, Papierkorb mit Großansicht, Gruppen nach Frist und Sortierung, Diashow, Widgets „An diesem Tag“ und „Zufallsfoto“ |
| **Alben** | Eigene Alben und Geräteordner, eigene Sortierung und Titelbilder, Schnellzugriff |
| **Fotoeditor** | Licht, Farbe, Kurven, Masken, Zuschnitt mit Perspektive, Text, Pinsel, Retusche, Ebenen, Filter |
| **Videoeditor** | Schnitt, mehrere Clips, Tempo, Musik, Text, Farbe, Standbild als Foto speichern |
| **Ordnung** | Duplikate, Speicherübersicht, Aufnahmedatum ändern (auch aus dem Dateinamen), Ordner kopieren, verschieben und umbenennen, Collagen |
| **Sicherheit** | Verschlüsselter Tresor, auch direkt über „Teilen“ aus anderen Apps, Teilen ohne Standort und verkleinert, ZIP- und Cloud-Sicherung |
| **Bedienung** | Gesten frei belegbar, Hell, Dunkel oder Schwarz, Akzentfarbe, Schriftgröße, Tablet und Querformat samt Notch, Einstellungen nach Themen mit Suche, Hinweise bei Updates und Problemen |
| **Android** | Standard-Galerie für „Öffnen mit“, „Teilen“, Fotoauswahl und „Verwenden als“; Deutsch und Englisch |

## Was geht, was nicht

- **Android 10 oder neuer**, Handy und Tablet.
- Fotos als JPEG oder PNG bis 16384 px, Videos bis 4K.
- Überschreiben lehnt Fotos ab, die dabei Daten verlieren würden (HDR, Motion Photos, Breitfarbraum); dann als Kopie speichern.
- Das Aufnahmedatum lässt sich bei JPEG, PNG, WebP und MP4 ändern, nicht bei HEIC oder GIF.
- Eigene Reihenfolge gibt es für Alben, nicht für die Fotoübersicht.
- Kein eigener Cloud-Dienst: Die Sicherung geht in einen Ordner, den Android anbietet, etwa Google Drive oder eine SD-Karte.

## Darauf ist Verlass

- Nichts wird ohne Bestätigung gelöscht: Du siehst vorher Anzahl und Größe und kannst jedes Bild einzeln prüfen und abwählen. Gelöschtes landet zuerst im Papierkorb, auch bei ganzen Ordnern, und lässt sich direkt danach rückgängig machen.
- Beim Überschreiben wird das Original vorher gesichert und nach einem Fehler wiederhergestellt.
- Beim Verschieben wird das Original erst gelöscht, wenn die Kopie sicher gespeichert ist.
- Export, Kopieren, Verschieben, Sicherung und Tresor laufen nach einem Abbruch oder Neustart an derselben Stelle weiter. Voller Speicher hält an, statt etwas halb zu lassen.
- Updates tragen zwei Signaturen: die App installiert nur Pakete, deren Prüfsumme mit dem Gimbo-Release-Schlüssel unterschrieben ist, und Android prüft zusätzlich die APK-Signatur. Ein Update wartet, bis Export, Kopieren, Sicherung oder Tresor fertig sind. Über 950 automatische Tests laufen bei jeder Änderung.
- Kein Konto, keine Werbung, keine Telemetrie. Die App verbindet sich nur mit GitHub (Updates), abschaltbar unter Einstellungen → Update & Info.

<p align="center"><img src="docs/banner.png" width="760" alt="Gimbo Galerie"></p>

## Lizenz

[GPL-3.0](LICENSE), ohne Gewähr: Veränderte Fassungen dürfen nur mit Quellcode und unter derselben Lizenz weitergegeben werden. Versionen bis 2.31.0 bleiben MIT. Enthält AndroidX, Jetpack Compose, Media3, Coil und weitere Bibliotheken (Apache-2.0) sowie die Schrift Inter (OFL-1.1), deren Bedingungen gelten; Liste in [THIRD-PARTY-NOTICES.txt](THIRD-PARTY-NOTICES.txt). Nur mit eigenen Medien oder mit Erlaubnis verwenden. [Datenschutz](PRIVACY.md). Android ist eine Marke von Google LLC.

## Bauen

JDK 17 bis 24, Android SDK 36 mit Build Tools 36.0.0, SDK-Pfad in `local.properties`:

```sh
./gradlew assembleDebug testDebugUnitTest lintDebug
python3 scripts/check_translations.py
```

<div align="center">

© 2026 Hiarni

</div>
