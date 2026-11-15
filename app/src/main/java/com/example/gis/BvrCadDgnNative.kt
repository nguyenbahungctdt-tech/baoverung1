package com.baoverung.app.gis

import android.util.Log
import androidx.annotation.Keep
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.MappedByteBuffer
import java.nio.channels.FileChannel

@Keep
interface BvrDgnV8Visitor {
    @Keep
    fun onElement(elementJson: String): Boolean

    @Keep
    fun onModelStart(modelJson: String): Boolean

    @Keep
    fun onModelEnd()
}

/**
 * Cầu nối JNI C++ Native riêng của Ứng dụng Bảo Vệ Rừng (biên dịch trong libgdal_reader.so)
 * hỗ trợ xử lý luồng nhị phân DGN V8 và chuyển đổi CAD/DWG qua nhân GDAL/OGR.
 */
@Keep
object BvrCadDgnNative {
    private const val TAG = "BvrCadDgnNative"

    const val COORD_FILTER_OFF = 0
    const val COORD_FILTER_ORIGIN_ONLY = 1
    const val COORD_FILTER_ORIGIN_AND_OUTLIERS = 2

    const val HATCH_KEEP_ALL = 0
    const val HATCH_SKIP_SUSPECT = 1
    const val HATCH_SKIP_ALL = 2

    @Keep
    val DEFAULT_LIMITS = intArrayOf(
        1073741824, 900000, 268435456, 1073741824, 65536, 1000000,
        262144, 4194304, 1073741824, 4096, 1048576, 900000, 256
    )

    init {
        try {
            System.loadLibrary("c++_shared")
        } catch (_: Throwable) {}
        try {
            System.loadLibrary("bvr_cad")
        } catch (_: Throwable) {}
        try {
            System.loadLibrary("bvr_dgn")
        } catch (_: Throwable) {}
        try {
            System.loadLibrary("gdal")
        } catch (_: Throwable) {}
        try {
            System.loadLibrary("gdal_reader")
        } catch (t: Throwable) {
            Log.w(TAG, "Notice loading libgdal_reader.so: ${t.message}")
        }
    }

    @Throws(IOException::class)
    fun mapFile(file: File): MappedByteBuffer {
        RandomAccessFile(file, "r").use { raf ->
            raf.channel.use { channel ->
                return channel.map(FileChannel.MapMode.READ_ONLY, 0L, channel.size())
            }
        }
    }

    @Keep
    @JvmStatic
    external fun coreVersion(): String

    @Keep
    @JvmStatic
    external fun detectFormat(byteBuffer: ByteBuffer): String

    @Keep
    @JvmStatic
    external fun readV8Streaming(
        byteBuffer: ByteBuffer,
        limits: IntArray,
        includeRawBytes: Boolean,
        includeLinkages: Boolean,
        visitor: BvrDgnV8Visitor
    )

    @Keep
    @JvmStatic
    external fun convertDwgToDxfAscii(src: String, dest: String, flag: Int): String

    @Keep
    @JvmStatic
    external fun convertAnyToBinaryDxfR2004(
        src: String,
        dest: String,
        coordFilter: Int,
        hatchMode: Int,
        skipPaperSpace: Boolean
    ): String

    @Keep
    @JvmStatic
    external fun convertDwgToDxfBinary(src: String, dest: String, flag: Int): String
}
