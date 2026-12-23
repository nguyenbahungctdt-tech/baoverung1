package com.baoverung.app.gis

import android.util.Log
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Client chuyển đổi file DWG đời mới (AC1018–AC1032) sang ASCII DXF thông qua API server riêng.
 * Giữ APK sạch hoàn toàn khỏi các thư viện GPL.
 */
object DwgCloudConverter {
    private const val TAG = "DwgCloudConverter"

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .readTimeout(90, TimeUnit.SECONDS)
            .build()
    }

    fun normalizeEndpoint(rawUrl: String): String {
        val trimmed = rawUrl.trim().trimEnd('/')
        if (trimmed.isEmpty()) return ""
        return if (trimmed.endsWith("/convert", ignoreCase = true)) trimmed else "$trimmed/convert"
    }

    fun convertDwgViaServer(dwgFile: File, destDxf: File, serverUrl: String): Boolean {
        val endpoint = normalizeEndpoint(serverUrl)
        if (endpoint.isEmpty() || !dwgFile.exists()) return false

        return try {
            val body = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart(
                    "file",
                    dwgFile.name,
                    dwgFile.asRequestBody("application/octet-stream".toMediaType())
                )
                .build()

            val request = Request.Builder()
                .url(endpoint)
                .post(body)
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    Log.w(TAG, "Server DWG convert HTTP ${response.code}: ${response.message}")
                    return false
                }
                val respBody = response.body ?: return false
                destDxf.outputStream().use { out ->
                    respBody.byteStream().copyTo(out)
                }
                val ok = destDxf.exists() && destDxf.length() >= 32L
                if (ok) {
                    Log.i(TAG, "Converted DWG via server (${destDxf.length()} bytes): ${dwgFile.name}")
                } else {
                    destDxf.delete()
                }
                ok
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Server DWG conversion error: ${t.message}")
            false
        }
    }
}
