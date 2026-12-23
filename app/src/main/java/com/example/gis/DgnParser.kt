package com.baoverung.app.gis



import kotlin.coroutines.coroutineContext

import kotlinx.coroutines.ensureActive



import android.util.Base64

import android.util.Log

import com.baoverung.app.data.model.GisFeature

import com.baoverung.app.data.model.GisShapeType

import com.baoverung.app.data.model.GpsPoint





import org.apache.poi.poifs.filesystem.DirectoryNode

import org.apache.poi.poifs.filesystem.DocumentInputStream

import org.apache.poi.poifs.filesystem.DocumentNode

import org.apache.poi.poifs.filesystem.POIFSFileSystem

import org.json.JSONArray

import org.json.JSONObject

import java.io.ByteArrayOutputStream

import java.io.File

import java.nio.ByteBuffer

import java.nio.ByteOrder

import java.util.zip.Inflater

import kotlin.math.PI

import kotlin.math.abs

import kotlin.math.cos

import kotlin.math.max

import kotlin.math.min

import kotlin.math.sin

import kotlin.math.sqrt



/**

 * Bộ đọc file MicroStation DGN chuyên dụng cho Lâm nghiệp Việt Nam:

 * - Hỗ trợ đầy đủ cả **DGN V8** (container OLE2 CFBF `D0 CF 11 E0` qua native `BvrCadDgnNative` + fallback POIFS/zlib)

 *   và **DGN V7** (ISFF 2D/3D với chuẩn số nguyên 32-bit middle-endian PDP-11 & số thực VAX D-Float).

 * - Trích xuất đầy đủ đối tượng: Line (3), LineString (4), Shape (6), Curve (11), Complex Chain (12),

 *   Complex Shape (14), Ellipse (15), Arc (16), Text (17), Text Node (7), Cell Header (2), Shared Cell (35), B-Spline.

 * - Giải mã tiếng Việt TCVN3 / VNI / Windows-1258 / UTF-16LE / UTF-8 và ghép thuộc tính FAMIS (.txt).

 * - Chuẩn hóa hệ tọa độ VN-2000 theo tỉnh (đơn vị mét) về WGS-84 đồng nhất trên toàn bộ file qua [CadCoordinateResolver].

 */

object DgnParser {
    init {
        try { System.loadLibrary("c++_shared") } catch (_: Throwable) {}
        
    }

    private const val TAG = "DgnParser"



    private val OLE2_MAGIC = byteArrayOf(

        0xD0.toByte(), 0xCF.toByte(), 0x11.toByte(), 0xE0.toByte(),

        0xA1.toByte(), 0xB1.toByte(), 0x1A.toByte(), 0xE1.toByte()

    )



    data class RawDgnFeature(

        val id: String,

        val shapeType: GisShapeType,

        val rawPoints: List<Pair<Double, Double>>,

        val attributes: MutableMap<String, String>

    )



    /**

     * Kiểm tra nhanh xem file `.dgn` có phải định dạng DGN V8 (OLE2 Compound File) hay không.

     */

    fun isDgnV8(file: File): Boolean {

        if (!file.exists() || file.length() < 8L) return false

        return try {

            val header = ByteArray(8)

            val read = file.inputStream().use { it.read(header) }

            read == 8 && header.contentEquals(OLE2_MAGIC)

        } catch (_: Throwable) {

            false

        }

    }



    fun parseDgn(

        file: File,

        layerId: Long,

        centralMeridian: Double = 105.0,

        zoneDegrees: Int = 6

    ): List<GisFeature> {

        val list = mutableListOf<GisFeature>()

        kotlinx.coroutines.runBlocking {

            parseDgnStreaming(file, layerId, centralMeridian, zoneDegrees, null) { list.add(it) }

        }

        return list

    }



    /**
     * Đếm nhanh số lượng đối tượng hình học trong file DGN mà không giải mã toàn bộ đỉnh/nhãn (tránh đọc kép khi mở hộp thoại chọn hệ tọa độ).
     */
    fun estimateDgnFeatureCountFast(file: File): Int {
        if (!file.exists() || file.length() < 4L) return 0
        return try {
            if (isDgnV8(file)) {
                // DGN V8: nếu file lớn (> 2MB) ước lượng nhanh theo kích thước, nếu file nhỏ đọc raw
                if (file.length() > 2 * 1024 * 1024L) {
                    (file.length() / 450L).toInt().coerceAtLeast(1)
                } else {
                    parseDgnV8Raw(file, 0L).size
                }
            } else {
                // DGN V7 (ISFF): nhảy trực tiếp qua các header 4-byte trong < 10ms
                val bytes = file.readBytes()
                var cur = 0
                var count = 0
                while (cur + 4 <= bytes.size) {
                    val b0 = bytes[cur].toInt() and 0xFF
                    val b1 = bytes[cur + 1].toInt() and 0xFF
                    if (b0 == 0xFF && b1 == 0xFF) break
                    val wordsToFollow = ((bytes[cur + 2].toInt() and 0xFF) or ((bytes[cur + 3].toInt() and 0xFF) shl 8))
                    val elemSize = (wordsToFollow + 2) * 2
                    if (elemSize < 4 || cur + elemSize > bytes.size) {
                        cur += 2
                        continue
                    }
                    val isDeleted = (b1 and 0x80) != 0
                    val isComplexComponent = (b0 and 0x80) != 0
                    val elemType = b1 and 0x7F
                    if (!isDeleted && !isComplexComponent && elemType in intArrayOf(2, 3, 4, 6, 7, 11, 12, 14, 15, 16, 17, 27, 35)) {
                        count++
                    }
                    cur += elemSize
                }
                count.coerceAtLeast(1)
            }
        } catch (_: Throwable) {
            1
        }
    }

    suspend fun parseDgnStreaming(

        file: File,

        layerId: Long,

        centralMeridian: Double = 105.0,

        zoneDegrees: Int = 6,

        onProgress: (suspend (Int, Int) -> Unit)? = null,

        onFeatureParsed: suspend (GisFeature) -> Unit

    ) {

        if (!file.exists()) return

        val safeCm = if (centralMeridian > 0.0) centralMeridian else 105.0

        val safeZd = if (zoneDegrees > 0) zoneDegrees else 6

        try {

            val famisAttributes = loadFamisTxtAttributes(file)

            val rawFeatures = if (isDgnV8(file)) {

                Log.i(TAG, "Detected DGN V8 (OLE2/CFB) file: ${file.name}")

                parseDgnV8Raw(file, layerId)

            } else {

                Log.i(TAG, "Detected DGN V7 (ISFF) file: ${file.name}")

                parseDgnV7Raw(file, layerId)

            }



            if (rawFeatures.isEmpty()) {

                Log.w(TAG, "No raw features extracted from DGN: ${file.name}")

                return

            }



            // 1. Lấy mẫu toàn bộ tọa độ thô của file để chọn 1 phép biến đổi VN-2000 (mét) -> WGS-84 duy nhất

            val totalPts = rawFeatures.sumOf { it.rawPoints.size }

            val stride = max(1, totalPts / 20000)

            val sampleXs = ArrayList<Double>()

            val sampleYs = ArrayList<Double>()

            var pCounter = 0

            for (rf in rawFeatures) {

                for ((rx, ry) in rf.rawPoints) {

                    if (pCounter++ % stride == 0) {

                        sampleXs.add(rx)

                        sampleYs.add(ry)

                    }

                }

            }



            val transform = CadCoordinateResolver.resolve(

                sampleXs.toDoubleArray(),

                sampleYs.toDoubleArray(),

                safeCm,

                safeZd

            )

            Log.i(TAG, "DGN coordinate transform (${file.name}): $transform (${rawFeatures.size} raw features)")



            // 2. Biuyển đổi tọa độ toàn bộ đối tượng

            val convertedFeatures = ArrayList<GisFeature>(rawFeatures.size)

            for ((rfIdx, rf) in rawFeatures.withIndex()) {

                if (rfIdx % 200 == 0) coroutineContext.ensureActive()

                val gpsPts = ArrayList<GpsPoint>(rf.rawPoints.size)

                for ((rx, ry) in rf.rawPoints) {

                    val pt = CadCoordinateResolver.apply(transform, rx, ry)

                    if (pt != null) gpsPts.add(pt)

                }

                if (gpsPts.isEmpty()) continue



                val isClosedLoop = gpsPts.size >= 4 &&
                    (abs(gpsPts.first().latitude - gpsPts.last().latitude) < 1e-5 && abs(gpsPts.first().longitude - gpsPts.last().longitude) < 1e-5)

                val finalType = when (rf.shapeType) {

                    GisShapeType.POLYGON -> when {

                        gpsPts.size >= 3 -> GisShapeType.POLYGON

                        gpsPts.size == 2 -> GisShapeType.LINE

                        else -> GisShapeType.POINT

                    }

                    GisShapeType.LINE -> when {

                        isClosedLoop -> GisShapeType.POLYGON

                        gpsPts.size >= 2 -> GisShapeType.LINE

                        else -> GisShapeType.POINT

                    }

                    GisShapeType.POINT -> GisShapeType.POINT

                }



                if (finalType == GisShapeType.POLYGON && gpsPts.size >= 3) {

                    val f = gpsPts.first()

                    val l = gpsPts.last()

                    if (abs(f.latitude - l.latitude) > 1e-7 || abs(f.longitude - l.longitude) > 1e-7) {

                        gpsPts.add(f)

                    }

                }



                val minLat = gpsPts.minOf { it.latitude }

                val maxLat = gpsPts.maxOf { it.latitude }

                val minLon = gpsPts.minOf { it.longitude }

                val maxLon = gpsPts.maxOf { it.longitude }

                val centroid = GisAreaCalculator.calculateCentroid(gpsPts)



                convertedFeatures.add(

                    GisFeature(

                        id = rf.id,

                        layerId = layerId,

                        shapeType = finalType,

                        points = gpsPts,

                        attributes = rf.attributes,

                        minLat = minLat,

                        maxLat = maxLat,

                        minLon = minLon,

                        maxLon = maxLon,

                        centroidLat = centroid.latitude,

                        centroidLon = centroid.longitude

                    )

                )

            }



            // 3. Ghép nhãn Text và thuộc tính FAMIS (.txt) vào các Polygon lô rừng (giữ nguyên cả các điểm Text để hiển thị nhãn)

            val polygons = ArrayList<GisFeature>()

            val texts = ArrayList<GisFeature>()

            val others = ArrayList<GisFeature>()

            for (f in convertedFeatures) {

                val textAttr = f.attributes["Nội dung"] ?: f.attributes["Nhãn"] ?: f.attributes["Tên"] ?: f.attributes["Text"]

                val effectiveFeature = if (textAttr != null && (!f.attributes.containsKey("Nội dung") || !f.attributes.containsKey("Nhãn") || !f.attributes.containsKey("Tên"))) {

                    val m = LinkedHashMap(f.attributes)

                    if (!m.containsKey("Nội dung")) m["Nội dung"] = textAttr

                    if (!m.containsKey("Nhãn")) m["Nhãn"] = textAttr

                    if (!m.containsKey("Tên")) m["Tên"] = textAttr

                    f.copy(attributes = m)

                } else {

                    f

                }



                when {

                    effectiveFeature.shapeType == GisShapeType.POLYGON -> polygons.add(effectiveFeature)

                    effectiveFeature.shapeType == GisShapeType.POINT && (!effectiveFeature.attributes["Nội dung"].isNullOrBlank() || effectiveFeature.attributes["Loại"] == "TEXT" || effectiveFeature.attributes["Loại"] == "TEXT_NODE") -> texts.add(effectiveFeature)

                    else -> others.add(effectiveFeature)

                }

            }



            val enrichedPolygons = if (polygons.isNotEmpty() && (texts.isNotEmpty() || famisAttributes.isNotEmpty())) {

                var famisSeq = 0

                // Phân bổ không gian (Spatial Bucketing ~55m/ô cho file lớn) cho điểm text để tăng tốc độ gán nhãn
                val bucketScale = if (file.length() > 2 * 1024 * 1024L) 2000.0 else 100.0

                val textBuckets = mutableMapOf<Pair<Int, Int>, MutableList<GisFeature>>()

                for (txt in texts) {

                    val p = txt.points.firstOrNull() ?: continue

                    val bx = (p.longitude * bucketScale).toInt()

                    val by = (p.latitude * bucketScale).toInt()

                    textBuckets.getOrPut(bx to by) { mutableListOf() }.add(txt)

                }



                polygons.map { poly ->

                    val mergedAttrs = LinkedHashMap(poly.attributes)

                    val minBx = (poly.minLon * bucketScale).toInt()

                    val maxBx = (poly.maxLon * bucketScale).toInt()

                    val minBy = (poly.minLat * bucketScale).toInt()

                    val maxBy = (poly.maxLat * bucketScale).toInt()

                    val cellSpan = (maxBx - minBx + 3L) * (maxBy - minBy + 3L)

                    val candidateTexts = mutableListOf<GisFeature>()

                    if (cellSpan <= 256L) {
                        for (bx in (minBx - 1)..(maxBx + 1)) {

                            for (by in (minBy - 1)..(maxBy + 1)) {

                                textBuckets[bx to by]?.let { candidateTexts.addAll(it) }

                            }

                        }
                    }



                    val matchedTexts = candidateTexts.filter { txt ->

                        val p = txt.points.firstOrNull() ?: return@filter false

                        p.latitude in (poly.minLat - 1e-6)..(poly.maxLat + 1e-6) &&

                            p.longitude in (poly.minLon - 1e-6)..(poly.maxLon + 1e-6) &&

                            isPointInPolygon(p, poly.points)

                    }.let { matches ->
                        if (matches.isEmpty()) {
                            val cLat = poly.centroidLat
                            val cLon = poly.centroidLon
                            candidateTexts.filter { txt ->
                                val p = txt.points.firstOrNull() ?: return@filter false
                                GisAreaCalculator.calculateDistance(cLat, cLon, p.latitude, p.longitude) <= 20.0
                            }
                        } else matches
                    }

                    if (matchedTexts.isNotEmpty()) {

                        // Sắp xếp các text theo tọa độ Y giảm dần (văn bản hàng trên xếp trước, hàng dưới xếp sau)

                        val sortedTexts = matchedTexts.sortedByDescending { it.points.firstOrNull()?.latitude ?: 0.0 }

                        val textLabels = sortedTexts.mapNotNull { 

                            (it.attributes["Nội dung"] ?: it.attributes["Nhãn"] ?: it.attributes["Tên"] ?: it.attributes["Text"])?.trim() 

                        }.filter { it.isNotBlank() }.distinct()



                        val combinedLabel = when {

                            textLabels.size >= 2 -> {

                                val top = textLabels[0]

                                val bottom = textLabels[1]

                                val sepLen = maxOf(top.length, bottom.length)
                                val separator = "-".repeat(maxOf(1, sepLen))
                                "$top\n$separator\n$bottom"

                            }

                            textLabels.size == 1 -> textLabels[0]

                            else -> ""

                        }

                        if (combinedLabel.isNotBlank()) {

                            mergedAttrs["Nhãn"] = combinedLabel

                            if (!mergedAttrs.containsKey("Tên") || mergedAttrs["Tên"].isNullOrBlank()) mergedAttrs["Tên"] = combinedLabel

                        }

                        for ((tIdx, tVal) in textLabels.take(6).withIndex()) {
                            mergedAttrs["Text_${tIdx + 1}"] = tVal
                        }

                        for (txt in matchedTexts) {

                            val labelStr = txt.attributes["Nội dung"] ?: ""

                            val famisMatch = famisAttributes[labelStr]

                                ?: famisAttributes.entries.firstOrNull { labelStr.contains(it.key) }?.value

                            if (famisMatch != null) {

                                mergedAttrs.putAll(famisMatch)

                            }

                        }

                    }

                    val msLink = mergedAttrs["MsLink"] ?: mergedAttrs["MSLINK"]

                    if (msLink != null && famisAttributes.containsKey(msLink)) {

                        mergedAttrs.putAll(famisAttributes[msLink]!!)

                    }

                    poly.copy(attributes = mergedAttrs)

                }

            } else {

                polygons

            }



            val finalFeatures = ArrayList<GisFeature>(enrichedPolygons.size + others.size + texts.size)

            finalFeatures.addAll(enrichedPolygons)

            finalFeatures.addAll(others)

            finalFeatures.addAll(texts)



            val total = finalFeatures.size

            for ((idx, feat) in finalFeatures.withIndex()) {

                if (idx % 100 == 0) coroutineContext.ensureActive()

                onFeatureParsed(feat)

                if (idx % 50 == 0 || idx == total - 1) {

                    onProgress?.invoke(idx + 1, total)

                }

            }

        } catch (ce: kotlinx.coroutines.CancellationException) {

            Log.i(TAG, "DGN parsing cancelled for ${file.name}")

            throw ce

        } catch (t: Throwable) {

            Log.e(TAG, "Error parsing DGN file ${file.name}: ${t.message}", t)

        }

    }



