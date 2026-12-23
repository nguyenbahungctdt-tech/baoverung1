package com.baoverung.app.gis



import android.util.Log

import com.baoverung.app.data.model.GisFeature

import com.baoverung.app.data.model.GpsPoint

import com.baoverung.app.data.model.GisShapeType



data class LayerInspectResult(

    val featureCount: Int,

    val attributeColumns: List<String>,

    val features: List<GisFeature>

)



/**

 * JNI Bridge for GDAL/OGR GIS parsing supporting all 13 forestry formats (DGN, TAB, MIF, SHP, DXF, DWG, GEOJSON, GPX, KML, MBTILES, RASTER, etc.).

 * Utilizes native GDAL/OGR C++ libraries and assets/bvr_gdal_data.pak data.

 */

object NativeGdalParser {

    private const val TAG = "NativeGdalParser"



    @Volatile

    private var isNativeLoaded = false

    @Volatile

    private var isAttempted = false



    fun isAvailable(context: android.content.Context? = null): Boolean {

        if (!isAttempted) {

            synchronized(this) {

                if (!isAttempted) {

                    loadNativeLibrariesSafe()

                    isAttempted = true

                }

            }

        }

        if (context != null) {

            initGdalData(context)

        }

        return isNativeLoaded

    }



    private fun loadNativeLibrariesSafe() {
        var readerLoaded = false
        val libSequence = listOf(
            "c++_shared",
            "bvr_cad",
            "bvr_dgn",
            "gdal_reader"
        )
        var loadedCount = 0
        for (lib in libSequence) {
            try {
                System.loadLibrary(lib)
                if (lib == "gdal_reader") readerLoaded = true
                loadedCount++
                Log.d(TAG, "Successfully loaded internal native library: lib$lib.so")
            } catch (e: Throwable) {
                Log.w(TAG, "Notice loading binary library lib$lib.so: ${e.message}")
            }
        }

        isNativeLoaded = readerLoaded
        Log.i(TAG, "Internal C++17 GIS engine loaded status: $isNativeLoaded ($loadedCount/${libSequence.size} libs).")

    }



    @Volatile

    private var isCarto3DLoaded = false



    fun initCarto3D(context: android.content.Context) {

        if (isCarto3DLoaded) return

        synchronized(this) {

            if (isCarto3DLoaded) return

            try {

                System.loadLibrary("carto_mobile_sdk")

                isCarto3DLoaded = true

                Log.i(TAG, "Successfully loaded Carto 3D Mobile SDK (libcarto_mobile_sdk.so)")

            } catch (e: Throwable) {

                Log.w(TAG, "Notice loading libcarto_mobile_sdk.so: ${e.message}")

            }

        }

    }



    /**

     * Extracts GDAL_DATA files from assets/bvr_gdal_data.pak into internal storage for C++ GDAL engine.

     */

    @Suppress("UNUSED_PARAMETER")
    fun initGdalData(context: android.content.Context) {
        // Pure internal C++17 & Kotlin engine: no external bvr_gdal_data.pak needed
    }



    private fun findFileRecursively(dir: java.io.File, targetName: String): java.io.File? {

        if (!dir.exists() || !dir.isDirectory) return null

        val files = dir.listFiles() ?: return null

        for (f in files) {

            if (f.isFile && f.name.equals(targetName, ignoreCase = true)) {

                return f

            } else if (f.isDirectory) {

                val found = findFileRecursively(f, targetName)

                if (found != null) return found

            }

        }

        return null

    }



    fun inspectGdalLayer(

        context: android.content.Context,

        path: String,

        layerId: Long,

        centralMeridian: Double = 105.0,

        zoneDegrees: Int = 6

    ): LayerInspectResult {

        initGdalData(context)

        val features = readGisLayerNativeSafe(context, path, layerId, centralMeridian, zoneDegrees) ?: emptyList()

        val cols = features.flatMap { it.attributes.keys }.distinct()

        return LayerInspectResult(

            featureCount = features.size,

            attributeColumns = cols,

            features = features

        )

    }



    /**

     * Reads any supported GIS file using native GDAL/OGR (DGN, MBTILES, SHP, TAB/MIF, GEOJSON, GPX, KML/KMZ, DXF, GTP, TMS, WMS, TIF/JPG/PNG, etc.).

     * Performs automatic coordinate transformation from VN-2000 / projected meters to WGS-84 geographic lat/lon.

     * Returns a list of features or null if failed.

     */

