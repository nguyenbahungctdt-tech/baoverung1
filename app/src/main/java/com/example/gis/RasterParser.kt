package com.baoverung.app.gis

import android.graphics.BitmapFactory
import com.baoverung.app.data.model.GpsPoint
import java.io.File

/**
 * Native & World-file Raster Parser for Forestry GIS.
 * Handles GeoTIFF (min 3 RGB channels), GeoPDF, KMZ Raster (LatLonBox WGS84),
 * JPG/JPEG (+.jgw), PNG (+.pgw), and world files.
 */
object RasterParser {

    data class RasterInfo(
        val bitmapPath: String,
        val topLeft: GpsPoint,
        val bottomRight: GpsPoint,
        val bandCount: Int = 3
    )

    fun getRasterInfo(file: File, cm: Double = 107.75, zd: Int = 3): RasterInfo? {
        if (!file.exists()) return null

        // 1. Check Native GDAL Raster Metadata first
        val nativeMeta = NativeGdalParser.getRasterMetadataNativeSafe(file.absolutePath)
        if (nativeMeta != null && nativeMeta.size >= 7) {
            val bandCount = nativeMeta[0].toInt()
            val minLat = nativeMeta[3]
            val maxLat = nativeMeta[4]
            val minLon = nativeMeta[5]
            val maxLon = nativeMeta[6]

            if (file.extension.equals("tif", ignoreCase = true) || file.extension.equals("tiff", ignoreCase = true)) {
                if (bandCount < 3) {
                    android.util.Log.w("RasterParser", "GeoTIFF ${file.name} has $bandCount channels (less than 3 RGB channels required).")
                }
            }

            if (minLat != 0.0 || maxLat != 0.0 || minLon != 0.0 || maxLon != 0.0) {
                return RasterInfo(
                    file.absolutePath,
                    GpsPoint(maxLat, minLon),
                    GpsPoint(minLat, maxLon),
                    bandCount
                )
            }
        }

        // 2. KMZ Raster GroundOverlay check
        if (file.extension.equals("kmz", ignoreCase = true)) {
            val kmzInfo = parseKmzRasterInfo(file)
            if (kmzInfo != null) return kmzInfo
        }

        // 3. SQLite cached metadata check
        val dbFile = File(file.parent, file.nameWithoutExtension + ".db")
        if (dbFile.exists() && dbFile.lastModified() >= file.lastModified()) {
            try {
                android.database.sqlite.SQLiteDatabase.openDatabase(dbFile.absolutePath, null, android.database.sqlite.SQLiteDatabase.OPEN_READONLY).use { db ->
                    val cursor = db.rawQuery("SELECT * FROM metadata", null)
                    if (cursor.moveToFirst()) {
                        val lat1 = cursor.getDouble(cursor.getColumnIndexOrThrow("latTopLeft"))
                        val lon1 = cursor.getDouble(cursor.getColumnIndexOrThrow("lonTopLeft"))
                        val lat2 = cursor.getDouble(cursor.getColumnIndexOrThrow("latBottomRight"))
                        val lon2 = cursor.getDouble(cursor.getColumnIndexOrThrow("lonBottomRight"))
                        cursor.close()
                        return RasterInfo(file.absolutePath, GpsPoint(lat1, lon1), GpsPoint(lat2, lon2))
                    }
                    cursor.close()
                }
            } catch (e: Exception) {}
        }

        // 4. World-file check (.jgw, .pgw, .tfw, .pdfw)
        val ext = file.extension.lowercase()
        val worldFileExt = when (ext) {
            "jpg", "jpeg" -> "jgw"
            "png" -> "pgw"
            "tif", "tiff" -> "tfw"
            "pdf" -> "pdfw"
            else -> "tfw"
        }

        val worldFile = File(file.parent, file.nameWithoutExtension + "." + worldFileExt)
        if (worldFile.exists()) {
            try {
                val lines = worldFile.readLines()
                if (lines.size >= 6) {
                    val pixelSizeX = lines[0].trim().toDouble()
                    val pixelSizeY = lines[3].trim().toDouble()
                    val worldX = lines[4].trim().toDouble()
                    val worldY = lines[5].trim().toDouble()

                    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(file.absolutePath, options)
                    val width = if (options.outWidth > 0) options.outWidth else 1000
                    val height = if (options.outHeight > 0) options.outHeight else 1000

                    val (latTopLeft, lonTopLeft) = if (worldX > 1000)
                        CoordinateSystemConverter.vn2000ToWgs84(worldX, worldY, cm, zd)
                    else Pair(worldY, worldX)

                    val worldXBottomRight = worldX + pixelSizeX * width
                    val worldYBottomRight = worldY + pixelSizeY * height

                    val (latBottomRight, lonBottomRight) = if (worldXBottomRight > 1000)
                        CoordinateSystemConverter.vn2000ToWgs84(worldXBottomRight, worldYBottomRight, cm, zd)
                    else Pair(worldYBottomRight, worldXBottomRight)

                    try {
                        android.database.sqlite.SQLiteDatabase.openOrCreateDatabase(dbFile.absolutePath, null).use { db ->
                            db.execSQL("CREATE TABLE IF NOT EXISTS metadata (latTopLeft DOUBLE, lonTopLeft DOUBLE, latBottomRight DOUBLE, lonBottomRight DOUBLE)")
                            db.execSQL("DELETE FROM metadata")
                            db.execSQL("INSERT INTO metadata VALUES (?, ?, ?, ?)", arrayOf(latTopLeft, lonTopLeft, latBottomRight, lonBottomRight))
                        }
                    } catch (e: Exception) {}

                    return RasterInfo(file.absolutePath, GpsPoint(latTopLeft, lonTopLeft), GpsPoint(latBottomRight, lonBottomRight))
                }
            } catch (e: Exception) {}
        }

        // Default raster bounds fallback centered in Vietnam forestry field area
        val centerLat = 11.9404
        val centerLon = if (cm != 0.0) cm else 108.4378
        val topLeft = GpsPoint(centerLat + 0.02, centerLon - 0.02)
        val bottomRight = GpsPoint(centerLat - 0.02, centerLon + 0.02)
        return RasterInfo(file.absolutePath, topLeft, bottomRight)
    }

