package com.feraxhp.tlr.transit.realtime


private const val WIRE_VARINT           = 0
private const val WIRE_FIXED64          = 1
private const val WIRE_LENGTH_DELIMITED = 2
private const val WIRE_FIXED32          = 5

/**
 * Zero-dependency Kotlin Multiplatform protobuf wire-format decoder for GTFS-Realtime v2.0
 * `positions.pb` (`VehiclePosition`) and `tripupdates.pb` (`TripUpdate`) feeds.
 *
 * Filters entities against a target GTFS route ID set during decoding so irrelevant vehicles
 * are discarded immediately without allocating thousands of unused model instances.
 */
object GtfsRtDecoder {

    fun decodePositions(
        bytes: ByteArray,
        gtfsRouteIds: Set<String> = emptySet(),
        fetchedAtEpochMillis: Long = 0L,
        etag: String? = null,
        contentLength: Long? = bytes.size.toLong(),
    ): GtfsRtPositionsSnapshot {
        val reader          = ProtoReader(bytes, 0, bytes.size)
        val filterEnabled   = gtfsRouteIds.isNotEmpty()
        var headerTimestamp = 0L
        val vehicles        = ArrayList<GtfsRtVehiclePosition>()

        while (!reader.isAtEnd) {
            val tag      = reader.readTag() ?: break
            val fieldNum = tag ushr 3
            val wireType = tag and 0x07

            when {
                (fieldNum == 1) && (wireType == WIRE_LENGTH_DELIMITED) -> {
                    val sub = reader.readSubReader() ?: break
                    headerTimestamp = parseFeedHeaderTimestamp(sub)
                }
                (fieldNum == 2) && (wireType == WIRE_LENGTH_DELIMITED) -> {
                    val sub = reader.readSubReader() ?: break
                    parseVehicleEntity(sub, gtfsRouteIds, filterEnabled)?.let(vehicles::add)
                }
                else -> if (!reader.skipField(wireType)) break
            }
        }

        return GtfsRtPositionsSnapshot(
            headerTimestampSeconds = headerTimestamp,
            fetchedAtEpochMillis = fetchedAtEpochMillis,
            vehicles = vehicles,
            etag = etag,
            contentLength = contentLength,
        )
    }

    fun decodeTripUpdates(
        bytes: ByteArray,
        gtfsRouteIds: Set<String> = emptySet(),
        fetchedAtEpochMillis: Long = 0L,
        etag: String? = null,
        contentLength: Long? = bytes.size.toLong(),
    ): GtfsRtTripUpdatesSnapshot {
        val reader          = ProtoReader(bytes, 0, bytes.size)
        val filterEnabled   = gtfsRouteIds.isNotEmpty()
        var headerTimestamp = 0L
        val byVehicleId     = HashMap<String, GtfsRtTripUpdate>()
        val byTripId        = HashMap<String, GtfsRtTripUpdate>()

        while (!reader.isAtEnd) {
            val tag      = reader.readTag() ?: break
            val fieldNum = tag ushr 3
            val wireType = tag and 0x07

            when {
                (fieldNum == 1) && (wireType == WIRE_LENGTH_DELIMITED) -> {
                    val sub = reader.readSubReader() ?: break
                    headerTimestamp = parseFeedHeaderTimestamp(sub)
                }
                (fieldNum == 2) && (wireType == WIRE_LENGTH_DELIMITED) -> {
                    val sub = reader.readSubReader() ?: break
                    val update = parseTripUpdateEntity(sub, gtfsRouteIds, filterEnabled) ?: continue
                    if (update.vehicleId.isNotEmpty()) {
                        byVehicleId[update.vehicleId] = update
                    }
                    if (update.tripId.isNotEmpty()) {
                        byTripId[update.tripId] = update
                    }
                }
                else -> if (!reader.skipField(wireType)) break
            }
        }

        return GtfsRtTripUpdatesSnapshot(
            headerTimestampSeconds = headerTimestamp,
            fetchedAtEpochMillis = fetchedAtEpochMillis,
            updatesByVehicleId = byVehicleId,
            updatesByTripId = byTripId,
            etag = etag,
            contentLength = contentLength,
        )
    }

