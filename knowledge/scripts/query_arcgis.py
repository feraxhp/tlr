#!/usr/bin/env python3
"""
CLI inspector for TransMilenio S.A. official ArcGIS REST services (`gis.transmilenio.gov.co`).

Supports:
- `--fingerprints`: fetches the exact 5 lightweight `outStatistics` fingerprints used by `TransmilenioApi.kt`.
- `--catalog [folder]`: browses folders/services at the ArcGIS REST directory (`?f=pjson`).
- `--sample <dataset>`: fetches sample features from one of the 5 app datasets.
- `--service <path>`: runs an ad-hoc query against any ArcGIS FeatureServer/MapServer layer.
"""

from __future__ import annotations

import argparse
import json
import urllib.parse
import urllib.request
from typing import Any


BASE_URL   = "https://gis.transmilenio.gov.co/arcgis/rest/services"
USER_AGENT = "tlr-gtfs-tools/1.0"

EDIT_COUNT_STATS = json.dumps([
    {"statisticType": "max", "onStatisticField": "last_edited_date", "outStatisticFieldName": "max_edit"},
    {"statisticType": "count", "onStatisticField": "objectid", "outStatisticFieldName": "total"},
], separators=(",", ":"))

TM_WAGONS_STATS = json.dumps([
    {"statisticType": "count", "onStatisticField": "objectid", "outStatisticFieldName": "total"},
    {"statisticType": "max", "onStatisticField": "objectid", "outStatisticFieldName": "max_id"},
    {"statisticType": "sum", "onStatisticField": "area_m2", "outStatisticFieldName": "sum_area"},
], separators=(",", ":"))

SITP_STOPS_STATS = json.dumps([
    {"statisticType": "count", "onStatisticField": "objectid", "outStatisticFieldName": "total"},
    {"statisticType": "max", "onStatisticField": "objectid", "outStatisticFieldName": "max_id"},
    {"statisticType": "sum", "onStatisticField": "latitud", "outStatisticFieldName": "sum_lat"},
    {"statisticType": "sum", "onStatisticField": "longitud", "outStatisticFieldName": "sum_lon"},
], separators=(",", ":"))

DATASETS: dict[str, dict[str, str]] = {
    "tm_stations": {
        "service": "Troncal/consulta_estaciones_troncales/FeatureServer/0",
        "where": "numero_vagones_estacion > 0",
        "fields": (
            "objectid,numero_estacion,nombre_estacion,troncal_estacion,id_trazado_troncal,"
            "ubicacion_estacion,tipo_estacion,numero_vagones_estacion,biciestacion_estacion,"
            "biciparqueadero_estacion,capacidad_biciestacion_estacion,componente_wifi"
        ),
        "stats": EDIT_COUNT_STATS,
        "fp_prefix": "v3",
    },
    "tm_wagons": {
        "service": "Troncal/consulta_esquemas_estaciones/FeatureServer/0",
        "where": "secciontipo <> 'Externa' AND tipo <> 'Externa'",
        "fields": "objectid,idestacion,estacion,troncal,secciontipo,tipo,nombre,id_vagon,id_plataforma",
        "stats": TM_WAGONS_STATS,
        "fp_prefix": "v4",
    },
    "tm_trunks": {
        "service": "Troncal/consulta_trazados_troncales/FeatureServer/0",
        "where": "1=1",
        "fields": "objectid,id_trazado_troncal,nombre_trazado_troncal,letra_trazado_troncal,troncal,tipo_trazado",
        "stats": EDIT_COUNT_STATS,
        "fp_prefix": "v1",
    },
    "sitp_stops": {
        "service": "Zonal/consulta_paraderos_zonales/MapServer/0",
        "where": "1=1",
        "fields": "objectid,cenefa,nombre,direccion_bandera,localidad,zonas_nuevas,latitud,longitud",
        "stats": SITP_STOPS_STATS,
        "fp_prefix": "v1",
    },
    "sitp_zones": {
        "service": "Tecnica/consulta_zonas_SITP_nuevas/FeatureServer/0",
        "where": "1=1",
        "fields": "objectid,letra,nombre,zona,color_hexadecimal",
        "stats": EDIT_COUNT_STATS,
        "fp_prefix": "v1",
    },
}


