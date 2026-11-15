package com.baoverung.app.util

import com.baoverung.app.gis.CoordinateSystemConverter.toNonAccent
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Bộ sinh tên tệp tin và tiêu đề tài liệu chuẩn hóa duy nhất trên toàn hệ thống.
 * Áp dụng thống nhất cho:
 * 1. Lưu máy nội bộ (Documents/BaoVeRung)
 * 2. Gửi qua Gmail (Tên tệp đính kèm & Tiêu đề Subject)
 * 3. Đồng bộ lên Google Drive (Tên tệp upload & Thư mục phân loại)
 * 4. Đồng bộ lên Web Quản trị (Firebase DB & Storage)
 *
 * Quy tắc đặt tên duy nhất 1 kiểu: [loaibaocao]_[tencanbo]_[ngay_thang][_id].[ext] (Lưu không dấu, chữ thường)
 */
object ReportNamingHelper {

    /**
     * Chuẩn hóa tên cán bộ thành dạng viết liền không dấu, chữ thường (VD: "Nguyễn Bá Hưng" -> "nguyenbahung")
     */
    fun cleanOfficerName(name: String?): String {
        if (name.isNullOrBlank()) return "canbo"
        val clean = name.trim().toNonAccent().replace("[^a-zA-Z0-9]".toRegex(), "").lowercase(Locale.ROOT)
        return if (clean.isNotBlank()) clean else "canbo"
    }

    /**
     * Chuẩn hóa ngày tháng từ timestamp thành dạng dd_MM_yyyy (VD: 11_11_2026)
     */
    fun formatDate(timestampUtc: Long): String {
        return SimpleDateFormat("dd_MM_yyyy", Locale.getDefault()).format(Date(timestampUtc))
    }

    /**
     * Chuẩn hóa chuỗi ngày tháng bất kỳ (dd/MM/yyyy, yyyy-MM-dd...) thành dạng dd_MM_yyyy
     */
    fun formatDate(dateStr: String?): String {
        if (dateStr.isNullOrBlank()) {
            return SimpleDateFormat("dd_MM_yyyy", Locale.getDefault()).format(Date())
        }
        val clean = dateStr.trim().replace("/", "_").replace("-", "_")
        val parts = clean.split("_")
        // Nếu là yyyy_MM_dd -> chuyển về dd_MM_yyyy
        return if (parts.size == 3 && parts[0].length == 4) {
            "${parts[2]}_${parts[1]}_${parts[0]}"
        } else {
            clean
        }
    }

    // ==========================================
    // 1. BIÊN BẢN SỰ VỤ VI PHẠM (PATROL LOGS)
    // ==========================================
    const val TITLE_PATROL_WORD = "BIÊN BẢN GHI NHẬN VI PHẠM PHÁP LUẬT LÂM NGHIỆP"
    const val LABEL_PATROL = "Biên bản ghi nhận sự vụ vi phạm"

    fun patrolWord(officer: String, date: String, id: Long): String {
        return "bienban_suvu_${cleanOfficerName(officer)}_${formatDate(date)}_id$id.docx"
    }

    fun patrolGpx(officer: String, date: String, id: Long): String {
        return "bienban_suvu_${cleanOfficerName(officer)}_${formatDate(date)}_id$id.gpx"
    }

    fun patrolEmailSubject(incidentType: String, officer: String, date: String): String {
        return "[BIÊN BẢN SỰ VỤ VI PHẠM] $incidentType - ${cleanOfficerName(officer)} - ${formatDate(date)}"
    }

    // ==========================================
    // 2. PHIẾU GHI NHẬN ĐỘNG THỰC VẬT RỪNG (FLORA FAUNA)
    // ==========================================
    const val TITLE_FLORA_FAUNA_WORD = "PHIẾU GHI NHẬN ĐỘNG THỰC VẬT RỪNG"
    const val LABEL_FLORA_FAUNA = "Phiếu ghi nhận động thực vật rừng"

