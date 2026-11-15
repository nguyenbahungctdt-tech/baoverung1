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
        val currentAttributes = mutableMapOf<String, String>()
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
                            currentDesc = try { MapInfoEncodingConverter.decode(parser.nextText()) } catch (e: Exception) { "" }
                        }
                        tagName.equals("Point", ignoreCase = true) -> currentShapeType = GisShapeType.POINT
                        tagName.equals("LineString", ignoreCase = true) -> currentShapeType = GisShapeType.LINE
                        tagName.equals("Polygon", ignoreCase = true) -> currentShapeType = GisShapeType.POLYGON
                        tagName.equals("LinearRing", ignoreCase = true) -> {
                            if (currentShapeType == null) currentShapeType = GisShapeType.POLYGON
                        }

                        tagName.equals("Data", ignoreCase = true) || tagName.equals("SimpleData", ignoreCase = true) -> {
                            val key = parser.getAttributeValue(null, "name") ?: ""
                            val value = try { MapInfoEncodingConverter.decode(parser.nextText()) } catch (e: Exception) { "" }
                            if (key.isNotEmpty()) currentAttributes[key] = value
                        }

                        tagName.equals("coordinates", ignoreCase = true) -> {
                            val coordsRaw = try { parser.nextText() } catch (e: Exception) { "" }
                            val effectiveShapeType = currentShapeType ?: GisShapeType.LINE
                            if (coordsRaw.isNotEmpty()) {
                                val points = parseCoordinatesString(coordsRaw)
                                if (points.isNotEmpty()) {
                                    val attributes = mutableMapOf<String, String>()
                                    attributes.putAll(currentAttributes)

                                    val parentFolders = folderStack.takeLast(2).joinToString(" > ")
                                    val fullDisplayName = if (parentFolders.isNotEmpty()) {
                                        if (currentName.isNotEmpty()) "$parentFolders > $currentName" else parentFolders
                                    } else currentName

                                    if (fullDisplayName.isNotEmpty()) attributes["Tên"] = fullDisplayName
                                    if (currentDesc.isNotEmpty()) attributes["Mô tả"] = currentDesc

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
                        tagName.equals("Placemark", ignoreCase = true) -> {
                            placemarkDepth = -1
                        }
                    }
                }
            }
            eventType = try { parser.next() } catch (e: Exception) { XmlPullParser.END_DOCUMENT }
        }
        onProgress?.invoke(totalParsedFeatures, totalParsedFeatures)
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
