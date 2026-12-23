package com.baoverung.app.gis

import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.ensureActive

import android.util.Log
import com.baoverung.app.data.model.GisFeature
import com.baoverung.app.data.model.GisShapeType
import com.baoverung.app.data.model.GpsPoint
import java.io.BufferedReader
import java.io.DataInputStream
import java.io.EOFException
import java.io.File
import java.io.InputStreamReader
import java.nio.charset.Charset
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin

/**
 * Bộ đọc AutoCAD DXF (ASCII + nhị phân) theo đúng cấu trúc file:
 *  HEADER ($ACADVER, $DWGCODEPAGE) → TABLES (layer ẩn/đóng băng) → BLOCKS (định nghĩa block) → ENTITIES.
 *
 * - Chỉ xuất đối tượng ở ENTITIES, INSERT được bung đệ quy (tỉ lệ/xoay/MINSERT).
 * - Hỗ trợ POINT, LINE, LWPOLYLINE/POLYLINE (có cung bulge), CIRCLE, ARC, ELLIPSE, SPLINE, HATCH,
 *   SOLID, 3DFACE, TEXT, MTEXT, ATTRIB, DIMENSION (qua block), LEADER, INSERT.
 * - Mọi tọa độ được đọc THÔ rồi đổi sang WGS-84 bằng MỘT phép biến đổi duy nhất cho cả file
 *   ([CadCoordinateResolver]).
 * - DWG nhị phân KHÔNG được đọc ở đây (không đoán dữ liệu): dùng GDAL (CAD driver) hoặc thư viện chuyên dụng.
 */
object DxfParser {
    private const val TAG = "DxfParser"

    // ---------------------------------------------------------------------------------------------
    // Public API
    // ---------------------------------------------------------------------------------------------

    /** Trả về mã phiên bản DWG (vd "AC1015") nếu file là DWG nhị phân, ngược lại null. */
    fun detectDwgVersion(file: File): String? {
        return try {
            val b = ByteArray(6)
            val n = file.inputStream().use { it.read(b) }
            if (n < 6) return null
            val s = String(b, Charsets.US_ASCII)
            if (s.startsWith("AC10") || s.startsWith("AC1.") || s.startsWith("MC0.")) s else null
        } catch (_: Exception) { null }
    }

    private fun isBinaryDxf(file: File): Boolean {
        return try {
            val b = ByteArray(22)
            val n = file.inputStream().use { it.read(b) }
            n >= 18 && String(b.copyOfRange(0, 18), Charsets.US_ASCII) == "AutoCAD Binary DXF"
        } catch (_: Exception) { false }
    }

    @Volatile
    var cloudConverterUrl: String = "https://dwg-converter-production-8708db77.up.railway.app"

    /**
     * Chuyển đổi file DWG (mọi phiên bản R14..R2018+) sang file DXF tạm qua thư viện native `BvrCadDgnNative` (`BvrCadDgnNative`)
     * và fallback sang Server chuyển đổi (nếu đã cấu hình `cloudConverterUrl`) cho các đời DWG mới (AC1018–AC1032).
     */
    fun convertDwgToTempDxf(file: File, dwgVersion: String = "DWG"): File? {
        return try {
            NativeGdalParser.isAvailable()
            val cacheDir = file.parentFile ?: File(System.getProperty("java.io.tmpdir", "/data/local/tmp"))
            val cleanBase = file.nameWithoutExtension.replace(Regex("^gis_\\d+_"), "")
            val tmpDxf = File(cacheDir, "cad_dwg_conv_${System.currentTimeMillis()}_${cleanBase}.dxf")

            // 1. Ưu tiên chuyển đổi sang ASCII DXF chuẩn để phân tích cú pháp ký tự chính xác 100%
            try {
                val res = BvrCadDgnNative.convertDwgToDxfAscii(file.absolutePath, tmpDxf.absolutePath, 0)
                Log.d(TAG, "convertDwgToDxfAscii result: $res")
            } catch (t: Throwable) {
                Log.w(TAG, "convertDwgToDxfAscii notice ($dwgVersion): ${t.message}")
            }

            // 2. Nếu chưa ra file hoặc file quá nhỏ, thử AnyToBinaryDxfR2004 với COORD_FILTER_OFF
            if (!tmpDxf.exists() || tmpDxf.length() < 16L) {
                try {
                    val res = BvrCadDgnNative.convertAnyToBinaryDxfR2004(
                        file.absolutePath,
                        tmpDxf.absolutePath,
                        BvrCadDgnNative.COORD_FILTER_OFF,
                        BvrCadDgnNative.HATCH_SKIP_SUSPECT,
                        true
                    )
                    Log.d(TAG, "convertAnyToBinaryDxfR2004 result: $res")
                } catch (t: Throwable) {
                    Log.w(TAG, "convertAnyToBinaryDxfR2004 notice ($dwgVersion): ${t.message}")
                }
            }

            // 3. Nếu vẫn chưa ra file, thử convertDwgToDxfBinary
            if (!tmpDxf.exists() || tmpDxf.length() < 16L) {
                try {
                    val res = BvrCadDgnNative.convertDwgToDxfBinary(file.absolutePath, tmpDxf.absolutePath, 0)
                    Log.d(TAG, "convertDwgToDxfBinary result: $res")
                } catch (t: Throwable) {
                    Log.w(TAG, "convertDwgToDxfBinary notice ($dwgVersion): ${t.message}")
                }
            }

            // 4. Fallback sang Server chuyển đổi nếu đã cấu hình URL (dành cho DWG đời mới AC1018–AC1032)
            if ((!tmpDxf.exists() || tmpDxf.length() < 16L) && cloudConverterUrl.isNotBlank()) {
                try {
                    DwgCloudConverter.convertDwgViaServer(file, tmpDxf, cloudConverterUrl)
                } catch (t: Throwable) {
                    Log.w(TAG, "Cloud DWG convert notice ($dwgVersion): ${t.message}")
                }
            }

            if (tmpDxf.exists() && tmpDxf.length() >= 16L) {
                Log.i(TAG, "Converted DWG ($dwgVersion) to temporary DXF (${tmpDxf.length()} bytes)")
                tmpDxf
            } else {
                tmpDxf.delete()
                null
            }
        } catch (t: Throwable) {
            Log.w(TAG, "DWG conversion failed for ${file.name}: ${t.message}")
            null
        }
    }

