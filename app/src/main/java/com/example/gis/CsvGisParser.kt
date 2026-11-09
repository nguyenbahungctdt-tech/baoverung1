package com.baoverung.app.gis

import com.baoverung.app.data.model.GisFeature
import com.baoverung.app.data.model.GisShapeType
import com.baoverung.app.data.model.GpsPoint
import java.io.InputStream

/**
 * Bộ đọc file CSV / TXT danh sách tọa độ thực địa (Points / Waypoints).
 * Hỗ trợ các cột: Tên điểm/Mã điểm, Kinh độ (Lon/X), Vĩ độ (Lat/Y), Cao độ (Elev/Z), Thuộc tính.
 */
object CsvGisParser {

    fun parseCsv(inputStream: InputStream, layerId: Long = 0L): List<GisFeature> {
        val features = mutableListOf<GisFeature>()
        val lines = inputStream.bufferedReader(Charsets.UTF_8).readLines()
            .filter { it.isNotBlank() }

        if (lines.isEmpty()) return emptyList()

        // Phân tích header để xác định chỉ số cột
        val header = lines.first().split(",", ";", "\t").map { it.trim().lowercase() }
        val nameIdx = header.indexOfFirst { it.contains("name") || it.contains("ten") || it.contains("id") || it.contains("diem") }.takeIf { it >= 0 } ?: 0
        val lonIdx = header.indexOfFirst { it.contains("lon") || it.contains("x") || it.contains("kinh") }.takeIf { it >= 0 } ?: 1
        val latIdx = header.indexOfFirst { it.contains("lat") || it.contains("y") || it.contains("vi") }.takeIf { it >= 0 } ?: 2
        val elevIdx = header.indexOfFirst { it.contains("ele") || it.contains("z") || it.contains("cao") }.takeIf { it >= 0 } ?: -1

        val dataLines = if (header.any { it.contains("lat") || it.contains("lon") || it.contains("x") || it.contains("y") }) {
            lines.drop(1)
        } else {
            lines
        }

        for ((idx, line) in dataLines.withIndex()) {
            val tokens = line.split(",", ";", "\t").map { it.trim() }
            if (tokens.size < 2) continue

            val name = if (nameIdx < tokens.size) tokens[nameIdx] else "Point_${idx + 1}"
            val lon = tokens.getOrNull(lonIdx)?.toDoubleOrNull()
            val lat = tokens.getOrNull(latIdx)?.toDoubleOrNull()
            val elev = if (elevIdx in 0 until tokens.size) tokens[elevIdx].toDoubleOrNull() ?: 0.0 else 0.0

            if (lat != null && lon != null && lat in -90.0..90.0 && lon in -180.0..180.0) {
                val properties = mutableMapOf<String, String>()
                properties["Name"] = name
                properties["Latitude"] = lat.toString()
                properties["Longitude"] = lon.toString()
                properties["Elevation"] = elev.toString()

                features.add(
                    GisFeature(
                        id = (idx + 1).toString(),
                        layerId = layerId,
                        shapeType = GisShapeType.POINT,
                        points = listOf(GpsPoint(lat, lon, elev)),
                        attributes = properties,
                        centroidLat = lat,
                        centroidLon = lon
                    )
                )
            }
        }
        return features
    }
}
