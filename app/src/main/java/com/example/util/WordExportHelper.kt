package com.baoverung.app.util

import android.content.Context
import android.media.MediaScannerConnection
import android.util.Log
import com.baoverung.app.data.local.entity.DailyJournalEntity
import com.baoverung.app.data.local.entity.FloraFaunaLogEntity
import com.baoverung.app.data.local.entity.NaturalImpactLogEntity
import com.baoverung.app.data.local.entity.PatrolLogEntity
import com.baoverung.app.data.local.entity.PolygonEntity
import com.baoverung.app.data.local.entity.TrackLogEntity
import com.baoverung.app.data.local.entity.WaypointEntity
import com.baoverung.app.gis.CoordinateSystemConverter
import com.baoverung.app.gis.CoordinateSystemConverter.toNonAccent
import org.apache.poi.xwpf.usermodel.*
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.*
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

object WordExportHelper {

    private const val TAG = "WordExportHelper"

    fun getExportDirectory(context: Context): File {
        return try {
            val publicDir = File(android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOCUMENTS), "BaoVeRung")
            if (publicDir.exists() || publicDir.mkdirs()) {
                publicDir
            } else {
                val appDir = File(context.getExternalFilesDir(android.os.Environment.DIRECTORY_DOCUMENTS), "BaoVeRung")
                if (!appDir.exists()) appDir.mkdirs()
                appDir
            }
        } catch (e: Throwable) {
            Log.e(TAG, "Error resolving export dir: ${e.message}")
            val fallbackDir = File(context.filesDir, "BaoVeRung")
            if (!fallbackDir.exists()) fallbackDir.mkdirs()
            fallbackDir
        }
    }

    private fun joinNonBlank(sep: String, vararg parts: String?): String =
        parts.mapNotNull { it?.trim()?.takeIf(String::isNotEmpty) }.joinToString(sep)

    private fun formatCompartmentSubPlot(tk: String, kh: String, lo: String): String =
        listOfNotNull(
            tk.trim().takeIf { it.isNotEmpty() }?.let { "TK $it" },
            kh.trim().takeIf { it.isNotEmpty() }?.let { "Khoảnh $it" },
            lo.trim().takeIf { it.isNotEmpty() }?.let { "Lô $it" }
        ).joinToString(", ")

    private fun formatAreaAndHa(areaText: String, areaHa: Double): String {
        val textClean = areaText.trim()
        val haText = if (areaHa > 0.0) "$areaHa ha" else ""
        return when {
            textClean.isNotEmpty() && haText.isNotEmpty() && !textClean.contains("ha", ignoreCase = true) -> "$textClean ($haText)"
            textClean.isNotEmpty() -> textClean
            else -> haText
        }
    }

    private fun resolveCoordinateSystem(context: Context, systemName: String): com.baoverung.app.gis.CoordinateSystem {
        if (CoordinateSystemConverter.SYSTEMS.isEmpty()) {
            CoordinateSystemConverter.initialize(context)
        }
        return CoordinateSystemConverter.SYSTEMS.find { it.name == systemName || it.id == systemName }
            ?: CoordinateSystemConverter.SYSTEMS.firstOrNull()
            ?: CoordinateSystemConverter.getActiveSystem(systemName.replace("VN-2000", "VN2000"))
    }

    private data class DocFieldRow(
        val label: String,
        val value: String,
        val valueItalic: Boolean = false,
        val omitIfBlank: Boolean = false
    )

    private data class DocSection(
        val heading: String,
        val rows: List<DocFieldRow>
    )

    private fun summarizeAttachments(photoPath: String?, mapExtractPdfPath: String): String {
        val photoCount = photoPath?.split("|")?.count { it.trim().isNotEmpty() } ?: 0
        val extractNames = mapExtractPdfPath.split("|")
            .mapNotNull { raw -> raw.trim().takeIf { it.isNotEmpty() }?.let { File(it).name } }
        return joinNonBlank(
            " | ",
            if (photoCount > 0) "$photoCount ảnh hiện trường" else null,
            if (extractNames.isNotEmpty()) "Sơ đồ trích lục: ${extractNames.joinToString(", ")}" else null
        )
    }

    private fun stylePoiTableBordersAndMargins(table: XWPFTable) {
        runCatching {
            table.setWidth("9355")
            table.setCellMargins(70, 120, 70, 120)
            table.setTopBorder(XWPFTable.XWPFBorderType.SINGLE, 6, 0, "475569")
            table.setBottomBorder(XWPFTable.XWPFBorderType.SINGLE, 6, 0, "475569")
            table.setLeftBorder(XWPFTable.XWPFBorderType.SINGLE, 6, 0, "475569")
            table.setRightBorder(XWPFTable.XWPFBorderType.SINGLE, 6, 0, "475569")
            table.setInsideHBorder(XWPFTable.XWPFBorderType.SINGLE, 4, 0, "CBD5E1")
            table.setInsideVBorder(XWPFTable.XWPFBorderType.SINGLE, 4, 0, "CBD5E1")
        }
    }

    private fun stylePoiSummaryTable(table: XWPFTable, headerBg: String = "E2E8F0") {
        stylePoiTableBordersAndMargins(table)
        runCatching {
            table.getRow(0)?.tableCells?.forEach { cell ->
                cell.color = headerBg
            }
        }
    }

    private fun addProfessionalHeader(
        document: XWPFDocument,
        titleText: String,
        unitName: String = "",
        departmentName: String = "",
        subTitleText: String = "CỘNG HÒA XÃ HỘI CHỦ NGHĨA VIỆT NAM\nĐộc lập - Tự do - Hạnh phúc"
    ) {
        val headerTable = document.createTable(1, 2)
        headerTable.removeBorders()

        val leftCell = headerTable.getRow(0).getCell(0)
        val lp = leftCell.paragraphs.firstOrNull() ?: leftCell.addParagraph()
        lp.alignment = ParagraphAlignment.CENTER
        val finalUnit = unitName.trim().uppercase()
        val finalDept = departmentName.trim()
        if (finalUnit.isNotEmpty()) {
            val lr = lp.createRun()
            lr.fontFamily = "Times New Roman"
            lr.fontSize = 11
            lr.isBold = true
            lr.setText(finalUnit)
            if (finalDept.isNotEmpty()) lr.addBreak()
        }
        if (finalDept.isNotEmpty()) {
            val lr2 = lp.createRun()
            lr2.fontFamily = "Times New Roman"
            lr2.fontSize = 10
            lr2.setText(finalDept)
        }
        if (finalUnit.isNotEmpty() || finalDept.isNotEmpty()) {
            val lrSep = lp.createRun()
            lrSep.fontFamily = "Times New Roman"
            lrSep.fontSize = 9
            lrSep.addBreak()
            lrSep.setText("───────────────")
        }

        val rightCell = headerTable.getRow(0).getCell(1)
        val rp = rightCell.paragraphs.firstOrNull() ?: rightCell.addParagraph()
        rp.alignment = ParagraphAlignment.CENTER
        val rr = rp.createRun()
        rr.fontFamily = "Times New Roman"
        rr.fontSize = 11
        rr.isBold = true
        subTitleText.split("\n").forEachIndexed { idx, line ->
            if (idx > 0) rr.addBreak()
            rr.setText(line)
        }
        rr.addBreak()
        val rrSep = rp.createRun()
        rrSep.fontFamily = "Times New Roman"
        rrSep.fontSize = 9
        rrSep.setText("─────────────────────")

        val titleP = document.createParagraph()
        titleP.alignment = ParagraphAlignment.CENTER
        val titleRun = titleP.createRun()
        titleRun.isBold = true
        titleRun.fontSize = 15
        titleRun.fontFamily = "Times New Roman"
        titleRun.addBreak()
        titleRun.setText(titleText.uppercase())
        titleRun.addBreak()
    }

    private fun addReporterInfo(document: XWPFDocument, officerName: String, unitName: String, departmentName: String = "", systemName: String, email: String = "", phone: String = "") {
        val info = document.createParagraph()
        info.createRun().apply {
            fontSize = 11
            fontFamily = "Times New Roman"
            if (officerName.isNotBlank()) {
                setText("Cán bộ báo cáo / Trưởng đoàn: $officerName")
                addBreak()
            }
            if (unitName.isNotBlank()) {
                setText("Đơn vị công tác: $unitName")
                addBreak()
            }
            if (departmentName.isNotBlank()) {
                setText("Bộ phận: $departmentName")
                addBreak()
            }
            if (email.isNotBlank()) {
                setText("Email liên hệ: $email")
                addBreak()
            }
            if (phone.isNotBlank()) {
                setText("Số điện thoại: $phone")
                addBreak()
            }
            setText("Hệ tọa độ trích xuất: $systemName")
            addBreak()
            setText("Thời điểm lập báo cáo: ${SimpleDateFormat("HH:mm:ss 'ngày' dd/MM/yyyy", Locale.getDefault()).format(Date())}")
        }
        document.createParagraph().createRun().addBreak()
    }

    /**
     * Trình dựng gói OOXML (.docx) thuần Kotlin sử dụng ZipOutputStream,
     * đảm bảo file .docx luôn hợp lệ và mở được trên Word / Google Docs / WPS Office
     * kể cả khi Apache POI gặp lỗi runtime trên Android.
     */
    private class OoxmlDocBuilder {
        private val body = StringBuilder()
        private val mediaEntries = mutableListOf<Triple<String, String, ByteArray>>() // (rId, media/sig_N.png, bytes)
        private var nextMediaIdx = 1
        private var nextDocPrId = 1

        private fun sanitizeXmlText(input: String): String {
            val sb = StringBuilder(input.length)
            for (ch in input) {
                val code = ch.code
                val valid = code == 0x9 || code == 0xA || code == 0xD ||
                    (code in 0x20..0xD7FF) || (code in 0xE000..0xFFFD)
                if (!valid) continue
                when (ch) {
                    '&' -> sb.append("&amp;")
                    '<' -> sb.append("&lt;")
                    '>' -> sb.append("&gt;")
                    '"' -> sb.append("&quot;")
                    '\'' -> sb.append("&apos;")
                    else -> sb.append(ch)
                }
            }
            return sb.toString()
        }

        private fun buildRunXml(
            text: String,
            bold: Boolean = false,
            italic: Boolean = false,
            fontSizePt: Int = 13,
            colorHex: String? = null
        ): String {
            val halfPts = fontSizePt * 2
            val lines = text.split("\n")
            val sb = StringBuilder()
            sb.append("<w:r><w:rPr>")
            sb.append("<w:rFonts w:ascii=\"Times New Roman\" w:hAnsi=\"Times New Roman\" w:cs=\"Times New Roman\"/>")
            if (bold) sb.append("<w:b/><w:bCs/>")
            if (italic) sb.append("<w:i/><w:iCs/>")
            if (!colorHex.isNullOrBlank()) sb.append("<w:color w:val=\"").append(colorHex).append("\"/>")
            sb.append("<w:sz w:val=\"").append(halfPts).append("\"/><w:szCs w:val=\"").append(halfPts).append("\"/>")
            sb.append("</w:rPr>")
            lines.forEachIndexed { idx, line ->
                if (idx > 0) sb.append("<w:br/>")
                sb.append("<w:t xml:space=\"preserve\">").append(sanitizeXmlText(line)).append("</w:t>")
            }
            sb.append("</w:r>")
            return sb.toString()
        }

        fun addParagraph(
            text: String = "",
            bold: Boolean = false,
            italic: Boolean = false,
            fontSizePt: Int = 13,
            align: String = "left",
            spaceBefore: Int = 0,
            spaceAfter: Int = 80,
            colorHex: String? = null
        ) {
            body.append("<w:p><w:pPr>")
            if (align != "left") {
                body.append("<w:jc w:val=\"").append(align).append("\"/>")
            }
            body.append("<w:spacing w:before=\"").append(spaceBefore).append("\" w:after=\"").append(spaceAfter).append("\"/>")
            body.append("</w:pPr>")
            if (text.isNotEmpty()) {
                body.append(buildRunXml(text, bold = bold, italic = italic, fontSizePt = fontSizePt, colorHex = colorHex))
            }
            body.append("</w:p>")
        }

        fun addSectionHeading(title: String) {
            body.append("<w:p><w:pPr>")
            body.append("<w:keepNext/>")
            body.append("<w:pBdr><w:bottom w:val=\"single\" w:sz=\"4\" w:space=\"2\" w:color=\"94A3B8\"/></w:pBdr>")
            body.append("<w:spacing w:before=\"150\" w:after=\"60\"/>")
            body.append("</w:pPr>")
            body.append(buildRunXml(title, bold = true, fontSizePt = 12, colorHex = "1E3A5F"))
            body.append("</w:p>")
        }

        fun addProfessionalHeader(
            titleText: String,
            unitName: String = "",
            departmentName: String = "",
            subTitleText: String = "CỘNG HÒA XÃ HỘI CHỦ NGHĨA VIỆT NAM\nĐộc lập - Tự do - Hạnh phúc"
        ) {
            val finalUnit = unitName.trim().uppercase()
            val finalDept = departmentName.trim()
            body.append("<w:tbl><w:tblPr><w:tblW w:w=\"9355\" w:type=\"dxa\"/>")
            body.append("<w:tblBorders>")
            listOf("top", "left", "bottom", "right", "insideH", "insideV").forEach { edge ->
                body.append("<w:").append(edge).append(" w:val=\"none\" w:sz=\"0\" w:space=\"0\" w:color=\"auto\"/>")
            }
            body.append("</w:tblBorders></w:tblPr>")
            body.append("<w:tblGrid><w:gridCol w:w=\"4300\"/><w:gridCol w:w=\"5055\"/></w:tblGrid>")
            body.append("<w:tr>")
            // Left cell: Đơn vị
            body.append("<w:tc><w:tcPr><w:tcW w:w=\"4300\" w:type=\"dxa\"/></w:tcPr>")
            if (finalUnit.isNotEmpty()) {
                body.append("<w:p><w:pPr><w:jc w:val=\"center\"/><w:spacing w:before=\"0\" w:after=\"30\"/></w:pPr>")
                body.append(buildRunXml(finalUnit, bold = true, fontSizePt = 11))
                body.append("</w:p>")
            }
            if (finalDept.isNotEmpty()) {
                body.append("<w:p><w:pPr><w:jc w:val=\"center\"/><w:spacing w:before=\"0\" w:after=\"30\"/></w:pPr>")
                body.append(buildRunXml(finalDept, bold = false, fontSizePt = 10))
                body.append("</w:p>")
            }
            if (finalUnit.isNotEmpty() || finalDept.isNotEmpty()) {
                body.append("<w:p><w:pPr><w:jc w:val=\"center\"/><w:spacing w:before=\"0\" w:after=\"20\"/></w:pPr>")
                body.append(buildRunXml("───────────────", bold = false, fontSizePt = 9))
                body.append("</w:p>")
            } else {
                body.append("<w:p/>")
            }
            body.append("</w:tc>")
            // Right cell: Quốc hiệu - Tiêu ngữ
            body.append("<w:tc><w:tcPr><w:tcW w:w=\"5055\" w:type=\"dxa\"/></w:tcPr>")
            val subLines = subTitleText.split("\n")
            subLines.forEachIndexed { idx, line ->
                body.append("<w:p><w:pPr><w:jc w:val=\"center\"/><w:spacing w:before=\"0\" w:after=\"30\"/></w:pPr>")
                body.append(buildRunXml(line, bold = true, fontSizePt = if (idx == 0) 11 else 12))
                body.append("</w:p>")
            }
            body.append("<w:p><w:pPr><w:jc w:val=\"center\"/><w:spacing w:before=\"0\" w:after=\"20\"/></w:pPr>")
            body.append(buildRunXml("─────────────────────", bold = false, fontSizePt = 9))
            body.append("</w:p>")
            body.append("</w:tc>")
            body.append("</w:tr></w:tbl>")

            addParagraph("", fontSizePt = 11, spaceBefore = 0, spaceAfter = 40)
            addParagraph(titleText.uppercase(), bold = true, fontSizePt = 15, align = "center", spaceBefore = 100, spaceAfter = 100)
        }

        fun addReporterInfo(
            officerName: String,
            unitName: String,
            departmentName: String = "",
            systemName: String,
            email: String = "",
            phone: String = ""
        ) {
            val lines = mutableListOf<String>()
            if (officerName.isNotBlank()) lines.add("Cán bộ báo cáo / Trưởng đoàn: $officerName")
            if (unitName.isNotBlank()) lines.add("Đơn vị công tác: $unitName")
            if (departmentName.isNotBlank()) lines.add("Bộ phận: $departmentName")
            if (email.isNotBlank()) lines.add("Email liên hệ: $email")
            if (phone.isNotBlank()) lines.add("Số điện thoại: $phone")
            lines.add("Hệ tọa độ trích xuất: $systemName")
            lines.add("Thời điểm lập báo cáo: ${SimpleDateFormat("HH:mm:ss 'ngày' dd/MM/yyyy", Locale.getDefault()).format(Date())}")
            addParagraph(lines.joinToString("\n"), fontSizePt = 11, spaceBefore = 0, spaceAfter = 120)
        }

        data class TableCellSpec(
            val text: String,
            val bold: Boolean = false,
            val align: String = "left"
        )

        fun addBorderedTable(colWidthsDxa: List<Int>, rows: List<List<TableCellSpec>>, fontSizePt: Int = 10) {
            val totalWidth = colWidthsDxa.sum()
            body.append("<w:tbl><w:tblPr><w:tblW w:w=\"").append(totalWidth).append("\" w:type=\"dxa\"/>")
            body.append("<w:tblBorders>")
            listOf("top", "left", "bottom", "right").forEach { edge ->
                body.append("<w:").append(edge).append(" w:val=\"single\" w:sz=\"6\" w:space=\"0\" w:color=\"475569\"/>")
            }
            listOf("insideH", "insideV").forEach { edge ->
                body.append("<w:").append(edge).append(" w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"CBD5E1\"/>")
            }
            body.append("</w:tblBorders>")
            body.append("<w:tblCellMar><w:top w:w=\"65\" w:type=\"dxa\"/><w:left w:w=\"115\" w:type=\"dxa\"/><w:bottom w:w=\"65\" w:type=\"dxa\"/><w:right w:w=\"115\" w:type=\"dxa\"/></w:tblCellMar>")
            body.append("</w:tblPr>")
            body.append("<w:tblGrid>")
            colWidthsDxa.forEach { w -> body.append("<w:gridCol w:w=\"").append(w).append("\"/>") }
            body.append("</w:tblGrid>")

            rows.forEachIndexed { rIdx, row ->
                body.append("<w:tr>")
                colWidthsDxa.forEachIndexed { cIdx, width ->
                    val cell = row.getOrNull(cIdx) ?: TableCellSpec("")
                    body.append("<w:tc><w:tcPr><w:tcW w:w=\"").append(width).append("\" w:type=\"dxa\"/>")
                    if (rIdx == 0 && cell.bold) {
                        body.append("<w:shd w:val=\"clear\" w:color=\"auto\" w:fill=\"E2E8F0\"/>")
                    }
                    body.append("</w:tcPr>")
                    val lines = cell.text.ifEmpty { "" }.split("\n")
                    lines.forEach { line ->
                        body.append("<w:p><w:pPr>")
                        if (cell.align != "left") {
                            body.append("<w:jc w:val=\"").append(cell.align).append("\"/>")
                        }
                        body.append("<w:spacing w:before=\"30\" w:after=\"30\"/></w:pPr>")
                        if (line.isNotEmpty()) {
                            body.append(buildRunXml(line, bold = cell.bold, fontSizePt = fontSizePt))
                        }
                        body.append("</w:p>")
                    }
                    body.append("</w:tc>")
                }
                body.append("</w:tr>")
            }
            body.append("</w:tbl>")
            addParagraph("", fontSizePt = 10, spaceBefore = 0, spaceAfter = 80)
        }

        fun addKeyValueSectionTable(rows: List<DocFieldRow>, fontSizePt: Int = 11) {
            if (rows.isEmpty()) return
            val labelW = 3100
            val valW = 6255
            body.append("<w:tbl><w:tblPr><w:tblW w:w=\"9355\" w:type=\"dxa\"/>")
            body.append("<w:tblBorders>")
            listOf("top", "left", "bottom", "right").forEach { edge ->
                body.append("<w:").append(edge).append(" w:val=\"single\" w:sz=\"6\" w:space=\"0\" w:color=\"475569\"/>")
            }
            listOf("insideH", "insideV").forEach { edge ->
                body.append("<w:").append(edge).append(" w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"CBD5E1\"/>")
            }
            body.append("</w:tblBorders>")
            body.append("<w:tblCellMar><w:top w:w=\"70\" w:type=\"dxa\"/><w:left w:w=\"120\" w:type=\"dxa\"/><w:bottom w:w=\"70\" w:type=\"dxa\"/><w:right w:w=\"120\" w:type=\"dxa\"/></w:tblCellMar>")
            body.append("</w:tblPr>")
            body.append("<w:tblGrid><w:gridCol w:w=\"3100\"/><w:gridCol w:w=\"6255\"/></w:tblGrid>")

            rows.forEach { row ->
                body.append("<w:tr>")
                // Cột nhãn
                body.append("<w:tc><w:tcPr><w:tcW w:w=\"").append(labelW).append("\" w:type=\"dxa\"/>")
                body.append("<w:shd w:val=\"clear\" w:color=\"auto\" w:fill=\"F8FAFC\"/></w:tcPr>")
                body.append("<w:p><w:pPr><w:spacing w:before=\"25\" w:after=\"25\"/></w:pPr>")
                body.append(buildRunXml(row.label, bold = true, fontSizePt = fontSizePt))
                body.append("</w:p></w:tc>")
                // Cột giá trị
                body.append("<w:tc><w:tcPr><w:tcW w:w=\"").append(valW).append("\" w:type=\"dxa\"/></w:tcPr>")
                val valLines = row.value.ifEmpty { "" }.split("\n")
                valLines.forEach { line ->
                    body.append("<w:p><w:pPr><w:spacing w:before=\"25\" w:after=\"25\"/></w:pPr>")
                    if (line.isNotEmpty()) {
                        body.append(buildRunXml(line, bold = false, italic = row.valueItalic, fontSizePt = fontSizePt))
                    }
                    body.append("</w:p>")
                }
                body.append("</w:tc>")
                body.append("</w:tr>")
            }
            body.append("</w:tbl>")
            addParagraph("", fontSizePt = 10, spaceBefore = 0, spaceAfter = 60)
        }

        data class SignatureSlot(
            val title: String,
            val subtitle: String = "(Ký, ghi rõ họ tên)",
            val signaturePath: String = "",
            val signerName: String = ""
        )

        private fun addInlinePngXml(pngBytes: ByteArray): String {
            val idx = ++nextMediaIdx
            val rId = "rId$idx"
            val docPrId = nextDocPrId++
            val targetRel = "media/sig_$idx.png"
            mediaEntries.add(Triple(rId, targetRel, pngBytes))
            val cx = 1397000 // ~110 pt
            val cy = 628650  // ~49.5 pt
            return """<w:r><w:drawing><wp:inline distT="0" distB="0" distL="0" distR="0"><wp:extent cx="$cx" cy="$cy"/><wp:effectExtent l="0" t="0" r="0" b="0"/><wp:docPr id="$docPrId" name="Sig$docPrId"/><wp:cNvGraphicFramePr><a:graphicFrameLocks noChangeAspect="1"/></wp:cNvGraphicFramePr><a:graphic><a:graphicData uri="http://schemas.openxmlformats.org/drawingml/2006/picture"><pic:pic><pic:nvPicPr><pic:cNvPr id="$docPrId" name="sig_$idx.png"/><pic:cNvPicPr/></pic:nvPicPr><pic:blipFill><a:blip r:embed="$rId"/><a:stretch><a:fillRect/></a:stretch></pic:blipFill><pic:spPr><a:xfrm><a:off x="0" y="0"/><a:ext cx="$cx" cy="$cy"/></a:xfrm><a:prstGeom prst="rect"><a:avLst/></a:prstGeom></pic:spPr></pic:pic></a:graphicData></a:graphic></wp:inline></w:drawing></w:r>"""
        }

        fun addSignatureSlots(slots: List<SignatureSlot>, showDateOnLast: Boolean = true) {
            if (slots.isEmpty()) return
            val totalWidth = 9355
            val baseCol = totalWidth / slots.size
            val colWidths = slots.indices.map { i -> if (i == slots.lastIndex) totalWidth - baseCol * (slots.size - 1) else baseCol }
            val dateLine = "Ngày ${SimpleDateFormat("dd 'tháng' MM 'năm' yyyy", Locale.getDefault()).format(Date())}"

            body.append("<w:tbl><w:tblPr><w:tblW w:w=\"").append(totalWidth).append("\" w:type=\"dxa\"/>")
            body.append("<w:tblBorders>")
            listOf("top", "left", "bottom", "right", "insideH", "insideV").forEach { edge ->
                body.append("<w:").append(edge).append(" w:val=\"none\" w:sz=\"0\" w:space=\"0\" w:color=\"auto\"/>")
            }
            body.append("</w:tblBorders></w:tblPr><w:tblGrid>")
            colWidths.forEach { w -> body.append("<w:gridCol w:w=\"").append(w).append("\"/>") }
            body.append("</w:tblGrid><w:tr>")

            slots.forEachIndexed { idx, slot ->
                val w = colWidths[idx]
                body.append("<w:tc><w:tcPr><w:tcW w:w=\"").append(w).append("\" w:type=\"dxa\"/></w:tcPr>")
                if (showDateOnLast && idx == slots.lastIndex) {
                    body.append("<w:p><w:pPr><w:jc w:val=\"center\"/><w:spacing w:before=\"0\" w:after=\"30\"/></w:pPr>")
                        .append(buildRunXml(dateLine, italic = true, fontSizePt = 10)).append("</w:p>")
                } else {
                    body.append("<w:p><w:pPr><w:jc w:val=\"center\"/><w:spacing w:before=\"0\" w:after=\"30\"/></w:pPr>")
                        .append(buildRunXml("", fontSizePt = 10)).append("</w:p>")
                }
                body.append("<w:p><w:pPr><w:jc w:val=\"center\"/><w:spacing w:before=\"0\" w:after=\"20\"/></w:pPr>")
                    .append(buildRunXml(slot.title, bold = true, fontSizePt = 10)).append("</w:p>")
                if (slot.subtitle.isNotBlank()) {
                    body.append("<w:p><w:pPr><w:jc w:val=\"center\"/><w:spacing w:before=\"0\" w:after=\"40\"/></w:pPr>")
                        .append(buildRunXml(slot.subtitle, italic = true, fontSizePt = 9)).append("</w:p>")
                }
                val sigBytes = slot.signaturePath.trim().takeIf { it.isNotEmpty() }
                    ?.let { File(it) }?.takeIf { it.exists() && it.length() > 0L }
                    ?.let { runCatching { it.readBytes() }.getOrNull() }
                if (sigBytes != null && sigBytes.isNotEmpty()) {
                    body.append("<w:p><w:pPr><w:jc w:val=\"center\"/><w:spacing w:before=\"20\" w:after=\"40\"/></w:pPr>")
                        .append(addInlinePngXml(sigBytes)).append("</w:p>")
                } else {
                    body.append("<w:p><w:pPr><w:jc w:val=\"center\"/></w:pPr>")
                        .append(buildRunXml("\n\n", fontSizePt = 10)).append("</w:p>")
                }
                if (slot.signerName.isNotBlank()) {
                    body.append("<w:p><w:pPr><w:jc w:val=\"center\"/><w:spacing w:before=\"20\" w:after=\"0\"/></w:pPr>")
                        .append(buildRunXml(slot.signerName, bold = true, fontSizePt = 10)).append("</w:p>")
                }
                body.append("</w:tc>")
            }
            body.append("</w:tr></w:tbl>")
        }

        fun addSignatureBlock(officerName: String) {
            addSignatureSlots(
                listOf(
                    SignatureSlot("NGƯỜI DUYỆT BÁO CÁO", "(Ký, ghi rõ họ tên)", "", ""),
                    SignatureSlot("NGƯỜI LẬP BÁO CÁO", "(Ký, ghi rõ họ tên)", "", officerName)
                ),
                showDateOnLast = true
            )
        }

        fun writeToFile(context: Context?, outputFile: File): File {
            outputFile.parentFile?.let { if (!it.exists()) it.mkdirs() }
            if (outputFile.exists()) outputFile.delete()

            val pngTypeLine = if (mediaEntries.isNotEmpty()) "\n  <Default Extension=\"png\" ContentType=\"image/png\"/>" else ""
            val contentTypesXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>$pngTypeLine
  <Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
  <Override PartName="/word/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml"/>
</Types>"""

            val rootRelsXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
</Relationships>"""

            val mediaRels = mediaEntries.joinToString("\n") { (rId, targetRel, _) ->
                """  <Relationship Id="$rId" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/image" Target="$targetRel"/>"""
            }
            val docRelsXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>${if (mediaRels.isNotEmpty()) "\n$mediaRels" else ""}
</Relationships>"""

            val stylesXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:styles xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
  <w:docDefaults>
    <w:rPrDefault>
      <w:rPr>
        <w:rFonts w:ascii="Times New Roman" w:hAnsi="Times New Roman" w:cs="Times New Roman"/>
        <w:sz w:val="26"/>
        <w:szCs w:val="26"/>
      </w:rPr>
    </w:rPrDefault>
  </w:docDefaults>
  <w:style w:type="paragraph" w:default="1" w:styleId="Normal">
    <w:name w:val="Normal"/>
    <w:qFormat/>
  </w:style>
</w:styles>"""

            val documentXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" xmlns:wp="http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing" xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:pic="http://schemas.openxmlformats.org/drawingml/2006/picture">
  <w:body>
$body    <w:sectPr>
      <w:pgSz w:w="11906" w:h="16838"/>
      <w:pgMar w:top="1134" w:right="1134" w:bottom="1134" w:left="1417" w:header="709" w:footer="709" w:gutter="0"/>
    </w:sectPr>
  </w:body>
</w:document>"""

            ZipOutputStream(FileOutputStream(outputFile).buffered()).use { zos ->
                fun putEntry(name: String, xml: String) {
                    zos.putNextEntry(ZipEntry(name))
                    zos.write(xml.toByteArray(Charsets.UTF_8))
                    zos.closeEntry()
                }
                putEntry("[Content_Types].xml", contentTypesXml)
                putEntry("_rels/.rels", rootRelsXml)
                putEntry("word/_rels/document.xml.rels", docRelsXml)
                putEntry("word/styles.xml", stylesXml)
                putEntry("word/document.xml", documentXml)
                mediaEntries.forEach { (_, targetRel, bytes) ->
                    zos.putNextEntry(ZipEntry("word/$targetRel"))
                    zos.write(bytes)
                    zos.closeEntry()
                }
            }
            if (context != null) {
                MediaScannerConnection.scanFile(context, arrayOf(outputFile.absolutePath), null, null)
            }
            return outputFile
        }
    }

    private fun addSignatureTable(
        document: XWPFDocument,
        slots: List<OoxmlDocBuilder.SignatureSlot>,
        showDateOnLast: Boolean = true
    ) {
        if (slots.isEmpty()) return
        document.createParagraph().createRun().addBreak()
        val sigTable = document.createTable(1, slots.size)
        sigTable.removeBorders()
        val totalW = 9000
        val colW = totalW / slots.size
        val dateLine = "Ngày ${SimpleDateFormat("dd 'tháng' MM 'năm' yyyy", Locale.getDefault()).format(Date())}"
        slots.forEachIndexed { idx, slot ->
            val cell = sigTable.getRow(0).getCell(idx)
            cell.setWidth("${if (idx == slots.lastIndex) totalW - colW * (slots.size - 1) else colW}")
            val pHeader = cell.paragraphs.firstOrNull() ?: cell.addParagraph()
            pHeader.alignment = ParagraphAlignment.CENTER
            if (showDateOnLast && idx == slots.lastIndex) {
                pHeader.createRun().apply {
                    fontFamily = "Times New Roman"
                    fontSize = 10
                    isItalic = true
                    setText(dateLine)
                    addBreak()
                }
            }
            pHeader.createRun().apply {
                fontFamily = "Times New Roman"
                fontSize = 10
                isBold = true
                setText(slot.title)
                if (slot.subtitle.isNotBlank()) addBreak()
            }
            if (slot.subtitle.isNotBlank()) {
                pHeader.createRun().apply {
                    fontFamily = "Times New Roman"
                    fontSize = 9
                    isItalic = true
                    setText(slot.subtitle)
                }
            }
            val sigFile = slot.signaturePath.trim().takeIf { it.isNotEmpty() }
                ?.let { File(it) }?.takeIf { it.exists() && it.length() > 0L }
            val pImg = cell.addParagraph().apply { alignment = ParagraphAlignment.CENTER }
            if (sigFile != null) {
                try {
                    java.io.FileInputStream(sigFile).use { fis ->
                        pImg.createRun().addPicture(
                            fis,
                            org.apache.poi.xwpf.usermodel.Document.PICTURE_TYPE_PNG,
                            sigFile.name,
                            (110.0 * 12700).toInt(),
                            (49.5 * 12700).toInt()
                        )
                    }
                } catch (_: Throwable) {
                    pImg.createRun().apply { addBreak(); addBreak() }
                }
            } else {
                pImg.createRun().apply { addBreak(); addBreak() }
            }
            if (slot.signerName.isNotBlank()) {
                cell.addParagraph().apply {
                    alignment = ParagraphAlignment.CENTER
                    createRun().apply {
                        fontFamily = "Times New Roman"
                        fontSize = 10
                        isBold = true
                        setText(slot.signerName)
                    }
                }
            }
        }
    }

    private fun writeFallbackTextFile(
        file: File,
        header: String,
        content: String,
        context: Context? = null,
        unitName: String = "",
        departmentName: String = "",
        officerName: String = ""
    ): File {
        return try {
            val builder = OoxmlDocBuilder()
            builder.addProfessionalHeader(header, unitName = unitName, departmentName = departmentName)
            content.split("\n").forEach { line ->
                val trimmed = line.trimStart()
                val isHeading = trimmed.startsWith("I.") || trimmed.startsWith("II.") ||
                    trimmed.startsWith("III.") || trimmed.startsWith("IV.") ||
                    trimmed.startsWith("V.") || trimmed.startsWith("VI.") ||
                    trimmed.startsWith("VII.") || trimmed.startsWith("VIII.") ||
                    line.contains("THÔNG TIN") || line.contains("DANH SÁCH")
                builder.addParagraph(line, bold = isHeading, fontSizePt = 13, spaceBefore = if (isHeading) 100 else 0, spaceAfter = 60)
            }
            builder.addParagraph("", fontSizePt = 11, spaceAfter = 80)
            builder.addSignatureBlock(officerName)
            builder.writeToFile(context, file)
        } catch (e: Throwable) {
            Log.e(TAG, "Fallback OOXML docx write failed: ${e.message}", e)
            file
        }
    }

    fun exportSummaryToWord(
        context: Context,
        title: String,
        content: String,
        outputFile: File,
        unitName: String = "",
        departmentName: String = ""
    ): File? {
        return try {
            val document = XWPFDocument()
            
            if (unitName.isNotBlank() || departmentName.isNotBlank()) {
                addProfessionalHeader(document, title, unitName = unitName, departmentName = departmentName)
            } else {
                val pTitle = document.createParagraph()
                pTitle.alignment = ParagraphAlignment.CENTER
                val rTitle = pTitle.createRun()
                rTitle.isBold = true
                rTitle.fontSize = 14
                rTitle.fontFamily = "Times New Roman"
                rTitle.setText(title.uppercase())
            }

            content.split("\n").forEach { line ->
                val p = document.createParagraph()
                val r = p.createRun()
                r.fontSize = 12
                r.fontFamily = "Times New Roman"
                if (line.startsWith("I.") || line.startsWith("II.") ||
                    line.startsWith("III.") || line.startsWith("IV.") ||
                    line.contains("THÔNG TIN") || line.contains("DANH SÁCH")) {
                    r.isBold = true
                }
                r.setText(line)
            }

            FileOutputStream(outputFile).use { document.write(it) }
            document.close()
            MediaScannerConnection.scanFile(context, arrayOf(outputFile.absolutePath), null, null)
            outputFile
        } catch (e: Throwable) {
            Log.e(TAG, "exportSummaryToWord failed, writing OOXML fallback: ${e.message}", e)
            writeFallbackTextFile(
                file = outputFile,
                header = title,
                content = content,
                context = context,
                unitName = unitName,
                departmentName = departmentName
            )
        }
    }

    fun exportComprehensiveDailyReportToWord(
        context: Context,
        dateStr: String,
        officerName: String,
        unitName: String,
        departmentName: String = "",
        email: String = "",
        phone: String = "",
        systemName: String,
        waypoints: List<WaypointEntity> = emptyList(),
        tracks: List<TrackLogEntity> = emptyList(),
        polygons: List<PolygonEntity> = emptyList(),
        patrols: List<PatrolLogEntity> = emptyList(),
        ffLogs: List<FloraFaunaLogEntity> = emptyList(),
        niLogs: List<NaturalImpactLogEntity> = emptyList(),
        journal: DailyJournalEntity? = null,
        outputFile: File
    ): File? {
        return try {
            val document = XWPFDocument()
            addProfessionalHeader(document, ReportNamingHelper.TITLE_DAILY_REPORT_WORD, unitName = unitName, departmentName = departmentName)
            addReporterInfo(document, officerName, unitName, departmentName, systemName, email, phone)

            val sysObj = resolveCoordinateSystem(context, systemName)

            fun addHeading(title: String) {
                val p = document.createParagraph()
                p.spacingBefore = 220
                p.spacingAfter = 80
                runCatching {
                    p.isKeepNext = true
                    p.borderBottom = Borders.SINGLE
                }
                val r = p.createRun()
                r.fontFamily = "Times New Roman"
                r.fontSize = 12
                r.isBold = true
                runCatching { r.color = "1E3A5F" }
                r.setText(title)
            }

            fun createStyledSummaryTable(rows: Int, cols: Int): XWPFTable =
                document.createTable(rows, cols).also { stylePoiSummaryTable(it) }

            fun addBodyParagraph(text: String, isItalic: Boolean = false) {
                val p = document.createParagraph()
                val r = p.createRun()
                r.fontFamily = "Times New Roman"
                r.fontSize = 11
                r.isItalic = isItalic
                r.setText(text)
            }

            fun setCell(table: XWPFTable, r: Int, c: Int, text: String, isBold: Boolean = false, align: ParagraphAlignment = ParagraphAlignment.LEFT) {
                val cell = table.getRow(r).getCell(c)
                val p = cell.paragraphs.firstOrNull() ?: cell.addParagraph()
                p.alignment = align
                val run = p.createRun()
                run.fontFamily = "Times New Roman"
                run.fontSize = 10
                run.isBold = isBold
                run.setText(text)
            }

            // --- PHẦN I: TỔNG HỢP KHỐI LƯỢNG DỮ LIỆU THỰC ĐỊA ---
            addHeading("I. TỔNG HỢP KHỐI LƯỢNG DỮ LIỆU THỰC ĐỊA THU THẬP TRONG NGÀY")
            val totalTrackKm = tracks.sumOf { it.totalDistanceMeters / 1000.0 }
            val totalPolygonHa = polygons.sumOf { it.areaSquareMeters / 10000.0 }
            var photoCount = waypoints.count { !it.photoPath.isNullOrEmpty() }
            for (p in patrols) { photoCount += p.photoPath?.split("|")?.count { it.isNotBlank() } ?: 0 }
            for (f in ffLogs) { photoCount += f.photoPath?.split("|")?.count { it.isNotBlank() } ?: 0 }
            for (n in niLogs) { photoCount += n.photoPath?.split("|")?.count { it.isNotBlank() } ?: 0 }

            val t1 = createStyledSummaryTable(8, 3)
            setCell(t1, 0, 0, "STT", isBold = true, align = ParagraphAlignment.CENTER)
            setCell(t1, 0, 1, "Hạng mục dữ liệu thực địa", isBold = true)
            setCell(t1, 0, 2, "Khối lượng / Kết quả ghi nhận", isBold = true)

            val journalTkKhLo = if (journal != null) joinNonBlank(" - ", formatCompartmentSubPlot(journal.compartment, journal.subCompartment, journal.plot), journal.patrolCompartment) else ""
            setCell(t1, 1, 0, "1", align = ParagraphAlignment.CENTER)
            setCell(t1, 1, 1, "Nhật ký công tác tuần tra bảo vệ rừng")
            setCell(t1, 1, 2, if (journal != null) if (journalTkKhLo.isNotEmpty()) "Đã lập ($journalTkKhLo)" else "Đã lập" else "Chưa lập")

            setCell(t1, 2, 0, "2", align = ParagraphAlignment.CENTER)
            setCell(t1, 2, 1, "Điểm mốc tọa độ & Hình ảnh khảo sát")
            setCell(t1, 2, 2, "${waypoints.size} điểm mốc khảo sát ($photoCount ảnh hiện trường)")

            setCell(t1, 3, 0, "3", align = ParagraphAlignment.CENTER)
            setCell(t1, 3, 1, "Tuyến đường tuần tra (Tracklog)")
            setCell(t1, 3, 2, "${tracks.size} tuyến đường (Tổng chiều dài: ${String.format(Locale.US, "%.2f", totalTrackKm)} km)")

            setCell(t1, 4, 0, "4", align = ParagraphAlignment.CENTER)
            setCell(t1, 4, 1, "Vùng / Lô khảo sát diện tích (Polygon)")
            setCell(t1, 4, 2, "${polygons.size} vùng kiểm tra (Tổng diện tích: ${String.format(Locale.US, "%.2f", totalPolygonHa)} ha)")

            setCell(t1, 5, 0, "5", align = ParagraphAlignment.CENTER)
            setCell(t1, 5, 1, "Vụ việc tuần tra / Nhật ký sự vụ")
            setCell(t1, 5, 2, "${patrols.size} vụ việc")

            setCell(t1, 6, 0, "6", align = ParagraphAlignment.CENTER)
            setCell(t1, 6, 1, "Ghi nhận loài động vật, thực vật rừng")
            setCell(t1, 6, 2, "${ffLogs.size} lần ghi nhận thực địa")

            setCell(t1, 7, 0, "7", align = ParagraphAlignment.CENTER)
            setCell(t1, 7, 1, "Tác động tự nhiên, thiên tai, cháy rừng")
            setCell(t1, 7, 2, "${niLogs.size} điểm tác động/sự cố ghi nhận")

            // --- PHẦN II: NHẬT KÝ TUẦN TRA RỪNG (CÔNG TÁC NGÀY) ---
            addHeading("II. NHẬT KÝ TUẦN TRA BẢO VỆ RỪNG HẰNG NGÀY")
            if (journal != null) {
                if (journal.weather.isNotBlank()) addBodyParagraph("• Thời tiết thực địa: ${journal.weather}")
                if (journal.fireRiskLevel.isNotBlank()) addBodyParagraph("• Cấp dự báo cháy rừng: ${journal.fireRiskLevel}")
                if (journal.patrolTeam.isNotBlank()) addBodyParagraph("• Thành phần đoàn công tác: ${journal.patrolTeam}")
                if (journal.patrolRoute.isNotBlank()) addBodyParagraph("• Tuyến tuần tra: ${journal.patrolRoute}")
                if (journalTkKhLo.isNotEmpty()) addBodyParagraph("• Tiểu khu / Khoảnh / Lô / Khu vực: $journalTkKhLo")
                if (journal.forestCategory.isNotBlank()) addBodyParagraph("• Loại rừng: ${journal.forestCategory}")
                if (journal.forestOwner.isNotBlank()) addBodyParagraph("• Lâm phần: ${journal.forestOwner}")
                if (journal.workVolume.isNotBlank()) addBodyParagraph("• Khối lượng công việc: ${journal.workVolume}")
                if (journal.content.isNotBlank()) addBodyParagraph("• Nội dung diễn biến tuần tra:\n${journal.content}")
                if (journal.notes.isNotBlank()) addBodyParagraph("• Ghi chú & Đề xuất:\n${journal.notes}")
            } else {
                addBodyParagraph("Không có nhật ký hằng ngày được lập.")
            }

            // --- PHẦN III: CHI TIẾT CÁC VỤ VIỆC TUẦN TRA PHÁT HIỆN ---
            addHeading("III. CHI TIẾT CÁC VỤ VIỆC TUẦN TRA PHÁT HIỆN (NHẬT KÝ SỰ VỤ)")
            if (patrols.isNotEmpty()) {
                val t3 = createStyledSummaryTable(patrols.size + 1, 6)
                setCell(t3, 0, 0, "STT", isBold = true, align = ParagraphAlignment.CENTER)
                setCell(t3, 0, 1, "Thời gian", isBold = true)
                setCell(t3, 0, 2, "Hành vi / Sự vụ", isBold = true)
                setCell(t3, 0, 3, "Vị trí & Tọa độ ($systemName)", isBold = true)
                setCell(t3, 0, 4, "Đối tượng / Tang vật / Khối lượng", isBold = true)
                setCell(t3, 0, 5, "Xử lý tại chỗ", isBold = true)

                val sdfTime = SimpleDateFormat("HH:mm dd/MM", Locale.getDefault())
                patrols.forEachIndexed { idx, p ->
                    val r = idx + 1
                    val (vx, vy) = CoordinateSystemConverter.fromWgs84(p.latitude, p.longitude, sysObj)
                    val tkKhLo = formatCompartmentSubPlot(p.compartment, p.subCompartment, p.plot)
                    val locDetail = joinNonBlank(" - ", p.forestOwner, p.violationLocation, tkKhLo, p.forestCategory)
                    val locStr = joinNonBlank("\n", locDetail, "X=${String.format(Locale.US, "%.1f", vx)}, Y=${String.format(Locale.US, "%.1f", vy)}")
                    val targetStr = joinNonBlank(
                        "\n",
                        p.violatorName.trim().takeIf { it.isNotEmpty() }?.let { "ĐT: $it" },
                        p.confiscatedTools.trim().takeIf { it.isNotEmpty() }?.let { "Tang vật: $it" },
                        p.confiscatedVolume.trim().takeIf { it.isNotEmpty() }?.let { "Khối lượng: $it" }
                    )
                    val actionStr = joinNonBlank(
                        "\n",
                        p.onSiteAction,
                        p.onSiteRecordings.trim().takeIf { it.isNotEmpty() }?.let { "Hiện trường: $it" },
                        p.notes.trim().takeIf { it.isNotEmpty() }?.let { "Ghi chú: $it" }
                    )
                    setCell(t3, r, 0, "${idx + 1}", align = ParagraphAlignment.CENTER)
                    setCell(t3, r, 1, sdfTime.format(Date(p.discoveryTimeUtc)))
                    setCell(t3, r, 2, joinNonBlank("\n", p.incidentType, p.violationField.takeIf { it.isNotBlank() }?.let { "($it)" }))
                    setCell(t3, r, 3, locStr)
                    setCell(t3, r, 4, targetStr)
                    setCell(t3, r, 5, actionStr)
                }
            } else {
                addBodyParagraph("Không có vụ việc vi phạm được ghi nhận.")
            }

            // --- PHẦN IV: THEO DÕI ĐỘNG VẬT, THỰC VẬT RỪNG ---
            addHeading("IV. THEO DÕI ĐỘNG VẬT, THỰC VẬT RỪNG")
            if (ffLogs.isNotEmpty()) {
                val t4 = createStyledSummaryTable(ffLogs.size + 1, 6)
                setCell(t4, 0, 0, "STT", isBold = true, align = ParagraphAlignment.CENTER)
                setCell(t4, 0, 1, "Tên loài (Việt & KH)", isBold = true)
                setCell(t4, 0, 2, "Phân nhóm / IUCN", isBold = true)
                setCell(t4, 0, 3, "Số lượng / Sinh cảnh / Rừng", isBold = true)
                setCell(t4, 0, 4, "Tọa độ ($systemName)", isBold = true)
                setCell(t4, 0, 5, "Đặc điểm / Mẫu vật / Ghi chú", isBold = true)

                ffLogs.forEachIndexed { idx, f ->
                    val r = idx + 1
                    val (vx, vy) = CoordinateSystemConverter.fromWgs84(f.latitude, f.longitude, sysObj)
                    val nameStr = joinNonBlank("\n", f.vietnameseName.ifEmpty { f.appearanceDescription }, f.scientificName.trim().takeIf { it.isNotEmpty() }?.let { "($it)" })
                    val coordStr = "X=${String.format(Locale.US, "%.1f", vx)}\nY=${String.format(Locale.US, "%.1f", vy)}"
                    val grpStr = joinNonBlank("\n", f.protectionGroup, f.iucnStatus)
                    val envStr = joinNonBlank(
                        " | ",
                        f.temperature.trim().takeIf { it.isNotEmpty() }?.let { "${it}°C" },
                        f.humidity.trim().takeIf { it.isNotEmpty() }?.let { "${it}%" },
                        f.canopyCover.trim().takeIf { it.isNotEmpty() }?.let { "Tán che: $it" }
                    )
                    val countHabitat = joinNonBlank(
                        "\n",
                        f.count.trim().takeIf { it.isNotEmpty() }?.let { "SL: $it" },
                        f.density.trim().takeIf { it.isNotEmpty() }?.let { "MĐ: $it" },
                        f.forestOwner,
                        f.habitatType,
                        f.forestCategory,
                        formatCompartmentSubPlot(f.compartment, f.subCompartment, f.plot),
                        envStr.takeIf { it.isNotEmpty() },
                        f.surroundingPlants.trim().takeIf { it.isNotEmpty() }?.let { "Sinh thái: $it" }
                    )
                    val featureSpec = joinNonBlank("\n", f.appearanceDescription, f.features, f.specimens, f.notes)
                    setCell(t4, r, 0, "${idx + 1}", align = ParagraphAlignment.CENTER)
                    setCell(t4, r, 1, nameStr)
                    setCell(t4, r, 2, grpStr)
                    setCell(t4, r, 3, countHabitat)
                    setCell(t4, r, 4, coordStr)
                    setCell(t4, r, 5, featureSpec)
                }
            } else {
                addBodyParagraph("Không có ghi nhận động thực vật.")
            }

            // --- PHẦN V: TÁC ĐỘNG TỰ NHIÊN, THIÊN TAI ĐẾN RỪNG ---
            addHeading("V. GHI NHẬN TÁC ĐỘNG TỰ NHIÊN, THIÊN TAI ĐẾN TÀI NGUYÊN RỪNG")
            if (niLogs.isNotEmpty()) {
                val t5 = createStyledSummaryTable(niLogs.size + 1, 6)
                setCell(t5, 0, 0, "STT", isBold = true, align = ParagraphAlignment.CENTER)
                setCell(t5, 0, 1, "Loại hình tác động", isBold = true)
                setCell(t5, 0, 2, "Nguyên nhân / Mức độ", isBold = true)
                setCell(t5, 0, 3, "Diện tích / Vị trí / Loại rừng", isBold = true)
                setCell(t5, 0, 4, "Tọa độ ($systemName)", isBold = true)
                setCell(t5, 0, 5, "Thiệt hại / Khối lượng", isBold = true)

                niLogs.forEachIndexed { idx, n ->
                    val r = idx + 1
                    val (vx, vy) = CoordinateSystemConverter.fromWgs84(n.latitude, n.longitude, sysObj)
                    val finalCause = if (n.cause == "Khác") n.otherCause else n.cause
                    val areaText = formatAreaAndHa(n.affectedArea, n.affectedAreaHa)
                    val stateDelta = joinNonBlank(
                        " → ",
                        n.statusBefore.trim().takeIf { it.isNotEmpty() }?.let { "Trước: $it" },
                        n.statusAfter.trim().takeIf { it.isNotEmpty() }?.let { "Sau: $it" }
                    )
                    val locStr = joinNonBlank("\n", areaText, n.forestOwner, formatCompartmentSubPlot(n.compartment, n.subCompartment, n.plot), n.forestCategory.ifEmpty { n.damagedForestType }, stateDelta.takeIf { it.isNotEmpty() })
                    val coordStr = "X=${String.format(Locale.US, "%.1f", vx)}\nY=${String.format(Locale.US, "%.1f", vy)}"
                    val dmgStr = joinNonBlank(
                        "\n",
                        n.resourceDamage,
                        n.damageVolume.trim().takeIf { it.isNotEmpty() }?.let { "KL: $it" },
                        n.remediationProposal.trim().takeIf { it.isNotEmpty() }?.let { "Khắc phục: $it" },
                        n.notes.trim().takeIf { it.isNotEmpty() }?.let { "Ghi chú: $it" }
                    )
                    setCell(t5, r, 0, "${idx + 1}", align = ParagraphAlignment.CENTER)
                    setCell(t5, r, 1, n.impactType)
                    setCell(t5, r, 2, joinNonBlank("\n", finalCause, n.fireSeverity.trim().takeIf { it.isNotEmpty() }?.let { "Mức độ: $it" }))
                    setCell(t5, r, 3, locStr)
                    setCell(t5, r, 4, coordStr)
                    setCell(t5, r, 5, dmgStr)
                }
            } else {
                addBodyParagraph("Không có ghi nhận tác động tự nhiên.")
            }

            // --- PHẦN VI: DANH SÁCH TUYẾN TUẦN TRA & VÙNG DIỆN TÍCH ---
            addHeading("VI. DANH SÁCH TUYẾN ĐƯỜNG TUẦN TRA (TRACKLOGS) VÀ VÙNG DIỆN TÍCH")
            if (tracks.isNotEmpty()) {
                addBodyParagraph("1. Tuyến đường tuần tra (Tracklog):", isItalic = true)
                val tTrack = createStyledSummaryTable(tracks.size + 1, 5)
                setCell(tTrack, 0, 0, "STT", isBold = true, align = ParagraphAlignment.CENTER)
                setCell(tTrack, 0, 1, "Tên tuyến đường", isBold = true)
                setCell(tTrack, 0, 2, "Chiều dài", isBold = true)
                setCell(tTrack, 0, 3, "Vận tốc TB", isBold = true)
                setCell(tTrack, 0, 4, "Thời gian thực hiện", isBold = true)

                val sdfDate = SimpleDateFormat("HH:mm", Locale.getDefault())
                tracks.forEachIndexed { idx, tr ->
                    val r = idx + 1
                    val durHours = ((tr.endTimeUtc - tr.startTimeUtc) / 3600000.0).coerceAtLeast(0.01)
                    val avgSpeed = (tr.totalDistanceMeters / 1000.0) / durHours
                    val durMin = ((tr.endTimeUtc - tr.startTimeUtc) / 60000).coerceAtLeast(1)
                    val timeStr = "${sdfDate.format(Date(tr.startTimeUtc))} - ${sdfDate.format(Date(tr.endTimeUtc))} ($durMin phút)"
                    setCell(tTrack, r, 0, "${idx + 1}", align = ParagraphAlignment.CENTER)
                    setCell(tTrack, r, 1, tr.title)
                    setCell(tTrack, r, 2, "${String.format(Locale.US, "%.2f", tr.totalDistanceMeters / 1000.0)} km")
                    setCell(tTrack, r, 3, "${String.format(Locale.US, "%.1f", avgSpeed)} km/h")
                    setCell(tTrack, r, 4, timeStr)
                }
            }
            if (polygons.isNotEmpty()) {
                addBodyParagraph("2. Vùng / Lô khảo sát diện tích (Polygon):", isItalic = true)
                val tPoly = createStyledSummaryTable(polygons.size + 1, 4)
                setCell(tPoly, 0, 0, "STT", isBold = true, align = ParagraphAlignment.CENTER)
                setCell(tPoly, 0, 1, "Tên vùng / Lô", isBold = true)
                setCell(tPoly, 0, 2, "Chu vi", isBold = true)
                setCell(tPoly, 0, 3, "Diện tích", isBold = true)

                polygons.forEachIndexed { idx, py ->
                    val r = idx + 1
                    setCell(tPoly, r, 0, "${idx + 1}", align = ParagraphAlignment.CENTER)
                    setCell(tPoly, r, 1, py.title)
                    setCell(tPoly, r, 2, "${String.format(Locale.US, "%.1f", py.perimeterMeters)} m")
                    setCell(tPoly, r, 3, "${String.format(Locale.US, "%.2f", py.areaSquareMeters / 10000.0)} ha (${String.format(Locale.US, "%.0f", py.areaSquareMeters)} m²)")
                }
            }

            // --- PHẦN VII: DANH SÁCH ĐIỂM MỐC KHẢO SÁT & HÌNH ẢNH ---
            addHeading("VII. DANH SÁCH ĐIỂM MỐC KHẢO SÁT VÀ HÌNH ẢNH HIỆN TRƯỜNG")
            if (waypoints.isNotEmpty()) {
                val tWp = createStyledSummaryTable(waypoints.size + 1, 5)
                setCell(tWp, 0, 0, "STT", isBold = true, align = ParagraphAlignment.CENTER)
                setCell(tWp, 0, 1, "Tên điểm mốc", isBold = true)
                setCell(tWp, 0, 2, "Tọa độ ($systemName)", isBold = true)
                setCell(tWp, 0, 3, "Cao độ / Sai số", isBold = true)
                setCell(tWp, 0, 4, "Mô tả / Ảnh hiện trường", isBold = true)

                waypoints.forEachIndexed { idx, wp ->
                    val r = idx + 1
                    val (vx, vy) = CoordinateSystemConverter.fromWgs84(wp.latitude, wp.longitude, sysObj)
                    val coordStr = "X=${String.format(Locale.US, "%.1f", vx)}\nY=${String.format(Locale.US, "%.1f", vy)}"
                    val photoText = if (!wp.photoPath.isNullOrEmpty()) "[Ảnh: ${File(wp.photoPath!!).name}]" else ""
                    val descStr = joinNonBlank("\n", wp.description, photoText)
                    setCell(tWp, r, 0, "${idx + 1}", align = ParagraphAlignment.CENTER)
                    setCell(tWp, r, 1, wp.title)
                    setCell(tWp, r, 2, coordStr)
                    setCell(tWp, r, 3, "${String.format(Locale.US, "%.1f", wp.altitude)}m (±${String.format(Locale.US, "%.1f", wp.accuracy)}m)")
                    setCell(tWp, r, 4, descStr)
                }
            } else {
                addBodyParagraph("Không có điểm mốc khảo sát trong ngày.")
            }

            if (journal != null && journal.notes.isNotBlank()) {
                addHeading("VIII. GHI CHÚ & ĐỀ XUẤT")
                addBodyParagraph(journal.notes)
            }

            // --- CHỮ KÝ PHÊ DUYỆT ---
            val pBreak = document.createParagraph()
            pBreak.spacingBefore = 300

            val signTable = document.createTable(1, 2)
            signTable.removeBorders()

            val leftSign = signTable.getRow(0).getCell(0)
            val lpSign = leftSign.paragraphs.firstOrNull() ?: leftSign.addParagraph()
            lpSign.alignment = ParagraphAlignment.CENTER
            val lrSign = lpSign.createRun()
            lrSign.fontFamily = "Times New Roman"
            lrSign.fontSize = 11
            lrSign.isBold = true
            lrSign.setText("NGƯỜI DUYỆT BÁO CÁO")
            lrSign.addBreak()
            val lrSignName = lpSign.createRun()
            lrSignName.fontFamily = "Times New Roman"
            lrSignName.fontSize = 10
            lrSignName.isItalic = true
            lrSignName.addBreak(); lrSignName.addBreak(); lrSignName.addBreak(); lrSignName.addBreak()
            lrSignName.setText("(Ký, ghi rõ họ tên)")

            val rightSign = signTable.getRow(0).getCell(1)
            val rpSign = rightSign.paragraphs.firstOrNull() ?: rightSign.addParagraph()
            rpSign.alignment = ParagraphAlignment.CENTER
            val rrDate = rpSign.createRun()
            rrDate.fontFamily = "Times New Roman"
            rrDate.fontSize = 10
            rrDate.isItalic = true
            rrDate.setText("Ngày ${SimpleDateFormat("dd 'tháng' MM 'năm' yyyy", Locale.getDefault()).format(Date())}")
            rrDate.addBreak()
            val rrSign = rpSign.createRun()
            rrSign.fontFamily = "Times New Roman"
            rrSign.fontSize = 11
            rrSign.isBold = true
            rrSign.setText("CÁN BỘ LẬP BÁO CÁO")
            if (officerName.isNotBlank()) {
                rrSign.addBreak(); rrSign.addBreak(); rrSign.addBreak(); rrSign.addBreak()
                val rrSignName = rpSign.createRun()
                rrSignName.fontFamily = "Times New Roman"
                rrSignName.fontSize = 11
                rrSignName.isBold = true
                rrSignName.setText(officerName)
            }

            FileOutputStream(outputFile).use { document.write(it) }
            document.close()
            MediaScannerConnection.scanFile(context, arrayOf(outputFile.absolutePath), null, null)
            outputFile
        } catch (e: Throwable) {
            Log.e(TAG, "exportComprehensiveDailyReportToWord failed, writing OOXML fallback: ${e.message}", e)
            return buildComprehensiveDailyFallbackDocx(
                context = context,
                dateStr = dateStr,
                officerName = officerName,
                unitName = unitName,
                departmentName = departmentName,
                email = email,
                phone = phone,
                systemName = systemName,
                waypoints = waypoints,
                tracks = tracks,
                polygons = polygons,
                patrols = patrols,
                ffLogs = ffLogs,
                niLogs = niLogs,
                journal = journal,
                outputFile = outputFile
            )
        }
    }

    private fun buildComprehensiveDailyFallbackDocx(
        context: Context,
        dateStr: String,
        officerName: String,
        unitName: String,
        departmentName: String,
        email: String,
        phone: String,
        systemName: String,
        waypoints: List<WaypointEntity>,
        tracks: List<TrackLogEntity>,
        polygons: List<PolygonEntity>,
        patrols: List<PatrolLogEntity>,
        ffLogs: List<FloraFaunaLogEntity>,
        niLogs: List<NaturalImpactLogEntity>,
        journal: DailyJournalEntity?,
        outputFile: File
    ): File {
        val doc = OoxmlDocBuilder()
        doc.addProfessionalHeader(ReportNamingHelper.TITLE_DAILY_REPORT_WORD, unitName = unitName, departmentName = departmentName)
        doc.addReporterInfo(officerName, unitName, departmentName, systemName, email, phone)

        val sysObj = resolveCoordinateSystem(context, systemName)
        fun c(text: String, bold: Boolean = false, align: String = "left") = OoxmlDocBuilder.TableCellSpec(text, bold, align)
        fun heading(text: String) = doc.addParagraph(text, bold = true, fontSizePt = 12, spaceBefore = 160, spaceAfter = 80)
        fun bodyP(text: String, italic: Boolean = false) = doc.addParagraph(text, italic = italic, fontSizePt = 11, spaceBefore = 0, spaceAfter = 60)

        // PHẦN I
        heading("I. TỔNG HỢP KHỐI LƯỢNG DỮ LIỆU THỰC ĐỊA THU THẬP TRONG NGÀY ($dateStr)")
        val totalTrackKm = tracks.sumOf { it.totalDistanceMeters / 1000.0 }
        val totalPolygonHa = polygons.sumOf { it.areaSquareMeters / 10000.0 }
        var photoCount = waypoints.count { !it.photoPath.isNullOrEmpty() }
        for (p in patrols) { photoCount += p.photoPath?.split("|")?.count { it.isNotBlank() } ?: 0 }
        for (f in ffLogs) { photoCount += f.photoPath?.split("|")?.count { it.isNotBlank() } ?: 0 }
        for (n in niLogs) { photoCount += n.photoPath?.split("|")?.count { it.isNotBlank() } ?: 0 }
        val journalTkKhLo = if (journal != null) joinNonBlank(" - ", formatCompartmentSubPlot(journal.compartment, journal.subCompartment, journal.plot), journal.patrolCompartment) else ""

        doc.addBorderedTable(
            listOf(750, 4100, 4505),
            listOf(
                listOf(c("STT", true, "center"), c("Hạng mục dữ liệu thực địa", true), c("Khối lượng / Kết quả ghi nhận", true)),
                listOf(c("1", false, "center"), c("Nhật ký công tác tuần tra bảo vệ rừng"), c(if (journal != null) if (journalTkKhLo.isNotEmpty()) "Đã lập ($journalTkKhLo)" else "Đã lập" else "Chưa lập")),
                listOf(c("2", false, "center"), c("Điểm mốc tọa độ & Hình ảnh khảo sát"), c("${waypoints.size} điểm mốc khảo sát ($photoCount ảnh hiện trường)")),
                listOf(c("3", false, "center"), c("Tuyến đường tuần tra (Tracklog)"), c("${tracks.size} tuyến đường (Tổng chiều dài: ${String.format(Locale.US, "%.2f", totalTrackKm)} km)")),
                listOf(c("4", false, "center"), c("Vùng / Lô khảo sát diện tích (Polygon)"), c("${polygons.size} vùng kiểm tra (Tổng diện tích: ${String.format(Locale.US, "%.2f", totalPolygonHa)} ha)")),
                listOf(c("5", false, "center"), c("Vụ việc tuần tra / Nhật ký sự vụ"), c("${patrols.size} vụ việc")),
                listOf(c("6", false, "center"), c("Ghi nhận loài động vật, thực vật rừng"), c("${ffLogs.size} lần ghi nhận thực địa")),
                listOf(c("7", false, "center"), c("Tác động tự nhiên, thiên tai, cháy rừng"), c("${niLogs.size} điểm tác động/sự cố ghi nhận"))
            )
        )

        // PHẦN II
        heading("II. NHẬT KÝ TUẦN TRA BẢO VỆ RỪNG HẰNG NGÀY")
        if (journal != null) {
            if (journal.weather.isNotBlank()) bodyP("• Thời tiết thực địa: ${journal.weather}")
            if (journal.fireRiskLevel.isNotBlank()) bodyP("• Cấp dự báo cháy rừng: ${journal.fireRiskLevel}")
            if (journal.patrolTeam.isNotBlank()) bodyP("• Thành phần đoàn công tác: ${journal.patrolTeam}")
            if (journal.patrolRoute.isNotBlank()) bodyP("• Tuyến tuần tra: ${journal.patrolRoute}")
            if (journalTkKhLo.isNotEmpty()) bodyP("• Tiểu khu / Khoảnh / Lô / Khu vực: $journalTkKhLo")
            if (journal.forestCategory.isNotBlank()) bodyP("• Loại rừng: ${journal.forestCategory}")
            if (journal.forestOwner.isNotBlank()) bodyP("• Lâm phần: ${journal.forestOwner}")
            if (journal.workVolume.isNotBlank()) bodyP("• Khối lượng công việc: ${journal.workVolume}")
            if (journal.content.isNotBlank()) bodyP("• Nội dung diễn biến tuần tra:\n${journal.content}")
            if (journal.notes.isNotBlank()) bodyP("• Ghi chú & Đề xuất:\n${journal.notes}")
        } else {
            bodyP("Không có nhật ký hằng ngày được lập.")
        }

        // PHẦN III
        heading("III. CHI TIẾT CÁC VỤ VIỆC TUẦN TRA PHÁT HIỆN (NHẬT KÝ SỰ VỤ)")
        if (patrols.isNotEmpty()) {
            val sdfTime = SimpleDateFormat("HH:mm dd/MM", Locale.getDefault())
            val rows = mutableListOf(
                listOf(c("STT", true, "center"), c("Thời gian", true), c("Hành vi / Sự vụ", true), c("Vị trí & Tọa độ ($systemName)", true), c("Đối tượng / Tang vật / Khối lượng", true), c("Xử lý tại chỗ", true))
            )
            patrols.forEachIndexed { idx, p ->
                val (vx, vy) = CoordinateSystemConverter.fromWgs84(p.latitude, p.longitude, sysObj)
                val tkKhLo = formatCompartmentSubPlot(p.compartment, p.subCompartment, p.plot)
                val locDetail = joinNonBlank(" - ", p.forestOwner, p.violationLocation, tkKhLo, p.forestCategory)
                val locStr = joinNonBlank("\n", locDetail, "X=${String.format(Locale.US, "%.1f", vx)}, Y=${String.format(Locale.US, "%.1f", vy)}")
                val targetStr = joinNonBlank(
                    "\n",
                    p.violatorName.trim().takeIf { it.isNotEmpty() }?.let { "ĐT: $it" },
                    p.confiscatedTools.trim().takeIf { it.isNotEmpty() }?.let { "Tang vật: $it" },
                    p.confiscatedVolume.trim().takeIf { it.isNotEmpty() }?.let { "Khối lượng: $it" }
                )
                val actionStr = joinNonBlank(
                    "\n",
                    p.onSiteAction,
                    p.onSiteRecordings.trim().takeIf { it.isNotEmpty() }?.let { "Hiện trường: $it" },
                    p.notes.trim().takeIf { it.isNotEmpty() }?.let { "Ghi chú: $it" }
                )
                rows.add(listOf(c("${idx + 1}", false, "center"), c(sdfTime.format(Date(p.discoveryTimeUtc))), c(joinNonBlank("\n", p.incidentType, p.violationField.takeIf { it.isNotBlank() }?.let { "($it)" })), c(locStr), c(targetStr), c(actionStr)))
            }
            doc.addBorderedTable(listOf(650, 1300, 1900, 2000, 1900, 1605), rows)
        } else {
            bodyP("Không có vụ việc vi phạm được ghi nhận.")
        }

        // PHẦN IV
        heading("IV. THEO DÕI ĐỘNG VẬT, THỰC VẬT RỪNG")
        if (ffLogs.isNotEmpty()) {
            val rows = mutableListOf(
                listOf(c("STT", true, "center"), c("Tên loài (Việt & KH)", true), c("Phân nhóm / IUCN", true), c("Số lượng / Sinh cảnh / Rừng", true), c("Tọa độ ($systemName)", true), c("Đặc điểm / Mẫu vật / Ghi chú", true))
            )
            ffLogs.forEachIndexed { idx, f ->
                val (vx, vy) = CoordinateSystemConverter.fromWgs84(f.latitude, f.longitude, sysObj)
                val nameStr = joinNonBlank("\n", f.vietnameseName.ifEmpty { f.appearanceDescription }, f.scientificName.trim().takeIf { it.isNotEmpty() }?.let { "($it)" })
                val coordStr = "X=${String.format(Locale.US, "%.1f", vx)}\nY=${String.format(Locale.US, "%.1f", vy)}"
                val grpStr = joinNonBlank("\n", f.protectionGroup, f.iucnStatus)
                val envStr = joinNonBlank(
                    " | ",
                    f.temperature.trim().takeIf { it.isNotEmpty() }?.let { "${it}°C" },
                    f.humidity.trim().takeIf { it.isNotEmpty() }?.let { "${it}%" },
                    f.canopyCover.trim().takeIf { it.isNotEmpty() }?.let { "Tán che: $it" }
                )
                val countHabitat = joinNonBlank(
                    "\n",
                    f.count.trim().takeIf { it.isNotEmpty() }?.let { "SL: $it" },
                    f.density.trim().takeIf { it.isNotEmpty() }?.let { "MĐ: $it" },
                    f.forestOwner,
                    f.habitatType,
                    f.forestCategory,
                    formatCompartmentSubPlot(f.compartment, f.subCompartment, f.plot),
                    envStr.takeIf { it.isNotEmpty() },
                    f.surroundingPlants.trim().takeIf { it.isNotEmpty() }?.let { "Sinh thái: $it" }
                )
                rows.add(listOf(c("${idx + 1}", false, "center"), c(nameStr), c(grpStr), c(countHabitat), c(coordStr), c(joinNonBlank("\n", f.appearanceDescription, f.features, f.specimens, f.notes))))
            }
            doc.addBorderedTable(listOf(650, 1900, 1500, 1800, 1650, 1855), rows)
        } else {
            bodyP("Không có ghi nhận động thực vật.")
        }

        // PHẦN V
        heading("V. GHI NHẬN TÁC ĐỘNG TỰ NHIÊN, THIÊN TAI ĐẾN TÀI NGUYÊN RỪNG")
        if (niLogs.isNotEmpty()) {
            val rows = mutableListOf(
                listOf(c("STT", true, "center"), c("Loại hình tác động", true), c("Nguyên nhân / Mức độ", true), c("Diện tích / Vị trí / Loại rừng", true), c("Tọa độ ($systemName)", true), c("Thiệt hại / Khối lượng", true))
            )
            niLogs.forEachIndexed { idx, n ->
                val (vx, vy) = CoordinateSystemConverter.fromWgs84(n.latitude, n.longitude, sysObj)
                val finalCause = if (n.cause == "Khác") n.otherCause else n.cause
                val areaText = formatAreaAndHa(n.affectedArea, n.affectedAreaHa)
                val stateDelta = joinNonBlank(
                    " → ",
                    n.statusBefore.trim().takeIf { it.isNotEmpty() }?.let { "Trước: $it" },
                    n.statusAfter.trim().takeIf { it.isNotEmpty() }?.let { "Sau: $it" }
                )
                val locStr = joinNonBlank("\n", areaText, n.forestOwner, formatCompartmentSubPlot(n.compartment, n.subCompartment, n.plot), n.forestCategory.ifEmpty { n.damagedForestType }, stateDelta.takeIf { it.isNotEmpty() })
                val coordStr = "X=${String.format(Locale.US, "%.1f", vx)}\nY=${String.format(Locale.US, "%.1f", vy)}"
                val dmgStr = joinNonBlank(
                    "\n",
                    n.resourceDamage,
                    n.damageVolume.trim().takeIf { it.isNotEmpty() }?.let { "KL: $it" },
                    n.remediationProposal.trim().takeIf { it.isNotEmpty() }?.let { "Khắc phục: $it" },
                    n.notes.trim().takeIf { it.isNotEmpty() }?.let { "Ghi chú: $it" }
                )
                rows.add(listOf(c("${idx + 1}", false, "center"), c(n.impactType), c(joinNonBlank("\n", finalCause, n.fireSeverity.trim().takeIf { it.isNotEmpty() }?.let { "Mức độ: $it" })), c(locStr), c(coordStr), c(dmgStr)))
            }
            doc.addBorderedTable(listOf(650, 1600, 1800, 1800, 1650, 1855), rows)
        } else {
            bodyP("Không có ghi nhận tác động tự nhiên.")
        }

        // PHẦN VI
        heading("VI. DANH SÁCH TUYẾN ĐƯỜNG TUẦN TRA (TRACKLOGS) VÀ VÙNG DIỆN TÍCH")
        if (tracks.isNotEmpty()) {
            bodyP("1. Tuyến đường tuần tra (Tracklog):", italic = true)
            val sdfDate = SimpleDateFormat("HH:mm", Locale.getDefault())
            val rows = mutableListOf(
                listOf(c("STT", true, "center"), c("Tên tuyến đường", true), c("Chiều dài", true), c("Vận tốc TB", true), c("Thời gian thực hiện", true))
            )
            tracks.forEachIndexed { idx, tr ->
                val durHours = ((tr.endTimeUtc - tr.startTimeUtc) / 3600000.0).coerceAtLeast(0.01)
                val avgSpeed = (tr.totalDistanceMeters / 1000.0) / durHours
                val durMin = ((tr.endTimeUtc - tr.startTimeUtc) / 60000).coerceAtLeast(1)
                val timeStr = "${sdfDate.format(Date(tr.startTimeUtc))} - ${sdfDate.format(Date(tr.endTimeUtc))} ($durMin phút)"
                rows.add(listOf(c("${idx + 1}", false, "center"), c(tr.title), c("${String.format(Locale.US, "%.2f", tr.totalDistanceMeters / 1000.0)} km"), c("${String.format(Locale.US, "%.1f", avgSpeed)} km/h"), c(timeStr)))
            }
            doc.addBorderedTable(listOf(700, 3200, 1500, 1500, 2455), rows)
        }
        if (polygons.isNotEmpty()) {
            bodyP("2. Vùng / Lô khảo sát diện tích (Polygon):", italic = true)
            val rows = mutableListOf(
                listOf(c("STT", true, "center"), c("Tên vùng / Lô", true), c("Chu vi", true), c("Diện tích", true))
            )
            polygons.forEachIndexed { idx, py ->
                rows.add(listOf(c("${idx + 1}", false, "center"), c(py.title), c("${String.format(Locale.US, "%.1f", py.perimeterMeters)} m"), c("${String.format(Locale.US, "%.2f", py.areaSquareMeters / 10000.0)} ha (${String.format(Locale.US, "%.0f", py.areaSquareMeters)} m²)")))
            }
            doc.addBorderedTable(listOf(700, 3600, 1800, 3255), rows)
        }

        // PHẦN VII
        heading("VII. DANH SÁCH ĐIỂM MỐC KHẢO SÁT VÀ HÌNH ẢNH HIỆN TRƯỜNG")
        if (waypoints.isNotEmpty()) {
            val rows = mutableListOf(
                listOf(c("STT", true, "center"), c("Tên điểm mốc", true), c("Tọa độ ($systemName)", true), c("Cao độ / Sai số", true), c("Mô tả / Ảnh hiện trường", true))
            )
            waypoints.forEachIndexed { idx, wp ->
                val (vx, vy) = CoordinateSystemConverter.fromWgs84(wp.latitude, wp.longitude, sysObj)
                val coordStr = "X=${String.format(Locale.US, "%.1f", vx)}\nY=${String.format(Locale.US, "%.1f", vy)}"
                val photoText = if (!wp.photoPath.isNullOrEmpty()) "[Ảnh: ${File(wp.photoPath!!).name}]" else ""
                val descStr = joinNonBlank("\n", wp.description, photoText)
                rows.add(listOf(c("${idx + 1}", false, "center"), c(wp.title), c(coordStr), c("${String.format(Locale.US, "%.1f", wp.altitude)}m (±${String.format(Locale.US, "%.1f", wp.accuracy)}m)"), c(descStr)))
            }
            doc.addBorderedTable(listOf(700, 2100, 2100, 1750, 2705), rows)
        } else {
            bodyP("Không có điểm mốc khảo sát trong ngày.")
        }

        if (journal != null && journal.notes.isNotBlank()) {
            heading("VIII. GHI CHÚ & ĐỀ XUẤT")
            bodyP(journal.notes)
        }

        doc.addParagraph("", fontSizePt = 11, spaceAfter = 100)
        doc.addSignatureBlock(officerName)
        return doc.writeToFile(context, outputFile)
    }

    fun exportDailyJournalToWord(
        context: Context,
        journal: DailyJournalEntity,
        systemName: String,
        officerName: String,
        unitName: String,
        departmentName: String = "",
        email: String = "",
        phone: String = "",
        outputFile: File? = null
    ): File? {
        val fileName = ReportNamingHelper.dailyJournalWord(officerName, journal.dateStr)
        val file = outputFile ?: File(getExportDirectory(context), fileName)
        val tkKhLo = formatCompartmentSubPlot(journal.compartment, journal.subCompartment, journal.plot)
        val infoLines = mutableListOf("Ngày thực hiện tuần tra: ${journal.dateStr}")
        if (journal.forestOwner.isNotBlank()) infoLines.add("Lâm phần: ${journal.forestOwner}")
        if (journal.forestCategory.isNotBlank()) infoLines.add("Loại rừng: ${journal.forestCategory}")
        if (tkKhLo.isNotEmpty()) infoLines.add("Tiểu khu / Khoảnh / Lô: $tkKhLo")
        if (journal.patrolCompartment.isNotBlank()) infoLines.add("Khu vực tuần tra: ${journal.patrolCompartment}")
        if (journal.patrolRoute.isNotBlank()) infoLines.add("Tuyến tuần tra: ${journal.patrolRoute}")
        if (journal.workVolume.isNotBlank()) infoLines.add("Khối lượng / Kết quả công việc: ${journal.workVolume}")
        if (journal.weather.isNotBlank()) infoLines.add("Thời tiết & Nhiệt độ: ${journal.weather}")
        if (journal.fireRiskLevel.isNotBlank()) infoLines.add("Cấp dự báo cháy rừng: ${journal.fireRiskLevel}")
        if (journal.patrolTeam.isNotBlank()) infoLines.add("Thành phần đoàn tuần tra: ${journal.patrolTeam}")

        try {
            val document = XWPFDocument()
            addProfessionalHeader(document, ReportNamingHelper.TITLE_DAILY_JOURNAL_WORD, unitName = unitName, departmentName = departmentName)
            addReporterInfo(document, officerName, unitName, departmentName, systemName, email, phone)

            val info = document.createParagraph()
            val infoRun = info.createRun()
            infoRun.fontFamily = "Times New Roman"
            infoRun.fontSize = 11
            infoLines.forEachIndexed { idx, line ->
                if (idx > 0) infoRun.addBreak()
                infoRun.setText(line)
            }
            infoRun.addBreak()

            val contentTitle = document.createParagraph()
            val ctRun = contentTitle.createRun()
            ctRun.isBold = true
            ctRun.fontSize = 13
            ctRun.fontFamily = "Times New Roman"
            ctRun.setText("I. NỘI DUNG VÀ DIỄN BIẾN TUẦN TRA:")

            val content = document.createParagraph()
            val cRun = content.createRun()
            cRun.fontFamily = "Times New Roman"
            cRun.fontSize = 12
            cRun.setText(journal.content)

            if (journal.linkedDataJson.isNotBlank()) {
                val dataTitle = document.createParagraph()
                val dtRun = dataTitle.createRun()
                dtRun.isBold = true
                dtRun.fontSize = 13
                dtRun.fontFamily = "Times New Roman"
                dtRun.addBreak()
                dtRun.setText("II. DỮ LIỆU THỰC ĐỊA GHI NHẬN TRONG NGÀY:")

                journal.linkedDataJson.split("\n").forEach { line ->
                    val dp = document.createParagraph()
                    val dr = dp.createRun()
                    dr.fontSize = 11
                    dr.fontFamily = "Times New Roman"
                    dr.setText(line)
                }
            }

            if (journal.notes.isNotBlank()) {
                val notesTitle = document.createParagraph()
                val ntRun = notesTitle.createRun()
                ntRun.isBold = true
                ntRun.fontSize = 13
                ntRun.fontFamily = "Times New Roman"
                ntRun.addBreak()
                ntRun.setText("III. GHI CHÚ BỔ SUNG & ĐỀ XUẤT:")

                val notes = document.createParagraph()
                val nRun = notes.createRun()
                nRun.fontFamily = "Times New Roman"
                nRun.fontSize = 12
                nRun.setText(journal.notes)
            }

            FileOutputStream(file).use { document.write(it) }
            document.close()
            MediaScannerConnection.scanFile(context, arrayOf(file.absolutePath), null, null)
            return file
        } catch (e: Throwable) {
            Log.e(TAG, "exportDailyJournalToWord failed, writing OOXML fallback: ${e.message}", e)
            val doc = OoxmlDocBuilder()
            doc.addProfessionalHeader(ReportNamingHelper.TITLE_DAILY_JOURNAL_WORD, unitName = unitName, departmentName = departmentName)
            doc.addReporterInfo(officerName, unitName, departmentName, systemName, email, phone)
            doc.addParagraph(infoLines.joinToString("\n"), fontSizePt = 11, spaceAfter = 120)

            doc.addParagraph("I. NỘI DUNG VÀ DIỄN BIẾN TUẦN TRA:", bold = true, fontSizePt = 13, spaceBefore = 80, spaceAfter = 60)
            if (journal.content.isNotBlank()) {
                doc.addParagraph(journal.content, fontSizePt = 12, spaceAfter = 100)
            }
            if (journal.linkedDataJson.isNotBlank()) {
                doc.addParagraph("II. DỮ LIỆU THỰC ĐỊA GHI NHẬN TRONG NGÀY:", bold = true, fontSizePt = 13, spaceBefore = 80, spaceAfter = 60)
                journal.linkedDataJson.split("\n").forEach { line ->
                    doc.addParagraph(line, fontSizePt = 11, spaceAfter = 40)
                }
            }
            if (journal.notes.isNotBlank()) {
                doc.addParagraph("III. GHI CHÚ BỔ SUNG & ĐỀ XUẤT:", bold = true, fontSizePt = 13, spaceBefore = 80, spaceAfter = 60)
                doc.addParagraph(journal.notes, fontSizePt = 12, spaceAfter = 100)
            }
            doc.addParagraph("", fontSizePt = 11, spaceAfter = 80)
            doc.addSignatureBlock(officerName)
            return doc.writeToFile(context, file)
        }
    }

    private fun writeStructuredFormDoc(
        context: Context,
        titleText: String,
        systemName: String,
        unitName: String,
        departmentName: String,
        sections: List<DocSection>,
        signatures: List<OoxmlDocBuilder.SignatureSlot>,
        file: File,
        logTag: String
    ): File? {
        val activeSections = sections.mapNotNull { sec ->
            val rows = sec.rows.filter { !it.omitIfBlank || it.value.isNotBlank() }
            if (rows.isEmpty()) null else DocSection(sec.heading, rows)
        }
        val createdAt = SimpleDateFormat("HH:mm 'ngày' dd/MM/yyyy", Locale.getDefault()).format(Date())
        val metaLine = "Hệ tọa độ: $systemName  |  Lập lúc: $createdAt"

        try {
            val document = XWPFDocument()
            addProfessionalHeader(document, titleText, unitName = unitName, departmentName = departmentName)

            val metaP = document.createParagraph().apply {
                alignment = ParagraphAlignment.CENTER
                spacingAfter = 140
            }
            metaP.createRun().apply {
                fontFamily = "Times New Roman"
                fontSize = 10
                isItalic = true
                setText(metaLine)
            }

            activeSections.forEach { sec ->
                val pHead = document.createParagraph().apply {
                    spacingBefore = 180
                    spacingAfter = 60
                    runCatching {
                        isKeepNext = true
                        borderBottom = Borders.SINGLE
                    }
                }
                pHead.createRun().apply {
                    fontFamily = "Times New Roman"
                    fontSize = 12
                    isBold = true
                    runCatching { color = "1E3A5F" }
                    setText(sec.heading)
                }

                val table = document.createTable(sec.rows.size, 2)
                stylePoiTableBordersAndMargins(table)
                sec.rows.forEachIndexed { idx, row ->
                    val tableRow = table.getRow(idx)
                    val leftCell = tableRow.getCell(0)
                    val rightCell = tableRow.getCell(1)
                    runCatching {
                        leftCell.setWidth("3100")
                        leftCell.color = "F8FAFC"
                        rightCell.setWidth("6255")
                    }
                    val lp = leftCell.paragraphs.firstOrNull() ?: leftCell.addParagraph()
                    lp.createRun().apply {
                        fontFamily = "Times New Roman"
                        fontSize = 11
                        isBold = true
                        setText(row.label)
                    }
                    val rp = rightCell.paragraphs.firstOrNull() ?: rightCell.addParagraph()
                    val rRun = rp.createRun().apply {
                        fontFamily = "Times New Roman"
                        fontSize = 11
                        isItalic = row.valueItalic
                    }
                    row.value.split("\n").forEachIndexed { lineIdx, line ->
                        if (lineIdx > 0) rRun.addBreak()
                        rRun.setText(line)
                    }
                }
            }

            addSignatureTable(document, signatures)
            FileOutputStream(file).use { document.write(it) }
            document.close()
            runCatching { MediaScannerConnection.scanFile(context, arrayOf(file.absolutePath), null, null) }
            return file
        } catch (e: Throwable) {
            Log.e(TAG, "$logTag failed, writing OOXML fallback: ${e.message}", e)
            val doc = OoxmlDocBuilder()
            doc.addProfessionalHeader(titleText, unitName = unitName, departmentName = departmentName)
            doc.addParagraph(metaLine, italic = true, fontSizePt = 10, align = "center", spaceBefore = 0, spaceAfter = 140)
            activeSections.forEach { sec ->
                doc.addSectionHeading(sec.heading)
                doc.addKeyValueSectionTable(sec.rows, fontSizePt = 11)
            }
            doc.addSignatureSlots(signatures)
            return doc.writeToFile(context, file)
        }
    }

    fun exportPatrolLogToWord(
        context: Context,
        log: PatrolLogEntity,
        systemName: String,
        unitName: String,
        departmentName: String = "",
        email: String = "",
        phone: String = "",
        outputFile: File? = null
    ): File? {
        val fileName = ReportNamingHelper.patrolWord(log.leaderName, ReportNamingHelper.formatDate(log.discoveryTimeUtc), log.id)
        val file = outputFile ?: File(getExportDirectory(context), fileName)
        val tkKhLo = formatCompartmentSubPlot(log.compartment, log.subCompartment, log.plot)
        val detectedAt = SimpleDateFormat("HH:mm 'ngày' dd/MM/yyyy", Locale.getDefault()).format(Date(log.discoveryTimeUtc))
        val contactInfo = joinNonBlank(
            " | ",
            phone.trim().takeIf { it.isNotEmpty() }?.let { "SĐT: $it" },
            email.trim().takeIf { it.isNotEmpty() }?.let { "Email: $it" }
        )
        val wgsInfo = joinNonBlank(
            " | ",
            "Vĩ độ ${String.format(Locale.US, "%.6f", log.latitude)}°, Kinh độ ${String.format(Locale.US, "%.6f", log.longitude)}°",
            log.altitude.takeIf { it != 0.0 }?.let { "Cao độ: ${String.format(Locale.US, "%.1f", it)} m" },
            log.accuracy.takeIf { it > 0f }?.let { "Sai số: ±${String.format(Locale.US, "%.1f", it)} m" }
        )

        val sections = listOf(
            DocSection(
                "I. THÔNG TIN CHUNG VÀ ĐOÀN KIỂM TRA",
                listOf(
                    DocFieldRow("Trưởng đoàn / Người lập biên bản", log.leaderName),
                    DocFieldRow("Đơn vị công tác", unitName),
                    DocFieldRow("Bộ phận", departmentName),
                    DocFieldRow("Thông tin liên hệ", contactInfo, omitIfBlank = true),
                    DocFieldRow("Thời điểm phát hiện", detectedAt),
                    DocFieldRow("Thời gian xảy ra vi phạm", log.violationTime)
                )
            ),
            DocSection(
                "II. VỊ TRÍ LÂM PHẦN VÀ TỌA ĐỘ THỰC ĐỊA",
                listOf(
                    DocFieldRow("Lâm phần", log.forestOwner),
                    DocFieldRow("Địa điểm phát hiện", log.violationLocation),
                    DocFieldRow("Tiểu khu / Khoảnh / Lô", tkKhLo),
                    DocFieldRow("Loại rừng", log.forestCategory),
                    DocFieldRow("Tọa độ thực địa ($systemName)", "X = ${String.format(Locale.US, "%.2f", log.vn2000X)} m; Y = ${String.format(Locale.US, "%.2f", log.vn2000Y)} m"),
                    DocFieldRow("Tọa độ địa lý (WGS84)", wgsInfo)
                )
            ),
            DocSection(
                "III. NỘI DUNG VI PHẠM VÀ ĐỐI TƯỢNG LIÊN QUAN",
                listOf(
                    DocFieldRow("Hành vi vi phạm", log.incidentType),
                    DocFieldRow("Lĩnh vực vi phạm", log.violationField),
                    DocFieldRow("Căn cứ pháp lý", log.legalBasis),
                    DocFieldRow("Đối tượng vi phạm", log.violatorName),
                    DocFieldRow("Số CCCD / CMND", log.violatorIdCard),
                    DocFieldRow("Địa chỉ thường trú", log.violatorAddress),
                    DocFieldRow("Số điện thoại liên hệ", log.violatorPhone),
                    DocFieldRow("Cá nhân / Tổ chức liên quan", log.relatedPersons)
                )
            ),
            DocSection(
                "IV. HIỆN TRƯỜNG, TANG VẬT, KHỐI LƯỢNG VÀ BIỆN PHÁP XỬ LÝ",
                listOf(
                    DocFieldRow("Ghi nhận tại hiện trường", log.onSiteRecordings),
                    DocFieldRow("Tang vật, phương tiện tạm giữ", log.confiscatedTools),
                    DocFieldRow("Khối lượng / Số lượng", log.confiscatedVolume),
                    DocFieldRow("Biện pháp xử lý tại chỗ", log.onSiteAction),
                    DocFieldRow("Hồ sơ / Sơ đồ đính kèm", summarizeAttachments(log.photoPath, log.mapExtractPdfPath), omitIfBlank = true),
                    DocFieldRow("Ghi chú", log.notes)
                )
            )
        )

        val patrolSigSlots = listOf(
            OoxmlDocBuilder.SignatureSlot("ĐOÀN KIỂM TRA", "(Ký, ghi rõ họ tên)", log.signatureTeamPath, ""),
            OoxmlDocBuilder.SignatureSlot("CÁ NHÂN VI PHẠM", "(Ký, ghi rõ họ tên)", log.signatureViolatorPath, log.violatorName),
            OoxmlDocBuilder.SignatureSlot("NGƯỜI LẬP BIÊN BẢN", "(Ký, ghi rõ họ tên)", log.signatureCreatorPath, log.leaderName)
        )

        return writeStructuredFormDoc(
            context = context,
            titleText = ReportNamingHelper.TITLE_PATROL_WORD,
            systemName = systemName,
            unitName = unitName,
            departmentName = departmentName,
            sections = sections,
            signatures = patrolSigSlots,
            file = file,
            logTag = "exportPatrolLogToWord"
        )
    }

    fun exportFloraFaunaLogToWord(
        context: Context,
        log: FloraFaunaLogEntity,
        systemName: String,
        unitName: String,
        departmentName: String = "",
        email: String = "",
        phone: String = "",
        outputFile: File? = null
    ): File? {
        val fileName = ReportNamingHelper.floraFaunaWord(log.officerName, ReportNamingHelper.formatDate(log.timestampUtc), log.id)
        val file = outputFile ?: File(getExportDirectory(context), fileName)
        val tkKhLo = formatCompartmentSubPlot(log.compartment, log.subCompartment, log.plot)
        val recordedAt = SimpleDateFormat("HH:mm 'ngày' dd/MM/yyyy", Locale.getDefault()).format(Date(log.timestampUtc))
        val contactInfo = joinNonBlank(
            " | ",
            phone.trim().takeIf { it.isNotEmpty() }?.let { "SĐT: $it" },
            email.trim().takeIf { it.isNotEmpty() }?.let { "Email: $it" }
        )
        val wgsInfo = joinNonBlank(
            " | ",
            "Vĩ độ ${String.format(Locale.US, "%.6f", log.latitude)}°, Kinh độ ${String.format(Locale.US, "%.6f", log.longitude)}°",
            log.altitude.takeIf { it != 0.0 }?.let { "Cao độ: ${String.format(Locale.US, "%.1f", it)} m" }
        )

        val sections = listOf(
            DocSection(
                "I. THÔNG TIN CHUNG ĐỢT ĐIỀU TRA",
                listOf(
                    DocFieldRow("Cán bộ điều tra / Ghi nhận", log.officerName),
                    DocFieldRow("Đơn vị công tác", unitName),
                    DocFieldRow("Bộ phận", departmentName),
                    DocFieldRow("Thông tin liên hệ", contactInfo, omitIfBlank = true),
                    DocFieldRow("Thời điểm ghi nhận", recordedAt)
                )
            ),
            DocSection(
                "II. VỊ TRÍ LÂM PHẦN VÀ TỌA ĐỘ THỰC ĐỊA",
                listOf(
                    DocFieldRow("Lâm phần", log.forestOwner),
                    DocFieldRow("Tiểu khu / Khoảnh / Lô", tkKhLo),
                    DocFieldRow("Loại rừng", log.forestCategory),
                    DocFieldRow("Tọa độ thực địa ($systemName)", "X = ${String.format(Locale.US, "%.1f", log.vn2000X)} m; Y = ${String.format(Locale.US, "%.1f", log.vn2000Y)} m"),
                    DocFieldRow("Tọa độ địa lý (WGS84)", wgsInfo)
                )
            ),
            DocSection(
                "III. ĐỊNH DANH LOÀI VÀ TÌNH TRẠNG BẢO TỒN",
                listOf(
                    DocFieldRow("Tên loài (Tiếng Việt)", log.vietnameseName),
                    DocFieldRow("Tên khoa học (Scientific Name)", log.scientificName, valueItalic = true),
                    DocFieldRow("Danh mục / Nhóm bảo vệ", log.protectionGroup),
                    DocFieldRow("Tình trạng bảo tồn (IUCN)", log.iucnStatus)
                )
            ),
            DocSection(
                "IV. ĐẶC ĐIỂM HÌNH THÁI, SỐ LƯỢNG VÀ CHỈ TIÊU ĐO ĐẾM",
                listOf(
                    DocFieldRow("Đặc điểm hình thái nhận dạng", log.appearanceDescription),
                    DocFieldRow("Bộ phận đặc trưng / Dấu vết", log.features),
                    DocFieldRow("Số lượng cá thể", log.count),
                    DocFieldRow("Mật độ", log.density),
                    DocFieldRow("Chiều cao vút ngọn (Hvn)", log.treeHeight.trim().takeIf { it.isNotEmpty() }?.let { "$it m" } ?: ""),
                    DocFieldRow("Đường kính thân (D13)", log.diameterDbh.trim().takeIf { it.isNotEmpty() }?.let { "$it cm" } ?: "")
                )
            ),
            DocSection(
                "V. SINH THÁI, SINH CẢNH, MÔI TRƯỜNG, MẪU VẬT VÀ GHI CHÚ",
                listOf(
                    DocFieldRow("Loại sinh cảnh rừng", log.habitatType),
                    DocFieldRow("Nhiệt độ môi trường", log.temperature.trim().takeIf { it.isNotEmpty() }?.let { "$it°C" } ?: ""),
                    DocFieldRow("Độ ẩm không khí", log.humidity.trim().takeIf { it.isNotEmpty() }?.let { "$it%" } ?: ""),
                    DocFieldRow("Độ tán che của vòm lá", log.canopyCover),
                    DocFieldRow("Thực vật đồng sinh / Sinh thái", log.surroundingPlants),
                    DocFieldRow("Mẫu vật thu thập", log.specimens),
                    DocFieldRow("Hồ sơ / Sơ đồ đính kèm", summarizeAttachments(log.photoPath, log.mapExtractPdfPath), omitIfBlank = true),
                    DocFieldRow("Ghi chú", log.notes)
                )
            )
        )

        val ffSigSlots = listOf(
            OoxmlDocBuilder.SignatureSlot("ĐẠI DIỆN ĐƠN VỊ", "(Ký, ghi rõ họ tên)", log.signatureReviewerPath, ""),
            OoxmlDocBuilder.SignatureSlot("NGƯỜI LẬP BIÊN BẢN", "(Ký, ghi rõ họ tên)", log.signatureCreatorPath, log.officerName)
        )

        return writeStructuredFormDoc(
            context = context,
            titleText = ReportNamingHelper.TITLE_FLORA_FAUNA_WORD,
            systemName = systemName,
            unitName = unitName,
            departmentName = departmentName,
            sections = sections,
            signatures = ffSigSlots,
            file = file,
            logTag = "exportFloraFaunaLogToWord"
        )
    }

    fun exportNaturalImpactLogToWord(
        context: Context,
        log: NaturalImpactLogEntity,
        systemName: String,
        unitName: String,
        departmentName: String = "",
        email: String = "",
        phone: String = "",
        outputFile: File? = null
    ): File? {
        val fileName = ReportNamingHelper.naturalImpactWord(log.officerName, ReportNamingHelper.formatDate(log.timestampUtc), log.id)
        val file = outputFile ?: File(getExportDirectory(context), fileName)
        val finalCause = if (log.cause == "Khác") log.otherCause else log.cause
        val tkKhLo = formatCompartmentSubPlot(log.compartment, log.subCompartment, log.plot)
        val recordedAt = SimpleDateFormat("HH:mm 'ngày' dd/MM/yyyy", Locale.getDefault()).format(Date(log.timestampUtc))
        val contactInfo = joinNonBlank(
            " | ",
            phone.trim().takeIf { it.isNotEmpty() }?.let { "SĐT: $it" },
            email.trim().takeIf { it.isNotEmpty() }?.let { "Email: $it" }
        )
        val wgsInfo = joinNonBlank(
            " | ",
            "Vĩ độ ${String.format(Locale.US, "%.6f", log.latitude)}°, Kinh độ ${String.format(Locale.US, "%.6f", log.longitude)}°",
            log.altitude.takeIf { it != 0.0 }?.let { "Cao độ: ${String.format(Locale.US, "%.1f", it)} m" }
        )

        val sections = listOf(
            DocSection(
                "I. THÔNG TIN CHUNG VÀ THỜI ĐIỂM GHI NHẬN",
                listOf(
                    DocFieldRow("Cán bộ kiểm tra / Ghi nhận", log.officerName),
                    DocFieldRow("Đơn vị công tác", unitName),
                    DocFieldRow("Bộ phận", departmentName),
                    DocFieldRow("Thông tin liên hệ", contactInfo, omitIfBlank = true),
                    DocFieldRow("Thời điểm ghi nhận", recordedAt),
                    DocFieldRow("Thời điểm xảy ra sự cố", log.occurrenceTime)
                )
            ),
            DocSection(
                "II. VỊ TRÍ LÂM PHẦN VÀ TỌA ĐỘ KHU VỰC ẢNH HƯỞNG",
                listOf(
                    DocFieldRow("Lâm phần", log.forestOwner),
                    DocFieldRow("Tiểu khu / Khoảnh / Lô", tkKhLo),
                    DocFieldRow("Loại rừng", log.forestCategory.ifEmpty { log.damagedForestType }),
                    DocFieldRow("Tọa độ thực địa ($systemName)", "X = ${String.format(Locale.US, "%.1f", log.vn2000X)} m; Y = ${String.format(Locale.US, "%.1f", log.vn2000Y)} m"),
                    DocFieldRow("Tọa độ địa lý (WGS84)", wgsInfo)
                )
            ),
            DocSection(
                "III. PHÂN LOẠI TÁC ĐỘNG, NGUYÊN NHÂN, DIỆN TÍCH VÀ BIẾN ĐỘNG RỪNG",
                listOf(
                    DocFieldRow("Loại hình tác động", log.impactType),
                    DocFieldRow("Nguyên nhân", finalCause),
                    DocFieldRow("Mức độ thiệt hại", log.fireSeverity),
                    DocFieldRow("Diện tích rừng bị ảnh hưởng", formatAreaAndHa(log.affectedArea, log.affectedAreaHa)),
                    DocFieldRow("Trạng thái rừng trước tác động", log.statusBefore),
                    DocFieldRow("Trạng thái rừng sau tác động", log.statusAfter)
                )
            ),
            DocSection(
                "IV. THIỆT HẠI TÀI NGUYÊN, KHỐI LƯỢNG, KHẮC PHỤC VÀ GHI CHÚ",
                listOf(
                    DocFieldRow("Thiệt hại tài nguyên rừng", log.resourceDamage),
                    DocFieldRow("Khối lượng thiệt hại", log.damageVolume),
                    DocFieldRow("Đề xuất biện pháp khắc phục", log.remediationProposal),
                    DocFieldRow("Hồ sơ / Sơ đồ đính kèm", summarizeAttachments(log.photoPath, log.mapExtractPdfPath), omitIfBlank = true),
                    DocFieldRow("Ghi chú", log.notes)
                )
            )
        )

        val niSigSlots = listOf(
            OoxmlDocBuilder.SignatureSlot("ĐẠI DIỆN ĐƠN VỊ", "(Ký, ghi rõ họ tên)", log.signatureReviewerPath, ""),
            OoxmlDocBuilder.SignatureSlot("NGƯỜI LẬP BIÊN BẢN", "(Ký, ghi rõ họ tên)", log.signatureCreatorPath, log.officerName)
        )

        return writeStructuredFormDoc(
            context = context,
            titleText = ReportNamingHelper.TITLE_NATURAL_IMPACT_WORD,
            systemName = systemName,
            unitName = unitName,
            departmentName = departmentName,
            sections = sections,
            signatures = niSigSlots,
            file = file,
            logTag = "exportNaturalImpactLogToWord"
        )
    }
}
