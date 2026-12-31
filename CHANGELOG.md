<div align="center">

<img src="https://cdn.jsdelivr.net/gh/twitter/twemoji@14.0.2/assets/svg/1f1e9-1f1ea.svg" width="18" alt="DE"> <b>Deutsch</b> &nbsp;·&nbsp; <img src="https://cdn.jsdelivr.net/gh/twitter/twemoji@14.0.2/assets/svg/1f1ec-1f1e7.svg" width="18" alt="GB"> <a href="CHANGELOG.en.md">English</a>

<img src="docs/icon.png" width="72" alt="Gimbo Galerie">

# Änderungen

**Alle Neuerungen in Gimbo Galerie, die neueste Version zuerst.**

[**APK herunterladen**](../../releases/latest) · [**README**](README.md)

</div>

## 2.55.0

- Speichern, Überschreiben, Video-Export und Collagen funktionieren wieder auf Android 15 und 16
- Fotoeditor neu aufgebaut: vier Bereiche statt langer Reiterleiste, runde Werkzeuge mit einem Regler und ein größeres Bild
- Videoeditor im selben Aufbau: Clips, Zuschneiden, Anpassen, Filter und Ton immer an derselben Stelle, Vorschau für einen Clip oder das ganze Video
- Ein Knopf zum Speichern: als Kopie oder über das Original, Format, Größe und Metadaten nur bei Bedarf
- Helles Design ist jetzt der Standard; eine eigene Wahl bleibt

<details>
<summary><picture><img align="absmiddle" src="https://cdn.jsdelivr.net/gh/Hiarni/Gimbo-Gallery@main/docs/badges/fix-de-13.svg" alt="13 Fehlerbehebungen – Liste anzeigen"></picture></summary>

<br>

| Bereich | Was jetzt besser ist |
|:--|:--|
| <picture><img src="https://img.shields.io/badge/Export-3B82F6?style=flat-square" alt="Export"></picture> | Ein gescheiterter Export sperrt keine weiteren mehr; liegt noch einer, bietet auch der Editor Fortsetzen und Verwerfen an |
| <picture><img src="https://img.shields.io/badge/Export-3B82F6?style=flat-square" alt="Export"></picture> | Schlägt ein Export fehl, nennt die Meldung den Grund und verdeckt die Werkzeuge nicht mehr |
| <picture><img src="https://img.shields.io/badge/Export-3B82F6?style=flat-square" alt="Export"></picture> | Fortsetzen eines unterbrochenen Überschreibens erkennt, wenn das Projekt inzwischen weiter bearbeitet wurde |
| <picture><img src="https://img.shields.io/badge/Export-3B82F6?style=flat-square" alt="Export"></picture> | Scheitert das Überschreiben eines Originals, speichert das geöffnete Projekt danach weiter jede Änderung |
| <picture><img src="https://img.shields.io/badge/Fotoeditor-F59E0B?style=flat-square" alt="Fotoeditor"></picture> | Der Zuschnittrahmen dreht sich mit dem Bild, und seine Ecken sind ganz zu greifen |
| <picture><img src="https://img.shields.io/badge/Fotoeditor-F59E0B?style=flat-square" alt="Fotoeditor"></picture> | Ein PNG lässt sich auch dann überschreiben, wenn für Kopien JPEG gewählt ist |
| <picture><img src="https://img.shields.io/badge/Videoeditor-EC4899?style=flat-square" alt="Videoeditor"></picture> | Die Vorschau wird nicht mehr abgeschnitten oder schwarz, wenn das Video angehalten ist und sich der Bereich oder die Lage ändert |
| <picture><img src="https://img.shields.io/badge/Videoeditor-EC4899?style=flat-square" alt="Videoeditor"></picture> | Ton ein- und ausblenden wirkt auch auf Musik und zusätzliche Tonspuren |
| <picture><img src="https://img.shields.io/badge/Videoeditor-EC4899?style=flat-square" alt="Videoeditor"></picture> | Hinzugefügte Clips, Musik und Bilder gehen nicht mehr verloren, wenn man das Handy beim Einlesen dreht; Speichern wartet, bis sie da sind |
| <picture><img src="https://img.shields.io/badge/Videoeditor-EC4899?style=flat-square" alt="Videoeditor"></picture> | Übergänge, Musik, Ebenen, Keyframes und verstärkter Ton sind in der Vorschau immer zu sehen und zu hören |
| <picture><img src="https://img.shields.io/badge/Videoeditor-EC4899?style=flat-square" alt="Videoeditor"></picture> | Wird ein Video überschrieben, das im geöffneten Projekt als Clip steckt, behält das Projekt das ungeschnittene Original |
| <picture><img src="https://img.shields.io/badge/Videoeditor-EC4899?style=flat-square" alt="Videoeditor"></picture> | Fehlt ein Clip oder ist ein Video zu kurz, sagt der Editor das, und die Vorschau erholt sich von selbst |
| <picture><img src="https://img.shields.io/badge/Bedienung-6366F1?style=flat-square" alt="Bedienung"></picture> | Die Abfrage der Berechtigungen beim ersten Start trägt Farben und Schrift der App |

</details>

## 2.54.1
- Duplikate: Fehlt einer Kopie nur der Aufnahmeort, gilt sie nicht mehr als identisch und wird nicht mehr zum Löschen vorgemerkt

<details>
<summary><picture><img align="absmiddle" src="https://cdn.jsdelivr.net/gh/Hiarni/Gimbo-Gallery@main/docs/badges/fix-de-2.svg" alt="2 Fehlerbehebungen – Liste anzeigen"></picture></summary>

<br>

| Bereich | Was jetzt besser ist |
|:--|:--|
| <picture><img src="https://img.shields.io/badge/Duplikate-F97316?style=flat-square" alt="Duplikate"></picture> | Fehlt der Zugriff auf Standorte, fragt die Suche danach. Ohne ihn merkt sie nichts von selbst vor und erklärt, warum |
| <picture><img src="https://img.shields.io/badge/Galerie-8B5CF6?style=flat-square" alt="Galerie"></picture> | Dreht eine andere App ein Foto unbemerkt in der Datei, zeigt die Übersicht spätestens nach einem Tag die neue Ausrichtung |

</details>

## 2.54.0

- Videos beim Aussortieren vor- und zurückspulen: Leiste zum Ziehen und Sprünge um 10 Sekunden, die Karte wischt dabei nicht mit
- Duplikate mehrfach schneller gefunden: Jede weitere Suche prüft nur, was neu oder geändert ist
- Duplikate einfacher aufräumen: Überzählige identische Kopien sind schon markiert, zwei Tipper genügen, und jede Datei zeigt ihren Ordner
- Leiste am Rand zum schnellen Scrollen in allen langen Listen, auch bei Duplikaten

<details>
<summary><picture><img align="absmiddle" src="https://cdn.jsdelivr.net/gh/Hiarni/Gimbo-Gallery@main/docs/badges/fix-de-11.svg" alt="11 Fehlerbehebungen – Liste anzeigen"></picture></summary>

<br>

| Bereich | Was jetzt besser ist |
|:--|:--|
| <picture><img src="https://img.shields.io/badge/Galerie-8B5CF6?style=flat-square" alt="Galerie"></picture> | Dreht eine andere App ein Foto und behält Datum und Größe, zeigt die Übersicht sofort die neue Ausrichtung |
| <picture><img src="https://img.shields.io/badge/Galerie-8B5CF6?style=flat-square" alt="Galerie"></picture> | Vorschaubilder von Fotos, die eine andere App gelöscht hat, verschwinden innerhalb etwa eines Tages auch bei geschlossener Galerie |
| <picture><img src="https://img.shields.io/badge/Bedienung-6366F1?style=flat-square" alt="Bedienung"></picture> | Knöpfe und Leisten liegen überall genau über der Navigationsleiste von Android, weder darunter noch mit doppeltem Abstand |
| <picture><img src="https://img.shields.io/badge/Tresor-EF4444?style=flat-square" alt="Tresor"></picture> | Fehler einer Tresor-Aufgabe bleiben nach dem Sperren sichtbar, abgeschnittene geteilte Dateien werden abgelehnt, zurückgeholte Fotos behalten ihr Datum |
| <picture><img src="https://img.shields.io/badge/Verschieben-14B8A6?style=flat-square" alt="Verschieben"></picture> | Eine geänderte Datei hält beim Verschieben die übrigen nicht mehr auf; unterbrochene Aufträge lassen sich sauber fortsetzen und melden erst fertig, wenn die Originale weg sind |
| <picture><img src="https://img.shields.io/badge/Fotoeditor-F59E0B?style=flat-square" alt="Fotoeditor"></picture> | Beim Überschreiben des Originals bleiben neuere Fassungen erhalten, Zeitzone und XMP-Angaben kommen mit, und Projekte behalten ihre Quelle |
| <picture><img src="https://img.shields.io/badge/Fotoeditor-F59E0B?style=flat-square" alt="Fotoeditor"></picture> | Auch Projekte, deren Bild über „Downloads“ gewählt wurde, behalten beim Überschreiben ihre Quelle; ein abgebrochenes Überschreiben lässt sich immer fortsetzen oder verwerfen |
| <picture><img src="https://img.shields.io/badge/Duplikate-F97316?style=flat-square" alt="Duplikate"></picture> | Favoriten werden nie zum Löschen vorgemerkt, gelöschte Kopien verschwinden sofort aus der Liste, und eine abgebrochene Auswahl bleibt abgebrochen |
| <picture><img src="https://img.shields.io/badge/Sicherung-10B981?style=flat-square" alt="Sicherung"></picture> | Neue Projektsicherungen finden auf einem anderen Handy die richtigen Fotos und zeigen nie fremde; Favoriten, archivierte Fotos und Daten kommen mit |
| <picture><img src="https://img.shields.io/badge/Sicherung-10B981?style=flat-square" alt="Sicherung"></picture> | Fehlt der Zugriff auf Fotos oder deren Standort, sagt die Sicherung das, statt nur Erfolg zu melden |
| <picture><img src="https://img.shields.io/badge/Verschieben-14B8A6?style=flat-square" alt="Verschieben"></picture> | Nach einer Unterbrechung behalten alle verschobenen Fotos Favorit, Album und Projekt, auch bei Tausenden |

</details>

## 2.53.0
- Neues App-Symbol „Fotostapel“ im Stil der Gimbo-Familie
- Fotoübersicht schneller und sparsamer: Fertige Vorschaubilder werden aufgehoben, Zurückscrollen und erneutes Öffnen lesen die großen Originale nicht jedes Mal neu
- Die App startet schneller

<details>
<summary><picture><img align="absmiddle" src="https://cdn.jsdelivr.net/gh/Hiarni/Gimbo-Gallery@main/docs/badges/fix-de-4.svg" alt="4 Fehlerbehebungen – Liste anzeigen"></picture></summary>

<br>

| Bereich | Was jetzt besser ist |
|:--|:--|
| <picture><img src="https://img.shields.io/badge/Hintergrund-0F766E?style=flat-square" alt="Hintergrund"></picture> | Export, Übertragung, Sicherung und Tresor-Import merken sich ihren Stand zuverlässig, auch wenn die App gleichzeitig hineinschaut |
| <picture><img src="https://img.shields.io/badge/Tresor-EF4444?style=flat-square" alt="Tresor"></picture> | In den Tresor geteilte Dateien hinterlassen keine unverschlüsselte Kopie mehr, wenn die App vor dem Import beendet wird |
| <picture><img src="https://img.shields.io/badge/Tresor-EF4444?style=flat-square" alt="Tresor"></picture> | Eine zweite Freigabe in den Tresor ersetzt die erste vollständig, auch nach dem Drehen |
| <picture><img src="https://img.shields.io/badge/Teilen-DB2777?style=flat-square" alt="Teilen"></picture> | Zum Teilen angelegte Kopien werden nach einem Tag auch ohne erneutes Teilen gelöscht |

</details>

## 2.52.1
- Endgültig löschen prüft vor jedem Schritt frisch, was noch im Papierkorb liegt: Zwischendurch Zurückgeholtes bleibt erhalten
- Verschieben löscht das Original erst, wenn die Kopie sicher auf dem Speicher liegt, und fragt nach, wenn etwas nicht klappt
- Teilen in den Tresor behält den Aufnahmeort

<details>
<summary><picture><img align="absmiddle" src="https://cdn.jsdelivr.net/gh/Hiarni/Gimbo-Gallery@main/docs/badges/fix-de-17.svg" alt="17 Fehlerbehebungen – Liste anzeigen"></picture></summary>

<br>

| Bereich | Was jetzt besser ist |
|:--|:--|
| <picture><img src="https://img.shields.io/badge/Papierkorb-E5A00D?style=flat-square" alt="Papierkorb"></picture> | Holst du ein Foto aus dem Papierkorb zurück, während die Löschfrage noch offen ist, wird es nicht mehr mitgelöscht |
| <picture><img src="https://img.shields.io/badge/Papierkorb-E5A00D?style=flat-square" alt="Papierkorb"></picture> | Großansicht im Papierkorb: Nach dem Löschen eines vergrößerten Fotos lässt sich weiterblättern, auch wenn ein Video folgt |
| <picture><img src="https://img.shields.io/badge/Papierkorb-E5A00D?style=flat-square" alt="Papierkorb"></picture> | Videos ohne Vorschaubild gelten im Papierkorb nicht mehr als nicht anzeigbar |
| <picture><img src="https://img.shields.io/badge/Papierkorb-E5A00D?style=flat-square" alt="Papierkorb"></picture> | Kopfzeile und Menü bleiben beim Neuladen des Papierkorbs stehen |
| <picture><img src="https://img.shields.io/badge/Papierkorb-E5A00D?style=flat-square" alt="Papierkorb"></picture> | Die Erinnerung an den Papierkorb geht bei offenem Editor oder Tresor nicht mehr verloren |
| <picture><img src="https://img.shields.io/badge/Papierkorb-E5A00D?style=flat-square" alt="Papierkorb"></picture> | Auch beim Löschen von mehr als 2000 Medien bleibt erhalten, was zwischendurch zurückgeholt wurde |
| <picture><img src="https://img.shields.io/badge/Papierkorb-E5A00D?style=flat-square" alt="Papierkorb"></picture> | Entfällt ein Löschen, weil das Gerät gedreht wurde oder nichts mehr im Papierkorb liegt, sagt es die App |
| <picture><img src="https://img.shields.io/badge/Verschieben-14B8A6?style=flat-square" alt="Verschieben"></picture> | Beim Verschieben wird das Original erst gelöscht, wenn die Kopie sicher auf dem Speicher liegt |
| <picture><img src="https://img.shields.io/badge/Verschieben-14B8A6?style=flat-square" alt="Verschieben"></picture> | Ordner kopieren: Fortsetzen oder Verwerfen löscht keine fertige Kopie mehr, deren Original schon fort ist |
| <picture><img src="https://img.shields.io/badge/Verschieben-14B8A6?style=flat-square" alt="Verschieben"></picture> | Scheitert beim Verschieben die Prüfung oder die Löschanfrage, fragt die App nach, statt still nur zu kopieren |
| <picture><img src="https://img.shields.io/badge/Dateien-14B8A6?style=flat-square" alt="Dateien"></picture> | Antwortet die Mediathek beim Löschen eines Ordners nicht, bricht die App ab, statt nur endgültiges Löschen anzubieten |
| <picture><img src="https://img.shields.io/badge/Dateien-14B8A6?style=flat-square" alt="Dateien"></picture> | Umbenennen in „Dateien“ behält das gemerkte Aufnahmedatum |
| <picture><img src="https://img.shields.io/badge/Tresor-EF4444?style=flat-square" alt="Tresor"></picture> | Beim Teilen in den Tresor bleibt der Aufnahmeort erhalten; fehlt die Freigabe dafür, fragt die App vorher |
| <picture><img src="https://img.shields.io/badge/Galerie-8B5CF6?style=flat-square" alt="Galerie"></picture> | Android 10: Wurde nur ein Teil gelöscht, erscheint nur noch die passende Meldung |
| <picture><img src="https://img.shields.io/badge/Einstellungen-64748B?style=flat-square" alt="Einstellungen"></picture> | Die Auswahl der Gesten drückt auf schmalen Bildschirmen und bei großer Schrift den Titel nicht mehr zusammen |
| <picture><img src="https://img.shields.io/badge/Einstellungen-64748B?style=flat-square" alt="Einstellungen"></picture> | Die Einstellungen öffnen wieder ohne alte Suche und zugeklappt |
| <picture><img src="https://img.shields.io/badge/Einstellungen-64748B?style=flat-square" alt="Einstellungen"></picture> | Quer auf großen Bildschirmen ist der Abstand zur Kamera nicht mehr doppelt |

</details>

## 2.52.0
- Löschen fragt jetzt immer nach: Hat die Galerie die Freigabe „Medien verwalten“, fragt Android nicht mehr, dann zeigt sie selbst eine kurze Rückfrage mit Vorschau
- Einstellungen neu geordnet: vier Themen statt zwölf einzelner Karten, nur eine Gruppe ist offen, ihr Inhalt rollt von selbst ins Bild, und die Suche findet weiter jede Option
- Die untere Leiste bleibt in den Einstellungen sichtbar, auf Tablets und im Querformat stehen die Einstellungen in der Seitenleiste
- Kurzes Ticken beim Seitenwechsel und beim Auswählen in den Einstellungen, Seiten blenden sanft ein

<details>
<summary><picture><img align="absmiddle" src="https://cdn.jsdelivr.net/gh/Hiarni/Gimbo-Gallery@main/docs/badges/fix-de-2.svg" alt="2 Fehlerbehebungen – Liste anzeigen"></picture></summary>

<br>

| Bereich | Was jetzt besser ist |
|:--|:--|
| <picture><img src="https://img.shields.io/badge/Tresor-EF4444?style=flat-square" alt="Tresor"></picture> | „Aufgabe verwerfen“ fragt jetzt nach, bevor geteilte Kopien gelöscht werden |
| <picture><img src="https://img.shields.io/badge/Einstellungen-64748B?style=flat-square" alt="Einstellungen"></picture> | Regler für Tage und Stunden zeigen ganze Zahlen statt „30,00“ |

</details>