    fun readGisLayerNativeSafe(

        context: android.content.Context? = null,

        path: String,

        layerId: Long,

        centralMeridian: Double = 105.0,

        zoneDegrees: Int = 6

    ): List<GisFeature>? {

        if (!isAvailable(context)) return null

        return try {

            val file = java.io.File(path)

            val isDgnFile = file.exists() && path.lowercase().endsWith(".dgn")



            // Với file .dgn (cả DGN V7 và DGN V8): kết hợp đọc bằng C++ Native GDAL/OGR (libgdal.so + libgdal_reader.so)

            // và tạo file chuẩn hóa filecad_fix.dgn qua thư viện .so (BvrCadDgnNative) cùng phân tích cấu trúc nhãn DgnParser

            if (isDgnFile) {

                // 1. Ưu tiên đọc trực tiếp và đầy đủ bằng DgnParser chuyên dụng

                try {

                    val dgnFeatures = DgnParser.parseDgn(file, layerId, centralMeridian, zoneDegrees)

                    if (dgnFeatures.isNotEmpty()) {

                        Log.i(TAG, "Successfully parsed ${dgnFeatures.size} DGN features via DgnParser (${file.name})")

                        return dgnFeatures

                    }

                } catch (t: Throwable) {

                    Log.w(TAG, "DgnParser direct parse attempt notice: ${t.message}")

                }



                // 2. Dự phòng: Đọc trực tiếp bằng C++ Native GDAL/OGR (libgdal.so + libgdal_reader.so)

                var gdalDgnRaw: List<GisFeature>? = null

                try {

                    gdalDgnRaw = readGisLayerNative(path, layerId)

                } catch (t: Throwable) {

                    Log.w(TAG, "Direct GDAL DGN read attempt notice: ${t.message}")

                }



                // 3. Nếu GDAL đọc trực tiếp rỗng: chuẩn hóa sang filecad_fix.dgn để C++ Native GDAL đọc tiếp

                if (gdalDgnRaw.isNullOrEmpty()) {

                    val fixedDgn = DgnParser.prepareFixedDgnFile(context, file, layerId)

                    if (fixedDgn != null && fixedDgn.exists() && fixedDgn.length() > 1536L) {

                        try {

                            gdalDgnRaw = readGisLayerNative(fixedDgn.absolutePath, layerId)

                        } catch (t: Throwable) {

                            Log.w(TAG, "GDAL read fixedDgn notice: ${t.message}")

                        }

                    }

                }



                val gdalNormalized = if (!gdalDgnRaw.isNullOrEmpty()) {

                    val decoded = gdalDgnRaw.map { feat ->

                        if (feat.attributes.isNotEmpty()) {

                            val decodedAttrs = feat.attributes.mapValues { (_, value) ->

                                MapInfoEncodingConverter.decode(value)

                            }

                            feat.copy(attributes = enrichCadTextAttributes(decodedAttrs))

                        } else {

                            feat

                        }

                    }

                    normalizeFeatureCoordinates(decoded, centralMeridian, zoneDegrees)

                } else {

                    emptyList()

                }



                if (gdalNormalized.isNotEmpty()) {

                    return gdalNormalized

                }

                return emptyList()

            }



            val isDwgFile = file.exists() && (path.lowercase().endsWith(".dwg") || DxfParser.detectDwgVersion(file) != null)

            if (isDwgFile) {

                val dwgVer = DxfParser.detectDwgVersion(file) ?: "DWG"

                val tmpDxf = DxfParser.convertDwgToTempDxf(file, dwgVer)

                var dwgFeatures: List<GisFeature>? = null

                // 1. Ưu tiên đọc DXF tạm bằng DxfParser thuần (xử lý chuẩn cả DXF từ LibreDWG/server lẫn AC1015, giữ đúng phép chiếu VN-2000)
                if (tmpDxf != null && tmpDxf.exists() && tmpDxf.length() >= 16L) {
                    try {
                        val directDxf = ArrayList<GisFeature>()
                        kotlinx.coroutines.runBlocking {
                            DxfParser.parseDxfStreaming(tmpDxf, layerId, centralMeridian, zoneDegrees, null) { feat ->
                                directDxf.add(feat)
                            }
                        }
                        if (directDxf.isNotEmpty()) {
                            dwgFeatures = directDxf
                        }
                    } catch (t: Throwable) {
                        Log.w(TAG, "DxfParser streaming notice: ${t.message}")
                    }
                }

                // 2. Fallback sang GDAL native nếu DxfParser chưa ra đối tượng
                if (dwgFeatures.isNullOrEmpty() && tmpDxf != null && tmpDxf.exists() && tmpDxf.length() >= 16L) {
                    try {
                        dwgFeatures = readGisLayerNative(tmpDxf.absolutePath, layerId)
                            ?.filter { it.points.isNotEmpty() }
                    } catch (t: Throwable) {
                        Log.w(TAG, "GDAL read temporary DXF notice: ${t.message}")
                    }
                }

                try { tmpDxf?.delete() } catch (_: Throwable) {}



                // 3. Nếu chuyển đổi DXF chưa ra đối tượng, thử để GDAL C++ (OpenCAD driver) mở trực tiếp file .dwg

                if (dwgFeatures.isNullOrEmpty()) {

                    try {

                        dwgFeatures = readGisLayerNative(path, layerId)

                    } catch (t: Throwable) {

                        Log.w(TAG, "Direct GDAL DWG read notice: ${t.message}")

                    }

                }



                if (!dwgFeatures.isNullOrEmpty()) {

                    val decoded = dwgFeatures.map { feat ->

                        if (feat.attributes.isNotEmpty()) {

                            val decodedAttrs = feat.attributes.mapValues { (_, value) ->

                                MapInfoEncodingConverter.decode(value)

                            }

                            feat.copy(attributes = enrichCadTextAttributes(decodedAttrs))

                        } else {

                            feat

                        }

                    }

                    return normalizeFeatureCoordinates(decoded, centralMeridian, zoneDegrees)

                }

            }



            var rawFeatures = readGisLayerNative(path, layerId)



            if (rawFeatures == null) return null

            val ext = path.substringAfterLast(".").lowercase()
            val isCad = ext in listOf("dxf", "dwg", "dgn")

            val decodedFeatures = rawFeatures.map { feat ->
                if (feat.attributes.isNotEmpty()) {
                    val decodedAttrs = LinkedHashMap<String, String>()
                    feat.attributes.forEach { (k, value) ->
                        if (!isCad && k.equals("StyleString", ignoreCase = true)) {
                            return@forEach
                        }
                        val decodedKey = decodeRawOrUtf8Attr(k).trim()
                        val decodedVal = decodeRawOrUtf8Attr(value)
                        if (decodedKey.isNotEmpty()) {
                            decodedAttrs[decodedKey] = decodedVal
                        }
                    }
                    val finalAttrs = if (isCad) enrichCadTextAttributes(decodedAttrs) else decodedAttrs
                    feat.copy(attributes = finalAttrs)
                } else {
                    feat
                }
            }

            var effectiveCm = centralMeridian
            var effectiveZd = zoneDegrees
            val tabShift = if (ext == "tab" && file.exists()) {
                try {
                    val tabText = file.readText()
                    val meta = CoordinateSystemConverter.extractVn2000Metadata(tabText)
                    if (meta != null) {
                        effectiveCm = meta.centralMeridian
                        effectiveZd = meta.zoneDegrees
                    } else {
                        // Read embedded Central Meridian / Scale Factor / False Easting from sibling .map header (offset 400..431)
                        val mapSibling = file.parentFile?.listFiles()?.firstOrNull {
                            it.name.equals("${file.nameWithoutExtension}.map", ignoreCase = true)
                        }
                        if (mapSibling != null && mapSibling.length() >= 432L) {
                            java.io.RandomAccessFile(mapSibling, "r").use { raf ->
                                val buf = ByteArray(32)
                                raf.seek(400L)
                                raf.readFully(buf)
                                val bb = java.nio.ByteBuffer.wrap(buf).order(java.nio.ByteOrder.LITTLE_ENDIAN)
                                val originLon = bb.getDouble(0)
                                val scaleFactor = bb.getDouble(16)
                                val falseEasting = bb.getDouble(24)
                                if (originLon in 100.0..112.0 && falseEasting in 499000.0..501000.0) {
                                    effectiveCm = originLon
                                    effectiveZd = if (scaleFactor > 0.9997) 3 else 6
                                    Log.i(TAG, "Detected VN-2000 CM=$effectiveCm, ZD=$effectiveZd from .map header (${mapSibling.name})")
                                }
                            }
                        }
                    }
                    meta?.datumShift
                } catch (_: Throwable) { null }
            } else if (ext == "shp" && file.exists()) {
                try {
                    val prjSibling = file.parentFile?.listFiles()?.firstOrNull {
                        it.name.equals("${file.nameWithoutExtension}.prj", ignoreCase = true)
                    }
                    if (prjSibling != null && prjSibling.exists()) {
                        PrjParser.parsePrjText(prjSibling.readText())?.let { prj ->
                            effectiveCm = prj.centralMeridian
                            effectiveZd = prj.zoneDegrees
                            Log.i(TAG, "Detected VN-2000 CM=$effectiveCm, ZD=$effectiveZd from .prj (${prjSibling.name})")
                        }
                    }
                } catch (_: Throwable) {}
                null
            } else null

            normalizeFeatureCoordinates(decodedFeatures, effectiveCm, effectiveZd, tabShift)

        } catch (e: Throwable) {

            Log.w(TAG, "Native GIS layer read notice: ${e.message}")

            null

        }

    }



