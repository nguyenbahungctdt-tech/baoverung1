package com.baoverung.app.gis

import android.content.Context
import android.util.Log
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.text.Normalizer
import kotlin.math.*

data class CoordinateSystem(
    val id: String,
    val name: String,
    val projection: String,
    val centralMeridian: Double = 105.0,
    val zoneDegrees: Int = 6
)

data class DatumShift(
    val dx: Double, val dy: Double, val dz: Double,
    val rx: Double = 0.0, val ry: Double = 0.0, val rz: Double = 0.0,
    val ds: Double = 0.0, val is7Param: Boolean = false
)

data class Vn2000Metadata(
    val centralMeridian: Double,
    val zoneDegrees: Int,
    val datumShift: DatumShift? = null
)

object CoordinateSystemConverter {
    
    private val DEFAULT_SHIFT = DatumShift(
        dx = -191.90441429, dy = -39.30318279, dz = -111.45032835,
        rx = -0.00928836 * (PI / (180 * 3600)), ry = 0.01975479 * (PI / (180 * 3600)), rz = -0.00427372 * (PI / (180 * 3600)),
        ds = 0.252906278 * 1e-6, is7Param = true
    )

    const val A_WGS84 = 6378137.0
    const val F_WGS84 = 1.0 / 298.257223563

    fun String.toNonAccent(): String {
        val temp = Normalizer.normalize(this, Normalizer.Form.NFD)
        return "\\p{InCombiningDiacriticalMarks}+".toRegex().replace(temp, "")
            .replace("đ", "d").replace("Đ", "D")
            .replace("[^\\p{ASCII}]".toRegex(), "")
    }

    val SYSTEMS = mutableListOf<CoordinateSystem>()

    private fun readAssetContent(context: Context, assetName: String): String? {
        return try {
            val inputStream = context.assets.open(assetName)
            val buffered = java.io.BufferedInputStream(inputStream)
            buffered.mark(4)
            val header = ByteArray(2)
            val read = buffered.read(header)
            buffered.reset()

            if (read == 2 && header[0] == 'P'.code.toByte() && header[1] == 'K'.code.toByte()) {
                java.util.zip.ZipInputStream(buffered).use { zip ->
                    val entry = zip.nextEntry
                    if (entry != null) {
                        zip.bufferedReader().use { it.readText() }
                    } else null
                }
            } else {
                buffered.bufferedReader().use { it.readText() }
            }
        } catch (e: Exception) {
            null
        }
    }

