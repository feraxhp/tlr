package com.feraxhp.tlr.transit.sync

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate

import com.feraxhp.tlr.transit.parseTransitRouteIndexJson


class GtfsIndexSyncServiceTest {

    @Test
    fun applyRouteIdPatchMapsRotatedIdsVariantsAndDisambiguatesDirections() {
        val baseIndex = parseTransitRouteIndexJson(SAMPLE_BASE_INDEX_JSON)

        val routesCsv = """
            agency_id,route_color,route_id,route_long_name,route_short_name,route_text_color,route_type
            6,ff0000,13522,MK86 Hda Santa Barbara || Aeropuerto,MK86,ffffff,3
            6,ff0000,19999,M86-K86 Hda Santa Barbara || Aeropuerto Ciclovia,M86-K86,ffffff,3
            1,ff0000,14175,Banderas,F19,ffffff,3
            6,ff0000,13421,P85-M85 Museo Nacional || Portal Usme,P85-M85,ffffff,3
            1,ff0000,19001,Héroes,4,ffffff,3
            1,ff0000,19002,Portal Sur,4,ffffff,3
        """.trimIndent()

        val calendarDatesCsv = """
            service_id,date,exception_type
            4,20261225,1
            4,20270101,1
            1,20270101,2
        """.trimIndent()

        val patch = parseGtfsRouteIdPatch(
            version = "20261222",
            gtfsLastModified = "2026-12-22T04:20:00-05:00",
            routesTxt = routesCsv,
            calendarDatesTxt = calendarDatesCsv,
        )

        val applied = baseIndex.applyRouteIdPatch(patch)
        val patched = applied.index

        assertEquals("20261222", patched.version)
        assertEquals(6, applied.addedRouteIdsCount)

        // Rotated MK86 regular + Ciclovía IDs both resolve to canonical MK86 while preserving old ID.
        val mk86 = patched.resolveRoute("13522")
        assertNotNull(mk86)
        assertEquals("MK86", mk86.shortName)
        assertEquals(mk86.id, patched.resolveRoute("13509")?.id)
        assertEquals(mk86.id, patched.resolveRoute("19999")?.id)
        assertTrue("19999" in mk86.cicloviaGtfsIds)

        // Rotated F19 and hyphenated P85-M85 bind to their canonical routes.
        assertEquals("F19", patched.resolveRoute("14175")?.shortName)
        assertEquals("PM85", patched.resolveRoute("13421")?.shortName)

        // Directional Ruta Fácil `4` routes disambiguate cleanly by longName.
        assertEquals("Héroes", patched.resolveRoute("19001")?.longName)
        assertEquals("Portal Sur", patched.resolveRoute("19002")?.longName)

        // New holiday parsed (`exception_type=1` only).
        assertTrue(LocalDate(2027, 1, 1) in patched.holidayDates)
        assertTrue(LocalDate(2026, 12, 25) in patched.holidayDates)
    }

    @Test
    fun tier1FullIndexSucceedsWithoutCallingTier2AndPersistsCache() = runTest {
        val storage = InMemoryGtfsCacheStorage()
        val fakeClient = FakeGtfsRemoteClient(
            publishedMeta = Result.success(GtfsPublishedMeta(version = "20261222", routeCount = 6)),
            publishedIndexJson = Result.success(SAMPLE_NEWER_INDEX_JSON),
            upstreamManifest = Result.failure(AssertionError("Tier 2 should not be called when Tier 1 is fresh")),
        )

        val service = GtfsIndexSyncService(
            cacheStorage = storage,
            remoteClient = fakeClient,
            bundledLoader = { parseTransitRouteIndexJson(SAMPLE_BASE_INDEX_JSON) },
            bogotaTodayProvider = { LocalDate(2026, 12, 22) },
            nowMillisProvider = { 1_000_000L },
            minValidFullRoutes = 1,
            minValidPatchRoutes = 1,
        )

        val initial = service.loadInitialIndex().index
        assertEquals("20261221", initial.version)

        val outcome = service.syncIfNeeded(currentIndex = initial, force = false)
        assertTrue(outcome.updated)
        assertEquals("20261222", outcome.index.version)
        assertEquals("MK86", outcome.index.resolveRoute("13522")?.shortName)
        assertEquals(0, fakeClient.manifestCalls)
        assertEquals(0, fakeClient.partialZipCalls)

        val status = assertIs<GtfsSyncStatus.UpToDate>(outcome.status)
        assertEquals(GtfsIndexSource.REMOTE_FULL, status.source)

        // Cold restart loads the newer cached full snapshot immediately without network.
        val reloaded = service.loadInitialIndex()
        assertEquals("20261222", reloaded.index.version)
        assertEquals(GtfsIndexSource.REMOTE_FULL, reloaded.source)
    }