    /**

     * GDAL trả text DXF/DGN dưới dạng điểm + StyleString `LABEL(t:"...")` hoặc trường `Text`.

     * Tách nội dung ra thuộc tính "Nội dung"/"Tên" để nhãn hiển thị đúng.

     */

    private fun decodeRawOrUtf8Attr(text: String): String {
        if (text.isEmpty()) return ""
        val hasRawLatin1 = text.any { it.code in 0x80..0xFF } && text.all { it.code in 0x00..0xFF }
        return if (hasRawLatin1) {
            MapInfoEncodingConverter.decodeBytes(text.toByteArray(Charsets.ISO_8859_1))
        } else {
            MapInfoEncodingConverter.decode(text)
        }
    }

    private fun enrichCadTextAttributes(attrs: Map<String, String>): Map<String, String> {

        var changed = false

        val out = LinkedHashMap(attrs)



        if (!out.containsKey("Nội dung")) {

            var text: String? = out["Text"]?.takeIf { it.isNotBlank() }

            if (text == null) {

                val style = out["StyleString"]

                if (!style.isNullOrEmpty() && style.contains("LABEL(")) {

                    val m = Regex("t:\"((?:[^\"\\\\]|\\\\.)*)\"").find(style)

                    text = m?.groupValues?.get(1)?.replace("\\\"", "\"")?.takeIf { it.isNotBlank() }

                }

            }

            if (text != null) {

                val cleaned = MapInfoEncodingConverter.stripMTextFormatting(text).trim()

                if (cleaned.isNotEmpty()) {

                    out["Nội dung"] = cleaned

                    if (!out.containsKey("Tên")) out["Tên"] = cleaned

                    if (!out.containsKey("Nhãn")) out["Nhãn"] = cleaned

                    out["Loại"] = "TEXT"

                    changed = true

                }

            }

        }



        // Chuẩn hóa Layer / Level cho CAD (DXF/DWG/DGN)

        val layerVal = out["Layer"]?.takeIf { it.isNotBlank() }

        val levelVal = out["Level"]?.takeIf { it.isNotBlank() }

        if (layerVal == null && levelVal != null) {

            out["Layer"] = "Level $levelVal"

            changed = true

        }



        return if (changed) out else attrs

    }



