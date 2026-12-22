#!/usr/bin/env python3
"""
Compiles an official TransMilenio / SITP static GTFS ZIP into the compact JSON index
bundled by the app (`sharedUI/src/commonMain/composeResources/files/transit_gtfs_index.json`).

Key guarantees:
- Picks the primary shape and the FULL-LENGTH trip per route (never a short-turn pull-out).
- Normalizes stop keys to match ArcGIS (`tm:<stationNumber>` and `sitp:<CENEFA>`).
- Applies `TM_ALIASES` for GTFS parent_station IDs that differ from ArcGIS `numero_estacion`.
- Simplifies shapes with iterative Douglas-Peucker (~2.2 m) and Google Encoded Polyline (1e5).
"""

from __future__ import annotations

import argparse
import csv
import datetime
import io
import json
import os
import re
import unicodedata
import zipfile
from collections import Counter, defaultdict
from pathlib import Path


REPO_ROOT   = Path(__file__).resolve().parents[2]
DEFAULT_OUT = REPO_ROOT / "sharedUI/src/commonMain/composeResources/files/transit_gtfs_index.json"

# Official Bogota TransMilenio / SITP destination zone colors (matching TransitZoneColors.kt)
ZONE_COLORS = {
    "A": "#0068B3",
    "B": "#67B42F",
    "C": "#F3B71B",
    "D": "#7455A2",
    "E": "#7A5230",
    "F": "#E31E24",
    "G": "#38B2E6",
    "H": "#F18721",
    "J": "#E45292",
    "K": "#C9AE74",
    "L": "#00A99D",
    "M": "#8D2C87",
}

# GTFS parent_station IDs whose numeric code diverges from ArcGIS `numero_estacion`
TM_ALIASES = {
    "90004": "9000",  # Portal Usme
    "90008": "9005",  # Danubio
    "90009": "5010",  # Tibanica - Primavera
    "90010": "5009",  # Los Laureles
    "90011": "5008",  # Islandia
}

VERSION_RE = re.compile(r"(\d{4}[-_]?\d{2}[-_]?\d{2})")

# Minimum gap (in minutes) between the latest arrival of one operating block and the
# earliest departure of the next block to classify a route as having a split schedule
# (e.g. peak-hour express routes like B27 operating 05:00-10:22 and 16:00-21:14).
SPLIT_SCHEDULE_GAP_MINUTES = 60


def merge_operating_intervals(
    intervals: list[tuple[int, int]],
    max_gap_minutes: int = SPLIT_SCHEDULE_GAP_MINUTES,
) -> list[tuple[int, int]]:
    """Merges overlapping or closely spaced (start, end) operating intervals into disjoint blocks."""
    if not intervals:
        return []
    ordered = sorted(intervals)
    merged: list[list[int]] = []
    for lo, hi in ordered:
        if (not merged) or (lo > (merged[-1][1] + max_gap_minutes)):
            merged.append([lo, hi])
        elif hi > merged[-1][1]:
            merged[-1][1] = hi
    return [(lo, hi) for lo, hi in merged]


def norm_tm_id(raw: str) -> str:
    cleaned = raw.strip().lstrip("0") or "0"
    return TM_ALIASES.get(cleaned, cleaned)


def resolve_route_color(short_name: str, agency_id: int, raw_gtfs_color: str) -> str:
    del raw_gtfs_color  # Upstream GTFS route_color is generic red/blue; zone prefix is authoritative.
    code = short_name.strip().upper()
    if agency_id == 2 or re.match(r"^\d+-\d+[A-Z]?$", code):
        return "#43A047"  # Alimentador green
    if agency_id == 7:
        return "#00ACC1"  # TransMiCable cyan
    # Official destination zone letter prefix (e.g., B12, G47, K86, A606, H605, L519, C917)
    if len(code) >= 2 and code[0] in ZONE_COLORS and (code[1].isdigit() or code[1] == "-"):
        return ZONE_COLORS[code[0]]
    # Two-letter bidirectional prefixes like "HA605" -> destination letter is second char
    if len(code) >= 3 and code[0] in ZONE_COLORS and code[1] in ZONE_COLORS and code[2].isdigit():
        return ZONE_COLORS[code[1]]
    if agency_id in (1, 6):
        return "#D32F2F"  # Ruta Facil (1..8) / Dual official TM red
    if agency_id == 4:
        return "#F57C00"  # Complementario orange
    if agency_id == 5:
        return "#8E24AA"  # Especial purple
    return "#1976D2"      # SITP zonal blue


