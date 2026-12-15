package com.feraxhp.tlr.map.style

import kotlinx.serialization.json.JsonArrayBuilder
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.putJsonObject
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.addJsonArray
import kotlinx.serialization.json.add
import kotlinx.serialization.json.put


private const val FONT_REGULAR = "Noto Sans Regular"
private const val FONT_BOLD    = "Noto Sans Bold"
private const val FONT_ITALIC  = "Noto Sans Italic"

internal fun JsonArrayBuilder.addBackgroundLayer(palette: MapPalette) {
    addLayer(id = "background", type = "background") {
        putJsonObject("paint") {
            put("background-color", palette.land)
        }
    }
}

internal fun JsonArrayBuilder.addLandLayers(source: String, palette: MapPalette) {
    addVectorLayer(id = "landuse_urban", type = "fill", source = source, sourceLayer = "landuse") {
        put("maxzoom", 16)
        put("filter", classMatch("residential", "commercial", "industrial", "hospital", "school"))
        putJsonObject("paint") {
            put("fill-color", palette.urbanArea)
        }
    }

    addVectorLayer(id = "park_reserve", type = "fill", source = source, sourceLayer = "park") {
        put("filter", polygonFilter())
        putJsonObject("paint") {
            put("fill-color", palette.natureReserve)
            put("fill-opacity", 0.75)
        }
    }

    addVectorLayer(id = "landcover_wood", type = "fill", source = source, sourceLayer = "landcover") {
        put("minzoom", 8)
        put("filter", classMatch("wood", "wetland"))
        putJsonObject("paint") {
            put("fill-color", palette.woodCover)
            put("fill-opacity", linearZoom(8 to 0.35, 12 to 0.80))
        }
    }

    addVectorLayer(id = "landcover_park", type = "fill", source = source, sourceLayer = "landcover") {
        put("minzoom", 10)
        put("filter", classMatch("grass"))
        putJsonObject("paint") {
            put("fill-color", palette.urbanPark)
            put("fill-opacity", linearZoom(10 to 0.45, 13 to 0.85))
        }
    }

    addVectorLayer(id = "landuse_park", type = "fill", source = source, sourceLayer = "landuse") {
        put("minzoom", 10)
        put("filter", classMatch("park", "recreation_ground", "cemetery"))
        putJsonObject("paint") {
            put("fill-color", palette.urbanPark)
            put("fill-opacity", linearZoom(10 to 0.45, 13 to 0.85))
        }
    }
}

internal fun JsonArrayBuilder.addWaterLayers(source: String, palette: MapPalette) {
    addVectorLayer(id = "water", type = "fill", source = source, sourceLayer = "water") {
        putJsonArray("filter") {
            add("all")
            add(polygonFilter())
            addJsonArray {
                add("!=")
                addJsonArray { add("get"); add("brunnel") }
                add("tunnel")
            }
        }
        putJsonObject("paint") {
            put("fill-antialias", value = true)
            put("fill-color", palette.water)
        }
    }

    addVectorLayer(id = "waterway", type = "line", source = source, sourceLayer = "waterway") {
        put("filter", lineFilter())
        putJsonObject("layout") {
            put("line-cap", "round")
            put("line-join", "round")
        }
        putJsonObject("paint") {
            put("line-color", palette.waterway)
            put("line-width", linearZoom(10 to 0.7, 15 to 2.2, 18 to 4.5))
        }
    }
}

internal fun JsonArrayBuilder.addAerowayLayers(source: String, palette: MapPalette) {
    addVectorLayer(id = "aeroway_area", type = "fill", source = source, sourceLayer = "aeroway") {
        put("minzoom", 10)
        putJsonArray("filter") {
            add("all")
            add(polygonFilter())
            add(classMatch("runway", "taxiway", "apron"))
        }
        putJsonObject("paint") {
            put("fill-color", palette.aerowayArea)
        }
    }

    addVectorLayer(id = "aeroway_runway", type = "line", source = source, sourceLayer = "aeroway") {
        put("minzoom", 11)
        putJsonArray("filter") {
            add("all")
            add(lineFilter())
            add(classMatch("runway"))
        }
        putJsonObject("layout") {
            put("line-cap", "butt")
            put("line-join", "miter")
        }
        putJsonObject("paint") {
            put("line-color", palette.aerowayRunway)
            put("line-width", expZoom(1.5, 11 to 3.5, 17 to 40.0))
        }
    }
}

