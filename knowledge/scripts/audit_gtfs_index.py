#!/usr/bin/env python3
"""
Audits a compiled `transit_gtfs_index.json` file.

Supports:
- Summary stats by agency, route count, stop coverage, and missing polylines.
- Route lookup (`--route KL304`) showing stop count, first/last stops, and full sequence.
- Stop lookup (`--stop sitp:212A13` or `--stop tm:7106`) showing every serving route.
- Live cross-check against ArcGIS `consulta_estaciones_troncales` (`--check-arcgis`)
  to spot new TransMilenio stations or unmapped GTFS parent_station IDs missing from `TM_ALIASES`.
"""

from __future__ import annotations

import argparse
import json
import urllib.parse
import urllib.request
from collections import Counter
from pathlib import Path


REPO_ROOT     = Path(__file__).resolve().parents[2]
DEFAULT_INDEX = REPO_ROOT / "sharedUI/src/commonMain/composeResources/files/transit_gtfs_index.json"
ARCGIS_TM_URL = (
    "https://gis.transmilenio.gov.co/arcgis/rest/services/"
    "Troncal/consulta_estaciones_troncales/FeatureServer/0/query"
)

AGENCY_LABELS = {
    1: "TransMilenio-Troncal",
    2: "Alimentadores",
    3: "SITP-Urbano",
    4: "Complementario",
    5: "Especial",
    6: "Dual",
    7: "TransMiCable",
}


def base_stop_key(token: str) -> str:
    return token.split("|", 1)[0].strip()


def print_summary(index: dict) -> None:
    routes        = index.get("routes", [])
    agency_counts = Counter(r["a"] for r in routes)
    tm_stops      = set()
    sitp_stops    = set()
    sitp_bay_keys = set()
    no_poly       = 0
    short_routes  = []

    for r in routes:
        if not r.get("g"):
            no_poly += 1
        stops = r.get("p", [])
        if len(stops) <= 2:
            short_routes.append((r["s"], r["id"], len(stops), r["n"]))
        for tok in stops:
            key = base_stop_key(tok)
            if key.startswith("tm:"):
                tm_stops.add(key)
            elif key.startswith("sitp:"):
                sitp_stops.add(key)
                if "_" in key:
                    sitp_bay_keys.add(key)

    print(f"Version       : {index.get('version')}")
    print(f"Total routes  : {len(routes)}")
    for aid, count in sorted(agency_counts.items()):
        label = AGENCY_LABELS.get(aid, f"agency_{aid}")
        print(f"  - [{aid}] {label:<22}: {count}")
    print(f"Unique TM keys: {len(tm_stops)}")
    print(f"Unique SITP   : {len(sitp_stops)} (with '_' bay suffix: {len(sitp_bay_keys)})")
    print(f"No polyline   : {no_poly}")
    if short_routes:
        print(f"Routes <=2 stops ({len(short_routes)}):")
        for s, rid, cnt, name in short_routes[:15]:
            print(f"  - {s} (id={rid}, stops={cnt}): {name}")


def inspect_route(index: dict, query: str) -> None:
    needle  = query.strip().upper()
    matched = [
        r for r in index.get("routes", [])
        if r["s"].upper() == needle or r["id"].upper() == needle
    ]
    if not matched:
        print(f"No route matched '{query}'.")
        return

    for r in matched:
        stops = r.get("p", [])
        print(
            f"\n[{r['id']}] {r['s']} — {r['n']} "
            f"(agency={r['a']}, color={r['c']}, stops={len(stops)}, poly_chars={len(r.get('g', ''))})",
        )
        for idx, tok in enumerate(stops, start=1):
            print(f"  {idx:3d}. {tok}")


