package com.baoverung.app.gis

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.documentfile.provider.DocumentFile
import java.io.File
import java.io.FileOutputStream

/**
 * Standardized SAF set staging for QGIS Shapefiles.
 * Copies .shp, .dbf, .shx, .prj, and .cpg as a set.
 */
object ShapefileSafHelper {
    private const val TAG = "ShapefileSafHelper"

    data class StagingResult(
        val shpPath: String? = null,
        val missingExtensions: List<String> = emptyList(),
        val error: String? = null
    )

    private fun findDocIgnoreCase(parentDir: DocumentFile, targetName: String): DocumentFile? {
        parentDir.findFile(targetName)?.let { return it }
        parentDir.findFile(targetName.uppercase())?.let { return it }
        return try {
            parentDir.listFiles().firstOrNull { it.name?.equals(targetName, ignoreCase = true) == true }
        } catch (_: Exception) {
            null
        }
    }

    fun stageFileSet(context: Context, shpUri: Uri): StagingResult {
        val shpFile = DocumentFile.fromSingleUri(context, shpUri) ?: return StagingResult(error = "Không thể tìm tệp .SHP")
        val parentDir = shpFile.parentFile ?: return StagingResult(error = "Không thể tìm thư mục chứa tệp")
        
        val baseName = shpFile.name?.substringBeforeLast(".") ?: ""
        val requiredExts = listOf("shp", "dbf", "shx")
        val optionalExts = listOf("prj", "cpg")
        val stagedFiles = mutableMapOf<String, File>()
        val missing = mutableListOf<String>()

        val storageDir = File(context.filesDir, "imported_gis/shp_sets/${System.currentTimeMillis()}")
        storageDir.mkdirs()

        // 1. Copy required files
        for (ext in requiredExts) {
            val fileName = "$baseName.$ext"
            val targetDoc = findDocIgnoreCase(parentDir, fileName)
            
            if (targetDoc != null) {
                val destFile = File(storageDir, fileName)
                try {
                    context.contentResolver.openInputStream(targetDoc.uri)?.use { input ->
                        FileOutputStream(destFile).use { output ->
                            input.copyTo(output)
                        }
                    }
                    stagedFiles[ext] = destFile
                } catch (e: Exception) {
                    Log.e(TAG, "Lỗi khi sao chép $fileName: ${e.message}")
                }
            } else {
                missing.add(".$ext")
            }
        }

        // 2. Copy optional files (PRJ, CPG)
        for (ext in optionalExts) {
            val fileName = "$baseName.$ext"
            val targetDoc = findDocIgnoreCase(parentDir, fileName)
            if (targetDoc != null) {
                val destFile = File(storageDir, fileName)
                try {
                    context.contentResolver.openInputStream(targetDoc.uri)?.use { input ->
                        FileOutputStream(destFile).use { output ->
                            input.copyTo(output)
                        }
                    }
                } catch (_: Exception) {}
            }
        }

        return if (stagedFiles.containsKey("shp") && (stagedFiles.size >= 3 || stagedFiles.containsKey("dbf"))) {
            StagingResult(shpPath = stagedFiles["shp"]?.absolutePath)
        } else {
            StagingResult(missingExtensions = missing)
        }
    }

    fun stageFileSetFromFile(context: Context, shpFile: File): StagingResult {
        val parent = shpFile.parentFile ?: return StagingResult(error = "Thư mục không hợp lệ")
        val base = shpFile.nameWithoutExtension
        val required = listOf("shp", "dbf", "shx")
        val optional = listOf("prj", "cpg")
        val missing = mutableListOf<String>()
        val siblings = parent.listFiles() ?: emptyArray()

        val storageDir = File(context.filesDir, "imported_gis/shp_sets/${System.currentTimeMillis()}")
        storageDir.mkdirs()
        val stagedFiles = mutableMapOf<String, File>()

        for (ext in required) {
            val targetName = "$base.$ext"
            val found = siblings.firstOrNull { it.name.equals(targetName, ignoreCase = true) }
                ?: File(parent, targetName).takeIf { it.exists() }
                ?: File(parent, "$base.${ext.uppercase()}").takeIf { it.exists() }
            if (found != null && found.exists()) {
                val dest = File(storageDir, "$base.$ext")
                try {
                    found.copyTo(dest, overwrite = true)
                    stagedFiles[ext] = dest
                } catch (e: Exception) {
                    Log.e(TAG, "Copy error $targetName: ${e.message}")
                }
            } else {
                missing.add(".$ext")
            }
        }

        for (ext in optional) {
            val targetName = "$base.$ext"
            val found = siblings.firstOrNull { it.name.equals(targetName, ignoreCase = true) }
                ?: File(parent, targetName).takeIf { it.exists() }
                ?: File(parent, "$base.${ext.uppercase()}").takeIf { it.exists() }
            if (found != null && found.exists()) {
                try {
                    found.copyTo(File(storageDir, "$base.$ext"), overwrite = true)
                } catch (_: Exception) {}
            }
        }

        return if (stagedFiles.containsKey("shp") && (missing.isEmpty() || stagedFiles.containsKey("dbf"))) {
            StagingResult(shpPath = stagedFiles["shp"]?.absolutePath ?: shpFile.absolutePath)
        } else {
            StagingResult(missingExtensions = missing)
        }
    }
}
