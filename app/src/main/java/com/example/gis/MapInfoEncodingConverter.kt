package com.baoverung.app.gis

import java.nio.charset.Charset
import java.text.Normalizer

/**
 * Bộ chuyển đổi bảng mã tiếng Việt TCVN3 (ABC) & VNI-Windows sang Unicode dựng sẵn (UTF-8 NFC)
 * chuyên dụng cho dữ liệu thuộc tính và nhãn bản đồ Lâm nghiệp Việt Nam.
 */
object MapInfoEncodingConverter {

    private val UNICODE_TABLE = arrayOf(
        "À", "Á", "Â", "Ã", "È", "É", "Ê", "Ì", "Í", "Ò", "Ó", "Ô", "Õ", "Ù", "Ú", "Ý",
        "à", "á", "â", "ã", "è", "é", "ê", "ì", "í", "ò", "ó", "ô", "õ", "ù", "ú", "ý",
        "Ă", "ă", "Đ", "đ", "Ĩ", "ĩ", "Ũ", "ũ", "Ơ", "ơ", "Ư", "ư",
        "Ạ", "ạ", "Ả", "ả", "Ấ", "ấ", "Ầ", "ầ", "Ẩ", "ẩ", "Ẫ", "ẫ", "Ậ", "ậ",
        "Ắ", "ắ", "Ằ", "ằ", "Ẳ", "ẳ", "Ẵ", "ẵ", "Ặ", "ặ",
        "Ẹ", "ẹ", "Ẻ", "ẻ", "Ẽ", "ẽ", "Ế", "ế", "Ề", "ề", "Ể", "ể", "Ễ", "ễ", "Ệ", "ệ",
        "Ỉ", "ỉ", "Ị", "ị",
        "Ọ", "ọ", "Ỏ", "ỏ", "Ố", "ố", "Ồ", "ồ", "Ổ", "ổ", "Ỗ", "ỗ", "Ộ", "ộ",
        "Ớ", "ớ", "Ờ", "ờ", "Ở", "ở", "Ỡ", "ỡ", "Ợ", "ợ",
        "Ụ", "ụ", "Ủ", "ủ", "Ứ", "ứ", "Ừ", "ừ", "Ử", "ử", "Ữ", "ữ", "Ự", "ự",
        "Ỳ", "ỳ", "Ỵ", "ỵ", "Ỷ", "ỷ", "Ỹ", "ỹ"
    )

    private val TCVN3_TABLE = arrayOf(
        "Aµ", "A¸", "¢", "A·", "EÌ", "EÍ", "£", "I—", "IÍ", "Oß", "Oã", "¤", "O¢", "Uï", "Uó", "Yý",
        "µ", "¸", "©", "·", "Ì", "Í", "ª", "—", "Í", "ß", "ã", "«", "¢", "ï", "ó", "ý",
        "¡", "¨", "§", "®", "IÜ", "Ü", "Uò", "ò", "¥", "¬", "¦", "­",
        "A¹", "¹", "A¶", "¶", "¢Ê", "Ê", "¢Ç", "Ç", "¢È", "È", "¢É", "É", "¢Ë", "Ë",
        "¡¾", "¾", "¡»", "»", "¡¼", "¼", "¡½", "½", "¡Æ", "Æ",
        "EÑ", "Ñ", "EÎ", "Î", "EÌ", "Ì", "£Õ", "Õ", "£Ò", "Ò", "£Ó", "Ó", "£Ô", "Ô", "£Ö", "Ö",
        "IØ", "Ø", "IÞ", "Þ",
        "O¤", "¤", "Oá", "á", "¤è", "è", "¤¥", "¥", "¤æ", "æ", "¤ç", "ç", "¤é", "é",
        "¥­", "­", "¥ê", "ê", "¥ë", "ë", "¥ì", "ì", "¥®", "®",
        "Uô", "ô", "Uñ", "ñ", "¦ø", "ø", "¦õ", "õ", "¦ö", "ö", "¦÷", "÷", "¦ù", "ù",
        "Yú", "ú", "Yþ", "þ", "Yû", "û", "Yü", "ü"
    )

