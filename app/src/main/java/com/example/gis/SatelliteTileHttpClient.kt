package com.baoverung.app.gis

import android.net.Uri
import android.util.Log
import com.carto.core.BinaryData
import com.carto.core.MapTile
import com.carto.datasources.TileDataSource
import com.carto.datasources.components.TileData
import okhttp3.ConnectionPool
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.Inet4Address
import java.net.InetAddress
import java.net.UnknownHostException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Bộ tải tile bản đồ / ảnh vệ tinh dùng chung cho bản đồ 2D (Carto), 3D (WebView) và Camera minimap.
 * Khắc phục lỗi không tải được ảnh vệ tinh trên WiFi 5G (treo IPv6 SLAAC hoặc lỗi DNS router) bằng:
 * 1. Ưu tiên tuyệt đối IPv4 (Inet4Address) trước IPv6, kèm DoH IPv4 fallback nếu DNS hệ thống thiếu bản ghi A.
 * 2. Xoay vòng mirror mt0..mt3, dự phòng khms0..3 và Esri World Imagery khi một máy chủ timeout/chặn.
 * 3. Chỉ trả về / lưu cache khi nhận HTTP 200 kèm payload ảnh hợp lệ (> 64 bytes).
 */
object SatelliteTileHttpClient {

    private const val TAG = "SatelliteTileHttp"

    private const val BROWSER_USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"

    private val TILE_HOST_SUFFIXES = listOf(
        "google.com",
        "arcgisonline.com",
        "openstreetmap.org",
        "amazonaws.com"
    )

    private data class CachedDnsEntry(val addresses: List<InetAddress>, val expiresAtMs: Long)

    private val dohCache = ConcurrentHashMap<String, CachedDnsEntry>()

