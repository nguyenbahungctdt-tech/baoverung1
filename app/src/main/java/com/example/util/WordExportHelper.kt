package com.baoverung.app.util

import android.content.Context
import android.media.MediaScannerConnection
import android.util.Log
import com.baoverung.app.data.local.entity.DailyJournalEntity
import com.baoverung.app.data.local.entity.FloraFaunaLogEntity
import com.baoverung.app.data.local.entity.NaturalImpactLogEntity
import com.baoverung.app.data.local.entity.PatrolLogEntity
import com.baoverung.app.gis.CoordinateSystemConverter.toNonAccent
import org.apache.poi.xwpf.usermodel.*
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.*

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

    private fun addProfessionalHeader(document: XWPFDocument, titleText: String, subTitleText: String = "CỘNG HÒA XÃ HỘI CHỦ NGHĨA VIỆT NAM\nĐộc lập - Tự do - Hạnh phúc") {
        val headerTable = document.createTable(1, 2)
        headerTable.removeBorders()

        val leftCell = headerTable.getRow(0).getCell(0)
        val lp = leftCell.paragraphs.firstOrNull() ?: leftCell.addParagraph()
        lp.alignment = ParagraphAlignment.CENTER
        val lr = lp.createRun()
        lr.fontFamily = "Times New Roman"
        lr.fontSize = 11
        lr.isBold = true
        lr.setText("ĐƠN VỊ KIỂM LÂM / QUẢN LÝ RỪNG")
        lr.addBreak()
        val lr2 = lp.createRun()
        lr2.fontFamily = "Times New Roman"
        lr2.fontSize = 10
        lr2.setText("Dự án Bảo vệ Rừng - Đại Thành")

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

    private fun addReporterInfo(document: XWPFDocument, officerName: String, unitName: String, systemName: String, email: String = "", phone: String = "") {
        val info = document.createParagraph()
        info.createRun().apply {
            fontSize = 11
            fontFamily = "Times New Roman"
            setText("Cán bộ báo cáo / Trưởng đoàn: ${officerName.ifEmpty { "Cán bộ Kiểm lâm" }}")
            addBreak()
            setText("Đơn vị công tác / Chủ rừng: ${unitName.ifEmpty { "Hạt Kiểm lâm / Ban quản lý rừng" }}")
            addBreak()
            if (email.isNotEmpty()) {
                setText("Email liên hệ: $email")
                addBreak()
            }
            if (phone.isNotEmpty()) {
                setText("Số điện thoại: $phone")
                addBreak()
            }
            setText("Hệ tọa độ trích xuất: $systemName")
            addBreak()
            setText("Thời điểm lập báo cáo: ${SimpleDateFormat("HH:mm:ss 'ngày' dd/MM/yyyy", Locale.getDefault()).format(Date())}")
        }
        document.createParagraph().createRun().addBreak()
    }

    private fun writeFallbackTextFile(file: File, header: String, content: String): File {
        return try {
            val fullText = "${header.uppercase()}\n" +
                    "----------------------------------------\n" +
                    "$content\n\n" +
                    "Thời gian xuất file: ${SimpleDateFormat("HH:mm:ss dd/MM/yyyy", Locale.getDefault()).format(Date())}"
            file.writeText(fullText, Charsets.UTF_8)
            file
        } catch (e: Throwable) {
            Log.e(TAG, "Fallback file write failed: ${e.message}")
            file
        }
    }

    fun exportSummaryToWord(context: Context, title: String, content: String, outputFile: File): File? {
        return try {
            val document = XWPFDocument()
            
            val pTitle = document.createParagraph()
            pTitle.alignment = ParagraphAlignment.CENTER
            val rTitle = pTitle.createRun()
            rTitle.isBold = true
            rTitle.fontSize = 14
            rTitle.fontFamily = "Times New Roman"
            rTitle.setText(title.uppercase())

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
            Log.e(TAG, "exportSummaryToWord failed, writing fallback: ${e.message}", e)
            writeFallbackTextFile(outputFile, title, content)
        }
    }

    fun exportDailyJournalToWord(context: Context, journal: DailyJournalEntity, systemName: String, officerName: String, unitName: String, email: String = "", phone: String = "", outputFile: File? = null): File? {
        val fileName = "NhatKy_HangNgay_${journal.dateStr}_${System.currentTimeMillis()}".toNonAccent() + ".docx"
        val file = outputFile ?: File(getExportDirectory(context), fileName)
        try {
            val document = XWPFDocument()
            addProfessionalHeader(document, "NHẬT KÝ TUẦN TRA BẢO VỆ RỪNG HÀNG NGÀY")
            addReporterInfo(document, officerName, unitName, systemName, email, phone)
            
            val info = document.createParagraph()
            val infoRun = info.createRun()
            infoRun.fontFamily = "Times New Roman"
            infoRun.fontSize = 11
            infoRun.setText("Ngày thực hiện tuần tra: ${journal.dateStr}")
            infoRun.addBreak()

            if (journal.province.isNotEmpty() || journal.district.isNotEmpty() || journal.commune.isNotEmpty()) {
                infoRun.setText("Địa bàn hành chính: ${listOf(journal.commune, journal.district, journal.province).filter { it.isNotEmpty() }.joinToString(", ")}")
                infoRun.addBreak()
            }

            if (journal.patrolCompartment.isNotEmpty()) {
                infoRun.setText("Khu vực tuần tra (Tiểu khu / Khoảnh): ${journal.patrolCompartment}")
                infoRun.addBreak()
            }

            if (journal.weather.isNotEmpty()) {
                infoRun.setText("Thời tiết & Nhiệt độ: ${journal.weather}")
                infoRun.addBreak()
            }

            if (journal.fireRiskLevel.isNotEmpty()) {
                infoRun.setText("Cấp dự báo cháy rừng: ${journal.fireRiskLevel}")
                infoRun.addBreak()
            }

            if (journal.patrolTeam.isNotEmpty()) {
                infoRun.setText("Thành phần đoàn tuần tra: ${journal.patrolTeam}")
                infoRun.addBreak()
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
            cRun.setText(journal.content.ifEmpty { "Đoàn đã tiến hành tuần tra theo đúng kế hoạch, tuyến tuần tra đảm bảo an toàn." })
            
            if (journal.linkedDataJson.isNotEmpty()) {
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
            
            if (journal.notes.isNotEmpty()) {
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
            Log.e(TAG, "exportDailyJournalToWord failed, writing fallback: ${e.message}", e)
            val summary = "Ngày: ${journal.dateStr}\nThời tiết: ${journal.weather}\nĐoàn tuần tra: ${journal.patrolTeam}\nNội dung:\n${journal.content}\nGhi chú:\n${journal.notes}"
            return writeFallbackTextFile(file, "NHẬT KÝ TUẦN TRA BẢO VỆ RỪNG HÀNG NGÀY", summary)
        }
    }

    fun exportPatrolLogToWord(context: Context, log: PatrolLogEntity, systemName: String, unitName: String, email: String = "", phone: String = "", outputFile: File? = null): File? {
        val fileName = "BienBan_ViPham_${log.id}_${System.currentTimeMillis()}".toNonAccent() + ".docx"
        val file = outputFile ?: File(getExportDirectory(context), fileName)
        try {
            val document = XWPFDocument()
            addProfessionalHeader(document, "BIÊN BẢN GHI NHẬN VI PHẠM PHÁPLUẬT LÂM NGHIỆP")
            addReporterInfo(document, log.leaderName, unitName, systemName, email, phone)
            
            val info = document.createParagraph()
            val infoRun = info.createRun()
            infoRun.fontFamily = "Times New Roman"
            infoRun.fontSize = 11
            infoRun.setText("Hành vi vi phạm: ${log.incidentType}")
            infoRun.addBreak()
            infoRun.setText("Thời điểm phát hiện: ${SimpleDateFormat("HH:mm 'ngày' dd/MM/yyyy", Locale.getDefault()).format(Date(log.discoveryTimeUtc))}")
            infoRun.addBreak()
            infoRun.setText("Vị trí vi phạm: ${log.violationLocation.ifEmpty { "Tiểu khu ${log.compartment}, Khoảnh ${log.subCompartment}, Lô ${log.plot}" }}")
            infoRun.addBreak()
            infoRun.setText("Tọa độ thực địa VN2000: X = ${String.format("%.2f", log.vn2000X)} m, Y = ${String.format("%.2f", log.vn2000Y)} m ($systemName)")
            infoRun.addBreak()
            infoRun.setText("Tọa độ WGS84: Vĩ độ ${String.format("%.6f", log.latitude)}°, Kinh độ ${String.format("%.6f", log.longitude)}°")
            infoRun.addBreak()
            infoRun.setText("Căn cứ pháp lý xử lý: ${log.legalBasis.ifEmpty { "Nghị định 146/2026/NĐ-CP & Luật Lâm nghiệp 2017" }}")
            infoRun.addBreak()
            infoRun.addBreak()

            val table = document.createTable(9, 2)
            fun setCell(r: Int, c: Int, t: String, b: Boolean = false) {
                val cell = table.getRow(r).getCell(c)
                val p = cell.paragraphs.firstOrNull() ?: cell.addParagraph()
                val run = p.createRun()
                run.isBold = b
                run.fontSize = 11
                run.fontFamily = "Times New Roman"
                run.setText(t)
            }

            setCell(0, 0, "Đối tượng vi phạm", true); setCell(0, 1, log.violatorName.ifEmpty { "Chưa xác định (đang xác minh)" })
            setCell(1, 0, "Số CCCD / CMND", true); setCell(1, 1, log.violatorIdCard.ifEmpty { "Chưa có" })
            setCell(2, 0, "Địa chỉ thường trú", true); setCell(2, 1, log.violatorAddress.ifEmpty { "Chưa có" })
            setCell(3, 0, "Số điện thoại liên hệ", true); setCell(3, 1, log.violatorPhone.ifEmpty { "Chưa có" })
            setCell(4, 0, "Loại rừng / Đơn vị quản lý", true); setCell(4, 1, "${log.forestCategory} - ${log.forestOwner}")
            setCell(5, 0, "Tiểu khu / Khoảnh / Lô", true); setCell(5, 1, "TK ${log.compartment}, Khoảnh ${log.subCompartment}, Lô ${log.plot}")
            setCell(6, 0, "Tang vật / Khối lượng thu giữ", true); setCell(6, 1, "${log.confiscatedTools} | Khối lượng: ${log.confiscatedVolume}")
            setCell(7, 0, "Biện pháp xử lý tại chỗ", true); setCell(7, 1, log.onSiteAction)
            setCell(8, 0, "Ghi chú & Tình tiết tăng nặng/giảm nhẹ", true); setCell(8, 1, log.notes)
            
            FileOutputStream(file).use { document.write(it) }
            document.close()
            MediaScannerConnection.scanFile(context, arrayOf(file.absolutePath), null, null)
            return file
        } catch (e: Throwable) {
            Log.e(TAG, "exportPatrolLogToWord failed, writing fallback: ${e.message}", e)
            val summary = "Hành vi: ${log.incidentType}\nThời gian: ${log.violationTime}\nĐịa điểm: ${log.violationLocation}\nĐối tượng: ${log.violatorName}\nTang vật: ${log.confiscatedTools}\nBiện pháp: ${log.onSiteAction}"
            return writeFallbackTextFile(file, "BIÊN BẢN GHI NHẬN VI PHẠM PHÁPLUẬT LÂM NGHIỆP", summary)
        }
    }

    fun exportFloraFaunaLogToWord(context: Context, log: FloraFaunaLogEntity, systemName: String, unitName: String, email: String = "", phone: String = "", outputFile: File? = null): File? {
        val fileName = "NhatKy_DongThucVat_${log.id}_${System.currentTimeMillis()}".toNonAccent() + ".docx"
        val file = outputFile ?: File(getExportDirectory(context), fileName)
        try {
            val document = XWPFDocument()
            addProfessionalHeader(document, "PHIẾU GHI NHẬN ĐỘNG THỰC VẬT RỪNG")
            addReporterInfo(document, log.officerName, unitName, systemName, email, phone)
            
            val info = document.createParagraph().createRun()
            info.fontFamily = "Times New Roman"
            info.fontSize = 11
            info.setText("Tên loài (Tiếng Việt): ${log.vietnameseName.ifEmpty { log.appearanceDescription }}")
            info.addBreak()
            info.setText("Tên khoa học (Scientific Name): ${log.scientificName.ifEmpty { "Chưa xác định" }}")
            info.addBreak()
            info.setText("Danh mục bảo vệ (NĐ 85/2025/NĐ-CP): ${log.protectionGroup}")
            info.addBreak()
            info.setText("Thời điểm ghi nhận: ${SimpleDateFormat("HH:mm 'ngày' dd/MM/yyyy", Locale.getDefault()).format(Date(log.timestampUtc))}")
            info.addBreak()
            info.setText("Vị trí VN2000: X = ${String.format("%.1f", log.vn2000X)} m, Y = ${String.format("%.1f", log.vn2000Y)} m ($systemName)")
            info.addBreak()

            val table = document.createTable(9, 2)
            fun setCell(r: Int, c: Int, t: String, b: Boolean = false) {
                val cell = table.getRow(r).getCell(c)
                val p = cell.paragraphs.firstOrNull() ?: cell.addParagraph()
                p.createRun().apply { isBold = b; fontSize = 11; fontFamily = "Times New Roman"; setText(t) }
            }

            setCell(0, 0, "Đặc điểm hình thái nhận dạng", true); setCell(0, 1, log.appearanceDescription)
            setCell(1, 0, "Bộ phận đặc trưng / Dấu vết", true); setCell(1, 1, log.features)
            setCell(2, 0, "Số lượng cá thể / Mật độ", true); setCell(2, 1, "${log.count} (Mật độ: ${log.density})")
            setCell(3, 0, "Loại sinh cảnh rừng", true); setCell(3, 1, log.habitatType)
            setCell(4, 0, "Chiều cao vút ngọn / Đường kính D13", true); setCell(4, 1, "Chiều cao: ${log.treeHeight} m | Đường kính D13: ${log.diameterDbh} cm")
            setCell(5, 0, "Nhiệt độ / Độ ẩm môi trường", true); setCell(5, 1, "${log.temperature}°C / ${log.humidity}%")
            setCell(6, 0, "Độ tán che của vòm lá", true); setCell(6, 1, log.canopyCover)
            setCell(7, 0, "Tiểu khu / Khoảnh / Lô", true); setCell(7, 1, "TK ${log.compartment}, Khoảnh ${log.subCompartment}, Lô ${log.plot}")
            setCell(8, 0, "Mẫu vật thu thập (nếu có)", true); setCell(8, 1, log.specimens)

            FileOutputStream(file).use { document.write(it) }
            document.close()
            MediaScannerConnection.scanFile(context, arrayOf(file.absolutePath), null, null)
            return file
        } catch (e: Throwable) {
            Log.e(TAG, "exportFloraFaunaLogToWord failed, writing fallback: ${e.message}", e)
            val summary = "Tên loài: ${log.vietnameseName}\nSố lượng: ${log.count}\nSinh cảnh: ${log.habitatType}\nĐặc điểm: ${log.features}"
            return writeFallbackTextFile(file, "PHIẾU GHI NHẬN ĐỘNG THỰC VẬT RỪNG", summary)
        }
    }

    fun exportNaturalImpactLogToWord(context: Context, log: NaturalImpactLogEntity, systemName: String, unitName: String, email: String = "", phone: String = "", outputFile: File? = null): File? {
        val fileName = "NhatKy_TacDongTN_${log.id}_${System.currentTimeMillis()}".toNonAccent() + ".docx"
        val file = outputFile ?: File(getExportDirectory(context), fileName)
        try {
            val document = XWPFDocument()
            addProfessionalHeader(document, "PHIẾU GHI NHẬN THIÊN TAI VÀ TÁC ĐỘNG TỰ NHIÊN ĐẾN RỪNG")
            addReporterInfo(document, log.officerName, unitName, systemName, email, phone)
            
            val info = document.createParagraph().createRun()
            info.fontFamily = "Times New Roman"
            info.fontSize = 11
            val finalCause = if (log.cause == "Khác") log.otherCause else log.cause
            info.setText("Loại tác động / Nguyên nhân: ${log.impactType} ($finalCause)")
            info.addBreak()
            info.setText("Thời điểm ghi nhận: ${SimpleDateFormat("HH:mm 'ngày' dd/MM/yyyy", Locale.getDefault()).format(Date(log.timestampUtc))}")
            info.addBreak()
            info.setText("Vị trí VN2000: X = ${String.format("%.1f", log.vn2000X)} m, Y = ${String.format("%.1f", log.vn2000Y)} m ($systemName)")
            info.addBreak()

            val table = document.createTable(7, 2)
            fun setCell(r: Int, c: Int, t: String, b: Boolean = false) {
                val cell = table.getRow(r).getCell(c)
                val p = cell.paragraphs.firstOrNull() ?: cell.addParagraph()
                p.createRun().apply { isBold = b; fontSize = 11; fontFamily = "Times New Roman"; setText(t) }
            }

            setCell(0, 0, "Nguyên nhân / Loại hình tác động", true); setCell(0, 1, "${log.impactType} - $finalCause (Mức độ: ${log.fireSeverity})")
            setCell(1, 0, "Diện tích rừng bị ảnh hưởng", true); setCell(1, 1, "${log.affectedArea} (tương đương ${log.affectedAreaHa} ha)")
            setCell(2, 0, "Tiểu khu / Khoảnh / Lô", true); setCell(2, 1, "TK ${log.compartment}, Khoảnh ${log.subCompartment}, Lô ${log.plot}")
            setCell(3, 0, "Trạng thái rừng (Trước / Sau)", true); setCell(3, 1, "${log.statusBefore} / ${log.statusAfter}")
            setCell(4, 0, "Thiệt hại tài nguyên rừng", true); setCell(4, 1, log.resourceDamage)
            setCell(5, 0, "Thời điểm xảy ra sự cố", true); setCell(5, 1, log.occurrenceTime)
            setCell(6, 0, "Đề xuất biện pháp khắc phục", true); setCell(6, 1, "")

            FileOutputStream(file).use { document.write(it) }
            document.close()
            MediaScannerConnection.scanFile(context, arrayOf(file.absolutePath), null, null)
            return file
        } catch (e: Throwable) {
            Log.e(TAG, "exportNaturalImpactLogToWord failed, writing fallback: ${e.message}", e)
            val finalCause = if (log.cause == "Khác") log.otherCause else log.cause
            val summary = "Nguyên nhân: $finalCause\nDiện tích ảnh hưởng: ${log.affectedArea}\nThiệt hại: ${log.resourceDamage}\nThời gian: ${log.occurrenceTime}"
            return writeFallbackTextFile(file, "PHIẾU GHI NHẬN THIÊN TAI VÀ TÁC ĐỘNG TỰ NHIÊN ĐẾN RỪNG", summary)
        }
    }
}
