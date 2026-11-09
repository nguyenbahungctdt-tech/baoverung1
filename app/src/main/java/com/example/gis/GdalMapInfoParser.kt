package com.baoverung.app.gis

import android.content.Context
import android.util.Log
import com.baoverung.app.data.model.GisFeature
import java.io.File

/**
 * Standardized MapInfo Parser implementing professional GIS logic.
 * Enforces the 4-file set rule, TCVN3 encoding conversion, and VN-2000 reprojection.
 * Prioritizes C++ Native GDAL/OGR engine (NativeGdalParser.readGisLayerNativeSafe).
 */
object GdalMapInfoParser {
    private const val TAG = "GdalMapInfoParser"

    /**
     * Strictly enforces MapInfo Native 4-file set rule.
     */
    private fun checkFileSet(tabFile: File): Boolean {
        val parent = tabFile.parentFile ?: return false
        val base = tabFile.nameWithoutExtension
        val exts = listOf("tab", "dat", "map", "id")
        val missing = mutableListOf<String>()
        
        for (ext in exts) {
            val variations = listOf("$base.$ext", "$base.${ext.uppercase()}", "${base.lowercase()}.$ext", "${base.uppercase()}.$ext")
            if (variations.none { File(parent, it).exists() }) missing.add(".$ext")
        }
        
        if (missing.isNotEmpty()) {
            Log.e(TAG, "Thiếu bộ tệp MapInfo cho ${tabFile.name}: ${missing.joinToString(", ")}")
            return false
        }
        return true
    }

    suspend fun parseMapInfoWithNative(
        context: Context,
        tabUri: android.net.Uri,
        layerId: Long,
        centralMeridian: Double = 107.75,
        zoneDegrees: Int = 3,
        onFeatureParsed: suspend (GisFeature) -> Unit
    ) {
        // 1. Stage files from SAF to internal cache for GDAL access
        val result = MapInfoSafHelper.stageFileSet(context, tabUri)
        val stagedPath = result.tabPath
        
        if (stagedPath == null) {
            val errorMsg = if (result.missingExtensions.isNotEmpty()) {
                "Thiếu bộ tệp MapInfo: ${result.missingExtensions.joinToString(", ")}"
            } else {
                result.error ?: "Không thể nạp bộ tệp MapInfo từ SAF."
            }
            Log.e(TAG, errorMsg)
            return
        }

        // 2. Primary: C++ Native GDAL engine
        try {
            if (NativeGdalParser.isAvailable(context)) {
                Log.i(TAG, "Sử dụng C++ Native GDAL Engine cho: $stagedPath")
                val features = NativeGdalParser.readGisLayerNativeSafe(context, stagedPath, layerId, centralMeridian, zoneDegrees)
                if (features != null && features.isNotEmpty()) {
                    features.forEach { feature ->
                        onFeatureParsed(feature.copy(layerId = layerId))
                    }
                    return
                }
            }
        } catch (e: Throwable) {
            Log.w(TAG, "Native GDAL MapInfo notice: ${e.message}. Trying Kotlin MapInfo engine fallback.")
        }

        // 3. Fallback: Secondary Professional Kotlin Engine
        try {
            Log.i(TAG, "Sử dụng Kotlin MapInfo Engine fallback cho: $stagedPath")
            val file = File(stagedPath)
            CoordinateSystemConverter.initialize(context)
            MapInfoTabParser.parseTabFileStreaming(
                file = file,
                layerId = layerId,
                centralMeridian = centralMeridian,
                zoneDegrees = zoneDegrees,
                skipConversion = false,
                onProgress = null,
                onFeatureParsed = onFeatureParsed
            )
        } catch (ex: Throwable) {
            Log.e(TAG, "Lỗi khi nạp dữ liệu MapInfo: ${ex.message}", ex)
        } finally {
            MapInfoSafHelper.cleanup(stagedPath)
        }
    }

    suspend fun parseMapInfoStreaming(
        context: Context,
        file: File,
        layerId: Long,
        centralMeridian: Double = 107.75,
        zoneDegrees: Int = 3,
        onProgress: (suspend (Int, Int) -> Unit)? = null,
        onFeatureParsed: suspend (GisFeature) -> Unit
    ) {
        // 1. Enforce file integrity
        if (!checkFileSet(file)) {
            Log.e(TAG, "Yêu cầu phải có đủ bộ tệp MapInfo (.TAB, .DAT, .MAP, .ID) trong cùng thư mục.")
            throw Exception("Thiếu bộ tệp MapInfo (.TAB, .DAT, .MAP, .ID). Vui lòng kiểm tra lại thư mục.")
        }

        // 2. Stage file set to ensure case-insensitive lowercase extensions for C++ GDAL
        val stagedResult = MapInfoSafHelper.stageFileSetFromFile(context, file)
        val targetPath = stagedResult.tabPath ?: file.absolutePath

        // 3. Initialize coordinate system & C++ GDAL Data
        CoordinateSystemConverter.initialize(context)
        NativeGdalParser.initGdalData(context)

        // 4. Primary: C++ Native GDAL Engine
        if (NativeGdalParser.isAvailable(context)) {
            try {
                Log.i(TAG, "Sử dụng C++ Native GDAL Engine cho: $targetPath")
                val features = NativeGdalParser.readGisLayerNativeSafe(context, targetPath, layerId, centralMeridian, zoneDegrees)
                if (features != null && features.isNotEmpty()) {
                    features.forEachIndexed { index, feature ->
                        if (index % 100 == 0 || index == features.size - 1) {
                            onProgress?.invoke(index + 1, features.size)
                        }
                        onFeatureParsed(feature.copy(layerId = layerId))
                    }
                    return
                }
            } catch (e: Throwable) {
                Log.w(TAG, "Native GDAL MapInfo notice: ${e.message}. Trying Kotlin MapInfo engine fallback.")
            }
        }

        // 5. Fallback: Secondary Professional Kotlin Engine
        try {
            Log.i(TAG, "Sử dụng Kotlin MapInfo Engine fallback cho: ${file.name}")
            MapInfoTabParser.parseTabFileStreaming(
                file = file,
                layerId = layerId,
                centralMeridian = centralMeridian,
                zoneDegrees = zoneDegrees,
                skipConversion = false,
                onProgress = onProgress,
                onFeatureParsed = onFeatureParsed
            )
        } catch (e: Throwable) {
            Log.e(TAG, "Lỗi khi nạp dữ liệu MapInfo: ${e.message}", e)
            throw e
        }
    }
}