internal fun JsonArrayBuilder.addBuildingLayer(source: String, palette: MapPalette) {
    addVectorLayer(id = "building", type = "fill", source = source, sourceLayer = "building") {
        put("minzoom", 13)
        putJsonObject("paint") {
            put("fill-antialias", value = true)
            put("fill-color", palette.buildingFill)
            put("fill-outline-color", palette.buildingOutline)
            put("fill-opacity", linearZoom(13 to 0.0, 15 to 0.88))
        }
    }
}

internal fun JsonArrayBuilder.addPedestrianTunnelLayers(source: String, palette: MapPalette) {
    val tunnelFilter = buildJsonArray {
        add("all")
        add(lineFilter())
        add(classMatch("path"))
        addJsonArray {
            add("==")
            addJsonArray { add("get"); add("brunnel") }
            add("tunnel")
        }
    }

    addVectorLayer(id = "tunnel_pedestrian_casing", type = "line", source = source, sourceLayer = "transportation") {
        put("minzoom", 14)
        put("filter", tunnelFilter)
        putJsonObject("layout") {
            put("line-cap", "butt")
            put("line-join", "round")
        }
        putJsonObject("paint") {
            put("line-color", palette.pedestrianTunnelCasing)
            put("line-width", expZoom(1.4, 14 to 2.2, 16 to 4.2, 18 to 7.4))
            putJsonArray("line-dasharray") { add(2.0); add(1.5) }
        }
    }

    addVectorLayer(id = "tunnel_pedestrian", type = "line", source = source, sourceLayer = "transportation") {
        put("minzoom", 14)
        put("filter", tunnelFilter)
        putJsonObject("layout") {
            put("line-cap", "butt")
            put("line-join", "round")
        }
        putJsonObject("paint") {
            put("line-color", palette.pedestrianTunnel)
            put("line-width", expZoom(1.4, 14 to 1.3, 16 to 2.8, 18 to 5.2))
            putJsonArray("line-dasharray") { add(2.0); add(1.5) }
        }
    }
}

internal fun JsonArrayBuilder.addRoadLayers(
    source: String,
    palette: MapPalette,
    isDark: Boolean,
) {
    // Surface walkways only; pedestrian bridges and tunnels have dedicated elevation layers.
    addVectorLayer(id = "road_path", type = "line", source = source, sourceLayer = "transportation") {
        put("minzoom", 14)
        putJsonArray("filter") {
            add("all")
            add(lineFilter())
            add(classMatch("path"))
            addJsonArray {
                add("!=")
                addJsonArray { add("get"); add("brunnel") }
                add("bridge")
            }
            addJsonArray {
                add("!=")
                addJsonArray { add("get"); add("brunnel") }
                add("tunnel")
            }
        }
        putJsonObject("layout") {
            put("line-cap", "round")
            put("line-join", "round")
        }
        putJsonObject("paint") {
            put("line-color", palette.path)
            put("line-width", expZoom(1.3, 14 to 0.9, 18 to 3.5))
            putJsonArray("line-dasharray") { add(2.0); add(2.0) }
        }
    }

    if (!isDark) {
        addRoadLine(
            id = "road_minor_casing",
            source = source,
            classes = listOf("minor", "service", "track"),
            minZoom = 13,
            color = palette.majorRoadCasing,
            width = expZoom(1.5, 13 to 1.8, 16 to 5.4, 18 to 11.2),
            lineCap = "butt",
        )
    }
    addRoadLine(
        id = "road_minor",
        source = source,
        classes = listOf("minor", "service", "track"),
        minZoom = 12,
        color = palette.minorRoad,
        width = expZoom(1.5, 12 to 0.6, 14 to 1.4, 16 to 4.4, 18 to 10.0),
    )

    addRoadLine(
        id = "road_major_casing",
        source = source,
        classes = listOf("tertiary", "secondary"),
        minZoom = if (isDark) 13 else 10,
        color = palette.majorRoadCasing,
        width = expZoom(1.4, 10 to 1.6, 13 to 3.0, 16 to 7.6, 18 to 15.2),
        lineCap = "butt",
    )
    addRoadLine(
        id = "road_major",
        source = source,
        classes = listOf("tertiary", "secondary"),
        minZoom = 10,
        color = palette.majorRoad,
        width = expZoom(1.4, 10 to 0.8, 13 to 2.0, 16 to 6.4, 18 to 14.0),
    )

    addRoadLine(
        id = "road_primary_casing",
        source = source,
        classes = listOf("primary", "trunk"),
        minZoom = if (isDark) 12 else 9,
        color = palette.primaryRoadCasing,
        width = expZoom(1.4, 9 to 1.8, 12 to 3.2, 15 to 7.4, 18 to 19.4),
        lineCap = "butt",
    )
    addRoadLine(
        id = "road_primary",
        source = source,
        classes = listOf("primary", "trunk"),
        minZoom = 9,
        color = palette.primaryRoad,
        width = expZoom(1.4, 9 to 1.0, 12 to 2.2, 15 to 6.2, 18 to 18.0),
    )

    addRoadLine(
        id = "road_motorway_casing",
        source = source,
        classes = listOf("motorway"),
        minZoom = if (isDark) 11 else 6,
        color = palette.motorwayCasing,
        width = expZoom(1.4, 6 to 1.6, 11 to 3.4, 14 to 7.0, 18 to 22.6),
        lineCap = "butt",
    )
    addRoadLine(
        id = "road_motorway",
        source = source,
        classes = listOf("motorway"),
        minZoom = 6,
        color = palette.motorway,
        width = expZoom(1.4, 6 to 0.8, 11 to 2.4, 14 to 5.6, 18 to 21.0),
    )
}