    @Test
    fun tier1FailureFallsBackToTier2PartialZipPatch() = runTest {
        val storage = InMemoryGtfsCacheStorage()
        val partialRoutes = """
            agency_id,route_id,route_short_name,route_long_name
            6,13522,MK86,MK86 Hda Santa Barbara || Aeropuerto
            1,14175,F19,Banderas
        """.trimIndent()

        val fakeClient = FakeGtfsRemoteClient(
            publishedMeta = Result.failure(IllegalStateException("HTTP 404 from GitHub Pages")),
            upstreamManifest = Result.success(
                GtfsUpstreamManifestInfo(
                    version = "20261222",
                    lastModified = "2026-12-22T04:20:33-05:00",
                ),
            ),
            partialZipEntries = Result.success(
                GtfsPartialZipEntries(
                    routesTxt = partialRoutes,
                    calendarDatesTxt = "service_id,date,exception_type\n4,20261225,1\n",
                    bytesRead = 12_980L,
                ),
            ),
        )

        val service = GtfsIndexSyncService(
            cacheStorage = storage,
            remoteClient = fakeClient,
            bundledLoader = { parseTransitRouteIndexJson(SAMPLE_BASE_INDEX_JSON) },
            bogotaTodayProvider = { LocalDate(2026, 12, 22) },
            nowMillisProvider = { 1_000_000L },
            minValidFullRoutes = 1,
            minValidPatchRoutes = 1,
        )

        val initial = service.loadInitialIndex().index
        val outcome = service.syncIfNeeded(currentIndex = initial, force = false)

        assertTrue(outcome.updated)
        assertEquals("20261222", outcome.index.version)
        assertEquals("MK86", outcome.index.resolveRoute("13522")?.shortName)
        assertEquals("F19", outcome.index.resolveRoute("14175")?.shortName)
        assertEquals(1, fakeClient.manifestCalls)
        assertEquals(1, fakeClient.partialZipCalls)

        val status = assertIs<GtfsSyncStatus.UpToDate>(outcome.status)
        assertEquals(GtfsIndexSource.PARTIAL_PATCH, status.source)

        // Cold restart re-applies the cached partial patch automatically.
        val reloaded = service.loadInitialIndex()
        assertEquals("20261222", reloaded.index.version)
        assertEquals(GtfsIndexSource.PARTIAL_PATCH, reloaded.source)
        assertEquals("MK86", reloaded.index.resolveRoute("13522")?.shortName)
    }

    @Test
    fun tier1FailureWithUpToDateUpstreamManifestSkipsPartialZipDownload() = runTest {
        val fakeClient = FakeGtfsRemoteClient(
            publishedMeta = Result.failure(IllegalStateException("HTTP 404")),
            upstreamManifest = Result.success(
                GtfsUpstreamManifestInfo(
                    version = "20261221",
                    lastModified = "2026-12-21T04:20:33-05:00",
                ),
            ),
        )

        val service = GtfsIndexSyncService(
            cacheStorage = InMemoryGtfsCacheStorage(),
            remoteClient = fakeClient,
            bundledLoader = { parseTransitRouteIndexJson(SAMPLE_BASE_INDEX_JSON) },
            bogotaTodayProvider = { LocalDate(2026, 12, 21) },
            nowMillisProvider = { 1_000_000L },
            minValidFullRoutes = 1,
            minValidPatchRoutes = 1,
        )

        val initial = service.loadInitialIndex().index
        val outcome = service.syncIfNeeded(currentIndex = initial, force = false)

        assertFalse(outcome.updated)
        assertEquals(1, fakeClient.manifestCalls)
        assertEquals(0, fakeClient.partialZipCalls)
        val status = assertIs<GtfsSyncStatus.UpToDate>(outcome.status)
        assertEquals(GtfsIndexSource.BUNDLED, status.source)
    }

