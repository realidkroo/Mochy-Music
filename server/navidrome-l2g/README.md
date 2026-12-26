# Navidrome Listen Together (`/l2g`) Relay

A tiny, zero-dependency Python 3 server that runs alongside Navidrome so Mochy Offline fork users can host and join **Listen Together** rooms over the internet using their own Navidrome server URL.

## Run locally

```bash
python3 l2g_server.py
```

Environment variables (all optional):
- `L2G_HOST` (default `127.0.0.1`)
- `L2G_PORT` (default `4534`)
- `L2G_NAME` (default `Navidrome Listen Together`)
- `L2G_MAX_ROOM_SIZE` (default `12`)

## Caddy reverse proxy example

Add `handle /l2g*` inside your Navidrome site block so the app discovers it automatically from your Navidrome server URL:

```caddyfile
music.example.com {
    handle /l2g* {
        reverse_proxy 127.0.0.1:4534
    }
    handle {
        reverse_proxy 127.0.0.1:4533 {
            flush_interval -1
        }
    }
}
```
