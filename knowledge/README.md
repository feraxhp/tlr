# knowledge — datos de TransMilenio, ArcGIS y GTFS

Base de conocimiento técnico sobre las fuentes oficiales de datos de **TransMilenio S.A.** y **SITP**, cómo viene estructurada cada fuente, cómo se cruzan entre sí y qué herramientas CLI se usan para consultarlas o regenerar el índice de rutas.

Todo lo documentado acá sale directo de fuentes oficiales (sin APIs de terceros).

---

## índice

- [01-fuentes-oficiales.md](01-fuentes-oficiales.md) -> de dónde salen los datos (ArcGIS REST, Datos Abiertos Bogotá CKAN, Google Cloud Storage y servicios secundarios explorados).
- [02-arcgis-datasets.md](02-arcgis-datasets.md) -> los 5 datasets oficiales de `gis.transmilenio.gov.co`: _endpoints_, filtros SQL, campos, paginación GeoJSON y _fingerprints_ con `outStatistics`.
- [03-gtfs-transmilenio.md](03-gtfs-transmilenio.md) -> anatomía del GTFS estático oficial, agencias (`1`..`7`), formato compacto de `transit_gtfs_index.json`, colores por zona y fusión de variantes de horario.
- [04-cruce-de-datos.md](04-cruce-de-datos.md) -> cómo se unen ArcGIS y GTFS: llaves canónicas (`tm:` / `sitp:`), `TM_ALIASES`, sufijos `_TM`, cruce de vagones 3D, filtrado de paraderos y recorte de `polylines`.
- [05-problemas-conocidos.md](05-problemas-conocidos.md) -> rarezas y bugs reales de los datos oficiales que ya se toparon (viajes _short-turn_ al inicio del GTFS, typos en ArcGIS, estaciones sin vagones, TransMiCable, etc.).
- [06-gtfs-realtime.md](06-gtfs-realtime.md) -> _feeds_ oficiales en tiempo real (`positions.pb`, `tripupdates.pb`), campos reales, colores de flota por prefijo, consumo de datos y contrato HTTP del servidor _proxy_ custom.
- [scripts/README.md](scripts/README.md) -> herramientas CLI en Python estándar para descargar, compilar, auditar el GTFS y consultar ArcGIS.

---

## mapa rápido: qué mirar según lo que se necesite

| Necesidad | Ir a |
| :--- | :--- |
| Ver URLs oficiales y portales de descarga | [01-fuentes-oficiales.md](01-fuentes-oficiales.md) |
| Entender qué campos devuelve ArcGIS o cómo se sincroniza en Room | [02-arcgis-datasets.md](02-arcgis-datasets.md) |
| Actualizar `transit_gtfs_index.json` cuando salga un GTFS nuevo | [scripts/README.md](scripts/README.md) + [03-gtfs-transmilenio.md](03-gtfs-transmilenio.md) |
| Entender por qué una estación/paradero no cruza con una ruta | [04-cruce-de-datos.md](04-cruce-de-datos.md) + [05-problemas-conocidos.md](05-problemas-conocidos.md) |
| Consultar tiempo real oficial o montar un _proxy_ filtrador | [06-gtfs-realtime.md](06-gtfs-realtime.md) |
| Inspeccionar una ruta o paradero puntual desde terminal | [scripts/README.md](scripts/README.md) |

---

## archivos del código directamente relacionados

- `sharedUI/src/commonMain/kotlin/com/feraxhp/tlr/transit/remote/TransmilenioApi.kt` -> cliente HTTP de los 5 datasets de ArcGIS REST.
- `sharedUI/src/commonMain/kotlin/com/feraxhp/tlr/transit/realtime/` -> decodificador protobuf GTFS-RT, cliente Ktor (directo y _proxy_), resolución de colores de flota, _road-snapping_, predicción y coordinación de sondeo.
- `sharedUI/src/commonMain/kotlin/com/feraxhp/tlr/transit/TransitRepository.kt` -> sincronización por _fingerprints_ contra Room.
- `sharedUI/src/commonMain/kotlin/com/feraxhp/tlr/transit/TransitRouteIndex.kt` -> carga de `transit_gtfs_index.json`, llaves canónicas, decodificación y recorte de `polylines`.
- `sharedUI/src/commonMain/kotlin/com/feraxhp/tlr/transit/TransitGeoJson.kt` -> cruce de esquemas de vagones, zonas y generación de GeoJSON.
- `sharedUI/src/commonMain/kotlin/com/feraxhp/tlr/map/style/TransitZoneColors.kt` -> paleta oficial de zonas `A`..`M`.
- `sharedUI/src/commonMain/composeResources/files/transit_gtfs_index.json` -> snapshot compilado del GTFS embebido en la app (~1.2 MB).