    private val TCVN3_COMPOUND_PRIORITY = setOf(
        "Aµ", "A¶", "A·", "A¸", "A¹", "EÌ", "EÎ", "EÑ", "I—", "IØ", "IÜ", "IÌ", "IÞ", "Oß",
        "O¢", "Oá", "Oã", "O¤", "Uï", "Uñ", "Uò", "Uó", "Uô", "Yú", "Yû", "Yü", "Yý", "Yþ",
        "¡»", "¡¼", "¡½", "¡¾", "¡Æ", "¢Ç", "¢È", "¢É", "¢Ê", "¢Ë",
        "£Ò", "£Ó", "£Ô", "£Õ", "£Ö", "¤¥", "¤æ", "¤ç", "¤è", "¤é",
        "¥ê", "¥ë", "¥ì", "¥­", "¥®", "¦õ", "¦ö", "¦÷", "¦ø", "¦ù"
    )

    private val VNI_TABLE = arrayOf(
        "AØ", "AÙ", "AÂ", "AÕ", "EØ", "EÙ", "EÂ", "Ì", "Í", "OØ", "OÙ", "OÂ", "OÕ", "UØ", "UÙ", "YÙ",
        "aø", "aù", "aâ", "aõ", "eø", "eù", "eâ", "ì", "í", "oø", "où", "oâ", "oõ", "uø", "uù", "yù",
        "AÊ", "aê", "Ñ", "ñ", "Ó", "ó", "UÕ", "uõ", "Ô", "ô", "Ö", "ö",
        "AÏ", "aï", "AÛ", "aû", "AÁ", "aá", "AÀ", "aà", "AÅ", "aå", "AÃ", "aã", "AÄ", "aä",
        "AÉ", "aé", "AÈ", "aè", "AÚ", "aú", "AÜ", "aü", "AË", "aë",
        "EÏ", "eï", "EÛ", "eû", "EÕ", "eõ", "EÁ", "eá", "EÀ", "eà", "EÅ", "eå", "EÃ", "eã", "EÄ", "eä",
        "IĨ", "iĩ", "IỊ", "iị",
        "OÏ", "oï", "OÛ", "oû", "OÁ", "oá", "OÀ", "oà", "OÅ", "oå", "OÃ", "oã", "OÄ", "oä",
        "OÙ", "oú", "OØ", "oø", "OÛ", "oû", "OÕ", "oõ", "OÏ", "oï",
        "UÏ", "uï", "UÛ", "uû", "UÙ", "uú", "UØ", "uø", "UÛ", "uû", "UÕ", "uõ", "UÏ", "uï",
        "YØ", "yø", "YÏ", "yï", "YÛ", "yû", "YÕ", "yõ"
    )

    private val VNI_COMPOUND_PRIORITY = setOf(
        "AÀ", "AÁ", "AÂ", "AÃ", "AÈ", "AÉ", "AÊ", "AÚ", "AÕ", "AÙ",
        "EÀ", "EÁ", "EÂ", "EÃ", "EÕ", "EÙ", "OÀ", "OÁ", "OÂ", "OÃ",
        "OÙ", "UÕ", "UÙ", "YÕ", "YÙ", "aà", "aá", "aã", "aè", "aé",
        "aê", "aõ", "aù", "aú", "eà", "eá", "eâ", "eã", "eõ", "eù",
        "oà", "oá", "oâ", "oã", "où", "uõ", "uù", "yõ", "yù", "ÔÙ",
        "ÔØ", "ÔÛ", "ÔÕ", "ÔÏ", "ÖÕ", "ÖÙ", "ôï", "ôõ", "ôø",
        "ôù", "ôû", "öï", "öõ", "öø", "öù", "öû", "Ò", "Ó",
        "Ô", "ò", "ó", "ô", "ö"
    )

    private data class OrderedRule(val sourceToken: String, val unicodeGlyph: String)

