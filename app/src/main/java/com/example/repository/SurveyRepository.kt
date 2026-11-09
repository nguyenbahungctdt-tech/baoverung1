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

import com.baoverung.app.gis.*

import com.baoverung.app.gis.CoordinateSystemConverter.toNonAccent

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

    val db = AppDatabase.getDatabase(context)

    val prefs = UserPreferencesManager(context)



    // Requirement 2: Memory-safe cache for GIS features to prevent OOM and repeated DB hits

    private val featureCache = LruCache<String, List<GisFeature>>(12)

    private val layerCacheMutex = kotlinx.coroutines.sync.Mutex()



    fun clearCaches() {

        featureCache.evictAll()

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



    fun parseTrackPoints(pointsJson: String): List<GpsPoint> {

        if (pointsJson.isEmpty() || pointsJson == "null") return emptyList()

        val list = ArrayList<GpsPoint>(500) // Optimized: Preset capacity

        try { 

            val array = org.json.JSONArray(pointsJson)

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

                if (!vLower.contains("rừng gỗ tự nhiên") && kLower != "kiểu trạng thái" && kLower != "mã trạng thái") {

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

                        if (!vLower.contains("rừng gỗ tự nhiên") && kLower != "kiểu trạng thái" && kLower != "mã trạng thái") {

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

                        if (!vLower.contains("rừng gỗ tự nhiên") && kLower != "kiểu trạng thái" && kLower != "mã trạng thái") {

                            map[key] = v

                        }

                    }

                }

            }

        } catch (e: Exception) {}

        return map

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



    suspend fun deleteWaypoint(id: Long) = withContext(Dispatchers.IO) { db.waypointDao().deleteById(id) }

    suspend fun markWaypointSynced(id: Long) = withContext(Dispatchers.IO) { val list = db.waypointDao().getAllWaypointsList(); val item = list.find { it.id == id }; if (item != null) db.waypointDao().update(item.copy(isSynced = true)) }

    suspend fun getTodayWaypointCount(): Int = withContext(Dispatchers.IO) { val start = getStartOfDayTimestamp(); db.waypointDao().getAllWaypointsList().count { it.timestampUtc >= start } }

    suspend fun getTodayTrackCount(): Int = withContext(Dispatchers.IO) { val start = getStartOfDayTimestamp(); db.trackLogDao().getAllTrackLogsList().count { it.startTimeUtc >= start } }

    suspend fun getTodayPolygonCount(): Int = withContext(Dispatchers.IO) { val start = getStartOfDayTimestamp(); db.polygonDao().getAllPolygonsList().count { it.timestampUtc >= start } }

    suspend fun getTodayPhotoCount(): Int = withContext(Dispatchers.IO) { val start = getStartOfDayTimestamp(); val picsDir = File(context.getExternalFilesDir(android.os.Environment.DIRECTORY_PICTURES), "BaoVeRung"); if (!picsDir.exists()) return@withContext 0; picsDir.listFiles()?.count { it.lastModified() >= start && listOf("jpg", "jpeg", "png").contains(it.extension.lowercase()) } ?: 0 }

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

        try {

            val gpxFile = File(getExportDirectory(), "Track_${trackId}.gpx")

            GpxExporter.exportTrackLogToGpx(entity.copy(id = trackId), validPoints, gpxFile, user.displayName, user.phoneNumber)

            db.trackLogDao().update(entity.copy(id = trackId, gpxFilePath = gpxFile.absolutePath))

            queueEmailReport("[BVR] Tracklog: $title", "Báo cáo Tracklog đính kèm.", gpxFile.absolutePath)

        } catch (e: Throwable) {

            Log.e("SurveyRepository", "Warning: Could not export GPX file for Track_$trackId: ${e.message}")

        }

        trackId

    }



    suspend fun deleteTrackLog(id: Long) = withContext(Dispatchers.IO) { db.trackLogDao().deleteById(id) }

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

            val file = File(layer.filePath)

            val cm = if (layer.centralMeridian > 0.0) layer.centralMeridian else prefs.vn2000CentralMeridian.let { if (it > 0.0) it else 105.0 }

            val zd = if (layer.zoneDegrees > 0) layer.zoneDegrees else prefs.vn2000ZoneDegrees.let { if (it > 0) it else 6 }

            if (layer.centralMeridian <= 0.0) {

                try { db.gisLayerDao().update(layer.copy(centralMeridian = cm, zoneDegrees = zd)) } catch (_: Throwable) {}

            }

            Log.d("SurveyRepository", "Caching layer ${layer.name} (${layer.fileType}) - START")

            

            if (!file.exists()) {

                Log.e("SurveyRepository", "File not found: ${layer.filePath}")

                return@withLock

            }



            featureCache.evictAll()

            db.gisFeatureDao().deleteByLayer(layer.id)



            // 0. Kiểm tra đọc tức thì từ lớp tạm Disk Cache và Proj4 nếu đã từng nạp

            val cachedEntities = loadGisDiskCache(context, file, layer.fileType, cm, zd, layer.id)

            if (cachedEntities != null && cachedEntities.isNotEmpty()) {

                Log.i("SurveyRepository", "Layer ${layer.name} loaded instantaneously from disk cache (${cachedEntities.size} objects)")

                val totalCached = cachedEntities.size

                for (i in cachedEntities.indices step 200) {

                    val sub = cachedEntities.subList(i, kotlin.math.min(i + 200, totalCached))

                    db.withTransaction {

                        db.gisFeatureDao().insertAll(sub)

                    }

                    onProgress?.invoke(kotlin.math.min(i + 200, totalCached), totalCached)

                }

                return@withLock

            }

            

            var totalAdded = 0

            val chunk = mutableListOf<GisFeatureEntity>()

            val normalizedFeaturesList = mutableListOf<com.baoverung.app.data.model.GisFeature>()



            val insertChunk: suspend () -> Unit = {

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



                    chunk.add(GisFeatureEntity(

                        featureId = featId, 

                        layerId = layer.id, 

                        shapeType = shapeName, 

                        pointsJson = formatTrackPointsToJson(validPts), 

                        attributesJson = attrsJson, 

                        minLat = safeMinLat, maxLat = safeMaxLat, minLon = safeMinLon, maxLon = safeMaxLon

                    ))

                    if (chunk.size >= 1000) {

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

                // Đọc trực tiếp và phát luồng nhanh bằng DgnParser (hỗ trợ V8 qua libvdgn.so/POIFS và V7)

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

                // Chuyển đổi và phát luồng trực tiếp bằng DxfParser (hỗ trợ DWG R14..R2024 qua libvcad.so)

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

                // Ưu tiên đọc trực tiếp bằng ShapefileParser chuyên dụng:

                // Bảo toàn 100% cột từ bảng DBF gốc (LinkedHashMap), giải mã font TCVN3/VNI,

                // tuyệt đối không chèn thêm bất kỳ trường/thuộc tính nào.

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

            try {

                insertChunk()

            } catch (_: Throwable) {}

            normalizedFeaturesList.clear()

            loadedLayerIds.add(layer.id)



            val finalCount = db.gisFeatureDao().getCountByLayer(layer.id)

            val extent = db.gisFeatureDao().getLayerExtent(layer.id)

            Log.i("SurveyRepository", "Cache complete for layer ${layer.name}. Count: $finalCount, Extent: ${extent?.minLat},${extent?.minLon} to ${extent?.maxLat},${extent?.maxLon}")



            if (finalCount > 0) {
                kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                    try {
                        val allFeatures = db.gisFeatureDao().getFeaturesByLayer(layer.id)
                        saveGisDiskCache(context, file, layer.fileType, cm, zd, layer.coordinateSystem, allFeatures, layer.labelColumn)
                    } catch (_: Throwable) {}
                }
            } else {

                Log.w("SurveyRepository", "Layer ${layer.name} imported with 0 objects (retaining layer metadata).")

            }

        }

        }

    }



    private fun getGisCacheFiles(context: Context, file: File, fileType: String): Pair<File, File> {

        val cacheDir = File(context.filesDir, "gis_cache").apply { if (!exists()) mkdirs() }

        val baseName = file.nameWithoutExtension.replace(Regex("^gis_\\d+_"), "")

        val ext = fileType.lowercase()

        val cacheFile = File(cacheDir, "${baseName}_${ext}_cache.bin")

        val proj4File = File(cacheDir, "${baseName}_${ext}_proj4.json")

        return Pair(cacheFile, proj4File)

    }



    private fun saveGisDiskCache(

        context: Context,

        file: File,

        fileType: String,

        cm: Double,

        zd: Int,

        coordSysName: String,

        entities: List<GisFeatureEntity>,

        labelColumn: String? = null

    ) {

        try {

            val (cacheFile, proj4File) = getGisCacheFiles(context, file, fileType)

            val cleanBaseName = file.nameWithoutExtension.replace(Regex("^gis_\\d+_"), "")

            val ext = fileType.lowercase()



            // Trích xuất toàn bộ danh sách trường thuộc tính để hỗ trợ đổi nhãn ngay trên file tạm

            val attrColumns = LinkedHashSet<String>()

            for (ent in entities.take(250)) {

                val attrs = parseAttributes(ent.attributesJson)

                attrColumns.addAll(attrs.keys)

            }

            val colsJsonArray = org.json.JSONArray()

            attrColumns.forEach { colsJsonArray.put(it) }



            // 1. Tệp [tên_file]_[định_dạng]_proj4.json lưu hệ chiếu, danh sách cột thuộc tính và nhãn đang chọn

            val proj4Json = org.json.JSONObject().apply {

                put("version", 3)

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

            tmpProj4.writeText(proj4Json.toString(2))

            tmpProj4.renameTo(proj4File)



            // 2. Tệp [tên_file]_[định_dạng]_cache.bin lưu toàn bộ hình học và thuộc tính qua byte array an toàn (không bao giờ vượt 64KB)

            val tmpCache = File(cacheFile.parentFile, "${cacheFile.name}.tmp")

            java.io.DataOutputStream(java.io.BufferedOutputStream(java.io.FileOutputStream(tmpCache))).use { dos ->

                writeLargeString(dos, "BVR_CACHE_V3")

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

            val (cacheFile, proj4File) = getGisCacheFiles(context, file, fileType)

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

                val isV3 = firstHeader == "BVR_CACHE_V3"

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



            // Nếu người dùng thay đổi hệ chiếu (KTT / Múi chiếu): chuyển đổi trực tiếp tọa độ từ file tạm mà không cần đọc lại file gốc

            val needReproject = kotlin.math.abs(cachedCm - cm) > 0.001 || (zd != 0 && cachedZd != 0 && cachedZd != zd)

            if (needReproject && cachedCm > 0.0 && cm > 0.0) {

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

                    saveGisDiskCache(context, file, fileType, cm, newZ, sysName, reprojectedList, savedLabelCol)

                    return reprojectedList

                }

            } else if (needReproject) {

                return null

            }



            return list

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

        var count = db.gisFeatureDao().getCountByLayer(layer.id)

        if (forceReload || (count == 0 && !loadedLayerIds.contains(layer.id))) {

            loadedLayerIds.add(layer.id)

            cacheLayerFeatures(layer)

            count = db.gisFeatureDao().getCountByLayer(layer.id)

        }

        if (count > 0) {

            return@withContext db.gisFeatureDao().getFeaturesByLayer(layer.id).map { entity -> 

                val pts = parseTrackPoints(entity.pointsJson)

                val centroid = if (pts.isNotEmpty()) GisAreaCalculator.calculateCentroid(pts) else GpsPoint(0.0, 0.0)

                GisFeature(id = entity.featureId, layerId = entity.layerId, shapeType = parseShapeTypeSafe(entity.shapeType), points = pts, attributes = parseAttributes(entity.attributesJson), minLat = entity.minLat, maxLat = entity.maxLat, minLon = entity.minLon, maxLon = entity.maxLon, centroidLat = centroid.latitude, centroidLon = centroid.longitude) 

            }

        }

        emptyList<GisFeature>()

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

                val (_, proj4File) = getGisCacheFiles(context, file, layer.fileType)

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

                            if (cols.isNotEmpty()) return@withContext cols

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

                "DXF", "DWG", "DGN" -> {

                    loadFeaturesFromLayer(layer).take(100).flatMap { it.attributes.keys }.distinct()

                }

                else -> emptyList()

            }

        } catch (e: Exception) {

            emptyList()

        }

    }

    suspend fun updateGisLayerCoordSys(id: Long, cm: Double, zd: Int) = withContext(Dispatchers.IO) { 

        val layer = db.gisLayerDao().getAllGisLayersList().find { it.id == id }

        if (layer != null) { 

            featureCache.evictAll()

            val systemName = if (cm == 0.0) "WGS 84"

            else CoordinateSystemConverter.SYSTEMS.find { it.centralMeridian == cm && it.zoneDegrees == zd }?.name 

            ?: "VN2000 (KTT $cm°)"

            val updatedLayer = layer.copy(centralMeridian = cm, zoneDegrees = zd, coordinateSystem = systemName)

            db.gisLayerDao().update(updatedLayer)

            db.gisFeatureDao().deleteByLayer(id)

            cacheLayerFeatures(updatedLayer) 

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

        val l = db.gisLayerDao().getAllGisLayersList().find { it.id == id }

        if (l != null) {

            try {

                val file = File(l.filePath)

                val (cacheFile, proj4File) = getGisCacheFiles(context, file, l.fileType)

                if (cacheFile.exists()) cacheFile.delete()

                if (proj4File.exists()) proj4File.delete()

            } catch (_: Throwable) {}

        }

        db.gisLayerDao().deleteById(id)

        db.gisFeatureDao().deleteByLayer(id)

        featureCache.evictAll()

    }

    suspend fun updateGisLayerOpacity(layer: GisLayerEntity, opacity: Float) = withContext(Dispatchers.IO) { db.gisLayerDao().update(layer.copy(opacity = opacity)) }

    suspend fun updateGisLayerName(id: Long, name: String) = withContext(Dispatchers.IO) { val l = db.gisLayerDao().getAllGisLayersList().find { it.id == id }; if (l != null) { db.gisLayerDao().update(l.copy(name = name)) } }

    suspend fun updateGisLayerLabelColumn(id: Long, column: String?) = withContext(Dispatchers.IO) {

        val l = db.gisLayerDao().getAllGisLayersList().find { it.id == id }

        if (l != null) {

            db.gisLayerDao().update(l.copy(labelColumn = column))

            // Đồng bộ trường nhãn vào file tạm _proj4.json để lưu giữ cấu hình nhãn trên lớp tạm

            try {

                val file = File(l.filePath)

                val (_, proj4File) = getGisCacheFiles(context, file, l.fileType)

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

        db.gisLayerDao().insert(entity) 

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



    suspend fun savePatrolLog(incidentType: String, lat: Double, lon: Double, alt: Double, acc: Float, sat: Int, leader: String, vTime: String, vLoc: String, vName: String, vId: String, vAddr: String, vPhone: String, tools: String, persons: String, action: String, recs: String, notes: String, photo: String?, field: String = "Lâm nghiệp", logId: Long? = null): Long = withContext(Dispatchers.IO) {

        val safeLat = if (lat.isNaN() || lat.isInfinite()) 0.0 else lat

        val safeLon = if (lon.isNaN() || lon.isInfinite()) 0.0 else lon

        val safeAlt = if (alt.isNaN() || alt.isInfinite()) 0.0 else alt

        val safeAcc = if (acc.isNaN() || acc.isInfinite()) 0f else acc

        val currentSys = CoordinateSystemConverter.getActiveSystem(prefs)

        val (rawVx, rawVy) = CoordinateSystemConverter.fromWgs84(safeLat, safeLon, currentSys)

        val vx = if (rawVx.isNaN() || rawVx.isInfinite()) 0.0 else rawVx

        val vy = if (rawVy.isNaN() || rawVy.isInfinite()) 0.0 else rawVy

        val user = getUserSession()

        val entity = PatrolLogEntity(

            id = logId ?: 0L,

            incidentType = incidentType,

            discoveryTimeUtc = System.currentTimeMillis(),

            latitude = safeLat,

            longitude = safeLon,

            altitude = safeAlt,

            vn2000X = vx,

            vn2000Y = vy,

            accuracy = safeAcc,

            satellitesCount = sat,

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

            userEmail = user.email.ifEmpty { "nguyenbahung.ctdt@gmail.com" },

            displayColorHex = prefs.incidentColor

        )

        val finalId = if (logId != null) { db.patrolLogDao().update(entity); logId } else db.patrolLogDao().insert(entity)

        try {

            val reportFile = File(getExportDirectory(), "BaoCao_SuVu_$finalId".toNonAccent() + ".docx")

            WordExportHelper.exportPatrolLogToWord(

                context = context,

                log = entity.copy(id = finalId),

                systemName = currentSys.name,

                unitName = user.unit,

                email = user.email,

                phone = user.phoneNumber,

                outputFile = reportFile

            )

            queueEmailReport("[BVR] Nhật ký sự vụ: $incidentType", "Báo cáo sự vụ đính kèm.", "${reportFile.absolutePath}|${photo ?: ""}")

        } catch (e: Throwable) {

            Log.e("SurveyRepository", "Warning: Could not export Word report for PatrolLog_$finalId: ${e.message}")

        }

        finalId

    }



    suspend fun saveFloraFaunaLog(

        lat: Double, lon: Double, alt: Double, acc: Float, sat: Int,

        officer: String, appearance: String, features: String, count: String,

        habitat: String, temp: String, humidity: String, canopy: String,

        surroundPlants: String, specimens: String, photo: String?, logId: Long? = null

    ): Long = withContext(Dispatchers.IO) {

        val safeLat = if (lat.isNaN() || lat.isInfinite()) 0.0 else lat

        val safeLon = if (lon.isNaN() || lon.isInfinite()) 0.0 else lon

        val safeAlt = if (alt.isNaN() || alt.isInfinite()) 0.0 else alt

        val safeAcc = if (acc.isNaN() || acc.isInfinite()) 0f else acc

        val currentSys = CoordinateSystemConverter.getActiveSystem(prefs)

        val (rawVx, rawVy) = CoordinateSystemConverter.fromWgs84(safeLat, safeLon, currentSys)

        val vx = if (rawVx.isNaN() || rawVx.isInfinite()) 0.0 else rawVx

        val vy = if (rawVy.isNaN() || rawVy.isInfinite()) 0.0 else rawVy

        val user = getUserSession()

        val entity = FloraFaunaLogEntity(

            id = logId ?: 0L,

            officerName = officer, latitude = safeLat, longitude = safeLon, altitude = safeAlt,

            vn2000X = vx, vn2000Y = vy, accuracy = safeAcc, satellitesCount = sat,

            appearanceDescription = appearance, features = features, count = count,

            habitatType = habitat, temperature = temp, humidity = humidity,

            canopyCover = canopy, surroundingPlants = surroundPlants,

            specimens = specimens, photoPath = photo, userEmail = user.email,

            displayColorHex = prefs.floraFaunaColor

        )

        if (logId != null) { db.floraFaunaLogDao().update(entity); logId } else db.floraFaunaLogDao().insert(entity)

    }



    suspend fun saveNaturalImpactLog(

        lat: Double, lon: Double, alt: Double, acc: Float, sat: Int,

        officer: String, cause: String, otherCause: String, area: String,

        before: String, after: String, damage: String, time: String, photo: String?, logId: Long? = null

    ): Long = withContext(Dispatchers.IO) {

        val safeLat = if (lat.isNaN() || lat.isInfinite()) 0.0 else lat

        val safeLon = if (lon.isNaN() || lon.isInfinite()) 0.0 else lon

        val safeAlt = if (alt.isNaN() || alt.isInfinite()) 0.0 else alt

        val safeAcc = if (acc.isNaN() || acc.isInfinite()) 0f else acc

        val currentSys = CoordinateSystemConverter.getActiveSystem(prefs)

        val (rawVx, rawVy) = CoordinateSystemConverter.fromWgs84(safeLat, safeLon, currentSys)

        val vx = if (rawVx.isNaN() || rawVx.isInfinite()) 0.0 else rawVx

        val vy = if (rawVy.isNaN() || rawVy.isInfinite()) 0.0 else rawVy

        val user = getUserSession()

        val entity = NaturalImpactLogEntity(

            id = logId ?: 0L,

            officerName = officer, latitude = safeLat, longitude = safeLon, altitude = safeAlt,

            vn2000X = vx, vn2000Y = vy, accuracy = safeAcc, satellitesCount = sat,

            cause = cause, otherCause = otherCause, affectedArea = area,

            statusBefore = before, statusAfter = after, resourceDamage = damage,

            occurrenceTime = time, photoPath = photo, userEmail = user.email,

            displayColorHex = prefs.naturalImpactColor

        )

        if (logId != null) { db.naturalImpactLogDao().update(entity); logId } else db.naturalImpactLogDao().insert(entity)

    }



    suspend fun deletePatrolLog(id: Long) = withContext(Dispatchers.IO) { db.patrolLogDao().deleteById(id) }

    suspend fun deleteFloraFaunaLog(id: Long) = withContext(Dispatchers.IO) { db.floraFaunaLogDao().deleteById(id) }

    suspend fun deleteNaturalImpactLog(id: Long) = withContext(Dispatchers.IO) { db.naturalImpactLogDao().deleteById(id) }

    suspend fun updateWaypointColor(id: Long, color: String) = withContext(Dispatchers.IO) { val list = db.waypointDao().getAllWaypointsList(); val item = list.find { it.id == id }; if (item != null) db.waypointDao().update(item.copy(displayColorHex = color, isSynced = false)) }

    suspend fun updateWaypointTitle(id: Long, title: String) = withContext(Dispatchers.IO) { val list = db.waypointDao().getAllWaypointsList(); val item = list.find { it.id == id }; if (item != null) db.waypointDao().update(item.copy(title = title, isSynced = false)) }

    suspend fun updateTrackLogColor(id: Long, color: String) = withContext(Dispatchers.IO) { val item = db.trackLogDao().getById(id); if (item != null) db.trackLogDao().update(item.copy(displayColorHex = color, isSynced = false)) }

    suspend fun updateTrackLogTitle(id: Long, title: String) = withContext(Dispatchers.IO) { val item = db.trackLogDao().getById(id); if (item != null) db.trackLogDao().update(item.copy(title = title, isSynced = false)) }

    suspend fun updatePatrolLogColor(id: Long, color: String) = withContext(Dispatchers.IO) { val item = db.patrolLogDao().getById(id); if (item != null) db.patrolLogDao().update(item.copy(displayColorHex = color, isSynced = false)) }

    suspend fun updateFloraFaunaColor(id: Long, color: String) = withContext(Dispatchers.IO) { val item = db.floraFaunaLogDao().getById(id); if (item != null) db.floraFaunaLogDao().update(item.copy(displayColorHex = color, isSynced = false)) }

    suspend fun updateNaturalImpactColor(id: Long, color: String) = withContext(Dispatchers.IO) { val item = db.naturalImpactLogDao().getById(id); if (item != null) db.naturalImpactLogDao().update(item.copy(displayColorHex = color, isSynced = false)) }

    suspend fun updatePatrolLogTitle(id: Long, title: String) = withContext(Dispatchers.IO) { val item = db.patrolLogDao().getById(id); if (item != null) db.patrolLogDao().update(item.copy(incidentType = title, isSynced = false)) }

    suspend fun updatePolygonColor(id: Long, color: String) = withContext(Dispatchers.IO) { val item = db.polygonDao().getById(id); if (item != null) db.polygonDao().update(item.copy(displayColorHex = color, isSynced = false)) }

    suspend fun updatePolygonTitle(id: Long, title: String) = withContext(Dispatchers.IO) { val item = db.polygonDao().getById(id); if (item != null) db.polygonDao().update(item.copy(title = title, isSynced = false)) }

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

    suspend fun deletePolygon(id: Long) = withContext(Dispatchers.IO) { db.polygonDao().deleteById(id) }

    suspend fun saveDailyJournal(date: String, content: String, notes: String, weather: String = "", team: String = "", compartment: String = "", color: String = "#FF1976D2"): Long = withContext(Dispatchers.IO) { val user = getUserSession(); val existing = db.dailyJournalDao().getByDate(date); val entity = DailyJournalEntity(id = existing?.id ?: 0L, dateStr = date, content = content, notes = notes, userEmail = user.email.ifEmpty { "nguyenbahung.ctdt@gmail.com" }, linkedDataJson = getLinkedDataSummaryForDate(date), weather = weather, patrolTeam = team, patrolCompartment = compartment, displayColorHex = color); if (existing != null) { db.dailyJournalDao().update(entity); existing.id } else db.dailyJournalDao().insert(entity) }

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

    suspend fun exportFilteredDailyReportPackage(waypoints: List<WaypointEntity>, tracks: List<TrackLogEntity>, patrols: List<PatrolLogEntity>, polygons: List<PolygonEntity>, date: String): FullReportPackage = withContext(Dispatchers.IO) {

        val ts = System.currentTimeMillis()

        val dir = getExportDirectory()

        val user = getUserSession()

        val report = File(dir, "BaoCao_${date.replace("/", "_")}_$ts".toNonAccent() + ".docx")

        

        val activeSystemId = prefs.activeCoordinateSystem

        val systemName = CoordinateSystemConverter.SYSTEMS.find { it.id == activeSystemId }?.name ?: activeSystemId

        

        val gpxs = tracks.mapNotNull { 

            try {

                val f = File(dir, "track_${it.id}".toNonAccent() + ".gpx")

                GpxExporter.exportTrackLogToGpx(it, parseTrackPoints(it.pointsJson), f)

                f

            } catch (e: Throwable) { null }

        }

        val words = mutableListOf<File>()

        patrols.forEach { 

            try {

                val f = File(dir, "patrol_${it.id}".toNonAccent() + ".docx")

                WordExportHelper.exportPatrolLogToWord(context, it, systemName, user.unit, user.email, user.phoneNumber, f)?.let { words.add(it) }

            } catch (e: Throwable) { e.printStackTrace() }

        }

        

        val sdf = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault())

        val formattedDate = date.replace("/", "-")

        val ffLogs = try { db.floraFaunaLogDao().getAllLogsList().filter { sdf.format(java.util.Date(it.timestampUtc)) == formattedDate } } catch (e: Throwable) { emptyList() }

        ffLogs.forEach { 

            try {

                val f = File(dir, "ff_${it.id}".toNonAccent() + ".docx")

                WordExportHelper.exportFloraFaunaLogToWord(context, it, systemName, user.unit, user.email, user.phoneNumber, f)?.let { words.add(it) }

            } catch (e: Throwable) { e.printStackTrace() }

        }

        

        val niLogs = try { db.naturalImpactLogDao().getAllLogsList().filter { sdf.format(java.util.Date(it.timestampUtc)) == formattedDate } } catch (e: Throwable) { emptyList() }

        niLogs.forEach { 

            try {

                val f = File(dir, "ni_${it.id}".toNonAccent() + ".docx")

                WordExportHelper.exportNaturalImpactLogToWord(context, it, systemName, user.unit, user.email, user.phoneNumber, f)?.let { words.add(it) }

            } catch (e: Throwable) { e.printStackTrace() }

        }



        val pGpxs = polygons.mapNotNull { 

            try {

                val f = File(dir, "vung_${it.id}".toNonAccent() + ".gpx")

                GpxExporter.exportPolygonToGpx(it, f)

                f

            } catch (e: Throwable) { null }

        }

        

        val photoFilesMapFilter = mutableMapOf<String, File>()

        waypoints.forEach { wp -> wp.photoPath?.let { p -> val f = File(p); if (f.exists() && f.isFile) photoFilesMapFilter[f.name.lowercase()] = f } }

        patrols.forEach { p -> p.photoPath?.split("|")?.forEach { path -> if (path.isNotBlank()) { val f = File(path); if (f.exists() && f.isFile) photoFilesMapFilter[f.name.lowercase()] = f } } }

        ffLogs.forEach { l -> l.photoPath?.split("|")?.forEach { path -> if (path.isNotBlank()) { val f = File(path); if (f.exists() && f.isFile) photoFilesMapFilter[f.name.lowercase()] = f } } }

        niLogs.forEach { l -> l.photoPath?.split("|")?.forEach { path -> if (path.isNotBlank()) { val f = File(path); if (f.exists() && f.isFile) photoFilesMapFilter[f.name.lowercase()] = f } } }

        val photoFiles = photoFilesMapFilter.values.toList()



        try {

            WordExportHelper.exportSummaryToWord(context, "BÁO CÁO THỰC ĐỊA", "Báo cáo ngày $date\nCán bộ: ${user.displayName}\nĐơn vị: ${user.unit}", report)

        } catch (e: Throwable) { e.printStackTrace() }

        

        val all = mutableListOf<File>()

        if (report.exists()) all.add(report)

        all.addAll(gpxs); all.addAll(words); all.addAll(pGpxs); all.addAll(photoFiles)

        FullReportPackage(report, gpxs, photoFiles, all)

    }



    suspend fun exportFullDailyReportPackage(): FullReportPackage = withContext(Dispatchers.IO) {

        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault()).format(java.util.Date())

        val start = getStartOfDayTimestamp()

        val waypoints = try { db.waypointDao().getAllWaypointsList().filter { it.timestampUtc >= start } } catch (e: Throwable) { emptyList() }

        val tracks = try { db.trackLogDao().getAllTrackLogsList().filter { it.startTimeUtc >= start } } catch (e: Throwable) { emptyList() }

        val patrols = try { db.patrolLogDao().getAllPatrolLogsList().filter { it.discoveryTimeUtc >= start } } catch (e: Throwable) { emptyList() }

        val ffLogs = try { db.floraFaunaLogDao().getAllLogsList().filter { it.timestampUtc >= start } } catch (e: Throwable) { emptyList() }

        val niLogs = try { db.naturalImpactLogDao().getAllLogsList().filter { it.timestampUtc >= start } } catch (e: Throwable) { emptyList() }

        val polygons = try { db.polygonDao().getAllPolygonsList().filter { it.timestampUtc >= start } } catch (e: Throwable) { emptyList() }

        

        val user = getUserSession()

        val ts = System.currentTimeMillis()

        val dir = getExportDirectory()

        val reportFile = File(dir, "BaoCao_TongHop_$ts".toNonAccent() + ".docx")

        

        val gpxs = mutableListOf<File>()

        tracks.forEach { 

            try {

                val pts = parseTrackPoints(it.pointsJson)

                val f = File(dir, "track_${it.id}".toNonAccent() + ".gpx")

                GpxExporter.exportTrackLogToGpx(it, pts, f)

                gpxs.add(f)

            } catch (e: Throwable) { e.printStackTrace() }

        }

        

        val wayGpx = File(dir, "diem_$ts".toNonAccent() + ".gpx")

        if (waypoints.isNotEmpty()) {

            try { GpxExporter.exportWaypointsToGpx(waypoints, wayGpx) } catch (e: Throwable) { e.printStackTrace() }

        }

        

        val activeSystemId = prefs.activeCoordinateSystem

        val systemName = CoordinateSystemConverter.SYSTEMS.find { it.id == activeSystemId }?.name ?: activeSystemId



        val words = mutableListOf<File>()

        patrols.forEach { 

            try {

                val f = File(dir, "patrol_${it.id}".toNonAccent() + ".docx")

                WordExportHelper.exportPatrolLogToWord(context = context, log = it, systemName = systemName, unitName = user.unit, email = user.email, phone = user.phoneNumber, outputFile = f)?.let { words.add(it) }

            } catch (e: Throwable) { e.printStackTrace() }

        }

        ffLogs.forEach { 

            try {

                val f = File(dir, "ff_${it.id}".toNonAccent() + ".docx")

                WordExportHelper.exportFloraFaunaLogToWord(context = context, log = it, systemName = systemName, unitName = user.unit, email = user.email, phone = user.phoneNumber, outputFile = f)?.let { words.add(it) }

            } catch (e: Throwable) { e.printStackTrace() }

        }

        niLogs.forEach { 

            try {

                val f = File(dir, "ni_${it.id}".toNonAccent() + ".docx")

                WordExportHelper.exportNaturalImpactLogToWord(context = context, log = it, systemName = systemName, unitName = user.unit, email = user.email, phone = user.phoneNumber, outputFile = f)?.let { words.add(it) }

            } catch (e: Throwable) { e.printStackTrace() }

        }



        val polyGpxs = mutableListOf<File>()

        polygons.forEach { 

            try {

                val f = File(dir, "vung_${it.id}".toNonAccent() + ".gpx")

                GpxExporter.exportPolygonToGpx(it, f)

                polyGpxs.add(f)

            } catch (e: Throwable) { e.printStackTrace() }

        }

        

        val photoFilesMapFull = mutableMapOf<String, File>()

        waypoints.forEach { wp -> wp.photoPath?.let { p -> val f = File(p); if (f.exists() && f.isFile) photoFilesMapFull[f.name.lowercase()] = f } }

        patrols.forEach { p -> p.photoPath?.split("|")?.forEach { path -> if (path.isNotBlank()) { val f = File(path); if (f.exists() && f.isFile) photoFilesMapFull[f.name.lowercase()] = f } } }

        ffLogs.forEach { l -> l.photoPath?.split("|")?.forEach { path -> if (path.isNotBlank()) { val f = File(path); if (f.exists() && f.isFile) photoFilesMapFull[f.name.lowercase()] = f } } }

        niLogs.forEach { l -> l.photoPath?.split("|")?.forEach { path -> if (path.isNotBlank()) { val f = File(path); if (f.exists() && f.isFile) photoFilesMapFull[f.name.lowercase()] = f } } }

        val photoFiles = photoFilesMapFull.values.toList()



        try {

            WordExportHelper.exportSummaryToWord(context, "BÁO CÁO TỔNG HỢP", "Báo cáo tổng hợp ngày $today\nCán bộ: ${user.displayName}\nĐơn vị: ${user.unit}", reportFile)

        } catch (e: Throwable) { e.printStackTrace() }

        

        val all = mutableListOf<File>()

        if (reportFile.exists()) all.add(reportFile)

        if (wayGpx.exists()) all.add(wayGpx)

        all.addAll(gpxs); all.addAll(words); all.addAll(polyGpxs); all.addAll(photoFiles)

        val zipFile = try { ZipExporter.createZipFile(all, File(dir, "BaoCao_$today".toNonAccent() + ".zip").absolutePath) } catch (e: Throwable) { null }

        FullReportPackage(reportFile, gpxs, photoFiles, all, zipFile)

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

                        displayColorHex = obj.optString("displayColorHex", "#FFD32F2F")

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

        val privatePicsDir = context.getExternalFilesDir(android.os.Environment.DIRECTORY_PICTURES)?.let { File(it, "BaoVeRung") }

        

        val publicFiles = if (publicPicsDir.exists()) publicPicsDir.listFiles()?.filter { listOf("jpg", "jpeg", "png").contains(it.extension.lowercase()) } ?: emptyList() else emptyList()

        val privateFiles = if (privatePicsDir != null && privatePicsDir.exists()) privatePicsDir.listFiles()?.filter { listOf("jpg", "jpeg", "png").contains(it.extension.lowercase()) } ?: emptyList() else emptyList()

        

        val allNames = (publicFiles + privateFiles).map { it.name.lowercase() }.toSet()

        allNames.size + 1

    }



    suspend fun getAllPhotoFiles(): List<File> = withContext(Dispatchers.IO) {

        val photoFilesMap = mutableMapOf<String, File>()



        // 1. Ưu tiên hàng đầu: Thư mục bộ nhớ công cộng (Pictures/BaoVeRung) theo yêu cầu người dùng

        val publicPicsDir = File(android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_PICTURES), "BaoVeRung")

        if (publicPicsDir.exists()) {

            publicPicsDir.listFiles()?.forEach { f ->

                if (f.exists() && f.isFile && listOf("jpg", "jpeg", "png").contains(f.extension.lowercase())) {

                    photoFilesMap[f.name.lowercase()] = f

                }

            }

        }



        // 2. Thu gom ảnh từ cơ sở dữ liệu (nếu chưa có trong danh sách công cộng)

        val waypoints = db.waypointDao().getAllWaypointsList()

        waypoints.forEach { wp ->

            wp.photoPath?.let { p ->

                val f = File(p)

                if (f.exists() && f.isFile && !photoFilesMap.containsKey(f.name.lowercase())) {

                    photoFilesMap[f.name.lowercase()] = f

                }

            }

        }



        val patrols = db.patrolLogDao().getAllPatrolLogsList()

        patrols.forEach { p ->

            p.photoPath?.split("|")?.forEach { path ->

                if (path.isNotBlank()) {

                    val f = File(path)

                    if (f.exists() && f.isFile && !photoFilesMap.containsKey(f.name.lowercase())) {

                        photoFilesMap[f.name.lowercase()] = f

                    }

                }

            }

        }



        val ffLogs = db.floraFaunaLogDao().getAllLogsList()

        ffLogs.forEach { l ->

            l.photoPath?.split("|")?.forEach { path ->

                if (path.isNotBlank()) {

                    val f = File(path)

                    if (f.exists() && f.isFile && !photoFilesMap.containsKey(f.name.lowercase())) {

                        photoFilesMap[f.name.lowercase()] = f

                    }

                }

            }

        }



        val niLogs = db.naturalImpactLogDao().getAllLogsList()

        niLogs.forEach { l ->

            l.photoPath?.split("|")?.forEach { path ->

                if (path.isNotBlank()) {

                    val f = File(path)

                    if (f.exists() && f.isFile && !photoFilesMap.containsKey(f.name.lowercase())) {

                        photoFilesMap[f.name.lowercase()] = f

                    }

                }

            }

        }



        // 3. Thư mục riêng của ứng dụng (chỉ bổ sung nếu tên ảnh chưa từng có)

        val privatePicsDir = context.getExternalFilesDir(android.os.Environment.DIRECTORY_PICTURES)?.let { File(it, "BaoVeRung") }

        if (privatePicsDir != null && privatePicsDir.exists()) {

            privatePicsDir.listFiles()?.forEach { f ->

                if (f.exists() && f.isFile && listOf("jpg", "jpeg", "png").contains(f.extension.lowercase())) {

                    if (!photoFilesMap.containsKey(f.name.lowercase())) {

                        photoFilesMap[f.name.lowercase()] = f

                    }

                }

            }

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

            val cleanOfficer = officerName.toNonAccent().replace("[^a-zA-Z0-9]".toRegex(), "")

            val activeSystemId = prefs.activeCoordinateSystem

            val systemName = CoordinateSystemConverter.SYSTEMS.find { it.id == activeSystemId }?.name ?: activeSystemId



            // 3. Ánh xạ từng ảnh với ngày phát sinh chuẩn (yyyy-MM-dd)

            val photoToDateMap = mutableMapOf<File, String>()

            waypoints.forEach { w ->

                w.photoPath?.let { p ->

                    val f = File(p)

                    if (f.exists() && f.isFile) photoToDateMap[f] = sdf.format(java.util.Date(w.timestampUtc))

                }

            }

            patrols.forEach { p ->

                p.photoPath?.split("|")?.forEach { path ->

                    if (path.isNotBlank()) {

                        val f = File(path)

                        if (f.exists() && f.isFile) photoToDateMap[f] = sdf.format(java.util.Date(p.discoveryTimeUtc))

                    }

                }

            }

            ffLogs.forEach { l ->

                l.photoPath?.split("|")?.forEach { path ->

                    if (path.isNotBlank()) {

                        val f = File(path)

                        if (f.exists() && f.isFile) photoToDateMap[f] = sdf.format(java.util.Date(l.timestampUtc))

                    }

                }

            }

            niLogs.forEach { l ->

                l.photoPath?.split("|")?.forEach { path ->

                    if (path.isNotBlank()) {

                        val f = File(path)

                        if (f.exists() && f.isFile) photoToDateMap[f] = sdf.format(java.util.Date(l.timestampUtc))

                    }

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

            journals.forEach { 

                if (it.dateStr.isNotBlank()) allDates.add(it.dateStr.replace("/", "-")) 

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



                // 5.1. Điểm khảo sát theo ngày (Diem_<CanBo>_<Date>.gpx)

                val dayWaypoints = waypoints.filter { sdf.format(java.util.Date(it.timestampUtc)) == dateStr }

                if (dayWaypoints.isNotEmpty()) {

                    val fileName = "Diem_${cleanOfficer}_$dateStr.gpx"

                    if (!syncedFileNames.contains(fileName.lowercase())) {

                        val tempGpx = File(exportDir, fileName)

                        GpxExporter.exportWaypointsToGpx(dayWaypoints, tempGpx)

                        if (tempGpx.exists()) {

                            uploadFileToDateFolder(tempGpx, "application/gpx+xml", fileName)

                        }

                    } else {

                        skippedCount++

                    }

                }



                // 5.2. Đường / vệt / Tracklog theo ngày (Track_<CanBo>_<id>_<Title>.gpx)

                val dayTracks = tracks.filter { sdf.format(java.util.Date(it.startTimeUtc)) == dateStr }

                for (t in dayTracks) {

                    val cleanTitle = t.title.ifEmpty { "Track_${t.id}" }.toNonAccent().replace("[^a-zA-Z0-9_-]".toRegex(), "_")

                    val fileName = "Track_${cleanOfficer}_${t.id}_$cleanTitle.gpx"

                    if (!syncedFileNames.contains(fileName.lowercase())) {

                        val pts = parseTrackPoints(t.pointsJson)

                        val tempGpx = File(exportDir, fileName)

                        GpxExporter.exportTrackLogToGpx(t, pts, tempGpx)

                        if (tempGpx.exists()) {

                            uploadFileToDateFolder(tempGpx, "application/gpx+xml", fileName)

                        }

                    } else {

                        skippedCount++

                    }

                }



                // 5.3. Vùng khảo sát theo ngày (Vung_<CanBo>_<id>_<Title>.gpx)

                val dayPolygons = polygons.filter { sdf.format(java.util.Date(it.timestampUtc)) == dateStr }

                for (p in dayPolygons) {

                    val cleanTitle = p.title.ifEmpty { "Vung_${p.id}" }.toNonAccent().replace("[^a-zA-Z0-9_-]".toRegex(), "_")

                    val fileName = "Vung_${cleanOfficer}_${p.id}_$cleanTitle.gpx"

                    if (!syncedFileNames.contains(fileName.lowercase())) {

                        val tempGpx = File(exportDir, fileName)

                        GpxExporter.exportPolygonToGpx(p, tempGpx)

                        if (tempGpx.exists()) {

                            uploadFileToDateFolder(tempGpx, "application/gpx+xml", fileName)

                        }

                    } else {

                        skippedCount++

                    }

                }



                // 5.4. Nhật ký sự vụ vi phạm theo ngày (SuVu_<CanBo>_<id>_<LoaiSuVu>.docx)

                val dayPatrols = patrols.filter { sdf.format(java.util.Date(it.discoveryTimeUtc)) == dateStr }

                for (p in dayPatrols) {

                    val cleanType = p.incidentType.ifEmpty { "SuVu_${p.id}" }.toNonAccent().replace("[^a-zA-Z0-9_-]".toRegex(), "_")

                    val fileName = "SuVu_${cleanOfficer}_${p.id}_$cleanType.docx"

                    if (!syncedFileNames.contains(fileName.lowercase())) {

                        val tempDoc = File(exportDir, fileName)

                        WordExportHelper.exportPatrolLogToWord(context, p, systemName, user.unit, user.email, user.phoneNumber, tempDoc)

                        if (tempDoc.exists()) {

                            uploadFileToDateFolder(tempDoc, "application/vnd.openxmlformats-officedocument.wordprocessingml.document", fileName)

                        }

                    } else {

                        skippedCount++

                    }

                }



                // 5.5. Động thực vật theo ngày (DTV_<CanBo>_<id>_<TenLoai>.docx)

                val dayFf = ffLogs.filter { sdf.format(java.util.Date(it.timestampUtc)) == dateStr }

                for (f in dayFf) {

                    val cleanName = f.vietnameseName.ifEmpty { f.scientificName.ifEmpty { "DTV_${f.id}" } }.toNonAccent().replace("[^a-zA-Z0-9_-]".toRegex(), "_")

                    val fileName = "DTV_${cleanOfficer}_${f.id}_$cleanName.docx"

                    if (!syncedFileNames.contains(fileName.lowercase())) {

                        val tempDoc = File(exportDir, fileName)

                        WordExportHelper.exportFloraFaunaLogToWord(context, f, systemName, user.unit, user.email, user.phoneNumber, tempDoc)

                        if (tempDoc.exists()) {

                            uploadFileToDateFolder(tempDoc, "application/vnd.openxmlformats-officedocument.wordprocessingml.document", fileName)

                        }

                    } else {

                        skippedCount++

                    }

                }



                // 5.6. Tác động tự nhiên theo ngày (TDTN_<CanBo>_<id>_<LoaiTacDong>.docx)

                val dayNi = niLogs.filter { sdf.format(java.util.Date(it.timestampUtc)) == dateStr }

                for (n in dayNi) {

                    val cleanCause = n.impactType.ifEmpty { n.cause.ifEmpty { "TDTN_${n.id}" } }.toNonAccent().replace("[^a-zA-Z0-9_-]".toRegex(), "_")

                    val fileName = "TDTN_${cleanOfficer}_${n.id}_$cleanCause.docx"

                    if (!syncedFileNames.contains(fileName.lowercase())) {

                        val tempDoc = File(exportDir, fileName)

                        WordExportHelper.exportNaturalImpactLogToWord(context, n, systemName, user.unit, user.email, user.phoneNumber, tempDoc)

                        if (tempDoc.exists()) {

                            uploadFileToDateFolder(tempDoc, "application/vnd.openxmlformats-officedocument.wordprocessingml.document", fileName)

                        }

                    } else {

                        skippedCount++

                    }

                }



                // 5.7. Nhật ký công tác theo ngày (NhatKy_<CanBo>_<Date>.docx)

                val dayJournal = journals.find { it.dateStr == dateStr || it.dateStr.replace("/", "-") == dateStr || sdf.format(java.util.Date(it.timestampUtc)) == dateStr }

                if (dayJournal != null) {

                    val fileName = "NhatKy_${cleanOfficer}_$dateStr.docx"

                    if (!syncedFileNames.contains(fileName.lowercase())) {

                        val tempDoc = File(exportDir, fileName)

                        WordExportHelper.exportDailyJournalToWord(context, dayJournal, systemName, officerName, user.unit, user.email, user.phoneNumber, tempDoc)

                        if (tempDoc.exists()) {

                            uploadFileToDateFolder(tempDoc, "application/vnd.openxmlformats-officedocument.wordprocessingml.document", fileName)

                        }

                    } else {

                        skippedCount++

                    }

                }



                // 5.8. Sao lưu JSON chi tiết của ngày (DuLieu_<CanBo>_<Date>.json)

                val hasAnyDayData = dayWaypoints.isNotEmpty() || dayTracks.isNotEmpty() || dayPolygons.isNotEmpty() || dayPatrols.isNotEmpty() || dayFf.isNotEmpty() || dayNi.isNotEmpty() || dayJournal != null

                if (hasAnyDayData) {

                    val fileNameJson = "DuLieu_${cleanOfficer}_$dateStr.json"

                    if (!syncedFileNames.contains(fileNameJson.lowercase())) {

                        val jsonContent = exportDateDataToJsonString(dateStr, dayWaypoints, dayTracks, dayPolygons, dayPatrols, dayFf, dayNi, dayJournal)

                        val tempJson = File(exportDir, fileNameJson)

                        tempJson.writeText(jsonContent, Charsets.UTF_8)

                        uploadFileToDateFolder(tempJson, "application/json", fileNameJson)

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



data class FullReportPackage(val summaryReportFile: File, val gpxTrackFiles: List<File>, val photoFiles: List<File>, val allAttachmentFiles: List<File>, val zipFile: File? = null)