    private fun parseFeedHeaderTimestamp(reader: ProtoReader): Long {
        var timestamp = 0L
        while (!reader.isAtEnd) {
            val tag      = reader.readTag() ?: break
            val fieldNum = tag ushr 3
            val wireType = tag and 0x07

            when {
                (fieldNum == 3) && (wireType == WIRE_VARINT) -> timestamp = reader.readVarint64()
                else                                         -> if (!reader.skipField(wireType)) break
            }
        }
        return timestamp
    }

    private fun parseVehicleEntity(
        reader: ProtoReader,
        gtfsRouteIds: Set<String>,
        filterEnabled: Boolean,
    ): GtfsRtVehiclePosition? {
        var entityId = ""
        var vehicle: GtfsRtVehiclePosition? = null

        while (!reader.isAtEnd) {
            val tag      = reader.readTag() ?: break
            val fieldNum = tag ushr 3
            val wireType = tag and 0x07

            when {
                (fieldNum == 1) && (wireType == WIRE_LENGTH_DELIMITED) -> {
                    entityId = reader.readString()
                }
                (fieldNum == 4) && (wireType == WIRE_LENGTH_DELIMITED) -> {
                    val sub = reader.readSubReader() ?: break
                    vehicle = parseVehiclePosition(sub, entityId, gtfsRouteIds, filterEnabled)
                }
                else -> if (!reader.skipField(wireType)) break
            }
        }

        val parsed = vehicle ?: return null
        return if (parsed.vehicleId.isNotEmpty()) {
            parsed
        } else {
            parsed.copy(vehicleId = entityId)
        }
    }

    private fun parseVehiclePosition(
        reader: ProtoReader,
        fallbackId: String,
        gtfsRouteIds: Set<String>,
        filterEnabled: Boolean,
    ): GtfsRtVehiclePosition? {
        var tripId              = ""
        var routeId             = ""
        var vehicleId           = ""
        var label               = ""
        var licensePlate        = ""
        var latitude            = Double.NaN
        var longitude           = Double.NaN
        var bearing: Float?     = null
        var speed: Float?       = null
        var currentStopSeq: Int? = null
        var stopId: String?     = null
        var timestampSeconds    = 0L

        while (!reader.isAtEnd) {
            val tag      = reader.readTag() ?: break
            val fieldNum = tag ushr 3
            val wireType = tag and 0x07

            when {
                (fieldNum == 1) && (wireType == WIRE_LENGTH_DELIMITED) -> {
                    val sub = reader.readSubReader() ?: break
                    parseTripDescriptor(sub) { parsedTripId, parsedRouteId ->
                        tripId  = parsedTripId
                        routeId = parsedRouteId
                    }
                    if (filterEnabled && (routeId !in gtfsRouteIds)) return null
                }
                (fieldNum == 2) && (wireType == WIRE_LENGTH_DELIMITED) -> {
                    val sub = reader.readSubReader() ?: break
                    parsePosition(sub) { lat, lon, rawBearing, rawSpeed ->
                        latitude  = lat
                        longitude = lon
                        bearing   = rawBearing
                        speed     = rawSpeed
                    }
                }
                (fieldNum == 3) && (wireType == WIRE_VARINT) -> {
                    currentStopSeq = reader.readVarint64().toInt()
                }
                (fieldNum == 5) && (wireType == WIRE_VARINT) -> {
                    timestampSeconds = reader.readVarint64()
                }
                (fieldNum == 7) && (wireType == WIRE_LENGTH_DELIMITED) -> {
                    stopId = reader.readString().takeIf { it.isNotEmpty() }
                }
                (fieldNum == 8) && (wireType == WIRE_LENGTH_DELIMITED) -> {
                    val sub = reader.readSubReader() ?: break
                    parseVehicleDescriptor(sub) { id, lbl, plate ->
                        vehicleId    = id
                        label        = lbl
                        licensePlate = plate
                    }
                }
                else -> if (!reader.skipField(wireType)) break
            }
        }

        if (filterEnabled && (routeId !in gtfsRouteIds)) return null
        if (!latitude.isFinite() || !longitude.isFinite()) return null
        if ((latitude == 0.0) && (longitude == 0.0)) return null

        val resolvedId = vehicleId.ifBlank { label.ifBlank { fallbackId } }
        if (resolvedId.isBlank()) return null

        return GtfsRtVehiclePosition(
            vehicleId = resolvedId,
            label = label,
            licensePlate = licensePlate,
            gtfsRouteId = routeId,
            tripId = tripId,
            latitude = latitude,
            longitude = longitude,
            bearingDegrees = bearing,
            speedMetersPerSecond = speed,
            currentStopSequence = currentStopSeq,
            stopId = stopId,
            timestampSeconds = timestampSeconds,
        )
    }

