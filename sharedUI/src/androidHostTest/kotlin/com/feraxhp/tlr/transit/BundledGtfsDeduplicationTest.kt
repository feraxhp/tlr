package com.feraxhp.tlr.transit

import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.test.Test

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json


class BundledGtfsDeduplicationTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Serializable
    private data class BundlePayload(
        val version: String = "",
        val routes: List<CompactGtfsRouteDto> = emptyList(),
    )

    @Test
    fun deduplicatesFullBundledGtfsSnapshotWithZeroOrphanCicloviaOrFestivoRoutes() {
        val rawFile = locateBundledGtfsFile()
        val payload = json.decodeFromString<BundlePayload>(rawFile.readText())
        val routes  = mergeScheduleVariants(payload.routes)
        val index   = TransitRouteIndex(version = payload.version, routes = routes)

        assertTrue(payload.routes.size > 1_000, "Expected full GTFS snapshot")
        assertTrue(routes.size < payload.routes.size)

        // Every raw GTFS route_id must still resolve through routeByGtfsId (zero dropped IDs).
        val rawIds = payload.routes.mapTo(HashSet()) { it.id }
        assertEquals(rawIds.size, index.routeByGtfsId.size)
        rawIds.forEach { rawId ->
            assertNotNull(index.routeByGtfsId[rawId], "Missing gtfsRouteId $rawId after merge")
        }

        // Zero orphan Ciclovía or Festivo routes should remain visible as standalone routes.
        val orphanSpecial = routes.filter { isCicloviaVariant(it.longName) || isFestivoVariant(it.longName) }
        assertTrue(
            orphanSpecial.isEmpty(),
            "Unexpected orphan Ciclovía/Festivo routes: ${orphanSpecial.map { "${it.shortName}:${it.longName}" }}",
        )

        // Paired Dual families merge completely and preserve all live GTFS IDs + aliases.
        val dual86 = routes.filter {
            (it.agency == TransitAgency.DUAL) && (it.shortName.uppercase() in setOf("MK86", "M86", "K86", "M86-K86"))
        }
        assertEquals(1, dual86.size)
        val mk86 = dual86.first()
        assertEquals("MK86", mk86.shortName)
        assertTrue(setOf("M86", "K86", "M86-K86").all { it in mk86.aliasShortNames })
        assertTrue(setOf("13179", "14102", "14103", "13821", "13027", "11488").all { it in mk86.gtfsRouteIds })
        assertNotNull(mk86.geometryForGtfsId("13821"))

        val dual82 = routes.filter {
            (it.agency == TransitAgency.DUAL) && (it.shortName.uppercase() in setOf("ML82", "M82", "L82", "M82-L82"))
        }
        assertEquals(1, dual82.size)
        val ml82 = dual82.first()
        assertEquals("ML82", ml82.shortName)
        assertTrue(setOf("M82", "L82", "M82-L82").all { it in ml82.aliasShortNames })
        assertTrue(setOf("13833", "14099", "14100", "13825").all { it in ml82.gtfsRouteIds })

        // Paired SITP families merge cleanly.
        val sitp306 = routes.filter {
            (it.agency == TransitAgency.SITP_URBANO) && (it.shortName.uppercase() in setOf("KA306", "A306", "K306"))
        }
        assertEquals(1, sitp306.size)
        assertEquals("KA306", sitp306.first().shortName)
        assertTrue(setOf("A306", "K306").all { it in sitp306.first().aliasShortNames })

        // Punctuation & renamed Ciclovía variants merge cleanly into single GA520 and DH216.
        assertEquals(1, routes.count { it.shortName == "GA520" })
        assertEquals(1, routes.count { it.shortName == "DH216" })

        // Distinct directional services and extended corridors MUST stay separate.
        assertTrue(routes.any { (it.agency == TransitAgency.TRANSMILENIO) && (it.shortName == "B12") })
        assertTrue(routes.any { (it.agency == TransitAgency.TRANSMILENIO) && (it.shortName == "G12") })
        assertTrue(routes.any { it.shortName == "SE10" })
        assertTrue(routes.any { it.shortName == "TC10" })
        assertTrue(routes.any { it.shortName == "C155" })
        assertTrue(routes.any { it.shortName == "L155" })
        assertTrue(routes.any { it.shortName == "B902" })
        assertTrue(routes.any { it.shortName == "G902" })
        assertFalse("S10" in routes.first { it.shortName == "SE10" }.aliasShortNames)
    }

    private fun locateBundledGtfsFile(): File {
        val candidates = listOf(
            File("src/commonMain/composeResources/files/transit_gtfs_index.json"),
            File("sharedUI/src/commonMain/composeResources/files/transit_gtfs_index.json"),
        )
        return candidates.firstOrNull(File::exists)
            ?: error("Could not locate transit_gtfs_index.json from ${File(".").absolutePath}")
    }
}
