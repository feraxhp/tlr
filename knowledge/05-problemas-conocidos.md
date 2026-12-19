# 05 — problemas conocidos y gotchas de los datos

[<- cruce de datos](04-cruce-de-datos.md) | [índice](README.md) | [herramientas CLI ->](scripts/README.md)

Bitácora de inconsistencias reales encontradas en el GTFS y en el servidor ArcGIS de TransMilenio, por qué rompían cosas y cómo quedaron resueltas (o qué sigue abierto).

---

## 1. viajes truncados (_short-turn_) al inicio de `trips.txt`

**Qué pasó:** una versión inicial del compilador tomaba el _primer_ `trip_id` que aparecía en `trips.txt` para cada `route_id`. En el GTFS de TransMilenio, varias rutas tienen como primer registro un viaje corto (salida de patio o corte parcial) en lugar del recorrido completo.

- **Impacto real:** 44 rutas quedaron truncadas en el índice, incluyendo `KL304`, `KA332`, `HB608`, `P39`, `L328` y `Ruta Fácil 5`. Por ejemplo, `KL304` no aparecía en `Br. El Charco` ni conectaba con `K328`.
- **Solución:** [`build_gtfs_index.py`](scripts/build_gtfs_index.py) hace dos pasadas sobre `stop_times.txt`: primero cuenta paradas de todos los viajes del `shape_id` principal y elige el `trip_id` con **máxima cantidad de paradas**.
- **Cómo verificarlo:** `python3 knowledge/scripts/audit_gtfs_index.py --route KL304` o revisar rutas con `<= 2` paradas en el resumen general.

---

## 2. columnas sucias y typos en `consulta_esquemas_estaciones`

**Qué pasó:** en la tabla oficial de esquemas/vagones 3D de ArcGIS:

- La columna `nombre` viene desalineada por un _join_ roto aguas arriba — usarla para clasificar vagones/accesos produce resultados falsos.
- Las columnas `secciontipo` y `tipo` tienen errores de digitación en el propio servidor oficial: `Vagonq`, `Vagon2`, `Edifcio`, `Coneaxa`, `Conesxa`, `Transicionq`, `Conxion`.
- También incluye polígonos con `secciontipo = 'Externa'` / `tipo = 'Externa'` que corresponden a áreas exteriores y tapan el mapa.

**Solución:** `TransmilenioApi.kt` filtra `secciontipo <> 'Externa' AND tipo <> 'Externa'` directo en el `where` de ArcGIS e ignora `nombre` al clasificar, absorbiendo todos esos typos en `classifySectionCategory()`.

---

## 3. estaciones proyectadas o en obra en `consulta_estaciones_troncales`

**Qué pasó:** el servicio oficial mezcla estaciones operativas con estaciones en construcción o proyectadas (por ejemplo, de la Troncal Avenida 68 / `TZ022`) que llegan con `numero_vagones_estacion = 0` o `NULL`.

**Solución:** filtro `where = "numero_vagones_estacion > 0"` en la consulta de ArcGIS y doble chequeo `it.wagonCount > 0` al armar el GeoJSON.

---

## 4. bahías SITP con sufijos `_TM1`, `_TM2`, `_TM.` que no están en ArcGIS

**Qué pasó:** en el GTFS hay `19` claves de paraderos SITP/alimentador con sufijos distintos a `_TM` (ej. `sitp:212A13_TM1`, `sitp:073A07_TM.`). Como ArcGIS solo publica la cenefa base (o a veces ni siquiera existe esa bahía interna en `consulta_paraderos_zonales`), dos cosas fallaban:

1. Transbordos legítimos que pasan por esa bahía (ej. `KL304 -> K328` en `sitp:212A13_TM1`) no encontraban coordenada para recortar la `polyline`.
2. Si se dibujaba una línea recta entre paradas o fallaba el recorte, la ruta cortaba edificios o desaparecía.