    @Test
    fun bothTiersFailingEmitsTier3OutdatedWarning() = runTest {
        val fakeClient = FakeGtfsRemoteClient(
            publishedMeta = Result.failure(IllegalStateException("GitHub Pages unavailable")),
            upstreamManifest = Result.failure(IllegalStateException("TransMilenio timeout")),
        )

        val service = GtfsIndexSyncService(
            cacheStorage = InMemoryGtfsCacheStorage(),
            remoteClient = fakeClient,
            bundledLoader = { parseTransitRouteIndexJson(SAMPLE_BASE_INDEX_JSON) },
            bogotaTodayProvider = { LocalDate(2026, 12, 22) },
            nowMillisProvider = { 1_000_000L },
            minValidFullRoutes = 1,
            minValidPatchRoutes = 1,
        )

        val initial = service.loadInitialIndex().index
        val outcome = service.syncIfNeeded(currentIndex = initial, force = false)

        assertFalse(outcome.updated)
        val warning = assertIs<GtfsSyncStatus.OutdatedWarning>(outcome.status)
        assertEquals("20261221", warning.activeVersion)
        assertTrue(warning.reason.contains("GitHub Pages"))
        assertTrue(warning.reason.contains("GTFS directo"))
    }

    @Test
    fun forceTrueRedownloadsSameDayIndexWithBypassCacheAndClearRestoresBundled() = runTest {
        val storage = InMemoryGtfsCacheStorage()
        val fakeClient = FakeGtfsRemoteClient(
            publishedMeta = Result.success(
                GtfsPublishedMeta(
                    version = "20261221",
                    gtfsLastModified = "2026-12-21T11:30:00-05:00",
                    routeCount = 2,
                ),
            ),
            publishedIndexJson = Result.success(SAMPLE_SAME_DAY_HOTFIX_JSON),
        )

        val service = GtfsIndexSyncService(
            cacheStorage = storage,
            remoteClient = fakeClient,
            bundledLoader = { parseTransitRouteIndexJson(SAMPLE_BASE_INDEX_JSON) },
            bogotaTodayProvider = { LocalDate(2026, 12, 21) },
            nowMillisProvider = { 1_000_000L },
            minValidFullRoutes = 1,
            minValidPatchRoutes = 1,
        )

        val initial = service.loadInitialIndex().index
        assertFalse(service.syncInfo.value.hasCachedFiles)

        // Forced same-day sync re-downloads with bypassCache=true and replaces active index.
        val forced = service.syncIfNeeded(currentIndex = initial, force = true)
        assertTrue(forced.updated)
        assertTrue(fakeClient.lastMetaBypassCache)
        assertTrue(fakeClient.lastIndexBypassCache)
        assertEquals("MK86", forced.index.resolveRoute("13999")?.shortName)
        assertTrue(service.syncInfo.value.hasCachedFiles)
        assertEquals(GtfsIndexSource.REMOTE_FULL, service.syncInfo.value.source)

        // Clearing cache wipes disk storage and restores bundled index cleanly.
        val restored = service.clearCacheAndReloadBundled()
        assertEquals(GtfsIndexSource.BUNDLED, restored.source)
        assertEquals("13509", restored.index.resolveRoute("13509")?.id)
        assertFalse(service.syncInfo.value.hasCachedFiles)
        assertEquals(GtfsIndexSource.BUNDLED, service.syncInfo.value.source)
    }

