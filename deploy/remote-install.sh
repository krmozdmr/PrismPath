#!/usr/bin/env bash
# Installiert eine fertig gebaute PrismPath-Version auf dem Server (Ubuntu).
# Wird von deploy.ps1 hochgeladen und per ssh aufgerufen:
#
#   sudo DOMAIN=name.duckdns.org bash prismpath-install.sh prismpath.tar.gz
#
# Der Server holt sich nie selbst Code (kein git, kein Auto-Update): er läuft
# nur, was der Besitzer von seinem Rechner hochlädt. Das Spiel läuft als
# eigener Benutzer "prismpath" ohne Login und ohne Schreibrechte auf seinen
# Code, nur auf 127.0.0.1; nach außen geht es über Caddy (HTTPS).
#
# DOMAIN wird sich gemerkt (/etc/prismpath/domain); PORT ist der interne Port.
set -euo pipefail

ARCHIVE="${1:?Aufruf: sudo DOMAIN=... bash $0 prismpath.tar.gz}"
PORT="${PORT:-8095}"
APP=/opt/prismpath
CONF=/etc/prismpath
SERVICE=prismpath
KEEP_RELEASES=3

step() { printf '\n== %s\n' "$*"; }
die() { echo "FEHLER: $*" >&2; exit 1; }

[ "$(id -u)" -eq 0 ] || die "bitte mit sudo starten"
[ -f "$ARCHIVE" ] || die "Archiv fehlt: $ARCHIVE"

mkdir -p "$CONF"
DOMAIN="${DOMAIN:-$(cat "$CONF/domain" 2>/dev/null || true)}"

# Oracle-Images lehnen per iptables alles ab, was nicht ausdrücklich erlaubt ist
open_port() {
  local port=$1
  iptables -C INPUT -p tcp --dport "$port" -j ACCEPT 2>/dev/null && return
  local reject_line
  reject_line=$(iptables -L INPUT --line-numbers -n | awk '/REJECT/ {print $1; exit}')
  if [ -n "$reject_line" ]; then
    iptables -I INPUT "$reject_line" -p tcp --dport "$port" -j ACCEPT
  else
    iptables -A INPUT -p tcp --dport "$port" -j ACCEPT
  fi
  if command -v netfilter-persistent >/dev/null; then netfilter-persistent save >/dev/null; fi
}

step "Java"
if ! command -v curl >/dev/null; then
  apt-get update -q
  apt-get install -y -q curl
fi
java_major() { java -version 2>&1 | awk -F'"' '/version/ {split($2, v, "."); print (v[1] == "1" ? v[2] : v[1]); exit}'; }
if ! command -v java >/dev/null || [ "$(java_major)" -lt 11 ]; then
  apt-get update -q
  apt-get install -y -q openjdk-21-jre-headless
fi
java -version 2>&1 | head -1

step "Benutzer $SERVICE"
if ! id "$SERVICE" >/dev/null 2>&1; then
  useradd --system --no-create-home --home-dir /nonexistent --shell /usr/sbin/nologin "$SERVICE"
fi

