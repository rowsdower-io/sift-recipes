from __future__ import annotations

import json
import os
import sqlite3
import threading
import time
from contextlib import contextmanager
from pathlib import Path
from typing import Any, Iterator

from fastapi import FastAPI
from fastapi.middleware.cors import CORSMiddleware
from fastapi.responses import HTMLResponse, JSONResponse
from pydantic import BaseModel, Field

DB_PATH = Path(os.environ.get("SIFT_DB_PATH", "./data/sift_sync.db"))
APP_VERSION = "1.0.0"

_db_lock = threading.Lock()


class InstructionSection(BaseModel):
    title: str | None = None
    steps: list[str] = Field(default_factory=list)


class NutritionInfo(BaseModel):
    calories: str | None = None
    protein: str | None = None
    carbohydrates: str | None = None
    fat: str | None = None
    fiber: str | None = None
    sugar: str | None = None
    sodium: str | None = None
    servingSize: str | None = None


class RecipeTransferDto(BaseModel):
    sourceUrl: str
    sourceDomain: str = ""
    title: str
    description: str = ""
    author: str | None = None
    imageUrl: str | None = None
    prepTimeMinutes: int | None = None
    cookTimeMinutes: int | None = None
    totalTimeMinutes: int | None = None
    servings: str | None = None
    ingredients: list[str] = Field(default_factory=list)
    instructionSections: list[InstructionSection] = Field(default_factory=list)
    nutrition: NutritionInfo | None = None
    notes: str = ""
    savedAt: int = 0
    updatedAt: int = 0


class CollectionTransferDto(BaseModel):
    name: str
    accentIndex: int = 0
    createdAt: int = 0
    updatedAt: int = 0


class MembershipTransferDto(BaseModel):
    recipeSourceUrl: str
    collectionName: str


class SyncRequestPayload(BaseModel):
    schemaVersion: int = 1
    clientTime: int = 0
    recipes: list[RecipeTransferDto] = Field(default_factory=list)
    collections: list[CollectionTransferDto] = Field(default_factory=list)
    memberships: list[MembershipTransferDto] = Field(default_factory=list)
    deletedRecipeUrls: dict[str, int] = Field(default_factory=dict)
    deletedCollectionNames: dict[str, int] = Field(default_factory=dict)


class SyncResponsePayload(BaseModel):
    schemaVersion: int = 1
    serverTime: int
    recipes: list[RecipeTransferDto]
    collections: list[CollectionTransferDto]
    memberships: list[MembershipTransferDto]
    deletedRecipeUrls: dict[str, int]
    deletedCollectionNames: dict[str, int]


def _now_ms() -> int:
    return int(time.time() * 1000)


