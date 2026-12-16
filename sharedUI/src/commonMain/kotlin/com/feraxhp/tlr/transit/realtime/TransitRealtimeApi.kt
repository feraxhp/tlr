package com.feraxhp.tlr.transit.realtime

import io.ktor.client.statement.readRawBytes
import io.ktor.client.request.header
import io.ktor.client.request.head
import io.ktor.client.request.get
import io.ktor.http.HttpStatusCode
import io.ktor.http.HttpHeaders
import io.ktor.client.HttpClient

import com.feraxhp.tlr.transit.remote.createTransitHttpClient


/**
 * Result of a conditional GTFS-Realtime feed fetch.
 */
sealed interface RealtimeFetchResult<out T> {
    data class Updated<T>(val data: T) : RealtimeFetchResult<T>
    data class NotModified(
        val contentLength: Long? = null,
        val etag: String?        = null,
    ) : RealtimeFetchResult<Nothing>
}

/**
 * Abstraction for fetching official or proxy-filtered GTFS-Realtime feeds.
 */
interface TransitRealtimeApi {
    suspend fun fetchPositions(
        config: TransitRealtimeConfig,
        gtfsRouteIds: Set<String>,
        lastContentLength: Long?,
        lastEtag: String?,
        forceDownload: Boolean,
        nowEpochMillis: Long,
    ): RealtimeFetchResult<GtfsRtPositionsSnapshot>

    suspend fun fetchTripUpdates(
        config: TransitRealtimeConfig,
        gtfsRouteIds: Set<String>,
        lastContentLength: Long?,
        lastEtag: String?,
        forceDownload: Boolean,
        nowEpochMillis: Long,
    ): RealtimeFetchResult<GtfsRtTripUpdatesSnapshot>

    fun close()
}

/**
 * Ktor-backed implementation supporting both direct TransMilenio downloads (with optional
 * `HEAD` `Content-Length` unchanged-snapshot guard) and custom filtering proxy servers
 * (`?routes=id1,id2`, `Accept-Encoding: gzip`, `If-None-Match` / `304 Not Modified`).
 */
class KtorTransitRealtimeApi(
    httpClientFactory: () -> HttpClient = ::createTransitHttpClient,
) : TransitRealtimeApi {
    private val httpClientLazy = lazy(httpClientFactory)
    private val httpClient: HttpClient get() = httpClientLazy.value

    override suspend fun fetchPositions(
        config: TransitRealtimeConfig,
        gtfsRouteIds: Set<String>,
        lastContentLength: Long?,
        lastEtag: String?,
        forceDownload: Boolean,
        nowEpochMillis: Long,
    ): RealtimeFetchResult<GtfsRtPositionsSnapshot> {
        val url = buildFeedUrl(
            config = config,
            path = "positions.pb",
            gtfsRouteIds = gtfsRouteIds,
        )
        return fetchFeedBytes(
            url = url,
            config = config,
            lastContentLength = lastContentLength,
            lastEtag = lastEtag,
            forceDownload = forceDownload,
        ) { bytes, etag, contentLength ->
            GtfsRtDecoder.decodePositions(
                bytes = bytes,
                gtfsRouteIds = gtfsRouteIds,
                fetchedAtEpochMillis = nowEpochMillis,
                etag = etag,
                contentLength = contentLength,
            )
        }
    }

    override suspend fun fetchTripUpdates(
        config: TransitRealtimeConfig,
        gtfsRouteIds: Set<String>,
        lastContentLength: Long?,
        lastEtag: String?,
        forceDownload: Boolean,
        nowEpochMillis: Long,
    ): RealtimeFetchResult<GtfsRtTripUpdatesSnapshot> {
        val url = buildFeedUrl(
            config = config,
            path = "tripupdates.pb",
            gtfsRouteIds = gtfsRouteIds,
        )
        return fetchFeedBytes(
            url = url,
            config = config,
            lastContentLength = lastContentLength,
            lastEtag = lastEtag,
            forceDownload = forceDownload,
        ) { bytes, etag, contentLength ->
            GtfsRtDecoder.decodeTripUpdates(
                bytes = bytes,
                gtfsRouteIds = gtfsRouteIds,
                fetchedAtEpochMillis = nowEpochMillis,
                etag = etag,
                contentLength = contentLength,
            )
        }
    }

    override fun close() {
        if (httpClientLazy.isInitialized()) httpClient.close()
    }

    private suspend inline fun <T> fetchFeedBytes(
        url: String,
        config: TransitRealtimeConfig,
        lastContentLength: Long?,
        lastEtag: String?,
        forceDownload: Boolean,
        decode: (bytes: ByteArray, etag: String?, contentLength: Long?) -> T,
    ): RealtimeFetchResult<T> {
        if (!forceDownload && !config.supportsRouteFiltering && config.useHeadContentLengthGuard && (lastContentLength != null)) {
            val headLen = runCatching {
                val headResp = httpClient.head(url)
                if (headResp.status == HttpStatusCode.OK) {
                    headResp.headers[HttpHeaders.ContentLength]?.toLongOrNull()
                } else {
                    null
                }
            }.getOrNull()

            if ((headLen != null) && (headLen == lastContentLength)) {
                return RealtimeFetchResult.NotModified(
                    contentLength = headLen,
                    etag = lastEtag,
                )
            }
        }

        val response = httpClient.get(url) {
            header(HttpHeaders.Accept, "application/x-protobuf, application/octet-stream")
            header(HttpHeaders.AcceptEncoding, "gzip")
            if (!forceDownload && config.supportsRouteFiltering && !lastEtag.isNullOrBlank()) {
                header(HttpHeaders.IfNoneMatch, lastEtag)
            }
        }

        if (response.status == HttpStatusCode.NotModified) {
            return RealtimeFetchResult.NotModified(
                contentLength = lastContentLength,
                etag = response.headers[HttpHeaders.ETag] ?: lastEtag,
            )
        }

        if (response.status.value !in 200..299) {
            throw IllegalStateException("GTFS-RT HTTP ${response.status.value} for $url")
        }

        val bytes         = response.readRawBytes()
        val etag          = response.headers[HttpHeaders.ETag]
        val contentLength = response.headers[HttpHeaders.ContentLength]?.toLongOrNull()
            ?: bytes.size.toLong()

        return RealtimeFetchResult.Updated(
            data = decode(bytes, etag, contentLength),
        )
    }

    internal fun buildFeedUrl(
        config: TransitRealtimeConfig,
        path: String,
        gtfsRouteIds: Set<String>,
    ): String {
        val base = "${config.normalizedBaseUrl}/$path"
        if (!config.supportsRouteFiltering || gtfsRouteIds.isEmpty()) return base
        val encodedRoutes = gtfsRouteIds.sorted().joinToString(",")
        return "$base?routes=$encodedRoutes"
    }
}