internal fun JsonArrayBuilder.addRailLayers(source: String, palette: MapPalette) {
    addRoadLine(
        id = "railway_base",
        source = source,
        classes = listOf("rail", "transit"),
        minZoom = 12,
        color = palette.railBase,
        width = expZoom(1.3, 12 to 1.5, 18 to 4.5),
    )
    addRoadLine(
        id = "railway_dash",
        source = source,
        classes = listOf("rail", "transit"),
        minZoom = 12,
        color = palette.railDash,
        width = expZoom(1.3, 12 to 0.9, 18 to 2.8),
        dashArray = listOf(3.0, 3.0),
    )
}

internal fun JsonArrayBuilder.addPedestrianBridgeLayers(source: String, palette: MapPalette) {
    val bridgeFilter = buildJsonArray {
        add("all")
        add(lineFilter())
        add(classMatch("path"))
        addJsonArray {
            add("==")
            addJsonArray { add("get"); add("brunnel") }
            add("bridge")
        }
    }

    addVectorLayer(id = "bridge_pedestrian_casing", type = "line", source = source, sourceLayer = "transportation") {
        put("minzoom", 14)
        put("filter", bridgeFilter)
        putJsonObject("layout") {
            put("line-cap", "butt")
            put("line-join", "round")
        }
        putJsonObject("paint") {
            put("line-color", palette.pedestrianBridgeCasing)
            put("line-width", expZoom(1.4, 14 to 2.4, 16 to 4.6, 18 to 8.4))
        }
    }

    addVectorLayer(id = "bridge_pedestrian", type = "line", source = source, sourceLayer = "transportation") {
        put("minzoom", 14)
        put("filter", bridgeFilter)
        putJsonObject("layout") {
            put("line-cap", "butt")
            put("line-join", "round")
        }
        putJsonObject("paint") {
            put("line-color", palette.pedestrianBridge)
            put("line-width", expZoom(1.4, 14 to 1.4, 16 to 3.0, 18 to 6.0))
        }
    }
}

internal fun JsonArrayBuilder.addBoundaryLayers(source: String, palette: MapPalette) {
    addVectorLayer(id = "boundary_admin", type = "line", source = source, sourceLayer = "boundary") {
        put("minzoom", 8)
        putJsonArray("filter") {
            add("all")
            addJsonArray { add("!="); addJsonArray { add("get"); add("maritime") }; add(1) }
            addJsonArray { add("<="); addJsonArray { add("get"); add("admin_level") }; add(6) }
        }
        putJsonObject("paint") {
            put("line-color", palette.boundary)
            putJsonArray("line-dasharray") { add(2); add(2) }
            put("line-width", linearZoom(8 to 0.7, 13 to 1.5))
        }
    }
}

