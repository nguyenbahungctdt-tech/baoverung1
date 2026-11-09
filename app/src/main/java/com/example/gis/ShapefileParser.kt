package com.baoverung.app.gis

import android.util.Log
import com.baoverung.app.data.model.GisFeature
import com.baoverung.app.data.model.GisShapeType
import com.baoverung.app.data.model.GpsPoint
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.min

/**
 * Memory-Efficient Shapefile Parser for Forestry.
 * Streams geometry from .shp and attributes from .dbf on-demand.
 * Automatically parses associated .prj file for coordinate reference system.
 */
object ShapefileParser {
    private const val MAX_POINTS = 50000

    suspend fun parseShapefileStreaming(
        shpFile: File,
        layerId: Long = 0,
        centralMeridian: Double = 107.75,
        zoneDegrees: Int = 3,
        onProgress: (suspend (Int, Int) -> Unit)? = null,
        onFeature: suspend (GisFeature) -> Unit
    ) {
        if (!shpFile.exists()) return

        var detectedCm = centralMeridian
        var detectedZd = zoneDegrees

        val parent = shpFile.parentFile
        val baseName = shpFile.nameWithoutExtension

        // Auto-detect .prj file only if centralMeridian was unspecified or 0.0
        if (centralMeridian == 0.0) {
            val prjFile = listOf("$baseName.prj", "$baseName.PRJ", "${baseName.lowercase()}.prj", "${baseName.uppercase()}.PRJ")
                .mapNotNull { if (parent != null) File(parent, it) else null }
                .firstOrNull { it.exists() }

            if (prjFile != null) {
                try {
                    val prjText = prjFile.readText()
                    PrjParser.parsePrjText(prjText)?.let { prj ->
                        detectedCm = prj.centralMeridian
                        detectedZd = prj.zoneDegrees
                        Log.d("ShapefileParser", "Auto-loaded .PRJ for ${shpFile.name}: CM=${prj.centralMeridian}, Zone=${prj.zoneDegrees}°")
                    }
                } catch (e: Exception) {
                    Log.w("ShapefileParser", "Error reading PRJ file: ${e.message}")
                }
            }
        }

        // Locate DBF file (case-insensitive)
        val dbfFile = listOf("$baseName.dbf", "$baseName.DBF", "${baseName.lowercase()}.dbf", "${baseName.uppercase()}.DBF")
            .mapNotNull { if (parent != null) File(parent, it) else null }
            .firstOrNull { it.exists() }

        if (dbfFile == null) {
            Log.e("ShapefileParser", "Missing .dbf for ${shpFile.name}")
            return
        }

        try {
            RandomAccessFile(shpFile, "r").use { shpRaf ->
                RandomAccessFile(dbfFile, "r").use { dbfRaf ->
                    val shpLen = shpRaf.length().toInt()
                    val header = ByteArray(100); shpRaf.readFully(header)
                    val hb = ByteBuffer.wrap(header).order(ByteOrder.BIG_ENDIAN)
                    if (hb.getInt(0) != 9994) return

                    val dbfHeader = readDbfHeader(dbfRaf)
                    var pos = 100
                    var recordIdx = 0

                    while (pos + 8 <= shpLen) {
                        shpRaf.seek(pos.toLong())
                        val recordNum = shpRaf.readInt() 
                        val contentWords = shpRaf.readInt()
                        val contentLen = contentWords * 2
                        
                        // Safety: Max record size 4MB
                        if (contentLen > 4 * 1024 * 1024 || contentLen <= 0) {
                            pos += 8 + contentLen
                            recordIdx++
                            continue
                        }

                        val recordData = ByteArray(contentLen)
                        shpRaf.readFully(recordData)
                        val cb = ByteBuffer.wrap(recordData).order(ByteOrder.LITTLE_ENDIAN)
                        val shapeType = cb.getInt(0)

                        val attrs = if (recordIdx < dbfHeader.recordCount) readDbfRecord(dbfRaf, dbfHeader, recordIdx) else emptyMap()

                        when (shapeType) {
                            1, 11, 21 -> { // Point, PointZ, PointM
                                val pt = toGpsPoint(cb.getDouble(4), cb.getDouble(12), detectedCm, detectedZd)
                                emitFeature(recordIdx, 0, layerId, GisShapeType.POINT, listOf(pt), attrs, onFeature)
                            }
                            8, 18, 28 -> { // MultiPoint, MultiPointZ, MultiPointM
                                if (cb.capacity() >= 40) {
                                    val numPoints = cb.getInt(36)
                                    val ptsToRead = min(numPoints, MAX_POINTS)
                                    val pts = mutableListOf<GpsPoint>()
                                    for (i in 0 until ptsToRead) {
                                        val pOffset = 40 + i * 16
                                        if (pOffset + 16 <= cb.capacity()) {
                                            pts.add(toGpsPoint(cb.getDouble(pOffset), cb.getDouble(pOffset + 8), detectedCm, detectedZd))
                                        }
                                    }
                                    if (pts.isNotEmpty()) {
                                        emitFeature(recordIdx, 0, layerId, GisShapeType.POINT, pts, attrs, onFeature)
                                    }
                                }
                            }
                            3, 5, 13, 15, 23, 25 -> { // Polyline/Polygon & Z/M variants
                                val isLine = (shapeType == 3 || shapeType == 13 || shapeType == 23)
                                val gType = if (isLine) GisShapeType.LINE else GisShapeType.POLYGON

                                if (cb.capacity() >= 44) {
                                    val numParts = cb.getInt(36)
                                    val numPoints = cb.getInt(40)
                                    
                                    val partOffsets = IntArray(numParts)
                                    for (p in 0 until numParts) {
                                        partOffsets[p] = cb.getInt(44 + p * 4)
                                    }

                                    val pointsStart = 44 + numParts * 4
                                    val allPoints = mutableListOf<GpsPoint>()
                                    val ptsToRead = min(numPoints, MAX_POINTS)

                                    for (i in 0 until ptsToRead) {
                                        val pOffset = pointsStart + i * 16
                                        if (pOffset + 16 <= cb.capacity()) {
                                            allPoints.add(toGpsPoint(cb.getDouble(pOffset), cb.getDouble(pOffset + 8), detectedCm, detectedZd))
                                        }
                                    }

                                    if (numParts <= 1) {
                                        if (allPoints.isNotEmpty()) {
                                            emitFeature(recordIdx, 0, layerId, gType, allPoints, attrs, onFeature)
                                        }
                                    } else {
                                        // MultiPart Polyline / Polygon
                                        for (p in 0 until numParts) {
                                            val startIdx = partOffsets[p]
                                            val endIdx = if (p < numParts - 1) partOffsets[p + 1] else allPoints.size
                                            if (startIdx < allPoints.size && endIdx <= allPoints.size && startIdx < endIdx) {
                                                val partPts = allPoints.subList(startIdx, endIdx).toList()
                                                if (partPts.isNotEmpty()) {
                                                    emitFeature(recordIdx, p, layerId, gType, partPts, attrs, onFeature)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        pos += 8 + contentLen
                        recordIdx++
                        onProgress?.invoke(pos, shpLen)
                    }
                }
            }
        } catch (e: Exception) { Log.e("ShapefileParser", "Parse error in ${shpFile.name}: ${e.message}") }
    }

    private suspend fun emitFeature(
        recordIdx: Int,
        partIdx: Int,
        layerId: Long,
        gType: GisShapeType,
        pts: List<GpsPoint>,
        attrs: Map<String, String>,
        onFeature: suspend (GisFeature) -> Unit
    ) {
        val validPts = pts.filter { it.latitude != 0.0 && it.longitude != 0.0 }
        if (validPts.isEmpty()) return
        val minLat = validPts.minOf { it.latitude }
        val maxLat = validPts.maxOf { it.latitude }
        val minLon = validPts.minOf { it.longitude }
        val maxLon = validPts.maxOf { it.longitude }
        val featId = if (partIdx == 0) "shp_$recordIdx" else "shp_${recordIdx}_$partIdx"
        val centroid = if (gType == GisShapeType.POLYGON && validPts.size >= 3) {
            com.baoverung.app.gis.GisAreaCalculator.calculatePolygonCentroid(validPts)
        } else {
            GpsPoint((minLat + maxLat) / 2.0, (minLon + maxLon) / 2.0)
        }
        onFeature(
            GisFeature(
                id = featId,
                layerId = layerId,
                shapeType = gType,
                points = validPts,
                attributes = attrs,
                minLat = minLat,
                maxLat = maxLat,
                minLon = minLon,
                maxLon = maxLon,
                centroidLat = centroid.latitude,
                centroidLon = centroid.longitude
            )
        )
    }

    private fun toGpsPoint(x: Double, y: Double, cm: Double, zd: Int): GpsPoint {
        return if (x > 1000 || y > 1000) {
            val (lat, lon) = CoordinateSystemConverter.vn2000ToWgs84(x, y, cm, zd)
            GpsPoint(lat, lon)
        } else GpsPoint(y, x)
    }

    // --- DBF TABLE READ IMPLEMENTATION ---
    data class DbfHeader(val recordCount: Int, val headLen: Int, val recLen: Int, val fields: List<Pair<String, Int>>)

    private fun readDbfHeader(raf: RandomAccessFile): DbfHeader {
        val header = ByteArray(32); raf.seek(0); raf.readFully(header)
        val hb = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
        val count = hb.getInt(4)
        val headLen = hb.getShort(8).toInt() and 0xFFFF
        val recLen = hb.getShort(10).toInt() and 0xFFFF
        val fields = mutableListOf<Pair<String, Int>>()
        var pos = 32
        while (pos < headLen - 1) {
            val fd = ByteArray(32); raf.seek(pos.toLong()); raf.readFully(fd)
            if (fd[0] == 0x0D.toByte()) break

            val rawNameBytes = fd.sliceArray(0 until 11)
            val nullIdx = rawNameBytes.indexOfFirst { it == 0.toByte() }
            val nameLen = if (nullIdx >= 0) nullIdx else 11
            val rawName = String(rawNameBytes, 0, nameLen, Charsets.UTF_8).trim()
            val filteredName = rawName.filter { it.code in 32..126 || it.code > 128 }
            val name = MapInfoEncodingConverter.decode(filteredName).trim()
            val len = fd[16].toInt() and 0xFF

            if (name.isNotEmpty() && !name.equals("StyleString", ignoreCase = true) && !name.equals("typestring", ignoreCase = true)) {
                fields.add(name to len)
            }
            pos += 32
        }
        return DbfHeader(count, headLen, recLen, fields)
    }

    private fun readDbfRecord(raf: RandomAccessFile, h: DbfHeader, idx: Int): Map<String, String> {
        val map = LinkedHashMap<String, String>()
        try {
            val offset = h.headLen.toLong() + idx.toLong() * h.recLen.toLong()
            val bytes = ByteArray(h.recLen); raf.seek(offset); raf.readFully(bytes)
            if (bytes[0] == '*'.code.toByte()) return map
            var off = 1
            for ((f, l) in h.fields) {
                if (off + l <= h.recLen) {
                    val fieldBytes = bytes.copyOfRange(off, off + l)
                    map[f] = MapInfoEncodingConverter.decodeBytes(fieldBytes)
                }
                off += l
            }
        } catch (e: Exception) {}
        return map
    }

    fun getFieldNames(fileOrDbf: File): List<String> {
        val dbf = if (fileOrDbf.name.lowercase().endsWith(".shp")) {
            val parent = fileOrDbf.parentFile
            val baseName = fileOrDbf.nameWithoutExtension
            listOf("$baseName.dbf", "$baseName.DBF", "${baseName.lowercase()}.dbf", "${baseName.uppercase()}.DBF")
                .mapNotNull { if (parent != null) File(parent, it) else null }
                .firstOrNull { it.exists() } ?: fileOrDbf
        } else {
            fileOrDbf
        }
        return try {
            RandomAccessFile(dbf, "r").use { readDbfHeader(it).fields.map { it.first } }
        } catch (e: Exception) {
            emptyList()
        }
    }
}
