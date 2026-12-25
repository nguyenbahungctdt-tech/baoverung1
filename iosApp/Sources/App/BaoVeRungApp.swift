import SwiftUI
import FirebaseCore
import FirebaseDatabase

enum AppTab: String, CaseIterable {
    case map = "map"
    case gisLayers = "gis_layers"
    case data = "waypoints_data"
    case profile = "login"

    var label: String {
        switch self {
        case .map: return "BẢN ĐỒ"
        case .gisLayers: return "LỚP GIS"
        case .data: return "DỮ LIỆU"
        case .profile: return "HỒ SƠ"
        }
    }

    var systemIcon: String {
        switch self {
        case .map: return "map.fill"
        case .gisLayers: return "square.3.layers.3d.down.right"
        case .data: return "folder.badge.gearshape"
        case .profile: return "person.crop.circle.fill"
        }
    }
}

final class AppDelegate: NSObject, UIApplicationDelegate {
    func application(
        _ application: UIApplication,
        didFinishLaunchingWithOptions launchOptions: [UIApplication.LaunchOptionsKey: Any]? = nil
    ) -> Bool {
        if Bundle.main.path(forResource: "GoogleService-Info", ofType: "plist") != nil {
            FirebaseApp.configure()
            Database.database().isPersistenceEnabled = true
        } else {
            print("[BaoVeRung] Chưa có GoogleService-Info.plist — chạy ở chế độ ngoại tuyến.")
        }
        CoordinateSystemConverter.shared.initialize()
        GeoidHeightCorrector.shared.initialize()
        BackgroundSyncManager.register()
        return true
    }

    func applicationDidEnterBackground(_ application: UIApplication) {
        AppDatabase.shared.backupToDocuments()
    }
}

@main
struct BaoVeRungApp: App {
    @UIApplicationDelegateAdaptor(AppDelegate.self) var appDelegate
    @StateObject private var viewModel = MainViewModel()
    @Environment(\.colorScheme) private var colorScheme
    @State private var showSplash = true

    var body: some Scene {
        WindowGroup {
            Group {
                if showSplash {
                    VideoSplashView {
                        withAnimation(.easeOut(duration: 0.35)) {
                            showSplash = false
                        }
                    }
                } else {
                    RootTabView()
                        .environmentObject(viewModel)
                        .environment(\.appTheme, AppTheme(colorScheme: colorScheme))
                }
            }
            .onAppear {
                viewModel.trackingService.startUpdates()
            }
        }
    }
}

struct RootTabView: View {
    @EnvironmentObject private var viewModel: MainViewModel
    @State private var activeTab: AppTab = .map
    @State private var showCamera = false
    @State private var showPatrolForm = false
    @State private var showDailyJournal = false
    @State private var showFloraFauna = false
    @State private var showNaturalImpact = false
    @State private var showConverter = false
    @State private var showSettings = false
    @State private var showNtrip = false
    @State private var showCompass = false
    @State private var showMapExtract = false

