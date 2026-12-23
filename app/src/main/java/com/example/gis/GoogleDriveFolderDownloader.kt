package com.baoverung.app.gis

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext

/**
 * Tải danh sách và tệp bản đồ GIS trực tiếp từ thư mục Google Drive chia sẻ công khai
 * (không yêu cầu OAuth hay khóa API) và phân loại đúng định dạng GIS ngoại tuyến.
 */
object GoogleDriveFolderDownloader {

    const val DEFAULT_GIS_FOLDER_ID = "1D-3Ttws8IV0CMZjmbLBbUfNqTAG0dkXQ"
    const val DEFAULT_GIS_FOLDER_URL =
        "https://drive.google.com/drive/folders/1D-3Ttws8IV0CMZjmbLBbUfNqTAG0dkXQ"

    private const val MAX_FOLDER_DEPTH = 3
    private const val DOWNLOAD_BUFFER_SIZE = 32 * 1024
    private const val PROGRESS_EMIT_INTERVAL_MS = 100L
    private const val USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"

    data class DriveRawFile(
        val fileId: String,
        val name: String,
        val isFolder: Boolean,
        val lastModifiedLabel: String = "",
        val subFolderPath: String = ""
    )

    data class DriveGisEntry(
        val fileId: String,
        val name: String,
        val extension: String,
        val detectedGisType: String,
        val lastModifiedLabel: String = "",
        val sizeBytes: Long = -1L,
        val subFolderPath: String = "",
        val companionFiles: List<DriveRawFile> = emptyList()
    )

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    private val TITLE_REGEX = Regex("<title[^>]*>(.*?)</title>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val ENTRY_REGEX = Regex(
        """<div\s+class="flip-entry"\s+id="entry-([A-Za-z0-9_-]+)"[^>]*>(.*?)(?=<div\s+class="flip-entry"|</div></div></body>|$)""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )
    private val HREF_REGEX = Regex("""<a[^>]*\bhref="([^"]+)"""", RegexOption.IGNORE_CASE)
    private val ENTRY_TITLE_REGEX = Regex(
        """<div\s+class="flip-entry-title"[^>]*>(.*?)</div>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )
    private val LAST_MOD_REGEX = Regex(
        """<div\s+class="flip-entry-last-modified"[^>]*>(.*?)</div>\s*</div>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )
    private val LAST_MOD_SIMPLE_REGEX = Regex(
        """<div\s+class="flip-entry-last-modified"[^>]*>(.*?)</div>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )
    private val HTML_TAG_REGEX = Regex("<[^>]+>")
    private val NUMERIC_ENTITY_REGEX = Regex("&#(\\d+);")
    private val FORM_ACTION_REGEX = Regex("""<form[^>]*\baction="([^"]+)"[^>]*>(.*?)</form>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val HIDDEN_INPUT_REGEX = Regex("""<input\b([^>]+)>""", RegexOption.IGNORE_CASE)
    private val ATTR_NAME_REGEX = Regex("""\bname="([^"]+)"""", RegexOption.IGNORE_CASE)
    private val ATTR_VALUE_REGEX = Regex("""\bvalue="([^"]*)"""", RegexOption.IGNORE_CASE)

    /** Trả về loại lớp GIS chuẩn tương ứng với phần mở rộng tệp, hoặc null nếu không phải tệp GIS chính. */
    fun detectGisFileType(fileName: String): String? {
        val ext = fileName.substringAfterLast(".", "").lowercase().trim()
        return when (ext) {
            "mbtiles", "sqlite", "sqlitedb" -> "MBTILES"
            "shp" -> "SHP"
            "tab" -> "TAB"
            "mif" -> "MIF"
            "geojson", "json" -> "GEOJSON"
            "kml", "kmz" -> "KML"
            "gpx" -> "GPX"
            "dxf" -> "DXF"
            "dwg" -> "DWG"
            "dgn" -> "DGN"
            "gtp" -> "GTP"
            "tif", "tiff", "jpg", "jpeg", "png", "pdf" -> "RASTER"
            "zip" -> "ZIP"
            else -> null
        }
    }

    /** Chuyển các HTML entity phổ biến về ký tự gốc để giữ nguyên tên tệp tiếng Việt / ký tự đặc biệt. */
    fun unescapeHtml(raw: String): String {
        var decoded = raw
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&#x27;", "'")
            .replace("&nbsp;", " ")
        decoded = NUMERIC_ENTITY_REGEX.replace(decoded) { match ->
            val code = match.groupValues[1].toIntOrNull()
            if (code != null && code in 1..0xFFFF) code.toChar().toString() else match.value
        }
        return decoded
    }

    /** Phân tích HTML của `drive.google.com/embeddedfolderview` để lấy tiêu đề thư mục và các mục bên trong. */
    fun parseEmbeddedFolderHtml(html: String, subFolderPath: String = ""): Pair<String, List<DriveRawFile>> {
        val folderTitle = TITLE_REGEX.find(html)?.groupValues?.getOrNull(1)
            ?.let { unescapeHtml(it).replace(HTML_TAG_REGEX, "").trim() }
            ?: ""

        val entries = mutableListOf<DriveRawFile>()
        for (match in ENTRY_REGEX.findAll(html)) {
            val fileId = match.groupValues[1].trim()
            val body = match.groupValues[2]
            if (fileId.isBlank()) continue

            val href = HREF_REGEX.find(body)?.groupValues?.getOrNull(1).orEmpty()
            val isFolder = href.contains("/folders/", ignoreCase = true) ||
                href.contains("folderview", ignoreCase = true)

            val rawTitle = ENTRY_TITLE_REGEX.find(body)?.groupValues?.getOrNull(1).orEmpty()
            val cleanTitle = unescapeHtml(rawTitle.replace(HTML_TAG_REGEX, "")).trim()
            if (cleanTitle.isBlank()) continue

            val rawMod = LAST_MOD_REGEX.find(body)?.groupValues?.getOrNull(1)
                ?: LAST_MOD_SIMPLE_REGEX.find(body)?.groupValues?.getOrNull(1).orEmpty()
            val cleanMod = unescapeHtml(rawMod.replace(HTML_TAG_REGEX, " ")).trim()
                .replace(Regex("\\s+"), " ")

            entries.add(
                DriveRawFile(
                    fileId = fileId,
                    name = cleanTitle,
                    isFolder = isFolder,
                    lastModifiedLabel = cleanMod,
                    subFolderPath = subFolderPath
                )
            )
        }
        return folderTitle to entries
    }

    /**
     * Gom các tệp thô trong cùng thư mục thành danh sách đối tượng GIS chính kèm tệp phụ trợ
     * (ví dụ `.shp` đi kèm `.dbf/.shx/.prj`, `.tab` đi kèm `.dat/.map/.id`).
     */
    fun groupRawFilesToGisEntries(rawFiles: List<DriveRawFile>): List<DriveGisEntry> {
        val groupedByFolder = rawFiles.filter { !it.isFolder }.groupBy { it.subFolderPath }
        val result = mutableListOf<DriveGisEntry>()

        for ((folderPath, folderFiles) in groupedByFolder) {
            val companionIdsUsed = mutableSetOf<String>()
            val primaryRaw = folderFiles.filter { detectGisFileType(it.name) != null }

            for (primary in primaryRaw) {
                val gisType = detectGisFileType(primary.name) ?: continue
                val ext = primary.name.substringAfterLast(".", "").lowercase()
                val baseName = primary.name.substringBeforeLast(".").lowercase()

                val companionExts = when (gisType) {
                    "SHP" -> setOf("shx", "dbf", "prj", "cpg", "qix", "sbn", "sbx", "xml")
                    "TAB" -> setOf("dat", "map", "id", "ind")
                    "MIF" -> setOf("mid")
                    "DGN" -> setOf("txt")
                    "RASTER" -> setOf("tfw", "jgw", "pgw", "wld", "prj")
                    else -> emptySet()
                }

                val companions = if (companionExts.isEmpty()) {
                    emptyList()
                } else {
                    folderFiles.filter { candidate ->
                        if (candidate.fileId == primary.fileId) return@filter false
                        val cExt = candidate.name.substringAfterLast(".", "").lowercase()
                        if (!companionExts.contains(cExt)) return@filter false
                        val cBase = candidate.name.substringBeforeLast(".").lowercase()
                        val matchesBase = if (gisType == "DGN" && cExt == "txt") {
                            cBase == baseName ||
                                cBase.contains(baseName, ignoreCase = true) ||
                                cBase.contains("famis", ignoreCase = true) ||
                                cBase.contains("thuoctinh", ignoreCase = true)
                        } else {
                            cBase == baseName
                        }
                        if (matchesBase) {
                            companionIdsUsed.add(candidate.fileId)
                            true
                        } else {
                            false
                        }
                    }
                }

                result.add(
                    DriveGisEntry(
                        fileId = primary.fileId,
                        name = primary.name,
                        extension = ext,
                        detectedGisType = gisType,
                        lastModifiedLabel = primary.lastModifiedLabel,
                        subFolderPath = folderPath,
                        companionFiles = companions
                    )
                )
            }
        }

        return result.sortedWith(compareBy<DriveGisEntry>({ it.subFolderPath.lowercase() }, { it.name.lowercase() }))
    }

    /** Phân tích HTML cảnh báo tệp lớn của Google Drive (`confirm` / `uuid`) để lấy URL tải xác nhận. */
    fun parseDriveConfirmDownloadUrl(html: String, fallbackFileId: String): String? {
        for (formMatch in FORM_ACTION_REGEX.findAll(html)) {
            val actionRaw = unescapeHtml(formMatch.groupValues[1]).trim()
            if (actionRaw.isBlank()) continue
            val formBody = formMatch.groupValues[2]
            val parsedUrl = actionRaw.toHttpUrlOrNull() ?: continue
            val builder = parsedUrl.newBuilder()

            var hasDownloadParams = parsedUrl.queryParameter("id") != null
            for (inputMatch in HIDDEN_INPUT_REGEX.findAll(formBody)) {
                val attrs = inputMatch.groupValues[1]
                val name = ATTR_NAME_REGEX.find(attrs)?.groupValues?.getOrNull(1)?.let { unescapeHtml(it) } ?: continue
                val value = ATTR_VALUE_REGEX.find(attrs)?.groupValues?.getOrNull(1)?.let { unescapeHtml(it) } ?: ""
                builder.setQueryParameter(name, value)
                if (name == "confirm" || name == "uuid" || name == "id") {
                    hasDownloadParams = true
                }
            }
            if (!hasDownloadParams) continue
            if (builder.build().queryParameter("id").isNullOrBlank()) {
                builder.setQueryParameter("id", fallbackFileId)
            }
            return builder.build().toString()
        }
        return null
    }

    fun formatFileSize(bytes: Long): String {
        if (bytes < 0L) return ""
        return when {
            bytes < 1024L -> "$bytes B"
            bytes < 1024L * 1024L -> String.format(java.util.Locale.US, "%.1f KB", bytes / 1024.0)
            else -> String.format(java.util.Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
        }
    }

    /** Quét thư mục Google Drive công khai (bao gồm thư mục con tới 3 cấp) và trả về tiêu đề + tệp GIS. */
    suspend fun listGisFilesInFolder(folderId: String = DEFAULT_GIS_FOLDER_ID): Pair<String, List<DriveGisEntry>> =
        withContext(Dispatchers.IO) {
            val visited = mutableSetOf<String>()
            val collected = mutableListOf<DriveRawFile>()
            var rootTitle = ""

            suspend fun walkFolder(currentId: String, pathPrefix: String, depth: Int) {
                coroutineContext.ensureActive()
                if (depth > MAX_FOLDER_DEPTH || !visited.add(currentId)) return

                val url = "https://drive.google.com/embeddedfolderview?id=$currentId#list"
                val request = Request.Builder()
                    .url(url)
                    .header("User-Agent", USER_AGENT)
                    .get()
                    .build()

                val html = client.newCall(request).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        throw IOException("Không truy cập được thư mục Google Drive (HTTP ${resp.code}).")
                    }
                    resp.body?.string().orEmpty()
                }

                if (html.isBlank()) {
                    throw IOException("Phản hồi rỗng từ thư mục Google Drive.")
                }

                val (title, items) = parseEmbeddedFolderHtml(html, pathPrefix)
                if (depth == 0 && title.isNotBlank()) {
                    rootTitle = title
                }

                for (item in items) {
                    if (item.isFolder) {
                        val nextPath = if (pathPrefix.isBlank()) item.name else "$pathPrefix/${item.name}"
                        walkFolder(item.fileId, nextPath, depth + 1)
                    } else {
                        collected.add(item)
                    }
                }
            }

            walkFolder(folderId, "", 0)
            rootTitle to groupRawFilesToGisEntries(collected)
        }

    /** Lấy nhanh dung lượng tệp trên Google Drive bằng HEAD request. Trả về -1L nếu không xác định. */
    suspend fun probeFileSize(fileId: String): Long = withContext(Dispatchers.IO) {
        try {
            val url = "https://drive.usercontent.google.com/download?id=$fileId&export=download&confirm=t"
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .head()
                .build()
            client.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) return@use -1L
                val len = resp.header("Content-Length")?.toLongOrNull() ?: -1L
                if (len > 0L) len else -1L
            }
        } catch (_: Throwable) {
            -1L
        }
    }

    /**
     * Tải tệp từ Google Drive theo ID ra [destFile], hỗ trợ xác nhận tệp lớn (>100 MB),
     * ghi qua `.part` an toàn khi hủy và kiểm tra header SQLite cho `.mbtiles`.
     */
    suspend fun downloadFile(
        fileId: String,
        destFile: File,
        expectedExtension: String = "",
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit = { _, _ -> }
    ): File = withContext(Dispatchers.IO) {
        destFile.parentFile?.mkdirs()
        val partFile = File(destFile.parentFile, "${destFile.name}.part")
        if (partFile.exists()) partFile.delete()

        val initialUrl = "https://drive.usercontent.google.com/download?id=$fileId&export=download&confirm=t"

        fun buildGet(url: String): Request = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .get()
            .build()

        var response = client.newCall(buildGet(initialUrl)).execute()
        try {
            if (!response.isSuccessful) {
                val code = response.code
                response.close()
                throw IOException("Lỗi tải tệp Google Drive (HTTP $code).")
            }

            val contentType = response.header("Content-Type").orEmpty().lowercase()
            if (contentType.startsWith("text/html")) {
                val html = response.body?.string().orEmpty()
                response.close()
                val confirmUrl = parseDriveConfirmDownloadUrl(html, fileId)
                    ?: throw IOException("Không thể tải tệp trực tiếp từ Google Drive (kiểm tra quyền chia sẻ công khai hoặc giới hạn tải).")

                response = client.newCall(buildGet(confirmUrl)).execute()
                if (!response.isSuccessful) {
                    val code = response.code
                    response.close()
                    throw IOException("Lỗi xác nhận tải tệp Google Drive (HTTP $code).")
                }
                val confirmType = response.header("Content-Type").orEmpty().lowercase()
                if (confirmType.startsWith("text/html")) {
                    response.close()
                    throw IOException("Google Drive từ chối tải tệp trực tiếp lúc này (quá giới hạn tải hoặc tệp hạn chế quyền).")
                }
            }

            val body = response.body ?: throw IOException("Dữ liệu tải về rỗng.")
            val totalBytes = body.contentLength()
            var downloaded = 0L
            var lastEmitMs = 0L
            val buf = ByteArray(DOWNLOAD_BUFFER_SIZE)

            body.byteStream().use { input ->
                FileOutputStream(partFile).use { output ->
                    while (true) {
                        coroutineContext.ensureActive()
                        val n = input.read(buf)
                        if (n == -1) break
                        output.write(buf, 0, n)
                        downloaded += n
                        val now = System.currentTimeMillis()
                        if (now - lastEmitMs >= PROGRESS_EMIT_INTERVAL_MS || (totalBytes > 0L && downloaded >= totalBytes)) {
                            onProgress(downloaded, totalBytes)
                            lastEmitMs = now
                        }
                    }
                    output.flush()
                }
            }
            onProgress(downloaded, if (totalBytes > 0L) totalBytes else downloaded)

            if (!partFile.exists() || partFile.length() <= 0L) {
                throw IOException("Tệp tải về bị rỗng.")
            }

            if (expectedExtension.lowercase() in setOf("mbtiles", "sqlite", "sqlitedb")) {
                val header = ByteArray(16)
                val readLen = partFile.inputStream().use { it.read(header) }
                val prefix = if (readLen >= 15) String(header, 0, 15, Charsets.US_ASCII) else ""
                if (prefix != "SQLite format 3") {
                    throw IOException("Tệp .mbtiles tải về không đúng định dạng cơ sở dữ liệu SQLite hợp lệ.")
                }
            }

            if (destFile.exists()) destFile.delete()
            if (!partFile.renameTo(destFile)) {
                partFile.copyTo(destFile, overwrite = true)
                partFile.delete()
            }
            destFile
        } catch (t: Throwable) {
            try {
                response.close()
            } catch (_: Throwable) {}
            if (partFile.exists()) partFile.delete()
            throw t
        }
    }
}