    private fun parseTripUpdateEntity(
        reader: ProtoReader,
        gtfsRouteIds: Set<String>,
        filterEnabled: Boolean,
    ): GtfsRtTripUpdate? {
        var result: GtfsRtTripUpdate? = null

        while (!reader.isAtEnd) {
            val tag      = reader.readTag() ?: break
            val fieldNum = tag ushr 3
            val wireType = tag and 0x07

            when {
                (fieldNum == 3) && (wireType == WIRE_LENGTH_DELIMITED) -> {
                    val sub = reader.readSubReader() ?: break
                    result = parseTripUpdate(sub, gtfsRouteIds, filterEnabled)
                }
                else -> if (!reader.skipField(wireType)) break
            }
        }

        return result
    }

    private fun parseTripUpdate(
        reader: ProtoReader,
        gtfsRouteIds: Set<String>,
        filterEnabled: Boolean,
    ): GtfsRtTripUpdate? {
        var tripId                 = ""
        var routeId                = ""
        var vehicleId              = ""
        var topLevelDelay: Int?    = null
        var firstStopDelay: Int?   = null
        var firstStopSeq: Int?     = null
        var firstStopId: String?   = null
        var timestampSeconds       = 0L

        while (!reader.isAtEnd) {
            val tag      = reader.readTag() ?: break
            val fieldNum = tag ushr 3
            val wireType = tag and 0x07

            when {
                (fieldNum == 1) && (wireType == WIRE_LENGTH_DELIMITED) -> {
                    val sub = reader.readSubReader() ?: break
                    parseTripDescriptor(sub) { parsedTripId, parsedRouteId ->
                        tripId  = parsedTripId
                        routeId = parsedRouteId
                    }
                    if (filterEnabled && (routeId !in gtfsRouteIds)) return null
                }
                (fieldNum == 2) && (wireType == WIRE_LENGTH_DELIMITED) -> {
                    val sub = reader.readSubReader() ?: break
                    if (firstStopDelay == null) {
                        parseStopTimeUpdate(sub) { seq, sId, delay ->
                            if (firstStopSeq == null) firstStopSeq = seq
                            if (firstStopId == null) firstStopId = sId
                            if (delay != null) firstStopDelay = delay
                        }
                    }
                }
                (fieldNum == 3) && (wireType == WIRE_LENGTH_DELIMITED) -> {
                    val sub = reader.readSubReader() ?: break
                    parseVehicleDescriptor(sub) { id, lbl, _ ->
                        vehicleId = id.ifBlank { lbl }
                    }
                }
                (fieldNum == 4) && (wireType == WIRE_VARINT) -> {
                    timestampSeconds = reader.readVarint64()
                }
                (fieldNum == 5) && (wireType == WIRE_VARINT) -> {
                    topLevelDelay = reader.readVarint64().toInt()
                }
                else -> if (!reader.skipField(wireType)) break
            }
        }

        if (filterEnabled && (routeId !in gtfsRouteIds)) return null
        if (vehicleId.isEmpty() && tripId.isEmpty()) return null

        return GtfsRtTripUpdate(
            tripId = tripId,
            gtfsRouteId = routeId,
            vehicleId = vehicleId,
            delaySeconds = firstStopDelay ?: topLevelDelay,
            nextStopSequence = firstStopSeq,
            nextStopId = firstStopId,
            timestampSeconds = timestampSeconds,
        )
    }

