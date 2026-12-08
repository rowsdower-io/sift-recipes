<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="app/src/main/res/drawable-nodpi/sift_logo_dark.png" />
    <source media="(prefers-color-scheme: light)" srcset="app/src/main/res/drawable-nodpi/sift_logo_light.png" />
    <img alt="Sift" src="app/src/main/res/drawable-nodpi/sift_logo_light.png" height="72" />
  </picture>
</p>

<p align="center">
  <strong>Recipes, without the fluff.</strong><br />
  An offline-first Android recipe manager that extracts ingredients and instructions from web URLs, organizes them into custom collections, and optionally syncs across devices on your local network.
</p>

---

## Features

- **Zero-Fluff Recipe Extraction** — Paste any URL or share directly from your mobile browser (`Share → Sift`). Uses a 4-tier extraction pipeline:
  1. `schema.org/Recipe` JSON-LD (including `@graph`, `HowToSection`, `HowToStep`, ISO-8601 durations, yield, and nutrition)
  2. `schema.org/Recipe` Microdata
  3. Popular recipe card markup (WP Recipe Maker, Tasty Recipes, Mediavine Create, etc.)
  4. Document-order heuristic extraction for block-based sites (such as Squarespace) without structured schema
  - **In-App Browser Fallback:** For sites gated behind anti-bot verification (such as Cloudflare), Sift lets you load the page in an embedded WebView and tap **Extract Recipe** directly from the rendered page.
- **Offline Local Storage** — Saved locally in SQLite (Room) with search across titles, ingredients, authors, and source domains, plus editable kitchen notes.
- **Cook-Friendly Reading View** — Interactive ingredient checkboxes with reset, grouped instruction sections with tap-to-highlight active step, and a keep-screen-awake toggle.
- **Custom Collections** — Create custom-named collections with color tags, add recipes to multiple collections, and delete collections without deleting the recipes inside them.
- **Three Display Themes** — Switch anytime between **Light** (*Warm kitchen paper*), **Dark** (*Low-glare cast iron*), and **E-Ink** (*High-contrast pure black on white for B&W e-ink displays*).
- **JSON Backup & Restore** — Export your entire library (recipes, notes, collections, memberships) to a portable JSON file and re-import without creating duplicates.
- **Self-Hosted LAN Sync (Docker)** — Optional zero-auth SQLite + FastAPI backend for syncing recipes and collections across Android devices on your home network.

---

## Install on Android

### Via [Obtainium](https://github.com/ImranR98/Obtainium) (Recommended)

1. Open **Obtainium** and tap **Add App**.
2. Enter this repository URL:
   ```text
   https://github.com/rowsdower-io/sift-recipes
   ```
3. Tap **Add** — Obtainium automatically detects the APK attached to GitHub Releases and notifies you of future updates.

### Manual APK Install

Download the latest `sift-v*.apk` from the [Releases](https://github.com/rowsdower-io/sift-recipes/releases) page and install it on Android 8.0+ (API 26+).

---

## Self-Hosted LAN Sync Server (Optional)

The optional LAN sync backend lives in [`server/`](server/README.md) and runs as a single lightweight Docker container with persistent SQLite storage.

```bash
cd server
docker compose up -d --build
```

Verify the server is running:

```bash
curl http://localhost:8765/api/v1/health
```

Then in **Sift → Settings (gear icon) → LAN Sync Server**:

1. Enter `http://<YOUR_SERVER_LAN_IP>:8765` (on an Android emulator, use `http://10.0.2.2:8765`).
2. Tap **Test** and **Sync Now** (on Android 17+, tap **Allow** when prompted for Local Network access).
3. Optionally enable **Auto-sync on app launch**.

See [`server/README.md`](server/README.md) for standalone `docker run`, API endpoints, and backup tips.

---

## Building from Source

### Prerequisites
- JDK 21
- Android SDK (Platform 37 / Build-Tools 37.0.0)
- Optional: [Android CLI](https://developer.android.com/) (`android`)

### Build & Test

```bash
# Run unit tests
./gradlew :app:testDebugUnitTest

# Build debug APK
./gradlew :app:assembleDebug

# Run backend tests
cd server && uv run --with fastapi --with httpx --with pytest --with pydantic pytest -v
```

### Deploy to a Connected Device

```bash
cd app
android run --device=<DEVICE_SERIAL>
```

---

## Tech Stack

- **Android App:** Kotlin, Jetpack Compose (Material 3), Navigation 3, Room + KSP, OkHttp, Jsoup, Coil 3, kotlinx.serialization
- **LAN Sync Server:** Python 3.12, FastAPI, Uvicorn, SQLite (WAL mode), Docker