    private val dohBootstrapClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(3, TimeUnit.SECONDS)
            .readTimeout(3, TimeUnit.SECONDS)
            .build()
    }

    internal fun prioritizeIpv4(addresses: List<InetAddress>): List<InetAddress> =
        addresses.sortedBy { if (it is Inet4Address) 0 else 1 }

    private fun isTileHost(hostname: String): Boolean {
        val lower = hostname.lowercase()
        return TILE_HOST_SUFFIXES.any { lower == it || lower.endsWith(".$it") }
    }

    private fun resolveIpv4ViaDoh(hostname: String): List<InetAddress> {
        val now = System.currentTimeMillis()
        dohCache[hostname]?.let { cached ->
            if (cached.expiresAtMs > now && cached.addresses.isNotEmpty()) {
                return cached.addresses
            }
        }
        val endpoints = listOf(
            "https://1.1.1.1/dns-query?name=$hostname&type=A",
            "https://8.8.8.8/resolve?name=$hostname&type=A"
        )
        for (endpoint in endpoints) {
            try {
                val req = Request.Builder()
                    .url(endpoint)
                    .header("Accept", "application/dns-json")
                    .build()
                dohBootstrapClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) continue
                    val bodyStr = resp.body?.string().orEmpty()
                    if (bodyStr.isBlank()) continue
                    val answers = JSONObject(bodyStr).optJSONArray("Answer") ?: continue
                    val resolved = mutableListOf<InetAddress>()
                    for (i in 0 until answers.length()) {
                        val ans = answers.optJSONObject(i) ?: continue
                        if (ans.optInt("type", -1) != 1) continue
                        val ipStr = ans.optString("data").trim()
                        val parts = ipStr.split('.')
                        if (parts.size == 4) {
                            val bytes = ByteArray(4) { idx -> parts[idx].toInt().toByte() }
                            resolved.add(InetAddress.getByAddress(hostname, bytes))
                        }
                    }
                    if (resolved.isNotEmpty()) {
                        dohCache[hostname] = CachedDnsEntry(resolved, now + 5 * 60_000L)
                        return resolved
                    }
                }
            } catch (_: Throwable) {
            }
        }
        return emptyList()
    }

    val ipv4PreferredDns: Dns = object : Dns {
        override fun lookup(hostname: String): List<InetAddress> {
            val systemResult = try {
                Dns.SYSTEM.lookup(hostname)
            } catch (e: UnknownHostException) {
                if (isTileHost(hostname)) {
                    val dohIps = resolveIpv4ViaDoh(hostname)
                    if (dohIps.isNotEmpty()) return dohIps
                }
                throw e
            }
            val prioritized = prioritizeIpv4(systemResult)
            if (prioritized.none { it is Inet4Address } && isTileHost(hostname)) {
                val dohIps = resolveIpv4ViaDoh(hostname)
                if (dohIps.isNotEmpty()) {
                    return dohIps + prioritized
                }
            }
            return prioritized
        }
    }

    val okHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .dns(ipv4PreferredDns)
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .connectionPool(ConnectionPool(12, 2, TimeUnit.MINUTES))
            .build()
    }

    fun buildCandidateUrls(mapSourceKey: String, z: Int, x: Int, y: Int): List<String> {
        val s = (x + y) and 3
        val s2 = (s + 1) and 3
        return when {
            mapSourceKey.contains("Satellite", ignoreCase = true) ||
                mapSourceKey.contains("Vệ tinh", ignoreCase = true) -> listOf(
                "https://mt$s.google.com/vt/lyrs=s&hl=vi&x=$x&y=$y&z=$z",
                "https://mt$s2.google.com/vt/lyrs=s&hl=vi&x=$x&y=$y&z=$z",
                "https://khms$s.google.com/kh/v=995?x=$x&y=$y&z=$z",
                "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/$z/$y/$x"
            )
            mapSourceKey.contains("Hybrid", ignoreCase = true) ||
                mapSourceKey.contains("Hỗn hợp", ignoreCase = true) -> listOf(
                "https://mt$s.google.com/vt/lyrs=y&hl=vi&x=$x&y=$y&z=$z",
                "https://mt$s2.google.com/vt/lyrs=y&hl=vi&x=$x&y=$y&z=$z",
                "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/$z/$y/$x"
            )
            mapSourceKey.contains("Street", ignoreCase = true) ||
                mapSourceKey.contains("Đường", ignoreCase = true) -> listOf(
                "https://mt$s.google.com/vt/lyrs=m&hl=vi&x=$x&y=$y&z=$z",
                "https://mt$s2.google.com/vt/lyrs=m&hl=vi&x=$x&y=$y&z=$z",
                "https://tile.openstreetmap.org/$z/$x/$y.png"
            )
            mapSourceKey.contains("Terrain", ignoreCase = true) ||
                mapSourceKey.contains("Địa hình", ignoreCase = true) -> listOf(
                "https://mt$s.google.com/vt/lyrs=p&hl=vi&x=$x&y=$y&z=$z",
                "https://mt$s2.google.com/vt/lyrs=p&hl=vi&x=$x&y=$y&z=$z"
            )
            mapSourceKey.contains("Hillshade", ignoreCase = true) -> listOf(
                "https://services.arcgisonline.com/arcgis/rest/services/Elevation/World_Hillshade/MapServer/tile/$z/$y/$x"
            )
            mapSourceKey.contains("Esri", ignoreCase = true) -> listOf(
                "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/$z/$y/$x",
                "https://mt$s.google.com/vt/lyrs=s&hl=vi&x=$x&y=$y&z=$z"
            )
            mapSourceKey.contains("OpenStreetMap", ignoreCase = true) -> listOf(
                "https://tile.openstreetmap.org/$z/$x/$y.png"
            )
            else -> listOf(
                "https://mt$s.google.com/vt/lyrs=y&hl=vi&x=$x&y=$y&z=$z",
                "https://mt$s2.google.com/vt/lyrs=y&hl=vi&x=$x&y=$y&z=$z",
                "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/$z/$y/$x"
            )
        }
    }

    fun fetchTileWithMime(urls: List<String>): Pair<String, ByteArray>? {
        for (url in urls) {
            try {
                val builder = Request.Builder()
                    .url(url)
                    .header("User-Agent", BROWSER_USER_AGENT)
                    .header("Accept", "image/avif,image/webp,image/apng,image/*,*/*;q=0.8")
                if (url.contains("google.com")) {
                    builder.header("Referer", "https://www.google.com/maps/")
                }
                okHttpClient.newCall(builder.build()).execute().use { resp ->
                    if (!resp.isSuccessful) return@use
                    val contentType = resp.header("Content-Type").orEmpty()
                    if (contentType.startsWith("text/html", ignoreCase = true)) return@use
                    val bytes = resp.body?.bytes() ?: return@use
                    if (bytes.size > 64) {
                        val mime = contentType.substringBefore(';').ifBlank { "image/jpeg" }
                        return mime to bytes
                    }
                }
            } catch (_: Throwable) {
            }
        }
        return null
    }

    fun fetchTileBytes(urls: List<String>): ByteArray? = fetchTileWithMime(urls)?.second

    private val retainedSources = ArrayDeque<OkHttpCartoTileDataSource>()

    fun retainDataSource(ds: OkHttpCartoTileDataSource): OkHttpCartoTileDataSource {
        synchronized(retainedSources) {
            retainedSources.addLast(ds)
            while (retainedSources.size > 16) {
                retainedSources.removeFirst()
            }
        }
        return ds
    }

    fun fetchSingleUrlBytes(url: String): Pair<String, ByteArray>? {
        val candidates = mutableListOf(url)
        try {
            val parsed = Uri.parse(url)
            val host = parsed.host.orEmpty()
            if (host.contains("google.com") && parsed.path?.contains("/vt") == true) {
                val x = parsed.getQueryParameter("x")?.toIntOrNull()
                val y = parsed.getQueryParameter("y")?.toIntOrNull()
                val z = parsed.getQueryParameter("z")?.toIntOrNull()
                val lyrs = parsed.getQueryParameter("lyrs").orEmpty()
                if (x != null && y != null && z != null) {
                    val key = when (lyrs) {
                        "s" -> "Satellite"
                        "y" -> "Hybrid"
                        "m" -> "Street"
                        "p" -> "Terrain"
                        else -> "Hybrid"
                    }
                    buildCandidateUrls(key, z, x, y).forEach { alt ->
                        if (alt !in candidates) candidates.add(alt)
                    }
                }
            } else if (host.contains("arcgisonline.com") && url.contains("/World_Imagery/")) {
                val match = Regex("/tile/(\\d+)/(\\d+)/(\\d+)").find(url)
                if (match != null) {
                    val z = match.groupValues[1].toIntOrNull()
                    val y = match.groupValues[2].toIntOrNull()
                    val x = match.groupValues[3].toIntOrNull()
                    if (z != null && x != null && y != null) {
                        val s = (x + y) and 3
                        candidates.add("https://mt$s.google.com/vt/lyrs=s&hl=vi&x=$x&y=$y&z=$z")
                    }
                }
            }
        } catch (_: Throwable) {
        }
        return fetchTileWithMime(candidates)
    }
}

/**
 * TileDataSource chạy qua OkHttpClient ưu tiên IPv4 & fallback mirror, thay thế HTTPTileDataSource của Carto.
 */
class OkHttpCartoTileDataSource(
    minZoom: Int,
    maxZoom: Int,
    private val sourceKey: String,
    private val customUrlTemplate: String? = null
) : TileDataSource(minZoom, maxZoom) {

    override fun loadTile(mapTile: MapTile?): TileData? {
        if (mapTile == null) return null
        val z = mapTile.zoom
        val x = mapTile.x
        val y = mapTile.y
        val urls = if (!customUrlTemplate.isNullOrBlank()) {
            val s = listOf("a", "b", "c", "d")[(x + y) and 3]
            val resolved = customUrlTemplate
                .replace("{z}", z.toString())
                .replace("{x}", x.toString())
                .replace("{y}", y.toString())
                .replace("{s}", s)
            listOf(resolved)
        } else {
            SatelliteTileHttpClient.buildCandidateUrls(sourceKey, z, x, y)
        }
        val bytes = SatelliteTileHttpClient.fetchTileBytes(urls) ?: return null
        return TileData(BinaryData(bytes))
    }
}
