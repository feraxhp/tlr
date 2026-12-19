#!/usr/bin/env python3
"""
Fetches the official TransMilenio / SITP static GTFS feed via Bogota Open Data (CKAN).

Uses only the Python standard library. Queries the CKAN dataset metadata for
`especificacion-gtfs-general-transport-feed-specification-sitp`, finds the latest
ZIP resource (hosted on Google Cloud Storage `gtfs-estaticos`), and downloads it.
"""

from __future__ import annotations

import argparse
import json
import re
import sys
import urllib.request
from pathlib import Path
from typing import Any


CKAN_PACKAGE_URL = (
    "https://datosabiertos.bogota.gov.co/api/3/action/package_show"
    "?id=especificacion-gtfs-general-transport-feed-specification-sitp"
)
DEFAULT_OUT_DIR  = Path(__file__).resolve().parent / ".cache"
USER_AGENT       = "tlr-gtfs-tools/1.0"
VERSION_RE       = re.compile(r"(\d{4}[-_]?\d{2}[-_]?\d{2})")


def fetch_ckan_resources() -> list[dict[str, Any]]:
    req = urllib.request.Request(CKAN_PACKAGE_URL, headers={"User-Agent": USER_AGENT})
    with urllib.request.urlopen(req, timeout=30) as resp:
        payload = json.loads(resp.read().decode("utf-8"))
    if not payload.get("success"):
        raise RuntimeError(f"CKAN API returned success=false: {payload}")
    return payload.get("result", {}).get("resources", [])


def extract_version_tag(resource: dict[str, Any]) -> str:
    for candidate in (resource.get("url", ""), resource.get("name", "")):
        match = VERSION_RE.search(candidate)
        if match:
            return match.group(1).replace("-", "").replace("_", "")
    return ""


def select_latest_zip(resources: list[dict[str, Any]]) -> dict[str, Any]:
    zip_resources = [
        r for r in resources
        if str(r.get("format", "")).upper() == "ZIP"
        or str(r.get("url", "")).lower().endswith(".zip")
    ]
    if not zip_resources:
        raise RuntimeError("No ZIP resources found in CKAN GTFS dataset.")

    # Prefer the resource with the newest version tag or last_modified/created timestamp.
    def sort_key(res: dict[str, Any]) -> tuple[str, str, str]:
        return (
            extract_version_tag(res),
            str(res.get("last_modified") or ""),
            str(res.get("created") or ""),
        )

    return max(zip_resources, key=sort_key)


def download_file(url: str, dest: Path) -> None:
    dest.parent.mkdir(parents=True, exist_ok=True)
    req = urllib.request.Request(url, headers={"User-Agent": USER_AGENT})
    with urllib.request.urlopen(req, timeout=120) as resp, dest.open("wb") as out:
        total = int(resp.headers.get("Content-Length") or 0)
        downloaded = 0
        chunk_size = 256 * 1024
        while True:
            chunk = resp.read(chunk_size)
            if not chunk:
                break
            out.write(chunk)
            downloaded += len(chunk)
            if total > 0:
                pct = (downloaded / total) * 100.0
                print(
                    f"\rDownloading {dest.name}: {downloaded / (1024 * 1024):.1f} / "
                    f"{total / (1024 * 1024):.1f} MB ({pct:.0f}%)",
                    end="",
                    file=sys.stderr,
                )
        if total > 0:
            print(file=sys.stderr)


def parse_args() -> argparse.Namespace:
    parser = argparse.ArgumentParser(
        description="Discover and download the latest official TransMilenio GTFS ZIP.",
    )
    parser.add_argument(
        "--list",
        action="store_true",
        help="List all resources published in the Bogota Open Data GTFS dataset and exit.",
    )
    parser.add_argument(
        "--out",
        type=Path,
        default=None,
        help="Destination path for the downloaded ZIP (defaults to knowledge/scripts/.cache/<filename>).",
    )
    parser.add_argument(
        "--url",
        type=str,
        default=None,
        help="Download a specific GTFS ZIP URL directly instead of querying CKAN.",
    )
    return parser.parse_args()


def main() -> int:
    args = parse_args()

    if args.url:
        filename = Path(args.url.split("?")[0]).name or "gtfs.zip"
        dest = args.out or (DEFAULT_OUT_DIR / filename)
        print(f"Fetching direct URL: {args.url}", file=sys.stderr)
        download_file(args.url, dest)
        print(dest)
        return 0

    resources = fetch_ckan_resources()
    if args.list:
        for idx, res in enumerate(resources, start=1):
            fmt     = res.get("format") or "?"
            version = extract_version_tag(res) or "-"
            name    = res.get("name") or "(unnamed)"
            url     = res.get("url") or ""
            print(f"{idx:2d}. [{fmt}] v={version} | {name}\n    {url}")
        return 0

    latest   = select_latest_zip(resources)
    url      = latest["url"]
    filename = Path(url.split("?")[0]).name or "gtfs.zip"
    dest     = args.out or (DEFAULT_OUT_DIR / filename)
    version  = extract_version_tag(latest)

    print(f"Latest GTFS resource: {latest.get('name')} (version={version or 'unknown'})", file=sys.stderr)
    print(f"URL: {url}", file=sys.stderr)
    download_file(url, dest)
    print(dest)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
