package com.baoverung.app.repository

import android.content.Context
import android.util.Log
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import org.json.JSONObject
import java.io.BufferedInputStream
import java.util.zip.ZipInputStream

data class ForestTypeInfo(
    val id: String = "",
    val code: String = "",
    val vn: String = "",
    val en: String? = null,
    val hex: String = "#00D000"
)

data class LandTypeInfo(
    val id: String = "",
    val code: String = "",
    val vn: String = "",
    val hex: String = "#FFFF64"
)

object ForestClassificationRepository {
    private const val TAG = "ForestClassRepo"

    val THREE_FOREST_CATEGORIES = listOf(
        "Rừng đặc dụng",
        "Rừng phòng hộ",
        "Rừng sản xuất"
    )

    val SPECIES_PROTECTION_GROUPS = listOf(
        "Nhóm IA (Thực vật nguy cấp, nghiêm cấm khai thác - NĐ 85/2025)",
        "Nhóm IIA (Thực vật nguy cấp, hạn chế khai thác - NĐ 85/2025)",
        "Nhóm IB (Động vật nguy cấp, nghiêm cấm săn bắt - NĐ 85/2025)",
        "Nhóm IIB (Động vật nguy cấp, hạn chế săn bắt - NĐ 85/2025)",
        "Sách đỏ Việt Nam / Danh lục IUCN",
        "Thông thường / Khác"
    )

    val VIOLATION_TYPES_FORESTRY = listOf(
        "Phá rừng trái pháp luật (NĐ 146/2026/NĐ-CP)",
        "Khai thác gỗ trái phép (NĐ 146/2026/NĐ-CP)",
        "Lấn, chiếm đất rừng trái phép (NĐ 146/2026/NĐ-CP)",
        "Vi phạm quy định phòng cháy chữa cháy rừng (PCCR)",
        "Săn, bẫy, bắt, nuôi nhốt động vật rừng trái phép (NĐ 85/2025)",
        "Vận chuyển, cất giữ, mua bán lâm sản trái phép",
        "Vi phạm khác về quản lý bảo vệ rừng"
    )

    val FIRE_RISK_LEVELS = listOf(
        "Cấp I (Khả năng cháy rừng thấp)",
        "Cấp II (Khả năng cháy rừng trung bình)",
        "Cấp III (Khả năng cháy rừng cao)",
        "Cấp IV (Khả năng cháy rừng rất cao - Nguy hiểm)",
        "Cấp V (Khả năng cháy rừng cực kỳ nguy hiểm)"
    )

    private val forestTypes = mutableListOf<ForestTypeInfo>()
    private val landTypes = mutableListOf<LandTypeInfo>()
    private val forestMap = mutableMapOf<String, ForestTypeInfo>()
    private val landMap = mutableMapOf<String, LandTypeInfo>()

    @Volatile
    private var isInitialized = false

    private fun removeAccents(str: String): String {
        val nfdNormalizedString = java.text.Normalizer.normalize(str, java.text.Normalizer.Form.NFD)
        val pattern = java.util.regex.Pattern.compile("\\p{InCombiningDiacriticalMarks}+")
        return pattern.matcher(nfdNormalizedString).replaceAll("").replace('đ', 'd').replace('Đ', 'D')
    }

    fun initialize(context: Context) {
        if (isInitialized) return
        synchronized(this) {
            if (isInitialized) return
            try {
                loadForestTypes(context)
                loadLandTypes(context)
                isInitialized = true
                Log.d(TAG, "Successfully initialized Forest (${forestTypes.size}) and Land (${landTypes.size}) classifications")
            } catch (e: Exception) {
                Log.e(TAG, "Error initializing forest classification repository: ${e.message}", e)
            }
        }
    }

    private fun readAssetContent(context: Context, assetName: String): String {
        val inputStream = context.assets.open(assetName)
        val buffered = BufferedInputStream(inputStream)
        buffered.mark(4)
        val header = ByteArray(2)
        val read = buffered.read(header)
        buffered.reset()

        return if (read == 2 && header[0] == 'P'.code.toByte() && header[1] == 'K'.code.toByte()) {
            ZipInputStream(buffered).use { zip ->
                val entry = zip.nextEntry
                if (entry != null) {
                    zip.bufferedReader().use { it.readText() }
                } else ""
            }
        } else {
            buffered.bufferedReader().use { it.readText() }
        }
    }