    // =========================================================================================

    // 1. DGN V8 PARSER (Native BvrCadDgnNative BvrDgnV8Visitor + Fallback POIFS/zlib)

    // =========================================================================================



    data class V8ParsedElement(

        val objectIndex: Int,

        val parentIndex: Int?,

        val childIndices: List<Int>,

        val kind: String,

        val level: Int,

        val colorIndex: Int?,

        val lineWeight: Int?,

        val lineStyle: Int?,

        val rawElementType: Int,

        val points: List<Pair<Double, Double>>,

        val text: String?,

        val cellName: String?,

        val linkagesText: List<String>

    )



    /**

     * Tạo file tạm chuẩn hóa `filecad_fix.dgn` (định dạng 2D DGN V7 ISFF chuẩn với TCB `0x08 0x09 0xFE 0x02`)

     * từ file DGN gốc (hỗ trợ cả DGN V8 OLE2 CFBF đọc qua `BvrCadDgnNative` lẫn DGN V7 2D/3D)

     * để C++ Native GDAL/OGR (`libgdal.so` / `libgdal_reader.so`) mở và đọc trực tiếp.

     */

    fun prepareFixedDgnFile(

        context: android.content.Context?,

        sourceFile: File,

        layerId: Long = 0L

    ): File? {

        if (!sourceFile.exists() || sourceFile.length() < 4L) return null

        return try {

            val cacheDir = if (context != null) {

                File(context.filesDir, "gis_cache").apply { if (!exists()) mkdirs() }

            } else {

                File(sourceFile.parentFile ?: File(System.getProperty("java.io.tmpdir") ?: "."), "gis_cache").apply {

                    if (!exists()) mkdirs()

                }

            }

            val cleanBase = sourceFile.nameWithoutExtension.replace(Regex("^gis_\\d+_"), "")

            val namedFixFile = File(cacheDir, "${cleanBase}_filecad_fix.dgn")

            val stdFixFile = File(cacheDir, "filecad_fix.dgn")



            val rawFeatures = if (isDgnV8(sourceFile)) {

                parseDgnV8Raw(sourceFile, layerId)

            } else {

                parseDgnV7Raw(sourceFile, layerId)

            }



            if (rawFeatures.isEmpty()) {

                return null

            }



            val written = writeFixedDgnV7(rawFeatures, namedFixFile)

            if (written && namedFixFile.exists() && namedFixFile.length() > 1536L) {

                try {

                    namedFixFile.copyTo(stdFixFile, overwrite = true)

                } catch (_: Throwable) {}

                Log.i(TAG, "Generated normalized filecad_fix.dgn (${namedFixFile.length()} bytes, ${rawFeatures.size} raw elements)")

                namedFixFile

            } else {

                null

            }

        } catch (t: Throwable) {

            Log.w(TAG, "prepareFixedDgnFile error for ${sourceFile.name}: ${t.message}")

            null

        }

    }



    /**

     * Ghi danh sách [RawDgnFeature] ra file nhị phân 2D DGN V7 chuẩn (`filecad_fix.dgn`):

     * - Header TCB 1536 byte (`0x08 0x09 0xFE 0x02`), `uor_per_sub = 10`, `sub_per_master = 10` (`100 UOR/m`),

     *   đảm bảo tọa độ VN-2000 (Y ~ 2,400,000 m -> 240,000,000 UOR) không bao giờ tràn số nguyên 32-bit có dấu.

     * - Các bản ghi hình học 2D chuẩn: Type 3 (Line), Type 4 (LineString), Type 6 (Shape), Type 17 (Text) và `0xFFFF` EOF.

     */

    private fun writeFixedDgnV7(rawFeatures: List<RawDgnFeature>, outFile: File): Boolean {

        return try {

            val scale = 100.0 // 100 UOR = 1 mét (độ chính xác 1 cm, an toàn tuyệt đối cho Int32 với Y đến 21,000,000 m)



            // Kiểm tra xem tọa độ thô đang ở đơn vị UOR (*1000) hay đơn vị mét để quy về mét trước khi ghi

            var maxCoord = 0.0

            for (rf in rawFeatures) {

                for ((x, y) in rf.rawPoints) {

                    val m = max(abs(x), abs(y))

                    if (!m.isNaN() && !m.isInfinite() && m > maxCoord) maxCoord = m

                }

            }

            val inputDivisor = if (maxCoord > 20_000_000.0) 1000.0 else 1.0



            val bos = ByteArrayOutputStream(max(65536, rawFeatures.size * 128))



            // 1. Ghi bản ghi 2D TCB (Type 9, Level 8, 766 words to follow = 1536 bytes)

            val tcb = ByteArray(1536)

            val tcbBuf = ByteBuffer.wrap(tcb).order(ByteOrder.LITTLE_ENDIAN)

            tcb[0] = 0x08.toByte() // 2D TCB, level 8

            tcb[1] = 0x09.toByte() // Type 9 (TCB)

            tcbBuf.putShort(2, 0x02FE.toShort()) // 766 words to follow -> (766 + 2) * 2 = 1536 bytes

            writeDgnInt32(tcbBuf, 1112, 10) // uor_per_sub = 10

            writeDgnInt32(tcbBuf, 1116, 10) // sub_per_master = 10 -> uor_per_master = 100

            tcb[1120] = 'M'.code.toByte()

            tcb[1121] = ' '.code.toByte()

            tcb[1122] = 'C'.code.toByte()

            tcb[1123] = 'M'.code.toByte()

            tcb[1214] = 0x00.toByte() // 2D flag

            bos.write(tcb)



            fun toUor(v: Double): Int {

                val meters = v / inputDivisor

                val scaled = meters * scale

                return scaled.coerceIn(-2_000_000_000.0, 2_000_000_000.0).toInt()

            }



            fun writeCommonHeader(

                buf: ByteBuffer,

                level: Int,

                complexComponent: Boolean,

                elemType: Int,

                totalBytes: Int,

                pts: List<Pair<Double, Double>>,

                colorIdx: Int = 0,

                weight: Int = 1,

                style: Int = 0

            ) {

                val lvl = level.coerceIn(1, 63)

                val b0 = (if (complexComponent) 0x80 else 0x00) or lvl

                buf.put(0, b0.toByte())

                buf.put(1, (elemType and 0x7F).toByte())

                val wordsToFollow = (totalBytes / 2) - 2

                buf.putShort(2, wordsToFollow.toShort())



                var minX = Int.MAX_VALUE

                var minY = Int.MAX_VALUE

                var maxX = Int.MIN_VALUE

                var maxY = Int.MIN_VALUE

                for ((px, py) in pts) {

                    val ux = toUor(px)

                    val uy = toUor(py)

                    if (ux < minX) minX = ux

                    if (uy < minY) minY = uy

                    if (ux > maxX) maxX = ux

                    if (uy > maxY) maxY = uy

                }

                if (minX > maxX) {

                    minX = 0; minY = 0; maxX = 0; maxY = 0

                }

                // DGN V7 range block uses biased unsigned 32-bit (or standard middle-endian int32)

                writeDgnInt32(buf, 4, minX)

                writeDgnInt32(buf, 8, minY)

                writeDgnInt32(buf, 12, 0)

                writeDgnInt32(buf, 16, maxX)

                writeDgnInt32(buf, 20, maxY)

                writeDgnInt32(buf, 24, 0)



                buf.putShort(28, 0) // graphic group

                val attrOffsetWords = (totalBytes - 32) / 2

                buf.putShort(30, attrOffsetWords.toShort())

                buf.putShort(32, 0) // properties

                val symb = ((colorIdx and 0xFF) shl 8) or ((weight and 0x1F) shl 3) or (style and 0x07)

                buf.putShort(34, symb.toShort())

            }



            for (rf in rawFeatures) {

                val pts = rf.rawPoints

                if (pts.isEmpty()) continue

                val level = rf.attributes["Level"]?.toIntOrNull()?.coerceIn(1, 63) ?: 1

                val colorIdx = rf.attributes["ColorIndex"]?.toIntOrNull()?.coerceIn(0, 255) ?: 2

                val weight = rf.attributes["LineWeight"]?.toIntOrNull()?.coerceIn(0, 31) ?: 1

                val style = rf.attributes["LineStyle"]?.toIntOrNull()?.coerceIn(0, 7) ?: 0

                val textContent = rf.attributes["Nội dung"]?.trim().orEmpty()



                if (rf.shapeType == GisShapeType.POINT && textContent.isNotEmpty()) {

                    // Bản ghi 2D Text (Type 17)

                    val pt = pts.first()

                    val textBytes = textContent.toByteArray(Charsets.UTF_8)

                    val charLen = min(textBytes.size, 240)

                    val paddedLen = if (charLen % 2 == 1) charLen + 1 else charLen

                    val elemSize = 60 + paddedLen

                    val rec = ByteArray(elemSize)

                    val recBuf = ByteBuffer.wrap(rec).order(ByteOrder.LITTLE_ENDIAN)

                    writeCommonHeader(recBuf, level, false, 17, elemSize, listOf(pt), colorIdx, weight, style)

                    rec[36] = 0 // font_id

                    rec[37] = 0 // justification

                    writeDgnInt32(recBuf, 38, 100) // length mult

                    writeDgnInt32(recBuf, 42, 100) // height mult

                    writeDgnInt32(recBuf, 46, 0)   // rotation

                    writeDgnInt32(recBuf, 50, toUor(pt.first))

                    writeDgnInt32(recBuf, 54, toUor(pt.second))

                    rec[58] = charLen.toByte()

                    rec[59] = 0

                    System.arraycopy(textBytes, 0, rec, 60, charLen)

                    bos.write(rec)

                } else if (rf.shapeType == GisShapeType.POLYGON && pts.size >= 3) {

                    val ring = ArrayList<Pair<Double, Double>>(pts.size + 1)

                    ring.addAll(pts)

                    val f = ring.first()

                    val l = ring.last()

                    if (abs(f.first - l.first) > 1e-5 || abs(f.second - l.second) > 1e-5) {

                        ring.add(f)

                    }

                    if (ring.size <= 101) {

                        // Shape đơn (Type 6)

                        val elemSize = 38 + ring.size * 8

                        val rec = ByteArray(elemSize)

                        val recBuf = ByteBuffer.wrap(rec).order(ByteOrder.LITTLE_ENDIAN)

                        writeCommonHeader(recBuf, level, false, 6, elemSize, ring, colorIdx, weight, style)

                        recBuf.putShort(36, ring.size.toShort())

                        for (i in ring.indices) {

                            writeDgnInt32(recBuf, 38 + i * 8, toUor(ring[i].first))

                            writeDgnInt32(recBuf, 38 + i * 8 + 4, toUor(ring[i].second))

                        }

                        bos.write(rec)

                    } else {

                        // Complex Shape (Type 14) chia thành các đoạn con LineString (Type 4) <= 100 đỉnh (có overlap 1 điểm nối)

                        val chunks = ArrayList<List<Pair<Double, Double>>>()

                        var idx = 0

                        while (idx < ring.size - 1) {

                            val end = min(ring.size, idx + 100)

                            chunks.add(ring.subList(idx, end))

                            idx = end - 1

                        }

                        val childrenBytes = ByteArrayOutputStream()

                        for (ch in chunks) {

                            val cSize = 38 + ch.size * 8

                            val cRec = ByteArray(cSize)

                            val cBuf = ByteBuffer.wrap(cRec).order(ByteOrder.LITTLE_ENDIAN)

                            writeCommonHeader(cBuf, level, true, 4, cSize, ch, colorIdx, weight, style)

                            cBuf.putShort(36, ch.size.toShort())

                            for (i in ch.indices) {

                                writeDgnInt32(cBuf, 38 + i * 8, toUor(ch[i].first))

                                writeDgnInt32(cBuf, 38 + i * 8 + 4, toUor(ch[i].second))

                            }

                            childrenBytes.write(cRec)

                        }

                        val cBytes = childrenBytes.toByteArray()

                        val headerSize = 40

                        val hRec = ByteArray(headerSize)

                        val hBuf = ByteBuffer.wrap(hRec).order(ByteOrder.LITTLE_ENDIAN)

                        writeCommonHeader(hBuf, level, false, 14, headerSize, ring, colorIdx, weight, style)

                        // attrOffsetWords của Complex Header = (40 - 32) / 2 = 4 words

                        val totWords = ((headerSize + cBytes.size) / 2) - 2

                        hBuf.putShort(36, totWords.coerceAtMost(0xFFFF).toShort())

                        hBuf.putShort(38, chunks.size.toShort())

                        bos.write(hRec)

                        bos.write(cBytes)

                    }

                } else if (pts.size >= 2) {

                    if (pts.size == 2) {

                        // Line (Type 3): 2 đỉnh = 36 + 16 = 52 bytes

                        val elemSize = 52

                        val rec = ByteArray(elemSize)

                        val recBuf = ByteBuffer.wrap(rec).order(ByteOrder.LITTLE_ENDIAN)

                        writeCommonHeader(recBuf, level, false, 3, elemSize, pts, colorIdx, weight, style)

                        writeDgnInt32(recBuf, 36, toUor(pts[0].first))

                        writeDgnInt32(recBuf, 40, toUor(pts[0].second))

                        writeDgnInt32(recBuf, 44, toUor(pts[1].first))

                        writeDgnInt32(recBuf, 48, toUor(pts[1].second))

                        bos.write(rec)

                    } else if (pts.size <= 101) {

                        // LineString (Type 4)

                        val elemSize = 38 + pts.size * 8

                        val rec = ByteArray(elemSize)

                        val recBuf = ByteBuffer.wrap(rec).order(ByteOrder.LITTLE_ENDIAN)

                        writeCommonHeader(recBuf, level, false, 4, elemSize, pts, colorIdx, weight, style)

                        recBuf.putShort(36, pts.size.toShort())

                        for (i in pts.indices) {

                            writeDgnInt32(recBuf, 38 + i * 8, toUor(pts[i].first))

                            writeDgnInt32(recBuf, 38 + i * 8 + 4, toUor(pts[i].second))

                        }

                        bos.write(rec)

                    } else {

                        // Chia thành các LineString nối tiếp <= 100 đỉnh

                        var idx = 0

                        while (idx < pts.size - 1) {

                            val end = min(pts.size, idx + 100)

                            val ch = pts.subList(idx, end)

                            val elemSize = 38 + ch.size * 8

                            val rec = ByteArray(elemSize)

                            val recBuf = ByteBuffer.wrap(rec).order(ByteOrder.LITTLE_ENDIAN)

                            writeCommonHeader(recBuf, level, false, 4, elemSize, ch, colorIdx, weight, style)

                            recBuf.putShort(36, ch.size.toShort())

                            for (i in ch.indices) {

                                writeDgnInt32(recBuf, 38 + i * 8, toUor(ch[i].first))

                                writeDgnInt32(recBuf, 38 + i * 8 + 4, toUor(ch[i].second))

                            }

                            bos.write(rec)

                            idx = end - 1

                        }

                    }

                } else if (pts.size == 1) {

                    // Điểm đơn không nhãn -> Line 2 điểm trùng nhau (Type 3)

                    val pt = pts.first()

                    val elemSize = 52

                    val rec = ByteArray(elemSize)

                    val recBuf = ByteBuffer.wrap(rec).order(ByteOrder.LITTLE_ENDIAN)

                    writeCommonHeader(recBuf, level, false, 3, elemSize, pts, colorIdx, weight, style)

                    val ux = toUor(pt.first)

                    val uy = toUor(pt.second)

                    writeDgnInt32(recBuf, 36, ux)

                    writeDgnInt32(recBuf, 40, uy)

                    writeDgnInt32(recBuf, 44, ux)

                    writeDgnInt32(recBuf, 48, uy)

                    bos.write(rec)

                }

            }



            // EOF marker 0xFFFF

            bos.write(0xFF)

            bos.write(0xFF)



            outFile.writeBytes(bos.toByteArray())

            true

        } catch (t: Throwable) {

            Log.w(TAG, "writeFixedDgnV7 failed: ${t.message}")

            false

        }

    }



