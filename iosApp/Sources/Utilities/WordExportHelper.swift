import Foundation

/// Pure-Swift OOXML (.docx) generator — không phụ thuộc Apache POI hay thư viện ngoài.
/// Tạo tệp .docx hợp lệ (ZIP STORE + CRC32 + [Content_Types].xml + word/document.xml).
enum WordExportHelper {

    static func exportDirectory() -> URL {
        let dir = StorageUtils.rootDirectory().appendingPathComponent("Reports", isDirectory: true)
        try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        return dir
    }

    // MARK: - 1. Biên bản sự vụ vi phạm
    static func exportPatrolLogToDocx(_ log: PatrolLogEntity, user: UserSession, province: String) throws -> URL {
        let w = DocxBuilder()
        w.addHeader(unit: user.effectiveUnit(), title: "BIÊN BẢN GHI NHẬN SỰ VỤ VI PHẠM", subtitle: "Lĩnh vực: \(log.violationField)")
        w.addKeyValueRows([
            ("Loại vụ việc", log.incidentType),
            ("Thời gian phát hiện", ReportNamingHelper.formatDisplayDateTime(log.discoveryTimeUtc)),
            ("Trưởng đoàn / Cán bộ lập", log.leaderName.isEmpty ? user.effectiveName() : log.leaderName),
            ("Địa bàn", "Lô \(log.plot), Khoảnh \(log.subCompartment), TK \(log.compartment), \(log.commune), \(log.district), \(log.province.isEmpty ? province : log.province)"),
            ("Chủ rừng / Lâm phần", log.forestOwner),
            ("Loại rừng", log.forestCategory),
            ("Tọa độ WGS-84", String(format: "%.6f, %.6f (Cao: %.1fm)", log.latitude, log.longitude, log.altitude)),
            ("Tọa độ VN-2000", String(format: "X = %.2f | Y = %.2f (sai số ±%.1fm)", log.vn2000X, log.vn2000Y, log.accuracy)),
            ("Người vi phạm", "\(log.violatorName) — CCCD: \(log.violatorIdCard)"),
            ("Địa chỉ / SĐT người vi phạm", "\(log.violatorAddress) — \(log.violatorPhone)"),
            ("Tang vật / Phương tiện", log.confiscatedTools),
            ("Khối lượng lâm sản thu giữ", log.confiscatedVolume),
            ("Căn cứ pháp lý", log.legalBasis),
            ("Ghi nhận tại hiện trường", log.onSiteRecordings),
            ("Biện pháp xử lý tại chỗ", log.onSiteAction),
            ("Ghi chú", log.notes)
        ])
        w.addSignatureRow(["ĐOÀN KIỂM TRA", "CÁ NHÂN VI PHẠM", "NGƯỜI LẬP BIÊN BẢN"], officer: log.leaderName.isEmpty ? user.effectiveName() : log.leaderName)
        let name = "BienBan_SuVu_\(ReportNamingHelper.cleanOfficerName(user.effectiveName()))_\(ReportNamingHelper.formatDate(log.discoveryTimeUtc)).docx"
        return try w.writeDocx(to: exportDirectory().appendingPathComponent(name))
    }

    // MARK: - 2. Nhật ký tuần tra hằng ngày
    static func exportDailyJournalToDocx(_ j: DailyJournalEntity, user: UserSession) throws -> URL {
        let w = DocxBuilder()
        w.addHeader(unit: user.effectiveUnit(), title: "NHẬT KÝ TUẦN TRA RỪNG HẰNG NGÀY", subtitle: "Ngày: \(j.dateStr)")
        w.addKeyValueRows([
            ("Cán bộ thực hiện", user.effectiveName()),
            ("Đơn vị / Bộ phận", "\(user.effectiveDepartment()) - \(user.effectiveUnit())"),
            ("Thời tiết & Nhiệt độ", j.weather),
            ("Cấp dự báo cháy rừng (PCCR)", j.fireRiskLevel),
            ("Thành phần đoàn tuần tra", j.patrolTeam),
            ("Tuyến tuần tra", j.patrolRoute),
            ("Địa bàn", "Lô \(j.plot), Khoảnh \(j.subCompartment), TK \(j.compartment)"),
            ("Loại rừng / Chủ rừng", "\(j.forestCategory) — \(j.forestOwner)"),
            ("Nội dung thực hiện", j.content),
            ("Khối lượng công việc", j.workVolume),
            ("Ghi chú", j.notes)
        ])
        w.addSignatureRow(["LÃNH ĐẠO ĐƠN VỊ", "NGƯỜI LẬP NHẬT KÝ"], officer: user.effectiveName())
        let name = "NhatKy_\(j.dateStr)_\(ReportNamingHelper.cleanOfficerName(user.effectiveName())).docx"
        return try w.writeDocx(to: exportDirectory().appendingPathComponent(name))
    }

