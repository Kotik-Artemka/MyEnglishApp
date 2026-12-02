#!/usr/bin/env bash
# Connect the BRIEF app (port 8080 on this host) to a public domain via the
# existing Caddy instance (Docker container "caddy"). This appends one site
# block and reloads Caddy; it does not touch any existing site.
#
#   sudo ./connect-domain.sh brief.example.com
#   sudo ./connect-domain.sh brief.example.com 8080
#
# Prerequisites (see README-domain.md):
#   - DNS A record for <domain> pointing at this server's public IP
#   - TCP 80 and 443 reachable from the internet (or use Cloudflare Tunnel instead)
set -euo pipefail

DOMAIN="${1:?usage: connect-domain.sh <domain> [app_port]}"
PORT="${2:-8080}"
CADDYFILE="${CADDYFILE:-/home/lito/ai_serv/Caddyfile}"
GATEWAY="${CADDY_GATEWAY:-172.20.0.1}"

if grep -qE "^[[:space:]]*${DOMAIN}[[:space:]]*\{" "$CADDYFILE"; then
  echo "site block for $DOMAIN already present in $CADDYFILE"
else
  cp "$CADDYFILE" "$CADDYFILE.bak.$(date +%s)"
  printf '\n%s {\n    reverse_proxy %s:%s\n}\n' "$DOMAIN" "$GATEWAY" "$PORT" >> "$CADDYFILE"
  echo "appended $DOMAIN -> $GATEWAY:$PORT"
fi

docker exec caddy caddy reload --config /etc/caddy/Caddyfile
echo "Caddy reloaded. Site: https://$DOMAIN"
