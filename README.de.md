<p align="center">
<picture>
  <source media="(prefers-reduced-motion: reduce)" srcset="docs/brand/banner-still.webp">
  <img src="docs/brand/banner.webp" width="100%" alt="Stube">
</picture>
</p>


<p align="center">Eine Fabric Mod, die dein Hauptmenü in ein gemütliches 3D Zimmer verwandelt. Es füllt sich von selbst mit allem, was du geschafft hast.</p>

<p align="center">
  <a href="CHANGELOG.md"><img src="docs/brand/changelog.webp" height="46" alt="Changelog"></a>
  <a href="https://github.com/KecksKruemmel/stube/issues"><img src="docs/brand/issues.webp" height="46" alt="Issues"></a>
  <a href="https://discord.gg/bPB3p9ranD"><img src="docs/brand/discord.webp" height="46" alt="Discord"></a>
</p>

<p align="center">
  <img alt="Minecraft" src="https://img.shields.io/badge/Minecraft-1.21.11-ff8a2f?style=flat-square&labelColor=0c0b10&logoColor=white">
  <img alt="Fabric" src="https://img.shields.io/badge/Loader-Fabric-ff8a2f?style=flat-square&labelColor=0c0b10&logoColor=white">
  <img alt="Side" src="https://img.shields.io/badge/Side-Client-ff8a2f?style=flat-square&labelColor=0c0b10&logoColor=white">
  <img alt="Java" src="https://img.shields.io/badge/Java-21-ff8a2f?style=flat-square&labelColor=0c0b10&logoColor=white">
  <a href="LICENSE"><img alt="License" src="https://img.shields.io/badge/License-All%20rights%20reserved-ff8a2f?style=flat-square&labelColor=0c0b10&logoColor=white"></a>
</p>

<p align="center"><a href="README.md">English version</a></p>

<p align="center">
  <img src="docs/evening.jpg" alt="Das Zimmer am Abend">
</p>

## Was sie macht

**Welten im Regal.** Jede Einzelspielerwelt steht dort als kleines Modell der Stelle, an der du zuletzt pausiert hast. Klick drauf, die Kamera fliegt hinein und die Welt lädt. Welten, die du noch nicht mit Stube geöffnet hast, zeigen ihr normales Bild.

**19 Trophäen.** Drachenkopf, Elytren, Dreizack, Netheritrüstung, ein Wolf, ein Aquarium und mehr tauchen auf, sobald du sie verdient hast. Zeig drauf und du siehst, wann und wo. Alte Welten zählen mit: Fortschritte und Spielzeit werden beim ersten Start aus allen vorhandenen Welten gelesen.

![Trophäen im Regal](docs/shelf.jpg)

**Server an der Tür.** Die ersten sechs Server deiner Liste hängen dort als Poster. Klick zum Beitreten.

**Du auf dem Sofa.** Dein eigener Skin, der zur Maus schaut. Zwischen 23:00 und 6:00 Uhr schläfst du.

**Jedes Menü im Zimmer.** Weltenliste, neue Welt, Server, Optionen und der Rest öffnen sich ebenfalls im Zimmer. Die Kamera geht in die passende Ecke, die gewählte Welt oder der gewählte Server leuchtet auf, und alle Knöpfe passen dazu. Beim Einrichten kannst du das abschalten.

![Weltenliste](docs/worlds.jpg)

## Tag und Nacht

Tag, Abend und Nacht richten sich nach deiner Uhr. Im Winter schneit es, an Silvester und Neujahr gibt es Feuerwerk.

<img src="docs/day.jpg" alt="Tag" width="49%"> <img src="docs/night.jpg" alt="Nacht" width="49%">

## Einrichten

Zieh Möbel mit der Maus, dreh sie mit dem Mausrad oder **R** und ändere Wand, Boden, Stoff und Licht. Rückgängig geht mit dem Knopf oder **Strg+Z**.

![Einrichten](docs/decorate.jpg)

## Shader

Das Zimmer bringt eigene mit: Sonnenstrahlen, Spiegelungen auf dem Boden, Bloom, Kontaktschatten und Feuerschein. Beim Einrichten stellst du sie auf voll, leicht oder aus. Wenn das Menü ruckelt, senkt sich die Qualität von selbst.

Shaderpacks von [Iris](https://modrinth.com/mod/iris) wirken nur in Welten, nicht in Menüs. Ist Iris installiert, bekommt das Menü einen Knopf zur Shaderpack Liste.

## Mehr

| Knopf | Was er macht |
|---|---|
| Zeitraffer | Das Zimmer leert sich und jede Trophäe kommt in der Reihenfolge zurück, in der du sie verdient hast |
| Foto | Speichert ein sauberes Bild ohne Knöpfe im Screenshot Ordner |
| Raum teilen | Kopiert dein Zimmer als Text |
| Besuchen | Zeigt das Zimmer eines Freundes, dessen Text du kopiert hast |
| Klassisches Menü | Zurück zum normalen Titelbildschirm. Der Stube Knopf dort bringt das Zimmer zurück |

Das Mausrad zoomt.

## Installieren

Du brauchst Minecraft 1.21.11, den [Fabric Loader](https://fabricmc.net/use/) und die [Fabric API](https://modrinth.com/mod/fabric-api). Leg die Jar neben die Fabric API in deinen `mods` Ordner. Die Mod läuft nur auf dem Client, Server brauchen sie nicht. Deutsch und Englisch.

## Datenschutz

Alles bleibt in `config/stube`. Der Raumcode enthält deinen Spielernamen, Stunden, Möbel und Trophäen mit Datum. Serveradressen und Weltnamen sind nie dabei.

## Bauen

Du brauchst JDK 21.

```
./gradlew build
```

Die Jar liegt danach in `build/libs/`. `./gradlew runClientGameTest` startet einen Client, der das ganze Menü durchspielt und Screenshots macht.

## Lizenz

Alle Rechte vorbehalten, siehe [LICENSE](LICENSE).