    // MARK: - 3. Phiếu điều tra Động thực vật
    static func exportFloraFaunaLogToDocx(_ f: FloraFaunaLogEntity, user: UserSession) throws -> URL {
        let w = DocxBuilder()
        w.addHeader(unit: user.effectiveUnit(), title: "PHIẾU ĐIỀU TRA ĐỘNG - THỰC VẬT RỪNG", subtitle: "Thời gian: \(ReportNamingHelper.formatDisplayDateTime(f.timestampUtc))")
        w.addKeyValueRows([
            ("Cán bộ điều tra", f.officerName.isEmpty ? user.effectiveName() : f.officerName),
            ("Tên tiếng Việt", f.vietnameseName),
            ("Tên khoa học", f.scientificName),
            ("Nhóm bảo vệ (NĐ 85/2025)", f.protectionGroup),
            ("Tình trạng IUCN", f.iucnStatus),
            ("Số lượng / Mật độ", "\(f.count) \(f.density)"),
            ("Chiều cao / Đường kính D13", "H = \(f.treeHeight) m | D13 = \(f.diameterDbh) cm"),
            ("Sinh cảnh / Độ tàn che", "\(f.habitatType) | Tàn che: \(f.canopyCover)"),
            ("Tọa độ WGS-84", String(format: "%.6f, %.6f", f.latitude, f.longitude)),
            ("Tọa độ VN-2000", String(format: "X = %.2f | Y = %.2f", f.vn2000X, f.vn2000Y)),
            ("Địa bàn", "Lô \(f.plot), Khoảnh \(f.subCompartment), TK \(f.compartment)"),
            ("Loại rừng / Chủ rừng", "\(f.forestCategory) — \(f.forestOwner)"),
            ("Mô tả hình thái", f.appearanceDescription),
            ("Đặc điểm nhận dạng", f.features),
            ("Ghi chú", f.notes)
        ])
        w.addSignatureRow(["NGƯỜI KIỂM TRA", "NGƯỜI ĐIỀU TRA"], officer: f.officerName.isEmpty ? user.effectiveName() : f.officerName)
        let name = "DieuTra_DTV_\(ReportNamingHelper.cleanOfficerName(user.effectiveName()))_\(ReportNamingHelper.formatDate(f.timestampUtc)).docx"
        return try w.writeDocx(to: exportDirectory().appendingPathComponent(name))
    }

    // MARK: - 4. Phiếu tác động thiên nhiên / cháy rừng
    static func exportNaturalImpactLogToDocx(_ imp: NaturalImpactLogEntity, user: UserSession) throws -> URL {
        let w = DocxBuilder()
        w.addHeader(unit: user.effectiveUnit(), title: "PHIẾU GHI NHẬN TÁC ĐỘNG THIÊN NHIÊN / CHÁY RỪNG", subtitle: "Thời gian: \(ReportNamingHelper.formatDisplayDateTime(imp.timestampUtc))")
        w.addKeyValueRows([
            ("Cán bộ ghi nhận", imp.officerName.isEmpty ? user.effectiveName() : imp.officerName),
            ("Loại tác động", imp.impactType),
            ("Nguyên nhân", imp.cause),
            ("Mức độ cháy / hư hại", imp.fireSeverity),
            ("Diện tích thiệt hại", String(format: "%.4f ha", imp.affectedAreaHa)),
            ("Khối lượng thiệt hại", imp.damageVolume),
            ("Loại rừng bị ảnh hưởng", imp.damagedForestType),
            ("Tọa độ WGS-84", String(format: "%.6f, %.6f", imp.latitude, imp.longitude)),
            ("Tọa độ VN-2000", String(format: "X = %.2f | Y = %.2f", imp.vn2000X, imp.vn2000Y)),
            ("Địa bàn", "Lô \(imp.plot), Khoảnh \(imp.subCompartment), TK \(imp.compartment)"),
            ("Thiệt hại tài nguyên", imp.resourceDamage),
            ("Đề xuất khắc phục", imp.remediationProposal),
            ("Ghi chú", imp.notes)
        ])
        w.addSignatureRow(["NGƯỜI KIỂM TRA", "NGƯỜI LẬP PHIẾU"], officer: imp.officerName.isEmpty ? user.effectiveName() : imp.officerName)
        let name = "TacDong_TN_\(ReportNamingHelper.cleanOfficerName(user.effectiveName()))_\(ReportNamingHelper.formatDate(imp.timestampUtc)).docx"
        return try w.writeDocx(to: exportDirectory().appendingPathComponent(name))
    }

