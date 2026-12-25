import SwiftUI

// MARK: - Bộ icon Vector SwiftUI dựng lại 1:1 theo ứng dụng Android Bảo Vệ Rừng trên Samsung SM_S711B

/// SatelliteAlt (ảnh 01_initial.png — góc trái trên "Vệ tinh:")
struct SatelliteAltIcon: View {
    var color: Color = Color(hex: "#81D4FA")
    var size: CGFloat = 17

    var body: some View {
        Canvas { ctx, s in
            let w = s.width, h = s.height
            ctx.translateBy(x: w / 2, y: h / 2)
            ctx.rotate(by: .degrees(-45))
            // Solar panels
            let leftPanel = CGRect(x: -w * 0.48, y: -h * 0.14, width: w * 0.30, height: h * 0.28)
            let rightPanel = CGRect(x: w * 0.18, y: -h * 0.14, width: w * 0.30, height: h * 0.28)
            ctx.fill(Path(roundedRect: leftPanel, cornerRadius: 1.5), with: .color(color))
            ctx.fill(Path(roundedRect: rightPanel, cornerRadius: 1.5), with: .color(color))
            // Core body
            let bodyRect = CGRect(x: -w * 0.14, y: -h * 0.20, width: w * 0.28, height: h * 0.40)
            ctx.fill(Path(roundedRect: bodyRect, cornerRadius: 2), with: .color(color))
            // Panel grid lines
            var line1 = Path()
            line1.move(to: CGPoint(x: leftPanel.midX, y: leftPanel.minY))
            line1.addLine(to: CGPoint(x: leftPanel.midX, y: leftPanel.maxY))
            line1.move(to: CGPoint(x: rightPanel.midX, y: rightPanel.minY))
            line1.addLine(to: CGPoint(x: rightPanel.midX, y: rightPanel.maxY))
            ctx.stroke(line1, with: .color(Color.black.opacity(0.45)), lineWidth: 1)
            // Signal waves below
            var wave1 = Path()
            wave1.addArc(center: CGPoint(x: 0, y: h * 0.22), radius: w * 0.14, startAngle: .degrees(30), endAngle: .degrees(150), clockwise: false)
            var wave2 = Path()
            wave2.addArc(center: CGPoint(x: 0, y: h * 0.22), radius: w * 0.26, startAngle: .degrees(30), endAngle: .degrees(150), clockwise: false)
            ctx.stroke(wave1, with: .color(color), lineWidth: 1.4)
            ctx.stroke(wave2, with: .color(color.opacity(0.8)), lineWidth: 1.2)
        }
        .frame(width: size, height: size)
    }
}

/// FolderSpecial (ảnh 01_initial.png — tab đáy "DỮ LIỆU": thư mục có ngôi sao bên trong)
struct FolderSpecialIcon: View {
    var color: Color = Color(hex: "#94A3B8")
    var size: CGFloat = 22

    var body: some View {
        ZStack {
            Image(systemName: "folder.fill")
                .font(.system(size: size))
                .foregroundColor(color)
            Image(systemName: "star.fill")
                .font(.system(size: size * 0.42, weight: .bold))
                .foregroundColor(AppColors.navBarBackground)
                .offset(y: size * 0.08)
        }
        .frame(width: size + 2, height: size)
    }
}

/// LayersDiamond (ảnh 01_initial.png — tab đáy "LỚP GIS" & nút xanh góc phải trên)
struct LayersDiamondIcon: View {
    var color: Color = Color(hex: "#4ADE80")
    var size: CGFloat = 20

    var body: some View {
        Canvas { ctx, s in
            let w = s.width, h = s.height
            var top = Path()
            top.move(to: CGPoint(x: w * 0.5, y: h * 0.10))
            top.addLine(to: CGPoint(x: w * 0.90, y: h * 0.36))
            top.addLine(to: CGPoint(x: w * 0.5, y: h * 0.62))
            top.addLine(to: CGPoint(x: w * 0.10, y: h * 0.36))
            top.closeSubpath()
            ctx.fill(top, with: .color(color))

            var mid = Path()
            mid.move(to: CGPoint(x: w * 0.12, y: h * 0.54))
            mid.addLine(to: CGPoint(x: w * 0.5, y: h * 0.78))
            mid.addLine(to: CGPoint(x: w * 0.88, y: h * 0.54))
            ctx.stroke(mid, with: .color(color), style: StrokeStyle(lineWidth: 2, lineCap: .round, lineJoin: .round))

            var bot = Path()
            bot.move(to: CGPoint(x: w * 0.12, y: h * 0.70))
            bot.addLine(to: CGPoint(x: w * 0.5, y: h * 0.93))
            bot.addLine(to: CGPoint(x: w * 0.88, y: h * 0.70))
            ctx.stroke(bot, with: .color(color.opacity(0.9)), style: StrokeStyle(lineWidth: 2, lineCap: .round, lineJoin: .round))
        }
        .frame(width: size, height: size)
    }
}

