# scripts — herramientas CLI de datos (ArcGIS y GTFS)

[<- volver al índice](../README.md)

Herramientas de trabajo en **Python 3 estándar** (sin dependencias externas ni `pip install`) para bajar el GTFS oficial, compilar `transit_gtfs_index.json`, auditar el cruce contra ArcGIS y consultar directamente `gis.transmilenio.gov.co`.

Todos los comandos se ejecutan desde la raíz del repositorio.

---

## flujo rápido: actualizar `transit_gtfs_index.json`

Cuando TransMilenio publique un GTFS nuevo en Datos Abiertos Bogotá:

```bash
# 1. Descargar el último GTFS oficial (se guarda en knowledge/scripts/.cache/, ignorado por git)
ZIP_PATH=$(python3 knowledge/scripts/fetch_gtfs.py)

# 2. Compilar el índice compacto directo en composeResources
python3 knowledge/scripts/build_gtfs_index.py --gtfs "$ZIP_PATH"

# 3. Auditar totales, rutas críticas y alineación con estaciones TM vivas en ArcGIS
python3 knowledge/scripts/audit_gtfs_index.py
python3 knowledge/scripts/audit_gtfs_index.py --check-arcgis
```

Si `--check-arcgis` reporta algún `tm:<id>` en GTFS que no existe en ArcGIS, hay que revisar si corresponde a una estación renombrada/nueva y agregar el mapeo a `TM_ALIASES` en [build_gtfs_index.py](build_gtfs_index.py) (ver [04-cruce-de-datos.md](../04-cruce-de-datos.md#2-cruce-transmilenio-stopstxt---consulta_estaciones_troncales)).

---

## 1. `fetch_gtfs.py`

Consulta la API CKAN de Datos Abiertos Bogotá (`especificacion-gtfs-general-transport-feed-specification-sitp`), detecta el recurso `.zip` más reciente en `storage.googleapis.com/gtfs-estaticos/` y lo descarga.

```bash
# Ver qué versiones/archivos hay publicados sin descargar nada
python3 knowledge/scripts/fetch_gtfs.py --list

# Descargar la versión más reciente a knowledge/scripts/.cache/
python3 knowledge/scripts/fetch_gtfs.py

# Descargar a una ruta específica o desde una URL puntual
python3 knowledge/scripts/fetch_gtfs.py --out /tmp/gtfs.zip
python3 knowledge/scripts/fetch_gtfs.py --url https://storage.googleapis.com/gtfs-estaticos/GTFS_20260929.zip
```

Imprime en `stdout` únicamente la ruta final del ZIP descargado (el progreso va a `stderr`), así se puede encadenar con `$()` en bash.

---

## 2. `build_gtfs_index.py`

Compila un ZIP oficial del GTFS en `sharedUI/src/commonMain/composeResources/files/transit_gtfs_index.json`.

Qué hace por debajo:
- Mapea `stops.txt` a llaves canónicas (`tm:<numero>` + `wagonHint` y `sitp:<CENEFA>`) aplicando `TM_ALIASES`.
- Elige el `shape_id` principal y el `trip_id` de **longitud completa** (dos pasadas sobre `stop_times.txt`) para evitar rutas truncadas por _short-turns_.
- Simplifica `shapes.txt` con Douglas-Peucker (`--eps 0.00018`, ~20 m en Bogotá) y codifica en Google Encoded Polyline (`1e5`).
- Asigna colores oficiales por zona (`A`..`M`) o agencia.

```bash
# Uso normal (escribe directo en sharedUI/.../transit_gtfs_index.json)
python3 knowledge/scripts/build_gtfs_index.py --gtfs knowledge/scripts/.cache/GTFS_20260929.zip

# Probar en un archivo temporal sin pisar el del proyecto
python3 knowledge/scripts/build_gtfs_index.py \
  --gtfs knowledge/scripts/.cache/GTFS_20260929.zip \
  --out /tmp/test_index.json \
  --version 20260929
```

---

## 3. `audit_gtfs_index.py`

Inspecciona el JSON compilado para verificar cobertura, secuencias de paradas y desalineaciones contra ArcGIS.

```bash
# Resumen general (versión, rutas por agencia, llaves únicas, rutas sin polyline o <=2 paradas)
python3 knowledge/scripts/audit_gtfs_index.py

# Ver todas las paradas ordenadas de una ruta (por shortName o route_id)
python3 knowledge/scripts/audit_gtfs_index.py --route KL304
python3 knowledge/scripts/audit_gtfs_index.py --route B12

# Ver todas las rutas que paran en una estación o paradero (incluye variantes _TM1/_TM.)
python3 knowledge/scripts/audit_gtfs_index.py --stop sitp:212A13
python3 knowledge/scripts/audit_gtfs_index.py --stop tm:7106

# Cruzar en vivo las llaves tm:* del índice contra consulta_estaciones_troncales en ArcGIS
python3 knowledge/scripts/audit_gtfs_index.py --check-arcgis
```

---

## 4. `query_arcgis.py`

Cliente CLI rápido contra `https://gis.transmilenio.gov.co/arcgis/rest/services` para depurar _fingerprints_, explorar el catálogo o sacar muestras sin armar `curl` largos.

```bash
# Ver los 5 outStatistics fingerprints actuales (los mismos que consulta TransmilenioApi.kt)
python3 knowledge/scripts/query_arcgis.py --fingerprints

# Explorar carpetas raíz o servicios dentro de una carpeta
python3 knowledge/scripts/query_arcgis.py --catalog
python3 knowledge/scripts/query_arcgis.py --catalog Troncal
python3 knowledge/scripts/query_arcgis.py --catalog Zonal

# Traer muestras de los 5 datasets de la app (tm_stations, tm_wagons, tm_trunks, sitp_stops, sitp_zones)
python3 knowledge/scripts/query_arcgis.py --sample tm_stations --limit 2
python3 knowledge/scripts/query_arcgis.py --sample sitp_stops --where "cenefa='001A00'" --geojson

# Consulta libre a cualquier otra capa del servidor ArcGIS
python3 knowledge/scripts/query_arcgis.py \
  --service Troncal/consulta_rutas_troncales/FeatureServer/0 \
  --where "nombre_ruta_troncal='B12'" \
  --fields "nombre_ruta_troncal,origen_ruta_troncal,destino_ruta_troncal,estado_ruta_troncal" \
  --limit 5
```
