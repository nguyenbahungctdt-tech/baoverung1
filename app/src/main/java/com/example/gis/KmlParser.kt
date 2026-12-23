package com.baoverung.app.gis

import android.util.Log
import android.util.Xml
import com.baoverung.app.data.model.GisFeature
import com.baoverung.app.data.model.GisShapeType
import com.baoverung.app.data.model.GpsPoint
import org.xmlpull.v1.XmlPullParser
import java.io.BufferedInputStream
import java.io.File
import java.io.InputStream
import java.io.RandomAccessFile
import java.util.zip.ZipFile

/**
 * Forestry-grade KML/KMZ Parser.
 * Handles KMZ Zip archives via RandomAccess ZipFile, MultiGeometry, LinearRing,
 * Nested Folders, and ExtendedData with streaming efficiency.
 */
object KmlParser {
    private const val TAG = "KmlParser"

    suspend fun parseKmlOrKmzStreaming(
        file: File,
        layerId: Long = 0,
        onProgress: (suspend (Int, Int) -> Unit)? = null,
        onFeature: suspend (GisFeature) -> Unit
    ) {
        if (!file.exists()) return

        try {
            val isKmz = file.name.endsWith(".kmz", ignoreCase = true) || isZipFile(file)
            if (isKmz) {
                parseKmzWithZipFile(file, layerId, onProgress, onFeature)
            } else {
                BufferedInputStream(file.inputStream()).use { inputStream ->
                    parseKmlStream(inputStream, layerId, onProgress, onFeature)
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "KML/KMZ Parse error in ${file.name}: ${e.message}", e)
        }
    }

    private fun isZipFile(file: File): Boolean {
        return try {
            RandomAccessFile(file, "r").use { raf ->
                if (raf.length() < 4) false
                else {
                    val header = raf.readInt()
                    header == 0x504B0304 // "PK\u0003\u0004"
                }
            }
        } catch (e: Exception) { false }
    }

    private suspend fun parseKmzWithZipFile(
        file: File,
        layerId: Long,
        onProgress: (suspend (Int, Int) -> Unit)?,
        onFeature: suspend (GisFeature) -> Unit
    ) {
        try {
            ZipFile(file).use { zip ->
                val entries = zip.entries()
                var chosenEntry: java.util.zip.ZipEntry? = null

                while (entries.hasMoreElements()) {
                    val entry = entries.nextElement()
                    if (!entry.isDirectory && entry.name.endsWith(".kml", ignoreCase = true)) {
                        chosenEntry = entry
                        if (entry.name.endsWith("doc.kml", ignoreCase = true)) {
                            break
                        }
                    }
                }

                if (chosenEntry != null) {
                    zip.getInputStream(chosenEntry).use { inputStream ->
                        parseKmlStream(inputStream, layerId, onProgress, onFeature)
                    }
                } else {
                    Log.w(TAG, "No .kml entry found inside KMZ: ${file.name}")
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "ZipFile error reading KMZ ${file.name}: ${e.message}", e)
        }
    }

    private suspend fun parseKmlStream(
        inputStream: InputStream,
        layerId: Long,
        onProgress: (suspend (Int, Int) -> Unit)? = null,
        onFeature: suspend (GisFeature) -> Unit
    ) {
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(inputStream, null)

        var eventType = parser.eventType
        val folderStack = mutableListOf<String>()
        var currentName = ""
        var currentDesc = ""
        var currentShapeType: GisShapeType? = null
        val currentAttributes = linkedMapOf<String, String>()
        var currentDataKey: String? = null
        var totalParsedFeatures = 0
        var placemarkDepth = -1

        while (eventType != XmlPullParser.END_DOCUMENT) {
            val tagName = parser.name
            val depth = parser.depth

            when (eventType) {
                XmlPullParser.START_TAG -> {
                    when {
                        tagName.equals("Placemark", ignoreCase = true) -> {
                            placemarkDepth = depth
                            currentName = ""
                            currentDesc = ""
                            currentShapeType = null
                            currentAttributes.clear()
                            currentDataKey = null
                        }
                        tagName.equals("name", ignoreCase = true) -> {
                            val text = try { MapInfoEncodingConverter.decode(parser.nextText()) } catch (e: Exception) { "" }
                            if (placemarkDepth == -1) {
                                if (text.isNotBlank() && !folderStack.contains(text)) folderStack.add(text)
                            } else {
                                currentName = text
                            }
                        }
                        tagName.equals("description", ignoreCase = true) -> {
                            currentDesc = try { parser.nextText() } catch (e: Exception) { "" }
                        }
                        tagName.equals("Point", ignoreCase = true) -> currentShapeType = GisShapeType.POINT
                        tagName.equals("LineString", ignoreCase = true) -> currentShapeType = GisShapeType.LINE
                        tagName.equals("Polygon", ignoreCase = true) -> currentShapeType = GisShapeType.POLYGON
                        tagName.equals("LinearRing", ignoreCase = true) -> {
                            if (currentShapeType == null) currentShapeType = GisShapeType.POLYGON
                        }

                        tagName.equals("SimpleData", ignoreCase = true) -> {
                            val key = MapInfoEncodingConverter.decode(parser.getAttributeValue(null, "name") ?: "").trim()
                            val value = try { MapInfoEncodingConverter.decode(parser.nextText()).trim() } catch (e: Exception) { "" }
                            if (key.isNotEmpty()) currentAttributes[key] = value
                        }

                        tagName.equals("Data", ignoreCase = true) -> {
                            currentDataKey = MapInfoEncodingConverter.decode(parser.getAttributeValue(null, "name") ?: "").trim().ifEmpty { null }
                        }

                        tagName.equals("value", ignoreCase = true) && currentDataKey != null -> {
                            val value = try { MapInfoEncodingConverter.decode(parser.nextText()).trim() } catch (e: Exception) { "" }
                            currentAttributes[currentDataKey!!] = value
                        }

                        tagName.equals("coordinates", ignoreCase = true) -> {
                            val coordsRaw = try { parser.nextText() } catch (e: Exception) { "" }
                            val effectiveShapeType = currentShapeType ?: GisShapeType.LINE
                            if (coordsRaw.isNotEmpty()) {
                                val points = parseCoordinatesString(coordsRaw)
                                if (points.isNotEmpty()) {
                                    val attributes = linkedMapOf<String, String>()
                                    attributes.putAll(currentAttributes)

                                    if (currentDesc.isNotBlank()) {
                                        val parsedDescAttrs = parseDescriptionAttributes(currentDesc)
                                        if (parsedDescAttrs.isNotEmpty()) {
                                            for ((k, v) in parsedDescAttrs) {
                                                if (!attributes.containsKey(k)) {
                                                    attributes[k] = v
                                                }
                                            }
                                        } else {
                                            val plainDesc = stripHtmlAndDecode(currentDesc)
                                            if (plainDesc.isNotBlank()) attributes["Mô tả"] = plainDesc
                                        }
                                    }

                                    val parentFolders = folderStack.takeLast(2).joinToString(" > ")
                                    val fullDisplayName = if (parentFolders.isNotEmpty()) {
                                        if (currentName.isNotEmpty()) "$parentFolders > $currentName" else parentFolders
                                    } else currentName

                                    if (fullDisplayName.isNotEmpty() && !attributes.containsKey("Tên")) {
                                        attributes["Tên"] = fullDisplayName
                                    }

                                    var minLat = 90.0; var maxLat = -90.0; var minLon = 180.0; var maxLon = -180.0
                                    for (p in points) {
                                        if (p.latitude < minLat) minLat = p.latitude
                                        if (p.latitude > maxLat) maxLat = p.latitude
                                        if (p.longitude < minLon) minLon = p.longitude
                                        if (p.longitude > maxLon) maxLon = p.longitude
                                    }

                                    totalParsedFeatures++
                                    onFeature(
                                        GisFeature(
                                            id = "kml_${layerId}_$totalParsedFeatures",
                                            layerId = layerId,
                                            shapeType = effectiveShapeType,
                                            points = points,
                                            attributes = attributes,
                                            minLat = minLat,
                                            maxLat = maxLat,
                                            minLon = minLon,
                                            maxLon = maxLon,
                                            centroidLat = (minLat + maxLat) / 2.0,
                                            centroidLon = (minLon + maxLon) / 2.0
                                        )
                                    )
                                    if (totalParsedFeatures % 100 == 0) {
                                        onProgress?.invoke(totalParsedFeatures, -1)
                                    }
                                }
                            }
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    when {
                        tagName.equals("Folder", ignoreCase = true) || tagName.equals("Document", ignoreCase = true) -> {
                            if (folderStack.isNotEmpty()) folderStack.removeAt(folderStack.size - 1)
                        }
                        tagName.equals("Data", ignoreCase = true) -> {
                            currentDataKey = null
                        }
                        tagName.equals("Placemark", ignoreCase = true) -> {
                            placemarkDepth = -1
                            currentDataKey = null
                        }
                    }
                }
            }
            eventType = try { parser.next() } catch (e: Exception) { XmlPullParser.END_DOCUMENT }
        }
        onProgress?.invoke(totalParsedFeatures, totalParsedFeatures)
    }

    private val TR_REGEX = Regex("(?is)<tr[^>]*>(.*?)</tr>")
    private val TD_TH_REGEX = Regex("(?is)<(?:td|th)[^>]*>(.*?)</(?:td|th)>")
    private val HTML_TAG_REGEX = Regex("(?is)<[^>]+>")
    private val BR_P_REGEX = Regex("(?is)<(?:br|/p|/div|/li)\\s*/?>")
    private val NUMERIC_ENTITY_REGEX = Regex("&#(x?[0-9a-fA-F]+);")

    /**
     * Tách bảng thuộc tính HTML (như MapInfo Saved Objects, QGIS, ArcGIS) trong thẻ <description>
     * thành các cặp (Cột -> Giá trị) chuẩn Unicode.
     */
    fun parseDescriptionAttributes(rawDesc: String): LinkedHashMap<String, String> {
        val result = linkedMapOf<String, String>()
        if (rawDesc.isBlank()) return result

        // 1. Ưu tiên tách các hàng <tr><td>Key</td><td>Value</td></tr>
        val rows = TR_REGEX.findAll(rawDesc)
        for (rowMatch in rows) {
            val cells = TD_TH_REGEX.findAll(rowMatch.groupValues[1])
                .map { stripHtmlAndDecode(it.groupValues[1]) }
                .toList()
            if (cells.size >= 2) {
                val key = cells[0].trim()
                val value = cells[1].trim()
                if (key.isNotEmpty() && !key.equals("MapInfo Saved Objects", ignoreCase = true)) {
                    result[key] = value
                }
            }
        }
        if (result.isNotEmpty()) return result

        // 2. Dự phòng dạng danh sách Key: Value ngăn cách bởi <br>, <p> hoặc xuống dòng
        if (rawDesc.contains('<') || rawDesc.contains(':')) {
            val normalized = BR_P_REGEX.replace(rawDesc, "\n")
            val plainLines = stripHtmlAndDecode(normalized).lines()
            var colonPairs = 0
            val temp = linkedMapOf<String, String>()
            for (line in plainLines) {
                val idx = line.indexOf(':')
                if (idx in 1..48) {
                    val k = line.substring(0, idx).trim()
                    val v = line.substring(idx + 1).trim()
                    if (k.isNotEmpty() && !k.startsWith("http", ignoreCase = true)) {
                        temp[k] = v
                        colonPairs++
                    }
                }
            }
            if (colonPairs >= 2) return temp
        }

        return result
    }

    /**
     * Bung thuộc tính HTML nếu bản đồ KML/KMZ đã được lưu cache cũ dưới dạng "Mô tả" = "<table>...</table>".
     */
    fun expandHtmlDescriptionAttributes(attrs: Map<String, String>): LinkedHashMap<String, String> {
        val result = linkedMapOf<String, String>()
        var hasHtmlDesc = false
        for ((k, v) in attrs) {
            val isDescKey = k.equals("Mô tả", ignoreCase = true) || k.equals("description", ignoreCase = true)
            if (isDescKey && (v.contains("<tr", ignoreCase = true) || v.contains("<td", ignoreCase = true) || v.contains("<table", ignoreCase = true))) {
                val parsed = parseDescriptionAttributes(v)
                if (parsed.isNotEmpty()) {
                    hasHtmlDesc = true
                    for ((pk, pv) in parsed) {
                        if (!result.containsKey(pk)) {
                            result[pk] = pv
                        }
                    }
                    continue
                }
            }
            result[k] = v
        }
        return if (hasHtmlDesc) result else linkedMapOf<String, String>().apply { putAll(attrs) }
    }

    private fun stripHtmlAndDecode(htmlFragment: String): String {
        if (htmlFragment.isBlank()) return ""
        val noTags = HTML_TAG_REGEX.replace(htmlFragment, "")
        val unescaped = unescapeHtmlEntities(noTags)
        val decoded = MapInfoEncodingConverter.decode(unescaped)
        return decoded.replace('\u00A0', ' ').trim()
    }

    private fun unescapeHtmlEntities(text: String): String {
        if (!text.contains('&')) return text
        var s = text
            .replace("&nbsp;", " ", ignoreCase = true)
            .replace("&amp;", "&", ignoreCase = true)
            .replace("&lt;", "<", ignoreCase = true)
            .replace("&gt;", ">", ignoreCase = true)
            .replace("&quot;", "\"", ignoreCase = true)
            .replace("&apos;", "'", ignoreCase = true)
            .replace("&#39;", "'")
        s = NUMERIC_ENTITY_REGEX.replace(s) { m ->
            val raw = m.groupValues[1]
            val code = if (raw.startsWith("x", ignoreCase = true)) {
                raw.substring(1).toIntOrNull(16)
            } else {
                raw.toIntOrNull(10)
            }
            if (code != null && code in 1..0xFFFF) code.toChar().toString() else m.value
        }
        return s
    }

    private fun parseCoordinatesString(coordsRaw: String): List<GpsPoint> {
        val list = mutableListOf<GpsPoint>()
        if (coordsRaw.isBlank()) return list

        // Split by whitespace into individual coordinate tuples (lon,lat or lon,lat,alt)
        val tuples = coordsRaw.trim().split("\\s+".toRegex())
        for (tuple in tuples) {
            if (tuple.isBlank()) continue
            val parts = tuple.split(",")
            if (parts.size >= 2) {
                val lonCandidate = parts[0].trim().toDoubleOrNull()
                val latCandidate = parts[1].trim().toDoubleOrNull()
                if (lonCandidate != null && latCandidate != null) {
                    val (lat, lon) = if (kotlin.math.abs(latCandidate) > 1000.0 || kotlin.math.abs(lonCandidate) > 1000.0) {
                        val eX = kotlin.math.min(kotlin.math.abs(latCandidate), kotlin.math.abs(lonCandidate))
                        val nY = kotlin.math.max(kotlin.math.abs(latCandidate), kotlin.math.abs(lonCandidate))
                        CoordinateSystemConverter.vn2000ToWgs84(eX, nY, 107.75, 3)
                    } else if (kotlin.math.abs(latCandidate) > 90.0 && kotlin.math.abs(lonCandidate) <= 90.0) {
                        Pair(lonCandidate, latCandidate)
                    } else {
                        Pair(latCandidate, lonCandidate)
                    }

                    if (lat != 0.0 || lon != 0.0) {
                        list.add(GpsPoint(latitude = lat, longitude = lon))
                    }
                }
            }
        }
        return list
    }
}
