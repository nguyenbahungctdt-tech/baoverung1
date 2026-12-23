package com.baoverung.app.repository

import android.util.Log
import com.baoverung.app.data.local.entity.PatrolLogEntity
import com.baoverung.app.data.local.entity.TrackLogEntity
import com.baoverung.app.data.local.entity.WaypointEntity
import com.baoverung.app.data.local.entity.DailyJournalEntity
import com.baoverung.app.data.model.UserSession
import com.baoverung.app.gis.CoordinateSystemConverter
import com.baoverung.app.util.ReportNamingHelper
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.storage.FirebaseStorage
import kotlinx.coroutines.tasks.await
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

data class KeyValidationResult(
    val isValid: Boolean,
    val message: String? = null,
    val permissions: String = "FULL",
    val autoGpx: Boolean = false,
    val canSync: Boolean = true,
    val isNetworkError: Boolean = false,
    val isNewActivation: Boolean = false,
    val registeredName: String = "",
    val registeredEmail: String = "",
    val registeredPhone: String = "",
    val registeredUnit: String = "",
    val registeredDept: String = ""
)

class CloudSyncRepository {

    init {
        try {
            // Only try if Firebase is initialized
            FirebaseDatabase.getInstance().setPersistenceEnabled(true)
        } catch (e: Exception) {
            Log.e("CloudSync", "Firebase not initialized or persistence already set: ${e.message}")
        }
    }

    private fun jsonToList(json: String?): List<Map<String, Any>> {
        if (json.isNullOrEmpty()) return emptyList()
        val list = mutableListOf<Map<String, Any>>()
        try {
            val array = org.json.JSONArray(json)
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                val map = mutableMapOf<String, Any>()
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    map[key] = obj.get(key)
                }
                list.add(map)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return list
    }

    private fun getDb() = try { FirebaseDatabase.getInstance() } catch (e: Exception) { null }
    private fun getDbRef() = getDb()?.reference
    private fun getStorage() = try { FirebaseStorage.getInstance() } catch (e: Exception) { null }

    private fun sanitizeKey(input: String): String {
        return input.trim().replace(".", "_").replace("#", "_")
            .replace("$", "_").replace("[", "_").replace("]", "_")
            .replace("/", "-")
    }

    private suspend fun uploadPhotoFiles(localPaths: String?, remotePrefix: String): String? {
        if (localPaths.isNullOrBlank()) return null
        val storage = getStorage() ?: return null
        val paths = localPaths.split("|").map { it.trim() }.filter { it.isNotEmpty() }
        if (paths.isEmpty()) return null

        val uploadedUrls = mutableListOf<String>()
        for ((index, path) in paths.withIndex()) {
            val remotePath = if (paths.size > 1) "${remotePrefix}_$index.jpg" else "$remotePrefix.jpg"
            try {
                val uploadUri: android.net.Uri? = when {
                    path.startsWith("content://") -> android.net.Uri.parse(path)
                    path.startsWith("file://") -> {
                        val f = File(android.net.Uri.parse(path).path ?: "")
                        if (f.exists() && f.length() > 0L) android.net.Uri.fromFile(f) else null
                    }
                    else -> {
                        val f = File(path)
                        if (f.exists() && f.length() > 0L) android.net.Uri.fromFile(f) else null
                    }
                }
                if (uploadUri != null) {
                    val ref = storage.reference.child(remotePath)
                    ref.putFile(uploadUri).await()
                    val url = ref.downloadUrl.await().toString()
                    if (url.isNotBlank()) {
                        uploadedUrls.add(url)
                    }
                } else {
                    Log.w("CloudSync", "Photo file not found: $path")
                }
            } catch (e: Exception) {
                Log.e("CloudSync", "Storage upload error for $path: ${e.localizedMessage}")
            }
        }
        return if (uploadedUrls.isNotEmpty()) uploadedUrls.joinToString("|") else null
    }

    private suspend fun uploadFile(localPath: String?, remotePath: String): String? {
        return uploadPhotoFiles(localPath, remotePath.removeSuffix(".jpg"))
    }

    private fun buildOfficerKey(unit: String, dept: String, name: String, fallback: String = "CanBo"): String {
        val raw = "${unit.trim()}_${dept.trim()}_${name.trim()}"
        return sanitizeKey(raw).ifEmpty { fallback }
    }