    // MARK: - 5. Báo cáo tổng hợp ngày (tất cả dữ liệu)
    static func exportComprehensiveDailyReport(
        dateKey: String,
        user: UserSession,
        waypoints: [WaypointEntity],
        tracks: [TrackLogEntity],
        patrols: [PatrolLogEntity],
        journals: [DailyJournalEntity],
        flora: [FloraFaunaLogEntity],
        impacts: [NaturalImpactLogEntity]
    ) throws -> URL {
        let w = DocxBuilder()
        w.addHeader(unit: user.effectiveUnit(), title: "BÁO CÁO TỔNG HỢP TUẦN TRA RỪNG", subtitle: "Ngày: \(dateKey) • Cán bộ: \(user.effectiveName())")
        let totalKm = tracks.reduce(0.0) { $0 + $1.totalDistanceMeters } / 1000.0
        w.addSectionTitle("I. TỔNG QUAN SỐ LIỆU")
        w.addKeyValueRows([
            ("Tổng điểm mốc / ảnh hiện trường", "\(waypoints.count) điểm"),
            ("Tổng tuyến tuần tra (Tracklog)", String(format: "%d tuyến (%.2f km)", tracks.count, totalKm)),
            ("Biên bản sự vụ vi phạm", "\(patrols.count) vụ"),
            ("Nhật ký hằng ngày", "\(journals.count) mục"),
            ("Ghi nhận Động - Thực vật", "\(flora.count) loài"),
            ("Ghi nhận Tác động thiên nhiên", "\(impacts.count) vụ")
        ])

        if !waypoints.isEmpty {
            w.addSectionTitle("II. DANH SÁCH ĐIỂM MỐC & ẢNH HIỆN TRƯỜNG")
            w.addKeyValueRows(waypoints.enumerated().map { idx, wp in
                ("\(idx + 1). \(wp.title)", String(format: "WGS84: %.5f, %.5f | VN2000: X=%.1f, Y=%.1f", wp.latitude, wp.longitude, wp.vn2000X, wp.vn2000Y))
            })
        }
        if !patrols.isEmpty {
            w.addSectionTitle("III. BIÊN BẢN SỰ VỤ VI PHẠM")
            w.addKeyValueRows(patrols.enumerated().map { idx, p in
                ("\(idx + 1). \(p.incidentType)", "Lô \(p.plot), TK \(p.compartment) • \(p.onSiteRecordings)")
            })
        }
        if !journals.isEmpty {
            w.addSectionTitle("IV. NHẬT KÝ TUẦN TRA")
            w.addKeyValueRows(journals.enumerated().map { idx, j in
                ("\(idx + 1). \(j.dateStr) (\(j.fireRiskLevel))", "\(j.content) — \(j.notes)")
            })
        }
        if !flora.isEmpty {
            w.addSectionTitle("V. ĐIỀU TRA ĐỘNG - THỰC VẬT")
            w.addKeyValueRows(flora.enumerated().map { idx, f in
                ("\(idx + 1). \(f.vietnameseName)", "\(f.scientificName) • Nhóm \(f.protectionGroup) • \(f.iucnStatus)")
            })
        }
        if !impacts.isEmpty {
            w.addSectionTitle("VI. TÁC ĐỘNG THIÊN NHIÊN / CHÁY RỪNG")
            w.addKeyValueRows(impacts.enumerated().map { idx, imp in
                ("\(idx + 1). \(imp.impactType)", String(format: "%.2f ha • %@", imp.affectedAreaHa, imp.resourceDamage))
            })
        }

        w.addSignatureRow(["PHỤ TRÁCH ĐƠN VỊ", "NGƯỜI TỔNG HỢP"], officer: user.effectiveName())
        let name = "BaoCao_TongHop_\(dateKey)_\(ReportNamingHelper.cleanOfficerName(user.effectiveName())).docx"
        return try w.writeDocx(to: exportDirectory().appendingPathComponent(name))
    }