## 2.51.0
- Aufnahmedatum ändern, für ein Foto oder Video oder für viele auf einmal, auf Wunsch aus dem Dateinamen; das Datum steht danach in der Datei und gilt auch in anderen Apps
- Standbild aus einem Video als Foto speichern, in voller Auflösung
- Neuer Papierkorb: gruppiert nach „Läuft bald ab“ und „Später“, Antippen zeigt das Bild groß, Halten wählt aus, „Leeren“ steht oben
- Löschen fragt kurz und klar nach, mit Vorschau, Anzahl und Größe, und lässt sich auch nach dem Aussortieren und bei Duplikaten rückgängig machen
- Ordner löschen legt Fotos und Videos in den Papierkorb, andere Dateien verschwinden nur, wenn du es ankreuzt
- Helles Design klarer und besser lesbar, Beschriftungen und Leisten passen auch auf kleinen Handys und Tablets
- Papierkorb, Archiv und Duplikate zeigen im Schnellzugriff, im Menü und in den Einstellungen, wie viel darin liegt
- Verschieben nimmt Projekte, begonnene Bearbeitungen, Favoriten, Alben und das Datum mit, auch nach einem Abbruch
- Sehr große Bibliotheken bleiben flüssig, die Cloud-Sicherung verwaltet bis zu 100.000 Fotos und Videos

<details>
<summary><picture><img align="absmiddle" src="https://cdn.jsdelivr.net/gh/Hiarni/Gimbo-Gallery@main/docs/badges/fix-de-43.svg" alt="43 Fehlerbehebungen – Liste anzeigen"></picture></summary>

<br>

| Bereich | Was jetzt besser ist |
|:--|:--|
| <picture><img src="https://img.shields.io/badge/Galerie-8B5CF6?style=flat-square" alt="Galerie"></picture> | Sehr große Bibliotheken sortieren im Hintergrund, Filter und Zurück aus der Vollansicht reagieren sofort |
| <picture><img src="https://img.shields.io/badge/Galerie-8B5CF6?style=flat-square" alt="Galerie"></picture> | Sortieren aus den Einstellungen bremst sehr große Bibliotheken nicht mehr |
| <picture><img src="https://img.shields.io/badge/Vollansicht-0EA5E9?style=flat-square" alt="Vollansicht"></picture> | Kachel oder Mitteilung bei einem von außen geöffneten Bild beendet die App nicht mehr, Fehler beim Öffnen werden immer gemeldet |
| <picture><img src="https://img.shields.io/badge/Vollansicht-0EA5E9?style=flat-square" alt="Vollansicht"></picture> | Bewegte Fotos pausieren, wenn die App im Hintergrund ist |
| <picture><img src="https://img.shields.io/badge/Vollansicht-0EA5E9?style=flat-square" alt="Vollansicht"></picture> | Uhr und Akkuanzeige sind in der Vollansicht auch im hellen Design lesbar |
| <picture><img src="https://img.shields.io/badge/Alben-10B981?style=flat-square" alt="Alben"></picture> | Langes Drücken trifft auch am Kachelrand, ein leer geräumter Ordner führt zurück zu den Alben, die Auswahl wird vorgelesen |
| <picture><img src="https://img.shields.io/badge/Duplikate-F97316?style=flat-square" alt="Duplikate"></picture> | Duplikate und Farbstimmungen lassen sich gleichzeitig analysieren |
| <picture><img src="https://img.shields.io/badge/Duplikate-F97316?style=flat-square" alt="Duplikate"></picture> | Eine beim Drehen abgebrochene Prüfung wird gemeldet |
| <picture><img src="https://img.shields.io/badge/Aussortieren-D946EF?style=flat-square" alt="Aussortieren"></picture> | „Favorit“ entfernt nie einen bestehenden Favoriten |
| <picture><img src="https://img.shields.io/badge/Aussortieren-D946EF?style=flat-square" alt="Aussortieren"></picture> | Ein Schärfe-Vorschlag mitten im Wisch hält die Karte nicht mehr fest und tauscht das Foto nicht aus |
| <picture><img src="https://img.shields.io/badge/Ideen-A855F7?style=flat-square" alt="Ideen"></picture> | Sehr große Sammlungen zeigen nach einem Neustart keine Seite ohne Titel mehr |
| <picture><img src="https://img.shields.io/badge/Editor-F59E0B?style=flat-square" alt="Editor"></picture> | Überschreiben: Abbrechen gleich nach dem Fortsetzen stellt immer erst das Original wieder her |
| <picture><img src="https://img.shields.io/badge/Editor-F59E0B?style=flat-square" alt="Editor"></picture> | Beim Drehen bleiben offene Dialoge, getippter Text und die Dateiauswahl erhalten |
| <picture><img src="https://img.shields.io/badge/Editor-F59E0B?style=flat-square" alt="Editor"></picture> | Dicke Striche verschwinden beim Zuschneiden erst, wenn auch ihr Rand draußen liegt |
| <picture><img src="https://img.shields.io/badge/Editor-F59E0B?style=flat-square" alt="Editor"></picture> | Die Filterstärke mischt mit dem Bild davor, nicht mit dem vorigen Filter |
| <picture><img src="https://img.shields.io/badge/Editor-F59E0B?style=flat-square" alt="Editor"></picture> | Die Zahleneingabe der Regler und die Collage-Dialoge bleiben beim Drehen offen |
| <picture><img src="https://img.shields.io/badge/Editor-F59E0B?style=flat-square" alt="Editor"></picture> | Reparieren mit halber Deckkraft wirkt bei langen Strichen überall gleich stark |
| <picture><img src="https://img.shields.io/badge/Editor-F59E0B?style=flat-square" alt="Editor"></picture> | Reparieren im großen Export füllt nicht mehr aus dem Objekt, das weg soll, auch wenn man es erst umfährt und dann ausfüllt |
| <picture><img src="https://img.shields.io/badge/Videos-EC4899?style=flat-square" alt="Videos"></picture> | Ton-Blenden laufen über Schnitte hinweg gleichmäßig, gespiegelte Videos drehen in die richtige Richtung, Tonspuren behalten beim Ziehen ihre Länge, das letzte Bild einer Überblendung ist nicht mehr schwarz |
| <picture><img src="https://img.shields.io/badge/Videos-EC4899?style=flat-square" alt="Videos"></picture> | Ein Import läuft weiter, wenn man das Werkzeug wechselt; erneutes Antippen eines Keyframes springt wieder hin |
| <picture><img src="https://img.shields.io/badge/Teilen-DB2777?style=flat-square" alt="Teilen"></picture> | Teilen ohne Standort klappt auch bei sehr langen Dateinamen |
| <picture><img src="https://img.shields.io/badge/Teilen-DB2777?style=flat-square" alt="Teilen"></picture> | Bei der Fotoauswahl für andere Apps bleibt der Hinweis bei großer Schrift lesbar |
| <picture><img src="https://img.shields.io/badge/Teilen-DB2777?style=flat-square" alt="Teilen"></picture> | Bei der Fotoauswahl für andere Apps ist der Titel vollständig lesbar |
| <picture><img src="https://img.shields.io/badge/Dateien-14B8A6?style=flat-square" alt="Dateien"></picture> | Projekte, begonnene Bearbeitungen, Favoriten und Alben ziehen beim Verschieben mit um, auch nach einem Abbruch mittendrin |
| <picture><img src="https://img.shields.io/badge/Dateien-14B8A6?style=flat-square" alt="Dateien"></picture> | Ordner kopieren lässt sich fortsetzen, auch wenn inzwischen Dateien gelöscht wurden oder das Ziel einen anderen Dateityp meldet |
| <picture><img src="https://img.shields.io/badge/Dateien-14B8A6?style=flat-square" alt="Dateien"></picture> | Cloud-Ordner, die noch laden, erscheinen nicht mehr leer und vervollständigen sich von selbst |
| <picture><img src="https://img.shields.io/badge/Dateien-14B8A6?style=flat-square" alt="Dateien"></picture> | Speichern und Bestätigen gehen während des Ladens nicht mehr still verloren |
| <picture><img src="https://img.shields.io/badge/Dateien-14B8A6?style=flat-square" alt="Dateien"></picture> | Wer Androids Löschdialog ablehnt, wird gefragt, was mit den Kopien geschehen soll |
| <picture><img src="https://img.shields.io/badge/Dateien-14B8A6?style=flat-square" alt="Dateien"></picture> | Lehnt man unter Android 10 mitten in der Löschreihe ab, wird nach den übrigen Originalen gefragt |
| <picture><img src="https://img.shields.io/badge/Dateien-14B8A6?style=flat-square" alt="Dateien"></picture> | Ein gerade geöffnetes Projekt zieht beim Verschieben mit um und lässt sich weiter bearbeiten |
| <picture><img src="https://img.shields.io/badge/Dateien-14B8A6?style=flat-square" alt="Dateien"></picture> | Bilder ohne Aufnahmedatum behalten beim Verschieben ihr Datum, statt auf heute zu springen; auch in den Widgets |
| <picture><img src="https://img.shields.io/badge/Tresor-EF4444?style=flat-square" alt="Tresor"></picture> | Nach dem Schließen des Tresors sind Screenshots wieder möglich, laufende Aufgaben melden keine falschen Fehler mehr |
| <picture><img src="https://img.shields.io/badge/Tresor-EF4444?style=flat-square" alt="Tresor"></picture> | Endet eine Aufgabe genau beim Entsperren, ist die Liste trotzdem vollständig |
| <picture><img src="https://img.shields.io/badge/Tresor-EF4444?style=flat-square" alt="Tresor"></picture> | Andere Apps können der Galerie keine internen Dateien mehr unterschieben |
| <picture><img src="https://img.shields.io/badge/Cloud--Sicherung-0284C7?style=flat-square" alt="Cloud-Sicherung"></picture> | Verschobene Dateien gelten in der Cloud-Sicherung nicht mehr als gelöscht |
| <picture><img src="https://img.shields.io/badge/Cloud--Sicherung-0284C7?style=flat-square" alt="Cloud-Sicherung"></picture> | Liegt der Sicherungsordner auf dem Gerät oder der SD-Karte, werden die Kopien nicht jedes Mal noch einmal gesichert |
| <picture><img src="https://img.shields.io/badge/Cloud--Sicherung-0284C7?style=flat-square" alt="Cloud-Sicherung"></picture> | Ohne Zugriff auf Fotos meldet die Sicherung einen Fehler statt Erfolg |
| <picture><img src="https://img.shields.io/badge/Cloud--Sicherung-0284C7?style=flat-square" alt="Cloud-Sicherung"></picture> | Die Liste „Löschungen prüfen“ bleibt beim Drehen offen |
| <picture><img src="https://img.shields.io/badge/Cloud--Sicherung-0284C7?style=flat-square" alt="Cloud-Sicherung"></picture> | Die Sicherung verwaltet bis zu 100.000 Fotos und Videos statt 30.000 |
| <picture><img src="https://img.shields.io/badge/Cloud--Sicherung-0284C7?style=flat-square" alt="Cloud-Sicherung"></picture> | Außerhalb der App umbenannte oder geänderte Kopien bleiben liegen und blockieren die Löschprüfung nicht mehr |
| <picture><img src="https://img.shields.io/badge/Cloud--Sicherung-0284C7?style=flat-square" alt="Cloud-Sicherung"></picture> | Nach dem Wechsel des Sicherungsordners werden die alten Kopien auf dem Gerät nicht noch einmal gesichert |
| <picture><img src="https://img.shields.io/badge/Sicherung-6366F1?style=flat-square" alt="Sicherung"></picture> | Die Importgrenze gilt auch beim Wiederherstellen auf einen USB-Stick |
| <picture><img src="https://img.shields.io/badge/Updates-2563EB?style=flat-square" alt="Updates"></picture> | Der Abbruch einer alten Installation stört die neue nicht mehr |

</details>

## 2.50.2
- „Ohne Standort teilen“ entfernt den Standort jetzt auch aus PNG- und WebP-Bildern vollständig
- Verschieben über „Dateien“ behält Favoriten, Archiv, Alben, Titelbild und die Cloud-Kopie
- Archiv, Sicherung und Tresor laufen bei vollem Speicher, unlesbaren oder sehr großen Dateien weiter oder melden den Grund, statt abzubrechen

<details>
<summary><picture><img align="absmiddle" src="https://cdn.jsdelivr.net/gh/Hiarni/Gimbo-Gallery@main/docs/badges/fix-de-39.svg" alt="39 Fehlerbehebungen – Liste anzeigen"></picture></summary>

<br>

| Bereich | Was jetzt besser ist |
|:--|:--|
| <picture><img src="https://img.shields.io/badge/Galerie-8B5CF6?style=flat-square" alt="Galerie"></picture> | Sortieren, Albumwahl, eigene Farbe und die Startseite lassen sich im Querformat vollständig bedienen |
| <picture><img src="https://img.shields.io/badge/Vollansicht-0EA5E9?style=flat-square" alt="Vollansicht"></picture> | Wischgesten für Favorit und Archiv wirken auch, wenn das Bild vor dem Laden der Galerie berührt wurde |
| <picture><img src="https://img.shields.io/badge/Alben-10B981?style=flat-square" alt="Alben"></picture> | Ein gewähltes Titelbild bleibt nach dem Verschieben des Fotos erhalten |
| <picture><img src="https://img.shields.io/badge/Alben-10B981?style=flat-square" alt="Alben"></picture> | Große Alben bremsen die Oberfläche nicht mehr |
| <picture><img src="https://img.shields.io/badge/Duplikate-F97316?style=flat-square" alt="Duplikate"></picture> | Beim Entfernen zählt eine Kopie im Papierkorb nicht mehr als behaltene Kopie, das letzte Foto bleibt sicher erhalten |
| <picture><img src="https://img.shields.io/badge/Duplikate-F97316?style=flat-square" alt="Duplikate"></picture> | Markierungen bleiben erhalten, wenn Android die App im Hintergrund beendet |
| <picture><img src="https://img.shields.io/badge/Duplikate-F97316?style=flat-square" alt="Duplikate"></picture> | Die Auswahlknöpfe wirken nur auf das, was der Filter zeigt, und lassen andere Markierungen stehen |
| <picture><img src="https://img.shields.io/badge/Duplikate-F97316?style=flat-square" alt="Duplikate"></picture> | Die Suche startet auch, wenn man während der Frage nach Benachrichtigungen dreht |
| <picture><img src="https://img.shields.io/badge/Ideen-A855F7?style=flat-square" alt="Ideen"></picture> | Eine gewählte Sammlung öffnet sich vor Papierkorb, Einstellungen und Dateien statt dahinter |
| <picture><img src="https://img.shields.io/badge/Ideen-A855F7?style=flat-square" alt="Ideen"></picture> | Die offene Collage bleibt erhalten, wenn ein Widget ein Foto darüber öffnet |
| <picture><img src="https://img.shields.io/badge/Editor-F59E0B?style=flat-square" alt="Editor"></picture> | Beim Überschreiben von PNG-Bildern bleiben Aufnahmedatum, Ort und Kamera erhalten |
| <picture><img src="https://img.shields.io/badge/Editor-F59E0B?style=flat-square" alt="Editor"></picture> | Pfeile behalten ihre Richtung beim Ändern der Größe, und gerade Pfeile verschwinden nicht mehr |
| <picture><img src="https://img.shields.io/badge/Editor-F59E0B?style=flat-square" alt="Editor"></picture> | Ein PNG-Export ändert die gemerkte Wahl der Metadaten nicht mehr |
| <picture><img src="https://img.shields.io/badge/Editor-F59E0B?style=flat-square" alt="Editor"></picture> | Projekt-, Text- und Schnittdialoge behalten beim Drehen ihre Eingaben |
| <picture><img src="https://img.shields.io/badge/Videos-EC4899?style=flat-square" alt="Videos"></picture> | Schnitte während des Einlesens von Clips oder Musik gehen nicht mehr verloren |
| <picture><img src="https://img.shields.io/badge/Videos-EC4899?style=flat-square" alt="Videos"></picture> | Ein geänderter Keyframe wird ersetzt statt verdoppelt |
| <picture><img src="https://img.shields.io/badge/Videos-EC4899?style=flat-square" alt="Videos"></picture> | Der erste Keyframe behält beim Speichern seine übrigen Werte |
| <picture><img src="https://img.shields.io/badge/Teilen-DB2777?style=flat-square" alt="Teilen"></picture> | „Ohne Standort teilen“ entfernt den Standort jetzt auch aus WebP-Bildern vollständig |
| <picture><img src="https://img.shields.io/badge/Teilen-DB2777?style=flat-square" alt="Teilen"></picture> | „Ohne Standort teilen“ entfernt den Standort auch aus Textangaben in PNG-Bildern |
| <picture><img src="https://img.shields.io/badge/Teilen-DB2777?style=flat-square" alt="Teilen"></picture> | Ein Bild mit falscher Dateiendung lässt das Teilen nicht mehr scheitern |
| <picture><img src="https://img.shields.io/badge/Teilen-DB2777?style=flat-square" alt="Teilen"></picture> | Bei vollem Speicher erscheint eine Meldung, statt dass ein halbes Bild geteilt wird |
| <picture><img src="https://img.shields.io/badge/Dateien-14B8A6?style=flat-square" alt="Dateien"></picture> | Verschieben in denselben Ordner lässt die Datei in Ruhe, statt eine Kopie „(2)“ anzulegen und das Original zu löschen |
| <picture><img src="https://img.shields.io/badge/Dateien-14B8A6?style=flat-square" alt="Dateien"></picture> | Eine fehlende Speicherkarte blockiert Übertragungen vom Gerätespeicher nicht mehr |
| <picture><img src="https://img.shields.io/badge/Dateien-14B8A6?style=flat-square" alt="Dateien"></picture> | „Neuer Ordner“ legt nur noch im angezeigten Ordner an |
| <picture><img src="https://img.shields.io/badge/Dateien-14B8A6?style=flat-square" alt="Dateien"></picture> | Beim Verschieben über „Dateien“ bleiben Favoriten, Archiv, Alben und Titelbild erhalten |
| <picture><img src="https://img.shields.io/badge/Dateien-14B8A6?style=flat-square" alt="Dateien"></picture> | Der Ordner bleibt sichtbar, wenn man in der Zielauswahl dreht |
| <picture><img src="https://img.shields.io/badge/Tresor-EF4444?style=flat-square" alt="Tresor"></picture> | „Originale entfernen“ stürzt nicht mehr ab, wenn ein Foto zweimal im Tresor liegt |
| <picture><img src="https://img.shields.io/badge/Tresor-EF4444?style=flat-square" alt="Tresor"></picture> | Erneutes Zurückholen bringt das Original auch dann wieder, wenn die frühere Datei inzwischen überschrieben wurde |
| <picture><img src="https://img.shields.io/badge/Tresor-EF4444?style=flat-square" alt="Tresor"></picture> | Pausieren bei vollem Speicher lässt die App nicht mehr abstürzen |
| <picture><img src="https://img.shields.io/badge/Sicherung-6366F1?style=flat-square" alt="Sicherung"></picture> | Eine nicht lesbare Datei verhindert nicht mehr das ganze Medienarchiv, sie wird übersprungen und gemeldet |
| <picture><img src="https://img.shields.io/badge/Sicherung-6366F1?style=flat-square" alt="Sicherung"></picture> | Bei vollem Speicher erscheint eine Meldung, statt dass die App abstürzt |
| <picture><img src="https://img.shields.io/badge/Sicherung-6366F1?style=flat-square" alt="Sicherung"></picture> | Ein Video mit unsinniger Dauer verhindert das Medienarchiv nicht mehr |
| <picture><img src="https://img.shields.io/badge/Sicherung-6366F1?style=flat-square" alt="Sicherung"></picture> | Eine Pause im letzten Moment gefährdet die fertige Sicherung nicht mehr |
| <picture><img src="https://img.shields.io/badge/Sicherung-6366F1?style=flat-square" alt="Sicherung"></picture> | Eine Datei über 20 GB verhindert das Medienarchiv nicht mehr, sie wird übersprungen und gemeldet |
| <picture><img src="https://img.shields.io/badge/Cloud--Sicherung-0284C7?style=flat-square" alt="Cloud-Sicherung"></picture> | Halbe Kopien nach einem getrennten Ziel räumt der nächste Lauf weg |
| <picture><img src="https://img.shields.io/badge/Cloud--Sicherung-0284C7?style=flat-square" alt="Cloud-Sicherung"></picture> | Verschobene Fotos behalten ihre Kopie, statt noch einmal hochgeladen zu werden |
| <picture><img src="https://img.shields.io/badge/Widgets-EAB308?style=flat-square" alt="Widgets"></picture> | Ein archiviertes oder gelöschtes Foto verschwindet aus dem Widget, auch wenn kein anderes nachrückt |
| <picture><img src="https://img.shields.io/badge/Hintergrund-0F766E?style=flat-square" alt="Hintergrund"></picture> | Die Aufgabenliste öffnet sich nicht mehr von selbst |
| <picture><img src="https://img.shields.io/badge/Einstellungen-64748B?style=flat-square" alt="Einstellungen"></picture> | Drehen während einer Abfrage öffnet sie nicht mehr doppelt |