def extract_wagon_hint(stop_name: str) -> str:
    # Examples: "Calle 40 S. C - 2 ó 5" -> "C - 2 ó 5", "Portal Norte T5A" -> "T5A"
    match = re.search(r"\b([A-Z]\s*-\s*[0-9][^,;]*)$", stop_name.strip())
    if match:
        return re.sub(r"\s+", " ", match.group(1)).strip()
    match = re.search(r"\b(Vag[oó]n\s*[A-Z0-9]+|T\d+[A-Z]?|P\d+[A-Z]?)\b", stop_name, re.I)
    if match:
        return match.group(1).strip()
    return ""


def dp_simplify(pts: list[tuple[float, float]], eps: float) -> list[tuple[float, float]]:
    if len(pts) <= 2:
        return pts

    keep  = [False] * len(pts)
    keep[0]  = True
    keep[-1] = True
    stack = [(0, len(pts) - 1)]
    eps2  = eps * eps

    while stack:
        a, b = stack.pop()
        if b - a <= 1:
            continue
        x1, y1 = pts[a]
        x2, y2 = pts[b]
        dx     = x2 - x1
        dy     = y2 - y1
        denom  = (dx * dx) + (dy * dy)
        max_d2 = -1.0
        idx    = -1

        for i in range(a + 1, b):
            px, py = pts[i]
            if denom == 0.0:
                d2 = ((px - x1) ** 2) + ((py - y1) ** 2)
            else:
                t  = (((px - x1) * dx) + ((py - y1) * dy)) / denom
                t  = 0.0 if t < 0.0 else (1.0 if t > 1.0 else t)
                qx = x1 + (t * dx)
                qy = y1 + (t * dy)
                d2 = ((px - qx) ** 2) + ((py - qy) ** 2)
            if d2 > max_d2:
                max_d2 = d2
                idx    = i

        if max_d2 > eps2 and idx != -1:
            keep[idx] = True
            stack.append((a, idx))
            stack.append((idx, b))

    return [p for p, k in zip(pts, keep) if k]


def encode_polyline(pts: list[tuple[float, float]]) -> str:
    """Encodes (lat, lon) pairs using Google Encoded Polyline Algorithm (precision 1e5, ~1.1 m)."""
    out      = []
    prev_lat = 0
    prev_lon = 0

    for lat, lon in pts:
        ilat = int(round(lat * 1e5))
        ilon = int(round(lon * 1e5))
        for diff in (ilat - prev_lat, ilon - prev_lon):
            v = ~(diff << 1) if diff < 0 else (diff << 1)
            while v >= 0x20:
                out.append(chr((0x20 | (v & 0x1F)) + 63))
                v >>= 5
            out.append(chr(v + 63))
        prev_lat = ilat
        prev_lon = ilon

    return "".join(out)


def detect_version(gtfs_zip_path: Path, z: zipfile.ZipFile, override: str | None) -> str:
    if override:
        return override.strip()
    match = VERSION_RE.search(gtfs_zip_path.name)
    if match:
        return match.group(1).replace("-", "").replace("_", "")
    if "feed_info.txt" in z.namelist():
        with io.TextIOWrapper(z.open("feed_info.txt"), encoding="utf-8-sig") as f:
            row = next(csv.DictReader(f), None)
            if row:
                return (row.get("feed_start_date") or row.get("feed_version") or "unknown").strip()
    return "unknown"


def parse_gtfs_minutes(raw_time: str) -> int | None:
    parts = raw_time.strip().split(":")
    if len(parts) < 2:
        return None
    try:
        hours   = int(parts[0])
        minutes = int(parts[1])
        return (hours * 60) + minutes
    except ValueError:
        return None


