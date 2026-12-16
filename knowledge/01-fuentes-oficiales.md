# 01 — fuentes oficiales de datos

[<- volver al índice](README.md) | [siguiente: datasets ArcGIS ->](02-arcgis-datasets.md)

Resumen de los servidores públicos de TransMilenio S.A. y la Alcaldía de Bogotá donde se publican los datos geográficos y de rutas. Ninguno requiere API key para consultas de lectura.

---

## 1. servidor ArcGIS REST de TransMilenio (fuente viva en la app)

- **URL base:** `https://gis.transmilenio.gov.co/arcgis/rest/services`
- **Formato:** ArcGIS REST API (`f=json`, `f=pjson` para inspeccionar esquemas, `f=geojson` para geometrías).
- **Uso en la app:** es la fuente de verdad en vivo para geometría y catálogo físico (estaciones troncales, esquemas/vagones 3D, trazados de troncales, paraderos SITP y polígonos de zonas).

Carpetas relevantes en el directorio REST:

- `Troncal/` -> estaciones troncales, esquemas de vagones/plataformas, trazados de troncales, equivalencias de estaciones, conexiones y rutas troncales.
- `Zonal/` -> paraderos zonales SITP (`consulta_paraderos_zonales`), relación paradero-ruta (`consulta_paraderos_rutas`) y rutas zonales (`consulta_rutas_zonales`).
- `Tecnica/` -> polígonos oficiales de las zonas SITP (`consulta_zonas_SITP_nuevas`) con colores hexadecimales.
- `ConsultaSubgerenciaPlanificacionSITP/` -> capas de planificación (útiles para inspección; no se consumen en producción).
- `GTFS_dinamicos/` -> contiene servicios como `RH_TRONCAL/FeatureServer` (referencia histórica/operativa; _no_ es un feed GTFS-RT de buses en vivo).

Para explorar carpetas y capas desde terminal sin armar URLs a mano, usar [`query_arcgis.py`](scripts/README.md#4-query_arcgispy).

---

## 2. GTFS estático oficial (Datos Abiertos Bogotá + GCS)

Los horarios, secuencias de paradas y `shapes` de rutas se publican en el portal de Datos Abiertos de Bogotá vía CKAN, y los archivos `.zip` viven en un _bucket_ público de Google Cloud Storage administrado por TransMilenio:

- **Página del dataset:** `https://datosabiertos.bogota.gov.co/dataset/especificacion-gtfs-general-transport-feed-specification-sitp`
- **API CKAN (metadatos y URLs actualizadas):**
  ```
  https://datosabiertos.bogota.gov.co/api/3/action/package_show?id=especificacion-gtfs-general-transport-feed-specification-sitp
  ```
- **Host real de los ZIPs (CKAN/GCS):** `https://storage.googleapis.com/gtfs-estaticos/<archivo>.zip`
- **Descarga diaria directa (portal GTFS-RT):** `https://gtfs.transmilenio.gov.co/GTFS.zip` (se actualiza a diario ~04:20 hora Bogotá).
  - Snapshot actual usado por la app: `GTFS_20261216.zip` (`1,053` rutas compiladas).
  - Históricos observados en GCS: `GTFS-2022-10-13.zip`, `GTFS-2022-11-23.zip`, `GTFS-2023-10-01.zip`, `GTFS-2024-02-21.zip`, `GTFS_20260929.zip`.

> [!Note]
> El ZIP oficial descomprimido pesa más de 620 MB (solo `stop_times.txt` supera los 575 MB con ~9.4 millones de filas). Por eso nunca se descarga directo en el teléfono: se compila _offline_ con [`build_gtfs_index.py`](scripts/README.md#2-build_gtfs_indexpy) a un índice compacto de ~1.2 MB (`transit_gtfs_index.json`).

---

## 3. portal ArcGIS Hub de TransMilenio (descubrimiento)

- **Hub:** `https://datosabiertos-transmilenio.hub.arcgis.com`
- **Catálogo JSON:** `https://datosabiertos-transmilenio.hub.arcgis.com/api/v3/datasets?filter%5Bcatalog%5D=true&page%5Bsize%5D=40`
- **ArcGIS Online org / owner:** `orgid: f129771993354498a93f957a939e8598`, `owner: AdministradorGisTransmi`.

Sirve para descubrir cuando TransMilenio publica capas nuevas o cambia el nombre de algún servicio. Los datasets de ahí terminan apuntando al mismo `gis.transmilenio.gov.co` o a descargas GeoJSON estáticas.

---

## 4. otras fuentes oficiales inspeccionadas (no usadas hoy)

Se revisaron durante la investigación y vale la pena tenerlas en el radar por si más adelante se necesitan (por ejemplo para horarios o tiempo real):

- `Troncal/consulta_rutas_troncales/FeatureServer/0` -> horarios textuales (`horario_lunes_viernes`), origen/destino y estado (`estado_ruta_troncal = 'OPERATIVA'`).
- `Zonal/consulta_paraderos_rutas/FeatureServer/0` -> tabla plana `cenefa` <-> `ruta` con campo `orden` y `modulo`. Útil como verificación secundaria, aunque el GTFS ya trae todo unificado con `shapes`.
- `Troncal/consultaEquivalenciaEstaciones/FeatureServer/0` -> equivalencias entre `nombre_estacion`, `nombrenodo` y `etiquetano`.
- `https://api.buscador-rutas.transmilenio.gov.co/api/v1/estaciones/listar` -> backend del buscador web oficial de TransMilenio (`buscador-rutas.transmilenio.gov.co`).
- `https://serviciosgis.catastrobogota.gov.co/arcgis/rest/services/movilidad/transportepublico/MapServer` -> espejo/capas de movilidad en Catastro Bogotá.

---

## resumen de quién manda sobre qué

| Dato | Fuente oficial usada | Cuándo se actualiza |
| :--- | :--- | :--- |
| Estaciones TM, vagones 3D, troncales, paraderos SITP, zonas | `gis.transmilenio.gov.co` (ArcGIS REST) | En vivo desde la app, solo si cambia el _fingerprint_ |
| Rutas, secuencias de paradas, vagón de abordaje, geometría de recorridos | `gtfs.transmilenio.gov.co/GTFS.zip` / `gtfs-estaticos` | Compilado _offline_ en `transit_gtfs_index.json` |
| Posición de buses y atrasos en tiempo real | `gtfs.transmilenio.gov.co` (`positions.pb`, `tripupdates.pb`) | Cada 26 s en vivo bajo demanda (ver [06-gtfs-realtime.md](06-gtfs-realtime.md)) |

[siguiente: 02-arcgis-datasets.md ->](02-arcgis-datasets.md)
