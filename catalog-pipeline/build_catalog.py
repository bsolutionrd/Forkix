#!/usr/bin/env python3
"""Build an owned FORKIX catalog feed from upstream release sources.

Reads `catalog-pipeline/sources.json`, resolves the latest APK release from each upstream
host, and writes FORKIX HS1 catalog partitions:

    apps.json                 flat JSON catalog
    index.json                shard metadata
    catalog/<pp>.hs1          gzip-compressed HS1 catalog partitions
    versions/<pp>.json        id -> latest version partitions
    releases/<aa>/<bb>.json   per-repo release buckets
    detail/<aa>/<bb>.json     descriptions / screenshots / sites
    catalog-manifest.json     generation metadata

Usage:
    GITHUB_TOKEN=... python3 catalog-pipeline/build_catalog.py --out dist
    python3 catalog-pipeline/build_catalog.py --self-test
"""

from __future__ import annotations

import argparse
from concurrent.futures import ThreadPoolExecutor
import gzip
import hashlib
import json
import os
import re
import shutil
import sys
import threading
import time
import urllib.error
import urllib.request
from datetime import datetime, timezone
from pathlib import Path

from apk_package import (
    build_minimal_apk,
    packages_match,
    read_package_from_apk_bytes,
    read_package_from_apk_url,
)

ROOT = Path(__file__).resolve().parent.parent
PIPELINE = Path(__file__).resolve().parent

MAGIC = b"HS1\n"
SCHEMA = 1
FORMAT = "HS1"
COLUMNS = [
    "id", "name", "icon", "category", "author",
    "packageName", "repo", "version", "size", "platform",
    "downloadUrl", "releaseKeyword",
]
PLATFORMS = ["Android", "Windows", "Linux", "iOS", "Web"]
REPO = os.environ.get("FORKIX_REPO") or "bsolutionrd/Forkix"
MORPHE_PRIMARY_REPO = "X-Abhishek-X/Morphe-Automated-Build-Scripts"
MORPHE_MANAGER_REPO = "MorpheApp/morphe-manager"
SECONDARY_MORPHE_MIRRORS = [
    "krvstek/uni-apks",
    "nullcpy/rvb",
    "byehi98/revanced-builder",
    "monsivamon/morpheapp-apk",
]
MORPHE_PRERELEASE_REPOS = {
    MORPHE_MANAGER_REPO.lower(),
    "morpheapp/morphe-patches",
    "morpheapp/microg-re",
    "morpheapp/morphe-microg",
    MORPHE_PRIMARY_REPO.lower(),
    *(repo.lower() for repo in SECONDARY_MORPHE_MIRRORS),
}
USER_AGENT = f"forkix-catalog/1.0 (+https://github.com/{REPO})"
ABI_SCORE = [
    ("universal", 50),
    ("arm64-v8a", 40),
    ("armeabi-v7a", 30),
    ("x86_64", 20),
    ("x86", 10),
]
REJECT_TOKENS = (".idsig", ".sha256", ".sig", ".asc", ".zip", ".ipa", "sha256sums", "debug")


# ---------------------------------------------------------------------------
# Hashing / HS1 encoding
# ---------------------------------------------------------------------------

def sha256_hex(text: str) -> str:
    return hashlib.sha256(text.encode("utf-8")).hexdigest()


def part_of(key: str, part_bytes: int = 1) -> str:
    width = max(2, min(64, part_bytes * 2))
    return sha256_hex(key)[:width]


def shard_of(key: str) -> tuple[str, str]:
    digest = sha256_hex(key)
    return digest[:2], digest[2:4]


def encode_catalog(apps: list[dict]) -> bytes:
    records = [
        {
            "id": app["id"],
            "name": app["name"],
            "icon": app["icon"],
            "category": app["category"],
            "author": app["author"],
            "packageName": app["package"],
            "repo": app["repo"],
            "version": app["version"],
            "size": app["size"],
            "platform": app["platform"],
            "downloadUrl": app["downloadUrl"],
            "releaseKeyword": app["releaseKeyword"],
        }
        for app in apps
    ]
    payload = json.dumps(records, ensure_ascii=False, separators=(",", ":")).encode("utf-8")
    return MAGIC + gzip.compress(payload, compresslevel=9)


def encode_versions(pairs: list[tuple[str, str]]) -> bytes:
    mapping = {app_id: version for app_id, version in pairs}
    return json.dumps(mapping, ensure_ascii=False, separators=(",", ":")).encode("utf-8")


# ---------------------------------------------------------------------------
# Decoder used by --self-test (matches CatalogDataPlane.kt)
# ---------------------------------------------------------------------------

def decode_catalog(blob: bytes) -> list[dict]:
    if blob.startswith(MAGIC):
        raw = gzip.decompress(blob[len(MAGIC):]).decode("utf-8")
    else:
        raw = blob.decode("utf-8")
    return json.loads(raw)


# ---------------------------------------------------------------------------
# Network
# ---------------------------------------------------------------------------