def load_calendar_buckets(z: zipfile.ZipFile) -> tuple[dict[str, tuple[str, ...]], list[str]]:
    """
    Maps each GTFS `service_id` to its canonical day-type buckets:
    - `"w"`: Monday-Friday (weekday)
    - `"s"`: Saturday
    - `"h"`: Sunday / Holiday
    Also extracts official holiday dates (`YYYY-MM-DD`) from `calendar_dates.txt`.
    """
    service_buckets: dict[str, tuple[str, ...]] = {}
    if "calendar.txt" in z.namelist():
        with io.TextIOWrapper(z.open("calendar.txt"), encoding="utf-8-sig") as f:
            for row in csv.DictReader(f):
                sid = row["service_id"].strip()
                buckets: list[str] = []
                if any(row.get(day, "0").strip() == "1" for day in ("monday", "tuesday", "wednesday", "thursday", "friday")):
                    buckets.append("w")
                if row.get("saturday", "0").strip() == "1":
                    buckets.append("s")
                if row.get("sunday", "0").strip() == "1":
                    buckets.append("h")
                if buckets:
                    service_buckets[sid] = tuple(buckets)

    holidays_set: set[str] = set()
    if "calendar_dates.txt" in z.namelist():
        with io.TextIOWrapper(z.open("calendar_dates.txt"), encoding="utf-8-sig") as f:
            for row in csv.DictReader(f):
                sid   = row["service_id"].strip()
                exc   = row.get("exception_type", "").strip()
                raw_d = row.get("date", "").strip()
                if (exc == "1") and ("h" in service_buckets.get(sid, ())) and (len(raw_d) == 8) and raw_d.isdigit():
                    holidays_set.add(f"{raw_d[:4]}-{raw_d[4:6]}-{raw_d[6:8]}")

    return service_buckets, sorted(holidays_set)