</details>

## 2.50.1
- Signierte Updates: die App installiert nur Updates mit gültiger Gimbo-Signatur und wartet, bis Export, Kopieren, Sicherung oder Tresor fertig sind
- Deutlich schneller: großer Foto-Export um ein Vielfaches, Masken und Retusche flüssiger, Start, Suche und Raster ohne Ruckeln auch bei großen Bibliotheken
- Kopieren, Verschieben und Überschreiben setzen nach einem Abbruch sauber fort; Favoriten, Archiv und Alben ziehen beim Verschieben mit
- Cloud-Sicherung: „Jetzt sichern“ zeigt das Warten auf eine passende Verbindung und lässt sich abbrechen, kleine Dateien gehen zuerst
- Tresor, Sicherung und Teilen: voller Speicher hält an statt abzustürzen, eine unlesbare Datei bricht nicht mehr den ganzen Vorgang ab

<details>
<summary><picture><img align="absmiddle" src="https://cdn.jsdelivr.net/gh/Hiarni/Gimbo-Gallery@main/docs/badges/fix-de-184.svg" alt="184 Fehlerbehebungen – Liste anzeigen"></picture></summary>

<br>

| Bereich | Was jetzt besser ist |
|:--|:--|
| <picture><img src="https://img.shields.io/badge/Galerie-8B5CF6?style=flat-square" alt="Galerie"></picture> | Auswählen, Bearbeiten oder Öffnen für eine andere App beginnt nach dem Drehen nicht von vorn |
| <picture><img src="https://img.shields.io/badge/Galerie-8B5CF6?style=flat-square" alt="Galerie"></picture> | Auswahl in Alben und Tresor, Ordner-Aktionen und die Tresor-Standortabfrage überstehen das Drehen |
| <picture><img src="https://img.shields.io/badge/Galerie-8B5CF6?style=flat-square" alt="Galerie"></picture> | Fragt eine andere App nur nach Fotos oder Videos, lässt sich nichts anderes mehr zurückgeben |
| <picture><img src="https://img.shields.io/badge/Galerie-8B5CF6?style=flat-square" alt="Galerie"></picture> | Das Raster bleibt bei großen Bibliotheken flüssig, wenn neue Fotos dazukommen |
| <picture><img src="https://img.shields.io/badge/Galerie-8B5CF6?style=flat-square" alt="Galerie"></picture> | „Alle auswählen“ und „Entfernen“ gelten nur für sichtbare Bereiche, zugeklappte eigene Alben werden nicht mehr mitgelöscht |
| <picture><img src="https://img.shields.io/badge/Galerie-8B5CF6?style=flat-square" alt="Galerie"></picture> | Medien, deren Favorit aufgehoben wird, fallen aus der Auswahl, Löschen trifft nichts Unsichtbares mehr |
| <picture><img src="https://img.shields.io/badge/Galerie-8B5CF6?style=flat-square" alt="Galerie"></picture> | Beim ersten Start über „Öffnen mit“ oder Teilen verdeckt die Berechtigungsabfrage nichts mehr |
| <picture><img src="https://img.shields.io/badge/Galerie-8B5CF6?style=flat-square" alt="Galerie"></picture> | Bei einer Videoauswahl für andere Apps ist der Reiter „Videos“ gewählt |
| <picture><img src="https://img.shields.io/badge/Galerie-8B5CF6?style=flat-square" alt="Galerie"></picture> | Die Monatsübersicht ordnet Fotos kurz nach Mitternacht am Monatsersten nach einer Zeitumstellung richtig zu |
| <picture><img src="https://img.shields.io/badge/Galerie-8B5CF6?style=flat-square" alt="Galerie"></picture> | Andere Apps, die Fotos und Videos zugleich oder bestimmte Typen anfragen, bekommen die passende Auswahl |
| <picture><img src="https://img.shields.io/badge/Galerie-8B5CF6?style=flat-square" alt="Galerie"></picture> | Benachrichtigungen und die Schnelleinstellung schließen eine offene Collage nicht mehr, pausiertes Aussortieren zeigt den aktuellen Stand |
| <picture><img src="https://img.shields.io/badge/Galerie-8B5CF6?style=flat-square" alt="Galerie"></picture> | Zurück aus Screenshots oder Kreativ-Sammlungen, geöffnet in den Favoriten, führt zur Ausgangsseite |
| <picture><img src="https://img.shields.io/badge/Galerie-8B5CF6?style=flat-square" alt="Galerie"></picture> | Drehen während der Tresor-Prüfung oder dem Cloud-Löschen verschluckt das Ergebnis nicht mehr |
| <picture><img src="https://img.shields.io/badge/Galerie-8B5CF6?style=flat-square" alt="Galerie"></picture> | Nach „Favorit aufheben“ in der Ansicht aus den Favoriten lässt sich weiterblättern |
| <picture><img src="https://img.shields.io/badge/Galerie-8B5CF6?style=flat-square" alt="Galerie"></picture> | Eine ausgeworfene oder eingesteckte SD-Karte lädt die Bibliothek neu |
| <picture><img src="https://img.shields.io/badge/Galerie-8B5CF6?style=flat-square" alt="Galerie"></picture> | Der Hinweis nach einer beim Drehen abgebrochenen Tresor-Prüfung erscheint zuverlässig |
| <picture><img src="https://img.shields.io/badge/Galerie-8B5CF6?style=flat-square" alt="Galerie"></picture> | Die Ansicht behält ihre Liste beim Drehen und nach dem Editor, „Öffnen mit“ bekommt die volle Liste |
| <picture><img src="https://img.shields.io/badge/Galerie-8B5CF6?style=flat-square" alt="Galerie"></picture> | Favoriten und Archiv aus einer zweiten App-Instanz („Öffnen mit“) werden nicht mehr überschrieben |
| <picture><img src="https://img.shields.io/badge/Galerie-8B5CF6?style=flat-square" alt="Galerie"></picture> | Die Aufgaben-Pille im Papierkorb öffnet die Dateiübertragung sichtbar |
| <picture><img src="https://img.shields.io/badge/Galerie-8B5CF6?style=flat-square" alt="Galerie"></picture> | Collage und Aussortieren warten nach einem Prozessende auf die Bibliothek statt „nicht verfügbar“ zu zeigen |
| <picture><img src="https://img.shields.io/badge/Galerie-8B5CF6?style=flat-square" alt="Galerie"></picture> | Mit eingeschränktem Fotozugriff erscheint eine geänderte Auswahl beim Zurückkehren |
| <picture><img src="https://img.shields.io/badge/Galerie-8B5CF6?style=flat-square" alt="Galerie"></picture> | Schnelles Scrollen bricht nicht mehr benötigte Vorschaubilder sofort ab |
| <picture><img src="https://img.shields.io/badge/Galerie-8B5CF6?style=flat-square" alt="Galerie"></picture> | Die Info zeigt den Aufnahmeort auch bei Videos |
| <picture><img src="https://img.shields.io/badge/Galerie-8B5CF6?style=flat-square" alt="Galerie"></picture> | Die Suche ruckelt bei den ersten Tastendrücken nicht mehr |
| <picture><img src="https://img.shields.io/badge/Galerie-8B5CF6?style=flat-square" alt="Galerie"></picture> | Die Info zeigt den Aufnahmeort von Videos aus eingelesenen Ordnern wieder |
| <picture><img src="https://img.shields.io/badge/Galerie-8B5CF6?style=flat-square" alt="Galerie"></picture> | Die Suche hält die vorige Bibliothek nicht mehr im Speicher |
| <picture><img src="https://img.shields.io/badge/Galerie-8B5CF6?style=flat-square" alt="Galerie"></picture> | TalkBack sagt beim Favoriten-Knopf, ob die Fotos schon Favoriten sind |
| <picture><img src="https://img.shields.io/badge/Galerie-8B5CF6?style=flat-square" alt="Galerie"></picture> | Favoriten und Archiv liegen in einer eigenen Einstellungsdatei, Markieren wird bei großen Listen schneller |
| <picture><img src="https://img.shields.io/badge/Galerie-8B5CF6?style=flat-square" alt="Galerie"></picture> | Die Suche zeigt nach dem Neuladen der Bibliothek nicht mehr kurz alle Medien |
| <picture><img src="https://img.shields.io/badge/Galerie-8B5CF6?style=flat-square" alt="Galerie"></picture> | Lange Auswahllisten (Sammlungen, Übertragung, Tresor, Alben) bleiben beim Drehen erhalten |
| <picture><img src="https://img.shields.io/badge/Galerie-8B5CF6?style=flat-square" alt="Galerie"></picture> | Die Auswahl verliert Medien, die nicht mehr im Raster stehen |
| <picture><img src="https://img.shields.io/badge/Galerie-8B5CF6?style=flat-square" alt="Galerie"></picture> | Auswahl für andere Apps: über 200 Medien ein Hinweis statt eines Absturzes |
| <picture><img src="https://img.shields.io/badge/Galerie-8B5CF6?style=flat-square" alt="Galerie"></picture> | Auswahldialoge bleiben beim Drehen offen; eine geschlossene Auswahl kommt nicht mehr vorbefüllt zurück |
| <picture><img src="https://img.shields.io/badge/Galerie-8B5CF6?style=flat-square" alt="Galerie"></picture> | Andere Apps können wieder bis 1000 Medien auf einmal auswählen |
| <picture><img src="https://img.shields.io/badge/Galerie-8B5CF6?style=flat-square" alt="Galerie"></picture> | Weitere Rückfragen bleiben beim Drehen offen; der Tresor-Import übersteht wieder bis 2000 Einträge |
| <picture><img src="https://img.shields.io/badge/Galerie-8B5CF6?style=flat-square" alt="Galerie"></picture> | Android 10: Abbruch mitten im Löschen behält Alben, Favoriten und Archiv der schon verschobenen Fotos |
| <picture><img src="https://img.shields.io/badge/Galerie-8B5CF6?style=flat-square" alt="Galerie"></picture> | Verschieben wird nicht mehr still zur Kopie, wenn der System-Löschdialog nicht startet |
| <picture><img src="https://img.shields.io/badge/Galerie-8B5CF6?style=flat-square" alt="Galerie"></picture> | Ein kurz nicht erreichbarer Medienspeicher gilt nicht mehr als vollständige Bibliothek |
| <picture><img src="https://img.shields.io/badge/Galerie-8B5CF6?style=flat-square" alt="Galerie"></picture> | Collage: fehlen gewählte Fotos inzwischen, lässt sich unter der Mindestzahl nicht mehr fortfahren statt abzustürzen |
| <picture><img src="https://img.shields.io/badge/Galerie-8B5CF6?style=flat-square" alt="Galerie"></picture> | Bibliothek aktualisiert sich auch bei ununterbrochenen Änderungen (Kamera-Serie, Sync) |
| <picture><img src="https://img.shields.io/badge/Galerie-8B5CF6?style=flat-square" alt="Galerie"></picture> | Schnellerer Start: Favoriten und Archiv werden im Hintergrund gelesen |
| <picture><img src="https://img.shields.io/badge/Galerie-8B5CF6?style=flat-square" alt="Galerie"></picture> | Favoriten, Archiv und Importe stehen auch bereit, wenn die Bibliothek nicht lädt |
| <picture><img src="https://img.shields.io/badge/Vollansicht-0EA5E9?style=flat-square" alt="Vollansicht"></picture> | Fremde Dateien (per „Öffnen mit“) lassen sich nicht mehr als Favorit, im Archiv oder Album speichern |
| <picture><img src="https://img.shields.io/badge/Suche-06B6D4?style=flat-square" alt="Suche"></picture> | Ein neuer Suchbegriff hebt die Auswahl von Treffern auf, die nicht mehr angezeigt werden |
| <picture><img src="https://img.shields.io/badge/Alben-10B981?style=flat-square" alt="Alben"></picture> | Der Albenreiter rechnet beim Wiederkommen nicht mehr alles neu |
| <picture><img src="https://img.shields.io/badge/Alben-10B981?style=flat-square" alt="Alben"></picture> | Ordneraktionen aus den Alben treffen genau den gewählten Ordner, nicht einen gleichnamigen |
| <picture><img src="https://img.shields.io/badge/Aussortieren-D946EF?style=flat-square" alt="Aussortieren"></picture> | „Unscharfe Fotos“ meldet nicht mehr „keine gefunden“, wenn die Bibliothek noch lädt |
| <picture><img src="https://img.shields.io/badge/Aussortieren-D946EF?style=flat-square" alt="Aussortieren"></picture> | Android 10: Abbruch mittendrin zählt nur das Gelöschte und behält die übrigen Entscheidungen zum Fortsetzen |
| <picture><img src="https://img.shields.io/badge/Aussortieren-D946EF?style=flat-square" alt="Aussortieren"></picture> | Android 10: eine abgelehnte zweite Aktion bringt die laufende nicht durcheinander |
| <picture><img src="https://img.shields.io/badge/Aussortieren-D946EF?style=flat-square" alt="Aussortieren"></picture> | Aussortieren startet bei großen Bibliotheken schneller |
| <picture><img src="https://img.shields.io/badge/Duplikate-F97316?style=flat-square" alt="Duplikate"></picture> | „Entfernen prüfen“ nimmt nur, was der Filter zeigt |
| <picture><img src="https://img.shields.io/badge/Duplikate-F97316?style=flat-square" alt="Duplikate"></picture> | Große Duplikatmengen bringen die App beim Wechsel in den Hintergrund nicht mehr zum Absturz |
| <picture><img src="https://img.shields.io/badge/Duplikate-F97316?style=flat-square" alt="Duplikate"></picture> | Duplikat-Ansicht öffnet und aktualisiert schneller |
| <picture><img src="https://img.shields.io/badge/Ideen-A855F7?style=flat-square" alt="Ideen"></picture> | Die Ideen-Seite bleibt während der Stimmungsanalyse flüssig |
| <picture><img src="https://img.shields.io/badge/Ideen-A855F7?style=flat-square" alt="Ideen"></picture> | Pausieren der Stimmungsanalyse lässt kein Foto mehr ohne Ergebnis |
| <picture><img src="https://img.shields.io/badge/Editor-F59E0B?style=flat-square" alt="Editor"></picture> | „Lange Seite bis N“ gilt für den Zuschnitt, ein Ausschnitt verliert keine Auflösung mehr |
| <picture><img src="https://img.shields.io/badge/Editor-F59E0B?style=flat-square" alt="Editor"></picture> | Überschreiben schützt auch ältere Samsung-Bewegtfotos, deren Video nur am Dateiende hängt |
| <picture><img src="https://img.shields.io/badge/Editor-F59E0B?style=flat-square" alt="Editor"></picture> | Die Collage bleibt offen, wenn ihr Export nicht starten kann, statt verloren zu gehen |
| <picture><img src="https://img.shields.io/badge/Editor-F59E0B?style=flat-square" alt="Editor"></picture> | „Clip ersetzen“ im Videoeditor behält die Auswahl, auch wenn im Dateiauswähler gedreht wird |
| <picture><img src="https://img.shields.io/badge/Editor-F59E0B?style=flat-square" alt="Editor"></picture> | Die Videovorschau lädt beim Ziehen an Reglern erst nach kurzer Pause neu und flackert nicht mehr |
| <picture><img src="https://img.shields.io/badge/Editor-F59E0B?style=flat-square" alt="Editor"></picture> | Ebenen-Regler zeigen nach einem Zuschnitt den echten Wert und schneiden ihn nicht mehr ab |
| <picture><img src="https://img.shields.io/badge/Editor-F59E0B?style=flat-square" alt="Editor"></picture> | Der Hinweis beim Fototext nennt bis zu 4 Zeilen, der Cloud-Fortschritt zeigt den Dateinamen |
| <picture><img src="https://img.shields.io/badge/Editor-F59E0B?style=flat-square" alt="Editor"></picture> | Ein neuer Strich beim Markieren ist immer sichtbar, auch wenn der letzte ausgeblendet war |
| <picture><img src="https://img.shields.io/badge/Editor-F59E0B?style=flat-square" alt="Editor"></picture> | Ein von außen geöffnetes Bild schließt den offenen Editor, statt ihn mit dem neuen Bild und den alten Bearbeitungen weiterlaufen zu lassen |
| <picture><img src="https://img.shields.io/badge/Editor-F59E0B?style=flat-square" alt="Editor"></picture> | Lange Retusche-Striche und Pinselmasken rechnen deutlich schneller |
| <picture><img src="https://img.shields.io/badge/Editor-F59E0B?style=flat-square" alt="Editor"></picture> | Lange, dünne Reparieren-Striche quer übers Bild lassen sich in voller Größe exportieren |
| <picture><img src="https://img.shields.io/badge/Editor-F59E0B?style=flat-square" alt="Editor"></picture> | Pinselmasken sind auf Fotos im Quer- und Hochformat rund statt oval |
| <picture><img src="https://img.shields.io/badge/Editor-F59E0B?style=flat-square" alt="Editor"></picture> | Pinsel- und Freihandmasken bleiben nach dem Zuschneiden rund |
| <picture><img src="https://img.shields.io/badge/Editor-F59E0B?style=flat-square" alt="Editor"></picture> | Abbrechen beim Überschreiben lässt Projekte nicht mehr auf eine versteckte Kopie zeigen |
| <picture><img src="https://img.shields.io/badge/Editor-F59E0B?style=flat-square" alt="Editor"></picture> | Überschreiben nach einem Neustart ohne Schreibrecht lässt Projekte und Original unberührt |
| <picture><img src="https://img.shields.io/badge/Editor-F59E0B?style=flat-square" alt="Editor"></picture> | Regler im Editor ruckeln bei vielen Projekten nicht mehr |
| <picture><img src="https://img.shields.io/badge/Editor-F59E0B?style=flat-square" alt="Editor"></picture> | Freihand- und Pinselmasken: Vorschau und Export deutlich schneller |
| <picture><img src="https://img.shields.io/badge/Videos-EC4899?style=flat-square" alt="Videos"></picture> | Untertitel in Hochformat-Videos haben die richtige Größe und werden nicht mehr abgeschnitten |
| <picture><img src="https://img.shields.io/badge/Videos-EC4899?style=flat-square" alt="Videos"></picture> | Videokopien übernehmen den Standort der Quelle nicht mehr |
| <picture><img src="https://img.shields.io/badge/Videos-EC4899?style=flat-square" alt="Videos"></picture> | Videos über 24 Mbit/s werden nur noch als Kopie gespeichert, statt das Original schlechter zu überschreiben |
| <picture><img src="https://img.shields.io/badge/Export-3B82F6?style=flat-square" alt="Export"></picture> | Ein unlesbares Bild überspringt der Stapel-Export und meldet es, statt den ganzen Auftrag zu blockieren; voller Speicher unterbricht weiter zum Fortsetzen |
| <picture><img src="https://img.shields.io/badge/Export-3B82F6?style=flat-square" alt="Export"></picture> | „Verwerfen“ löscht halb geschriebene Exportdateien |
| <picture><img src="https://img.shields.io/badge/Export-3B82F6?style=flat-square" alt="Export"></picture> | Ein unterbrochenes Überschreiben lässt sich immer verwerfen, das Original kommt auch ohne Schreibrecht zurück |
| <picture><img src="https://img.shields.io/badge/Export-3B82F6?style=flat-square" alt="Export"></picture> | Video überschreiben benennt die fertige Datei um statt sie zu kopieren, das spart Zeit und Speicher |
| <picture><img src="https://img.shields.io/badge/Export-3B82F6?style=flat-square" alt="Export"></picture> | Sehr große Exporte ab 8192 px sind um ein Vielfaches schneller |
| <picture><img src="https://img.shields.io/badge/Export-3B82F6?style=flat-square" alt="Export"></picture> | Überschreiben nach einem Neustart fragt das Schreibrecht neu an, die Meldung beim Verwerfen stimmt |
| <picture><img src="https://img.shields.io/badge/Export-3B82F6?style=flat-square" alt="Export"></picture> | Ein neuer Export ersetzt nie einen liegengebliebenen Auftrag |
| <picture><img src="https://img.shields.io/badge/Export-3B82F6?style=flat-square" alt="Export"></picture> | Unter Android 10 blockiert eine abgebrochene Projektkopie das Fortsetzen nicht mehr |
| <picture><img src="https://img.shields.io/badge/Export-3B82F6?style=flat-square" alt="Export"></picture> | Nach einem Neustart fragt Fortsetzen nur nach dem Schreibrecht des betroffenen Fotos und meldet eine Ablehnung |
| <picture><img src="https://img.shields.io/badge/Export-3B82F6?style=flat-square" alt="Export"></picture> | Abbrechen beim Überschreiben lässt Projekte nicht mehr auf einer versteckten Kopie zurück |
| <picture><img src="https://img.shields.io/badge/Export-3B82F6?style=flat-square" alt="Export"></picture> | Auch ein Abbruch mitten im Umleiten der Projekte beim Überschreiben lässt sie nicht auf einer versteckten Kopie |
| <picture><img src="https://img.shields.io/badge/Export-3B82F6?style=flat-square" alt="Export"></picture> | Große JPEG-Exporte und Überschreiben sind deutlich schneller |
| <picture><img src="https://img.shields.io/badge/Export-3B82F6?style=flat-square" alt="Export"></picture> | Überschreiben liest das Original nur dann ein zweites Mal, wenn Projekte umgeleitet wurden |
| <picture><img src="https://img.shields.io/badge/Export-3B82F6?style=flat-square" alt="Export"></picture> | Große Exporte von BMP, GIF und DNG brechen nicht mehr ab |
| <picture><img src="https://img.shields.io/badge/Export-3B82F6?style=flat-square" alt="Export"></picture> | Reparieren in großen Exporten braucht weniger Speicher und Zeit |
| <picture><img src="https://img.shields.io/badge/Export-3B82F6?style=flat-square" alt="Export"></picture> | Stapel-Export ohne Standortfreigabe hält an und lässt sich fortsetzen |
| <picture><img src="https://img.shields.io/badge/Export-3B82F6?style=flat-square" alt="Export"></picture> | Foto-Export mit Perspektive wieder deutlich schneller |
| <picture><img src="https://img.shields.io/badge/Teilen-DB2777?style=flat-square" alt="Teilen"></picture> | Drehen beim Teilen ohne Standort meldet keinen Fehlschlag mehr |
| <picture><img src="https://img.shields.io/badge/Teilen-DB2777?style=flat-square" alt="Teilen"></picture> | Neu kodierte Fotos (HEIC und andere) behalten beim Teilen Aufnahmezeit und Kamera |
| <picture><img src="https://img.shields.io/badge/Dateien-14B8A6?style=flat-square" alt="Dateien"></picture> | Ordner kopieren scheitert nicht mehr, wenn sich der Quellordner danach ändert, und erkennt eine Quelle, die sich beim Kopieren ändert |
| <picture><img src="https://img.shields.io/badge/Dateien-14B8A6?style=flat-square" alt="Dateien"></picture> | Auswahl kopieren legt nach einem Absturz keine doppelten „(2)“-Dateien mehr an |
| <picture><img src="https://img.shields.io/badge/Dateien-14B8A6?style=flat-square" alt="Dateien"></picture> | Nach einer Ordner-Übertragung wird der Zugriff auf den Zielordner wieder freigegeben |
| <picture><img src="https://img.shields.io/badge/Dateien-14B8A6?style=flat-square" alt="Dateien"></picture> | Beim Verschieben ziehen Favoriten, Archiv und Albenzuordnung mit |
| <picture><img src="https://img.shields.io/badge/Dateien-14B8A6?style=flat-square" alt="Dateien"></picture> | Ein zu voller Zielordner wird vor dem Kopieren abgelehnt statt danach Duplikate zu hinterlassen |
| <picture><img src="https://img.shields.io/badge/Dateien-14B8A6?style=flat-square" alt="Dateien"></picture> | Abgebrochene oder verworfene Ordnerübertragungen geben das Zielrecht zurück |
| <picture><img src="https://img.shields.io/badge/Dateien-14B8A6?style=flat-square" alt="Dateien"></picture> | Erneutes Kopieren in eine fast volle Sicherung zählt schon vorhandene gleiche Dateien nicht doppelt |
| <picture><img src="https://img.shields.io/badge/Dateien-14B8A6?style=flat-square" alt="Dateien"></picture> | Kopieren oder Verschieben nach einem Prozessende: die abgebrochene Datei wird ersetzt statt eine „(2)“-Kopie anzulegen |
| <picture><img src="https://img.shields.io/badge/Dateien-14B8A6?style=flat-square" alt="Dateien"></picture> | Eine während des Kopierens gelöschte Datei wird übersprungen und gemeldet, statt die Übertragung dauerhaft zu blockieren |
| <picture><img src="https://img.shields.io/badge/Dateien-14B8A6?style=flat-square" alt="Dateien"></picture> | Ein abgelehntes Umbenennen oder Anlegen endet mit einer Fehlermeldung statt mit „Übertragung unterbrochen“ |
| <picture><img src="https://img.shields.io/badge/Dateien-14B8A6?style=flat-square" alt="Dateien"></picture> | Nicht lesbare Quellen (offline, Karte gezogen) unterbrechen das Kopieren, statt dauerhaft zu fehlen |
| <picture><img src="https://img.shields.io/badge/Dateien-14B8A6?style=flat-square" alt="Dateien"></picture> | Verschieben bestätigen prüft nur die bestätigten Dateien und bleibt an gelöschten Quellen nicht hängen |
| <picture><img src="https://img.shields.io/badge/Dateien-14B8A6?style=flat-square" alt="Dateien"></picture> | Übertragungen starten nach Androids Zeitlimit nicht mehr bei jedem Öffnen erneut |
| <picture><img src="https://img.shields.io/badge/Dateien-14B8A6?style=flat-square" alt="Dateien"></picture> | Übertragungen nehmen „Dateien“ nicht mehr die Freigabe des offenen Ordners weg |
| <picture><img src="https://img.shields.io/badge/Dateien-14B8A6?style=flat-square" alt="Dateien"></picture> | Nach Übertragungen wird das Sicherungsjournal nicht mehr ganz eingelesen |
| <picture><img src="https://img.shields.io/badge/Dateien-14B8A6?style=flat-square" alt="Dateien"></picture> | Ordnerkopien scheitern nicht mehr dauerhaft an falsch gemeldeten Dateigrößen |
| <picture><img src="https://img.shields.io/badge/Dateien-14B8A6?style=flat-square" alt="Dateien"></picture> | Verschieben löscht die Quelle nur, wenn sie vollständig gelesen wurde |
| <picture><img src="https://img.shields.io/badge/Dateien-14B8A6?style=flat-square" alt="Dateien"></picture> | Kopieren in einen Ordner löscht beim Fortsetzen oder Verwerfen keine gleichnamigen Dateien des Nutzers mehr |
| <picture><img src="https://img.shields.io/badge/Dateien-14B8A6?style=flat-square" alt="Dateien"></picture> | Dateiaktionen sind gesperrt, solange eine Übertragung unterbrochen ist |
| <picture><img src="https://img.shields.io/badge/Dateien-14B8A6?style=flat-square" alt="Dateien"></picture> | Halbe Kopien werden auch nach geänderter Standortfreigabe erkannt und aufgeräumt |
| <picture><img src="https://img.shields.io/badge/Dateien-14B8A6?style=flat-square" alt="Dateien"></picture> | Ordner kopieren: eine fremde Datei unter dem geplanten Namen wird weder überschrieben noch gelöscht |
| <picture><img src="https://img.shields.io/badge/Dateien-14B8A6?style=flat-square" alt="Dateien"></picture> | Fortgesetztes Ordner-Kopieren legt einen schon angelegten Unterordner nicht doppelt an |
| <picture><img src="https://img.shields.io/badge/Tresor-EF4444?style=flat-square" alt="Tresor"></picture> | Teilen in den Tresor übernimmt Dateien ohne Typangabe und meldet ausgelassene Dateien |
| <picture><img src="https://img.shields.io/badge/Tresor-EF4444?style=flat-square" alt="Tresor"></picture> | Tresor und Sicherung starten nach Androids Zeitlimit nicht mehr bei jedem Öffnen erneut |
| <picture><img src="https://img.shields.io/badge/Tresor-EF4444?style=flat-square" alt="Tresor"></picture> | Tausende gewählte Fotos in der Tresor-Auswahl bringen die App nicht mehr zum Absturz |
| <picture><img src="https://img.shields.io/badge/Tresor-EF4444?style=flat-square" alt="Tresor"></picture> | Fehlt die Standortfreigabe, hält der Tresor mit dem Grund an und lässt sich fortsetzen |
| <picture><img src="https://img.shields.io/badge/Tresor-EF4444?style=flat-square" alt="Tresor"></picture> | Teilen in den Tresor scheitert nicht mehr an sehr langen Dateinamen |
| <picture><img src="https://img.shields.io/badge/Tresor-EF4444?style=flat-square" alt="Tresor"></picture> | „Fortsetzen“ fragt nach der Standortfreigabe, wenn sie fehlt |
| <picture><img src="https://img.shields.io/badge/Tresor-EF4444?style=flat-square" alt="Tresor"></picture> | „Fortsetzen“ läuft auch ohne Standortfreigabe weiter, geteilte Einträge brauchen sie nicht |
| <picture><img src="https://img.shields.io/badge/Tresor-EF4444?style=flat-square" alt="Tresor"></picture> | Voller Speicher hält die Tresor-Aufgabe an und behält sie zum Fortsetzen |
| <picture><img src="https://img.shields.io/badge/Tresor-EF4444?style=flat-square" alt="Tresor"></picture> | Teilen in den Tresor: eine unlesbare Datei fehlt nur selbst, die übrigen kommen an |
| <picture><img src="https://img.shields.io/badge/Tresor-EF4444?style=flat-square" alt="Tresor"></picture> | Tresor schließen ruckelt nicht mehr bei offenem Auftrag |
| <picture><img src="https://img.shields.io/badge/Tresor-EF4444?style=flat-square" alt="Tresor"></picture> | Geteilte Kopien werden beim Schließen des Tresors sofort gelöscht |
| <picture><img src="https://img.shields.io/badge/Sicherung-6366F1?style=flat-square" alt="Sicherung"></picture> | Archiv-Wiederherstellung prüft die Projektgrenze vor dem Kopieren, eine Sicherung über der Grenze nennt den Grund |
| <picture><img src="https://img.shields.io/badge/Sicherung-6366F1?style=flat-square" alt="Sicherung"></picture> | Nach Androids Zeitlimit meldet die ZIP-Sicherung die Unterbrechung, statt still von vorn zu beginnen |
| <picture><img src="https://img.shields.io/badge/Sicherung-6366F1?style=flat-square" alt="Sicherung"></picture> | Eine pausierte Sicherung liest ihr Journal nur einmal statt bei jeder Rückkehr in die App |
| <picture><img src="https://img.shields.io/badge/Sicherung-6366F1?style=flat-square" alt="Sicherung"></picture> | Nach einer ZIP-Wiederherstellung bleibt der Zugriff auf den Ordner, Musik wiederhergestellter Videoprojekte geht nicht mehr verloren |
| <picture><img src="https://img.shields.io/badge/Sicherung-6366F1?style=flat-square" alt="Sicherung"></picture> | Der Ordner einer fertigen Wiederherstellung bleibt freigegeben, auch nach späteren Sicherungen, Kopien oder Ordnerwechseln |
| <picture><img src="https://img.shields.io/badge/Sicherung-6366F1?style=flat-square" alt="Sicherung"></picture> | Das ZIP-Archiv nimmt bis zu 60.000 Dateien, wie die Meldung sagt; ältere größere Archive bleiben lesbar |
| <picture><img src="https://img.shields.io/badge/Sicherung-6366F1?style=flat-square" alt="Sicherung"></picture> | Wiederherstellen aus dem Archiv startet und setzt fort, ohne das ganze Archiv noch einmal zu lesen |
| <picture><img src="https://img.shields.io/badge/Sicherung-6366F1?style=flat-square" alt="Sicherung"></picture> | Der Ordner einer mit älterer Version fertigen Wiederherstellung bleibt freigegeben |
| <picture><img src="https://img.shields.io/badge/Sicherung-6366F1?style=flat-square" alt="Sicherung"></picture> | Eine pausierte oder fehlgeschlagene Wiederherstellung lässt sich über die Aufgabenkarte fortsetzen, der Prüfdialog verdeckt sie nicht mehr |
| <picture><img src="https://img.shields.io/badge/Sicherung-6366F1?style=flat-square" alt="Sicherung"></picture> | Ein Tippen neben den Archiv-Prüfdialog verwirft die eingelesene Kopie nicht mehr |
| <picture><img src="https://img.shields.io/badge/Sicherung-6366F1?style=flat-square" alt="Sicherung"></picture> | Ein nach Prozessende gewähltes Wiederherstellungsziel startet die Wiederherstellung trotzdem |
| <picture><img src="https://img.shields.io/badge/Sicherung-6366F1?style=flat-square" alt="Sicherung"></picture> | Eine fehlgeschlagene Wiederherstellung zu verwerfen führt zurück zur Archivprüfung, das eingelesene Archiv bleibt für ein anderes Ziel |
| <picture><img src="https://img.shields.io/badge/Sicherung-6366F1?style=flat-square" alt="Sicherung"></picture> | Ein Medienarchiv, das während des Ladens der Bibliothek gewählt wird, enthält jetzt alle Medien statt leer zu sein |
| <picture><img src="https://img.shields.io/badge/Sicherung-6366F1?style=flat-square" alt="Sicherung"></picture> | Ein Medienarchiv auf dem Gerät prüft vorher den freien Platz |
| <picture><img src="https://img.shields.io/badge/Sicherung-6366F1?style=flat-square" alt="Sicherung"></picture> | Medienarchiv-Meldungen sprechen vom Medienarchiv statt von der Projektsicherung |
| <picture><img src="https://img.shields.io/badge/Sicherung-6366F1?style=flat-square" alt="Sicherung"></picture> | Eine zu große Mediathek für das Medienarchiv wird vor der Dateiwahl gemeldet |
| <picture><img src="https://img.shields.io/badge/Sicherung-6366F1?style=flat-square" alt="Sicherung"></picture> | Sicherungen nehmen Videoclips nur noch aus freigegebenen Quellen an |
| <picture><img src="https://img.shields.io/badge/Sicherung-6366F1?style=flat-square" alt="Sicherung"></picture> | Die Rückfrage „Sicherung ersetzen?“ bleibt beim Drehen offen |
| <picture><img src="https://img.shields.io/badge/Sicherung-6366F1?style=flat-square" alt="Sicherung"></picture> | Archiv-Wiederherstellung in Cloud-Ordner bricht nicht mehr an einem unlesbaren Video ab |
| <picture><img src="https://img.shields.io/badge/Cloud--Sicherung-0284C7?style=flat-square" alt="Cloud-Sicherung"></picture> | Die Cloud-Sicherung fragt nach der Standort-Freigabe und ersetzt ohne sie kopierte Fotos durch Kopien mit GPS, volle Zielordner sperren sie nicht mehr |
| <picture><img src="https://img.shields.io/badge/Cloud--Sicherung-0284C7?style=flat-square" alt="Cloud-Sicherung"></picture> | Ein großes Video blockiert die automatische Cloud-Sicherung nicht mehr, kleine Dateien kommen zuerst |
| <picture><img src="https://img.shields.io/badge/Cloud--Sicherung-0284C7?style=flat-square" alt="Cloud-Sicherung"></picture> | „Abbrechen“ erscheint nur während eines Laufs und stoppt nur diesen, die automatische Sicherung bleibt an |
| <picture><img src="https://img.shields.io/badge/Cloud--Sicherung-0284C7?style=flat-square" alt="Cloud-Sicherung"></picture> | Eine umbenannte oder geänderte Kopie bricht das Löschen der übrigen nicht mehr ab |
| <picture><img src="https://img.shields.io/badge/Cloud--Sicherung-0284C7?style=flat-square" alt="Cloud-Sicherung"></picture> | Ein volles Ziel meldet einmal „Speicher nicht verfügbar“ statt jede Datei scheitern zu lassen |
| <picture><img src="https://img.shields.io/badge/Cloud--Sicherung-0284C7?style=flat-square" alt="Cloud-Sicherung"></picture> | Bestätigtes Löschen läuft beim Drehen oder Verlassen der Seite weiter |
| <picture><img src="https://img.shields.io/badge/Cloud--Sicherung-0284C7?style=flat-square" alt="Cloud-Sicherung"></picture> | Eine Cloud-Ordnerliste, die noch lädt, löst kein erneutes Hochladen mehr aus |
| <picture><img src="https://img.shields.io/badge/Cloud--Sicherung-0284C7?style=flat-square" alt="Cloud-Sicherung"></picture> | Cloud-Ordner, die beim ersten Abfragen noch laden, werden bis zu 10 s abgewartet statt als Fehler zu enden |
| <picture><img src="https://img.shields.io/badge/Cloud--Sicherung-0284C7?style=flat-square" alt="Cloud-Sicherung"></picture> | Nach einem erfolgreichen Löschen verschwindet die alte Fehlermeldung |
| <picture><img src="https://img.shields.io/badge/Cloud--Sicherung-0284C7?style=flat-square" alt="Cloud-Sicherung"></picture> | „Jetzt sichern“ beachtet „Nur ohne Volumenbegrenzung“ |
| <picture><img src="https://img.shields.io/badge/Cloud--Sicherung-0284C7?style=flat-square" alt="Cloud-Sicherung"></picture> | „Löschungen prüfen“ ist während eines Abgleichs gesperrt statt zu hängen |
| <picture><img src="https://img.shields.io/badge/Cloud--Sicherung-0284C7?style=flat-square" alt="Cloud-Sicherung"></picture> | „Jetzt sichern“ zeigt an, wenn es auf eine passende Verbindung wartet, und lässt sich abbrechen |
| <picture><img src="https://img.shields.io/badge/Cloud--Sicherung-0284C7?style=flat-square" alt="Cloud-Sicherung"></picture> | Durch Neustart oder Update abgebrochene Cloud-Kopien werden ersetzt; Updates warten auf eine laufende Sicherung |
| <picture><img src="https://img.shields.io/badge/Papierkorb-E5A00D?style=flat-square" alt="Papierkorb"></picture> | Der Pfeil zurück hebt die Auswahl im Papierkorb und bei Duplikaten auf |
| <picture><img src="https://img.shields.io/badge/Widgets-EAB308?style=flat-square" alt="Widgets"></picture> | Widgets zeigen archivierte, gelöschte oder in den Tresor verschobene Fotos nicht mehr stundenlang weiter |
| <picture><img src="https://img.shields.io/badge/Widgets-EAB308?style=flat-square" alt="Widgets"></picture> | Ein Tipp aufs Widget verdrängt keine offene Collage oder Bearbeitung mehr |
| <picture><img src="https://img.shields.io/badge/Widgets-EAB308?style=flat-square" alt="Widgets"></picture> | Ein Widget-Tipp in die offene Galerie führt mit Zurück wieder in die Galerie; Auswahlen für andere Apps zeigen keine eigenen Rückfragen mehr |
| <picture><img src="https://img.shields.io/badge/Widgets-EAB308?style=flat-square" alt="Widgets"></picture> | Ein Widget-Foto schließt den offenen Tresor statt dahinter zu liegen |
| <picture><img src="https://img.shields.io/badge/Widgets-EAB308?style=flat-square" alt="Widgets"></picture> | Widgets folgen auf Android 10–12 der App-Sprache |
| <picture><img src="https://img.shields.io/badge/Hintergrund-0F766E?style=flat-square" alt="Hintergrund"></picture> | Voller Speicher bringt die App nicht mehr bei jedem Start zum Absturz |
| <picture><img src="https://img.shields.io/badge/Hintergrund-0F766E?style=flat-square" alt="Hintergrund"></picture> | Ein beschädigtes Bild lässt die Analyse nicht mehr bei jedem Start abstürzen |
| <picture><img src="https://img.shields.io/badge/Updates-2563EB?style=flat-square" alt="Updates"></picture> | Ein Update installiert nicht mitten in Export, Kopieren, Sicherung oder Tresor |
| <picture><img src="https://img.shields.io/badge/Updates-2563EB?style=flat-square" alt="Updates"></picture> | Updates werden nur installiert, wenn ihre Prüfsumme mit dem Gimbo-Release-Schlüssel signiert ist |
| <picture><img src="https://img.shields.io/badge/Updates-2563EB?style=flat-square" alt="Updates"></picture> | Ein neueres Update ohne gültige Signatur wird gemeldet statt als „aktuell“ zu gelten |
| <picture><img src="https://img.shields.io/badge/Updates-2563EB?style=flat-square" alt="Updates"></picture> | Unveränderte Antworten sparen GitHubs Abfragegrenze, eine erreichte Grenze wird beim Namen genannt |
| <picture><img src="https://img.shields.io/badge/Updates-2563EB?style=flat-square" alt="Updates"></picture> | Update wartet auch auf Arbeit, die während des Downloads gestartet wurde |
| <picture><img src="https://img.shields.io/badge/Einstellungen-64748B?style=flat-square" alt="Einstellungen"></picture> | Mit eigener Textgröße folgt Hell/Dunkel wieder dem System |
| <picture><img src="https://img.shields.io/badge/Einstellungen-64748B?style=flat-square" alt="Einstellungen"></picture> | Schnellzugriff bearbeiten: Hoch und Runter tauschen nur mit sichtbaren Kacheln |
| <picture><img src="https://img.shields.io/badge/Leistung-22C55E?style=flat-square" alt="Leistung"></picture> | Laufende Exporte oder Kopien laden die Bibliothek höchstens alle 10 Sekunden neu statt nach jeder Datei |
| <picture><img src="https://img.shields.io/badge/Leistung-22C55E?style=flat-square" alt="Leistung"></picture> | Verschieben liest Quelle und Kopie nicht mehr doppelt |
| <picture><img src="https://img.shields.io/badge/Leistung-22C55E?style=flat-square" alt="Leistung"></picture> | Die Monatsübersicht bleibt bei großen Bibliotheken flüssig |
| <picture><img src="https://img.shields.io/badge/Leistung-22C55E?style=flat-square" alt="Leistung"></picture> | Erinnerungen und Suchvorschläge halten die Oberfläche nicht mehr an |
| <picture><img src="https://img.shields.io/badge/Leistung-22C55E?style=flat-square" alt="Leistung"></picture> | Start und Rückkehr in die App laden die Bibliothek nur noch einmal |
| <picture><img src="https://img.shields.io/badge/Leistung-22C55E?style=flat-square" alt="Leistung"></picture> | Neuladen vergleicht die Bibliothek im Hintergrund, die Oberfläche ruckelt nicht |
| <picture><img src="https://img.shields.io/badge/Leistung-22C55E?style=flat-square" alt="Leistung"></picture> | Zurück zur Suche ist sofort da, auch mit großer Bibliothek |
| <picture><img src="https://img.shields.io/badge/Leistung-22C55E?style=flat-square" alt="Leistung"></picture> | Großer Export mit Text und Zeichnungen braucht viel weniger Zeit und Speicherplatz |
| <picture><img src="https://img.shields.io/badge/Leistung-22C55E?style=flat-square" alt="Leistung"></picture> | Duplikatsuche und Neuladen schreiben deutlich seltener in den Speicher |
| <picture><img src="https://img.shields.io/badge/Sicherheit-DC2626?style=flat-square" alt="Sicherheit"></picture> | Andere Apps und fremde Sicherungen können die Galerie keine privaten Dateipfade mehr öffnen lassen |