    private fun writeDgnInt32(buf: ByteBuffer, off: Int, value: Int) {

        val highWord = (value ushr 16) and 0xFFFF

        val lowWord = value and 0xFFFF

        buf.putShort(off, highWord.toShort())

        buf.putShort(off + 2, lowWord.toShort())

    }



    private fun parseDgnV8Raw(file: File, layerId: Long): List<RawDgnFeature> {

        // 1. Thử đọc bằng POIFS + zlib thuần Java/Kotlin (chính xác, ổn định trên mọi thiết bị)
        try {
            val poifsResult = tryParseDgnV8WithPoifs(file, layerId)
            if (poifsResult.isNotEmpty()) {
                Log.i(TAG, "Parsed ${poifsResult.size} DGN V8 features via POIFS (${file.name})")
                return poifsResult
            }
        } catch (t: Throwable) {
            Log.w(TAG, "POIFS parse attempt notice for ${file.name}: ${t.message}")
        }

        // 2. Dự phòng: Thử đọc qua thư viện native Rust BvrCadDgnNative (BvrCadDgnNative)
        try {
            val nativeResult = tryParseDgnV8WithNative(file, layerId)
            if (nativeResult.isNotEmpty()) {
                Log.i(TAG, "Parsed ${nativeResult.size} DGN V8 features via BvrCadDgnNative (${file.name})")
                return nativeResult
            }
        } catch (t: Throwable) {
            Log.w(TAG, "BvrCadDgnNative parse attempt notice for ${file.name}: ${t.message}")
        }

        return emptyList()
    }



    private fun tryParseDgnV8WithNative(file: File, layerId: Long): List<RawDgnFeature> {

        val fileLen = file.length()

        if (fileLen <= 0L) return emptyList()



        val rawOut = ArrayList<RawDgnFeature>()

        var raf: java.io.RandomAccessFile? = null

        return try {

            NativeGdalParser.isAvailable()

            raf = java.io.RandomAccessFile(file, "r")

            val channel = raf.channel



            // Ưu tiên MappedByteBuffer (Direct), nếu thiết bị từ chối map thì fallback allocateDirect

            val directBuf: ByteBuffer = try {

                channel.map(java.nio.channels.FileChannel.MapMode.READ_ONLY, 0, fileLen)

            } catch (mapErr: Throwable) {

                Log.w(TAG, "FileChannel.map fallback for ${file.name}: ${mapErr.message}")

                if (fileLen > 128 * 1024 * 1024L) throw mapErr

                val buf = ByteBuffer.allocateDirect(fileLen.toInt()).order(ByteOrder.LITTLE_ENDIAN)

                channel.position(0)

                channel.read(buf)

                buf.rewind()

                buf

            }



            var seq = 0



            val visitor = DgnV8Visitor(layerId, rawOut) { ++seq }



            // Đọc trực tiếp qua native BvrCadDgnNative với bộ giới hạn chuẩn DEFAULT_LIMITS của hệ thống

            try {

                directBuf.rewind()

                BvrCadDgnNative.readV8Streaming(directBuf, BvrCadDgnNative.DEFAULT_LIMITS, false, true, visitor)

            } catch (e: Throwable) {

                Log.w(TAG, "BvrCadDgnNative default limits notice (${e.message}), retrying streaming with minimal overhead")

                try {

                    directBuf.rewind()

                    BvrCadDgnNative.readV8Streaming(directBuf, BvrCadDgnNative.DEFAULT_LIMITS, false, false, visitor)

                } catch (e2: Throwable) {

                    Log.w(TAG, "BvrCadDgnNative retry also notice: ${e2.message}")

                }

            }



            visitor.flush()

            rawOut

        } catch (t: Throwable) {

            Log.w(TAG, "BvrCadDgnNative streaming failed for ${file.name}: ${t.message}")

            emptyList()

        } finally {

            try { raf?.close() } catch (_: Throwable) {}

        }

    }



    fun parseV8ElementJson(jsonStr: String, uorPerMaster: Double): V8ParsedElement? {

        val root = JSONObject(jsonStr)

        val common = root.optJSONObject("common") ?: root.optJSONObject("COMMON")

        val hierarchy = root.optJSONObject("hierarchy") ?: root.optJSONObject("HIERARCHY")

        val dataObj = root.optJSONObject("data") ?: root.optJSONObject("DATA")

        val geom = dataObj ?: root.optJSONObject("geometry") ?: root.optJSONObject("GEOMETRY") ?: root



        val objIdx = when {

            root.has("index") -> root.optInt("index", -1)

            common != null && common.has("index") -> common.optInt("index", -1)

            common != null && common.has("raw_object_index") -> common.optInt("raw_object_index", -1)

            else -> -1

        }

        val parentIdx: Int? = when {

            root.has("parent_index") && !root.isNull("parent_index") ->

                root.optInt("parent_index", -1).takeIf { it >= 0 }

            hierarchy != null && !hierarchy.isNull("parent_index") && hierarchy.has("parent_index") ->

                hierarchy.optInt("parent_index", -1).takeIf { it >= 0 }

            common != null && !common.isNull("parent_index") && common.has("parent_index") ->

                common.optInt("parent_index", -1).takeIf { it >= 0 }

            else -> null

        }

        val childIndices = ArrayList<Int>()

        val childArr = hierarchy?.optJSONArray("child_indices") ?: common?.optJSONArray("child_indices") ?: dataObj?.optJSONArray("child_indices")

        if (childArr != null) {

            for (i in 0 until childArr.length()) {

                val cIdx = childArr.optInt(i, -1)

                if (cIdx >= 0) childIndices.add(cIdx)

            }

        }



        val level = common?.optInt("level", 0) ?: 0

        val colorIdx = if (common != null && !common.isNull("color_index")) common.optInt("color_index") else null

        val lineWeight = if (common != null && !common.isNull("line_weight")) common.optInt("line_weight") else null

        val lineStyle = if (common != null && !common.isNull("line_style")) common.optInt("line_style") else null

        val rawElemType = when {

            root.has("raw_element_type") -> root.optInt("raw_element_type", 0)

            common != null && common.has("kind_code") -> common.optInt("kind_code", 0)

            common != null && common.has("raw_element_type") -> common.optInt("raw_element_type", 0)

            else -> 0

        }



        val kindFromJson = listOf(

            root.optString("element", ""),

            common?.optString("kind", ""),

            geom.optString("kind", ""),

            root.optString("kind", "")

        ).firstOrNull { !it.isNullOrBlank() && !it.equals("UNKNOWN", ignoreCase = true) }?.uppercase()



        val kind = kindFromJson ?: when (rawElemType) {

            2 -> "CELL"

            3 -> "LINE"

            4 -> "LINE_STRING"

            6 -> "SHAPE"

            7 -> "TEXT_NODE"

            11 -> "CURVE"

            12 -> "COMPLEX_CHAIN"

            14 -> "COMPLEX_SHAPE"

            15 -> "ELLIPSE"

            16 -> "ARC"

            17 -> "TEXT"

            27 -> "POINT_STRING"

            21 -> "BSPLINE_POLE"

            24, 28 -> "BSPLINE_CURVE"

            33 -> "DIMENSION"

            35 -> "SHARED_CELL_INSTANCE"

            else -> "UNKNOWN"

        }



        val pts = ArrayList<Pair<Double, Double>>()

        var decodedText: String? = null

        var cellName: String? = null



        when (kind) {

            "LINE", "LINE_STRING", "SHAPE", "CURVE", "POINT_STRING", "BSPLINE_POLE", "BSPLINE_CURVE" -> {

                extractV8Vertices(geom, uorPerMaster, pts)

            }

            "ARC" -> {

                val center = extractV8Point(geom.opt("center"), uorPerMaster)

                if (center != null) {

                    val rx = optPositiveDouble(geom, "primary_axis_master")

                        ?: (optPositiveDouble(geom, "primary_axis_uor")?.div(uorPerMaster))

                        ?: 0.0

                    val ry = optPositiveDouble(geom, "secondary_axis_master")

                        ?: (optPositiveDouble(geom, "secondary_axis_uor")?.div(uorPerMaster))

                        ?: rx

                    val rot = extractV8Rotation(geom)

                    val startAng = geom.optDouble("start_angle_radians", 0.0).let { if (it.isNaN()) 0.0 else it }

                    val sweepAng = geom.optDouble("sweep_angle_radians", 2.0 * PI).let {

                        if (it.isNaN() || abs(it) < 1e-9) 2.0 * PI else it

                    }

                    if (rx > 0.0 && ry > 0.0) {

                        pts.addAll(sampleEllipticalArc(center.first, center.second, rx, ry, rot, startAng, sweepAng, 32))

                    } else {

                        pts.add(center)

                    }

                }

            }

            "ELLIPSE" -> {

                val center = extractV8Point(geom.opt("center"), uorPerMaster)

                if (center != null) {

                    val rx = optPositiveDouble(geom, "primary_axis_master")

                        ?: (optPositiveDouble(geom, "primary_axis_uor")?.div(uorPerMaster))

                        ?: 0.0

                    val ry = optPositiveDouble(geom, "secondary_axis_master")

                        ?: (optPositiveDouble(geom, "secondary_axis_uor")?.div(uorPerMaster))

                        ?: rx

                    val rot = extractV8Rotation(geom)

                    if (rx > 0.0 && ry > 0.0) {

                        pts.addAll(sampleEllipticalArc(center.first, center.second, rx, ry, rot, 0.0, 2.0 * PI, 36))

                    } else {

                        pts.add(center)

                    }

                }

            }

            "TEXT" -> {

                val origin = extractV8Point(geom.opt("origin"), uorPerMaster)

                    ?: extractV8RangeCenter(common, uorPerMaster)

                if (origin != null) pts.add(origin)



                val rawText = geom.optString("text", "")

                val encoding = geom.optString("encoding", "")

                val b64 = geom.optString("text_bytes_b64", "")

                decodedText = decodeV8Text(rawText, encoding, b64)

            }

            "TEXT_NODE" -> {

                val origin = extractV8Point(geom.opt("origin"), uorPerMaster)

                    ?: extractV8RangeCenter(common, uorPerMaster)

                if (origin != null) pts.add(origin)

            }

            "CELL", "SHARED_CELL_INSTANCE" -> {

                val origin = extractV8Point(geom.opt("origin"), uorPerMaster)

                    ?: extractV8RangeCenter(common, uorPerMaster)

                if (origin != null) pts.add(origin)

                cellName = geom.optString("name", "").takeIf { it.isNotBlank() }

            }

            "COMPLEX_CHAIN", "COMPLEX_SHAPE", "DIMENSION" -> {

                extractV8Vertices(geom, uorPerMaster, pts)

            }

            else -> {

                extractV8Vertices(geom, uorPerMaster, pts)

                if (pts.isEmpty()) {

                    val origin = extractV8Point(geom.opt("origin"), uorPerMaster)

                        ?: extractV8Point(geom.opt("center"), uorPerMaster)

                    if (origin != null) pts.add(origin)

                }

                if (geom.has("text") || geom.has("text_bytes_b64")) {

                    val rawText = geom.optString("text", "")

                    val encoding = geom.optString("encoding", "")

                    val b64 = geom.optString("text_bytes_b64", "")

                    decodedText = decodeV8Text(rawText, encoding, b64)

                }

            }

        }



        val linkagesText = ArrayList<String>()

        val linkagesArr = root.optJSONArray("linkages") ?: root.optJSONArray("LINKAGE")

        if (linkagesArr != null) {

            for (i in 0 until linkagesArr.length()) {

                val lObj = linkagesArr.optJSONObject(i) ?: continue

                val pText = lObj.optString("property_text", "").trim()

                if (pText.isNotEmpty()) linkagesText.add(pText)

            }

        }



        return V8ParsedElement(

            objectIndex = objIdx,

            parentIndex = parentIdx,

            childIndices = childIndices,

            kind = kind,

            level = level,

            colorIndex = colorIdx,

            lineWeight = lineWeight,

            lineStyle = lineStyle,

            rawElementType = rawElemType,

            points = pts,

            text = decodedText,

            cellName = cellName,

            linkagesText = linkagesText

        )

    }