    suspend fun parseDxfStreaming(
        file: File,
        layerId: Long = 0,
        centralMeridian: Double = 105.0,
        zoneDegrees: Int = 6,
        onProgress: (suspend (Int, Int) -> Unit)? = null,
        onFeatureParsed: suspend (GisFeature) -> Unit
    ) {
        if (!file.exists()) return
        val safeCm = if (centralMeridian > 0.0) centralMeridian else 105.0
        val safeZd = if (zoneDegrees > 0) zoneDegrees else 6

        val dwg = detectDwgVersion(file)
        var tempConvertedDxf: File? = null
        val targetFile: File = if (dwg != null) {
            tempConvertedDxf = convertDwgToTempDxf(file, dwg)
            if (tempConvertedDxf == null || !tempConvertedDxf.exists() || tempConvertedDxf.length() < 16L) {
                Log.w(TAG, "${file.name} là DWG nhị phân ($dwg): không thể chuyển đổi qua BvrCadDgnNative.")
                tempConvertedDxf?.delete()
                return
            }
            tempConvertedDxf
        } else {
            file
        }

        val totalLength = targetFile.length().coerceAtLeast(1L)
        val raws = ArrayList<Raw>()
        try {
            val source: GroupSource = if (isBinaryDxf(targetFile)) BinarySource(targetFile) else AsciiSource(targetFile)
            try {
                val ctx = Ctx(raws)
                var groupCounter = 0
                parseGroups(source, ctx) {
                    groupCounter++
                    if (groupCounter % 1000 == 0) {
                        coroutineContext.ensureActive()
                    }
                }
                // progress phần đọc
                onProgress?.invoke(source.bytesRead.coerceAtMost(totalLength).toInt(), totalLength.toInt())
                Log.i(TAG, "Parsed ${file.name}: entities=${raws.size}, blocks=${ctx.blocks.size}, skipped=${ctx.skipped}")
            } finally {
                source.close()
            }
        } catch (ce: kotlinx.coroutines.CancellationException) {
            Log.i(TAG, "DXF streaming cancelled for ${file.name}")
            throw ce
        } catch (e: Exception) {
            Log.e(TAG, "Error parsing DXF/DWG file ${file.name}: ${e.message}", e)
        } finally {
            try {
                tempConvertedDxf?.delete()
            } catch (_: Throwable) {}
        }
        if (raws.isEmpty()) return

        // MỘT phép biến đổi cho cả file
        var totalPts = 0
        for (r in raws) totalPts += r.xs.size
        val stride = max(1, totalPts / 20000)
        val sx = ArrayList<Double>()
        val sy = ArrayList<Double>()
        var c = 0
        for (r in raws) {
            for (i in r.xs.indices) {
                if (c++ % stride == 0) { sx.add(r.xs[i]); sy.add(r.ys[i]) }
            }
        }
        val transform = CadCoordinateResolver.resolve(sx.toDoubleArray(), sy.toDoubleArray(), safeCm, safeZd)
        Log.i(TAG, "DXF transform: $transform")

        var emitted = 0
        for ((idx, r) in raws.withIndex()) {
            if (idx % 250 == 0) {
                coroutineContext.ensureActive()
            }
            val pts = ArrayList<GpsPoint>(r.xs.size)
            for (i in r.xs.indices) {
                CadCoordinateResolver.apply(transform, r.xs[i], r.ys[i])?.let { pts.add(it) }
            }
            val ok = when (r.shape) {
                GisShapeType.POINT -> pts.isNotEmpty()
                GisShapeType.LINE -> pts.size >= 2
                GisShapeType.POLYGON -> pts.size >= 3
            }
            if (!ok) continue
            if (r.shape == GisShapeType.POLYGON && pts.first() != pts.last()) pts.add(pts.first())
            onFeatureParsed(createFeature("dxf_$idx", layerId, r.shape, pts, r.attrs))
            emitted++
            if (emitted % 500 == 0) onProgress?.invoke(emitted, raws.size)
        }
        onProgress?.invoke(raws.size, raws.size)
    }

    // ---------------------------------------------------------------------------------------------
    // Group reading
    // ---------------------------------------------------------------------------------------------

    private interface GroupSource {
        var code: Int
        var value: String
        val bytesRead: Long
        fun next(): Boolean
        fun close()
    }

    private class AsciiSource(file: File) : GroupSource {
        private val reader = BufferedReader(InputStreamReader(file.inputStream(), Charsets.ISO_8859_1), 1 shl 16)
        override var code: Int = 0
        override var value: String = ""
        override var bytesRead: Long = 0

        override fun next(): Boolean {
            while (true) {
                val codeLine = reader.readLine() ?: return false
                bytesRead += codeLine.length + 2
                val cs = codeLine.replace("\uFEFF", "").trim()
                if (cs.isEmpty()) continue
                val c = cs.toIntOrNull() ?: continue
                val v = reader.readLine() ?: return false
                bytesRead += v.length + 2
                code = c
                value = v
                return true
            }
        }

        override fun close() { try { reader.close() } catch (_: Exception) {} }
    }

    private class BinarySource(file: File) : GroupSource {
        private val inp = DataInputStream(java.io.BufferedInputStream(file.inputStream(), 1 shl 16))
        override var code: Int = 0
        override var value: String = ""
        override var bytesRead: Long = 22
        private var is2ByteCode: Boolean = true
        private var firstGroupLoaded: Boolean = false