class Fetcher:
    def __init__(self, token: str | None, cache_dir: Path | None, ttl: int):
        self.token = token
        self.cache_dir = cache_dir
        self.ttl = ttl
        self.warnings: list[str] = []
        self._lock = threading.Lock()
        self._key_locks: dict[str, threading.Lock] = {}

    def _lock_for(self, key: str) -> threading.Lock:
        with self._lock:
            lock = self._key_locks.get(key)
            if lock is None:
                lock = threading.Lock()
                self._key_locks[key] = lock
            return lock

    def _cache_path(self, key: str) -> Path | None:
        if not self.cache_dir:
            return None
        safe = re.sub(r"[^a-zA-Z0-9._-]", "_", key)
        return self.cache_dir / f"{safe}.json"

    def json(self, url: str, cache_key: str) -> object:
        with self._lock_for(cache_key):
            path = self._cache_path(cache_key)
            cached = None
            if path and path.exists():
                try:
                    cached = json.loads(path.read_text())
                except Exception:
                    cached = None
                if cached is not None and time.time() - path.stat().st_mtime < self.ttl:
                    return cached

            headers = {"User-Agent": USER_AGENT, "Accept": "application/json"}
            if self.token and "api.github.com" in url:
                headers["Authorization"] = f"Bearer {self.token}"
            request = urllib.request.Request(url, headers=headers)
            try:
                with urllib.request.urlopen(request, timeout=30) as response:
                    payload = json.loads(response.read())
                if path:
                    path.parent.mkdir(parents=True, exist_ok=True)
                    path.write_text(json.dumps(payload))
                return payload
            except Exception as exc:  # noqa: BLE001 - network flakiness is expected
                with self._lock:
                    self.warnings.append(f"{url}: {exc}")
                    if cached is not None:
                        self.warnings.append(f"{url}: using stale cache")
                        return cached
                raise

    def content_length(self, url: str) -> int:
        """Return Content-Length in bytes, preferring HEAD and falling back to GET."""
        headers = {"User-Agent": USER_AGENT, "Accept": "*/*"}

        def _length_from(method: str) -> int:
            request = urllib.request.Request(url, headers=headers, method=method)
            with urllib.request.urlopen(request, timeout=30) as response:
                raw = response.headers.get("Content-Length") or ""
                try:
                    size = int(raw)
                except ValueError:
                    size = 0
                if method == "GET":
                    # Drain a tiny prefix so the connection can close cleanly without saving the APK.
                    response.read(64)
                return size if size > 0 else 0

        try:
            size = _length_from("HEAD")
            if size > 0:
                return size
        except Exception as exc:  # noqa: BLE001
            with self._lock:
                self.warnings.append(f"HEAD {url}: {exc}")
        try:
            size = _length_from("GET")
            if size > 0:
                return size
        except Exception as exc:  # noqa: BLE001
            with self._lock:
                self.warnings.append(f"GET {url}: {exc}")
        return 0


def _strip_morphe_noise(name: str) -> str:
    cleaned = name.lower()
    previous = None
    while previous != cleaned:
        previous = cleaned
        cleaned = re.sub(r"(?:^|[-_.])(?:experimental|dev)(?=[-_.]|$)", "", cleaned)
        cleaned = re.sub(r"[-_.]{2,}", "-", cleaned).strip("-_.")
    return cleaned


def _morphe_keyword_aliases(keyword: str) -> list[str]:
    kw = keyword.lower().strip()
    aliases = [kw]
    stem = kw.rstrip("-_")
    if "morphe" not in stem:
        return aliases
    app = stem
    if app.endswith("-morphe"):
        app = app[: -len("-morphe")]
    elif app.endswith("morphe"):
        app = app[: -len("morphe")].rstrip("-_")
    if not app:
        return aliases
    aliases.extend(
        [
            f"{app}-morphe",
            f"{app}-experimental-morphe",
            f"{app}-morphe-experimental",
            f"{app}-morphe-dev",
            f"{app}_morphe",
        ]
    )
    if app == "youtube":
        aliases.extend(["youtube-morphe-dev-morphe", "youtube-experimental-morphe"])
    if app in {"music", "ytmusic", "youtube-music", "yt-music"}:
        aliases.extend(
            [
                "music-morphe",
                "ytmusic-morphe",
                "youtube-music-morphe",
                "music-experimental-morphe",
                "youtube-music-morphe-experimental",
            ]
        )
    # Preserve order while dropping duplicates.
    seen: set[str] = set()
    unique: list[str] = []
    for alias in aliases:
        if alias and alias not in seen:
            seen.add(alias)
            unique.append(alias)
    return unique


def _keyword_matches(asset_name: str, keyword: str) -> bool:
    low = asset_name.lower()
    kw = keyword.lower().strip()
    if kw in ("", "apk", ".apk"):
        return True
    if "lite" not in kw and re.search(r"(?:^|[-_.])lite(?:[-_.]|$)", low):
        return False
    youtube_keyword = kw.rstrip("-_").startswith("youtube") and "music" not in kw
    if youtube_keyword and ("music" in low or "ytmusic" in low):
        return False
    candidates = [low, _strip_morphe_noise(low)]
    aliases = _morphe_keyword_aliases(kw)
    for candidate in candidates:
        if any(candidate.startswith(alias) or alias in candidate for alias in aliases if alias):
            if (kw.rstrip("-_") in {"music-morphe", "music"} or kw.startswith("music-")) and "amazon" in candidate:
                continue
            if kw.rstrip("-_").startswith("youtube") and "music" not in kw and ("music" in candidate or "ytmusic" in candidate):
                continue
            return True
    if low.startswith(kw):
        return True
    stem = kw.rstrip("-_")
    norm_kw = re.sub(r"[^a-z0-9]", "", stem)
    if len(norm_kw) >= 4:
        norm_low = re.sub(r"[^a-z0-9]", "", low)
        if "lite" not in norm_kw and f"{norm_kw}lite" in norm_low:
            return False
        return kw in low or norm_kw in norm_low
    if stem:
        return bool(re.search(rf"(?:^|[-_.]){re.escape(stem)}(?:[-_.]|$)", low))
    return kw in low


def extract_asset_version(asset_name: str) -> str:
    stem = re.sub(r"\.apk$", "", asset_name or "", flags=re.IGNORECASE)
    match = re.search(
        r"[vV](\d+(?:\.\d+)+(?:-(?:dev|alpha|beta|rc|prod)(?:\.\d+)*)?)",
        stem,
    )
    if match:
        return match.group(1).rstrip(".-")
    match = re.search(
        r"(\d+\.\d+(?:\.\d+)*(?:-(?:dev|alpha|beta|rc|prod)(?:\.\d+)*)?)",
        stem,
    )
    return match.group(1).rstrip(".-") if match else ""


def parse_version_key(version: str) -> tuple:
    raw = (version or "").strip()
    raw = raw[1:] if raw[:1] in "vV" else raw
    if not raw:
        return ((0,), 0, (0,), raw)
    main, _, pre = raw.partition("-")
    nums = tuple(int(part) for part in re.findall(r"\d+", main)) or (0,)
    if pre:
        pre_nums = tuple(int(part) for part in re.findall(r"\d+", pre)) or (0,)
        return (nums, 0, pre_nums, raw)
    return (nums, 1, (0,), raw)


