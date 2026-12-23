package com.baoverung.app.util

import android.content.Context
import android.os.Environment
import com.baoverung.app.data.local.entity.DailyJournalEntity
import com.baoverung.app.data.local.entity.FloraFaunaLogEntity
import com.baoverung.app.data.local.entity.NaturalImpactLogEntity
import com.baoverung.app.data.local.entity.PatrolLogEntity
import java.io.File

/**
 * Quét, phân giải và tổng hợp các tệp Sơ đồ trích lục (So_Do_Trich_Luc_*.pdf) đính kèm trong nhật ký.
 */
object MapExtractAttachmentHelper {

    private fun isExtractPdfFile(file: File): Boolean =
        file.isFile &&
            file.length() > 0L &&
            file.name.startsWith("So_Do_Trich_Luc_", ignoreCase = true) &&
            file.extension.equals("pdf", ignoreCase = true)

    private fun getFallbackDownloadsDir(): File =
        File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "BaoVeRung")

    fun listAvailableExtractPdfs(context: Context): List<File> {
        val candidates = mutableListOf<File>()
        try {
            WordExportHelper.getExportDirectory(context)
                .listFiles { f -> isExtractPdfFile(f) }
                ?.let { candidates.addAll(it) }
        } catch (_: Throwable) {
        }
        try {
            getFallbackDownloadsDir()
                .listFiles { f -> isExtractPdfFile(f) }
                ?.let { candidates.addAll(it) }
        } catch (_: Throwable) {
        }
        return candidates
            .distinctBy { it.name.lowercase() }
            .sortedByDescending { it.lastModified() }
    }

    fun resolveExtractPdfFiles(context: Context, rawPaths: String?): List<File> {
        if (rawPaths.isNullOrBlank()) return emptyList()
        val exportDir = WordExportHelper.getExportDirectory(context)
        val downloadsDir = getFallbackDownloadsDir()
        val resolved = mutableListOf<File>()
        val seenNames = HashSet<String>()
        val seenCanonical = HashSet<String>()

        rawPaths.split("|")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .forEach { token ->
                val direct = File(token)
                val fileName = direct.name
                val candidate = when {
                    direct.exists() && direct.isFile && direct.length() > 0L -> direct
                    fileName.isNotEmpty() -> {
                        val inExport = File(exportDir, fileName)
                        val inDownload = File(downloadsDir, fileName)
                        when {
                            inExport.exists() && inExport.isFile && inExport.length() > 0L -> inExport
                            inDownload.exists() && inDownload.isFile && inDownload.length() > 0L -> inDownload
                            else -> null
                        }
                    }
                    else -> null
                }
                if (candidate != null) {
                    val nameKey = candidate.name.lowercase()
                    val canonKey = try { candidate.canonicalPath } catch (_: Throwable) { candidate.absolutePath }
                    if (seenNames.add(nameKey) && seenCanonical.add(canonKey)) {
                        resolved.add(candidate)
                    }
                }
            }
        return resolved
    }

    fun joinExtractPdfPaths(files: List<File>): String =
        files.filter { it.exists() && it.isFile && it.length() > 0L }
            .distinctBy { it.name.lowercase() }
            .joinToString("|") { it.absolutePath }

    fun joinExtractPdfPathStrings(paths: List<String>): String =
        paths.map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinctBy { File(it).name.lowercase() }
            .joinToString("|")

    fun collectExtractPdfsForJournals(
        context: Context,
        patrols: List<PatrolLogEntity> = emptyList(),
        floraFauna: List<FloraFaunaLogEntity> = emptyList(),
        impacts: List<NaturalImpactLogEntity> = emptyList(),
        journal: DailyJournalEntity? = null
    ): List<File> {
        val rawStrings = buildList {
            patrols.forEach { if (it.mapExtractPdfPath.isNotBlank()) add(it.mapExtractPdfPath) }
            floraFauna.forEach { if (it.mapExtractPdfPath.isNotBlank()) add(it.mapExtractPdfPath) }
            impacts.forEach { if (it.mapExtractPdfPath.isNotBlank()) add(it.mapExtractPdfPath) }
            if (journal != null && journal.mapExtractPdfPath.isNotBlank()) add(journal.mapExtractPdfPath)
        }
        if (rawStrings.isEmpty()) return emptyList()
        return resolveExtractPdfFiles(context, rawStrings.joinToString("|"))
    }
}