        init {
            inp.skipBytes(22)
            // Tự động nhận diện group code 16-bit (AutoCAD R2004+) hay 8-bit (R14/2000)
            try {
                val b0 = inp.readUnsignedByte()
                val b1 = inp.readUnsignedByte()
                bytesRead += 2
                if (b0 == 0 && b1 == 0) {
                    is2ByteCode = true
                    code = 0
                    value = str()
                    firstGroupLoaded = true
                } else if (b0 == 0 && b1 == 'S'.code) {
                    is2ByteCode = false
                    code = 0
                    val sb = StringBuilder("S")
                    while (true) {
                        val b = u8()
                        if (b == 0) break
                        sb.append(b.toChar())
                    }
                    value = sb.toString()
                    firstGroupLoaded = true
                } else {
                    is2ByteCode = true
                    code = (b1 shl 8) or b0
                    value = readValueForCode(code)
                    firstGroupLoaded = true
                }
            } catch (_: EOFException) {
                firstGroupLoaded = false
            }
        }

        private fun u8(): Int { bytesRead++; return inp.readUnsignedByte() }
        private fun i16(): Int { val a = u8(); val b = u8(); return ((b shl 8) or a).toShort().toInt() }
        private fun u16(): Int { val a = u8(); val b = u8(); return (b shl 8) or a }
        private fun i32(): Int { val a = u8(); val b = u8(); val c = u8(); val d = u8(); return (d shl 24) or (c shl 16) or (b shl 8) or a }
        private fun i64(): Long { val lo = i32().toLong() and 0xFFFFFFFFL; val hi = i32().toLong(); return (hi shl 32) or lo }
        private fun str(): String {
            val sb = StringBuilder()
            while (true) {
                val b = u8()
                if (b == 0) break
                sb.append(b.toChar())
            }
            return sb.toString()
        }

        private fun readValueForCode(c: Int): String {
            return when (c) {
                in 10..59, in 110..149, in 210..239, in 460..469, in 1010..1059 -> java.lang.Double.longBitsToDouble(i64()).toString()
                in 60..79, in 170..179, in 270..289, in 370..389, in 400..409, in 1060..1070 -> i16().toString()
                in 90..99, in 420..429, in 440..459, 1071 -> i32().toString()
                in 160..169 -> i64().toString()
                in 290..299 -> u8().toString()
                else -> str()
            }
        }

        override fun next(): Boolean {
            if (firstGroupLoaded) {
                firstGroupLoaded = false
                return true
            }
            return try {
                val c = if (is2ByteCode) {
                    u16()
                } else {
                    val b = u8()
                    if (b == 255) u16() else b
                }
                code = c
                value = readValueForCode(c)
                true
            } catch (_: EOFException) { false }
        }

        override fun close() { try { inp.close() } catch (_: Exception) {} }
    }

    // ---------------------------------------------------------------------------------------------
    // Model
    // ---------------------------------------------------------------------------------------------

    private class Ent(val type: String) {
        val g = ArrayList<Pair<Int, String>>()
        val children = ArrayList<Ent>()
        fun s(code: Int): String? { for (p in g) if (p.first == code) return p.second; return null }
        fun d(code: Int, def: Double = 0.0): Double = s(code)?.trim()?.toDoubleOrNull() ?: def
        fun i(code: Int, def: Int = 0): Int = s(code)?.trim()?.toDoubleOrNull()?.toInt() ?: def
        fun all(code: Int): List<String> = g.filter { it.first == code }.map { it.second }
        fun allD(code: Int): List<Double> = g.filter { it.first == code }.mapNotNull { it.second.trim().toDoubleOrNull() }
        fun has(code: Int) = g.any { it.first == code }
    }

    private class Block(val name: String, val bx: Double, val by: Double) {
        val ents = ArrayList<Ent>()
    }

    private class Raw(
        val shape: GisShapeType,
        val xs: DoubleArray,
        val ys: DoubleArray,
        val attrs: Map<String, String>
    )

    /** Ma trận affine 2D: x' = a*x + c*y + tx ; y' = b*x + d*y + ty */
    private class Mat(val a: Double, val b: Double, val c: Double, val d: Double, val tx: Double, val ty: Double) {
        fun x(px: Double, py: Double) = a * px + c * py + tx
        fun y(px: Double, py: Double) = b * px + d * py + ty
        val rotationDeg: Double get() = Math.toDegrees(atan2(b, a))
        val scale: Double get() = hypot(a, b)

        /** world = this(local(p)) */
        fun compose(local: Mat) = Mat(
            a * local.a + c * local.b,
            b * local.a + d * local.b,
            a * local.c + c * local.d,
            b * local.c + d * local.d,
            a * local.tx + c * local.ty + tx,
            b * local.tx + d * local.ty + ty
        )

        companion object { val IDENTITY = Mat(1.0, 0.0, 0.0, 1.0, 0.0, 0.0) }
    }

    private class Ctx(val out: ArrayList<Raw>) {
        val blocks = HashMap<String, Block>()
        val hiddenLayers = HashSet<String>()
        var charset: Charset = try { Charset.forName("windows-1258") } catch (_: Exception) { Charsets.UTF_8 }
        var skipped = 0
        var maxDepth = 4
    }

    // ---------------------------------------------------------------------------------------------
    // Group-level state machine
    // ---------------------------------------------------------------------------------------------