internal fun JsonArrayBuilder.addLabelLayers(source: String, palette: MapPalette) {
    addVectorLayer(id = "label_waterway", type = "symbol", source = source, sourceLayer = "waterway") {
        put("minzoom", 12)
        put("filter", lineFilter())
        putJsonObject("layout") {
            put("symbol-placement", "line")
            put("symbol-spacing", 320)
            put("text-field", localizedName())
            putJsonArray("text-font") { add(FONT_ITALIC) }
            put("text-size", 11)
        }
        putJsonObject("paint") {
            put("text-color", palette.textWater)
            put("text-halo-color", palette.textHalo)
            put("text-halo-width", 1.5)
        }
    }

    addVectorLayer(id = "label_road_minor", type = "symbol", source = source, sourceLayer = "transportation_name") {
        put("minzoom", 15)
        putJsonArray("filter") {
            add("all")
            add(lineFilter())
            add(classMatch("minor", "service", "track"))
        }
        putJsonObject("layout") {
            put("symbol-placement", "line")
            put("text-field", localizedName())
            putJsonArray("text-font") { add(FONT_REGULAR) }
            put("text-rotation-alignment", "map")
            put("text-size", linearZoom(15 to 10.5, 18 to 13.0))
        }
        putJsonObject("paint") {
            put("text-color", palette.textSecondary)
            put("text-halo-color", palette.textHalo)
            put("text-halo-width", 1.2)
        }
    }

    addVectorLayer(id = "label_road_major", type = "symbol", source = source, sourceLayer = "transportation_name") {
        put("minzoom", 12)
        putJsonArray("filter") {
            add("all")
            add(lineFilter())
            add(classMatch("tertiary", "secondary", "primary", "trunk", "motorway"))
        }
        putJsonObject("layout") {
            put("symbol-placement", "line")
            put("text-field", localizedName())
            putJsonArray("text-font") { add(FONT_REGULAR) }
            put("text-rotation-alignment", "map")
            put("text-size", linearZoom(12 to 11.0, 16 to 13.5))
        }
        putJsonObject("paint") {
            put("text-color", palette.textPrimary)
            put("text-halo-color", palette.textHalo)
            put("text-halo-width", 1.5)
        }
    }

    addVectorLayer(id = "label_aerodrome", type = "symbol", source = source, sourceLayer = "aerodrome_label") {
        put("minzoom", 11)
        putJsonObject("layout") {
            put("text-field", localizedName())
            putJsonArray("text-font") { add(FONT_REGULAR) }
            put("text-size", 11)
            put("text-max-width", 9)
        }
        putJsonObject("paint") {
            put("text-color", palette.textSecondary)
            put("text-halo-color", palette.textHalo)
            put("text-halo-width", 1.5)
        }
    }

    addVectorLayer(id = "label_neighbourhood", type = "symbol", source = source, sourceLayer = "place") {
        put("minzoom", 11)
        put("filter", classMatch("suburb", "quarter", "neighbourhood"))
        putJsonObject("layout") {
            put("text-field", localizedName())
            putJsonArray("text-font") { add(FONT_REGULAR) }
            put("text-transform", "uppercase")
            put("text-letter-spacing", 0.08)
            put("text-max-width", 8)
            put("text-size", linearZoom(11 to 10.0, 15 to 12.5))
        }
        putJsonObject("paint") {
            put("text-color", palette.textSecondary)
            put("text-halo-color", palette.textHalo)
            put("text-halo-width", 1.5)
        }
    }

    addVectorLayer(id = "label_town", type = "symbol", source = source, sourceLayer = "place") {
        put("minzoom", 9)
        put("filter", classMatch("town", "village"))
        putJsonObject("layout") {
            put("text-field", localizedName())
            putJsonArray("text-font") { add(FONT_REGULAR) }
            put("text-max-width", 8)
            put("text-size", linearZoom(9 to 11.0, 13 to 14.0))
        }
        putJsonObject("paint") {
            put("text-color", palette.textPrimary)
            put("text-halo-color", palette.textHalo)
            put("text-halo-width", 1.5)
        }
    }

    addVectorLayer(id = "label_city", type = "symbol", source = source, sourceLayer = "place") {
        put("minzoom", 4)
        put("filter", classMatch("city"))
        putJsonObject("layout") {
            put("text-field", localizedName())
            putJsonArray("text-font") { add(FONT_BOLD) }
            put("text-max-width", 8)
            put("text-size", linearZoom(8 to 14.0, 12 to 18.0, 15 to 20.0))
        }
        putJsonObject("paint") {
            put("text-color", palette.textPrimary)
            put("text-halo-color", palette.textHalo)
            put("text-halo-width", 2.0)
        }
    }
}