    private fun normalizeColorHex(hex: String): String {
        return when (hex.trim().uppercase()) {
            "\$DT1" -> "#E6DC96"
            "\$DT2" -> "#C8F064"
            "\$DKH" -> "#DCDCDC"
            else -> if (hex.startsWith("#")) hex else "#$hex"
        }
    }

    private fun loadForestTypes(context: Context) {
        try {
            val jsonString = readAssetContent(context, "bvr_forest_types.json")
            if (jsonString.isNotBlank()) {
                val moshi = Moshi.Builder().add(KotlinJsonAdapterFactory()).build()
                val listType = Types.newParameterizedType(List::class.java, ForestTypeInfo::class.java)
                val trimmed = jsonString.trim()
                val arrayJson = if (trimmed.startsWith("{")) {
                    JSONObject(trimmed).optJSONArray("value")?.toString() ?: trimmed
                } else {
                    trimmed
                }
                val list = moshi.adapter<List<ForestTypeInfo>>(listType).fromJson(arrayJson)
                if (list != null) {
                    forestTypes.clear()
                    forestMap.clear()
                    list.forEach { rawItem ->
                        val item = rawItem.copy(hex = normalizeColorHex(rawItem.hex))
                        forestTypes.add(item)
                        if (item.code.isNotBlank()) {
                            forestMap[item.code.uppercase()] = item
                        }
                        if (item.id.isNotBlank()) {
                            forestMap[item.id] = item
                            forestMap[item.id.padStart(2, '0')] = item
                        }
                        if (item.vn.isNotBlank()) {
                            val nonAccent = removeAccents(item.vn).uppercase()
                            forestMap[nonAccent] = item
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error loading bvr_forest_types.json: ${e.message}", e)
        }
    }

    private fun loadLandTypes(context: Context) {
        try {
            val jsonString = readAssetContent(context, "bvr_land_types.json")
            if (jsonString.isNotBlank()) {
                val moshi = Moshi.Builder().add(KotlinJsonAdapterFactory()).build()
                val listType = Types.newParameterizedType(List::class.java, LandTypeInfo::class.java)
                val trimmed = jsonString.trim()
                val arrayJson = if (trimmed.startsWith("{")) {
                    JSONObject(trimmed).optJSONArray("value")?.toString() ?: trimmed
                } else {
                    trimmed
                }
                val list = moshi.adapter<List<LandTypeInfo>>(listType).fromJson(arrayJson)
                if (list != null) {
                    landTypes.clear()
                    landMap.clear()
                    list.forEach { rawItem ->
                        val item = rawItem.copy(hex = normalizeColorHex(rawItem.hex))
                        landTypes.add(item)
                        if (item.code.isNotBlank()) {
                            landMap[item.code.uppercase()] = item
                        }
                        if (item.id.isNotBlank()) {
                            landMap[item.id] = item
                            landMap[item.id.padStart(2, '0')] = item
                        }
                        if (item.vn.isNotBlank()) {
                            val nonAccent = removeAccents(item.vn).uppercase()
                            landMap[nonAccent] = item
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error loading bvr_land_types.json: ${e.message}", e)
        }
    }

    val CATEGORICAL_PALETTE = listOf(
        "#4CAF50", "#2196F3", "#FF9800", "#E91E63", "#9C27B0", "#00BCD4", 
        "#FFEB3B", "#FF5722", "#795548", "#607D8B", "#8BC34A", "#03A9F4",
        "#FFC107", "#673AB7", "#009688", "#E65100", "#1A237E", "#1B5E20",
        "#880E4F", "#311B92", "#006064", "#F57F17", "#BF360C", "#3E2723"
    )

    val CAD_COLOR_MAP = mapOf(
        1 to "#FF0000",   // Red
        2 to "#FFFF00",   // Yellow
        3 to "#00FF00",   // Green
        4 to "#00FFFF",   // Cyan
        5 to "#0000FF",   // Blue
        6 to "#FF00FF",   // Magenta
        7 to "#FFFFFF",   // White
        8 to "#808080",   // Dark Gray
        9 to "#C0C0C0"    // Light Gray
    )

    fun getCategoricalColor(key: String): String {
        if (key.isBlank()) return "#4CAF50"
        val idx = kotlin.math.abs(key.hashCode()) % CATEGORICAL_PALETTE.size
        return CATEGORICAL_PALETTE[idx]
    }

    fun getCadColor(colorIndex: Int): String? {
        return CAD_COLOR_MAP[colorIndex] ?: run {
            if (colorIndex in 1..255) {
                CATEGORICAL_PALETTE[colorIndex % CATEGORICAL_PALETTE.size]
            } else null
        }
    }

    fun getForestTypes(): List<ForestTypeInfo> = forestTypes

    fun getLandTypes(): List<LandTypeInfo> = landTypes

    fun getForestTypeByCode(code: String): ForestTypeInfo? {
        val clean = code.trim().uppercase().replace(Regex("\\.0$"), "")
        val nonAccent = removeAccents(clean)

        // Tra cứu theo bảng mã chính
        val direct = forestMap[clean] 
            ?: forestMap[clean.padStart(2, '0')]
            ?: forestMap[nonAccent]
        if (direct != null) return direct

        // Tra cứu mã tương đương (Bảng mã mới & cũ song song)
        val aliasCode = when (clean) {
            "TXG1" -> "TXG"
            "TXB1" -> "TXB"
            "TXN1" -> "TXN"
            "TXK1" -> "TXK"
            "TXP1" -> "TXP"
            "TXG2" -> "NRLG"
            "TXB2" -> "NRLB"
            "TXN2" -> "NRLN"
            "TXK2" -> "NRLK"
            "TXP2" -> "NRLP"
            "RLG1" -> "RLG"
            "RLB1" -> "RLB"
            "LKG1" -> "LKG"
            "LKB1" -> "LKB"
            "RKG1" -> "RKG"
            "RKB1" -> "RKB"
            "TXDG1" -> "TXDG"
            "TXDB1" -> "TXDB"
            "RNM1" -> "RNM"
            "RNP1" -> "RNP"
            "RNN1" -> "RNN"
            "HG1" -> "HG1"
            "RT" -> "RTG"
            "DTTS" -> "DT2"
            "DKH" -> "DTK"
            "DTK" -> "DKH"
            else -> null
        }
        if (aliasCode != null) {
            forestMap[aliasCode]?.let { return it }
        }

        return forestMap.entries.find { it.key.contains(clean) || clean.contains(it.key) }?.value
            ?: forestTypes.find { it.vn.contains(code, ignoreCase = true) }
    }

    fun getLandTypeByCode(code: String): LandTypeInfo? {
        val clean = code.trim().uppercase().replace(Regex("\\.0$"), "")
        val nonAccent = removeAccents(clean)
        return landMap[clean] 
            ?: landMap[clean.padStart(2, '0')]
            ?: landMap[nonAccent]
            ?: landMap.entries.find { it.key.contains(clean) || clean.contains(it.key) }?.value
            ?: landTypes.find { it.vn.contains(code, ignoreCase = true) }
    }

    /**
     * Finds matching HEX color for Forestry classification code (gộp TT16/2023 & TT33/2018).
     */
    fun getForestryColor(code: String): String? {
        val cleanCode = code.trim().uppercase()
        val ft = getForestTypeByCode(cleanCode)
        if (ft != null) return ft.hex
        val lt = getLandTypeByCode(cleanCode)
        if (lt != null) return lt.hex
        return null
    }

    /**
     * Finds matching HEX color for Circular 16/2023 / BNNPTNT forest classification code.
     */
    fun getTT16Color(code: String): String? = getForestryColor(code)

    /**
     * Finds matching HEX color for Circular 33/2018 / BNNPTNT forest classification code.
     */
    fun getTT33Color(code: String): String? = getForestryColor(code)

    /**
     * Finds matching HEX color for a forest or land classification code (TT 16/2023 & TT 33/2018).
     */
    fun getColorForCode(code: String): String? {
        val cleanCode = code.trim().uppercase()
        val ft = getForestTypeByCode(cleanCode)
        if (ft != null) return ft.hex
        val lt = getLandTypeByCode(cleanCode)
        if (lt != null) return lt.hex
        return null
    }
}