def version_sort_key(version: str) -> tuple:
    nums, stability, pre_nums, _ = parse_version_key(version)
    padded = nums + (0,) * (4 - len(nums))
    return (padded, stability, pre_nums)


def version_main_key(version: str) -> tuple:
    nums, _, _, _ = parse_version_key(version)
    return nums + (0,) * (4 - len(nums))


def is_ios_release_tag(tag: str) -> bool:
    low = (tag or "").strip().lower()
    return low.startswith("ios-") or low.startswith("ios_") or low == "ios"


def is_android_apk_asset(name: str) -> bool:
    low = (name or "").strip().lower()
    if not low.endswith(".apk"):
        return False
    if any(token in low for token in REJECT_TOKENS):
        return False
    return True


def pick_asset(assets: list[dict], keyword: str) -> dict | None:
    candidates = []
    for asset in assets:
        name = asset.get("name") or ""
        if not is_android_apk_asset(name):
            continue
        candidates.append(asset)
    if not candidates:
        return None
    if keyword:
        kw = keyword.lower()
        hits = [a for a in candidates if _keyword_matches(a.get("name") or "", keyword)]
        if not hits:
            return None
        prefix_hits = [
            a for a in hits
            if (a.get("name") or "").lower().startswith(kw)
            or _strip_morphe_noise(a.get("name") or "").startswith(kw.rstrip("-_"))
        ]
        candidates = prefix_hits or hits

    # F-Droid flavors can ship under a different package name, so use the regular build when both exist.
    non_fdroid = [a for a in candidates if "fdroid" not in (a.get("name") or "").lower()]
    if non_fdroid:
        candidates = non_fdroid

    def score(asset: dict) -> int:
        name = (asset.get("name") or "").lower()
        base = 55
        if "universal" in name:
            base = 60
        else:
            for token, value in ABI_SCORE:
                if token in name:
                    base = value
                    break
        if "-legacy" in name or "_legacy" in name:
            base -= 25
        if "-lite" in name or "_lite" in name:
            base -= 15
        # Catalog cards show the launcher icon, so prefer the icon build.
        # Morphe documents -noicon as the same app with the icon hidden.
        if "noicon" in name:
            base -= 20
        elif re.search(r"(?:^|[-_.])icon(?:[-_.]|$)", name):
            base += 8
        return base

    def rank(asset: dict) -> tuple:
        version = extract_asset_version(asset.get("name") or "")
        return (version_sort_key(version) if version else ((0, 0, 0, 0), 0, (0,)), score(asset))

    return max(candidates, key=rank)


def normalize_version(tag: str, asset_name: str) -> str:
    tag = (tag or "").strip()
    stem = re.sub(r"\.apk$", "", asset_name or "", flags=re.IGNORECASE)
    asset_version = extract_asset_version(asset_name)
    # Prefer the versionName embedded in the APK file name. Community builders
    # (Morphe, Piko, clones) publish numeric or date tags that are not the app version.
    if asset_version and "." in asset_version:
        return asset_version
    if "morphe" in stem.lower() or "piko" in stem.lower() or tag.lower().startswith("morphe-apps") or "morphe" in tag.lower():
        if asset_version:
            return asset_version
        m_date = re.search(r"(\d{4}\.\d{2}\.\d{2})$", stem)
        if m_date:
            return m_date.group(1)
    # Multi-app bundle releases (e.g., morphe-apps-v2026.12.19) carry per-app version in asset_name.
    if tag.lower().startswith("morphe-apps"):
        m_asset = re.search(r"-[vV](\d[\d.]*(?:\.prod\.\d+|-prod\.\d+)?)", stem)
        if m_asset:
            return m_asset.group(1).rstrip(".-")
        m_date = re.search(r"(\d{4}\.\d{2}\.\d{2})$", stem)
        if m_date:
            return m_date.group(1)
    if tag and tag.lower() != "latest":
        # Monorepo tag like "photos-v1.3.72" or "com.akylas.documentscanner/android/github/2.00.3/169"
        if "/" in tag:
            m_slash = re.search(r"/(\d+\.\d+(?:\.\d+)*)(?:/|$)", tag)
            if m_slash:
                return m_slash.group(1)
        m_prefixed = re.match(r"^[a-zA-Z_-]+[vV](\d[\d.]*(?:[-+._][a-zA-Z0-9]+)*)$", tag)
        if m_prefixed:
            return m_prefixed.group(1)
        return tag[1:] if tag[0] in "vV" else tag
    match = re.search(r"[vV](\d[\d.]*)", stem)
    return match.group(1).rstrip(".-") if match else "Latest"


def human_size(size: int) -> str:
    if not size or size <= 0:
        return "Varies"
    if size >= 1024 * 1024:
        return f"{size / (1024 * 1024):.1f} MB"
    return f"{max(1, size // 1024)} KB"


def repo_url(kind: str, repo: str, package: str, official_site: str = "") -> str:
    site = (official_site or "").strip()
    if site:
        return site
    if kind == "github":
        return f"https://github.com/{repo}" if repo else ""
    if kind == "gitlab":
        return f"https://gitlab.com/{repo}" if repo else ""
    if kind == "codeberg":
        return f"https://codeberg.org/{repo}" if repo else ""
    # Direct APK hosts are not F-Droid packages; leave the site empty unless official_site is set.
    if kind == "direct":
        return ""
    if package:
        return f"https://f-droid.org/packages/{package}"
    return ""


# ---------------------------------------------------------------------------
# Resolution
# ---------------------------------------------------------------------------

