---
name: bvr-android-dev
description: >-
  Project-wide development, architecture, build, and token-saving workflow guide for
  "Ứng dụng Bảo vệ rừng - Đại Thành" (E:\New folder\bvr_android). Use whenever working on
  Android Kotlin/Compose, C++ JNI GIS/CAD/DGN parsers, GNSS/RTCM, Room DB, R8 release builds,
  or companion web/server directories in this repository.
---

# BVR Android (`com.baoverung.app`) — Project Skill

## 1. Quy tắc Tiết kiệm Token, Lập kế hoạch & Độ chính xác
1. **KHÔNG đọc toàn bộ codebase**: Luôn chạy `Select-String` / `Get-ChildItem` để định vị đúng file và khoảng dòng trước khi gọi `read_file` (`StartLine`–`EndLine` < 150 dòng).
2. **KHÔNG giải thích dài dòng, không chào hỏi**: Trả lời thẳng vào giải pháp kỹ thuật.
3. **Khi sửa code**: Chỉ xuất phần code thay đổi (diff/patch) kèm số dòng hoặc tên hàm; chỉ nêu đường dẫn, symbol, kết quả test đã kiểm chứng trực tiếp.
4. **Bắt buộc lập kế hoạch & xác nhận qua Question Card trước khi thực hiện**: Trước khi chỉnh sửa file hoặc chạy build/deploy, phải lập kế hoạch chi tiết và gọi công cụ `ask_question` (`is_multi_select: true`, tối thiểu 2 `options`: `"(Recommended) Xác nhận thực hiện kế hoạch"` và `"Tạm dừng / Chỉnh sửa kế hoạch"`) để hiển thị **Question Card** cho người dùng tích check xác nhận; **không dùng hẹn giờ chờ 5 phút (`schedule`)**, chỉ thực hiện ngay sau khi người dùng check xác nhận trên Question Card.
5. **Tự động đồng bộ lên GitHub sau mỗi lần sửa**: Sau khi hoàn tất chỉnh sửa và kiểm thử thành công, tự động chạy đồng bộ `git pull --rebase --autostash origin main`, `git add -A`, `git commit -m "<mô tả ngắn gọn>"`, và `git push origin main` (trừ khi người dùng yêu cầu không push).

## 2. Nhận diện Dự án & Điểm cần Lưu ý (Gotchas)
- **Namespace & SDK**: `applicationId = "com.baoverung.app"`, `minSdk = 26`, `compileSdk = 36`, `targetSdk = 36`, `ndkVersion = "28.2.13676358"`, ABI `arm64-v8a` & `armeabi-v7a`, hỗ trợ 16 KB page size (`-Wl,-z,max-page-size=16384`).
- **Đường dẫn thư mục ≠ Package Kotlin**:
  - Thư mục vật lý: `app/src/main/java/com/example/...`
  - Package thực tế: `com.baoverung.app.*` (`MainActivity.kt` ở `com.baoverung.app`, GIS ở `com.baoverung.app.gis`, DB ở `com.baoverung.app.data.local`).
  - Mọi rule trong `app/proguard-rules.pro` phải viết theo `com.baoverung.app.**`.
- **Room Database**: `AppDatabase.kt` (`baoverung_survey_gis.db`, `version = 25`), sao lưu tự động tại `Documents/BaoVeRung/.backup/`. **Không gỡ cài đặt** app debug trên máy test khi chưa có yêu cầu (tránh mất dữ liệu khảo sát).
- **R8 Release & Apache POI/DGN**: Bản Release bật `isMinifyEnabled = true`, `isShrinkResources = true`, `-repackageclasses 'o'`. Mọi parser GIS/POI (`DgnParser.kt`, `org.apache.poi.**`, `org.apache.logging.**`, `org.apache.commons.**`) phải được giữ trong `app/proguard-rules.pro`; DGN V8 có fallback thuần Kotlin `collectV8CfbfStreamsFallback`.

## 3. Bản đồ Kiến trúc & Thư mục
Xem chi tiết toàn bộ cây thư mục tại [directory-map.md](./references/directory-map.md).

| Thành phần | Vị trí chính | Vai trò |
| :--- | :--- | :--- |
| **UI (Compose)** | `app/src/main/java/com/example/ui/` | Bản đồ 2D/3D (`map/`), Camera đóng dấu (`camera/`), Lớp GIS (`gis_layers/`), Dữ liệu (`waypoints/`), Nhật ký (`patrol/`), NTRIP (`ntrip/`), Cài đặt (`settings/`), `MainViewModel.kt` |
| **GIS & CAD Parsers** | `app/src/main/java/com/example/gis/` | Đọc/ghi TAB, SHP, DGN, DXF, DWG, KML/KMZ, GPX, GeoJSON, MIF, MBTiles, Raster, VN-2000/EPSG, tải Drive (`GoogleDriveFolderDownloader.kt`) |
| **Native C++17 JNI** | `app/src/main/cpp/` | `libgdal_reader.so` (`gdal_reader.cpp`), `libbvr_dgn.so` (`bvr_dgn_oss.cpp`), `libbvr_cad.so` (`bvr_cad_oss.cpp`) |
| **GNSS / RTCM** | `app/src/main/java/com/example/gnss/` | `PhaseSmoothedDgpsEngine`, `ForestryCanopyFilter`, `GnssRawCollector`, `NtripClient`, `Rtcm3Decoder` |
| **Data & Repo** | `data/local/`, `repository/`, `service/`, `util/` | Room (`AppDatabase`, `Daos`, `GisFeatureDao`), `SurveyRepository`, `CloudSyncRepository`, `GpxTrackingService`, xuất Word/PDF/Email |
| **Assets bản đồ 3D/CRS** | `app/src/main/assets/` | `terrain_3d.html`, `maplibre-gl.*`, `bvr_vn2000_crs.json`, `bvr_epsg_crs.json`, `bvr_geoid_egm.dat` |
| **Dịch vụ & Web phụ trợ** | `dwg-converter-server/`, `GEOGIS/`, `web-admin/`, `scripts/` | Server Python chuyển đổi DWG, web app GEOGIS (Vite/TS), web quản trị Vercel, script release |

## 4. Lệnh Build, Test & Xác thực (Windows PowerShell)
- **Unit Test**:
  ```powershell
  .\gradlew.bat :app:testDebugUnitTest --no-daemon
  ```
- **Build phát hành đã ký (`.aab` & `.apk`)** (keystore `release-key.jks`, alias `daithanh_key`):
  ```powershell
  .\gradlew.bat :app:bundleRelease :app:assembleRelease --no-daemon
  ```
- **Kiểm tra R8 Mapping** (dùng nháy đơn để PowerShell không mở rộng `$$`):
  ```powershell
  Select-String -Path 'app\build\outputs\mapping\release\mapping.txt' -Pattern '^(com\.baoverung\.app\.gis|org\.apache\.poi|org\.apache\.logging|org\.apache\.commons)\..*R8\$\$REMOVED'
  ```
- **Công cụ SDK/JBR trên máy** (không gọi lệnh trần ngoài `PATH`):
  - `E:\Android\Sdk\build-tools\36.0.0\aapt2.exe dump badging app\build\outputs\apk\release\app-release.apk`
  - `E:\Android\Sdk\build-tools\36.0.0\apksigner.bat verify --print-certs app\build\outputs\apk\release\app-release.apk`
  - `E:\Program Files\Android\Android Studio\jbr\bin\jarsigner.exe -verify app\build\outputs\bundle\release\app-release.aab`
  - `E:\Android\Sdk\platform-tools\adb.exe`