/// MapPinBadge (ảnh 01_initial.png — nút vàng góc phải trên: bản đồ gấp + ghim vị trí)
struct MapPinBadgeIcon: View {
    var color: Color = Color(hex: "#FACC15")
    var size: CGFloat = 19

    var body: some View {
        ZStack(alignment: .top) {
            Image(systemName: "map")
                .font(.system(size: size, weight: .semibold))
                .foregroundColor(color)
            Image(systemName: "mappin.circle.fill")
                .font(.system(size: size * 0.55))
                .foregroundColor(color)
                .background(Circle().fill(Color(hex: "#0F172A")).frame(width: size * 0.5, height: size * 0.5))
                .offset(y: -2)
        }
        .frame(width: size + 2, height: size + 2)
    }
}

/// SyncCircle (ảnh 01_initial.png — nút xanh dương thứ 3 góc phải trên)
struct SyncCircleIcon: View {
    var color: Color = Color(hex: "#38BDF8")
    var size: CGFloat = 19

    var body: some View {
        Image(systemName: "arrow.triangle.2.circlepath.circle")
            .font(.system(size: size, weight: .semibold))
            .foregroundColor(color)
    }
}

/// Cube3D (ảnh 01_initial.png — cột phải nút xanh lá có hình lập phương + nhãn "3D")
struct Cube3DIcon: View {
    var color: Color = Color(hex: "#4ADE80")
    var size: CGFloat = 24

    var body: some View {
        VStack(spacing: -1) {
            Image(systemName: "cube.fill")
                .font(.system(size: size * 0.52, weight: .bold))
                .foregroundColor(color)
            Text("3D")
                .font(.system(size: size * 0.34, weight: .black))
                .foregroundColor(.white)
        }
    }
}

/// RadarRings (ảnh 01_initial.png — cột phải 3 vòng tròn đồng tâm nét đậm)
struct RadarRingsIcon: View {
    var color: Color = Color(hex: "#38BDF8")
    var size: CGFloat = 20

    var body: some View {
        ZStack {
            Circle().stroke(color, lineWidth: 1.5).frame(width: size, height: size)
            Circle().stroke(color, lineWidth: 1.5).frame(width: size * 0.62, height: size * 0.62)
            Circle().stroke(color, lineWidth: 1.5).frame(width: size * 0.26, height: size * 0.26)
        }
        .frame(width: size, height: size)
    }
}

/// DualNeedleCompass (ảnh 01_initial.png — cột phải kim Đỏ Bắc / Trắng Nam)
struct DualNeedleCompassIcon: View {
    var size: CGFloat = 20

    var body: some View {
        Canvas { ctx, s in
            let cx = s.width / 2, cy = s.height / 2
            ctx.translateBy(x: cx, y: cy)
            ctx.rotate(by: .degrees(30))
            var north = Path()
            north.move(to: CGPoint(x: 0, y: -s.height * 0.44))
            north.addLine(to: CGPoint(x: s.width * 0.16, y: 0))
            north.addLine(to: CGPoint(x: -s.width * 0.16, y: 0))
            north.closeSubpath()
            ctx.fill(north, with: .color(Color(hex: "#EF4444")))

            var south = Path()
            south.move(to: CGPoint(x: 0, y: s.height * 0.44))
            south.addLine(to: CGPoint(x: s.width * 0.16, y: 0))
            south.addLine(to: CGPoint(x: -s.width * 0.16, y: 0))
            south.closeSubpath()
            ctx.fill(south, with: .color(.white))

            ctx.fill(Path(ellipseIn: CGRect(x: -2, y: -2, width: 4, height: 4)), with: .color(Color(hex: "#0F172A")))
        }
        .frame(width: size, height: size)
    }
}

/// NorthArrowB (ảnh 01_initial.png — cột phải vòng đỏ có mũi tên lên + chữ "B")
struct NorthArrowBIcon: View {
    var color: Color = Color(hex: "#F87171")
    var size: CGFloat = 22

    var body: some View {
        ZStack {
            Path { p in
                p.move(to: CGPoint(x: size * 0.5, y: size * 0.12))
                p.addLine(to: CGPoint(x: size * 0.80, y: size * 0.78))
                p.addLine(to: CGPoint(x: size * 0.5, y: size * 0.62))
                p.addLine(to: CGPoint(x: size * 0.20, y: size * 0.78))
                p.closeSubpath()
            }
            .stroke(color, lineWidth: 1.8)
            Text("B")
                .font(.system(size: size * 0.36, weight: .black))
                .foregroundColor(.white)
                .offset(y: size * 0.18)
        }
        .frame(width: size, height: size)
    }
}

/// GpsCrosshair (ảnh 01_initial.png & 02_gis_layers.png — chuẩn GpsFixed / MyLocation)
struct GpsCrosshairIcon: View {
    var color: Color = Color(hex: "#38BDF8")
    var size: CGFloat = 20

