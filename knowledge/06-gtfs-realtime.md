# 06 — GTFS-Realtime oficial y contrato de servidor _proxy_

[<- problemas conocidos](05-problemas-conocidos.md) | [índice](README.md)

Documentación de los _feeds_ oficiales en tiempo real de **TransMilenio S.A.**, lo que realmente traen (y lo que viene vacío), prefijos verificados de color de flota, medidas de consumo de datos y el contrato HTTP que debe cumplir un servidor _proxy_ custom para filtrar por ruta y reducir el tráfico en un ~99%.

---

## 1. _endpoints_ oficiales (`gtfs.transmilenio.gov.co`)

El portal oficial de tiempo real es público, sin API key y publicado bajo **CC BY-SA 4.0** (ver `NOTICE`).

- `https://gtfs.transmilenio.gov.co/manifest.json` -> metadatos del portal, fecha de publicación y cadencia declarada (`"Cada 26 segundos"`).
- `https://gtfs.transmilenio.gov.co/GTFS.zip` -> GTFS estático actualizado a diario (~04:20 hora Bogotá). Permite mantener los `route_id` alineados con el tiempo real sin depender de que CKAN actualice el enlace.
- `https://gtfs.transmilenio.gov.co/positions.pb` -> posiciones GPS de los buses activos (`FeedMessage` GTFS-RT v2.0).
- `https://gtfs.transmilenio.gov.co/tripupdates.pb` -> actualizaciones de viaje y atraso/adelanto respecto al horario (`arrival.delay`).
- `https://gtfs.transmilenio.gov.co/alerts.pb` -> alertas de servicio activas (~5.6 KB, ~20–25 alertas).

### limitaciones reales del servidor oficial

Se probaron varios mecanismos HTTP contra `gtfs.transmilenio.gov.co`:

- **Sin filtro por ruta:** parámetros como `?route_id=...` o `?routes=...` se ignoran; siempre entrega toda la flota de Bogotá (~6,000–6,500 buses en hora pico).
- **Sin `gzip` / `brotli`:** responde sin `Content-Encoding` aunque el cliente envíe `Accept-Encoding: gzip`.
- **Sin `ETag` ni `Last-Modified`:** responde `Cache-Control: no-store`.
- **`Range` bloqueado:** cualquier cabecera `Range` devuelve `403 Forbidden`.
- **`HEAD` sí funciona:** devuelve `200 OK` con `Content-Length` en bytes, lo que permite saltar descargas repetidas cuando el _snapshot_ del servidor aún no cambió.

---

## 2. campos reales en `positions.pb` y `tripupdates.pb`

Inspección directa sobre capturas reales en producción:

### `positions.pb` (~210 KB valle / ~700 KB hora pico)

- `header.gtfs_realtime_version` -> `"2.0"`
- `header.timestamp` -> _epoch_ en segundos de publicación del _snapshot_.
- `trip.trip_id`, `trip.route_id`, `trip.start_time`, `trip.start_date` -> presentes en casi todos los buses; `trip.route_id` cruza directo contra `TransitRoute.gtfsRouteIds`.
- `position.latitude` / `position.longitude` -> presentes (`float` IEEE 754).
- `position.bearing` y `position.speed` -> **siempre vacíos / 0**. La app infiere velocidad (`Δs / Δt`) y dirección entre dos sondeos consecutivos sobre la _polyline_ de la calle.
- `current_stop_sequence` / `stop_id` -> presentes.
- `timestamp` -> _epoch_ del reporte GPS individual del bus (suele ir 20–60 s detrás de la hora actual).
- `vehicle.id` -> identificador único del vehículo.
- `vehicle.label` -> código de móvil oficial (ej. `Z93-4010`, `Z37-1204`, `T10620`).
- `vehicle.license_plate` -> placa real del vehículo (ej. `JTQ964`).
- `current_status` y `occupancy_status` -> **ausentes** (no se publican).

### `tripupdates.pb` (~243 KB valle / ~830 KB hora pico)

- `trip` + `vehicle` -> permiten cruzar cada actualización por `vehicle.id` o `trip.trip_id`.
- `stop_time_update[].arrival.delay` -> **presente en ~98.5% de los buses activos** (entero `int32` con signo en segundos):
  - `delay > 0` -> bus atrasado (ej. `+240` = `+4 min atrasado`).
  - `delay < 0` -> bus adelantado (ej. `-120` = `-2 min adelantado`).
  - `|delay| < 60` -> a tiempo.

---

## 3. colores reales de flota por agencia y prefijo `vehicle.label`

En SITP Zonal (`agency_id = 3`) la flota mezcla buses azules, verdes eléctricos y amarillos Euro VI. Por defecto se usa **azul SITP (`#1565C0`)**, y solo se sobreescribe donde el concesionario/prefijo en `vehicle.label` es 100% homogéneo:

| Agencia / prefijo | Color real | Hex base | Notas |
| :--- | :--- | :--- | :--- |
| `agency = 1` (Troncal) | Rojo TransMilenio | `#D32F2F` | Bus articulado/biarticulado |
| `agency = 6` (Dual) | Rojo + techo gris oscuro | `#C62828` / `#455A64` | Techo/cap superior gris en 3D |
| `agency = 2` (Alimentador) | Verde | `#2E7D32` | Alimentador estándar |
| `agency = 3` (`Z37`, `Z63`, `Z67`, `Z92`) | Verde eléctrico | `#2E7D32` / `#43A047` | La Rolita, Green Móvil, Mueve Usme |
| `agency = 3` (`Z93`) | Amarillo Euro VI | `#F9A825` / `#F57F17` | Gran Américas Usme |
| `agency = 3` (otros prefijos) | Azul SITP (defecto) | `#1565C0` | Flotas mixtas o estándar |
| `agency = 4` (Complementario) | Naranja | `#EF6C00` | — |
| `agency = 5` (Especial) | Vinotinto | `#7B1FA2` | — |
| `agency = 7` (TransMiCable) | Cian | `#00ACC1` | Cabina |

Implementado en `sharedUI/src/commonMain/kotlin/com/feraxhp/tlr/transit/realtime/BusLiveryResolver.kt`.

---

## 4. consumo de datos y optimizaciones en el cliente

Sin _proxy_, en hora pico una descarga completa de `positions.pb` pesa ~700 KB y `tripupdates.pb` ~830 KB (~2.5 MB/min si se pidieran ambos cada 26 s). Para bajar ese impacto sin perder funcionalidades, `LiveBusCoordinator` y `KtorTransitRealtimeApi` aplican:

- **Cero tráfico en reposo o segundo plano:** solo se hacen peticiones cuando hay una ruta o viaje activo visible y la pantalla `Map` está en primer plano (`ON_START` / `ON_STOP`). Comparar opciones de viaje sin entrar en modo viaje activo no genera tráfico.
- **Sincronización con el reloj oficial (`header.timestamp + 27 s`):** evita sondeos desfasados que bajan el mismo _snapshot_ dos veces.
- **Guardia `HEAD` por `Content-Length`:** en modo directo contra TransMilenio, consulta primero `HEAD` y omite el `GET` si `Content-Length` no cambió (con límite de 1 salto consecutivo por seguridad).
- **`tripupdates.pb` cada 2 ciclos (~52 s):** el atraso/adelanto cambia mucho más lento que la posición GPS.
- **Modo ahorro de datos (`dataSaverMode`, listo en `TransitRealtimeConfig`):** omite `tripupdates.pb` en los ciclos normales y lo descarga solo al tocar un bus puntual o cuando hay un viaje activo.

---

## 5. contrato HTTP para servidor _proxy_ custom

La app apunta por defecto a `https://gtfs.transmilenio.gov.co`, pero `TransitRealtimeConfig` y `TransitRealtimePreferences` ya soportan apuntar a un servidor _proxy_ propio (solo falta exponer los campos en la futura pantalla de Settings).

Un _proxy_ liviano (Cloudflare Worker, Go, Rust, Python o Node) que descargue los `.pb` de TransMilenio cada 26 s en memoria y filtre antes de responder baja cada respuesta de ~700 KB a **~1–3 KB** (~99.6% menos datos).

### rutas requeridas

| Método | Ruta | Descripción |
| :---: | :--- | :--- |
| `GET` | `<baseUrl>/positions.pb?routes=<id1>,<id2>,...` | Devuelve un `FeedMessage` GTFS-RT v2.0 con solo las entidades cuyo `vehicle.trip.route_id` esté en `routes`. |
| `GET` | `<baseUrl>/tripupdates.pb?routes=<id1>,<id2>,...` | Devuelve un `FeedMessage` GTFS-RT v2.0 con solo las entidades cuyo `trip_update.trip.route_id` esté en `routes`. |

### reglas del contrato

1. **Formato de respuesta:** binario estándar `application/x-protobuf` (exactamente el mismo esquema GTFS-RT v2.0 oficial), conservando `header.timestamp` original de TransMilenio para que la píldora de frescura de la app siga reflejando la hora oficial real.
2. **Parámetro `routes`:** lista separada por comas de `route_id` de GTFS ordenados alfabéticamente (ej. `?routes=1043,1044`). Si `routes` viene vacío u omitido, el servidor puede devolver el _feed_ completo o un `FeedMessage` vacío con `header` válido.
3. **Compresión HTTP:** respetar `Accept-Encoding: gzip` (y devolver `Content-Encoding: gzip`) cuando el cliente lo solicite.
4. **Caché condicional (`ETag` / `304`):** incluir cabecera `ETag` basada en `header.timestamp` + conjunto de rutas (ej. `W/"1765902100-1043,1044"`). Cuando el cliente envíe `If-None-Match` coincidente, responder `304 Not Modified` sin cuerpo.
5. **Códigos de error:** responder `502` / `503` si falla el _upstream_ de TransMilenio, o servir el último _snapshot_ válido manteniendo su `header.timestamp` original (la píldora de la app avisará automáticamente si los datos pasan a _Desactualizado_ o _No fiable_).

### activación en código

- `TransitRealtimeConfig.baseUrl` -> URL base del servidor custom sin `/` final (ej. `https://rt.mi-servidor.com`).
- `TransitRealtimeConfig.supportsRouteFiltering = true` -> activa automáticamente `?routes=...` y la validación `If-None-Match` / `304` (y desactiva la guardia `HEAD` innecesaria).
- `TransitRealtimePreferences` -> persiste `customBaseUrl`, `supportsRouteFiltering` y `dataSaverMode` en `Settings`.
