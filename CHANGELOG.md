<div align="center">

<img src="https://cdn.jsdelivr.net/gh/twitter/twemoji@14.0.2/assets/svg/1f1e9-1f1ea.svg" width="18" alt="DE"> <b>Deutsch</b> &nbsp;·&nbsp; <img src="https://cdn.jsdelivr.net/gh/twitter/twemoji@14.0.2/assets/svg/1f1ec-1f1e7.svg" width="18" alt="GB"> <a href="CHANGELOG.en.md">English</a>

<img src="docs/icon.png" width="72" alt="Gimbo Galerie">

# Änderungen

**Alle Neuerungen in Gimbo Galerie, die neueste Version zuerst.**

[**APK herunterladen**](../../releases/latest) · [**README**](README.md)

</div>

## 2.28.0
- Gesten nach Wunsch: neuer Bereich „Gesten“ in den Einstellungen; in der Vollansicht legst du fest, was Wischen nach oben und unten und Doppeltippen tun (Schließen, Infos, Zoom, Favorit, Teilen, Bearbeiten, Archivieren, Papierkorb oder nichts)
- Aussortieren: auch das Wischen nach oben ist jetzt frei belegbar, wie links und rechts
- Fotoübersicht: Spalten mit zwei Fingern ändern und Auswählen durch Halten und Ziehen lassen sich einzeln abschalten
- Schnellzugriff wieder farbig: jede Kachel hat ihre eigene Farbe, der Rest der App bleibt ruhig im Ton der Akzentfarbe
- Robuster: Cloud-Sicherung, Tresor, Updates und Export überstehen Fehler, Abbrüche und große Bibliotheken deutlich besser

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
- Einstellungen mit Suche: alles zugeklappt als Übersicht, ein Suchfeld findet jede Option; „Was ist neu“ zeigt nur die aktuelle Version, alle Änderungen gibt es auf GitHub
- Ruhigeres Scrollen: die obere Leiste verschwindet beim Hinunterscrollen und kommt beim Hochwischen sofort zurück, der Datums-Ziehgriff lässt sich bequem durch die ganze Bibliothek ziehen
- Alben nach Wunsch: eigene Sortierung (Neueste, Name, Anzahl oder eigene Reihenfolge), getrennt von der Fotoübersicht, und Titelbild selbst wählen; die Suche findet jetzt auch Alben und Ordner
- Editor neu angeordnet: feste Kopfzeile mit Rückgängig, Vergleichen und Export, Werkzeuge unten in Daumennähe, größere Vorschau, im Querformat als Seitenleiste
- Aussortieren mit Ton: Videos spielen mit Ton (abschaltbar, auch direkt im Stapel), im Querformat mit Bedienung links und rechts
- Ruhigere Optik: einheitliche Symbole im Ton der Akzentfarbe statt bunter Kacheln; mehr Darstellung mit Schriftgröße, Beschriftung der unteren Leiste; Querformat und Geräte mit Notch überall ohne verdeckte Bedienelemente
- Weniger Akku: kein Neuladen der Bibliothek beim Zurückkehren, wenn sich nichts geändert hat; scharfe Zoomfassung nur bei Bedarf; Update-Datei wird nach dem Installieren gelöscht (auf Wunsch in Downloads/Gimbo behalten)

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
- Berechtigungen auf einen Blick: beim ersten Start fragt die App einmal alles ab, was sie braucht (Fotos und Videos, Aufnahmeorte, Benachrichtigungen, Medien verwalten, Updates), mit „Alle erlauben“; danach nicht mehr. Wieder aufrufbar unter Einstellungen → Datenschutz
- Medien ohne Rückfrage verwalten: ab Android 12 gehen Löschen, Papierkorb und Überschreiben ohne die Android-Bestätigung bei jedem Mal, wenn du es erlaubst
- Updates ohne Rückfrage: ab Android 12 installiert die App neue Versionen still im Hintergrund
- Widget „An diesem Tag“ wechselt kurz nach Mitternacht zum neuen Tag, auch im Tiefschlaf, statt erst 24 Stunden nach dem Platzieren