    @Test
    fun sameDayLastModifiedHotfixTriggersUpdateEvenWithoutForce() = runTest {
        val storage = InMemoryGtfsCacheStorage()
        var currentMeta = GtfsPublishedMeta(
            version = "20261221",
            gtfsLastModified = "2026-12-21T04:20:33-05:00",
            routeCount = 5,
        )
        var currentJson = SAMPLE_BASE_INDEX_JSON
        var nowMs       = 1_000_000L

        val dynamicClient = object : GtfsRemoteClient {
            override suspend fun fetchPublishedMeta(bypassCache: Boolean): GtfsPublishedMeta = currentMeta
            override suspend fun fetchPublishedIndexJson(bypassCache: Boolean): String = currentJson
            override suspend fun fetchUpstreamManifest(): GtfsUpstreamManifestInfo =
                error("Tier 2 should not run")
            override suspend fun fetchPartialZipEntries(maxBytes: Long): GtfsPartialZipEntries =
                error("Tier 2 should not run")
        }

        val service = GtfsIndexSyncService(
            cacheStorage = storage,
            remoteClient = dynamicClient,
            bundledLoader = { parseTransitRouteIndexJson(SAMPLE_BASE_INDEX_JSON) },
            bogotaTodayProvider = { LocalDate(2026, 12, 21) },
            nowMillisProvider = { nowMs },
            minValidFullRoutes = 1,
            minValidPatchRoutes = 1,
        )

        val initial = service.loadInitialIndex().index
        val first   = service.syncIfNeeded(currentIndex = initial, force = true)
        assertTrue(first.updated)

        // Simulate 7 hours later when TransMilenio publishes a same-day hotfix at 11:30 a. m.
        nowMs += 7L * 60L * 60L * 1_000L
        currentMeta = GtfsPublishedMeta(
            version = "20261221",
            gtfsLastModified = "2026-12-21T11:30:00-05:00",
            routeCount = 2,
        )
        currentJson = SAMPLE_SAME_DAY_HOTFIX_JSON

        val second = service.syncIfNeeded(currentIndex = first.index, force = false)
        assertTrue(second.updated)
        assertEquals("MK86", second.index.resolveRoute("13999")?.shortName)
    }

    @Test
    fun parseTransitRouteIndexJsonResolvesPublishedHistoricalAliasesAndCarriedStubs() {
        val index = parseTransitRouteIndexJson(SAMPLE_INDEX_WITH_ALIASES_JSON)

        assertEquals("20261222", index.version)
        // Carried empty-stop stub (`13522`) is absorbed into canonical MK86 without losing stops.
        val mk86 = index.resolveRoute("13522")
        assertNotNull(mk86)
        assertEquals("MK86", mk86.shortName)
        assertTrue(mk86.stops.isNotEmpty())
        assertEquals(mk86.id, index.resolveRoute("13179")?.id)

        // Top-level historical alias (`14175`) resolves onto active F19 (`14049`).
        val f19 = index.resolveRoute("14175")
        assertNotNull(f19)
        assertEquals("F19", f19.shortName)
        assertEquals(f19.id, index.resolveRoute("14049")?.id)
    }

    @Test
    fun preserveHistoricalRouteIdsFromKeepsOscillatingIdsAndCarriesVanishedRoutes() {
        val yesterday = parseTransitRouteIndexJson(SAMPLE_YESTERDAY_OSCILLATION_JSON)
        val today     = parseTransitRouteIndexJson(SAMPLE_TODAY_OSCILLATION_JSON)

        // Before merge, today's dump dropped `13522` (MK86) and completely dropped `14146` (KZ63).
        assertEquals(null, today.resolveRoute("13522"))
        assertEquals(null, today.resolveRoute("14146"))

        val merged = today.preserveHistoricalRouteIdsFrom(yesterday)

        // Keeps today's version & newly introduced routes (`14049` F19, `13789` FZ63).
        assertEquals("20261222", merged.version)
        assertEquals("F19", merged.resolveRoute("14049")?.shortName)
        assertEquals("FZ63", merged.resolveRoute("13789")?.shortName)

        // Preserves yesterday's `13522` on MK86 and `14175` on F19.
        val mk86 = merged.resolveRoute("13522")
        assertNotNull(mk86)
        assertEquals("MK86", mk86.shortName)
        assertEquals(mk86.id, merged.resolveRoute("13179")?.id)
        assertEquals("F19", merged.resolveRoute("14175")?.shortName)

        // Carries forward vanished `14146 KZ63` even though `13679` (K63) still exists today,
        // without stealing `13679` from today's standalone K63 route.
        val kz63 = merged.resolveRoute("14146")
        assertNotNull(kz63)
        assertEquals("KZ63", kz63.shortName)
        assertTrue(kz63.stops.isNotEmpty())
        assertFalse("13679" in kz63.gtfsRouteIds)
        assertEquals("K63", merged.resolveRoute("13679")?.shortName)
    }

