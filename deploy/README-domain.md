# Connecting BRIEF to your own domain

App listens on `0.0.0.0:8080`. Server public IPv4: `91.143.50.63`.
TLS is handled by Caddy (already running as Docker `caddy`, `:80`/`:443`).
Existing sites on Caddy are not modified; one site block is appended.

## Quickest path (Caddy on this server)

1. Pick a hostname, e.g. `brief.example.com`.
2. DNS (registrar or Cloudflare): add `A brief.example.com -> 91.143.50.63`
   (no IPv6 on this host, so no AAAA). If it is a subdomain of `litoai.site`,
   `A brief.litoai.site -> 91.143.50.63` (or CNAME to `servlito.tail91da29.ts.net`
   only works inside Tailscale, not publicly).
3. Router/firewall: forward TCP **80** and **443** to `192.168.1.150`
   (this server's LAN IP). Caddy needs 80 for Let's Encrypt. If you already
   forward 80/443 for the existing `*.litoai.site` sites, nothing changes.
4. Run once on the server:
   `sudo ./connect-domain.sh brief.example.com`
5. Open `https://brief.example.com`. Install as a PWA (Chrome: menu -> Install app).

Caddy block it appends:

    brief.example.com {
        reverse_proxy 172.20.0.1:8080
    }

(`172.20.0.1` is the Docker bridge gateway to reach `0.0.0.0:8080` on the host;
existing Caddy sites use the same gateway.)

## Alternative: Cloudflare Tunnel (no port forward, works behind CGNAT)

Use this if the router can't forward 80/443 or there's no real public IP.

1. Domain added to Cloudflare; DNS managed there.
2. `cloudflared` installed on this server; `cloudflared tunnel create brief`.
3. `cloudflared tunnel route dns brief brief.example.com`.
4. Ingress `brief.example.com -> http://127.0.0.1:8080`, run the tunnel as a service.
5. Do NOT need port forwards; can keep Caddy for other sites; don't point Caddy
   and Tunnel at the same domain. In Cloudflare SSL/TLS set "Full".

## What's needed from you

- exact domain name (or subdomain) for BRIEF;
- DNS provider / access to add an A record (or confirm it's on Cloudflare);
- know router can forward 80+443 to this server (or choose Cloudflare Tunnel);
- public IP / confirm not behind CGNAT (currently `91.143.50.63`, can re-check).

## Notes

- App has no login; anyone with the URL can read the feed and use translation.
  Fine for a personal domain; if it must stay private, add a shared token or
  restrict with Cloudflare Access / Caddy `basic_auth`.
- Word portfolio is stored in the phone's localStorage, server is stateless.
- Service worker + manifest install as PWA only over HTTPS.