    var body: some View {
        VStack(spacing: 0) {
            ZStack {
                // Giữ MapView sống trong hierarchy tương tự MainActivity.kt
                MapView(
                    onOpenCamera: { showCamera = true },
                    onOpenPatrolForm: { showPatrolForm = true },
                    onOpenDailyJournal: { showDailyJournal = true },
                    onOpenFloraFauna: { showFloraFauna = true },
                    onOpenNaturalImpact: { showNaturalImpact = true },
                    onOpenConverter: { showConverter = true },
                    onOpenCompass: { showCompass = true },
                    onOpenMapExtract: { showMapExtract = true },
                    onOpenGisTab: { activeTab = .gisLayers },
                    onOpenSettings: { showSettings = true }
                )
                .opacity(activeTab == .map ? 1 : 0)
                .zIndex(activeTab == .map ? 1 : 0)
                .allowsHitTesting(activeTab == .map)

                if activeTab == .gisLayers {
                    GisLayersView(onReturnToMap: { activeTab = .map })
                        .zIndex(2)
                } else if activeTab == .data {
                    WaypointsAndTracksView(
                        onOpenPatrolForm: { showPatrolForm = true },
                        onOpenDailyJournal: { showDailyJournal = true },
                        onOpenFloraFauna: { showFloraFauna = true },
                        onOpenNaturalImpact: { showNaturalImpact = true },
                        onReturnToMap: { activeTab = .map }
                    )
                    .zIndex(2)
                } else if activeTab == .profile {
                    LoginView(
                        onOpenSettings: { showSettings = true },
                        onOpenNtrip: { showNtrip = true },
                        onOpenConverter: { showConverter = true }
                    )
                    .zIndex(2)
                }
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity)

            if let banner = viewModel.statusBanner {
                HStack {
                    Text(banner)
                        .font(.caption)
                        .foregroundColor(.white)
                    Spacer()
                    Button {
                        viewModel.statusBanner = nil
                    } label: {
                        Image(systemName: "xmark")
                            .font(.caption2)
                            .foregroundColor(.white.opacity(0.8))
                    }
                }
                .padding(.horizontal, 12)
                .padding(.vertical, 6)
                .background(AppColors.forestGreenDark)
            }

            // Bottom Tab Bar matching MainActivity.kt (#0F172A, #34D399)
            HStack(spacing: 0) {
                ForEach(AppTab.allCases, id: \.self) { tab in
                    let isSelected = activeTab == tab
                    Button {
                        activeTab = tab
                    } label: {
                        VStack(spacing: 4) {
                            Group {
                                switch tab {
                                case .map:
                                    Image(systemName: "map.fill").font(.system(size: 20))
                                case .gisLayers:
                                    LayersDiamondIcon(color: isSelected ? AppColors.navBarSelected : AppColors.navBarUnselected, size: 20)
                                case .data:
                                    FolderSpecialIcon(color: isSelected ? AppColors.navBarSelected : AppColors.navBarUnselected, size: 20)
                                case .profile:
                                    Image(systemName: "person.crop.circle.fill").font(.system(size: 20))
                                }
                            }
                            .padding(.horizontal, 16)
                            .padding(.vertical, 4)
                            .background(
                                RoundedRectangle(cornerRadius: 12)
                                    .fill(isSelected ? AppColors.navBarIndicator : Color.clear)
                            )
                            Text(tab.label)
                                .font(AppTypography.navLabel)
                                .lineLimit(1)
                        }
                        .foregroundColor(isSelected ? AppColors.navBarSelected : AppColors.navBarUnselected)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 8)
                    }
                }
            }
            .background(AppColors.navBarBackground.ignoresSafeArea(edges: .bottom))
        }
        .fullScreenCover(isPresented: $showCamera) {
            CameraCaptureView()
                .environmentObject(viewModel)
        }
        .sheet(isPresented: $showPatrolForm) {
            NavigationStack { PatrolLogFormView() }
                .environmentObject(viewModel)
        }
        .sheet(isPresented: $showDailyJournal) {
            NavigationStack { DailyJournalFormView() }
                .environmentObject(viewModel)
        }
        .sheet(isPresented: $showFloraFauna) {
            NavigationStack { FloraFaunaFormView() }
                .environmentObject(viewModel)
        }
        .sheet(isPresented: $showNaturalImpact) {
            NavigationStack { NaturalImpactFormView() }
                .environmentObject(viewModel)
        }
        .sheet(isPresented: $showConverter) {
            NavigationStack { CoordinateConverterView() }
                .environmentObject(viewModel)
        }
        .sheet(isPresented: $showSettings) {
            NavigationStack { SettingsView() }
                .environmentObject(viewModel)
        }
        .sheet(isPresented: $showNtrip) {
            NavigationStack { NtripSettingsView() }
        }
        .sheet(isPresented: $showCompass) {
            NavigationStack { CompassSatelliteView() }
                .environmentObject(viewModel)
        }
        .sheet(isPresented: $showMapExtract) {
            NavigationStack { MapExtractSheet() }
                .environmentObject(viewModel)
        }
        .sheet(isPresented: $viewModel.showAddWaypointSheet) {
            NavigationStack { AddWaypointSheet() }
                .environmentObject(viewModel)
        }
        .sheet(isPresented: $viewModel.showPermissionDisclosure) {
            PermissionDisclosureSheet {
                viewModel.acceptPermissionDisclosure()
            }
            .interactiveDismissDisabled()
        }
        .sheet(isPresented: $viewModel.showKeyPromptSheet) {
            ActivationKeySheet(hint: viewModel.keyPromptHint)
                .environmentObject(viewModel)
        }
    }
}