    private inline fun parseTripDescriptor(
        reader: ProtoReader,
        onResult: (tripId: String, routeId: String) -> Unit,
    ) {
        var tripId  = ""
        var routeId = ""
        while (!reader.isAtEnd) {
            val tag      = reader.readTag() ?: break
            val fieldNum = tag ushr 3
            val wireType = tag and 0x07

            when {
                (fieldNum == 1) && (wireType == WIRE_LENGTH_DELIMITED) -> tripId  = reader.readString()
                (fieldNum == 5) && (wireType == WIRE_LENGTH_DELIMITED) -> routeId = reader.readString()
                else                                                   -> if (!reader.skipField(wireType)) break
            }
        }
        onResult(tripId, routeId)
    }

    private inline fun parseVehicleDescriptor(
        reader: ProtoReader,
        onResult: (id: String, label: String, licensePlate: String) -> Unit,
    ) {
        var id           = ""
        var label        = ""
        var licensePlate = ""
        while (!reader.isAtEnd) {
            val tag      = reader.readTag() ?: break
            val fieldNum = tag ushr 3
            val wireType = tag and 0x07

            when {
                (fieldNum == 1) && (wireType == WIRE_LENGTH_DELIMITED) -> id           = reader.readString()
                (fieldNum == 2) && (wireType == WIRE_LENGTH_DELIMITED) -> label        = reader.readString()
                (fieldNum == 3) && (wireType == WIRE_LENGTH_DELIMITED) -> licensePlate = reader.readString()
                else                                                   -> if (!reader.skipField(wireType)) break
            }
        }
        onResult(id, label, licensePlate)
    }

    private inline fun parsePosition(
        reader: ProtoReader,
        onResult: (lat: Double, lon: Double, bearing: Float?, speed: Float?) -> Unit,
    ) {
        var lat           = Double.NaN
        var lon           = Double.NaN
        var bearing: Float? = null
        var speed: Float?   = null
        while (!reader.isAtEnd) {
            val tag      = reader.readTag() ?: break
            val fieldNum = tag ushr 3
            val wireType = tag and 0x07

            when {
                (fieldNum == 1) && (wireType == WIRE_FIXED32) -> lat = reader.readFloat().toDouble()
                (fieldNum == 2) && (wireType == WIRE_FIXED32) -> lon = reader.readFloat().toDouble()
                (fieldNum == 3) && (wireType == WIRE_FIXED32) -> {
                    val v = reader.readFloat()
                    if (v.isFinite() && (v > 0f)) bearing = v
                }
                (fieldNum == 5) && (wireType == WIRE_FIXED32) -> {
                    val v = reader.readFloat()
                    if (v.isFinite() && (v > 0f)) speed = v
                }
                else -> if (!reader.skipField(wireType)) break
            }
        }
        onResult(lat, lon, bearing, speed)
    }

