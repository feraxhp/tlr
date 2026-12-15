package com.feraxhp.tlr.map.style

import kotlinx.serialization.json.JsonArrayBuilder
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.putJsonObject
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.addJsonArray
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.add
import kotlinx.serialization.json.put


internal fun JsonArrayBuilder.addLayer(
    id: String,
    type: String,
    block: JsonObjectBuilder.() -> Unit,
) {
    add(
        buildJsonObject {
            put("id", id)
            put("type", type)
            block()
        },
    )
}

internal fun JsonArrayBuilder.addVectorLayer(
    id: String,
    type: String,
    source: String,
    sourceLayer: String,
    block: JsonObjectBuilder.() -> Unit,
) {
    addLayer(id = id, type = type) {
        put("source", source)
        put("source-layer", sourceLayer)
        block()
    }
}

internal fun JsonArrayBuilder.addRoadLine(
    id: String,
    source: String,
    classes: List<String>,
    minZoom: Int,
    color: String,
    width: JsonArray,
    lineCap: String = "round",
    dashArray: List<Double>? = null,
) {
    addVectorLayer(id = id, type = "line", source = source, sourceLayer = "transportation") {
        put("minzoom", minZoom)
        putJsonArray("filter") {
            add("all")
            add(lineFilter())
            add(classMatch(*classes.toTypedArray()))
        }
        putJsonObject("layout") {
            put("line-cap", lineCap)
            put("line-join", "round")
        }
        putJsonObject("paint") {
            put("line-color", color)
            put("line-width", width)
            if (dashArray != null) {
                putJsonArray("line-dasharray") { dashArray.forEach { add(it) } }
            }
        }
    }
}

internal fun localizedName() = buildJsonArray {
    add("coalesce")
    addJsonArray { add("get"); add("name:es") }
    addJsonArray { add("get"); add("name") }
    addJsonArray { add("get"); add("name:latin") }
}

internal fun polygonFilter() = buildJsonArray {
    add("match")
    addJsonArray { add("geometry-type") }
    addJsonArray { add("Polygon"); add("MultiPolygon") }
    add(true)
    add(false)
}

internal fun lineFilter() = buildJsonArray {
    add("match")
    addJsonArray { add("geometry-type") }
    addJsonArray { add("LineString"); add("MultiLineString") }
    add(true)
    add(false)
}

internal fun classMatch(vararg values: String) = buildJsonArray {
    add("match")
    addJsonArray { add("get"); add("class") }
    addJsonArray { values.forEach { add(it) } }
    add(true)
    add(false)
}

internal fun linearZoom(vararg stops: Pair<Int, Double>) = buildJsonArray {
    add("interpolate")
    addJsonArray { add("linear") }
    addJsonArray { add("zoom") }
    stops.forEach { (zoom, value) ->
        add(zoom)
        add(value)
    }
}

internal fun expZoom(base: Double, vararg stops: Pair<Int, Double>) = buildJsonArray {
    add("interpolate")
    addJsonArray { add("exponential"); add(base) }
    addJsonArray { add("zoom") }
    stops.forEach { (zoom, value) ->
        add(zoom)
        add(value)
    }
}
