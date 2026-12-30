#!/usr/bin/env python3
"""Cuenta las descargas totales de FORKIX desde la primera versión.

Suma download_count de todos los assets APK de todas las releases
publicadas del repositorio, sin filtrar por versión.
"""

from __future__ import annotations

import argparse
import json
import os
import sys
import urllib.error
import urllib.request
from typing import Any

REPO = "bsolutionrd/Forkix"
LABEL = "Descargas totales"
COLOR = "00E599"


def is_apk_asset(asset: dict[str, Any]) -> bool:
    name = str(asset.get("name") or "").strip().lower()
    return name.endswith(".apk")


def release_download_count(release: dict[str, Any]) -> int:
    total = 0
    for asset in release.get("assets") or []:
        if is_apk_asset(asset):
            total += int(asset.get("download_count") or 0)
    return total


def count_total_downloads(releases: list[dict[str, Any]]) -> int:
    total = 0
    for release in releases:
        if release.get("draft"):
            continue
        total += release_download_count(release)
    return total


def shields_payload(count: int) -> dict[str, Any]:
    return {
        "schemaVersion": 1,
        "label": LABEL,
        "message": str(count),
        "color": COLOR,
    }


def fetch_releases(repo: str, token: str | None) -> list[dict[str, Any]]:
    releases: list[dict[str, Any]] = []
    page = 1
    while True:
        url = f"https://api.github.com/repos/{repo}/releases?per_page=100&page={page}"
        headers = {
            "Accept": "application/vnd.github+json",
            "User-Agent": "forkix-download-count",
            "X-GitHub-Api-Version": "2022-11-28",
        }
        if token:
            headers["Authorization"] = f"Bearer {token}"
        request = urllib.request.Request(url, headers=headers)
        try:
            with urllib.request.urlopen(request, timeout=30) as response:
                chunk = json.load(response)
        except urllib.error.HTTPError as error:
            raise SystemExit(f"No se pudieron leer los releases: HTTP {error.code}") from error
        if not chunk:
            break
        releases.extend(chunk)
        if len(chunk) < 100:
            break
        page += 1
    return releases


def main() -> int:
    parser = argparse.ArgumentParser(description="Cuenta las descargas totales de APK de FORKIX")
    parser.add_argument("--repo", default=REPO)
    parser.add_argument("--out", default="web/downloads.json")
    parser.add_argument("--releases-json", help="Archivo local de releases para pruebas")
    args = parser.parse_args()

    if args.releases_json:
        with open(args.releases_json, encoding="utf-8") as handle:
            releases = json.load(handle)
    else:
        token = os.environ.get("GITHUB_TOKEN") or os.environ.get("GH_TOKEN")
        releases = fetch_releases(args.repo, token)

    count = count_total_downloads(releases)
    payload = shields_payload(count)
    out_dir = os.path.dirname(args.out)
    if out_dir:
        os.makedirs(out_dir, exist_ok=True)
    with open(args.out, "w", encoding="utf-8") as handle:
        json.dump(payload, handle, ensure_ascii=False, indent=2)
        handle.write("\n")
    print(f"{LABEL}: {count}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