**Solución:**
- `resolveStopLocation()` intenta primero la clave exacta y luego la cenefa base antes del `_`.
- Si ni la base existe en ArcGIS, `interpolateStopLocationFromRoute()` en `TransitRouteIndex.kt` interpola un ancla usando el punto medio de los vecinos ubicados a lo largo de `route.stops`, manteniendo el recorte pegado a la `polyline` real de las calles.

---

## 5. paraderos SITP sin ninguna ruta asignada

**Qué pasó:** `consulta_paraderos_zonales` devuelve paraderos que no son servidos por ninguna ruta del GTFS actual (paraderos desactivados o rezagados entre cortes GIS/GTFS).

**Solución:** `filterSitpStopsWithRoutes()` oculta cualquier paradero SITP cuya `sitp:<CENEFA>` no tenga rutas en `TransitRouteIndex`.

---

## 6. TransMiCable (`C_1`) se omite en el índice *(abierto)*

**Qué pasa:** `routes.txt` tiene `1,045` rutas pero `transit_gtfs_index.json` queda con `1,044`. La única ruta que falta es `C_1` (`CABLE` — `Tunal || Mirador del Paraiso`, `agency_id = 7`).

**Por qué:** en `stops.txt` las 4 estaciones de TransMiCable vienen sin `location_type == "1"`, sin `parent_station` y con `stop_code` vacío, así que el mapeo `stop_to_canonical` en `build_gtfs_index.py` las ignora y la ruta queda sin paradas válidas. Además sus horarios vienen en `frequencies.txt`.

Si más adelante se quiere incluir TransMiCable en el índice, toca mapear esas 4 paradas (por `stop_id` directo, ej. `cable:<stop_id>` o cruzándolas con sus coordenadas `stop_lat`/`stop_lon`).

---

## 7. `exceededTransferLimit` cambia de lugar en GeoJSON de ArcGIS

Dependiendo de la capa/versión del servidor ArcGIS, la bandera de paginación `exceededTransferLimit` puede venir en la raíz del GeoJSON o anidada dentro de `properties.exceededTransferLimit`. `TransmilenioApi.kt` revisa ambos lugares; si se escribe un cliente nuevo en Python o Kotlin, hay que chequear los dos para no quedarse con páginas incompletas.

---

## 8. `MapServer` vs `FeatureServer` en paraderos SITP

Cuatro de los cinco datasets usan `/FeatureServer/0/query`, pero `Zonal/consulta_paraderos_zonales` está expuesto como `/MapServer/0/query`. No asumir `FeatureServer` para capas nuevas sin inspeccionar primero con `query_arcgis.py --catalog`.

---

## 9. rutas duplicadas por transición a recorridos ida/vuelta (`||`) y acentos NFD

**Qué pasa:** en `routes.txt` coexisten la ruta completa en formato ida/vuelta con `||` (ej. `16-7` `13784` `La Estancia || Portal Eldorado`, `28` paradas) y variantes parciales de un solo sentido o corte de patio (ej. `13785` `Portal Eldorado` y `13786` `La Estancia`). Al cruzar contra `positions.pb` en vivo, **TransMilenio solo reporta buses en el `route_id` completo con `||`** (`58/58` casos activos; `0` buses en las variantes parciales), así que seleccionar la variante corta parecía una ruta "sin buses".

Además, varias variantes duplicadas solo difieren en normalización Unicode (ej. `Portal Américas` NFC vs `Portal Américas` NFD, o `Estación` vs `Estación`).

**Solución:** `TransitRouteIndex.kt` normaliza marcas diacríticas combinadas (NFC/NFD) y absorbe en `absorbSubsumedLoopVariants()` tanto las medias vueltas no-`||` (con `>= 70%` de sus paradas contenidas en una ruta `||` más larga de la misma agencia y código) como los cortes cortos `||` que comparten extremo (`>= 85%` de solapamiento), **preservando todos los `gtfsRouteIds` absorbidos** para que ningún bus en tiempo real se pierda sin importar qué `route_id` emita TransMilenio. No fusiona rutas entre agencias distintas (ej. `C15` troncal vs `C15` SITP) ni pares direccionales independientes más largos que un corto `||` (ej. `T26`).

