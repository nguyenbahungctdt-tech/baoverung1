package com.baoverung.app.gis

import android.content.Context
import com.baoverung.app.data.local.entity.PolygonEntity
import com.baoverung.app.data.local.entity.TrackLogEntity
import com.baoverung.app.data.local.entity.WaypointEntity
import com.baoverung.app.data.model.GpsPoint
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

enum class SpatialExportFormat(val displayName: String, val extension: String) {
    GEOJSON("GEOJSON / JSON", "geojson"),
    GPX("GPX", "gpx"),
    KML("KML", "kml"),
    KMZ("KMZ", "kmz")
}

object SpatialExportHelper {

    fun exportData(
        context: Context,
        item: Any,
        format: SpatialExportFormat,
        targetFile: File? = null,
        officerName: String = ""
    ): File? {
        val dir = targetFile?.parentFile ?: getExportDirectory(context)
        val outputFile = targetFile ?: run {
            val officerSlug = com.baoverung.app.util.ReportNamingHelper.cleanOfficerName(officerName)
            val ts = when (item) {
                is TrackLogEntity -> item.startTimeUtc
                is PolygonEntity -> item.timestampUtc
                is WaypointEntity -> item.timestampUtc
                else -> System.currentTimeMillis()
            }
            val dateSlug = com.baoverung.app.util.ReportNamingHelper.formatDate(ts)
            var stt = 1
            var candidate = File(dir, "${officerSlug}_${dateSlug}_${stt}.${format.extension}")
            while (candidate.exists() && stt < 10000) {
                stt++
                candidate = File(dir, "${officerSlug}_${dateSlug}_${stt}.${format.extension}")
            }
            candidate
        }

        return when (item) {
            is TrackLogEntity -> exportTrackLog(item, format, outputFile)
            is PolygonEntity -> exportPolygon(item, format, outputFile)
            is WaypointEntity -> exportWaypoint(item, format, outputFile)
            else -> null
        }
    }

