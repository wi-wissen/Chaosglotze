<p align="center"><img src="site/icon.svg" width="128" alt="Pixel-Winkekatze mit Play-Knopf"></p>
<h1 align="center">Chaosglotze</h1>
<p align="center">Inoffizielle Android-TV-App für Vorträge, Livestreams und ReLive von <a href="https://media.ccc.de">media.ccc.de</a>.<br><a href="https://chaosglotze.wi7.net">chaosglotze.wi7.net</a></p>

![Startseite mit Livestreams vom 40C3](site/img/start.webp)

| Zeitstrahl mit Vorschau beim Spulen | Filter nach Thema, Tag und Saal |
| --- | --- |
| ![Player](site/img/player.webp) | ![Kongress-Seite](site/img/kongress.webp) |

**[App herunterladen](https://github.com/wi-wissen/chaosglotze/releases/latest/download/chaosglotze.apk)** (Android TV oder Google TV ab Android 8), am Fernseher über
den Kurzlink [t1p.de/cga](https://t1p.de/cga). Beim Installieren musst du Apps aus dieser Quelle
einmal erlauben, danach aktualisiert sich die App selbst.

## Funktionen

- Livestreams aller Säle, laufende Vorträge zurückspulen, zurück zu live
- ReLive: gerade gelaufene Vorträge, bevor die geschnittene Fassung da ist
- alle Kongresse, Camps und Veranstaltungen, mit Filtern nach Thema, Tag und Saal
- Zeitstrahl und Vorschaubilder beim Spulen, Tempo, Tonspuren, Untertitel, Qualität
- Merkliste, Weiterschauen und „Gesehen“, alles nur auf dem Gerät gespeichert
- aktualisiert sich selbst über die Releases dieses Repositorys

## Entwicklung

Kotlin, Compose for TV und Media3, ein Modul. Daten kommen von der öffentlichen API von media.ccc.de
und von streaming.media.ccc.de.

```
./gradlew :app:assembleDebug            # APK bauen
./gradlew :app:recordRoborazziDebug     # Tests ausführen und Screenshots neu aufnehmen
```

Hintergrund, Größe oder Ersatzbild eines Kongresslogos stehen in
[`site/config/conferences.json`](site/config/conferences.json). Installierte Apps laden die Datei beim Start,
eine Änderung braucht also kein Update. Kongresse ohne Eintrag werden automatisch passend dargestellt.

Ein Release entsteht, sobald sich `version.txt` auf `main` ändert.

Vortragsbilder in den Screenshots: [media.ccc.de](https://media.ccc.de/c/40c3), 40C3, [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/deed.de). Quelltext unter [MIT-Lizenz](LICENSE).

Dieses Projekt ist nicht mit dem Chaos Computer Club oder dem VOC verbunden.
