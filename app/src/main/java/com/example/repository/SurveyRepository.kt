package com.baoverung.app.repository



import kotlin.coroutines.coroutineContext

import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch



import android.content.Context

import android.net.Uri

import android.util.Log

import androidx.documentfile.provider.DocumentFile

import androidx.room.withTransaction

import com.baoverung.app.data.local.AppDatabase

import com.baoverung.app.data.local.UserPreferencesManager

import com.baoverung.app.data.local.entity.*

import com.baoverung.app.data.model.GisFeature

import com.baoverung.app.data.model.GisShapeType

import com.baoverung.app.data.model.GpsPoint

import com.baoverung.app.data.model.UserSession

import com.baoverung.app.data.model.AttributeTableData

import com.baoverung.app.data.model.FeatureRowItem

import com.baoverung.app.gis.*

import com.baoverung.app.gis.CoordinateSystemConverter.toNonAccent

import com.baoverung.app.util.PhotoAttachmentScanner
import com.baoverung.app.util.ReportNamingHelper
import com.baoverung.app.util.WordExportHelper

import kotlinx.coroutines.Dispatchers

import kotlinx.coroutines.runBlocking

import kotlinx.coroutines.flow.Flow

import kotlinx.coroutines.flow.first

import kotlinx.coroutines.withContext

import kotlinx.coroutines.sync.Mutex

import kotlinx.coroutines.sync.withLock

import java.io.File

import java.io.FileOutputStream

import java.util.Calendar

import android.util.LruCache



class SurveyRepository(private val context: Context) {

    private val loadedLayerIds = java.util.Collections.synchronizedSet(HashSet<Long>())

    private val deletedLayerIds = java.util.Collections.synchronizedSet(HashSet<Long>())

    val db = AppDatabase.getDatabase(context)

    val prefs = UserPreferencesManager(context)



    // Requirement 2: Memory-safe cache for GIS features to prevent OOM and repeated DB hits

    private val featureCache = LruCache<String, List<GisFeature>>(12)

    val layerFeaturesMemCache = java.util.concurrent.ConcurrentHashMap<Long, List<GisFeature>>()

    private val layerCacheMutex = kotlinx.coroutines.sync.Mutex()



    fun clearCaches() {

        featureCache.evictAll()

        layerFeaturesMemCache.clear()

        System.gc()

    }



    val waypointsFlow: Flow<List<WaypointEntity>> = db.waypointDao().getAllWaypoints()

    val trackLogsFlow: Flow<List<TrackLogEntity>> = db.trackLogDao().getAllTrackLogs()

    val patrolLogsFlow: Flow<List<PatrolLogEntity>> = db.patrolLogDao().getAllPatrolLogs()

    val dailyJournalsFlow: Flow<List<DailyJournalEntity>> = db.dailyJournalDao().getAllDailyJournals()

    val floraFaunaLogsFlow: Flow<List<FloraFaunaLogEntity>> = db.floraFaunaLogDao().getAllLogs()

    val naturalImpactLogsFlow: Flow<List<NaturalImpactLogEntity>> = db.naturalImpactLogDao().getAllLogs()

    val emailQueueFlow: Flow<List<EmailQueueEntity>> = db.emailQueueDao().getPendingEmailsFlow()

    val polygonsFlow: Flow<List<PolygonEntity>> = db.polygonDao().getAllPolygons()

    val gisLayersFlow: Flow<List<GisLayerEntity>> = db.gisLayerDao().getAllGisLayers()



    fun formatTrackPointsToJson(points: List<GpsPoint>, includeVn2000: Boolean = false): String {

        val array = org.json.JSONArray()

        val currentSys = CoordinateSystemConverter.getActiveSystem(prefs)

        for (pt in points) { 

            val obj = org.json.JSONObject()

            val lat = if (pt.latitude.isNaN()) 0.0 else pt.latitude

            val lon = if (pt.longitude.isNaN()) 0.0 else pt.longitude

            obj.put("latitude", lat)

            obj.put("longitude", lon)

            obj.put("altitude", pt.altitude)

            obj.put("speed", pt.speed.toDouble())

            obj.put("accuracy", pt.accuracy.toDouble())

            obj.put("satellitesCount", pt.satellitesCount)

            obj.put("timestampUtc", pt.timestampUtc)

            if (includeVn2000) { 

                val (vx, vy) = CoordinateSystemConverter.fromWgs84(lat, lon, currentSys)

                obj.put("vn2000X", if (vx.isNaN()) 0.0 else vx)

                obj.put("vn2000Y", if (vy.isNaN()) 0.0 else vy)

            }

            array.put(obj) 

        }

        return array.toString()

    }



    fun parseTrackPointsFromJson(jsonStr: String): List<GpsPoint> {

        if (jsonStr.isBlank()) return emptyList()

        val list = mutableListOf<GpsPoint>()

        try {

            val array = org.json.JSONArray(jsonStr)

            for (i in 0 until array.length()) {

                val obj = array.getJSONObject(i)

                list.add(

                    GpsPoint(

                        latitude = obj.optDouble("latitude", 0.0),

                        longitude = obj.optDouble("longitude", 0.0),

                        altitude = obj.optDouble("altitude", 0.0),

                        speed = obj.optDouble("speed", 0.0).toFloat(),

                        accuracy = obj.optDouble("accuracy", 0.0).toFloat(),

                        satellitesCount = obj.optInt("satellitesCount", 0),

                        timestampUtc = obj.optLong("timestampUtc", System.currentTimeMillis())

                    )

                )

            }

        } catch (_: Exception) {}

        return list

    }



    fun formatGisPointsCompactJson(points: List<GpsPoint>): String {
        if (points.isEmpty()) return "[]"
        val sb = StringBuilder(points.size * 44 + 4)
        sb.append('[')
        for (i in points.indices) {
            if (i > 0) sb.append(',')
            val pt = points[i]
            val lat = if (pt.latitude.isNaN() || pt.latitude.isInfinite()) 0.0 else pt.latitude
            val lon = if (pt.longitude.isNaN() || pt.longitude.isInfinite()) 0.0 else pt.longitude
            sb.append("{\"latitude\":").append(lat).append(",\"longitude\":").append(lon).append('}')
        }
        sb.append(']')
        return sb.toString()
    }

    fun formatGisPolygonWithHolesCompactJson(outer: List<GpsPoint>, holes: List<List<GpsPoint>>): String {
        if (holes.isEmpty()) return formatGisPointsCompactJson(outer)
        val validHoles = holes.filter { it.size >= 3 }
        if (validHoles.isEmpty()) return formatGisPointsCompactJson(outer)
        val sb = StringBuilder((outer.size + validHoles.sumOf { it.size }) * 44 + 32)
        sb.append("{\"outer\":").append(formatGisPointsCompactJson(outer)).append(",\"holes\":[")
        for (i in validHoles.indices) {
            if (i > 0) sb.append(',')
            sb.append(formatGisPointsCompactJson(validHoles[i]))
        }
        sb.append("]}")
        return sb.toString()
    }

    fun formatPolygonWithHolesToJson(outer: List<GpsPoint>, holes: List<List<GpsPoint>>): String {
        if (holes.isEmpty()) return formatTrackPointsToJson(outer)
        val root = org.json.JSONObject()
        root.put("outer", org.json.JSONArray(formatTrackPointsToJson(outer)))
        val holesArr = org.json.JSONArray()
        for (h in holes) {
            if (h.size >= 3) holesArr.put(org.json.JSONArray(formatTrackPointsToJson(h)))
        }
        root.put("holes", holesArr)
        return root.toString()
    }

