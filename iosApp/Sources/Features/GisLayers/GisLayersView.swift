import SwiftUI
import UniformTypeIdentifiers

/// Danh mục lớp GIS khớp 1:1 enum GisImportType trong GisLayersScreen.kt
enum GisImportCategory: String, CaseIterable {
    case all = "Tất cả"
    case mbtiles = "MBTiles"
    case geojson = "GeoJSON"
    case kml = "KML/KMZ"
    case gpx = "GPX"
    case cad = "DXF/DWG"
    case dgn = "DGN"
    case shp = "SHP"
    case mapinfo = "TAB/MIF"
    case csv = "CSV"
}

struct GisLayersView: View {
    @EnvironmentObject private var viewModel: MainViewModel
    var onReturnToMap: (() -> Void)? = nil
    @State private var showImporter = false
    @State private var selectedCategory: GisImportCategory = .all

    private var filteredLayers: [GisLayerEntity] {
        viewModel.gisLayers.filter { layer in
            let ft = layer.fileType.uppercased()
            switch selectedCategory {
            case .all: return true
            case .mbtiles: return ft == "MBTILES"
            case .geojson: return ft == "GEOJSON" || ft == "JSON"
            case .kml: return ft == "KML" || ft == "KMZ"
            case .gpx: return ft == "GPX"
            case .cad: return ft == "DXF" || ft == "DWG"
            case .dgn: return ft == "DGN"
            case .shp: return ft == "SHP"
            case .mapinfo: return ft == "TAB" || ft == "MIF"
            case .csv: return ft == "CSV"
            }
        }
    }

    var body: some View {
        NavigationStack {
            VStack(spacing: 0) {
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 8) {
                        ForEach(GisImportCategory.allCases, id: \.self) { cat in
                            let selected = selectedCategory == cat
                            Button { selectedCategory = cat } label: {
                                Text(cat.rawValue)
                                    .font(.system(size: 11.5, weight: .bold))
                                    .padding(.horizontal, 12)
                                    .padding(.vertical, 6)
                                    .background(selected ? AppColors.forestGreenMain : Color(.secondarySystemGroupedBackground))
                                    .foregroundColor(selected ? .white : .primary)
                                    .cornerRadius(16)
                            }
                        }
                    }
                    .padding(.horizontal, 12)
                    .padding(.vertical, 8)
                }

                if filteredLayers.isEmpty {
                    EmptyDataTabGuide(
                        icon: "square.3.layers.3d.down.right",
                        title: "CHƯA CÓ LỚP BẢN ĐỒ GIS OFFLINE",
                        guideText: "Nhấn nút '+' góc phải trên để nạp tệp GeoJSON, KML, GPX, CSV, MBTiles vào ứng dụng.",
                        actionLabel: onReturnToMap == nil ? nil : "VỀ MÀN HÌNH BẢN ĐỒ",
                        onAction: onReturnToMap
                    )
                    Spacer()
                } else {
                    List {
                        ForEach(filteredLayers) { layer in
                            VStack(alignment: .leading, spacing: 6) {
                                HStack(spacing: 10) {
                                    ZStack {
                                        Circle()
                                            .fill(Color(hex: "#2E7D32").opacity(0.15))
                                            .frame(width: 34, height: 34)
                                        Image(systemName: "square.3.layers.3d")
                                            .foregroundColor(Color(hex: "#2E7D32"))
                                            .font(.system(size: 15))
                                    }
                                    VStack(alignment: .leading) {
                                        Text(layer.name).font(.headline)
                                        Text("\(layer.fileType) • \(layer.coordinateSystem) (KTT \(String(format: "%.2f°", layer.centralMeridian)))")
                                            .font(.caption)
                                            .foregroundColor(.secondary)
                                    }
                                    Spacer()
                                    Toggle("", isOn: Binding(
                                        get: { layer.isVisible },
                                        set: { _ in viewModel.toggleGisLayerVisibility(layer) }
                                    ))
                                    .labelsHidden()
                                    .tint(AppColors.forestGreenMain)
                                }
                                HStack {
                                    Text("Độ mờ: \(Int(layer.opacity * 100))%").font(.caption2).foregroundColor(.secondary)
                                    Slider(
                                        value: Binding(
                                            get: { Double(layer.opacity) },
                                            set: { viewModel.updateGisLayerOpacity(layer, opacity: Float($0)) }
                                        ),
                                        in: 0.1...1.0
                                    )
                                    .tint(AppColors.forestGreenMain)
                                }
                            }
                            .padding(.vertical, 4)
                            .swipeActions(edge: .trailing) {
                                Button(role: .destructive) { viewModel.deleteGisLayer(layer) } label: {
                                    Label("Xóa", systemImage: "trash")
                                }
                            }
                        }
                    }
                }
            }
            .navigationTitle("Lớp GIS Offline")
            .toolbar {
                ToolbarItem(placement: .primaryAction) {
                    Button { showImporter = true } label: {
                        Image(systemName: "plus.circle.fill").foregroundColor(AppColors.forestGreenMain)
                    }
                }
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
        }
    }
}
