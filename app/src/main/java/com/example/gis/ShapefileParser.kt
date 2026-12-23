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

    private fun findCompanionFile(shpFile: File, ext: String): File? {
        val parent = shpFile.parentFile ?: return null
        val baseName = shpFile.nameWithoutExtension
        val cleanBase = baseName.replace(Regex("^gis_\\d+_"), "")

        val directCandidates = listOf(
            "$baseName.$ext",
            "$baseName.${ext.uppercase()}",
            "${baseName.lowercase()}.$ext",
            "${baseName.uppercase()}.${ext.uppercase()}",
            "$cleanBase.$ext",
            "$cleanBase.${ext.uppercase()}"
        )
        for (name in directCandidates) {
            val f = File(parent, name)
            if (f.exists() && f.isFile) return f
        }

        val siblings = parent.listFiles() ?: return null
        siblings.firstOrNull {
            it.isFile && (it.name.equals("$baseName.$ext", ignoreCase = true) ||
                it.name.equals("$cleanBase.$ext", ignoreCase = true))
        }?.let { return it }

        val extSiblings = siblings.filter { it.isFile && it.extension.equals(ext, ignoreCase = true) }
        if (extSiblings.size == 1) return extSiblings.first()

        return null
    }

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

        // Auto-detect .prj file only if centralMeridian was unspecified or 0.0
        if (centralMeridian == 0.0) {
            val prjFile = findCompanionFile(shpFile, "prj")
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
        val dbfFile = findCompanionFile(shpFile, "dbf")
        if (dbfFile == null) {
            Log.w("ShapefileParser", "Missing .dbf for ${shpFile.name}, reading geometry only")
        }

        try {
            RandomAccessFile(shpFile, "r").use { shpRaf ->
                val dbfRaf = if (dbfFile != null && dbfFile.exists()) RandomAccessFile(dbfFile, "r") else null
                try {
                    val shpLen = shpRaf.length().toInt()
                    if (shpLen < 100) return
                    val header = ByteArray(100)
                    shpRaf.readFully(header)
                    val hb = ByteBuffer.wrap(header).order(ByteOrder.BIG_ENDIAN)
                    if (hb.getInt(0) != 9994) return

                    val dbfHeader = if (dbfRaf != null) {
                        try {
                            readDbfHeader(dbfRaf)
                        } catch (e: Exception) {
                            Log.e("ShapefileParser", "DBF header read error in ${dbfFile?.name}: ${e.message}")
                            null
                        }
                    } else null

                    val shxFile = findCompanionFile(shpFile, "shx")
                    val totalRecordsEst = when {
                        dbfHeader != null && dbfHeader.recordCount > 0 -> dbfHeader.recordCount
                        shxFile != null && shxFile.length() > 100L -> ((shxFile.length() - 100L) / 8L).toInt().coerceAtLeast(1)
                        else -> (shpLen / 200).coerceAtLeast(1)
                    }

                    var pos = 100
                    var recordIdx = 0

                    while (pos + 8 <= shpLen) {
                        shpRaf.seek(pos.toLong())
                        val recordNum = shpRaf.readInt()
                        val contentWords = shpRaf.readInt()
                        val contentLen = contentWords * 2

                        // Safety: Max record size 4MB
                        if (contentLen > 4 * 1024 * 1024 || contentLen <= 0 || pos + 8 + contentLen > shpLen) {
                            if (contentLen <= 0) break
                            pos += 8 + contentLen
                            recordIdx++
                            continue
                        }

                        val recordData = ByteArray(contentLen)
                        shpRaf.readFully(recordData)
                        val cb = ByteBuffer.wrap(recordData).order(ByteOrder.LITTLE_ENDIAN)
                        val shapeType = cb.getInt(0)

                        val dbfRowIdx = if (recordNum > 0 && dbfHeader != null && (recordNum - 1) < dbfHeader.recordCount) {
                            recordIdx
                        } else {
                            recordIdx
                        }
                        val attrs = if (dbfRaf != null && dbfHeader != null && dbfRowIdx < dbfHeader.recordCount) {
                            readDbfRecord(dbfRaf, dbfHeader, dbfRowIdx)
                        } else {
                            emptyMap()
                        }

                        when (shapeType) {
                            1, 11, 21 -> { // Point, PointZ, PointM
                                if (cb.capacity() >= 20) {
                                    val pt = toGpsPoint(cb.getDouble(4), cb.getDouble(12), detectedCm, detectedZd)
                                    emitFeature(recordIdx, 0, layerId, GisShapeType.POINT, listOf(pt), attrs, onFeature)
                                }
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
                        if (recordIdx % 50 == 0 || pos + 8 > shpLen) {
                            onProgress?.invoke(recordIdx.coerceAtMost(totalRecordsEst), totalRecordsEst)
                        }
                    }
                } finally {
                    try { dbfRaf?.close() } catch (_: Exception) {}
                }
            }
        } catch (e: Exception) {
            Log.e("ShapefileParser", "Parse error in ${shpFile.name}: ${e.message}")
        }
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
    data class DbfField(val name: String, val length: Int, val skip: Boolean = false)
    data class DbfHeader(val recordCount: Int, val headLen: Int, val recLen: Int, val fields: List<DbfField>)

    private fun readDbfHeader(raf: RandomAccessFile): DbfHeader {
        val fileLen = raf.length()
        if (fileLen < 32L) return DbfHeader(0, 32, 0, emptyList())

        val header = ByteArray(32)
        raf.seek(0)
        raf.readFully(header)
        val hb = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
        val headerCount = hb.getInt(4).coerceAtLeast(0)
        var headLen = hb.getShort(8).toInt() and 0xFFFF
        val recLen = hb.getShort(10).toInt() and 0xFFFF

        val fields = mutableListOf<DbfField>()
        var pos = 32L
        val maxHeaderPos = if (headLen > 32) minOf(headLen.toLong(), fileLen) else fileLen

        while (pos < maxHeaderPos) {
            raf.seek(pos)
            val firstByte = raf.read()
            if (firstByte == -1 || firstByte == 0x0D || firstByte == 0x00) {
                break
            }
            if (pos + 32L > fileLen) break

            val fd = ByteArray(32)
            raf.seek(pos)
            raf.readFully(fd)

            val rawNameBytes = fd.sliceArray(0 until 11)
            val nullIdx = rawNameBytes.indexOfFirst { it == 0.toByte() }
            val nameLen = if (nullIdx >= 0) nullIdx else 11
            val decodedName = if (nameLen > 0) {
                MapInfoEncodingConverter.decodeBytes(rawNameBytes.copyOfRange(0, nameLen))
            } else ""
            val name = decodedName.filter { it.code >= 32 && it.code != 0xFFFD }.trim()
            val len = fd[16].toInt() and 0xFF

            val shouldSkip = name.isEmpty() ||
                name.equals("StyleString", ignoreCase = true) ||
                name.equals("typestring", ignoreCase = true)
            if (len > 0) {
                fields.add(DbfField(name = name.ifEmpty { "COL_${fields.size + 1}" }, length = len, skip = shouldSkip))
            }
            pos += 32L
        }

        // Verify headLen alignment against first record deletion flag (0x20 space or 0x2A '*')
        if (headLen <= 32 || headLen > fileLen) {
            headLen = (pos + 1L).toInt()
        } else if (headLen.toLong() < fileLen) {
            raf.seek(headLen.toLong())
            val b0 = raf.read()
            if ((b0 == 0x0D || b0 == 0x00) && headLen + 1L < fileLen) {
                raf.seek(headLen + 1L)
                val b1 = raf.read()
                if (b1 == 0x20 || b1 == 0x2A) {
                    headLen += 1
                }
            }
        }

        val computedCount = if (recLen > 0 && fileLen > headLen) {
            ((fileLen - headLen) / recLen).toInt()
        } else 0
        val finalCount = maxOf(headerCount, computedCount)

        return DbfHeader(finalCount, headLen, recLen, fields)
    }

    private fun readDbfRecord(raf: RandomAccessFile, h: DbfHeader, idx: Int): Map<String, String> {
        val map = LinkedHashMap<String, String>()
        if (h.recLen <= 1 || h.fields.isEmpty()) return map
        try {
            val offset = h.headLen.toLong() + idx.toLong() * h.recLen.toLong()
            val fileLen = raf.length()
            if (offset >= fileLen) return map
            val toRead = minOf(h.recLen.toLong(), fileLen - offset).toInt()
            if (toRead <= 1) return map

            val bytes = ByteArray(toRead)
            raf.seek(offset)
            raf.readFully(bytes)
            if (bytes[0] == '*'.code.toByte()) return map

            var off = 1
            for (field in h.fields) {
                val l = field.length
                if (off + l <= bytes.size && !field.skip) {
                    val fieldBytes = bytes.copyOfRange(off, off + l)
                    map[field.name] = MapInfoEncodingConverter.decodeBytes(fieldBytes)
                }
                off += l
            }
        } catch (e: Exception) {
            Log.w("ShapefileParser", "readDbfRecord error at row $idx: ${e.message}")
        }
        return map
    }

    fun getFieldNames(fileOrDbf: File): List<String> {
        val dbf = if (fileOrDbf.name.lowercase().endsWith(".shp")) {
            findCompanionFile(fileOrDbf, "dbf") ?: fileOrDbf
        } else {
            fileOrDbf
        }
        return try {
            RandomAccessFile(dbf, "r").use {
                readDbfHeader(it).fields.filter { f -> !f.skip }.map { f -> f.name }
            }
        } catch (e: Exception) {
            emptyList()
        }
    }
}