    private val orderedVniRules: List<OrderedRule> by lazy {
        val list = ArrayList<OrderedRule>(VNI_TABLE.size + 16)
        for (token in VNI_COMPOUND_PRIORITY) {
            val idx = VNI_TABLE.indexOf(token)
            if (idx in UNICODE_TABLE.indices) {
                list.add(OrderedRule(token, UNICODE_TABLE[idx]))
            }
        }
        for (i in VNI_TABLE.indices) {
            val token = VNI_TABLE[i]
            if (!VNI_COMPOUND_PRIORITY.contains(token) && i in UNICODE_TABLE.indices) {
                list.add(OrderedRule(token, UNICODE_TABLE[i]))
            }
        }
        list
    }

    private val orderedTcvn3Rules: List<OrderedRule> by lazy {
        val list = ArrayList<OrderedRule>(TCVN3_TABLE.size + 16)
        for (token in TCVN3_COMPOUND_PRIORITY) {
            val idx = TCVN3_TABLE.indexOf(token)
            if (idx in UNICODE_TABLE.indices) {
                list.add(OrderedRule(token, UNICODE_TABLE[idx]))
            }
        }
        for (i in TCVN3_TABLE.indices) {
            val token = TCVN3_TABLE[i]
            if (!TCVN3_COMPOUND_PRIORITY.contains(token) && i in UNICODE_TABLE.indices) {
                list.add(OrderedRule(token, UNICODE_TABLE[i]))
            }
        }
        list
    }

    private val KNOWN_UNICODE_VIETNAMESE = setOf(
        "Tên", "Góc xoay", "Mô tả", "Nhãn", "Lớp", "Độ cao"
    )

    fun stripMTextFormatting(input: String): String {
        if (input.isEmpty()) return ""
        if (!input.contains('\\') && !input.contains('{') && !input.contains('}')) {
            return input.trim()
        }
        var s = input
        s = s.replace(Regex("""\\f[^;]*;"""), "")
        s = s.replace(Regex("""\\[A-Za-z0-9]+\d*(?:\.\d+)?;"""), "")
        s = s.replace("""\P""", " ")
        s = s.replace("{", "").replace("}", "")
        return s.trim()
    }

    private fun isAlreadyUnicode(text: String): Boolean {
        if (text in KNOWN_UNICODE_VIETNAMESE || KNOWN_UNICODE_VIETNAMESE.any { text.contains(it) }) {
            return true
        }
        for (ch in text) {
            val code = ch.code
            if (code in 0x0100..0x1EFF && code !in 0x0118..0x011B) {
                return true
            }
        }
        return false
    }

    /**
     * Thực hiện thay thế một lượt (single-pass segment replacement) dùng mảng đánh dấu phân đoạn
     * để các ký tự đã chuyển sang Unicode không bị thay thế chồng chéo.
     */
    private fun applyOrderedRules(input: String, rules: List<OrderedRule>): String {
        var current = input
        var lockedFlags = BooleanArray(current.length)

        for (rule in rules) {
            val pattern = rule.sourceToken
            val replacement = rule.unicodeGlyph
            val patLen = pattern.length
            if (patLen == 0) continue

            var searchPos = current.indexOf(pattern, 0)
            while (searchPos >= 0) {
                var isLocked = false
                for (offset in 0 until patLen) {
                    if (searchPos + offset < lockedFlags.size && lockedFlags[searchPos + offset]) {
                        isLocked = true
                        break
                    }
                }

                if (!isLocked) {
                    val repLen = replacement.length
                    val nextStr = buildString(current.length - patLen + repLen) {
                        append(current, 0, searchPos)
                        append(replacement)
                        append(current, searchPos + patLen, current.length)
                    }
                    val nextFlags = BooleanArray(nextStr.size)
                    System.arraycopy(lockedFlags, 0, nextFlags, 0, searchPos)
                    for (k in 0 until repLen) {
                        nextFlags[searchPos + k] = true
                    }
                    val tailCount = lockedFlags.size - (searchPos + patLen)
                    if (tailCount > 0) {
                        System.arraycopy(lockedFlags, searchPos + patLen, nextFlags, searchPos + repLen, tailCount)
                    }
                    current = nextStr
                    lockedFlags = nextFlags
                    searchPos = current.indexOf(pattern, searchPos + repLen)
                } else {
                    searchPos = current.indexOf(pattern, searchPos + patLen)
                }
            }
        }
        return current
    }