</details>

## 2.33.1
- Stabiler und schneller: Löschen, Drehen, Sicherung, Tresor und Ordner kopieren überarbeitet

<details>
<summary><picture><img align="absmiddle" src="https://cdn.jsdelivr.net/gh/Hiarni/Gimbo-Gallery@main/docs/badges/fix-de-11.svg" alt="11 Fehlerbehebungen – Liste anzeigen"></picture></summary>

<br>

| Bereich | Was jetzt besser ist |
|:--|:--|
| <picture><img src="https://img.shields.io/badge/Vollansicht-0EA5E9?style=flat-square" alt="Vollansicht"></picture> | Löschen wird bei Dateien aus anderen Apps nicht mehr angeboten, auch nicht per Geste |
| <picture><img src="https://img.shields.io/badge/Vollansicht-0EA5E9?style=flat-square" alt="Vollansicht"></picture> | Reagiert bei großen Bibliotheken flüssiger, ebenso Collage und Rückfrage vor dem Löschen |
| <picture><img src="https://img.shields.io/badge/Videoeditor-EC4899?style=flat-square" alt="Videoeditor"></picture> | Die Rückfrage beim Speichern übersteht das Drehen, das Überschreiben geht nicht mehr verloren |
| <picture><img src="https://img.shields.io/badge/Duplikate-F59E0B?style=flat-square" alt="Duplikate"></picture> | Zurück hebt zuerst die Auswahl auf |
| <picture><img src="https://img.shields.io/badge/Export-3B82F6?style=flat-square" alt="Export"></picture> | Stapel-Export und Berechtigungs-Assistent behalten ihren Stand beim Drehen |
| <picture><img src="https://img.shields.io/badge/Sicherung-6366F1?style=flat-square" alt="Sicherung"></picture> | Höchstens 1.000 Projekte wie in der Sicherung, dazu eine klare Meldung, wenn Projekte und Alben zu groß sind |
| <picture><img src="https://img.shields.io/badge/Dateien-14B8A6?style=flat-square" alt="Dateien"></picture> | Ordner kopieren und verschieben liest jede Datei deutlich seltener und ist damit schneller |
| <picture><img src="https://img.shields.io/badge/Galerie-8B5CF6?style=flat-square" alt="Galerie"></picture> | Bei langsamen Speicherorten stapeln sich beim Neuladen keine Einlesevorgänge importierter Dateien mehr |
| <picture><img src="https://img.shields.io/badge/Papierkorb-64748B?style=flat-square" alt="Papierkorb"></picture> | Fristen bleiben erhalten, solange die SD-Karte ausgeworfen ist |
| <picture><img src="https://img.shields.io/badge/Tresor-0F766E?style=flat-square" alt="Tresor"></picture> | Meldet „unterbrochen“ statt „abgeschlossen“, wenn Android die Aufgabe vorzeitig beendet |
| <picture><img src="https://img.shields.io/badge/Einstellungen-6B7280?style=flat-square" alt="Einstellungen"></picture> | Die Regler für Papierkorb-Aufbewahrung und Cloud-Intervall speichern erst beim Loslassen |