def build_index(
    gtfs_zip_path: Path,
    out_json_path: Path,
    version_override: str | None = None,
    simplify_eps: float = 0.00002,
    previous_index_paths: list[Path] | None = None,
    carry_route_ttl_days: int = 14,
    alias_ttl_days: int = 90,
) -> None:
    previous_index_paths = previous_index_paths or []
    with zipfile.ZipFile(gtfs_zip_path) as z:
        version = detect_version(gtfs_zip_path, z, version_override)
        service_buckets, holidays = load_calendar_buckets(z)

        # 1. Load stops.txt and map every GTFS stop_id -> (canonical_key, wagon_hint)
        stop_to_canonical: dict[str, tuple[str, str]] = {}
        with io.TextIOWrapper(z.open("stops.txt"), encoding="utf-8-sig") as f:
            rows = list(csv.DictReader(f))

        for s in rows:
            sid = s["stop_id"].strip()
            ps  = s["parent_station"].strip()
            sc  = s["stop_code"].strip()
            sn  = s["stop_name"].strip()
            if s["location_type"] == "1":
                stop_to_canonical[sid] = (f"tm:{norm_tm_id(sid)}", "")
            elif ps:
                wagon = extract_wagon_hint(sn)
                stop_to_canonical[sid] = (f"tm:{norm_tm_id(ps)}", wagon)
            elif sc:
                cenefa = sc[:-3] if sc.endswith("_TM") else sc
                stop_to_canonical[sid] = (f"sitp:{cenefa.upper()}", "")

        # 2. Load routes.txt
        routes: dict[str, dict] = {}
        with io.TextIOWrapper(z.open("routes.txt"), encoding="utf-8-sig") as f:
            for r in csv.DictReader(f):
                rid    = r["route_id"].strip()
                aid    = int(r["agency_id"].strip() or "0")
                short  = r["route_short_name"].strip()
                long_n = re.sub(r"\s+", " ", r["route_long_name"].strip())
                routes[rid] = {
                    "id": rid,
                    "s": short,
                    "n": long_n,
                    "a": aid,
                    "c": resolve_route_color(short, aid, r.get("route_color", "")),
                }

        # 3. Load trips.txt and select the primary shape + FULL-LENGTH trip per route
        route_shape_counts: dict[str, Counter] = defaultdict(Counter)
        trip_to_route_shape: dict[str, tuple[str, str]] = {}
        trip_to_route_buckets: dict[str, tuple[str, tuple[str, ...]]] = {}
        with io.TextIOWrapper(z.open("trips.txt"), encoding="utf-8-sig") as f:
            for t in csv.DictReader(f):
                rid = t["route_id"].strip()
                if rid not in routes:
                    continue
                shid    = t["shape_id"].strip()
                tid     = t["trip_id"].strip()
                sid     = t["service_id"].strip()
                buckets = service_buckets.get(sid, ())
                route_shape_counts[rid][shid] += 1
                trip_to_route_shape[tid] = (rid, shid)
                if buckets:
                    trip_to_route_buckets[tid] = (rid, buckets)

        # Load frequency-based operating windows first (e.g. TransMiCable).
        # Trips present in frequencies.txt use template times in stop_times.txt.
        route_intervals: dict[tuple[str, str], list[tuple[int, int]]] = defaultdict(list)
        freq_trip_ids: set[str] = set()

        def record_interval(rid: str, buckets: tuple[str, ...], start_m: int | None, end_m: int | None) -> None:
            if (start_m is None) and (end_m is None):
                return
            lo = start_m if start_m is not None else end_m
            hi = end_m if end_m is not None else start_m
            if (lo is None) or (hi is None):
                return
            if hi < lo:
                lo, hi = hi, lo
            for b in buckets:
                route_intervals[(rid, b)].append((lo, hi))

        if "frequencies.txt" in z.namelist():
            with io.TextIOWrapper(z.open("frequencies.txt"), encoding="utf-8-sig") as f:
                for row in csv.DictReader(f):
                    tid  = row["trip_id"].strip()
                    meta = trip_to_route_buckets.get(tid)
                    if meta is None:
                        continue
                    freq_trip_ids.add(tid)
                    rid, buckets = meta
                    record_interval(
                        rid,
                        buckets,
                        parse_gtfs_minutes(row.get("start_time", "")),
                        parse_gtfs_minutes(row.get("end_time", "")),
                    )

        best_shape_by_route = {
            rid: counts.most_common(1)[0][0]
            for rid, counts in route_shape_counts.items()
        }

        # Pass 1 over stop_times.txt: count stops for primary-shape trips AND collect per-trip
        # [first_time, last_time] bounds so midday service gaps (split schedules) are preserved.
        trip_stop_counts: Counter = Counter()
        trip_time_bounds: dict[str, list[int]] = {}
        with io.TextIOWrapper(z.open("stop_times.txt"), encoding="utf-8-sig") as f:
            header  = f.readline().strip().split(",")
            tid_idx = header.index("trip_id")
            arr_idx = header.index("arrival_time")
            dep_idx = header.index("departure_time")
            for line in f:
                parts = line.split(",")
                tid   = parts[tid_idx]
                meta  = trip_to_route_shape.get(tid)
                if meta is not None and meta[1] == best_shape_by_route.get(meta[0]):
                    trip_stop_counts[tid] += 1
                if (tid not in freq_trip_ids) and (tid in trip_to_route_buckets):
                    dep_m = parse_gtfs_minutes(parts[dep_idx])
                    arr_m = parse_gtfs_minutes(parts[arr_idx])
                    for m in (dep_m, arr_m):
                        if m is None:
                            continue
                        bounds = trip_time_bounds.get(tid)
                        if bounds is None:
                            trip_time_bounds[tid] = [m, m]
                        else:
                            if m < bounds[0]:
                                bounds[0] = m
                            if m > bounds[1]:
                                bounds[1] = m

        for tid, (lo, hi) in trip_time_bounds.items():
            rid, buckets = trip_to_route_buckets[tid]
            record_interval(rid, buckets, lo, hi)

        route_windows: dict[tuple[str, str], list[tuple[int, int]]] = {
            key: merge_operating_intervals(ivs)
            for key, ivs in route_intervals.items()
        }

        # Pick the longest valid trip per route (avoiding short-turn pull-out trips)
        route_len_freq: dict[str, Counter] = defaultdict(Counter)
        route_best_trip_by_len: dict[tuple[str, int], str] = {}
        for tid, (rid, shid) in trip_to_route_shape.items():
            if shid != best_shape_by_route.get(rid):
                continue
            sc = trip_stop_counts.get(tid, 0)
            if sc <= 0:
                continue
            route_len_freq[rid][sc] += 1
            if (rid, sc) not in route_best_trip_by_len:
                route_best_trip_by_len[(rid, sc)] = tid

        chosen_trip_to_route: dict[str, str] = {}
        route_to_shape: dict[str, str] = {}
        needed_shapes: set[str] = set()
        for rid, len_counts in route_len_freq.items():
            best_len   = max(len_counts.keys())
            tid        = route_best_trip_by_len[(rid, best_len)]
            best_shape = best_shape_by_route[rid]
            chosen_trip_to_route[tid] = rid
            route_to_shape[rid]       = best_shape
            if best_shape:
                needed_shapes.add(best_shape)

        print(
            f"Version={version} | Routes={len(routes)} | Holidays={len(holidays)} | "
            f"Chosen trips={len(chosen_trip_to_route)} | Shapes={len(needed_shapes)}",
        )

        # 4. Pass 2 over stop_times.txt: extract stop sequence only for chosen trips
        route_stop_seq: dict[str, list[tuple[int, str]]] = defaultdict(list)
        with io.TextIOWrapper(z.open("stop_times.txt"), encoding="utf-8-sig") as f:
            header  = f.readline().strip().split(",")
            tid_idx = header.index("trip_id")
            sid_idx = header.index("stop_id")
            seq_idx = header.index("stop_sequence")
            for line in f:
                parts = line.split(",")
                tid   = parts[tid_idx]
                rid   = chosen_trip_to_route.get(tid)
                if rid is not None:
                    route_stop_seq[rid].append((int(parts[seq_idx]), parts[sid_idx]))

        # 5. Stream shapes.txt only for needed shapes
        shape_pts: dict[str, list[tuple[int, float, float]]] = defaultdict(list)
        with io.TextIOWrapper(z.open("shapes.txt"), encoding="utf-8-sig") as f:
            for row in csv.DictReader(f):
                shid = row["shape_id"].strip()
                if shid in needed_shapes:
                    shape_pts[shid].append((
                        int(row["shape_pt_sequence"]),
                        float(row["shape_pt_lat"]),
                        float(row["shape_pt_lon"]),
                    ))

        # 6. Assemble compact JSON payload
        out_routes       = []
        total_stops_refs = 0
        total_poly_chars = 0
        scheduled_routes = 0
        agency_counts    = Counter()

        for rid, rinfo in sorted(routes.items(), key=lambda kv: (kv[1]["a"], kv[1]["s"], kv[0])):
            seq = route_stop_seq.get(rid)
            if not seq:
                continue
            seq.sort(key=lambda x: x[0])

            stops_out = []
            seen_prev = None
            for _, sid in seq:
                mapped = stop_to_canonical.get(sid)
                if not mapped:
                    continue
                key, wagon = mapped
                if key == seen_prev:
                    continue
                seen_prev = key
                stops_out.append(f"{key}|{wagon}" if wagon else key)
            if not stops_out:
                continue

            shid    = route_to_shape.get(rid, "")
            raw_pts = shape_pts.get(shid, [])
            poly    = ""
            if raw_pts:
                raw_pts.sort(key=lambda x: x[0])
                pts  = [(lat, lon) for _, lat, lon in raw_pts]
                simp = dp_simplify(pts, simplify_eps)
                poly = encode_polyline(simp)

            r_entry = {
                "id": rinfo["id"],
                "s": rinfo["s"],
                "n": rinfo["n"],
                "a": rinfo["a"],
                "c": rinfo["c"],
                "p": stops_out,
            }
            if poly:
                r_entry["g"] = poly

            sched_out: dict[str, list[int]] = {}
            split_out: dict[str, list[int]] = {}
            for b in ("w", "s", "h"):
                blocks = route_windows.get((rid, b))
                if blocks:
                    # Keep `"h"` as a single [earliest, latest] envelope for older app versions,
                    # and emit `"hs"` with flattened [s1, e1, s2, e2, ...] only for split days.
                    sched_out[b] = [blocks[0][0], blocks[-1][1]]
                    if len(blocks) > 1:
                        split_out[b] = [m for lo, hi in blocks for m in (lo, hi)]
            if sched_out:
                r_entry["h"] = sched_out
                scheduled_routes += 1
            if split_out:
                r_entry["hs"] = split_out

            out_routes.append(r_entry)
            total_stops_refs += len(stops_out)
            total_poly_chars += len(poly)
            agency_counts[rinfo["a"]] += 1

    carried_count, out_aliases = merge_historical_indexes(
        out_routes=out_routes,
        current_version=version,
        previous_index_paths=previous_index_paths,
        carry_route_ttl_days=carry_route_ttl_days,
        alias_ttl_days=alias_ttl_days,
    )

    out_json_path.parent.mkdir(parents=True, exist_ok=True)
    payload: dict[str, object] = {
        "version": version,
        "holidays": holidays,
        "routes": out_routes,
    }
    if out_aliases:
        payload["aliases"] = out_aliases

    with out_json_path.open("w", encoding="utf-8") as fp:
        json.dump(payload, fp, ensure_ascii=False, separators=(",", ":"))

    size_kb = os.path.getsize(out_json_path) / 1024.0
    print(f"Wrote {out_json_path} ({size_kb:.1f} KB)")
    print(
        f"Total routes={len(out_routes)} (carried={carried_count}) | "
        f"Historical aliases={len(out_aliases)} | With schedule={scheduled_routes} | "
        f"By agency={dict(sorted(agency_counts.items()))} | "
        f"Stop refs={total_stops_refs:,} | Polyline chars={total_poly_chars:,}",
    )


