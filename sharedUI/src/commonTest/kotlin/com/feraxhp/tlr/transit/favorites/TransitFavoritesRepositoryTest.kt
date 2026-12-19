package com.feraxhp.tlr.transit.favorites

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.Test

import com.russhwolf.settings.Settings

import com.feraxhp.tlr.transit.data.entities.TmStationEntity
import com.feraxhp.tlr.transit.ActiveJourneyBuilder
import com.feraxhp.tlr.transit.TransitStopDirectory
import com.feraxhp.tlr.transit.TransitRouteIndex
import com.feraxhp.tlr.transit.TransitRouteStop
import com.feraxhp.tlr.transit.TransitAgency
import com.feraxhp.tlr.transit.TransitRoute


class TransitFavoritesRepositoryTest {

    @Test
    fun addsDeduplicatesRenamesDeletesAndPersistsFavoritesAcrossRestarts() {
        val backing = InMemorySettings()
        var now     = 1_000_000L
        val repo    = TransitFavoritesRepository(
            settings = backing,
            nowMillisProvider = {
                now += 100L
                now
            },
        )

        val stationCandidate = FavoriteCandidate.Station(
            stopKey = "tm:10",
            defaultName = "Calle 72",
            zoneLetter = "A",
            isTm = true,
            subtitle = "Estación TransMilenio · Zona A",
        )
        val routeCandidate = FavoriteCandidate.Route(
            routeId = "route-b75",
            shortName = "B75",
            longName = "Portal Norte",
            colorHex = "#D32F2F",
            agencyLabel = "TransMilenio",
        )
        val journeyCandidate = FavoriteCandidate.Journey(
            journeyId = "transfer:tm:10->tm:20->tm:30",
            stopKeys = listOf("tm:10", "tm:30"),
            originName = "Calle 72",
            destinationName = "Portal Norte",
            legs = listOf(
                SavedJourneyLeg(
                    fromStopKey = "tm:10",
                    toStopKey = "tm:20",
                    fromStopName = "Calle 72",
                    toStopName = "Héroes",
                    routeId = "route-b75",
                    routeShortName = "B75",
                    routeColorHex = "#D32F2F",
                ),
                SavedJourneyLeg(
                    fromStopKey = "tm:20",
                    toStopKey = "tm:30",
                    fromStopName = "Héroes",
                    toStopName = "Portal Norte",
                    routeId = "route-b12",
                    routeShortName = "B12",
                    routeColorHex = "#1565C0",
                ),
            ),
        )

        val savedStation = repo.add(stationCandidate)
        val duplicate    = repo.add(stationCandidate)
        assertEquals(savedStation.id, duplicate.id)
        assertEquals(1, repo.favorites.value.size)

        val savedRoute   = repo.add(routeCandidate)
        val savedJourney = repo.add(journeyCandidate, customName = "Casa -> Trabajo")

        assertEquals(3, repo.favorites.value.size)
        assertEquals(savedStation.id, repo.findMatch(stationCandidate)?.id)
        assertEquals(savedRoute.id, repo.findMatch(routeCandidate)?.id)
        assertEquals(savedJourney.id, repo.findMatch(journeyCandidate)?.id)

        assertFalse(repo.rename(savedStation.id, "   "))
        assertTrue(repo.rename(savedStation.id, "  Estación Oficina  "))
        assertEquals(
            "Estación Oficina",
            repo.favorites.value.first { it.id == savedStation.id }.name,
        )

        // Reload in a brand-new repository backed by the same Settings instance.
        val reloaded = TransitFavoritesRepository(settings = backing)
        assertEquals(3, reloaded.favorites.value.size)
        val reloadedJourney = assertIs<TransitFavorite.Journey>(
            reloaded.favorites.value.first { it.id == savedJourney.id },
        )
        assertEquals("Casa -> Trabajo", reloadedJourney.name)
        assertTrue(reloadedJourney.isTransfer)
        assertEquals(listOf("route-b75", "route-b12"), reloadedJourney.legRouteIds)

        assertTrue(reloaded.delete(savedRoute.id))
        assertNull(reloaded.findMatch(routeCandidate))
        assertEquals(2, reloaded.favorites.value.size)
    }

    @Test
    fun replaceJourneyUpdatesSavedLegsWhilePreservingNameAndIdentity() {
        val backing = InMemorySettings()
        val repo    = TransitFavoritesRepository(
            settings = backing,
            nowMillisProvider = { 5_000L },
        )

        val initial = FavoriteCandidate.Journey(
            journeyId = "direct:route-b75",
            stopKeys = listOf("tm:1", "tm:3"),
            originName = "Sur",
            destinationName = "Norte",
            legs = listOf(
                SavedJourneyLeg(
                    fromStopKey = "tm:1",
                    toStopKey = "tm:3",
                    fromStopName = "Sur",
                    toStopName = "Norte",
                    routeId = "route-b75",
                    routeShortName = "B75",
                    routeColorHex = "#D32F2F",
                ),
            ),
        )
        val saved = assertIs<TransitFavorite.Journey>(repo.add(initial, customName = "Ruta Mañana"))

        val recalculated = FavoriteCandidate.Journey(
            journeyId = "transfer:tm:1->tm:2->tm:3",
            stopKeys = listOf("tm:1", "tm:3"),
            originName = "Sur",
            destinationName = "Norte",
            legs = listOf(
                SavedJourneyLeg(
                    fromStopKey = "tm:1",
                    toStopKey = "tm:2",
                    fromStopName = "Sur",
                    toStopName = "Centro",
                    routeId = "route-b10",
                    routeShortName = "B10",
                    routeColorHex = "#00897B",
                ),
                SavedJourneyLeg(
                    fromStopKey = "tm:2",
                    toStopKey = "tm:3",
                    fromStopName = "Centro",
                    toStopName = "Norte",
                    routeId = "route-b12",
                    routeShortName = "B12",
                    routeColorHex = "#1565C0",
                ),
            ),
        )

        val replaced = repo.replaceJourney(saved.id, recalculated)
        assertNotNull(replaced)
        assertEquals(saved.id, replaced.id)
        assertEquals("Ruta Mañana", replaced.name)
        assertEquals(saved.createdAtMillis, replaced.createdAtMillis)
        assertEquals("transfer:tm:1->tm:2->tm:3", replaced.journeyId)
        assertEquals(listOf("route-b10", "route-b12"), replaced.legRouteIds)

        assertNull(repo.findMatch(initial))
        assertEquals(saved.id, repo.findMatch(recalculated)?.id)
    }