    /// Tương thích lời gọi cũ
    static func exportPatrolReport(_ log: PatrolLogEntity) throws -> URL {
        try exportPatrolLogToDocx(log, user: UserSession(displayName: log.leaderName), province: log.province)
    }
}

// MARK: - Minimal OOXML DOCX Builder + ZIP STORE Writer
private final class DocxBuilder {
    private var bodyXml = ""

    private func esc(_ s: String) -> String {
        s.replacingOccurrences(of: "&", with: "&amp;")
         .replacingOccurrences(of: "<", with: "&lt;")
         .replacingOccurrences(of: ">", with: "&gt;")
         .replacingOccurrences(of: "\"", with: "&quot;")
    }

    func addHeader(unit: String, title: String, subtitle: String) {
        bodyXml += paragraph(unit.uppercased(), bold: true, sizeHalfPt: 22, color: "2E7D32", align: "center")
        bodyXml += paragraph("CỘNG HÒA XÃ HỘI CHỦ NGHĨA VIỆT NAM", bold: true, sizeHalfPt: 22, color: "111827", align: "center")
        bodyXml += paragraph("Độc lập - Tự do - Hạnh phúc", bold: true, sizeHalfPt: 20, color: "111827", align: "center")
        bodyXml += paragraph("", sizeHalfPt: 12)
        bodyXml += paragraph(title, bold: true, sizeHalfPt: 30, color: "1B5E20", align: "center")
        if !subtitle.isEmpty {
            bodyXml += paragraph(subtitle, italic: true, sizeHalfPt: 20, color: "4B5563", align: "center")
        }
        bodyXml += paragraph("", sizeHalfPt: 12)
    }

    func addSectionTitle(_ title: String) {
        bodyXml += paragraph(title, bold: true, sizeHalfPt: 24, color: "1B5E20", align: "left")
    }

    func addKeyValueRows(_ rows: [(String, String)]) {
        bodyXml += """
        <w:tbl>
          <w:tblPr>
            <w:tblW w:w="9600" w:type="dxa"/>
            <w:tblBorders>
              <w:top w:val="single" w:sz="4" w:color="CBD5E1"/>
              <w:left w:val="single" w:sz="4" w:color="CBD5E1"/>
              <w:bottom w:val="single" w:sz="4" w:color="CBD5E1"/>
              <w:right w:val="single" w:sz="4" w:color="CBD5E1"/>
              <w:insideH w:val="single" w:sz="4" w:color="CBD5E1"/>
              <w:insideV w:val="single" w:sz="4" w:color="CBD5E1"/>
            </w:tblBorders>
          </w:tblPr>
        """
        for (k, v) in rows {
            bodyXml += """
            <w:tr>
              <w:tc><w:tcPr><w:tcW w:w="3200" w:type="dxa"/><w:shd w:val="clear" w:fill="F1F8F2"/></w:tcPr>\(paragraph(k, bold: true, sizeHalfPt: 20, color: "1B5E20"))</w:tc>
              <w:tc><w:tcPr><w:tcW w:w="6400" w:type="dxa"/></w:tcPr>\(paragraph(v, sizeHalfPt: 20, color: "111827"))</w:tc>
            </w:tr>
            """
        }
        bodyXml += "</w:tbl>" + paragraph("", sizeHalfPt: 10)
    }

    func addSignatureRow(_ titles: [String], officer: String) {
        let colW = max(2400, 9600 / max(titles.count, 1))
        bodyXml += "<w:tbl><w:tblPr><w:tblW w:w=\"9600\" w:type=\"dxa\"/></w:tblPr><w:tr>"
        for (idx, t) in titles.enumerated() {
            let nameLine = idx == titles.count - 1 ? officer : ""
            bodyXml += """
            <w:tc><w:tcPr><w:tcW w:w="\(colW)" w:type="dxa"/></w:tcPr>
              \(paragraph(t, bold: true, sizeHalfPt: 20, align: "center"))
              \(paragraph("(Ký, ghi rõ họ tên)", italic: true, sizeHalfPt: 16, color: "6B7280", align: "center"))
              \(paragraph("", sizeHalfPt: 36))
              \(paragraph(nameLine, bold: true, sizeHalfPt: 20, align: "center"))
            </w:tc>
            """
        }
        bodyXml += "</w:tr></w:tbl>"
    }

