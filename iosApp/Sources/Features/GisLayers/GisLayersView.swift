import SwiftUI
import UniformTypeIdentifiers

struct GisLayersView: View {
    @EnvironmentObject private var viewModel: MainViewModel
    @State private var showImporter = false

    var body: some View {
        NavigationStack {
            List {
                if viewModel.gisLayers.isEmpty {
                    VStack(spacing: 12) {
                        Image(systemName: "square.3.layers.3d")
                            .font(.largeTitle)
                            .foregroundColor(.secondary)
                        Text("Chưa có lớp GIS offline nào")
                            .font(.headline)
                        Text("Hỗ trợ nhập GeoJSON, KML, GPX, CSV, MBTiles (SHP/TAB/DXF/DGN sẽ được bổ sung theo SYNC_MANIFEST.md).")
                            .font(.caption)
                            .foregroundColor(.secondary)
                            .multilineTextAlignment(.center)
                    }
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 32)
                } else {
                    ForEach(viewModel.gisLayers) { layer in
                        VStack(alignment: .leading, spacing: 6) {
                            HStack {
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
                            }
                            HStack {
                                Text("Độ mờ: \(Int(layer.opacity * 100))%")
                                    .font(.caption2)
                                Slider(
                                    value: Binding(
                                        get: { Double(layer.opacity) },
                                        set: { viewModel.updateGisLayerOpacity(layer, opacity: Float($0)) }
                                    ),
                                    in: 0.1...1.0
                                )
                            }
                        }
                        .padding(.vertical, 4)
                        .swipeActions(edge: .trailing) {
                            Button(role: .destructive) {
                                viewModel.deleteGisLayer(layer)
                            } label: {
                                Label("Xóa", systemImage: "trash")
                            }
                        }
                    }
                }
            }
            .navigationTitle("Lớp GIS Offline")
            .toolbar {
                ToolbarItem(placement: .primaryAction) {
                    Button {
                        showImporter = true
                    } label: {
                        Label("Thêm lớp", systemImage: "plus")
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
