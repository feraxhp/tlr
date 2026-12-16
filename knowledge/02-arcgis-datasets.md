# 02 — datasets de ArcGIS REST

[<- fuentes oficiales](01-fuentes-oficiales.md) | [índice](README.md) | [siguiente: GTFS ->](03-gtfs-transmilenio.md)

La app consume exactamente **5 capas** de `https://gis.transmilenio.gov.co/arcgis/rest/services`, todas centralizadas en `TransmilenioApi.kt` y cacheadas en Room vía `TransitRepository.kt`.

---

## 1. resumen de los 5 endpoints

Todos se consultan con `outSR=4326` (WGS84, `[lon, lat]`) y `f=geojson` para descarga completa, o `f=json` con `outStatistics` para verificación de cambios.

| Dataset | Servicio relativo a `/arcgis/rest/services/` | Filtro `where` | `pageSize` | Tabla Room |
| :--- | :--- | :--- | ---: | :--- |
| Estaciones TM | `Troncal/consulta_estaciones_troncales/FeatureServer/0/query` | `numero_vagones_estacion > 0` | `500` | `tm_stations` |
| Esquemas / vagones | `Troncal/consulta_esquemas_estaciones/FeatureServer/0/query` | `secciontipo <> 'Externa' AND tipo <> 'Externa'` | `2000` | `tm_wagons` |
| Trazados troncales | `Troncal/consulta_trazados_troncales/FeatureServer/0/query` | `1=1` | `200` | `tm_trunk_lines` |
| Paraderos SITP | `Zonal/consulta_paraderos_zonales/MapServer/0/query` | `1=1` | `10000` | `sitp_stops` |
| Zonas SITP | `Tecnica/consulta_zonas_SITP_nuevas/FeatureServer/0/query` | `1=1` | `100` | `sitp_zones` |

> [!TIP]
> Fíjate que `consulta_paraderos_zonales` usa `MapServer/0` y no `FeatureServer/0` — ese detalle es del servidor de TransMilenio; cambiarlo a `FeatureServer` falla.

---

## 2. qué campos vienen en cada dataset

### a) `consulta_estaciones_troncales` -> `TmStationEntity`

Geometría: `Point` (`[lon, lat]`).

- `objectid` -> PK local (`objectId`).
- `numero_estacion` -> código numérico oficial de estación (`stationNumber`). Base para la llave canónica `tm:<numero>` (ver [04-cruce-de-datos.md](04-cruce-de-datos.md)).
- `nombre_estacion` -> nombre visible (`name`).
- `troncal_estacion` -> nombre de la troncal (`trunkLine`, ej. `Caracas`, `Autonorte`, `Calle 26`).
- `id_trazado_troncal` -> llave de cruce hacia `tm_trunk_lines` (`trunkId`).
- `ubicacion_estacion` -> dirección textual (`address`).
- `tipo_estacion` -> entero; `1` indica Portal (además se respalda verificando si `name` empieza por `Portal`).
- `numero_vagones_estacion` -> número de vagones operativos. El filtro `> 0` descarta estaciones en obra o proyectadas (ej. Av. 68).
- `biciestacion_estacion`, `biciparqueadero_estacion`, `capacidad_biciestacion_estacion` -> cualquiera activo (`"1"`, `1` o capacidad `> 0`) prende `hasBikeParking`.
- `componente_wifi` -> contiene `"SI"` (case-insensitive) -> `hasWifi`.

### b) `consulta_esquemas_estaciones` -> `TmWagonEntity`

Geometría: `Polygon` o `MultiPolygon` (se guarda el JSON crudo en `geometryJson` y se calcula el centroide del anillo exterior para etiquetas).