</details>

## 2.33.0
- Schärfere Vorschaubilder: Fotokacheln in der Übersicht und in Alben kommen bei JPEG, WebP und PNG direkt aus dem Original
- Querformat überarbeitet: Papierkorb, Rückfrage vor dem Löschen (Bild links, Details rechts), Fotoraster und Alben nutzen niedrige Bildschirme besser
- Bedienelemente liegen im Querformat nie unter der Kamera-Aussparung
- Große Schrift: Beschriftungen werden kleiner statt mitten im Wort umzubrechen

<details>
<summary><picture><img align="absmiddle" src="https://cdn.jsdelivr.net/gh/Hiarni/Gimbo-Gallery@main/docs/badges/fix-de-11.svg" alt="11 Fehlerbehebungen – Liste anzeigen"></picture></summary>

<br>

| Bereich | Was jetzt besser ist |
|:--|:--|
| <picture><img src="https://img.shields.io/badge/Papierkorb-64748B?style=flat-square" alt="Papierkorb"></picture> | „Zuletzt gelöscht“ sortiert nach dem Löschzeitpunkt |
| <picture><img src="https://img.shields.io/badge/Papierkorb-64748B?style=flat-square" alt="Papierkorb"></picture> | Zurück hebt zuerst die Auswahl auf, statt den Papierkorb zu schließen |
| <picture><img src="https://img.shields.io/badge/Papierkorb-64748B?style=flat-square" alt="Papierkorb"></picture> | Nach dem Umsortieren beginnt die Liste oben |
| <picture><img src="https://img.shields.io/badge/Papierkorb-64748B?style=flat-square" alt="Papierkorb"></picture> | Die Medienleiste in der Rückfrage folgt dem gewischten Bild |
| <picture><img src="https://img.shields.io/badge/Papierkorb-64748B?style=flat-square" alt="Papierkorb"></picture> | Die Auswahl bleibt erhalten, wenn Android die App im Hintergrund beendet hat |
| <picture><img src="https://img.shields.io/badge/Papierkorb-64748B?style=flat-square" alt="Papierkorb"></picture> | Große Papierkörbe reagieren beim Auswählen ohne Ruckeln |
| <picture><img src="https://img.shields.io/badge/Update-EC4899?style=flat-square" alt="Update"></picture> | Die tägliche Update-Prüfung startet auch, wenn Benachrichtigungen erst nach dem ersten Start erlaubt werden |
| <picture><img src="https://img.shields.io/badge/Fotoeditor-F59E0B?style=flat-square" alt="Fotoeditor"></picture> | Wird eine Datei beim Überschreiben anderswo gelöscht, sagt die Meldung, dass das Original als neue Datei zurückkam |
| <picture><img src="https://img.shields.io/badge/Fotoeditor-F59E0B?style=flat-square" alt="Fotoeditor"></picture> | Bei unbekanntem Speicherort wartet das Fortsetzen, statt eine doppelte Datei anzulegen |
| <picture><img src="https://img.shields.io/badge/Alben-10B981?style=flat-square" alt="Alben"></picture> | Leere Alben lassen sich auch bei sehr vielen alten Zuordnungen anlegen |
| <picture><img src="https://img.shields.io/badge/Galerie-8B5CF6?style=flat-square" alt="Galerie"></picture> | „Aussortieren“ klebt nicht mehr am Rand der Seitenleiste und steht in der unteren Leiste auch bei großer Schrift ganz da |

</details>

## 2.32.0
- Papierkorb neu: Raster oder Liste in fünf Größen, auch mit zwei Fingern zoombar
- Papierkorb sortieren nach Ablauf, zuletzt gelöscht, Größe oder Name
- Jede Kachel zeigt, wie viele Tage bleiben, rot kurz vor Ablauf
- Alles wiederherstellen oder den Papierkorb leeren mit einem Knopf
- Rückfrage vor dem Löschen mit großem Bild zum Durchwischen und Leiste aller Medien

<details>
<summary><picture><img align="absmiddle" src="https://cdn.jsdelivr.net/gh/Hiarni/Gimbo-Gallery@main/docs/badges/fix-de-1.svg" alt="1 Fehlerbehebung – Liste anzeigen"></picture></summary>

<br>

| Bereich | Was jetzt besser ist |
|:--|:--|
| <picture><img src="https://img.shields.io/badge/Galerie-8B5CF6?style=flat-square" alt="Galerie"></picture> | Meldungen liegen nicht mehr unter der Android-Navigation oder über den Knöpfen unten, auf keiner Seite |

</details>

## 2.31.1
- Gimbo Galerie steht jetzt unter der GPL-3.0 (bisher MIT): veränderte Fassungen bleiben offen

## 2.31.0
- Hinweise: Punkt am Zahnrad und an der betroffenen Einstellung, wenn etwas deine Aufmerksamkeit braucht
- Leise Benachrichtigung bei neuer Version oder fehlgeschlagener Cloud-Sicherung, einzeln abschaltbar
- Einmal am Tag im Hintergrund nach Updates suchen
- Vollansicht: Android-Leisten erscheinen und verschwinden mit den Bedienelementen
- Benachrichtigungen in der Akzentfarbe der App

<details>
<summary><picture><img align="absmiddle" src="https://cdn.jsdelivr.net/gh/Hiarni/Gimbo-Gallery@main/docs/badges/fix-de-27.svg" alt="27 Fehlerbehebungen – Liste anzeigen"></picture></summary>

<br>