    suspend fun updatePersonnelInfo(user: UserSession) {
        try {
            val officerKey = buildOfficerKey(user.unit, user.department, user.displayName)
            val data = mapOf(
                "name" to user.displayName,
                "phone" to user.phoneNumber,
                "email" to user.email,
                "unit" to user.unit,
                "department" to user.department,
                "registrationKey" to user.registrationKey,
                "lastActive" to System.currentTimeMillis(),
                "permissions" to user.permissions,
                "canSync" to user.canSync
            )
            getDbRef()?.child("GlobalOfficers")?.child(officerKey)?.setValue(data)?.await()
        } catch (e: Exception) {
            Log.e("CloudSync", "Personnel update failed: ${e.localizedMessage}")
        }
    }

    suspend fun syncWaypoint(user: UserSession, wp: WaypointEntity, cm: Double, province: String, zone: Int, systemName: String = "VN2000"): Boolean {
        if (user.isOfflineMode) return false
        return try {
            val dateStr = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date(wp.timestampUtc))
            val sUnit = sanitizeKey(user.unit).ifEmpty { "DonVi" }
            val sOfficer = sanitizeKey(user.displayName).ifEmpty { "CanBo" }
            val path = "Units/$sUnit/$sOfficer/Surveys/$dateStr/Waypoints/${wp.id}"

            val cloudPhotoUrl = if (!wp.photoPath.isNullOrEmpty()) {
                val cleanOfficer = ReportNamingHelper.cleanOfficerName(user.displayName)
                val remotePrefix = "SurveyMedia/$sUnit/$sOfficer/$dateStr/diemmoc_${cleanOfficer}_${ReportNamingHelper.formatDate(wp.timestampUtc)}_id${wp.id}"
                uploadPhotoFiles(wp.photoPath, remotePrefix)
            } else null

            val data = mapOf(
                "id" to wp.id,
                "title" to wp.title,
                "description" to wp.description,
                "latitude" to wp.latitude,
                "longitude" to wp.longitude,
                "altitude" to wp.altitude,
                "vn2000X" to wp.vn2000X,
                "vn2000Y" to wp.vn2000Y,
                "coordSystem" to systemName,
                "centralMeridian" to cm,
                "province" to province,
                "timestamp" to wp.timestampUtc,
                "photoUrl" to (cloudPhotoUrl ?: wp.photoPath),
                "displayColorHex" to wp.displayColorHex,
                "department" to user.department,
                "compartment" to wp.compartment,
                "subCompartment" to wp.subCompartment,
                "plot" to wp.plot,
                "forestOwner" to wp.forestOwner
            )

            getDbRef()?.child(path)?.setValue(data)?.await()
            updatePersonnelInfo(user)
            Log.d("CloudSync", "Synced WP ${wp.id}")
            true
        } catch (e: Exception) {
            Log.e("CloudSync", "WP sync error: ${e.localizedMessage}")
            false
        }
    }

    suspend fun syncTrack(user: UserSession, trk: TrackLogEntity, cm: Double, province: String, zone: Int, systemName: String = "VN2000"): Boolean {
        if (user.isOfflineMode) return false
        return try {
            val dateStr = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date(trk.startTimeUtc))
            val sUnit = sanitizeKey(user.unit).ifEmpty { "DonVi" }
            val sOfficer = sanitizeKey(user.displayName).ifEmpty { "CanBo" }
            val path = "Units/$sUnit/$sOfficer/Surveys/$dateStr/Tracks/${trk.id}"

            val sampledList = jsonToList(trk.sampledPointsJson)
            val representativePoints = sampledList.map { pt ->
                val lat = pt["latitude"] as? Double ?: 0.0
                val lon = pt["longitude"] as? Double ?: 0.0
                val (vx, vy) = CoordinateSystemConverter.wgs84ToVn2000(lat, lon, cm, zone)
                mapOf(
                    "latitude" to lat,
                    "longitude" to lon,
                    "vn2000X" to vx,
                    "vn2000Y" to vy,
                    "altitude" to (pt["altitude"] as? Double ?: 0.0),
                    "timestamp" to (pt["timestampUtc"] as? Long ?: 0L)
                )
            }

            val data = mapOf(
                "id" to trk.id,
                "title" to trk.title,
                "startTime" to trk.startTimeUtc,
                "endTime" to trk.endTimeUtc,
                "distance" to trk.totalDistanceMeters,
                "pointsJson" to trk.pointsJson,
                "sampledPoints" to representativePoints,
                "coordSystem" to systemName,
                "centralMeridian" to cm,
                "province" to province,
                "category" to trk.category,
                "displayColorHex" to trk.displayColorHex,
                "department" to user.department
            )

            getDbRef()?.child(path)?.setValue(data)?.await()
            updatePersonnelInfo(user)
            Log.d("CloudSync", "Synced Track ${trk.id}")
            true
        } catch (e: Exception) {
            Log.e("CloudSync", "Track sync error: ${e.localizedMessage}")
            false
        }
    }

    suspend fun syncPolygon(user: UserSession, p: com.baoverung.app.data.local.entity.PolygonEntity, cm: Double, province: String, zone: Int, systemName: String = "VN2000"): Boolean {
        if (user.isOfflineMode) return false
        return try {
            val dateStr = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date(p.timestampUtc))
            val sUnit = sanitizeKey(user.unit).ifEmpty { "DonVi" }
            val sOfficer = sanitizeKey(user.displayName).ifEmpty { "CanBo" }
            val path = "Units/$sUnit/$sOfficer/Surveys/$dateStr/Polygons/${p.id}"

            val (cvx, cvy) = CoordinateSystemConverter.wgs84ToVn2000(p.centroidLat, p.centroidLon, cm, zone)

            val data = mapOf(
                "id" to p.id,
                "title" to p.title,
                "description" to p.description,
                "areaSquareMeters" to p.areaSquareMeters,
                "areaHa" to p.areaHa,
                "perimeterMeters" to p.perimeterMeters,
                "centroidLat" to p.centroidLat,
                "centroidLon" to p.centroidLon,
                "centroidVn2000X" to cvx,
                "centroidVn2000Y" to cvy,
                "pointsJson" to p.pointsJson,
                "coordSystem" to systemName,
                "centralMeridian" to cm,
                "province" to (if (p.province.isNotBlank()) p.province else province),
                "district" to p.district,
                "commune" to p.commune,
                "forestOwner" to p.forestOwner,
                "compartment" to p.compartment,
                "subCompartment" to p.subCompartment,
                "plot" to p.plot,
                "forestCategory" to p.forestCategory,
                "landTypeCode" to p.landTypeCode,
                "displayColorHex" to p.displayColorHex,
                "timestamp" to p.timestampUtc,
                "department" to user.department
            )

            getDbRef()?.child(path)?.setValue(data)?.await()
            updatePersonnelInfo(user)
            Log.d("CloudSync", "Synced Polygon ${p.id}")
            true
        } catch (e: Exception) {
            Log.e("CloudSync", "Polygon sync error: ${e.localizedMessage}")
            false
        }
    }

    suspend fun syncPatrol(user: UserSession, p: PatrolLogEntity, cm: Double, province: String, zone: Int, systemName: String = "VN2000"): Boolean {
        if (user.isOfflineMode) return false
        return try {
            val dateStr = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date(p.discoveryTimeUtc))
            val sUnit = sanitizeKey(user.unit).ifEmpty { "DonVi" }
            val sOfficer = sanitizeKey(user.displayName).ifEmpty { "CanBo" }
            val cleanOfficer = ReportNamingHelper.cleanOfficerName(user.displayName)
            val path = "Units/$sUnit/$sOfficer/Surveys/$dateStr/Patrols/${p.id}"

            val cloudPhotoUrl = if (!p.photoPath.isNullOrEmpty()) {
                val remotePrefix = "SurveyMedia/$sUnit/$sOfficer/$dateStr/bienban_suvu_${cleanOfficer}_${ReportNamingHelper.formatDate(p.discoveryTimeUtc)}_id${p.id}"
                uploadPhotoFiles(p.photoPath, remotePrefix)
            } else null

            val loc = p.violationLocation.ifEmpty {
                listOf(p.plot.takeIf { it.isNotBlank() }?.let { "Lô $it" },
                       p.subCompartment.takeIf { it.isNotBlank() }?.let { "Khoảnh $it" },
                       p.compartment.takeIf { it.isNotBlank() }?.let { "TK $it" },
                       p.commune, p.district, p.province)
                    .filterNotNull().filter { it.isNotBlank() }.joinToString(", ")
            }

            val data = mapOf(
                "id" to p.id,
                "incidentType" to p.incidentType,
                "discoveryTime" to p.discoveryTimeUtc,
                "latitude" to p.latitude,
                "longitude" to p.longitude,
                "altitude" to p.altitude,
                "vn2000X" to p.vn2000X,
                "vn2000Y" to p.vn2000Y,
                "coordSystem" to systemName,
                "centralMeridian" to cm,
                "province" to (if (p.province.isNotBlank()) p.province else province),
                "district" to p.district,
                "commune" to p.commune,
                "leader" to p.leaderName,
                "violationTime" to p.violationTime,
                "location" to loc,
                "violatorName" to p.violatorName,
                "violatorIdCard" to p.violatorIdCard,
                "violatorAddress" to p.violatorAddress,
                "violatorPhone" to p.violatorPhone,
                "confiscatedTools" to p.confiscatedTools,
                "confiscatedVolume" to p.confiscatedVolume,
                "relatedPersons" to p.relatedPersons,
                "legalBasis" to p.legalBasis,
                "action" to p.onSiteAction,
                "onSiteRecordings" to p.onSiteRecordings,
                "notes" to p.notes,
                "violationField" to p.violationField,
                "forestOwner" to p.forestOwner,
                "compartment" to p.compartment,
                "subCompartment" to p.subCompartment,
                "plot" to p.plot,
                "forestCategory" to p.forestCategory,
                "photoUrl" to (cloudPhotoUrl ?: p.photoPath),
                "mapExtractPdfPath" to p.mapExtractPdfPath,
                "displayColorHex" to p.displayColorHex,
                "department" to user.department
            )

            getDbRef()?.child(path)?.setValue(data)?.await()
            updatePersonnelInfo(user)
            Log.d("CloudSync", "Synced Patrol ${p.id}")
            true
        } catch (e: Exception) {
            Log.e("CloudSync", "Patrol sync error: ${e.localizedMessage}")
            false
        }
    }

    suspend fun syncFloraFauna(user: UserSession, l: com.baoverung.app.data.local.entity.FloraFaunaLogEntity, cm: Double, province: String, zone: Int, systemName: String = "VN2000"): Boolean {
        if (user.isOfflineMode) return false
        return try {
            val dateStr = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date(l.timestampUtc))
            val sUnit = sanitizeKey(user.unit).ifEmpty { "DonVi" }
            val sOfficer = sanitizeKey(user.displayName).ifEmpty { "CanBo" }
            val cleanOfficer = ReportNamingHelper.cleanOfficerName(user.displayName)
            val path = "Units/$sUnit/$sOfficer/Surveys/$dateStr/FloraFauna/${l.id}"

            val cloudPhotoUrl = if (!l.photoPath.isNullOrEmpty()) {
                val remotePrefix = "SurveyMedia/$sUnit/$sOfficer/$dateStr/phieughinhan_dongthucvat_${cleanOfficer}_${ReportNamingHelper.formatDate(l.timestampUtc)}_id${l.id}"
                uploadPhotoFiles(l.photoPath, remotePrefix)
            } else null

            val data = mapOf(
                "id" to l.id,
                "officerName" to l.officerName,
                "timestamp" to l.timestampUtc,
                "latitude" to l.latitude,
                "longitude" to l.longitude,
                "altitude" to l.altitude,
                "vn2000X" to l.vn2000X,
                "vn2000Y" to l.vn2000Y,
                "coordSystem" to systemName,
                "centralMeridian" to cm,
                "province" to province,
                "vietnameseName" to l.vietnameseName,
                "scientificName" to l.scientificName,
                "protectionGroup" to l.protectionGroup,
                "iucnStatus" to l.iucnStatus,
                "treeHeight" to l.treeHeight,
                "diameterDbh" to l.diameterDbh,
                "density" to l.density,
                "compartment" to l.compartment,
                "subCompartment" to l.subCompartment,
                "plot" to l.plot,
                "appearanceDescription" to l.appearanceDescription,
                "features" to l.features,
                "count" to l.count,
                "habitatType" to l.habitatType,
                "temperature" to l.temperature,
                "humidity" to l.humidity,
                "canopyCover" to l.canopyCover,
                "surroundingPlants" to l.surroundingPlants,
                "specimens" to l.specimens,
                "photoUrl" to (cloudPhotoUrl ?: l.photoPath),
                "mapExtractPdfPath" to l.mapExtractPdfPath,
                "displayColorHex" to l.displayColorHex,
                "department" to user.department
            )

            getDbRef()?.child(path)?.setValue(data)?.await()
            updatePersonnelInfo(user)
            Log.d("CloudSync", "Synced FloraFauna ${l.id}")
            true
        } catch (e: Exception) {
            Log.e("CloudSync", "FloraFauna sync error: ${e.localizedMessage}")
            false
        }
    }

    suspend fun syncNaturalImpact(user: UserSession, l: com.baoverung.app.data.local.entity.NaturalImpactLogEntity, cm: Double, province: String, zone: Int, systemName: String = "VN2000"): Boolean {
        if (user.isOfflineMode) return false
        return try {
            val dateStr = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date(l.timestampUtc))
            val sUnit = sanitizeKey(user.unit).ifEmpty { "DonVi" }
            val sOfficer = sanitizeKey(user.displayName).ifEmpty { "CanBo" }
            val cleanOfficer = ReportNamingHelper.cleanOfficerName(user.displayName)
            val path = "Units/$sUnit/$sOfficer/Surveys/$dateStr/NaturalImpacts/${l.id}"

            val cloudPhotoUrl = if (!l.photoPath.isNullOrEmpty()) {
                val remotePrefix = "SurveyMedia/$sUnit/$sOfficer/$dateStr/phieughinhan_tacdongtn_${cleanOfficer}_${ReportNamingHelper.formatDate(l.timestampUtc)}_id${l.id}"
                uploadPhotoFiles(l.photoPath, remotePrefix)
            } else null

            val data = mapOf(
                "id" to l.id,
                "officerName" to l.officerName,
                "timestamp" to l.timestampUtc,
                "latitude" to l.latitude,
                "longitude" to l.longitude,
                "altitude" to l.altitude,
                "vn2000X" to l.vn2000X,
                "vn2000Y" to l.vn2000Y,
                "coordSystem" to systemName,
                "centralMeridian" to cm,
                "province" to province,
                "impactType" to l.impactType,
                "cause" to l.cause,
                "otherCause" to l.otherCause,
                "affectedArea" to l.affectedArea,
                "affectedAreaHa" to l.affectedAreaHa,
                "fireSeverity" to l.fireSeverity,
                "damagedForestType" to l.damagedForestType,
                "compartment" to l.compartment,
                "subCompartment" to l.subCompartment,
                "plot" to l.plot,
                "statusBefore" to l.statusBefore,
                "statusAfter" to l.statusAfter,
                "resourceDamage" to l.resourceDamage,
                "occurrenceTime" to l.occurrenceTime,
                "photoUrl" to (cloudPhotoUrl ?: l.photoPath),
                "mapExtractPdfPath" to l.mapExtractPdfPath,
                "displayColorHex" to l.displayColorHex,
                "department" to user.department
            )

            getDbRef()?.child(path)?.setValue(data)?.await()
            updatePersonnelInfo(user)
            Log.d("CloudSync", "Synced NaturalImpact ${l.id}")
            true
        } catch (e: Exception) {
            Log.e("CloudSync", "NaturalImpact sync error: ${e.localizedMessage}")
            false
        }
    }

    suspend fun syncDailyJournal(user: UserSession, journal: DailyJournalEntity, cm: Double, province: String, zone: Int, systemName: String = "VN2000"): Boolean {
        if (user.isOfflineMode) return false
        return try {
            val sUnit = sanitizeKey(user.unit).ifEmpty { "DonVi" }
            val sOfficer = sanitizeKey(user.displayName).ifEmpty { "CanBo" }
            val path = "Units/$sUnit/$sOfficer/Surveys/${journal.dateStr}/DailyJournal"

            val data = mapOf(
                "id" to journal.id,
                "date" to journal.dateStr,
                "timestamp" to journal.timestampUtc,
                "content" to journal.content,
                "notes" to journal.notes,
                "weather" to journal.weather,
                "patrolTeam" to journal.patrolTeam,
                "patrolCompartment" to journal.patrolCompartment,
                "linkedData" to journal.linkedDataJson,
                "coordSystem" to systemName,
                "centralMeridian" to cm,
                "province" to (if (journal.province.isNotBlank()) journal.province else province),
                "district" to journal.district,
                "commune" to journal.commune,
                "forestOwner" to journal.forestOwner,
                "patrolRoute" to journal.patrolRoute,
                "fireRiskLevel" to journal.fireRiskLevel,
                "mapExtractPdfPath" to journal.mapExtractPdfPath,
                "displayColorHex" to journal.displayColorHex,
                "department" to user.department
            )

            getDbRef()?.child(path)?.setValue(data)?.await()
            updatePersonnelInfo(user)
            Log.d("CloudSync", "Synced DailyJournal ${journal.dateStr}")
            true
        } catch (e: Exception) {
            Log.e("CloudSync", "Journal sync error: ${e.localizedMessage}")
            false
        }
    }

    suspend fun syncMapExtract(user: UserSession, extract: com.baoverung.app.util.MapExtractData, pdfFile: File): Boolean {
        if (user.isOfflineMode) return false
        return try {
            val sUnit = sanitizeKey(user.unit).ifEmpty { "DonVi" }
            val sOfficer = sanitizeKey(user.displayName).ifEmpty { "CanBo" }
            val todayStr = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault()).format(java.util.Date(extract.timestamp))
            val safeId = sanitizeKey(pdfFile.nameWithoutExtension).ifEmpty { "extract_${System.currentTimeMillis()}" }

            val storage = getStorage()
            var remotePdfUrl = ""
            if (storage != null && pdfFile.exists()) {
                val remotePath = "Units/$sUnit/$sOfficer/MapExtracts/$todayStr/${pdfFile.name}"
                val ref = storage.reference.child(remotePath)
                ref.putFile(android.net.Uri.fromFile(pdfFile)).await()
                remotePdfUrl = ref.downloadUrl.await().toString()
            }

            val path = "Units/$sUnit/$sOfficer/Surveys/$todayStr/MapExtracts/$safeId"
            val data = mapOf(
                "id" to safeId,
                "title" to extract.title,
                "objectName" to extract.objectName,
                "subCompartment" to extract.subCompartment,
                "compartment" to extract.compartment,
                "subZone" to extract.subZone,
                "forestOwner" to extract.forestOwner,
                "administrativeLocation" to extract.administrativeLocation,
                "scale" to extract.scale,
                "areaM2" to extract.areaSquareMeters,
                "perimeterM" to extract.perimeterMeters,
                "centerLat" to extract.centerWgs84.latitude,
                "centerLon" to extract.centerWgs84.longitude,
                "centerVn2000X" to extract.centerVn2000.first,
                "centerVn2000Y" to extract.centerVn2000.second,
                "officer" to extract.officerName,
                "department" to extract.department,
                "unit" to extract.unit,
                "timestamp" to extract.timestamp,
                "coordSystem" to extract.coordinateSystemName,
                "pdfFileName" to pdfFile.name,
                "pdfUrl" to remotePdfUrl
            )

            getDbRef()?.child(path)?.setValue(data)?.await()
            updatePersonnelInfo(user)
            Log.d("CloudSync", "Synced MapExtract ${pdfFile.name} to Web-Admin")
            true
        } catch (e: Exception) {
            Log.e("CloudSync", "MapExtract sync error: ${e.localizedMessage}")
            false
        }
    }

    suspend fun verifyActivationKey(
        key: String, 
        deviceId: String, 
        isLogin: Boolean = false,
        userInfo: Map<String, String>? = null
    ): KeyValidationResult {
        return try {
            val db = getDb() ?: return KeyValidationResult(false, "Firebase chưa được cấu hình!", isNetworkError = true)
            val snapshot = try { db.reference.child("ActivationKeys").child(key).get().await() } catch(e: Exception) { null }
            if (snapshot == null) return KeyValidationResult(false, "Lỗi kết nối mạng!", isNetworkError = true)
            if (!snapshot.exists()) return KeyValidationResult(false, "Mã Key không tồn tại trên hệ thống!")
            
            val expiry = snapshot.child("expiryTimestamp").value as? Long ?: 0L
            val active = snapshot.child("isActive").value as? Boolean ?: false
            val perms = snapshot.child("permissions").value as? String ?: "FULL"
            val boundId = snapshot.child("deviceId").value as? String ?: ""
            val autoGpx = snapshot.child("autoGpx").value as? Boolean ?: false
            val canSync = snapshot.child("canSync").value as? Boolean ?: true
            
            val date = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date(expiry))
            if (!active) return KeyValidationResult(false, "Key bị khóa!")
            if (System.currentTimeMillis() > expiry) return KeyValidationResult(false, "Key hết hạn ($date)!")
            
            val rName = snapshot.child("registeredName").value as? String ?: ""
            val rEmail = snapshot.child("registeredEmail").value as? String ?: ""
            val rPhone = snapshot.child("registeredPhone").value as? String ?: ""
            val rUnit = snapshot.child("registeredUnit").value as? String ?: ""
            val rDept = snapshot.child("registeredDept").value as? String ?: ""

            // --- STRICT MATCHING LOGIC ---
            if (isLogin && userInfo != null) {
                // If info already exists in DB (even if device not bound), it MUST match
                if (rName.isNotEmpty() && rName != userInfo["name"]) return KeyValidationResult(false, "Họ tên không khớp với thông tin đã đăng ký!")
                if (rEmail.isNotEmpty() && rEmail != userInfo["email"]) return KeyValidationResult(false, "Email không khớp với thông tin đã đăng ký!")
                if (rUnit.isNotEmpty() && rUnit != userInfo["unit"]) return KeyValidationResult(false, "Đơn vị không khớp với thông tin đã đăng ký!")
                if (rDept.isNotEmpty() && rDept != userInfo["dept"]) return KeyValidationResult(false, "Bộ phận không khớp với thông tin đã đăng ký!")
            }

            if (boundId.isEmpty()) { 
                if (isLogin && userInfo != null) {
                    val updates = mutableMapOf<String, Any>(
                        "deviceId" to deviceId,
                        "registeredName" to (userInfo["name"] ?: ""),
                        "registeredEmail" to (userInfo["email"] ?: ""),
                        "registeredPhone" to (userInfo["phone"] ?: ""),
                        "registeredUnit" to (userInfo["unit"] ?: ""),
                        "registeredDept" to (userInfo["dept"] ?: "")
                    )
                    db.reference.child("ActivationKeys").child(key).updateChildren(updates).await()

                    val officerData = mapOf(
                        "name" to (userInfo["name"] ?: ""),
                        "phone" to (userInfo["phone"] ?: ""),
                        "email" to (userInfo["email"] ?: ""),
                        "unit" to (userInfo["unit"] ?: ""),
                        "department" to (userInfo["dept"] ?: ""),
                        "registrationKey" to key,
                        "deviceId" to deviceId,
                        "lastActive" to System.currentTimeMillis(),
                        "permissions" to perms,
                        "canSync" to canSync
                    )
                    val officerKey = buildOfficerKey(
                        userInfo["unit"] ?: "",
                        userInfo["dept"] ?: "",
                        userInfo["name"] ?: "",
                        fallback = key
                    )
                    db.reference.child("GlobalOfficers").child(officerKey).setValue(officerData).await()

                    return KeyValidationResult(
                        true, date, perms, autoGpx, canSync,
                        isNewActivation = true,
                        registeredName = userInfo["name"] ?: "",
                        registeredEmail = userInfo["email"] ?: "",
                        registeredPhone = userInfo["phone"] ?: "",
                        registeredUnit = userInfo["unit"] ?: "",
                        registeredDept = userInfo["dept"] ?: ""
                    )
                } else if (isLogin) {
                    // Kích hoạt chỉ bằng mã Key: gắn ngay deviceId của máy này lên Firebase
                    db.reference.child("ActivationKeys").child(key).updateChildren(
                        mapOf("deviceId" to deviceId)
                    ).await()
                    return KeyValidationResult(
                        true, date, perms, autoGpx, canSync,
                        isNewActivation = true,
                        registeredName = rName,
                        registeredEmail = rEmail,
                        registeredPhone = rPhone,
                        registeredUnit = rUnit,
                        registeredDept = rDept
                    )
                } else {
                    return KeyValidationResult(false, "Key đã bị Admin reset. Vui lòng kích hoạt lại!")
                }
            } else {
                if (boundId != deviceId) {
                    return KeyValidationResult(false, "Mã Key này đã được kích hoạt trên thiết bị khác!")
                }
            }
            
            return KeyValidationResult(
                true, date, perms, autoGpx, canSync,
                isNewActivation = false,
                registeredName = rName,
                registeredEmail = rEmail,
                registeredPhone = rPhone,
                registeredUnit = rUnit,
                registeredDept = rDept
            )
        } catch (e: Exception) { 
            Log.e("CloudSync", "Key verification error: ${e.localizedMessage}")
            KeyValidationResult(false, "Lỗi kết nối mạng: ${e.localizedMessage}", isNetworkError = true) 
        }
    }

    suspend fun updateProfileForKey(
        key: String,
        deviceId: String,
        name: String,
        email: String,
        phone: String,
        unit: String,
        dept: String
    ): Pair<Boolean, String> {
        return try {
            val db = getDb() ?: return false to "Firebase chưa được cấu hình!"
            val cleanKey = key.trim().uppercase()
            if (cleanKey.isBlank()) return false to "Chưa có mã Key kích hoạt!"
            val snap = db.reference.child("ActivationKeys").child(cleanKey).get().await()
            if (!snap.exists()) return false to "Mã Key không tồn tại trên hệ thống!"
            val active = snap.child("isActive").value as? Boolean ?: false
            if (!active) return false to "Mã Key đã bị khóa!"
            val boundId = snap.child("deviceId").value as? String ?: ""
            if (boundId.isNotBlank() && boundId != deviceId) {
                return false to "ID thiết bị không khớp với mã Key đã đăng ký!"
            }

            val perms = snap.child("permissions").value as? String ?: "FULL"
            val canSync = snap.child("canSync").value as? Boolean ?: true

            val updates = mapOf<String, Any>(
                "deviceId" to deviceId,
                "registeredName" to name,
                "registeredEmail" to email,
                "registeredPhone" to phone,
                "registeredUnit" to unit,
                "registeredDept" to dept,
                "lastProfileUpdated" to System.currentTimeMillis()
            )
            db.reference.child("ActivationKeys").child(cleanKey).updateChildren(updates).await()

            val officerData = mapOf<String, Any>(
                "name" to name,
                "phone" to phone,
                "email" to email,
                "unit" to unit,
                "department" to dept,
                "registrationKey" to cleanKey,
                "deviceId" to deviceId,
                "lastActive" to System.currentTimeMillis(),
                "permissions" to perms,
                "canSync" to canSync
            )
            val officerKey = buildOfficerKey(unit, dept, name, fallback = cleanKey)
            db.reference.child("GlobalOfficers").child(officerKey).setValue(officerData).await()
            true to "Đã cập nhật thông tin lên Web Quản trị!"
        } catch (e: Exception) {
            Log.e("CloudSync", "updateProfileForKey error: ${e.localizedMessage}")
            false to "Lỗi đồng bộ: ${e.localizedMessage ?: "Không có kết nối mạng"}"
        }
    }

    suspend fun clearAllCloudData(): Boolean {
        return try {
            val ref = getDbRef() ?: return false
            ref.child("Units").removeValue().await()
            ref.child("GlobalOfficers").removeValue().await()
            Log.d("CloudSync", "All cloud data cleared")
            true
        } catch (e: Exception) {
            Log.e("CloudSync", "Clear cloud data failed: ${e.localizedMessage}")
            false
        }
    }

    suspend fun createActivationKey(key: String, expiryTimestamp: Long, note: String): Boolean {
        return try {
            val db = getDb() ?: return false
            val data = mapOf(
                "expiryTimestamp" to expiryTimestamp,
                "isActive" to true,
                "permissions" to "FULL",
                "deviceId" to "",
                "note" to note
            )
            db.reference.child("ActivationKeys").child(key).setValue(data).await()
            true
        } catch (e: Exception) {
            Log.e("CloudSync", "Failed to create key $key: ${e.localizedMessage}")
            false
        }
    }
}
