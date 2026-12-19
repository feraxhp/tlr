# 03 — GTFS de TransMilenio e índice compacto

[<- datasets ArcGIS](02-arcgis-datasets.md) | [índice](README.md) | [siguiente: cruce de datos ->](04-cruce-de-datos.md)

El GTFS estático oficial de TransMilenio cubre todo el sistema integrado de Bogotá (Troncales, Duales, Alimentadores, SITP Urbano, Complementario, Especial y TransMiCable).

---

## 1. anatomía del ZIP oficial (`GTFS_20260929.zip`)

Contenido real inspeccionado en el snapshot actual:

| Archivo | Tamaño aprox. | Filas | Qué aporta al índice |
| :--- | ---: | ---: | :--- |
| `agency.txt` | 1 KB | 7 | Catálogo de las 7 agencias (`agency_id` 1..7) |
| `feed_info.txt` | 216 B | 1 | Vigencia (`20260101`..`20261231`) y publicador |
| `routes.txt` | 57 KB | 1,045 | `route_id`, `route_short_name`, `route_long_name`, `agency_id` |
| `stops.txt` | 646 KB | 8,314 | Estaciones padre (`155`), vagones hijos (`750`), paraderos SITP (`7,405`), cable (`4`) |
| `trips.txt` | 6.0 MB | 181,060 | Relación `trip_id` -> (`route_id`, `shape_id`, `service_id`) |
| `shapes.txt` | 43.5 MB | 926,501 | Geometría detallada de cada recorrido (`shape_id`) |
| `stop_times.txt` | 575.9 MB | 9,408,893 | Secuencia real de paradas (`stop_sequence`) por `trip_id` |
| `calendar.txt` / `calendar_dates.txt` | 2 KB | 7 / 133 | Calendarios y festivos (no se compilan todavía) |
| `frequencies.txt` / `fare_attributes.txt` | < 1 KB | 14 / 1 | Frecuencias de TransMiCable y tarifa base |

### códigos `agency_id` oficiales