step "Version auspacken"
RELEASE="$APP/releases/$(date +%Y%m%d-%H%M%S)"
mkdir -p "$RELEASE"
tar -xzf "$ARCHIVE" -C "$RELEASE"
[ -f "$RELEASE/server/bin/server" ] || die "im Archiv fehlt server/bin/server"
[ -f "$RELEASE/web/index.html" ] || die "im Archiv fehlt web/index.html"
chmod +x "$RELEASE/server/bin/server"       # unter Windows gepackt: kein x-Bit
chown -R root:root "$RELEASE"
chmod -R go-w "$RELEASE"
ln -sfn "$RELEASE" "$APP/current.new" && mv -T "$APP/current.new" "$APP/current"
# alte Versionen aufräumen, die letzten behalten (für ein schnelles Zurück)
ls -1dt "$APP"/releases/* | tail -n +$((KEEP_RELEASES + 1)) | xargs -r rm -rf
rm -f "$ARCHIVE"

step "Dienst $SERVICE (Port $PORT, nur lokal)"
# Auf dem Server laufen andere Dienste: nie einen fremden Port übernehmen
if ! systemctl is-active -q $SERVICE && ss -ltn | grep -q ":$PORT "; then
  die "Port $PORT ist schon belegt ($(ss -ltnp | grep ":$PORT " | grep -o 'users:(("[^"]*"' | cut -d'"' -f2)); anderen Port mit PORT=... wählen"
fi
cat > /etc/systemd/system/$SERVICE.service <<UNIT
[Unit]
Description=PrismPath game server
After=network.target

[Service]
Type=simple
User=$SERVICE
Group=$SERVICE
WorkingDirectory=$APP/current
ExecStart=$APP/current/server/bin/server
Environment=PORT=$PORT
Environment=HOST=127.0.0.1
Environment=STATIC_DIR=$APP/current/web
Environment=JAVA_OPTS=-Xmx256m
Restart=always
RestartSec=2

# Härtung: der Dienst darf nichts außer Netzwerk und Lesen seines Codes
NoNewPrivileges=yes
ProtectSystem=strict
ProtectHome=yes
PrivateTmp=yes
PrivateDevices=yes
ProtectKernelTunables=yes
ProtectKernelModules=yes
ProtectKernelLogs=yes
ProtectControlGroups=yes
ProtectClock=yes
ProtectHostname=yes
RestrictNamespaces=yes
RestrictRealtime=yes
RestrictSUIDSGID=yes
LockPersonality=yes
CapabilityBoundingSet=
AmbientCapabilities=
RestrictAddressFamilies=AF_INET AF_INET6 AF_UNIX

[Install]
WantedBy=multi-user.target
UNIT
systemctl daemon-reload
systemctl enable -q $SERVICE
systemctl restart $SERVICE

step "Läuft der Server?"
for _ in $(seq 1 30); do
  if curl -fsS "http://127.0.0.1:$PORT/healthz" >/dev/null 2>&1; then
    echo "ok"
    break
  fi
  sleep 1
done
curl -fsS "http://127.0.0.1:$PORT/healthz" >/dev/null || die "Server antwortet nicht; Log: journalctl -u $SERVICE -n 50"

if [ -n "$DOMAIN" ]; then
  step "HTTPS für $DOMAIN (Caddy)"
  echo "$DOMAIN" > "$CONF/domain"
  if ! command -v caddy >/dev/null; then
    apt-get install -y -q debian-keyring debian-archive-keyring apt-transport-https curl gnupg
    curl -1sLf 'https://dl.cloudsmith.io/public/caddy/stable/gpg.key' |
      gpg --dearmor --yes -o /usr/share/keyrings/caddy-stable-archive-keyring.gpg
    curl -1sLf 'https://dl.cloudsmith.io/public/caddy/stable/debian.deb.txt' \
      > /etc/apt/sources.list.d/caddy-stable.list
    apt-get update -q
    apt-get install -y -q caddy
    open_port 80
    open_port 443
  fi
  # eigene Datei, damit andere Seiten auf dem Server bleiben
  site="$DOMAIN {
	encode gzip
	reverse_proxy 127.0.0.1:$PORT
}"
  touch /etc/caddy/Caddyfile
  if grep -qxF 'import /etc/caddy/sites/*' /etc/caddy/Caddyfile; then
    # Server mit einer Datei pro Seite in /etc/caddy/sites/
    printf '%s\n' "$site" > /etc/caddy/sites/prismpath
    sed -i '\|^import /etc/caddy/prismpath.caddy$|d' /etc/caddy/Caddyfile
    rm -f /etc/caddy/prismpath.caddy
  else
    printf '%s\n' "$site" > /etc/caddy/prismpath.caddy
    if ! grep -qxF 'import /etc/caddy/prismpath.caddy' /etc/caddy/Caddyfile; then
      printf '\nimport /etc/caddy/prismpath.caddy\n' >> /etc/caddy/Caddyfile
    fi
  fi
  # erst prüfen: eine kaputte Konfiguration darf die anderen Seiten nicht stören
  caddy validate --config /etc/caddy/Caddyfile --adapter caddyfile >/dev/null 2>&1 \
    || die "Caddy-Konfiguration ungültig: caddy validate --config /etc/caddy/Caddyfile"
  systemctl enable -q caddy
  if systemctl is-active -q caddy; then
    # reload hält laufende Verbindungen der anderen Seiten; kein restart
    systemctl reload caddy || die "Caddy reload fehlgeschlagen: journalctl -u caddy -n 50"
  else
    systemctl start caddy
  fi
fi

step "Fertig"
echo "Version: $(readlink -f "$APP/current")"
if [ -n "$DOMAIN" ]; then
  echo "Spiel:   https://$DOMAIN/   (das erste Zertifikat kann eine Minute dauern)"
  echo "Desktop: PRISMPATH_SERVER=wss://$DOMAIN/ws"
else
  echo "Ohne DOMAIN nur lokal erreichbar (127.0.0.1:$PORT); mit DOMAIN=... erneut ausführen."
fi
echo "Log:     journalctl -u $SERVICE -f"