class Resolver:
    def __init__(self, fetcher: Fetcher):
        self.fetcher = fetcher
        self._memo: dict[tuple[str, str], tuple[str, list[dict]]] = {}
        self._lock = threading.Lock()

    def releases(self, kind: str, repo: str) -> tuple[str, list[dict]]:
        key = (kind, repo.lower())
        with self._lock:
            if key in self._memo:
                return self._memo[key]
        if kind == "github":
            data = self.fetcher.json(
                f"https://api.github.com/repos/{repo}/releases/latest",
                f"github-{repo}",
            )
            tag = data.get("tag_name") or "latest"
            assets = [
                {
                    "name": a.get("name", ""),
                    "size": int(a.get("size") or 0),
                    "url": a.get("browser_download_url", ""),
                }
                for a in data.get("assets") or []
            ]
            # GitHub /releases/latest can point at an iPhone build. Keep scanning
            # Android tags instead of treating the IPA release as the catalog source.
            if is_ios_release_tag(tag) or pick_asset(assets, "") is None:
                assets = []
        elif kind == "gitlab":
            encoded = repo.replace("/", "%2F")
            data = self.fetcher.json(
                f"https://gitlab.com/api/v4/projects/{encoded}/releases?per_page=1",
                f"gitlab-{repo}",
            )
            release = (data or [{}])[0]
            tag = release.get("tag_name") or "latest"
            assets = []
            for link in (release.get("assets") or {}).get("links") or []:
                url = link.get("direct_asset_url") or link.get("url") or ""
                name = link.get("name") or url.rsplit("/", 1)[-1]
                assets.append({"name": name, "size": 0, "url": url})
        elif kind == "codeberg":
            data = self.fetcher.json(
                f"https://codeberg.org/api/v1/repos/{repo}/releases/latest",
                f"codeberg-{repo}",
            )
            tag = data.get("tag_name") or "latest"
            assets = [
                {
                    "name": a.get("name", ""),
                    "size": int(a.get("size") or 0),
                    "url": a.get("browser_download_url", ""),
                }
                for a in data.get("assets") or []
            ]
        else:
            raise ValueError(f"unsupported host {kind}")
        with self._lock:
            self._memo[key] = (tag, assets)
        return tag, assets

    def _include_prerelease(self, repo: str, spec_flag: bool = False) -> bool:
        return bool(spec_flag) or repo.lower() in MORPHE_PRERELEASE_REPOS

    def releases_matching(
        self,
        kind: str,
        repo: str,
        keyword: str,
        tag_prefix: str = "",
        include_prerelease: bool = False,
        version_below: str = "",
    ) -> tuple[str, list[dict]]:
        include_prerelease = self._include_prerelease(repo, include_prerelease)
        # GitHub /releases/latest can lag, point at an iPhone build, or hide a newer
        # Android APK. Always scan recent releases and keep the highest versionName.
        if kind != "github":
            return self.releases(kind, repo)
        key = ("github_list", repo.lower())
        with self._lock:
            cached = self._memo.get(key)
        if cached is not None:
            releases_list = cached[1]
        else:
            releases_list = self.fetcher.json(
                f"https://api.github.com/repos/{repo}/releases?per_page=50",
                f"github-list-{repo}",
            )
            with self._lock:
                self._memo[key] = ("list", releases_list if isinstance(releases_list, list) else [])
        best: tuple[tuple, str, list[dict]] | None = None
        for rel in releases_list if isinstance(releases_list, list) else []:
            if rel.get("draft"):
                continue
            if rel.get("prerelease") and not include_prerelease:
                continue
            rtag = rel.get("tag_name") or ""
            if is_ios_release_tag(rtag):
                continue
            if tag_prefix and not rtag.startswith(tag_prefix):
                continue
            rassets = [
                {
                    "name": a.get("name", ""),
                    "size": int(a.get("size") or 0),
                    "url": a.get("browser_download_url", ""),
                }
                for a in rel.get("assets") or []
            ]
            picked = pick_asset(rassets, keyword)
            if picked is None:
                continue
            version = normalize_version(rtag, picked.get("name") or "")
            # Compare only the numeric series so 8.0.0-dev.2 stays out of a 7.x pin.
            if version_below and version_main_key(version) >= version_main_key(version_below):
                continue
            rank = version_sort_key(version)
            if best is None or rank > best[0]:
                best = (rank, rtag or "latest", rassets)
        if best is not None:
            return best[1], best[2]
        if version_below:
            raise ValueError(f"no release below {version_below} for {repo}")
        return self.releases(kind, repo)

    def fdroid(self, package: str) -> tuple[str, str]:
        data = self.fetcher.json(
            f"https://f-droid.org/api/v1/packages/{package}",
            f"fdroid-{package}",
        )
        version_code = str(data.get("suggestedVersionCode") or "")
        version_name = version_code
        for entry in data.get("packages") or []:
            if entry.get("versionName"):
                version_name = entry["versionName"]
                break
        url = f"https://f-droid.org/repo/{package}_{version_code}.apk"
        return version_name, url

    def direct(self, spec: dict, app_id: str) -> tuple[str, str, str, str]:
        """Resolve a direct APK source, optionally refreshing from version_json_url.

        Returns (version, download_url, size_label, sha256).
        """
        download_url = (spec.get("direct_url") or "").strip()
        version_json_url = (spec.get("version_json_url") or "").strip()
        version = "Latest"
        sha256 = ""
        if version_json_url:
            try:
                payload = self.fetcher.json(version_json_url, f"version-json-{app_id}")
            except Exception:
                if not download_url:
                    raise
                payload = None
            if isinstance(payload, dict):
                version_name = str(payload.get("versionName") or "").strip()
                if version_name:
                    version = version_name
                apk_url = str(payload.get("apkUrl") or "").strip()
                if apk_url:
                    download_url = apk_url
                sha256 = str(payload.get("sha256") or "").strip()
        if not download_url:
            raise ValueError("direct source is missing direct_url and apkUrl")
        if version == "Latest":
            version = normalize_version("", download_url)
        size = human_size(self.fetcher.content_length(download_url))
        return version, download_url, size, sha256


# ---------------------------------------------------------------------------
# Build
# ---------------------------------------------------------------------------

