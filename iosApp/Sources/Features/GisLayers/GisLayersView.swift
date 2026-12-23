import SwiftUI
import UniformTypeIdentifiers

enum GisImportCategory: String, CaseIterable {
    case all = "Tất cả"
    case mbtiles = "MBTiles"
    case geojson = "GeoJSON/Esri/Topo"
    case kml = "KML/KMZ Vector"
    case gpx = "GPX"
    case cad = "DXF/DWG"
    case dgn = "DGN"
    case shp = "SHP"
    case mapinfo = "TAB/MIF"
    case csv = "CSV"
}

/// Dựng lại 1:1 theo ảnh chụp thực tế từ Samsung SM_S711B (02_gis_layers.png)
struct GisLayersView: View {
    @EnvironmentObject private var viewModel: MainViewModel
    var onReturnToMap: (() -> Void)? = nil
    @State private var showImporter = false
    @State private var selectedCategory: GisImportCategory = .all
    @State private var searchQuery = ""
    @State private var showSearch = false
    @State private var confirmDeleteAll = false

    private var filteredLayers: [GisLayerEntity] {
        viewModel.gisLayers.filter { layer in
            let ft = layer.fileType.uppercased()
            let matchCat: Bool
            switch selectedCategory {
            case .all: matchCat = true
            case .mbtiles: matchCat = ft == "MBTILES"
            case .geojson: matchCat = ft == "GEOJSON" || ft == "JSON"
            case .kml: matchCat = ft == "KML" || ft == "KMZ"
            case .gpx: matchCat = ft == "GPX"
            case .cad: matchCat = ft == "DXF" || ft == "DWG"
            case .dgn: matchCat = ft == "DGN"
            case .shp: matchCat = ft == "SHP"
            case .mapinfo: matchCat = ft == "TAB" || ft == "MIF"
            case .csv: matchCat = ft == "CSV"
            }
            let q = searchQuery.trimmingCharacters(in: .whitespaces)
            return matchCat && (q.isEmpty || layer.name.localizedCaseInsensitiveContains(q))
        }
    }

    var body: some View {
        ZStack(alignment: .bottomTrailing) {
            VStack(spacing: 0) {
                // Dark #0F172A Top Header matching 02_gis_layers.png
                VStack(spacing: 10) {
                    HStack(spacing: 10) {
                        Button { onReturnToMap?() } label: {
                            Image(systemName: "arrow.left")
                                .font(.system(size: 18, weight: .bold))
                                .foregroundColor(.white)
                        }
                        VStack(alignment: .leading, spacing: 2) {
                            Text("QUẢN LÝ LỚP BẢN ĐỒ (GIS)")
                                .font(.system(size: 15.5, weight: .black))
                                .foregroundColor(.white)
                            Text("\(viewModel.gisLayers.count) lớp đã nạp • Chạm để bật/tắt hoặc chỉnh kiểu")
                                .font(.system(size: 11))
                                .foregroundColor(Color(hex: "#94A3B8"))
                        }
                        Spacer()
                        Button { showImporter = true } label: {
                            Image(systemName: "plus.circle.fill")
                                .font(.system(size: 22))
                                .foregroundColor(Color(hex: "#4ADE80"))
                        }
                        Button { showSearch.toggle() } label: {
                            Image(systemName: "magnifyingglass")
                                .font(.system(size: 18, weight: .semibold))
                                .foregroundColor(.white)
                        }
                        Button { viewModel.refreshAllData() } label: {
                            Image(systemName: "arrow.clockwise")
                                .font(.system(size: 18, weight: .semibold))
                                .foregroundColor(Color(hex: "#38BDF8"))
                        }
                    }
                    .padding(.horizontal, 14)

                    if showSearch {
                        TextField("Tìm tên lớp GIS...", text: $searchQuery)
                            .textFieldStyle(.roundedBorder)
                            .padding(.horizontal, 14)
                    }

                    // Filter pill strip
                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: 8) {
                            ForEach(GisImportCategory.allCases, id: \.self) { cat in
                                let selected = selectedCategory == cat
                                let count = cat == .all ? viewModel.gisLayers.count : 0
                                Button { selectedCategory = cat } label: {
                                    Text(cat == .all ? "\(cat.rawValue) (\(count))" : cat.rawValue)
                                        .font(.system(size: 11.5, weight: .bold))
                                        .padding(.horizontal, 13)
                                        .padding(.vertical, 8)
                                        .background(selected ? Color(hex: "#52B788") : Color(hex: "#1E293B"))
                                        .foregroundColor(selected ? Color(hex: "#0F172A") : Color(hex: "#CBD5E1"))
                                        .cornerRadius(12)
                                }
                            }
                        }
                        .padding(.horizontal, 14)
                    }
                }
                .padding(.top, 10)
                .padding(.bottom, 12)
                .background(Color(hex: "#0F172A").ignoresSafeArea(edges: .top))

                // Cream #FCFDF6 Body matching 02_gis_layers.png
                VStack(spacing: 0) {
                    HStack {
                        Text("DANH SÁCH LỚP ĐANG MỞ (\(filteredLayers.count))")
                            .font(.system(size: 12.5, weight: .heavy))
                            .foregroundColor(AppColors.forestGreenMain)
                        Spacer()
                        HStack(spacing: 14) {
                            Image(systemName: "icloud.and.arrow.down.fill").foregroundColor(Color(hex: "#2D9C6F"))
                            Image(systemName: "arrow.up.left.and.arrow.down.right").foregroundColor(AppColors.forestGreenMain)
                            Button {
                                confirmDeleteAll = true
                            } label: {
                                Image(systemName: "trash.fill").foregroundColor(Color(hex: "#B91C1C"))
                            }
                        }
                        .font(.system(size: 16))
                    }
                    .padding(.horizontal, 14)
                    .padding(.vertical, 10)

                    if filteredLayers.isEmpty {
                        EmptyDataTabGuide(
                            icon: "square.3.layers.3d.down.right",
                            title: "CHƯA CÓ LỚP BẢN ĐỒ GIS OFFLINE",
                            guideText: "Nhấn nút '+ Thêm tệp GIS' bên dưới để nạp tệp GeoJSON, KML, GPX, CSV, MBTiles.",
                            actionLabel: onReturnToMap == nil ? nil : "VỀ MÀN HÌNH BẢN ĐỒ",
                            onAction: onReturnToMap
                        )
                        Spacer()
                    } else {
                        ScrollView {
                            LazyVStack(spacing: 10) {
                                ForEach(filteredLayers) { layer in
                                    layerCard(layer)
                                }
                            }
                            .padding(.horizontal, 12)
                            .padding(.bottom, 84)
                        }
                    }
                }
                .background(AppColors.surfaceLight)
            }