    private func paragraph(_ text: String, bold: Bool = false, italic: Bool = false, sizeHalfPt: Int = 22, color: String = "111827", align: String = "left") -> String {
        let bTag = bold ? "<w:b/>" : ""
        let iTag = italic ? "<w:i/>" : ""
        return """
        <w:p>
          <w:pPr><w:jc w:val="\(align)"/></w:pPr>
          <w:r>
            <w:rPr><w:rFonts w:ascii="Times New Roman" w:hAnsi="Times New Roman"/>\(bTag)\(iTag)<w:color w:val="\(color)"/><w:sz w:val="\(sizeHalfPt)"/></w:rPr>
            <w:t xml:space="preserve">\(esc(text))</w:t>
          </w:r>
        </w:p>
        """
    }

    func writeDocx(to url: URL) throws -> URL {
        let contentTypes = """
        <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
        <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
          <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
          <Default Extension="xml" ContentType="application/xml"/>
          <Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
        </Types>
        """
        let rels = """
        <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
        <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
          <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
        </Relationships>
        """
        let docXml = """
        <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
        <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
          <w:body>
            \(bodyXml)
            <w:sectPr><w:pgSz w:w="11906" w:h="16838"/><w:pgMar w:top="850" w:right="850" w:bottom="850" w:left="850"/></w:sectPr>
          </w:body>
        </w:document>
        """

        let zipData = ZipStoreWriter.build([
            ("[Content_Types].xml", Data(contentTypes.utf8)),
            ("_rels/.rels", Data(rels.utf8)),
            ("word/document.xml", Data(docXml.utf8))
        ])
        try zipData.write(to: url)
        return url
    }
}

private enum ZipStoreWriter {
    static func build(_ entries: [(name: String, data: Data)]) -> Data {
        var output = Data()
        var centralDir = Data()

        for entry in entries {
            let nameData = Data(entry.name.utf8)
            let crc = crc32(entry.data)
            let size = UInt32(entry.data.count)
            let offset = UInt32(output.count)

            // Local file header (STORE method = 0)
            output.appendLE(UInt32(0x04034B50))
            output.appendLE(UInt16(20)) // version needed
            output.appendLE(UInt16(0))  // flags
            output.appendLE(UInt16(0))  // method: STORE
            output.appendLE(UInt16(0))  // mod time
            output.appendLE(UInt16(0))  // mod date
            output.appendLE(crc)
            output.appendLE(size)
            output.appendLE(size)
            output.appendLE(UInt16(nameData.count))
            output.appendLE(UInt16(0))  // extra len
            output.append(nameData)
            output.append(entry.data)

            // Central directory header
            centralDir.appendLE(UInt32(0x02014B50))
            centralDir.appendLE(UInt16(20))
            centralDir.appendLE(UInt16(20))
            centralDir.appendLE(UInt16(0))
            centralDir.appendLE(UInt16(0))
            centralDir.appendLE(UInt16(0))
            centralDir.appendLE(UInt16(0))
            centralDir.appendLE(crc)
            centralDir.appendLE(size)
            centralDir.appendLE(size)
            centralDir.appendLE(UInt16(nameData.count))
            centralDir.appendLE(UInt16(0))
            centralDir.appendLE(UInt16(0))
            centralDir.appendLE(UInt16(0))
            centralDir.appendLE(UInt16(0))
            centralDir.appendLE(UInt32(0))
            centralDir.appendLE(offset)
            centralDir.append(nameData)
        }

        let cdOffset = UInt32(output.count)
        let cdSize = UInt32(centralDir.count)
        output.append(centralDir)

        // End of central directory
        output.appendLE(UInt32(0x06054B50))
        output.appendLE(UInt16(0))
        output.appendLE(UInt16(0))
        output.appendLE(UInt16(entries.count))
        output.appendLE(UInt16(entries.count))
        output.appendLE(cdSize)
        output.appendLE(cdOffset)
        output.appendLE(UInt16(0))
        return output
    }

    private static func crc32(_ data: Data) -> UInt32 {
        var crc: UInt32 = 0xFFFFFFFF
        for byte in data {
            crc ^= UInt32(byte)
            for _ in 0..<8 {
                let mask = -(Int32(crc & 1))
                crc = (crc >> 1) ^ (0xEDB88320 & UInt32(bitPattern: mask))
            }
        }
        return ~crc
    }
}

private extension Data {
    mutating func appendLE<T: FixedWidthInteger>(_ value: T) {
        var le = value.littleEndian
        Swift.withUnsafeBytes(of: &le) { append(contentsOf: $0) }
    }
}