def _resolve_one(source: dict, resolver: Resolver) -> tuple[dict | None, dict | None, tuple[str, str, list[dict]] | None, str | None]:
    spec = source.get("source") or {}
    kind = (spec.get("kind") or "github").lower()
    keyword = spec.get("asset_keyword") or ""
    repo = (spec.get("repo") or "").strip()
    package = (spec.get("package") or source.get("package") or "").strip()
    allow_pending = bool(spec.get("allow_pending", False))
    include_prerelease = bool(spec.get("include_prerelease", False))
    version_below = (spec.get("version_below") or source.get("version_below") or "").strip()
    official_site = (spec.get("official_site") or source.get("official_site") or "").strip()
    download_url = ""
    version = "Latest"
    size = "Varies"
    sha256 = ""
    rel_info: tuple[str, str, list[dict]] | None = None

    try:
        if kind == "direct" or spec.get("direct_url") or spec.get("version_json_url"):
            kind = "direct"
            version, download_url, size, sha256 = resolver.direct(spec, source["id"])
        elif kind == "fdroid":
            version, download_url = resolver.fdroid(package or spec.get("package", ""))
        else:
            tag_prefix = (spec.get("tag_prefix") or "").strip()
            best = None
            resolved_repo = repo
            resolved_tag = "latest"
            resolved_assets: list[dict] = []
            try:
                tag, assets = resolver.releases_matching(
                    kind, repo, keyword, tag_prefix,
                    include_prerelease=include_prerelease,
                    version_below=version_below,
                )
                resolved_tag, resolved_assets = tag, assets
                best = pick_asset(assets, keyword)
            except Exception:
                if kind != "github" or repo.lower() != MORPHE_PRIMARY_REPO.lower():
                    raise

            # Morphe community builds lag independently, so keep the newest patched APK
            # across the primary builder and the verified secondary mirrors.
            if kind == "github" and repo.lower() == MORPHE_PRIMARY_REPO.lower() and keyword:
                best_version = normalize_version(resolved_tag, (best or {}).get("name") or "") if best else ""
                for mirror_repo in SECONDARY_MORPHE_MIRRORS:
                    try:
                        m_tag, m_assets = resolver.releases_matching(
                            "github", mirror_repo, keyword, "", include_prerelease=True
                        )
                        m_best = pick_asset(m_assets, keyword)
                        if m_best is None:
                            continue
                        m_version = normalize_version(m_tag, m_best.get("name") or "")
                        if best is None or version_sort_key(m_version) > version_sort_key(best_version):
                            resolved_repo = mirror_repo
                            resolved_tag = m_tag
                            resolved_assets = m_assets
                            best = m_best
                            best_version = m_version
                    except Exception:
                        continue

            if resolved_repo:
                rel_info = (resolved_repo.lower(), resolved_tag, resolved_assets)
            if best is None:
                if allow_pending:
                    version = "Queued"
                elif not package:
                    return None, None, rel_info, f"{source['id']}: no .apk asset in {repo}"
                else:
                    version, download_url = resolver.fdroid(package)
                    kind = "fdroid"
            else:
                repo = resolved_repo
                download_url = best["url"]
                size = human_size(best["size"])
                version = normalize_version(resolved_tag, best["name"])
    except Exception as exc:  # noqa: BLE001
        if allow_pending:
            version = "Queued"
        else:
            return None, None, rel_info, f"{source['id']}: {exc}"

    # Never publish an entry that has nothing to download. allow_pending entries come back on their own once an upstream build appears.
    if not download_url:
        return None, None, rel_info, None
    if not download_url.lower().split("?")[0].endswith(".apk"):
        return None, None, rel_info, f"{source['id']}: resolved non-apk url {download_url}"

    entry_repo = repo if kind in ("github", "gitlab", "codeberg") else ""
    summary = (source.get("summary") or "").strip()
    screenshots = [s for s in (source.get("screenshots") or []) if isinstance(s, str) and s.startswith("https://")][:6]
    app_entry = {
        "id": source["id"],
        "name": source.get("name") or source["id"],
        # The icon configured in sources.json is authoritative and is never replaced
        # by F-Droid metadata or another package with a similar name.
        "icon": (source.get("icon") or "").strip(),
        "category": source.get("category") or "utility",
        "author": source.get("author") or "",
        "package": package,
        "repo": entry_repo,
        "version": version,
        "size": size,
        "platform": "Android",
        "downloadUrl": download_url,
        "releaseKeyword": keyword,
        "_kind": kind,
        "_summary": summary,
        "_screenshots": screenshots,
        "_official_site": official_site,
        "_sha256": sha256,
    }
    detail_entry = {
        "description": summary,
        "screenshots": screenshots,
        "officialSite": repo_url(kind, repo, package, official_site),
    }
    return app_entry, detail_entry, rel_info, None


def build(sources: dict, fetcher: Fetcher, resolver: Resolver) -> tuple[list[dict], dict, list[str]]:
    apps: list[dict] = []
    details: dict[str, dict] = {}
    failures: list[str] = []
    repo_releases: dict[str, tuple[str, list[dict]]] = {}

    source_list = sources.get("apps", [])
    with ThreadPoolExecutor(max_workers=10) as pool:
        results = list(pool.map(lambda s: _resolve_one(s, resolver), source_list))

    for source, (app_entry, detail_entry, rel_info, err) in zip(source_list, results):
        if rel_info:
            rkey, tag, assets = rel_info
            repo_releases[rkey] = (tag, assets)
        if err:
            failures.append(err)
            continue
        if app_entry and detail_entry:
            apps.append(app_entry)
            details[source["id"]] = detail_entry

    apps, package_failures = verify_catalog_packages(apps, fetcher)
    failures.extend(package_failures)
    return apps, {"details": details, "releases": repo_releases}, failures