- `objectid` -> PK.
- `idestacion` -> ID interno de la tabla de esquemas (**ojo:** _no_ coincide con `numero_estacion` de `consulta_estaciones_troncales`; ver cómo se cruza en [04-cruce-de-datos.md](04-cruce-de-datos.md#4-esquemas-de-vagones--estaciones-tm)).
- `estacion`, `troncal` -> nombre de estación y troncal.
- `secciontipo`, `tipo` -> **únicas columnas confiables** para clasificar el polígono.
- `nombre` -> se pide en `outFields` pero se ignora para clasificar porque viene desalineada en el GIS oficial (ver [05-problemas-conocidos.md](05-problemas-conocidos.md)).
- `id_vagon`, `id_plataforma` -> IDs internos de vagón/plataforma.

Clasificación de secciones arquitectónicas (6 categorías):

- `wagon`: vagón de abordaje (`vagon` en `tipo` o `secciontipo`, absorbiendo typos como `Vagonq`, `Vagon2`). Su número (`Vagon 1`, `Vagon 2`...) se convierte en letra oficial (`A`, `B`, `C`...). Extrusión 3D: `4.2 m`.
- `platform`: plataforma de portal/alimentadores (`plataforma`). Extrusión: `4.8 m`.
- `building`: edificio principal de portal (`edificio`, `edifcio`). Extrusión: `6.5 m`.
- `entrance`: vestíbulos, torniquetes y accesos (`entrada`, `conexa`, `coneaxa`, `conesxa`). Extrusión: `3.6 m`.
- `walkway`: pasarelas/transiciones cubiertas entre vagones (`transicion`, `transicionq`). Extrusión: `2.2 m`.
- `tunnel`: túneles de conexión inter-troncal (`conexion`, `conxion`). Extrusión: `0.0 m` (plano).

El filtro `secciontipo <> 'Externa' AND tipo <> 'Externa'` descarta polígonos de entorno exterior que no son infraestructura de la estación.

### c) `consulta_trazados_troncales` -> `TmTrunkLineEntity`

Geometría: `LineString` / `MultiLineString` (`geometryJson`).

- `id_trazado_troncal` -> llave de cruce con `tm_stations.trunkId`.
- `nombre_trazado_troncal`, `troncal`, `tipo_trazado` -> metadatos del corredor.
- `letra_trazado_troncal` -> letra oficial de zona troncal (`A`..`M`), normalizada a mayúsculas.

### d) `consulta_paraderos_zonales` -> `SitpStopEntity`

Geometría: `Point` (`[lon, lat]`). Si la geometría llegara vacía, se usa fallback de los atributos `longitud`/`latitud` validando que caigan dentro de Bogotá (`lon` en `-75.0..-73.0`, `lat` en `3.5..5.5`).

- `objectid` -> PK.
- `cenefa` -> código único del paradero (ej. `001A00`, `212A13`). Base de la llave `sitp:<CENEFA>`.
- `nombre` -> nombre del paradero.
- `direccion_bandera` -> dirección física en la bandera del paradero.
- `localidad` -> localidad de Bogotá.
- `zonas_nuevas` -> zona operativa SITP.

### e) `consulta_zonas_SITP_nuevas` -> `SitpZoneEntity`

Geometría: `Polygon` / `MultiPolygon` (`geometryJson` + centroide en `centerLon`/`centerLat`).

- `letra` -> letra de zona SITP (9 zonas zonales: `A`, `B`, `C`, `D`, `F`, `G`, `H`, `K`, `L`).
- `nombre`, `zona` -> nombre descriptivo (`Usaquén`, `Suba`, `Engativá`, etc.).
- `color_hexadecimal` -> color oficial de la zona (reflejado en `TransitZoneColors.kt`).

---

## 3. estrategia de sincronización con _fingerprints_ (`outStatistics`)

Bajar los 5 datasets completos cada vez que se abre la app sería lento y gastaría datos innecesariamente (~7,400+ paraderos SITP y cientos de polígonos). En su lugar, `TransitRepository.syncIfNeeded()` manda 5 queries paralelos con `outStatistics` (~200–300 bytes cada uno) y compara el string resultante contra `TransitSyncMetadata` (guardado en `Settings`):

```
ArcGIS outStatistics (~250 B c/u)
        |
        +--> igual al fingerprint local y tabla Room no vacía -> skip (0 descargas)
        +--> distinto o tabla vacía (o force=true)            -> descarga GeoJSON paginado y reemplaza tabla
```

No todas las capas tienen columna `last_edited_date`, así que hay 3 fórmulas de _fingerprint_:

- `tm_stations`, `tm_trunk_lines`, `sitp_zones` -> `max(last_edited_date)` + `count(objectid)`.
- `tm_wagons` -> `count(objectid)` + `max(objectid)` + `sum(area_m2)` (detecta altas, bajas y cambios de geometría sin `last_edited_date`).
- `sitp_stops` -> `count(objectid)` + `max(objectid)` + `sum(latitud)` + `sum(longitud)` (detecta paraderos nuevos, eliminados o reubicados).

> [!Note]
> Los prefijos `v1:`, `v3:`, `v4:` en el _fingerprint_ se suben manualmente cuando cambia el filtro `where` o el parseo en `TransmilenioApi.kt`, forzando un re-sync limpio en dispositivos que ya tenían caché viejo.

---

## 4. paginación GeoJSON en ArcGIS

ArcGIS corta las respuestas según el `maxRecordCount` configurado en el servidor (típicamente 1,000 o 2,000 registros, incluso si pides `resultRecordCount=10000`). El loop en `fetchAllGeoJsonFeatures`:

1. Arranca en `resultOffset = 0`.
2. Pide `resultRecordCount = pageSize`, `outSR = 4326`, `f = geojson`.
3. Revisa `exceededTransferLimit` tanto en la raíz del JSON como dentro de `properties.exceededTransferLimit` (ArcGIS cambia su ubicación según la versión del servidor).
4. Si `exceededTransferLimit == true` y llegaron features, incrementa `offset += features.size` y repite.

[siguiente: 03-gtfs-transmilenio.md ->](03-gtfs-transmilenio.md)