    private suspend fun parseGroups(src: GroupSource, ctx: Ctx, onGroup: suspend () -> Unit) {
        var section: String? = null
        var awaitSectionName = false
        var curEnt: Ent? = null
        var curBlock: Block? = null
        var pending: Ent? = null
        var hdrVar: String? = null
        var acadVer: String? = null
        var codePage: String? = null

        fun dispatch(ent: Ent) {
            when (section) {
                "TABLES" -> {
                    if (ent.type == "LAYER") {
                        val name = ent.s(2) ?: return
                        val flags = ent.i(70, 0)
                        val color = ent.i(62, 7)
                        if ((flags and 1) != 0 || color < 0) ctx.hiddenLayers.add(decodeText(name, ctx))
                    }
                }
                "BLOCKS" -> {
                    if (ent.type == "BLOCK") {
                        val name = ent.s(2) ?: return
                        val b = Block(name, ent.d(10), ent.d(20))
                        ctx.blocks[name] = b
                        curBlock = b
                    } else {
                        curBlock?.ents?.add(ent)
                    }
                }
                "ENTITIES" -> convertEntity(ent, Mat.IDENTITY, null, null, ctx, ArrayList(), 0)
            }
        }

        fun complete(ent: Ent) {
            val isParent = ent.type == "POLYLINE" || (ent.type == "INSERT" && ent.i(66, 0) == 1)
            if (isParent && (section == "ENTITIES" || section == "BLOCKS")) {
                pending?.let { dispatch(it) }
                pending = ent
            } else if ((ent.type == "VERTEX" || ent.type == "ATTRIB") && pending != null) {
                pending!!.children.add(ent)
            } else {
                dispatch(ent)
            }
        }

        while (src.next()) {
            onGroup()
            val code = src.code
            val value = src.value

            if (code == 0) {
                val type = value.trim().uppercase()
                curEnt?.let { complete(it) }
                curEnt = null

                if (pending != null && type != "VERTEX" && type != "ATTRIB" && type != "SEQEND") {
                    dispatch(pending!!)
                    pending = null
                }

                when (type) {
                    "SECTION" -> { awaitSectionName = true }
                    "ENDSEC" -> {
                        if (section == "HEADER") ctx.charset = resolveCharset(acadVer, codePage)
                        section = null
                    }
                    "EOF" -> return
                    "SEQEND" -> {
                        pending?.let { dispatch(it) }
                        pending = null
                    }
                    "ENDBLK" -> { curBlock = null }
                    else -> {
                        if (section == "ENTITIES" || section == "BLOCKS" || section == "TABLES") {
                            curEnt = Ent(type)
                        }
                    }
                }
                continue
            }

            if (awaitSectionName && code == 2) {
                section = value.trim().uppercase()
                awaitSectionName = false
                continue
            }

            if (section == "HEADER") {
                if (code == 9) {
                    hdrVar = value.trim()
                } else if (hdrVar != null) {
                    when (hdrVar) {
                        "\$ACADVER" -> if (code == 1) acadVer = value.trim()
                        "\$DWGCODEPAGE" -> if (code == 3) codePage = value.trim()
                    }
                    hdrVar = null
                }
                // Charset có hiệu lực ngay khi đã biết (trước khi đọc text ở TABLES/BLOCKS/ENTITIES)
                continue
            }

            curEnt?.g?.add(Pair(code, value))
        }
        curEnt?.let { complete(it) }
        pending?.let { dispatch(it) }
    }

    private fun resolveCharset(ver: String?, cp: String?): Charset {
        if (ver != null && ver.startsWith("AC10")) {
            val n = ver.substring(2).toIntOrNull() ?: 0
            if (n >= 1021) return Charsets.UTF_8
        }
        val c = cp?.uppercase()?.trim()
        val name = when {
            c == null || c.isEmpty() -> "windows-1258"
            c.startsWith("ANSI_") -> "windows-" + c.substring(5)
            c == "UTF-8" || c == "UTF8" -> "UTF-8"
            else -> "windows-1258"
        }
        return try { Charset.forName(name) } catch (_: Exception) { try { Charset.forName("windows-1258") } catch (_: Exception) { Charsets.UTF_8 } }
    }

    // ---------------------------------------------------------------------------------------------
    // Text helpers
    // ---------------------------------------------------------------------------------------------

    private val UNICODE_ESC = Regex("\\\\[Uu]\\+([0-9A-Fa-f]{4})")

    private fun decodeText(raw: String, ctx: Ctx): String {
        var s = raw
        if (s.any { it.code >= 128 }) {
            s = try { String(s.toByteArray(Charsets.ISO_8859_1), ctx.charset) } catch (_: Exception) { s }
            s = try { MapInfoEncodingConverter.decode(s) } catch (_: Exception) { s }
        }
        s = UNICODE_ESC.replace(s) { m -> m.groupValues[1].toInt(16).toChar().toString() }
        s = s.replace("%%c", "Ø", true).replace("%%d", "°", true).replace("%%p", "±", true)
            .replace("%%u", "", true).replace("%%o", "", true).replace("%%k", "", true)
        return s.trimEnd('\r', '\n')
    }

    private val MTEXT_CODES = Regex("\\\\[AaCcFfHhQqTtWw][^;]*;")
    private val MTEXT_TOGGLES = Regex("\\\\[LlOoKk]")

    private fun cleanMText(s: String): String {
        var t = s.replace("\\P", " ").replace("\\~", " ").replace("\\\\", "\u0001")
        t = MTEXT_CODES.replace(t, "")
        t = MTEXT_TOGGLES.replace(t, "")
        t = t.replace("{", "").replace("}", "").replace("\u0001", "\\")
        return t.replace(Regex("\\s+"), " ").trim()
    }

    // ---------------------------------------------------------------------------------------------
    // Entity conversion
    // ---------------------------------------------------------------------------------------------

    private fun emit(
        ctx: Ctx, shape: GisShapeType, px: List<Double>, py: List<Double>, m: Mat, attrs: Map<String, String>
    ) {
        val n = minOf(px.size, py.size)
        if (n == 0) return
        val xs = DoubleArray(n)
        val ys = DoubleArray(n)
        for (i in 0 until n) {
            xs[i] = m.x(px[i], py[i])
            ys[i] = m.y(px[i], py[i])
            if (xs[i].isNaN() || ys[i].isNaN() || xs[i].isInfinite() || ys[i].isInfinite()) { ctx.skipped++; return }
        }
        ctx.out.add(Raw(shape, xs, ys, attrs))
    }

