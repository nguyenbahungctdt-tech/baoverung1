package com.baoverung.app.gis

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream

/**
 * Manages map fill patterns (pattern.zip) and overlay/marker icons (wam.zip, wmp.zip).
 */
object PatternStyleManager {
    private const val TAG = "PatternStyleManager"

    private val patternBitmaps = mutableMapOf<String, Bitmap>()
    private val iconBitmaps = mutableMapOf<String, Bitmap>()

    @Volatile
    private var isInitialized = false

    fun initialize(context: Context) {
        if (isInitialized) return
        synchronized(this) {
            if (isInitialized) return
            try {
                loadZipBitmaps(context, "pattern.zip", patternBitmaps)
                loadZipBitmaps(context, "ptn.zip", patternBitmaps)
                loadZipBitmaps(context, "wam.zip", iconBitmaps)
                loadZipBitmaps(context, "wmp.zip", iconBitmaps)
                loadZipBitmaps(context, "wdr.zip", iconBitmaps)
                loadZipBitmaps(context, "wft.zip", iconBitmaps)
                loadZipBitmaps(context, "fs.zip", iconBitmaps)
                isInitialized = true
                Log.d(TAG, "PatternStyleManager initialized with ${patternBitmaps.size} patterns and ${iconBitmaps.size} icons")
            } catch (e: Exception) {
                Log.e(TAG, "Error initializing PatternStyleManager: ${e.message}", e)
            }
        }
    }

    private fun loadZipBitmaps(context: Context, zipAsset: String, targetMap: MutableMap<String, Bitmap>) {
        try {
            val inputStream = context.assets.open(zipAsset)
            ZipInputStream(BufferedInputStream(inputStream)).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory && entry.name.endsWith(".png", ignoreCase = true)) {
                        val name = entry.name.substringAfterLast("/").substringAfterLast("\\").lowercase()
                        val baos = ByteArrayOutputStream()
                        val buffer = ByteArray(1024)
                        var count: Int
                        while (zip.read(buffer).also { count = it } != -1) {
                            baos.write(buffer, 0, count)
                        }
                        val bytes = baos.toByteArray()
                        val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                        if (bitmap != null) {
                            targetMap[name] = bitmap
                        }
                    }
                    entry = zip.nextEntry
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Could not load bitmaps from $zipAsset: ${e.message}")
        }
    }

    fun getPattern(name: String): Bitmap? {
        val cleanName = name.lowercase().removeSuffix(".png") + ".png"
        return patternBitmaps[cleanName]
    }

    fun getIcon(name: String): Bitmap? {
        val cleanName = name.lowercase().removeSuffix(".png") + ".png"
        return iconBitmaps[cleanName]
    }

    fun getAvailablePatterns(): List<String> = patternBitmaps.keys.toList()

    fun getAvailableIcons(): List<String> = iconBitmaps.keys
        .filter { !it.contains("vtool", ignoreCase = true) && !it.contains("logo", ignoreCase = true) }
        .toList()
}