    var body: some View {
        ZStack {
            Circle().stroke(color, lineWidth: 1.8).frame(width: size * 0.62, height: size * 0.62)
            Circle().fill(color).frame(width: size * 0.22, height: size * 0.22)
            Rectangle().fill(color).frame(width: 1.8, height: size * 0.22).offset(y: -size * 0.40)
            Rectangle().fill(color).frame(width: 1.8, height: size * 0.22).offset(y: size * 0.40)
            Rectangle().fill(color).frame(width: size * 0.22, height: 1.8).offset(x: -size * 0.40)
            Rectangle().fill(color).frame(width: size * 0.22, height: 1.8).offset(x: size * 0.40)
        }
        .frame(width: size, height: size)
    }
}

/// ClipboardNK (ảnh 01_initial.png — nút tròn xanh dương lớn góc phải dưới có bảng + bút + chữ "NK")
struct ClipboardNKIcon: View {
    var color: Color = Color(hex: "#38BDF8")
    var size: CGFloat = 30

    var body: some View {
        VStack(spacing: 1) {
            ZStack(alignment: .bottomTrailing) {
                Canvas { ctx, s in
                    let w = s.width, h = s.height
                    let board = CGRect(x: w * 0.14, y: h * 0.20, width: w * 0.68, height: h * 0.74)
                    ctx.fill(Path(roundedRect: board, cornerRadius: 2.5), with: .color(color))
                    let clip = CGRect(x: w * 0.31, y: h * 0.08, width: w * 0.34, height: h * 0.19)
                    ctx.fill(Path(roundedRect: clip, cornerRadius: 2), with: .color(.white))
                    let lineColor = Color(hex: "#0F172A").opacity(0.75)
                    for i in 0..<3 {
                        let y = h * (0.40 + Double(i) * 0.16)
                        let lw = i == 2 ? w * 0.28 : w * 0.42
                        let rect = CGRect(x: w * 0.27, y: y, width: lw, height: 1.6)
                        ctx.fill(Path(roundedRect: rect, cornerRadius: 0.8), with: .color(lineColor))
                    }
                }
                .frame(width: size * 0.76, height: size * 0.76)

                Image(systemName: "pencil")
                    .font(.system(size: size * 0.36, weight: .black))
                    .foregroundColor(Color(hex: "#FACC15"))
                    .offset(x: 4, y: 1)
            }
            Text("NK")
                .font(.system(size: size * 0.30, weight: .black))
                .foregroundColor(.white)
        }
    }
}

/// PolygonNode (ảnh 17_plus.png — menu "+" mở rộng: đa giác viền xanh lá có các nút đỉnh)
struct PolygonNodeIcon: View {
    var color: Color = Color(hex: "#4ADE80")
    var size: CGFloat = 20

    var body: some View {
        Canvas { ctx, s in
            let pts = [
                CGPoint(x: s.width * 0.50, y: s.height * 0.14),
                CGPoint(x: s.width * 0.86, y: s.height * 0.40),
                CGPoint(x: s.width * 0.74, y: s.height * 0.84),
                CGPoint(x: s.width * 0.26, y: s.height * 0.84),
                CGPoint(x: s.width * 0.14, y: s.height * 0.40)
            ]
            var poly = Path()
            poly.move(to: pts[0])
            for pt in pts.dropFirst() { poly.addLine(to: pt) }
            poly.closeSubpath()
            ctx.stroke(poly, with: .color(color), lineWidth: 1.8)
            for pt in pts {
                ctx.fill(Path(ellipseIn: CGRect(x: pt.x - 2.3, y: pt.y - 2.3, width: 4.6, height: 4.6)), with: .color(Color(hex: "#FACC15")))
            }
        }
        .frame(width: size, height: size)
    }
}

/// FitAllCorners (ảnh 02_gis_layers.png — 4 mũi tên hướng ra 4 góc)
struct FitAllCornersIcon: View {
    var color: Color = AppColors.forestGreenMain
    var size: CGFloat = 18

    var body: some View {
        Image(systemName: "arrow.up.backward.and.arrow.down.forward")
            .font(.system(size: size, weight: .bold))
            .foregroundColor(color)
    }
}

/// DeleteSweep (ảnh 02_gis_layers.png & 10_data_tab.png — thùng rác kèm 3 vạch ngang bên phải)
struct DeleteSweepIcon: View {
    var color: Color = Color(hex: "#B91C1C")
    var size: CGFloat = 17

    var body: some View {
        HStack(spacing: 1) {
            Image(systemName: "trash.fill")
                .font(.system(size: size * 0.9))
            VStack(alignment: .leading, spacing: 2) {
                Capsule().frame(width: size * 0.45, height: 1.6)
                Capsule().frame(width: size * 0.36, height: 1.6)
                Capsule().frame(width: size * 0.24, height: 1.6)
            }
        }
        .foregroundColor(color)
    }
}
