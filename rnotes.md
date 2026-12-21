## Qué hay de nuevo

- `*+` actualización automática del índice **GTFS** en 3 niveles para mantener al día los `route_id` rotados, rutas, horarios y festivos sin esperar a un nuevo APK
- `*+` respaldo directo de `~13 KB` contra `GTFS.zip` de TransMilenio (leyendo solo `calendar_dates.txt` y `routes.txt` por _streaming_ parcial) cuando GitHub Pages no está disponible o va atrasado
- `*+` píldora de aviso `Rutas posiblemente desactualizadas` en el mapa cuando fallan ambos orígenes estando con conexión, con reintento en un toque y opción para ocultarla
- `*+` nuevo apartado **Índice de rutas GTFS** en `Configuración -> Datos del sistema` con versión activa, fuente (`Incluido`, `GitHub Pages` o `Parche`), botón `Forzar` (solo rutas, sin re-bajar los 7.500 paraderos) y `Limpiar caché`
- `*+` _workflow_ diario independiente (`update-gtfs-index.yml`) con 4 ventanas programadas en hora Colombia (`4:30 a. m.`, `5:30 a. m.`, `7:30 a. m.` y `1:00 p. m.`) que publica el índice en GitHub Pages sin tocar ramas ni _Releases_
- `*!` refresco inmediato de buses en vivo al aterrizar una actualización o parche GTFS (limpiando `ETag`/`Content-Length`) para reflejar al instante los nuevos `route_id`
- `*!` reintento automático de sincronización al recuperar conexión (`offline -> online`) y corte GTFS incluido actualizado a `2026-12-21` (corrige rutas rotadas como `MK86`, `F19`, `C19`, `KZ63` y `P85-M85`)

---

### Actualización automática GTFS en 3 niveles

TransMilenio puede rotar los `route_id` numéricos de ciertas rutas en su publicación diaria de `GTFS.zip`, haciendo que buses en tiempo real dejen de coincidir con el índice incluido en el APK. Ahora la app resuelve esto en segundo plano con 3 niveles de respaldo:

1. **GitHub Pages (índice completo):** consulta `meta.json` (`~300 B`) y, si detecta una versión más reciente o un _hotfix_ del mismo día (`gtfsLastModified`), descarga el índice compacto completo (`~400 KB` gzip) y lo persiste localmente.
2. **Parche ligero directo (`~13 KB`):** si GitHub Pages falla o está desactualizado respecto a la fecha de hoy en Bogotá, consulta `manifest.json` de TransMilenio y abre un _stream_ parcial de `GTFS.zip` (con tope estricto de `512 KB`) para extraer únicamente `calendar_dates.txt` y `routes.txt`, parcheando en caliente los nuevos `route_id` y festivos sin bajar los `~115 MB` del ZIP completo.
3. **Alerta en pantalla:** si fallan ambos niveles estando con internet, aparece una píldora discreta en la parte superior del mapa avisando que las rutas pueden estar desactualizadas y ofreciendo reintentar al instante.

> [!note]
> Al recuperar la conexión después de estar _offline_ (túnel, sótano o modo avión), la app reintenta la sincronización automáticamente antes de mostrar la alerta.

---

### Control desde Configuración y buses en vivo

En `Configuración -> Datos del sistema` ahora aparece **Índice de rutas GTFS**, donde se puede consultar la fecha de corte activa, la fuente en uso y forzar una descarga real (con `Cache-Control: no-cache`) o limpiar la caché para volver al corte incluido en la app.

> [!tip]
> Si ya tienes una ruta abierta en el mapa cuando termina de descargarse un índice nuevo o un parche de `~13 KB`, los buses en vivo se refrescan solos de inmediato sin esperar al siguiente ciclo de actualización.

by @feraxhp

---
**Full Changelog**: https://github.com/feraxhp/tlr/compare/v1.6.0...v1.6.1