def _fold_variant_long_name(long_name: str) -> str:
    nfd = unicodedata.normalize("NFD", long_name)
    cleaned = "".join(ch for ch in nfd if not unicodedata.combining(ch))
    cleaned = cleaned.replace(".", " ").lower()
    cleaned = re.sub(r"\s+", " ", cleaned).strip()
    if cleaned.endswith("ciclovia"):
        cleaned = cleaned[:-len("ciclovia")].strip()
    elif cleaned.endswith("festivo"):
        cleaned = cleaned[:-len("festivo")].strip()
    return cleaned


def _parse_version_date(raw: str) -> datetime.date | None:
    digits = "".join(ch for ch in str(raw or "") if ch.isdigit())
    if len(digits) < 8:
        return None
    try:
        return datetime.date(int(digits[:4]), int(digits[4:6]), int(digits[6:8]))
    except ValueError:
        return None


def _version_age_days(seen_version: str, current_version: str) -> int:
    seen_date = _parse_version_date(seen_version)
    curr_date = _parse_version_date(current_version)
    if seen_date is None or curr_date is None:
        return 0
    return max(0, (curr_date - seen_date).days)


def merge_historical_indexes(
    out_routes: list[dict],
    current_version: str,
    previous_index_paths: list[Path],
    carry_route_ttl_days: int = 14,
    alias_ttl_days: int = 90,
) -> tuple[int, list[dict]]:
    """
    Preserves historical GTFS `route_id`s from previous index snapshots so TransMilenio's
    oscillating static GTFS exports never blind live GTFS-RT buses still broadcasting
    recently seen `route_id`s (e.g., `13522` for MK86 or `14146` for KZ63).

    - Recently vanished routes (<= `carry_route_ttl_days`) are carried forward into `out_routes`
      (as tiny ~90 B stub entries when an exact `(agency, shortName, normalizedLongName)` twin
      exists today, or with full stops/geometry when the route code vanished completely),
      keeping backward compatibility with older app releases.
    - All vanished `route_id`s seen within `alias_ttl_days` are also published in top-level
      `aliases` for long-lived dynamic aliasing on newer app releases.
    """
    if not previous_index_paths:
        return 0, []

    current_ids = {str(r["id"]) for r in out_routes}
    exact_variant_keys = {
        (int(r.get("a", 3)), str(r.get("s", "")).strip().upper(), _fold_variant_long_name(str(r.get("n", ""))))
        for r in out_routes
    }

    best_carried_by_id: dict[str, tuple[str, dict]] = {}
    best_alias_by_id: dict[str, tuple[str, dict]]   = {}

    def record_alias(rid: str, short_name: str, long_name: str, agency_id: int, seen_ver: str) -> None:
        if rid in current_ids or not rid or not short_name:
            return
        if _version_age_days(seen_ver, current_version) > alias_ttl_days:
            return
        prev = best_alias_by_id.get(rid)
        if prev is None or seen_ver > prev[0]:
            best_alias_by_id[rid] = (
                seen_ver,
                {
                    "id": rid,
                    "s": short_name,
                    "n": long_name,
                    "a": agency_id,
                    "d": seen_ver,
                },
            )

    for prev_path in previous_index_paths:
        if not prev_path.exists():
            continue
        try:
            prev_payload = json.loads(prev_path.read_text(encoding="utf-8"))
        except Exception as err:
            print(f"Warning: skipping unreadable previous index {prev_path}: {err}")
            continue

        prev_version = str(prev_payload.get("version", "")).strip()

        for prev_route in prev_payload.get("routes", []):
            rid        = str(prev_route.get("id", "")).strip()
            short_name = str(prev_route.get("s", "")).strip()
            long_name  = str(prev_route.get("n", "")).strip()
            agency_id  = int(prev_route.get("a", 3))
            seen_ver   = str(prev_route.get("d", "") or prev_version).strip()

            if not rid or rid in current_ids:
                continue

            record_alias(rid, short_name, long_name, agency_id, seen_ver)

            if _version_age_days(seen_ver, current_version) <= carry_route_ttl_days:
                vkey = (agency_id, short_name.upper(), _fold_variant_long_name(long_name))
                if vkey in exact_variant_keys:
                    carried_entry = {
                        "id": rid,
                        "s": short_name,
                        "n": long_name,
                        "a": agency_id,
                        "c": str(prev_route.get("c", "#1976D2")),
                        "p": [],
                        "d": seen_ver,
                    }
                elif prev_route.get("p"):
                    carried_entry = dict(prev_route)
                    carried_entry["d"] = seen_ver
                else:
                    carried_entry = None

                if carried_entry is not None:
                    prev_best = best_carried_by_id.get(rid)
                    if prev_best is None or seen_ver > prev_best[0]:
                        best_carried_by_id[rid] = (seen_ver, carried_entry)

        for prev_alias in prev_payload.get("aliases", []):
            rid        = str(prev_alias.get("id", "")).strip()
            short_name = str(prev_alias.get("s", "")).strip()
            long_name  = str(prev_alias.get("n", "")).strip()
            agency_id  = int(prev_alias.get("a", 3))
            seen_ver   = str(prev_alias.get("d", "") or prev_version).strip()
            record_alias(rid, short_name, long_name, agency_id, seen_ver)

    carried_entries = [entry for _, entry in best_carried_by_id.values()]
    if carried_entries:
        out_routes.extend(carried_entries)
        out_routes.sort(key=lambda r: (int(r.get("a", 3)), str(r.get("s", "")), str(r.get("id", ""))))

    out_aliases = [
        entry
        for _, entry in sorted(
            best_alias_by_id.values(),
            key=lambda item: (int(item[1]["a"]), str(item[1]["s"]), str(item[1]["id"])),
        )
    ]
    return len(carried_entries), out_aliases


