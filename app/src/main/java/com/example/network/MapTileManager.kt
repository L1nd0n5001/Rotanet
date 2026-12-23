package com.example.network

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.Collections
import java.util.concurrent.TimeUnit

class MapTileManager {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(6, TimeUnit.SECONDS)
            .build()
    }

    private val cache = LruCache<String, ImageBitmap>(96)
    private val inFlight = Collections.synchronizedSet(mutableSetOf<String>())
    private val failed = Collections.synchronizedSet(mutableSetOf<String>())

    private val _tileRevision = MutableStateFlow(0)
    val tileRevision: StateFlow<Int> = _tileRevision.asStateFlow()

    fun getTile(zoom: Int, x: Int, y: Int): ImageBitmap? {
        val z = zoom.coerceIn(1, 7)
        val maxTiles = 1 shl z
        if (y < 0 || y >= maxTiles) return null
        val wrappedX = ((x % maxTiles) + maxTiles) % maxTiles
        val key = "$z/$wrappedX/$y"

        cache.get(key)?.let { return it }
        if (inFlight.contains(key) || failed.contains(key)) return null

        inFlight.add(key)
        scope.launch {
            try {
                // CartoDB Dark Matter raster tiles (no API key required)
                val url = "https://basemaps.cartocdn.com/dark_all/$z/$wrappedX/$y.png"
                val req = Request.Builder()
                    .url(url)
                    .header("User-Agent", "RotaNet3D-Educational/1.0")
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val bytes = resp.body?.bytes()
                        if (bytes != null && bytes.isNotEmpty()) {
                            val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                            if (bmp != null) {
                                cache.put(key, bmp.asImageBitmap())
                                _tileRevision.value = _tileRevision.value + 1
                            } else {
                                failed.add(key)
                            }
                        } else {
                            failed.add(key)
                        }
                    } else {
                        failed.add(key)
                    }
                }
            } catch (_: Exception) {
                failed.add(key)
            } finally {
                inFlight.remove(key)
            }
        }
        return null
    }
}