    fun assembleV8ModelFeatures(

        elements: List<V8ParsedElement>,

        modelName: String,

        layerId: Long,

        out: MutableList<RawDgnFeature>,

        nextSeq: () -> Int

    ) {

        val byIndex = HashMap<Int, V8ParsedElement>(elements.size)

        val childrenByParent = HashMap<Int, MutableList<V8ParsedElement>>()

        for (e in elements) {

            if (e.objectIndex >= 0) {

                byIndex[e.objectIndex] = e

            }

            val pIdx = e.parentIndex

            if (pIdx != null && pIdx >= 0) {

                childrenByParent.getOrPut(pIdx) { ArrayList() }.add(e)

            }

        }

        // Bổ sung liên kết cha-con từ danh sách child_indices của hierarchy

        for (e in elements) {

            if (e.objectIndex >= 0 && e.childIndices.isNotEmpty()) {

                val list = childrenByParent.getOrPut(e.objectIndex) { ArrayList() }

                for (cIdx in e.childIndices) {

                    val childElem = byIndex[cIdx]

                    if (childElem != null && list.none { it.objectIndex == cIdx }) {

                        list.add(childElem)

                    }

                }

            }

        }



        val consumedChildIndices = HashSet<Int>()



        for (e in elements) {

            if (e.objectIndex >= 0 && e.objectIndex in consumedChildIndices) continue



            // Nếu là COMPLEX_SHAPE hoặc COMPLEX_CHAIN: nối các đoạn con thành 1 Polygon / Line hoàn chỉnh

            if (e.kind == "COMPLEX_SHAPE" || e.kind == "COMPLEX_CHAIN") {

                val children = childrenByParent[e.objectIndex].orEmpty()

                val mergedPts = ArrayList<Pair<Double, Double>>()

                if (e.points.isNotEmpty()) {

                    mergedPts.addAll(e.points)

                }

                for (ch in children) {

                    collectDescendantPoints(ch, childrenByParent, consumedChildIndices, mergedPts)

                }

                if (mergedPts.isNotEmpty()) {

                    val shapeType = if (e.kind == "COMPLEX_SHAPE" && mergedPts.size >= 3) {

                        GisShapeType.POLYGON

                    } else if (mergedPts.size >= 2) {

                        GisShapeType.LINE

                    } else {

                        GisShapeType.POINT

                    }

                    out.add(

                        RawDgnFeature(

                            id = "dgnv8_${layerId}_${nextSeq()}",

                            shapeType = shapeType,

                            rawPoints = dedupConsecutivePoints(mergedPts),

                            attributes = buildV8Attributes(e, modelName)

                        )

                    )

                }

                continue

            }



            // Nếu là TEXT_NODE: gom các TEXT con thành 1 nhãn tại tọa độ của TEXT_NODE

            if (e.kind == "TEXT_NODE") {

                val children = childrenByParent[e.objectIndex].orEmpty()

                val childTexts = children.filter { !it.text.isNullOrBlank() }

                if (childTexts.isNotEmpty()) {

                    val anchorPt = e.points.firstOrNull() ?: childTexts.firstNotNullOfOrNull { it.points.firstOrNull() }

                    if (anchorPt != null) {

                        val combined = childTexts.mapNotNull { it.text?.trim() }.filter { it.isNotEmpty() }.joinToString(" ")

                        for (ct in childTexts) {

                            if (ct.objectIndex >= 0) consumedChildIndices.add(ct.objectIndex)

                        }

                        if (combined.isNotEmpty()) {

                            val attrs = buildV8Attributes(e, modelName)

                            attrs["Nội dung"] = combined

                            attrs["Tên"] = combined

                            out.add(

                                RawDgnFeature(

                                    id = "dgnv8_tn_${layerId}_${nextSeq()}",

                                    shapeType = GisShapeType.POINT,

                                    rawPoints = listOf(anchorPt),

                                    attributes = attrs

                                )

                            )

                        }

                    }

                }

                continue

            }



            // Nếu phần tử này là con trực tiếp của COMPLEX_SHAPE / COMPLEX_CHAIN sẽ được xử lý ở phần tử cha

            val parent = e.parentIndex?.let { byIndex[it] }

            if (parent != null && (parent.kind == "COMPLEX_SHAPE" || parent.kind == "COMPLEX_CHAIN")) {

                continue

            }



            when (e.kind) {

                "TEXT" -> {

                    val txt = e.text?.trim()

                    if (!txt.isNullOrEmpty() && e.points.isNotEmpty()) {

                        val attrs = buildV8Attributes(e, modelName)

                        attrs["Nội dung"] = txt

                        attrs["Tên"] = txt

                        attrs["Nhãn"] = txt

                        out.add(

                            RawDgnFeature(

                                id = "dgnv8_txt_${layerId}_${nextSeq()}",

                                shapeType = GisShapeType.POINT,

                                rawPoints = listOf(e.points.first()),

                                attributes = attrs

                            )

                        )

                    }

                }

                "SHAPE", "ELLIPSE" -> {

                    if (e.points.size >= 3) {

                        out.add(

                            RawDgnFeature(

                                id = "dgnv8_poly_${layerId}_${nextSeq()}",

                                shapeType = GisShapeType.POLYGON,

                                rawPoints = dedupConsecutivePoints(e.points),

                                attributes = buildV8Attributes(e, modelName)

                            )

                        )

                    } else if (e.points.size == 2) {

                        out.add(

                            RawDgnFeature(

                                id = "dgnv8_line_${layerId}_${nextSeq()}",

                                shapeType = GisShapeType.LINE,

                                rawPoints = dedupConsecutivePoints(e.points),

                                attributes = buildV8Attributes(e, modelName)

                            )

                        )

                    }

                }

                "LINE", "LINE_STRING", "CURVE", "ARC", "BSPLINE_POLE", "BSPLINE_CURVE" -> {

                    if (e.points.size >= 2) {

                        out.add(

                            RawDgnFeature(

                                id = "dgnv8_line_${layerId}_${nextSeq()}",

                                shapeType = GisShapeType.LINE,

                                rawPoints = dedupConsecutivePoints(e.points),

                                attributes = buildV8Attributes(e, modelName)

                            )

                        )

                    } else if (e.points.size == 1) {

                        out.add(

                            RawDgnFeature(

                                id = "dgnv8_pt_${layerId}_${nextSeq()}",

                                shapeType = GisShapeType.POINT,

                                rawPoints = e.points,

                                attributes = buildV8Attributes(e, modelName)

                            )

                        )

                    }

                }

                "POINT_STRING" -> {

                    for (pt in e.points) {

                        out.add(

                            RawDgnFeature(

                                id = "dgnv8_pts_${layerId}_${nextSeq()}",

                                shapeType = GisShapeType.POINT,

                                rawPoints = listOf(pt),

                                attributes = buildV8Attributes(e, modelName)

                            )

                        )

                    }

                }

                "CELL", "SHARED_CELL_INSTANCE" -> {

                    val hasChildren = !childrenByParent[e.objectIndex].isNullOrEmpty()

                    if (!hasChildren && e.points.isNotEmpty() && !e.cellName.isNullOrBlank()) {

                        val attrs = buildV8Attributes(e, modelName)

                        attrs["Cell"] = e.cellName

                        attrs["Tên"] = e.cellName

                        out.add(

                            RawDgnFeature(

                                id = "dgnv8_cell_${layerId}_${nextSeq()}",

                                shapeType = GisShapeType.POINT,

                                rawPoints = listOf(e.points.first()),

                                attributes = attrs

                            )

                        )

                    }

                }

                else -> {

                    val txt = e.text?.trim()

                    if (!txt.isNullOrEmpty() && e.points.isNotEmpty()) {

                        val attrs = buildV8Attributes(e, modelName)

                        attrs["Nội dung"] = txt

                        attrs["Tên"] = txt

                        attrs["Nhãn"] = txt

                        out.add(

                            RawDgnFeature(

                                id = "dgnv8_txt_${layerId}_${nextSeq()}",

                                shapeType = GisShapeType.POINT,

                                rawPoints = listOf(e.points.first()),

                                attributes = attrs

                            )

                        )

                    } else if (e.points.size >= 2) {

                        val closed = e.points.size >= 4 &&

                            abs(e.points.first().first - e.points.last().first) < 1e-2 &&

                            abs(e.points.first().second - e.points.last().second) < 1e-2

                        out.add(

                            RawDgnFeature(

                                id = "dgnv8_geom_${layerId}_${nextSeq()}",

                                shapeType = if (closed) GisShapeType.POLYGON else GisShapeType.LINE,

                                rawPoints = dedupConsecutivePoints(e.points),

                                attributes = buildV8Attributes(e, modelName)

                            )

                        )

                    }

                }

            }

        }

    }



    private fun collectDescendantPoints(

        elem: V8ParsedElement,

        childrenByParent: Map<Int, List<V8ParsedElement>>,

        consumed: MutableSet<Int>,

        outPts: MutableList<Pair<Double, Double>>

    ) {

        if (elem.objectIndex >= 0) consumed.add(elem.objectIndex)

        if (elem.points.isNotEmpty()) {

            // Nếu đoạn con bị ngược chiều với điểm cuối hiện tại thì đảo chiều đoạn con để đường bao liền mạch

            val pts = elem.points

            if (outPts.isNotEmpty() && pts.size >= 2) {

                val last = outPts.last()

                val dStart = hypot2(last.first - pts.first().first, last.second - pts.first().second)

                val dEnd = hypot2(last.first - pts.last().first, last.second - pts.last().second)

                if (dEnd < dStart && dEnd < 100.0) {

                    outPts.addAll(pts.asReversed())

                } else {

                    outPts.addAll(pts)

                }

            } else {

                outPts.addAll(pts)

            }

        }

        val sub = childrenByParent[elem.objectIndex].orEmpty()

        for (c in sub) {

            collectDescendantPoints(c, childrenByParent, consumed, outPts)

        }

    }



    private fun buildV8Attributes(e: V8ParsedElement, modelName: String): MutableMap<String, String> {

        val attrs = LinkedHashMap<String, String>()

        attrs["Level"] = e.level.toString()

        attrs["Layer"] = "Level ${e.level}"

        attrs["Loại"] = e.kind

        if (modelName != "Default") attrs["Model"] = modelName

        if (e.colorIndex != null) attrs["ColorIndex"] = e.colorIndex.toString()

        if (e.lineWeight != null) attrs["LineWeight"] = e.lineWeight.toString()

        if (e.lineStyle != null) attrs["LineStyle"] = e.lineStyle.toString()

        if (!e.cellName.isNullOrBlank()) attrs["Cell"] = e.cellName

        if (e.linkagesText.isNotEmpty()) {

            attrs["Linkage"] = e.linkagesText.joinToString("; ")

        }

        return attrs

    }



    private fun extractV8Vertices(geom: JSONObject, uorPerMaster: Double, out: MutableList<Pair<Double, Double>>) {

        val vNode = geom.opt("vertices") ?: return

        when (vNode) {

            is JSONArray -> {

                for (i in 0 until vNode.length()) {

                    val pt = extractV8Point(vNode.opt(i), uorPerMaster)

                    if (pt != null) out.add(pt)

                }

            }

            is JSONObject -> {

                val masterArr = vNode.optJSONArray("master")

                val uorArr = vNode.optJSONArray("uor")

                if (masterArr != null && masterArr.length() > 0) {

                    for (i in 0 until masterArr.length()) {

                        val pt = extractV8Point(masterArr.opt(i), 1.0)

                        if (pt != null) out.add(pt)

                    }

                } else if (uorArr != null && uorArr.length() > 0) {

                    for (i in 0 until uorArr.length()) {

                        val pt = extractV8Point(uorArr.opt(i), uorPerMaster)

                        if (pt != null) out.add(pt)

                    }

                }

            }

        }

    }



    private fun extractV8Point(node: Any?, uorPerMaster: Double): Pair<Double, Double>? {

        if (node == null) return null

        when (node) {

            is JSONArray -> {

                if (node.length() >= 2) {

                    val x = node.optDouble(0, Double.NaN)

                    val y = node.optDouble(1, Double.NaN)

                    if (!x.isNaN() && !y.isNaN() && !x.isInfinite() && !y.isInfinite()) {

                        return Pair(x, y)

                    }

                }

            }

            is JSONObject -> {

                val master = node.optJSONArray("master")

                if (master != null && master.length() >= 2) {

                    val x = master.optDouble(0, Double.NaN)

                    val y = master.optDouble(1, Double.NaN)

                    if (!x.isNaN() && !y.isNaN() && !x.isInfinite() && !y.isInfinite()) {

                        return Pair(x, y)

                    }

                }

                val uor = node.optJSONArray("uor")

                if (uor != null && uor.length() >= 2) {

                    val x = uor.optDouble(0, Double.NaN)

                    val y = uor.optDouble(1, Double.NaN)

                    if (!x.isNaN() && !y.isNaN() && !x.isInfinite() && !y.isInfinite()) {

                        val scale = if (uorPerMaster > 0.0) uorPerMaster else 1000.0

                        return Pair(x / scale, y / scale)

                    }

                }

                if (node.has("x") && node.has("y")) {

                    val x = node.optDouble("x", Double.NaN)

                    val y = node.optDouble("y", Double.NaN)

                    if (!x.isNaN() && !y.isNaN()) return Pair(x, y)

                }

            }

        }

        return null

    }



