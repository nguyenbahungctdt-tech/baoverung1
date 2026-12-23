# SYNC_MANIFEST — Bảng Ánh Xạ Đồng Bộ 1:1 Android ↔ iOS

> **Single Source of Truth**: Toàn bộ mã nguồn Android trong `app/` (READ-ONLY).
> File này được đọc tự động bởi `scripts/check_android_diff.py`.

BASE_ANDROID_COMMIT: c2296c7346f07eadb90ddf8470a57de7bdaffb7c

## Lưu ý kiến trúc chung
- Thư mục vật lý Android: `app/src/main/java/com/example/...` (package Kotlin thực tế: `com.baoverung.app.*`).
- Bản đồ iOS: **MapLibre Native iOS** (`MapLibre` SPM) cho 2D/MBTiles + **WKWebView** tái sử dụng `terrain_3d.html` (`maplibre-gl.js/css`) cho địa hình 3D.
- Cơ sở dữ liệu iOS: **GRDB.swift** (SQLite3, giữ nguyên 10 bảng giống Room v25 `baoverung_survey_gis.db`).
- Firebase iOS: `firebase-ios-sdk` qua SPM (`FirebaseCore`, `FirebaseDatabase`, `FirebaseStorage`, `FirebaseAuth`). Bọc guard kiểm tra `GoogleService-Info.plist` khi CI build không ký.
- Đóng gói Xcode: Sinh `.xcodeproj` động bằng **XcodeGen** từ `iosApp/project.yml` trên runner `macos-latest`.

## Bảng ánh xạ 1:1