## 2.25.0
- Ruhigere Alben: jedes Album und jeder Ordner zeigt ein großes Titelbild (das neueste Foto) statt vier kleiner, Name und Anzahl stehen kompakt darunter
- Neuer Update-Bereich wie im Gimbo Kalender: Versionskarte mit Status und letzter Prüfung, „Was ist neu“ direkt aus dem Changelog, alle Fehlerbehebungen aufklappbar
- Mehr Darstellungsoptionen: Tiefschwarz für OLED-Displays, Vorschaubilder kompakt, standard oder luftig, Videolänge ein- und ausblendbar, Datumsüberschriften und Spalten der Alben direkt in den Einstellungen
- Aussortieren lässt sich unterbrechen: „Später fortsetzen“ merkt sich die Stelle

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
- Sicheres Überschreiben: Fotos und Videos, die sich nicht verlustfrei ersetzen lassen (Panoramen über 16384 px, Ultra HDR, Motion Photos, erweiterter Farbraum, HDR-Videos), werden abgelehnt, mit dem Hinweis, eine Kopie zu speichern; Videos behalten Auflösung und Bitrate des Originals
- Tresor robuster: über „Teilen“ übernommene Dateien ohne Endung lassen sich wiederherstellen, der Eingang liegt sicher im App-Speicher, unverschlüsselte Zwischenkopien werden aufgeräumt, Hinweis zur Displaysperre
- Schneller bei großen Bibliotheken: Alben-Seite, Suche, große Sammlungen, Kopieren vieler Dateien und große Exporte mit vielen Ebenen
- ZIP-Archiv behält die Standorte der Fotos und fragt dafür einmal nach der Berechtigung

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
- Unscharfe Fotos finden: neue Quelle beim Aussortieren, prüft die neuesten 500 Fotos auf Schärfe; bei ähnlichen Duplikaten behält „Bestes Foto behalten“ das schärfste
- Speicher im Blick: Screenshots, alte Screenshots, Videos und größte Dateien zeigen, wie viel Platz sie belegen
- Teilen ohne Standort: geteilte Fotos gehen als Kopie ohne GPS-Angaben hinaus, das Original bleibt unverändert (Einstellungen → Datenschutz)
- Diashow in der Vollansicht, Widget „An diesem Tag“ für den Startbildschirm und „In den Tresor“ direkt aus anderen Apps über Teilen
- Alben-Seite: Schnellzugriff und eigene Alben lassen sich ausblenden, alle Bereiche auf- und zuklappen, der Zustand bleibt gespeichert
- Hintergrundaufgaben melden sich: Fortschritt als Pille mit Name und Prozent, Abschluss und Fehler als Benachrichtigung, auch wenn die App zu ist
- Einheitlicher Stil für Duplikate, Dateien, Projekte, Papierkorb, Tresor, Videoeditor und Suche, auf breiten Bildschirmen mittig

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
- Aussortieren als Hauptfunktion: eigener Reiter mit Startseite, Stapel nach Neueste, Screenshots, Videos, größten Dateien, „An diesem Tag“, Älteste, Zufall oder Album
- Neuer Kartenstapel: großes Foto mit Datum und Größe, nach oben wischen für Favorit, Stempel und kurzes Vibrieren, große Knöpfe, Zähler für frei werdenden Speicher
- Duplikate genauer: ähnliche Fotos werden mit einem neuen Bildvergleich erkannt, verschiedene Screenshots und Fotos gleicher Farben gelten nicht mehr als doppelt
- Schnellzugriff in den Alben anpassbar: Kacheln ein- und ausblenden, sortieren, eigene Alben anheften (Alben → Anpassen oder Einstellungen)
- Einstellungen neu geordnet: aufklappbare Gruppen mit Symbol und Kurzbeschreibung, Sprache bei der Darstellung
- Neues Aussehen: Symbole im runden Material-Stil, farbige Kacheln, Farben aus der Akzentfarbe abgeleitet, App-Icon randlos wie bei Gimbo Air
- Querformat und Tablet: beim Aussortieren Knöpfe neben dem Foto, Schnellzugriff in einer Reihe, Einstellungen mittig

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
- Mehr Platz: Kopfzeile ohne App-Namen, Fotos und Videos sitzen bei den Knöpfen, die Leiste verschwindet beim Scrollen und kommt beim Zurückscrollen wieder
- Tagesüberschriften als „Heute“, „Gestern“ und Wochentag, beim Scrollen läuft das Datum mit, feineres Raster
- Vollansicht mit unscharfem Fotohintergrund und Fotoleiste zum Springen, Schließen durch Wischen nach unten oder mit der Zurück-Geste
- Papierkorb ohne doppelte Rückfrage, danach „Rückgängig“
- Suche mit Vorschlägen: zuletzt gesucht, Monate und Ordner
- Schnellzugriff in den Alben als Raster mit Zahlen, kurzes Vibrieren beim Auswählen
- Startbild im gewählten Design statt weiß

<details>
<summary><picture><img align="absmiddle" src="https://cdn.jsdelivr.net/gh/Hiarni/Gimbo-Gallery@main/docs/badges/fix-de-2.svg" alt="2 Fehlerbehebungen – Liste anzeigen"></picture></summary>

<br>

| Bereich | Was jetzt besser ist |
|:--|:--|
| <picture><img src="https://img.shields.io/badge/Galerie-8B5CF6?style=flat-square" alt="Galerie"></picture> | Gleichnamige Ordner auf Gerät und Speicherkarte erscheinen getrennt („Camera · Gerät“, „Camera · Speicherkarte“) statt als ein Ordner |
| <picture><img src="https://img.shields.io/badge/Galerie-8B5CF6?style=flat-square" alt="Galerie"></picture> | Nach einem Neustart der App durch Android bleibt die Scrollposition erhalten, auch mit eigener Sortierung oder Spaltenzahl |

</details>

## 1.0.0
- Wichtig: Neuer Signierschlüssel und neue App-ID. 0.97 einmal deinstallieren (Tresor und Projekte vorher sichern), dann 1.0 installieren. Ab jetzt kommen Updates direkt in der App
- Updates in der App: sucht auf Wunsch selbst nach neuen Versionen und installiert sie, abschaltbar unter Einstellungen → Updates
- Als Standard-Galerie nutzbar: „Öffnen mit“, „Teilen an“, Fotoauswahl für andere Apps und „Verwenden als“ für Hintergrund und Kontaktbild
- Neue untere Leiste mit Fotos, Alben und Suche, Videos als Filter oben, Favoriten und Aussortieren im Schnellzugriff der Alben
- Pink als Standardfarbe passend zum Icon, ab Android 12 auch Systemfarben
- Editor-Regler füllen sich vom Nullpunkt aus, Aussortieren mit großen Knöpfen unten
- Fotos öffnen sich aus ihrer Kachel heraus, Scrollleiste mit Monat und Jahr, sanftere Übergänge beim Umsortieren
- Alben zeigen ein Mosaik aus vier Fotos, Überschriften in der Schrift Inter, HDR-Fotos in voller Helligkeit
- Tablets und Querformat: Seitenleiste statt unterer Leiste und mehr Spalten
- Nur noch Deutsch und Englisch, dafür vollständig. Andere Systemsprachen zeigen Englisch
- Kleinere APK (7 MB statt 46 MB)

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