def verify_catalog_packages(apps: list[dict], fetcher: Fetcher) -> tuple[list[dict], list[str]]:
    """Drop or warn when the APK package name disagrees with the catalog."""
    kept: list[dict] = []
    failures: list[str] = []

    def check(app: dict) -> tuple[dict | None, str | None, str | None]:
        expected = (app.get("package") or "").strip()
        url = (app.get("downloadUrl") or "").strip()
        if not expected or not url.lower().split("?")[0].endswith(".apk"):
            return app, None, None
        try:
            actual = read_package_from_apk_url(url)
        except Exception as exc:  # noqa: BLE001
            return app, None, f"{app['id']}: no se pudo leer el paquete del APK ({exc})"
        if not actual:
            return app, None, f"{app['id']}: el APK no declara un packageName"
        if not packages_match(expected, actual):
            # Avisar y no publicar un paquete distinto: instalar esa APK fallaría.
            # El aviso queda en el manifiesto; no se recorta el resto del catálogo
            # por desajustes antiguos de otras fichas.
            warning = f"{app['id']}: el APK es {actual} pero el catálogo dice {expected}"
            if app.get("id") in {"microG-re", "microG-re-legacy"}:
                return None, warning, None
            return app, None, warning
        return app, None, None

    with ThreadPoolExecutor(max_workers=8) as pool:
        results = list(pool.map(check, apps))
    for app, failure, warning in results:
        if warning:
            fetcher.warnings.append(warning)
        if failure:
            failures.append(failure)
            continue
        if app:
            kept.append(app)
    return kept, failures


def to_legacy(app: dict) -> dict:
    kind = app["_kind"]
    repo = app["repo"]
    return {
        "id": app["id"],
        "name": app["name"],
        "description": app.get("_summary") or "",
        "icon": app["icon"],
        "version": app["version"],
        "latestVersion": app["version"],
        "downloadUrl": app["downloadUrl"],
        "repoUrl": repo_url(kind, repo, app["package"], app.get("_official_site") or ""),
        "githubRepo": repo if kind == "github" and repo else None,
        "gitlabRepo": repo if kind == "gitlab" and repo else None,
        "gitlabDomain": None,
        "codebergRepo": repo if kind == "codeberg" and repo else None,
        "releaseKeyword": app["releaseKeyword"] or None,
        "packageName": app["package"],
        "category": app["category"],
        "platform": "Android",
        "size": app["size"],
        "author": app["author"],
        "screenshots": app.get("_screenshots") or [],
        "officialSite": repo_url(kind, repo, app["package"], app.get("_official_site") or ""),
    }


def write_plane(out: Path, apps: list[dict], extras: dict, sources: dict, failures: list[str]) -> dict:
    if out.exists():
        shutil.rmtree(out)
    out.mkdir(parents=True)
    legacy = [to_legacy(a) for a in apps]
    (out / "apps.json").write_text(json.dumps(legacy, ensure_ascii=False, separators=(",", ":")))

    catalog_groups: dict[str, list[dict]] = {}
    version_groups: dict[str, list[tuple[str, str]]] = {}
    for app in apps:
        catalog_groups.setdefault(part_of(app["id"], 1), []).append(app)
        version_groups.setdefault(part_of(app["id"], 1), []).append((app["id"], app["version"]))

    (out / "catalog").mkdir(exist_ok=True)
    for part, group in catalog_groups.items():
        (out / "catalog" / f"{part}.hs1").write_bytes(encode_catalog(group))

    (out / "versions").mkdir(exist_ok=True)
    for part, group in version_groups.items():
        (out / "versions" / f"{part}.json").write_bytes(encode_versions(group))

    detail_groups: dict[tuple[str, str], dict] = {}
    for app in apps:
        detail = extras["details"].get(app["id"])
        if detail:
            detail_groups.setdefault(shard_of(app["id"]), {})[app["id"]] = detail
    for (a, b), payload in detail_groups.items():
        target = out / "detail" / a
        target.mkdir(parents=True, exist_ok=True)
        (target / f"{b}.json").write_text(json.dumps(payload, ensure_ascii=False))

    release_groups: dict[tuple[str, str], dict] = {}
    for repo, (tag, assets) in extras["releases"].items():
        bucket = {
            repo: {
                "p": "",
                "r": [
                    {
                        "t": tag,
                        "n": "",
                        "p": 0,
                        "d": 0,
                        "b": "",
                        "a": [
                            {"n": asset["name"], "s": asset["size"], "u": asset["url"], "c": 0}
                            for asset in assets
                            if is_android_apk_asset(asset.get("name") or "")
                        ],
                    }
                ],
            }
        }
        release_groups.setdefault(shard_of(repo), {}).update(bucket)
    for (a, b), payload in release_groups.items():
        target = out / "releases" / a
        target.mkdir(parents=True, exist_ok=True)
        (target / f"{b}.json").write_text(json.dumps(payload, ensure_ascii=False))

    categories: dict[str, int] = {}
    for app in apps:
        categories[app["category"]] = categories.get(app["category"], 0) + 1

    generated_at = datetime.now(timezone.utc).replace(microsecond=0).isoformat()
    index = {
        "schema": SCHEMA,
        "format": FORMAT,
        "generated_at": generated_at,
        "apps": len(apps),
        "repos": len(extras["releases"]),
        "part_bytes": 1,
        "parts": 256,
        "categories": categories,
    }
    (out / "index.json").write_text(json.dumps(index, indent=1))

    patches = {}
    for track in sources.get("patch_tracking") or []:
        kind = (track.get("kind") or "github").lower()
        repo = track.get("repo") or ""
        try:
            data_fetcher = extras.get("_fetcher")
            tag = ""
            if kind == "github" and data_fetcher:
                if repo.lower() in MORPHE_PRERELEASE_REPOS:
                    releases = data_fetcher.json(
                        f"https://api.github.com/repos/{repo}/releases?per_page=10",
                        f"github-list-{repo}",
                    )
                    tag = ""
                    best_rank = None
                    for rel in releases if isinstance(releases, list) else []:
                        if rel.get("draft"):
                            continue
                        candidate = rel.get("tag_name") or ""
                        rank = version_sort_key(candidate)
                        if best_rank is None or rank > best_rank:
                            best_rank = rank
                            tag = candidate
                else:
                    release = data_fetcher.json(
                        f"https://api.github.com/repos/{repo}/releases/latest",
                        f"github-{repo}",
                    )
                    tag = release.get("tag_name") or ""
            patches[track.get("name") or repo] = {"repo": repo, "tag": tag}
        except Exception as exc:  # noqa: BLE001
            patches[track.get("name") or repo] = {"repo": repo, "tag": "", "error": str(exc)}

    manifest = {
        "catalog": sources.get("catalog", {}),
        "generated_at": generated_at,
        "apps": len(apps),
        "schema": SCHEMA,
        "mirrors": ["cdn.jsdelivr.net", "raw.githubusercontent.com"],
        "patches": patches,
        "failures": failures,
    }
    (out / "catalog-manifest.json").write_text(json.dumps(manifest, indent=2))
    return index