| File Android | File iOS tương ứng | Trạng thái | Ghi chú khác biệt nền tảng |
| :--- | :--- | :--- | :--- |
| app/src/main/AndroidManifest.xml | iosApp/Info.plist | DONE | Chuyển quyền sang `NSLocation*`, `NSCamera`, `NSPhotoLibrary*`, `NSMotion`, `UIBackgroundModes: [location]` |
| app/src/main/java/com/example/MainActivity.kt | iosApp/Sources/App/BaoVeRungApp.swift | DONE | Thay Compose `NavHost` bằng SwiftUI `RootTabView` & `AppRouter` (giữ MapView sống trong `ZStack`) |
| app/src/main/java/com/example/ui/theme/Color.kt | iosApp/Sources/Theme/AppColors.swift | DONE | Bảng màu Forestry giữ nguyên mã hex |
| app/src/main/java/com/example/ui/theme/Theme.kt | iosApp/Sources/Theme/AppTheme.swift | DONE | SwiftUI ColorScheme light/dark, không dùng dynamic color |
| app/src/main/java/com/example/ui/theme/Type.kt | iosApp/Sources/Theme/AppTypography.swift | DONE | Hệ thống font SF Pro tương ứng tỷ lệ sp |
| app/src/main/java/com/example/ui/splash/VideoSplashScreen.kt | iosApp/Sources/Features/Splash/VideoSplashView.swift | DONE | `AVPlayer` phát `bvr_intro.mp4` |
| app/src/main/java/com/example/data/model/GpsModels.kt | iosApp/Sources/Models/GpsModels.swift | DONE | `Codable` structs cho JSON `pointsJson` tương thích 100% Android |
| app/src/main/java/com/example/data/model/UserSession.kt | iosApp/Sources/Models/UserSession.swift | DONE | Giữ nguyên logic `isActivated()`, `isProfileFilled()`, `isComplete()` |
| app/src/main/java/com/example/data/local/entity/Entities.kt | iosApp/Sources/Database/Entities.swift | DONE | `GRDB` `Codable, FetchableRecord, PersistableRecord` cho 9 bảng chính |
| app/src/main/java/com/example/data/local/entity/GisFeatureEntity.kt | iosApp/Sources/Database/GisFeatureEntity.swift | DONE | Index `idx_spatial_search` trên `(layerId, minLat, maxLat, minLon, maxLon)` |
| app/src/main/java/com/example/data/local/dao/Daos.kt | iosApp/Sources/Database/Daos.swift | DONE | Truy vấn SQLite qua `GRDB` `DatabaseQueue` |
| app/src/main/java/com/example/data/local/dao/GisFeatureDao.kt | iosApp/Sources/Database/GisFeatureDao.swift | DONE | Spatial bounding box query theo viewport |
| app/src/main/java/com/example/data/local/AppDatabase.kt | iosApp/Sources/Database/AppDatabase.swift | DONE | `baoverung_survey_gis.db` + sao lưu `Documents/BaoVeRung/.backup/` |
| app/src/main/java/com/example/data/local/UserPreferencesManager.kt | iosApp/Sources/Database/UserPreferencesManager.swift | DONE | `UserDefaults` + Keychain cho `deviceId` |
| app/src/main/java/com/example/gis/CoordinateSystemConverter.kt | iosApp/Sources/GIS/CoordinateSystemConverter.swift | DONE | Port 1:1 Bursa-Wolf 7 tham số & Transverse Mercator (VN-2000 3°/6°, UTM, WGS-84, DMS) |
| app/src/main/java/com/example/gis/GeoidHeightCorrector.kt | iosApp/Sources/GIS/GeoidHeightCorrector.swift | DONE | Đọc `bvr_geoid_egm.dat` + fallback nội suy khu vực Việt Nam |
| app/src/main/java/com/example/gis/GisAreaCalculator.kt | iosApp/Sources/GIS/GisAreaCalculator.swift | DONE | Haversine, diện tích mặt cầu & centroid |
| app/src/main/java/com/example/gis/GeometrySimplifier.kt | iosApp/Sources/GIS/GeometrySimplifier.swift | DONE | Ramer-Douglas-Peucker |
| app/src/main/java/com/example/gis/GeoJsonParser.kt | iosApp/Sources/GIS/GeoJsonParser.swift | DONE | Parse Point/Line/Polygon/Multi* GeoJSON thuần Swift |
| app/src/main/java/com/example/gis/KmlParser.kt | iosApp/Sources/GIS/KmlParser.swift | DONE | `XMLParser` cho KML |
| app/src/main/java/com/example/gis/GpxParser.kt | iosApp/Sources/GIS/GpxParser.swift | DONE | `XMLParser` cho GPX |
| app/src/main/java/com/example/gis/GpxExporter.kt | iosApp/Sources/GIS/GpxExporter.swift | DONE | Xuất chuẩn GPX 1.1 |
| app/src/main/java/com/example/gis/CsvGisParser.kt | iosApp/Sources/GIS/CsvGisParser.swift | DONE | Đọc CSV tọa độ WGS-84 / VN-2000 |
| app/src/main/java/com/example/gis/MBTilesReader.kt | iosApp/Sources/GIS/MBTilesReader.swift | DONE | Đọc SQLite `.mbtiles` (metadata, tiles TMS/XYZ) |
| app/src/main/java/com/example/gis/PrjParser.kt | iosApp/Sources/GIS/PrjParser.swift | PARTIAL | Parse `.prj` WKT cơ bản lấy `central_meridian`/zone |
| app/src/main/java/com/example/gis/ShapefileParser.kt | iosApp/Sources/GIS/ShapefileParser.swift | STUB | Chờ port chi tiết nhị phân `.shp`/`.dbf` |
| app/src/main/java/com/example/gis/MapInfoTabParser.kt | iosApp/Sources/GIS/MapInfoTabParser.swift | STUB | Chờ port từ `gdal_reader.cpp` / Kotlin |
| app/src/main/java/com/example/gis/MifParser.kt | iosApp/Sources/GIS/MifParser.swift | STUB | Chờ port parser văn bản MIF/MID |
| app/src/main/java/com/example/gis/DxfParser.kt | iosApp/Sources/GIS/DxfParser.swift | STUB | Chờ port parser DXF |
| app/src/main/java/com/example/gis/DgnParser.kt | iosApp/Sources/GIS/DgnParser.swift | STUB | Cân nhắc bọc C++ `bvr_dgn_oss.cpp` qua ObjC++ |
| app/src/main/java/com/example/gis/DwgCloudConverter.kt | iosApp/Sources/GIS/DwgCloudConverter.swift | DONE | Gọi API chuyển đổi DWG cloud qua `URLSession` |
| app/src/main/java/com/example/gis/CadCoordinateResolver.kt | iosApp/Sources/GIS/CadCoordinateResolver.swift | PARTIAL | Khung chuyển đổi hệ tọa độ CAD |
| app/src/main/java/com/example/gis/ContourLayerManager.kt | iosApp/Sources/GIS/ContourLayerManager.swift | STUB | Chờ đồng bộ tạo đường bình độ |
| app/src/main/java/com/example/gis/PatternStyleManager.kt | iosApp/Sources/GIS/PatternStyleManager.swift | STUB | Chờ nạp `bvr_patterns.pak` |
| app/src/main/java/com/example/gis/RasterParser.kt | iosApp/Sources/GIS/RasterParser.swift | STUB | Chờ hỗ trợ GeoTIFF/World file |
| app/src/main/java/com/example/gis/TileDownloader.kt | iosApp/Sources/GIS/TileDownloader.swift | STUB | Chờ tải tile offline vào MBTiles |
| app/src/main/java/com/example/gis/GoogleDriveFolderDownloader.kt | iosApp/Sources/GIS/GoogleDriveFolderDownloader.swift | STUB | Chờ đồng bộ tải lớp GIS từ Google Drive |
| app/src/main/java/com/example/gis/SpatialExportHelper.kt | iosApp/Sources/GIS/SpatialExportHelper.swift | DONE | Xuất GeoJSON/GPX từ dữ liệu khảo sát |
| app/src/main/java/com/example/gis/ZipExporter.kt | iosApp/Sources/GIS/ZipExporter.swift | STUB | Chờ tích hợp ZIP archive |
| app/src/main/java/com/example/gis/NativeGdalParser.kt | iosApp/Sources/GIS/NativeGdalParser.swift | N/A | Android JNI `libgdal_reader.so`; iOS sẽ dùng ObjC++ hoặc Swift parser |
| app/src/main/java/com/example/gis/BvrCadDgnNative.kt | iosApp/Sources/GIS/BvrCadDgnNative.swift | N/A | Android JNI `libbvr_cad.so`/`libbvr_dgn.so` |
| app/src/main/java/com/example/gis/GdalMapInfoParser.kt | iosApp/Sources/GIS/MapInfoTabParser.swift | N/A | Dùng chung module MapInfo trên iOS |
| app/src/main/java/com/example/gis/MapInfoEncodingConverter.kt | iosApp/Sources/GIS/MapInfoEncodingConverter.swift | STUB | TCVN3/VNI → Unicode |
| app/src/main/java/com/example/gis/MapInfoSafHelper.kt | iosApp/Sources/Utilities/DocumentPickerHelper.swift | N/A | Android SAF → iOS `UIDocumentPickerViewController` |
| app/src/main/java/com/example/gis/ShapefileSafHelper.kt | iosApp/Sources/Utilities/DocumentPickerHelper.swift | N/A | Android SAF → iOS `UIDocumentPickerViewController` |
| app/src/main/java/com/example/gis/SatelliteTileHttpClient.kt | iosApp/Sources/GIS/SatelliteTileHttpClient.swift | DONE | `URLSession` cấu hình header/timeout |
| app/src/main/java/com/example/gnss/engine/PhaseSmoothedDgpsEngine.kt | iosApp/Sources/GNSS/PhaseSmoothedDgpsEngine.swift | PARTIAL | iOS không cung cấp carrier phase; giữ model/trạng thái |
| app/src/main/java/com/example/gnss/raw/GnssRawCollector.kt | iosApp/Sources/GNSS/GnssRawCollectorStub.swift | N/A | CoreLocation không mở API `GnssMeasurement` |
| app/src/main/java/com/example/gnss/raw/ForestryCanopyFilter.kt | iosApp/Sources/GNSS/ForestryCanopyFilter.swift | DONE | Lọc Kalman 2D cho tọa độ GPS dưới tán rừng |
| app/src/main/java/com/example/gnss/rtcm/NtripClient.kt | iosApp/Sources/GNSS/NtripClient.swift | DONE | Kết nối TCP/HTTP NTRIP qua `Network.framework` (`NWConnection`) |
| app/src/main/java/com/example/gnss/rtcm/Rtcm3Decoder.kt | iosApp/Sources/GNSS/Rtcm3Decoder.swift | PARTIAL | Khung đọc preamble/CRC24Q RTCM3 |
| app/src/main/java/com/example/gnss/rtcm/RtcmModels.kt | iosApp/Sources/GNSS/RtcmModels.swift | DONE | Struct cấu hình NTRIP & trạng thái kết nối |
| app/src/main/java/com/example/repository/SurveyRepository.kt | iosApp/Sources/Repositories/SurveyRepository.swift | DONE | Facade truy cập 10 DAO GRDB + Preferences |
| app/src/main/java/com/example/repository/CloudSyncRepository.kt | iosApp/Sources/Repositories/CloudSyncRepository.swift | DONE | Firebase RTDB (`Units`, `GlobalOfficers`, `ActivationKeys`) + Storage (bọc guard `FirebaseApp.app()`) |
| app/src/main/java/com/example/repository/ForestClassificationRepository.kt | iosApp/Sources/Repositories/ForestClassificationRepository.swift | PARTIAL | Bảng mã màu/loại rừng TT16/2025 |
| app/src/main/java/com/example/service/GpxTrackingService.kt | iosApp/Sources/Services/LocationTrackingService.swift | DONE | `CLLocationManager` background mode + Kalman + draft recovery |
| app/src/main/java/com/example/service/AutoGpxRestartReceiver.kt | iosApp/Sources/Services/LocationTrackingService.swift | N/A | iOS quản lý lifecycle qua `UIBackgroundModes` & `allowsBackgroundLocationUpdates` |
| app/src/main/java/com/example/service/GoogleDriveSyncWorker.kt | iosApp/Sources/Services/BackgroundSyncManager.swift | PARTIAL | Android WorkManager → iOS `BGAppRefreshTask` |
| app/src/main/java/com/example/ui/MainViewModel.kt | iosApp/Sources/ViewModels/MainViewModel.swift | DONE | `@MainActor ObservableObject` quản lý state trung tâm & key monitoring |
| app/src/main/java/com/example/ui/ntrip/NtripSettingsViewModel.kt | iosApp/Sources/ViewModels/NtripSettingsViewModel.swift | DONE | State cấu hình & test kết nối NTRIP |
| app/src/main/java/com/example/ui/map/MapScreen.kt | iosApp/Sources/Features/Map/MapView.swift | DONE | MapLibre Native iOS + chuyển chế độ 3D `Terrain3DWebView` + điều khiển tracklog |
| app/src/main/java/com/example/ui/map/MapExtractDialog.kt | iosApp/Sources/Features/Map/MapExtractSheet.swift | DONE | Modal sơ đồ trích lục bản đồ PDF |
| app/src/main/java/com/example/ui/camera/CameraCaptureScreen.kt | iosApp/Sources/Features/Camera/CameraCaptureView.swift | DONE | `AVFoundation` live preview + đóng dấu watermark geotag |
| app/src/main/java/com/example/ui/gis_layers/GisLayersScreen.kt | iosApp/Sources/Features/GisLayers/GisLayersView.swift | DONE | Quản lý lớp GIS, nhập file qua `fileImporter`, bật/tắt, opacity, đổi hệ chiếu |
| app/src/main/java/com/example/ui/waypoints/WaypointsAndTracksScreen.kt | iosApp/Sources/Features/Waypoints/WaypointsAndTracksView.swift | DONE | Quản lý Điểm, Tracklog, Vùng, Biên bản, Nhật ký, ĐTV, Tác động thiên nhiên |
| app/src/main/java/com/example/ui/waypoints/AddWaypointDialog.kt | iosApp/Sources/Features/Waypoints/AddWaypointSheet.swift | DONE | Form thêm điểm mốc mới (tự tính VN-2000) |
| app/src/main/java/com/example/ui/patrol/PatrolLogFormScreen.kt | iosApp/Sources/Features/Patrol/PatrolLogFormView.swift | DONE | Form biên bản sự vụ vi phạm + chữ ký + đính kèm ảnh/PDF |
| app/src/main/java/com/example/ui/patrol/DailyJournalFormScreen.kt | iosApp/Sources/Features/Patrol/DailyJournalFormView.swift | DONE | Form nhật ký tuần tra hằng ngày |
| app/src/main/java/com/example/ui/patrol/FloraFaunaFormScreen.kt | iosApp/Sources/Features/Patrol/FloraFaunaFormView.swift | DONE | Form điều tra động thực vật (nhóm IA/IIA/IB/IIB, IUCN) |
| app/src/main/java/com/example/ui/patrol/NaturalImpactFormScreen.kt | iosApp/Sources/Features/Patrol/NaturalImpactFormView.swift | DONE | Form tác động thiên nhiên / cháy rừng |
| app/src/main/java/com/example/ui/patrol/JournalFormComponents.kt | iosApp/Sources/Features/Patrol/JournalFormComponents.swift | DONE | Thành phần input dùng chung cho 4 biểu mẫu |
| app/src/main/java/com/example/ui/converter/CoordinateConverterScreen.kt | iosApp/Sources/Features/Converter/CoordinateConverterView.swift | DONE | Công cụ chuyển đổi WGS-84 / DMS / UTM / VN-2000 |
| app/src/main/java/com/example/ui/ntrip/NtripSettingsScreen.kt | iosApp/Sources/Features/Ntrip/NtripSettingsView.swift | DONE | Màn hình cấu hình máy chủ NTRIP & trạng thái DGPS |
| app/src/main/java/com/example/ui/settings/SettingsScreen.kt | iosApp/Sources/Features/Settings/SettingsView.swift | DONE | Cài đặt hệ chiếu, hiển thị nhãn/màu/icon, GPS, camera watermark, đồng bộ |
| app/src/main/java/com/example/ui/auth/LoginScreen.kt | iosApp/Sources/Features/Auth/LoginView.swift | DONE | Hồ sơ cán bộ, kích hoạt Key, chế độ Offline |
| app/src/main/java/com/example/ui/auth/ActivationKeyDialog.kt | iosApp/Sources/Features/Auth/ActivationKeySheet.swift | DONE | Hộp thoại nhập/kiểm tra mã kích hoạt Firebase RTDB |
| app/src/main/java/com/example/ui/components/CoordinateSystemSelector.kt | iosApp/Sources/Features/Components/CoordinateSystemSelectorView.swift | DONE | Picker tìm kiếm hệ tọa độ VN-2000 / EPSG |
| app/src/main/java/com/example/ui/components/SatelliteStatusBar.kt | iosApp/Sources/Features/Components/SatelliteStatusBarView.swift | DONE | Thanh trạng thái GPS/độ chính xác/VN-2000 |
| app/src/main/java/com/example/ui/components/AdvancedCompassSatelliteScreen.kt | iosApp/Sources/Features/Components/CompassSatelliteView.swift | DONE | La bàn `CLHeading` + trạng thái vệ tinh (CoreLocation) |
| app/src/main/java/com/example/ui/components/PermissionDisclosureDialog.kt | iosApp/Sources/Features/Components/PermissionDisclosureSheet.swift | DONE | Giải thích quyền trước khi gọi system prompt |
| app/src/main/java/com/example/ui/components/PhotoDetailView.kt | iosApp/Sources/Features/Components/PhotoDetailSheet.swift | DONE | Xem phóng to ảnh hiện trường |
| app/src/main/java/com/example/ui/components/SignaturePad.kt | iosApp/Sources/Features/Components/SignaturePadView.swift | DONE | `Canvas` SwiftUI vẽ & xuất chữ ký PNG |
| app/src/main/java/com/example/util/WatermarkHelper.kt | iosApp/Sources/Utilities/WatermarkHelper.swift | DONE | `CoreGraphics` vẽ watermark, tỷ lệ `9:16/3:4/1:1`, tem riêng, logo |
| app/src/main/java/com/example/util/WeatherHelper.kt | iosApp/Sources/Utilities/WeatherHelper.swift | DONE | `URLSession` lấy thời tiết thực địa |
| app/src/main/java/com/example/util/GeometryUtils.kt | iosApp/Sources/Utilities/GeometryUtils.swift | DONE | Point-in-polygon, chuẩn hóa góc la bàn |
| app/src/main/java/com/example/util/ReportNamingHelper.kt | iosApp/Sources/Utilities/ReportNamingHelper.swift | DONE | Định dạng tên file đồng nhất với Android Firebase Storage |
| app/src/main/java/com/example/util/MapExtractPdfGenerator.kt | iosApp/Sources/Utilities/MapExtractPdfGenerator.swift | DONE | Xuất PDF bằng `UIGraphicsPDFRenderer` |
| app/src/main/java/com/example/util/WordExportHelper.kt | iosApp/Sources/Utilities/WordExportHelper.swift | PARTIAL | Khung xuất báo cáo `.docx`/RTF (không có Apache POI trên iOS) |
| app/src/main/java/com/example/util/EmailSenderHelper.kt | iosApp/Sources/Utilities/EmailSenderHelper.swift | DONE | `MFMailComposeViewController` / `mailto:` |
| app/src/main/java/com/example/util/StorageUtils.kt | iosApp/Sources/Utilities/StorageUtils.swift | DONE | Quản lý thư mục `Documents/BaoVeRung/` |
| app/src/main/java/com/example/util/PhotoAttachmentScanner.kt | iosApp/Sources/Utilities/PhotoAttachmentScanner.swift | DONE | Quét tệp ảnh đính kèm theo chuỗi `|` |
| app/src/main/assets/bvr_vn2000_crs.json | iosApp/Resources/bvr_vn2000_crs.json | DONE | Sao chép nguyên bản |
| app/src/main/assets/bvr_epsg_crs.json | iosApp/Resources/bvr_epsg_crs.json | DONE | Sao chép nguyên bản |
| app/src/main/assets/coordinate_systems.json | iosApp/Resources/coordinate_systems.json | DONE | Sao chép nguyên bản |
| app/src/main/assets/bvr_geoid_egm.dat | iosApp/Resources/bvr_geoid_egm.dat | DONE | Sao chép nguyên bản |
| app/src/main/assets/bvr_icons.pak | iosApp/Resources/bvr_icons.pak | DONE | Sao chép nguyên bản |
| app/src/main/assets/bvr_patterns.pak | iosApp/Resources/bvr_patterns.pak | DONE | Sao chép nguyên bản |
| app/src/main/assets/terrain_3d.html | iosApp/Resources/terrain_3d.html | DONE | Sao chép nguyên bản cho `WKWebView` |
| app/src/main/assets/maplibre-gl.js | iosApp/Resources/maplibre-gl.js | DONE | Sao chép nguyên bản cho `WKWebView` |
| app/src/main/assets/maplibre-gl.css | iosApp/Resources/maplibre-gl.css | DONE | Sao chép nguyên bản cho `WKWebView` |
| app/src/main/res/raw/bvr_intro.mp4 | iosApp/Resources/bvr_intro.mp4 | DONE | Sao chép nguyên bản |
| app/src/main/res/drawable/app_icon_forestry.jpg | iosApp/Resources/Assets.xcassets/AppIcon.appiconset/app_icon_forestry.jpg | DONE | App icon / logo mặc định |
| app/src/main/res/values/strings.xml | iosApp/Resources/vi.lproj/Localizable.strings | DONE | Chuỗi giao diện tiếng Việt |
| app/src/main/res/values/colors.xml | iosApp/Resources/Assets.xcassets/ | DONE | Màu sắc cơ bản |
| app/google-services.json | iosApp/Resources/GoogleService-Info.plist | DONE | Cùng Firebase project `baoverunng-daithanh` (`com.baoverung.app`, RTDB `asia-southeast1`, Storage) |