    private fun extractV8RangeCenter(common: JSONObject?, uorPerMaster: Double): Pair<Double, Double>? {

        if (common == null) return null

        val rm = common.optJSONObject("range_master")

        if (rm != null) {

            val low = rm.optJSONArray("low")

            val high = rm.optJSONArray("high")

            if (low != null && high != null && low.length() >= 2 && high.length() >= 2) {

                val lx = low.optDouble(0, Double.NaN)

                val ly = low.optDouble(1, Double.NaN)

                val hx = high.optDouble(0, Double.NaN)

                val hy = high.optDouble(1, Double.NaN)

                if (!lx.isNaN() && !ly.isNaN() && !hx.isNaN() && !hy.isNaN()) {

                    return Pair((lx + hx) / 2.0, (ly + hy) / 2.0)

                }

            }

        }

        val ru = common.optJSONObject("range_uor")

        if (ru != null) {

            val low = ru.optJSONArray("low")

            val high = ru.optJSONArray("high")

            if (low != null && high != null && low.length() >= 2 && high.length() >= 2) {

                val scale = if (uorPerMaster > 0.0) uorPerMaster else 1000.0

                val lx = low.optDouble(0, Double.NaN) / scale

                val ly = low.optDouble(1, Double.NaN) / scale

                val hx = high.optDouble(0, Double.NaN) / scale

                val hy = high.optDouble(1, Double.NaN) / scale

                if (!lx.isNaN() && !ly.isNaN() && !hx.isNaN() && !hy.isNaN()) {

                    return Pair((lx + hx) / 2.0, (ly + hy) / 2.0)

                }

            }

        }

        return null

    }



    private fun extractV8Rotation(geom: JSONObject): Double {

        val direct = geom.optDouble("rotation_radians", Double.NaN)

        if (!direct.isNaN() && !direct.isInfinite()) return direct

        val orient = geom.optJSONObject("orientation")

        if (orient != null) {

            val r = orient.optDouble("rotation_radians", Double.NaN)

            if (!r.isNaN() && !r.isInfinite()) return r

        }

        return 0.0

    }



    private fun optPositiveDouble(obj: JSONObject, key: String): Double? {

        val v = obj.optDouble(key, Double.NaN)

        return if (!v.isNaN() && !v.isInfinite() && v > 0.0) v else null

    }



    private fun decodeV8Text(rawText: String, encoding: String, textBytesB64: String): String {

        if (textBytesB64.isNotBlank()) {

            try {

                val rawBytes = Base64.decode(textBytesB64, Base64.DEFAULT)

                if (rawBytes.isNotEmpty()) {

                    if (encoding.equals("utf-16le", ignoreCase = true) && rawBytes.size >= 2) {

                        val utf16 = String(rawBytes, Charsets.UTF_16LE).trim { it <= ' ' || it == '\u0000' }

                        if (utf16.isNotEmpty()) {

                            return MapInfoEncodingConverter.stripMTextFormatting(

                                MapInfoEncodingConverter.decode(utf16)

                            ).trim()

                        }

                    } else {

                        val smart = MapInfoEncodingConverter.decodeBytes(rawBytes)

                        if (smart.isNotBlank()) {

                            return MapInfoEncodingConverter.stripMTextFormatting(smart).trim()

                        }

                    }

                }

            } catch (_: Throwable) {}

        }

        val decoded = MapInfoEncodingConverter.decode(rawText)

        return MapInfoEncodingConverter.stripMTextFormatting(decoded).trim()

    }



    /**

     * Fallback đọc DGN V8 qua POIFSFileSystem (giải nén các stream zlib trong thư mục `Dgn~Mf` / `Dgn-Md`)

     * phòng trường hợp thiết bị không nạp được JNI hoặc container có cấu trúc đặc thù.

     */

    private fun tryParseDgnV8WithPoifs(file: File, layerId: Long): List<RawDgnFeature> {
        val headerStreams = ArrayList<ByteArray>()
        val levelStreams = ArrayList<ByteArray>()
        val graphicStreams = ArrayList<ByteArray>()

        try {
            POIFSFileSystem(file, true).use { fs ->
                collectV8PoifsStreams(fs.root, "", headerStreams, levelStreams, graphicStreams)
                Log.i(TAG, "POIFS collected: ${headerStreams.size} header, ${levelStreams.size} level, ${graphicStreams.size} graphic streams")
            }
        } catch (t: Throwable) {
            Log.w(TAG, "POIFS DGN V8 open failed, switching to pure-Kotlin CFBF reader: ${t.message}", t)
            headerStreams.clear()
            levelStreams.clear()
            graphicStreams.clear()
        }

        if (graphicStreams.isEmpty()) {
            collectV8CfbfStreamsFallback(file, headerStreams, levelStreams, graphicStreams)
            Log.i(TAG, "Pure-Kotlin CFBF fallback collected: ${headerStreams.size} header, ${levelStreams.size} level, ${graphicStreams.size} graphic streams")
        }

        if (graphicStreams.isEmpty()) return emptyList()
        return parseDgnV8FromCollectedStreams(layerId, headerStreams, levelStreams, graphicStreams)
    }

    /**
     * Đọc trực tiếp cấu trúc OLE2/CFBF của file DGN V8 không phụ thuộc Apache POI/Log4j
     * để làm dự phòng an toàn tuyệt đối khi R8/POI gặp sự cố trên bản Release.
     */
    internal fun collectV8CfbfStreamsFallback(
        file: File,
        headerOut: MutableList<ByteArray>,
        levelOut: MutableList<ByteArray>,
        graphicOut: MutableList<ByteArray>
    ) {
        try {
            if (!file.exists() || file.length() < 512L) return
            java.io.RandomAccessFile(file, "r").use { raf ->
                val fileLen = raf.length()
                val header = ByteArray(512)
                raf.readFully(header)
                for (i in 0 until 8) {
                    if (header[i] != OLE2_MAGIC[i]) return
                }
                val hBuf = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
                val sectorShift = hBuf.getShort(30).toInt() and 0xFFFF
                if (sectorShift !in 7..16) return
                val sectorSize = 1 shl sectorShift
                val miniShiftRaw = hBuf.getShort(32).toInt() and 0xFFFF
                val miniSectorSize = if (miniShiftRaw in 4..10) (1 shl miniShiftRaw) else 64
                val firstDirSector = hBuf.getInt(48).toLong() and 0xFFFFFFFFL
                val miniCutoff = (hBuf.getInt(56).toLong() and 0xFFFFFFFFL).let { if (it in 512L..65536L) it else 4096L }
                val firstMiniFatSector = hBuf.getInt(60).toLong() and 0xFFFFFFFFL
                val numMiniFatSectors = hBuf.getInt(64).toLong() and 0xFFFFFFFFL
                val firstDifatSector = hBuf.getInt(68).toLong() and 0xFFFFFFFFL
                val numDifatSectors = hBuf.getInt(72).toLong() and 0xFFFFFFFFL

                val fatSectors = ArrayList<Long>()
                for (i in 0 until 109) {
                    val s = hBuf.getInt(76 + i * 4).toLong() and 0xFFFFFFFFL
                    if (s in 0L until 0xFFFFFFFAL) fatSectors.add(s)
                }

                var difat = firstDifatSector
                var difatGuard = 0L
                val sectorTmp = ByteArray(sectorSize)
                while (difat in 0L until 0xFFFFFFFAL && difatGuard < numDifatSectors && difatGuard < 10000L) {
                    val off = (difat + 1L) * sectorSize
                    if (off < 0L || off + sectorSize > fileLen) break
                    raf.seek(off)
                    raf.readFully(sectorTmp)
                    val dBuf = ByteBuffer.wrap(sectorTmp).order(ByteOrder.LITTLE_ENDIAN)
                    val entriesPerDifat = (sectorSize / 4) - 1
                    for (i in 0 until entriesPerDifat) {
                        val s = dBuf.getInt(i * 4).toLong() and 0xFFFFFFFFL
                        if (s in 0L until 0xFFFFFFFAL) fatSectors.add(s)
                    }
                    difat = dBuf.getInt(entriesPerDifat * 4).toLong() and 0xFFFFFFFFL
                    difatGuard++
                }

                val entriesPerFat = sectorSize / 4
                val fat = LongArray(fatSectors.size * entriesPerFat)
                var fatIdx = 0
                for (fs in fatSectors) {
                    val off = (fs + 1L) * sectorSize
                    if (off < 0L || off + sectorSize > fileLen) break
                    raf.seek(off)
                    raf.readFully(sectorTmp)
                    val fBuf = ByteBuffer.wrap(sectorTmp).order(ByteOrder.LITTLE_ENDIAN)
                    for (i in 0 until entriesPerFat) {
                        fat[fatIdx++] = fBuf.getInt(i * 4).toLong() and 0xFFFFFFFFL
                    }
                }

                fun readChain(startSector: Long, maxBytes: Long): ByteArray {
                    if (startSector !in 0L until fatIdx.toLong()) return ByteArray(0)
                    val bos = ByteArrayOutputStream(
                        if (maxBytes in 1L..16_777_216L) maxBytes.toInt() else 32768
                    )
                    var cur = startSector
                    var guard = 0
                    while (cur in 0L until fatIdx.toLong() && guard < 1_000_000) {
                        val off = (cur + 1L) * sectorSize
                        if (off < 0L || off + sectorSize > fileLen) break
                        raf.seek(off)
                        val remaining = if (maxBytes > 0L) (maxBytes - bos.size()).coerceAtMost(sectorSize.toLong()).toInt() else sectorSize
                        if (remaining <= 0) break
                        raf.readFully(sectorTmp, 0, remaining)
                        bos.write(sectorTmp, 0, remaining)
                        if (maxBytes > 0L && bos.size().toLong() >= maxBytes) break
                        cur = fat[cur.toInt()]
                        guard++
                    }
                    return bos.toByteArray()
                }

                val dirBytes = readChain(firstDirSector, 32L * 1024L * 1024L)
                if (dirBytes.size < 128) return

                data class CfbfDirNode(
                    val name: String,
                    val type: Int,
                    val leftId: Int,
                    val rightId: Int,
                    val childId: Int,
                    val startSector: Long,
                    val size: Long
                )

                val nodes = ArrayList<CfbfDirNode>(dirBytes.size / 128)
                val dirBuf = ByteBuffer.wrap(dirBytes).order(ByteOrder.LITTLE_ENDIAN)
                var pos = 0
                while (pos + 128 <= dirBytes.size) {
                    val nameBytesLen = dirBuf.getShort(pos + 64).toInt() and 0xFFFF
                    val type = dirBytes[pos + 66].toInt() and 0xFF
                    val leftId = dirBuf.getInt(pos + 68)
                    val rightId = dirBuf.getInt(pos + 72)
                    val childId = dirBuf.getInt(pos + 76)
                    val startSec = dirBuf.getInt(pos + 116).toLong() and 0xFFFFFFFFL
                    var streamSize = dirBuf.getLong(pos + 120)
                    if (sectorSize == 512) streamSize = streamSize and 0xFFFFFFFFL
                    val charCount = (nameBytesLen / 2).coerceIn(0, 32)
                    val sb = StringBuilder(charCount)
                    for (cIdx in 0 until charCount) {
                        val ch = dirBuf.getShort(pos + cIdx * 2).toInt() and 0xFFFF
                        if (ch == 0) break
                        sb.append(ch.toChar())
                    }
                    nodes.add(CfbfDirNode(sb.toString(), type, leftId, rightId, childId, startSec, streamSize))
                    pos += 128
                }
                if (nodes.isEmpty()) return

                val root = nodes[0]
                val miniStream = if (root.type == 5 && root.startSector in 0L until fatIdx.toLong() && root.size > 0L) {
                    readChain(root.startSector, root.size.coerceAtMost(64L * 1024L * 1024L))
                } else ByteArray(0)

                val miniFat = if (numMiniFatSectors > 0L && firstMiniFatSector in 0L until fatIdx.toLong() && miniStream.isNotEmpty()) {
                    val mfRaw = readChain(firstMiniFatSector, numMiniFatSectors * sectorSize.toLong())
                    val mfBuf = ByteBuffer.wrap(mfRaw).order(ByteOrder.LITTLE_ENDIAN)
                    LongArray(mfRaw.size / 4) { idx -> mfBuf.getInt(idx * 4).toLong() and 0xFFFFFFFFL }
                } else LongArray(0)

                fun readMiniChain(startMiniSec: Long, size: Long): ByteArray {
                    if (size <= 0L || miniStream.isEmpty()) return ByteArray(0)
                    val targetSize = size.coerceAtMost(64L * 1024L * 1024L).toInt()
                    val bos = ByteArrayOutputStream(targetSize)
                    var cur = startMiniSec
                    var guard = 0
                    while (cur in 0L until miniFat.size.toLong() && bos.size() < targetSize && guard < 500_000) {
                        val mOff = (cur * miniSectorSize).toInt()
                        if (mOff < 0 || mOff >= miniStream.size) break
                        val avail = (miniStream.size - mOff).coerceAtMost(miniSectorSize)
                        val toCopy = (targetSize - bos.size()).coerceAtMost(avail)
                        if (toCopy <= 0) break
                        bos.write(miniStream, mOff, toCopy)
                        cur = miniFat[cur.toInt()]
                        guard++
                    }
                    return bos.toByteArray()
                }

                val visitedNodes = HashSet<Int>()
                fun walkDirectoryTree(nodeIdx: Int, parentPath: String) {
                    if (nodeIdx < 0 || nodeIdx >= nodes.size || !visitedNodes.add(nodeIdx)) return
                    val node = nodes[nodeIdx]
                    if (node.leftId >= 0) walkDirectoryTree(node.leftId, parentPath)

                    when (node.type) {
                        1 -> {
                            val subPath = if (parentPath.isEmpty()) node.name else "$parentPath/${node.name}"
                            if (node.childId >= 0) walkDirectoryTree(node.childId, subPath)
                        }
                        2 -> {
                            if (node.size in 1L..(64L * 1024L * 1024L)) {
                                val bytes = if (node.size < miniCutoff && miniStream.isNotEmpty()) {
                                    readMiniChain(node.startSector, node.size)
                                } else {
                                    readChain(node.startSector, node.size)
                                }
                                if (bytes.isNotEmpty()) {
                                    val fullPath = "$parentPath/${node.name}".lowercase()
                                    when {
                                        fullPath.contains("~mh") || fullPath.contains("dgn~h") -> headerOut.add(bytes)
                                        fullPath.contains("^nm") || fullPath.contains("dgn^nm") -> levelOut.add(bytes)
                                        fullPath.contains("^g") || fullPath.contains("graphic") ||
                                            fullPath.contains("element") || node.name.startsWith("$") -> graphicOut.add(bytes)
                                        bytes.size >= 16 && bytes[4].toInt() in 2..127 -> graphicOut.add(bytes)
                                    }
                                }
                            }
                        }
                    }

                    if (node.rightId >= 0) walkDirectoryTree(node.rightId, parentPath)
                }

                val rootPath = root.name.ifBlank { "Root Entry" }
                if (root.childId >= 0) {
                    walkDirectoryTree(root.childId, rootPath)
                }
            }
        } catch (t: Throwable) {
            Log.w(TAG, "collectV8CfbfStreamsFallback notice: ${t.message}", t)
        }
    }