| Bereich | Was jetzt besser ist |
|:--|:--|
| <picture><img src="https://img.shields.io/badge/Tresor-EF4444?style=flat-square" alt="Tresor"></picture> | Ohne Standort-Freigabe sichert der Tresor nicht mehr, sonst gingen die Standortdaten der gelöschten Originale verloren |
| <picture><img src="https://img.shields.io/badge/Fotoeditor-F59E0B?style=flat-square" alt="Fotoeditor"></picture> | Zuschneiden verschiebt und staucht Texte, Zeichnungen und Masken nicht mehr; Verpixelungen bleiben nach Hin und Her vollständig |
| <picture><img src="https://img.shields.io/badge/Fotoeditor-F59E0B?style=flat-square" alt="Fotoeditor"></picture> | Texte ganz außerhalb des Zuschnitts werden entfernt, wie der Hinweis verspricht |
| <picture><img src="https://img.shields.io/badge/Fotoeditor-F59E0B?style=flat-square" alt="Fotoeditor"></picture> | Wurde eine Datei während des Überschreibens anderswo gelöscht, kommt das Original als neue Datei zurück statt jeden Export zu blockieren |
| <picture><img src="https://img.shields.io/badge/Galerie-8B5CF6?style=flat-square" alt="Galerie"></picture> | Nach einem Neustart der App bleibt das Raster mit eigener Spaltenzahl an seiner Stelle |
| <picture><img src="https://img.shields.io/badge/Galerie-8B5CF6?style=flat-square" alt="Galerie"></picture> | In einer Kreativ-Sammlung wirken Aktionen nicht mehr auf eine vorher getroffene, unsichtbare Auswahl |
| <picture><img src="https://img.shields.io/badge/Galerie-8B5CF6?style=flat-square" alt="Galerie"></picture> | Suche, Sortieren nach Name und Ziehauswahl laufen auch in großen Bibliotheken flüssig |
| <picture><img src="https://img.shields.io/badge/Galerie-8B5CF6?style=flat-square" alt="Galerie"></picture> | Die Monatsübersicht erscheint nur noch bei Sortierung nach Datum |
| <picture><img src="https://img.shields.io/badge/Galerie-8B5CF6?style=flat-square" alt="Galerie"></picture> | Teilen ohne Standort: GIFs bleiben animiert, große Fotos behalten ihre Größe |
| <picture><img src="https://img.shields.io/badge/Fotoeditor-F59E0B?style=flat-square" alt="Fotoeditor"></picture> | Reparieren und Klonen am Bildrand färben nach dem Zuschneiden nicht mehr falsch ein |
| <picture><img src="https://img.shields.io/badge/Alben-10B981?style=flat-square" alt="Alben"></picture> | Die Favoriten-Kachel zählt gelöschte und archivierte Favoriten nicht mehr mit |
| <picture><img src="https://img.shields.io/badge/Alben-10B981?style=flat-square" alt="Alben"></picture> | Zuordnungen gelöschter Fotos werden aufgeräumt; Alben halten die Grenzen der Sicherung ein |
| <picture><img src="https://img.shields.io/badge/Sicherung-10B981?style=flat-square" alt="Sicherung"></picture> | Abgebrochene Ordner-Übertragungen lassen sich auch ohne eingesteckten Stick verwerfen, eigene Dateien im Ziel bleiben unangetastet |
| <picture><img src="https://img.shields.io/badge/Sicherung-10B981?style=flat-square" alt="Sicherung"></picture> | Eine zu große ZIP-Sicherung wird vor dem Kopieren abgelehnt statt nach Stunden |
| <picture><img src="https://img.shields.io/badge/Sicherung-10B981?style=flat-square" alt="Sicherung"></picture> | Wiederherstellen in einen Cloud-Ordner prüft vorher, ob die Dateien hineinpassen |
| <picture><img src="https://img.shields.io/badge/Cloud--Sicherung-0EA5E9?style=flat-square" alt="Cloud-Sicherung"></picture> | Ändert sich ein Foto während der Sicherung, bleibt keine verwaiste Kopie zurück |
| <picture><img src="https://img.shields.io/badge/Cloud--Sicherung-0EA5E9?style=flat-square" alt="Cloud-Sicherung"></picture> | Aufgeschobene Fotos werden als „im nächsten Lauf“ gemeldet, die Grenze stimmt (30.000) |
| <picture><img src="https://img.shields.io/badge/Verschieben-14B8A6?style=flat-square" alt="Verschieben"></picture> | Große Ordner werden deutlich schneller verschoben und kopiert |
| <picture><img src="https://img.shields.io/badge/Verschieben-14B8A6?style=flat-square" alt="Verschieben"></picture> | Zurück während des Ladens eines Ordners wirkt beim ersten Tippen |
| <picture><img src="https://img.shields.io/badge/Analyse-0EA5E9?style=flat-square" alt="Analyse"></picture> | Die Suche nach ähnlichen Fotos kommt auch in sehr großen Bibliotheken ans Ende |
| <picture><img src="https://img.shields.io/badge/Tresor-EF4444?style=flat-square" alt="Tresor"></picture> | Die Fortschrittsanzeige des Tresors belastet das System nicht mehr |
| <picture><img src="https://img.shields.io/badge/Benachrichtigungen-F59E0B?style=flat-square" alt="Benachrichtigungen"></picture> | Alle Benachrichtigungskanäle stehen gleich nach dem ersten Start in den Android-Einstellungen, in der App-Sprache |
| <picture><img src="https://img.shields.io/badge/Benachrichtigungen-F59E0B?style=flat-square" alt="Benachrichtigungen"></picture> | Die tägliche Update-Suche ruht, solange Benachrichtigungen aus sind |
| <picture><img src="https://img.shields.io/badge/Cloud--Sicherung-0EA5E9?style=flat-square" alt="Cloud-Sicherung"></picture> | Eine fehlgeschlagene Sicherung wurde nicht gemeldet, wenn die App gerade offen war |
| <picture><img src="https://img.shields.io/badge/Tresor-EF4444?style=flat-square" alt="Tresor"></picture> | Die Vollansicht im Tresor zeigt ihre Bedienelemente anfangs wie die Galerie |
| <picture><img src="https://img.shields.io/badge/Widget-F97316?style=flat-square" alt="Widget"></picture> | „Heute vor …“ zeigt keine archivierten Fotos mehr |
| <picture><img src="https://img.shields.io/badge/Update-EC4899?style=flat-square" alt="Update"></picture> | Drehen des Handys startet die Update-Suche und das Aufräumen nicht mehr neu |

</details>

## 2.30.0
- Aussortieren: Serienbilder als eine Karte, das schärfste Foto ist schon gewählt
- Aussortieren: Stapel nach Monat und Bilanz, wie viel Platz du je Monat frei geräumt hast
- Monatsübersicht: über die kleinste Rasterstufe hinaus zusammenziehen
- Motion Photos in der Vollansicht gedrückt halten, um sie abzuspielen
- Fotos beim Teilen verkleinern (Original, Groß, Klein)
- Widget „Zufallsfoto“ und Schnelleinstellung „Aussortieren“
- Einstellungen im Stil von Gimbo Kalender
- Schnellerer Start und flüssigeres Raster dank Startprofil und System-Miniaturen

<details>
<summary><picture><img align="absmiddle" src="https://cdn.jsdelivr.net/gh/Hiarni/Gimbo-Gallery@main/docs/badges/fix-de-3.svg" alt="3 Fehlerbehebungen – Liste anzeigen"></picture></summary>

<br>

| Bereich | Was jetzt besser ist |
|:--|:--|
| <picture><img src="https://img.shields.io/badge/Galerie-8B5CF6?style=flat-square" alt="Galerie"></picture> | Bei dauerhaft sichtbarem Ziehgriff verdeckte er die Anzahl in der Datumszeile |
| <picture><img src="https://img.shields.io/badge/Widget-0EA5E9?style=flat-square" alt="Widget"></picture> | Ein misslungenes Widget-Update konnte die ganze App beenden |
| <picture><img src="https://img.shields.io/badge/Start-3B82F6?style=flat-square" alt="Start"></picture> | Aufräumen beim Start lief auf dem Haupt-Thread und verzögerte das erste Bild |

</details>

## 2.29.0
- Datums-Ziehgriff auf Wunsch immer sichtbar (Einstellungen → Galerie & Sortierung)

<details>
<summary><picture><img align="absmiddle" src="https://cdn.jsdelivr.net/gh/Hiarni/Gimbo-Gallery@main/docs/badges/fix-de-1.svg" alt="1 Fehlerbehebung – Liste anzeigen"></picture></summary>

<br>

| Bereich | Was jetzt besser ist |
|:--|:--|
| <picture><img src="https://img.shields.io/badge/Galerie-14B8A6?style=flat-square" alt="Galerie"></picture> | Der Datums-Ziehgriff verschwand nach dem Scrollen so schnell, dass man ihn kaum greifen konnte |

</details>

## 2.28.0
- Gesten frei belegbar: Wischen hoch und runter und Doppeltippen in der Vollansicht, Wischen nach oben beim Aussortieren
- Spalten-Zoom und Auswählen per Ziehen in der Fotoübersicht einzeln abschaltbar
- Schnellzugriff wieder farbig
- Robuster bei Cloud-Sicherung, Tresor, Updates und Export

<details>
<summary><picture><img align="absmiddle" src="https://cdn.jsdelivr.net/gh/Hiarni/Gimbo-Gallery@main/docs/badges/fix-de-17.svg" alt="17 Fehlerbehebungen – Liste anzeigen"></picture></summary>

<br>

| Bereich | Was jetzt besser ist |
|:--|:--|
| <picture><img src="https://img.shields.io/badge/Vollansicht-0EA5E9?style=flat-square" alt="Vollansicht"></picture> | Ein zurückgezogenes Wischen nach unten schloss die Vollansicht trotzdem |
| <picture><img src="https://img.shields.io/badge/Galerie-14B8A6?style=flat-square" alt="Galerie"></picture> | „Alle auswählen“ und „Album“ mit sehr vielen Fotos ließ die App abstürzen, sobald sie in den Hintergrund ging |
| <picture><img src="https://img.shields.io/badge/Galerie-14B8A6?style=flat-square" alt="Galerie"></picture> | Im Querformat führte das Ändern der Spalten mit zwei Fingern zu einer Fehlermeldung oder springenden Spalten |
| <picture><img src="https://img.shields.io/badge/Galerie-14B8A6?style=flat-square" alt="Galerie"></picture> | Die Suche stockte in großen Bibliotheken bei jedem Tastendruck |
| <picture><img src="https://img.shields.io/badge/Sicherung-6366F1?style=flat-square" alt="Sicherung"></picture> | Eine einzige unlesbare Datei stoppte die ganze Cloud-Sicherung, alles danach wurde nie gesichert |
| <picture><img src="https://img.shields.io/badge/Sicherung-6366F1?style=flat-square" alt="Sicherung"></picture> | Ab 20.000 Fotos und Videos sicherte die Cloud-Sicherung gar nichts mehr |
| <picture><img src="https://img.shields.io/badge/Sicherung-6366F1?style=flat-square" alt="Sicherung"></picture> | Erster Lauf und Aufräumen der Cloud-Sicherung dauerten in großen Bibliotheken sehr lange |
| <picture><img src="https://img.shields.io/badge/Sicherung-6366F1?style=flat-square" alt="Sicherung"></picture> | Ein Stromausfall im falschen Moment beim Überschreiben konnte das Original kosten |
| <picture><img src="https://img.shields.io/badge/Tresor-0F766E?style=flat-square" alt="Tresor"></picture> | An den Tresor geteilte Fotos blieben unverschlüsselt im App-Speicher, wenn ein Tresor-Auftrag pausiert war |
| <picture><img src="https://img.shields.io/badge/Editor-8B5CF6?style=flat-square" alt="Editor"></picture> | Perspektive mit beiden Reglern nahe am Rand faltete das Bild |
| <picture><img src="https://img.shields.io/badge/Editor-8B5CF6?style=flat-square" alt="Editor"></picture> | Pinsel- und Freihandmasken machten die Vorschau sehr langsam |
| <picture><img src="https://img.shields.io/badge/Editor-8B5CF6?style=flat-square" alt="Editor"></picture> | Ein festes Seitenverhältnis wie 1:1 lag im Export um einen Pixel daneben, vor dem Laden der Vorschau galt es gar nicht |
| <picture><img src="https://img.shields.io/badge/Editor-8B5CF6?style=flat-square" alt="Editor"></picture> | Ein Foto, das den Export abstürzen ließ, brachte die App bei jedem Start erneut zum Absturz |
| <picture><img src="https://img.shields.io/badge/Update-EC4899?style=flat-square" alt="Update"></picture> | Wer die Installationsbestätigung mit Home verließ, blieb bei „Wird installiert“ hängen |
| <picture><img src="https://img.shields.io/badge/Update-EC4899?style=flat-square" alt="Update"></picture> | Jeder Installationsfehler hieß „abgebrochen“, auch Platzmangel |
| <picture><img src="https://img.shields.io/badge/Update-EC4899?style=flat-square" alt="Update"></picture> | Eine behaltene Update-Datei konnte unvollständig in Downloads landen, doppeltes Tippen startete zwei Downloads |
| <picture><img src="https://img.shields.io/badge/Widget-EAB308?style=flat-square" alt="Widget"></picture> | Mit mehreren „An diesem Tag“-Widgets wurde um Mitternacht nur eines aktualisiert |

</details>

## 2.27.0
- Einstellungen mit Suche, beim Öffnen zugeklappt
- Ruhigeres Scrollen mit verschwindender Kopfleiste und Datums-Ziehgriff
- Alben mit eigener Sortierung und selbst gewähltem Titelbild
- Editor neu angeordnet, Werkzeuge unten in Daumennähe
- Aussortieren mit Ton, mehr Darstellungsoptionen, weniger Akkuverbrauch

<details>
<summary><picture><img align="absmiddle" src="https://cdn.jsdelivr.net/gh/Hiarni/Gimbo-Gallery@main/docs/badges/fix-de-13.svg" alt="13 Fehlerbehebungen – Liste anzeigen"></picture></summary>

<br>

| Bereich | Was jetzt besser ist |
|:--|:--|
| <picture><img src="https://img.shields.io/badge/Galerie-14B8A6?style=flat-square" alt="Galerie"></picture> | Beim Scrollen sprang die Fotoübersicht hin und her und die obere Leiste tauchte willkürlich auf |
| <picture><img src="https://img.shields.io/badge/Galerie-14B8A6?style=flat-square" alt="Galerie"></picture> | Nach dem Wechsel zurück zur vorherigen Sortierung ragten Bilder über ihre Kacheln hinaus |
| <picture><img src="https://img.shields.io/badge/Galerie-14B8A6?style=flat-square" alt="Galerie"></picture> | Der Datums-Ziehgriff am Rand ließ sich kaum greifen und sprang beim Ansetzen |
| <picture><img src="https://img.shields.io/badge/Navigation-3B82F6?style=flat-square" alt="Navigation"></picture> | Die Navigationsleiste des Systems verdeckte auf mehreren Seiten Bedienelemente |
| <picture><img src="https://img.shields.io/badge/Navigation-3B82F6?style=flat-square" alt="Navigation"></picture> | Im Querformat lag die Seitenleiste unter der Kameraaussparung (Notch) |
| <picture><img src="https://img.shields.io/badge/Alben-10B981?style=flat-square" alt="Alben"></picture> | Nach oben/unten verschieben funktionierte nur in der eigenen Reihenfolge |
| <picture><img src="https://img.shields.io/badge/Alben-10B981?style=flat-square" alt="Alben"></picture> | Nach Bearbeiten oder Überschreiben zeigten Alben veraltete Titelbilder |
| <picture><img src="https://img.shields.io/badge/Alben-10B981?style=flat-square" alt="Alben"></picture> | Die Suche fand keine Alben und Ordner |
| <picture><img src="https://img.shields.io/badge/Aussortieren-F97316?style=flat-square" alt="Aussortieren"></picture> | Videos liefen beim Aussortieren immer stumm |
| <picture><img src="https://img.shields.io/badge/Vollansicht-0EA5E9?style=flat-square" alt="Vollansicht"></picture> | Löschen, Bearbeiten und Teilen waren erst nach einem Tipp aufs Bild sichtbar |
| <picture><img src="https://img.shields.io/badge/Vollansicht-0EA5E9?style=flat-square" alt="Vollansicht"></picture> | Beim Hineinzoomen wurden Fotos unscharf, weil nur eine Bildschirmfassung geladen war |
| <picture><img src="https://img.shields.io/badge/Einstellungen-64748B?style=flat-square" alt="Einstellungen"></picture> | Die Einstellungen öffneten mit langen aufgeklappten Bereichen statt einer Übersicht |
| <picture><img src="https://img.shields.io/badge/Update-EC4899?style=flat-square" alt="Update"></picture> | Heruntergeladene Update-Dateien blieben nach dem Installieren im Speicher liegen |

</details>

## 2.26.0
- Alle Berechtigungen einmal beim ersten Start
- Löschen, Papierkorb und Überschreiben ab Android 12 ohne Rückfrage
- Updates ab Android 12 ohne Rückfrage
- Widget „An diesem Tag“ wechselt um Mitternacht

## 2.25.0
- Alben mit einem großen Titelbild statt vier kleiner
- Neuer Update-Bereich mit „Was ist neu“
- Mehr Darstellungsoptionen, darunter Schwarz für OLED
- Aussortieren später fortsetzen

<details>
<summary><picture><img align="absmiddle" src="https://cdn.jsdelivr.net/gh/Hiarni/Gimbo-Gallery@main/docs/badges/fix-de-13.svg" alt="13 Fehlerbehebungen – Liste anzeigen"></picture></summary>

<br>