    @Test
    fun tier1UpdateAndColdRestartPreserveBundledHistoricalRouteIds() = runTest {
        val storage = InMemoryGtfsCacheStorage()
        val fakeClient = FakeGtfsRemoteClient(
            publishedMeta = Result.success(
                GtfsPublishedMeta(
                    version = "20261222",
                    gtfsLastModified = "2026-12-22T05:35:55-05:00",
                    routeCount = 3,
                ),
            ),
            publishedIndexJson = Result.success(SAMPLE_TODAY_OSCILLATION_JSON),
        )

        val service = GtfsIndexSyncService(
            cacheStorage = storage,
            remoteClient = fakeClient,
            bundledLoader = { parseTransitRouteIndexJson(SAMPLE_YESTERDAY_OSCILLATION_JSON) },
            bogotaTodayProvider = { LocalDate(2026, 12, 22) },
            nowMillisProvider = { 1_000_000L },
            minValidFullRoutes = 1,
            minValidPatchRoutes = 1,
        )

        val initial = service.loadInitialIndex().index
        val outcome = service.syncIfNeeded(currentIndex = initial, force = false)

        assertTrue(outcome.updated)
        assertEquals("20261222", outcome.index.version)
        assertEquals("MK86", outcome.index.resolveRoute("13522")?.shortName)
        assertEquals("KZ63", outcome.index.resolveRoute("14146")?.shortName)
        assertEquals("F19", outcome.index.resolveRoute("14049")?.shortName)

        // Cold restart loads cached 20261222 JSON and still preserves bundled 20261221 IDs.
        val restarted = service.loadInitialIndex()
        assertEquals(GtfsIndexSource.REMOTE_FULL, restarted.source)
        assertEquals("20261222", restarted.index.version)
        assertEquals("MK86", restarted.index.resolveRoute("13522")?.shortName)
        assertEquals("KZ63", restarted.index.resolveRoute("14146")?.shortName)
    }

    @Test
    fun partialPatchKeepsRetryingGitHubPagesAndUpgradesToSameVersionFullIndex() = runTest {
        val storage = InMemoryGtfsCacheStorage()
        var nowMs   = 1_000_000L
        var metaCalls  = 0
        var indexCalls = 0
        var lastMetaBypass  = false
        var lastIndexBypass = false

        var currentMeta = GtfsPublishedMeta(
            version = "20261221",
            gtfsLastModified = "2026-12-21T04:20:00-05:00",
            routeCount = 5,
        )

        val partialRoutes = """
            agency_id,route_id,route_short_name,route_long_name
            6,13522,MK86,MK86 Hda Santa Barbara || Aeropuerto
            1,14175,F19,Banderas
        """.trimIndent()

        val dynamicClient = object : GtfsRemoteClient {
            override suspend fun fetchPublishedMeta(bypassCache: Boolean): GtfsPublishedMeta {
                metaCalls++
                lastMetaBypass = bypassCache
                return currentMeta
            }

            override suspend fun fetchPublishedIndexJson(bypassCache: Boolean): String {
                indexCalls++
                lastIndexBypass = bypassCache
                return SAMPLE_NEWER_INDEX_JSON
            }

            override suspend fun fetchUpstreamManifest(): GtfsUpstreamManifestInfo =
                GtfsUpstreamManifestInfo(
                    version = "20261222",
                    lastModified = "2026-12-22T05:35:55-05:00",
                )

            override suspend fun fetchPartialZipEntries(maxBytes: Long): GtfsPartialZipEntries =
                GtfsPartialZipEntries(
                    routesTxt = partialRoutes,
                    calendarDatesTxt = "service_id,date,exception_type\n4,20261225,1\n",
                    bytesRead = 12_980L,
                )
        }

        val service = GtfsIndexSyncService(
            cacheStorage = storage,
            remoteClient = dynamicClient,
            bundledLoader = { parseTransitRouteIndexJson(SAMPLE_BASE_INDEX_JSON) },
            bogotaTodayProvider = { LocalDate(2026, 12, 22) },
            nowMillisProvider = { nowMs },
            minValidFullRoutes = 1,
            minValidPatchRoutes = 1,
        )

        val initial = service.loadInitialIndex().index

        // 1. GitHub Pages is still on 20261221 -> falls back to Tier 2 partial ZIP for 20261222.
        val patched = service.syncIfNeeded(currentIndex = initial, force = false)
        assertTrue(patched.updated)
        assertEquals(GtfsIndexSource.PARTIAL_PATCH, assertIs<GtfsSyncStatus.UpToDate>(patched.status).source)
        assertEquals(1, metaCalls)
        assertEquals(0, indexCalls)

        // 2. 10 minutes later (< 15 min throttle) -> does not hit network yet.
        nowMs += 10L * 60L * 1_000L
        val throttled = service.syncIfNeeded(currentIndex = patched.index, force = false)
        assertFalse(throttled.updated)
        assertEquals(1, metaCalls)

        // 3. 16 minutes after step 1 -> retries GitHub Pages with bypassCache=true, still 20261221 -> stays on patch.
        nowMs += 6L * 60L * 1_000L
        val stillOld = service.syncIfNeeded(currentIndex = patched.index, force = false)
        assertFalse(stillOld.updated)
        assertEquals(2, metaCalls)
        assertTrue(lastMetaBypass)
        assertEquals(0, indexCalls)
        assertEquals(GtfsIndexSource.PARTIAL_PATCH, assertIs<GtfsSyncStatus.UpToDate>(stillOld.status).source)

        // 4. 16 minutes later, GitHub Pages publishes exact same 20261222 / 05:35:55 -> upgrades to REMOTE_FULL!
        nowMs += 16L * 60L * 1_000L
        currentMeta = GtfsPublishedMeta(
            version = "20261222",
            gtfsLastModified = "2026-12-22T05:35:55-05:00",
            routeCount = 2,
        )
        val upgraded = service.syncIfNeeded(currentIndex = patched.index, force = false)
        assertTrue(upgraded.updated)
        assertEquals(3, metaCalls)
        assertEquals(1, indexCalls)
        assertTrue(lastIndexBypass)
        assertEquals(GtfsIndexSource.REMOTE_FULL, assertIs<GtfsSyncStatus.UpToDate>(upgraded.status).source)
        assertEquals("MK86", upgraded.index.resolveRoute("13522")?.shortName)
        assertEquals("F19", upgraded.index.resolveRoute("14175")?.shortName)

        // 5. Cold restart loads REMOTE_FULL over the superseded cached partial patch.
        val reloaded = service.loadInitialIndex()
        assertEquals(GtfsIndexSource.REMOTE_FULL, reloaded.source)
        assertEquals("20261222", reloaded.index.version)
    }