    private inline fun parseStopTimeUpdate(
        reader: ProtoReader,
        onResult: (stopSeq: Int?, stopId: String?, delaySeconds: Int?) -> Unit,
    ) {
        var stopSeq: Int?        = null
        var stopId: String?      = null
        var arrivalDelay: Int?   = null
        var departureDelay: Int? = null

        while (!reader.isAtEnd) {
            val tag      = reader.readTag() ?: break
            val fieldNum = tag ushr 3
            val wireType = tag and 0x07

            when {
                (fieldNum == 1) && (wireType == WIRE_VARINT)           -> stopSeq        = reader.readVarint64().toInt()
                (fieldNum == 2) && (wireType == WIRE_LENGTH_DELIMITED) -> arrivalDelay   = reader.readSubReader()?.let(::parseStopTimeEventDelay)
                (fieldNum == 3) && (wireType == WIRE_LENGTH_DELIMITED) -> departureDelay = reader.readSubReader()?.let(::parseStopTimeEventDelay)
                (fieldNum == 4) && (wireType == WIRE_LENGTH_DELIMITED) -> stopId         = reader.readString().takeIf { it.isNotEmpty() }
                else                                                   -> if (!reader.skipField(wireType)) break
            }
        }

        onResult(stopSeq, stopId, arrivalDelay ?: departureDelay)
    }

    private fun parseStopTimeEventDelay(reader: ProtoReader): Int? {
        var delay: Int? = null
        while (!reader.isAtEnd) {
            val tag      = reader.readTag() ?: break
            val fieldNum = tag ushr 3
            val wireType = tag and 0x07

            when {
                (fieldNum == 1) && (wireType == WIRE_VARINT) -> delay = reader.readVarint64().toInt()
                else                                         -> if (!reader.skipField(wireType)) break
            }
        }
        return delay
    }
}

private class ProtoReader(
    private val data: ByteArray,
    private var pos: Int,
    private val limit: Int,
) {
    val isAtEnd: Boolean get() = pos >= limit

    fun readTag(): Int? {
        if (pos >= limit) return null
        val raw = readVarint64().toInt()
        return if (raw == 0) null else raw
    }

    fun readVarint64(): Long {
        var result = 0L
        var shift  = 0
        while ((pos < limit) && (shift < 64)) {
            val b = data[pos++].toInt() and 0xFF
            result = result or ((b and 0x7F).toLong() shl shift)
            if ((b and 0x80) == 0) return result
            shift += 7
        }
        pos = limit
        return result
    }

    fun readFixed32(): Int {
        if (pos + 4 > limit) {
            pos = limit
            return 0
        }
        val b0 = data[pos++].toInt() and 0xFF
        val b1 = data[pos++].toInt() and 0xFF
        val b2 = data[pos++].toInt() and 0xFF
        val b3 = data[pos++].toInt() and 0xFF
        return b0 or (b1 shl 8) or (b2 shl 16) or (b3 shl 24)
    }

    fun readFloat(): Float = Float.fromBits(readFixed32())

    fun readString(): String {
        val len = readVarint64().toInt()
        if ((len <= 0) || (pos + len > limit)) {
            if (len > 0) pos = limit
            return ""
        }
        val start = pos
        pos += len
        return data.decodeToString(startIndex = start, endIndex = pos)
    }

    fun readSubReader(): ProtoReader? {
        val len = readVarint64().toInt()
        if ((len < 0) || (pos + len > limit)) {
            pos = limit
            return null
        }
        val sub = ProtoReader(data, pos, pos + len)
        pos += len
        return sub
    }

    fun skipField(wireType: Int): Boolean = when (wireType) {
        WIRE_VARINT -> {
            readVarint64()
            true
        }
        WIRE_FIXED64 -> {
            pos = (pos + 8).coerceAtMost(limit)
            true
        }
        WIRE_LENGTH_DELIMITED -> {
            val len = readVarint64().toInt()
            if (len < 0) {
                pos = limit
                false
            } else {
                pos = (pos + len).coerceAtMost(limit)
                true
            }
        }
        WIRE_FIXED32 -> {
            pos = (pos + 4).coerceAtMost(limit)
            true
        }
        else -> {
            pos = limit
            false
        }
    }
}
