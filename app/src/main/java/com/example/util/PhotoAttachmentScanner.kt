package com.baoverung.app.util

import android.content.Context
import android.net.Uri
import android.os.Environment
import android.util.Log
import com.baoverung.app.data.local.entity.FloraFaunaLogEntity
import com.baoverung.app.data.local.entity.NaturalImpactLogEntity
import com.baoverung.app.data.local.entity.PatrolLogEntity
import com.baoverung.app.data.local.entity.PolygonEntity
import com.baoverung.app.data.local.entity.TrackLogEntity
import com.baoverung.app.data.local.entity.WaypointEntity
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Utility class to scan, resolve, and package all related images (.jpg, .png)
 * for Forestry survey reports (instant, daily, periodic, and auto-export).
 */
object PhotoAttachmentScanner {

    private const val TAG = "PhotoAttachmentScanner"

    private val VALID_IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp")

    /**
     * Checks if a file has a valid image extension (.jpg, .jpeg, .png, .webp).
     */
    fun isImageFile(file: File): Boolean {
        if (!file.exists() || !file.isFile || file.length() == 0L) return false
        val ext = file.extension.lowercase(Locale.ROOT)
        return VALID_IMAGE_EXTENSIONS.contains(ext)
    }

    /**
     * Resolves a photo path string (which can be an absolute file path, file:// URI,
     * or content:// URI) into a real, readable java.io.File on disk.
     */
    fun resolvePhotoFile(context: Context, pathOrUri: String?): File? {
        if (pathOrUri.isNullOrBlank()) return null
        val trimmed = pathOrUri.trim()

        return try {
            // Case 1: Plain absolute file path
            if (!trimmed.startsWith("content://") && !trimmed.startsWith("file://")) {
                val f = File(trimmed)
                if (f.exists() && f.isFile && f.length() > 0) {
                    return f
                }
            }

            // Case 2: file:// URI
            if (trimmed.startsWith("file://")) {
                val path = Uri.parse(trimmed).path
                if (!path.isNullOrEmpty()) {
                    val f = File(path)
                    if (f.exists() && f.isFile && f.length() > 0) {
                        return f
                    }
                }
            }

            // Case 3: content:// URI
            if (trimmed.startsWith("content://")) {
                val uri = Uri.parse(trimmed)
                // 3.1: Try resolving via UriPathHelper
                try {
                    val realPath = UriPathHelper.getRealPathFromURI(context, uri)
                    if (!realPath.isNullOrEmpty()) {
                        val realFile = File(realPath)
                        if (realFile.exists() && realFile.isFile && realFile.length() > 0) {
                            return realFile
                        }
                    }
                } catch (e: Throwable) {
                    Log.w(TAG, "UriPathHelper resolve failed for $trimmed: ${e.message}")
                }

                // 3.2: Check if standard app picture directories have a matching file by ID or timestamp
                val lastSegment = uri.lastPathSegment ?: ""
                val candidateDirs = listOfNotNull(
                    File(context.getExternalFilesDir(Environment.DIRECTORY_PICTURES), "BaoVeRung"),
                    File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "BaoVeRung"),
                    context.getExternalFilesDir(Environment.DIRECTORY_PICTURES),
                    File(context.filesDir, "Pictures"),
                    context.cacheDir
                )
                for (dir in candidateDirs) {
                    if (dir.exists() && dir.isDirectory) {
                        val directMatch = File(dir, lastSegment)
                        if (directMatch.exists() && directMatch.isFile && directMatch.length() > 0) {
                            return directMatch
                        }
                    }
                }

                // 3.3: Stream copy content:// URI to a persistent cache file preserving DISPLAY_NAME
                try {
                    val cacheDir = File(context.cacheDir, "resolved_photos").apply { if (!exists()) mkdirs() }
                    var displayName: String? = null
                    try {
                        context.contentResolver.query(
                            uri,
                            arrayOf(android.provider.OpenableColumns.DISPLAY_NAME),
                            null,
                            null,
                            null
                        )?.use { c ->
                            if (c.moveToFirst()) {
                                val idx = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                                if (idx >= 0) displayName = c.getString(idx)
                            }
                        }
                    } catch (_: Throwable) {}

                    val ext = if (trimmed.lowercase(Locale.ROOT).contains(".png") ||
                        displayName?.lowercase(Locale.ROOT)?.endsWith(".png") == true
                    ) ".png" else ".jpg"
                    val cleanName = displayName?.replace(Regex("[^a-zA-Z0-9._-]"), "_")?.takeIf { it.isNotBlank() }
                        ?: "AnhThucDia_${uri.lastPathSegment?.replace(Regex("[^a-zA-Z0-9_-]"), "_") ?: System.currentTimeMillis()}$ext"
                    val finalName = if (cleanName.contains(".")) cleanName else "$cleanName$ext"
                    val cachedFile = File(cacheDir, finalName)

                    context.contentResolver.openInputStream(uri)?.use { input ->
                        FileOutputStream(cachedFile).use { output ->
                            input.copyTo(output)
                        }
                    }
                    if (cachedFile.exists() && cachedFile.length() > 0) {
                        return cachedFile
                    }
                } catch (e: Throwable) {
                    Log.e(TAG, "Failed to stream copy content URI $trimmed: ${e.message}")
                }
            }

            null
        } catch (e: Throwable) {
            Log.e(TAG, "resolvePhotoFile exception for $pathOrUri: ${e.message}", e)
            null
        }
    }

    /**
     * Extracts and resolves all photo files from a delimited photoPath string (splits by | or ,).
     */
    fun extractPhotosFromPathString(context: Context, photoPath: String?): List<File> {
        if (photoPath.isNullOrBlank()) return emptyList()
        val results = mutableListOf<File>()
        val seen = mutableSetOf<String>()

        val rawPaths = photoPath.split("|", ",").map { it.trim() }.filter { it.isNotEmpty() }
        for (raw in rawPaths) {
            val file = resolvePhotoFile(context, raw)
            if (file != null && isImageFile(file)) {
                val key = file.name.lowercase(Locale.ROOT)
                if (!seen.contains(key)) {
                    seen.add(key)
                    results.add(file)
                }
            }
        }
        return results
    }

    /**
     * Scans all related photos (.jpg, .png, .jpeg) for a given survey date:
     * 1. Collects from Waypoints, PatrolLogs, FloraFaunaLogs, NaturalImpactLogs.
     * 2. Scans photo directories for files created or modified on that date.
     */
    fun scanRelatedPhotosForDate(
        context: Context,
        dateStr: String,
        waypoints: List<WaypointEntity> = emptyList(),
        patrols: List<PatrolLogEntity> = emptyList(),
        floraFauna: List<FloraFaunaLogEntity> = emptyList(),
        impacts: List<NaturalImpactLogEntity> = emptyList()
    ): List<File> {
        val results = mutableListOf<File>()
        val seen = mutableSetOf<String>()

        fun addIfValid(f: File?) {
            if (f != null && isImageFile(f)) {
                val key = f.name.lowercase(Locale.ROOT)
                if (!seen.contains(key)) {
                    seen.add(key)
                    results.add(f)
                }
            }
        }

        // 1. Quét từ danh sách các thực thể thực địa
        waypoints.forEach { wp ->
            extractPhotosFromPathString(context, wp.photoPath).forEach { addIfValid(it) }
        }
        patrols.forEach { p ->
            extractPhotosFromPathString(context, p.photoPath).forEach { addIfValid(it) }
        }
        floraFauna.forEach { f ->
            extractPhotosFromPathString(context, f.photoPath).forEach { addIfValid(it) }
        }
        impacts.forEach { n ->
            extractPhotosFromPathString(context, n.photoPath).forEach { addIfValid(it) }
        }

        // 2. Phân tích Calendar của ngày khảo sát
        val targetCal = parseDateToCalendar(dateStr)

        // 3. Quét trực tiếp trong thư mục ảnh chính (Pictures/BaoVeRung) trước, chỉ lấy từ thư mục nội bộ nếu chưa có (tránh gửi trùng 2 bản)
        val searchDirs = listOfNotNull(
            File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "BaoVeRung"),
            File(context.getExternalFilesDir(Environment.DIRECTORY_PICTURES), "BaoVeRung"),
            context.getExternalFilesDir(Environment.DIRECTORY_PICTURES),
            File(context.filesDir, "Pictures")
        )

        val cleanDateNumeric = dateStr.replace("/", "").replace("-", "")
        val normDash = dateStr.replace("/", "-")

        for (dir in searchDirs) {
            if (!dir.exists() || !dir.isDirectory) continue
            try {
                val files = dir.listFiles() ?: continue
                for (file in files) {
                    if (!isImageFile(file)) continue

                    var isMatched = false
                    // So sánh theo ngày tạo/sửa đổi
                    if (targetCal != null) {
                        val fileCal = Calendar.getInstance().apply { timeInMillis = file.lastModified() }
                        if (fileCal.get(Calendar.YEAR) == targetCal.get(Calendar.YEAR) &&
                            fileCal.get(Calendar.DAY_OF_YEAR) == targetCal.get(Calendar.DAY_OF_YEAR)
                        ) {
                            isMatched = true
                        }
                    }

                    // So sánh theo tên file nếu có chứa chuỗi ngày
                    val fname = file.name.lowercase(Locale.ROOT)
                    if (!isMatched && cleanDateNumeric.length >= 6) {
                        if (fname.contains(cleanDateNumeric) || fname.contains(normDash) || fname.contains(dateStr)) {
                            isMatched = true
                        }
                    }

                    if (isMatched) {
                        addIfValid(file)
                    }
                }
            } catch (e: Throwable) {
                Log.w(TAG, "Error scanning directory ${dir.absolutePath}: ${e.message}")
            }
        }

        // 4. Quét MediaStore Bộ sưu tập (Pictures/BaoVeRung) để không bỏ sót ảnh lưu dạng content://
        try {
            StorageUtils.queryBaoVeRungGalleryPhotos(context).forEach { entry ->
                var matched = false
                if (targetCal != null && entry.dateModifiedMs > 0L) {
                    val cal = Calendar.getInstance().apply { timeInMillis = entry.dateModifiedMs }
                    if (cal.get(Calendar.YEAR) == targetCal.get(Calendar.YEAR) &&
                        cal.get(Calendar.DAY_OF_YEAR) == targetCal.get(Calendar.DAY_OF_YEAR)
                    ) {
                        matched = true
                    }
                }
                val fname = entry.displayName.lowercase(Locale.ROOT)
                if (!matched && cleanDateNumeric.length >= 6) {
                    if (fname.contains(cleanDateNumeric) || fname.contains(normDash) || fname.contains(dateStr)) {
                        matched = true
                    }
                }
                if (matched) {
                    val resolved = resolvePhotoFile(context, entry.uri.toString())
                    addIfValid(resolved)
                }
            }
        } catch (e: Throwable) {
            Log.w(TAG, "Error scanning MediaStore gallery: ${e.message}")
        }

        return results
    }

    /**
     * Scans photos related to a specific PolygonEntity (waypoints located inside/near it).
     */
    fun scanPhotosForPolygon(
        context: Context,
        polygon: PolygonEntity,
        allWaypoints: List<WaypointEntity>
    ): List<File> {
        val sdf = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault())
        val polyDate = sdf.format(Date(polygon.timestampUtc))
        val matchingWaypoints = allWaypoints.filter {
            val wpDate = sdf.format(Date(it.timestampUtc))
            wpDate == polyDate && !it.photoPath.isNullOrEmpty()
        }
        return matchingWaypoints.flatMap { extractPhotosFromPathString(context, it.photoPath) }.distinctBy { it.canonicalPath }
    }

    /**
     * Scans photos taken during a tracklog's time window.
     */
    fun scanPhotosForTrack(
        context: Context,
        track: TrackLogEntity,
        allWaypoints: List<WaypointEntity>
    ): List<File> {
        val start = track.startTimeUtc
        val end = if (track.endTimeUtc > start) track.endTimeUtc else start + 24 * 3600 * 1000L
        val matchingWaypoints = allWaypoints.filter {
            it.timestampUtc in start..end && !it.photoPath.isNullOrEmpty()
        }
        return matchingWaypoints.flatMap { extractPhotosFromPathString(context, it.photoPath) }.distinctBy { it.canonicalPath }
    }

    private fun parseDateToCalendar(dateStr: String): Calendar? {
        val formats = listOf("yyyy-MM-dd", "dd/MM/yyyy", "dd-MM-yyyy", "yyyy/MM/dd")
        for (fmt in formats) {
            try {
                val sdf = SimpleDateFormat(fmt, Locale.getDefault())
                val d = sdf.parse(dateStr)
                if (d != null) {
                    return Calendar.getInstance().apply { time = d }
                }
            } catch (_: Throwable) {}
        }
        return null
    }
}