    fun initialize(context: Context) {
        if (SYSTEMS.isNotEmpty()) return
        try {
            val rawSystems = mutableListOf<CoordinateSystem>()

            // 1. Hệ tọa độ Quốc tế WGS-84 chuẩn
            rawSystems.add(
                CoordinateSystem(
                    id = "WGS84",
                    name = "WGS-84 Quốc tế (Độ thập phân - Decimal)",
                    projection = "WGS84",
                    centralMeridian = 0.0,
                    zoneDegrees = 0
                )
            )
            rawSystems.add(
                CoordinateSystem(
                    id = "WGS84_DMS",
                    name = "WGS-84 Quốc tế (Độ Phút Giây - DMS)",
                    projection = "WGS84",
                    centralMeridian = 0.0,
                    zoneDegrees = 0
                )
            )
            rawSystems.add(
                CoordinateSystem(
                    id = "EPSG:32648",
                    name = "WGS-84 / UTM Zone 48N (KTT 105°E)",
                    projection = "UTM",
                    centralMeridian = 105.0,
                    zoneDegrees = 6
                )
            )
            rawSystems.add(
                CoordinateSystem(
                    id = "EPSG:32649",
                    name = "WGS-84 / UTM Zone 49N (KTT 111°E)",
                    projection = "UTM",
                    centralMeridian = 111.0,
                    zoneDegrees = 6
                )
            )

            // 2. Hệ tọa độ VN-2000 Múi 6° Toàn quốc / Khu vực
            rawSystems.add(
                CoordinateSystem(
                    id = "-1001",
                    name = "VN-2000 / UTM Zone 48N (Tây & Bắc Bộ - KTT 105°)",
                    projection = "VN2000",
                    centralMeridian = 105.0,
                    zoneDegrees = 6
                )
            )
            rawSystems.add(
                CoordinateSystem(
                    id = "-1002",
                    name = "VN-2000 / UTM Zone 49N (Đông & Nam Bộ - KTT 111°)",
                    projection = "VN2000",
                    centralMeridian = 111.0,
                    zoneDegrees = 6
                )
            )
            rawSystems.add(
                CoordinateSystem(
                    id = "-1003",
                    name = "VN-2000 / UTM Zone 50N (Biển Đông - KTT 117°)",
                    projection = "VN2000",
                    centralMeridian = 117.0,
                    zoneDegrees = 6
                )
            )

            // 3. Nạp các hệ tọa độ VN-2000 từ coordinate_systems.json (Chỉ giữ VN-2000 & HN-72 của Việt Nam, loại bỏ 6500+ hệ ngoại quốc trùng lặp)
            val jsonString = context.assets.open("coordinate_systems.json").bufferedReader().use { it.readText() }
            val moshi = Moshi.Builder().add(KotlinJsonAdapterFactory()).build()
            val listType = Types.newParameterizedType(List::class.java, CoordinateSystem::class.java)
            val parsedList = moshi.adapter<List<CoordinateSystem>>(listType).fromJson(jsonString)
            if (parsedList != null) {
                parsedList.forEach { sys ->
                    val isVietnamSys = sys.id.startsWith("-10") ||
                        sys.name.contains("VN-2000", ignoreCase = true) ||
                        sys.name.contains("VN2000", ignoreCase = true)
                    if (isVietnamSys) {
                        rawSystems.add(sys)
                    }
                }
            }

            // 4. Nạp bổ sung từ bvr_vn2000_crs.json (nếu có tỉnh mới/KTT mới)
            loadExtraProjectionsInto(context, "bvr_vn2000_crs.json", "VN2000", rawSystems)

            // 5. Chuẩn hóa tên & Khử trùng lặp tuyệt đối theo (Loại chiếu + Tên chuẩn hóa + KTT + Múi chiếu)
            val seenKeys = mutableSetOf<String>()
            val cleanList = mutableListOf<CoordinateSystem>()

            for (sys in rawSystems) {
                if (sys.projection == "WGS84" || sys.centralMeridian == 0.0) {
                    val wgsKey = if (sys.id == "WGS84_DMS") "WGS84_DMS" else "WGS84_DEC"
                    if (seenKeys.add(wgsKey)) {
                        cleanList.add(sys)
                    }
                    continue
                }

                // Chuẩn hóa tên tỉnh để nhận diện trùng lặp (ví dụ "Hòa Bình" vs "Hoà Bình", "Thành phố Hà Nội (2025)" vs "Hà Nội")
                val normalizedProv = normalizeProvinceKey(sys.name)
                val dedupKey = "${sys.projection}_${normalizedProv}_${sys.centralMeridian}_${sys.zoneDegrees}"
                if (seenKeys.add(dedupKey)) {
                    val cleanDisplayName = formatCleanSystemName(sys)
                    cleanList.add(sys.copy(name = cleanDisplayName))
                }
            }

            // 6. Sắp xếp khoa học:
            // - VN-2000 Múi 6° chuẩn (-1001, -1002, -1003) lên đầu nhóm 6°
            // - VN-2000 Múi 3° sắp xếp A-Z theo tên Tỉnh/TP
            // - WGS-84 & UTM Quốc tế
            val vn2000Zone3 = cleanList.filter { it.projection == "VN2000" && it.zoneDegrees == 3 }
                .sortedBy { normalizeProvinceKey(it.name) }
            val vn2000Zone6 = cleanList.filter { it.projection == "VN2000" && it.zoneDegrees == 6 }
            val international = cleanList.filter { it.projection != "VN2000" }

            SYSTEMS.clear()
            // Đặt -1001 ở vị trí đầu tiên để tương thích ngược với code cũ dùng SYSTEMS[0], tiếp theo là Lâm Đồng / Múi 3° và Quốc tế
            SYSTEMS.addAll(vn2000Zone6)
            SYSTEMS.addAll(vn2000Zone3)
            SYSTEMS.addAll(international)
            Log.d("CoordConv", "Final scientific deduplicated systems count: ${SYSTEMS.size}")

        } catch (e: Exception) {
            Log.e("CoordConv", "Error loading coordinate systems: ${e.message}", e)
            if (SYSTEMS.isEmpty()) {
                SYSTEMS.add(CoordinateSystem("WGS84", "WGS-84 Quốc tế (Kinh độ / Vĩ độ)", "WGS84", 0.0, 0))
            }
        }
    }