    fun floraFaunaWord(officer: String, date: String, id: Long): String {
        return "phieughinhan_dongthucvat_${cleanOfficerName(officer)}_${formatDate(date)}_id$id.docx"
    }

    fun floraFaunaGpx(officer: String, date: String, id: Long): String {
        return "phieughinhan_dongthucvat_${cleanOfficerName(officer)}_${formatDate(date)}_id$id.gpx"
    }

    fun floraFaunaEmailSubject(speciesName: String, officer: String, date: String): String {
        return "[PHIẾU GHI NHẬN ĐỘNG THỰC VẬT] $speciesName - ${cleanOfficerName(officer)} - ${formatDate(date)}"
    }

    // ==========================================
    // 3. PHIẾU GHI NHẬN TÁC ĐỘNG TỰ NHIÊN (NATURAL IMPACTS)
    // ==========================================
    const val TITLE_NATURAL_IMPACT_WORD = "PHIẾU GHI NHẬN THIÊN TAI VÀ TÁC ĐỘNG TỰ NHIÊN ĐẾN RỪNG"
    const val LABEL_NATURAL_IMPACT = "Phiếu ghi nhận tác động tài nguyên rừng"

    fun naturalImpactWord(officer: String, date: String, id: Long): String {
        return "phieughinhan_tacdongtn_${cleanOfficerName(officer)}_${formatDate(date)}_id$id.docx"
    }

    fun naturalImpactGpx(officer: String, date: String, id: Long): String {
        return "phieughinhan_tacdongtn_${cleanOfficerName(officer)}_${formatDate(date)}_id$id.gpx"
    }

    fun naturalImpactEmailSubject(cause: String, officer: String, date: String): String {
        return "[PHIẾU GHI NHẬN TÁC ĐỘNG TÀI NGUYÊN] $cause - ${cleanOfficerName(officer)} - ${formatDate(date)}"
    }

    // ==========================================
    // 4. NHẬT KÝ TUẦN TRA HẰNG NGÀY (DAILY JOURNAL)
    // ==========================================
    const val TITLE_DAILY_JOURNAL_WORD = "NHẬT KÝ TUẦN TRA BẢO VỆ RỪNG HẰNG NGÀY"
    const val LABEL_DAILY_JOURNAL = "Nhật ký tuần tra bảo vệ rừng hằng ngày"

    fun dailyJournalWord(officer: String, date: String): String {
        return "nhatky_hangngay_${cleanOfficerName(officer)}_${formatDate(date)}.docx"
    }

    fun dailyJournalEmailSubject(officer: String, date: String): String {
        return "[NHẬT KÝ TUẦN TRA HẰNG NGÀY] Ngày ${formatDate(date)} - ${cleanOfficerName(officer)}"
    }

    // ==========================================
    // 5. BÁO CÁO THỰC ĐỊA TỔNG HỢP / BÁO CÁO NGÀY (DAILY / FIELD REPORT)
    // ==========================================
    const val TITLE_DAILY_REPORT_WORD = "BÁO CÁO KẾT QUẢ TUẦN TRA, KIỂM TRA THỰC ĐỊA BẢO VỆ RỪNG"
    const val LABEL_DAILY_REPORT = "Báo cáo kết quả tuần tra thực địa theo ngày"

    fun dailyReportWord(officer: String, date: String): String {
        return "baocao_thucdia_${cleanOfficerName(officer)}_${formatDate(date)}.docx"
    }

    fun dailyReportZip(officer: String, date: String): String {
        return "baocao_thucdia_${cleanOfficerName(officer)}_${formatDate(date)}.zip"
    }

    fun dailyReportEmailSubject(officer: String, date: String): String {
        return "[BÁO CÁO THỰC ĐỊA BẢO VỆ RỪNG] Ngày ${formatDate(date)} - ${cleanOfficerName(officer)}"
    }

