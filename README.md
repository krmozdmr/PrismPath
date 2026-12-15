# Prism Path

Ein kooperatives 2-Spieler-Rätselspiel in Draufsicht, entwickelt mit Java und libGDX.
Die Spieler bewegen sich frei durch das Level, tragen und drehen Spiegel und Prismen und
lenken das Licht so, dass jedes Ziel in genau seiner Farbe leuchtet.

> **Stand:** FA01 bis FA05 sind spielbar umgesetzt, mit Pixel-Art: Hauptmenü,
> Levelauswahl, vier Level aus JSON-Dateien, Teleporter und lokales Spiel zu
> zweit. Das Online-Spiel (FA06) ist entworfen, aber noch nicht umgesetzt.

## Architektur

Grundregel: **Alle Komponenten hängen von der Spiellogik ab, nie umgekehrt.**
Die Spiellogik braucht kein Fenster und wird mit Unit-Tests geprüft.

| Komponente          | Paket            | Aufgabe                                                  |
|---------------------|------------------|----------------------------------------------------------|
| Screens             | `screen`, `ui`   | Spielschleife; Hauptmenü, Levelauswahl und Spiel         |
| Eingabe             | `input`          | Liest die Tastatur; bewegt Figuren, trägt/dreht Objekte  |
| Spiellogik          | `model`, `light` | Level mit allen Objekten; Lichtstrahlen, Farben, Levelende |
| Darstellung         | `render`         | Zeichnet Level, Strahlen und Figuren; ändert nie den Zustand |
| Level-Verwaltung    | `level`          | Liest Level aus JSON-Dateien im Ordner `levels/`         |
| Netzwerk (geplant)  | `net`            | Online-Spiel im LAN über KryoNet                         |

Alle Pakete liegen unter `com.prismpath`.

## Steuerung

| Aktion              | Spieler 1 | Spieler 2   |
|---------------------|-----------|-------------|
| Bewegen             | W A S D   | Pfeiltasten |
| Aufnehmen / Ablegen | Leertaste | M           |
| Drehen              | Q / E     | Ö / Ç       |
| Fein drehen         | + Shift   | + Shift     |

Wer nichts trägt, dreht mit den Drehtasten das Objekt direkt vor sich. Ein dünner
Ring in der Farbe der Figur zeigt, welches Objekt gemeint ist: durchgehend beim
getragenen Objekt, blinkend bei einem Objekt in Reichweite.

Ist das Level gelöst, öffnet sich die Tür im Rahmen; erlischt ein Ziel, geht sie
wieder zu. Stehen beide Figuren in der offenen Tür, beginnt das nächste Level.
**R** startet das Level neu, **Esc** öffnet das Menü.

Ein Teleporter (violette Platte) bringt eine Figur samt getragenem Objekt zu
seinem Ausgang; Licht geht einfach darüber hinweg. Zurück geht es erst, wenn die
Figur die Platte einmal verlassen hat. Steht auf dem Ausgang schon jemand, wartet
man. Platten ohne hellen Punkt in der Mitte sind nur Ankunft.

Das Spiel startet im Hauptmenü; **Spielen** öffnet die Levelauswahl. Die Menümusik
lässt sich im Hauptmenü ein- und ausschalten; die Wahl bleibt gespeichert.

### Grafik

Alle Grafiken liegen unter `core/src/main/resources/`:

| Ordner | Inhalt |
|---|---|
| `characters/` | Spieler 1 als blauer, Spieler 2 als grüner Roboter: `idle.png` (8 Richtungen à 48x48) und `walk.png` (8 Laufbilder in 4 Richtungen) |
| `objects/` | Spiegel, Prisma, Mixer, Ziel, Lichtquelle, Teleporter (mit und ohne Ausgang) und Tür, je 32x32; drehbare Objekte zeigen nach rechts (0°), Ziel und Lichtquelle sind grau und werden in der Lichtfarbe eingefärbt |
| `tiles/` | Boden- und Wandkachel, 32x32, nahtlos wiederholbar |
| `ui/` | Menühintergrund, Knopfplatte, Symbole und Pixelschrift (ASCII, ä, ö, ü und türkische Zeichen, kein ß) |

Roboter, Objekte und Kacheln sind mit PixelLab erzeugt; Menügrafik, Schrift und
Musik stammen aus dem Prototyp. Strahlen und Fokusringe zeichnet das Spiel selbst.

## Voraussetzungen

- Java JDK 11 oder neuer (empfohlen: JDK 21)
- Git

Gradle muss nicht installiert sein, der Wrapper liegt im Projekt.

## Bauen und Starten

```bash
git clone https://github.com/krmozdmr/PrismPath.git
cd PrismPath
./gradlew build        # kompilieren und Tests ausführen
./gradlew lwjgl3:run   # Spiel starten
```