    private class FakeGtfsRemoteClient(
        private val publishedMeta: Result<GtfsPublishedMeta>,
        private val publishedIndexJson: Result<String> = Result.failure(IllegalStateException("Not configured")),
        private val upstreamManifest: Result<GtfsUpstreamManifestInfo> = Result.failure(IllegalStateException("Not configured")),
        private val partialZipEntries: Result<GtfsPartialZipEntries> = Result.failure(IllegalStateException("Not configured")),
    ) : GtfsRemoteClient {
        var manifestCalls: Int          = 0
        var partialZipCalls: Int        = 0
        var lastMetaBypassCache: Boolean  = false
        var lastIndexBypassCache: Boolean = false

        override suspend fun fetchPublishedMeta(bypassCache: Boolean): GtfsPublishedMeta {
            lastMetaBypassCache = bypassCache
            return publishedMeta.getOrThrow()
        }

        override suspend fun fetchPublishedIndexJson(bypassCache: Boolean): String {
            lastIndexBypassCache = bypassCache
            return publishedIndexJson.getOrThrow()
        }

        override suspend fun fetchUpstreamManifest(): GtfsUpstreamManifestInfo {
            manifestCalls++
            return upstreamManifest.getOrThrow()
        }

        override suspend fun fetchPartialZipEntries(maxBytes: Long): GtfsPartialZipEntries {
            partialZipCalls++
            return partialZipEntries.getOrThrow()
        }
    }

