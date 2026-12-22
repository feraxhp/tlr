## Qué hay de nuevo

- `*+` optimización del APK de _release_ (`~76 MB` -> `~15 MB`, **-80 %**) activando `R8`, compresión de librerías nativas `.so`, filtrado de idiomas (`es`, `en`) y empaquetado exclusivo para arquitecturas ARM (`arm64-v8a` y `armeabi-v7a`)
- `*+` soporte para **horarios partidos** (rutas de hora pico como `B27`, `H27`, `B46`, `S46`, `C30`, `G30`, `G45` y `S45`): ahora la app detecta los huecos sin operación al mediodía, marca la ruta como `Fuera de servicio` hasta el bloque de la tarde y muestra ambos rangos en la tarjeta de horario
- `*+` conservación de alias de `route_id` históricos en el índice **GTFS** (generador y cliente) para seguir mostrando buses en vivo incluso cuando TransMilenio publica IDs nuevos en `GTFS.zip` pero su _feed_ en tiempo real mantiene los anteriores
- `*+` promoción automática desde el parche ligero (`~13 KB`) hacia el índice completo de **GitHub Pages** cada 15 min en cuanto se publica la misma versión o una más reciente
- `*!` corrección de la posición estimada de buses en vivo: el límite ahora aplica sobre **3 rutas únicas** activas (en lugar de 3 vehículos totales), con ajuste por dirección en corredores bidireccionales, anclaje al _timestamp_ real de cada vehículo y borde de contraste en la estela punteada
- `*!` corrección de la alineación horizontal en el gesto _Predictive Back_ de `Configuración`, eliminando el desplazamiento lateral y sincronizando el retorno de la barra flotante con el progreso real del gesto
- `*!` división interna de `MapVM` en 5 controladores especializados (`MapSelectionController`, `MapTransitDataController`, `MapPointSearchController`, `MapSearchEngine` y `MapFavoritesController`) acompañada de pruebas unitarias para flujos normales y casos borde

---

### APK un 80 % más ligero

Se activaron `isMinifyEnabled` y `isShrinkResources` con reglas quirúrgicas de `R8` (preservando la carga JNI de **MapLibre**), junto con `useLegacyPackaging = true` para comprimir las librerías nativas `.so` y recorte de ABIs a ARM (`arm64-v8a`, `armeabi-v7a`) e idiomas (`es`, `en`).

El tamaño del APK firmado baja de `~76 MB` a `~15 MB` sin afectar el rendimiento en pantalla ni la carga del mapa vectorial o Room.

---

### Horarios partidos y estabilidad en buses en vivo

Las rutas de hora pico con dos turnos al día (como `B27`, que opera `5:00 a. m. – 10:22 a. m.` y `4:00 p. m. – 9:14 p. m.`) antes se colapsaban en un único rango continuo y figuraban como activas sin buses durante el mediodía. Ahora el índice GTFS conserva cada bloque operativo por separado (`hs`, retrocompatible con versiones anteriores) para reflejar con precisión cuándo están fuera de servicio y a qué hora reabren.

Además, el índice preserva los `aliases` históricos de `route_id` cuando TransMilenio rota IDs en `GTFS.zip` pero el _feed_ **GTFS-Realtime** sigue reportando los anteriores, evitando falsos `Sin buses activos`.

También se corrigió la predicción de posición estimada: antes se desactivaba al superar 3 vehículos visibles en total; ahora se mantiene activa mientras haya hasta **3 rutas únicas** en seguimiento (por ejemplo `K86`, `60` y `T25`), evita saltos a la calzada contraria en rutas de ida y vuelta, usa el _timestamp_ real del reporte de cada bus para no retroceder entre consultas y agrega contorno de contraste a la línea punteada.

> [!note]
> Si la app entra en respaldo con el parche parcial de `~13 KB`, ahora verifica cada 15 minutos si el índice completo de GitHub Pages ya está al día y realiza el cambio automáticamente en segundo plano.

---

### Gesto _Predictive Back_ en Configuración

Al deslizar para volver desde `Configuración` (desde el borde izquierdo o derecho), el contenedor ya no se desplaza lateralmente: colapsa centrado exactamente sobre el botón de engranaje y sincroniza la reaparición y rebote del `FloatingNavBar` según el porcentaje real del gesto.

by @feraxhp

---
**Full Changelog**: https://github.com/feraxhp/tlr/compare/v1.16.1...v1.7.0
