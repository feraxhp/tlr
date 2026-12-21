package com.feraxhp.tlr.transit.sync

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipInputStream


private const val PARTIAL_ZIP_CONNECT_TIMEOUT_MS = 15_000
private const val PARTIAL_ZIP_READ_TIMEOUT_MS    = 20_000
private const val ENTRY_COPY_BUFFER_BYTES        = 4_096

internal class PartialZipCapExceededException(
    bytesRead: Long,
    maxBytes: Long,
) : IOException("Partial GTFS ZIP stream exceeded safety cap ($bytesRead > $maxBytes bytes)")

private class CappedInputStream(
    private val delegate: InputStream,
    private val maxBytes: Long,
) : InputStream() {
    var bytesRead: Long = 0L
        private set

    override fun read(): Int {
        if (bytesRead >= maxBytes) {
            throw PartialZipCapExceededException(bytesRead, maxBytes)
        }
        val value = delegate.read()
        if (value >= 0) {
            bytesRead++
        }
        return value
    }

    override fun read(b: ByteArray, off: Int, len: Int): Int {
        if (len <= 0) return 0
        val remaining = maxBytes - bytesRead
        if (remaining <= 0L) {
            throw PartialZipCapExceededException(bytesRead, maxBytes)
        }
        val allowed = minOf(len.toLong(), remaining).toInt()
        val count   = delegate.read(b, off, allowed)
        if (count > 0) {
            bytesRead += count
        }
        return count
    }

    override fun close() {
        delegate.close()
    }
}

actual suspend fun fetchGtfsPartialZipEntries(
    zipUrl: String,
    maxBytes: Long,
): GtfsPartialZipEntries = withContext(Dispatchers.IO) {
    val connection = (URL(zipUrl).openConnection() as HttpURLConnection).apply {
        requestMethod = "GET"
        connectTimeout = PARTIAL_ZIP_CONNECT_TIMEOUT_MS
        readTimeout = PARTIAL_ZIP_READ_TIMEOUT_MS
        instanceFollowRedirects = true
        setRequestProperty("Accept-Encoding", "identity")
        setRequestProperty("User-Agent", "tlr-android/1.6")
    }

    try {
        val statusCode = connection.responseCode
        if (statusCode !in 200..299) {
            throw IOException("Unexpected HTTP $statusCode streaming partial GTFS ZIP")
        }

        connection.inputStream.use { rawStream ->
            extractPartialGtfsFromStream(
                input = rawStream,
                maxBytes = maxBytes,
            )
        }
    } finally {
        // Abort the underlying TCP socket immediately instead of draining the remaining ~115 MB.
        connection.disconnect()
    }
}

/**
 * Sequentially reads ZIP entries from [input] until both `routes.txt` and `calendar_dates.txt`
 * are extracted or [maxBytes] raw compressed bytes have been consumed.
 */
internal fun extractPartialGtfsFromStream(
    input: InputStream,
    maxBytes: Long = DEFAULT_PARTIAL_ZIP_MAX_BYTES,
): GtfsPartialZipEntries {
    val capped = CappedInputStream(delegate = input, maxBytes = maxBytes)
    val zip    = ZipInputStream(capped)

    var routesTxt: String?        = null
    var calendarDatesTxt: String? = null

    try {
        while (true) {
            val entry = zip.nextEntry ?: break
            val entryName = entry.name.substringAfterLast('/').lowercase()
            when (entryName) {
                "routes.txt" -> {
                    routesTxt = readZipEntryUtf8(zip)
                }
                "calendar_dates.txt" -> {
                    calendarDatesTxt = readZipEntryUtf8(zip)
                }
            }
            if ((routesTxt != null) && (calendarDatesTxt != null)) {
                break
            }
        }
    } catch (capErr: PartialZipCapExceededException) {
        // If routes.txt was already extracted before hitting the cap while looking for
        // calendar_dates.txt (e.g. if upstream reordered ZIP entries), keep routes.txt!
        if (routesTxt == null) {
            throw capErr
        }
    }

    val extractedRoutes = routesTxt
        ?: throw IOException("routes.txt not found within first ${capped.bytesRead} bytes of GTFS.zip")

    return GtfsPartialZipEntries(
        routesTxt = extractedRoutes,
        calendarDatesTxt = calendarDatesTxt,
        bytesRead = capped.bytesRead,
    )
}

private fun readZipEntryUtf8(zip: ZipInputStream): String {
    val out = ByteArrayOutputStream(16_384)
    val buf = ByteArray(ENTRY_COPY_BUFFER_BYTES)
    while (true) {
        val count = zip.read(buf)
        if (count < 0) break
        if (count > 0) {
            out.write(buf, 0, count)
        }
    }
    return out.toByteArray().decodeToString().removePrefix("\uFEFF")
}
