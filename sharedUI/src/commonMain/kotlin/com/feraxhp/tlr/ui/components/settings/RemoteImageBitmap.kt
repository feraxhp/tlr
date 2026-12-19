package com.feraxhp.tlr.ui.components.settings

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

import io.ktor.client.request.get
import io.ktor.client.statement.readRawBytes
import io.ktor.http.isSuccess

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

import com.feraxhp.tlr.transit.remote.createTransitHttpClient


internal expect fun decodeImageBitmap(bytes: ByteArray): ImageBitmap?

private object RemoteAvatarCache {
    private val cache = mutableMapOf<String, ImageBitmap>()

    fun get(url: String): ImageBitmap? = cache[url]

    fun put(url: String, bitmap: ImageBitmap) {
        cache[url] = bitmap
    }
}

/**
 * Asynchronously fetches and decodes a remote image into an [ImageBitmap] with in-memory
 * session caching, returning `null` while loading or when offline.
 */
@Composable
internal fun rememberRemoteImageBitmap(url: String): ImageBitmap? {
    var bitmap by remember(url) { mutableStateOf(RemoteAvatarCache.get(url)) }

    LaunchedEffect(url) {
        if (bitmap != null) return@LaunchedEffect
        val loaded = withContext(Dispatchers.IO) {
            runCatching {
                val client = createTransitHttpClient()
                try {
                    val response = client.get(url)
                    if (!response.status.isSuccess()) return@runCatching null
                    decodeImageBitmap(response.readRawBytes())
                } finally {
                    client.close()
                }
            }.getOrNull()
        }
        if (loaded != null) {
            RemoteAvatarCache.put(url, loaded)
            bitmap = loaded
        }
    }

    return bitmap
}