    companion object {
        private const val SAMPLE_BASE_INDEX_JSON = """
        {
          "version": "20261221",
          "holidays": ["2026-12-25"],
          "routes": [
            {"id":"13509","s":"MK86","n":"MK86 Hda Santa Barbara || Aeropuerto","a":6,"c":"#D32F2F","p":["tm:6001","tm:6002"],"g":""},
            {"id":"14100","s":"F19","n":"Banderas","a":1,"c":"#E31E24","p":["tm:5001","tm:5002"],"g":""},
            {"id":"13400","s":"PM85","n":"PM85 Museo Nacional || Portal Usme","a":6,"c":"#D32F2F","p":["tm:9000","tm:9001"],"g":""},
            {"id":"11747","s":"4","n":"Héroes","a":1,"c":"#D32F2F","p":["tm:2001","tm:2002"],"g":""},
            {"id":"11853","s":"4","n":"Portal Sur","a":1,"c":"#D32F2F","p":["tm:2002","tm:2001"],"g":""}
          ]
        }
        """

        private const val SAMPLE_SAME_DAY_HOTFIX_JSON = """
        {
          "version": "20261221",
          "holidays": ["2026-12-25"],
          "routes": [
            {"id":"13999","s":"MK86","n":"MK86 Hda Santa Barbara || Aeropuerto","a":6,"c":"#D32F2F","p":["tm:6001","tm:6002"],"g":""},
            {"id":"14100","s":"F19","n":"Banderas","a":1,"c":"#E31E24","p":["tm:5001","tm:5002"],"g":""}
          ]
        }
        """

        private const val SAMPLE_NEWER_INDEX_JSON = """
        {
          "version": "20261222",
          "holidays": ["2026-12-25", "2027-01-01"],
          "routes": [
            {"id":"13522","s":"MK86","n":"MK86 Hda Santa Barbara || Aeropuerto","a":6,"c":"#D32F2F","p":["tm:6001","tm:6002"],"g":""},
            {"id":"14175","s":"F19","n":"Banderas","a":1,"c":"#E31E24","p":["tm:5001","tm:5002"],"g":""}
          ]
        }
        """

        private const val SAMPLE_INDEX_WITH_ALIASES_JSON = """
        {
          "version": "20261222",
          "holidays": ["2026-12-25"],
          "routes": [
            {"id":"13179","s":"MK86","n":"MK86 Hda Santa Barbara || Aeropuerto","a":6,"c":"#D32F2F","p":["tm:6001","tm:6002"],"g":""},
            {"id":"13522","s":"MK86","n":"MK86 Hda Santa Barbara || Aeropuerto","a":6,"c":"#D32F2F","p":[],"g":"","d":"20261221"},
            {"id":"14049","s":"F19","n":"Banderas","a":1,"c":"#E31E24","p":["tm:5001","tm:5002"],"g":""}
          ],
          "aliases": [
            {"id":"13522","s":"MK86","n":"MK86 Hda Santa Barbara || Aeropuerto","a":6,"d":"20261221"},
            {"id":"14175","s":"F19","n":"Banderas","a":1,"d":"20261221"}
          ]
        }
        """

        private const val SAMPLE_YESTERDAY_OSCILLATION_JSON = """
        {
          "version": "20261221",
          "holidays": ["2026-12-25"],
          "routes": [
            {"id":"13522","s":"MK86","n":"MK86 Hda Santa Barbara || Aeropuerto","a":6,"c":"#D32F2F","p":["tm:6001","tm:6002"],"g":""},
            {"id":"14175","s":"F19","n":"Banderas","a":1,"c":"#E31E24","p":["tm:5001","tm:5002"],"g":""},
            {"id":"14146","s":"KZ63","n":"K63 Quinta Paredes || Z63 Tibanica","a":6,"c":"#1976D2","p":["tm:7001","tm:7002","tm:7003"],"g":""},
            {"id":"13679","s":"K63","n":"Quinta Paredes","a":6,"c":"#1976D2","p":["tm:7001","tm:7002"],"g":""},
            {"id":"13680","s":"Z63","n":"Tibanica","a":6,"c":"#1976D2","p":["tm:7002","tm:7003"],"g":""}
          ]
        }
        """

        private const val SAMPLE_TODAY_OSCILLATION_JSON = """
        {
          "version": "20261222",
          "holidays": ["2026-12-25"],
          "routes": [
            {"id":"13179","s":"MK86","n":"MK86 Hda Santa Barbara || Aeropuerto","a":6,"c":"#D32F2F","p":["tm:6001","tm:6002"],"g":""},
            {"id":"14049","s":"F19","n":"Banderas","a":1,"c":"#E31E24","p":["tm:5001","tm:5002"],"g":""},
            {"id":"13789","s":"FZ63","n":"F63 Pradera || Z63 Tibanica","a":6,"c":"#1976D2","p":["tm:7004","tm:7003"],"g":""},
            {"id":"13679","s":"K63","n":"Quinta Paredes","a":6,"c":"#1976D2","p":["tm:7001","tm:7002"],"g":""},
            {"id":"13680","s":"Z63","n":"Tibanica","a":6,"c":"#1976D2","p":["tm:7002","tm:7003"],"g":""}
          ]
        }
        """
    }
}
