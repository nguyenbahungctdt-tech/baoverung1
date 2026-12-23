package com.baoverung.app.util

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream

object StorageUtils {

    /**
     * Saves a bitmap to app-private storage and returns the absolute path.
     */
    fun saveImageToInternalStorage(context: Context, bitmap: Bitmap, fileName: String, quality: Int = 95): String? {
        return try {
            val imagesDir = File(context.getExternalFilesDir(Environment.DIRECTORY_PICTURES), "BaoVeRung")
            if (!imagesDir.exists()) imagesDir.mkdirs()
            val imageFile = File(imagesDir, fileName)
            FileOutputStream(imageFile).use { outputStream ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, quality, outputStream)
            }
            imageFile.absolutePath
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    data class GalleryPhotoEntry(
        val uri: Uri,
        val displayName: String,
        val realPath: String?,
        val dateModifiedMs: Long
    )

    /**
     * Queries public Pictures/BaoVeRung entries via MediaStore.Images.
     */
    fun queryBaoVeRungGalleryPhotos(context: Context, minTimestampMs: Long = 0L): List<GalleryPhotoEntry> {
        val result = mutableListOf<GalleryPhotoEntry>()
        val uriExternal = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val projection = buildList {
            add(MediaStore.Images.Media._ID)
            add(MediaStore.Images.Media.DISPLAY_NAME)
            add(MediaStore.Images.Media.DATE_MODIFIED)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.MediaColumns.RELATIVE_PATH)
            } else {
                @Suppress("DEPRECATION")
                add(MediaStore.MediaColumns.DATA)
            }
        }.toTypedArray()

        val selectionParts = mutableListOf<String>()
        val selectionArgs = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            selectionParts.add("${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?")
            selectionArgs.add("%BaoVeRung%")
        } else {
            @Suppress("DEPRECATION")
            selectionParts.add("${MediaStore.MediaColumns.DATA} LIKE ?")
            selectionArgs.add("%/Pictures/BaoVeRung/%")
        }
        if (minTimestampMs > 0L) {
            selectionParts.add("${MediaStore.Images.Media.DATE_MODIFIED} >= ?")
            selectionArgs.add((minTimestampMs / 1000L).toString())
        }

        try {
            context.contentResolver.query(
                uriExternal,
                projection,
                selectionParts.joinToString(" AND "),
                selectionArgs.toTypedArray(),
                "${MediaStore.Images.Media.DATE_MODIFIED} DESC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndex(MediaStore.Images.Media._ID)
                val nameCol = cursor.getColumnIndex(MediaStore.Images.Media.DISPLAY_NAME)
                val modCol = cursor.getColumnIndex(MediaStore.Images.Media.DATE_MODIFIED)
                val dataCol = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                    @Suppress("DEPRECATION")
                    cursor.getColumnIndex(MediaStore.MediaColumns.DATA)
                } else -1

                while (cursor.moveToNext()) {
                    val id = if (idCol >= 0) cursor.getLong(idCol) else continue
                    val name = if (nameCol >= 0) (cursor.getString(nameCol) ?: "photo_$id.jpg") else "photo_$id.jpg"
                    val modSec = if (modCol >= 0) cursor.getLong(modCol) else 0L
                    val itemUri = android.content.ContentUris.withAppendedId(uriExternal, id)
                    val realPath = if (dataCol >= 0) cursor.getString(dataCol) else null
                    result.add(GalleryPhotoEntry(itemUri, name, realPath, modSec * 1000L))
                }
            }
        } catch (_: Throwable) {
        }
        return result
    }

    /**
     * Saves a bitmap ONLY to the public Gallery (Pictures/BaoVeRung) and indexes it.
     */
    fun saveImageToPublicStorage(
        context: Context,
        bitmap: Bitmap,
        fileName: String,
        quality: Int = 95,
        latitude: Double? = null,
        longitude: Double? = null,
        altitude: Double? = null
    ): String? {
        val relativePath = "Pictures/BaoVeRung"

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val contentValues = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
                put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }

            val contentResolver = context.contentResolver
            val uri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, contentValues)

            uri?.let { targetUri ->
                try {
                    contentResolver.openOutputStream(targetUri)?.use { outputStream ->
                        bitmap.compress(Bitmap.CompressFormat.JPEG, quality.coerceIn(10, 100), outputStream)
                    }

                    if (latitude != null && longitude != null) {
                        try {
                            contentResolver.openFileDescriptor(targetUri, "rw")?.use { pfd ->
                                WatermarkHelper.writeExifMetadata(
                                    pfd.fileDescriptor,
                                    latitude,
                                    longitude,
                                    altitude ?: 0.0
                                )
                            }
                        } catch (_: Throwable) {}
                    }

                    contentValues.clear()
                    contentValues.put(MediaStore.MediaColumns.IS_PENDING, 0)
                    contentResolver.update(targetUri, contentValues, null, null)

                    return targetUri.toString()
                } catch (e: Exception) {
                    contentResolver.delete(targetUri, null, null)
                    return null
                }
            }
            return null
        } else {
            try {
                val imagesDir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "BaoVeRung")
                if (!imagesDir.exists()) imagesDir.mkdirs()
                val imageFile = File(imagesDir, fileName)
                FileOutputStream(imageFile).use { outputStream ->
                    bitmap.compress(Bitmap.CompressFormat.JPEG, quality.coerceIn(10, 100), outputStream)
                }
                if (latitude != null && longitude != null) {
                    WatermarkHelper.writeExifMetadata(imageFile, latitude, longitude, altitude ?: 0.0)
                }
                android.media.MediaScannerConnection.scanFile(context, arrayOf(imageFile.absolutePath), arrayOf("image/jpeg"), null)
                return imageFile.absolutePath
            } catch (e: Exception) {
                return null
            }
        }
    }

    /**
     * Copies a file from app-private cache to public storage
     */
    fun promoteTempPhotoToPublic(context: Context, tempUri: Uri, finalFileName: String): String? {
        try {
            val inputStream: InputStream? = context.contentResolver.openInputStream(tempUri)
            val bitmap = BitmapFactory.decodeStream(inputStream)
            inputStream?.close()
            
            if (bitmap != null) {
                return saveImageToPublicStorage(context, bitmap, finalFileName)
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return null
    }

    /**
     * Deletes a file safely
     */
    fun deleteFile(path: String?) {
        if (path == null) return
        try {
            val file = File(path)
            if (file.exists()) file.delete()
        } catch (e: Exception) {}
    }
}