| `agency_id` | Nombre en `agency.txt` | Etiqueta en app | Rutas en `routes.txt` |
| :---: | :--- | :--- | ---: |
| `1` | `Transmilenio-Troncal` | `TransMilenio` | 113 |
| `6` | `Transmilenio-Dual` | `Dual` | 31 |
| `7` | `TransMiCable` | `TransMiCable` | 1 *(ver [nota](05-problemas-conocidos.md#6-transmicable-c_1-se-omite-en-el-índice))* |
| `2` | `Transmilenio-Alimentadores` | `Alimentador` | 175 |
| `3` | `Zonal-Urbano` | `SITP` | 713 |
| `4` | `Zonal-Complementario` | `Complementario` | 8 |
| `5` | `Zonal-Especial` | `Especial` | 4 |

---

## 2. pipeline de compilación (`gtfs.zip` -> `transit_gtfs_index.json`)

```mermaid
flowchart LR
    Z["gtfs.zip (~625 MB descomprimido)"] --> S["stops.txt -> mapa stop_id a tm:/sitp: + vagon"]
    Z --> R["routes.txt -> metadatos y color por zona"]
    Z --> T["trips.txt -> shape mas frecuente por ruta"]
    T --> P1["stop_times.txt (pasada 1) -> contar paradas por trip"]
    P1 --> BEST["elegir el trip de mayor longitud por ruta"]
    BEST --> P2["stop_times.txt (pasada 2) -> secuencia ordenada"]
    BEST --> SH["shapes.txt -> Douglas-Peucker (~20 m) + Encoded Polyline"]
    S --> OUT["transit_gtfs_index.json (~1.2 MB)"]
    R --> OUT
    P2 --> OUT
    SH --> OUT
```

Detalles críticos del pipeline en [`build_gtfs_index.py`](scripts/build_gtfs_index.py):

1. **Selección del _trip_ completo (dos pasadas sobre `stop_times.txt`):** para cada ruta se elige primero el `shape_id` más frecuente en `trips.txt`, y entre todos los viajes con ese `shape_id` se elige el `trip_id` con **más paradas**. Esto evita tomar viajes _short-turn_ (salidas de patio o cortes) que aparecen de primeros en `trips.txt` (ver [05-problemas-conocidos.md](05-problemas-conocidos.md#1-viajes-truncados-short-turn-al-inicio-de-tripstxt)).
2. **Deduplicación consecutiva de paradas:** si un bus Troncal aparece en dos vagones seguidos de la misma estación padre, se colapsa para no duplicar `tm:<id>` consecutivo.
3. **Simplificación de geometría:** se aplica Douglas-Peucker iterativo con `eps = 0.00018°` (~20 metros en Bogotá) y se codifica con Google Encoded Polyline (precisión `1e5`, ~1.1 m). Baja 43 MB de `shapes.txt` a ~274 KB de strings manteniendo las esquinas reales de las calles.

---

## 3. esquema de `transit_gtfs_index.json`

Vive en `sharedUI/src/commonMain/composeResources/files/transit_gtfs_index.json` (~1,234 KB, `1,044` rutas):

```json
{
  "version": "20260929",
  "routes": [
    {
      "id": "10067",
      "s": "G47",
      "n": "Portal Sur",
      "a": 1,
      "c": "#38B2E6",
      "p": ["tm:9127|A - 2", "tm:9126|B - 1", "..."],
      "g": "o~dY~jpcM..."
    }
  ]
}
```

Significado de cada llave compacta:

- `id`: `route_id` original del GTFS (se conserva para empatar en el futuro con feeds GTFS-Realtime).
- `s`: `route_short_name` (código corto: `B12`, `KL304`, `16-7`, `5`).
- `n`: `route_long_name` (destino o corredor, espacios normalizados).
- `a`: `agency_id` numérico (`1`..`7`).
- `c`: color hexadecimal `#RRGGBB` resuelto por regla de zona/agencia.
- `p`: lista ordenada de tokens `stopKey` o `stopKey|wagonHint` (ej. `tm:7106|C - 2 ó 5`, `sitp:212A13`).
- `g`: `polyline` codificada (lat, lon a `1e5`). Al decodificar en Kotlin (`decodePolyline`) se invierte a `(lon, lat)` para GeoJSON/MapLibre.

---

## 4. reglas de color y extracción de vagones

El campo `route_color` que viene en el GTFS oficial es genérico (casi todo rojo o azul), así que el compilador resuelve el color oficial de señalización de Bogotá:

- `agency_id == 2` o patrón `^\d+-\d+[A-Z]?$` (Alimentador) -> `#43A047` (verde).
- `agency_id == 7` (TransMiCable) -> `#00ACC1` (cian).
- Prefijo de una letra de zona + dígito o guion (`B12`, `G47`, `A606`, `K328`) -> color de la letra `code[0]`.
- Prefijo bidireccional de dos letras de zona + dígito (`KL304`, `HA605`, `HB608`) -> color de la **segunda letra** `code[1]` (zona destino).
- `agency_id` `1` o `6` sin prefijo de zona (Rutas Fáciles `1`..`8`, Duales) -> `#D32F2F` (rojo TM).
- `agency_id == 4` (Complementario) -> `#F57C00` (naranja).
- `agency_id == 5` (Especial) -> `#8E24AA` (morado).
- Resto (SITP sin prefijo de zona) -> `#1976D2` (azul SITP).

Paleta de letras de zona (`A`..`M`):

| Letra | Zona / Troncal | Hex (GTFS) | Hex (`TransitZoneColors.kt`) |
| :---: | :--- | :---: | :---: |
| `A` | Caracas Centro / Neutra | `#0068B3` | `#20419A` |
| `B` | Autonorte / Usaquén | `#67B42F` | `#7AC143` |
| `C` | Suba | `#F3B71B` | `#FDBB30` |
| `D` | Calle 80 / Engativá | `#7455A2` | `#7A68AE` |
| `E` | NQS Central / Calle 6 | `#7A5230` | `#A87B4F` |
| `F` | Américas / Kennedy | `#E31E24` | `#E31B23` |
| `G` | NQS Sur / Bosa | `#38B2E6` | `#00A4E4` |
| `H` | Caracas Sur / Usme-Ciudad Bolívar | `#F18721` | `#F6891F` |
| `J` | Eje Ambiental | `#E45292` | `#D81B60` |
| `K` | Calle 26 / Fontibón | `#C9AE74` | `#CFAB7A` |
| `L` | Carrera 10 / San Cristóbal | `#00A99D` | `#00AAA6` |
| `M` | Carrera 7 | `#8D2C87` | `#E91E63` |

Para los vagones, en `stops.txt` los hijos de estaciones TM traen el hint al final del `stop_name` (ej. `"Calle 40 S. C - 2 ó 5"` -> `C - 2 ó 5`, `"Portal Norte T5A"` -> `T5A`). En `TransitRouteIndex.kt` además se limpian sufijos direccionales del GIS (`-nw`, `-ne`, `-sw`, `-se`).

---

## 5. fusión de variantes al cargar en memoria

En el GTFS de TransMilenio una misma ruta puede existir duplicada por calendario o desvío dominical (`"... Ciclovía"`), con distinto `route_id`.

Al cargar `transit_gtfs_index.json`, `mergeScheduleVariants()` en `TransitRouteIndex.kt`:

1. Agrupa por `(agencyId, shortName.uppercase(), longName sin sufijo "ciclovía")`.
2. Elige como primaria la variante regular (no-Ciclovía) con más paradas.
3. **Conserva todos los `route_id` originales** dentro de `TransitRoute.gtfsRouteIds` y construye el mapa inverso `routeByGtfsId`, de modo que un futuro feed GTFS-Realtime pueda empatar cualquier `route_id` (hábil, fin de semana o Ciclovía) contra la ruta visible en la app.
4. Rellena `wagonHint` faltantes desde las variantes secundarias sin alterar el orden de paradas.

[siguiente: 04-cruce-de-datos.md ->](04-cruce-de-datos.md)