    private fun normalizeProvinceKey(rawName: String): String {
        val stripped = rawName
            .replace("VN-2000 /", "", ignoreCase = true)
            .replace("VN-2000", "", ignoreCase = true)
            .replace("VN2000", "", ignoreCase = true)
            .replace("Thành phố", "", ignoreCase = true)
            .replace("Tỉnh", "", ignoreCase = true)
            .replace(Regex("\\(2025\\)"), "")
            .replace(Regex("\\(.*?\\)"), "")
            .trim()
        return stripped.toNonAccent().lowercase().replace(Regex("[^a-z0-9]"), "")
    }

    private fun formatCleanSystemName(sys: CoordinateSystem): String {
        if (sys.projection != "VN2000") return sys.name
        if (sys.zoneDegrees == 6 && sys.name.contains("UTM Zone", ignoreCase = true)) {
            return sys.name
        }
        val cleanProv = sys.name
            .replace("VN-2000 /", "", ignoreCase = true)
            .replace("VN-2000", "", ignoreCase = true)
            .replace("Thành phố ", "TP. ", ignoreCase = true)
            .replace("Hoà ", "Hòa ")
            .replace("Thanh Hoá", "Thanh Hóa")
            .replace("Khánh Hoà", "Khánh Hòa")
            .trim()
        return "VN-2000 / $cleanProv"
    }

