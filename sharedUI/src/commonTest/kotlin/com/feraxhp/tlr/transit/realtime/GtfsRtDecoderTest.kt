package com.feraxhp.tlr.transit.realtime

import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.Test


class GtfsRtDecoderTest {

    @Test
    fun decodesVehiclePositionsAndFiltersByGtfsRouteId() {
        val feedBytes = protoMessage {
            fieldBytes(1, protoMessage {
                fieldString(1, "2.0")
                fieldVarint(3, 1_765_900_000L)
            })
            fieldBytes(2, vehicleEntity(
                entityId = "e1",
                tripId = "trip-a",
                routeId = "1043",
                vehicleId = "veh-1",
                label = "Z93-4010",
                plate = "JTQ964",
                lat = 4.6512f,
                lon = -74.0621f,
                stopSeq = 4,
                stopId = "001A00",
                ts = 1_765_899_985L,
            ))
            fieldBytes(2, vehicleEntity(
                entityId = "e2",
                tripId = "trip-b",
                routeId = "9999",
                vehicleId = "veh-2",
                label = "T10620",
                plate = "ABC123",
                lat = 4.7000f,
                lon = -74.0500f,
                stopSeq = 2,
                stopId = "7106",
                ts = 1_765_899_990L,
            ))
        }

        val filtered = GtfsRtDecoder.decodePositions(
            bytes = feedBytes,
            gtfsRouteIds = setOf("1043"),
            fetchedAtEpochMillis = 1_765_900_010_000L,
        )

        assertEquals(1_765_900_000L, filtered.headerTimestampSeconds)
        assertEquals(1, filtered.vehicles.size)
        val bus = filtered.vehicles.first()
        assertEquals("veh-1", bus.vehicleId)
        assertEquals("Z93-4010", bus.label)
        assertEquals("JTQ964", bus.licensePlate)
        assertEquals("1043", bus.gtfsRouteId)
        assertEquals("trip-a", bus.tripId)
        assertEquals(4, bus.currentStopSequence)
        assertEquals("001A00", bus.stopId)
        assertEquals(1_765_899_985L, bus.timestampSeconds)
        assertTrue(bus.latitude in 4.651..4.652)
        assertTrue(bus.longitude in -74.063..-74.061)
        assertNull(bus.speedMetersPerSecond)
        assertNull(bus.bearingDegrees)
    }

    @Test
    fun decodesPositiveAndNegativeSignedArrivalDelaysFromTripUpdates() {
        val feedBytes = protoMessage {
            fieldBytes(1, protoMessage {
                fieldVarint(3, 1_765_900_020L)
            })
            fieldBytes(2, tripUpdateEntity(
                tripId = "trip-late",
                routeId = "1043",
                vehicleId = "veh-late",
                stopSeq = 5,
                stopId = "7106",
                arrivalDelaySeconds = 240,
            ))
            fieldBytes(2, tripUpdateEntity(
                tripId = "trip-early",
                routeId = "1043",
                vehicleId = "veh-early",
                stopSeq = 6,
                stopId = "7107",
                arrivalDelaySeconds = -180,
            ))
        }

        val snapshot = GtfsRtDecoder.decodeTripUpdates(
            bytes = feedBytes,
            gtfsRouteIds = setOf("1043"),
        )

        assertEquals(1_765_900_020L, snapshot.headerTimestampSeconds)
        assertEquals(240, snapshot.updatesByVehicleId["veh-late"]?.delaySeconds)
        assertEquals(-180, snapshot.updatesByVehicleId["veh-early"]?.delaySeconds)
        assertEquals(-180, snapshot.updatesByTripId["trip-early"]?.delaySeconds)
    }