    private val Int.size: Int get() = this
    private val String.size: Int get() = this.length

    private fun hasVniCompoundPattern(text: String): Boolean {
        for (token in VNI_COMPOUND_PRIORITY) {
            if (token.length >= 2 && text.contains(token)) {
                return true
            }
        }
        return false
    }

    private fun isValidMultiByteUtf8(bytes: ByteArray, len: Int): Boolean {
        var i = 0
        var hasMultiByte = false
        while (i < len) {
            val b = bytes[i].toInt() and 0xFF
            if (b < 0x80) {
                i++
            } else if ((b and 0xE0) == 0xC0) {
                if (b < 0xC2 || i + 1 >= len) return false
                val b1 = bytes[i + 1].toInt() and 0xFF
                if ((b1 and 0xC0) != 0x80) return false
                hasMultiByte = true
                i += 2
            } else if ((b and 0xF0) == 0xE0) {
                if (i + 2 >= len) return false
                val b1 = bytes[i + 1].toInt() and 0xFF
                val b2 = bytes[i + 2].toInt() and 0xFF
                if ((b1 and 0xC0) != 0x80 || (b2 and 0xC0) != 0x80) return false
                hasMultiByte = true
                i += 3
            } else if ((b and 0xF8) == 0xF0) {
                if (i + 3 >= len) return false
                val b1 = bytes[i + 1].toInt() and 0xFF
                val b2 = bytes[i + 2].toInt() and 0xFF
                val b3 = bytes[i + 3].toInt() and 0xFF
                if ((b1 and 0xC0) != 0x80 || (b2 and 0xC0) != 0x80 || (b3 and 0xC0) != 0x80) return false
                hasMultiByte = true
                i += 4
            } else {
                return false
            }
        }
        return hasMultiByte
    }

    fun decodeBytes(bytes: ByteArray): String {
        if (bytes.isEmpty()) return ""
        var effectiveLen = bytes.size
        while (effectiveLen > 0 && (bytes[effectiveLen - 1] == 0.toByte() || bytes[effectiveLen - 1] == 0x20.toByte())) {
            effectiveLen--
        }
        if (effectiveLen == 0) return ""

        try {
            if (isValidMultiByteUtf8(bytes, effectiveLen)) {
                val utf8Candidate = String(bytes, 0, effectiveLen, Charsets.UTF_8).trim()
                if (utf8Candidate.isNotEmpty() && !utf8Candidate.contains('\uFFFD')) {
                    return Normalizer.normalize(utf8Candidate, Normalizer.Form.NFC)
                }
            }
        } catch (_: Throwable) {}

        val cp1252Str = String(bytes, 0, effectiveLen, Charset.forName("windows-1252")).trim()
        return decode(cp1252Str)
    }

    fun decode(input: String): String {
        if (input.isEmpty()) return ""
        val cleanInput = stripMTextFormatting(input)
        if (cleanInput.none { it.code >= 0x80 }) return cleanInput
        if (isAlreadyUnicode(cleanInput)) {
            return Normalizer.normalize(cleanInput, Normalizer.Form.NFC)
        }

        if (hasVniCompoundPattern(cleanInput)) {
            val vniResult = applyOrderedRules(cleanInput, orderedVniRules)
            return Normalizer.normalize(vniResult, Normalizer.Form.NFC)
        }

        val tcvnResult = applyOrderedRules(cleanInput, orderedTcvn3Rules)
        return Normalizer.normalize(tcvnResult, Normalizer.Form.NFC)
    }

    fun decodeWithClassification(input: String, context: android.content.Context? = null): String {
        return decode(input)
    }
}