def inspect_stop(index: dict, stop_query: str) -> None:
    needle  = stop_query.strip()
    lower   = needle.lower()
    matched = []
    for r in index.get("routes", []):
        keys = [base_stop_key(t) for t in r.get("p", [])]
        for pos, k in enumerate(keys, start=1):
            if k.lower() == lower or k.lower().startswith(f"{lower}_"):
                matched.append((r["a"], r["s"], r["id"], pos, len(keys), r["n"], k))
                break

    matched.sort()
    print(f"Routes serving '{needle}' ({len(matched)}):")
    for aid, short, rid, pos, total, name, actual_key in matched:
        suffix = f" [via {actual_key}]" if actual_key.lower() != lower else ""
        print(f"  - [{aid}] {short:<8} (id={rid:<6}, stop {pos:2d}/{total:2d}): {name}{suffix}")


def check_arcgis_tm_alignment(index: dict) -> None:
    params = urllib.parse.urlencode({
        "where": "numero_vagones_estacion > 0",
        "outFields": "numero_estacion,nombre_estacion,troncal_estacion",
        "returnGeometry": "false",
        "f": "json",
    })
    url = f"{ARCGIS_TM_URL}?{params}"
    req = urllib.request.Request(url, headers={"User-Agent": "tlr-gtfs-tools/1.0"})
    with urllib.request.urlopen(req, timeout=30) as resp:
        data = json.loads(resp.read().decode("utf-8"))

    arcgis_stations: dict[str, tuple[str, str]] = {}
    for feat in data.get("features", []):
        attrs = feat.get("attributes", {})
        raw   = str(attrs.get("numero_estacion") or "").strip().lstrip("0") or "0"
        key   = f"tm:{raw}"
        arcgis_stations[key] = (
            str(attrs.get("nombre_estacion") or "").strip(),
            str(attrs.get("troncal_estacion") or "").strip(),
        )

    gtfs_tm_keys = {
        base_stop_key(tok)
        for r in index.get("routes", [])
        for tok in r.get("p", [])
        if base_stop_key(tok).startswith("tm:")
    }

    only_in_gtfs   = sorted(gtfs_tm_keys - set(arcgis_stations))
    only_in_arcgis = sorted(set(arcgis_stations) - gtfs_tm_keys)

    print(f"\nArcGIS active TM stations : {len(arcgis_stations)}")
    print(f"GTFS referenced TM keys   : {len(gtfs_tm_keys)}")
    print(f"In GTFS but NOT ArcGIS ({len(only_in_gtfs)}): {only_in_gtfs}")
    print(f"In ArcGIS but NOT GTFS ({len(only_in_arcgis)}):")
    for k in only_in_arcgis:
        name, trunk = arcgis_stations[k]
        print(f"  - {k:<10} {name} ({trunk})")


def parse_args() -> argparse.Namespace:
    parser = argparse.ArgumentParser(description="Audit a compiled transit_gtfs_index.json.")
    parser.add_argument(
        "--index",
        type=Path,
        default=DEFAULT_INDEX,
        help=f"Path to transit_gtfs_index.json (default: {DEFAULT_INDEX}).",
    )
    parser.add_argument("--route", type=str, default=None, help="Inspect routes by shortName or route_id.")
    parser.add_argument("--stop", type=str, default=None, help="List routes serving a canonical stopKey.")
    parser.add_argument(
        "--check-arcgis",
        action="store_true",
        help="Compare GTFS tm:<id> keys against live ArcGIS consulta_estaciones_troncales.",
    )
    return parser.parse_args()


def main() -> int:
    args = parse_args()
    with args.index.open("r", encoding="utf-8") as fp:
        index = json.load(fp)

    ran_specific = False
    if args.route:
        inspect_route(index, args.route)
        ran_specific = True
    if args.stop:
        inspect_stop(index, args.stop)
        ran_specific = True
    if args.check_arcgis:
        check_arcgis_tm_alignment(index)
        ran_specific = True
    if not ran_specific:
        print_summary(index)

    return 0


if __name__ == "__main__":
    raise SystemExit(main())
