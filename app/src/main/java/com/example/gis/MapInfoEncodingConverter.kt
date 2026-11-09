package com.baoverung.app.gis

import java.nio.charset.Charset
import java.text.Normalizer
import java.util.LinkedList

/**
 * Standardized TCVN3 (ABC) & VNI to UTF-8/Unicode Converter for Forestry GIS.
 * Directly ported from vTools decompiled Converter Engine (`com.vn.geotech.vtools.Utility.Unicode`).
 * Uses `modifiedMask` (`LinkedList<Boolean>`) to guarantee single-pass conversion without double-replacement glitches.
 */
object MapInfoEncodingConverter {

    private val UNICODE_ENCODING = listOf(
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

    private val TCVN3_ENCODING = listOf(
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

    private val TCVN3_HIGH_PRIORITY = listOf(
        "Aµ", "A¶", "A·", "A¸", "A¹", "EÌ", "EÎ", "EÌ", "EÌ", "EÑ", "I—", "IØ", "IÜ", "IÌ", "IÞ", "Oß",
        "O¢", "Oá", "Oã", "O¤", "Uï", "Uñ", "Uò", "Uó", "Uô", "Yú", "Yû", "Yü", "Yý", "Yþ",
        "¡»", "¡¼", "¡½", "¡¾", "¡Æ", "¢Ç", "¢È", "¢É", "¢Ê", "¢Ë",
        "£Ò", "£Ó", "£Ô", "£Õ", "£Ö", "¤¥", "¤æ", "¤ç", "¤è", "¤é",
        "¥ê", "¥ë", "¥ì", "¥­", "¥®", "¦õ", "¦ö", "¦÷", "¦ø", "¦ù"
    )

    private val VNI_ENCODING = listOf(
        "AØ", "AÙ", "AÂ", "AÕ", "EØ", "EÙ", "EÂ", "Ì", "Í", "OØ", "OÙ", "OÂ", "OÕ", "UØ", "UÙ", "YÙ",
        "aø", "aù", "aâ", "aõ", "eø", "eù", "eâ", "ì", "í", "oø", "où", "oâ", "oõ", "uø", "uù", "yù",
        "AÊ", "aê", "Ñ", "ñ", "Ó", "ó", "UÕ", "uõ", "Ô", "ô", "Ö", "ö",
        // Lowercase 'ơ' with accents
        "AÏ", "aï", "AÛ", "aû", "AÁ", "aá", "AÀ", "aà", "AÅ", "aå", "AÃ", "aã", "AÄ", "aä",
        "AÉ", "aé", "AÈ", "aè", "AÚ", "aú", "AÜ", "aü", "AË", "aë",
        "EÏ", "eï", "EÛ", "eû", "EÕ", "eõ", "EÁ", "eá", "EÀ", "eà", "EÅ", "eå", "EÃ", "eã", "EÄ", "eä",
        "IĨ", "iĩ", "IỊ", "iị",
        "OÏ", "oï", "OÛ", "oû", "OÁ", "oá", "OÀ", "oà", "OÅ", "oå", "OÃ", "oã", "OÄ", "oä",
        "OÙ", "oú", "OØ", "oø", "OÛ", "oû", "OÕ", "oõ", "OÏ", "oï",
        "UÏ", "uï", "UÛ", "uû", "UÙ", "uú", "UØ", "uø", "UÛ", "uû", "UÕ", "uõ", "UÏ", "uï",
        "YØ", "yø", "YÏ", "yï", "YÛ", "yû", "YÕ", "yõ"
    )

    private val VNI_HIGH_PRIORITY = listOf(
        "AÀ", "AÁ", "AÂ", "AÃ", "AÈ", "AÉ", "AÊ", "AÚ", "AÕ", "AÙ",
        "EÀ", "EÁ", "EÂ", "EÃ", "EÕ", "EÙ", "OÀ", "OÁ", "OÂ", "OÃ",
        "OÙ", "UÕ", "UÙ", "YÕ", "YÙ", "aà", "aá", "aã", "aè", "aé",
        "aê", "aõ", "aù", "aú", "eà", "eá", "eâ", "eã", "eõ", "eù",
        "oà", "oá", "oâ", "oã", "où", "uõ", "uù", "yõ", "yù", "ÔÙ",
        "ÔØ", "ÔÛ", "ÔÕ", "ÔÏ", "ÖÕ", "ÖÙ", "ôï", "ôõ", "ôø",
        "ôù", "ôû", "öï", "öõ", "öø", "öù", "öû", "Ò", "Ó",
        "Ô", "ò", "ó", "ô", "ö"
    )

    fun stripMTextFormatting(input: String): String {
        if (input.isEmpty()) return ""
        var s = input
        s = s.replace(Regex("""\\f[^;]*;"""), "")
        s = s.replace(Regex("""\\[A-Za-z0-9]+\d*(?:\.\d+)?;"""), "")
        s = s.replace("""\P""", " ")
        s = s.replace("{", "").replace("}", "")
        return s.trim()
    }

    private fun isAlreadyUnicode(text: String): Boolean {
        for (ch in text) {
            val code = ch.code
            if (code in 0x0100..0x1EFF && code !in 0x0118..0x011B) {
                return true
            }
        }
        return false
    }

    private fun convertReplaceCharacters(
        sourceStr: String,
        searchStr: String,
        replaceStr: String,
        modifiedMask: LinkedList<Boolean>
    ): String {
        var str = sourceStr
        var idx = str.indexOf(searchStr, 0)
        while (idx >= 0) {
            val searchLen = searchStr.length
            var alreadyModified = false
            for (i in 0 until searchLen) {
                if (idx + i < modifiedMask.size && modifiedMask[idx + i]) {
                    alreadyModified = true
                    break
                }
            }
            if (!alreadyModified) {
                val sb = StringBuilder(str.substring(0, idx))
                sb.append(replaceStr)
                sb.append(str.substring(idx + searchLen))
                str = sb.toString()

                repeat(searchLen) {
                    if (idx < modifiedMask.size) modifiedMask.removeAt(idx)
                }
                for (i in 0 until replaceStr.length) {
                    modifiedMask.add(idx, true)
                }
                idx = str.indexOf(searchStr, idx + replaceStr.length)
            } else {
                idx = str.indexOf(searchStr, idx + searchLen)
            }
        }
        return str
    }

    private fun convertVniToUnicode(input: String): String {
        var str = input
        val modifiedMask = LinkedList<Boolean>()
        for (i in 0 until str.length) {
            modifiedMask.add(false)
        }

        for (highChar in VNI_HIGH_PRIORITY) {
            val idx = VNI_ENCODING.indexOf(highChar)
            if (idx >= 0 && idx < UNICODE_ENCODING.size) {
                val targetChar = UNICODE_ENCODING[idx]
                str = convertReplaceCharacters(str, highChar, targetChar, modifiedMask)
            }
        }

        for (i in 0 until VNI_ENCODING.size) {
            val srcChar = VNI_ENCODING[i]
            if (!VNI_HIGH_PRIORITY.contains(srcChar) && i < UNICODE_ENCODING.size) {
                val targetChar = UNICODE_ENCODING[i]
                str = convertReplaceCharacters(str, srcChar, targetChar, modifiedMask)
            }
        }
        return str
    }

    private fun convertTcvn3ToUnicode(input: String): String {
        var str = input
        val modifiedMask = LinkedList<Boolean>()
        for (i in 0 until str.length) {
            modifiedMask.add(false)
        }

        for (highChar in TCVN3_HIGH_PRIORITY) {
            val idx = TCVN3_ENCODING.indexOf(highChar)
            if (idx >= 0 && idx < UNICODE_ENCODING.size) {
                val targetChar = UNICODE_ENCODING[idx]
                str = convertReplaceCharacters(str, highChar, targetChar, modifiedMask)
            }
        }

        for (i in 0 until TCVN3_ENCODING.size) {
            val srcChar = TCVN3_ENCODING[i]
            if (!TCVN3_HIGH_PRIORITY.contains(srcChar) && i < UNICODE_ENCODING.size) {
                val targetChar = UNICODE_ENCODING[i]
                str = convertReplaceCharacters(str, srcChar, targetChar, modifiedMask)
            }
        }
        return str
    }

    fun decodeBytes(bytes: ByteArray): String {
        if (bytes.isEmpty()) return ""
        try {
            val utf8Candidate = String(bytes, Charsets.UTF_8).trim()
            if (utf8Candidate.isNotEmpty() && isAlreadyUnicode(utf8Candidate)) {
                return Normalizer.normalize(utf8Candidate, Normalizer.Form.NFC)
            }
        } catch (_: Throwable) {}

        // Enforce vTools' exact Cp1252 (Windows-1252) byte decoding
        val cp1252Str = String(bytes, Charset.forName("Cp1252")).trim()
        return decode(cp1252Str)
    }

    fun decode(input: String): String {
        if (input.isEmpty()) return ""
        val cleanInput = stripMTextFormatting(input)
        if (isAlreadyUnicode(cleanInput)) {
            return Normalizer.normalize(cleanInput, Normalizer.Form.NFC)
        }

        // 1. First run vTools VNI Converter
        val vniResult = convertVniToUnicode(cleanInput)
        if (isAlreadyUnicode(vniResult)) {
            return Normalizer.normalize(vniResult, Normalizer.Form.NFC)
        }

        // 2. Run vTools TCVN3 Converter
        val tcvnResult = convertTcvn3ToUnicode(cleanInput)
        return Normalizer.normalize(tcvnResult, Normalizer.Form.NFC)
    }

    fun decodeWithClassification(input: String, context: android.content.Context? = null): String {
        // Giữ nguyên vẹn bảng thuộc tính gốc từ file GIS, chỉ giải mã và sửa lỗi font chữ
        return decode(input)
    }
}