    private fun normalizeFeatureCoordinates(

        features: List<GisFeature>,

        cm: Double,

        zd: Int,

        datumShift: DatumShift? = null

    ): List<GisFeature> {

        if (features.isEmpty()) return features



        // 1. Lấy mẫu tọa độ thô của TOÀN BỘ file (x = lon field, y = lat field)

        val totalPts = features.sumOf { it.points.size }

        val stride = kotlin.math.max(1, totalPts / 20000)

        val xs = ArrayList<Double>()

        val ys = ArrayList<Double>()

        var counter = 0

        for (f in features) {

            for (p in f.points) {

                if (counter++ % stride == 0) {

                    xs.add(p.longitude)

                    ys.add(p.latitude)

                }

            }

        }



        // 2. Chọn MỘT phép biến đổi duy nhất cho cả file

        val transform = CadCoordinateResolver.resolve(xs.toDoubleArray(), ys.toDoubleArray(), cm, zd, datumShift)

        Log.i(TAG, "Coordinate transform for layer: $transform (${features.size} features, $totalPts points)")



        // 3. Áp dụng đồng nhất cho mọi điểm

        return features.mapNotNull { feat ->

            val pts = feat.points.mapNotNull { CadCoordinateResolver.apply(transform, it.longitude, it.latitude) }

            if (pts.isEmpty()) return@mapNotNull null

            val holes = feat.holes.mapNotNull { ring ->
                val transformed = ring.mapNotNull { CadCoordinateResolver.apply(transform, it.longitude, it.latitude) }
                if (transformed.size >= 3) transformed else null
            }

            val minLat = pts.minOfOrNull { it.latitude } ?: 0.0

            val maxLat = pts.maxOfOrNull { it.latitude } ?: 0.0

            val minLon = pts.minOfOrNull { it.longitude } ?: 0.0

            val maxLon = pts.maxOfOrNull { it.longitude } ?: 0.0

            val centroid = if (feat.shapeType == GisShapeType.POLYGON && pts.size >= 3) {

                com.baoverung.app.gis.GisAreaCalculator.calculatePolygonCentroid(pts)

            } else {

                GpsPoint((minLat + maxLat) / 2.0, (minLon + maxLon) / 2.0)

            }

            feat.copy(

                points = pts,

                minLat = minLat,

                maxLat = maxLat,

                minLon = minLon,

                maxLon = maxLon,

                centroidLat = centroid.latitude,

                centroidLon = centroid.longitude,

                holes = holes

            )

        }

    }