    internal fun parseDgnV8FromCollectedStreams(
        layerId: Long,
        headerStreams: List<ByteArray>,
        levelStreams: List<ByteArray>,
        graphicStreams: List<ByteArray>
    ): List<RawDgnFeature> {
        val list = ArrayList<RawDgnFeature>()
        try {
            var uorPerMaster = 1000.0
            var originX = -500_000_000.0
            var originY = -1_000_000_000.0

            // 1. Phân tích Model Header để lấy uorPerMaster, originX, originY
            for (hRaw in headerStreams) {
                val decList = inflateAllZlibChunks(hRaw)
                for (dec in decList) {
                    if (dec.size >= 0x1088) {
                        val buf = ByteBuffer.wrap(dec).order(ByteOrder.LITTLE_ENDIAN)
                        val upm = buf.getDouble(0x1064)
                        val ox = buf.getDouble(0x1074)
                        val oy = buf.getDouble(0x107C)
                        if (!upm.isNaN() && !upm.isInfinite() && upm > 0.0) {
                            uorPerMaster = upm
                        }
                        if (!ox.isNaN() && !ox.isInfinite()) originX = ox
                        if (!oy.isNaN() && !oy.isInfinite()) originY = oy
                        Log.i(TAG, "DGN V8 Model Header: uorPerMaster=$uorPerMaster, origin=($originX, $originY)")
                        break
                    }
                }
            }

            // 2. Phân tích bảng tên Level
            val levelNames = HashMap<Int, String>()
            for (lRaw in levelStreams) {
                val decList = inflateAllZlibChunks(lRaw)
                for (dec in decList) {
                    extractV8LevelNames(dec, levelNames)
                }
            }
            Log.i(TAG, "DGN V8 parsed ${levelNames.size} level names from streams")

            var featSeq = 0
            val nextSeq = { ++featSeq }

            // 3. Phân tích toàn bộ các stream đồ họa (Dgn^G/$1..$5)
            for (gRaw in graphicStreams) {
                val decList = inflateAllZlibChunks(gRaw)
                for (dec in decList) {
                    parseV8GraphicElementsFromBuffer(
                        dec,
                        layerId,
                        uorPerMaster,
                        originX,
                        originY,
                        levelNames,
                        list,
                        nextSeq
                    )
                }
            }
        } catch (t: Throwable) {
            Log.w(TAG, "DGN V8 stream decode notice: ${t.message}", t)
        }
        return list
    }



    private fun collectV8PoifsStreams(

        dir: DirectoryNode,

        parentPath: String,

        headerOut: MutableList<ByteArray>,

        levelOut: MutableList<ByteArray>,

        graphicOut: MutableList<ByteArray>

    ) {

        val currentPath = if (parentPath.isEmpty()) dir.name else "$parentPath/${dir.name}"

        for (entry in dir.entries) {

            when (entry) {

                is DirectoryNode -> collectV8PoifsStreams(entry, currentPath, headerOut, levelOut, graphicOut)

                is DocumentNode -> {

                    val name = entry.name

                    val fullPath = "$currentPath/$name".lowercase()

                    try {

                        DocumentInputStream(entry).use { dis ->

                            val b = ByteArray(entry.size)

                            dis.readFully(b)

                            when {

                                fullPath.contains("~mh") || fullPath.contains("dgn~h") -> headerOut.add(b)

                                fullPath.contains("^nm") || fullPath.contains("dgn^nm") -> levelOut.add(b)

                                fullPath.contains("^g") || fullPath.contains("graphic") ||

                                    fullPath.contains("element") || name.startsWith("$") -> graphicOut.add(b)

                                else -> {

                                    // Kiểm tra xem luồng có chứa header đồ họa zlib không

                                    if (b.size >= 16 && b[4].toInt() in 2..127) {

                                        graphicOut.add(b)

                                    }

                                }

                            }

                        }

                    } catch (_: Throwable) {}

                }

            }

        }

    }



    private fun inflateAllZlibChunks(data: ByteArray): List<ByteArray> {

        val result = ArrayList<ByteArray>()

        if (data.size < 6) return result

        val inflater = Inflater()

        try {

            var i = 0

            while (i < data.size - 6) {

                val b0 = data[i].toInt() and 0xFF

                val b1 = data[i + 1].toInt() and 0xFF

                if (b0 == 0x78 && (b1 == 0x9C || b1 == 0x01 || b1 == 0xDA || b1 == 0x5E) && ((b0 * 256 + b1) % 31 == 0)) {

                    try {

                        inflater.reset()

                        inflater.setInput(data, i, data.size - i)

                        val bos = ByteArrayOutputStream(32768)

                        val tmp = ByteArray(8192)

                        while (!inflater.finished() && !inflater.needsInput()) {

                            val n = inflater.inflate(tmp)

                            if (n <= 0) break

                            bos.write(tmp, 0, n)

                            if (bos.size() > 16 * 1024 * 1024) break

                        }

                        val out = bos.toByteArray()

                        if (out.size >= 16) {

                            result.add(out)

                            val consumed = inflater.bytesRead.toInt()

                            if (consumed > 2) {

                                i += consumed

                                continue

                            }

                        }

                    } catch (_: Throwable) {}

                }

                i++

            }

        } finally {

            inflater.end()

        }

        return result

    }



    private fun extractV8LevelNames(bytes: ByteArray, out: MutableMap<Int, String>) {

        if (bytes.size < 64) return

        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)

        var off = 0

        var autoLid = 1

