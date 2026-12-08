# Sift LAN Sync Server

Lightweight, zero-auth SQLite + FastAPI backend for syncing Sift recipes and collections across Android devices on your local network (LAN).

## Quick Start with Docker Compose (Recommended)

From `/home/daniel/Work/sift-recipes/server`:

```bash
docker compose up -d --build
```

Verify it is running:

```bash
curl http://localhost:8765/api/v1/health
```

Expected response:

```json
{"status":"ok","service":"sift-sync","version":"1.0.0","recipeCount":0,"collectionCount":0}
```

## Standalone Docker Build & Run

If you prefer plain `docker` without Compose:

```bash
docker build -t sift-sync .
docker run -d \
  --name sift-sync \
  --restart unless-stopped \
  -p 8765:8765 \
  -v sift_data:/data \
  sift-sync
```

## Connecting Your Android Devices on the LAN

1. Find your host machine's LAN IP address:
   - Linux: `ip -4 addr show | grep inet` (e.g. `192.168.1.42`)
   - Ensure port `8765/tcp` is allowed through your host firewall (`ufw allow 8765/tcp` if UFW is enabled).
2. Open **Sift** on each Android device, tap the **Settings** (gear) icon in the top bar, and enter:
   - Physical device on the same Wi-Fi: `http://<YOUR_LAN_IP>:8765`
   - Android Emulator running on the same host: `http://10.0.2.2:8765`
3. Tap **Test Connection**, then **Sync Now** (and optionally enable **Auto-sync on launch**).

## Endpoints

| Endpoint | Method | Description |
|---|---|---|
| `/` | `GET` | Browser status page with live counts & backup download link |
| `/api/v1/health` | `GET` | Connectivity check + server recipe/collection counts |
| `/api/v1/sync` | `POST` | Atomic two-way Last-Write-Wins sync with tombstone deletion support |
| `/api/v1/export` | `GET` | Download a Sift-compatible JSON backup of all synced recipes & collections |
| `/docs` | `GET` | Interactive OpenAPI/Swagger documentation |

## Data Persistence & Backups

All synced data lives inside the Docker volume `sift_data` at `/data/sift_sync.db`. You can also grab a portable JSON snapshot anytime from any machine on the LAN:

```bash
curl -o sift-backup.json http://<YOUR_LAN_IP>:8765/api/v1/export
```