class SyncDatabase:
    def __init__(self, db_path: Path):
        self.db_path = db_path
        self.db_path.parent.mkdir(parents=True, exist_ok=True)
        self._init_schema()

    @contextmanager
    def _connect(self) -> Iterator[sqlite3.Connection]:
        conn = sqlite3.connect(str(self.db_path), timeout=30.0, isolation_level=None)
        conn.row_factory = sqlite3.Row
        try:
            conn.execute("PRAGMA journal_mode=WAL;")
            conn.execute("PRAGMA foreign_keys=ON;")
            yield conn
        finally:
            conn.close()

    def _init_schema(self) -> None:
        with _db_lock, self._connect() as conn:
            conn.executescript(
                """
                CREATE TABLE IF NOT EXISTS recipes (
                    source_url TEXT PRIMARY KEY,
                    payload_json TEXT NOT NULL,
                    updated_at INTEGER NOT NULL
                );
                CREATE TABLE IF NOT EXISTS collections (
                    name_key TEXT PRIMARY KEY,
                    name TEXT NOT NULL,
                    accent_index INTEGER NOT NULL DEFAULT 0,
                    created_at INTEGER NOT NULL,
                    updated_at INTEGER NOT NULL
                );
                CREATE TABLE IF NOT EXISTS memberships (
                    recipe_source_url TEXT NOT NULL,
                    collection_name_key TEXT NOT NULL,
                    PRIMARY KEY (recipe_source_url, collection_name_key),
                    FOREIGN KEY (recipe_source_url) REFERENCES recipes(source_url) ON DELETE CASCADE,
                    FOREIGN KEY (collection_name_key) REFERENCES collections(name_key) ON DELETE CASCADE
                );
                CREATE TABLE IF NOT EXISTS deleted_recipes (
                    source_url TEXT PRIMARY KEY,
                    deleted_at INTEGER NOT NULL
                );
                CREATE TABLE IF NOT EXISTS deleted_collections (
                    name_key TEXT PRIMARY KEY,
                    deleted_at INTEGER NOT NULL
                );
                """
            )

    def counts(self) -> tuple[int, int]:
        with _db_lock, self._connect() as conn:
            recipe_count = conn.execute("SELECT COUNT(*) FROM recipes").fetchone()[0]
            collection_count = conn.execute("SELECT COUNT(*) FROM collections").fetchone()[0]
            return int(recipe_count), int(collection_count)

    def export_snapshot(self) -> dict[str, Any]:
        with _db_lock, self._connect() as conn:
            recipes, collections, memberships, _, _ = self._read_state(conn)
            return {
                "format": "sift-recipes-backup",
                "schemaVersion": 1,
                "exportedAt": _now_ms(),
                "recipes": [r.model_dump() for r in recipes],
                "collections": [c.model_dump() for c in collections],
                "memberships": [m.model_dump() for m in memberships],
            }

    def sync(self, req: SyncRequestPayload) -> SyncResponsePayload:
        with _db_lock, self._connect() as conn:
            conn.execute("BEGIN IMMEDIATE;")
            try:
                now = _now_ms()

                # Load existing tombstones
                del_recipes: dict[str, int] = {
                    row["source_url"]: int(row["deleted_at"])
                    for row in conn.execute("SELECT source_url, deleted_at FROM deleted_recipes")
                }
                del_collections: dict[str, int] = {
                    row["name_key"]: int(row["deleted_at"])
                    for row in conn.execute("SELECT name_key, deleted_at FROM deleted_collections")
                }

                # 1. Merge incoming tombstones
                for raw_url, ts in req.deletedRecipeUrls.items():
                    url = raw_url.strip()
                    if not url:
                        continue
                    del_recipes[url] = max(del_recipes.get(url, 0), int(ts))
                    conn.execute(
                        "INSERT INTO deleted_recipes(source_url, deleted_at) VALUES (?, ?) "
                        "ON CONFLICT(source_url) DO UPDATE SET deleted_at = MAX(deleted_at, excluded.deleted_at)",
                        (url, del_recipes[url]),
                    )
                    existing = conn.execute(
                        "SELECT updated_at FROM recipes WHERE source_url = ?",
                        (url,),
                    ).fetchone()
                    if existing is not None and del_recipes[url] >= int(existing["updated_at"]):
                        conn.execute("DELETE FROM recipes WHERE source_url = ?", (url,))

                for raw_name, ts in req.deletedCollectionNames.items():
                    key = raw_name.strip().lower()
                    if not key:
                        continue
                    del_collections[key] = max(del_collections.get(key, 0), int(ts))
                    conn.execute(
                        "INSERT INTO deleted_collections(name_key, deleted_at) VALUES (?, ?) "
                        "ON CONFLICT(name_key) DO UPDATE SET deleted_at = MAX(deleted_at, excluded.deleted_at)",
                        (key, del_collections[key]),
                    )
                    existing = conn.execute(
                        "SELECT updated_at FROM collections WHERE name_key = ?",
                        (key,),
                    ).fetchone()
                    if existing is not None and del_collections[key] >= int(existing["updated_at"]):
                        conn.execute("DELETE FROM collections WHERE name_key = ?", (key,))

                # 2. Merge incoming collections (Last-Write-Wins by updatedAt)
                for col in req.collections:
                    name = col.name.strip()
                    if not name:
                        continue
                    key = name.lower()
                    updated_at = col.updatedAt or col.createdAt or now
                    created_at = col.createdAt or updated_at

                    tombstone_ts = del_collections.get(key, 0)
                    if tombstone_ts >= updated_at:
                        continue
                    if tombstone_ts > 0 and updated_at > tombstone_ts:
                        conn.execute("DELETE FROM deleted_collections WHERE name_key = ?", (key,))
                        del_collections.pop(key, None)

                    existing = conn.execute(
                        "SELECT updated_at FROM collections WHERE name_key = ?",
                        (key,),
                    ).fetchone()
                    if existing is None or updated_at >= int(existing["updated_at"]):
                        conn.execute(
                            """
                            INSERT INTO collections(name_key, name, accent_index, created_at, updated_at)
                            VALUES (?, ?, ?, ?, ?)
                            ON CONFLICT(name_key) DO UPDATE SET
                                name = excluded.name,
                                accent_index = excluded.accent_index,
                                created_at = MIN(collections.created_at, excluded.created_at),
                                updated_at = excluded.updated_at
                            """,
                            (key, name, col.accentIndex, created_at, updated_at),
                        )

                # 3. Merge incoming recipes (Last-Write-Wins by updatedAt)
                client_winning_urls: set[str] = set()
                for recipe in req.recipes:
                    url = recipe.sourceUrl.strip()
                    title = recipe.title.strip()
                    if not url or not title:
                        continue
                    updated_at = recipe.updatedAt or recipe.savedAt or now
                    saved_at = recipe.savedAt or updated_at
                    normalized = recipe.model_copy(
                        update={
                            "sourceUrl": url,
                            "title": title,
                            "savedAt": saved_at,
                            "updatedAt": updated_at,
                        }
                    )

                    tombstone_ts = del_recipes.get(url, 0)
                    if tombstone_ts >= updated_at:
                        continue
                    if tombstone_ts > 0 and updated_at > tombstone_ts:
                        conn.execute("DELETE FROM deleted_recipes WHERE source_url = ?", (url,))
                        del_recipes.pop(url, None)

                    existing = conn.execute(
                        "SELECT updated_at FROM recipes WHERE source_url = ?",
                        (url,),
                    ).fetchone()
                    if existing is None or updated_at >= int(existing["updated_at"]):
                        conn.execute(
                            """
                            INSERT INTO recipes(source_url, payload_json, updated_at)
                            VALUES (?, ?, ?)
                            ON CONFLICT(source_url) DO UPDATE SET
                                payload_json = excluded.payload_json,
                                updated_at = excluded.updated_at
                            """,
                            (url, normalized.model_dump_json(), updated_at),
                        )
                        client_winning_urls.add(url)

                # 4. Reconcile memberships for recipes whose state came from (or tied with) this client
                incoming_memberships_by_url: dict[str, set[str]] = {}
                for m in req.memberships:
                    r_url = m.recipeSourceUrl.strip()
                    c_key = m.collectionName.strip().lower()
                    if r_url and c_key:
                        incoming_memberships_by_url.setdefault(r_url, set()).add(c_key)

                valid_collection_keys = {
                    row["name_key"] for row in conn.execute("SELECT name_key FROM collections")
                }

                for url in client_winning_urls:
                    conn.execute("DELETE FROM memberships WHERE recipe_source_url = ?", (url,))
                    for c_key in incoming_memberships_by_url.get(url, set()):
                        if c_key in valid_collection_keys:
                            conn.execute(
                                "INSERT OR IGNORE INTO memberships(recipe_source_url, collection_name_key) VALUES (?, ?)",
                                (url, c_key),
                            )

                recipes, collections, memberships, final_del_recipes, final_del_cols = self._read_state(conn)
                conn.execute("COMMIT;")
                return SyncResponsePayload(
                    schemaVersion=1,
                    serverTime=now,
                    recipes=recipes,
                    collections=collections,
                    memberships=memberships,
                    deletedRecipeUrls=final_del_recipes,
                    deletedCollectionNames=final_del_cols,
                )
            except Exception:
                conn.execute("ROLLBACK;")
                raise

    def _read_state(
        self, conn: sqlite3.Connection
    ) -> tuple[
        list[RecipeTransferDto],
        list[CollectionTransferDto],
        list[MembershipTransferDto],
        dict[str, int],
        dict[str, int],
    ]:
        recipes = [
            RecipeTransferDto.model_validate_json(row["payload_json"])
            for row in conn.execute("SELECT payload_json FROM recipes ORDER BY updated_at DESC")
        ]
        collection_rows = list(
            conn.execute(
                "SELECT name_key, name, accent_index, created_at, updated_at FROM collections ORDER BY LOWER(name) ASC"
            )
        )
        name_by_key = {row["name_key"]: row["name"] for row in collection_rows}
        collections = [
            CollectionTransferDto(
                name=row["name"],
                accentIndex=int(row["accent_index"]),
                createdAt=int(row["created_at"]),
                updatedAt=int(row["updated_at"]),
            )
            for row in collection_rows
        ]
        memberships = [
            MembershipTransferDto(
                recipeSourceUrl=row["recipe_source_url"],
                collectionName=name_by_key[row["collection_name_key"]],
            )
            for row in conn.execute(
                "SELECT recipe_source_url, collection_name_key FROM memberships"
            )
            if row["collection_name_key"] in name_by_key
        ]
        del_recipes = {
            row["source_url"]: int(row["deleted_at"])
            for row in conn.execute("SELECT source_url, deleted_at FROM deleted_recipes")
        }
        del_cols = {
            row["name_key"]: int(row["deleted_at"])
            for row in conn.execute("SELECT name_key, deleted_at FROM deleted_collections")
        }
        return recipes, collections, memberships, del_recipes, del_cols