    fun parseHoleRings(pointsJson: String): List<List<GpsPoint>> {
        if (pointsJson.isEmpty() || pointsJson == "null") return emptyList()
        val trimmed = pointsJson.trimStart()
        if (!trimmed.startsWith("{")) return emptyList()
        return try {
            val root = org.json.JSONObject(trimmed)
            val holesArr = root.optJSONArray("holes") ?: return emptyList()
            val result = ArrayList<List<GpsPoint>>(holesArr.length())
            for (h in 0 until holesArr.length()) {
                val arr = holesArr.optJSONArray(h) ?: continue
                val ring = ArrayList<GpsPoint>(arr.length())
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    ring.add(GpsPoint(
                        latitude = obj.optDouble("latitude", 0.0),
                        longitude = obj.optDouble("longitude", 0.0)
                    ))
                }
                if (ring.size >= 3) result.add(ring)
            }
            result
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun parseCompactRingSlice(s: String, startIdx: Int, endIdx: Int): List<GpsPoint> {
        val list = ArrayList<GpsPoint>((endIdx - startIdx) / 42 + 4)
        var idx = startIdx
        while (idx < endIdx) {
            val latKey = s.indexOf("\"latitude\":", idx)
            if (latKey < 0 || latKey >= endIdx) break
            val latStart = latKey + 11
            val comma = s.indexOf(',', latStart)
            if (comma < 0 || comma >= endIdx) break
            val lat = s.substring(latStart, comma).toDoubleOrNull() ?: 0.0

            val lonKey = s.indexOf("\"longitude\":", comma)
            if (lonKey < 0 || lonKey >= endIdx) break
            val lonStart = lonKey + 12
            val brace = s.indexOf('}', lonStart)
            if (brace < 0 || brace > endIdx) break
            val lon = s.substring(lonStart, brace).toDoubleOrNull() ?: 0.0

            list.add(GpsPoint(latitude = lat, longitude = lon))
            idx = brace + 1
        }
        return list
    }

    fun parseTrackPoints(pointsJson: String): List<GpsPoint> {

        if (pointsJson.isEmpty() || pointsJson == "null") return emptyList()

        // Fast zero-JSONObject path for compact heavy GIS layers (light files contain "timestampUtc" and use the original JSONArray path below)
        if (!pointsJson.contains("timestampUtc")) {
            val trimmed = pointsJson.trimStart()
            if (trimmed.startsWith("[")) {
                return parseCompactRingSlice(trimmed, 0, trimmed.length)
            } else if (trimmed.startsWith("{\"outer\":[")) {
                val holesPos = trimmed.indexOf(",\"holes\":")
                val endOuter = if (holesPos > 0) holesPos else trimmed.length
                return parseCompactRingSlice(trimmed, 9, endOuter)
            }
        }

        val list = mutableListOf<GpsPoint>() // Optimized

        try { 

            val trimmed = pointsJson.trimStart()
            val array = if (trimmed.startsWith("{")) {
                org.json.JSONObject(trimmed).optJSONArray("outer") ?: org.json.JSONArray()
            } else {
                org.json.JSONArray(trimmed)
            }

            val len = array.length()

            for (i in 0 until len) { 

                val obj = array.getJSONObject(i)

                list.add(GpsPoint(

                    latitude = obj.optDouble("latitude", 0.0), 

                    longitude = obj.optDouble("longitude", 0.0), 

                    altitude = obj.optDouble("altitude", 0.0), 

                    speed = obj.optDouble("speed", 0.0).toFloat(), 

                    accuracy = obj.optDouble("accuracy", 0.0).toFloat(), 

                    satellitesCount = obj.optInt("satellitesCount", 0), 

                    timestampUtc = obj.optLong("timestampUtc", 0L)

                )) 

            } 

        } catch (e: Exception) { }

        return list

    }



    fun formatAttributesToJson(attributes: Map<String, String>): String {

        val array = org.json.JSONArray()

        attributes.forEach { (k, v) ->

            if (k.isNotBlank() && !k.equals("StyleString", ignoreCase = true)) {

                val decodedKey = com.baoverung.app.gis.MapInfoEncodingConverter.decode(k).trim()

                val decodedVal = com.baoverung.app.gis.MapInfoEncodingConverter.decode(v).trim()

                val vLower = decodedVal.lowercase()

                val kLower = decodedKey.lowercase()

                if (kLower.isNotEmpty()) {

                    val item = org.json.JSONObject()

                    item.put("k", decodedKey)

                    item.put("v", decodedVal)

                    array.put(item)

                }

            }

        }

        return array.toString()

    }



    fun parseAttributes(json: String): Map<String, String> {

        if (json.isEmpty() || json == "{}" || json == "[]" || json == "null") return emptyMap()

        val map = LinkedHashMap<String, String>()

        try {

            if (json.startsWith("[")) {

                val array = org.json.JSONArray(json)

                for (i in 0 until array.length()) {

                    val obj = array.getJSONObject(i)

                    val k = obj.optString("k", "").trim()

                    if (k.isNotEmpty() && !k.equals("StyleString", ignoreCase = true)) {

                        val v = obj.optString("v", "").trim()

                        val vLower = v.lowercase()

                        val kLower = k.lowercase()

                        if (kLower.isNotEmpty()) {

                            map[k] = v

                        }

                    }

                }

            } else {

                val obj = org.json.JSONObject(json)

                val keys = obj.keys()

                while (keys.hasNext()) {

                    val key = keys.next().trim()

                    if (!key.equals("StyleString", ignoreCase = true)) {

                        val v = obj.optString(key, "").trim()

                        val vLower = v.lowercase()

                        val kLower = key.lowercase()

                        if (kLower.isNotEmpty()) {

                            map[key] = v

                        }

                    }

                }

            }

        } catch (e: Exception) {}

        val hasHtmlDesc = map.entries.any { (k, v) ->
            (k.equals("Mô tả", ignoreCase = true) || k.equals("description", ignoreCase = true)) &&
                (v.contains("<tr", ignoreCase = true) || v.contains("<td", ignoreCase = true) || v.contains("<table", ignoreCase = true))
        }
        return if (hasHtmlDesc) com.baoverung.app.gis.KmlParser.expandHtmlDescriptionAttributes(map) else map
    }



    fun getUserSession(): UserSession = prefs.getUserSession()

    fun saveUserSession(session: UserSession) = prefs.saveUserSession(session)

    fun getExportDirectory(): File {

        return try {

            val publicDir = File(android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOCUMENTS), "BaoVeRung")

            val canWritePublic = if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.Q) {

                (publicDir.exists() || publicDir.mkdirs()) && publicDir.canWrite()

            } else {

                try {

                    if (!publicDir.exists()) publicDir.mkdirs()

                    if (publicDir.exists() && publicDir.canWrite()) {

                        val probe = File(publicDir, ".bvr_write_probe")

                        val ok = probe.createNewFile() || probe.exists()

                        if (probe.exists()) probe.delete()

                        ok

                    } else false

                } catch (_: Throwable) {

                    false

                }

            }

            if (canWritePublic) {

                publicDir

            } else {

                val appDir = File(context.getExternalFilesDir(android.os.Environment.DIRECTORY_DOCUMENTS) ?: context.filesDir, "BaoVeRung")

                if (!appDir.exists()) appDir.mkdirs()

                appDir

            }

        } catch (_: Throwable) {

            val fallbackDir = File(context.filesDir, "BaoVeRung")

            if (!fallbackDir.exists()) fallbackDir.mkdirs()

            fallbackDir

        }

    }



    suspend fun saveWaypoint(title: String, description: String, latitude: Double, longitude: Double, altitude: Double, accuracy: Float, satellitesCount: Int, photoPath: String? = null, category: String = "Lâm nghiệp"): Long = withContext(Dispatchers.IO) {

        val safeLat = if (latitude.isNaN() || latitude.isInfinite()) 0.0 else latitude

        val safeLon = if (longitude.isNaN() || longitude.isInfinite()) 0.0 else longitude

        val safeAlt = if (altitude.isNaN() || altitude.isInfinite()) 0.0 else altitude

        val safeAcc = if (accuracy.isNaN() || accuracy.isInfinite()) 0f else accuracy

        val currentSys = CoordinateSystemConverter.getActiveSystem(prefs)

        val (rawVx, rawVy) = CoordinateSystemConverter.fromWgs84(safeLat, safeLon, currentSys)

        val vx = if (rawVx.isNaN() || rawVx.isInfinite()) 0.0 else rawVx

        val vy = if (rawVy.isNaN() || rawVy.isInfinite()) 0.0 else rawVy

        val user = getUserSession()

        val entity = WaypointEntity(

            title = title,

            description = description,

            latitude = safeLat,

            longitude = safeLon,

            altitude = safeAlt,

            vn2000X = vx,

            vn2000Y = vy,

            accuracy = safeAcc,

            satellitesCount = satellitesCount,

            photoPath = photoPath,

            displayOrder = if (photoPath != null) getTodayPhotoCount() + 1 else 0,

            timestampUtc = System.currentTimeMillis(),

            userEmail = user.email.ifEmpty { "nguyenbahung.ctdt@gmail.com" },

            category = category,

            displayColorHex = if (photoPath != null) prefs.imageColor else prefs.pointColor

        )

        db.waypointDao().insert(entity)

    }



    private fun deleteLocalFilesOnDevice(photoPaths: String?, entityId: Long, exportPrefixes: List<String> = emptyList()) {
        try {
            photoPaths?.split("|")?.map { it.trim() }?.filter { it.isNotEmpty() && it != "null" }?.forEach { rawPath ->
                try {
                    if (rawPath.startsWith("content://")) {
                        val uri = android.net.Uri.parse(rawPath)
                        val realPath = com.baoverung.app.util.UriPathHelper.getRealPathFromURI(context, uri)
                        if (!realPath.isNullOrBlank()) {
                            java.io.File(realPath).takeIf { it.exists() }?.delete()
                        }
                        try { context.contentResolver.delete(uri, null, null) } catch (_: Throwable) {}
                    } else {
                        val cleanPath = rawPath.removePrefix("file://")
                        val f = java.io.File(cleanPath)
                        if (f.exists()) f.delete()
                        // Xóa thêm trong MediaStore nếu ảnh nằm ở Pictures/BaoVeRung
                        try {
                            context.contentResolver.delete(
                                android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                                "${android.provider.MediaStore.Images.Media.DATA}=?",
                                arrayOf(f.absolutePath)
                            )
                        } catch (_: Throwable) {}
                    }
                } catch (_: Throwable) {}
            }
            if (exportPrefixes.isNotEmpty()) {
                val expDir = getExportDirectory()
                if (expDir.exists()) {
                    expDir.listFiles()?.forEach { f ->
                        val matchesId = f.name.contains("_id$entityId.") || f.name.contains("_id${entityId}_") || f.name == "Track_${entityId}.gpx"
                        val matchesPrefix = exportPrefixes.any { p -> f.name.startsWith(p, ignoreCase = true) }
                        if (matchesId && matchesPrefix) {
                            try { f.delete() } catch (_: Throwable) {}
                        }
                    }
                }
            }
        } catch (_: Throwable) {}
    }

    suspend fun deleteWaypoint(id: Long) = withContext(Dispatchers.IO) {
        val wp = db.waypointDao().getById(id)
        deleteLocalFilesOnDevice(wp?.photoPath, id, listOf("diemmoc_", "Diem_"))
        db.waypointDao().deleteById(id)
    }

    suspend fun markWaypointSynced(id: Long) = withContext(Dispatchers.IO) { val list = db.waypointDao().getAllWaypointsList(); val item = list.find { it.id == id }; if (item != null) db.waypointDao().update(item.copy(isSynced = true)) }

    suspend fun getTodayWaypointCount(): Int = withContext(Dispatchers.IO) { val start = getStartOfDayTimestamp(); db.waypointDao().getAllWaypointsList().count { it.timestampUtc >= start } }

    suspend fun getTodayTrackCount(): Int = withContext(Dispatchers.IO) { val start = getStartOfDayTimestamp(); db.trackLogDao().getAllTrackLogsList().count { it.startTimeUtc >= start } }

    suspend fun getTodayPolygonCount(): Int = withContext(Dispatchers.IO) { val start = getStartOfDayTimestamp(); db.polygonDao().getAllPolygonsList().count { it.timestampUtc >= start } }

    suspend fun getTodayPhotoCount(): Int = withContext(Dispatchers.IO) {
        val start = getStartOfDayTimestamp()
        val mediaNames = com.baoverung.app.util.StorageUtils.queryBaoVeRungGalleryPhotos(context, start)
            .map { it.displayName.lowercase() }
        val publicPicsDir = File(android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_PICTURES), "BaoVeRung")
        val publicNames = if (publicPicsDir.exists()) {
            publicPicsDir.listFiles()
                ?.filter { it.lastModified() >= start && listOf("jpg", "jpeg", "png", "webp").contains(it.extension.lowercase()) }
                ?.map { it.name.lowercase() }
                ?: emptyList()
        } else emptyList()
        (mediaNames + publicNames).toSet().size
    }

    fun getStartOfDayTimestamp(): Long { val calendar = Calendar.getInstance(); calendar.set(Calendar.HOUR_OF_DAY, 0); calendar.set(Calendar.MINUTE, 0); calendar.set(Calendar.SECOND, 0); calendar.set(Calendar.MILLISECOND, 0); return calendar.timeInMillis }

    suspend fun getUnsyncedWaypoints() = db.waypointDao().getUnsyncedWaypoints()

    suspend fun resetWaypointsSyncStatus() = withContext(Dispatchers.IO) { db.waypointDao().getAllWaypointsList().forEach { db.waypointDao().update(it.copy(isSynced = false)) } }



    suspend fun saveTrackLog(title: String, startTimeUtc: Long, endTimeUtc: Long, points: List<GpsPoint>, category: String = "GPX"): Long = withContext(Dispatchers.IO) {

        val validPoints = points.filter { !it.latitude.isNaN() && !it.longitude.isNaN() && !it.latitude.isInfinite() && !it.longitude.isInfinite() }

        if (validPoints.isEmpty()) return@withContext 0L

        val ptsJson = formatTrackPointsToJson(validPoints, true)

        val rawDist = GisAreaCalculator.calculatePathLength(validPoints)

        val dist = if (rawDist.isNaN() || rawDist.isInfinite()) 0.0 else rawDist

        val user = getUserSession()

        val n = validPoints.size

        val k = when { n < 500 -> 5; n < 2000 -> 10; else -> 15 }

        val sampled = if (n <= k) validPoints else {

            val list = mutableListOf<GpsPoint>()

            list.add(validPoints.first())

            if (dist > 0) {

                val seg = dist / (k - 1)

                var acc = 0.0

                var last = validPoints.first()

                var target = seg

                for (i in 1 until validPoints.size - 1) {

                    val d = GisAreaCalculator.calculateDistance(last.latitude, last.longitude, validPoints[i].latitude, validPoints[i].longitude)

                    acc += d

                    last = validPoints[i]

                    if (acc >= target && list.size < k - 1) {

                        list.add(validPoints[i])

                        target += seg

                    }

                }

            } else {

                for (i in 1 until k - 1) list.add(validPoints[(i * (n - 1)) / (k - 1)])

            }

            if (list.size < k) list.add(validPoints.last())

            list

        }

        val isManualLine = category.equals("LINE", ignoreCase = true)

        val resolvedColor = if (isManualLine) prefs.lineColor else prefs.tracklogColor

        val entity = TrackLogEntity(

            title = title,

            startTimeUtc = startTimeUtc,

            endTimeUtc = endTimeUtc,

            totalDistanceMeters = dist,

            pointsJson = ptsJson,

            sampledPointsJson = formatTrackPointsToJson(sampled, true),

            userEmail = user.email.ifEmpty { "nguyenbahung.ctdt@gmail.com" },

            displayColorHex = resolvedColor,

            category = category

        )

        val trackId = db.trackLogDao().insert(entity)

        trackId

    }



    suspend fun deleteTrackLog(id: Long) = withContext(Dispatchers.IO) {
        deleteLocalFilesOnDevice(null, id, listOf("tracklog_", "Track_"))
        db.trackLogDao().deleteById(id)
    }

    suspend fun updateTrackCategory(id: Long, category: String, colorHex: String? = null) = withContext(Dispatchers.IO) { val item = db.trackLogDao().getById(id); if (item != null) db.trackLogDao().update(item.copy(category = category, displayColorHex = colorHex ?: item.displayColorHex, isSynced = false)) }

    suspend fun markTrackSynced(id: Long) = withContext(Dispatchers.IO) { val item = db.trackLogDao().getById(id); if (item != null) db.trackLogDao().update(item.copy(isSynced = true)) }

    suspend fun getUnsyncedTracks() = db.trackLogDao().getUnsyncedTracks()

    suspend fun getUnsyncedPolygons() = db.polygonDao().getUnsyncedPolygons()

    suspend fun getUnsyncedPatrols() = db.patrolLogDao().getUnsyncedPatrols()

    suspend fun getUnsyncedJournals() = db.dailyJournalDao().getUnsyncedJournals()

    suspend fun getUnsyncedFloraFauna() = db.floraFaunaLogDao().getUnsyncedLogs()

    suspend fun getUnsyncedNaturalImpacts() = db.naturalImpactLogDao().getUnsyncedLogs()

    suspend fun hasUnsyncedSurveyData(): Boolean = withContext(Dispatchers.IO) {

        getUnsyncedWaypoints().isNotEmpty() ||

        getUnsyncedTracks().isNotEmpty() ||

        getUnsyncedPolygons().isNotEmpty() ||

        getUnsyncedPatrols().isNotEmpty() ||

        getUnsyncedFloraFauna().isNotEmpty() ||

        getUnsyncedNaturalImpacts().isNotEmpty()

    }

    suspend fun resetTracksSyncStatus() = withContext(Dispatchers.IO) { db.trackLogDao().getAllTrackLogsList().forEach { db.trackLogDao().update(it.copy(isSynced = false)) } }

    suspend fun resetPolygonsSyncStatus() = withContext(Dispatchers.IO) { db.polygonDao().getAllPolygonsList().forEach { db.polygonDao().update(it.copy(isSynced = false)) } }

    suspend fun resetPatrolsSyncStatus() = withContext(Dispatchers.IO) { db.patrolLogDao().getAllPatrolLogsList().forEach { db.patrolLogDao().update(it.copy(isSynced = false)) } }

    suspend fun resetJournalsSyncStatus() = withContext(Dispatchers.IO) { db.dailyJournalDao().getAllDailyJournals().first().forEach { db.dailyJournalDao().update(it.copy(isSynced = false)) } }

    suspend fun resetFloraFaunaSyncStatus() = withContext(Dispatchers.IO) { db.floraFaunaLogDao().getAllLogsList().forEach { db.floraFaunaLogDao().update(it.copy(isSynced = false)) } }

    suspend fun resetNaturalImpactsSyncStatus() = withContext(Dispatchers.IO) { db.naturalImpactLogDao().getAllLogsList().forEach { db.naturalImpactLogDao().update(it.copy(isSynced = false)) } }

    suspend fun markPolygonSynced(id: Long) = withContext(Dispatchers.IO) { val item = db.polygonDao().getById(id); if (item != null) db.polygonDao().update(item.copy(isSynced = true)) }

    suspend fun markPatrolSynced(id: Long) = withContext(Dispatchers.IO) { val item = db.patrolLogDao().getById(id); if (item != null) db.patrolLogDao().update(item.copy(isSynced = true)) }

    suspend fun markJournalSynced(id: Long) = withContext(Dispatchers.IO) { val item = db.dailyJournalDao().getById(id); if (item != null) db.dailyJournalDao().update(item.copy(isSynced = true)) }

    suspend fun markFloraFaunaSynced(id: Long) = withContext(Dispatchers.IO) { val item = db.floraFaunaLogDao().getById(id); if (item != null) db.floraFaunaLogDao().update(item.copy(isSynced = true)) }

    suspend fun markNaturalImpactSynced(id: Long) = withContext(Dispatchers.IO) { val item = db.naturalImpactLogDao().getById(id); if (item != null) db.naturalImpactLogDao().update(item.copy(isSynced = true)) }



    private fun writeLargeString(dos: java.io.DataOutputStream, str: String) {

        val bytes = str.toByteArray(Charsets.UTF_8)

        dos.writeInt(bytes.size)

        if (bytes.isNotEmpty()) {

            dos.write(bytes)

        }

    }



    private fun readLargeString(dis: java.io.DataInputStream): String {

        val len = dis.readInt()

        if (len <= 0) return ""

        val bytes = ByteArray(len)

        dis.readFully(bytes)

        return String(bytes, Charsets.UTF_8)

    }



    suspend fun cacheLayerFeatures(layer: GisLayerEntity, onProgress: (suspend (Int, Int) -> Unit)? = null) = withContext(Dispatchers.IO) {

        layerCacheMutex.withLock {

            if (deletedLayerIds.contains(layer.id) || db.gisLayerDao().getAllGisLayersList().none { it.id == layer.id }) {
                Log.i("SurveyRepository", "Skipping cacheLayerFeatures for deleted layer ${layer.name} (id=${layer.id})")
                return@withLock
            }

            val file = File(layer.filePath)

            val isExplicitWgs84 = layer.centralMeridian == 0.0 && (layer.zoneDegrees == 0 || layer.coordinateSystem.contains("WGS", ignoreCase = true))

            val cm = when {
                isExplicitWgs84 -> 0.0
                layer.centralMeridian > 0.0 -> layer.centralMeridian
                else -> prefs.vn2000CentralMeridian.let { if (it > 0.0) it else 105.0 }
            }

            val zd = when {
                isExplicitWgs84 -> 0
                layer.zoneDegrees > 0 -> layer.zoneDegrees
                else -> prefs.vn2000ZoneDegrees.let { if (it > 0) it else 6 }
            }

            if (!isExplicitWgs84 && layer.centralMeridian <= 0.0) {

                try { db.gisLayerDao().update(layer.copy(centralMeridian = cm, zoneDegrees = zd)) } catch (_: Throwable) {}

            }

            Log.d("SurveyRepository", "Caching layer ${layer.name} (${layer.fileType}) - START")

            

            if (!file.exists()) {

                Log.e("SurveyRepository", "File not found: ${layer.filePath}")

                return@withLock

            }



            featureCache.evictAll()

            layerFeaturesMemCache.remove(layer.id)

            db.gisFeatureDao().deleteByLayer(layer.id)



            // 0. Kiểm tra đọc tức thì từ lớp tạm Disk Cache và Proj4 nếu đã từng nạp

            val cachedEntities = loadGisDiskCache(context, file, layer.fileType, cm, zd, layer.id)

            if (cachedEntities != null && cachedEntities.isNotEmpty()) {

                Log.i("SurveyRepository", "Layer ${layer.name} loaded instantaneously from disk cache (${cachedEntities.size} objects)")

                val totalCached = cachedEntities.size

                for (i in cachedEntities.indices step 2000) {

                    val sub = cachedEntities.subList(i, kotlin.math.min(i + 2000, totalCached))

                    db.withTransaction {

                        db.gisFeatureDao().insertAll(sub)

                    }

                    onProgress?.invoke(kotlin.math.min(i + 2000, totalCached), totalCached)

                }

                return@withLock

            }

            

            var totalAdded = 0

            val chunk = mutableListOf<GisFeatureEntity>()

            val normalizedFeaturesList = mutableListOf<com.baoverung.app.data.model.GisFeature>()



            val insertChunk: suspend () -> Unit = {

                if (deletedLayerIds.contains(layer.id)) {

                    chunk.clear()

                    throw kotlinx.coroutines.CancellationException("Layer ${layer.id} deleted during caching")

                }

                if (chunk.isNotEmpty()) {

                    db.withTransaction {

                        db.gisFeatureDao().insertAll(chunk.toList())

                    }

                    totalAdded += chunk.size

                    chunk.clear()

                    onProgress?.invoke(totalAdded, totalAdded)

                }

            }



        val refNY = when {

            cm <= 104.5 -> 2400000.0 // Tây Bắc (Lào Cai, Lai Châu, Điện Biên)

            cm <= 106.0 -> 2300000.0 // Bắc Bộ (Hà Nội, Phú Thọ, Hải Phòng)

            cm <= 107.0 -> 2000000.0 // Bắc Trung Bộ (Thanh Hóa, Nghệ An, Hà Tĩnh)

            cm <= 108.0 -> 1750000.0 // Nam Trung Bộ (Quảng Nam, Đà Nẵng, Quảng Ngãi)

            cm <= 108.5 -> 1450000.0 // Tây Nguyên (Đắc Lắk, Gia Lai, Lâm Đồng)

            else -> 1200000.0       // Nam Bộ (TP.HCM, Cần Thơ, Kiên Giang)

        }



        val isHeavyLayerFile = file.length() > 8 * 1024 * 1024L || (
            layer.fileType.uppercase() in listOf("DGN", "DWG", "DXF") && file.length() > 2 * 1024 * 1024L
        ) || (
            layer.fileType.equals("TAB", ignoreCase = true) &&
            (file.parentFile?.listFiles()?.any { it.extension.equals("map", ignoreCase = true) && it.length() > 8 * 1024 * 1024L } == true)
        )

        val chunkThreshold = if (isHeavyLayerFile) 4000 else 1000
        val onFeat: suspend (GisFeature) -> Unit = { feat ->

            try {

                val processedPoints = feat.points.map { pt ->

                    if (pt.latitude > 1000.0 || pt.longitude > 1000.0 || Math.abs(pt.latitude) > 90.0 || Math.abs(pt.longitude) > 180.0) {

                        val rawX = Math.abs(pt.longitude)

                        val rawY = Math.abs(pt.latitude)

                        val eX = Math.min(rawX, rawY)

                        val nY = Math.max(rawX, rawY)

                        if (eX > 100000.0 || nY > 500000.0) {

                            val (lat, lon) = CoordinateSystemConverter.vn2000ToWgs84(eX, nY, cm, zd)

                            if (lat in 8.0..24.0 && lon in 100.0..115.0) GpsPoint(latitude = lat, longitude = lon)

                            else {

                                val localEX = 500000.0 + (eX % 100000.0)

                                val localNY = refNY + (nY % 100000.0)

                                val (lLat, lLon) = CoordinateSystemConverter.vn2000ToWgs84(localEX, localNY, cm, zd)

                                GpsPoint(latitude = lLat, longitude = lLon)

                            }

                        } else {

                            val localEX = 500000.0 + (eX % 100000.0)

                            val localNY = refNY + (nY % 100000.0)

                            val (lLat, lLon) = CoordinateSystemConverter.vn2000ToWgs84(localEX, localNY, cm, zd)

                            GpsPoint(latitude = lLat, longitude = lLon)

                        }

                    } else {

                        pt

                    }

                }



                val validPts = processedPoints.filter { it.latitude != 0.0 && it.longitude != 0.0 && Math.abs(it.latitude) <= 90.0 && Math.abs(it.longitude) <= 180.0 }

                if (validPts.isNotEmpty()) {

                    val minLat = validPts.minOf { it.latitude }

                    val maxLat = validPts.maxOf { it.latitude }

                    val minLon = validPts.minOf { it.longitude }

                    val maxLon = validPts.maxOf { it.longitude }



                    if (totalAdded < 5) {

                        Log.d("SurveyRepository", "Sample feature parsed: ID=${feat.id}, Type=${feat.shapeType}, Pts=${validPts.size}, Centroid=${(minLat+maxLat)/2},${(minLon+maxLon)/2}")

                    }



                    val featId = if (feat.id.isNullOrBlank()) "feat_${layer.id}_${System.currentTimeMillis()}_${totalAdded + chunk.size}" else feat.id

                    val shapeName = (feat.shapeType ?: com.baoverung.app.data.model.GisShapeType.POLYGON).name

                    val safeMinLat = if (minLat.isNaN()) 0.0 else minLat

                    val safeMaxLat = if (maxLat.isNaN()) 0.0 else maxLat

                    val safeMinLon = if (minLon.isNaN()) 0.0 else minLon

                    val safeMaxLon = if (maxLon.isNaN()) 0.0 else maxLon

                    val attrsJson = if (feat.attributes != null) formatAttributesToJson(feat.attributes) else "{}"



                    val normalizedFeat = feat.copy(

                        id = featId,

                        points = validPts,

                        minLat = safeMinLat, maxLat = safeMaxLat, minLon = safeMinLon, maxLon = safeMaxLon

                    )

                    // normalizedFeaturesList.add(normalizedFeat)



                    val serializedPoints = if (feat.holes.isNotEmpty()) {
                        val validHoles = feat.holes.mapNotNull { ring ->
                            val proc = ring.map { pt ->
                                if (pt.latitude > 1000.0 || pt.longitude > 1000.0 || Math.abs(pt.latitude) > 90.0 || Math.abs(pt.longitude) > 180.0) {
                                    val rawX = Math.abs(pt.longitude)
                                    val rawY = Math.abs(pt.latitude)
                                    val eX = Math.min(rawX, rawY)
                                    val nY = Math.max(rawX, rawY)
                                    if (eX > 100000.0 || nY > 500000.0) {
                                        val (lat, lon) = CoordinateSystemConverter.vn2000ToWgs84(eX, nY, cm, zd)
                                        if (lat in 8.0..24.0 && lon in 100.0..115.0) GpsPoint(latitude = lat, longitude = lon)
                                        else {
                                            val localEX = 500000.0 + (eX % 100000.0)
                                            val localNY = refNY + (nY % 100000.0)
                                            val (lLat, lLon) = CoordinateSystemConverter.vn2000ToWgs84(localEX, localNY, cm, zd)
                                            GpsPoint(latitude = lLat, longitude = lLon)
                                        }
                                    } else {
                                        val localEX = 500000.0 + (eX % 100000.0)
                                        val localNY = refNY + (nY % 100000.0)
                                        val (lLat, lLon) = CoordinateSystemConverter.vn2000ToWgs84(localEX, localNY, cm, zd)
                                        GpsPoint(latitude = lLat, longitude = lLon)
                                    }
                                } else pt
                            }.filter { it.latitude != 0.0 && it.longitude != 0.0 && Math.abs(it.latitude) <= 90.0 && Math.abs(it.longitude) <= 180.0 }
                            if (proc.size >= 3) proc else null
                        }
                        if (isHeavyLayerFile) {
                            formatGisPolygonWithHolesCompactJson(validPts, validHoles)
                        } else {
                            formatPolygonWithHolesToJson(validPts, validHoles)
                        }
                    } else {
                        if (isHeavyLayerFile) {
                            formatGisPointsCompactJson(validPts)
                        } else {
                            formatTrackPointsToJson(validPts)
                        }
                    }

                    chunk.add(GisFeatureEntity(

                        featureId = featId, 

                        layerId = layer.id, 

                        shapeType = shapeName, 

                        pointsJson = serializedPoints, 

                        attributesJson = attrsJson, 

                        minLat = safeMinLat, maxLat = safeMaxLat, minLon = safeMinLon, maxLon = safeMaxLon

                    ))

                    if (chunk.size >= chunkThreshold) {

                        coroutineContext.ensureActive()

                        insertChunk()

                    }

                }

            } catch (e: Exception) {

                Log.e("SurveyRepository", "Error adding feature to chunk: ${e.message}")

            }

        }



        try {

            val supportedNativeFormats = listOf(

                "TAB", "MIF", "SHP", "KML", "KMZ", "GEOJSON", "JSON", "GPX",

                "DXF", "DWG", "DGN", "GTP", "MBTILES", "WMS_TMS", "RASTER",

                "TIF", "TIFF", "JPG", "JPEG", "PNG"

            )

            val fType = layer.fileType.uppercase()

            if (fType == "DGN" || file.extension.equals("dgn", ignoreCase = true) || layer.filePath.endsWith(".dgn", ignoreCase = true) || layer.name.endsWith(".dgn", ignoreCase = true)) {

                // Đọc trực tiếp và phát luồng nhanh bằng DgnParser (hỗ trợ V8 qua POIFS/POIFS và V7)

                try {

                    com.baoverung.app.gis.DgnParser.parseDgnStreaming(file, layer.id, cm, zd, onProgress) { streamingFeat ->

                        onFeat(streamingFeat)

                    }

                } catch (t: Throwable) {

                    Log.w("SurveyRepository", "DgnParser streaming notice: ${t.message}")

                }

                // Nếu DgnParser chưa nạp được đối tượng nào, dự phòng bằng C++ Native GDAL OGR

                if (totalAdded + chunk.size == 0) {

                    Log.i("SurveyRepository", "DgnParser yielded 0 features for ${file.name}, trying Native GDAL OGR...")

                    try {

                        val nativeFeats = com.baoverung.app.gis.NativeGdalParser.readGisLayerNativeSafe(context, file.absolutePath, layer.id, cm, zd)

                        if (!nativeFeats.isNullOrEmpty()) {

                            Log.i("SurveyRepository", "Native GDAL loaded ${nativeFeats.size} DGN features for ${file.name}")

                            for (feat in nativeFeats) onFeat(feat)

                        }

                    } catch (t: Throwable) {

                        Log.e("SurveyRepository", "Native GDAL DGN fallback error: ${t.message}")

                    }

                }

            } else if (fType in listOf("DXF", "DWG")) {

                // Chuyển đổi và phát luồng trực tiếp bằng DxfParser (hỗ trợ DWG R14..R2024 qua BvrCadDgnNative)

                try {

                    com.baoverung.app.gis.DxfParser.parseDxfStreaming(file, layer.id, cm, zd, onProgress) { streamingFeat ->

                        onFeat(streamingFeat)

                    }

                } catch (t: Throwable) {

                    Log.w("SurveyRepository", "DxfParser streaming notice: ${t.message}")

                }

                // Nếu DxfParser chưa nạp được đối tượng nào, dự phòng bằng C++ Native GDAL OGR

                if (totalAdded + chunk.size == 0) {

                    Log.i("SurveyRepository", "DxfParser yielded 0 features for ${file.name}, trying Native GDAL OGR...")

                    try {

                        val nativeFeats = com.baoverung.app.gis.NativeGdalParser.readGisLayerNativeSafe(context, file.absolutePath, layer.id, cm, zd)

                        if (!nativeFeats.isNullOrEmpty()) {

                            Log.i("SurveyRepository", "Native GDAL loaded ${nativeFeats.size} CAD/DWG features for ${file.name}")

                            for (feat in nativeFeats) onFeat(feat)

                        }

                    } catch (t: Throwable) {

                        Log.e("SurveyRepository", "Native GDAL CAD/DWG fallback error: ${t.message}")

                    }

                }

            } else if (fType == "SHP") {

                if (isHeavyLayerFile) {
                    // Với file SHP dung lượng lớn (> 8 MB, như kk_daithanh.shp 42MB):
                    // Dùng trực tiếp C++17 mmap engine để nạp tức thì không đơ máy.
                    try {
                        val nativeFeats = com.baoverung.app.gis.NativeGdalParser.readGisLayerNativeSafe(context, file.absolutePath, layer.id, cm, zd)
                        if (!nativeFeats.isNullOrEmpty()) {
                            val totalCount = nativeFeats.size
                            var currentCount = 0
                            onProgress?.invoke(0, totalCount)
                            for (feat in nativeFeats) {
                                onFeat(feat)
                                currentCount++
                                if (currentCount % 50 == 0 || currentCount == totalCount) {
                                    onProgress?.invoke(currentCount, totalCount)
                                }
                            }
                        }
                    } catch (t: Throwable) {
                        Log.e("SurveyRepository", "Native C++17 mmap SHP read notice: ${t.message}")
                    }
                    if (totalAdded + chunk.size == 0) {
                        try {
                            com.baoverung.app.gis.ShapefileParser.parseShapefileStreaming(file, layer.id, cm, zd, onProgress) { streamingFeat ->
                                onFeat(streamingFeat)
                            }
                        } catch (t: Throwable) {
                            Log.w("SurveyRepository", "ShapefileParser fallback notice: ${t.message}")
                        }
                    }
                } else {
                    // Cơ chế nạp file SHP nhẹ (<= 8 MB) giữ nguyên 100%:
                    // Ưu tiên đọc trực tiếp bằng ShapefileParser chuyên dụng
                    try {
                        com.baoverung.app.gis.ShapefileParser.parseShapefileStreaming(file, layer.id, cm, zd, onProgress) { streamingFeat ->
                            onFeat(streamingFeat)
                        }
                    } catch (t: Throwable) {
                        Log.w("SurveyRepository", "ShapefileParser streaming notice: ${t.message}")
                    }

                    if (totalAdded + chunk.size == 0) {
                        try {
                            val nativeFeats = com.baoverung.app.gis.NativeGdalParser.readGisLayerNativeSafe(context, file.absolutePath, layer.id, cm, zd)
                            if (!nativeFeats.isNullOrEmpty()) {
                                for (feat in nativeFeats) onFeat(feat)
                            }
                        } catch (t: Throwable) {
                            Log.e("SurveyRepository", "Native GDAL SHP fallback error: ${t.message}")
                        }
                    }
                }

            } else if (fType == "KML" || fType == "KMZ" || file.extension.equals("kml", ignoreCase = true) || file.extension.equals("kmz", ignoreCase = true)) {
                // KML/KMZ luôn ở chuẩn quốc tế WGS-84 (lon, lat): ưu tiên KmlParser trực tiếp để không bị lệch trục/hệ chiếu
                try {
                    com.baoverung.app.gis.KmlParser.parseKmlOrKmzStreaming(file, layer.id, onProgress) { streamingFeat ->
                        onFeat(streamingFeat)
                    }
                } catch (t: Throwable) {
                    Log.w("SurveyRepository", "KmlParser streaming notice: ${t.message}")
                }
                if (totalAdded + chunk.size == 0) {
                    try {
                        val nativeFeats = com.baoverung.app.gis.NativeGdalParser.readGisLayerNativeSafe(context, file.absolutePath, layer.id, 0.0, 0)
                        if (!nativeFeats.isNullOrEmpty()) {
                            for (feat in nativeFeats) onFeat(feat)
                        }
                    } catch (t: Throwable) {
                        Log.e("SurveyRepository", "Native GDAL KML/KMZ fallback error: ${t.message}")
                    }
                }
            } else if (fType in listOf("GEOJSON", "JSON", "TOPOJSON", "ESRIJSON")) {
                val feats = GeoJsonParser.parseGeoJson(file, layer.id, cm, zd)
                val totalCount = feats.size
                onProgress?.invoke(0, totalCount)
                feats.forEachIndexed { idx, feat ->
                    onFeat(feat)
                    if ((idx + 1) % 50 == 0 || idx + 1 == totalCount) {
                        onProgress?.invoke(idx + 1, totalCount)
                    }
                }
            } else if (fType == "GPX") {
                val feats = GpxParser.parseGpx(file, layer.id)
                val totalCount = feats.size
                onProgress?.invoke(0, totalCount)
                feats.forEachIndexed { idx, feat ->
                    onFeat(feat)
                    if ((idx + 1) % 50 == 0 || idx + 1 == totalCount) {
                        onProgress?.invoke(idx + 1, totalCount)
                    }
                }
            } else if (fType in listOf("CSV", "TXT")) {
                val csvFeatures = file.inputStream().use { stream -> CsvGisParser.parseCsv(stream, layer.id) }
                val totalCount = csvFeatures.size
                onProgress?.invoke(0, totalCount)
                csvFeatures.forEachIndexed { idx, feat ->
                    onFeat(feat)
                    if ((idx + 1) % 50 == 0 || idx + 1 == totalCount) {
                        onProgress?.invoke(idx + 1, totalCount)
                    }
                }
            } else if (fType in supportedNativeFormats) {

                var nativeFeatures: List<GisFeature>? = null

                try {

                    nativeFeatures = com.baoverung.app.gis.NativeGdalParser.readGisLayerNativeSafe(context, file.absolutePath, layer.id, cm, zd)

                } catch (e: Throwable) {

                    Log.w("SurveyRepository", "Native GDAL layer read notice: ${e.message}")

                }



                if (nativeFeatures != null && nativeFeatures.isNotEmpty()) {

                    val totalCount = nativeFeatures.size

                    var currentCount = 0

                    onProgress?.invoke(0, totalCount)

                    for (feat in nativeFeatures) {

                        onFeat(feat)

                        currentCount++

                        if (currentCount % 50 == 0 || currentCount == totalCount) {

                            onProgress?.invoke(currentCount, totalCount)

                        }

                    }

                } else {

                    // Fallback to streaming parsers if native layer empty or produced 0 valid features

                    try {

                        when (fType) {

                            "TAB", "MIF" -> GdalMapInfoParser.parseMapInfoStreaming(context, file, layer.id, cm, zd, onProgress) { feat -> runBlocking { onFeat(feat) } }

                            "SHP" -> ShapefileParser.parseShapefileStreaming(file, layer.id, cm, zd, onProgress) { feat -> runBlocking { onFeat(feat) } }

                            "KML", "KMZ" -> KmlParser.parseKmlOrKmzStreaming(file, layer.id, onProgress) { feat -> runBlocking { onFeat(feat) } }

                            "CSV", "TXT" -> {

                                val csvFeatures = file.inputStream().use { stream -> CsvGisParser.parseCsv(stream, layer.id) }

                                for (feat in csvFeatures) { onFeat(feat) }

                            }

                            else -> for (feat in loadFeaturesFromLayer(layer)) { onFeat(feat) }

                        }

                    } catch (e: Throwable) {

                        Log.e("SurveyRepository", "Fallback streaming parser error: ${e.message}")

                    }

                }

            } else {

                for (feat in loadFeaturesFromLayer(layer)) { onFeat(feat) }

            }

        } catch (ce: kotlinx.coroutines.CancellationException) {

            Log.i("SurveyRepository", "Layer caching cancelled for ${layer.name}. Saving loaded features...")

            throw ce

        } catch (t: Throwable) {

            Log.e("SurveyRepository", "Critical error during layer caching: ${t.message}")

        } finally {

            kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {

                val isLayerDeleted = deletedLayerIds.contains(layer.id) ||
                    db.gisLayerDao().getAllGisLayersList().none { it.id == layer.id }

                if (isLayerDeleted) {

                    chunk.clear()

                    try { db.gisFeatureDao().deleteByLayer(layer.id) } catch (_: Throwable) {}

                    loadedLayerIds.remove(layer.id)

                    Log.i("SurveyRepository", "Discarded partial cache for deleted layer ${layer.name} (id=${layer.id})")

                } else {

                    try {

                        insertChunk()

                    } catch (_: Throwable) {}

                    normalizedFeaturesList.clear()

                    loadedLayerIds.add(layer.id)

                    val finalCount = db.gisFeatureDao().getCountByLayer(layer.id)

                    val extent = db.gisFeatureDao().getLayerExtent(layer.id)

                    Log.i("SurveyRepository", "Cache complete for layer ${layer.name}. Count: $finalCount, Extent: ${extent?.minLat},${extent?.minLon} to ${extent?.maxLat},${extent?.maxLon}")

                    if (finalCount > 0) {
                        try {
                            val allFeatures = db.gisFeatureDao().getFeaturesByLayer(layer.id)
                            saveGisDiskCache(context, file, layer.fileType, cm, zd, layer.coordinateSystem, allFeatures, layer.labelColumn, layerId = layer.id)
                        } catch (_: Throwable) {}
                    } else {
                        Log.w("SurveyRepository", "Layer ${layer.name} imported with 0 objects (retaining layer metadata).")
                    }

                }

            }

        }

        }

    }



    private fun getGisCacheFiles(context: Context, file: File, fileType: String, layerId: Long = 0L): Triple<File, File, File> {

        val layerDir = if (layerId > 0L) File(context.filesDir, "gis_cache/layer_$layerId") else null

        val cacheDir = File(context.filesDir, "gis_cache").apply { if (!exists()) mkdirs() }

        val baseName = file.nameWithoutExtension.replace(Regex("^gis_\\d+_"), "")

        val ext = fileType.lowercase()



        val cacheFile = if (layerDir != null && (File(layerDir, "${baseName}_${ext}_cache.bin").exists() || !File(cacheDir, "${baseName}_${ext}_cache.bin").exists())) {

            layerDir.mkdirs()

            File(layerDir, "${baseName}_${ext}_cache.bin")

        } else {

            File(cacheDir, "${baseName}_${ext}_cache.bin")

        }



        val proj4File = if (layerDir != null && (File(layerDir, "${baseName}_${ext}_proj4.json").exists() || !File(cacheDir, "${baseName}_${ext}_proj4.json").exists())) {

            layerDir.mkdirs()

            File(layerDir, "${baseName}_${ext}_proj4.json")

        } else {

            File(cacheDir, "${baseName}_${ext}_proj4.json")

        }



        val attrFile = if (layerDir != null) {

            layerDir.mkdirs()

            File(layerDir, "${baseName}_${ext}_attrs.json")

        } else {

            File(cacheDir, "${baseName}_${ext}_attrs.json")

        }



        return Triple(cacheFile, proj4File, attrFile)

    }



    private fun saveGisDiskCache(

        context: Context,

        file: File,

        fileType: String,

        cm: Double,

        zd: Int,

        coordSysName: String,

        entities: List<GisFeatureEntity>,

        labelColumn: String? = null,

        layerId: Long = 0L

    ) {

        try {

            val (cacheFile, proj4File, attrFile) = getGisCacheFiles(context, file, fileType, layerId)

            val cleanBaseName = file.nameWithoutExtension.replace(Regex("^gis_\\d+_"), "")

            val ext = fileType.lowercase()



            val attrColumns = LinkedHashSet<String>()

            val rowsArray = org.json.JSONArray()

            val memFeaturesList = ArrayList<GisFeature>(entities.size)



            for (ent in entities) {

                val attrs = parseAttributes(ent.attributesJson)

                attrColumns.addAll(attrs.keys)

                val pts = parseTrackPoints(ent.pointsJson)

                val centroid = if (pts.isNotEmpty()) GisAreaCalculator.calculateCentroid(pts) else GpsPoint((ent.minLat + ent.maxLat) / 2.0, (ent.minLon + ent.maxLon) / 2.0)



                val rObj = org.json.JSONObject()

                rObj.put("id", ent.featureId)

                rObj.put("lat", centroid.latitude)

                rObj.put("lon", centroid.longitude)

                val aObj = org.json.JSONObject()

                attrs.forEach { (k, v) -> aObj.put(k, v) }

                rObj.put("attrs", aObj)

                rowsArray.put(rObj)



                memFeaturesList.add(

                    GisFeature(

                        id = ent.featureId,

                        layerId = if (layerId > 0L) layerId else ent.layerId,

                        shapeType = parseShapeTypeSafe(ent.shapeType),

                        points = pts,

                        attributes = attrs,

                        minLat = ent.minLat,

                        maxLat = ent.maxLat,

                        minLon = ent.minLon,

                        maxLon = ent.maxLon,

                        centroidLat = centroid.latitude,

                        centroidLon = centroid.longitude,

                        holes = parseHoleRings(ent.pointsJson)

                    )

                )

            }



            val targetLayerId = if (layerId > 0L) layerId else entities.firstOrNull()?.layerId ?: 0L

            if (targetLayerId > 0L && memFeaturesList.isNotEmpty()) {

                layerFeaturesMemCache[targetLayerId] = memFeaturesList

            }



            val colsJsonArray = org.json.JSONArray()

            attrColumns.forEach { colsJsonArray.put(it) }



            // 1. Tệp proj4 / metadata JSON

            val proj4Json = org.json.JSONObject().apply {

                put("version", 3)

                put("layerId", targetLayerId)

                put("fileName", file.name)

                put("cleanBaseName", cleanBaseName)

                put("fileType", fileType)

                put("centralMeridian", cm)

                put("zoneDegrees", zd)

                put("coordinateSystem", coordSysName)

                put("proj4", "+proj=tmerc +lat_0=0 +lon_0=$cm +k=0.9999 +x_0=500000 +y_0=0 +ellps=WGS84 +units=m +no_defs")

                put("labelColumn", labelColumn ?: "")

                put("attributeColumns", colsJsonArray)

                put("featureCount", entities.size)

                put("timestamp", System.currentTimeMillis())

            }



            val tmpProj4 = File(proj4File.parentFile, "${proj4File.name}.tmp")

            tmpProj4.writeText(proj4Json.toString(2), Charsets.UTF_8)

            tmpProj4.renameTo(proj4File)



            // 2. Tệp attributes_cache.json lưu trọn vẹn bảng thuộc tính cho Attribute Table Viewer

            try {

                val attrRoot = org.json.JSONObject().apply {

                    put("layerId", targetLayerId)

                    put("fileName", file.name)

                    put("columns", colsJsonArray)

                    put("rows", rowsArray)

                }

                val tmpAttr = File(attrFile.parentFile, "${attrFile.name}.tmp")

                tmpAttr.writeText(attrRoot.toString(), Charsets.UTF_8)

                tmpAttr.renameTo(attrFile)

            } catch (_: Throwable) {}



            // 3. Tệp geometry_cache.bin lưu toàn bộ hình học và thuộc tính qua byte array nhị phân an toàn

            val tmpCache = File(cacheFile.parentFile, "${cacheFile.name}.tmp")

            java.io.DataOutputStream(java.io.BufferedOutputStream(java.io.FileOutputStream(tmpCache))).use { dos ->

                writeLargeString(dos, "BVR_CACHE_V8")

                dos.writeDouble(cm)

                dos.writeInt(zd)

                dos.writeInt(entities.size)

                for (ent in entities) {

                    writeLargeString(dos, ent.featureId)

                    writeLargeString(dos, ent.shapeType)

                    writeLargeString(dos, ent.pointsJson)

                    writeLargeString(dos, ent.attributesJson)

                    dos.writeDouble(ent.minLat)

                    dos.writeDouble(ent.maxLat)

                    dos.writeDouble(ent.minLon)

                    dos.writeDouble(ent.maxLon)

                }

                dos.flush()

            }

            tmpCache.renameTo(cacheFile)



            // Đồng bộ sang thư mục chứa tệp gốc nếu có quyền ghi

            try {

                val parentDir = file.parentFile

                if (parentDir != null && parentDir.canWrite()) {

                    val localCache = File(parentDir, "${cleanBaseName}_${ext}_cache.bin")

                    val localProj4 = File(parentDir, "${cleanBaseName}_${ext}_proj4.json")

                    if (localCache.absolutePath != cacheFile.absolutePath) {

                        cacheFile.copyTo(localCache, overwrite = true)

                        proj4File.copyTo(localProj4, overwrite = true)

                    }

                }

            } catch (_: Throwable) {}

        } catch (e: Throwable) {

            Log.w("SurveyRepository", "Failed to save GIS disk cache: ${e.message}")

        }

    }



    private fun loadGisDiskCache(

        context: Context,

        file: File,

        fileType: String,

        cm: Double,

        zd: Int,

        layerId: Long

    ): List<GisFeatureEntity>? {

        try {

            val (cacheFile, proj4File) = getGisCacheFiles(context, file, fileType, layerId)

            val cleanBaseName = file.nameWithoutExtension.replace(Regex("^gis_\\d+_"), "")

            val ext = fileType.lowercase()

            val fileToUse = if (cacheFile.exists() && proj4File.exists()) {

                Pair(cacheFile, proj4File)

            } else {

                val parentDir = file.parentFile

                val localCache = if (parentDir != null) File(parentDir, "${cleanBaseName}_${ext}_cache.bin") else null

                val localProj4 = if (parentDir != null) File(parentDir, "${cleanBaseName}_${ext}_proj4.json") else null

                if (localCache != null && localProj4 != null && localCache.exists() && localProj4.exists()) {

                    Pair(localCache, localProj4)

                } else null

            } ?: return null



            val pFile = fileToUse.second

            val cFile = fileToUse.first



            val json = org.json.JSONObject(pFile.readText())

            var cachedCm = json.optDouble("centralMeridian", 0.0)

            var cachedZd = json.optInt("zoneDegrees", 0)

            val savedLabelCol = json.optString("labelColumn", "").takeIf { it.isNotBlank() }



            val list = mutableListOf<GisFeatureEntity>()

            java.io.DataInputStream(java.io.BufferedInputStream(java.io.FileInputStream(cFile))).use { dis ->

                val firstHeader = try {

                    readLargeString(dis)

                } catch (_: Throwable) {

                    null

                }



                val size: Int

                val isV3 = firstHeader == "BVR_CACHE_V8"

                val isV2 = firstHeader == "BVR_CACHE_V2"



                if (isV3 || isV2) {

                    val headerCm = dis.readDouble()

                    val headerZd = dis.readInt()

                    if (cachedCm <= 0.0 && headerCm > 0.0) cachedCm = headerCm

                    if (cachedZd <= 0 && headerZd > 0) cachedZd = headerZd

                    size = dis.readInt()

                } else {

                    return null

                }



                for (i in 0 until size) {

                    val featureId = if (isV3) readLargeString(dis) else dis.readUTF()

                    val shapeType = if (isV3) readLargeString(dis) else dis.readUTF()

                    val pointsJson = if (isV3) readLargeString(dis) else dis.readUTF()

                    val attributesJson = if (isV3) readLargeString(dis) else dis.readUTF()

                    val minLat = dis.readDouble()

                    val maxLat = dis.readDouble()

                    val minLon = dis.readDouble()

                    val maxLon = dis.readDouble()

                    list.add(

                        GisFeatureEntity(

                            featureId = featureId,

                            layerId = layerId,

                            shapeType = shapeType,

                            pointsJson = pointsJson,

                            attributesJson = attributesJson,

                            minLat = minLat,

                            maxLat = maxLat,

                            minLon = minLon,

                            maxLon = maxLon

                        )

                    )

                }

            }



            if (list.isEmpty()) return null
            if (fileType.uppercase() in listOf("SHP", "TAB", "MIF") &&
                list.take(50).all { it.attributesJson.isBlank() || it.attributesJson == "[]" || it.attributesJson == "{}" }
            ) {
                Log.i("SurveyRepository", "Invalidating disk cache for ${file.name} because cached attributes are empty")
                return null
            }



            // Nếu người dùng thay đổi hệ chiếu (KTT / Múi chiếu): chuyển đổi trực tiếp tọa độ từ file tạm mà không cần đọc lại file gốc
            val needReproject = kotlin.math.abs(cachedCm - cm) > 0.001 || (zd != 0 && cachedZd != 0 && cachedZd != zd)
            val finalEntities = if (needReproject && cachedCm > 0.0 && cm > 0.0) {
                val oldZ = if (cachedZd > 0) cachedZd else 6
                val newZ = if (zd > 0) zd else 6
                Log.i("SurveyRepository", "Reprojecting temporary cache file from (CM=$cachedCm, ZD=$oldZ) to (CM=$cm, ZD=$newZ)")
                val reprojectedList = list.mapNotNull { ent ->
                    val oldPts = parseTrackPoints(ent.pointsJson)
                    if (oldPts.isEmpty()) return@mapNotNull null
                    val newPts = oldPts.map { pt ->
                        val (eX, nY) = CoordinateSystemConverter.wgs84ToVn2000(pt.latitude, pt.longitude, cachedCm, oldZ)
                        val (nLat, nLon) = CoordinateSystemConverter.vn2000ToWgs84(eX, nY, cm, newZ)
                        if (!nLat.isNaN() && !nLon.isNaN() && kotlin.math.abs(nLat) <= 90.0 && kotlin.math.abs(nLon) <= 180.0) {
                            GpsPoint(latitude = nLat, longitude = nLon)
                        } else {
                            pt
                        }
                    }
                    val minLat = newPts.minOf { it.latitude }
                    val maxLat = newPts.maxOf { it.latitude }
                    val minLon = newPts.minOf { it.longitude }
                    val maxLon = newPts.maxOf { it.longitude }
                    ent.copy(
                        pointsJson = formatTrackPointsToJson(newPts),
                        minLat = minLat,
                        maxLat = maxLat,
                        minLon = minLon,
                        maxLon = maxLon
                    )
                }
                if (reprojectedList.isNotEmpty()) {
                    val sysName = CoordinateSystemConverter.SYSTEMS.find { it.centralMeridian == cm && it.zoneDegrees == newZ }?.name
                        ?: "VN2000 (KTT $cm°)"
                    saveGisDiskCache(context, file, fileType, cm, newZ, sysName, reprojectedList, savedLabelCol, layerId = layerId)
                    reprojectedList
                } else {
                    return null
                }
            } else if (needReproject) {
                return null
            } else {
                list
            }

            // Nạp tức thì vào Memory Cache để các lần truy vấn tiếp theo đạt tốc độ 0ms
            val memFeatures = finalEntities.map { ent ->
                val pts = parseTrackPoints(ent.pointsJson)
                val centroid = if (pts.isNotEmpty()) GisAreaCalculator.calculateCentroid(pts) else GpsPoint((ent.minLat + ent.maxLat) / 2.0, (ent.minLon + ent.maxLon) / 2.0)
                GisFeature(
                    id = ent.featureId,
                    layerId = layerId,
                    shapeType = parseShapeTypeSafe(ent.shapeType),
                    points = pts,
                    attributes = parseAttributes(ent.attributesJson),
                    minLat = ent.minLat,
                    maxLat = ent.maxLat,
                    minLon = ent.minLon,
                    maxLon = ent.maxLon,
                    centroidLat = centroid.latitude,
                    centroidLon = centroid.longitude,
                    holes = parseHoleRings(ent.pointsJson)
                )
            }
            if (layerId > 0L && memFeatures.isNotEmpty()) {
                layerFeaturesMemCache[layerId] = memFeatures
            }

            return finalEntities

        } catch (e: Throwable) {

            Log.w("SurveyRepository", "Failed to load GIS disk cache: ${e.message}")

            return null

        }

    }



    private fun parseShapeTypeSafe(shapeTypeStr: String?): com.baoverung.app.data.model.GisShapeType {

        if (shapeTypeStr.isNullOrBlank()) return com.baoverung.app.data.model.GisShapeType.POLYGON

        val upper = shapeTypeStr.trim().uppercase()

        return try {

            when {

                upper.contains("POINT") -> com.baoverung.app.data.model.GisShapeType.POINT

                upper.contains("LINE") || upper.contains("PLINE") || upper.contains("PATH") || upper.contains("ARC") || upper.contains("TRACK") -> com.baoverung.app.data.model.GisShapeType.LINE

                else -> com.baoverung.app.data.model.GisShapeType.valueOf(upper)

            }

        } catch (_: Exception) {

            com.baoverung.app.data.model.GisShapeType.POLYGON

        }

    }



    suspend fun getFeaturesForLayer(layer: GisLayerEntity, forceReload: Boolean = false): List<GisFeature> = withContext(Dispatchers.IO) {
        if (!forceReload) {
            val mem = layerFeaturesMemCache[layer.id]
            if (mem != null && mem.isNotEmpty()) {
                return@withContext mem
            }
        }

        if (forceReload) {
            loadedLayerIds.add(layer.id)
            cacheLayerFeatures(layer)
        } else {
            // Wait if cacheLayerFeatures is currently running for this layer
            val countInitial = layerCacheMutex.withLock {
                val memLocked = layerFeaturesMemCache[layer.id]
                if (memLocked != null && memLocked.isNotEmpty()) {
                    return@withContext memLocked
                }
                db.gisFeatureDao().getCountByLayer(layer.id)
            }
            val needsTabRefresh = !loadedLayerIds.contains(layer.id) && (
                (layer.fileType.uppercase() in listOf("TAB", "DWG", "DXF") && run {
                    try {
                        val (cacheFile, _, _) = getGisCacheFiles(context, File(layer.filePath), layer.fileType, layer.id)
                        if (!cacheFile.exists()) true
                        else {
                            val isValid = java.io.DataInputStream(java.io.BufferedInputStream(java.io.FileInputStream(cacheFile))).use { dis ->
                                readLargeString(dis) == "BVR_CACHE_V8"
                            }
                            if (!isValid) cacheFile.delete()
                            !isValid
                        }
                    } catch (_: Throwable) { true }
                }) || (layer.fileType.equals("DGN", ignoreCase = true) && File(layer.filePath).length() > 2 * 1024 * 1024L && run {
                    try {
                        val (cacheFile, _, _) = getGisCacheFiles(context, File(layer.filePath), layer.fileType, layer.id)
                        if (cacheFile.exists() && cacheFile.length() > 25 * 1024 * 1024L) {
                            cacheFile.delete()
                            true
                        } else !cacheFile.exists()
                    } catch (_: Throwable) { true }
                })
            )
            if ((countInitial == 0 || needsTabRefresh) && !loadedLayerIds.contains(layer.id)) {
                loadedLayerIds.add(layer.id)
                cacheLayerFeatures(layer)
            }
        }

        val memAfter = layerFeaturesMemCache[layer.id]
        if (memAfter != null && memAfter.isNotEmpty()) {
            return@withContext memAfter
        }

        layerCacheMutex.withLock {
            val memLockedAfter = layerFeaturesMemCache[layer.id]
            if (memLockedAfter != null && memLockedAfter.isNotEmpty()) {
                return@withContext memLockedAfter
            }
            val count = db.gisFeatureDao().getCountByLayer(layer.id)
            if (count > 0) {
                val loaded = db.gisFeatureDao().getFeaturesByLayer(layer.id).map { entity -> 
                    val pts = parseTrackPoints(entity.pointsJson)
                    val centroid = if (pts.isNotEmpty()) GisAreaCalculator.calculateCentroid(pts) else GpsPoint((entity.minLat + entity.maxLat) / 2.0, (entity.minLon + entity.maxLon) / 2.0)
                    GisFeature(id = entity.featureId, layerId = entity.layerId, shapeType = parseShapeTypeSafe(entity.shapeType), points = pts, attributes = parseAttributes(entity.attributesJson), minLat = entity.minLat, maxLat = entity.maxLat, minLon = entity.minLon, maxLon = entity.maxLon, centroidLat = centroid.latitude, centroidLon = centroid.longitude, holes = parseHoleRings(entity.pointsJson)) 
                }
                if (loaded.isNotEmpty()) {
                    layerFeaturesMemCache[layer.id] = loaded
                }
                return@withContext loaded
            }
        }

        emptyList<GisFeature>()
    }



    suspend fun getLayerAttributeTable(layerId: Long): AttributeTableData = withContext(Dispatchers.IO) {

        val layer = db.gisLayerDao().getAllGisLayersList().find { it.id == layerId }

        val layerName = layer?.name ?: "Lớp $layerId"

        val fileType = layer?.fileType ?: ""

        val crs = layer?.coordinateSystem ?: ""



        val file = if (layer != null) File(layer.filePath) else File("")

        val (_, _, attrFile) = getGisCacheFiles(context, file, fileType, layerId)



        if (attrFile.exists()) {

            try {

                val jsonStr = attrFile.readText(Charsets.UTF_8)

                val root = org.json.JSONObject(jsonStr)

                val colsArray = root.optJSONArray("columns")

                val cols = mutableListOf<String>()

                if (colsArray != null) {

                    for (i in 0 until colsArray.length()) {

                        cols.add(colsArray.getString(i))

                    }

                }

                val rowsArray = root.optJSONArray("rows")

                val rows = mutableListOf<FeatureRowItem>()

                if (rowsArray != null) {

                    for (i in 0 until rowsArray.length()) {

                        val rowObj = rowsArray.getJSONObject(i)

                        val id = rowObj.optString("id", "")

                        val lat = rowObj.optDouble("lat", 0.0)

                        val lon = rowObj.optDouble("lon", 0.0)

                        val attrsObj = rowObj.optJSONObject("attrs")
                        val rawAttrsMap = linkedMapOf<String, String>()
                        if (attrsObj != null) {
                            val keys = attrsObj.keys()
                            while (keys.hasNext()) {
                                val k = keys.next()
                                rawAttrsMap[k] = attrsObj.optString(k, "")
                            }
                        }
                        val attrsMap = if (fileType.equals("KML", ignoreCase = true) || fileType.equals("KMZ", ignoreCase = true)) {
                            com.baoverung.app.gis.KmlParser.expandHtmlDescriptionAttributes(rawAttrsMap)
                        } else {
                            rawAttrsMap
                        }
                        rows.add(FeatureRowItem(id = id, centroidLat = lat, centroidLon = lon, attributes = attrsMap))
                    }
                }
                if (rows.isNotEmpty()) {
                    val effectiveCols = if (fileType.equals("KML", ignoreCase = true) || fileType.equals("KMZ", ignoreCase = true)) {
                        val expandedCols = LinkedHashSet<String>()
                        rows.forEach { expandedCols.addAll(it.attributes.keys) }
                        if (expandedCols.isNotEmpty()) expandedCols.toList() else cols
                    } else {
                        cols
                    }
                    return@withContext AttributeTableData(
                        layerId = layerId,
                        layerName = layerName,
                        fileType = fileType,
                        coordinateSystem = crs,
                        columns = effectiveCols,
                        rows = rows
                    )
                }

            } catch (e: Throwable) {

                Log.w("SurveyRepository", "Error reading attributes_cache.json: ${e.message}")

            }

        }



        // Fallback: Lấy trực tiếp từ memory cache hoặc DB

        val features = if (layer != null) getFeaturesForLayer(layer) else emptyList()

        val cols = LinkedHashSet<String>()

        val rows = features.map { feat ->
            val attrs = if (fileType.equals("KML", ignoreCase = true) || fileType.equals("KMZ", ignoreCase = true)) {
                com.baoverung.app.gis.KmlParser.expandHtmlDescriptionAttributes(feat.attributes)
            } else {
                feat.attributes
            }
            cols.addAll(attrs.keys)
            FeatureRowItem(
                id = feat.id,
                centroidLat = feat.centroidLat,
                centroidLon = feat.centroidLon,
                attributes = attrs
            )
        }

        val colsList = cols.toList()



        // Lưu tệp tạm để lần sau mở tức thì

        if (rows.isNotEmpty() && layer != null) {

            try {

                val root = org.json.JSONObject()

                val colsArray = org.json.JSONArray()

                colsList.forEach { colsArray.put(it) }

                root.put("columns", colsArray)

                val rowsArray = org.json.JSONArray()

                rows.take(5000).forEach { r ->

                    val rObj = org.json.JSONObject()

                    rObj.put("id", r.id)

                    rObj.put("lat", r.centroidLat)

                    rObj.put("lon", r.centroidLon)

                    val aObj = org.json.JSONObject()

                    r.attributes.forEach { (k, v) -> aObj.put(k, v) }

                    rObj.put("attrs", aObj)

                    rowsArray.put(rObj)

                }

                root.put("rows", rowsArray)

                attrFile.parentFile?.mkdirs()

                attrFile.writeText(root.toString(), Charsets.UTF_8)

            } catch (_: Throwable) {}

        }



        AttributeTableData(

            layerId = layerId,

            layerName = layerName,

            fileType = fileType,

            coordinateSystem = crs,

            columns = colsList,

            rows = rows

        )

    }



    suspend fun getFeaturesInBounds(layerId: Long, minLat: Double, maxLat: Double, minLon: Double, maxLon: Double): List<GisFeature> = withContext(Dispatchers.IO) { 

        val cacheKey = "${layerId}_${(minLat*100).toInt()}_${(maxLat*100).toInt()}_${(minLon*100).toInt()}_${(maxLon*100).toInt()}"

        featureCache.get(cacheKey)?.let { return@withContext it }



        var count = db.gisFeatureDao().getCountByLayer(layerId)

        if (count == 0 && !loadedLayerIds.contains(layerId)) {

            loadedLayerIds.add(layerId)

            val layer = db.gisLayerDao().getAllGisLayersList().find { it.id == layerId }

            if (layer != null) {

                cacheLayerFeatures(layer)

            }

        }



        val features = db.gisFeatureDao().getFeaturesInBounds(layerId, minLat, maxLat, minLon, maxLon).map { entity -> 

            val pts = parseTrackPoints(entity.pointsJson)

            val centroid = if (pts.isNotEmpty()) GisAreaCalculator.calculateCentroid(pts) else GpsPoint(0.0, 0.0)

            GisFeature(id = entity.featureId, layerId = entity.layerId, shapeType = parseShapeTypeSafe(entity.shapeType), points = pts, attributes = parseAttributes(entity.attributesJson), minLat = entity.minLat, maxLat = entity.maxLat, minLon = entity.minLon, maxLon = entity.maxLon, centroidLat = centroid.latitude, centroidLon = centroid.longitude) 

        } 

        

        if (features.isNotEmpty()) {

            featureCache.put(cacheKey, features)

        }

        features

    }



    suspend fun getLayerExtent(layerId: Long): com.baoverung.app.data.local.dao.ExtentResult? = withContext(Dispatchers.IO) {

        db.gisFeatureDao().getLayerExtent(layerId)

    }



    suspend fun getExtentForLayers(layerIds: List<Long>): com.baoverung.app.data.local.dao.ExtentResult? = withContext(Dispatchers.IO) {

        if (layerIds.isEmpty()) null else db.gisFeatureDao().getExtentForLayers(layerIds)

    }



    suspend fun searchFeaturesByAttribute(query: String, layerId: Long? = null): List<GisFeature> = withContext(Dispatchers.IO) {

        if (query.isBlank()) return@withContext emptyList()

        val entities = if (layerId != null) {

            db.gisFeatureDao().searchFeaturesByAttributeInLayer(layerId, query)

        } else {

            db.gisFeatureDao().searchFeaturesByAttribute(query)

        }

        entities.map { entity ->

            val pts = parseTrackPoints(entity.pointsJson)

            val centroid = if (pts.isNotEmpty()) GisAreaCalculator.calculateCentroid(pts) else GpsPoint(0.0, 0.0)

            GisFeature(

                id = entity.featureId,

                layerId = entity.layerId,

                shapeType = parseShapeTypeSafe(entity.shapeType),

                points = pts,

                attributes = parseAttributes(entity.attributesJson),

                minLat = entity.minLat,

                maxLat = entity.maxLat,

                minLon = entity.minLon,

                maxLon = entity.maxLon,

                centroidLat = centroid.latitude,

                centroidLon = centroid.longitude

            )

        }

    }



    suspend fun loadFeaturesFromLayer(layer: GisLayerEntity): List<GisFeature> = withContext(Dispatchers.IO) { 

        val file = File(layer.filePath)

        val cm = if (layer.centralMeridian > 0.0) layer.centralMeridian else prefs.vn2000CentralMeridian.let { if (it > 0.0) it else 105.0 }

        val zd = if (layer.zoneDegrees > 0) layer.zoneDegrees else prefs.vn2000ZoneDegrees.let { if (it > 0) it else 6 }

        if (layer.centralMeridian <= 0.0) {

            try { db.gisLayerDao().update(layer.copy(centralMeridian = cm, zoneDegrees = zd)) } catch (_: Throwable) {}

        }

        val list = mutableListOf<GisFeature>()



        // 0. Primary for SHP: ShapefileParser ensures raw DBF columns and no synthesized text

        // 0.1 Primary for DGN: DgnParser ensures direct V8/V7 streaming, text pairing, and FAMIS attributes
        if (layer.fileType.equals("DGN", ignoreCase = true) || file.extension.equals("dgn", ignoreCase = true) || layer.filePath.endsWith(".dgn", ignoreCase = true) || layer.name.endsWith(".dgn", ignoreCase = true)) {
            try {
                com.baoverung.app.gis.DgnParser.parseDgnStreaming(file, layer.id, cm, zd, null) { list.add(it) }
                if (list.isNotEmpty()) return@withContext list
            } catch (t: Throwable) {
                Log.w("SurveyRepository", "DgnParser load error: ${t.message}")
            }
        }


        if (layer.fileType.equals("SHP", ignoreCase = true)) {

            try {

                com.baoverung.app.gis.ShapefileParser.parseShapefileStreaming(file, layer.id, cm, zd, null) { list.add(it) }

                if (list.isNotEmpty()) return@withContext list

            } catch (t: Throwable) {

                Log.w("SurveyRepository", "ShapefileParser load error: ${t.message}")

            }

        }



        // 1. Primary: C++ Native GDAL engine for all offline GIS file formats

        try {

            val nativeFeats = com.baoverung.app.gis.NativeGdalParser.readGisLayerNativeSafe(context, file.absolutePath, layer.id, cm, zd)

            if (nativeFeats != null && nativeFeats.isNotEmpty()) {

                list.addAll(nativeFeats)

            }

        } catch (e: Throwable) {

            Log.w("SurveyRepository", "Native GDAL layer read error: ${e.message}")

        }



        if (list.isNotEmpty()) return@withContext list



        // 2. Fallback for CAD / GIS formats if C++ Native GDAL returns empty

        try {

            when (layer.fileType.uppercase()) { 

                "DGN" -> {

                    com.baoverung.app.gis.DgnParser.parseDgnStreaming(file, layer.id, cm, zd, null) { list.add(it) }

                }

                "SHP" -> {

                    ShapefileParser.parseShapefileStreaming(file, layer.id, cm, zd, null) { list.add(it) }

                }

                "KML", "KMZ" -> {

                    KmlParser.parseKmlOrKmzStreaming(file, layer.id, null) { list.add(it) }

                }

                "TAB" -> {

                    MapInfoTabParser.parseTabFileStreaming(file, layer.id, cm, zd, false, null) { list.add(it) }

                }

                "MIF" -> { 

                    MifParser.parseMifFileStreaming(file, layer.id, cm, zd, null) { list.add(it) }

                }

                "DXF", "DWG" -> {

                    com.baoverung.app.gis.DxfParser.parseDxfStreaming(file, layer.id, cm, zd, null) { list.add(it) }

                }

                "CSV", "TXT" -> file.inputStream().use { stream -> CsvGisParser.parseCsv(stream, layer.id).let { list.addAll(it) } }

                "GPX" -> GpxParser.parseGpx(file, layer.id).let { list.addAll(it) }

                "GEOJSON", "JSON", "TOPOJSON", "ESRIJSON" -> GeoJsonParser.parseGeoJson(file, layer.id, cm, zd).let { list.addAll(it) }

            }

        } catch (e: Throwable) {

            Log.e("SurveyRepository", "Fallback GIS parser error for ${file.name}: ${e.message}")

        }

        list

    }

    suspend fun getLayerFieldNames(layer: GisLayerEntity): List<String> = withContext(Dispatchers.IO) {

        try {

            // 1. Primary: Extract attribute keys directly from cached Room DB features

            val dbFeatures = db.gisFeatureDao().getFeaturesByLayer(layer.id)

            if (dbFeatures.isNotEmpty()) {

                val allKeys = mutableSetOf<String>()

                for (entity in dbFeatures.take(150)) {

                    val attrs = parseAttributes(entity.attributesJson)

                    allKeys.addAll(attrs.keys)

                }

                if (allKeys.isNotEmpty()) {

                    return@withContext allKeys.toList()

                }

            }



            // 2. Secondary: Read attributeColumns directly from temporary _proj4.json or _cache.bin file

            val file = File(layer.filePath)

            if (file.exists()) {

                val (_, proj4File) = getGisCacheFiles(context, file, layer.fileType, layer.id)

                if (proj4File.exists()) {

                    try {

                        val pJson = org.json.JSONObject(proj4File.readText())

                        val colsArr = pJson.optJSONArray("attributeColumns")

                        if (colsArr != null && colsArr.length() > 0) {

                            val cols = ArrayList<String>(colsArr.length())

                            for (i in 0 until colsArr.length()) {

                                val c = colsArr.optString(i)

                                if (c.isNotBlank()) cols.add(c)

                            }

                            val isStaleKmlCols = (layer.fileType.equals("KML", ignoreCase = true) || layer.fileType.equals("KMZ", ignoreCase = true)) &&
                                cols.any { it.equals("Mô tả", ignoreCase = true) || it.equals("description", ignoreCase = true) }
                            if (cols.isNotEmpty() && !isStaleKmlCols) return@withContext cols

                        }

                    } catch (_: Throwable) {}

                }

            }



            // 3. Fallback: Parse from file if layer features not yet cached in DB

            if (!file.exists()) return@withContext emptyList()

            when (layer.fileType.uppercase()) {

                "SHP" -> ShapefileParser.getFieldNames(file)

                "TAB" -> MapInfoTabParser.getFieldNames(file)

                "MIF" -> MifParser.getFieldNames(file)

                "DXF", "DWG", "DGN", "KML", "KMZ" -> {

                    loadFeaturesFromLayer(layer).take(100).flatMap { it.attributes.keys }.distinct()

                }

                else -> emptyList()

            }

        } catch (e: Exception) {

            emptyList()

        }

    }

    suspend fun getSampleAttributesForLayer(layer: GisLayerEntity): Map<String, String> = withContext(Dispatchers.IO) {
        try {
            val mem = layerFeaturesMemCache[layer.id]
            if (mem != null && mem.isNotEmpty()) {
                val sample = mutableMapOf<String, String>()
                for (feat in mem.take(30)) {
                    for ((k, v) in feat.attributes) {
                        if (k.isNotBlank() && v.isNotBlank() && v != "null" && !sample.containsKey(k)) {
                            sample[k] = v.trim()
                        }
                    }
                }
                if (sample.isNotEmpty()) return@withContext sample
            }
            val dbFeatures = db.gisFeatureDao().getFeaturesByLayer(layer.id)
            val sample = mutableMapOf<String, String>()
            for (entity in dbFeatures.take(30)) {
                val attrs = parseAttributes(entity.attributesJson)
                for ((k, v) in attrs) {
                    if (k.isNotBlank() && v.isNotBlank() && v != "null" && !sample.containsKey(k)) {
                        sample[k] = v.trim()
                    }
                }
            }
            sample
        } catch (_: Throwable) {
            emptyMap()
        }
    }

    suspend fun updateGisLayerCoordSys(id: Long, cm: Double, zd: Int) = withContext(Dispatchers.IO) { 
        val layer = db.gisLayerDao().getAllGisLayersList().find { it.id == id }
        if (layer != null) { 
            featureCache.evictAll()
            layerFeaturesMemCache.remove(layer.id)
            loadedLayerIds.remove(layer.id)
            val systemName = if (cm == 0.0) "WGS 84"
            else CoordinateSystemConverter.SYSTEMS.find { it.centralMeridian == cm && it.zoneDegrees == zd }?.name 
            ?: "VN2000 (KTT $cm°)"
            val updatedLayer = layer.copy(centralMeridian = cm, zoneDegrees = zd, coordinateSystem = systemName)
            db.gisLayerDao().update(updatedLayer)
            db.gisFeatureDao().deleteByLayer(id)
        } 
    }

    suspend fun toggleGisLayerVisibility(layer: GisLayerEntity) = withContext(Dispatchers.IO) { db.gisLayerDao().update(layer.copy(isVisible = !layer.isVisible)) }

    suspend fun updateGisLayerVisibility(id: Long, visible: Boolean) = withContext(Dispatchers.IO) { 

        val l = db.gisLayerDao().getAllGisLayersList().find { it.id == id }

        if (l != null && l.isVisible != visible) {

            db.gisLayerDao().update(l.copy(isVisible = visible))

        }

    }

    suspend fun deleteGisLayer(id: Long) = withContext(Dispatchers.IO) {

        deletedLayerIds.add(id)

        val l = db.gisLayerDao().getAllGisLayersList().find { it.id == id }

        fun cleanupLayerFilesAndDb() {
            if (l != null) {
                try {
                    val file = File(l.filePath)
                    val (cacheFile, proj4File, attrFile) = getGisCacheFiles(context, file, l.fileType, id)
                    if (cacheFile.exists()) cacheFile.delete()
                    if (proj4File.exists()) proj4File.delete()
                    if (attrFile.exists()) attrFile.delete()

                    val cleanBaseName = file.nameWithoutExtension.replace(Regex("^gis_\\d+_"), "")
                    val ext = l.fileType.lowercase()
                    file.parentFile?.let { parentDir ->
                        File(parentDir, "${cleanBaseName}_${ext}_cache.bin").takeIf { it.exists() }?.delete()
                        File(parentDir, "${cleanBaseName}_${ext}_proj4.json").takeIf { it.exists() }?.delete()
                        File(parentDir, "${cleanBaseName}_${ext}_attrs.json").takeIf { it.exists() }?.delete()
                    }

                    val layerDir = File(context.filesDir, "gis_cache/layer_$id")
                    if (layerDir.exists()) layerDir.deleteRecursively()
                } catch (_: Throwable) {}
            }
            layerFeaturesMemCache.remove(id)
            loadedLayerIds.remove(id)
            featureCache.evictAll()
        }

        cleanupLayerFilesAndDb()
        db.gisLayerDao().deleteById(id)
        db.gisFeatureDao().deleteByLayer(id)

        layerCacheMutex.withLock {
            cleanupLayerFilesAndDb()
            db.gisFeatureDao().deleteByLayer(id)
        }

    }

    suspend fun deleteGisFeature(layerId: Long, featureId: String) = withContext(Dispatchers.IO) {
        db.gisFeatureDao().deleteFeature(layerId, featureId)
        layerFeaturesMemCache.remove(layerId)
        featureCache.evictAll()
    }

    suspend fun updateGisLayerOpacity(layer: GisLayerEntity, opacity: Float) = withContext(Dispatchers.IO) { db.gisLayerDao().update(layer.copy(opacity = opacity)) }

    suspend fun updateGisLayerName(id: Long, name: String) = withContext(Dispatchers.IO) { val l = db.gisLayerDao().getAllGisLayersList().find { it.id == id }; if (l != null) { db.gisLayerDao().update(l.copy(name = name)) } }

    suspend fun updateGisLayerLabelColumn(id: Long, column: String?) = withContext(Dispatchers.IO) {

        val l = db.gisLayerDao().getAllGisLayersList().find { it.id == id }

        if (l != null) {

            featureCache.evictAll()
            layerFeaturesMemCache.remove(l.id)
            loadedLayerIds.remove(l.id)

            db.gisLayerDao().update(l.copy(labelColumn = column))

            // Đồng bộ trường nhãn vào file tạm _proj4.json để lưu giữ cấu hình nhãn trên lớp tạm

            try {
                val file = File(l.filePath)
                val (_, proj4File) = getGisCacheFiles(context, file, l.fileType, l.id)
                if (proj4File.exists()) {

                    val json = org.json.JSONObject(proj4File.readText())

                    json.put("labelColumn", column ?: "")

                    json.put("timestamp", System.currentTimeMillis())

                    proj4File.writeText(json.toString(2))

                }

            } catch (_: Throwable) {}

        }

    }

    suspend fun updateGisLayerPriority(id: Long, priority: Int) = withContext(Dispatchers.IO) { db.gisLayerDao().updatePriority(id, priority) }

    suspend fun updateGisLayerColors(id: Long, stroke: String, fill: String) = withContext(Dispatchers.IO) { val l = db.gisLayerDao().getAllGisLayersList().find { it.id == id }; if (l != null) { db.gisLayerDao().update(l.copy(strokeColorHex = stroke, fillColorHex = fill)) } }

    suspend fun updateGisLayerColorMode(id: Long, colorMode: String) = withContext(Dispatchers.IO) {

        val l = db.gisLayerDao().getAllGisLayersList().find { it.id == id }

        if (l != null) {

            db.gisLayerDao().update(l.copy(colorMode = colorMode))

        }

    }



    suspend fun updateGisLayerColorColumn(id: Long, column: String?) = withContext(Dispatchers.IO) {

        val l = db.gisLayerDao().getAllGisLayersList().find { it.id == id }

        if (l != null) {

            db.gisLayerDao().update(l.copy(colorColumn = column))

        }

    }



    suspend fun updateGisLayerStyle(

        id: Long,

        pointColor: String,

        pointSize: Float,

        strokeColor: String,

        strokeWidth: Float,

        strokeStyle: String,

        fillColor: String,

        opacity: Float,

        colorMode: String = "DEFAULT",

        colorColumn: String? = null

    ) = withContext(Dispatchers.IO) {

        val l = db.gisLayerDao().getAllGisLayersList().find { it.id == id }

        if (l != null) {

            db.gisLayerDao().update(l.copy(

                pointColorHex = pointColor,

                pointSize = pointSize,

                strokeColorHex = strokeColor,

                strokeWidth = strokeWidth,

                strokeStyle = strokeStyle,

                fillColorHex = fillColor,

                opacity = opacity,

                colorMode = colorMode,

                colorColumn = colorColumn

            ))

        }

    }

    

    private suspend fun checkLayerNameCollision(originalName: String): String {

        val layers = db.gisLayerDao().getAllGisLayersList()

        var candidate = originalName

        var counter = 1

        while (layers.any { it.name.equals(candidate, ignoreCase = true) }) {

            candidate = "$originalName ($counter)"

            counter++

        }

        return candidate

    }



    suspend fun addGisLayer(name: String, fileType: String, filePath: String, cm: Double = 105.0, zd: Int = 6, priority: Int = 0, labelColumn: String? = null): Long = withContext(Dispatchers.IO) { 

        val uniqueName = checkLayerNameCollision(name)

        val colors = listOf("#FF2E7D32", "#FF1976D2", "#FFD84315", "#FF7B1FA2", "#FFC2185B")

        val stroke = colors[(System.currentTimeMillis() % colors.size).toInt()]

        

        val isWgs = cm == 0.0 || fileType.uppercase() in listOf("KML", "KMZ", "GEOJSON", "GPX", "MBTILES", "RASTER")

        val systemName = if (isWgs) "WGS 84"

            else CoordinateSystemConverter.SYSTEMS.find { it.centralMeridian == cm && it.zoneDegrees == zd }?.name 

            ?: "VN2000 (KTT $cm)"

            

        val entity = GisLayerEntity(

            name = uniqueName, 

            fileType = fileType.uppercase(), 

            filePath = filePath, 

            isVisible = true, 

            opacity = 0.8f, 

            strokeColorHex = stroke, 

            strokeWidth = 2f,

            fillColorHex = "#00000000", 

            centralMeridian = if (isWgs) 0.0 else cm, 

            zoneDegrees = if (isWgs) 0 else zd, 

            coordinateSystem = systemName,

            priority = priority, 

            labelColumn = labelColumn

        )

        val newId = db.gisLayerDao().insert(entity)
        deletedLayerIds.remove(newId)
        newId

    }

    suspend fun importAssetLayer(assetName: String, layerName: String) = withContext(Dispatchers.IO) {

        try {

            val dest = File(context.filesDir, assetName)

            if (!dest.exists() || dest.length() == 0L) {

                context.assets.open(assetName).use { i -> FileOutputStream(dest).use { o -> i.copyTo(o) } }

            }

            val existing = db.gisLayerDao().getAllGisLayersList()

            if (existing.none { it.filePath == dest.absolutePath }) {

                addGisLayer(layerName, assetName.substringAfterLast(".").uppercase(), dest.absolutePath)

            }

            true

        } catch (e: Exception) {

            e.printStackTrace()

            false

        }

    }



    suspend fun savePatrolLog(
        incidentType: String,
        lat: Double,
        lon: Double,
        alt: Double,
        acc: Float,
        sat: Int,
        leader: String,
        vTime: String,
        vLoc: String,
        vName: String,
        vId: String,
        vAddr: String,
        vPhone: String,
        tools: String,
        persons: String,
        action: String,
        recs: String,
        notes: String,
        photo: String?,
        field: String = "Lâm nghiệp",
        logId: Long? = null,
        province: String = "",
        district: String = "",
        commune: String = "",
        forestOwner: String = "",
        compartment: String = "",
        subCompartment: String = "",
        plot: String = "",
        forestCategory: String = "",
        confiscatedVolume: String = "",
        legalBasis: String = "",
        signatureTeamPath: String = "",
        signatureViolatorPath: String = "",
        signatureCreatorPath: String = "",
        mapExtractPdfPath: String? = null
    ): Long = withContext(Dispatchers.IO) {
        val existing = if (logId != null) db.patrolLogDao().getById(logId) else null
        val safeLat = existing?.latitude ?: if (lat.isNaN() || lat.isInfinite()) 0.0 else lat
        val safeLon = existing?.longitude ?: if (lon.isNaN() || lon.isInfinite()) 0.0 else lon
        val safeAlt = existing?.altitude ?: if (alt.isNaN() || alt.isInfinite()) 0.0 else alt
        val safeAcc = existing?.accuracy ?: if (acc.isNaN() || acc.isInfinite()) 0f else acc
        val currentSys = CoordinateSystemConverter.getActiveSystem(prefs)
        val (rawVx, rawVy) = CoordinateSystemConverter.fromWgs84(safeLat, safeLon, currentSys)
        val vx = existing?.vn2000X ?: if (rawVx.isNaN() || rawVx.isInfinite()) 0.0 else rawVx
        val vy = existing?.vn2000Y ?: if (rawVy.isNaN() || rawVy.isInfinite()) 0.0 else rawVy
        val user = getUserSession()
        val entity = PatrolLogEntity(
            id = logId ?: 0L,
            incidentType = incidentType,
            discoveryTimeUtc = existing?.discoveryTimeUtc ?: System.currentTimeMillis(),
            latitude = safeLat,
            longitude = safeLon,
            altitude = safeAlt,
            vn2000X = vx,
            vn2000Y = vy,
            accuracy = safeAcc,
            satellitesCount = existing?.satellitesCount ?: sat,
            leaderName = leader,
            violationTime = vTime,
            violationLocation = vLoc,
            violatorName = vName,
            violatorIdCard = vId,
            violatorAddress = vAddr,
            violatorPhone = vPhone,
            confiscatedTools = tools,
            relatedPersons = persons,
            onSiteAction = action,
            onSiteRecordings = recs,
            notes = notes,
            photoPath = photo,
            violationField = field,
            userEmail = existing?.userEmail ?: user.email,
            isSentEmail = existing?.isSentEmail ?: false,
            displayColorHex = existing?.displayColorHex ?: prefs.incidentColor,
            province = province,
            district = district,
            commune = commune,
            forestOwner = forestOwner,
            compartment = compartment,
            subCompartment = subCompartment,
            plot = plot,
            forestCategory = forestCategory,
            confiscatedVolume = confiscatedVolume,
            legalBasis = legalBasis,
            iconType = existing?.iconType ?: "",
            signatureTeamPath = signatureTeamPath,
            signatureViolatorPath = signatureViolatorPath,
            signatureCreatorPath = signatureCreatorPath,
            mapExtractPdfPath = mapExtractPdfPath ?: (existing?.mapExtractPdfPath ?: "")
        )
        val finalId = if (logId != null) { db.patrolLogDao().update(entity); logId } else db.patrolLogDao().insert(entity)
        finalId
    }


    suspend fun saveFloraFaunaLog(
        lat: Double, lon: Double, alt: Double, acc: Float, sat: Int,
        officer: String, appearance: String, features: String, count: String,
        habitat: String, temp: String, humidity: String, canopy: String,
        surroundPlants: String, specimens: String, photo: String?, logId: Long? = null,
        vietnameseName: String = "", scientificName: String = "", protectionGroup: String = "",
        iucnStatus: String = "", treeHeight: String = "", diameterDbh: String = "",
        density: String = "", compartment: String = "", subCompartment: String = "",
        plot: String = "", forestCategory: String = "", forestOwner: String = "",
        notes: String = "",
        signatureReviewerPath: String = "",
        signatureCreatorPath: String = "",
        mapExtractPdfPath: String? = null
    ): Long = withContext(Dispatchers.IO) {
        val existing = if (logId != null) db.floraFaunaLogDao().getById(logId) else null
        val safeLat = existing?.latitude ?: if (lat.isNaN() || lat.isInfinite()) 0.0 else lat
        val safeLon = existing?.longitude ?: if (lon.isNaN() || lon.isInfinite()) 0.0 else lon
        val safeAlt = existing?.altitude ?: if (alt.isNaN() || alt.isInfinite()) 0.0 else alt
        val safeAcc = existing?.accuracy ?: if (acc.isNaN() || acc.isInfinite()) 0f else acc
        val currentSys = CoordinateSystemConverter.getActiveSystem(prefs)
        val (rawVx, rawVy) = CoordinateSystemConverter.fromWgs84(safeLat, safeLon, currentSys)
        val vx = existing?.vn2000X ?: if (rawVx.isNaN() || rawVx.isInfinite()) 0.0 else rawVx
        val vy = existing?.vn2000Y ?: if (rawVy.isNaN() || rawVy.isInfinite()) 0.0 else rawVy
        val user = getUserSession()
        val entity = FloraFaunaLogEntity(
            id = logId ?: 0L,
            officerName = officer,
            timestampUtc = existing?.timestampUtc ?: System.currentTimeMillis(),
            latitude = safeLat,
            longitude = safeLon,
            altitude = safeAlt,
            vn2000X = vx,
            vn2000Y = vy,
            accuracy = safeAcc,
            satellitesCount = existing?.satellitesCount ?: sat,
            appearanceDescription = appearance,
            features = features,
            count = count,
            habitatType = habitat,
            temperature = temp,
            humidity = humidity,
            canopyCover = canopy,
            surroundingPlants = surroundPlants,
            specimens = specimens,
            photoPath = photo,
            userEmail = existing?.userEmail ?: user.email,
            displayColorHex = existing?.displayColorHex ?: prefs.floraFaunaColor,
            vietnameseName = vietnameseName,
            scientificName = scientificName,
            protectionGroup = protectionGroup,
            iucnStatus = iucnStatus,
            treeHeight = treeHeight,
            diameterDbh = diameterDbh,
            density = density,
            compartment = compartment,
            subCompartment = subCompartment,
            plot = plot,
            iconType = existing?.iconType ?: "",
            forestCategory = forestCategory,
            forestOwner = forestOwner,
            notes = notes,
            signatureReviewerPath = signatureReviewerPath,
            signatureCreatorPath = signatureCreatorPath,
            mapExtractPdfPath = mapExtractPdfPath ?: (existing?.mapExtractPdfPath ?: "")
        )
        if (logId != null) { db.floraFaunaLogDao().update(entity); logId } else db.floraFaunaLogDao().insert(entity)
    }


    suspend fun saveNaturalImpactLog(
        lat: Double, lon: Double, alt: Double, acc: Float, sat: Int,
        officer: String, cause: String, otherCause: String, area: String,
        before: String, after: String, damage: String, time: String, photo: String?, logId: Long? = null,
        affectedAreaHa: Double = 0.0, impactType: String = "", fireSeverity: String = "",
        damagedForestType: String = "", compartment: String = "", subCompartment: String = "",
        plot: String = "", forestCategory: String = "", forestOwner: String = "",
        damageVolume: String = "", remediationProposal: String = "", notes: String = "",
        signatureReviewerPath: String = "",
        signatureCreatorPath: String = "",
        mapExtractPdfPath: String? = null
    ): Long = withContext(Dispatchers.IO) {
        val existing = if (logId != null) db.naturalImpactLogDao().getById(logId) else null
        val safeLat = existing?.latitude ?: if (lat.isNaN() || lat.isInfinite()) 0.0 else lat
        val safeLon = existing?.longitude ?: if (lon.isNaN() || lon.isInfinite()) 0.0 else lon
        val safeAlt = existing?.altitude ?: if (alt.isNaN() || alt.isInfinite()) 0.0 else alt
        val safeAcc = existing?.accuracy ?: if (acc.isNaN() || acc.isInfinite()) 0f else acc
        val currentSys = CoordinateSystemConverter.getActiveSystem(prefs)
        val (rawVx, rawVy) = CoordinateSystemConverter.fromWgs84(safeLat, safeLon, currentSys)
        val vx = existing?.vn2000X ?: if (rawVx.isNaN() || rawVx.isInfinite()) 0.0 else rawVx
        val vy = existing?.vn2000Y ?: if (rawVy.isNaN() || rawVy.isInfinite()) 0.0 else rawVy
        val user = getUserSession()
        val entity = NaturalImpactLogEntity(
            id = logId ?: 0L,
            officerName = officer,
            timestampUtc = existing?.timestampUtc ?: System.currentTimeMillis(),
            latitude = safeLat,
            longitude = safeLon,
            altitude = safeAlt,
            vn2000X = vx,
            vn2000Y = vy,
            accuracy = safeAcc,
            satellitesCount = existing?.satellitesCount ?: sat,
            cause = cause,
            otherCause = otherCause,
            affectedArea = area,
            affectedAreaHa = affectedAreaHa,
            statusBefore = before,
            statusAfter = after,
            resourceDamage = damage,
            occurrenceTime = time,
            photoPath = photo,
            userEmail = existing?.userEmail ?: user.email,
            displayColorHex = existing?.displayColorHex ?: prefs.naturalImpactColor,
            impactType = impactType,
            fireSeverity = fireSeverity,
            damagedForestType = damagedForestType,
            compartment = compartment,
            subCompartment = subCompartment,
            plot = plot,
            iconType = existing?.iconType ?: "",
            forestCategory = forestCategory,
            forestOwner = forestOwner,
            damageVolume = damageVolume,
            remediationProposal = remediationProposal,
            notes = notes,
            signatureReviewerPath = signatureReviewerPath,
            signatureCreatorPath = signatureCreatorPath,
            mapExtractPdfPath = mapExtractPdfPath ?: (existing?.mapExtractPdfPath ?: "")
        )
        if (logId != null) { db.naturalImpactLogDao().update(entity); logId } else db.naturalImpactLogDao().insert(entity)
    }



    suspend fun deletePatrolLog(id: Long) = withContext(Dispatchers.IO) {
        val log = db.patrolLogDao().getById(id)
        deleteLocalFilesOnDevice(log?.photoPath, id, listOf("bienban_suvu_", "baocao_ngay_suvu_", "BaoCao_SuVu_"))
        db.patrolLogDao().deleteById(id)
    }

    suspend fun deleteFloraFaunaLog(id: Long) = withContext(Dispatchers.IO) {
        val log = db.floraFaunaLogDao().getById(id)
        deleteLocalFilesOnDevice(log?.photoPath, id, listOf("phieughinhan_dongthucvat_"))
        db.floraFaunaLogDao().deleteById(id)
    }

    suspend fun deleteNaturalImpactLog(id: Long) = withContext(Dispatchers.IO) {
        val log = db.naturalImpactLogDao().getById(id)
        deleteLocalFilesOnDevice(log?.photoPath, id, listOf("phieughinhan_tacdongtn_"))
        db.naturalImpactLogDao().deleteById(id)
    }

    suspend fun updateWaypointColor(id: Long, color: String) = withContext(Dispatchers.IO) { val list = db.waypointDao().getAllWaypointsList(); val item = list.find { it.id == id }; if (item != null) db.waypointDao().update(item.copy(displayColorHex = color, isSynced = false)) }

    suspend fun updateWaypointStyle(id: Long, iconType: String, color: String) = withContext(Dispatchers.IO) {
        val list = db.waypointDao().getAllWaypointsList()
        val item = list.find { it.id == id }
        if (item != null) db.waypointDao().update(item.copy(iconType = iconType, displayColorHex = color, isSynced = false))
    }

    suspend fun updateWaypointTitle(id: Long, title: String) = withContext(Dispatchers.IO) { val list = db.waypointDao().getAllWaypointsList(); val item = list.find { it.id == id }; if (item != null) db.waypointDao().update(item.copy(title = title, isSynced = false)) }

    suspend fun updateTrackLogColor(id: Long, color: String) = withContext(Dispatchers.IO) { val item = db.trackLogDao().getById(id); if (item != null) db.trackLogDao().update(item.copy(displayColorHex = color, isSynced = false)) }

    suspend fun updateTrackLogTitle(id: Long, title: String) = withContext(Dispatchers.IO) { val item = db.trackLogDao().getById(id); if (item != null) db.trackLogDao().update(item.copy(title = title, isSynced = false)) }

    suspend fun updatePatrolLogColor(id: Long, color: String) = withContext(Dispatchers.IO) { val item = db.patrolLogDao().getById(id); if (item != null) db.patrolLogDao().update(item.copy(displayColorHex = color, isSynced = false)) }

    suspend fun updatePatrolLogStyle(id: Long, iconType: String, color: String) = withContext(Dispatchers.IO) {
        db.patrolLogDao().getById(id)?.let { db.patrolLogDao().update(it.copy(iconType = iconType, displayColorHex = color, isSynced = false)) }
    }

    suspend fun updateFloraFaunaColor(id: Long, color: String) = withContext(Dispatchers.IO) { val item = db.floraFaunaLogDao().getById(id); if (item != null) db.floraFaunaLogDao().update(item.copy(displayColorHex = color, isSynced = false)) }

    suspend fun updateFloraFaunaStyle(id: Long, iconType: String, color: String) = withContext(Dispatchers.IO) {
        db.floraFaunaLogDao().getById(id)?.let { db.floraFaunaLogDao().update(it.copy(iconType = iconType, displayColorHex = color, isSynced = false)) }
    }

    suspend fun updateNaturalImpactColor(id: Long, color: String) = withContext(Dispatchers.IO) { val item = db.naturalImpactLogDao().getById(id); if (item != null) db.naturalImpactLogDao().update(item.copy(displayColorHex = color, isSynced = false)) }

    suspend fun updateNaturalImpactStyle(id: Long, iconType: String, color: String) = withContext(Dispatchers.IO) {
        db.naturalImpactLogDao().getById(id)?.let { db.naturalImpactLogDao().update(it.copy(iconType = iconType, displayColorHex = color, isSynced = false)) }
    }

    suspend fun updatePatrolLogTitle(id: Long, title: String) = withContext(Dispatchers.IO) { val item = db.patrolLogDao().getById(id); if (item != null) db.patrolLogDao().update(item.copy(incidentType = title, isSynced = false)) }

    suspend fun updatePolygonColor(id: Long, color: String) = withContext(Dispatchers.IO) { val item = db.polygonDao().getById(id); if (item != null) db.polygonDao().update(item.copy(displayColorHex = color, isSynced = false)) }

    suspend fun updatePolygonTitle(id: Long, title: String) = withContext(Dispatchers.IO) { val item = db.polygonDao().getById(id); if (item != null) db.polygonDao().update(item.copy(title = title, isSynced = false)) }

    suspend fun updatePolygonPoints(id: Long, points: List<GpsPoint>) = withContext(Dispatchers.IO) {
        val validPoints = points.filter { !it.latitude.isNaN() && !it.longitude.isNaN() && !it.latitude.isInfinite() && !it.longitude.isInfinite() }
        if (validPoints.size < 3) return@withContext
        val item = db.polygonDao().getById(id) ?: return@withContext
        val rawCLat = validPoints.map { it.latitude }.average()
        val rawCLon = validPoints.map { it.longitude }.average()
        val cLat = if (rawCLat.isNaN() || rawCLat.isInfinite()) 0.0 else rawCLat
        val cLon = if (rawCLon.isNaN() || rawCLon.isInfinite()) 0.0 else rawCLon
        val currentSys = CoordinateSystemConverter.getActiveSystem(prefs)
        val (rawVx, rawVy) = CoordinateSystemConverter.fromWgs84(cLat, cLon, currentSys)
        val vx = if (rawVx.isNaN() || rawVx.isInfinite()) 0.0 else rawVx
        val vy = if (rawVy.isNaN() || rawVy.isInfinite()) 0.0 else rawVy
        val rawAreaSqM = GisAreaCalculator.calculatePolygonArea(validPoints)
        val areaSqM = if (rawAreaSqM.isNaN() || rawAreaSqM.isInfinite()) 0.0 else rawAreaSqM
        val areaHectares = areaSqM / 10000.0
        val rawPerim = GisAreaCalculator.calculatePolygonPerimeter(validPoints)
        val perimMeters = if (rawPerim.isNaN() || rawPerim.isInfinite()) 0.0 else rawPerim
        val newDesc = if (item.description.contains("[ĐÃ SỬA]")) item.description else (item.description + " [ĐÃ SỬA]").trim()
        val updated = item.copy(
            pointsJson = formatTrackPointsToJson(validPoints),
            description = newDesc,
            areaSquareMeters = areaSqM,
            areaHa = areaHectares,
            perimeterMeters = perimMeters,
            centroidLat = cLat,
            centroidLon = cLon,
            centroidVn2000X = vx,
            centroidVn2000Y = vy,
            isSynced = false
        )
        db.polygonDao().update(updated)
    }

    suspend fun updateTrackPoints(id: Long, points: List<GpsPoint>) = withContext(Dispatchers.IO) {
        val validPoints = points.filter { !it.latitude.isNaN() && !it.longitude.isNaN() }
        if (validPoints.size < 2) return@withContext
        val item = db.trackLogDao().getById(id) ?: return@withContext
        val rawDist = GisAreaCalculator.calculatePathLength(validPoints)
        val ptsJson = formatTrackPointsToJson(validPoints, true)
        val newTitle = if (item.title.contains("[ĐÃ SỬA]")) item.title else (item.title + " [ĐÃ SỬA]").trim()
        val updated = item.copy(
            title = newTitle,
            pointsJson = ptsJson,
            sampledPointsJson = ptsJson,
            category = "EDITED_LINE",
            totalDistanceMeters = rawDist,
            isSynced = false
        )
        db.trackLogDao().update(updated)
    }

    suspend fun updateWaypointLocation(id: Long, lat: Double, lon: Double) = withContext(Dispatchers.IO) {
        val item = db.waypointDao().getById(id) ?: return@withContext
        val currentSys = CoordinateSystemConverter.getActiveSystem(prefs)
        val (vx, vy) = CoordinateSystemConverter.fromWgs84(lat, lon, currentSys)
        val updated = item.copy(
            latitude = lat,
            longitude = lon,
            vn2000X = vx,
            vn2000Y = vy,
            isSynced = false
        )
        db.waypointDao().update(updated)
    }

    suspend fun updateDailyJournalColor(id: Long, color: String) = withContext(Dispatchers.IO) { db.dailyJournalDao().updateColor(id, color) }

    suspend fun updateAllTracksColor(color: String) = withContext(Dispatchers.IO) { val list = db.trackLogDao().getAllTrackLogsList(); for (t in list) if (t.category == "GPX" || t.category.isEmpty()) db.trackLogDao().update(t.copy(displayColorHex = color, isSynced = false)) }

    suspend fun updateAllLinesColor(color: String) = withContext(Dispatchers.IO) { val list = db.trackLogDao().getAllTrackLogsList(); for (t in list) if (t.category == "LINE") db.trackLogDao().update(t.copy(displayColorHex = color, isSynced = false)) }

    suspend fun updateAllPolygonsColor(color: String) = withContext(Dispatchers.IO) { val list = db.polygonDao().getAllPolygonsList(); for (p in list) db.polygonDao().update(p.copy(displayColorHex = color, isSynced = false)) }

    suspend fun updateAllIncidentsColor(color: String) = withContext(Dispatchers.IO) { val list = db.patrolLogDao().getAllPatrolLogsList(); for (p in list) db.patrolLogDao().update(p.copy(displayColorHex = color, isSynced = false)) }

    suspend fun updateAllFloraFaunaColor(color: String) = withContext(Dispatchers.IO) { val list = db.floraFaunaLogDao().getAllLogsList(); for (l in list) db.floraFaunaLogDao().update(l.copy(displayColorHex = color, isSynced = false)) }

    suspend fun updateAllNaturalImpactColor(color: String) = withContext(Dispatchers.IO) { val list = db.naturalImpactLogDao().getAllLogsList(); for (l in list) db.naturalImpactLogDao().update(l.copy(displayColorHex = color, isSynced = false)) }

    suspend fun updateAllWaypointsColor(color: String) = withContext(Dispatchers.IO) { val wps = db.waypointDao().getAllWaypointsList(); for (wp in wps) if (wp.photoPath.isNullOrEmpty()) db.waypointDao().update(wp.copy(displayColorHex = color, isSynced = false)) }

    suspend fun updateAllImagesColor(color: String) = withContext(Dispatchers.IO) { val wps = db.waypointDao().getAllWaypointsList(); for (wp in wps) if (!wp.photoPath.isNullOrEmpty()) db.waypointDao().update(wp.copy(displayColorHex = color, isSynced = false)) }

    suspend fun savePolygon(

        title: String,

        description: String,

        points: List<GpsPoint>,

        compartment: String = "",

        subCompartment: String = "",

        plot: String = "",

        forestCategory: String = "",

        landTypeCode: String = "",

        forestOwner: String = "",

        province: String = "",

        district: String = "",

        commune: String = ""

    ): Long = withContext(Dispatchers.IO) {

        val validPoints = points.filter { !it.latitude.isNaN() && !it.longitude.isNaN() && !it.latitude.isInfinite() && !it.longitude.isInfinite() }

        if (validPoints.size < 3) return@withContext 0L

        val user = getUserSession()

        val rawCLat = validPoints.map { it.latitude }.average()

        val rawCLon = validPoints.map { it.longitude }.average()

        val cLat = if (rawCLat.isNaN() || rawCLat.isInfinite()) 0.0 else rawCLat

        val cLon = if (rawCLon.isNaN() || rawCLon.isInfinite()) 0.0 else rawCLon

        val currentSys = CoordinateSystemConverter.getActiveSystem(prefs)

        val (rawVx, rawVy) = CoordinateSystemConverter.fromWgs84(cLat, cLon, currentSys)

        val vx = if (rawVx.isNaN() || rawVx.isInfinite()) 0.0 else rawVx

        val vy = if (rawVy.isNaN() || rawVy.isInfinite()) 0.0 else rawVy

        val rawAreaSqM = GisAreaCalculator.calculatePolygonArea(validPoints)

        val areaSqM = if (rawAreaSqM.isNaN() || rawAreaSqM.isInfinite()) 0.0 else rawAreaSqM

        val areaHectares = areaSqM / 10000.0

        val rawPerim = GisAreaCalculator.calculatePolygonPerimeter(validPoints)

        val perimMeters = if (rawPerim.isNaN() || rawPerim.isInfinite()) 0.0 else rawPerim

        val entity = PolygonEntity(

            title = title,

            description = description,

            pointsJson = formatTrackPointsToJson(validPoints),

            areaSquareMeters = areaSqM,

            areaHa = areaHectares,

            perimeterMeters = perimMeters,

            centroidLat = cLat,

            centroidLon = cLon,

            centroidVn2000X = vx,

            centroidVn2000Y = vy,

            userEmail = user.email.ifEmpty { "nguyenbahung.ctdt@gmail.com" },

            displayColorHex = prefs.polygonBoundaryColor,

            compartment = compartment,

            subCompartment = subCompartment,

            plot = plot,

            forestCategory = forestCategory,

            landTypeCode = landTypeCode,

            forestOwner = forestOwner,

            province = province,

            district = district,

            commune = commune

        )

        db.polygonDao().insert(entity)

    }

    suspend fun deletePolygon(id: Long) = withContext(Dispatchers.IO) {
        deleteLocalFilesOnDevice(null, id, listOf("vungkiemtra_", "Vung_"))
        db.polygonDao().deleteById(id)
    }

    suspend fun saveDailyJournal(
        date: String,
        content: String,
        notes: String,
        weather: String = "",
        team: String = "",
        compartment: String = "",
        color: String = "#FF1976D2",
        editId: Long? = null,
        province: String = "",
        district: String = "",
        commune: String = "",
        forestOwner: String = "",
        patrolRoute: String = "",
        fireRiskLevel: String = "",
        forestCompartment: String = "",
        subCompartment: String = "",
        plot: String = "",
        forestCategory: String = "",
        workVolume: String = "",
        mapExtractPdfPath: String? = null
    ): Long = withContext(Dispatchers.IO) {
        val user = getUserSession()
        val existing = (editId?.let { db.dailyJournalDao().getById(it) }) ?: db.dailyJournalDao().getByDate(date)
        val entity = DailyJournalEntity(
            id = existing?.id ?: 0L,
            dateStr = date,
            timestampUtc = existing?.timestampUtc ?: System.currentTimeMillis(),
            content = content,
            notes = notes,
            userEmail = existing?.userEmail ?: user.email,
            linkedDataJson = getLinkedDataSummaryForDate(date),
            weather = weather,
            patrolTeam = team,
            patrolCompartment = compartment,
            displayColorHex = color,
            province = province,
            district = district,
            commune = commune,
            forestOwner = forestOwner,
            patrolRoute = patrolRoute,
            fireRiskLevel = fireRiskLevel,
            mapExtractPdfPath = mapExtractPdfPath ?: (existing?.mapExtractPdfPath ?: ""),
            compartment = forestCompartment,
            subCompartment = subCompartment,
            plot = plot,
            forestCategory = forestCategory,
            workVolume = workVolume
        )
        if (existing != null) { db.dailyJournalDao().update(entity); existing.id } else db.dailyJournalDao().insert(entity)
    }

    suspend fun getDailyJournalById(id: Long) = withContext(Dispatchers.IO) { db.dailyJournalDao().getById(id) }

    suspend fun deleteDailyJournal(id: Long) = withContext(Dispatchers.IO) { db.dailyJournalDao().deleteById(id) }

    suspend fun queueEmailReport(subject: String, body: String, attachmentPath: String?) = withContext(Dispatchers.IO) { db.emailQueueDao().insert(EmailQueueEntity(recipientEmail = prefs.defaultRecipientEmail, senderEmail = getUserSession().email.ifEmpty { "nguyenbahung.ctdt@gmail.com" }, subject = subject, body = body, attachmentPath = attachmentPath, createdAtUtc = System.currentTimeMillis())) }

    suspend fun markEmailSent(id: Long) = withContext(Dispatchers.IO) { val list = db.emailQueueDao().getPendingEmailsList(); val item = list.find { it.id == id }; if (item != null) db.emailQueueDao().update(item.copy(isSent = true)) }

    suspend fun getLinkedDataSummaryForDate(date: String): String = withContext(Dispatchers.IO) {

        val sdf = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault())

        val waypoints = db.waypointDao().getAllWaypointsList().filter { sdf.format(java.util.Date(it.timestampUtc)) == date }

        val tracks = db.trackLogDao().getAllTrackLogsList().filter { sdf.format(java.util.Date(it.startTimeUtc)) == date }

        val patrols = db.patrolLogDao().getAllPatrolLogsList().filter { sdf.format(java.util.Date(it.discoveryTimeUtc)) == date }

        val polygons = db.polygonDao().getAllPolygonsList().filter { sdf.format(java.util.Date(it.timestampUtc)) == date }

        val floraFauna = db.floraFaunaLogDao().getAllLogsList().filter { sdf.format(java.util.Date(it.timestampUtc)) == date }

        val impacts = db.naturalImpactLogDao().getAllLogsList().filter { sdf.format(java.util.Date(it.timestampUtc)) == date }



        val sb = StringBuilder()

        if (waypoints.isNotEmpty()) { sb.append("📍 ĐIỂM (${waypoints.size}):\n"); waypoints.forEach { sb.append("- ${it.title}\n") } }

        if (tracks.isNotEmpty()) { sb.append("\n\uD83D\uDEE3️ TRACKLOG (${tracks.size}):\n"); tracks.forEach { sb.append("- ${it.title}\n") } }

        if (polygons.isNotEmpty()) { sb.append("\n📐 VÙNG (${polygons.size}):\n"); polygons.forEach { sb.append("- ${it.title}\n") } }

        if (patrols.isNotEmpty()) { sb.append("\n📑 SỰ VỤ (${patrols.size}):\n"); patrols.forEach { sb.append("- ${it.incidentType}\n") } }

        if (floraFauna.isNotEmpty()) { sb.append("\n🌿 ĐỘNG THỰC VẬT (${floraFauna.size}):\n"); floraFauna.forEach { sb.append("- ${it.appearanceDescription}\n") } }

        if (impacts.isNotEmpty()) { sb.append("\n⚠️ TÁC ĐỘNG TN (${impacts.size}):\n"); impacts.forEach { sb.append("- ${if(it.cause=="Khác") it.otherCause else it.cause}\n") } }

        sb.toString()

    }

    suspend fun exportFilteredDailyReportPackage(
        waypoints: List<WaypointEntity>,
        tracks: List<TrackLogEntity>,
        patrols: List<PatrolLogEntity>,
        polygons: List<PolygonEntity>,
        date: String,
        floraFauna: List<FloraFaunaLogEntity>? = null,
        impacts: List<NaturalImpactLogEntity>? = null,
        journal: DailyJournalEntity? = null
    ): FullReportPackage = withContext(Dispatchers.IO) {
        val cleanWaypoints = waypoints.filter { !isEditedWaypointRecord(it) }
        val cleanTracks = tracks.filter { !isEditedTrackRecord(it) }
        val cleanPatrols = patrols.filter { !isEditedPatrolRecord(it) }
        val cleanPolygons = polygons.filter { !isEditedPolygonRecord(it) }
        val dir = getExportDirectory()
        val user = getUserSession()
        val report = File(dir, ReportNamingHelper.dailyReportWord(user.displayName, date))

        val activeSystemId = prefs.activeCoordinateSystem
        val systemName = CoordinateSystemConverter.SYSTEMS.find { it.id == activeSystemId }?.name ?: activeSystemId

        val sdfYmd = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault())
        val sdfDmy = java.text.SimpleDateFormat("dd/MM/yyyy", java.util.Locale.getDefault())
        fun matchesDate(timestamp: Long): Boolean {
            val d = java.util.Date(timestamp)
            val strYmd = sdfYmd.format(d)
            val strDmy = sdfDmy.format(d)
            val normInput = date.replace("/", "-")
            return strYmd == normInput || strDmy == date || strYmd == date || strDmy.replace("/", "-") == normInput
        }

        val ffLogs = floraFauna ?: try { db.floraFaunaLogDao().getAllLogsList().filter { matchesDate(it.timestampUtc) } } catch (e: Throwable) { emptyList() }
        val niLogs = impacts ?: try { db.naturalImpactLogDao().getAllLogsList().filter { matchesDate(it.timestampUtc) } } catch (e: Throwable) { emptyList() }
        val dayJournal = journal ?: try { db.dailyJournalDao().getAllDailyJournalsList().find { it.dateStr == date || matchesDate(it.timestampUtc) } } catch (e: Throwable) { null }

        val unifiedGpx = File(dir, "KhaoSat_${ReportNamingHelper.cleanOfficerName(user.displayName)}_${ReportNamingHelper.formatDate(date)}.gpx")
        val gpxs = mutableListOf<File>()
        try {
            com.baoverung.app.gis.SpatialExportHelper.exportComprehensiveDailyGpx(
                outputFile = unifiedGpx,
                officerName = user.displayName,
                dateLabel = date,
                waypoints = cleanWaypoints,
                trackLogs = cleanTracks,
                polygons = cleanPolygons,
                patrols = cleanPatrols,
                floraFauna = ffLogs,
                impacts = niLogs
            )
            if (unifiedGpx.exists()) gpxs.add(unifiedGpx)
        } catch (e: Throwable) { e.printStackTrace() }

        val words = mutableListOf<File>()
        cleanPatrols.forEach { 
            try {
                val f = File(dir, ReportNamingHelper.patrolWord(user.displayName, date, it.id))
                WordExportHelper.exportPatrolLogToWord(context, it, systemName, user.unit, departmentName = user.department, email = user.email, phone = user.phoneNumber, outputFile = f)?.let { words.add(it) }
            } catch (e: Throwable) { e.printStackTrace() }
        }

        ffLogs.forEach { 
            try {
                val f = File(dir, ReportNamingHelper.floraFaunaWord(user.displayName, date, it.id))
                WordExportHelper.exportFloraFaunaLogToWord(context, it, systemName, user.unit, departmentName = user.department, email = user.email, phone = user.phoneNumber, outputFile = f)?.let { words.add(it) }
            } catch (e: Throwable) { e.printStackTrace() }
        }

        niLogs.forEach { 
            try {
                val f = File(dir, ReportNamingHelper.naturalImpactWord(user.displayName, date, it.id))
                WordExportHelper.exportNaturalImpactLogToWord(context, it, systemName, user.unit, departmentName = user.department, email = user.email, phone = user.phoneNumber, outputFile = f)?.let { words.add(it) }
            } catch (e: Throwable) { e.printStackTrace() }
        }

        if (dayJournal != null) {
            try {
                val f = File(dir, ReportNamingHelper.dailyJournalWord(user.displayName, date))
                WordExportHelper.exportDailyJournalToWord(context, dayJournal, systemName, user.displayName, user.unit, departmentName = user.department, email = user.email, phone = user.phoneNumber, outputFile = f)?.let { words.add(it) }
            } catch (e: Throwable) { e.printStackTrace() }
        }

        val photoFiles = PhotoAttachmentScanner.scanRelatedPhotosForDate(
            context = context,
            dateStr = date,
            waypoints = cleanWaypoints,
            patrols = cleanPatrols,
            floraFauna = ffLogs,
            impacts = niLogs
        )

        try {
            WordExportHelper.exportComprehensiveDailyReportToWord(
                context = context,
                dateStr = date,
                officerName = user.displayName,
                unitName = user.unit,
                departmentName = user.department,
                email = user.email,
                phone = user.phoneNumber,
                systemName = systemName,
                waypoints = cleanWaypoints,
                tracks = cleanTracks,
                polygons = cleanPolygons,
                patrols = cleanPatrols,
                ffLogs = ffLogs,
                niLogs = niLogs,
                journal = dayJournal,
                outputFile = report
            )
        } catch (e: Throwable) { e.printStackTrace() }

        val extractPdfFiles = com.baoverung.app.util.MapExtractAttachmentHelper.collectExtractPdfsForJournals(
            context = context,
            patrols = cleanPatrols,
            floraFauna = ffLogs,
            impacts = niLogs,
            journal = dayJournal
        )

        val all = mutableListOf<File>()
        if (report.exists()) all.add(report)
        all.addAll(gpxs); all.addAll(words); all.addAll(photoFiles)
        extractPdfFiles.forEach { pdf ->
            if (all.none { it.name.equals(pdf.name, ignoreCase = true) }) {
                all.add(pdf)
            }
        }

        val totalBytes = all.sumOf { it.length() }
        val zipFile = if (totalBytes > 10 * 1024 * 1024) {
            try {
                ZipExporter.createZipFile(all, File(dir, ReportNamingHelper.dailyReportZip(user.displayName, date)).absolutePath)
            } catch (e: Throwable) { null }
        } else null

        FullReportPackage(report, gpxs, photoFiles, all, zipFile, extractPdfFiles)
    }

    private fun isEditedWaypointRecord(wp: WaypointEntity): Boolean {
        return wp.title.trim().endsWith("Đã sửa", ignoreCase = true) ||
            wp.title.contains("[ĐÃ SỬA]", ignoreCase = true) ||
            wp.description.contains("[ĐÃ SỬA]", ignoreCase = true) ||
            wp.description.contains("Đã sửa", ignoreCase = true)
    }

    private fun isEditedTrackRecord(tr: TrackLogEntity): Boolean {
        return tr.title.trim().endsWith("Đã sửa", ignoreCase = true) ||
            tr.title.contains("Đã sửa", ignoreCase = true) ||
            tr.title.startsWith("GIS_") ||
            tr.category == "EDITED_LINE" ||
            tr.category == "EDITED_GIS_LINE"
    }

    private fun isEditedPolygonRecord(py: PolygonEntity): Boolean {
        return py.title.trim().endsWith("Đã sửa", ignoreCase = true) ||
            py.title.contains("Đã sửa", ignoreCase = true) ||
            py.title.startsWith("GIS_") ||
            py.description.contains("Đã sửa", ignoreCase = true) ||
            py.description.contains("[ĐÃ SỬA]", ignoreCase = true) ||
            py.description.contains("Dữ liệu sửa từ GIS", ignoreCase = true)
    }

    private fun isEditedPatrolRecord(pt: PatrolLogEntity): Boolean {
        return pt.incidentType.trim().endsWith("Đã sửa", ignoreCase = true) ||
            pt.incidentType.contains("Đã sửa", ignoreCase = true) ||
            pt.notes.contains("[ĐÃ SỬA]", ignoreCase = true)
    }

    suspend fun exportFullDailyReportPackage(): FullReportPackage = withContext(Dispatchers.IO) {
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault()).format(java.util.Date())
        val start = getStartOfDayTimestamp()
        val waypoints = try { db.waypointDao().getAllWaypointsList().filter { it.timestampUtc >= start && !isEditedWaypointRecord(it) } } catch (e: Throwable) { emptyList() }
        val tracks = try { db.trackLogDao().getAllTrackLogsList().filter { it.startTimeUtc >= start && !isEditedTrackRecord(it) } } catch (e: Throwable) { emptyList() }
        val patrols = try { db.patrolLogDao().getAllPatrolLogsList().filter { it.discoveryTimeUtc >= start && !isEditedPatrolRecord(it) } } catch (e: Throwable) { emptyList() }
        val ffLogs = try { db.floraFaunaLogDao().getAllLogsList().filter { it.timestampUtc >= start } } catch (e: Throwable) { emptyList() }
        val niLogs = try { db.naturalImpactLogDao().getAllLogsList().filter { it.timestampUtc >= start } } catch (e: Throwable) { emptyList() }
        val polygons = try { db.polygonDao().getAllPolygonsList().filter { it.timestampUtc >= start && !isEditedPolygonRecord(it) } } catch (e: Throwable) { emptyList() }
        val dayJournal = try { db.dailyJournalDao().getAllDailyJournalsList().find { it.timestampUtc >= start } } catch (e: Throwable) { null }
        exportFilteredDailyReportPackage(waypoints, tracks, patrols, polygons, today, ffLogs, niLogs, dayJournal)
    }



    suspend fun exportAllDataToJsonString(): String = withContext(Dispatchers.IO) {

        val root = org.json.JSONObject()

        root.put("version", "1.5")

        root.put("appName", "BaoVeRung")

        root.put("exportTimeUtc", System.currentTimeMillis())



        // 1. Waypoints

        val waypoints = db.waypointDao().getAllWaypointsList()

        val waypointsArray = org.json.JSONArray()

        for (w in waypoints) {

            val obj = org.json.JSONObject()

            obj.put("title", w.title)

            obj.put("description", w.description)

            obj.put("latitude", w.latitude)

            obj.put("longitude", w.longitude)

            obj.put("altitude", w.altitude)

            obj.put("vn2000X", w.vn2000X)

            obj.put("vn2000Y", w.vn2000Y)

            obj.put("accuracy", w.accuracy)

            obj.put("satellitesCount", w.satellitesCount)

            obj.put("photoPath", w.photoPath ?: "")

            obj.put("timestampUtc", w.timestampUtc)

            obj.put("userEmail", w.userEmail)

            obj.put("category", w.category)

            obj.put("displayColorHex", w.displayColorHex)

            waypointsArray.put(obj)

        }

        root.put("waypoints", waypointsArray)



        // 2. Tracks

        val tracks = db.trackLogDao().getAllTrackLogsList()

        val tracksArray = org.json.JSONArray()

        for (t in tracks) {

            val obj = org.json.JSONObject()

            obj.put("title", t.title)

            obj.put("startTimeUtc", t.startTimeUtc)

            obj.put("endTimeUtc", t.endTimeUtc)

            obj.put("totalDistanceMeters", t.totalDistanceMeters)

            obj.put("pointsJson", t.pointsJson)

            obj.put("userEmail", t.userEmail)

            obj.put("displayColorHex", t.displayColorHex)

            obj.put("category", t.category)

            tracksArray.put(obj)

        }

        root.put("trackLogs", tracksArray)



        // 3. Daily Journals

        val journals = db.dailyJournalDao().getAllDailyJournals().first()

        val journalsArray = org.json.JSONArray()

        for (j in journals) {

            val obj = org.json.JSONObject()

            obj.put("dateStr", j.dateStr)

            obj.put("timestampUtc", j.timestampUtc)

            obj.put("content", j.content)

            obj.put("notes", j.notes)

            obj.put("userEmail", j.userEmail)

            obj.put("weather", j.weather)

            obj.put("patrolTeam", j.patrolTeam)

            obj.put("patrolCompartment", j.patrolCompartment)

            obj.put("mapExtractPdfPath", j.mapExtractPdfPath)

            obj.put("displayColorHex", j.displayColorHex)

            journalsArray.put(obj)

        }

        root.put("dailyJournals", journalsArray)



        // 4. Patrol Logs

        val patrols = db.patrolLogDao().getAllPatrolLogsList()

        val patrolsArray = org.json.JSONArray()

        for (p in patrols) {

            val obj = org.json.JSONObject()

            obj.put("incidentType", p.incidentType)

            obj.put("discoveryTimeUtc", p.discoveryTimeUtc)

            obj.put("latitude", p.latitude)

            obj.put("longitude", p.longitude)

            obj.put("altitude", p.altitude)

            obj.put("vn2000X", p.vn2000X)

            obj.put("vn2000Y", p.vn2000Y)

            obj.put("accuracy", p.accuracy)

            obj.put("satellitesCount", p.satellitesCount)

            obj.put("leaderName", p.leaderName)

            obj.put("notes", p.notes)

            obj.put("photoPath", p.photoPath ?: "")

            obj.put("mapExtractPdfPath", p.mapExtractPdfPath)

            obj.put("userEmail", p.userEmail)

            obj.put("displayColorHex", p.displayColorHex)

            patrolsArray.put(obj)

        }

        root.put("patrolLogs", patrolsArray)



        // 5. Polygons

        val polygons = db.polygonDao().getAllPolygonsList()

        val polygonsArray = org.json.JSONArray()

        for (p in polygons) {

            val obj = org.json.JSONObject()

            obj.put("title", p.title)

            obj.put("description", p.description)

            obj.put("pointsJson", p.pointsJson)

            obj.put("areaSquareMeters", p.areaSquareMeters)

            obj.put("perimeterMeters", p.perimeterMeters)

            obj.put("centroidLat", p.centroidLat)

            obj.put("centroidLon", p.centroidLon)

            obj.put("centroidVn2000X", p.centroidVn2000X)

            obj.put("centroidVn2000Y", p.centroidVn2000Y)

            obj.put("timestampUtc", p.timestampUtc)

            obj.put("userEmail", p.userEmail)

            obj.put("displayColorHex", p.displayColorHex)

            polygonsArray.put(obj)

        }

        root.put("polygons", polygonsArray)



        root.toString(2)

    }



    suspend fun importAllDataFromJsonString(jsonString: String): Int = withContext(Dispatchers.IO) {

        var restoredCount = 0

        try {

            val root = org.json.JSONObject(jsonString)

            

            // Restore Waypoints

            if (root.has("waypoints")) {

                val array = root.getJSONArray("waypoints")

                for (i in 0 until array.length()) {

                    val obj = array.getJSONObject(i)

                    val w = WaypointEntity(

                        title = obj.optString("title", "Điểm"),

                        description = obj.optString("description", ""),

                        latitude = obj.optDouble("latitude", 0.0),

                        longitude = obj.optDouble("longitude", 0.0),

                        altitude = obj.optDouble("altitude", 0.0),

                        vn2000X = obj.optDouble("vn2000X", 0.0),

                        vn2000Y = obj.optDouble("vn2000Y", 0.0),

                        accuracy = obj.optDouble("accuracy", 0.0).toFloat(),

                        satellitesCount = obj.optInt("satellitesCount", 0),

                        photoPath = obj.optString("photoPath").ifEmpty { null },

                        timestampUtc = obj.optLong("timestampUtc", System.currentTimeMillis()),

                        userEmail = obj.optString("userEmail", "user@app.com"),

                        category = obj.optString("category", "Lâm nghiệp"),

                        displayColorHex = obj.optString("displayColorHex", "#FF1976D2")

                    )

                    db.waypointDao().insert(w)

                    restoredCount++

                }

            }



            // Restore Tracks

            if (root.has("trackLogs")) {

                val array = root.getJSONArray("trackLogs")

                for (i in 0 until array.length()) {

                    val obj = array.getJSONObject(i)

                    val t = TrackLogEntity(

                        title = obj.optString("title", "Tracklog"),

                        startTimeUtc = obj.optLong("startTimeUtc", System.currentTimeMillis()),

                        endTimeUtc = obj.optLong("endTimeUtc", System.currentTimeMillis()),

                        totalDistanceMeters = obj.optDouble("totalDistanceMeters", 0.0),

                        pointsJson = obj.optString("pointsJson", "[]"),

                        userEmail = obj.optString("userEmail", "user@app.com"),

                        displayColorHex = obj.optString("displayColorHex", "#FFFF3D00"),

                        category = obj.optString("category", "GPX")

                    )

                    db.trackLogDao().insert(t)

                    restoredCount++

                }

            }



            // Restore Daily Journals

            if (root.has("dailyJournals")) {

                val array = root.getJSONArray("dailyJournals")

                for (i in 0 until array.length()) {

                    val obj = array.getJSONObject(i)

                    val j = DailyJournalEntity(

                        dateStr = obj.optString("dateStr", ""),

                        timestampUtc = obj.optLong("timestampUtc", System.currentTimeMillis()),

                        content = obj.optString("content", ""),

                        notes = obj.optString("notes", ""),

                        userEmail = obj.optString("userEmail", "user@app.com"),

                        weather = obj.optString("weather", ""),

                        patrolTeam = obj.optString("patrolTeam", ""),

                        patrolCompartment = obj.optString("patrolCompartment", ""),

                        mapExtractPdfPath = obj.optString("mapExtractPdfPath", ""),

                        displayColorHex = obj.optString("displayColorHex", "#FF1976D2")

                    )

                    db.dailyJournalDao().insert(j)

                    restoredCount++

                }

            }



            // Restore Patrol Logs

            if (root.has("patrolLogs")) {

                val array = root.getJSONArray("patrolLogs")

                for (i in 0 until array.length()) {

                    val obj = array.getJSONObject(i)

                    val p = PatrolLogEntity(

                        incidentType = obj.optString("incidentType", "Sự vụ"),

                        discoveryTimeUtc = obj.optLong("discoveryTimeUtc", System.currentTimeMillis()),

                        latitude = obj.optDouble("latitude", 0.0),

                        longitude = obj.optDouble("longitude", 0.0),

                        altitude = obj.optDouble("altitude", 0.0),

                        vn2000X = obj.optDouble("vn2000X", 0.0),

                        vn2000Y = obj.optDouble("vn2000Y", 0.0),

                        accuracy = obj.optDouble("accuracy", 0.0).toFloat(),

                        satellitesCount = obj.optInt("satellitesCount", 0),

                        leaderName = obj.optString("leaderName", "Cán bộ"),

                        notes = obj.optString("notes", ""),

                        photoPath = obj.optString("photoPath").ifEmpty { null },

                        userEmail = obj.optString("userEmail", "user@app.com"),

                        displayColorHex = obj.optString("displayColorHex", "#FFD32F2F"),

                        mapExtractPdfPath = obj.optString("mapExtractPdfPath", "")

                    )

                    db.patrolLogDao().insert(p)

                    restoredCount++

                }

            }



            // Restore Polygons

            if (root.has("polygons")) {

                val array = root.getJSONArray("polygons")

                for (i in 0 until array.length()) {

                    val obj = array.getJSONObject(i)

                    val poly = PolygonEntity(

                        title = obj.optString("title", "Vùng"),

                        description = obj.optString("description", ""),

                        pointsJson = obj.optString("pointsJson", "[]"),

                        areaSquareMeters = obj.optDouble("areaSquareMeters", 0.0),

                        perimeterMeters = obj.optDouble("perimeterMeters", 0.0),

                        centroidLat = obj.optDouble("centroidLat", 0.0),

                        centroidLon = obj.optDouble("centroidLon", 0.0),

                        centroidVn2000X = obj.optDouble("centroidVn2000X", 0.0),

                        centroidVn2000Y = obj.optDouble("centroidVn2000Y", 0.0),

                        timestampUtc = obj.optLong("timestampUtc", System.currentTimeMillis()),

                        userEmail = obj.optString("userEmail", "user@app.com"),

                        displayColorHex = obj.optString("displayColorHex", "#FF1976D2")

                    )

                    db.polygonDao().insert(poly)

                    restoredCount++

                }

            }

        } catch (e: Exception) {

            Log.e("SurveyRepository", "Error restoring JSON backup: ${e.message}", e)

        }

        restoredCount

    }



    suspend fun getNextPhotoIndex(): Int = withContext(Dispatchers.IO) {
        val publicPicsDir = File(android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_PICTURES), "BaoVeRung")
        val publicFiles = if (publicPicsDir.exists()) {
            publicPicsDir.listFiles()?.filter { listOf("jpg", "jpeg", "png").contains(it.extension.lowercase()) } ?: emptyList()
        } else emptyList()
        val mediaNames = com.baoverung.app.util.StorageUtils.queryBaoVeRungGalleryPhotos(context)
            .map { it.displayName.lowercase() }
        val allNames = (publicFiles.map { it.name.lowercase() } + mediaNames).toSet()
        allNames.size + 1
    }

    suspend fun getAllPhotoFiles(): List<File> = withContext(Dispatchers.IO) {
        val photoFilesMap = mutableMapOf<String, File>()

        fun addResolved(file: File?) {
            if (file != null && file.exists() && file.isFile &&
                listOf("jpg", "jpeg", "png", "webp").contains(file.extension.lowercase())
            ) {
                val key = file.name.lowercase()
                if (!photoFilesMap.containsKey(key)) {
                    photoFilesMap[key] = file
                }
            }
        }

        // 1. Quét từ MediaStore Bộ sưu tập (Pictures/BaoVeRung - hỗ trợ cả Android 10-16 scoped storage)
        com.baoverung.app.util.StorageUtils.queryBaoVeRungGalleryPhotos(context).forEach { entry ->
            val direct = entry.realPath?.let { File(it) }?.takeIf { it.exists() && it.isFile }
            addResolved(direct ?: com.baoverung.app.util.PhotoAttachmentScanner.resolvePhotoFile(context, entry.uri.toString()))
        }

        // 2. Thư mục công cộng Pictures/BaoVeRung (nếu truy cập file trực tiếp)
        val publicPicsDir = File(android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_PICTURES), "BaoVeRung")
        if (publicPicsDir.exists()) {
            publicPicsDir.listFiles()?.forEach { f -> addResolved(f) }
        }

        // 3. Thu gom ảnh từ cơ sở dữ liệu (hỗ trợ cả content:// URI và đường dẫn file)
        db.waypointDao().getAllWaypointsList().forEach { wp ->
            com.baoverung.app.util.PhotoAttachmentScanner.extractPhotosFromPathString(context, wp.photoPath)
                .forEach { addResolved(it) }
        }
        db.patrolLogDao().getAllPatrolLogsList().forEach { p ->
            com.baoverung.app.util.PhotoAttachmentScanner.extractPhotosFromPathString(context, p.photoPath)
                .forEach { addResolved(it) }
        }
        db.floraFaunaLogDao().getAllLogsList().forEach { l ->
            com.baoverung.app.util.PhotoAttachmentScanner.extractPhotosFromPathString(context, l.photoPath)
                .forEach { addResolved(it) }
        }
        db.naturalImpactLogDao().getAllLogsList().forEach { l ->
            com.baoverung.app.util.PhotoAttachmentScanner.extractPhotosFromPathString(context, l.photoPath)
                .forEach { addResolved(it) }
        }

        photoFilesMap.values.toList()
    }



    data class DriveSyncResult(

        val uploadedCount: Int, 

        val skippedCount: Int, 

        val details: String,

        val dateCount: Int = 0

    )



    private fun getPhotoDateStr(file: File, sdf: java.text.SimpleDateFormat): String {

        try {

            val exif = android.media.ExifInterface(file.absolutePath)

            val dateStr = exif.getAttribute(android.media.ExifInterface.TAG_DATETIME_ORIGINAL)

                ?: exif.getAttribute(android.media.ExifInterface.TAG_DATETIME)

            if (!dateStr.isNullOrBlank() && dateStr.length >= 10) {

                val parsedDate = dateStr.substring(0, 10).replace(":", "-")

                if (parsedDate.matches(Regex("\\d{4}-\\d{2}-\\d{2}"))) {

                    return parsedDate

                }

            }

        } catch (e: Exception) {

            // fallback

        }

        return sdf.format(java.util.Date(file.lastModified()))

    }



    fun exportDateDataToJsonString(

        dateStr: String,

        waypoints: List<WaypointEntity>,

        tracks: List<TrackLogEntity>,

        polygons: List<PolygonEntity>,

        patrols: List<PatrolLogEntity>,

        ffLogs: List<FloraFaunaLogEntity>,

        niLogs: List<NaturalImpactLogEntity>,

        journal: DailyJournalEntity?

    ): String {

        val root = org.json.JSONObject()

        root.put("version", "2.0")

        root.put("appName", "BaoVeRung")

        root.put("date", dateStr)

        root.put("exportTimeUtc", System.currentTimeMillis())



        val user = getUserSession()

        val userObj = org.json.JSONObject()

        userObj.put("officerName", user.displayName)

        userObj.put("unit", user.unit)

        userObj.put("department", user.department)

        userObj.put("email", user.email)

        root.put("officer", userObj)



        val wayArray = org.json.JSONArray()

        for (w in waypoints) {

            val obj = org.json.JSONObject()

            obj.put("id", w.id)

            obj.put("title", w.title)

            obj.put("description", w.description)

            obj.put("latitude", w.latitude)

            obj.put("longitude", w.longitude)

            obj.put("altitude", w.altitude)

            obj.put("vn2000X", w.vn2000X)

            obj.put("vn2000Y", w.vn2000Y)

            obj.put("accuracy", w.accuracy)

            obj.put("photoPath", w.photoPath ?: "")

            obj.put("timestampUtc", w.timestampUtc)

            obj.put("compartment", w.compartment)

            obj.put("subCompartment", w.subCompartment)

            obj.put("plot", w.plot)

            obj.put("forestOwner", w.forestOwner)

            wayArray.put(obj)

        }

        root.put("waypoints", wayArray)



        val trackArray = org.json.JSONArray()

        for (t in tracks) {

            val obj = org.json.JSONObject()

            obj.put("id", t.id)

            obj.put("title", t.title)

            obj.put("startTimeUtc", t.startTimeUtc)

            obj.put("endTimeUtc", t.endTimeUtc)

            obj.put("totalDistanceMeters", t.totalDistanceMeters)

            obj.put("pointsJson", t.pointsJson)

            trackArray.put(obj)

        }

        root.put("tracks", trackArray)



        val polyArray = org.json.JSONArray()

        for (p in polygons) {

            val obj = org.json.JSONObject()

            obj.put("id", p.id)

            obj.put("title", p.title)

            obj.put("description", p.description)

            obj.put("pointsJson", p.pointsJson)

            obj.put("areaHa", p.areaHa)

            obj.put("areaSquareMeters", p.areaSquareMeters)

            obj.put("perimeterMeters", p.perimeterMeters)

            obj.put("centroidLat", p.centroidLat)

            obj.put("centroidLon", p.centroidLon)

            obj.put("timestampUtc", p.timestampUtc)

            polyArray.put(obj)

        }

        root.put("polygons", polyArray)



        val patrolArray = org.json.JSONArray()

        for (p in patrols) {

            val obj = org.json.JSONObject()

            obj.put("id", p.id)

            obj.put("incidentType", p.incidentType)

            obj.put("discoveryTimeUtc", p.discoveryTimeUtc)

            obj.put("latitude", p.latitude)

            obj.put("longitude", p.longitude)

            obj.put("vn2000X", p.vn2000X)

            obj.put("vn2000Y", p.vn2000Y)

            obj.put("leaderName", p.leaderName)

            obj.put("violationTime", p.violationTime)

            obj.put("violationLocation", p.violationLocation)

            obj.put("violatorName", p.violatorName)

            obj.put("confiscatedTools", p.confiscatedTools)

            obj.put("onSiteAction", p.onSiteAction)

            obj.put("photoPath", p.photoPath ?: "")

            obj.put("mapExtractPdfPath", p.mapExtractPdfPath)

            patrolArray.put(obj)

        }

        root.put("patrols", patrolArray)



        val ffArray = org.json.JSONArray()

        for (f in ffLogs) {

            val obj = org.json.JSONObject()

            obj.put("id", f.id)

            obj.put("vietnameseName", f.vietnameseName)

            obj.put("scientificName", f.scientificName)

            obj.put("protectionGroup", f.protectionGroup)

            obj.put("count", f.count)

            obj.put("habitatType", f.habitatType)

            obj.put("latitude", f.latitude)

            obj.put("longitude", f.longitude)

            obj.put("photoPath", f.photoPath ?: "")

            obj.put("mapExtractPdfPath", f.mapExtractPdfPath)

            obj.put("timestampUtc", f.timestampUtc)

            ffArray.put(obj)

        }

        root.put("floraFauna", ffArray)



        val niArray = org.json.JSONArray()

        for (n in niLogs) {

            val obj = org.json.JSONObject()

            obj.put("id", n.id)

            obj.put("impactType", n.impactType)

            obj.put("cause", n.cause)

            obj.put("affectedArea", n.affectedArea)

            obj.put("affectedAreaHa", n.affectedAreaHa)

            obj.put("latitude", n.latitude)

            obj.put("longitude", n.longitude)

            obj.put("photoPath", n.photoPath ?: "")

            obj.put("mapExtractPdfPath", n.mapExtractPdfPath)

            obj.put("timestampUtc", n.timestampUtc)

            niArray.put(obj)

        }

        root.put("naturalImpact", niArray)



        if (journal != null) {

            val jObj = org.json.JSONObject()

            jObj.put("id", journal.id)

            jObj.put("dateStr", journal.dateStr)

            jObj.put("content", journal.content)

            jObj.put("notes", journal.notes)

            jObj.put("weather", journal.weather)

            jObj.put("mapExtractPdfPath", journal.mapExtractPdfPath)

            root.put("journal", jObj)

        }



        return root.toString(2)

    }



    suspend fun uploadReportPackageToDriveFolder(folderUriString: String): DriveSyncResult = withContext(Dispatchers.IO) {

        if (folderUriString.isBlank()) {

            return@withContext DriveSyncResult(0, 0, "Chưa chọn thư mục Drive của tôi", 0)

        }



        try {

            val folderUri = Uri.parse(folderUriString)

            val treeDir = DocumentFile.fromTreeUri(context, folderUri)

            if (treeDir == null || !treeDir.exists() || !treeDir.canWrite()) {

                return@withContext DriveSyncResult(0, 0, "Không có quyền ghi vào thư mục Google Drive đã chọn", 0)

            }



            // 1. Kiểm tra hoặc tạo thư mục gốc "Baoverung"

            var targetFolder = treeDir.findFile("Baoverung") ?: treeDir.findFile("BaoVeRung")

            if (targetFolder == null || !targetFolder.isDirectory) {

                targetFolder = treeDir.createDirectory("Baoverung")

            }

            if (targetFolder == null || !targetFolder.exists()) {

                targetFolder = treeDir

            }



            // Quét trước toàn bộ danh sách thư mục ngày đã có trong "Baoverung"

            val existingDateFolders = targetFolder.listFiles().filter { it.isDirectory }.toMutableList()



            // 2. Lấy dữ liệu khảo sát trong vòng 10 ngày gần nhất để đồng bộ

            val sdf = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)

            val tenDaysAgoMillis = System.currentTimeMillis() - (10L * 24L * 60L * 60L * 1000L)

            val tenDaysAgoDateStr = sdf.format(java.util.Date(tenDaysAgoMillis))



            val waypoints = db.waypointDao().getAllWaypointsList().filter { it.timestampUtc >= tenDaysAgoMillis }

            val tracks = db.trackLogDao().getAllTrackLogsList().filter { it.startTimeUtc >= tenDaysAgoMillis }

            val polygons = db.polygonDao().getAllPolygonsList().filter { it.timestampUtc >= tenDaysAgoMillis }

            val patrols = db.patrolLogDao().getAllPatrolLogsList().filter { it.discoveryTimeUtc >= tenDaysAgoMillis }

            val ffLogs = db.floraFaunaLogDao().getAllLogsList().filter { it.timestampUtc >= tenDaysAgoMillis }

            val niLogs = db.naturalImpactLogDao().getAllLogsList().filter { it.timestampUtc >= tenDaysAgoMillis }

            val journals = db.dailyJournalDao().getAllDailyJournalsList().filter { it.timestampUtc >= tenDaysAgoMillis }

            val allPhotoFiles = getAllPhotoFiles().filter { it.lastModified() >= tenDaysAgoMillis }

            val exportDir = getExportDirectory()

            val user = getUserSession()

            val officerName = user.displayName.ifEmpty { "CanBo" }

            val cleanOfficer = ReportNamingHelper.cleanOfficerName(user.displayName)

            val activeSystemId = prefs.activeCoordinateSystem

            val systemName = CoordinateSystemConverter.SYSTEMS.find { it.id == activeSystemId }?.name ?: activeSystemId



            // 3. Ánh xạ từng ảnh với ngày phát sinh chuẩn (yyyy-MM-dd)
            val photoToDateMap = mutableMapOf<File, String>()
            waypoints.forEach { w ->
                com.baoverung.app.util.PhotoAttachmentScanner.extractPhotosFromPathString(context, w.photoPath).forEach { f ->
                    photoToDateMap[f] = sdf.format(java.util.Date(w.timestampUtc))
                }
            }
            patrols.forEach { p ->
                com.baoverung.app.util.PhotoAttachmentScanner.extractPhotosFromPathString(context, p.photoPath).forEach { f ->
                    photoToDateMap[f] = sdf.format(java.util.Date(p.discoveryTimeUtc))
                }
            }
            ffLogs.forEach { l ->
                com.baoverung.app.util.PhotoAttachmentScanner.extractPhotosFromPathString(context, l.photoPath).forEach { f ->
                    photoToDateMap[f] = sdf.format(java.util.Date(l.timestampUtc))
                }
            }
            niLogs.forEach { l ->
                com.baoverung.app.util.PhotoAttachmentScanner.extractPhotosFromPathString(context, l.photoPath).forEach { f ->
                    photoToDateMap[f] = sdf.format(java.util.Date(l.timestampUtc))
                }
            }

            allPhotoFiles.forEach { f ->

                if (!photoToDateMap.containsKey(f)) {

                    photoToDateMap[f] = getPhotoDateStr(f, sdf)

                }

            }



            // 4. Gom tập hợp tất cả các ngày có dữ liệu phát sinh

            val allDates = sortedSetOf<String>()

            waypoints.forEach { allDates.add(sdf.format(java.util.Date(it.timestampUtc))) }

            tracks.forEach { allDates.add(sdf.format(java.util.Date(it.startTimeUtc))) }

            polygons.forEach { allDates.add(sdf.format(java.util.Date(it.timestampUtc))) }

            patrols.forEach { allDates.add(sdf.format(java.util.Date(it.discoveryTimeUtc))) }

            ffLogs.forEach { allDates.add(sdf.format(java.util.Date(it.timestampUtc))) }

            niLogs.forEach { allDates.add(sdf.format(java.util.Date(it.timestampUtc))) }

            fun normalizeJournalDateYmd(raw: String): String {
                val trimmed = raw.trim().replace("/", "-")
                val parts = trimmed.split("-")
                return if (parts.size == 3 && parts[0].length == 2 && parts[2].length == 4) {
                    "${parts[2]}-${parts[1]}-${parts[0]}"
                } else {
                    trimmed
                }
            }

            journals.forEach { 

                if (it.dateStr.isNotBlank()) allDates.add(normalizeJournalDateYmd(it.dateStr)) 

                else allDates.add(sdf.format(java.util.Date(it.timestampUtc))) 

            }

            photoToDateMap.values.forEach { if (it >= tenDaysAgoDateStr) allDates.add(it) }



            if (allDates.isEmpty()) {

                val todayStr = sdf.format(java.util.Date())

                allDates.add(todayStr)

            }



            var uploadedCount = 0

            var skippedCount = 0

            var processedDateCount = 0



            // 5. Duyệt qua từng ngày để xử lý thư mục và tệp tương ứng

            for (dateStr in allDates) {

                // Quét thư mục: nếu có ngày đó rồi sẽ không tạo thư mục và tải vào thư mục đó thôi

                var dateFolder = existingDateFolders.find { it.name == dateStr }

                if (dateFolder == null) {

                    dateFolder = targetFolder.createDirectory(dateStr)

                    if (dateFolder != null) {

                        existingDateFolders.add(dateFolder)

                    }

                }

                if (dateFolder == null || !dateFolder.exists()) continue



                processedDateCount++



                // Quét danh sách tệp đã có trong thư mục ngày để kiểm tra chống trùng lặp

                val existingFiles = dateFolder.listFiles().mapNotNull { it.name }.toSet()

                val syncedFileNames = existingFiles.map { it.lowercase() }.toMutableSet()



                fun uploadFileToDateFolder(sourceFile: File, mimeType: String, destFileName: String): Boolean {

                    val key = destFileName.lowercase()

                    if (syncedFileNames.contains(key)) {

                        skippedCount++

                        return false

                    }

                    val doc = dateFolder?.createFile(mimeType, destFileName) ?: return false

                    context.contentResolver.openOutputStream(doc.uri)?.use { out ->

                        sourceFile.inputStream().use { input -> input.copyTo(out) }

                        out.flush()

                    }

                    syncedFileNames.add(key)

                    uploadedCount++

                    return true

                }



                // 5.1-5.3. Xuất & đồng bộ duy nhất 1 file GPX tổng hợp theo ngày (KhaoSat_<CanBo>_<Date>.gpx)
                val dayWaypoints = waypoints.filter { sdf.format(java.util.Date(it.timestampUtc)) == dateStr }
                val dayTracks = tracks.filter { sdf.format(java.util.Date(it.startTimeUtc)) == dateStr }
                val dayPolygons = polygons.filter { sdf.format(java.util.Date(it.timestampUtc)) == dateStr }
                val dayPatrols = patrols.filter { sdf.format(java.util.Date(it.discoveryTimeUtc)) == dateStr }
                val dayFf = ffLogs.filter { sdf.format(java.util.Date(it.timestampUtc)) == dateStr }
                val dayNi = niLogs.filter { sdf.format(java.util.Date(it.timestampUtc)) == dateStr }

                if (dayWaypoints.isNotEmpty() || dayTracks.isNotEmpty() || dayPolygons.isNotEmpty() ||
                    dayPatrols.isNotEmpty() || dayFf.isNotEmpty() || dayNi.isNotEmpty()
                ) {
                    val unifiedGpxName = "KhaoSat_${cleanOfficer}_${ReportNamingHelper.formatDate(dateStr)}.gpx"
                    val tempGpx = File(exportDir, unifiedGpxName)
                    com.baoverung.app.gis.SpatialExportHelper.exportComprehensiveDailyGpx(
                        outputFile = tempGpx,
                        officerName = user.displayName,
                        dateLabel = dateStr,
                        waypoints = dayWaypoints,
                        trackLogs = dayTracks,
                        polygons = dayPolygons,
                        patrols = dayPatrols,
                        floraFauna = dayFf,
                        impacts = dayNi
                    )
                    if (tempGpx.exists()) {
                        val baseGpxLower = unifiedGpxName.removeSuffix(".gpx").lowercase()
                        val existingGpxDoc = dateFolder.listFiles().firstOrNull { df ->
                            val n = df.name?.lowercase() ?: ""
                            n == unifiedGpxName.lowercase() ||
                                n == "$baseGpxLower.gpx.xml" ||
                                (n.startsWith(baseGpxLower) && n.endsWith(".gpx"))
                        }
                        if (existingGpxDoc != null) {
                            context.contentResolver.openOutputStream(existingGpxDoc.uri, "wt")?.use { out ->
                                tempGpx.inputStream().use { input -> input.copyTo(out) }
                                out.flush()
                            }
                            uploadedCount++
                        } else {
                            uploadFileToDateFolder(tempGpx, "application/octet-stream", unifiedGpxName)
                        }
                    }
                }

                // 5.4. Nhật ký sự vụ vi phạm theo ngày (BienBan_SuVu_<CanBo>_<Date>_id<id>.docx)
                for (p in dayPatrols) {

                    val fileName = ReportNamingHelper.patrolWord(cleanOfficer, dateStr, p.id)

                    if (!syncedFileNames.contains(fileName.lowercase())) {

                        val tempDoc = File(exportDir, fileName)

                        WordExportHelper.exportPatrolLogToWord(context, p, systemName, user.unit, departmentName = user.department, email = user.email, phone = user.phoneNumber, outputFile = tempDoc)

                        if (tempDoc.exists()) {

                            uploadFileToDateFolder(tempDoc, "application/vnd.openxmlformats-officedocument.wordprocessingml.document", fileName)

                        }

                    } else {
                        skippedCount++
                    }
                }

                // 5.5. Động thực vật theo ngày (PhieuGhiNhan_DTV_<CanBo>_<Date>_id<id>.docx)
                for (f in dayFf) {

                    val fileName = ReportNamingHelper.floraFaunaWord(cleanOfficer, dateStr, f.id)

                    if (!syncedFileNames.contains(fileName.lowercase())) {

                        val tempDoc = File(exportDir, fileName)

                        WordExportHelper.exportFloraFaunaLogToWord(context, f, systemName, user.unit, departmentName = user.department, email = user.email, phone = user.phoneNumber, outputFile = tempDoc)

                        if (tempDoc.exists()) {

                            uploadFileToDateFolder(tempDoc, "application/vnd.openxmlformats-officedocument.wordprocessingml.document", fileName)

                        }

                    } else {
                        skippedCount++
                    }
                }

                // 5.6. Tác động tự nhiên theo ngày (PhieuGhiNhan_TacDongTN_<CanBo>_<Date>_id<id>.docx)
                for (n in dayNi) {

                    val fileName = ReportNamingHelper.naturalImpactWord(cleanOfficer, dateStr, n.id)

                    if (!syncedFileNames.contains(fileName.lowercase())) {

                        val tempDoc = File(exportDir, fileName)

                        WordExportHelper.exportNaturalImpactLogToWord(context, n, systemName, user.unit, departmentName = user.department, email = user.email, phone = user.phoneNumber, outputFile = tempDoc)

                        if (tempDoc.exists()) {

                            uploadFileToDateFolder(tempDoc, "application/vnd.openxmlformats-officedocument.wordprocessingml.document", fileName)

                        }

                    } else {
                        skippedCount++
                    }
                }

                // 5.7. Nhật ký công tác theo ngày (NhatKy_HangNgay_<CanBo>_<Date>.docx)

                val dayJournal = journals.find { normalizeJournalDateYmd(it.dateStr) == dateStr || sdf.format(java.util.Date(it.timestampUtc)) == dateStr }

                if (dayJournal != null) {

                    val fileName = ReportNamingHelper.dailyJournalWord(cleanOfficer, dateStr)

                    if (!syncedFileNames.contains(fileName.lowercase())) {

                        val tempDoc = File(exportDir, fileName)

                        WordExportHelper.exportDailyJournalToWord(context, dayJournal, systemName, officerName, user.unit, departmentName = user.department, email = user.email, phone = user.phoneNumber, outputFile = tempDoc)

                        if (tempDoc.exists()) {

                            uploadFileToDateFolder(tempDoc, "application/vnd.openxmlformats-officedocument.wordprocessingml.document", fileName)

                        }

                    } else {

                        skippedCount++

                    }

                }



                // 5.8. Báo cáo thực địa tổng hợp theo ngày (BaoCao_ThucDia_<CanBo>_<Date>.docx)

                val hasAnyDayData = dayWaypoints.isNotEmpty() || dayTracks.isNotEmpty() || dayPolygons.isNotEmpty() || dayPatrols.isNotEmpty() || dayFf.isNotEmpty() || dayNi.isNotEmpty() || dayJournal != null

                if (hasAnyDayData) {

                    val dailyReportDoc = ReportNamingHelper.dailyReportWord(cleanOfficer, dateStr)

                    if (!syncedFileNames.contains(dailyReportDoc.lowercase())) {

                        val tempDoc = File(exportDir, dailyReportDoc)

                        WordExportHelper.exportComprehensiveDailyReportToWord(

                            context = context,

                            dateStr = dateStr,

                            waypoints = dayWaypoints,

                            tracks = dayTracks,

                            polygons = dayPolygons,

                            patrols = dayPatrols,

                            ffLogs = dayFf,

                            niLogs = dayNi,

                            journal = dayJournal,

                            systemName = systemName,

                            officerName = officerName,

                            unitName = user.unit,

                            departmentName = user.department,

                            email = user.email,

                            phone = user.phoneNumber,

                            outputFile = tempDoc

                        )

                        if (tempDoc.exists()) {

                            uploadFileToDateFolder(tempDoc, "application/vnd.openxmlformats-officedocument.wordprocessingml.document", dailyReportDoc)

                        }

                    } else {

                        skippedCount++

                    }

                }



                // 5.9. Hình ảnh thực địa thuộc về ngày này (<CanBo>_<photoIndex>.jpg)

                val dayPhotos = photoToDateMap.filter { it.value == dateStr }.keys

                for (photoFile in dayPhotos) {

                    val photoName = photoFile.name

                    val key = photoName.lowercase()

                    if (!syncedFileNames.contains(key)) {

                        val mimeType = if (key.endsWith(".png")) "image/png" else "image/jpeg"

                        uploadFileToDateFolder(photoFile, mimeType, photoName)

                    } else {

                        skippedCount++

                        Log.d("DriveSync", "Ảnh $photoName đã tồn tại trong thư mục $dateStr, bỏ qua.")

                    }

                }

                // 5.9b. Sơ đồ trích lục (PDF) đính kèm theo các nhật ký của ngày này
                val dayExtractPdfs = com.baoverung.app.util.MapExtractAttachmentHelper.collectExtractPdfsForJournals(
                    context = context,
                    patrols = dayPatrols,
                    floraFauna = dayFf,
                    impacts = dayNi,
                    journal = dayJournal
                )
                for (pdfFile in dayExtractPdfs) {
                    val pdfName = pdfFile.name
                    val key = pdfName.lowercase()
                    if (!syncedFileNames.contains(key)) {
                        uploadFileToDateFolder(pdfFile, "application/pdf", pdfName)
                    } else {
                        skippedCount++
                    }
                }



                // 5.10. Cập nhật cờ isSynced trong CSDL Room

                dayWaypoints.forEach { if (!it.isSynced) db.waypointDao().update(it.copy(isSynced = true)) }

                dayTracks.forEach { if (!it.isSynced) db.trackLogDao().update(it.copy(isSynced = true)) }

                dayPolygons.forEach { if (!it.isSynced) db.polygonDao().update(it.copy(isSynced = true)) }

                dayPatrols.forEach { if (!it.isSynced) db.patrolLogDao().update(it.copy(isSynced = true)) }

                dayFf.forEach { if (!it.isSynced) db.floraFaunaLogDao().update(it.copy(isSynced = true)) }

                dayNi.forEach { if (!it.isSynced) db.naturalImpactLogDao().update(it.copy(isSynced = true)) }

                if (dayJournal != null && !dayJournal.isSynced) {

                    db.dailyJournalDao().update(dayJournal.copy(isSynced = true))

                }

            }



            val summaryMsg = "Đồng bộ Drive thành công ($processedDateCount ngày): Tải lên $uploadedCount tệp mới, bỏ qua $skippedCount tệp đã có."

            Log.i("DriveSync", summaryMsg)

            DriveSyncResult(uploadedCount, skippedCount, summaryMsg, processedDateCount)

        } catch (e: Exception) {

            Log.e("DriveSync", "Lỗi khi đồng bộ lên Google Drive: ${e.message}", e)

            DriveSyncResult(0, 0, "Lỗi đồng bộ: ${e.localizedMessage}", 0)

        }

    }

}



data class FullReportPackage(
    val summaryReportFile: File,
    val gpxTrackFiles: List<File>,
    val photoFiles: List<File>,
    val allAttachmentFiles: List<File>,
    val zipFile: File? = null,
    val mapExtractFiles: List<File> = emptyList()
)