| Bereich | Was jetzt besser ist |
|:--|:--|
| <picture><img src="https://img.shields.io/badge/Navigation-3B82F6?style=flat-square" alt="Navigation"></picture> | Auf Tablets und im Querformat lagen Auswahl-Aktionen und Aufgaben-Leiste unter den Systemtasten |
| <picture><img src="https://img.shields.io/badge/Navigation-3B82F6?style=flat-square" alt="Navigation"></picture> | Zurück aus Archiv, Favoriten, Bildschirmfotos oder einer Kreativ-Sammlung landete auf Fotos mit gemischter Ansicht statt am Ausgangsort |
| <picture><img src="https://img.shields.io/badge/Navigation-3B82F6?style=flat-square" alt="Navigation"></picture> | Zurück auf Alben, Aussortieren oder Suche beendete sofort die App; jetzt geht es erst zu den Fotos |
| <picture><img src="https://img.shields.io/badge/Galerie-14B8A6?style=flat-square" alt="Galerie"></picture> | Der unsichtbare Datums-Ziehgriff am rechten Rand fing Tipps ab und ließ die Liste springen |
| <picture><img src="https://img.shields.io/badge/Galerie-14B8A6?style=flat-square" alt="Galerie"></picture> | Ein Tipp auf eine Datumszeile markierte ungewollt den ganzen Tag |
| <picture><img src="https://img.shields.io/badge/Galerie-14B8A6?style=flat-square" alt="Galerie"></picture> | „Alle auswählen“ hob die Auswahl auf, ohne die Beschriftung zu wechseln |
| <picture><img src="https://img.shields.io/badge/Tresor-EF4444?style=flat-square" alt="Tresor"></picture> | Zurück mit markierten Elementen schloss und sperrte den Tresor, statt die Auswahl aufzuheben |
| <picture><img src="https://img.shields.io/badge/Editor-8B5CF6?style=flat-square" alt="Editor"></picture> | Zurück verwarf eine Collage ohne Nachfrage |
| <picture><img src="https://img.shields.io/badge/Editor-8B5CF6?style=flat-square" alt="Editor"></picture> | Beim Drehen gingen getippte Album-, Ordner-, Projekt- und Bildtexte samt Dialog verloren |
| <picture><img src="https://img.shields.io/badge/Alben-10B981?style=flat-square" alt="Alben"></picture> | Ab fünf Spalten verschwanden die Album-Menüs und „Im Tresor sichern“ war nicht mehr erreichbar |
| <picture><img src="https://img.shields.io/badge/Duplikate-F59E0B?style=flat-square" alt="Duplikate"></picture> | Entfernen brauchte bis zu vier Bestätigungen, eine davon falsch beschriftet |
| <picture><img src="https://img.shields.io/badge/Dateien-6366F1?style=flat-square" alt="Dateien"></picture> | Zurück reagierte nicht, solange ein Ordner lud |
| <picture><img src="https://img.shields.io/badge/Update-EC4899?style=flat-square" alt="Update"></picture> | Der Update-Knopf öffnete die Einstellungen oben statt beim Update |

</details>

## 2.1.1
- Überschreiben lehnt verlustbehaftete Fälle ab (HDR, Motion Photos, große Panoramen)
- Tresor robuster beim Teilen aus anderen Apps
- Schneller bei großen Bibliotheken
- ZIP-Archiv behält die Standorte

<details>
<summary><picture><img align="absmiddle" src="https://cdn.jsdelivr.net/gh/Hiarni/Gimbo-Gallery@main/docs/badges/fix-de-13.svg" alt="13 Fehlerbehebungen – Liste anzeigen"></picture></summary>

<br>

| Bereich | Was jetzt besser ist |
|:--|:--|
| <picture><img src="https://img.shields.io/badge/Tresor-EF4444?style=flat-square" alt="Tresor"></picture> | Eine pausierte Übernahme in den Tresor konnte ihre Dateien verlieren, wenn später erneut etwas geteilt wurde |
| <picture><img src="https://img.shields.io/badge/Tresor-EF4444?style=flat-square" alt="Tresor"></picture> | Geteilte Dateien ohne Endung blieben im Tresor stecken und ließen sich nicht wiederherstellen |
| <picture><img src="https://img.shields.io/badge/Tresor-EF4444?style=flat-square" alt="Tresor"></picture> | Brach das Teilen ab oder wurde der Tresor ohne Import geschlossen, blieben unverschlüsselte Kopien liegen |
| <picture><img src="https://img.shields.io/badge/Update-3B82F6?style=flat-square" alt="Update"></picture> | Das Update blieb bei „Wird installiert“ hängen, wenn man während des Downloads die App verlassen hatte |
| <picture><img src="https://img.shields.io/badge/%C3%96ffnen-10B981?style=flat-square" alt="Öffnen"></picture> | Nach einem Neustart durch Android ging eine Fotoauswahl für eine andere App verloren |
| <picture><img src="https://img.shields.io/badge/Dateien-14B8A6?style=flat-square" alt="Dateien"></picture> | Beim Drehen im Ordnerwähler vergaßen die Dateiwerkzeuge Quelle und Ziel |
| <picture><img src="https://img.shields.io/badge/Meldungen-EC4899?style=flat-square" alt="Meldungen"></picture> | „Quelle fehlt“ beim Kopieren und „Ergebnis wartet“ verschwanden sofort wieder |
| <picture><img src="https://img.shields.io/badge/Widget-F97316?style=flat-square" alt="Widget"></picture> | Das Widget nannte um Neujahr die falsche Jahreszahl |
| <picture><img src="https://img.shields.io/badge/Duplikate-F59E0B?style=flat-square" alt="Duplikate"></picture> | „Bestes Foto behalten“ zeigte keinen Fortschritt und maß gleiche Dateien mehrfach |
| <picture><img src="https://img.shields.io/badge/Duplikate-F59E0B?style=flat-square" alt="Duplikate"></picture> | Die exakte Suche las auch Dateien, die nie doppelt sein können |
| <picture><img src="https://img.shields.io/badge/Sicherung-6366F1?style=flat-square" alt="Sicherung"></picture> | Eine beschädigte Sicherungsdatei konnte die App bei jedem Start abstürzen lassen |
| <picture><img src="https://img.shields.io/badge/Sicherung-6366F1?style=flat-square" alt="Sicherung"></picture> | Ein Projekt-Backup ließ sich speichern, aber später nicht wiederherstellen; jetzt fällt das schon beim Sichern auf |
| <picture><img src="https://img.shields.io/badge/Editor-8B5CF6?style=flat-square" alt="Editor"></picture> | Überschreiben verkleinerte sehr große Panoramen und setzte 4K-Videos auf 1080p |

</details>

## 2.1.0
- Unscharfe Fotos finden und beim Aussortieren zeigen, wie viel Platz frei wird
- Teilen ohne Standort
- Diashow, Widget „An diesem Tag“ und „In den Tresor“ aus anderen Apps
- Alben-Bereiche ausblend- und zuklappbar
- Hintergrundaufgaben mit Fortschritt und Benachrichtigung

<details>
<summary><picture><img align="absmiddle" src="https://cdn.jsdelivr.net/gh/Hiarni/Gimbo-Gallery@main/docs/badges/fix-de-9.svg" alt="9 Fehlerbehebungen – Liste anzeigen"></picture></summary>

<br>

| Bereich | Was jetzt besser ist |
|:--|:--|
| <picture><img src="https://img.shields.io/badge/Hintergrund-3B82F6?style=flat-square" alt="Hintergrund"></picture> | Eine Duplikatsuche, die länger als 4 Minuten im Hintergrund lief, zeigte ab Android 12 keinen Fortschritt mehr |
| <picture><img src="https://img.shields.io/badge/Hintergrund-3B82F6?style=flat-square" alt="Hintergrund"></picture> | Export, Sicherung, Tresor und Übertragung meldeten ihr Ende nur in der App, jetzt auch als Benachrichtigung |
| <picture><img src="https://img.shields.io/badge/Duplikate-F59E0B?style=flat-square" alt="Duplikate"></picture> | Ein altes Duplikat-Ergebnis ließ sich nicht verwerfen |
| <picture><img src="https://img.shields.io/badge/Archiv-8B5CF6?style=flat-square" alt="Archiv"></picture> | Archivieren in der Vollansicht passierte ohne Meldung und ohne Rückgängig |
| <picture><img src="https://img.shields.io/badge/Dateien-10B981?style=flat-square" alt="Dateien"></picture> | Dateiwerkzeuge zeigten „Löschen“ als ersten Knopf jeder Zeile und das endgültige Löschen nicht in Rot |
| <picture><img src="https://img.shields.io/badge/Tresor-EF4444?style=flat-square" alt="Tresor"></picture> | Im Tresor rutschte „Löschen“ auf Deutsch aus dem Bild, langes Drücken wählte nichts aus |
| <picture><img src="https://img.shields.io/badge/Bedienung-EC4899?style=flat-square" alt="Bedienung"></picture> | Mehrere Schalter waren nur am Schalter selbst antippbar und für Screenreader nicht beschriftet |
| <picture><img src="https://img.shields.io/badge/Bedienung-EC4899?style=flat-square" alt="Bedienung"></picture> | Die Vorschaubilder im Filmstreifen der Vollansicht waren zu klein zum Antippen |
| <picture><img src="https://img.shields.io/badge/Texte-6B7280?style=flat-square" alt="Texte"></picture> | „1 Dateien gespeichert“ heißt jetzt „1 Datei gespeichert“ |

</details>

## 2.0.0
- Aussortieren als eigener Reiter mit Stapeln nach Quelle
- Neuer Kartenstapel mit Wischen nach oben für Favorit
- Genauere Duplikatsuche
- Schnellzugriff anpassbar, Einstellungen neu geordnet
- Neues Aussehen, besser im Querformat und auf Tablets

<details>
<summary><picture><img align="absmiddle" src="https://cdn.jsdelivr.net/gh/Hiarni/Gimbo-Gallery@main/docs/badges/fix-de-6.svg" alt="6 Fehlerbehebungen – Liste anzeigen"></picture></summary>

<br>

| Bereich | Was jetzt besser ist |
|:--|:--|
| <picture><img src="https://img.shields.io/badge/Duplikate-F59E0B?style=flat-square" alt="Duplikate"></picture> | „Ähnliche Fotos“ fasste verschiedene Screenshots und Fotos mit ähnlichen Farben zusammen; bereits geprüfte Fotos werden einmal neu verglichen |
| <picture><img src="https://img.shields.io/badge/Alben-8B5CF6?style=flat-square" alt="Alben"></picture> | Alben und Ordner hatten alle einen Rahmen in der Akzentfarbe, jetzt nur noch die ausgewählten |
| <picture><img src="https://img.shields.io/badge/Aussortieren-EC4899?style=flat-square" alt="Aussortieren"></picture> | Dreht man das Gerät mitten im Wischen, geht die Entscheidung nicht mehr verloren |
| <picture><img src="https://img.shields.io/badge/Aussortieren-EC4899?style=flat-square" alt="Aussortieren"></picture> | „An diesem Tag“ findet auch Fotos über einen Monatswechsel hinweg |
| <picture><img src="https://img.shields.io/badge/Aussortieren-EC4899?style=flat-square" alt="Aussortieren"></picture> | Ein neuer Durchgang nach Größe, Alter oder Zufall behält seine Reihenfolge, auch wenn ein alter Entwurf ersetzt wird |
| <picture><img src="https://img.shields.io/badge/Aussortieren-EC4899?style=flat-square" alt="Aussortieren"></picture> | Flüssigeres Aussortieren in großen Mediatheken, der Zähler für frei werdenden Speicher bremst nicht mehr |

</details>

## 1.1.0
- Mehr Platz: Kopfleiste verschwindet beim Scrollen
- Tagesüberschriften und mitlaufendes Datum
- Vollansicht mit Fotoleiste, Schließen per Wischen
- Papierkorb mit Rückgängig, Suche mit Vorschlägen

<details>
<summary><picture><img align="absmiddle" src="https://cdn.jsdelivr.net/gh/Hiarni/Gimbo-Gallery@main/docs/badges/fix-de-2.svg" alt="2 Fehlerbehebungen – Liste anzeigen"></picture></summary>

<br>

| Bereich | Was jetzt besser ist |
|:--|:--|
| <picture><img src="https://img.shields.io/badge/Galerie-8B5CF6?style=flat-square" alt="Galerie"></picture> | Gleichnamige Ordner auf Gerät und Speicherkarte erscheinen getrennt („Camera · Gerät“, „Camera · Speicherkarte“) statt als ein Ordner |
| <picture><img src="https://img.shields.io/badge/Galerie-8B5CF6?style=flat-square" alt="Galerie"></picture> | Nach einem Neustart der App durch Android bleibt die Scrollposition erhalten, auch mit eigener Sortierung oder Spaltenzahl |

</details>

## 1.0.0
- Wichtig: neuer Signierschlüssel und neue App-ID; 0.97 einmal deinstallieren (Tresor und Projekte vorher sichern)
- Updates direkt in der App
- Als Standard-Galerie nutzbar
- Neue Navigation, Seitenleiste auf Tablets und im Querformat
- Nur noch Deutsch und Englisch, APK 7 statt 46 MB

## 0.97 Beta
- Neues App-Icon: eigene Farbe und großes Motiv, auf dem Startbildschirm und in Benachrichtigungen klar zu unterscheiden

## 0.96 Beta
- Cloud-Sicherung liest nur noch neue und geänderte Fotos und lädt nichts mehr herunter, dadurch kommt sie auch im Hintergrund voran
- Offene Tresor-Aufgaben lassen sich verwerfen

<details>
<summary><picture><img align="absmiddle" src="https://cdn.jsdelivr.net/gh/Hiarni/Gimbo-Gallery@main/docs/badges/fix-de-49.svg" alt="49 Fehlerbehebungen – Liste anzeigen"></picture></summary>

<br>

