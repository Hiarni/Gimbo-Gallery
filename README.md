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
- **Videos vor- und zurückspulen:** Leiste zum Ziehen und Sprünge um 10 Sekunden, ohne dass die Karte mitwischt
- Stapel nach Neueste, Älteste, Zufall, Monat, unscharfen Fotos, Screenshots, Videos, größten Dateien, „An diesem Tag“ oder Album, mit Anzeige, wie viel Platz frei wird
- Bilanz, wie viel Platz du je Monat frei geräumt hast; per Schnelleinstellung direkt aus der Statusleiste starten
- Rückgängig und „Später fortsetzen“ jederzeit; gelöscht wird erst, wenn du am Ende bestätigst

<div align="center">

| Aussortieren | Serien | Videos spulen | Duplikate | Fotos |
| :---: | :---: | :---: | :---: | :---: |
| <img src=".github/screenshots/aussortieren.webp" width="160" alt="Aussortieren"> | <img src=".github/screenshots/serien.webp" width="160" alt="Serien"> | <img src=".github/screenshots/aussortieren-video.webp" width="160" alt="Video beim Aussortieren spulen"> | <img src=".github/screenshots/duplikate.webp" width="160" alt="Duplikate"> | <img src=".github/screenshots/fotos.webp" width="160" alt="Fotos"> |

| Fotoeditor | Zuschneiden | Videoeditor | Speichern | Projekte |
| :---: | :---: | :---: | :---: | :---: |
| <img src=".github/screenshots/editor.webp" width="160" alt="Fotoeditor: Anpassen mit einem Regler"> | <img src=".github/screenshots/zuschneiden.webp" width="160" alt="Fotoeditor: Zuschneiden"> | <img src=".github/screenshots/videoeditor.webp" width="160" alt="Videoeditor mit zwei Clips"> | <img src=".github/screenshots/speichern.webp" width="160" alt="Speichern als Kopie oder über das Original"> | <img src=".github/screenshots/projekte.webp" width="160" alt="Projekte"> |

| Alben | Großansicht | Kreativ | Dateien | Einstellungen |
| :---: | :---: | :---: | :---: | :---: |
| <img src=".github/screenshots/alben.webp" width="160" alt="Alben"> | <img src=".github/screenshots/grossansicht.webp" width="160" alt="Großansicht"> | <img src=".github/screenshots/kreativ.webp" width="160" alt="Kreativ"> | <img src=".github/screenshots/dateien.webp" width="160" alt="Dateien"> | <img src=".github/screenshots/einstellungen.webp" width="160" alt="Einstellungen"> |

<img src=".github/screenshots/querformat.webp" width="560" alt="Querformat: Papierkorb mit der Rückfrage vor dem Leeren">

</div>

## Funktionen

| Bereich | Was es tut |
| :--- | :--- |
| **Galerie** | Zoombares Raster mit scharfen Vorschaubildern, die für schnelles Scrollen aufgehoben werden, Monatsübersicht per Zusammenziehen, Suche nach Name, Album und Datum, Favoriten, Archiv, einzelne Dateien von anderswo einbinden, Papierkorb mit Großansicht, Gruppen nach Frist und Sortierung |
| **Schnell scrollen** | Leiste am Rand in allen langen Listen: Fotos, Alben, Duplikate, Dateien, Projekte, Papierkorb und Tresor; in der Fotoübersicht mit Datum |
| **Großansicht** | Zoom, Diashow, Motion Photos abspielen, HDR-Fotos in voller Helligkeit (ab Android 14), Videos mit Leiste und Sprüngen um 10 Sekunden, Details zu Datei, Kamera und Format |
| **Alben** | Eigene Alben und Geräteordner, eigene Sortierung und Titelbilder, Schnellzugriff |
| **Fotoeditor** | Vier Bereiche unter dem Bild: Zuschneiden, Anpassen, Filter und Markieren, darin runde Werkzeuge mit einem Regler. Licht, Farbe, Kurven, Masken, Zuschnitt mit Perspektive, Text, Pinsel, Verpixeln, Retusche und Ebenen; Bild gedrückt halten zeigt das Original; bis zu 100 Fotos auf einmal mit derselben Vorlage bearbeiten |
| **Videoeditor** | Gleich aufgebaut wie der Fotoeditor, mit Vorschau für einen Clip oder das ganze Video. Schnitt, bis zu 20 Clips mit Übergängen, Tempo, Musik und weitere Tonspuren, Text und Bilder über dem Video, Bewegung per Keyframes, Farbe und Filter, Standbild als Foto speichern |
| **Speichern** | Ein Knopf für beide Editoren: als Kopie oder über das Original; Format, Größe und Metadaten oder Auflösung und Qualität klappen bei Bedarf auf |
| **Projekte** | Bearbeitungen speichern sich selbst und lassen sich später fortsetzen, umbenennen und als Vorlage nutzen |
| **Kreativ** | Collagen aus 2 bis 9 Fotos, Rückblicke nach Monat und „An diesem Tag“, Fotos nach Farbstimmung und Moodboards daraus |
| **Duplikate** | Identische und auf Wunsch ähnliche Fotos finden: Überzählige identische Kopien sind schon markiert, zwei Tipper genügen, jede Datei zeigt ihren Ordner, Favoriten bleiben immer. Fehlt einer Kopie nur der Aufnahmeort, gilt sie als ähnlich, nicht als identisch. Jede weitere Suche prüft nur, was neu oder geändert ist |
| **Ordnung** | Eigene Dateiansicht für Ordner: anlegen, kopieren, verschieben, umbenennen, löschen; Aufnahmedatum ändern (auch aus dem Dateinamen) |
| **Sicherheit** | Verschlüsselter Tresor, auch direkt über „Teilen“ aus anderen Apps, Teilen ohne Standort und verkleinert |
| **Sicherung** | Projekte, Alben und Favoriten als kleine Datei, auch für ein anderes Handy; alles samt Originalen als ZIP; Fotos und Videos von selbst in einen Cloud-Ordner, auf Wunsch nur bei ungetakteter Verbindung oder beim Laden |
| **Bedienung** | Gesten frei belegbar, Hell (Standard), Dunkel oder Schwarz, Akzentfarbe, Schriftgröße, Tablet und Querformat samt Notch, Einstellungen nach Themen mit Suche, Hinweise bei Updates und Problemen |
| **Android** | Standard-Galerie für „Öffnen mit“, „Teilen“, Fotoauswahl und „Verwenden als“; Widgets „An diesem Tag“ und „Zufallsfoto“; Deutsch und Englisch |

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
- Updates tragen zwei Signaturen: die App installiert nur Pakete, deren Prüfsumme mit dem Gimbo-Release-Schlüssel unterschrieben ist, und Android prüft zusätzlich die APK-Signatur. Ein Update wartet, bis Export, Kopieren, Sicherung oder Tresor fertig sind. Über 1000 automatische Tests laufen bei jeder Änderung.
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
