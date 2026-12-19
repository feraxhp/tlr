# 04 — cómo se cruzan ArcGIS y GTFS

[<- GTFS de TransMilenio](03-gtfs-transmilenio.md) | [índice](README.md) | [siguiente: problemas conocidos ->](05-problemas-conocidos.md)

ArcGIS y GTFS vienen de equipos y bases de datos distintas dentro de TransMilenio, así que casi nunca comparten exactamente los mismos IDs crudos. Esta guía documenta todas las reglas de normalización y cruce que unen ambos mundos.

---

## mapa general de cruces

```mermaid
flowchart TB
    subgraph ArcGIS["ArcGIS REST (Room)"]
        EST["tm_stations<br/>numero_estacion, id_trazado_troncal"]
        VAG["tm_wagons<br/>idestacion, estacion, centroide"]
        TRK["tm_trunk_lines<br/>id_trazado_troncal -> letra"]
        SITP["sitp_stops<br/>cenefa"]
    end

    subgraph Keys["Llaves canónicas unificadas"]
        TMK["tm:&lt;numero sin ceros&gt;<br/>ej. tm:7106"]
        SITPK["sitp:&lt;CENEFA&gt;<br/>ej. sitp:212A13"]
    end

    subgraph GTFS["GTFS compilado (transit_gtfs_index.json)"]
        G_TM["stops.txt (location_type=1 / parent_station)<br/>+ TM_ALIASES"]
        G_SITP["stops.txt (stop_code sin sufijo _TM)<br/>+ fallback antes de '_'"]
        POLY["shapes.txt -> Encoded Polyline"]
    end

    EST -->|"tmStopKey()"| TMK
    G_TM -->|"norm_tm_id()"| TMK
    SITP -->|"sitpStopKey()"| SITPK
    G_SITP -->|"strip _TM"| SITPK
    TRK -->|"trunkId"| EST
    VAG -->|"nombre normalizado o <=500m"| EST
    TMK --> POLY
    SITPK --> POLY
```

---

## 1. llaves canónicas de paradas (`stopKey`)

Toda parada en la app (mapa, búsqueda, GeoJSON, índice GTFS) usa una única convención de llave:

- Estación TransMilenio -> `tm:<numero_sin_ceros_izq>` (ej. `tm:7106`, `tm:10000`).
- Paradero zonal SITP -> `sitp:<CENEFA_EN_MAYUSCULAS>` (ej. `sitp:001A00`, `sitp:212A13`).

Funciones de referencia en `TransitRouteIndex.kt`:

- `tmStopKey(stationNumber, fallbackObjectId)` -> quita espacios y ceros a la izquierda (`"07106"` -> `"tm:7106"`). Si `stationNumber` viene vacío, usa `tm:$fallbackObjectId`.
- `sitpStopKey(cenefa)` -> `trim().uppercase()` con prefijo `sitp:`.

---

## 2. cruce TransMilenio: `stops.txt` <-> `consulta_estaciones_troncales`

En el GTFS (`stops.txt`):
- Las filas con `location_type == "1"` son estaciones padre; su `stop_id` suele coincidir con `numero_estacion` en ArcGIS.
- Las filas con `parent_station != ""` son vagones/plataformas; se mapean al padre `tm:<norm_tm_id(parent_station)>` y se extrae el texto de vagón al campo `wagonHint`.

Hay **5 estaciones** donde el `stop_id` del GTFS no coincide con `numero_estacion` de ArcGIS. Se corrigen en compilación con `TM_ALIASES` en [`build_gtfs_index.py`](scripts/build_gtfs_index.py):

| GTFS `stop_id` / `parent_station` | ArcGIS `numero_estacion` | Estación |
| :---: | :---: | :--- |
| `90004` | `9000` | Portal Usme |
| `90008` | `9005` | Danubio |
| `90009` | `5010` | Tibanica - Primavera |
| `90010` | `5009` | Los Laureles |
| `90011` | `5008` | Islandia |

> [!TIP]
> Cada vez que se actualice el GTFS oficial, correr `python3 knowledge/scripts/audit_gtfs_index.py --check-arcgis` para detectar si apareció alguna estación nueva con ID desalineado.

---

## 3. cruce SITP: `stop_code` <-> `cenefa`

En `stops.txt`, de los 7,405 paraderos SITP con `stop_code`, `7,320` vienen con el sufijo `_TM` al final (ej. `001A00_TM`), mientras que en ArcGIS (`consulta_paraderos_zonales`) la columna `cenefa` viene limpia (`001A00`).

El cruce funciona en dos capas:

1. **En compilación (`build_gtfs_index.py`):** si `stop_code` termina exactamente en `_TM`, se recorta (`001A00_TM` -> `sitp:001A00`).
2. **En _runtime_ (`resolveStopLocation()` en `TransitRouteIndex.kt`):** existen ~19 bahías de alimentador/estación que terminan en sufijos como `_TM1`, `_TM2` o `_TM.` (ej. `sitp:212A13_TM1`, `sitp:073A07_TM.`). Si el `stopKey` exacto no aparece en el mapa de ubicaciones de ArcGIS y contiene `_`, se intenta resolver la cenefa base antes del primer `_` (`sitp:073A07_TM.` -> `sitp:073A07`).

### filtrado de paraderos SITP sin rutas

ArcGIS publica paraderos históricos, fuera de servicio o sin rutas asignadas en el GTFS vigente. `filterSitpStopsWithRoutes()` (en `TransitSelectionModels.kt`, aplicado en `MapVM.kt`) deja visibles únicamente los paraderos que tienen al menos una ruta en `TransitRouteIndex.routesAt(sitpStopKey(stop.cenefa))`. Así no aparecen puntos muertos en el mapa ni en búsqueda.

---

## 4. esquemas de vagones <-> estaciones TM

En ArcGIS, `consulta_esquemas_estaciones.idestacion` **no es igual** a `consulta_estaciones_troncales.numero_estacion` (ni a `objectid`). Por eso `linkSchemaIdsToStations()` en `TransitGeoJson.kt` cruza ambos datasets agrupando polígonos por `idestacion` y resolviendo la estación en dos pasos:

1. **Nombre normalizado exacto:** minúsculas, sin tildes/ñ y sin caracteres no alfanuméricos (`"Calle 72"` -> `"calle72"`).
2. **Fallback espacial:** si el nombre difiere entre tablas, toma la estación activa más cercana al centroide promedio de los polígonos del grupo dentro de un umbral de `0.0045°` (~500 m en Bogotá).

Una vez enlazado, todos los polígonos y etiquetas de vagón (`A`, `B`, `C`...) heredan el `stationKey` canónico (`tm:<numero>`).

---

## 5. estaciones TM <-> letra de zona troncal (`A`..`M`)

`resolveStationZoneLetter()` en `TransitGeoJson.kt` determina la letra/color de zona de cada estación:

1. Primero cruza `tm_stations.trunkId` (`id_trazado_troncal`) contra `tm_trunk_lines.letter` (`letra_trazado_troncal`).
2. Si el `trunkId` no cruza, aplica fallback determinista por `troncal_estacion`:
   - `Autonorte` -> `B`, `Suba` -> `C`, `Calle 80` -> `D`, `Calle 6` -> `E`, `Americas`/`TZ022` -> `F`, `Soacha` -> `G`, `Tunal` -> `H`, `Eje Ambiental` -> `J`, `Calle 26` -> `K`.
   - `Caracas` -> `A` si `lat >= 4.596`, si no `H`.
   - `NQS` -> `E` si `lat >= 4.598`, si no `G`.
   - `Cr 7-10` -> `M` si `stationNumber == "10009"`, si no `L`.

---

## 6. recorte de `polylines` GTFS con coordenadas de ArcGIS

Cuando se dibuja un tramo entre dos paradas (`fromStopKey` -> `toStopKey`), `clipSegmentPolyline()` en `TransitRouteIndex.kt` cruza la `polyline` del GTFS con las coordenadas de ArcGIS:

1. Resuelve `fromLoc` y `toLoc` con `resolveStopLocation()` (soporta sufijos `_TM*`).
2. Si un extremo es una bahía que solo existe en GTFS y tampoco tiene cenefa base en ArcGIS (como `sitp:212A13_TM1` cuando no existe `212A13`), `interpolateStopLocationFromRoute()` interpola un ancla usando el punto medio de sus vecinos inmediatamente anterior y siguiente en `route.stops` que sí tengan coordenada en ArcGIS.
3. Proyecta ortogonalmente `fromLoc` y `toLoc` sobre los segmentos de la `polyline` (con umbral máximo de `650 m` de distancia y pequeña penalización de arco `0.005` para evitar vueltas innecesarias en rutas en bucle) y conserva todos los vértices intermedios de las calles.

---

## 7. preparación para datos en tiempo real (GTFS-RT / TransMilenio)

Aunque la vista de buses en tiempo real aún está pendiente, el cruce ya dejó dos ganchos listos en `TransitRouteIndex.kt`:

- `TransitRoute.gtfsRouteIds`: guarda **todos** los `route_id` originales fusionados (hábil, fin de semana, Ciclovía).
- `TransitRouteIndex.routeByGtfsId`: mapa inverso `gtfs_route_id -> TransitRoute` para vincular posiciones de vehículos directo a la ruta pintada en el mapa sin re-mapear nombres.

[siguiente: 05-problemas-conocidos.md ->](05-problemas-conocidos.md)
