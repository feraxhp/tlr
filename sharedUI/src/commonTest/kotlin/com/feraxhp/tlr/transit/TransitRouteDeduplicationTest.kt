package com.feraxhp.tlr.transit

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.test.Test

import com.feraxhp.tlr.viewModel.scoreRouteSearchMatch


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
    fun normalizesUnicodeDecomposedAndComposedSpanishAccentsAndDotSpacingEqually() {
        val nfc = normalizeVariantLongName("Metrovivienda || Portal Américas")
        val nfd = normalizeVariantLongName("Metrovivienda || Portal Ame\u0301ricas")

        assertEquals(nfc, nfd)
        assertEquals(
            normalizeVariantLongName("A520 Est.Las Nieves || G520 Bosa San Diego"),
            normalizeVariantLongName("A520 Est. Las Nieves || G520 Bosa San Diego Ciclovía"),
        )
        assertTrue(isCicloviaVariant("Germania || Las Acacias Ciclovía"))
        assertTrue(isCicloviaVariant("Germania || Las Acacias Ciclovi\u0301a"))
        assertTrue(isFestivoVariant("A814 Porciúncula || L814 Horacio Orjuela Festivo"))
    }

    @Test
    fun mergesPairedCodeFamilyAcrossCombinedSingleAndHyphenatedCicloviaVariants() {
        val fullStops    = (1..40).map { "tm:$it" }
        val cicloStops   = (1..26).map { "tm:$it" } + (101..114).map { "sitp:D$it" }
        val shuttleStops = (1..7).map { "tm:$it" }

        val dtos = listOf(
            sampleDto("13179", "MK86",    "M86 KR 7 CLL 107A || K86 Portal ElDorado", 6, fullStops,    "poly_reg"),
            sampleDto("14102", "M86",     "KR 7 CLL 107A || K86 Portal ElDorado", 6, fullStops,    "poly_reg"),
            sampleDto("13821", "M86",     "KR 7 CLL 107A || K86 Portal ElDorado Ciclovía", 6, cicloStops,   "poly_ciclo"),
            sampleDto("14066", "M86",     "KR 7 CLL 107A", 6, fullStops.take(22), "poly_half"),
            sampleDto("13027", "K86",     "Aeropuerto || Portal ElDorado", 6, shuttleStops, "poly_shuttle"),
            sampleDto("11488", "M86-K86", "K86 Aeropuerto El Dorado || K86 Portal Eldorado Ciclovía", 6, shuttleStops, "poly_shuttle_c"),
        )

        val merged = mergeScheduleVariants(dtos)

        assertEquals(1, merged.size)
        val mk86 = merged.first()
        assertEquals("MK86", mk86.shortName)
        assertEquals("13179", mk86.id)
        assertEquals(setOf("13179", "14102", "13821", "14066", "13027", "11488"), mk86.gtfsRouteIds)
        assertEquals(setOf("M86", "K86", "M86-K86"), mk86.aliasShortNames)
        assertEquals("poly_ciclo", mk86.geometryForGtfsId("13821")?.encodedPolyline)
        assertEquals(cicloStops.size, mk86.geometryForGtfsId("13821")?.stops?.size)

        val index = TransitRouteIndex(version = "test", routes = merged)
        assertEquals(mk86, index.resolveRoute("14102"))
        assertEquals(mk86, index.resolveRoute("13821"))
        assertEquals(0, scoreRouteSearchMatch(mk86, "mk86"))
        assertEquals(1, scoreRouteSearchMatch(mk86, "m86"))
        assertEquals(1, scoreRouteSearchMatch(mk86, "k86"))
        assertEquals(1, scoreRouteSearchMatch(mk86, "m86-k86"))
    }

    @Test
    fun derivesMissingHalfCodeAliasFromLongNameAndMergesHyphenatedCiclovia() {
        val fullStops  = (1..29).map { "tm:$it" }
        val cicloStops = (1..24).map { "tm:$it" } + (201..203).map { "sitp:C$it" }

        val dtos = listOf(
            sampleDto("13833", "ML82",    "M82 CLL134 KR 7 || L82 Portal 20 de Julio", 6, fullStops,  "poly_reg"),
            sampleDto("14099", "M82",     "CLL134 KR 7 || L82 Portal 20 de Julio", 6, fullStops,  "poly_reg"),
            sampleDto("13825", "M82-L82", "M82 CLL134 KR 7 || L82 Portal 20 de Julio Ciclovía", 6, cicloStops, "poly_ciclo"),
        )

        val merged = mergeScheduleVariants(dtos)

        assertEquals(1, merged.size)
        val ml82 = merged.first()
        assertEquals("ML82", ml82.shortName)
        assertEquals(setOf("13833", "14099", "13825"), ml82.gtfsRouteIds)
        assertTrue("M82" in ml82.aliasShortNames)
        assertTrue("L82" in ml82.aliasShortNames)
        assertTrue("M82-L82" in ml82.aliasShortNames)
        assertEquals(1, scoreRouteSearchMatch(ml82, "l82"))
    }

    @Test
    fun absorbsRenamedCicloviaAndFestivoVariantsWithoutDroppingRegularPrimary() {
        val regStops   = (1..40).map { "sitp:S$it" }
        val cicloStops = (1..38).map { "sitp:S$it" } + listOf("sitp:D1", "sitp:D2")
        val festStops  = (1..40).map { "sitp:S$it" } + listOf("sitp:F1", "sitp:F2")

        val dtos = listOf(
            sampleDto("12374", "DH216", "H216 Villa Mayor || D216 La Florida", 3, regStops,   "poly_dh_reg"),
            sampleDto("13289", "DH216", "H216 Centro Mayor || D216 Engativá Ciclovía", 3, cicloStops, "poly_dh_ciclo"),
            sampleDto("12506", "LH803", "H803 Sena NQS || L803 Gaviotas", 3, regStops,   "poly_lh_reg"),
            sampleDto("12507", "LH803", "H803 Sena NQS || L803 Doña Liliana Festivo", 3, festStops,  "poly_lh_fest"),
        )

        val merged = mergeScheduleVariants(dtos)

        assertEquals(2, merged.size)
        val dh216 = merged.first { it.shortName == "DH216" }
        assertEquals("12374", dh216.id)
        assertEquals(setOf("12374", "13289"), dh216.gtfsRouteIds)
        assertEquals("poly_dh_ciclo", dh216.geometryForGtfsId("13289")?.encodedPolyline)
        assertEquals(setOf("D216", "H216"), dh216.aliasShortNames)

        val lh803 = merged.first { it.shortName == "LH803" }
        assertEquals("12506", lh803.id)
        assertEquals(setOf("12506", "12507"), lh803.gtfsRouteIds)
        assertEquals("poly_lh_fest", lh803.geometryForGtfsId("12507")?.encodedPolyline)
    }

    @Test
    fun keepsDistinctDirectionalTroncalesUnrelatedPrefixesAndExtendedCorridorsSeparate() {
        val dtos = listOf(
            // Agency 1 opposite-direction troncales must stay separate.
            sampleDto("14078", "B12", "P. Norte", 1, (1..12).map { "tm:$it" }),
            sampleDto("14077", "G12", "P. Sur",   1, (1..12).map { "tm:$it" }),

            // Non-zone 2-letter prefixes with same numeric core must stay separate and generate no bogus aliases.
            sampleDto("12741", "SE10", "Germania || Engativá",    3, (1..30).map { "sitp:A$it" }),
            sampleDto("10725", "TC10", "AK 7 AC 170 || Portal Norte", 3, (1..20).map { "sitp:B$it" }),

            // Short-turn CL155 must NEVER swallow full directional C155/L155.
            sampleDto("13139", "CL155", "L155 Gaviotas || C155 Av 1 de mayo", 3, (1..20).map { "sitp:M$it" }),
            sampleDto("14194", "C155",  "Suba Gaitana", 3, (1..40).map { "sitp:C$it" }),
            sampleDto("12889", "L155",  "Gaviotas",     3, (1..42).map { "sitp:L$it" }),

            // Shorter BG902 (Calle 170) must NEVER swallow extended B902 (Calle 222) or G902 (86% overlap).
            sampleDto("13954", "BG902", "B902 Calle 170 || G902 Metrovivienda", 3, (1..50).map { "sitp:N$it" }),
            sampleDto("12963", "B902",  "Calle 222", 3, (1..25).map { "sitp:N$it" } + (1..6).map { "sitp:EXT$it" }),
            sampleDto("13952", "G902",  "Metrovivienda", 3, (26..50).map { "sitp:N$it" } + (1..5).map { "sitp:GEXT$it" }),
        )

        val merged = mergeScheduleVariants(dtos)

        assertEquals(10, merged.size)
        val se10 = merged.first { it.shortName == "SE10" }
        assertTrue(se10.aliasShortNames.isEmpty())

        val b902  = merged.first { it.shortName == "B902" }
        val bg902 = merged.first { it.shortName == "BG902" }
        val b902Score  = assertNotNull(scoreRouteSearchMatch(b902, "b902"))
        val bg902Score = assertNotNull(scoreRouteSearchMatch(bg902, "b902"))
        assertTrue(b902Score < bg902Score)
        assertFalse("SE10" in merged.first { it.shortName == "TC10" }.aliasShortNames)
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

    private fun sampleDto(
        id: String,
        shortName: String,
        longName: String,
        agencyId: Int,
        stopKeys: List<String>,
        polyline: String = "",
    ): CompactGtfsRouteDto = CompactGtfsRouteDto(
        id = id,
        shortName = shortName,
        longName = longName,
        agencyId = agencyId,
        colorHex = "#43A047",
        stops = stopKeys,
        polyline = polyline,
    )
}
