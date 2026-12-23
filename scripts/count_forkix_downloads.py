#!/usr/bin/env python3
"""Cuenta descargas de FORKIX desde v1.0.14 en adelante.

GitHub no permite poner download_count en cero. Las descargas anteriores
a v1.0.14 fueron pruebas internas, así que el contador público suma solo
los assets de releases con tag >= v1.0.14.
"""

from __future__ import annotations

import argparse
import json
import os
import sys
import urllib.error
import urllib.request
from typing import Any

BASELINE_TAG = "v1.0.14"
REPO = "bsolutionrd/Forkix"
LABEL = "Descargas desde v1.0.14"
COLOR = "00E599"


def parse_version(tag: str) -> tuple[int, int, int] | None:
    raw = tag.strip()
    if raw.lower().startswith("v"):
        raw = raw[1:]
    parts = raw.split(".")
    if len(parts) < 2:
        return None
    numbers: list[int] = []
    for part in parts[:3]:
        digits = ""
        for char in part:
            if char.isdigit():
                digits += char
            else:
                break
        if not digits:
            return None
        numbers.append(int(digits))
    while len(numbers) < 3:
        numbers.append(0)
    return numbers[0], numbers[1], numbers[2]


def is_counted_release(tag: str, baseline: str = BASELINE_TAG) -> bool:
    current = parse_version(tag)
    minimum = parse_version(baseline)
    if current is None or minimum is None:
        return False
    return current >= minimum


def release_download_count(release: dict[str, Any]) -> int:
    total = 0
    for asset in release.get("assets") or []:
        total += int(asset.get("download_count") or 0)
    return total


def count_downloads_since(
    releases: list[dict[str, Any]],
    baseline: str = BASELINE_TAG,
) -> int:
    total = 0
    for release in releases:
        if release.get("draft"):
            continue
        tag = str(release.get("tag_name") or "")
        if is_counted_release(tag, baseline):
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
    parser = argparse.ArgumentParser(description="Cuenta descargas de FORKIX desde v1.0.14")
    parser.add_argument("--repo", default=REPO)
    parser.add_argument("--baseline", default=BASELINE_TAG)
    parser.add_argument("--out", default="web/downloads.json")
    parser.add_argument("--releases-json", help="Archivo local de releases para pruebas")
    args = parser.parse_args()

    if args.releases_json:
        with open(args.releases_json, encoding="utf-8") as handle:
            releases = json.load(handle)
    else:
        token = os.environ.get("GITHUB_TOKEN") or os.environ.get("GH_TOKEN")
        releases = fetch_releases(args.repo, token)

    count = count_downloads_since(releases, args.baseline)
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
