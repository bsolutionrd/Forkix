#!/usr/bin/env python3
"""Bootstrap catalog-pipeline/sources.json from the curated FORKIX overlay.

The overlay (app/src/main/assets/forkix_overlay.json) is the editorial layer of the
store: names, summaries, categories, savings keys, trust tiers. This script turns it
into an explicit list of *upstream release sources* that build_catalog.py can poll.

Run once, then edit sources.json by hand as the catalog grows:

    python3 catalog-pipeline/bootstrap_sources.py
"""

from __future__ import annotations

import json
import os
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
OVERLAY = ROOT / "app/src/main/assets/forkix_overlay.json"
OUT = Path(__file__).resolve().parent / "sources.json"

MORPHE_BUILDS_REPO = "X-Abhishek-X/Morphe-Automated-Build-Scripts"

# Shared community build repos publish one "latest" release, so each app needs a
# keyword that uniquely identifies its APK.
ASSET_KEYWORDS = {
    "youtube-revanced": "youtube-universal",
    "yt-music-revanced": "youtube-music-",
    "niagara-revanced": "niagara-",
    "instagram-piko": "instagram-",
}

DEFAULT_CATEGORY = "utility"


def infer_source(app: dict) -> dict | None:
    repo = (app.get("fallbackRepo") or "").strip()
    url = (app.get("fallbackUrl") or "").strip()
    package = (app.get("packageName") or "").strip()
    app_id = app.get("appId") or ""

    if url and url.lower().split("?")[0].endswith(".apk"):
        if "f-droid.org" in url and package:
            # The F-Droid API gives us the real version and canonical URL.
            return {"kind": "fdroid", "package": package}
        return {"kind": "direct", "direct_url": url}

    if repo:
        lower = repo.lower()
        if lower == MORPHE_BUILDS_REPO:
            kind = "github"
        elif "codeberg.org" in url.lower():
            kind = "codeberg"
        elif url.lower().startswith("https://gitlab.com/"):
            kind = "gitlab"
        else:
            kind = "github"
        return {
            "kind": kind,
            "repo": repo,
            "asset_keyword": ASSET_KEYWORDS.get(app_id, ""),
        }

    if package:
        # No repository known: F-Droid is the only host we can resolve by package name.
        return {"kind": "fdroid", "package": package}

    return None


def main() -> int:
    if not OVERLAY.exists():
        print(f"overlay not found: {OVERLAY}", file=sys.stderr)
        return 1

    overlay = json.loads(OVERLAY.read_text())
    apps, skipped = [], []
    for app in overlay:
        source = infer_source(app)
        if source is None:
            skipped.append(app.get("appId", "?"))
            continue
        apps.append(
            {
                "id": app["appId"],
                "name": app.get("fallbackName") or app["appId"],
                "package": app.get("packageName") or "",
                "category": app.get("storeCategory") or DEFAULT_CATEGORY,
                "author": app.get("fallbackAuthor") or "",
                "icon": app.get("fallbackIconUrl") or "",
                "summary": app.get("fallbackSummary") or "",
                "license": app.get("license") or "",
                "trust": app.get("trustTier") or "VERIFIED_SOURCE",
                "source": source,
            }
        )

    document = {
        "schema": 1,
        "catalog": {
            "name": os.environ.get("FORKIX_CATALOG_NAME", "Catálogo FORKIX"),
            "homepage": f"https://github.com/{os.environ.get('FORKIX_REPO', 'bsolutionrd/Forkix')}",
            "data_branch": "data",
        },
        "patch_tracking": [
            {"name": "morphe-patches", "kind": "github", "repo": "MorpheApp/morphe-patches"},
            {"name": "morphe-manager", "kind": "github", "repo": "MorpheApp/morphe-manager"},
            {"name": "morphe-patcher", "kind": "github", "repo": "MorpheApp/morphe-patcher"},
        ],
        "apps": sorted(apps, key=lambda a: a["id"]),
    }
    OUT.write_text(json.dumps(document, indent=2) + "\n")
    print(f"wrote {OUT.relative_to(ROOT)} with {len(apps)} apps ({len(skipped)} skipped)")
    if skipped:
        print("skipped:", ", ".join(skipped))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