| Bereich | Was jetzt besser ist |
|:--|:--|
| <picture><img src="https://img.shields.io/badge/Galerie-8B5CF6?style=flat-square" alt="Galerie"></picture> | Importverweis entfernen nimmt Projekten und Videoclips nicht mehr den Dateizugriff |
| <picture><img src="https://img.shields.io/badge/Galerie-8B5CF6?style=flat-square" alt="Galerie"></picture> | Sehr große Importe werden mit Hinweis abgelehnt, statt ältere Zugriffe wie den Sicherungsordner zu verdrängen |
| <picture><img src="https://img.shields.io/badge/Galerie-8B5CF6?style=flat-square" alt="Galerie"></picture> | Vorschaubilder laden nicht mehr bei jeder Medienänderung im System neu, ein langsamer Cloud-Anbieter blockiert die Galerie nicht mehr |
| <picture><img src="https://img.shields.io/badge/Galerie-8B5CF6?style=flat-square" alt="Galerie"></picture> | Bestätigungsdialoge überstehen das Drehen, auch beim Löschen unter Android 10 |
| <picture><img src="https://img.shields.io/badge/Galerie-8B5CF6?style=flat-square" alt="Galerie"></picture> | Löschungen im Hintergrund schließen nicht mehr den offenen Editor und leeren nicht die ganze Auswahl |
| <picture><img src="https://img.shields.io/badge/Galerie-8B5CF6?style=flat-square" alt="Galerie"></picture> | Tippen auf die Analyse-Benachrichtigung zeigt die Ergebnisse sichtbar an |
| <picture><img src="https://img.shields.io/badge/Galerie-8B5CF6?style=flat-square" alt="Galerie"></picture> | Eine Zwei-Finger-Geste auf einem Video schaltet das Wischen nicht mehr ab |
| <picture><img src="https://img.shields.io/badge/Galerie-8B5CF6?style=flat-square" alt="Galerie"></picture> | Tagesüberschriften nutzen in jeder Sprache die passende Datumsform, Benachrichtigungen unter Android 10–12 die gewählte App-Sprache |
| <picture><img src="https://img.shields.io/badge/Galerie-8B5CF6?style=flat-square" alt="Galerie"></picture> | Die Betrachter-Steuerung ist mit TalkBack erreichbar, Pfeile zeigen in Arabisch, Hebräisch und Persisch richtig herum |
| <picture><img src="https://img.shields.io/badge/Galerie-8B5CF6?style=flat-square" alt="Galerie"></picture> | Sortier- und Importverweis-Dialog im richtigen Farbschema, Benachrichtigungseinstellungen öffnen ohne Absturz |
| <picture><img src="https://img.shields.io/badge/Galerie-8B5CF6?style=flat-square" alt="Galerie"></picture> | Dateiwerkzeuge zeigen beim Öffnen keine alte Meldung mehr und geben alte Ordnerfreigaben wieder ab |
| <picture><img src="https://img.shields.io/badge/Verschieben-14B8A6?style=flat-square" alt="Verschieben"></picture> | Die Abfrage zum Abschließen des Verschiebens erscheint auch nach einem anderen Dialog oder Export, Verschieben wird nicht still zur Kopie |
| <picture><img src="https://img.shields.io/badge/Verschieben-14B8A6?style=flat-square" alt="Verschieben"></picture> | Kopieren und Verschieben gehen nach der Ordnerwahl nicht mehr verloren, Abbrechen fragt erst nach |
| <picture><img src="https://img.shields.io/badge/Verschieben-14B8A6?style=flat-square" alt="Verschieben"></picture> | Dateien mit sehr langen Namen lassen sich kopieren, die Dateiendung bleibt erhalten |
| <picture><img src="https://img.shields.io/badge/Verschieben-14B8A6?style=flat-square" alt="Verschieben"></picture> | Ein Kopierauftrag lässt sich fortsetzen, auch wenn ein Original danach bearbeitet wurde |
| <picture><img src="https://img.shields.io/badge/Tresor-EF4444?style=flat-square" alt="Tresor"></picture> | Drehen sperrt den Tresor jetzt wirklich nicht mehr, die Importliste bleibt erhalten |
| <picture><img src="https://img.shields.io/badge/Tresor-EF4444?style=flat-square" alt="Tresor"></picture> | Ein verlorener Schlüssel führt zum Zurücksetzen statt zu einem dauerhaft gesperrten Tresor, das Zurücksetzen ist absturzsicher |
| <picture><img src="https://img.shields.io/badge/Tresor-EF4444?style=flat-square" alt="Tresor"></picture> | „Originale entfernen“ prüft jede Datei einzeln mit Fortschritt und meldet genau, was erhalten blieb |
| <picture><img src="https://img.shields.io/badge/Tresor-EF4444?style=flat-square" alt="Tresor"></picture> | Kopien im Tresor behalten die Ortsdaten der Fotos |
| <picture><img src="https://img.shields.io/badge/Tresor-EF4444?style=flat-square" alt="Tresor"></picture> | Der Fehler einer abgebrochenen Aufgabe bleibt sichtbar, eine beschädigte Datei sperrt den Tresor nicht mehr aus |
| <picture><img src="https://img.shields.io/badge/Tresor-EF4444?style=flat-square" alt="Tresor"></picture> | Vorschaubilder im Tresor werden zwischengespeichert, verwaiste Dateien aufgeräumt |
| <picture><img src="https://img.shields.io/badge/Fotoeditor-F59E0B?style=flat-square" alt="Fotoeditor"></picture> | „Original überschreiben“ behält volle Auflösung, Aufnahmedatum, Ort und Kameradaten |
| <picture><img src="https://img.shields.io/badge/Fotoeditor-F59E0B?style=flat-square" alt="Fotoeditor"></picture> | Abdeckungen, Texte, Zeichnungen und Masken wandern beim Zuschneiden mit |
| <picture><img src="https://img.shields.io/badge/Fotoeditor-F59E0B?style=flat-square" alt="Fotoeditor"></picture> | Die HSL-Regler färben fast graue Schatten und Lichter nicht mehr ein |
| <picture><img src="https://img.shields.io/badge/Fotoeditor-F59E0B?style=flat-square" alt="Fotoeditor"></picture> | Klonen, Reparieren und Schärfen sehen in Vorschau und großem Export gleich aus |
| <picture><img src="https://img.shields.io/badge/Fotoeditor-F59E0B?style=flat-square" alt="Fotoeditor"></picture> | Große Exporte prüfen vorab den freien Speicher, sehr große Reparaturstriche melden sich verständlich |
| <picture><img src="https://img.shields.io/badge/Fotoeditor-F59E0B?style=flat-square" alt="Fotoeditor"></picture> | Wird das Überschreiben unterbrochen, kommen Original und Bearbeitung zurück |
| <picture><img src="https://img.shields.io/badge/Fotoeditor-F59E0B?style=flat-square" alt="Fotoeditor"></picture> | Rückgängig, Wiederholen und Überschreiben überstehen das Drehen des Geräts |
| <picture><img src="https://img.shields.io/badge/Fotoeditor-F59E0B?style=flat-square" alt="Fotoeditor"></picture> | Maskenregler haben passende Namen und Prozentwerte, Collagen werden in voller Schärfe gespeichert |
| <picture><img src="https://img.shields.io/badge/Videoeditor-EC4899?style=flat-square" alt="Videoeditor"></picture> | Clips mit geändertem Tempo landen im Export an der richtigen Stelle, stumme Clips mit Tempo hängen nicht mehr |
| <picture><img src="https://img.shields.io/badge/Videoeditor-EC4899?style=flat-square" alt="Videoeditor"></picture> | Blenden sitzen in der Vorschau an der richtigen Stelle, Bildunterschriften erscheinen bei Überblendungen nicht doppelt |
| <picture><img src="https://img.shields.io/badge/Videoeditor-EC4899?style=flat-square" alt="Videoeditor"></picture> | „Quelle ersetzen“ nimmt geteilte und duplizierte Clips mit, ein defektes Projekt blendet nicht mehr alle aus |
| <picture><img src="https://img.shields.io/badge/Videoeditor-EC4899?style=flat-square" alt="Videoeditor"></picture> | Clipkarten zeigen gerundetes Tempo und die echte Länge, der Editor ist mit TalkBack bedienbar und übersteht das Drehen |
| <picture><img src="https://img.shields.io/badge/Videoeditor-EC4899?style=flat-square" alt="Videoeditor"></picture> | Dateizugriffe des Videoeditors werden wieder freigegeben |
| <picture><img src="https://img.shields.io/badge/Export-3B82F6?style=flat-square" alt="Export"></picture> | „1080p“ meint die kurze Seite, Hochkant-Videos werden in 1080×1920 exportiert |
| <picture><img src="https://img.shields.io/badge/Export-3B82F6?style=flat-square" alt="Export"></picture> | Der Video-Export prüft vorab den freien Speicher, ein unterbrochener Export verliert seine Quelle nicht mehr |
| <picture><img src="https://img.shields.io/badge/Sicherung-10B981?style=flat-square" alt="Sicherung"></picture> | Die Cloud-Sicherung fasst bis zu 20.000 Elemente, alte Versionen blockieren sie nicht mehr |
| <picture><img src="https://img.shields.io/badge/Sicherung-10B981?style=flat-square" alt="Sicherung"></picture> | Elemente auf einer nicht eingesteckten SD-Karte werden nicht mehr zum Löschen vorgeschlagen, lokale Sicherungsordner brauchen kein Netz |
| <picture><img src="https://img.shields.io/badge/Sicherung-10B981?style=flat-square" alt="Sicherung"></picture> | Wiederhergestellte Archiv-Elemente erscheinen nicht mehr doppelt, die Wiederherstellung startet ohne lange Prüfung |
| <picture><img src="https://img.shields.io/badge/Sicherung-10B981?style=flat-square" alt="Sicherung"></picture> | Ein gelöschtes oder unlesbares Element bricht die Sicherung nicht mehr ab, es wird übersprungen und gemeldet |
| <picture><img src="https://img.shields.io/badge/Sicherung-10B981?style=flat-square" alt="Sicherung"></picture> | Vor dem Überschreiben einer vorhandenen Sicherungsdatei fragt die App nach, halbe Dateien werden aufgeräumt |
| <picture><img src="https://img.shields.io/badge/Sicherung-10B981?style=flat-square" alt="Sicherung"></picture> | „Jetzt sichern“ wirkt sofort, Benachrichtigungen bei Sicherung und Übertragung aktualisieren sich ruhiger |
| <picture><img src="https://img.shields.io/badge/Analyse-0EA5E9?style=flat-square" alt="Analyse"></picture> | Große Duplikat- und Stimmungsanalysen laufen ohne wachsende Pausen durch |
| <picture><img src="https://img.shields.io/badge/Analyse-0EA5E9?style=flat-square" alt="Analyse"></picture> | Ein kurzer Lesefehler oder das Umschalten der Optionen löscht keine fertigen Ergebnisse mehr |
| <picture><img src="https://img.shields.io/badge/Analyse-0EA5E9?style=flat-square" alt="Analyse"></picture> | Gelöschte Dateien verschwinden aus den Duplikat-Ergebnissen, der Bericht bleibt erhalten |
| <picture><img src="https://img.shields.io/badge/Analyse-0EA5E9?style=flat-square" alt="Analyse"></picture> | Die Duplikatsuche vergleicht Fotos samt Ortsdaten, Zähltexte stimmen auch für eine einzelne Datei |
| <picture><img src="https://img.shields.io/badge/Analyse-0EA5E9?style=flat-square" alt="Analyse"></picture> | Farbstimmungen zeigen keine gelöschten oder archivierten Fotos mehr |
| <picture><img src="https://img.shields.io/badge/Aussortieren-D946EF?style=flat-square" alt="Aussortieren"></picture> | Ein angefangenes Aussortieren wird nicht ohne Rückfrage ersetzt, Archiv und Favoriten gelten erst nach bestätigtem Löschen |
| <picture><img src="https://img.shields.io/badge/Papierkorb-E5A00D?style=flat-square" alt="Papierkorb"></picture> | Papierkorb-Fristen bleiben bei Teilzugriff erhalten und überstehen das Beenden der App während der Bestätigung |

</details>

## 0.95 Beta
- Tresor lässt sich zurücksetzen, wenn nach einer Änderung der Gerätesperre die Schlüssel ungültig sind

<details>
<summary><picture><img align="absmiddle" src="https://cdn.jsdelivr.net/gh/Hiarni/Gimbo-Gallery@main/docs/badges/fix-de-32.svg" alt="32 Fehlerbehebungen – Liste anzeigen"></picture></summary>

<br>

| Bereich | Was jetzt besser ist |
|:--|:--|
| <picture><img src="https://img.shields.io/badge/Galerie-8B5CF6?style=flat-square" alt="Galerie"></picture> | Beim Drehen des Geräts bleiben laufende Lösch- und Verschiebevorgänge erhalten, alte Meldungen erscheinen nicht erneut |
| <picture><img src="https://img.shields.io/badge/Galerie-8B5CF6?style=flat-square" alt="Galerie"></picture> | „Alle auswählen“ wählt in gefilterten Ansichten genau die sichtbaren Elemente aus und wieder ab |
| <picture><img src="https://img.shields.io/badge/Galerie-8B5CF6?style=flat-square" alt="Galerie"></picture> | Teilen schickt Videos mit dem richtigen Dateityp und ist bei mehr als 200 Elementen gesperrt statt fehlzuschlagen |
| <picture><img src="https://img.shields.io/badge/Galerie-8B5CF6?style=flat-square" alt="Galerie"></picture> | Ein fehlerhafter Import bricht nicht mehr alle ab, die Meldung nennt, wie viele Dateien fehlen |
| <picture><img src="https://img.shields.io/badge/Galerie-8B5CF6?style=flat-square" alt="Galerie"></picture> | Löschen und Verschieben sagen, warum sie gerade nicht starten, etwa während ein Export läuft |
| <picture><img src="https://img.shields.io/badge/Galerie-8B5CF6?style=flat-square" alt="Galerie"></picture> | Tippen auf die Benachrichtigung der Duplikat- oder Stimmungssuche öffnet die Ergebnisse auch bei offener App |
| <picture><img src="https://img.shields.io/badge/Galerie-8B5CF6?style=flat-square" alt="Galerie"></picture> | Ordner lassen sich in der Albenübersicht wieder zuverlässig nach oben und unten verschieben |
| <picture><img src="https://img.shields.io/badge/Galerie-8B5CF6?style=flat-square" alt="Galerie"></picture> | Entfernte Importe geben ihre Zugriffsrechte frei, die Bibliothek verliert beim Neuladen keine Änderungen |
| <picture><img src="https://img.shields.io/badge/Verschieben-14B8A6?style=flat-square" alt="Verschieben"></picture> | Verschieben fragt vorher nach dem Standortzugriff, damit Kopien die Ortsdaten der Originale behalten |
| <picture><img src="https://img.shields.io/badge/Verschieben-14B8A6?style=flat-square" alt="Verschieben"></picture> | Abgebrochene Löschabfragen beim Verschieben lassen keine halb fertigen Vorgänge zurück |
| <picture><img src="https://img.shields.io/badge/Verschieben-14B8A6?style=flat-square" alt="Verschieben"></picture> | Fortsetzen nach einem Absturz nutzt auch die Sicherungskopie des Protokolls und prüft die Zugriffsrechte vorher |
| <picture><img src="https://img.shields.io/badge/Tresor-EF4444?style=flat-square" alt="Tresor"></picture> | Nach Änderung der Gerätesperre erscheint eine klare Meldung statt eines Fehlers |
| <picture><img src="https://img.shields.io/badge/Tresor-EF4444?style=flat-square" alt="Tresor"></picture> | Vor dem Entfernen der Originale werden die verschlüsselten Kopien vollständig gelesen und geprüft |
| <picture><img src="https://img.shields.io/badge/Tresor-EF4444?style=flat-square" alt="Tresor"></picture> | Ein beschädigtes Element bricht Import und Export nicht mehr ab, es wird übersprungen und gemeldet |
| <picture><img src="https://img.shields.io/badge/Tresor-EF4444?style=flat-square" alt="Tresor"></picture> | Drehen sperrt den Tresor nicht mehr, Videos im Tresor öffnen ihre Quelle nur einmal |
| <picture><img src="https://img.shields.io/badge/Fotoeditor-F59E0B?style=flat-square" alt="Fotoeditor"></picture> | Drehen und Spiegeln nehmen Markierungen, Texte, Masken und Perspektive mit |
| <picture><img src="https://img.shields.io/badge/Fotoeditor-F59E0B?style=flat-square" alt="Fotoeditor"></picture> | Die HSL-Regler verfärben keine grauen Bereiche mehr |
| <picture><img src="https://img.shields.io/badge/Fotoeditor-F59E0B?style=flat-square" alt="Fotoeditor"></picture> | Ein Filter bleibt nicht mehr markiert, nachdem man das Bild weiter verändert hat |
| <picture><img src="https://img.shields.io/badge/Fotoeditor-F59E0B?style=flat-square" alt="Fotoeditor"></picture> | Große Fotos richten sich nach dem freien Arbeitsspeicher, leere Masken wirken nicht mehr |
| <picture><img src="https://img.shields.io/badge/Fotoeditor-F59E0B?style=flat-square" alt="Fotoeditor"></picture> | Die Vorschau beim Zuschneiden zeigt keine Masken mehr |
| <picture><img src="https://img.shields.io/badge/Videoeditor-EC4899?style=flat-square" alt="Videoeditor"></picture> | Ein- und Ausblenden wirken nur am Anfang und Ende des Videos und an der richtigen Stelle |
| <picture><img src="https://img.shields.io/badge/Videoeditor-EC4899?style=flat-square" alt="Videoeditor"></picture> | Die Vorschau startet nicht mehr ungewollt neu, Untertitel passen zur Vorschaugröße |
| <picture><img src="https://img.shields.io/badge/Export-3B82F6?style=flat-square" alt="Export"></picture> | Sehr große Videos werden auf 4096 Pixel an der langen Seite begrenzt statt abzubrechen |
| <picture><img src="https://img.shields.io/badge/Export-3B82F6?style=flat-square" alt="Export"></picture> | Ein unterbrochener Export lässt sich auch mit beschädigtem Protokoll verwerfen |
| <picture><img src="https://img.shields.io/badge/Sicherung-10B981?style=flat-square" alt="Sicherung"></picture> | Die Sicherung enthält auch Elemente im Papierkorb und erkennt einen nicht mehr erreichbaren Sicherungsordner |
| <picture><img src="https://img.shields.io/badge/Sicherung-10B981?style=flat-square" alt="Sicherung"></picture> | Fehlgeschlagene Sicherungen hinterlassen keine kaputten Dateien, der freie Speicher wird vorher geprüft |
| <picture><img src="https://img.shields.io/badge/Sicherung-10B981?style=flat-square" alt="Sicherung"></picture> | Die Hintergrundsicherung läuft weiter, auch wenn Android die Benachrichtigung verweigert |
| <picture><img src="https://img.shields.io/badge/Analyse-0EA5E9?style=flat-square" alt="Analyse"></picture> | Duplikat- und Stimmungssuche erholen sich nach Fehlern selbst und laufen auch ohne Benachrichtigung weiter |
| <picture><img src="https://img.shields.io/badge/Analyse-0EA5E9?style=flat-square" alt="Analyse"></picture> | Abbrechen der Löschabfrage setzt die Duplikat-Ergebnisse nicht mehr zurück |
| <picture><img src="https://img.shields.io/badge/Aussortieren-D946EF?style=flat-square" alt="Aussortieren"></picture> | Entscheidungen beim Aussortieren bleiben gespeichert, bis das Löschen wirklich bestätigt ist |
| <picture><img src="https://img.shields.io/badge/Aussortieren-D946EF?style=flat-square" alt="Aussortieren"></picture> | Videos in der Aussortieren-Vorschau geben ihren Player zuverlässig frei |
| <picture><img src="https://img.shields.io/badge/Papierkorb-E5A00D?style=flat-square" alt="Papierkorb"></picture> | Abgelaufene Elemente werden beim Öffnen des Papierkorbs aufgeräumt |

</details>

## 0.94 Beta
- Neues App-Icon im Stil des Gimbo Launchers: weißes G über Fotokachel mit Bergen und Sonne

## 0.93 Beta
- Neues App-Icon: Fotostapel mit Bergen und Sonne im Vordergrund

## 0.92 Beta
- Scrollposition bleibt beim Zurückkehren erhalten: Vollbild, Alben, Ordner, Projekte, Einstellungen

## 0.91 Beta
- Videos direkt beim Aussortieren abspielen, mit Ton- und Fortschrittsleiste

## 0.90 Beta

<details>
<summary><picture><img align="absmiddle" src="https://cdn.jsdelivr.net/gh/Hiarni/Gimbo-Gallery@main/docs/badges/fix-de-2.svg" alt="2 Fehlerbehebungen – Liste anzeigen"></picture></summary>

<br>

| Bereich | Was jetzt besser ist |
|:--|:--|
| <picture><img src="https://img.shields.io/badge/Videoeditor-EC4899?style=flat-square" alt="Videoeditor"></picture> | Kein Absturz mehr beim Öffnen des Videoeditors |
| <picture><img src="https://img.shields.io/badge/Export-3B82F6?style=flat-square" alt="Export"></picture> | Export im Format 4:1 bei 2160p mit korrektem Seitenverhältnis |

</details>

## 0.89 Beta
- Aussortieren mit großen Wischkarten und wechselnden Rückmeldungen
- Löschen in Auswahl und Vollbild weiter vorne

## 0.88 Beta
- App-Icon im Stil der Gimbo-Familie

## 0.87 Beta
- Neuer Name: Gimbo Galerie
- Neue Exporte unter `Pictures/Gimbo Galerie` und `Movies/Gimbo Galerie`

## 0.86 Beta
- Aussortieren in der Mitte der Navigation, Favoriten als Herz in der Kopfzeile

## 0.85 Beta
- Verschlüsselter Tresor mit Gerätesperre (AES-256-GCM)
- Duplikat- und Farbstimmungssuche laufen im Hintergrund weiter

## 0.84 Beta
- Modernisierte Oberfläche: Auswahl, Navigation, Editor-Tabs, Papierkorb
- Aussortieren im Querformat

## 0.83 Beta
- Ganze Tage mit einem Tipp auswählen
- Schnellzugriff auf Papierkorb, Archiv, Screenshots, Duplikate und Kreativbereich

## 0.82 Beta
- Duplikaterkennung, Collagen, Erinnerungen und Farbstimmungen
- Aussortieren-Modus für bis zu 200 Dateien
- Live-Vorschau beim Bearbeiten

## 0.19 Alpha
- Vollbild startet ohne Werkzeuge, Video-Autostart abschaltbar

## 0.18 Alpha
- Ordner umbenennen, kopieren, verschieben und löschen
- Videoeditor: Drehen, Spiegeln, Zuschnitt, zwölf Filter, Clips teilen

## 0.17 Alpha
- Erweiterte Sortierung, Alben verwalten
- Originale sicher überschreiben
- 33 Sprachoptionen

## 0.16 Alpha
- Neue Navigation, Pinch-Raster, Archiv
- Eigene Akzentfarben, 16 Fotofilter
- Optionale Ordner- und Cloudsicherung, Papierkorbfristen

## 0.15 Alpha
- Fortsetzbare Übertragungen, ZIP-Archive, Masken, Kachelexport
- Videoüberblendungen, Keyframes, Tonspuren und Overlays
