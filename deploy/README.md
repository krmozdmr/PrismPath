# Online-Server betreiben

PrismPath läuft online als ein Java-Prozess, der das Spiel rechnet, die
Web-Version ausliefert und unter `/ws` die WebSocket-Verbindungen annimmt.
Davor steht Caddy für HTTPS.

## Grundsatz: nur der Besitzer kommt an den Server

- Der Server holt sich **nie** selbst Code (kein `git pull`, kein Auto-Update).
  Er führt nur aus, was der Besitzer auf seinem Rechner gebaut und hochgeladen hat.
- Im Repo stehen **keine** Server-Adressen, Domains, Schlüssel oder Passwörter;
  sie werden beim Aufruf übergeben. In GitHub Actions liegen keine SSH-Schlüssel.
- Das Spiel läuft als eigener Benutzer `prismpath` ohne Login, darf seinen Code
  nur lesen und lauscht nur auf `127.0.0.1`. Nach außen offen sind nur 80/443 (Caddy).

Wer nur am Spiel mitarbeitet, braucht nichts davon: lokal reicht
`./gradlew server:run` (siehe Haupt-README).

## Voraussetzungen

- Ein Ubuntu-Server (z. B. Oracle Cloud Always Free) mit SSH-Zugang per Schlüssel.
- Eine Domain, die auf seine IP zeigt (z. B. kostenlos über duckdns.org),
  und offene Ports 80 und 443 in der Cloud-Firewall (Oracle: Security List).
- Auf dem eigenen Rechner: JDK 11 oder neuer (`JAVA_HOME`), OpenSSH (`ssh`, `scp`)
  und `tar`; unter Windows 10/11 ist alles außer dem JDK dabei.

## Installieren und aktualisieren

Aus dem Projektordner, in PowerShell:

```powershell
.\deploy\deploy.ps1 -Server ubuntu@<IP> -Key $HOME\.ssh\<schlüssel> -Domain <name>.duckdns.org
```

Das Skript baut und testet alles (`build`, `server:installDist`, `html:dist`),
packt Server und Web-Version, lädt beides hoch und ruft auf dem Server
`remote-install.sh` auf. Das installiert bei Bedarf Java und Caddy, legt den
Benutzer und den systemd-Dienst `prismpath` an und startet ihn neu.

Für ein Update denselben Befehl noch einmal ausführen; `-Domain` kann dann
wegfallen, der Server merkt sie sich. Die letzten drei Versionen bleiben unter
`/opt/prismpath/releases`. Zurück zur vorigen Version (auf dem Server):

```bash
sudo ln -sfn /opt/prismpath/releases/<ältere> /opt/prismpath/current && sudo systemctl restart prismpath
```

Nur bauen, ohne hochzuladen: `-BuildOnly` (Archiv in `build\deploy`).

## Neben einer anderen Seite auf demselben Server

Der Dienst nutzt intern Port 8095 (änderbar mit `-Port`); ist der Port schon
von einem anderen Programm belegt, bricht die Installation ab. Caddy bekommt
eine eigene Datei: `/etc/caddy/sites/prismpath`, wenn das `Caddyfile` den
Ordner `/etc/caddy/sites/*` einbindet, sonst `/etc/caddy/prismpath.caddy` mit
einer `import`-Zeile. Andere Seiten bleiben unverändert; Caddy wird nur nach
`caddy validate` neu geladen (reload, kein Neustart).

## Nachsehen

```bash
journalctl -u prismpath -f       # Spielserver
journalctl -u caddy -f           # HTTPS, Zertifikat
curl http://127.0.0.1:8095/healthz
```

Desktop-Version gegen diesen Server: Umgebungsvariable
`PRISMPATH_SERVER=wss://<name>.duckdns.org/ws` setzen, dann starten.