            // Bottom-right green pill FAB matching "+ Thêm tệp GIS" (02_gis_layers.png)
            Button { showImporter = true } label: {
                HStack(spacing: 6) {
                    Image(systemName: "plus").font(.system(size: 16, weight: .bold))
                    Text("Thêm tệp GIS").font(.system(size: 14, weight: .bold))
                }
                .foregroundColor(.white)
                .padding(.horizontal, 18)
                .padding(.vertical, 13)
                .background(Color(hex: "#52B788"))
                .cornerRadius(16)
                .shadow(color: .black.opacity(0.22), radius: 6, y: 3)
            }
            .padding(.trailing, 16)
            .padding(.bottom, 16)
        }
        .fileImporter(
            isPresented: $showImporter,
            allowedContentTypes: [.json, .xml, .commaSeparatedText, .data],
            allowsMultipleSelection: false
        ) { result in
            if case .success(let urls) = result, let first = urls.first {
                viewModel.importGisLayer(url: first)
            }
        }
        .alert("Xóa toàn bộ lớp GIS?", isPresented: $confirmDeleteAll) {
            Button("Xóa tất cả", role: .destructive) {
                for l in viewModel.gisLayers { viewModel.deleteGisLayer(l) }
            }
            Button("Hủy", role: .cancel) {}
        } message: {
            Text("Tất cả \(viewModel.gisLayers.count) lớp GIS đã nạp sẽ bị gỡ khỏi danh sách.")
        }
    }

    private func formatBadgeColors(_ type: String) -> (bg: Color, fg: Color) {
        switch type.uppercased() {
        case "TAB", "MIF": return (Color(hex: "#FFECE1"), Color(hex: "#B45309"))
        case "MBTILES": return (Color(hex: "#EFE5FF"), Color(hex: "#6D28D9"))
        case "GEOJSON", "JSON": return (Color(hex: "#DCFCE7"), Color(hex: "#15803D"))
        case "KML", "KMZ": return (Color(hex: "#DBEAFE"), Color(hex: "#1D4ED8"))
        case "GPX": return (Color(hex: "#FEF3C7"), Color(hex: "#B45309"))
        default: return (Color(hex: "#E2E8F0"), Color(hex: "#334155"))
        }
    }

    private func layerCard(_ layer: GisLayerEntity) -> some View {
        let badge = formatBadgeColors(layer.fileType)
        return HStack(spacing: 10) {
            Button { viewModel.toggleGisLayerVisibility(layer) } label: {
                Image(systemName: layer.isVisible ? "eye.fill" : "eye.slash.fill")
                    .font(.system(size: 16))
                    .foregroundColor(layer.isVisible ? AppColors.forestGreenMain : Color.gray)
                    .frame(width: 26)
            }

            Text(layer.fileType.uppercased())
                .font(.system(size: 10, weight: .heavy))
                .foregroundColor(badge.fg)
                .padding(.horizontal, 8)
                .padding(.vertical, 6)
                .background(badge.bg)
                .cornerRadius(8)

            VStack(alignment: .leading, spacing: 2) {
                Text(layer.name)
                    .font(.system(size: 14, weight: .bold))
                    .foregroundColor(layer.isVisible ? .primary : .secondary)
                    .lineLimit(1)
                Text("\(layer.coordinateSystem) • Nhãn: Tắt")
                    .font(.system(size: 11))
                    .foregroundColor(.secondary)
                    .lineLimit(1)
            }
            Spacer()
            Image(systemName: "list.bullet").font(.system(size: 15)).foregroundColor(.primary.opacity(0.75))
            Image(systemName: "scope").font(.system(size: 17)).foregroundColor(AppColors.forestGreenMain)
        }
        .padding(.horizontal, 12)
        .padding(.vertical, 12)
        .background(layer.isVisible ? Color.white : Color(hex: "#E2E4E0"))
        .overlay(
            RoundedRectangle(cornerRadius: 12)
                .stroke(layer.isVisible ? Color.gray.opacity(0.18) : Color.clear, lineWidth: 1)
        )
        .cornerRadius(12)
        .shadow(color: .black.opacity(layer.isVisible ? 0.05 : 0), radius: 3, y: 1)
        .contextMenu {
            Button(role: .destructive) { viewModel.deleteGisLayer(layer) } label: {
                Label("Xóa lớp GIS", systemImage: "trash")
            }
        }
    }
}
