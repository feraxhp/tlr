package com.feraxhp.tlr.ui.components.settings

import kotlin.math.roundToInt


/**
 * Identifies every inspectable setting shown inside the blurred long-press detail overlay.
 */
enum class SettingDetailItem(
    val title: String,
    val description: String,
    val sectionLabel: String,
) {
    DefaultTrunkLines(
        title = "Troncales visibles al iniciar",
        description = "Muestra los corredores troncales de TransMilenio (A–M) con sus colores oficiales desde que abres el mapa.",
        sectionLabel = "Mapa",
    ),
    DefaultSitpZones(
        title = "Zonas SITP visibles al iniciar",
        description = "Activa automáticamente las 9 zonas operacionales del SITP sobre la ciudad cada vez que entras al mapa.",
        sectionLabel = "Mapa",
    ),
    StationBadges(
        title = "Insignias de estación",
        description = "Muestra la letra de zona troncal y los íconos de cicloparqueadero y Wi-Fi junto a cada estación al acercar la vista.",
        sectionLabel = "Mapa",
    ),
    Buildings3d(
        title = "Edificios y relieve 3D",
        description = "Activa los edificios del mapa base y el volumen 3D en las estaciones de TransMilenio. Desactívalo para una vista plana más liviana.",
        sectionLabel = "Mapa",
    ),
    SitpZonesOpacity(
        title = "Opacidad de zonas SITP",
        description = "Ajusta qué tan translúcido es el relleno de color de las zonas SITP para mantener siempre legibles las vías y etiquetas.",
        sectionLabel = "Mapa",
    ),
    TrunkLinesOpacity(
        title = "Opacidad de líneas troncales",
        description = "Controla la intensidad visual de los corredores troncales de TransMilenio sobre la malla vial de Bogotá.",
        sectionLabel = "Mapa",
    ),
    TmStationsMinZoom(
        title = "Zoom de estaciones TransMilenio",
        description = "Define desde qué nivel de zoom aparecen los puntos de estaciones. Un valor más bajo las muestra desde una vista más alejada.",
        sectionLabel = "Mapa",
    ),
    SitpStopsMinZoom(
        title = "Zoom de paraderos SITP",
        description = "Controla cuánto debes acercar el mapa antes de dibujar los paraderos zonales del SITP para evitar saturación visual.",
        sectionLabel = "Mapa",
    ),
    Footprints3dMinZoom(
        title = "Zoom de detalle de estaciones",
        description = "Nivel de zoom en el que los puntos de TransMilenio se transforman en su arquitectura detallada (vagones, entradas y túneles).",
        sectionLabel = "Mapa",
    ),
    ResetMapDefaults(
        title = "Restablecer ajustes del mapa",
        description = "Restaura todas las opacidades, niveles de zoom y visibilidad inicial del mapa a los valores predeterminados recomendados.",
        sectionLabel = "Mapa",
    ),
    DataSaverMode(
        title = "Modo ahorro de datos",
        description = "Omite la descarga automática de retrasos (~300 KB por ciclo) y consulta el estado puntual solo cuando tocas un bus específico.",
        sectionLabel = "Tiempo real",
    ),
    HeadContentLengthGuard(
        title = "Guardia HEAD inteligente",
        description = "Envía una consulta ligera HEAD antes de descargar para evitar bajar el mismo corte cuando TransMilenio aún no ha publicado cambios.",
        sectionLabel = "Tiempo real",
    ),
    CustomRealtimeServer(
        title = "Servidor proxy GTFS-RT",
        description = "Conecta con un proxy propio compatible con GTFS-RT para filtrar por rutas (?routes=) y aprovechar caché ETag / 304 Not Modified.",
        sectionLabel = "Tiempo real",
    ),
    TransitCacheStatus(
        title = "Catálogo offline de Bogotá",
        description = "Datos locales de estaciones, vagones, troncales, paraderos SITP y rutas que permiten explorar el mapa sin conexión a internet.",
        sectionLabel = "Datos del sistema",
    ),
    GtfsRoutesIndex(
        title = "Índice de rutas GTFS",
        description = "Actualiza rutas, paradas, horarios y códigos de buses en vivo desde GitHub Pages con respaldo ligero (~13 KB) directo desde TransMilenio.",
        sectionLabel = "Datos del sistema",
    ),
    ForceTransitRedownload(
        title = "Forzar descarga completa",
        description = "Vuelve a descargar toda la cartografía oficial de TransMilenio, paraderos SITP y el índice de rutas GTFS ignorando la caché local.",
        sectionLabel = "Datos del sistema",
    ),
}

internal fun formatPercent(value: Float): String = "${(value * 100f).roundToInt()}%"

internal fun formatZoom(value: Float): String {
    val tenths = (value * 10f).roundToInt()
    val whole  = tenths / 10
    val frac   = tenths % 10
    return "z $whole.$frac"
}