        while (off + 16 <= bytes.size) {

            val w = buf.getInt(off + 8)

            val sz = (w * 2) + 4

            if (sz < 16 || off + sz > bytes.size) break

            val typ = buf.get(off + 4).toInt() and 0x7F

            if (typ == 95 && sz >= 0x70) {

                // Đọc tên Unicode UTF-16LE tại offset 0x64

                val nameEnd = minOf(off + sz, off + 0x64 + 128)

                val rawName = ByteArray(nameEnd - (off + 0x64))

                System.arraycopy(bytes, off + 0x64, rawName, 0, rawName.size)

                val decodedName = String(rawName, Charsets.UTF_16LE).split('\u0000')[0].trim()

                if (decodedName.isNotEmpty()) {

                    val lid = if (sz >= 0x3C) buf.getInt(off + 0x38) else 0

                    val effectiveLid = if (lid > 0) lid else autoLid++

                    out[effectiveLid] = decodedName

                }

            }

            off += sz

        }

    }



    private fun parseV8GraphicElementsFromBuffer(

        bytes: ByteArray,

        layerId: Long,

        uorPerMaster: Double,

        originX: Double,

        originY: Double,

        levelNames: Map<Int, String>,

        out: MutableList<RawDgnFeature>,

        nextSeq: () -> Int

    ) {

        if (bytes.size < 16) return

        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)

        var off = 0



        while (off + 16 <= bytes.size) {

            val w = buf.getInt(off + 8)

            val sz = (w * 2) + 4

            if (sz < 16 || off + sz > bytes.size) break



            val typ = buf.get(off + 4).toInt() and 0x7F

            val level = if (sz >= 0x3C) buf.getInt(off + 0x38) else 0

            val levelName = levelNames[level] ?: "Level $level"



            when (typ) {

                17 -> { // Text (loại 17): Điểm chứa nhãn ký tự tọa độ

                    if (sz >= 0xAE) {

                        val ox = buf.getDouble(off + 0x9C)

                        val oy = buf.getDouble(off + 0xA4)

                        val mx = (ox - originX) / uorPerMaster

                        val my = (oy - originY) / uorPerMaster



                        val ln = buf.getShort(off + 0x72).toInt() and 0xFFFF

                        if (ln in 1..(sz - 0xAE)) {

                            val rawText = ByteArray(ln)

                            System.arraycopy(bytes, off + 0xAE, rawText, 0, ln)

                            val txt = decodeV8RawTextBytes(rawText)

                            if (txt.isNotBlank()) {

                                out.add(

                                    RawDgnFeature(

                                        id = "dgnv8_txt_${layerId}_${nextSeq()}",

                                        shapeType = GisShapeType.POINT,

                                        rawPoints = listOf(Pair(mx, my)),

                                        attributes = linkedMapOf(

                                            "Nội dung" to txt,

                                            "Tên" to txt,

                                            "Nhãn" to txt,

                                            "Level" to level.toString(),

                                            "Layer" to levelName,

                                            "Loại" to "TEXT"

                                        )

                                    )

                                )

                            }

                        }

                    }

                }



                3, 4, 6 -> { // Line (3), LineString (4), Shape (6)

                    var nPts = 0

                    var startOff = off + 0x74

                    if (sz >= 0x70) {

                        val c1 = buf.getInt(off + 0x6C)

                        if (c1 in 2..50000 && 0x74 + c1 * 16 <= sz) {

                            nPts = c1

                            startOff = off + 0x74

                        } else if (sz >= 0x74) {

                            val c2 = buf.getInt(off + 0x70)

                            if (c2 in 2..50000 && 0x78 + c2 * 16 <= sz) {

                                nPts = c2

                                startOff = off + 0x78

                            }

                        }

                    }

                    if (nPts < 2 && typ == 3 && sz >= 0x74 + 32) {

                        nPts = 2

                        startOff = off + 0x74

                    }

                    if (nPts >= 2) {

                        val pts = ArrayList<Pair<Double, Double>>(nPts)

                        for (i in 0 until nPts) {

                            val vx = buf.getDouble(startOff + i * 16)

                            val vy = buf.getDouble(startOff + i * 16 + 8)

                            pts.add(Pair((vx - originX) / uorPerMaster, (vy - originY) / uorPerMaster))

                        }

                        val isPoly = typ == 6

                        out.add(

                            RawDgnFeature(

                                id = "dgnv8_${if (isPoly) "poly" else "line"}_${layerId}_${nextSeq()}",

                                shapeType = if (isPoly) GisShapeType.POLYGON else GisShapeType.LINE,

                                rawPoints = dedupConsecutivePoints(pts),

                                attributes = linkedMapOf(

                                    "Level" to level.toString(),

                                    "Layer" to levelName,

                                    "Loại" to if (isPoly) "SHAPE" else if (typ == 3) "LINE" else "LINE_STRING"

                                )

                            )

                        )

                    }

                }



                15 -> { // Ellipse (15): Tròn hoặc elip ký hiệu

                    if (sz >= 0x98) {

                        val rx = abs(buf.getDouble(off + 0x70)) / uorPerMaster

                        val ry = abs(buf.getDouble(off + 0x78)) / uorPerMaster

                        val cx = (buf.getDouble(off + 0x88) - originX) / uorPerMaster

                        val cy = (buf.getDouble(off + 0x90) - originY) / uorPerMaster

                        if (rx in 0.01..200_000.0 && ry in 0.01..200_000.0) {

                            val pts = sampleEllipticalArc(cx, cy, rx, ry, 0.0, 0.0, 2.0 * PI, 24)

                            out.add(

                                RawDgnFeature(

                                    id = "dgnv8_ellipse_${layerId}_${nextSeq()}",

                                    shapeType = GisShapeType.LINE,

                                    rawPoints = pts,

                                    attributes = linkedMapOf(

                                        "Level" to level.toString(),

                                        "Layer" to levelName,

                                        "Loại" to "ELLIPSE"

                                    )

                                )

                            )

                        }

                    }

                }



                16 -> { // Arc (16): Cung cong

                    if (sz >= 0x98) {

                        val rx = abs(buf.getDouble(off + 0x70)) / uorPerMaster

                        val ry = abs(buf.getDouble(off + 0x78)) / uorPerMaster

                        val cx = (buf.getDouble(off + 0x88) - originX) / uorPerMaster

                        val cy = (buf.getDouble(off + 0x90) - originY) / uorPerMaster

                        if (rx in 0.01..200_000.0 && ry in 0.01..200_000.0) {

                            val pts = sampleEllipticalArc(cx, cy, rx, ry, 0.0, 0.0, PI, 16)

                            out.add(

                                RawDgnFeature(

                                    id = "dgnv8_arc_${layerId}_${nextSeq()}",

                                    shapeType = GisShapeType.LINE,

                                    rawPoints = pts,

                                    attributes = linkedMapOf(

                                        "Level" to level.toString(),

                                        "Layer" to levelName,

                                        "Loại" to "ARC"

                                    )

                                )

                            )

                        }

                    }

                }

            }



            off += sz

        }

    }



    private fun decodeV8RawTextBytes(raw: ByteArray): String {

        if (raw.isEmpty()) return ""

        return try {

            if (raw.size >= 4 && raw[0] == 0xFF.toByte() && raw[1] == 0xFE.toByte() && raw[2] == 0x01.toByte() && raw[3] == 0x00.toByte()) {

                String(raw, 4, raw.size - 4, Charsets.ISO_8859_1).replace("\u0000", "").trim()

            } else if (raw.size >= 2 && raw[0] == 0xFF.toByte() && raw[1] == 0xFE.toByte()) {

                String(raw, 2, raw.size - 2, Charsets.UTF_16LE).replace("\u0000", "").trim()

            } else {

                MapInfoEncodingConverter.decodeBytes(raw).replace("\u0000", "").trim()

            }

        } catch (_: Throwable) {

            String(raw).replace("\u0000", "").trim()

        }

    }



    // =========================================================================================

    // 2. DGN V7 PARSER (ISFF 2D/3D chuẩn Middle-Endian Int32 & VAX D-Float)

    // =========================================================================================



    private data class V7ComplexElement(

        val elemType: Int,

        val level: Int,

        val attributes: MutableMap<String, String>,

        val points: MutableList<Pair<Double, Double>> = ArrayList()

    )



    private fun isPlausibleVn2000(x: Double, y: Double): Boolean {

        val ax = abs(x)

        val ay = abs(y)

        return (ax in 80_000.0..950_000.0 && ay in 700_000.0..2_800_000.0) ||

               (ay in 80_000.0..950_000.0 && ax in 700_000.0..2_800_000.0)

    }



    private fun parseDgnV7Raw(file: File, layerId: Long): List<RawDgnFeature> {

        val bytes = file.readBytes()

        if (bytes.size < 4) return emptyList()

        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)



        var is3D = false

        var uorPerMaster = 1000.0

        var originX = 0.0

        var originY = 0.0



        val rawOut = ArrayList<RawDgnFeature>()

        var featureSeq = 0



        // 1. Quét trước TCB (Type 9) để lấy tỷ lệ UOR/Master, cờ 3D và Global Origin theo chuẩn MicroStation ISFF

        var cur = 0

        while (cur + 4 <= bytes.size) {

            val b0 = bytes[cur].toInt() and 0xFF

            val b1 = bytes[cur + 1].toInt() and 0xFF

            if (b0 == 0xFF && b1 == 0xFF) break

            val elemType = b1 and 0x7F

            val wordsToFollow = buf.getShort(cur + 2).toInt() and 0xFFFF

            val elemSize = (wordsToFollow + 2) * 2

            if (elemSize < 4 || cur + elemSize > bytes.size) {

                cur += 2

                continue

            }



            if (elemType == 9 && elemSize >= 1260) {

                // subunits_per_master (1112) & uor_per_subunit (1116)

                val uorPerSub = readDgnInt32(buf, cur + 1112).toDouble()

                val subPerMaster = readDgnInt32(buf, cur + 1116).toDouble()

                val candScale = uorPerSub * subPerMaster

                if (candScale in 1.0..1.0e10) {

                    uorPerMaster = candScale

                }

                // 3D Flag ở offset 1214 (bit 6: 0x40)

                is3D = (bytes[cur + 1214].toInt() and 0x40) != 0

                // Global origin ở offset 1240, 1248 (VAX double, đơn vị mét trong GDAL dgnread.cpp)

                val ox = readVaxDouble(buf, cur + 1240)

                val oy = readVaxDouble(buf, cur + 1248)

                if (!ox.isNaN() && !oy.isNaN() && abs(ox) < 1e12 && abs(oy) < 1e12) {

                    originX = ox

                    originY = oy

                }

                Log.i(TAG, "DGN V7 TCB found: is3D=$is3D, uorPerMaster=$uorPerMaster, origin=($originX, $originY)")

                break

            }

            cur += elemSize

        }



        // 2. Duyệt tuần tự tuyến tính toàn bộ file DGN (cur += elemSize không nhảy cóc)

        cur = 0

        var activeComplex: V7ComplexElement? = null



        fun flushActiveComplex() {

            val comp = activeComplex ?: return

            activeComplex = null

            val pts = comp.points

            if (pts.isEmpty()) return

            val shapeType = when {

                comp.elemType == 14 && pts.size >= 3 -> GisShapeType.POLYGON

                pts.size >= 2 -> GisShapeType.LINE

                else -> GisShapeType.POINT

            }

            rawOut.add(

                RawDgnFeature(

                    id = "dgnv7_${comp.elemType}_${layerId}_${++featureSeq}",

                    shapeType = shapeType,

                    rawPoints = dedupConsecutivePoints(pts),

                    attributes = comp.attributes

                )

            )

        }



        while (cur + 4 <= bytes.size) {

            val b0 = bytes[cur].toInt() and 0xFF

            val b1 = bytes[cur + 1].toInt() and 0xFF

            if (b0 == 0xFF && b1 == 0xFF) break // EOF marker



            val wordsToFollow = buf.getShort(cur + 2).toInt() and 0xFFFF

            val elemSize = (wordsToFollow + 2) * 2

            if (elemSize < 4 || cur + elemSize > bytes.size) {

                cur += 2

                continue

            }



            val isDeleted = (b1 and 0x80) != 0

            val isComplexComponent = (b0 and 0x80) != 0

            val level = b0 and 0x3F

            val elemType = b1 and 0x7F



            // Bỏ qua các bản ghi phi hình học hoặc đã xóa

            if (isDeleted || elemType in intArrayOf(0, 1, 5, 8, 9, 10, 20, 21, 22, 32, 33, 34, 37, 44, 48, 49, 50, 51, 56, 57, 60, 61, 66)) {

                cur += elemSize

                continue

            }



            val symbology = if (cur + 36 <= cur + elemSize) buf.getShort(cur + 34).toInt() and 0xFFFF else 0

            val colorIdx = (symbology shr 8) and 0xFF

            val weight = (symbology shr 3) and 0x1F

            val style = symbology and 0x07

            val msLink = extractMsLinkV7(buf, cur, elemSize)



            fun makeAttrs(typeName: String): MutableMap<String, String> {

                val m = LinkedHashMap<String, String>()

                m["Level"] = level.toString()

                m["Layer"] = "Level $level"

                m["Loại"] = typeName

                m["ColorIndex"] = colorIdx.toString()

                m["LineWeight"] = weight.toString()

                m["LineStyle"] = style.toString()

                if (msLink != null) m["MsLink"] = msLink.toString()

                return m

            }



            val coordStep = if (is3D) 12 else 8



            // Nếu phần tử hiện tại là thành phần con (complex component) và đang gom chuỗi phức

            val currentComp = activeComplex

            if (isComplexComponent && currentComp != null) {

                when (elemType) {

                    3 -> {

                        val dataOff = cur + 36

                        if (dataOff + coordStep * 2 <= cur + elemSize) {

                            val p1 = readV7Coord(buf, dataOff, uorPerMaster, originX, originY)

                            val p2 = readV7Coord(buf, dataOff + coordStep, uorPerMaster, originX, originY)

                            appendStitched(currentComp.points, listOf(p1, p2))

                        }

                    }

                    4, 6, 11, 27 -> {

                        if (cur + 38 <= cur + elemSize) {

                            val numVerts = buf.getShort(cur + 36).toInt() and 0xFFFF

                            val dataOff = cur + 38

                            val maxPossible = (elemSize - 38) / coordStep

                            val count = min(numVerts, maxPossible).coerceAtMost(10000)

                            if (count > 0) {

                                val pts = ArrayList<Pair<Double, Double>>(count)

                                for (v in 0 until count) {

                                    pts.add(readV7Coord(buf, dataOff + v * coordStep, uorPerMaster, originX, originY))

                                }

                                appendStitched(currentComp.points, pts)

                            }

                        }

                    }

                    15 -> {

                        val pts = parseV7Ellipse(buf, cur, elemSize, is3D, uorPerMaster, originX, originY)

                        if (pts.isNotEmpty()) appendStitched(currentComp.points, pts)

                    }

                    16 -> {

                        val pts = parseV7Arc(buf, cur, elemSize, is3D, uorPerMaster, originX, originY)

                        if (pts.isNotEmpty()) appendStitched(currentComp.points, pts)

                    }

                    17 -> {

                        // Text con nằm trong Text Node hoặc Cell

                        val parsed = parseV7Text(buf, bytes, cur, elemSize, is3D, uorPerMaster, originX, originY)

                        if (parsed != null) {

                            val (pt, textStr) = parsed

                            if (textStr.isNotBlank()) {

                                val currentText = currentComp.attributes["Nội dung"]

                                val newText = if (currentText.isNullOrBlank()) textStr else "$currentText - $textStr"

                                currentComp.attributes["Nội dung"] = newText

                                currentComp.attributes["Tên"] = newText

                                currentComp.attributes["Nhãn"] = newText

                                if (currentComp.points.isEmpty()) currentComp.points.add(pt)

                            }

                        }

                    }

                }

                cur += elemSize

                continue

            }



            // Nếu không phải complex component: đóng activeComplex trước đó nếu có

            if (activeComplex != null) {

                flushActiveComplex()

            }



            when (elemType) {

                // Complex Chain (12), Complex Shape (14), Cell Header (2)

                12, 14, 2 -> {

                    activeComplex = V7ComplexElement(

                        elemType = elemType,

                        level = level,

                        attributes = makeAttrs(when (elemType) {

                            14 -> "COMPLEX_SHAPE"

                            12 -> "COMPLEX_CHAIN"

                            else -> "CELL"

                        })

                    )

                }



                // Text Node Header (7)

                7 -> {

                    val originOff = if (is3D) cur + 66 else cur + 50

                    val pt = if (originOff + (if (is3D) 12 else 8) <= cur + elemSize) {

                        readV7Coord(buf, originOff, uorPerMaster, originX, originY)

                    } else null

                    activeComplex = V7ComplexElement(

                        elemType = 7,

                        level = level,

                        attributes = makeAttrs("TEXT_NODE"),

                        points = if (pt != null) mutableListOf(pt) else ArrayList()

                    )

                }



                // Line (3)

                3 -> {

                    val dataOff = cur + 36

                    if (dataOff + coordStep * 2 <= cur + elemSize) {

                        val p1 = readV7Coord(buf, dataOff, uorPerMaster, originX, originY)

                        val p2 = readV7Coord(buf, dataOff + coordStep, uorPerMaster, originX, originY)

                        rawOut.add(

                            RawDgnFeature(

                                id = "dgnv7_line_${layerId}_${++featureSeq}",

                                shapeType = GisShapeType.LINE,

                                rawPoints = listOf(p1, p2),

                                attributes = makeAttrs("LINE")

                            )

                        )

                    }

                }



                // LineString (4), Shape (6), Curve (11), PointString (27)

                4, 6, 11, 27 -> {

                    if (cur + 38 <= cur + elemSize) {

                        val numVerts = buf.getShort(cur + 36).toInt() and 0xFFFF

                        val dataOff = cur + 38

                        val maxPossible = (elemSize - 38) / coordStep

                        val count = min(numVerts, maxPossible).coerceAtMost(10000)

                        if (count > 0) {

                            val pts = ArrayList<Pair<Double, Double>>(count)

                            for (v in 0 until count) {

                                pts.add(readV7Coord(buf, dataOff + v * coordStep, uorPerMaster, originX, originY))

                            }

                            val shapeType = when {

                                elemType == 6 && pts.size >= 3 -> GisShapeType.POLYGON

                                pts.size >= 2 -> GisShapeType.LINE

                                else -> GisShapeType.POINT

                            }

                            rawOut.add(

                                RawDgnFeature(

                                    id = "dgnv7_${elemType}_${layerId}_${++featureSeq}",

                                    shapeType = shapeType,

                                    rawPoints = dedupConsecutivePoints(pts),

                                    attributes = makeAttrs(if (elemType == 6) "SHAPE" else "LINE_STRING")

                                )

                            )

                        }

                    }

                }



                // Ellipse (15)

                15 -> {

                    val pts = parseV7Ellipse(buf, cur, elemSize, is3D, uorPerMaster, originX, originY)

                    if (pts.isNotEmpty()) {

                        rawOut.add(

                            RawDgnFeature(

                                id = "dgnv7_ellipse_${layerId}_${++featureSeq}",

                                shapeType = if (pts.size >= 3) GisShapeType.POLYGON else GisShapeType.POINT,

                                rawPoints = pts,

                                attributes = makeAttrs("ELLIPSE")

                            )

                        )

                    }

                }



                // Arc (16)

                16 -> {

                    val pts = parseV7Arc(buf, cur, elemSize, is3D, uorPerMaster, originX, originY)

                    if (pts.isNotEmpty()) {

                        rawOut.add(

                            RawDgnFeature(

                                id = "dgnv7_arc_${layerId}_${++featureSeq}",

                                shapeType = if (pts.size >= 2) GisShapeType.LINE else GisShapeType.POINT,

                                rawPoints = pts,

                                attributes = makeAttrs("ARC")

                            )

                        )

                    }

                }



                // Text (17)

                17 -> {

                    val parsed = parseV7Text(buf, bytes, cur, elemSize, is3D, uorPerMaster, originX, originY)

                    if (parsed != null) {

                        val (pt, textStr) = parsed

                        if (textStr.isNotBlank()) {

                            val attrs = makeAttrs("TEXT")

                            attrs["Nội dung"] = textStr

                            attrs["Tên"] = textStr

                            attrs["Nhãn"] = textStr

                            rawOut.add(

                                RawDgnFeature(

                                    id = "dgnv7_txt_${layerId}_${++featureSeq}",

                                    shapeType = GisShapeType.POINT,

                                    rawPoints = listOf(pt),

                                    attributes = attrs

                                )

                            )

                        }

                    }

                }

            }



            cur += elemSize

        }



        // Đóng phần tử phức cuối cùng nếu còn sót

        flushActiveComplex()



        Log.i(TAG, "DGN V7 extracted ${rawOut.size} raw features (file: ${file.name}, is3D: $is3D, scale: $uorPerMaster, origin: $originX, $originY)")

        return rawOut

    }



    private fun readV7Coord(

        buf: ByteBuffer,

        off: Int,

        uorPerMaster: Double,

        originX: Double,

        originY: Double

    ): Pair<Double, Double> {

        val rawX = readDgnInt32(buf, off).toDouble()

        val rawY = readDgnInt32(buf, off + 4).toDouble()

        val scale = if (uorPerMaster > 0.0) uorPerMaster else 1000.0

        val rawMetersX = rawX / scale

        val rawMetersY = rawY / scale



        val shiftedX = rawMetersX - originX

        val shiftedY = rawMetersY - originY



        // Ưu tiên 1: Tọa độ đã dịch theo Global Origin chuẩn rơi vào dải VN-2000

        if (isPlausibleVn2000(shiftedX, shiftedY)) {

            return Pair(shiftedX, shiftedY)

        }



        // Ưu tiên 2: Tọa độ thô (đã chia UOR/Master) trực tiếp rơi vào VN-2000

        if (isPlausibleVn2000(rawMetersX, rawMetersY)) {

            return Pair(rawMetersX, rawMetersY)

        }



        // Ưu tiên 3: Nếu có Global Origin thì luôn ưu tiên dùng shifted (chuẩn GDAL)

        if (abs(originX) > 1e-4 || abs(originY) > 1e-4) {

            return Pair(shiftedX, shiftedY)

        }



        return Pair(rawMetersX, rawMetersY)

    }



    /**

     * Đọc số nguyên có dấu 32-bit chuẩn PDP-11 middle-endian của MicroStation DGN V7:

     * DGN_INT32(p): ((p)[2] + ((p)[3] << 8) + ((p)[1] << 24) + ((p)[0] << 16))

     */

    private fun readDgnInt32(buf: ByteBuffer, off: Int): Int {

        if (off + 4 > buf.limit()) return 0

        val b0 = buf.get(off).toInt() and 0xFF

        val b1 = buf.get(off + 1).toInt() and 0xFF

        val b2 = buf.get(off + 2).toInt() and 0xFF

        val b3 = buf.get(off + 3).toInt() and 0xFF

        return b2 or (b3 shl 8) or (b0 shl 16) or (b1 shl 24)

    }



    /**

     * Chuyển đổi số thực 64-bit VAX D-Float (8 byte trong DGN V7) sang IEEE-754 Double.

     * Tương đương hàm `DGN2IEEEDouble` trong GDAL `dgnhelp.cpp`.

     */

    private fun readVaxDouble(buf: ByteBuffer, off: Int): Double {

        if (off + 8 > buf.limit()) return 0.0

        val w0 = buf.getShort(off).toLong() and 0xFFFFL

        val w1 = buf.getShort(off + 2).toLong() and 0xFFFFL

        val w2 = buf.getShort(off + 4).toLong() and 0xFFFFL

        val w3 = buf.getShort(off + 6).toLong() and 0xFFFFL



        val sign = (w0 ushr 15) and 1L

        val exp = ((w0 ushr 7) and 0xFFL).toInt()

        if (exp == 0) return 0.0



        val ieeeExp = (exp - 128 + 1022).toLong() and 0x7FFL

        val mant55 = ((w0 and 0x7FL) shl 48) or (w1 shl 32) or (w2 shl 16) or w3

        val ieeeMant = (mant55 ushr 3) and 0x000FFFFFFFFFFFFFL

        val ieeeBits = (sign shl 63) or (ieeeExp shl 52) or ieeeMant

        return Double.fromBits(ieeeBits)

    }



    private fun parseV7Ellipse(

        buf: ByteBuffer,

        cur: Int,

        elemSize: Int,

        is3D: Boolean,

        uorPerMaster: Double,

        originX: Double,

        originY: Double

    ): List<Pair<Double, Double>> {

        val scale = if (uorPerMaster > 0.0) uorPerMaster else 1000.0

        if (!is3D && elemSize >= 64) {

            val primary = readVaxDouble(buf, cur + 36) / scale

            val secondary = readVaxDouble(buf, cur + 44) / scale

            val rotRaw = readDgnInt32(buf, cur + 52)

            val rotRad = (rotRaw / 360000.0) * PI / 180.0

            val cx = readVaxDouble(buf, cur + 56) / scale - originX

            val cy = readVaxDouble(buf, cur + 64.coerceAtMost(elemSize - 8)) / scale - originY

            if (primary > 0.0 && secondary > 0.0 && !cx.isNaN() && !cy.isNaN()) {

                return sampleEllipticalArc(cx, cy, primary, secondary, rotRad, 0.0, 2.0 * PI, 36)

            }

        } else if (is3D && elemSize >= 88) {

            val primary = readVaxDouble(buf, cur + 36) / scale

            val secondary = readVaxDouble(buf, cur + 44) / scale

            val cx = readVaxDouble(buf, cur + 68) / scale - originX

            val cy = readVaxDouble(buf, cur + 76) / scale - originY

            if (primary > 0.0 && secondary > 0.0 && !cx.isNaN() && !cy.isNaN()) {

                return sampleEllipticalArc(cx, cy, primary, secondary, 0.0, 0.0, 2.0 * PI, 36)

            }

        }

        return emptyList()

    }



    private fun parseV7Arc(

        buf: ByteBuffer,

        cur: Int,

        elemSize: Int,

        is3D: Boolean,

        uorPerMaster: Double,

        originX: Double,

        originY: Double

    ): List<Pair<Double, Double>> {

        val scale = if (uorPerMaster > 0.0) uorPerMaster else 1000.0

        val startAngDeg = readDgnInt32(buf, cur + 36) / 360000.0

        // Sweep angle trong DGN V7 có bit 31 là cờ dấu âm (sign-magnitude)

        val rawSweep = readDgnInt32(buf, cur + 40)

        val sweepAngDeg = if ((rawSweep and -0x80000000) != 0) {

            -((rawSweep and 0x7FFFFFFF) / 360000.0)

        } else {

            rawSweep / 360000.0

        }

        val startRad = startAngDeg * PI / 180.0

        val sweepRad = (if (abs(sweepAngDeg) < 1e-6) 360.0 else sweepAngDeg) * PI / 180.0



        val primary = readVaxDouble(buf, cur + 44) / scale

        val secondary = readVaxDouble(buf, cur + 52) / scale



        if (!is3D && elemSize >= 80) {

            val rotDeg = readDgnInt32(buf, cur + 60) / 360000.0

            val rotRad = rotDeg * PI / 180.0

            val cx = readVaxDouble(buf, cur + 64) / scale - originX

            val cy = readVaxDouble(buf, cur + 72) / scale - originY

            if (primary > 0.0 && secondary > 0.0 && !cx.isNaN() && !cy.isNaN()) {

                return sampleEllipticalArc(cx, cy, primary, secondary, rotRad, startRad, sweepRad, 32)

            }

        } else if (is3D && elemSize >= 100) {

            val cx = readVaxDouble(buf, cur + 76) / scale - originX

            val cy = readVaxDouble(buf, cur + 84) / scale - originY

            if (primary > 0.0 && secondary > 0.0 && !cx.isNaN() && !cy.isNaN()) {

                return sampleEllipticalArc(cx, cy, primary, secondary, 0.0, startRad, sweepRad, 32)

            }

        }

        return emptyList()

    }



    private fun parseV7Text(

        buf: ByteBuffer,

        bytes: ByteArray,

        cur: Int,

        elemSize: Int,

        is3D: Boolean,

        uorPerMaster: Double,

        originX: Double,

        originY: Double

    ): Pair<Pair<Double, Double>, String>? {

        val originOff = if (is3D) cur + 66 else cur + 50

        val numCharsOff = if (is3D) cur + 78 else cur + 58

        val textOff = if (is3D) cur + 80 else cur + 60

        if (textOff >= cur + elemSize) return null



        val pt = readV7Coord(buf, originOff, uorPerMaster, originX, originY)

        val numChars = bytes[numCharsOff].toInt() and 0xFF

        val available = (cur + elemSize) - textOff

        val byteLen = min(numChars, available).coerceAtLeast(0)

        if (byteLen <= 0) return null



        val rawBytes = bytes.copyOfRange(textOff, textOff + byteLen)

        val decoded = MapInfoEncodingConverter.decodeBytes(rawBytes)

        val cleaned = MapInfoEncodingConverter.stripMTextFormatting(decoded)

            .filter { it >= ' ' && it != '\u007F' }

            .trim()

        if (cleaned.isEmpty()) return null

        return Pair(pt, cleaned)

    }



    private fun extractMsLinkV7(buf: ByteBuffer, elemPos: Int, elemSize: Int): Int? {

        if (elemSize < 44) return null

        return try {

            val props = buf.getShort(elemPos + 32).toInt() and 0xFFFF

            if ((props and 0x1000) == 0) return null

            val attrOffsetWords = buf.getShort(elemPos + 30).toInt() and 0xFFFF

            val attrPos = elemPos + 32 + attrOffsetWords * 2

            if (attrPos + 8 <= elemPos + elemSize) {

                val entityNum = buf.getShort(attrPos + 2).toInt() and 0xFFFF

                val mslink = buf.getInt(attrPos + 4)

                if (mslink in 1..9_999_999 && entityNum > 0) mslink else null

            } else null

        } catch (_: Throwable) {

            null

        }

    }



    // =========================================================================================

    // 3. GEOMETRY & ATTRIBUTE HELPERS

    // =========================================================================================



    private fun sampleEllipticalArc(

        cx: Double,

        cy: Double,

        rx: Double,

        ry: Double,

        rotRad: Double,

        startRad: Double,

        sweepRad: Double,

        steps: Int

    ): List<Pair<Double, Double>> {

        val cosR = cos(rotRad)

        val sinR = sin(rotRad)

        val out = ArrayList<Pair<Double, Double>>(steps + 1)

        for (i in 0..steps) {

            val t = startRad + sweepRad * (i.toDouble() / steps.toDouble())

            val lx = rx * cos(t)

            val ly = ry * sin(t)

            val gx = cx + lx * cosR - ly * sinR

            val gy = cy + lx * sinR + ly * cosR

            out.add(Pair(gx, gy))

        }

        return out

    }



    private fun appendStitched(

        collector: MutableList<Pair<Double, Double>>,

        segment: List<Pair<Double, Double>>

    ) {

        if (segment.isEmpty()) return

        if (collector.isNotEmpty() && segment.size >= 2) {

            val last = collector.last()

            val dStart = hypot2(last.first - segment.first().first, last.second - segment.first().second)

            val dEnd = hypot2(last.first - segment.last().first, last.second - segment.last().second)

            if (dEnd < dStart && dEnd < 50.0) {

                collector.addAll(segment.asReversed())

                return

            }

        }

        collector.addAll(segment)

    }



    private fun dedupConsecutivePoints(pts: List<Pair<Double, Double>>): List<Pair<Double, Double>> {

        if (pts.size <= 1) return pts

        val out = ArrayList<Pair<Double, Double>>(pts.size)

        for (p in pts) {

            val last = out.lastOrNull()

            if (last == null || abs(last.first - p.first) > 1e-6 || abs(last.second - p.second) > 1e-6) {

                out.add(p)

            }

        }

        return if (out.isEmpty()) pts.take(1) else out

    }



    private fun hypot2(dx: Double, dy: Double): Double = sqrt(dx * dx + dy * dy)



    private fun loadFamisTxtAttributes(dgnFile: File): Map<String, Map<String, String>> {

        val result = mutableMapOf<String, Map<String, String>>()

        val parent = dgnFile.parentFile ?: return result

        val baseName = dgnFile.nameWithoutExtension



        val txtCandidates = parent.listFiles { f ->

            f.isFile && f.extension.equals("txt", ignoreCase = true) &&

                (f.nameWithoutExtension.equals(baseName, ignoreCase = true) ||

                    f.nameWithoutExtension.contains(baseName, ignoreCase = true) ||

                    f.nameWithoutExtension.contains("famis", ignoreCase = true) ||

                    f.nameWithoutExtension.contains("thuoctinh", ignoreCase = true))

        } ?: emptyArray()



        for (txtFile in txtCandidates) {

            try {

                val rawBytes = txtFile.readBytes()

                val decodedText = MapInfoEncodingConverter.decodeBytes(rawBytes)

                val lines = decodedText.lines().map { it.trim() }.filter { it.isNotEmpty() }

                if (lines.isEmpty()) continue



                val delimiter = when {

                    lines[0].contains("\t") -> "\t"

                    lines[0].contains(";") -> ";"

                    lines[0].contains("|") -> "|"

                    else -> ","

                }



                val firstParts = lines[0].split(delimiter).map { it.trim().trim('"') }

                val hasHeader = firstParts.any {

                    it.lowercase() in listOf("mslink", "id", "malo", "lo", "khoanh", "tk", "tieukhu", "dientich", "ldlr", "churung")

                }



                val headers = if (hasHeader) {

                    firstParts

                } else {

                    firstParts.indices.map { "Cột_${it + 1}" }

                }



                val startRow = if (hasHeader) 1 else 0

                for (i in startRow until lines.size) {

                    val vals = lines[i].split(delimiter).map { it.trim().trim('"') }

                    if (vals.isEmpty()) continue

                    val rowMap = LinkedHashMap<String, String>()

                    for (j in headers.indices) {

                        val colName = headers[j]

                        val v = vals.getOrElse(j) { "" }

                        rowMap[colName] = v

                    }

                    val key = rowMap["MsLink"]?.takeIf { it.isNotBlank() }

                        ?: rowMap["MSLINK"]?.takeIf { it.isNotBlank() }

                        ?: rowMap["Lô"]?.takeIf { it.isNotBlank() }

                        ?: rowMap["malo"]?.takeIf { it.isNotBlank() }

                        ?: vals.firstOrNull()?.takeIf { it.isNotBlank() } ?: ""

                    if (key.isNotEmpty()) {

                        result[key] = rowMap

                    }

                }

            } catch (e: Exception) {

                Log.w(TAG, "Failed to parse companion FAMIS TXT file ${txtFile.name}: ${e.message}")

            }

        }

        return result

    }



    private fun isPointInPolygon(point: GpsPoint, vs: List<GpsPoint>): Boolean {

        val x = point.longitude

        val y = point.latitude

        var inside = false

        var j = vs.size - 1

        for (i in vs.indices) {

            val xi = vs[i].longitude

            val yi = vs[i].latitude

            val xj = vs[j].longitude

            val yj = vs[j].latitude

            val intersect = ((yi > y) != (yj > y)) && (x < (xj - xi) * (y - yi) / (yj - yi + 1e-12) + xi)

            if (intersect) inside = !inside

            j = i

        }

        return inside

    }

}