def get_json(url: str, params: dict[str, Any] | None = None) -> dict[str, Any]:
    if params:
        url = f"{url}?{urllib.parse.urlencode(params)}"
    req = urllib.request.Request(url, headers={"User-Agent": USER_AGENT})
    with urllib.request.urlopen(req, timeout=30) as resp:
        return json.loads(resp.read().decode("utf-8"))


def run_fingerprints() -> None:
    for name, cfg in DATASETS.items():
        url  = f"{BASE_URL}/{cfg['service']}/query"
        data = get_json(url, {
            "where": cfg["where"],
            "outStatistics": cfg["stats"],
            "f": "json",
        })
        attrs = data["features"][0]["attributes"]
        print(f"{name:<12} -> {json.dumps(attrs, ensure_ascii=False)}")


def run_catalog(folder: str) -> None:
    clean = folder.strip("/")
    url   = f"{BASE_URL}/{clean}" if clean else BASE_URL
    data  = get_json(url, {"f": "pjson"})
    if data.get("folders"):
        print("Folders:")
        for f in data["folders"]:
            print(f"  - {f}/")
    if data.get("services"):
        print("Services:")
        for svc in data["services"]:
            print(f"  - {svc.get('name')} ({svc.get('type')})")


def run_query(
    service: str,
    where: str,
    fields: str,
    limit: int,
    with_geometry: bool,
    geojson: bool,
) -> None:
    url    = f"{BASE_URL}/{service.strip('/')}/query"
    params: dict[str, Any] = {
        "where": where,
        "outFields": fields,
        "resultRecordCount": limit,
        "outSR": "4326",
        "f": "geojson" if geojson else "json",
    }
    if not geojson:
        params["returnGeometry"] = "true" if with_geometry else "false"
    data = get_json(url, params)
    print(json.dumps(data, indent=2, ensure_ascii=False))


def parse_args() -> argparse.Namespace:
    parser = argparse.ArgumentParser(
        description="Inspect TransMilenio official ArcGIS REST services.",
    )
    parser.add_argument(
        "--fingerprints",
        action="store_true",
        help="Query all 5 outStatistics sync fingerprints used by the app.",
    )
    parser.add_argument(
        "--catalog",
        nargs="?",
        const="",
        default=None,
        help="List folders/services at the ArcGIS root or inside a folder (e.g. --catalog Troncal).",
    )
    parser.add_argument(
        "--sample",
        choices=sorted(DATASETS.keys()),
        default=None,
        help="Fetch sample records from one of the 5 app datasets.",
    )
    parser.add_argument(
        "--service",
        type=str,
        default=None,
        help="Ad-hoc ArcGIS layer path relative to /rest/services (e.g. Troncal/consulta_rutas_troncales/FeatureServer/0).",
    )
    parser.add_argument("--where", type=str, default=None, help="SQL WHERE filter.")
    parser.add_argument("--fields", type=str, default=None, help="Comma-separated outFields (or '*').")
    parser.add_argument("--limit", type=int, default=3, help="Max records to return (default: 3).")
    parser.add_argument("--geometry", action="store_true", help="Include geometry in JSON output.")
    parser.add_argument("--geojson", action="store_true", help="Request GeoJSON (f=geojson) instead of Esri JSON.")
    return parser.parse_args()


def main() -> int:
    args = parse_args()
    if args.fingerprints:
        run_fingerprints()
        return 0
    if args.catalog is not None:
        run_catalog(args.catalog)
        return 0
    if args.sample:
        cfg = DATASETS[args.sample]
        run_query(
            service=cfg["service"],
            where=args.where or cfg["where"],
            fields=args.fields or cfg["fields"],
            limit=args.limit,
            with_geometry=args.geometry,
            geojson=args.geojson,
        )
        return 0
    if args.service:
        run_query(
            service=args.service,
            where=args.where or "1=1",
            fields=args.fields or "*",
            limit=args.limit,
            with_geometry=args.geometry,
            geojson=args.geojson,
        )
        return 0

    print("Specify one of --fingerprints, --catalog, --sample, or --service. Use --help for details.")
    return 1


if __name__ == "__main__":
    raise SystemExit(main())