    private fun convertEntity(
        e: Ent, m: Mat, inheritedLayer: String?, blockName: String?, ctx: Ctx,
        stack: ArrayList<String>, depth: Int
    ) {
        if (e.i(67, 0) == 1) return // paper space
        var layer = e.s(8)?.let { decodeText(it, ctx) } ?: "0"
        if (layer == "0" && inheritedLayer != null) layer = inheritedLayer
        // Giữ lại toàn bộ đối tượng trên mọi lớp để đảm bảo nạp trọn vẹn dữ liệu CAD

        val base = LinkedHashMap<String, String>()
        base["Lớp DXF"] = layer
        base["Loại"] = e.type
        if (blockName != null) base["Block"] = blockName

        when (e.type) {
            "POINT" -> emit(ctx, GisShapeType.POINT, listOf(e.d(10)), listOf(e.d(20)), m, base)

            "LINE" -> emit(ctx, GisShapeType.LINE, listOf(e.d(10), e.d(11)), listOf(e.d(20), e.d(21)), m, base)

            "LWPOLYLINE" -> {
                val vx = ArrayList<Double>(); val vy = ArrayList<Double>(); val vb = ArrayList<Double>()
                var flags = 0
                var flagsSet = false
                for ((c, v) in e.g) {
                    val d = v.trim().toDoubleOrNull() ?: 0.0
                    when (c) {
                        70 -> if (!flagsSet) { flags = d.toInt(); flagsSet = true }
                        10 -> { vx.add(d); vy.add(0.0); vb.add(0.0) }
                        20 -> if (vy.isNotEmpty()) vy[vy.size - 1] = d
                        42 -> if (vb.isNotEmpty()) vb[vb.size - 1] = d
                    }
                }
                emitPolyline(ctx, vx, vy, vb, (flags and 1) != 0, m, base)
            }

            "POLYLINE" -> {
                val flags = e.i(70, 0)
                if ((flags and 16) != 0 || (flags and 64) != 0) { ctx.skipped++; return } // lưới / polyface
                val vx = ArrayList<Double>(); val vy = ArrayList<Double>(); val vb = ArrayList<Double>()
                for (v in e.children) {
                    if (v.type != "VERTEX") continue
                    if ((v.i(70, 0) and 16) != 0) continue // điểm điều khiển spline
                    vx.add(v.d(10)); vy.add(v.d(20)); vb.add(v.d(42, 0.0))
                }
                emitPolyline(ctx, vx, vy, vb, (flags and 1) != 0, m, base)
            }

            "CIRCLE" -> {
                val r = e.d(40); if (r <= 0.0) return
                val cx = e.d(10); val cy = e.d(20)
                val px = ArrayList<Double>(); val py = ArrayList<Double>()
                val steps = 48
                for (i in 0..steps) {
                    val a = 2 * PI * i / steps
                    px.add(cx + r * cos(a)); py.add(cy + r * sin(a))
                }
                emit(ctx, GisShapeType.POLYGON, px, py, m, base)
            }

            "ARC" -> {
                val r = e.d(40); if (r <= 0.0) return
                val cx = e.d(10); val cy = e.d(20)
                val s = e.d(50, 0.0); var en = e.d(51, 360.0)
                var span = en - s
                if (span <= 0) span += 360.0
                val steps = max(4, ceil(span / 5.0).toInt())
                val px = ArrayList<Double>(); val py = ArrayList<Double>()
                for (i in 0..steps) {
                    val a = Math.toRadians(s + span * i / steps)
                    px.add(cx + r * cos(a)); py.add(cy + r * sin(a))
                }
                emit(ctx, GisShapeType.LINE, px, py, m, base)
            }

            "ELLIPSE" -> {
                val pts = ellipsePoints(
                    e.d(10), e.d(20), e.d(11), e.d(21), e.d(40, 1.0), e.d(41, 0.0), e.d(42, 2 * PI), 72
                )
                val full = abs((e.d(42, 2 * PI) - e.d(41, 0.0)) - 2 * PI) < 1e-6
                emit(ctx, if (full) GisShapeType.POLYGON else GisShapeType.LINE, pts.first, pts.second, m, base)
            }

            "SPLINE" -> {
                val cxs = ArrayList<Double>(); val cys = ArrayList<Double>()
                val fxs = ArrayList<Double>(); val fys = ArrayList<Double>()
                val knots = ArrayList<Double>()
                var lastCtrlX = Double.NaN
                var lastFitX = Double.NaN
                for ((c, v) in e.g) {
                    val d = v.trim().toDoubleOrNull() ?: continue
                    when (c) {
                        10 -> { cxs.add(d); cys.add(0.0) }
                        20 -> if (cys.isNotEmpty()) cys[cys.size - 1] = d
                        11 -> { fxs.add(d); fys.add(0.0) }
                        21 -> if (fys.isNotEmpty()) fys[fys.size - 1] = d
                        40 -> knots.add(d)
                    }
                }
                val degree = e.i(71, 3)
                val px: List<Double>; val py: List<Double>
                if (fxs.size >= 2) { px = fxs; py = fys }
                else if (cxs.size >= 2 && degree >= 1 && knots.size == cxs.size + degree + 1) {
                    val s = bsplineSample(cxs, cys, knots, degree)
                    px = s.first; py = s.second
                } else { px = cxs; py = cys }
                if (px.size >= 2) emit(ctx, GisShapeType.LINE, px, py, m, base)
            }

            "SOLID" -> {
                val p = ArrayList<Pair<Double, Double>>()
                p.add(Pair(e.d(10), e.d(20))); p.add(Pair(e.d(11), e.d(21)))
                val has3 = e.has(12)
                val has4 = e.has(13)
                if (has3 && has4) {
                    val p3 = Pair(e.d(12), e.d(22)); val p4 = Pair(e.d(13), e.d(23))
                    p.add(p4); if (p4 != p3) p.add(p3)
                } else if (has3) p.add(Pair(e.d(12), e.d(22)))
                emit(ctx, GisShapeType.POLYGON, p.map { it.first }, p.map { it.second }, m, base)
            }

            "3DFACE" -> {
                val p = ArrayList<Pair<Double, Double>>()
                p.add(Pair(e.d(10), e.d(20))); p.add(Pair(e.d(11), e.d(21))); p.add(Pair(e.d(12), e.d(22)))
                if (e.has(13)) { val p4 = Pair(e.d(13), e.d(23)); if (p4 != p.last()) p.add(p4) }
                emit(ctx, GisShapeType.POLYGON, p.map { it.first }, p.map { it.second }, m, base)
            }

            "HATCH" -> {
                for ((xs, ys) in parseHatchPaths(e)) {
                    if (xs.size >= 3) emit(ctx, GisShapeType.POLYGON, xs, ys, m, base)
                }
            }

            "TEXT", "ATTRIB" -> {
                val raw = e.s(1) ?: return
                val text = decodeText(raw, ctx).trim()
                if (text.isEmpty()) return
                val aligned = (e.i(72, 0) != 0 || e.i(73, 0) != 0) && e.has(11)
                val x = if (aligned) e.d(11) else e.d(10)
                val y = if (aligned) e.d(21) else e.d(20)
                val attrs = LinkedHashMap(base)
                attrs["Nội dung"] = text
                attrs["Tên"] = text
                attrs["Chiều cao chữ"] = (e.d(40, 0.0) * m.scale).toString()
                attrs["Góc xoay"] = (e.d(50, 0.0) + m.rotationDeg).toString()
                if (e.type == "ATTRIB") e.s(2)?.let { attrs["Thẻ"] = decodeText(it, ctx) }
                emit(ctx, GisShapeType.POINT, listOf(x), listOf(y), m, attrs)
            }

            "MTEXT" -> {
                val sb = StringBuilder()
                for (c3 in e.all(3)) sb.append(decodeText(c3, ctx))
                e.s(1)?.let { sb.append(decodeText(it, ctx)) }
                val text = cleanMText(sb.toString())
                if (text.isEmpty()) return
                val rot = if (e.has(11) && e.has(21)) Math.toDegrees(atan2(e.d(21), e.d(11))) else e.d(50, 0.0)
                val attrs = LinkedHashMap(base)
                attrs["Nội dung"] = text
                attrs["Tên"] = text
                attrs["Chiều cao chữ"] = (e.d(40, 0.0) * m.scale).toString()
                attrs["Góc xoay"] = (rot + m.rotationDeg).toString()
                emit(ctx, GisShapeType.POINT, listOf(e.d(10)), listOf(e.d(20)), m, attrs)
            }

            "LEADER" -> {
                val xs = e.allD(10); val ys = e.allD(20)
                if (xs.size >= 2 && xs.size == ys.size) emit(ctx, GisShapeType.LINE, xs, ys, m, base)
            }

            "DIMENSION" -> {
                val bn = e.s(2)
                val blk = if (bn != null) ctx.blocks[bn] else null
                if (blk != null && depth < ctx.maxDepth && !stack.contains(blk.name)) {
                    stack.add(blk.name)
                    // Block của dimension nằm trong hệ tọa độ thế giới: không trừ điểm gốc block
                    for (child in blk.ents) convertEntity(child, m, layer, blk.name, ctx, stack, depth + 1)
                    stack.removeAt(stack.size - 1)
                } else {
                    val txt = e.s(1)?.let { decodeText(it, ctx).trim() }
                    if (!txt.isNullOrEmpty() && txt != "<>") {
                        val attrs = LinkedHashMap(base)
                        attrs["Nội dung"] = txt; attrs["Tên"] = txt
                        emit(ctx, GisShapeType.POINT, listOf(e.d(11)), listOf(e.d(21)), m, attrs)
                    }
                }
            }

            "INSERT" -> {
                val name = e.s(2) ?: return
                val blk = ctx.blocks[name] ?: run { ctx.skipped++; return }
                if (depth >= ctx.maxDepth || stack.contains(name)) return
                val sx = e.d(41, 1.0); val sy = e.d(42, 1.0)
                val rot = Math.toRadians(e.d(50, 0.0))
                val cols = max(1, e.i(70, 1)); val rows = max(1, e.i(71, 1))
                val colSp = e.d(44, 0.0); val rowSp = e.d(45, 0.0)
                val ix = e.d(10); val iy = e.d(20)
                val cr = cos(rot); val sr = sin(rot)
                stack.add(name)
                var count = 0
                loop@ for (r in 0 until rows) {
                    for (c in 0 until cols) {
                        if (++count > 500) break@loop
                        val dx = c * colSp; val dy = r * rowSp
                        val tx0 = ix + (dx * cr - dy * sr)
                        val ty0 = iy + (dx * sr + dy * cr)
                        val a = sx * cr; val b = sx * sr
                        val cc = -sy * sr; val dd = sy * cr
                        val tx = tx0 - (a * blk.bx + cc * blk.by)
                        val ty = ty0 - (b * blk.bx + dd * blk.by)
                        val world = m.compose(Mat(a, b, cc, dd, tx, ty))
                        for (child in blk.ents) convertEntity(child, world, layer, name, ctx, stack, depth + 1)
                    }
                }
                stack.removeAt(stack.size - 1)
                // ATTRIB (nằm trong hệ tọa độ thế giới)
                for (att in e.children) if (att.type == "ATTRIB") convertEntity(att, m, layer, name, ctx, stack, depth + 1)
            }

            else -> { /* ATTDEF, IMAGE, WIPEOUT, MLINE, ... không hỗ trợ */ }
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Geometry helpers
    // ---------------------------------------------------------------------------------------------

    private fun emitPolyline(
        ctx: Ctx, vx: List<Double>, vy: List<Double>, vb: List<Double>, closed: Boolean, m: Mat, attrs: Map<String, String>
    ) {
        val n = minOf(vx.size, vy.size)
        if (n == 0) return
        val px = ArrayList<Double>(); val py = ArrayList<Double>()
        px.add(vx[0]); py.add(vy[0])
        val segCount = if (closed) n else n - 1
        for (i in 0 until segCount) {
            val j = (i + 1) % n
            val b = if (i < vb.size) vb[i] else 0.0
            if (b != 0.0) addArc(px, py, vx[i], vy[i], vx[j], vy[j], b) else { px.add(vx[j]); py.add(vy[j]) }
        }
        if (closed && n >= 3) emit(ctx, GisShapeType.POLYGON, px, py, m, attrs)
        else if (n >= 2) emit(ctx, GisShapeType.LINE, px, py, m, attrs)
        else emit(ctx, GisShapeType.POINT, px, py, m, attrs)
    }

    /** Thêm các điểm của cung bulge từ (x0,y0) tới (x1,y1) (đã có điểm đầu), kết thúc tại điểm cuối. */
    private fun addArc(px: MutableList<Double>, py: MutableList<Double>, x0: Double, y0: Double, x1: Double, y1: Double, bulge: Double) {
        val dx = x1 - x0; val dy = y1 - y0
        val chord = hypot(dx, dy)
        if (chord < 1e-12) { px.add(x1); py.add(y1); return }
        val d = chord * (1 - bulge * bulge) / (4 * bulge)
        val cx = (x0 + x1) / 2 + (-dy / chord) * d
        val cy = (y0 + y1) / 2 + (dx / chord) * d
        val r = hypot(x0 - cx, y0 - cy)
        val a0 = atan2(y0 - cy, x0 - cx)
        val sweep = 4 * atan(bulge)
        val steps = max(2, ceil(abs(sweep) / (PI / 18)).toInt())
        for (i in 1 until steps) {
            val a = a0 + sweep * i / steps
            px.add(cx + r * cos(a)); py.add(cy + r * sin(a))
        }
        px.add(x1); py.add(y1)
    }

    private fun ellipsePoints(
        cx: Double, cy: Double, mx: Double, my: Double, ratio: Double, startParam: Double, endParam: Double, steps: Int
    ): Pair<List<Double>, List<Double>> {
        var span = endParam - startParam
        if (span <= 0) span += 2 * PI
        val nx = -my * ratio; val ny = mx * ratio
        val xs = ArrayList<Double>(); val ys = ArrayList<Double>()
        val n = max(8, (steps * span / (2 * PI)).toInt())
        for (i in 0..n) {
            val t = startParam + span * i / n
            xs.add(cx + cos(t) * mx + sin(t) * nx)
            ys.add(cy + cos(t) * my + sin(t) * ny)
        }
        return Pair(xs, ys)
    }

    /** Lấy mẫu B-spline (không hữu tỉ) bằng thuật toán de Boor. */
    private fun bsplineSample(cx: List<Double>, cy: List<Double>, knots: List<Double>, p: Int): Pair<List<Double>, List<Double>> {
        val n = cx.size
        val u0 = knots[p]; val u1 = knots[n]
        val xs = ArrayList<Double>(); val ys = ArrayList<Double>()
        if (u1 <= u0) return Pair(cx, cy)
        val samples = max(24, n * 8)
        for (s in 0..samples) {
            val u = if (s == samples) u1 else u0 + (u1 - u0) * s / samples
            var k = p
            while (k < n - 1 && u >= knots[k + 1]) k++
            val dx = DoubleArray(p + 1) { cx[k - p + it] }
            val dy = DoubleArray(p + 1) { cy[k - p + it] }
            for (r in 1..p) {
                for (j in p downTo r) {
                    val i = j + k - p
                    val den = knots[i + p + 1 - r] - knots[i]
                    val alpha = if (abs(den) < 1e-12) 0.0 else (u - knots[i]) / den
                    dx[j] = (1 - alpha) * dx[j - 1] + alpha * dx[j]
                    dy[j] = (1 - alpha) * dy[j - 1] + alpha * dy[j]
                }
            }
            xs.add(dx[p]); ys.add(dy[p])
        }
        return Pair(xs, ys)
    }

    /** Đọc các đường biên của HATCH (polyline hoặc các edge: line/arc/ellipse/spline). */
    private fun parseHatchPaths(e: Ent): List<Pair<List<Double>, List<Double>>> {
        val g = e.g
        val result = ArrayList<Pair<List<Double>, List<Double>>>()
        var i = 0
        while (i < g.size && g[i].first != 91) i++
        if (i >= g.size) return result
        val nPaths = g[i].second.trim().toIntOrNull() ?: 0
        i++
        fun dv(idx: Int) = g[idx].second.trim().toDoubleOrNull() ?: 0.0

        for (pIdx in 0 until nPaths) {
            while (i < g.size && g[i].first != 92) {
                if (g[i].first == 75 || g[i].first == 98) return result
                i++
            }
            if (i >= g.size) return result
            val flags = g[i].second.trim().toIntOrNull() ?: 0
            i++
            val xs = ArrayList<Double>(); val ys = ArrayList<Double>()

            if ((flags and 2) != 0) {
                var hasBulge = false
                var nv = 0
                while (i < g.size && (g[i].first == 72 || g[i].first == 73 || g[i].first == 93)) {
                    when (g[i].first) {
                        72 -> hasBulge = (g[i].second.trim().toIntOrNull() ?: 0) != 0
                        93 -> nv = g[i].second.trim().toIntOrNull() ?: 0
                    }
                    i++
                }
                val vx = ArrayList<Double>(); val vy = ArrayList<Double>(); val vb = ArrayList<Double>()
                for (v in 0 until nv) {
                    if (i + 1 >= g.size || g[i].first != 10) break
                    vx.add(dv(i)); i++
                    if (g[i].first == 20) { vy.add(dv(i)); i++ } else vy.add(0.0)
                    if (hasBulge && i < g.size && g[i].first == 42) { vb.add(dv(i)); i++ } else vb.add(0.0)
                }
                val n = vx.size
                if (n > 0) {
                    xs.add(vx[0]); ys.add(vy[0])
                    for (s in 0 until n) {
                        val j = (s + 1) % n
                        val b = vb[s]
                        if (b != 0.0) addArc(xs, ys, vx[s], vy[s], vx[j], vy[j], b) else { xs.add(vx[j]); ys.add(vy[j]) }
                    }
                }
            } else {
                while (i < g.size && g[i].first != 93) {
                    if (g[i].first == 75 || g[i].first == 98) return result
                    i++
                }
                if (i >= g.size) return result
                val nEdges = g[i].second.trim().toIntOrNull() ?: 0
                i++
                for (ed in 0 until nEdges) {
                    if (i >= g.size || g[i].first != 72) break
                    val type = g[i].second.trim().toIntOrNull() ?: 0
                    i++
                    val start = i
                    while (i < g.size && g[i].first != 72 && g[i].first != 97 && g[i].first != 92 && g[i].first != 75) i++
                    val sub = g.subList(start, i)
                    fun sd(code: Int, def: Double = 0.0) = sub.firstOrNull { it.first == code }?.second?.trim()?.toDoubleOrNull() ?: def
                    val ex = ArrayList<Double>(); val ey = ArrayList<Double>()
                    when (type) {
                        1 -> { ex.add(sd(10)); ey.add(sd(20)); ex.add(sd(11)); ey.add(sd(21)) }
                        2 -> {
                            val cx = sd(10); val cy = sd(20); val r = sd(40)
                            val sa = sd(50); val ea = sd(51)
                            val ccw = sd(73, 1.0).toInt() != 0
                            var span = if (ccw) ea - sa else sa - ea
                            if (span <= 0) span += 360.0
                            val steps = max(4, ceil(span / 5.0).toInt())
                            for (s in 0..steps) {
                                val a = Math.toRadians(if (ccw) sa + span * s / steps else sa - span * s / steps)
                                ex.add(cx + r * cos(a)); ey.add(cy + r * sin(a))
                            }
                        }
                        3 -> {
                            val ccw = sd(73, 1.0).toInt() != 0
                            var sa = Math.toRadians(sd(50)); var ea = Math.toRadians(sd(51, 360.0))
                            if (!ccw) { val t = sa; sa = ea; ea = t }
                            val pts = ellipsePoints(sd(10), sd(20), sd(11), sd(21), sd(40, 1.0), sa, ea, 72)
                            ex.addAll(if (ccw) pts.first else pts.first.reversed())
                            ey.addAll(if (ccw) pts.second else pts.second.reversed())
                        }
                        4 -> {
                            val degree = sd(94, 3.0).toInt()
                            val knots = sub.filter { it.first == 40 }.mapNotNull { it.second.trim().toDoubleOrNull() }
                            val cxs = ArrayList<Double>(); val cys = ArrayList<Double>()
                            for ((c, v) in sub) {
                                val d = v.trim().toDoubleOrNull() ?: continue
                                if (c == 10) { cxs.add(d); cys.add(0.0) } else if (c == 20 && cys.isNotEmpty()) cys[cys.size - 1] = d
                            }
                            if (cxs.size >= 2 && degree >= 1 && knots.size == cxs.size + degree + 1) {
                                val s = bsplineSample(cxs, cys, knots, degree); ex.addAll(s.first); ey.addAll(s.second)
                            } else { ex.addAll(cxs); ey.addAll(cys) }
                        }
                    }
                    for (k in ex.indices) {
                        if (xs.isNotEmpty() && k == 0 && abs(xs.last() - ex[k]) < 1e-9 && abs(ys.last() - ey[k]) < 1e-9) continue
                        xs.add(ex[k]); ys.add(ey[k])
                    }
                }
            }
            if (xs.size >= 3) result.add(Pair(xs, ys))
        }
        return result
    }

    // ---------------------------------------------------------------------------------------------

    private fun createFeature(
        id: String,
        layerId: Long,
        type: GisShapeType,
        pts: List<GpsPoint>,
        attrs: Map<String, String>
    ): GisFeature {
        val validPts = pts.filter { it.latitude in -90.0..90.0 && it.longitude in -180.0..180.0 && (it.latitude != 0.0 || it.longitude != 0.0) }
        val minLat = if (validPts.isNotEmpty()) validPts.minOf { it.latitude } else 0.0
        val maxLat = if (validPts.isNotEmpty()) validPts.maxOf { it.latitude } else 0.0
        val minLon = if (validPts.isNotEmpty()) validPts.minOf { it.longitude } else 0.0
        val maxLon = if (validPts.isNotEmpty()) validPts.maxOf { it.longitude } else 0.0

        val cleanAttrs = attrs.filter { (k, v) ->
            val kt = k.trim()
            val vt = v.trim()
            kt.isNotEmpty() && vt.isNotEmpty() && !vt.equals("null", ignoreCase = true) && !vt.equals("<null>", ignoreCase = true)
        }

        return GisFeature(
            id = id,
            layerId = layerId,
            shapeType = type,
            points = validPts,
            attributes = cleanAttrs,
            minLat = minLat,
            maxLat = maxLat,
            minLon = minLon,
            maxLon = maxLon,
            centroidLat = (minLat + maxLat) / 2.0,
            centroidLon = (minLon + maxLon) / 2.0
        )
    }
}