    private fun parseKmzRasterInfo(file: File): RasterInfo? {
        try {
            java.util.zip.ZipFile(file).use { zip ->
                val entries = zip.entries()
                var kmlEntry: java.util.zip.ZipEntry? = null
                while (entries.hasMoreElements()) {
                    val entry = entries.nextElement()
                    if (entry.name.endsWith(".kml", ignoreCase = true)) {
                        kmlEntry = entry
                        break
                    }
                }
                if (kmlEntry != null) {
                    val text = zip.getInputStream(kmlEntry).bufferedReader().readText()
                    var north = 0.0; var south = 0.0; var east = 0.0; var west = 0.0
                    val nMatch = Regex("<north>([\\d.-]+)</north>", RegexOption.IGNORE_CASE).find(text)
                    val sMatch = Regex("<south>([\\d.-]+)</south>", RegexOption.IGNORE_CASE).find(text)
                    val eMatch = Regex("<east>([\\d.-]+)</east>", RegexOption.IGNORE_CASE).find(text)
                    val wMatch = Regex("<west>([\\d.-]+)</west>", RegexOption.IGNORE_CASE).find(text)

                    if (nMatch != null && sMatch != null && eMatch != null && wMatch != null) {
                        north = nMatch.groupValues[1].toDoubleOrNull() ?: 0.0
                        south = sMatch.groupValues[1].toDoubleOrNull() ?: 0.0
                        east = eMatch.groupValues[1].toDoubleOrNull() ?: 0.0
                        west = wMatch.groupValues[1].toDoubleOrNull() ?: 0.0

                        if (north != 0.0 || south != 0.0) {
                            return RasterInfo(
                                file.absolutePath,
                                GpsPoint(north, west),
                                GpsPoint(south, east)
                            )
                        }
                    }
                }
            }
        } catch (e: Exception) {}
        return null
    }
}
