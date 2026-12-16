package com.feraxhp.tlr.transit

import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.Test


class TransitRouteDeduplicationTest {

    @Test
    fun absorbsLegacyHalfLoopVariantsIntoActiveRoundTripPipeRouteWhilePreservingGtfsIds() {
        val fullLoop = sampleRoute(
            id = "13784",
            shortName = "16-7",
            longName = "La Estancia || Portal Eldorado",
            agency = TransitAgency.SITP_URBANO,
            stopKeys = (1..20).map { "sitp:S$it" },
        )
        val halfToPortal = sampleRoute(
            id = "13785",
            shortName = "16-7",
            longName = "Portal Eldorado",
            agency = TransitAgency.SITP_URBANO,
            stopKeys = (11..20).map { "sitp:S$it" },
        )
        val halfToLaEstancia = sampleRoute(
            id = "13786",
            shortName = "16-7",
            longName = "La Estancia",
            agency = TransitAgency.SITP_URBANO,
            stopKeys = (1..12).map { "sitp:S$it" },
        )

        val deduped = absorbSubsumedLoopVariants(listOf(fullLoop, halfToPortal, halfToLaEstancia))

        assertEquals(1, deduped.size)
        val merged = deduped.first()
        assertEquals("13784", merged.id)
        assertEquals("La Estancia || Portal Eldorado", merged.longName)
        assertEquals(setOf("13784", "13785", "13786"), merged.gtfsRouteIds)
    }

    @Test
    fun keepsDistinctDirectionalRoutesWhenPipeVariantIsShorterShortTurnLikeT26() {
        val shortPipe = sampleRoute(
            id = "12500",
            shortName = "T26",
            longName = "Palermo Sur || Molinos",
            agency = TransitAgency.SITP_URBANO,
            stopKeys = (1..6).map { "sitp:M$it" },
        )
        val dirA = sampleRoute(
            id = "12498",
            shortName = "T26",
            longName = "Palermo Sur",
            agency = TransitAgency.SITP_URBANO,
            stopKeys = (1..20).map { "sitp:A$it" },
        )
        val dirB = sampleRoute(
            id = "12499",
            shortName = "T26",
            longName = "Country Club",
            agency = TransitAgency.SITP_URBANO,
            stopKeys = (1..20).map { "sitp:B$it" },
        )

        val deduped = absorbSubsumedLoopVariants(listOf(shortPipe, dirA, dirB))

        assertEquals(3, deduped.size)
    }

    @Test
    fun neverMergesSameShortNameAcrossDifferentAgencies() {
        val tmC15 = sampleRoute(
            id = "14053",
            shortName = "C15",
            longName = "Portal Suba",
            agency = TransitAgency.TRANSMILENIO,
            stopKeys = listOf("tm:1", "tm:2", "tm:3"),
        )
        val sitpC15 = sampleRoute(
            id = "12803",
            shortName = "C15",
            longName = "Chapinero || Bosa San Diego",
            agency = TransitAgency.SITP_URBANO,
            stopKeys = listOf("tm:1", "tm:2", "tm:3", "sitp:A", "sitp:B"),
        )

        val deduped = absorbSubsumedLoopVariants(listOf(tmC15, sitpC15))

        assertEquals(2, deduped.size)
    }

    @Test
    fun absorbsShortTurnPipeVariantSharingEndpointIntoFullPipeRoute() {
        val full = sampleRoute(
            id = "13388",
            shortName = "16-1",
            longName = "Tierra Grata || Portal Eldorado",
            agency = TransitAgency.ALIMENTADOR,
            stopKeys = (1..12).map { "sitp:A$it" },
        )
        val shortTurn = sampleRoute(
            id = "13389",
            shortName = "16-1",
            longName = "Tierra Grata || 201A05 Centro Artesanal El Dorado",
            agency = TransitAgency.ALIMENTADOR,
            stopKeys = (1..10).map { "sitp:A$it" },
        )

        val deduped = absorbSubsumedLoopVariants(listOf(shortTurn, full))

        assertEquals(1, deduped.size)
        assertEquals("13388", deduped.first().id)
        assertEquals(setOf("13388", "13389"), deduped.first().gtfsRouteIds)
    }

    @Test
    fun normalizesUnicodeDecomposedAndComposedSpanishAccentsEqually() {
        val nfc = normalizeVariantLongName("Metrovivienda || Portal Américas")
        val nfd = normalizeVariantLongName("Metrovivienda || Portal Ame\u0301ricas")

        assertEquals(nfc, nfd)
        assertTrue(isCicloviaVariant("Germania || Las Acacias Ciclovía"))
        assertTrue(isCicloviaVariant("Germania || Las Acacias Ciclovi\u0301a"))
    }

    private fun sampleRoute(
        id: String,
        shortName: String,
        longName: String,
        agency: TransitAgency,
        stopKeys: List<String>,
    ): TransitRoute {
        val stops = stopKeys.map { TransitRouteStop(stopKey = it, wagonHint = null) }
        return TransitRoute(
            id = id,
            gtfsRouteIds = setOf(id),
            shortName = shortName,
            longName = longName,
            agency = agency,
            colorHex = "#43A047",
            stops = stops,
            encodedPolyline = "",
            stopKeySet = stopKeys.toSet(),
            wagonByStopKey = emptyMap(),
        )
    }
}