@androidx.annotation.Keep
open class DgnV8Visitor(
    private val layerId: Long,
    private val rawOut: MutableList<DgnParser.RawDgnFeature>,
    private val nextSeq: () -> Int
) : BvrDgnV8Visitor {

    private var currentModelName: String = "Default"
    private var uorPerMaster: Double = 1000.0
    private val modelElements = ArrayList<DgnParser.V8ParsedElement>()

    @androidx.annotation.Keep
    override fun onModelStart(modelJson: String): Boolean {
        modelElements.clear()
        try {
            val obj = org.json.JSONObject(modelJson)
            currentModelName = obj.optString("name", "Default").ifBlank { "Default" }
            val upm = obj.optDouble("uor_per_master", 1000.0)
            uorPerMaster = if (!upm.isNaN() && !upm.isInfinite() && upm > 0.0) upm else 1000.0
        } catch (_: Throwable) {
            currentModelName = "Default"
            uorPerMaster = 1000.0
        }
        return true
    }

    @androidx.annotation.Keep
    override fun onElement(elementJson: String): Boolean {
        try {
            val elem = DgnParser.parseV8ElementJson(elementJson, uorPerMaster)
            if (elem != null) {
                modelElements.add(elem)
            }
        } catch (t: Throwable) {
            android.util.Log.w("DgnV8Visitor", "Skip malformed V8 element JSON: ${t.message}")
        }
        return true
    }

    @androidx.annotation.Keep
    override fun onModelEnd() {
        flush()
    }

    fun flush() {
        if (modelElements.isEmpty()) return
        DgnParser.assembleV8ModelFeatures(modelElements, currentModelName, layerId, rawOut, nextSeq)
        modelElements.clear()
    }
}
