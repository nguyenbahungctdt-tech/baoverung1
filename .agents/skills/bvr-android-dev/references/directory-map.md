# Bản đồ Thư mục Dự án `E:\New folder\bvr_android`

## 1. Thư mục gốc (Root)
- `app/` — Module Android chính (`:app`, cấu hình tại `app/build.gradle.kts`, `app/proguard-rules.pro`).
- `gradle/` & `build.gradle.kts`, `settings.gradle.kts`, `gradle.properties` — Cấu hình Gradle & Version Catalog (`libs.versions.toml`).
- `release-key.jks`, `certs/`, `.env.example`, `firebase.json`, `firestore.rules`, `storage.rules` — Ký số phát hành & cấu hình Firebase/Secrets.
- `dwg-converter-server/` — Backend Python (`server.py`, `Dockerfile`, `railway.toml`, `render.yaml`, `requirements.txt`) phục vụ chuyển đổi DWG trên cloud (`DwgCloudConverter.kt`).
- `GEOGIS/` — Ứng dụng web GIS (Vite + TypeScript + Tailwind: `src/`, `public/`, `dist/`, `VIDU/` chứa tệp mẫu GIS/DGN).
- `web-admin/` — Trang quản trị & giới thiệu tĩnh deploy Vercel (`quantri.html`, `ban-do-gis.html`, `vercel.json`, `.well-known/assetlinks.json`, kèm bản build `geogis/`).
- `scripts/` — Script tự động hóa (`auto_release.ps1`, `auto_release.sh`, `build_ipa.sh`, `encode_and_set_secrets.sh`).
- `SampleApp/`, `SampleApp.xcodeproj/`, `BUILD_IPA_INSTRUCTIONS.md` — Tham chiếu/cấu trúc phụ trợ iOS.
- `backup_images/`, `backup_quantri/`, `carto_classes/` — Thư mục sao lưu tài nguyên & SDK.

## 2. Cấu trúc `app/src/main/`
- `AndroidManifest.xml` — Khai báo quyền, `<uses-feature android.hardware.wifi required="false" />`, services & FileProvider.
- `assets/`
  - `terrain_3d.html`, `maplibre-gl.js`, `maplibre-gl.css` — Giao diện bản đồ 3D đồi núi WebView + đồng bộ JS bridge.
  - `bvr_vn2000_crs.json`, `bvr_epsg_crs.json`, `coordinate_systems.json`, `bvr_geoid_egm.dat` — Hệ chiếu VN-2000, EPSG & mô hình geoid.
  - `bvr_icons.pak`, `bvr_patterns.pak` — Tài nguyên biểu tượng & tô họa tiết bản đồ.
- `cpp/` (`CMakeLists.txt`)
  - `gdal_reader.cpp` (`libgdal_reader.so`) — Đọc MapInfo `.TAB/.MAP` & Shapefile `.SHP` tốc độ cao qua `mmap` + lược giản file nặng.
  - `bvr_dgn_oss.cpp` (`libbvr_dgn.so`) — Đọc DGN native.
  - `bvr_cad_oss.cpp` (`libbvr_cad.so`) — Đọc/chuyển đổi CAD/DWG native.
- `res/` — `drawable/`, `mipmap-*`, `raw/bvr_intro.mp4`, `values/`, `xml/` (`file_paths.xml`, `backup_rules.xml`, `data_extraction_rules.xml`).

## 3. Mã nguồn Kotlin (`app/src/main/java/com/example/` — package `com.baoverung.app.*`)
- `MainActivity.kt` — Điểm vào chính, điều hướng tab/màn hình & kết nối `MainViewModel`.
- `data/`
  - `local/AppDatabase.kt` — Room DB v22 + sao lưu/khôi phục công khai.
  - `local/UserPreferencesManager.kt` — Lưu cài đặt, trạng thái key kích hoạt, hệ chiếu chính.
  - `local/dao/` (`Daos.kt`, `GisFeatureDao.kt`) — Truy vấn Room.
  - `local/entity/` (`Entities.kt`, `GisFeatureEntity.kt`) — Entity điểm, track, polygon, lớp GIS, nhật ký tuần tra/ĐTV/tác động/hằng ngày.
  - `model/` (`GpsModels.kt`, `UserSession.kt`).
- `gis/` — `DgnParser.kt`, `DxfParser.kt`, `DwgCloudConverter.kt`, `CadCoordinateResolver.kt`, `MapInfoTabParser.kt`, `GdalMapInfoParser.kt`, `MifParser.kt`, `ShapefileParser.kt`, `KmlParser.kt`, `GpxParser.kt`, `GpxExporter.kt`, `GeoJsonParser.kt`, `CsvGisParser.kt`, `MBTilesReader.kt`, `RasterParser.kt`, `NativeGdalParser.kt`, `BvrCadDgnNative.kt`, `CoordinateSystemConverter.kt`, `GeoidHeightCorrector.kt`, `PrjParser.kt`, `ContourLayerManager.kt`, `PatternStyleManager.kt`, `GeometrySimplifier.kt`, `GisAreaCalculator.kt`, `MapInfoEncodingConverter.kt`, `MapInfoSafHelper.kt`, `ShapefileSafHelper.kt`, `SpatialExportHelper.kt`, `TileDownloader.kt`, `GoogleDriveFolderDownloader.kt`, `ZipExporter.kt`.
- `gnss/` — `engine/PhaseSmoothedDgpsEngine.kt`, `raw/` (`ForestryCanopyFilter.kt`, `GnssRawCollector.kt`, `GnssRawModels.kt`), `rtcm/` (`NtripClient.kt`, `Rtcm3Decoder.kt`, `RtcmModels.kt`).
- `repository/` — `SurveyRepository.kt`, `CloudSyncRepository.kt`, `ForestClassificationRepository.kt`.
- `service/` — `GpxTrackingService.kt`, `AutoGpxRestartReceiver.kt`, `GoogleDriveSyncWorker.kt`.
- `ui/`
  - `MainViewModel.kt` — State trung tâm ứng dụng.
  - `map/` (`MapScreen.kt`, `MapExtractDialog.kt`), `camera/` (`CameraCaptureScreen.kt`), `gis_layers/` (`GisLayersScreen.kt`).
  - `waypoints/` (`WaypointsAndTracksScreen.kt`, `AddWaypointDialog.kt`), `patrol/` (`PatrolLogFormScreen.kt`, `DailyJournalFormScreen.kt`, `FloraFaunaFormScreen.kt`, `NaturalImpactFormScreen.kt`, `JournalFormComponents.kt`).
  - `converter/` (`CoordinateConverterScreen.kt`), `ntrip/` (`NtripSettingsScreen.kt`, `NtripSettingsViewModel.kt`), `settings/` (`SettingsScreen.kt`).
  - `auth/` (`LoginScreen.kt`, `ActivationKeyDialog.kt`), `splash/` (`VideoSplashScreen.kt`), `components/` (`CoordinateSystemSelector.kt`, `SatelliteStatusBar.kt`, `AdvancedCompassSatelliteScreen.kt`, `PermissionDisclosureDialog.kt`), `theme/`.
- `util/` — `WordExportHelper.kt`, `MapExtractPdfGenerator.kt`, `EmailSenderHelper.kt`, `WatermarkHelper.kt`, `WeatherHelper.kt`, `GeometryUtils.kt`, `PhotoAttachmentScanner.kt`, `ReportNamingHelper.kt`, `StorageUtils.kt`, `UriPathHelper.kt`.
