#!/usr/bin/env python3
"""
Fetches the official IDRD Bogotá Ciclovía corridors GeoJSON from Datos Abiertos Bogotá
and writes a compact GeoJSON bundle for MapLibre rendering inside the app
(`sharedUI/src/commonMain/composeResources/files/ciclovia_corridors.geojson`).
"""

from __future__ import annotations

import json
import os
import urllib.request
from pathlib import Path


REPO_ROOT   = Path(__file__).resolve().parents[2]
DEFAULT_OUT = REPO_ROOT / "sharedUI/src/commonMain/composeResources/files/ciclovia_corridors.geojson"
SOURCE_URL  = (
    "https://datosabiertos.bogota.gov.co/dataset/cc17612d-4a90-4760-8933-e4b390658106/"
    "resource/f6b74b85-c991-4177-9fc2-a2ca7a22fe22/download/geojson.geojson"
)


def round_coords(coords):
    if not coords:
        return coords
    if isinstance(coords[0], (int, float)):
        return [round(float(coords[0]), 5), round(float(coords[1]), 5)]
    return [round_coords(item) for item in coords]


def main() -> int:
    req = urllib.request.Request(SOURCE_URL, headers={"User-Agent": "tlr-cmp/1.0"})
    with urllib.request.urlopen(req, timeout=30) as resp:
        raw = json.loads(resp.read().decode("utf-8"))

    cleaned_features = []
    for feat in raw.get("features", []):
        geom = feat.get("geometry")
        if not geom or not geom.get("coordinates"):
            continue
        props = feat.get("properties") or {}
        cleaned_features.append({
            "type": "Feature",
            "geometry": {
                "type": geom["type"],
                "coordinates": round_coords(geom["coordinates"]),
            },
            "properties": {
                "id": str(props.get("identificador_del_tramo") or props.get("OBJECTID") or ""),
                "name": str(props.get("Nombre_Tramo") or "").strip(),
                "corridor": str(props.get("Dirección") or "").strip(),
                "schedule": str(props.get("Horario") or "7:00 a 14:00").strip(),
            },
        })

    out_payload = {
        "type": "FeatureCollection",
        "features": cleaned_features,
    }
    DEFAULT_OUT.parent.mkdir(parents=True, exist_ok=True)
    with DEFAULT_OUT.open("w", encoding="utf-8") as fp:
        json.dump(out_payload, fp, ensure_ascii=False, separators=(",", ":"))

    size_kb = os.path.getsize(DEFAULT_OUT) / 1024.0
    print(f"Wrote {DEFAULT_OUT} ({size_kb:.1f} KB, {len(cleaned_features)} corridors)")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
