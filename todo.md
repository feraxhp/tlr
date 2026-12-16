# Deuda técnica y pendientes

- [ ] Hacer la screen de settings
- [ ] Agregar los créditos a MapLibre, OpenStreetMap, OpenFreeMap y TransMilenio S.A. en settings
- [ ] Añadir una configuración para revisar/forzar la actualización de los datos de estaciones y paraderos desde settings
- [ ] Agregar configuraciones del mapa en settings para ajustar parámetros visuales y capas por defecto (opacidades de zonas SITP y troncales, umbrales de zoom para paraderos/estaciones/huellas 3D, activar/desactivar por defecto troncales, zonas SITP, badges de servicios/troncal y edificios 3D)
- [ ] Agregar TopAppBar flotante en la pantalla del mapa y mejorar la navegación de regreso a Inicio
- [ ] Hacer clicables las estaciones de TransMilenio (al tocar cualquier vagón o polígono, resaltar toda la estación completa usando `stationKey` y mostrar sus detalles/rutas) y paraderos SITP para mostrar las rutas que paran ahí
- [ ] Agregar un botón/tip de leyenda en el mapa para explicar el significado de cada color de área e ícono (vagones, entradas/taquillas, pasillos internos, túneles/conexiones de transferencia, plataformas de portal, edificios de portal, puentes/túneles peatonales, paraderos SITP, biciparqueaderos y Wi-Fi)
- [ ] Migrar los tiles base del mapa a un CDN propio con extracto de Bogotá actualizado periódicamente
- [ ] Exponer en settings el modo ahorro de datos para tiempo real (`TransitRealtimePreferences.dataSaverMode`: descargar `tripupdates.pb` solo al tocar un bus o en viaje activo)
- [ ] Exponer en settings la configuración de servidor custom / proxy GTFS-RT (`TransitRealtimePreferences.customBaseUrl` + `supportsRouteFiltering`, según contrato en `knowledge/06-gtfs-realtime.md`)