def parse_args() -> argparse.Namespace:
    parser = argparse.ArgumentParser(
        description="Build transit_gtfs_index.json from an official TransMilenio GTFS ZIP.",
    )
    parser.add_argument(
        "--gtfs",
        type=Path,
        required=True,
        help="Path to the official TransMilenio GTFS ZIP file.",
    )
    parser.add_argument(
        "--out",
        type=Path,
        default=DEFAULT_OUT,
        help=f"Output JSON path (default: {DEFAULT_OUT}).",
    )
    parser.add_argument(
        "--version",
        type=str,
        default=None,
        help="Explicit version string (auto-detected from ZIP filename or feed_info.txt by default).",
    )
    parser.add_argument(
        "--eps",
        type=float,
        default=0.00002,
        help="Douglas-Peucker simplification epsilon in degrees (default: 0.00002 ~= 2.2 m in Bogota).",
    )
    parser.add_argument(
        "--merge-previous",
        type=Path,
        action="append",
        default=[],
        help="Previous transit_gtfs_index.json file(s) to preserve historical route_id aliases from.",
    )
    parser.add_argument(
        "--carry-route-ttl-days",
        type=int,
        default=14,
        help="Days to carry forward recently vanished route entries in `routes` (default: 14).",
    )
    parser.add_argument(
        "--alias-ttl-days",
        type=int,
        default=90,
        help="Days to keep historical route_id aliases in `aliases` (default: 90).",
    )
    return parser.parse_args()


def main() -> int:
    args = parse_args()
    build_index(
        gtfs_zip_path=args.gtfs,
        out_json_path=args.out,
        version_override=args.version,
        simplify_eps=args.eps,
        previous_index_paths=args.merge_previous,
        carry_route_ttl_days=args.carry_route_ttl_days,
        alias_ttl_days=args.alias_ttl_days,
    )
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