    @Test
    fun buildsDirectAndCustomProxyUrlsCorrectly() {
        val api = KtorTransitRealtimeApi()
        val directConfig = TransitRealtimeConfig()
        val customConfig = TransitRealtimeConfig(
            baseUrl = "https://rt.example.com/",
            supportsRouteFiltering = true,
        )

        val directUrl = api.buildFeedUrl(directConfig, "positions.pb", setOf("200", "100"))
        val proxyUrl  = api.buildFeedUrl(customConfig, "positions.pb", setOf("200", "100"))

        assertEquals("https://gtfs.transmilenio.gov.co/positions.pb", directUrl)
        assertEquals("https://rt.example.com/positions.pb?routes=100,200", proxyUrl)
        api.close()
    }

    private fun vehicleEntity(
        entityId: String,
        tripId: String,
        routeId: String,
        vehicleId: String,
        label: String,
        plate: String,
        lat: Float,
        lon: Float,
        stopSeq: Int,
        stopId: String,
        ts: Long,
    ): ByteArray = protoMessage {
        fieldString(1, entityId)
        fieldBytes(4, protoMessage {
            fieldBytes(1, protoMessage {
                fieldString(1, tripId)
                fieldString(5, routeId)
            })
            fieldBytes(2, protoMessage {
                fieldFloat(1, lat)
                fieldFloat(2, lon)
            })
            fieldVarint(3, stopSeq.toLong())
            fieldVarint(5, ts)
            fieldString(7, stopId)
            fieldBytes(8, protoMessage {
                fieldString(1, vehicleId)
                fieldString(2, label)
                fieldString(3, plate)
            })
        })
    }

    private fun tripUpdateEntity(
        tripId: String,
        routeId: String,
        vehicleId: String,
        stopSeq: Int,
        stopId: String,
        arrivalDelaySeconds: Int,
    ): ByteArray = protoMessage {
        fieldString(1, "tu-$vehicleId")
        fieldBytes(3, protoMessage {
            fieldBytes(1, protoMessage {
                fieldString(1, tripId)
                fieldString(5, routeId)
            })
            fieldBytes(2, protoMessage {
                fieldVarint(1, stopSeq.toLong())
                fieldBytes(2, protoMessage {
                    // Protobuf int32 encodes negative values as 64-bit two's-complement varint.
                    fieldVarint(1, arrivalDelaySeconds.toLong())
                })
                fieldString(4, stopId)
            })
            fieldBytes(3, protoMessage {
                fieldString(1, vehicleId)
            })
        })
    }

    private class ProtoBuilder {
        private val out = ArrayList<Byte>(64)

        fun fieldVarint(fieldNum: Int, value: Long) {
            writeVarint(((fieldNum shl 3) or 0).toLong())
            writeVarint(value)
        }

        fun fieldFloat(fieldNum: Int, value: Float) {
            writeVarint(((fieldNum shl 3) or 5).toLong())
            val bits = value.toRawBits()
            out.add((bits and 0xFF).toByte())
            out.add(((bits ushr 8) and 0xFF).toByte())
            out.add(((bits ushr 16) and 0xFF).toByte())
            out.add(((bits ushr 24) and 0xFF).toByte())
        }

        fun fieldString(fieldNum: Int, value: String) {
            fieldBytes(fieldNum, value.encodeToByteArray())
        }

        fun fieldBytes(fieldNum: Int, payload: ByteArray) {
            writeVarint(((fieldNum shl 3) or 2).toLong())
            writeVarint(payload.size.toLong())
            payload.forEach(out::add)
        }

        private fun writeVarint(raw: Long) {
            var v = raw
            while (true) {
                if ((v and 0x7FL.inv()) == 0L) {
                    out.add(v.toByte())
                    return
                }
                out.add(((v.toInt() and 0x7F) or 0x80).toByte())
                v = v ushr 7
            }
        }

        fun toByteArray(): ByteArray = out.toByteArray()
    }

    private fun protoMessage(block: ProtoBuilder.() -> Unit): ByteArray {
        val builder = ProtoBuilder()
        builder.block()
        return builder.toByteArray()
    }
}