    @Test
    fun activeJourneyBuilderFallsBackToSavedLegsWhenTopCandidatesDoNotContainJourney() {
        val stations = listOf(
            tmStation(1, "Sur",    4.6000),
            tmStation(2, "Centro", 4.6100),
            tmStation(3, "Norte",  4.6200),
        )
        val directory = TransitStopDirectory.build(stations, emptyList(), emptyList())
        val routeA    = TransitRoute(
            id = "route-a",
            gtfsRouteIds = setOf("gtfs-a"),
            shortName = "A10",
            longName = "Centro",
            agency = TransitAgency.TRANSMILENIO,
            colorHex = "#D32F2F",
            stops = listOf(TransitRouteStop("tm:1", "A"), TransitRouteStop("tm:2", "B")),
            encodedPolyline = "",
            stopKeySet = setOf("tm:1", "tm:2"),
            wagonByStopKey = mapOf("tm:1" to "A", "tm:2" to "B"),
        )
        val routeB = TransitRoute(
            id = "route-b",
            gtfsRouteIds = setOf("gtfs-b"),
            shortName = "B20",
            longName = "Norte",
            agency = TransitAgency.TRANSMILENIO,
            colorHex = "#1565C0",
            stops = listOf(TransitRouteStop("tm:2", "A"), TransitRouteStop("tm:3", "C")),
            encodedPolyline = "",
            stopKeySet = setOf("tm:2", "tm:3"),
            wagonByStopKey = mapOf("tm:2" to "A", "tm:3" to "C"),
        )
        val index     = TransitRouteIndex(version = "test", routes = listOf(routeA, routeB))
        val savedLegs = listOf(
            SavedJourneyLeg("tm:1", "tm:2", "Sur",    "Centro", "route-a", "A10", "#D32F2F"),
            SavedJourneyLeg("tm:2", "tm:3", "Centro", "Norte",  "route-b", "B20", "#1565C0"),
        )

        val result = ActiveJourneyBuilder.build(
            activeJourneyId = "saved:transfer",
            legRouteOverrides = emptyMap(),
            directJourneys = emptyList(),
            transferHubGroups = emptyList(),
            directory = directory,
            routeIndex = index,
            savedJourneyLegs = savedLegs,
        )

        assertNotNull(result)
        assertEquals(2, result.detail.legs.size)
        assertEquals("route-a", result.detail.legs[0].activeRoute.id)
        assertEquals("route-b", result.detail.legs[1].activeRoute.id)
        assertEquals(setOf("tm:2"), result.transferStopKeys)
        assertEquals(setOf("tm:1", "tm:2", "tm:3"), result.highlightedStopKeys)
    }

    private fun tmStation(
        id: Int,
        name: String,
        lat: Double,
    ) = TmStationEntity(
        objectId = id,
        stationNumber = id.toString(),
        name = name,
        trunkLine = "Caracas",
        trunkId = "A",
        address = "Cra 7",
        stationType = 2,
        wagonCount = 2,
        hasBikeParking = false,
        bikeCapacity = 0,
        hasWifi = false,
        latitude = lat,
        longitude = -74.0700,
    )

    private class InMemorySettings : Settings {
        private val store = LinkedHashMap<String, Any>()

        override val keys: Set<String> get() = store.keys.toSet()
        override val size: Int get() = store.size

        override fun clear() { store.clear() }
        override fun remove(key: String) { store.remove(key) }
        override fun hasKey(key: String): Boolean = key in store

        override fun putInt(key: String, value: Int) { store[key] = value }
        override fun getInt(key: String, defaultValue: Int): Int = store[key] as? Int ?: defaultValue
        override fun getIntOrNull(key: String): Int? = store[key] as? Int

        override fun putLong(key: String, value: Long) { store[key] = value }
        override fun getLong(key: String, defaultValue: Long): Long = store[key] as? Long ?: defaultValue
        override fun getLongOrNull(key: String): Long? = store[key] as? Long

        override fun putString(key: String, value: String) { store[key] = value }
        override fun getString(key: String, defaultValue: String): String = store[key] as? String ?: defaultValue
        override fun getStringOrNull(key: String): String? = store[key] as? String

        override fun putFloat(key: String, value: Float) { store[key] = value }
        override fun getFloat(key: String, defaultValue: Float): Float = store[key] as? Float ?: defaultValue
        override fun getFloatOrNull(key: String): Float? = store[key] as? Float

        override fun putDouble(key: String, value: Double) { store[key] = value }
        override fun getDouble(key: String, defaultValue: Double): Double = store[key] as? Double ?: defaultValue
        override fun getDoubleOrNull(key: String): Double? = store[key] as? Double

        override fun putBoolean(key: String, value: Boolean) { store[key] = value }
        override fun getBoolean(key: String, defaultValue: Boolean): Boolean = store[key] as? Boolean ?: defaultValue
        override fun getBooleanOrNull(key: String): Boolean? = store[key] as? Boolean
    }
}
