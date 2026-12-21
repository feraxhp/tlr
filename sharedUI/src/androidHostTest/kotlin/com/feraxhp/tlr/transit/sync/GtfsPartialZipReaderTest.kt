package com.feraxhp.tlr.transit.sync

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue


class GtfsPartialZipReaderTest {

    @Test
    fun stopsImmediatelyAfterReadingCalendarDatesAndRoutesBeforeHugeStopTimes() {
        val calendarDatesContent = "service_id,date,exception_type\n4,20261225,1\n"
        val routesContent        = "agency_id,route_id,route_short_name,route_long_name\n6,13522,MK86,MK86 Hda Santa Barbara || Aeropuerto\n"
        val hugeStopTimesBytes   = Random(42).nextBytes(2 * 1024 * 1024) // 2 MB incompressible payload

        val zipBytes = buildZipBytes(
            listOf(
                "calendar_dates.txt" to calendarDatesContent.encodeToByteArray(),
                "routes.txt" to routesContent.encodeToByteArray(),
                "stop_times.txt" to hugeStopTimesBytes,
            ),
        )

        assertTrue(zipBytes.size > 1_500_000, "Synthetic ZIP should be > 1.5 MB")

        val extracted = extractPartialGtfsFromStream(
            input = ByteArrayInputStream(zipBytes),
            maxBytes = 64L * 1024L,
        )

        assertEquals(routesContent, extracted.routesTxt)
        assertEquals(calendarDatesContent, extracted.calendarDatesTxt)
        assertTrue(
            extracted.bytesRead < 16L * 1024L,
            "Expected partial reader to stop well below 16 KB, but read ${extracted.bytesRead} bytes",
        )
    }

    @Test
    fun enforcesStrictCapWhenHugeEntryPrecedesRoutesTxt() {
        val hugeLeadingEntry = Random(7).nextBytes(256 * 1024)
        val routesContent    = "agency_id,route_id,route_short_name,route_long_name\n1,14175,F19,Banderas\n"

        val zipBytes = buildZipBytes(
            listOf(
                "stop_times.txt" to hugeLeadingEntry,
                "routes.txt" to routesContent.encodeToByteArray(),
            ),
        )

        assertFailsWith<PartialZipCapExceededException> {
            extractPartialGtfsFromStream(
                input = ByteArrayInputStream(zipBytes),
                maxBytes = 32L * 1024L,
            )
        }
    }

    @Test
    fun returnsRoutesEvenIfCalendarDatesSitsPastCap() {
        val routesContent        = "agency_id,route_id,route_short_name,route_long_name\n1,14175,F19,Banderas\n"
        val hugeMiddleEntry      = Random(99).nextBytes(256 * 1024)
        val calendarDatesContent = "service_id,date,exception_type\n4,20261225,1\n"

        val zipBytes = buildZipBytes(
            listOf(
                "routes.txt" to routesContent.encodeToByteArray(),
                "stop_times.txt" to hugeMiddleEntry,
                "calendar_dates.txt" to calendarDatesContent.encodeToByteArray(),
            ),
        )

        val extracted = extractPartialGtfsFromStream(
            input = ByteArrayInputStream(zipBytes),
            maxBytes = 32L * 1024L,
        )

        assertEquals(routesContent, extracted.routesTxt)
        assertNull(extracted.calendarDatesTxt)
        assertTrue(extracted.bytesRead <= 32L * 1024L)
    }

    private fun buildZipBytes(entries: List<Pair<String, ByteArray>>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zos ->
            entries.forEach { (name, payload) ->
                zos.putNextEntry(ZipEntry(name))
                zos.write(payload)
                zos.closeEntry()
            }
        }
        return out.toByteArray()
    }
}