Unter Windows `gradlew.bat` statt `./gradlew` verwenden.

### Online-Server (in Arbeit)

Der Server rechnet das Spiel mit derselben Logik aus `core` und schickt den
Clients Snapshots über WebSocket (`/ws`). Räume haben einen 5-stelligen Code und
genau zwei Plätze. Nachrichtenformat: `core/.../net/Protocol.java`.

```bash
./gradlew server:run                 # startet auf Port 8080
PORT=9000 ./gradlew server:run       # anderer Port
./gradlew server:installDist         # startfertig in server/build/install/server
```

Online spielen (Desktop): Server starten, dann `./gradlew lwjgl3:run` und im
Hauptmenü **ONLINE** wählen. Einer erstellt einen Raum, der andere tippt den Code
ein. Jeder steuert seinen eigenen Roboter mit WASD/Leertaste/Q/E oder
Pfeilen/M/Ö/Ç. Ein anderer Server: Umgebungsvariable
`PRISMPATH_SERVER=wss://example.org/ws`.

### Web-Version

```bash
./gradlew html:dist                                   # GWT, dauert 1-2 Minuten
STATIC_DIR=html/build/dist ./gradlew server:run       # Spiel unter http://localhost:8080
```

Die Seite verbindet sich mit dem Server, von dem sie geladen wurde (`/ws`).
`./gradlew build` übersetzt die Web-Version nicht mit. `/healthz` antwortet mit `ok`.

Einen eigenen Online-Server betreiben: siehe [deploy/README.md](deploy/README.md).

## Projektstruktur

```
PrismPath/
├── core/      Spiellogik, Darstellung, Screens (plattformunabhängig)
│   └── net/   Nachrichten für das Online-Spiel
├── lwjgl3/    Desktop-Starter
├── server/    Online-Server (Räume, WebSocket)
├── html/      Web-Version (GWT)
├── deploy/    Skripte für den eigenen Online-Server
└── gradle/    Gradle-Wrapper
```

## Neues Level anlegen

Level liegen als JSON-Dateien in `core/src/main/resources/levels/`. Für ein neues Level
braucht es keine Code-Änderung (NFA05):

1. Datei anlegen, z. B. `04-mein-level.json`.
2. Dateinamen in `levels/index.json` an der gewünschten Stelle eintragen.
3. `./gradlew build` prüft, dass alle Level laden.

Koordinaten in Einheiten, Ursprung unten links, Winkel in Grad (0° = rechts, gegen den
Uhrzeigersinn positiv).

```json
{
  "name": "Mein Level",
  "width": 1280,
  "height": 720,
  "border": 20,
  "door": { "side": "right", "at": 360 },
  "walls": [ { "x": 760, "y": 260, "w": 20, "h": 200 } ],
  "objects": [
    { "type": "source", "x": 60,   "y": 360, "angle": 0, "color": "WHITE" },
    { "type": "prism",  "x": 320,  "y": 360 },
    { "type": "mirror", "x": 500,  "y": 200, "angle": 45 },
    { "type": "mixer",  "x": 700,  "y": 500, "angle": 0 },
    { "type": "target", "x": 1200, "y": 360, "color": "GREEN" }
  ],
  "players": [ { "x": 160, "y": 220 }, { "x": 160, "y": 500, "facing": 0 } ]
}
```

| Feld | Bedeutung |
|---|---|
| `border` | optional: Rahmen aus Wänden mit dieser Dicke |
| `door` | Tür im Rahmen (braucht `border`): `side` ist `left`, `right`, `bottom` oder `top`, `at` die Mitte der 120 Einheiten breiten Öffnung; ohne Tür endet das Level nicht |
| `walls` | Rechtecke mit linker unterer Ecke `x`, `y`, Breite `w`, Höhe `h` |
| `type` | `source`, `mirror`, `prism`, `mixer`, `target` oder `teleporter` |
| `color` | bei `source` und `target`: `RED`, `GREEN`, `BLUE`, `YELLOW`, `CYAN`, `MAGENTA`, `WHITE` |
| `id`, `exit` | bei `teleporter`: eigener Name und optional der Name des Ausgangs, z. B. `{ "type": "teleporter", "x": 600, "y": 150, "id": "a", "exit": "b" }` |
| `movable`, `rotatable` | optional; Standard: Lichtquellen fest, Spiegel/Prismen/Mixer beweglich und drehbar, Ziele und Teleporter fest |
| `players` | eine oder zwei Figuren, `facing` optional |

## Mitarbeit

Branches, Commit-Nachrichten und Pull Requests: siehe [CONTRIBUTING.md](CONTRIBUTING.md).
