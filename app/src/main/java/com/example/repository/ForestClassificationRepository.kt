package com.baoverung.app.repository

import android.content.Context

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

    private fun removeAccents(str: String): String {
        val nfdNormalizedString = java.text.Normalizer.normalize(str, java.text.Normalizer.Form.NFD)
        val pattern = java.util.regex.Pattern.compile("\\p{InCombiningDiacriticalMarks}+")
        return pattern.matcher(nfdNormalizedString).replaceAll("").replace('đ', 'd').replace('Đ', 'D')
    }

    private fun normalizeLookupKey(code: String): String =
        code.trim().uppercase().replace(Regex("\\.0+$"), "")

    @Suppress("UNUSED_PARAMETER")
    fun initialize(context: Context) {
        // Tất cả 5 bảng mã được nhúng trực tiếp bằng Kotlin thuần để đồng bộ 100% giữa Debug và Release/CH Play.
    }

    val CATEGORICAL_PALETTE = listOf(
        "#4CAF50", "#2196F3", "#FF9800", "#E91E63", "#9C27B0", "#00BCD4",
        "#FFEB3B", "#FF5722", "#795548", "#607D8B", "#8BC34A", "#03A9F4",
        "#FFC107", "#673AB7", "#009688", "#E65100", "#1A237E", "#1B5E20",
        "#880E4F", "#311B92", "#006064", "#F57F17", "#BF360C", "#3E2723"
    )

    val CAD_COLOR_MAP = mapOf(
        1 to "#FF0000",
        2 to "#FFFF00",
        3 to "#00FF00",
        4 to "#00FFFF",
        5 to "#0000FF",
        6 to "#FF00FF",
        7 to "#FFFFFF",
        8 to "#808080",
        9 to "#C0C0C0"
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

    // =========================================================================
    // PHẦN 1: THÔNG TƯ 16/2023/TT-BNNPTNT (55 MÃ - HIỆN HÀNH)
    // =========================================================================
    private val _forestTypesTt16: List<ForestTypeInfo> by lazy {
        listOf(
            ForestTypeInfo("1", "NS", "Rừng nguyên sinh núi đất", hex = "#00D000"),
            ForestTypeInfo("2", "NSD", "Rừng nguyên sinh núi đá", hex = "#00D068"),
            ForestTypeInfo("3", "NSN", "Rừng nguyên sinh ngập nước", hex = "#7070FF"),
            ForestTypeInfo("4", "TXG", "Rừng lá rộng thường xanh và nửa rụng lá núi đất - Giàu", hex = "#00D000"),
            ForestTypeInfo("5", "TXB", "Rừng lá rộng thường xanh và nửa rụng lá núi đất - Trung bình", hex = "#00FF00"),
            ForestTypeInfo("6", "TXN", "Rừng lá rộng thường xanh và nửa rụng lá núi đất - Nghèo", hex = "#90FF90"),
            ForestTypeInfo("7", "TXK", "Rừng lá rộng thường xanh và nửa rụng lá núi đất - Nghèo kiệt", hex = "#B0FFB0"),
            ForestTypeInfo("8", "TXP", "Rừng lá rộng thường xanh và nửa rụng lá núi đất - Chưa có trữ lượng", hex = "#B3FF40"),
            ForestTypeInfo("9", "RLG", "Rừng lá rộng rụng lá núi đất - Giàu", hex = "#A0A000"),
            ForestTypeInfo("10", "RLB", "Rừng lá rộng rụng lá núi đất - Trung bình", hex = "#C0C000"),
            ForestTypeInfo("11", "RLN", "Rừng lá rộng rụng lá núi đất - Nghèo", hex = "#E0E000"),
            ForestTypeInfo("12", "RLK", "Rừng lá rộng rụng lá núi đất - Nghèo kiệt", hex = "#F0F000"),
            ForestTypeInfo("13", "RLP", "Rừng lá rộng rụng lá núi đất - Chưa có trữ lượng", hex = "#EBFF00"),
            ForestTypeInfo("14", "LKG", "Rừng lá kim núi đất - Giàu", hex = "#FF505A"),
            ForestTypeInfo("15", "LKB", "Rừng lá kim núi đất - Trung bình", hex = "#FF6982"),
            ForestTypeInfo("16", "LKN", "Rừng lá kim núi đất - Nghèo", hex = "#FF8690"),
            ForestTypeInfo("17", "LKK", "Rừng lá kim núi đất - Nghèo kiệt", hex = "#FF9A90"),
            ForestTypeInfo("18", "LKP", "Rừng lá kim núi đất - Chưa có trữ lượng", hex = "#FFB0B0"),
            ForestTypeInfo("19", "RKG", "Rừng hỗn giao cây lá rộng và cây lá kim núi đất - Giàu", hex = "#FFA0D0"),
            ForestTypeInfo("20", "RKB", "Rừng hỗn giao cây lá rộng và cây lá kim núi đất - Trung bình", hex = "#FFA0D0"),
            ForestTypeInfo("21", "RKN", "Rừng hỗn giao cây lá rộng và cây lá kim núi đất - Nghèo", hex = "#FFA0D0"),
            ForestTypeInfo("22", "RKK", "Rừng hỗn giao cây lá rộng và cây lá kim núi đất - Nghèo kiệt", hex = "#FFA0D0"),
            ForestTypeInfo("23", "RKP", "Rừng hỗn giao cây lá rộng và cây lá kim núi đất - Chưa có trữ lượng", hex = "#FFA0D0"),
            ForestTypeInfo("24", "TXDG", "Rừng gỗ tự nhiên núi đá - Giàu", hex = "#00D068"),
            ForestTypeInfo("25", "TXDB", "Rừng gỗ tự nhiên núi đá - Trung bình", hex = "#00FF80"),
            ForestTypeInfo("26", "TXDN", "Rừng gỗ tự nhiên núi đá - Nghèo", hex = "#60FFB0"),
            ForestTypeInfo("27", "TXDK", "Rừng gỗ tự nhiên núi đá - Nghèo kiệt", hex = "#A0FFD0"),
            ForestTypeInfo("28", "TXDP", "Rừng gỗ tự nhiên núi đá - Chưa có trữ lượng", hex = "#D0FFE8"),
            ForestTypeInfo("29", "RNM", "Rừng gỗ tự nhiên ngập mặn", hex = "#7070FF"),
            ForestTypeInfo("30", "RNP", "Rừng gỗ tự nhiên ngập phèn", hex = "#A850FF"),
            ForestTypeInfo("31", "RNN", "Rừng gỗ tự nhiên ngập nước ngọt", hex = "#E8D0FF"),
            ForestTypeInfo("32", "RTNC", "Rừng gỗ tự nhiên trên cát", hex = "#FFEBBE"),
            ForestTypeInfo("33", "TN", "Rừng tre, nứa tự nhiên núi đất", hex = "#D0E0FF"),
            ForestTypeInfo("34", "TND", "Rừng tre, nứa tự nhiên núi đá", hex = "#D0E0FF"),
            ForestTypeInfo("35", "HG", "Rừng hỗn giao gỗ và tre nứa tự nhiên núi đất", hex = "#FFD0FF"),
            ForestTypeInfo("36", "HGD", "Rừng hỗn giao gỗ và tre nứa tự nhiên núi đá", hex = "#FFD0FF"),
            ForestTypeInfo("37", "CD", "Rừng cau dừa tự nhiên núi đất", hex = "#C0C0FF"),
            ForestTypeInfo("38", "CDD", "Rừng cau dừa tự nhiên núi đá", hex = "#C0C0FF"),
            ForestTypeInfo("39", "CDN", "Rừng cau dừa tự nhiên ngập nước", hex = "#C0C0FF"),
            ForestTypeInfo("40", "CDC", "Rừng cau dừa tự nhiên trên cát", hex = "#C0C0FF"),
            ForestTypeInfo("41", "TG", "Rừng gỗ trồng núi đất", hex = "#FFD8B0"),
            ForestTypeInfo("42", "TGD", "Rừng gỗ trồng núi đá", hex = "#FFC080"),
            ForestTypeInfo("43", "TGNN", "Rừng gỗ trồng ngập nước ngọt", hex = "#FFC080"),
            ForestTypeInfo("44", "TGNM", "Rừng gỗ trồng ngập mặn", hex = "#FFC080"),
            ForestTypeInfo("45", "TGNP", "Rừng gỗ trồng ngập phèn", hex = "#FFC080"),
            ForestTypeInfo("46", "TGC", "Rừng gỗ trồng đất cát", hex = "#FFC080"),
            ForestTypeInfo("47", "TTN", "Rừng tre nứa trồng núi đất", hex = "#FFC080"),
            ForestTypeInfo("48", "TTND", "Rừng tre nứa trồng núi đá", hex = "#FFC080"),
            ForestTypeInfo("49", "TCD", "Rừng cau dừa trồng núi đất", hex = "#FFC080"),
            ForestTypeInfo("50", "TCDD", "Rừng cau dừa trồng núi đá", hex = "#FFC080"),
            ForestTypeInfo("51", "TCDN", "Rừng cau dừa trồng ngập nước", hex = "#FFD8B0"),
            ForestTypeInfo("52", "TCDC", "Rừng cau dừa trồng trên cát", hex = "#FFC080"),
            ForestTypeInfo("53", "DTR", "Diện tích đã trồng cây rừng nhưng chưa đạt tiêu chí thành rừng", hex = "#FFE8D0"),
            ForestTypeInfo("54", "DTTS", "Diện tích có cây tái sinh", hex = "#FFFF73"),
            ForestTypeInfo("55", "DTK", "Diện tích khác (đất trống, bãi cát, nông nghiệp, mặt nước, đất khác)", hex = "#E1E1E1")
        )
    }

    private val forestMapTt16: Map<String, ForestTypeInfo> by lazy {
        buildMap {
            _forestTypesTt16.forEach { item ->
                put(item.code.uppercase(), item)
                put(item.id, item)
                put(item.id.padStart(2, '0'), item)
                put(removeAccents(item.vn).uppercase(), item)
            }
            fun alias(targetCode: String, vararg keys: String) {
                val item = get(targetCode) ?: return
                keys.forEach { put(it.uppercase(), item) }
            }
            alias("TXG", "NRLG")
            alias("TXB", "NRLB")
            alias("TXN", "NRLN")
            alias("TXK", "NRLK")
            alias("TXP", "NRLP")
            alias("RNN", "NN")
            alias("TN", "TLU", "NUA", "VAU", "LOO", "TNK")
            alias("HG", "HG1", "HG2")
            alias("TG", "RTG", "RT")
            alias("TGD", "RTGD")
            alias("TGNM", "RTM")
            alias("TGNP", "RTP")
            alias("TGC", "RTC")
            alias("TTN", "RTTN")
            alias("TTND", "RTTND")
            alias("TCD", "RTCD")
            alias("TCDD", "RTCDD")
            alias("TCDN", "RTCDN")
            alias("TCDC", "RTCDC")
            alias("DTR", "DTRD", "DTRM", "DTRP", "DTRN", "DTRC")
            alias("DTTS", "DT2", "DT2D", "DT2M", "DT2P")
            alias("DTK", "DT1", "DT1D", "DT1M", "DT1P", "BC1", "BC2", "DNN", "NND", "NNM", "NNP", "MN", "DK", "DKH")
        }
    }

    fun getForestTypesTt16(): List<ForestTypeInfo> = _forestTypesTt16

    fun getForestTypeTt16ByCode(code: String): ForestTypeInfo? {
        val clean = normalizeLookupKey(code)
        if (clean.isEmpty()) return null
        val nonAccent = removeAccents(clean)
        return forestMapTt16[clean]
            ?: forestMapTt16[clean.padStart(2, '0')]
            ?: forestMapTt16[nonAccent]
            ?: _forestTypesTt16.find { it.vn.contains(code.trim(), ignoreCase = true) }
    }

    // =========================================================================
    // PHẦN 2: THÔNG TƯ 33/2018/TT-BNNPTNT (98 MÃ GỐC + 3 MÃ MỞ RỘNG)
    // =========================================================================
    private val _forestTypesTt33: List<ForestTypeInfo> by lazy {
        listOf(
            ForestTypeInfo("1", "TXG", "Rừng gỗ tự nhiên núi đất lá rộng thường xanh giàu nguyên sinh", hex = "#00D000"),
            ForestTypeInfo("2", "TXB", "Rừng gỗ tự nhiên núi đất lá rộng thường xanh trung bình nguyên sinh", hex = "#00FF00"),
            ForestTypeInfo("3", "RLG", "Rừng gỗ tự nhiên núi đất lá rộng rụng lá giàu nguyên sinh", hex = "#A0A000"),
            ForestTypeInfo("4", "RLB", "Rừng gỗ tự nhiên núi đất lá rộng rụng lá trung bình nguyên sinh", hex = "#C0C000"),
            ForestTypeInfo("5", "LKG", "Rừng gỗ tự nhiên núi đất lá kim giàu nguyên sinh", hex = "#FF505A"),
            ForestTypeInfo("6", "LKB", "Rừng gỗ tự nhiên núi đất lá kim trung bình nguyên sinh", hex = "#FF6982"),
            ForestTypeInfo("7", "RKG", "Rừng gỗ tự nhiên núi đất lá rộng lá kim giàu nguyên sinh", hex = "#FFA0D0"),
            ForestTypeInfo("8", "RKB", "Rừng gỗ tự nhiên núi đất lá rộng lá kim trung bình nguyên sinh", hex = "#FFA0D0"),
            ForestTypeInfo("9", "TXDG", "Rừng gỗ tự nhiên núi đá lá rộng thường xanh giàu nguyên sinh", hex = "#00D068"),
            ForestTypeInfo("10", "TXDB", "Rừng gỗ tự nhiên núi đá lá rộng thường xanh trung bình nguyên sinh", hex = "#00FF80"),
            ForestTypeInfo("11", "RNM", "Rừng gỗ tự nhiên ngập mặn nguyên sinh", hex = "#7070FF"),
            ForestTypeInfo("12", "RNP", "Rừng gỗ tự nhiên ngập phèn nguyên sinh", hex = "#A850FF"),
            ForestTypeInfo("13", "RNN", "Rừng gỗ tự nhiên ngập ngọt nguyên sinh", hex = "#E8D0FF"),
            ForestTypeInfo("14", "TXG", "Rừng gỗ tự nhiên núi đất lá rộng thường xanh giàu", hex = "#00D000"),
            ForestTypeInfo("15", "TXB", "Rừng gỗ tự nhiên núi đất lá rộng thường xanh trung bình", hex = "#00FF00"),
            ForestTypeInfo("16", "TXN", "Rừng gỗ tự nhiên núi đất lá rộng thường xanh nghèo", hex = "#90FF90"),
            ForestTypeInfo("17", "TXK", "Rừng gỗ tự nhiên núi đất lá rộng thường xanh nghèo kiệt", hex = "#B0FFB0"),
            ForestTypeInfo("18", "TXP", "Rừng gỗ tự nhiên núi đất lá rộng thường xanh chưa có trữ lượng", hex = "#B3FF40"),
            ForestTypeInfo("19", "RLG", "Rừng gỗ tự nhiên núi đất lá rộng rụng lá giàu", hex = "#A0A000"),
            ForestTypeInfo("20", "RLB", "Rừng gỗ tự nhiên núi đất lá rộng rụng lá trung bình", hex = "#C0C000"),
            ForestTypeInfo("21", "RLN", "Rừng gỗ tự nhiên núi đất lá rộng rụng lá nghèo", hex = "#E0E000"),
            ForestTypeInfo("22", "RLK", "Rừng gỗ tự nhiên núi đất lá rộng rụng lá nghèo kiệt", hex = "#F0F000"),
            ForestTypeInfo("23", "RLP", "Rừng gỗ tự nhiên núi đất lá rộng rụng lá chưa có trữ lượng", hex = "#EBFF00"),
            ForestTypeInfo("24", "NRLG", "Rừng gỗ tự nhiên nửa rụng lá giàu", hex = "#E1F500"),
            ForestTypeInfo("25", "NRLB", "Rừng gỗ tự nhiên nửa rụng lá trung bình", hex = "#E1F501"),
            ForestTypeInfo("26", "NRLN", "Rừng gỗ tự nhiên nửa rụng lá nghèo", hex = "#E1F502"),
            ForestTypeInfo("27", "NRLK", "Rừng gỗ tự nhiên nửa rụng lá nghèo kiệt", hex = "#E1F503"),
            ForestTypeInfo("28", "NRLP", "Rừng gỗ tự nhiên nửa rụng lá chưa có trữ lượng", hex = "#E1F504"),
            ForestTypeInfo("29", "LKG", "Rừng gỗ tự nhiên núi đất lá kim giàu", hex = "#FF505A"),
            ForestTypeInfo("30", "LKB", "Rừng gỗ tự nhiên núi đất lá kim trung bình", hex = "#FF6982"),
            ForestTypeInfo("31", "LKN", "Rừng gỗ tự nhiên núi đất lá kim nghèo", hex = "#FF8690"),
            ForestTypeInfo("32", "LKK", "Rừng gỗ tự nhiên núi đất lá kim nghèo kiệt", hex = "#FF9A90"),
            ForestTypeInfo("33", "LKP", "Rừng gỗ tự nhiên núi đất lá kim chưa có trữ lượng", hex = "#FFB0B0"),
            ForestTypeInfo("34", "RKG", "Rừng gỗ tự nhiên núi đất lá rộng lá kim giàu", hex = "#FFA0D0"),
            ForestTypeInfo("35", "RKB", "Rừng gỗ tự nhiên núi đất lá rộng lá kim trung bình", hex = "#FFA0D0"),
            ForestTypeInfo("36", "RKN", "Rừng gỗ tự nhiên núi đất lá rộng lá kim nghèo", hex = "#FFA0D0"),
            ForestTypeInfo("37", "RKK", "Rừng gỗ tự nhiên núi đất lá rộng lá kim nghèo kiệt", hex = "#FFA0D0"),
            ForestTypeInfo("38", "RKP", "Rừng gỗ tự nhiên núi đất lá rộng lá kim chưa có trữ lượng", hex = "#FFA0D0"),
            ForestTypeInfo("39", "TXDG", "Rừng gỗ tự nhiên núi đá lá rộng thường xanh giàu", hex = "#00D068"),
            ForestTypeInfo("40", "TXDB", "Rừng gỗ tự nhiên núi đá lá rộng thường xanh trung bình", hex = "#00FF80"),
            ForestTypeInfo("41", "TXDN", "Rừng gỗ tự nhiên núi đá lá rộng thường xanh nghèo", hex = "#60FFB0"),
            ForestTypeInfo("42", "TXDK", "Rừng gỗ tự nhiên núi đá lá rộng thường xanh nghèo kiệt", hex = "#A0FFD0"),
            ForestTypeInfo("43", "TXDP", "Rừng gỗ tự nhiên núi đá lá rộng thường xanh chưa có trữ lượng", hex = "#D0FFE8"),
            ForestTypeInfo("44", "NMG", "Rừng gỗ tự nhiên ngập mặn giàu", hex = "#7070FF"),
            ForestTypeInfo("45", "NMB", "Rừng gỗ tự nhiên ngập mặn trung bình", hex = "#9090FF"),
            ForestTypeInfo("46", "NMN", "Rừng gỗ tự nhiên ngập mặn nghèo", hex = "#C0C0FF"),
            ForestTypeInfo("47", "NMP", "Rừng gỗ tự nhiên ngập mặn chưa có trữ lượng", hex = "#D0D0FF"),
            ForestTypeInfo("48", "NPG", "Rừng gỗ tự nhiên ngập phèn giàu", hex = "#A850FF"),
            ForestTypeInfo("49", "NPB", "Rừng gỗ tự nhiên ngập phèn trung bình", hex = "#C080FF"),
            ForestTypeInfo("50", "NPN", "Rừng gỗ tự nhiên ngập phèn nghèo", hex = "#D0A0FF"),
            ForestTypeInfo("51", "NPP", "Rừng gỗ tự nhiên ngập phèn chưa có trữ lượng", hex = "#D8B0FF"),
            ForestTypeInfo("52", "NN", "Rừng gỗ tự nhiên ngập ngọt", hex = "#E8D0FF"),
            ForestTypeInfo("53", "TLU", "Rừng tre luồng tự nhiên núi đất", hex = "#D0E0FF"),
            ForestTypeInfo("54", "NUA", "Rừng nứa tự nhiên núi đất", hex = "#D0E0FF"),
            ForestTypeInfo("55", "VAU", "Rừng vầu tự nhiên núi đất", hex = "#D0E0FF"),
            ForestTypeInfo("56", "LOO", "Rừng lồ ô tự nhiên núi đất", hex = "#D0E0FF"),
            ForestTypeInfo("57", "TNK", "Rừng tre nứa khác tự nhiên núi đất", hex = "#D0E0FF"),
            ForestTypeInfo("58", "TND", "Rừng tre nứa tự nhiên núi đá", hex = "#D0E0FF"),
            ForestTypeInfo("59", "HG", "Rừng hỗn giao gỗ - tre nứa tự nhiên núi đất", hex = "#FFD0FF"),
            ForestTypeInfo("60", "HG2", "Rừng hỗn giao tre nứa - gỗ tự nhiên núi đất", hex = "#FFD0FF"),
            ForestTypeInfo("61", "HGD", "Rừng hỗn giao tự nhiên núi đá", hex = "#FFD0FF"),
            ForestTypeInfo("62", "CD", "Rừng cau dừa tự nhiên núi đất", hex = "#C0C0FF"),
            ForestTypeInfo("63", "CDD", "Rừng cau dừa tự nhiên núi đá", hex = "#C0C0FF"),
            ForestTypeInfo("64", "CDN", "Rừng cau dừa tự nhiên ngập nước ngọt", hex = "#C0C0FF"),
            ForestTypeInfo("65", "RTG", "Rừng gỗ trồng núi đất", hex = "#FFD8B0"),
            ForestTypeInfo("66", "RTGD", "Rừng gỗ trồng núi đá", hex = "#FFC080"),
            ForestTypeInfo("67", "RTM", "Rừng gỗ trồng ngập mặn", hex = "#FFC080"),
            ForestTypeInfo("68", "RTP", "Rừng gỗ trồng ngập phèn", hex = "#FFC080"),
            ForestTypeInfo("69", "RTC", "Rừng gỗ trồng đất cát", hex = "#FFC080"),
            ForestTypeInfo("70", "RTTN", "Rừng tre nứa trồng núi đất", hex = "#FFC080"),
            ForestTypeInfo("71", "RTTND", "Rừng tre nứa trồng núi đá", hex = "#FFC080"),
            ForestTypeInfo("72", "RTCD", "Rừng cau dừa trồng cạn", hex = "#FFC080"),
            ForestTypeInfo("73", "RTCDN", "Rừng cau dừa trồng ngập nước", hex = "#FFD8B0"),
            ForestTypeInfo("74", "RTCDC", "Rừng cau dừa trồng đất cát", hex = "#FFC080"),
            ForestTypeInfo("75", "RTK", "Rừng trồng khác núi đất", hex = "#FFC080"),
            ForestTypeInfo("76", "RTKD", "Rừng trồng khác núi đá", hex = "#FFE490"),
            ForestTypeInfo("77", "DTR", "Diện tích đã trồng trên núi đất", hex = "#FFE8D0"),
            ForestTypeInfo("78", "DTRD", "Diện tích đã trồng trên núi đá", hex = "#FFE8D0"),
            ForestTypeInfo("79", "DTRM", "Diện tích đã trồng trên đất ngập mặn", hex = "#FFE8D0"),
            ForestTypeInfo("80", "DTRP", "Diện tích đã trồng trên đất ngập phèn", hex = "#FFE8D0"),
            ForestTypeInfo("81", "DTRN", "Diện tích đã trồng trên đất ngập ngọt", hex = "#FFE8D0"),
            ForestTypeInfo("82", "DTRC", "Diện tích đã trồng trên bãi cát", hex = "#FFE8D0"),
            ForestTypeInfo("83", "DT2", "Diện tích có cây gỗ tái sinh núi đất", hex = "#FFFF73"),
            ForestTypeInfo("84", "DT2D", "Diện tích có cây gỗ tái sinh núi đá", hex = "#FFFF73"),
            ForestTypeInfo("85", "DT2M", "Diện tích có cây gỗ tái sinh ngập mặn", hex = "#FFFF73"),
            ForestTypeInfo("86", "DT2P", "Diện tích có cây tái sinh ngập nước phèn", hex = "#FFFF73"),
            ForestTypeInfo("87", "DT1", "Diện tích núi đất", hex = "#FFFFBE"),
            ForestTypeInfo("88", "DT1D", "Diện tích núi đá", hex = "#FFFFBE"),
            ForestTypeInfo("89", "DT1M", "Diện tích ngập mặn", hex = "#FFFFBE"),
            ForestTypeInfo("90", "DT1P", "Diện tích ngập nước phèn", hex = "#FFFFBE"),
            ForestTypeInfo("91", "BC1", "Diện tích bãi cát trống", hex = "#FFEBBE"),
            ForestTypeInfo("92", "BC2", "Diện tích bãi cát có cây rải rác", hex = "#FFEBBE"),
            ForestTypeInfo("93", "DNN", "Diện tích có cây nông nghiệp núi đất", hex = "#FFFF90"),
            ForestTypeInfo("94", "NND", "Diện tích có cây nông nghiệp núi đá", hex = "#FFFF90"),
            ForestTypeInfo("95", "NNM", "Diện tích có cây nông nghiệp ngập mặn", hex = "#FFFF90"),
            ForestTypeInfo("96", "NNP", "Diện tích có cây nông nghiệp ngập nước ngọt", hex = "#FFFF90"),
            ForestTypeInfo("97", "MN", "Diện tích có mặt nước", hex = "#A0FFFF"),
            ForestTypeInfo("98", "DK", "Diện tích có cây lâm nghiệp khác", hex = "#E1E1E1"),
            ForestTypeInfo("100", "DKH", "Đất khác trong lâm nghiệp", hex = "#E1E1E1"),
            ForestTypeInfo("101", "RT", "Rừng trồng", hex = "#FFD8B0"),
            ForestTypeInfo("102", "DTTS", "Đất có cây gỗ tái sinh", hex = "#FFFF73")
        )
    }

    private val forestMapTt33: Map<String, ForestTypeInfo> by lazy {
        buildMap {
            _forestTypesTt33.forEach { item ->
                put(item.id, item)
                put(item.id.padStart(2, '0'), item)
                // Giữ ưu tiên mã xuất hiện trước nếu trùng code (ví dụ TXG/RLG...)
                if (!containsKey(item.code.uppercase())) {
                    put(item.code.uppercase(), item)
                }
                put(removeAccents(item.vn).uppercase(), item)
            }
            fun alias(targetCode: String, vararg keys: String) {
                val item = get(targetCode) ?: return
                keys.forEach { if (!containsKey(it.uppercase())) put(it.uppercase(), item) }
            }
            alias("NMG", "RNMG")
            alias("NMB", "RNMB")
            alias("NMN", "RNMN")
            alias("NMP", "RNMP")
            alias("NPG", "RNPG")
            alias("NPB", "RNPB")
            alias("NPN", "RNPN")
            alias("NPP", "RNPP")
            alias("HG", "HG1")
            alias("RTG", "TG")
        }
    }

    fun getForestTypesTt33(): List<ForestTypeInfo> = _forestTypesTt33

    fun getForestTypeTt33ByCode(code: String): ForestTypeInfo? {
        val clean = normalizeLookupKey(code)
        if (clean.isEmpty()) return null
        val nonAccent = removeAccents(clean)
        return forestMapTt33[clean]
            ?: forestMapTt33[clean.padStart(2, '0')]
            ?: forestMapTt33[nonAccent]
            ?: _forestTypesTt33.find { it.vn.contains(code.trim(), ignoreCase = true) }
    }

    // Tương thích ngược với các hàm cũ
    fun getForestTypes(): List<ForestTypeInfo> = _forestTypesTt16

    fun getForestTypeByCode(code: String): ForestTypeInfo? =
        getForestTypeTt16ByCode(code) ?: getForestTypeTt33ByCode(code)

    fun getForestryColor(code: String): String? =
        getForestTypeByCode(code)?.hex ?: getLandTypeByCode(code)?.hex

    fun getTT16Color(code: String): String? = getForestTypeTt16ByCode(code)?.hex

    fun getTT33Color(code: String): String? = getForestTypeTt33ByCode(code)?.hex

    fun getColorForCode(code: String): String? = getForestryColor(code)

    // =========================================================================
    // PHẦN 3: BẢNG MÃ ĐẤT ĐAI (92 MÃ)
    // =========================================================================
    private val _landTypes: List<LandTypeInfo> by lazy {
        listOf(
            LandTypeInfo("1", "NNP", "Đất nông nghiệp", "#FFFF64"),
            LandTypeInfo("2", "SXN", "Đất sản xuất nông nghiệp", "#FFFC6E"),
            LandTypeInfo("3", "CHN", "Đất trồng cây hàng năm", "#FFFC78"),
            LandTypeInfo("4", "LUA", "Đất trồng lúa", "#FFFC82"),
            LandTypeInfo("5", "LUC", "Đất chuyên trồng lúa nước", "#FFFC8C"),
            LandTypeInfo("6", "LUK", "Đất trồng lúa nước còn lại", "#FFFC96"),
            LandTypeInfo("7", "LUN", "Đất trồng lúa nương", "#FFFCB4"),
            LandTypeInfo("8", "COC", "Đất cỏ dùng vào chăn nuôi", "#E6E682"),
            LandTypeInfo("9", "HNK", "Đất trồng cây hàng năm khác", "#FFF0B4"),
            LandTypeInfo("10", "BHK", "Đất bằng trồng cây hàng năm khác", "#FFF0B4"),
            LandTypeInfo("11", "NHK", "Đất nương rẫy trồng cây hàng năm khác", "#FFF0B4"),
            LandTypeInfo("12", "CLN", "Đất trồng cây lâu năm", "#FFD2A0"),
            LandTypeInfo("13", "LNC", "Đất trồng cây công nghiệp lâu năm", "#FFD7AA"),
            LandTypeInfo("14", "LNQ", "Đất trồng cây ăn quả lâu năm", "#FFD7AA"),
            LandTypeInfo("15", "LNK", "Đất trồng cây lâu năm khác", "#FFD7AA"),
            LandTypeInfo("16", "LNP", "Đất lâm nghiệp", "#AAFF32"),
            LandTypeInfo("17", "RSX", "Đất rừng sản xuất", "#B4FFB4"),
            LandTypeInfo("18", "RSN", "Đất có rừng sản xuất là rừng tự nhiên", "#B4FFB4"),
            LandTypeInfo("19", "RST", "Đất có rừng sản xuất là rừng trồng", "#B4FFB4"),
            LandTypeInfo("20", "RSK", "Đất khoanh nuôi phục hồi rừng sản xuất", "#B4FFB4"),
            LandTypeInfo("21", "RSM", "Đất đang được sử dụng để phát triển rừng sản xuất", "#B4FFB4"),
            LandTypeInfo("22", "RPH", "Đất rừng phòng hộ", "#BEFF1E"),
            LandTypeInfo("23", "RPN", "Đất có rừng phòng hộ là rừng tự nhiên", "#BEFF1E"),
            LandTypeInfo("24", "RPT", "Đất có rừng phòng hộ là rừng trồng", "#BEFF1E"),
            LandTypeInfo("25", "RPK", "Đất khoanh nuôi phục hồi rừng phòng hộ", "#BEFF1E"),
            LandTypeInfo("26", "RPM", "Đất đang được sử dụng để phát triển rừng phòng hộ", "#BEFF1E"),
            LandTypeInfo("27", "RDD", "Đất rừng đặc dụng", "#6EFF64"),
            LandTypeInfo("28", "RDN", "Đất có rừng đặc dụng là rừng tự nhiên", "#6EFF64"),
            LandTypeInfo("29", "RDT", "Đất có rừng đặc dụng là rừng trồng", "#6EFF64"),
            LandTypeInfo("30", "RDK", "Đất khoanh nuôi phục hồi rừng đặc dụng", "#6EFF64"),
            LandTypeInfo("31", "RDM", "Đất đang được sử dụng để phát triển rừng đặc dụng", "#6EFF64"),
            LandTypeInfo("32", "NTS", "Đất nuôi trồng thủy sản", "#AAFFFF"),
            LandTypeInfo("33", "TSL", "Đất nuôi trồng thủy sản nước lợ, mặn", "#AAFFFF"),
            LandTypeInfo("34", "TSN", "Đất chuyên nuôi trồng thủy sản nước ngọt", "#AAFFFF"),
            LandTypeInfo("35", "LMU", "Đất làm muối", "#FFFFFE"),
            LandTypeInfo("36", "NKH", "Đất nông nghiệp khác", "#F5FFB4"),
            LandTypeInfo("37", "PNN", "Đất phi nông nghiệp", "#FFFF64"),
            LandTypeInfo("38", "OTC", "Đất ở", "#FFB4FF"),
            LandTypeInfo("39", "ONT", "Đất ở tại nông thôn", "#FFD0FF"),
            LandTypeInfo("40", "ODT", "Đất ở tại đô thị", "#FFA0FF"),
            LandTypeInfo("41", "CDG", "Đất chuyên dùng", "#FFA0AA"),
            LandTypeInfo("42", "CTS", "Đất trụ sở cơ quan, công trình sự nghiệp", "#FFA0AA"),
            LandTypeInfo("43", "TSC", "Đất trụ sở cơ quan, công trình sự nghiệp của Nhà nước", "#FFAAA0"),
            LandTypeInfo("44", "TSK", "Đất trụ sở khác", "#FAAAA0"),
            LandTypeInfo("45", "CQP", "Đất quốc phòng", "#FF6450"),
            LandTypeInfo("46", "CAN", "Đất an ninh", "#FF5046"),
            LandTypeInfo("47", "CSK", "Đất sản xuất, kinh doanh phi nông nghiệp", "#FFA0AA"),
            LandTypeInfo("48", "SKK", "Đất khu công nghiệp", "#FAAAA0"),
            LandTypeInfo("49", "SKN", "Đất cụm công nghiệp", "#FAAAA0"),
            LandTypeInfo("50", "SKT", "Đất khu chế xuất", "#FAAAA0"),
            LandTypeInfo("51", "SKC", "Đất cơ sở sản xuất, kinh doanh", "#FAAAA0"),
            LandTypeInfo("52", "SKS", "Đất cho hoạt động khoáng sản", "#CDAACD"),
            LandTypeInfo("53", "SKX", "Đất sản xuất vật liệu xây dựng, gốm sứ", "#CDAACD"),
            LandTypeInfo("54", "CCC", "Đất có mục đích công cộng", "#FFAAA0"),
            LandTypeInfo("55", "DGT", "Đất giao thông", "#FFAA32"),
            LandTypeInfo("56", "DTL", "Đất thủy lợi", "#AAFFFF"),
            LandTypeInfo("57", "DNL", "Đất công trình năng lượng", "#FFAAA0"),
            LandTypeInfo("58", "DBV", "Đất công trình bưu chính viễn thông", "#FFAAA0"),
            LandTypeInfo("59", "DVH", "Đất xây dựng cơ sở văn hóa", "#FFAAA0"),
            LandTypeInfo("60", "DYT", "Đất xây dựng cơ sở y tế", "#FFAAA0"),
            LandTypeInfo("61", "DGD", "Đất xây dựng cơ sở giáo dục và đào tạo", "#FFAAA0"),
            LandTypeInfo("62", "DTT", "Đất xây dựng cơ sở thể dục thể thao", "#FFAAA0"),
            LandTypeInfo("63", "DKH", "Đất xây dựng cơ sở khoa học và công nghệ", "#FFAAA0"),
            LandTypeInfo("64", "DXH", "Đất xây dựng cơ sở dịch vụ xã hội", "#FFAAA0"),
            LandTypeInfo("65", "DSN", "Đất xây dựng công trình sự nghiệp", "#FFAAA0"),
            LandTypeInfo("66", "DTS", "Đất xây dựng trụ sở của tổ chức sự nghiệp", "#FFAAA0"),
            LandTypeInfo("67", "DNG", "Đất xây dựng cơ sở ngoại giao", "#FFAAA0"),
            LandTypeInfo("68", "DSK", "Đất xây dựng công trình sự nghiệp khác", "#FFAAA0"),
            LandTypeInfo("69", "DCH", "Đất chợ", "#FFAAA0"),
            LandTypeInfo("70", "TMD", "Đất thương mại, dịch vụ", "#FFAAA0"),
            LandTypeInfo("71", "DDL", "Đất danh lam thắng cảnh", "#FFAAA0"),
            LandTypeInfo("72", "DSH", "Đất sinh hoạt cộng đồng", "#FFAAA0"),
            LandTypeInfo("73", "DKV", "Đất khu vui chơi, giải trí công cộng", "#FFAAA0"),
            LandTypeInfo("74", "DCK", "Đất công trình công cộng khác", "#FFAAA0"),
            LandTypeInfo("75", "DDT", "Đất có di tích lịch sử văn hóa", "#FFAAA0"),
            LandTypeInfo("76", "DRA", "Đất bãi thải, xử lý chất thải", "#CDAACD"),
            LandTypeInfo("77", "TTN", "Đất tôn giáo, tín ngưỡng", "#FFAAA0"),
            LandTypeInfo("78", "TON", "Đất cơ sở tôn giáo", "#FFAAA0"),
            LandTypeInfo("79", "TIN", "Đất cơ sở tín ngưỡng", "#FFAAA0"),
            LandTypeInfo("80", "NTD", "Đất nghĩa trang, nghĩa địa, nhà tang lễ, nhà hỏa táng", "#D2D2D2"),
            LandTypeInfo("81", "SMN", "Đất sông suối và mặt nước chuyên dùng", "#B4FFFF"),
            LandTypeInfo("82", "SON", "Đất sông, ngòi, kênh, rạch, suối", "#A0FFFF"),
            LandTypeInfo("83", "MNC", "Đất có mặt nước chuyên dùng", "#B4FFFF"),
            LandTypeInfo("84", "PNK", "Đất phi nông nghiệp khác", "#FFAAA0"),
            LandTypeInfo("85", "CSD", "Đất chưa sử dụng", "#FFFFFE"),
            LandTypeInfo("86", "BCS", "Đất bằng chưa sử dụng", "#FFFFFE"),
            LandTypeInfo("87", "DCS", "Đất đồi núi chưa sử dụng", "#FFFFFE"),
            LandTypeInfo("88", "NCS", "Núi đá không có rừng cây", "#E6E6C8"),
            LandTypeInfo("89", "MVB", "Đất có mặt nước ven biển", "#B4FFFF"),
            LandTypeInfo("90", "MVT", "Đất mặt nước ven biển nuôi trồng thủy sản", "#B4FFFF"),
            LandTypeInfo("91", "MVR", "Đất mặt nước ven biển có rừng", "#B4FFFF"),
            LandTypeInfo("92", "MVK", "Đất mặt nước ven biển có mục đích khác", "#B4FFFF")
        )
    }

    private val landMap: Map<String, LandTypeInfo> by lazy {
        buildMap {
            _landTypes.forEach { item ->
                put(item.code.uppercase(), item)
                put(item.id, item)
                put(item.id.padStart(2, '0'), item)
                put(removeAccents(item.vn).uppercase(), item)
            }
        }
    }

    fun getLandTypes(): List<LandTypeInfo> = _landTypes

    fun getLandTypeByCode(code: String): LandTypeInfo? {
        val clean = normalizeLookupKey(code)
        if (clean.isEmpty()) return null
        val nonAccent = removeAccents(clean)
        return landMap[clean]
            ?: landMap[clean.padStart(2, '0')]
            ?: landMap[nonAccent]
            ?: _landTypes.find { it.vn.contains(code.trim(), ignoreCase = true) }
    }

    // =========================================================================
    // PHẦN 4: BẢNG MÃ LOẠI ĐẤT THEO THÔNG TƯ 08/2024/TT-BTNMT (67 MÃ)
    // =========================================================================
    private val _landTypesTt08: List<LandTypeInfo> by lazy {
        listOf(
            LandTypeInfo("1", "NNP", "Nhóm đất nông nghiệp", "#FFFF64"),
            LandTypeInfo("3", "CHN", "Đất trồng cây hằng năm", "#FFFC78"),
            LandTypeInfo("4", "LUA", "Đất trồng lúa", "#FFFC82"),
            LandTypeInfo("5", "LUC", "Đất chuyên trồng lúa", "#FFFC8C"),
            LandTypeInfo("6", "LUK", "Đất trồng lúa còn lại", "#FFFC96"),
            LandTypeInfo("11", "HNK", "Đất trồng cây hằng năm khác", "#FFF0B4"),
            LandTypeInfo("14", "CLN", "Đất trồng cây lâu năm", "#FFD2A0"),
            LandTypeInfo("18", "LNP", "Đất lâm nghiệp", "#AAFF32"),
            LandTypeInfo("29", "RDD", "Đất rừng đặc dụng", "#6EFF64"),
            LandTypeInfo("24", "RPH", "Đất rừng phòng hộ", "#BEFF1E"),
            LandTypeInfo("19", "RSX", "Đất rừng sản xuất", "#B4FFB4"),
            LandTypeInfo("19", "RSN", "Đất rừng sản xuất là rừng tự nhiên", "#B4FFB4"),
            LandTypeInfo("34", "NTS", "Đất nuôi trồng thủy sản", "#AAFFFF"),
            LandTypeInfo("8", "CNT", "Đất chăn nuôi tập trung", "#E6E682"),
            LandTypeInfo("37", "LMU", "Đất làm muối", "#FFFFFE"),
            LandTypeInfo("38", "NKH", "Đất nông nghiệp khác", "#F5FFB4"),
            LandTypeInfo("39", "PNN", "Nhóm đất phi nông nghiệp", "#FFFF64"),
            LandTypeInfo("40", "OTC", "Đất ở", "#FFB4FF"),
            LandTypeInfo("41", "ONT", "Đất ở tại nông thôn", "#FFD0FF"),
            LandTypeInfo("42", "ODT", "Đất ở tại đô thị", "#FFA0FF"),
            LandTypeInfo("45", "TSC", "Đất xây dựng trụ sở cơ quan", "#FFAAA0"),
            LandTypeInfo("51", "CQA", "Đất quốc phòng, an ninh", "#FF7878"),
            LandTypeInfo("52", "CQP", "Đất quốc phòng", "#FF6450"),
            LandTypeInfo("53", "CAN", "Đất an ninh", "#FF5046"),
            LandTypeInfo("44", "DSN", "Đất xây dựng công trình sự nghiệp", "#FFA0AA"),
            LandTypeInfo("69", "DVH", "Đất xây dựng cơ sở văn hóa", "#FFAAA0"),
            LandTypeInfo("80", "DXH", "Đất xây dựng cơ sở xã hội", "#FFAAA0"),
            LandTypeInfo("72", "DYT", "Đất xây dựng cơ sở y tế", "#FFAAA0"),
            LandTypeInfo("75", "DGD", "Đất xây dựng cơ sở giáo dục và đào tạo", "#FFAAA0"),
            LandTypeInfo("78", "DTT", "Đất xây dựng cơ sở thể dục, thể thao", "#FFAAA0"),
            LandTypeInfo("79", "DKH", "Đất xây dựng cơ sở khoa học và công nghệ", "#FFAAA0"),
            LandTypeInfo("76", "DMT", "Đất xây dựng cơ sở môi trường", "#FFAAA0"),
            LandTypeInfo("77", "DKT", "Đất xây dựng cơ sở khí tượng thủy văn", "#FFAAA0"),
            LandTypeInfo("82", "DNG", "Đất xây dựng cơ sở ngoại giao", "#FFAAA0"),
            LandTypeInfo("83", "DSK", "Đất xây dựng công trình sự nghiệp khác", "#FFAAA0"),
            LandTypeInfo("54", "CSK", "Đất sản xuất, kinh doanh phi nông nghiệp", "#FFA0AA"),
            LandTypeInfo("73", "SCC", "Đất khu công nghiệp, cụm công nghiệp", "#FFAAA0"),
            LandTypeInfo("55", "SKK", "Đất khu công nghiệp", "#FAAAA0"),
            LandTypeInfo("61", "SKN", "Đất cụm công nghiệp", "#FAAAA0"),
            LandTypeInfo("74", "SCT", "Đất khu công nghệ thông tin tập trung", "#FFAAA0"),
            LandTypeInfo("62", "TMD", "Đất thương mại, dịch vụ", "#FAAAA0"),
            LandTypeInfo("56", "SKC", "Đất cơ sở sản xuất phi nông nghiệp", "#FAAAA0"),
            LandTypeInfo("57", "SKS", "Đất sử dụng cho hoạt động khoáng sản", "#CDAACD"),
            LandTypeInfo("59", "CCC", "Đất sử dụng vào mục đích công cộng", "#FFAAA0"),
            LandTypeInfo("60", "DGT", "Đất công trình giao thông", "#FFAA32"),
            LandTypeInfo("63", "DTL", "Đất công trình thủy lợi", "#AAFFFF"),
            LandTypeInfo("64", "DCT", "Đất công trình cấp nước, thoát nước", "#AAFFFF"),
            LandTypeInfo("65", "DPC", "Đất công trình phòng, chống thiên tai", "#FFAAAA"),
            LandTypeInfo("84", "DDD", "Đất có di tích lịch sử - văn hóa, danh lam thắng cảnh, di sản thiên nhiên", "#FFAAA0"),
            LandTypeInfo("85", "DRA", "Đất công trình xử lý chất thải", "#CDAACD"),
            LandTypeInfo("66", "DNL", "Đất công trình năng lượng, chiếu sáng công cộng", "#FFAAA0"),
            LandTypeInfo("67", "DBV", "Đất công trình hạ tầng bưu chính, viễn thông, CNTT", "#FFAAA0"),
            LandTypeInfo("81", "DCH", "Đất chợ dân sinh, chợ đầu mối", "#FFAAA0"),
            LandTypeInfo("70", "DKV", "Đất khu vui chơi, giải trí công cộng, sinh hoạt cộng đồng", "#FFAAA0"),
            LandTypeInfo("87", "TON", "Đất tôn giáo", "#FFAAA0"),
            LandTypeInfo("88", "TIN", "Đất tín ngưỡng", "#FFAAA0"),
            LandTypeInfo("89", "NTD", "Đất nghĩa trang, nhà tang lễ, cơ sở hỏa táng; đất cơ sở lưu trữ tro cốt", "#D2D2D2"),
            LandTypeInfo("90", "TVC", "Đất có mặt nước chuyên dùng", "#B4FFFF"),
            LandTypeInfo("92", "MNC", "Đất có mặt nước chuyên dùng dạng ao, hồ, đầm, phá", "#B4FFFF"),
            LandTypeInfo("91", "SON", "Đất có mặt nước dạng sông, ngòi, kênh, rạch, suối", "#A0FFFF"),
            LandTypeInfo("93", "PNK", "Đất phi nông nghiệp khác", "#FFAAA0"),
            LandTypeInfo("97", "CSD", "Nhóm đất chưa sử dụng", "#FFFFFE"),
            LandTypeInfo("105", "CGT", "Đất do Nhà nước thu hồi chưa giao, chưa cho thuê", "#FFFFFE"),
            LandTypeInfo("98", "BCS", "Đất bằng chưa sử dụng", "#FFFFFE"),
            LandTypeInfo("99", "DCS", "Đất đồi núi chưa sử dụng", "#FFFFFE"),
            LandTypeInfo("100", "NCS", "Núi đá không có rừng cây", "#E6E6C8"),
            LandTypeInfo("101", "MCS", "Đất có mặt nước chưa sử dụng", "#B4FFFF")
        )
    }

    private val landMapTt08: Map<String, LandTypeInfo> by lazy {
        buildMap {
            _landTypesTt08.forEach { item ->
                put(item.code.uppercase(), item)
                if (!containsKey(item.id)) put(item.id, item)
                put(removeAccents(item.vn).uppercase(), item)
            }
        }
    }

    fun getLandTypesTt08(): List<LandTypeInfo> = _landTypesTt08

    fun getLandTypeTt08ByCode(code: String): LandTypeInfo? {
        val clean = normalizeLookupKey(code)
        if (clean.isEmpty()) return null
        val nonAccent = removeAccents(clean)
        return landMapTt08[clean]
            ?: landMapTt08[clean.padStart(2, '0')]
            ?: landMapTt08[nonAccent]
            ?: _landTypesTt08.find { it.vn.contains(code.trim(), ignoreCase = true) }
    }

    // =========================================================================
    // PHẦN 5: BẢNG MÃ HIỆN TRẠNG RỪNG THEO TCVN 11565:2016 (21 NHÓM + BIẾN THỂ)
    // =========================================================================
    private val _forestTypesTcvn: List<ForestTypeInfo> by lazy {
        listOf(
            ForestTypeInfo("1", "NS", "Rừng nguyên sinh", hex = "#00734C"),
            ForestTypeInfo("2", "TXG", "Rừng gỗ tự nhiên núi đất giàu", hex = "#267300"),
            ForestTypeInfo("3", "TXB", "Rừng gỗ tự nhiên núi đất trung bình", hex = "#38A800"),
            ForestTypeInfo("4", "TXN", "Rừng gỗ tự nhiên núi đất nghèo", hex = "#55FF00"),
            ForestTypeInfo("5", "TXK", "Rừng gỗ tự nhiên núi đất nghèo kiệt", hex = "#A3FF73"),
            ForestTypeInfo("6", "TXP", "Rừng gỗ tự nhiên núi đất phục hồi", hex = "#D1FF73"),
            ForestTypeInfo("7", "RĐG", "Rừng gỗ tự nhiên núi đá (Giàu, TB, Nghèo, Phục hồi)", hex = "#73B273"),
            ForestTypeInfo("8", "RNM", "Rừng gỗ tự nhiên ngập nước (Ngập mặn, ngập phèn)", hex = "#00A884"),
            ForestTypeInfo("9", "TN", "Rừng tre nứa tự nhiên (Tre, Lồ ô, Nứa, Vầu...)", hex = "#73FFDF"),
            ForestTypeInfo("10", "HG", "Rừng hỗn giao gỗ - tre nứa", hex = "#00E6A9"),
            ForestTypeInfo("11", "CD", "Rừng cau dừa tự nhiên", hex = "#73DFFF"),
            ForestTypeInfo("12", "RTG", "Rừng trồng gỗ (Núi đất, núi đá, ngập nước)", hex = "#E69800"),
            ForestTypeInfo("13", "RTT", "Rừng trồng tre nứa, cau dừa, đặc sản", hex = "#FFD37F"),
            ForestTypeInfo("14", "DTR", "Đất đã trồng rừng nhưng chưa thành rừng", hex = "#FFEBAF"),
            ForestTypeInfo("15", "DT2", "Đất có cây gỗ tái sinh", hex = "#FFFF73"),
            ForestTypeInfo("16", "DT1", "Đất trống không có cây gỗ tái sinh", hex = "#FFFFBE"),
            ForestTypeInfo("17", "NĐ", "Núi đá không có cây", hex = "#CCCCCC"),
            ForestTypeInfo("18", "BC", "Bãi cát, bãi bồi ven biển / sông", hex = "#FFEBBE"),
            ForestTypeInfo("19", "NN", "Đất nông nghiệp (Trong quy hoạch lâm nghiệp)", hex = "#FFFFFF"),
            ForestTypeInfo("20", "MN", "Mặt nước (Sông, suối, ao, hồ)", hex = "#97DBF2"),
            ForestTypeInfo("21", "DK", "Đất khác (Đất ở, giao thông, công trình...)", hex = "#E1E1E1")
        )
    }

    private val forestMapTcvn: Map<String, ForestTypeInfo> by lazy {
        val byCode = _forestTypesTcvn.associateBy { it.code.uppercase() }
        buildMap {
            _forestTypesTcvn.forEach {
                put(it.code.uppercase(), it)
                put(it.id, it)
                put(removeAccents(it.code).uppercase(), it)
                put(removeAccents(it.vn).uppercase(), it)
            }
            fun alias(target: String, vararg keys: String) {
                val item = byCode[target] ?: return
                keys.forEach { k ->
                    put(k.uppercase(), item)
                    put(removeAccents(k).uppercase(), item)
                }
            }
            alias("NS", "NSD", "NSN")
            alias("TXG", "TXG1", "TXG2", "RLG", "NRLG", "LKG", "RKG")
            alias("TXB", "TXB1", "TXB2", "RLB", "NRLB", "LKB", "RKB")
            alias("TXN", "TXN1", "TXN2", "RLN", "NRLN", "LKN", "RKN")
            alias("TXK", "TXK1", "TXK2", "RLK", "NRLK", "LKK", "RKK")
            alias("TXP", "TXP1", "TXP2", "RLP", "NRLP", "LKP", "RKP")
            alias("RĐG", "RĐB", "RĐN", "RĐP", "RDG", "RDB", "RDN", "RDP", "TXDG", "TXDB", "TXDN", "TXDK", "TXDP")
            alias("RNM", "RNP", "NMG", "NMB", "NMN", "NMP", "NPG", "NPB", "NPN", "NPP", "RNN")
            alias("TN", "TRT", "LOO", "NUA", "VAU", "TLU", "TNK", "TND")
            alias("HG", "HG1", "HG2", "HGD")
            alias("CD", "CDD", "CDN", "CDC")
            alias("RTG", "RTĐ", "RTDG", "RTM", "RTP", "RTC", "TG", "RT", "RTGD", "TGD", "TGNN", "TGNM", "TGNP", "TGC", "RTNC")
            alias("RTT", "RTD", "RTK", "RTTN", "RTTND", "RTCD", "RTCDN", "RTCDC", "RTKD", "TTN", "TTND", "TCD", "TCDD", "TCDN", "TCDC")
            alias("DTR", "ĐTR", "ĐTĐ", "ĐTM", "DTRD", "DTRM", "DTRP", "DTRN", "DTRC")
            alias("DT2", "ĐT2", "DT2D", "DT2M", "DT2P", "DTTS")
            alias("DT1", "ĐT1", "DT1D", "DT1M", "DT1P")
            alias("NĐ", "ND")
            alias("BC", "BC1", "BC2")
            alias("NN", "DNN", "NND", "NNM", "NNP")
            alias("DK", "ĐK", "DKH", "DTK")
        }
    }

    fun getForestTypesTcvn(): List<ForestTypeInfo> = _forestTypesTcvn

    fun getForestTypeTcvnByCode(code: String): ForestTypeInfo? {
        val clean = normalizeLookupKey(code)
        if (clean.isEmpty()) return null
        val nonAccent = removeAccents(clean)
        // Nếu là chuỗi mã chữ (LDLR / Ký hiệu), tra trực tiếp bảng TCVN
        if (clean.toIntOrNull() == null) {
            return forestMapTcvn[clean]
                ?: forestMapTcvn[nonAccent]
                ?: _forestTypesTcvn.find { it.vn.contains(code.trim(), ignoreCase = true) }
        }
        // Nếu là số: ưu tiên quy đổi từ MALDLR TT16 -> LDLR -> TCVN nếu > 21, hoặc ID TCVN (1..21)
        val num = clean.toIntOrNull()
        if (num != null && num > 21) {
            val tt16 = getForestTypeTt16ByCode(clean)
            if (tt16 != null) {
                forestMapTcvn[tt16.code.uppercase()]?.let { return it }
            }
        }
        return forestMapTcvn[clean]
            ?: getForestTypeTt16ByCode(clean)?.let { forestMapTcvn[it.code.uppercase()] }
    }
}
