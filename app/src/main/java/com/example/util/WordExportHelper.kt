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
        val lr = lp.createRun()
        lr.fontFamily = "Times New Roman"
        lr.fontSize = 11
        lr.isBold = true
        val finalUnit = unitName.trim().ifEmpty { "ĐƠN VỊ KIỂM LÂM / QUẢN LÝ RỪNG" }.uppercase()
        lr.setText(finalUnit)
        lr.addBreak()
        val lr2 = lp.createRun()
        lr2.fontFamily = "Times New Roman"
        lr2.fontSize = 10
        val finalDept = departmentName.trim().ifEmpty { "Dự án Bảo vệ Rừng - Đại Thành" }
        lr2.setText(finalDept)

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

    private fun addReporterInfo(document: XWPFDocument, officerName: String, unitName: String, departmentName: String = "", systemName: String, email: String = "", phone: String = "") {
        val info = document.createParagraph()
        info.createRun().apply {
            fontSize = 11
            fontFamily = "Times New Roman"
            setText("Cán bộ báo cáo / Trưởng đoàn: ${officerName.ifEmpty { "Cán bộ Kiểm lâm" }}")
            addBreak()
            setText("Đơn vị công tác / Chủ rừng: ${unitName.ifEmpty { "Hạt Kiểm lâm / Ban quản lý rừng" }}")
            addBreak()
            if (departmentName.isNotBlank()) {
                setText("Bộ phận / Đội / Trạm: $departmentName")
                addBreak()
            }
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
            Log.e(TAG, "exportSummaryToWord failed, writing fallback: ${e.message}", e)
            writeFallbackTextFile(outputFile, title, content)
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

            val sysObj = CoordinateSystemConverter.SYSTEMS.find { it.name == systemName || it.id == systemName } ?: CoordinateSystemConverter.SYSTEMS[0]

            fun addHeading(title: String) {
                val p = document.createParagraph()
                p.spacingBefore = 200
                p.spacingAfter = 100
                val r = p.createRun()
                r.fontFamily = "Times New Roman"
                r.fontSize = 12
                r.isBold = true
                r.setText(title)
            }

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

            val t1 = document.createTable(8, 3)
            setCell(t1, 0, 0, "STT", isBold = true, align = ParagraphAlignment.CENTER)
            setCell(t1, 0, 1, "Hạng mục dữ liệu thực địa", isBold = true)
            setCell(t1, 0, 2, "Khối lượng / Kết quả ghi nhận", isBold = true)

            setCell(t1, 1, 0, "1", align = ParagraphAlignment.CENTER)
            setCell(t1, 1, 1, "Nhật ký công tác tuần tra bảo vệ rừng")
            setCell(t1, 1, 2, if (journal != null) "Đã hoàn thành (Khu vực: ${journal.patrolCompartment.ifEmpty { "Lâm phận chung" }})" else "Chưa lập nhật ký riêng")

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
            setCell(t1, 5, 2, "${patrols.size} vụ việc phát hiện/xử lý")

            setCell(t1, 6, 0, "6", align = ParagraphAlignment.CENTER)
            setCell(t1, 6, 1, "Ghi nhận loài động vật, thực vật rừng")
            setCell(t1, 6, 2, "${ffLogs.size} lần ghi nhận thực địa")

            setCell(t1, 7, 0, "7", align = ParagraphAlignment.CENTER)
            setCell(t1, 7, 1, "Tác động tự nhiên, thiên tai, cháy rừng")
            setCell(t1, 7, 2, "${niLogs.size} điểm tác động/sự cố ghi nhận")

            // --- PHẦN II: NHẬT KÝ TUẦN TRA RỪNG (CÔNG TÁC NGÀY) ---
            addHeading("II. NHẬT KÝ TUẦN TRA BẢO VỆ RỪNG HẰNG NGÀY")
            if (journal != null) {
                addBodyParagraph("• Thời tiết thực địa: ${journal.weather.ifEmpty { "Thời tiết bình thường, thuận lợi công tác" }}")
                addBodyParagraph("• Thành phần đoàn công tác: ${journal.patrolTeam.ifEmpty { officerName }}")
                addBodyParagraph("• Tuyến tuần tra / Tiểu khu, Khoảnh: ${journal.patrolCompartment.ifEmpty { "Theo kế hoạch tuần tra được duyệt" }}")
                addBodyParagraph("• Nội dung diễn biến tuần tra:\n${journal.content}")
                if (journal.notes.isNotBlank()) {
                    addBodyParagraph("• Tồn tại, khó khăn & Ghi chú:\n${journal.notes}")
                }
            } else {
                addBodyParagraph("Đoàn công tác tiến hành tuần tra, kiểm tra thực địa theo kế hoạch và nhiệm vụ được phân công.")
            }

            // --- PHẦN III: CHI TIẾT CÁC VỤ VIỆC TUẦN TRA PHÁT HIỆN ---
            addHeading("III. CHI TIẾT CÁC VỤ VIỆC TUẦN TRA PHÁT HIỆN (NHẬT KÝ SỰ VỤ)")
            if (patrols.isNotEmpty()) {
                val t3 = document.createTable(patrols.size + 1, 6)
                setCell(t3, 0, 0, "STT", isBold = true, align = ParagraphAlignment.CENTER)
                setCell(t3, 0, 1, "Thời gian", isBold = true)
                setCell(t3, 0, 2, "Hành vi / Sự vụ", isBold = true)
                setCell(t3, 0, 3, "Vị trí & Tọa độ ($systemName)", isBold = true)
                setCell(t3, 0, 4, "Đối tượng / Tang vật", isBold = true)
                setCell(t3, 0, 5, "Xử lý tại chỗ", isBold = true)

                val sdfTime = SimpleDateFormat("HH:mm dd/MM", Locale.getDefault())
                patrols.forEachIndexed { idx, p ->
                    val r = idx + 1
                    val (vx, vy) = CoordinateSystemConverter.fromWgs84(p.latitude, p.longitude, sysObj)
                    val locStr = "TK ${p.compartment}, Kh ${p.subCompartment}, Lô ${p.plot}\nX=${String.format(Locale.US, "%.1f", vx)}, Y=${String.format(Locale.US, "%.1f", vy)}"
                    val targetStr = "ĐT: ${p.violatorName.ifEmpty { "Chưa xác định" }}\nTang vật: ${p.confiscatedTools.ifEmpty { "Không" }} (${p.confiscatedVolume})"
                    setCell(t3, r, 0, "${idx + 1}", align = ParagraphAlignment.CENTER)
                    setCell(t3, r, 1, sdfTime.format(Date(p.discoveryTimeUtc)))
                    setCell(t3, r, 2, "${p.incidentType}\n(${p.violationField})")
                    setCell(t3, r, 3, locStr)
                    setCell(t3, r, 4, targetStr)
                    setCell(t3, r, 5, p.onSiteAction.ifEmpty { "Lập biên bản ghi nhận" })
                }
            } else {
                addBodyParagraph("Trong ngày tuần tra, đoàn công tác không phát hiện hành vi xâm hại hoặc vi phạm quy định pháp luật lâm nghiệp trên địa bàn.")
            }

            // --- PHẦN IV: THEO DÕI ĐỘNG VẬT, THỰC VẬT RỪNG ---
            addHeading("IV. THEO DÕI ĐỘNG VẬT, THỰC VẬT RỪNG NGUY CẤP, QUÝ HIẾM")
            if (ffLogs.isNotEmpty()) {
                val t4 = document.createTable(ffLogs.size + 1, 6)
                setCell(t4, 0, 0, "STT", isBold = true, align = ParagraphAlignment.CENTER)
                setCell(t4, 0, 1, "Tên loài (Việt & KH)", isBold = true)
                setCell(t4, 0, 2, "Danh mục bảo vệ", isBold = true)
                setCell(t4, 0, 3, "Số lượng / Sinh cảnh", isBold = true)
                setCell(t4, 0, 4, "Tọa độ VN2000 ($systemName)", isBold = true)
                setCell(t4, 0, 5, "Đặc điểm / Mẫu vật", isBold = true)

                ffLogs.forEachIndexed { idx, f ->
                    val r = idx + 1
                    val (vx, vy) = CoordinateSystemConverter.fromWgs84(f.latitude, f.longitude, sysObj)
                    val nameStr = "${f.vietnameseName.ifEmpty { f.appearanceDescription }}\n(${f.scientificName.ifEmpty { "Chưa xác định" }})"
                    val coordStr = "X=${String.format(Locale.US, "%.1f", vx)}\nY=${String.format(Locale.US, "%.1f", vy)}"
                    setCell(t4, r, 0, "${idx + 1}", align = ParagraphAlignment.CENTER)
                    setCell(t4, r, 1, nameStr)
                    setCell(t4, r, 2, f.protectionGroup.ifEmpty { "Thông thường" })
                    setCell(t4, r, 3, "${f.count} cá thể\n${f.habitatType}")
                    setCell(t4, r, 4, coordStr)
                    setCell(t4, r, 5, "${f.features}\n${f.specimens}")
                }
            } else {
                addBodyParagraph("Không phát hiện hoặc ghi nhận cá thể động thực vật rừng thuộc danh mục nguy cấp, quý hiếm trong đợt kiểm tra.")
            }

            // --- PHẦN V: TÁC ĐỘNG TỰ NHIÊN, THIÊN TAI ĐẾN RỪNG ---
            addHeading("V. GHI NHẬN TÁC ĐỘNG TỰ NHIÊN, THIÊN TAI ĐẾN TÀI NGUYÊN RỪNG")
            if (niLogs.isNotEmpty()) {
                val t5 = document.createTable(niLogs.size + 1, 6)
                setCell(t5, 0, 0, "STT", isBold = true, align = ParagraphAlignment.CENTER)
                setCell(t5, 0, 1, "Loại hình tác động", isBold = true)
                setCell(t5, 0, 2, "Nguyên nhân / Mức độ", isBold = true)
                setCell(t5, 0, 3, "Diện tích (ha) & Vị trí", isBold = true)
                setCell(t5, 0, 4, "Tọa độ VN2000 ($systemName)", isBold = true)
                setCell(t5, 0, 5, "Thiệt hại tài nguyên", isBold = true)

                niLogs.forEachIndexed { idx, n ->
                    val r = idx + 1
                    val (vx, vy) = CoordinateSystemConverter.fromWgs84(n.latitude, n.longitude, sysObj)
                    val finalCause = if (n.cause == "Khác") n.otherCause else n.cause
                    val locStr = "${n.affectedAreaHa} ha\nTK ${n.compartment}, Kh ${n.subCompartment}"
                    val coordStr = "X=${String.format(Locale.US, "%.1f", vx)}\nY=${String.format(Locale.US, "%.1f", vy)}"
                    setCell(t5, r, 0, "${idx + 1}", align = ParagraphAlignment.CENTER)
                    setCell(t5, r, 1, n.impactType.ifEmpty { "Tự nhiên" })
                    setCell(t5, r, 2, "$finalCause\n(Cấp: ${n.fireSeverity})")
                    setCell(t5, r, 3, locStr)
                    setCell(t5, r, 4, coordStr)
                    setCell(t5, r, 5, n.resourceDamage.ifEmpty { "Không đáng kể" })
                }
            } else {
                addBodyParagraph("Lâm phận ổn định, không ghi nhận thiệt hại do sạt lở, bão lũ, sâu bệnh hay cháy rừng.")
            }

            // --- PHẦN VI: DANH SÁCH TUYẾN TUẦN TRA & VÙNG DIỆN TÍCH ---
            addHeading("VI. DANH SÁCH TUYẾN ĐƯỜNG TUẦN TRA (TRACKLOGS) VÀ VÙNG DIỆN TÍCH")
            if (tracks.isNotEmpty()) {
                addBodyParagraph("1. Tuyến đường tuần tra (Tracklog):", isItalic = true)
                val tTrack = document.createTable(tracks.size + 1, 5)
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
                val tPoly = document.createTable(polygons.size + 1, 4)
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
                val tWp = document.createTable(waypoints.size + 1, 5)
                setCell(tWp, 0, 0, "STT", isBold = true, align = ParagraphAlignment.CENTER)
                setCell(tWp, 0, 1, "Tên điểm mốc", isBold = true)
                setCell(tWp, 0, 2, "Tọa độ VN2000 ($systemName)", isBold = true)
                setCell(tWp, 0, 3, "Cao độ / Sai số", isBold = true)
                setCell(tWp, 0, 4, "Mô tả / Ảnh hiện trường", isBold = true)

                waypoints.forEachIndexed { idx, wp ->
                    val r = idx + 1
                    val (vx, vy) = CoordinateSystemConverter.fromWgs84(wp.latitude, wp.longitude, sysObj)
                    val coordStr = "X=${String.format(Locale.US, "%.1f", vx)}\nY=${String.format(Locale.US, "%.1f", vy)}"
                    val photoName = if (!wp.photoPath.isNullOrEmpty()) File(wp.photoPath!!).name else "Không ảnh"
                    val descStr = "${wp.description.ifEmpty { "Ghi nhận mốc" }}\n[Ảnh: $photoName]"
                    setCell(tWp, r, 0, "${idx + 1}", align = ParagraphAlignment.CENTER)
                    setCell(tWp, r, 1, wp.title)
                    setCell(tWp, r, 2, coordStr)
                    setCell(tWp, r, 3, "${String.format(Locale.US, "%.1f", wp.altitude)}m (±${String.format(Locale.US, "%.1f", wp.accuracy)}m)")
                    setCell(tWp, r, 4, descStr)
                }
            } else {
                addBodyParagraph("Không có điểm mốc khảo sát lẻ trong ngày.")
            }

            // --- PHẦN VIII: ĐÁNH GIÁ CHUNG VÀ KIẾN NGHỊ ---
            addHeading("VIII. ĐÁNH GIÁ CHUNG VÀ KIẾN NGHỊ")
            addBodyParagraph("1. Đánh giá chung: Tổ tuần tra đã hoàn thành tốt các chỉ tiêu tuần tra, bảo vệ rừng trên lâm phận được giao trong ngày; dữ liệu thực địa (tọa độ, ảnh chụp, tracklog) đã được lưu trữ và tổng hợp đầy đủ theo quy định chuyên ngành.")
            addBodyParagraph("2. Kiến nghị, đề xuất: Đề nghị duy trì các đợt tuần tra định kỳ và đột xuất tại các khu vực trọng điểm có nguy cơ xâm hại cao, tiếp tục kiểm tra rà soát lâm phận theo kế hoạch.")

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
            val lrSignSub = lpSign.createRun()
            lrSignSub.fontFamily = "Times New Roman"
            lrSignSub.fontSize = 10
            lrSignSub.isItalic = true
            lrSignSub.setText("(Trưởng trạm / Lãnh đạo Đơn vị)")
            lrSignSub.addBreak(); lrSignSub.addBreak(); lrSignSub.addBreak(); lrSignSub.addBreak()
            val lrSignName = lpSign.createRun()
            lrSignName.fontFamily = "Times New Roman"
            lrSignName.fontSize = 11
            lrSignName.isItalic = true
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
            rrSign.addBreak(); rrSign.addBreak(); rrSign.addBreak(); rrSign.addBreak()
            val rrSignName = rpSign.createRun()
            rrSignName.fontFamily = "Times New Roman"
            rrSignName.fontSize = 11
            rrSignName.isBold = true
            rrSignName.setText(officerName.ifEmpty { "Cán bộ Kiểm lâm" })

            FileOutputStream(outputFile).use { document.write(it) }
            document.close()
            MediaScannerConnection.scanFile(context, arrayOf(outputFile.absolutePath), null, null)
            outputFile
        } catch (e: Throwable) {
            Log.e(TAG, "exportComprehensiveDailyReportToWord failed, fallback: ${e.message}", e)
            val fallbackContent = "Báo cáo thực địa ngày $dateStr\nCán bộ: $officerName\nĐơn vị: $unitName\n" +
                    "- Số điểm: ${waypoints.size}\n- Tuyến: ${tracks.size}\n- Vùng: ${polygons.size}\n" +
                    "- Sự vụ: ${patrols.size}\n- ĐTV: ${ffLogs.size}\n- Tác động TN: ${niLogs.size}"
            exportSummaryToWord(context, "BÁO CÁO KẾT QUẢ TUẦN TRA, KIỂM TRA THỰC ĐỊA BẢO VỆ RỪNG", fallbackContent, outputFile, unitName, departmentName)
        }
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
        try {
            val document = XWPFDocument()
            addProfessionalHeader(document, ReportNamingHelper.TITLE_DAILY_JOURNAL_WORD, unitName = unitName, departmentName = departmentName)
            addReporterInfo(document, officerName, unitName, departmentName, systemName, email, phone)
            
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
        try {
            val document = XWPFDocument()
            addProfessionalHeader(document, ReportNamingHelper.TITLE_PATROL_WORD, unitName = unitName, departmentName = departmentName)
            addReporterInfo(document, log.leaderName, unitName, departmentName, systemName, email, phone)
            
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
        try {
            val document = XWPFDocument()
            addProfessionalHeader(document, ReportNamingHelper.TITLE_FLORA_FAUNA_WORD, unitName = unitName, departmentName = departmentName)
            addReporterInfo(document, log.officerName, unitName, departmentName, systemName, email, phone)
            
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
        try {
            val document = XWPFDocument()
            addProfessionalHeader(document, ReportNamingHelper.TITLE_NATURAL_IMPACT_WORD, unitName = unitName, departmentName = departmentName)
            addReporterInfo(document, log.officerName, unitName, departmentName, systemName, email, phone)
            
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