# ---------------------------------------------------------------------------
# Self-test / CLI
# ---------------------------------------------------------------------------

def self_test() -> int:
    sample = [
        {
            "id": "newpipe", "name": "NewPipe", "icon": "https://example.org/i.png",
            "category": "media", "author": "Team", "package": "org.schabi.newpipe",
            "repo": "TeamNewPipe/NewPipe", "version": "0.27.0", "size": "9.9 MB",
            "platform": "Android", "downloadUrl": "https://example.org/NewPipe.apk",
            "releaseKeyword": "",
        },
        {
            "id": "youtube-revanced", "name": "YouTube Morphe", "icon": "",
            "category": "media", "author": "", "package": "app.morphe.android.youtube",
            "repo": "example/community-builds", "version": "21.23.492", "size": "Varies",
            "platform": "Android", "downloadUrl": "https://example.org/youtube.apk",
            "releaseKeyword": "youtube-universal",
        },
    ]
    decoded = decode_catalog(encode_catalog(sample))
    assert len(decoded) == len(sample), decoded
    aliases = {"packageName": "package"}
    for original, roundtrip in zip(sample, decoded):
        for key in COLUMNS:
            expected = original[aliases.get(key, key)]
            actual = roundtrip[key]
            assert expected == actual, f"{key}: {expected!r} != {actual!r}"
    assert part_of("youtube-revanced", 1) == part_of("youtube-revanced", 1)
    assert len(part_of("x", 1)) == 2 and len(shard_of("x")) == 2
    assert normalize_version("morphe-apps-v2026.12.19", "youtube-morphe-v21.23.492-arm64-v8a-2026.12.15.apk") == "21.23.492"
    assert normalize_version("26.12.22-morphe", "youtube-experimental-morphe-v21.50.524-arm64-v8a.apk") == "21.50.524"
    assert normalize_version("260826", "youtube-morphe-experimental-v21.50.524-all.apk") == "21.50.524"
    assert normalize_version("v2.13.0-dev.1", "morphe-manager-2.13.0-dev.1.apk") == "2.13.0-dev.1"
    assert normalize_version("photos-v1.3.72", "ente-photos-v1.3.72.apk") == "1.3.72"
    assert normalize_version("com.akylas.documentscanner/android/github/2.00.3/169", "app-arm64-v8a-release.apk") == "2.00.3"
    assert version_sort_key("2.13.0-dev.1") > version_sort_key("2.12.0")
    assert version_sort_key("2.13.0") > version_sort_key("2.13.0-dev.1")
    assert version_sort_key("2.13.0-dev.2") > version_sort_key("2.13.0-dev.1")
    assert version_sort_key("21.50.524") > version_sort_key("21.23.492")
    picked_music = pick_asset(
        [
            {"name": "amazon_music-morphe-v26.36.1-universal-2026.12.15.apk", "size": 1, "url": "u1"},
            {"name": "music-morphe-v9.35.54-arm64-v8a-2026.12.15.apk", "size": 1, "url": "u2"},
        ],
        "music-morphe",
    )
    assert picked_music and picked_music["name"].startswith("music-morphe"), picked_music
    picked_youtube = pick_asset(
        [
            {"name": "youtube-morphe-v21.35.448-arm64-v8a.apk", "size": 1, "url": "u1"},
            {"name": "youtube-experimental-morphe-v21.50.524-arm64-v8a.apk", "size": 1, "url": "u2"},
            {"name": "youtube-music-morphe-v9.51.51-arm64-v8a.apk", "size": 1, "url": "u3"},
        ],
        "youtube-morphe",
    )
    assert picked_youtube and "21.50.524" in picked_youtube["name"], picked_youtube
    picked_manager = pick_asset(
        [
            {"name": "morphe-manager-2.12.0.apk", "size": 1, "url": "u1"},
            {"name": "morphe-manager-2.13.0-dev.1.apk", "size": 1, "url": "u2"},
        ],
        "morphe-manager-",
    )
    assert picked_manager and picked_manager["name"] == "morphe-manager-2.13.0-dev.1.apk", picked_manager
    tiktok_lite_assets = [
        {"name": "tiktok_lite-morphe-v47.8.2-arm64-v8a-2026.12.15.apk", "size": 1, "url": "u1"},
    ]
    assert pick_asset(tiktok_lite_assets, "tiktok-") is None
    assert pick_asset(tiktok_lite_assets, "tiktok_lite-") is not None
    mixed_release_assets = [
        {"name": "TodoConvierte-1.2.0.ipa", "size": 991331, "url": "ipa"},
        {"name": "SHA256SUMS.txt", "size": 86, "url": "sums"},
        {"name": "TodoConvierte-1.2.0.apk", "size": 65506561, "url": "apk"},
        {"name": "KlarityHD-1.0.5.apk", "size": 3825973, "url": "klarity"},
    ]
    picked_todo = pick_asset(mixed_release_assets, "TodoConvierte")
    assert picked_todo and picked_todo["name"] == "TodoConvierte-1.2.0.apk", picked_todo
    picked_klarity = pick_asset(mixed_release_assets, "KlarityHD")
    assert picked_klarity and picked_klarity["name"] == "KlarityHD-1.0.5.apk", picked_klarity
    assert pick_asset(
        [
            {"name": "TodoConvierte-1.2.0.ipa", "size": 1, "url": "ipa"},
            {"name": "SHA256SUMS.txt", "size": 1, "url": "sums"},
        ],
        "TodoConvierte",
    ) is None
    assert is_ios_release_tag("ios-v1.2.0")
    assert is_ios_release_tag("IOS-v1.0.5")
    assert not is_ios_release_tag("v1.2.0")
    assert normalize_version("v1.2.0", "TodoConvierte-1.2.0.apk") == "1.2.0"
    assert normalize_version("v1.0.5", "KlarityHD-1.0.5.apk") == "1.0.5"
    assert normalize_version("v1.0.7", "KlarityHD-1.0.7.apk") == "1.0.7"
    assert normalize_version("v2.8.1", "Baterion-2.8.1.apk") == "2.8.1"
    assert normalize_version("260874", "instagram-piko-clone-v458.0.0.58.163-arm64-v8a.apk") == "458.0.0.58.163"
    assert normalize_version("260874", "instagram-piko-v458.0.0.58.163-arm64-v8a.apk") == "458.0.0.58.163"
    assert extract_asset_version("instagram-piko-clone-v458.0.0.58.163-arm64-v8a.apk") == "458.0.0.58.163"
    assert version_sort_key("1.0.7") > version_sort_key("1.0.5")
    assert version_sort_key("2.8.1") > version_sort_key("2.7.6")
    official = "https://perezsystems.com/blackblockads/"
    assert repo_url("direct", "", "com.blackblockads.app", official) == official
    assert repo_url("direct", "", "com.blackblockads.app") == ""
    assert "f-droid.org" not in repo_url("direct", "", "com.blackblockads.app", official)
    microg_assets = [
        {"name": "microg-8.0.2-icon-arm64-v8a.apk", "size": 1, "url": "arm64-icon"},
        {"name": "microg-8.0.2-noicon-arm64-v8a.apk", "size": 1, "url": "arm64-noicon"},
        {"name": "microg-8.0.2-noicon.apk", "size": 1, "url": "universal-noicon"},
        {"name": "microg-8.0.2.apk", "size": 1, "url": "universal-icon"},
    ]
    picked_microg = pick_asset(microg_assets, "")
    assert picked_microg and picked_microg["name"] == "microg-8.0.2.apk", picked_microg
    apk_morphe = build_minimal_apk("app.morphe.android.gms")
    apk_legacy = build_minimal_apk("app.revanced.android.gms")
    assert read_package_from_apk_bytes(apk_morphe) == "app.morphe.android.gms"
    assert read_package_from_apk_bytes(apk_legacy) == "app.revanced.android.gms"
    assert packages_match("app.morphe.android.gms", "app.morphe.android.gms")
    assert not packages_match("app.revanced.android.gms", "app.morphe.android.gms")
    kept, mismatches = verify_catalog_packages(
        [
            {
                "id": "microG-re",
                "package": "app.revanced.android.gms",
                "downloadUrl": "https://example.invalid/microg-8.0.2.apk",
            }
        ],
        Fetcher(None, None, 0),
    )
    # The invalid URL cannot be read, so the entry stays and a warning is recorded.
    assert kept and kept[0]["id"] == "microG-re"
    mismatch_kept, mismatch_failures = _verify_packages_with_reader(
        [
            {
                "id": "microG-re",
                "package": "app.revanced.android.gms",
                "downloadUrl": "memory://morphe",
            }
        ],
        lambda _url: "app.morphe.android.gms",
    )
    assert mismatch_kept == []
    assert mismatch_failures and "app.morphe.android.gms" in mismatch_failures[0]
    assert version_sort_key("7.6.3-dev.6") < version_sort_key("8.0.0")
    assert version_main_key("8.0.0-dev.2") >= version_main_key("8.0.0")
    assert version_main_key("7.6.3-dev.6") < version_main_key("8.0.0")
    print("self-test ok")
    return 0