    private fun getExportDirectory(context: Context): File {
        val publicDir = File(android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOCUMENTS), "BaoVeRung")
        if (publicDir.exists() || publicDir.mkdirs()) return publicDir
        val appDir = File(context.getExternalFilesDir(android.os.Environment.DIRECTORY_DOCUMENTS), "BaoVeRung")
        if (!appDir.exists()) appDir.mkdirs()
        return appDir
    }

    private fun sanitizeFileName(name: String): String {
        return name.replace("[^a-zA-Z0-9._-]".toRegex(), "_")
    }

    private fun parsePointsJson(json: String?): List<GpsPoint> {
        if (json.isNullOrEmpty() || json == "null") return emptyList()
        val list = mutableListOf<GpsPoint>()
        try {
            val array = JSONArray(json)
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                list.add(
                    GpsPoint(
                        latitude = obj.optDouble("latitude", 0.0),
                        longitude = obj.optDouble("longitude", 0.0),
                        altitude = obj.optDouble("altitude", 0.0),
                        timestampUtc = obj.optLong("timestampUtc", System.currentTimeMillis()),
                        satellitesCount = obj.optInt("satellitesCount", 0),
                        accuracy = obj.optDouble("accuracy", 0.0).toFloat()
                    )
                )
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return list
    }

    fun exportComprehensiveDailyGpx(
        outputFile: File,
        officerName: String,
        dateLabel: String,
        waypoints: List<WaypointEntity>,
        trackLogs: List<TrackLogEntity>,
        polygons: List<PolygonEntity>,
        patrols: List<com.baoverung.app.data.local.entity.PatrolLogEntity> = emptyList(),
        floraFauna: List<com.baoverung.app.data.local.entity.FloraFaunaLogEntity> = emptyList(),
        impacts: List<com.baoverung.app.data.local.entity.NaturalImpactLogEntity> = emptyList()
    ): File {
        val isoFmt = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", java.util.Locale.US).apply {
            timeZone = java.util.TimeZone.getTimeZone("UTC")
        }
        val sb = StringBuilder()
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
        sb.append("<gpx version=\"1.1\" creator=\"BaoVeRungApp\" xmlns=\"http://www.topografix.com/GPX/1/1\">\n")
        sb.append("  <metadata>\n")
        sb.append("    <name>${escapeXml("KhaoSat_${com.baoverung.app.util.ReportNamingHelper.cleanOfficerName(officerName)}_$dateLabel")}</name>\n")
        sb.append("    <time>${isoFmt.format(java.util.Date())}</time>\n")
        sb.append("  </metadata>\n")
        for (wp in waypoints) {
            sb.append("  <wpt lat=\"${wp.latitude}\" lon=\"${wp.longitude}\">\n")
            if (wp.altitude != 0.0) sb.append("    <ele>${wp.altitude}</ele>\n")
            sb.append("    <time>${isoFmt.format(java.util.Date(wp.timestampUtc))}</time>\n")
            sb.append("    <name>${escapeXml(wp.title.ifEmpty { "Diem_${wp.id}" })}</name>\n")
            if (wp.description.isNotEmpty()) sb.append("    <desc>${escapeXml(wp.description)}</desc>\n")
            sb.append("  </wpt>\n")
        }
        for (pt in patrols) {
            if (pt.latitude != 0.0 || pt.longitude != 0.0) {
                sb.append("  <wpt lat=\"${pt.latitude}\" lon=\"${pt.longitude}\">\n")
                sb.append("    <time>${isoFmt.format(java.util.Date(pt.discoveryTimeUtc))}</time>\n")
                sb.append("    <name>${escapeXml("SuVu: ${pt.incidentType}".trim())}</name>\n")
                if (pt.violationLocation.isNotEmpty()) sb.append("    <desc>${escapeXml(pt.violationLocation)}</desc>\n")
                sb.append("  </wpt>\n")
            }
        }
        for (ff in floraFauna) {
            if (ff.latitude != 0.0 || ff.longitude != 0.0) {
                val ffName = ff.vietnameseName.ifEmpty { ff.appearanceDescription }
                sb.append("  <wpt lat=\"${ff.latitude}\" lon=\"${ff.longitude}\">\n")
                sb.append("    <time>${isoFmt.format(java.util.Date(ff.timestampUtc))}</time>\n")
                sb.append("    <name>${escapeXml("DTV: $ffName".trim())}</name>\n")
                if (ff.appearanceDescription.isNotEmpty()) sb.append("    <desc>${escapeXml(ff.appearanceDescription)}</desc>\n")
                sb.append("  </wpt>\n")
            }
        }
        for (ni in impacts) {
            if (ni.latitude != 0.0 || ni.longitude != 0.0) {
                val cause = if (ni.cause == "Khác") ni.otherCause else ni.cause
                sb.append("  <wpt lat=\"${ni.latitude}\" lon=\"${ni.longitude}\">\n")
                sb.append("    <time>${isoFmt.format(java.util.Date(ni.timestampUtc))}</time>\n")
                sb.append("    <name>${escapeXml("TacDongTN: ${ni.impactType} ($cause)".trim())}</name>\n")
                if (ni.resourceDamage.isNotEmpty()) sb.append("    <desc>${escapeXml(ni.resourceDamage)}</desc>\n")
                sb.append("  </wpt>\n")
            }
        }
        for (trk in trackLogs) {
            val pts = parsePointsJson(trk.pointsJson).ifEmpty { parsePointsJson(trk.sampledPointsJson) }
            if (pts.isEmpty()) continue
            sb.append("  <trk>\n")
            sb.append("    <name>${escapeXml(trk.title.ifEmpty { "Track_${trk.id}" })}</name>\n")
            sb.append("    <type>${escapeXml(trk.category)}</type>\n")
            sb.append("    <trkseg>\n")
            for (pt in pts) {
                sb.append("      <trkpt lat=\"${pt.latitude}\" lon=\"${pt.longitude}\">")
                if (pt.altitude != 0.0) sb.append("<ele>${pt.altitude}</ele>")
                sb.append("<time>${isoFmt.format(java.util.Date(pt.timestampUtc))}</time></trkpt>\n")
            }
            sb.append("    </trkseg>\n")
            sb.append("  </trk>\n")
        }
        for (poly in polygons) {
            val pts = parsePointsJson(poly.pointsJson)
            if (pts.isEmpty()) continue
            sb.append("  <trk>\n")
            sb.append("    <name>${escapeXml(poly.title.ifEmpty { "Vung_${poly.id}" })}</name>\n")
            sb.append("    <type>POLYGON</type>\n")
            sb.append("    <trkseg>\n")
            for (pt in pts) {
                sb.append("      <trkpt lat=\"${pt.latitude}\" lon=\"${pt.longitude}\">")
                if (pt.altitude != 0.0) sb.append("<ele>${pt.altitude}</ele>")
                sb.append("<time>${isoFmt.format(java.util.Date(pt.timestampUtc))}</time></trkpt>\n")
            }
            if (pts.first().latitude != pts.last().latitude || pts.first().longitude != pts.last().longitude) {
                val f = pts.first()
                sb.append("      <trkpt lat=\"${f.latitude}\" lon=\"${f.longitude}\">")
                if (f.altitude != 0.0) sb.append("<ele>${f.altitude}</ele>")
                sb.append("<time>${isoFmt.format(java.util.Date(f.timestampUtc))}</time></trkpt>\n")
            }
            sb.append("    </trkseg>\n")
            sb.append("  </trk>\n")
        }
        sb.append("</gpx>")
        outputFile.writeText(sb.toString())
        return outputFile
    }

    private fun buildTrackLogGeoJsonFeature(trackLog: TrackLogEntity, points: List<GpsPoint>): JSONObject {
        val feat = JSONObject()
        feat.put("type", "Feature")
        val geom = JSONObject()
        geom.put("type", "LineString")
        val coords = JSONArray()
        for (pt in points) {
            val c = JSONArray()
            c.put(pt.longitude)
            c.put(pt.latitude)
            if (pt.altitude != 0.0) c.put(pt.altitude)
            coords.put(c)
        }
        geom.put("coordinates", coords)
        feat.put("geometry", geom)
        val props = JSONObject()
        props.put("id", trackLog.id)
        props.put("title", trackLog.title)
        props.put("category", trackLog.category)
        props.put("totalDistanceMeters", trackLog.totalDistanceMeters)
        props.put("startTimeUtc", trackLog.startTimeUtc)
        feat.put("properties", props)
        return feat
    }

    private fun buildPolygonGeoJsonFeature(polygon: PolygonEntity, points: List<GpsPoint>): JSONObject {
        val feat = JSONObject()
        feat.put("type", "Feature")
        val geom = JSONObject()
        geom.put("type", "Polygon")
        val ring = JSONArray()
        for (pt in points) {
            val c = JSONArray()
            c.put(pt.longitude)
            c.put(pt.latitude)
            if (pt.altitude != 0.0) c.put(pt.altitude)
            ring.put(c)
        }
        if (points.isNotEmpty() && (points.first().latitude != points.last().latitude || points.first().longitude != points.last().longitude)) {
            val c = JSONArray()
            c.put(points.first().longitude)
            c.put(points.first().latitude)
            if (points.first().altitude != 0.0) c.put(points.first().altitude)
            ring.put(c)
        }
        val coords = JSONArray()
        coords.put(ring)
        geom.put("coordinates", coords)
        feat.put("geometry", geom)
        val props = JSONObject()
        props.put("id", polygon.id)
        props.put("title", polygon.title)
        props.put("description", polygon.description)
        props.put("areaSquareMeters", polygon.areaSquareMeters)
        props.put("areaHa", polygon.areaHa)
        props.put("perimeterMeters", polygon.perimeterMeters)
        props.put("compartment", polygon.compartment)
        props.put("subCompartment", polygon.subCompartment)
        props.put("plot", polygon.plot)
        props.put("forestCategory", polygon.forestCategory)
        props.put("landTypeCode", polygon.landTypeCode)
        props.put("forestOwner", polygon.forestOwner)
        props.put("province", polygon.province)
        props.put("district", polygon.district)
        props.put("commune", polygon.commune)
        props.put("centroidVn2000X", polygon.centroidVn2000X)
        props.put("centroidVn2000Y", polygon.centroidVn2000Y)
        props.put("timestampUtc", polygon.timestampUtc)
        feat.put("properties", props)
        return feat
    }

    private fun buildWaypointGeoJsonFeature(waypoint: WaypointEntity): JSONObject {
        val feat = JSONObject()
        feat.put("type", "Feature")
        val geom = JSONObject()
        geom.put("type", "Point")
        val c = JSONArray()
        c.put(waypoint.longitude)
        c.put(waypoint.latitude)
        if (waypoint.altitude != 0.0) c.put(waypoint.altitude)
        geom.put("coordinates", c)
        feat.put("geometry", geom)
        val props = JSONObject()
        props.put("id", waypoint.id)
        props.put("title", waypoint.title)
        props.put("description", waypoint.description)
        props.put("category", waypoint.category)
        props.put("compartment", waypoint.compartment)
        props.put("subCompartment", waypoint.subCompartment)
        props.put("plot", waypoint.plot)
        props.put("forestOwner", waypoint.forestOwner)
        props.put("vn2000X", waypoint.vn2000X)
        props.put("vn2000Y", waypoint.vn2000Y)
        props.put("timestampUtc", waypoint.timestampUtc)
        feat.put("properties", props)
        return feat
    }

    // --- TRACKLOG EXPORT ---
    private fun exportTrackLog(trackLog: TrackLogEntity, format: SpatialExportFormat, outputFile: File): File? {
        val points = parsePointsJson(trackLog.pointsJson).ifEmpty { parsePointsJson(trackLog.sampledPointsJson) }

        return when (format) {
            SpatialExportFormat.GEOJSON -> {
                val root = JSONObject()
                root.put("type", "FeatureCollection")
                val features = JSONArray()
                val feat = JSONObject()
                feat.put("type", "Feature")

                val geom = JSONObject()
                geom.put("type", "LineString")
                val coords = JSONArray()
                for (pt in points) {
                    val c = JSONArray()
                    c.put(pt.longitude)
                    c.put(pt.latitude)
                    if (pt.altitude != 0.0) c.put(pt.altitude)
                    coords.put(c)
                }
                geom.put("coordinates", coords)
                feat.put("geometry", geom)

                val props = JSONObject()
                props.put("id", trackLog.id)
                props.put("title", trackLog.title)
                props.put("category", trackLog.category)
                props.put("totalDistanceMeters", trackLog.totalDistanceMeters)
                props.put("startTimeUtc", trackLog.startTimeUtc)
                feat.put("properties", props)

                features.put(feat)
                root.put("features", features)

                outputFile.writeText(root.toString(2))
                outputFile
            }
            SpatialExportFormat.GPX -> {
                GpxExporter.exportTrackLogToGpx(trackLog, points, outputFile)
            }
            SpatialExportFormat.KML -> {
                val kmlContent = buildTrackLogKml(trackLog, points)
                outputFile.writeText(kmlContent)
                outputFile
            }
            SpatialExportFormat.KMZ -> {
                val kmlContent = buildTrackLogKml(trackLog, points)
                writeKmzFile(kmlContent, outputFile)
            }
        }
    }

    // --- POLYGON EXPORT ---
    private fun exportPolygon(polygon: PolygonEntity, format: SpatialExportFormat, outputFile: File): File? {
        val points = parsePointsJson(polygon.pointsJson)

        return when (format) {
            SpatialExportFormat.GEOJSON -> {
                val root = JSONObject()
                root.put("type", "FeatureCollection")
                val features = JSONArray()
                val feat = JSONObject()
                feat.put("type", "Feature")

                val geom = JSONObject()
                geom.put("type", "Polygon")
                val ring = JSONArray()
                for (pt in points) {
                    val c = JSONArray()
                    c.put(pt.longitude)
                    c.put(pt.latitude)
                    if (pt.altitude != 0.0) c.put(pt.altitude)
                    ring.put(c)
                }
                if (points.isNotEmpty() && (points.first().latitude != points.last().latitude || points.first().longitude != points.last().longitude)) {
                    val c = JSONArray()
                    c.put(points.first().longitude)
                    c.put(points.first().latitude)
                    if (points.first().altitude != 0.0) c.put(points.first().altitude)
                    ring.put(c)
                }

                val coords = JSONArray()
                coords.put(ring)
                geom.put("coordinates", coords)
                feat.put("geometry", geom)

                val props = JSONObject()
                props.put("id", polygon.id)
                props.put("title", polygon.title)
                props.put("description", polygon.description)
                props.put("areaSquareMeters", polygon.areaSquareMeters)
                props.put("areaHa", polygon.areaHa)
                props.put("perimeterMeters", polygon.perimeterMeters)
                props.put("compartment", polygon.compartment)
                props.put("subCompartment", polygon.subCompartment)
                props.put("plot", polygon.plot)
                props.put("forestCategory", polygon.forestCategory)
                props.put("landTypeCode", polygon.landTypeCode)
                props.put("forestOwner", polygon.forestOwner)
                props.put("province", polygon.province)
                props.put("district", polygon.district)
                props.put("commune", polygon.commune)
                props.put("centroidVn2000X", polygon.centroidVn2000X)
                props.put("centroidVn2000Y", polygon.centroidVn2000Y)
                props.put("timestampUtc", polygon.timestampUtc)
                feat.put("properties", props)

                features.put(feat)
                root.put("features", features)

                outputFile.writeText(root.toString(2))
                outputFile
            }
            SpatialExportFormat.GPX -> {
                GpxExporter.exportPolygonToGpx(polygon, outputFile)
            }
            SpatialExportFormat.KML -> {
                val kmlContent = buildPolygonKml(polygon, points)
                outputFile.writeText(kmlContent)
                outputFile
            }
            SpatialExportFormat.KMZ -> {
                val kmlContent = buildPolygonKml(polygon, points)
                writeKmzFile(kmlContent, outputFile)
            }
        }
    }

    // --- WAYPOINT EXPORT ---
    private fun exportWaypoint(waypoint: WaypointEntity, format: SpatialExportFormat, outputFile: File): File? {
        return when (format) {
            SpatialExportFormat.GEOJSON -> {
                val root = JSONObject()
                root.put("type", "FeatureCollection")
                val features = JSONArray()
                val feat = JSONObject()
                feat.put("type", "Feature")

                val geom = JSONObject()
                geom.put("type", "Point")
                val c = JSONArray()
                c.put(waypoint.longitude)
                c.put(waypoint.latitude)
                if (waypoint.altitude != 0.0) c.put(waypoint.altitude)
                geom.put("coordinates", c)
                feat.put("geometry", geom)

                val props = JSONObject()
                props.put("id", waypoint.id)
                props.put("title", waypoint.title)
                props.put("description", waypoint.description)
                props.put("category", waypoint.category)
                props.put("compartment", waypoint.compartment)
                props.put("subCompartment", waypoint.subCompartment)
                props.put("plot", waypoint.plot)
                props.put("forestOwner", waypoint.forestOwner)
                props.put("vn2000X", waypoint.vn2000X)
                props.put("vn2000Y", waypoint.vn2000Y)
                props.put("timestampUtc", waypoint.timestampUtc)
                feat.put("properties", props)

                features.put(feat)
                root.put("features", features)

                outputFile.writeText(root.toString(2))
                outputFile
            }
            SpatialExportFormat.GPX -> {
                GpxExporter.exportWaypointsToGpx(listOf(waypoint), outputFile)
            }
            SpatialExportFormat.KML -> {
                val kmlContent = buildWaypointKml(waypoint)
                outputFile.writeText(kmlContent)
                outputFile
            }
            SpatialExportFormat.KMZ -> {
                val kmlContent = buildWaypointKml(waypoint)
                writeKmzFile(kmlContent, outputFile)
            }
        }
    }

    // --- KML BUILDERS ---
    private fun buildTrackLogKml(trackLog: TrackLogEntity, points: List<GpsPoint>): String {
        val sb = StringBuilder()
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
        sb.append("<kml xmlns=\"http://www.opengis.net/kml/2.2\">\n")
        sb.append("  <Document>\n")
        sb.append("    <name>${escapeXml(trackLog.title)}</name>\n")
        sb.append("    <Placemark>\n")
        sb.append("      <name>${escapeXml(trackLog.title)}</name>\n")
        sb.append("      <LineString>\n")
        sb.append("        <extrude>1</extrude>\n")
        sb.append("        <tessellate>1</tessellate>\n")
        sb.append("        <coordinates>\n")
        for (pt in points) {
            sb.append("          ${pt.longitude},${pt.latitude},${pt.altitude}\n")
        }
        sb.append("        </coordinates>\n")
        sb.append("      </LineString>\n")
        sb.append("    </Placemark>\n")
        sb.append("  </Document>\n")
        sb.append("</kml>")
        return sb.toString()
    }

    private fun buildPolygonKml(polygon: PolygonEntity, points: List<GpsPoint>): String {
        val sb = StringBuilder()
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
        sb.append("<kml xmlns=\"http://www.opengis.net/kml/2.2\">\n")
        sb.append("  <Document>\n")
        sb.append("    <name>${escapeXml(polygon.title)}</name>\n")
        sb.append("    <Placemark>\n")
        sb.append("      <name>${escapeXml(polygon.title)}</name>\n")
        val descText = listOfNotNull(
            if (polygon.description.isNotEmpty()) polygon.description else null,
            if (polygon.compartment.isNotEmpty()) "TK: ${polygon.compartment}" else null,
            if (polygon.subCompartment.isNotEmpty()) "Khoảnh: ${polygon.subCompartment}" else null,
            if (polygon.plot.isNotEmpty()) "Lô: ${polygon.plot}" else null,
            if (polygon.areaHa > 0) "Diện tích: ${polygon.areaHa} ha" else null
        ).joinToString("\n")
        if (descText.isNotEmpty()) {
            sb.append("      <description>${escapeXml(descText)}</description>\n")
        }
        sb.append("      <Polygon>\n")
        sb.append("        <extrude>1</extrude>\n")
        sb.append("        <altitudeMode>clampToGround</altitudeMode>\n")
        sb.append("        <outerBoundaryIs>\n")
        sb.append("          <LinearRing>\n")
        sb.append("            <coordinates>\n")
        for (pt in points) {
            sb.append("              ${pt.longitude},${pt.latitude},${pt.altitude}\n")
        }
        sb.append("            </coordinates>\n")
        sb.append("          </LinearRing>\n")
        sb.append("        </outerBoundaryIs>\n")
        sb.append("      </Polygon>\n")
        sb.append("    </Placemark>\n")
        sb.append("  </Document>\n")
        sb.append("</kml>")
        return sb.toString()
    }

    private fun buildWaypointKml(waypoint: WaypointEntity): String {
        val sb = StringBuilder()
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
        sb.append("<kml xmlns=\"http://www.opengis.net/kml/2.2\">\n")
        sb.append("  <Document>\n")
        sb.append("    <name>${escapeXml(waypoint.title)}</name>\n")
        sb.append("    <Placemark>\n")
        sb.append("      <name>${escapeXml(waypoint.title)}</name>\n")
        val descText = listOfNotNull(
            if (waypoint.description.isNotEmpty()) waypoint.description else null,
            if (waypoint.compartment.isNotEmpty()) "TK: ${waypoint.compartment}" else null,
            if (waypoint.subCompartment.isNotEmpty()) "Khoảnh: ${waypoint.subCompartment}" else null,
            if (waypoint.plot.isNotEmpty()) "Lô: ${waypoint.plot}" else null
        ).joinToString("\n")
        if (descText.isNotEmpty()) {
            sb.append("      <description>${escapeXml(descText)}</description>\n")
        }
        sb.append("      <Point>\n")
        sb.append("        <coordinates>${waypoint.longitude},${waypoint.latitude},${waypoint.altitude}</coordinates>\n")
        sb.append("      </Point>\n")
        sb.append("    </Placemark>\n")
        sb.append("  </Document>\n")
        sb.append("</kml>")
        return sb.toString()
    }

    private fun writeKmzFile(kmlContent: String, outputFile: File): File? {
        return try {
            ZipOutputStream(FileOutputStream(outputFile)).use { zos ->
                val entry = ZipEntry("doc.kml")
                zos.putNextEntry(entry)
                zos.write(kmlContent.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }
            outputFile
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    private fun escapeXml(input: String): String {
        return input.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;")
    }

    fun exportGisFeaturesToGeoJson(features: List<com.baoverung.app.data.model.GisFeature>, outputFile: File): File? {
        try {
            outputFile.parentFile?.mkdirs()
            val root = JSONObject()
            root.put("type", "FeatureCollection")
            val featuresArray = JSONArray()

            for (f in features) {
                if (f.points.isEmpty()) continue
                val featObj = JSONObject()
                featObj.put("type", "Feature")

                val geomObj = JSONObject()
                when (f.shapeType) {
                    com.baoverung.app.data.model.GisShapeType.POINT -> {
                        geomObj.put("type", "Point")
                        val coords = JSONArray()
                        coords.put(f.points[0].longitude)
                        coords.put(f.points[0].latitude)
                        geomObj.put("coordinates", coords)
                    }
                    com.baoverung.app.data.model.GisShapeType.LINE -> {
                        geomObj.put("type", "LineString")
                        val coords = JSONArray()
                        for (pt in f.points) {
                            val c = JSONArray()
                            c.put(pt.longitude)
                            c.put(pt.latitude)
                            coords.put(c)
                        }
                        geomObj.put("coordinates", coords)
                    }
                    else -> {
                        geomObj.put("type", "Polygon")
                        val outerRing = JSONArray()
                        for (pt in f.points) {
                            val c = JSONArray()
                            c.put(pt.longitude)
                            c.put(pt.latitude)
                            outerRing.put(c)
                        }
                        val rings = JSONArray()
                        rings.put(outerRing)
                        geomObj.put("coordinates", rings)
                    }
                }
                featObj.put("geometry", geomObj)

                val propsObj = JSONObject()
                f.attributes.forEach { (k, v) ->
                    propsObj.put(k, v)
                }
                featObj.put("properties", propsObj)
                featuresArray.put(featObj)
            }

            root.put("features", featuresArray)
            FileOutputStream(outputFile).use { out ->
                out.write(root.toString(2).toByteArray(Charsets.UTF_8))
            }
            return outputFile
        } catch (e: Exception) {
            android.util.Log.e("SpatialExportHelper", "Error writing GeoJSON cache: ${e.message}", e)
            return null
        }
    }
}