def create_app(db_path: Path = DB_PATH) -> FastAPI:
    db = SyncDatabase(db_path)
    app = FastAPI(
        title="Sift LAN Sync Server",
        version=APP_VERSION,
        description="Local-network recipe & collection sync backend for the Sift Android app.",
    )
    app.add_middleware(
        CORSMiddleware,
        allow_origins=["*"],
        allow_methods=["*"],
        allow_headers=["*"],
    )

    @app.get("/", response_class=HTMLResponse)
    def index() -> str:
        recipe_count, collection_count = db.counts()
        return f"""<!doctype html>
<html lang="en">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1" />
  <title>Sift LAN Sync</title>
  <style>
    body {{ font-family: Georgia, serif; background: #faf7f2; color: #1f1a17; max-width: 560px; margin: 48px auto; padding: 0 20px; line-height: 1.5; }}
    .card {{ background: #fff; border: 1px solid #e5dbcd; border-radius: 14px; padding: 24px; }}
    h1 {{ margin-top: 0; font-size: 28px; }}
    .meta {{ font-family: system-ui, sans-serif; color: #5d5148; font-size: 14px; }}
    a {{ color: #b8422a; font-family: system-ui, sans-serif; font-weight: 600; text-decoration: none; }}
    code {{ background: #f3ece2; padding: 2px 6px; border-radius: 6px; font-size: 13px; }}
  </style>
</head>
<body>
  <div class="card">
    <h1>Sift LAN Sync</h1>
    <p class="meta">Status: <strong>Online</strong> &middot; {recipe_count} recipes &middot; {collection_count} collections</p>
    <p class="meta">Enter this server's URL in the Sift Android app under <strong>Settings &rarr; LAN Sync Server</strong>.</p>
    <p><a href="/api/v1/export">Download JSON Backup</a> &nbsp;&middot;&nbsp; <a href="/api/v1/health">Health JSON</a> &nbsp;&middot;&nbsp; <a href="/docs">API Docs</a></p>
  </div>
</body>
</html>"""

    @app.get("/api/v1/health")
    def health() -> dict[str, Any]:
        recipe_count, collection_count = db.counts()
        return {
            "status": "ok",
            "service": "sift-sync",
            "version": APP_VERSION,
            "recipeCount": recipe_count,
            "collectionCount": collection_count,
        }

    @app.get("/api/v1/export")
    def export_backup() -> JSONResponse:
        snapshot = db.export_snapshot()
        return JSONResponse(
            content=snapshot,
            headers={"Content-Disposition": 'attachment; filename="sift-recipes-backup.json"'},
        )

    @app.post("/api/v1/sync", response_model=SyncResponsePayload)
    def sync(payload: SyncRequestPayload) -> SyncResponsePayload:
        return db.sync(payload)

    return app


app = create_app()