def _verify_packages_with_reader(apps: list[dict], reader) -> tuple[list[dict], list[str]]:
    kept: list[dict] = []
    failures: list[str] = []
    for app in apps:
        expected = (app.get("package") or "").strip()
        actual = reader(app.get("downloadUrl") or "")
        if expected and actual and not packages_match(expected, actual):
            failures.append(f"{app['id']}: el APK es {actual} pero el catálogo dice {expected}")
            continue
        kept.append(app)
    return kept, failures


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--out", default=str(ROOT / "dist"))
    parser.add_argument("--sources", default=str(PIPELINE / "sources.json"))
    parser.add_argument("--token", default=os.environ.get("GITHUB_TOKEN", ""))
    parser.add_argument("--only", default="", help="comma separated app ids")
    parser.add_argument("--cache-dir", default=str(PIPELINE / ".cache"))
    parser.add_argument("--cache-ttl", type=int, default=6 * 3600)
    parser.add_argument("--min-apps", type=int, default=3)
    parser.add_argument("--self-test", action="store_true")
    args = parser.parse_args()

    if args.self_test:
        return self_test()

    sources_path = Path(args.sources)
    if not sources_path.exists():
        print(f"missing {sources_path}; run bootstrap_sources.py first", file=sys.stderr)
        return 2
    sources = json.loads(sources_path.read_text())

    if args.only:
        keep = {item.strip() for item in args.only.split(",") if item.strip()}
        sources["apps"] = [a for a in sources["apps"] if a["id"] in keep]

    fetcher = Fetcher(args.token or None, Path(args.cache_dir), args.cache_ttl)
    resolver = Resolver(fetcher)
    apps, extras, failures = build(sources, fetcher, resolver)
    extras["_fetcher"] = fetcher

    if len(apps) < args.min_apps:
        print(f"only {len(apps)} apps resolved (min {args.min_apps}); refusing to publish", file=sys.stderr)
        for failure in failures:
            print("  " + failure, file=sys.stderr)
        return 3

    index = write_plane(Path(args.out), apps, extras, sources, failures + fetcher.warnings)
    print(f"wrote {index['apps']} apps / {index['repos']} repos to {args.out}")
    if failures:
        print(f"{len(failures)} app(s) failed:", file=sys.stderr)
        for failure in failures:
            print("  " + failure, file=sys.stderr)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