    private external fun setGdalDataPathNative(path: String)

    private external fun readGisLayerNative(path: String, layerId: Long): List<GisFeature>?

    private external fun getRasterMetadataNative(path: String): DoubleArray?

    external fun decodeNative(bytes: ByteArray): String



    fun getRasterMetadataNativeSafe(path: String): DoubleArray? {

        if (!isNativeLoaded) return null

        return try {

            getRasterMetadataNative(path)

        } catch (e: Throwable) {

            Log.w(TAG, "Native raster metadata read notice: ${e.message}")

            null

        }

    }



    /**

     * Legacy backward compatibility method.

     */

    fun readMapInfoSafe(path: String): List<GisFeature>? {

        return readGisLayerNativeSafe(null, path, 0L)

    }



    /**

     * Helper called from JNI to create GisFeature objects.

     * This avoids complex JNI constructor calls in C++.

     */

    @JvmStatic
    fun createFeatureWithHoles(
        id: String,
        layerId: Long,
        type: Int,
        lats: DoubleArray,
        lons: DoubleArray,
        holeCounts: IntArray,
        holeLats: DoubleArray,
        holeLons: DoubleArray,
        attributeKeys: Array<String>,
        attributeValues: Array<String>,
        minLat: Double,
        maxLat: Double,
        minLon: Double,
        maxLon: Double
    ): GisFeature {
        val base = createFeature(id, layerId, type, lats, lons, attributeKeys, attributeValues, minLat, maxLat, minLon, maxLon)
        val holesList = mutableListOf<List<GpsPoint>>()
        var offset = 0
        val maxLen = kotlin.math.min(holeLats.size, holeLons.size)
        for (count in holeCounts) {
            if (count <= 0 || offset + count > maxLen) break
            val ring = ArrayList<GpsPoint>(count)
            for (i in 0 until count) {
                ring.add(GpsPoint(latitude = holeLats[offset + i], longitude = holeLons[offset + i]))
            }
            if (ring.size >= 3) holesList.add(ring)
            offset += count
        }
        return if (holesList.isEmpty()) base else base.copy(holes = holesList)
    }

    @JvmStatic

    fun createFeature(

        id: String,

        layerId: Long,

        type: Int, // 0: Point, 1: Line, 2: Polygon

        lats: DoubleArray,

        lons: DoubleArray,

        attributeKeys: Array<String>,

        attributeValues: Array<String>,

        minLat: Double,

        maxLat: Double,

        minLon: Double,

        maxLon: Double

    ): GisFeature {

        val shapeType = when (type) {

            0 -> GisShapeType.POINT

            1 -> GisShapeType.LINE

            else -> GisShapeType.POLYGON

        }



        val points = mutableListOf<GpsPoint>()

        val numPoints = kotlin.math.min(lats.size, lons.size)

        for (i in 0 until numPoints) {

            points.add(GpsPoint(latitude = lats[i], longitude = lons[i]))

        }



        val attributes = LinkedHashMap<String, String>()

        val numAttrs = kotlin.math.min(attributeKeys.size, attributeValues.size)

        for (i in 0 until numAttrs) {

            val k = attributeKeys[i].trim()

            val v = attributeValues[i].trim()

            if (k.isNotEmpty()) {

                attributes[k] = if (v.equals("null", ignoreCase = true) || v.equals("<null>", ignoreCase = true)) "" else v

            }

        }



        val centroid = if (shapeType == GisShapeType.POLYGON && points.size >= 3) {

            com.baoverung.app.gis.GisAreaCalculator.calculatePolygonCentroid(points)

        } else {

            GpsPoint((minLat + maxLat) / 2.0, (minLon + maxLon) / 2.0)

        }



        return GisFeature(

            id = id,

            layerId = layerId,

            shapeType = shapeType,

            points = points,

            attributes = attributes,

            minLat = minLat,

            maxLat = maxLat,

            minLon = minLon,

            maxLon = maxLon,

            centroidLat = centroid.latitude,

            centroidLon = centroid.longitude

        )

    }

}