    // ==========================================
    // 6. BÁO CÁO NGAY (SỰ VỤ NÓNG / KHẨN CẤP)
    // ==========================================
    const val TITLE_URGENT_REPORT_WORD = "BÁO CÁO NHANH SỰ VỤ NÓNG / VI PHẠM PHÁP LUẬT LÂM NGHIỆP"
    const val LABEL_URGENT_REPORT = "Báo cáo nhanh sự vụ"

    fun urgentReportWord(officer: String, date: String, id: Long): String {
        return "baocao_ngay_suvu_${cleanOfficerName(officer)}_${formatDate(date)}_id$id.docx"
    }

    fun urgentReportEmailSubject(incidentType: String, officer: String, date: String): String {
        return "[BÁO CÁO NGAY - SỰ VỤ NÓNG] $incidentType - ${cleanOfficerName(officer)} - ${formatDate(date)}"
    }

    // ==========================================
    // 7. BÁO CÁO ĐỊNH KỲ (PERIODIC REPORT)
    // ==========================================
    const val TITLE_PERIODIC_REPORT_WORD = "BÁO CÁO KẾT QUẢ TUẦN TRA BẢO VỆ RỪNG ĐỊNH KỲ"
    const val LABEL_PERIODIC_REPORT = "Báo cáo tuần tra rừng định kỳ"

    fun periodicReportWord(officer: String, date: String): String {
        return "baocao_dinhky_${cleanOfficerName(officer)}_${formatDate(date)}.docx"
    }

    fun periodicReportZip(officer: String, date: String): String {
        return "baocao_dinhky_${cleanOfficerName(officer)}_${formatDate(date)}.zip"
    }

    fun periodicReportEmailSubject(officer: String, date: String): String {
        return "[BÁO CÁO TUẦN TRA ĐỊNH KỲ] Ngày ${formatDate(date)} - ${cleanOfficerName(officer)}"
    }

    // ==========================================
    // 8. CÁC ĐỐI TƯỢNG BẢN ĐỒ (TRACKLOG, WAYPOINT, POLYGON, BACKUP)
    // ==========================================
    const val TITLE_WAYPOINT_WORD = "BÁO CÁO ĐIỂM MỐC KHẢO SÁT THỰC ĐỊA"
    const val TITLE_TRACK_WORD = "BÁO CÁO VỆT TUẦN TRA TRACKLOG"
    const val TITLE_POLYGON_WORD = "BÁO CÁO VÙNG DIỆN TÍCH KIỂM TRA"

    fun waypointEmailSubject(title: String, officer: String, date: String): String {
        return "[ĐIỂM MỐC] $title - ${cleanOfficerName(officer)} - ${formatDate(date)}"
    }

    fun trackEmailSubject(title: String, officer: String, date: String): String {
        return "[VỆT TUẦN TRA TRACKLOG] $title - ${cleanOfficerName(officer)} - ${formatDate(date)}"
    }

    fun polygonEmailSubject(title: String, officer: String, date: String): String {
        return "[VÙNG KIỂM TRA] $title - ${cleanOfficerName(officer)} - ${formatDate(date)}"
    }

    fun trackGpx(officer: String, date: String, id: Long): String {
        return "tracklog_${cleanOfficerName(officer)}_${formatDate(date)}_id$id.gpx"
    }

    fun waypointGpx(officer: String, date: String, id: Long): String {
        return "diemmoc_${cleanOfficerName(officer)}_${formatDate(date)}_id$id.gpx"
    }

    fun waypointsBatchGpx(officer: String, date: String): String {
        return "diemmoc_${cleanOfficerName(officer)}_${formatDate(date)}.gpx"
    }

    fun polygonGpx(officer: String, date: String, id: Long): String {
        return "vungkiemtra_${cleanOfficerName(officer)}_${formatDate(date)}_id$id.gpx"
    }

    fun backupJson(officer: String, date: String): String {
        return "dulieu_${cleanOfficerName(officer)}_${formatDate(date)}.json"
    }

    fun photoFileName(officer: String, date: String, id: Long, index: Int = 0): String {
        return "anh_hientruong_${cleanOfficerName(officer)}_${formatDate(date)}_id${id}_$index.jpg"
    }
}