    private fun loadExtraProjectionsInto(
        context: Context,
        crsAsset: String,
        defaultProjType: String,
        targetList: MutableList<CoordinateSystem>
    ) {
        try {
            val content = readAssetContent(context, crsAsset) ?: return
            val trimmed = content.trim()
            val array = if (trimmed.startsWith("{")) {
                org.json.JSONObject(trimmed).optJSONArray("value") ?: return
            } else {
                org.json.JSONArray(trimmed)
            }
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                val epsg = obj.optInt("epsg", 0)
                val name = obj.optString("name", "")
                val proj4 = obj.optString("proj4", "")
                val sysId = if (epsg < 0) epsg.toString() else if (epsg > 0) "EPSG:$epsg" else "SYS_$i"

                if (name.isNotBlank()) {
                    var cm = 107.75
                    var zone = 3
                    val lon0Match = "lon_0=([0-9.]+)".toRegex().find(proj4)
                    if (lon0Match != null) {
                        cm = lon0Match.groupValues[1].toDoubleOrNull() ?: 107.75
                    } else if (proj4.contains("zone=48")) {
                        cm = 105.0
                        zone = 6
                    } else if (proj4.contains("zone=49")) {
                        cm = 111.0
                        zone = 6
                    } else if (proj4.contains("zone=50")) {
                        cm = 117.0
                        zone = 6
                    }
                    if (proj4.contains("k=0.9996") || proj4.contains("zone=")) {
                        zone = 6
                    }
                    targetList.add(
                        CoordinateSystem(
                            id = sysId,
                            name = name,
                            projection = if (name.contains("VN-2000", ignoreCase = true)) "VN2000" else defaultProjType,
                            centralMeridian = cm,
                            zoneDegrees = zone
                        )
                    )
                }
            }
        } catch (e: Exception) {
            Log.w("CoordConv", "Could not load $crsAsset: ${e.message}")
        }
    }

    fun generateProj4Json(cm: Double, zone: Int, description: String = ""): String {
        val obj = org.json.JSONObject()
        val epsg = if (zone == 3) {
            when (cm) {
                102.0 -> 4756; 103.0 -> 4756; 104.0 -> 4756; 105.0 -> 4756
                105.5 -> 4756; 106.0 -> 4756; 106.5 -> 4756; 107.0 -> 4756
                107.75 -> 4756; 108.0 -> 4756; 108.5 -> 4756; 109.0 -> 4756
                else -> 4756
            }
        } else 4756
        
        obj.put("EPSG", epsg)
        obj.put("PROJ4", "+proj=tmerc +lat_0=0 +lon_0=$cm +k=0.999${if(zone==3) "9" else "6"} +x_0=500000 +y_0=0 +ellps=WGS84 +towgs84=-191.90441429,-39.30318279,-111.45032835,-0.00928836,0.01975479,-0.00427372,0.252906278 +units=m +no_defs")
        obj.put("DESC", description.ifEmpty { "VN-2000 / UTM zone ${if(zone==3) "3" else "6"} degree" })
        return obj.toString(2)
    }

    fun extractVn2000Metadata(coordSys: String): Vn2000Metadata? {
        try {
            val upper = coordSys.uppercase().replace("\\s+".toRegex(), " ")
            if (!upper.contains("PROJECTION 8")) return null
            
            // Loại bỏ phần BOUNDS nếu có để tránh ảnh hưởng chỉ số token
            val boundsIdx = upper.indexOf("BOUNDS")
            val clean = if (boundsIdx != -1) upper.substring(0, boundsIdx) else upper
            val parts = clean.split(",").map { it.trim().removeSurrounding("\"").removeSurrounding("'") }
            val p8Idx = parts.indexOfFirst { it.contains("PROJECTION 8") }
            if (p8Idx == -1) return null

            var cur = p8Idx + 1
            if (cur >= parts.size) return null
            val datumCode = parts[cur++].toIntOrNull() ?: 0
            var shift: DatumShift? = null
            
            if (datumCode == 999) {
                // MapInfo 3-tham số: 999, ellipsoid, dx, dy, dz, unit, cm, lat0, k0, x0, y0
                cur++ // bỏ qua ellipsoid (e.g. 28)
                val dx = parts.getOrNull(cur++)?.toDoubleOrNull()
                val dy = parts.getOrNull(cur++)?.toDoubleOrNull()
                val dz = parts.getOrNull(cur++)?.toDoubleOrNull()
                cur++ // bỏ qua unit (7 hoặc "m")
                if (dx != null && dy != null && dz != null) {
                    if (abs(dx - DEFAULT_SHIFT.dx) < 1.0 && abs(dy - DEFAULT_SHIFT.dy) < 1.0 && abs(dz - DEFAULT_SHIFT.dz) < 1.0) {
                        shift = DEFAULT_SHIFT
                    } else {
                        shift = DatumShift(dx, dy, dz, is7Param = false)
                    }
                }
            } else if (datumCode >= 1000) {
                // MapInfo 7-tham số: 9999, ellipsoid, dx, dy, dz, rx, ry, rz, s, rot_center, unit, cm, lat0, k0, x0, y0
                cur++ // bỏ qua ellipsoid (e.g. 28)
                val dx = parts.getOrNull(cur++)?.toDoubleOrNull() ?: DEFAULT_SHIFT.dx
                val dy = parts.getOrNull(cur++)?.toDoubleOrNull() ?: DEFAULT_SHIFT.dy
                val dz = parts.getOrNull(cur++)?.toDoubleOrNull() ?: DEFAULT_SHIFT.dz
                val rxSec = parts.getOrNull(cur++)?.toDoubleOrNull() ?: 0.0
                val rySec = parts.getOrNull(cur++)?.toDoubleOrNull() ?: 0.0
                val rzSec = parts.getOrNull(cur++)?.toDoubleOrNull() ?: 0.0
                val sPpm = parts.getOrNull(cur++)?.toDoubleOrNull() ?: 0.0
                cur++ // bỏ qua rot_center (thường là 0)
                cur++ // bỏ qua unit (thường là 7 hoặc "m")
                
                // File TAB MapInfo VN thường để các góc xoay và tỷ lệ là 0; khi đó bắt buộc dùng DEFAULT_SHIFT chuẩn BTNMT
                if (abs(rxSec) < 1e-6 && abs(rySec) < 1e-6 && abs(rzSec) < 1e-6 && abs(sPpm) < 1e-6) {
                    shift = DEFAULT_SHIFT
                } else {
                    shift = DatumShift(
                        dx, dy, dz,
                        rxSec * (PI / (180 * 3600)),
                        rySec * (PI / (180 * 3600)),
                        rzSec * (PI / (180 * 3600)),
                        sPpm * 1e-6,
                        is7Param = true
                    )
                }
            } else {
                cur++ // bỏ qua unit (thường là 7 hoặc "m")
                shift = DEFAULT_SHIFT
            }
            
            if (cur < parts.size) {
                val cm = parts[cur].toDoubleOrNull() ?: 107.75
                val lat0 = parts.getOrNull(cur + 1)?.toDoubleOrNull() ?: 0.0
                val k0 = parts.getOrNull(cur + 2)?.toDoubleOrNull() ?: 0.9999
                val zd = if (k0 < 0.9997) 6 else 3
                return Vn2000Metadata(cm, zd, shift ?: DEFAULT_SHIFT)
            }
        } catch (e: Exception) {
            Log.e("CoordConv", "Failed to extract metadata from: $coordSys", e)
        }
        return null
    }

    fun extractBoundsFromCoordSys(coordSys: String): RectD? {
        try {
            // Robust pattern handling scientific notation and varying whitespace
            val pattern = "BOUNDS\\s*\\(\\s*([0-9.E+-]+)\\s*,\\s*([0-9.E+-]+)\\s*\\)\\s*\\(\\s*([0-9.E+-]+)\\s*,\\s*([0-9.E+-]+)\\s*\\)".toRegex(RegexOption.IGNORE_CASE)
            pattern.find(coordSys)?.let { 
                val x1 = it.groupValues[1].toDouble()
                val y1 = it.groupValues[2].toDouble()
                val x2 = it.groupValues[3].toDouble()
                val y2 = it.groupValues[4].toDouble()
                return RectD(min(x1, x2), min(y1, y2), max(x1, x2), max(y1, y2))
            }
        } catch (e: Exception) {
            Log.w("CoordConv", "Failed to parse Bounds from string: ${e.message}")
        }
        return null
    }

    data class RectD(val xMin: Double, val yMin: Double, val xMax: Double, val yMax: Double)

    fun vn2000ToWgs84(eX: Double, nY: Double, cm: Double, zd: Int, shift: DatumShift? = null): Pair<Double, Double> {
        val (lLat, lLon) = inverseTransverseMercator(eX, nY, cm, if (zd == 6) 0.9996 else 0.9999, A_WGS84, F_WGS84)
        return applyDatumShift(lLat, lLon, false, shift ?: DEFAULT_SHIFT)
    }

    fun wgs84ToVn2000(lat: Double, lon: Double, cm: Double, zd: Int): Pair<Double, Double> {
        val (lLat, lLon) = applyDatumShift(lat, lon, true, DEFAULT_SHIFT)
        return transverseMercator(lLat, lLon, cm, if (zd == 6) 0.9996 else 0.9999, A_WGS84, F_WGS84)
    }

    fun toWgs84(x: Double, y: Double, system: CoordinateSystem): Pair<Double, Double> {
        return when (system.projection) {
            "WGS84" -> Pair(y, x)
            "VN2000" -> vn2000ToWgs84(x, y, system.centralMeridian, system.zoneDegrees)
            else -> Pair(0.0, 0.0)
        }
    }

    fun fromWgs84(lat: Double, lon: Double, system: CoordinateSystem): Pair<Double, Double> {
        return when (system.projection) {
            "WGS84" -> Pair(lon, lat)
            "VN2000" -> wgs84ToVn2000(lat, lon, system.centralMeridian, system.zoneDegrees)
            else -> Pair(0.0, 0.0)
        }
    }

    fun getActiveSystem(prefs: com.baoverung.app.data.local.UserPreferencesManager): CoordinateSystem {
        return getActiveSystem(prefs.activeCoordinateSystem, prefs.vn2000CentralMeridian, prefs.vn2000ZoneDegrees, prefs.vn2000ProvinceName)
    }

    fun getActiveSystem(sysId: String, cm: Double = 105.0, zd: Int = 6, prov: String = "UTM Zone 48N"): CoordinateSystem {
        val cleanId = sysId.ifBlank { "-1001" }
        val found = SYSTEMS.find { it.id == cleanId || it.id == sysId || it.name.contains(cleanId, ignoreCase = true) }
        if (found != null) return found

        val defaultUtm48 = SYSTEMS.find { it.id == "-1001" || it.name.contains("Zone 48N", ignoreCase = true) }
        if (defaultUtm48 != null) return defaultUtm48

        if (cleanId == "WGS84" || cleanId == "EPSG:4326") {
            return CoordinateSystem("WGS84", "WGS 84", "WGS84")
        }

        val cmStr = cm.toString().replace(".", "°") + "'"
        return CoordinateSystem(
            id = cleanId,
            name = if (cleanId.startsWith("VN2000")) "VN2000 Múi $zd° - $cmStr ($prov)" else "VN-2000 / UTM Zone 48N",
            projection = if (cleanId.startsWith("VN2000")) "VN2000" else "WGS84",
            centralMeridian = cm,
            zoneDegrees = zd
        )
    }

    fun formatDegreeToDm(degree: Double): String {
        val d = degree.toInt(); val m = ((abs(degree) - abs(d)) * 60)
        val mI = m.toInt(); val s = ((m - mI) * 60).roundToInt()
        return if (s == 0) "${d}°${String.format(java.util.Locale.US, "%02d", mI)}'" 
               else "${d}°${String.format(java.util.Locale.US, "%02d", mI)}'${String.format(java.util.Locale.US, "%02d", s)}\""
    }

    fun formatDecimalToDms(decimal: Double): String {
        val absV = abs(decimal); val d = absV.toInt(); val m = ((absV - d) * 60).toInt()
        val s = ((absV - d - m / 60.0) * 3600).let { if (it < 0) 0.0 else it }
        return "${if (decimal < 0) "-" else ""}${d}°${String.format(java.util.Locale.US, "%02d", m)}'${String.format(java.util.Locale.US, "%02d", s.toInt())}\""
    }

    fun formatCoordinateDisplay(x: Double, y: Double, sys: CoordinateSystem, prov: String = ""): String {
        return when (sys.projection) {
            "WGS84" -> {
                val coords = if (sys.id == "WGS84_DMS") "Lat: ${formatDecimalToDms(y)}, Lon: ${formatDecimalToDms(x)}"
                             else "Lat: ${String.format("%.6f", y)}, Lon: ${String.format("%.6f", x)}"
                "$coords (${sys.name})"
            }
            else -> {
                "x: ${String.format("%.2f", x)}, y: ${String.format("%.2f", y)}, ${sys.name}"
            }
        }
    }

    private fun applyDatumShift(lat: Double, lon: Double, inverse: Boolean, shift: DatumShift): Pair<Double, Double> {
        val sign = if (inverse) -1.0 else 1.0
        val phi = Math.toRadians(lat); val lam = Math.toRadians(lon); val b = A_WGS84 * (1.0 - F_WGS84)
        val e2 = (A_WGS84 * A_WGS84 - b * b) / (A_WGS84 * A_WGS84)
        val n = A_WGS84 / sqrt(1.0 - e2 * sin(phi) * sin(phi))
        val x = n * cos(phi) * cos(lam); val y = n * cos(phi) * sin(lam); val z = n * (1.0 - e2) * sin(phi)
        val dx = sign * shift.dx; val dy = sign * shift.dy; val dz = sign * shift.dz; val s = 1.0 + sign * shift.ds
        val nx: Double; val ny: Double; val nz: Double
        if (shift.is7Param) {
            val rx = sign * shift.rx; val ry = sign * shift.ry; val rz = sign * shift.rz
            nx = dx + s * (x - rz * y + ry * z); ny = dy + s * (rz * x + y - rx * z); nz = dz + s * (-ry * x + rx * y + z)
        } else { nx = x + dx; ny = y + dy; nz = z + dz }
        val nlam = atan2(ny, nx); val p = sqrt(nx * nx + ny * ny); var nphi = atan2(nz, p * (1.0 - e2))
        repeat(10) { val nn = A_WGS84 / sqrt(1.0 - e2 * sin(nphi) * sin(nphi)); nphi = atan2(nz + e2 * nn * sin(nphi), p) }
        return Pair(Math.toDegrees(nphi), Math.toDegrees(nlam))
    }

    private fun transverseMercator(lat: Double, lon: Double, cm: Double, k0: Double, a: Double, f: Double): Pair<Double, Double> {
        val e2 = 2 * f - f * f; val ep2 = e2 / (1 - e2); val phi = Math.toRadians(lat); val lam = Math.toRadians(lon); val lam0 = Math.toRadians(cm)
        val n = a / sqrt(1.0 - e2 * sin(phi) * sin(phi)); val t = tan(phi) * tan(phi); val c = ep2 * cos(phi) * cos(phi); val aa = (lam - lam0) * cos(phi)
        val m = a * ((1.0 - e2 / 4.0 - 3.0 * e2 * e2 / 64.0 - 5.0 * e2 * e2 * e2 / 256.0) * phi - (3.0 * e2 / 8.0 + 3.0 * e2 * e2 / 32.0 + 45.0 * e2 * e2 * e2 / 1024.0) * sin(2.0 * phi) + (15.0 * e2 * e2 / 256.0 + 45.0 * e2 * e2 * e2 / 1024.0) * sin(4.0 * phi) - (35.0 * e2 * e2 / 3072.0) * sin(6.0 * phi))
        val x = 500000.0 + k0 * n * (aa + (1.0 - t + c) * aa * aa * aa / 6.0 + (5.0 - 18.0 * t + t * t + 72.0 * c - 58.0 * ep2) * aa * aa * aa * aa * aa / 120.0)
        val y = k0 * (m + n * tan(phi) * (aa * aa / 2.0 + (5.0 - t + 9.0 * c + 4.0 * c * c) * aa * aa * aa * aa / 24.0 + (61.0 - 58.0 * t + t * t + 600.0 * c - 330.0 * ep2) * aa * aa * aa * aa * aa * aa / 720.0))
        return Pair(x, y)
    }

    private fun inverseTransverseMercator(x: Double, y: Double, cm: Double, k0: Double, a: Double, f: Double): Pair<Double, Double> {
        val e2 = 2 * f - f * f; val ep2 = e2 / (1 - e2); val lam0 = Math.toRadians(cm); val xx = x - 500000.0; val m = y / k0
        val mu = m / (a * (1.0 - e2 / 4.0 - 3.0 * e2 * e2 / 64.0 - 5.0 * e2 * e2 * e2 / 256.0)); val e1 = (1.0 - sqrt(1.0 - e2)) / (1.0 + sqrt(1.0 - e2))
        val p1 = mu + (3.0 * e1 / 2.0 - 27.0 * e1 * e1 * e1 / 32.0) * sin(2.0 * mu) + (21.0 * e1 * e1 / 16.0 - 55.0 * e1 * e1 * e1 * e1 / 32.0) * sin(4.0 * mu) + (151.0 * e1 * e1 * e1 / 96.0) * sin(6.0 * mu) + (1097.0 * e1 * e1 * e1 * e1 / 512.0) * sin(8.0 * mu)
        val n1 = a / sqrt(1.0 - e2 * sin(p1) * sin(p1)); val t1 = tan(p1) * tan(p1); val c1 = ep2 * cos(p1) * cos(p1); val r1 = a * (1.0 - e2) / (1.0 - e2 * sin(p1) * sin(p1)).pow(1.5); val d = xx / (n1 * k0)
        val lat = p1 - (n1 * tan(p1) / r1) * (d * d / 2.0 - (5.0 + 3.0 * t1 + 10.0 * c1 - 4.0 * c1 * c1 - 9.0 * ep2) * d * d * d * d / 24.0 + (61.0 + 90.0 * t1 + 298.0 * c1 + 45.0 * t1 * t1 - 252.0 * ep2 - 3.0 * c1 * c1) * d * d * d * d * d * d / 720.0)
        val lon = lam0 + (d - (1.0 + 2.0 * t1 + c1) * d * d * d / 6.0 + (5.0 - 2.0 * c1 + 28.0 * t1 - 3.0 * c1 * c1 + 8.0 * ep2 + 24.0 * t1 * t1) * d * d * d * d * d / 120.0) / cos(p1)
        return Pair(Math.toDegrees(lat), Math.toDegrees(lon))
    }
}
