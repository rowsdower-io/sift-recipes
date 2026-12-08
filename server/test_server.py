from pathlib import Path

from fastapi.testclient import TestClient

from app import create_app


def _sample_recipe(url: str, title: str, updated_at: int, notes: str = "") -> dict:
    return {
        "sourceUrl": url,
        "sourceDomain": "example.com",
        "title": title,
        "description": "Clean recipe",
        "ingredients": ["1 cup water", "1 tsp salt"],
        "instructionSections": [{"title": None, "steps": ["Mix and serve."]}],
        "notes": notes,
        "savedAt": 1000,
        "updatedAt": updated_at,
    }


def test_health_and_two_device_sync_convergence(tmp_path: Path) -> None:
    client = TestClient(create_app(tmp_path / "sync.db"))

    # Empty health check
    r = client.get("/api/v1/health")
    assert r.status_code == 200
    assert r.json()["service"] == "sift-sync"
    assert r.json()["recipeCount"] == 0

    # Device A pushes Recipe 1 + "Weeknight Dinners"
    sync_a = client.post(
        "/api/v1/sync",
        json={
            "schemaVersion": 1,
            "clientTime": 2000,
            "recipes": [
                _sample_recipe(
                    "https://www.gohealthyeverafter.com/easy-healthy-sesame-chicken-stir-fry/",
                    "Sesame Chicken Stir-Fry",
                    updated_at=2000,
                    notes="Use extra sesame seeds",
                )
            ],
            "collections": [
                {"name": "Weeknight Dinners", "accentIndex": 0, "createdAt": 1500, "updatedAt": 2000}
            ],
            "memberships": [
                {
                    "recipeSourceUrl": "https://www.gohealthyeverafter.com/easy-healthy-sesame-chicken-stir-fry/",
                    "collectionName": "Weeknight Dinners",
                }
            ],
        },
    )
    assert sync_a.status_code == 200
    body_a = sync_a.json()
    assert len(body_a["recipes"]) == 1
    assert len(body_a["collections"]) == 1
    assert len(body_a["memberships"]) == 1

    # Device B pushes Recipe 2 + "Cocktails" and receives Device A's data too
    sync_b = client.post(
        "/api/v1/sync",
        json={
            "schemaVersion": 1,
            "clientTime": 3000,
            "recipes": [
                _sample_recipe(
                    "https://www.acouplecooks.com/apple-cider-margarita/",
                    "Apple Cider Margarita",
                    updated_at=3000,
                )
            ],
            "collections": [
                {"name": "Cocktails", "accentIndex": 2, "createdAt": 2500, "updatedAt": 3000}
            ],
            "memberships": [
                {
                    "recipeSourceUrl": "https://www.acouplecooks.com/apple-cider-margarita/",
                    "collectionName": "Cocktails",
                }
            ],
        },
    )
    assert sync_b.status_code == 200
    body_b = sync_b.json()
    assert {x["title"] for x in body_b["recipes"]} == {
        "Sesame Chicken Stir-Fry",
        "Apple Cider Margarita",
    }
    assert {c["name"] for c in body_b["collections"]} == {"Weeknight Dinners", "Cocktails"}
    assert len(body_b["memberships"]) == 2

    # Export backup endpoint returns portable JSON compatible with Sift import
    export_resp = client.get("/api/v1/export")
    assert export_resp.status_code == 200
    export_json = export_resp.json()
    assert export_json["format"] == "sift-recipes-backup"
    assert len(export_json["recipes"]) == 2
    assert len(export_json["collections"]) == 2


def test_deletion_tombstone_and_readd_override(tmp_path: Path) -> None:
    client = TestClient(create_app(tmp_path / "sync.db"))
    url = "https://www.acouplecooks.com/apple-cider-margarita/"

    # Add at t=1000
    client.post(
        "/api/v1/sync",
        json={
            "recipes": [_sample_recipe(url, "Apple Cider Margarita", updated_at=1000)],
        },
    )

    # Delete at t=2000
    resp_del = client.post(
        "/api/v1/sync",
        json={
            "deletedRecipeUrls": {url: 2000},
        },
    )
    assert resp_del.status_code == 200
    assert resp_del.json()["recipes"] == []
    assert resp_del.json()["deletedRecipeUrls"][url] == 2000

    # Stale device sending old t=1000 copy must NOT resurrect deleted recipe
    resp_stale = client.post(
        "/api/v1/sync",
        json={
            "recipes": [_sample_recipe(url, "Apple Cider Margarita", updated_at=1000)],
        },
    )
    assert resp_stale.json()["recipes"] == []

    # Re-adding recipe with newer timestamp t=3000 clears tombstone cleanly
    resp_readd = client.post(
        "/api/v1/sync",
        json={
            "recipes": [_sample_recipe(url, "Apple Cider Margarita", updated_at=3000)],
        },
    )
    assert len(resp_readd.json()["recipes"]) == 1
    assert url not in resp_readd.json()["deletedRecipeUrls"]
