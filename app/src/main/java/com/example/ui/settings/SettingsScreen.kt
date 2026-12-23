package com.baoverung.app.ui.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import com.baoverung.app.data.local.UserPreferencesManager
import com.baoverung.app.gis.CoordinateSystemConverter
import com.baoverung.app.ui.components.SystemSelector

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    prefs: UserPreferencesManager,
    emailQueueSize: Int,
    isActivated: Boolean = true,
    onRequireActivation: (String) -> Unit = {},
    activeCoordSystemId: String,

    // Visibility States
    showDataLabelsGlobal: Boolean = prefs.showDataLabelsGlobal,
    showGisLabelsGlobal: Boolean = prefs.showGisLabelsGlobal,
    showLabelsGlobal: Boolean = prefs.showLabelsGlobal,
    showImagesGlobal: Boolean,
    showPointsGlobal: Boolean,
    showTracklogsGlobal: Boolean,
    showLinesGlobal: Boolean,
    showPolygonsGlobal: Boolean,
    showIncidentsGlobal: Boolean,
    showDailyJournalsGlobal: Boolean,
    showFloraFaunaGlobal: Boolean,
    showNaturalImpactGlobal: Boolean,
    showEditedDataGlobal: Boolean = prefs.showEditedDataGlobal,

    // Detailed Category Values
    imageColor: String,
    imageIconType: String,
    imageIconSize: Int,
    showImageLabels: Boolean,
    imageLabelSize: Int,
    imageQuality: Int,
    imageResize: Int,

    pointColor: String,
    pointIconType: String,
    pointIconSize: Int,
    showPointLabels: Boolean,
    pointLabelSize: Int,

    tracklogColor: String,
    tracklogWidth: Float,
    tracklogStyle: String,
    showTracklogLabels: Boolean,
    showTracklogValue: Boolean,
    tracklogFontSize: Int,

    lineColor: String,
    lineWidth: Float,
    lineStyle: String,
    showLineLabels: Boolean,
    showLineValue: Boolean,
    lineFontSize: Int,

    polygonBoundaryColor: String,
    polygonFillColor: String,
    polygonWidth: Float,
    polygonStyle: String,
    showPolygonLabels: Boolean,
    showPolygonValue: Boolean,
    polygonFontSize: Int,

    incidentColor: String,
    incidentIconType: String,
    incidentIconSize: Int,
    showIncidentLabels: Boolean,
    incidentFontSize: Int,

    floraFaunaColor: String,
    floraFaunaIconType: String,
    floraFaunaIconSize: Int,
    showFloraFaunaLabels: Boolean,
    floraFaunaFontSize: Int,

    naturalImpactColor: String,
    naturalImpactIconType: String,
    naturalImpactIconSize: Int,
    showNaturalImpactLabels: Boolean,
    naturalImpactFontSize: Int,

    // System States
    distanceUnit: String,
    areaUnit: String,
    gpsFilterDistance: Float,
    trackingIntervalSeconds: Int,
    antennaHeight: Float,
    useAGps: Boolean,
    keepScreenOn: Boolean,
    shakeToMoveMap: Boolean,
    fixMbTilesDisplay: Boolean,
    defaultIncidentLeader: String,
    defaultIncidentField: String,

    onSaveVn2000Settings: (province: String, cm: Double, zone: Int) -> Unit,
    onSetActiveCoordSystem: (String) -> Unit,
    onSendPendingEmails: (android.content.Context) -> Unit,

    // Callbacks
    onUpdateFontEncoding: (String) -> Unit,
    onUpdateShowDataLabelsGlobal: (Boolean) -> Unit = {},
    onUpdateShowGisLabelsGlobal: (Boolean) -> Unit = {},
    onUpdateShowLabelsGlobal: (Boolean) -> Unit,
    onUpdateShowImagesGlobal: (Boolean) -> Unit,
    onUpdateShowPointsGlobal: (Boolean) -> Unit,
    onUpdateShowTracklogsGlobal: (Boolean) -> Unit,
    onUpdateShowLinesGlobal: (Boolean) -> Unit,
    onUpdateShowPolygonsGlobal: (Boolean) -> Unit,
    onUpdateShowIncidentsGlobal: (Boolean) -> Unit,
    onUpdateShowDailyJournalsGlobal: (Boolean) -> Unit,
    onUpdateShowFloraFaunaGlobal: (Boolean) -> Unit,
    onUpdateShowNaturalImpactGlobal: (Boolean) -> Unit,
    onUpdateShowEditedDataGlobal: (Boolean) -> Unit = {},

    onUpdateImageColor: (String) -> Unit,
    onUpdateImageIconType: (String) -> Unit,
    onUpdateImageIconSize: (Int) -> Unit,
    onUpdateShowImageLabels: (Boolean) -> Unit,
    onUpdateImageLabelSize: (Int) -> Unit,
    onUpdateImageQuality: (Int) -> Unit,
    onUpdateImageResize: (Int) -> Unit,

    onUpdatePointColor: (String) -> Unit,
    onUpdatePointIconType: (String) -> Unit,
    onUpdatePointIconSize: (Int) -> Unit,
    onUpdateShowPointLabels: (Boolean) -> Unit,
    onUpdatePointLabelSize: (Int) -> Unit,

    onUpdateTracklogColor: (String) -> Unit,
    onUpdateTracklogWidth: (Float) -> Unit,
    onUpdateTracklogStyle: (String) -> Unit,
    onUpdateShowTracklogLabels: (Boolean) -> Unit,
    onUpdateShowTracklogValue: (Boolean) -> Unit,
    onUpdateTracklogFontSize: (Int) -> Unit,

    onUpdateLineColor: (String) -> Unit,
    onUpdateLineWidth: (Float) -> Unit,
    onUpdateLineStyle: (String) -> Unit,
    onUpdateShowLineLabels: (Boolean) -> Unit,
    onUpdateShowLineValue: (Boolean) -> Unit,
    onUpdateLineFontSize: (Int) -> Unit,

    onUpdatePolygonBoundaryColor: (String) -> Unit,
    onUpdatePolygonFillColor: (String) -> Unit,
    onUpdatePolygonWidth: (Float) -> Unit,
    onUpdatePolygonStyle: (String) -> Unit,
    onUpdateShowPolygonLabels: (Boolean) -> Unit,
    onUpdateShowPolygonValue: (Boolean) -> Unit,
    onUpdatePolygonFontSize: (Int) -> Unit,

    onUpdateIncidentColor: (String) -> Unit,
    onUpdateIncidentIconType: (String) -> Unit,
    onUpdateIncidentIconSize: (Int) -> Unit,
    onUpdateShowIncidentLabels: (Boolean) -> Unit,
    onUpdateIncidentFontSize: (Int) -> Unit,

    onUpdateFloraFaunaColor: (String) -> Unit,
    onUpdateFloraFaunaIconType: (String) -> Unit,
    onUpdateFloraFaunaIconSize: (Int) -> Unit,
    onUpdateShowFloraFaunaLabels: (Boolean) -> Unit,
    onUpdateFloraFaunaFontSize: (Int) -> Unit,

    onUpdateNaturalImpactColor: (String) -> Unit,
    onUpdateNaturalImpactIconType: (String) -> Unit,
    onUpdateNaturalImpactIconSize: (Int) -> Unit,
    onUpdateShowNaturalImpactLabels: (Boolean) -> Unit,
    onUpdateNaturalImpactFontSize: (Int) -> Unit,
    onRefreshUiSettings: () -> Unit = {},

    // Misc
    onUpdateDistanceUnit: (String) -> Unit,
    onUpdateAreaUnit: (String) -> Unit,
    onUpdateGpsFilterDistance: (Float) -> Unit,
    onUpdateTrackingIntervalSeconds: (Int) -> Unit,
    onUpdateAntennaHeight: (Float) -> Unit,
    onUpdateUseAGps: (Boolean) -> Unit,
    onUpdateLongPressOnMapEnabled: (Boolean) -> Unit,
    onUpdateGetAddressOnPress: (Boolean) -> Unit,
    onUpdateShakeToMoveMap: (Boolean) -> Unit,
    onUpdateKeepScreenOn: (Boolean) -> Unit,
    onUpdateFixMbTilesDisplay: (Boolean) -> Unit,
    onUpdateDefaultIncidentLeader: (String) -> Unit,
    onUpdateDefaultIncidentField: (String) -> Unit,

    // Map UI
    showViewAngle: Boolean,
    showViewLine: Boolean,
    showMoveDirection: Boolean,
    showMoveLine: Boolean,
    showCompass: Boolean,
    showSatelliteInfo: Boolean,
    showZoomControls: Boolean,
    showRotationControls: Boolean,
    showZoomLevel: Boolean,
    showMapCenter: Boolean,
    onUpdateShowViewAngle: (Boolean) -> Unit,
    onUpdateShowViewLine: (Boolean) -> Unit,
    onUpdateShowMoveDirection: (Boolean) -> Unit,
    onUpdateShowMoveLine: (Boolean) -> Unit,
    onUpdateShowCompass: (Boolean) -> Unit,
    onUpdateShowSatelliteInfo: (Boolean) -> Unit,
    onUpdateShowZoomControls: (Boolean) -> Unit,
    onUpdateShowRotationControls: (Boolean) -> Unit,
    onUpdateShowZoomLevel: (Boolean) -> Unit,
    onUpdateShowMapCenter: (Boolean) -> Unit,

    settingsMode: String = "MAP",
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scrollState = rememberScrollState()
    val isSurveyMode = settingsMode.equals("SURVEY", ignoreCase = true)
    val lockedSettingsModifier = if (!isActivated) {
        Modifier.pointerInput(isActivated) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                val up = waitForUpOrCancellation(pass = PointerEventPass.Initial)
                if (up != null && (up.position - down.position).getDistance() < 20f) {
                    up.consume()
                    onRequireActivation("Chế độ cơ bản khóa thay đổi cài đặt & mail báo cáo. Nhập mã Key để mở khóa.")
                }
            }
        }
    } else Modifier

    val currentCoordSystem = remember(activeCoordSystemId, prefs.vn2000CentralMeridian, prefs.vn2000ZoneDegrees, prefs.vn2000ProvinceName) {
        CoordinateSystemConverter.getActiveSystem(activeCoordSystemId, prefs.vn2000CentralMeridian, prefs.vn2000ZoneDegrees, prefs.vn2000ProvinceName)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            if (isSurveyMode) "CÀI ĐẶT DỮ LIỆU KHẢO SÁT" else "CÀI ĐẶT BẢN ĐỒ & HỆ THỐNG",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 15.sp
                        )
                        Text(
                            if (isSurveyMode) "Đồng bộ màu sắc, biểu tượng & nhãn hiển thị chung"
                            else "Hệ chiếu, lớp hiển thị, công cụ bản đồ & cảm biến GPS",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f)
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Quay lại")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .background(MaterialTheme.colorScheme.background)
                .verticalScroll(scrollState)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (!isActivated) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0x22F59E0B),
                    border = BorderStroke(1.dp, Color(0xFFF59E0B)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            onRequireActivation("Chế độ cơ bản khóa thay đổi cài đặt & mail báo cáo. Nhập mã Key để mở khóa.")
                        }
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Default.Lock, contentDescription = null, tint = Color(0xFFF59E0B))
                        Text(
                            text = if (!isSurveyMode) {
                                "Chế độ cơ bản: Bạn vẫn có thể chọn Hệ chiếu hiển thị chính. Các cài đặt khác & mail báo cáo đang bị khóa — chạm vào mục bị khóa để nhập mã Key mở khóa."
                            } else {
                                "Chế độ cơ bản: Cài đặt & mail báo cáo đang bị khóa. Chạm vào mục bất kỳ để nhập mã Key mở khóa."
                            },
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
            if (!isSurveyMode) {
                // =========================================================
                // CHẾ ĐỘ 1: CÀI ĐẶT BẢN ĐỒ & HỆ THỐNG (TINH GỌN, KHOA HỌC)
                // =========================================================

                // 1. HỆ CHIẾU HIỂN THỊ CHÍNH (cho phép chọn ngay cả khi chưa nhập mã Key)
                SettingGroupCard(
                    title = "HỆ CHIẾU HIỂN THỊ CHÍNH",
                    subtitle = "Áp dụng cho thanh tọa độ, thông tin đối tượng & đo đạc",
                    icon = Icons.Default.Public
                ) {
                    SystemSelector(
                        selected = currentCoordSystem,
                        onSelect = { sys ->
                            onSetActiveCoordSystem(sys.id)
                            if (sys.projection == "VN2000") {
                                val provName = if (sys.name.contains("(") && sys.name.contains(")"))
                                    sys.name.substringAfterLast("(").substringBeforeLast(")")
                                else prefs.vn2000ProvinceName
                                onSaveVn2000Settings(provName, sys.centralMeridian, sys.zoneDegrees)
                            }
                        }
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(lockedSettingsModifier),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {

                // 2. CÔNG CỤ & GIAO DIỆN BẢN ĐỒ
                SettingGroupCard(
                    title = "GIAO DIỆN & LA BÀN BẢN ĐỒ",
                    subtitle = "Tùy chỉnh các công cụ điều hướng hiển thị trên màn hình bản đồ",
                    icon = Icons.Default.Explore
                ) {
                    CompactSwitchGrid(
                        items = listOf(
                            CompactToggleOption("Quạt góc nhìn (45°)", showViewAngle, onUpdateShowViewAngle),
                            CompactToggleOption("Tia hướng nhìn", showViewLine, onUpdateShowViewLine),
                            CompactToggleOption("Tia hướng di chuyển", showMoveLine, onUpdateShowMoveLine),
                            CompactToggleOption("Radar di chuyển", showMoveDirection, onUpdateShowMoveDirection),
                            CompactToggleOption("La bàn chỉ hướng", showCompass, onUpdateShowCompass),
                            CompactToggleOption("Thông số vệ tinh", showSatelliteInfo, onUpdateShowSatelliteInfo),
                            CompactToggleOption("Nút thu phóng (+/-)", showZoomControls, onUpdateShowZoomControls),
                            CompactToggleOption("Nút xoay bản đồ", showRotationControls, onUpdateShowRotationControls),
                            CompactToggleOption("Chỉ số mức Zoom", showZoomLevel, onUpdateShowZoomLevel),
                            CompactToggleOption("Tâm bản đồ (+)", showMapCenter, onUpdateShowMapCenter)
                        )
                    )
                }

                // 4. ĐƠN VỊ ĐO & CẢM BIẾN GPS
                SettingGroupCard(
                    title = "THÔNG SỐ ĐO ĐẠC & CẢM BIẾN GPS",
                    subtitle = "Đơn vị tính toán và bộ lọc thu nhận tín hiệu vệ tinh",
                    icon = Icons.Default.GpsFixed
                ) {
                    DropdownItem(title = "Đơn vị đo chiều dài", currentValue = distanceUnit, onSelect = { onUpdateDistanceUnit(it) })
                    DropdownItem(title = "Đơn vị đo diện tích", currentValue = areaUnit, onSelect = { onUpdateAreaUnit(it) })

                    HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CompactMetricBox(
                            modifier = Modifier.weight(1f),
                            label = "Lọc GPS (m)",
                            value = "${gpsFilterDistance.toInt()}m",
                            onClick = {
                                showNumberDialog(context, "Khoảng cách lọc GPS (m)", gpsFilterDistance.toInt(), 0, 10) {
                                    onUpdateGpsFilterDistance(it.toFloat())
                                }
                            }
                        )
                        CompactMetricBox(
                            modifier = Modifier.weight(1f),
                            label = "Chu kỳ ghi (s)",
                            value = "${trackingIntervalSeconds}s",
                            onClick = {
                                showNumberDialog(context, "Khoảng thời gian ghi (giây)", trackingIntervalSeconds, 1, 60) {
                                    onUpdateTrackingIntervalSeconds(it)
                                }
                            }
                        )
                        CompactMetricBox(
                            modifier = Modifier.weight(1f),
                            label = "Cao ăng-ten",
                            value = "${antennaHeight}m",
                            onClick = {
                                showNumberDialog(context, "Chiều cao Antenna (m)", antennaHeight.toInt(), 0, 50) {
                                    onUpdateAntennaHeight(it.toFloat())
                                }
                            }
                        )
                    }

                    HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                    CompactSwitchGrid(
                        items = listOf(
                            CompactToggleOption("Hỗ trợ A-GPS", useAGps, onUpdateUseAGps),
                            CompactToggleOption("Lắc máy tìm vị trí", shakeToMoveMap, onUpdateShakeToMoveMap),
                            CompactToggleOption("Luôn sáng màn hình", keepScreenOn, onUpdateKeepScreenOn),
                            CompactToggleOption("Tương thích MBTiles", fixMbTilesDisplay, onUpdateFixMbTilesDisplay)
                        )
                    )
                }
                }
            } else {
                // =========================================================
                // CHẾ ĐỘ 2: CÀI ĐẶT DỮ LIỆU KHẢO SÁT (ĐỒNG BỘ, CHUYÊN NGHIỆP)
                // =========================================================
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(lockedSettingsModifier),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {

                // 1. HÌNH ẢNH CHỤP
                SurveyPointCategoryCard(
                    title = "HÌNH ẢNH THỰC ĐỊA",
                    icon = Icons.Default.CameraAlt,
                    colorHex = imageColor,
                    iconType = imageIconType,
                    iconSize = imageIconSize,
                    showLabels = showImageLabels,
                    fontSize = imageLabelSize,
                    dialogKey = "biểu tượng (Hình ảnh)",
                    onColorSelected = onUpdateImageColor,
                    onIconTypeSelected = onUpdateImageIconType,
                    onIconSizeChanged = {
                        showNumberDialog(context, "Kích thước biểu tượng ảnh", imageIconSize, 20, 100, onUpdateImageIconSize)
                    },
                    onShowLabelsChanged = onUpdateShowImageLabels,
                    onFontSizeChanged = {
                        showNumberDialog(context, "Cỡ chữ nhãn ảnh", imageLabelSize, 8, 30, onUpdateImageLabelSize)
                    },
                    isVisibleOnMap = showImagesGlobal,
                    onVisibilityChanged = onUpdateShowImagesGlobal
                )

                // 2. ĐIỂM MỐC (WAYPOINT)
                SurveyPointCategoryCard(
                    title = "ĐIỂM ĐÁNH DẤU (WAYPOINT)",
                    icon = Icons.Default.LocationOn,
                    colorHex = pointColor,
                    iconType = pointIconType,
                    iconSize = pointIconSize,
                    showLabels = showPointLabels,
                    fontSize = pointLabelSize,
                    dialogKey = "biểu tượng (Điểm)",
                    onColorSelected = onUpdatePointColor,
                    onIconTypeSelected = onUpdatePointIconType,
                    onIconSizeChanged = {
                        showNumberDialog(context, "Kích thước biểu tượng điểm", pointIconSize, 20, 100, onUpdatePointIconSize)
                    },
                    onShowLabelsChanged = onUpdateShowPointLabels,
                    onFontSizeChanged = {
                        showNumberDialog(context, "Cỡ chữ nhãn điểm", pointLabelSize, 8, 30, onUpdatePointLabelSize)
                    },
                    isVisibleOnMap = showPointsGlobal,
                    onVisibilityChanged = onUpdateShowPointsGlobal
                )

                // 3. QUỸ ĐẠO TRACKLOG
                SurveyLineCategoryCard(
                    title = "QUỸ ĐẠO TUẦN TRA (TRACKLOG)",
                    icon = Icons.Default.DirectionsRun,
                    colorHex = tracklogColor,
                    lineWidth = tracklogWidth,
                    lineStyle = tracklogStyle,
                    showLabels = showTracklogLabels,
                    showMeasureValue = showTracklogValue,
                    measureLabel = "Hiện chiều dài",
                    fontSize = tracklogFontSize,
                    dialogKey = "Kiểu nét vẽ (Tracklog)",
                    onColorSelected = onUpdateTracklogColor,
                    onLineStyleSelected = onUpdateTracklogStyle,
                    onLineWidthChanged = {
                        showNumberDialog(context, "Độ rộng nét vẽ Tracklog", tracklogWidth.toInt(), 1, 15) {
                            onUpdateTracklogWidth(it.toFloat())
                        }
                    },
                    onShowLabelsChanged = onUpdateShowTracklogLabels,
                    onShowMeasureChanged = onUpdateShowTracklogValue,
                    onFontSizeChanged = {
                        showNumberDialog(context, "Cỡ chữ nhãn Tracklog", tracklogFontSize, 8, 30, onUpdateTracklogFontSize)
                    },
                    isVisibleOnMap = showTracklogsGlobal,
                    onVisibilityChanged = onUpdateShowTracklogsGlobal
                )

                // 4. ĐƯỜNG ĐO (VỆT)
                SurveyLineCategoryCard(
                    title = "ĐƯỜNG ĐO KHOẢNG CÁCH (VỆT)",
                    icon = Icons.Default.Timeline,
                    colorHex = lineColor,
                    lineWidth = lineWidth,
                    lineStyle = lineStyle,
                    showLabels = showLineLabels,
                    showMeasureValue = showLineValue,
                    measureLabel = "Hiện chiều dài",
                    fontSize = lineFontSize,
                    dialogKey = "Kiểu nét vẽ (Đường)",
                    onColorSelected = onUpdateLineColor,
                    onLineStyleSelected = onUpdateLineStyle,
                    onLineWidthChanged = {
                        showNumberDialog(context, "Độ rộng nét Đường đo", lineWidth.toInt(), 1, 15) {
                            onUpdateLineWidth(it.toFloat())
                        }
                    },
                    onShowLabelsChanged = onUpdateShowLineLabels,
                    onShowMeasureChanged = onUpdateShowLineValue,
                    onFontSizeChanged = {
                        showNumberDialog(context, "Cỡ chữ nhãn Đường đo", lineFontSize, 8, 30, onUpdateLineFontSize)
                    },
                    isVisibleOnMap = showLinesGlobal,
                    onVisibilityChanged = onUpdateShowLinesGlobal
                )

                // 5. VÙNG ĐO (LÔ RỪNG)
                SurveyPolygonCategoryCard(
                    title = "VÙNG ĐO DIỆN TÍCH (LÔ RỪNG)",
                    icon = Icons.Default.Hexagon,
                    boundaryColorHex = polygonBoundaryColor,
                    fillColorHex = polygonFillColor,
                    lineWidth = polygonWidth,
                    lineStyle = polygonStyle,
                    showLabels = showPolygonLabels,
                    showAreaValue = showPolygonValue,
                    fontSize = polygonFontSize,
                    onBoundaryColorSelected = onUpdatePolygonBoundaryColor,
                    onFillColorSelected = onUpdatePolygonFillColor,
                    onLineStyleSelected = onUpdatePolygonStyle,
                    onLineWidthChanged = {
                        showNumberDialog(context, "Độ rộng viền Vùng đo", polygonWidth.toInt(), 1, 15) {
                            onUpdatePolygonWidth(it.toFloat())
                        }
                    },
                    onShowLabelsChanged = onUpdateShowPolygonLabels,
                    onShowAreaChanged = onUpdateShowPolygonValue,
                    onFontSizeChanged = {
                        showNumberDialog(context, "Cỡ chữ nhãn Vùng đo", polygonFontSize, 8, 30, onUpdatePolygonFontSize)
                    },
                    isVisibleOnMap = showPolygonsGlobal,
                    onVisibilityChanged = onUpdateShowPolygonsGlobal
                )

                // 6. NHẬT KÝ SỰ VỤ
                SurveyPointCategoryCard(
                    title = "NHẬT KÝ SỰ VỤ VI PHẠM",
                    icon = Icons.Default.Assignment,
                    colorHex = incidentColor,
                    iconType = incidentIconType,
                    iconSize = incidentIconSize,
                    showLabels = showIncidentLabels,
                    fontSize = incidentFontSize,
                    dialogKey = "biểu tượng (Sự vụ)",
                    onColorSelected = onUpdateIncidentColor,
                    onIconTypeSelected = onUpdateIncidentIconType,
                    onIconSizeChanged = {
                        showNumberDialog(context, "Kích thước biểu tượng Sự vụ", incidentIconSize, 20, 100, onUpdateIncidentIconSize)
                    },
                    onShowLabelsChanged = onUpdateShowIncidentLabels,
                    onFontSizeChanged = {
                        showNumberDialog(context, "Cỡ chữ nhãn Sự vụ", incidentFontSize, 8, 30, onUpdateIncidentFontSize)
                    },
                    isVisibleOnMap = showIncidentsGlobal,
                    onVisibilityChanged = onUpdateShowIncidentsGlobal,
                    extraContent = {
                        HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        var leaderInput by remember { mutableStateOf(defaultIncidentLeader) }
                        OutlinedTextField(
                            value = leaderInput,
                            onValueChange = { leaderInput = it; onUpdateDefaultIncidentLeader(it) },
                            label = { Text("Tổ trưởng kiểm tra mặc định") },
                            leadingIcon = { Icon(Icons.Default.Person, null, modifier = Modifier.size(18.dp)) },
                            singleLine = true,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        DropdownItem(
                            title = "Lĩnh vực mặc định",
                            currentValue = defaultIncidentField,
                            onSelect = { onUpdateDefaultIncidentField(it) }
                        )
                    }
                )

                // 7. ĐỘNG THỰC VẬT
                SurveyPointCategoryCard(
                    title = "ĐIỀU TRA ĐỘNG THỰC VẬT",
                    icon = Icons.Default.Eco,
                    colorHex = floraFaunaColor,
                    iconType = floraFaunaIconType,
                    iconSize = floraFaunaIconSize,
                    showLabels = showFloraFaunaLabels,
                    fontSize = floraFaunaFontSize,
                    dialogKey = "biểu tượng (Động thực vật)",
                    onColorSelected = onUpdateFloraFaunaColor,
                    onIconTypeSelected = onUpdateFloraFaunaIconType,
                    onIconSizeChanged = {
                        showNumberDialog(context, "Kích thước biểu tượng Động thực vật", floraFaunaIconSize, 20, 100, onUpdateFloraFaunaIconSize)
                    },
                    onShowLabelsChanged = onUpdateShowFloraFaunaLabels,
                    onFontSizeChanged = {
                        showNumberDialog(context, "Cỡ chữ nhãn Động thực vật", floraFaunaFontSize, 8, 30, onUpdateFloraFaunaFontSize)
                    },
                    isVisibleOnMap = showFloraFaunaGlobal,
                    onVisibilityChanged = onUpdateShowFloraFaunaGlobal
                )

                // 8. TÁC ĐỘNG TỰ NHIÊN
                SurveyPointCategoryCard(
                    title = "TÁC ĐỘNG TỰ NHIÊN & CHÁY RỪNG",
                    icon = Icons.Default.Warning,
                    colorHex = naturalImpactColor,
                    iconType = naturalImpactIconType,
                    iconSize = naturalImpactIconSize,
                    showLabels = showNaturalImpactLabels,
                    fontSize = naturalImpactFontSize,
                    dialogKey = "biểu tượng (Tác động TN)",
                    onColorSelected = onUpdateNaturalImpactColor,
                    onIconTypeSelected = onUpdateNaturalImpactIconType,
                    onIconSizeChanged = {
                        showNumberDialog(context, "Kích thước biểu tượng Tác động TN", naturalImpactIconSize, 20, 100, onUpdateNaturalImpactIconSize)
                    },
                    onShowLabelsChanged = onUpdateShowNaturalImpactLabels,
                    onFontSizeChanged = {
                        showNumberDialog(context, "Cỡ chữ nhãn Tác động TN", naturalImpactFontSize, 8, 30, onUpdateNaturalImpactFontSize)
                    },
                    isVisibleOnMap = showNaturalImpactGlobal,
                    onVisibilityChanged = onUpdateShowNaturalImpactGlobal
                )

                // 9. DỮ LIỆU ĐÃ SỬA (3 PHẦN: ĐƯỜNG, VÙNG, FILE GIS)
                HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
                Text(
                    "CÀI ĐẶT DỮ LIỆU ĐÃ SỬA",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 4.dp)
                )

                var edLineVis by remember { mutableStateOf(prefs.editedLineVisible) }
                var edLineColor by remember { mutableStateOf(prefs.editedLineColor) }
                var edLineWidth by remember { mutableFloatStateOf(prefs.editedLineWidth) }
                var edLineStyle by remember { mutableStateOf(prefs.editedLineStyle) }
                var edLineLabels by remember { mutableStateOf(prefs.editedLineShowLabels) }
                var edLineValue by remember { mutableStateOf(prefs.editedLineShowValue) }
                var edLineFont by remember { mutableIntStateOf(prefs.editedLineFontSize) }

                SurveyLineCategoryCard(
                    title = "ĐƯỜNG ĐÃ SỬA",
                    icon = Icons.Default.Timeline,
                    colorHex = edLineColor,
                    lineWidth = edLineWidth,
                    lineStyle = edLineStyle,
                    showLabels = edLineLabels,
                    showMeasureValue = edLineValue,
                    measureLabel = "Hiện chiều dài",
                    fontSize = edLineFont,
                    dialogKey = "Kiểu nét vẽ (Đường đã sửa)",
                    onColorSelected = { edLineColor = it; prefs.editedLineColor = it; onRefreshUiSettings() },
                    onLineStyleSelected = { edLineStyle = it; prefs.editedLineStyle = it; onRefreshUiSettings() },
                    onLineWidthChanged = {
                        showNumberDialog(context, "Độ rộng nét Đường đã sửa", edLineWidth.toInt(), 1, 15) {
                            edLineWidth = it.toFloat(); prefs.editedLineWidth = it.toFloat(); onRefreshUiSettings()
                        }
                    },
                    onShowLabelsChanged = { edLineLabels = it; prefs.editedLineShowLabels = it; onRefreshUiSettings() },
                    onShowMeasureChanged = { edLineValue = it; prefs.editedLineShowValue = it; onRefreshUiSettings() },
                    onFontSizeChanged = {
                        showNumberDialog(context, "Cỡ chữ Đường đã sửa", edLineFont, 8, 30) {
                            edLineFont = it; prefs.editedLineFontSize = it; onRefreshUiSettings()
                        }
                    },
                    isVisibleOnMap = edLineVis,
                    onVisibilityChanged = { edLineVis = it; prefs.editedLineVisible = it; onRefreshUiSettings() }
                )

                var edPolyVis by remember { mutableStateOf(prefs.editedPolygonVisible) }
                var edPolyStroke by remember { mutableStateOf(prefs.editedPolygonBoundaryColor) }
                var edPolyFill by remember { mutableStateOf(prefs.editedPolygonFillColor) }
                var edPolyWidth by remember { mutableFloatStateOf(prefs.editedPolygonWidth) }
                var edPolyStyle by remember { mutableStateOf(prefs.editedPolygonStyle) }
                var edPolyLabels by remember { mutableStateOf(prefs.editedPolygonShowLabels) }
                var edPolyArea by remember { mutableStateOf(prefs.editedPolygonShowArea) }
                var edPolyFont by remember { mutableIntStateOf(prefs.editedPolygonFontSize) }

                SurveyPolygonCategoryCard(
                    title = "VÙNG ĐÃ SỬA",
                    icon = Icons.Default.Category,
                    boundaryColorHex = edPolyStroke,
                    fillColorHex = edPolyFill,
                    lineWidth = edPolyWidth,
                    lineStyle = edPolyStyle,
                    showLabels = edPolyLabels,
                    showAreaValue = edPolyArea,
                    fontSize = edPolyFont,
                    onBoundaryColorSelected = { edPolyStroke = it; prefs.editedPolygonBoundaryColor = it; onRefreshUiSettings() },
                    onFillColorSelected = { edPolyFill = it; prefs.editedPolygonFillColor = it; onRefreshUiSettings() },
                    onLineStyleSelected = { edPolyStyle = it; prefs.editedPolygonStyle = it; onRefreshUiSettings() },
                    onLineWidthChanged = {
                        showNumberDialog(context, "Độ rộng viền Vùng đã sửa", edPolyWidth.toInt(), 1, 15) {
                            edPolyWidth = it.toFloat(); prefs.editedPolygonWidth = it.toFloat(); onRefreshUiSettings()
                        }
                    },
                    onShowLabelsChanged = { edPolyLabels = it; prefs.editedPolygonShowLabels = it; onRefreshUiSettings() },
                    onShowAreaChanged = { edPolyArea = it; prefs.editedPolygonShowArea = it; onRefreshUiSettings() },
                    onFontSizeChanged = {
                        showNumberDialog(context, "Cỡ chữ Vùng đã sửa", edPolyFont, 8, 30) {
                            edPolyFont = it; prefs.editedPolygonFontSize = it; onRefreshUiSettings()
                        }
                    },
                    isVisibleOnMap = edPolyVis,
                    onVisibilityChanged = { edPolyVis = it; prefs.editedPolygonVisible = it; onRefreshUiSettings() }
                )

                var edGisVis by remember { mutableStateOf(prefs.editedGisVisible) }
                var edGisStroke by remember { mutableStateOf(prefs.editedGisBoundaryColor) }
                var edGisFill by remember { mutableStateOf(prefs.editedGisFillColor) }
                var edGisWidth by remember { mutableFloatStateOf(prefs.editedGisWidth) }
                var edGisStyle by remember { mutableStateOf(prefs.editedGisStyle) }
                var edGisLabels by remember { mutableStateOf(prefs.editedGisShowLabels) }
                var edGisArea by remember { mutableStateOf(prefs.editedGisShowArea) }
                var edGisFont by remember { mutableIntStateOf(prefs.editedGisFontSize) }

                SurveyPolygonCategoryCard(
                    title = "FILE GIS ĐÃ SỬA",
                    icon = Icons.Default.Layers,
                    boundaryColorHex = edGisStroke,
                    fillColorHex = edGisFill,
                    lineWidth = edGisWidth,
                    lineStyle = edGisStyle,
                    showLabels = edGisLabels,
                    showAreaValue = edGisArea,
                    fontSize = edGisFont,
                    onBoundaryColorSelected = { edGisStroke = it; prefs.editedGisBoundaryColor = it; onRefreshUiSettings() },
                    onFillColorSelected = { edGisFill = it; prefs.editedGisFillColor = it; onRefreshUiSettings() },
                    onLineStyleSelected = { edGisStyle = it; prefs.editedGisStyle = it; onRefreshUiSettings() },
                    onLineWidthChanged = {
                        showNumberDialog(context, "Độ rộng viền File GIS đã sửa", edGisWidth.toInt(), 1, 15) {
                            edGisWidth = it.toFloat(); prefs.editedGisWidth = it.toFloat(); onRefreshUiSettings()
                        }
                    },
                    onShowLabelsChanged = { edGisLabels = it; prefs.editedGisShowLabels = it; onRefreshUiSettings() },
                    onShowAreaChanged = { edGisArea = it; prefs.editedGisShowArea = it; onRefreshUiSettings() },
                    onFontSizeChanged = {
                        showNumberDialog(context, "Cỡ chữ File GIS đã sửa", edGisFont, 8, 30) {
                            edGisFont = it; prefs.editedGisFontSize = it; onRefreshUiSettings()
                        }
                    },
                    isVisibleOnMap = edGisVis,
                    onVisibilityChanged = { edGisVis = it; prefs.editedGisVisible = it; onRefreshUiSettings() }
                )
                }
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}

private data class CompactToggleOption(
    val label: String,
    val checked: Boolean,
    val onCheckedChange: (Boolean) -> Unit
)

@Composable
private fun CompactSwitchGrid(items: List<CompactToggleOption>) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        items.chunked(2).forEach { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                pair.forEach { item ->
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { item.onCheckedChange(!item.checked) },
                        shape = RoundedCornerShape(10.dp),
                        color = if (item.checked) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                        border = BorderStroke(
                            0.7.dp,
                            if (item.checked) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = item.label,
                                fontSize = 12.sp,
                                fontWeight = if (item.checked) FontWeight.Bold else FontWeight.Medium,
                                color = if (item.checked) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Switch(
                                checked = item.checked,
                                onCheckedChange = item.onCheckedChange,
                                modifier = Modifier.scale(0.68f).height(26.dp)
                            )
                        }
                    }
                }
                if (pair.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun CompactMetricBox(
    modifier: Modifier = Modifier,
    label: String,
    value: String,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable { onClick() },
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.22f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                fontSize = 14.sp,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun SurveyPointCategoryCard(
    title: String,
    icon: ImageVector,
    colorHex: String,
    iconType: String,
    iconSize: Int,
    showLabels: Boolean,
    fontSize: Int,
    dialogKey: String,
    onColorSelected: (String) -> Unit,
    onIconTypeSelected: (String) -> Unit,
    onIconSizeChanged: () -> Unit,
    onShowLabelsChanged: (Boolean) -> Unit,
    onFontSizeChanged: () -> Unit,
    isVisibleOnMap: Boolean = true,
    onVisibilityChanged: ((Boolean) -> Unit)? = null,
    extraContent: (@Composable ColumnScope.() -> Unit)? = null
) {
    var showColorPicker by remember { mutableStateOf(false) }
    var showIconDialog by remember { mutableStateOf(false) }
    val parsedColor = remember(colorHex) {
        try { Color(android.graphics.Color.parseColor(colorHex)) } catch (_: Exception) { Color(0xFF1976D2) }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(0.6.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            // Header Row with Live Preview Badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        modifier = Modifier.size(32.dp),
                        shape = RoundedCornerShape(8.dp),
                        color = parsedColor.copy(alpha = 0.14f)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(icon, null, modifier = Modifier.size(18.dp), tint = parsedColor)
                        }
                    }
                    Text(
                        text = title,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                // Live Preview Pill
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        IconPreview(iconType, modifier = Modifier.size(18.dp), colorHex = colorHex)
                        Text(
                            text = "${iconSize}px • Cỡ $fontSize",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Compact 4-Chip Action Strip: Màu sắc | Biểu tượng | Cỡ Icon | Cỡ chữ
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // 1. Color Chip
                Surface(
                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).clickable { showColorPicker = true },
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                    border = BorderStroke(0.7.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(vertical = 6.dp, horizontal = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text("Màu sắc", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Surface(
                            modifier = Modifier.size(22.dp),
                            shape = CircleShape,
                            color = parsedColor,
                            border = BorderStroke(1.5.dp, Color.White),
                            shadowElevation = 2.dp
                        ) {}
                    }
                }

                // 2. Icon Style Chip
                Surface(
                    modifier = Modifier.weight(1.3f).clip(RoundedCornerShape(10.dp)).clickable { showIconDialog = true },
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                    border = BorderStroke(0.7.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(vertical = 6.dp, horizontal = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text("Biểu tượng", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            IconPreview(iconType, modifier = Modifier.size(20.dp), colorHex = colorHex)
                            Text(iconType, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }

                // 3. Icon Size Chip
                Surface(
                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).clickable { onIconSizeChanged() },
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                    border = BorderStroke(0.7.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(vertical = 6.dp, horizontal = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text("Cỡ icon", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("${iconSize}px", fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.primary)
                    }
                }

                // 4. Font Size Chip
                Surface(
                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).clickable { onFontSizeChanged() },
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                    border = BorderStroke(0.7.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(vertical = 6.dp, horizontal = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text("Cỡ nhãn", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("${fontSize}sp", fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }

            if (onVisibilityChanged != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onVisibilityChanged(!isVisibleOnMap) }
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Hiển thị trên bản đồ", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    Switch(checked = isVisibleOnMap, onCheckedChange = onVisibilityChanged, modifier = Modifier.scale(0.75f).height(26.dp))
                }
            }

            // Label Visibility Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onShowLabelsChanged(!showLabels) }
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Hiển thị nhãn tên trên bản đồ", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                Switch(checked = showLabels, onCheckedChange = onShowLabelsChanged, modifier = Modifier.scale(0.75f).height(26.dp))
            }

            if (extraContent != null) {
                extraContent()
            }
        }
    }

    if (showColorPicker) {
        ColorPickerDialog(currentColorHex = colorHex, onColorSelected = { onColorSelected(it); showColorPicker = false }, onDismiss = { showColorPicker = false })
    }
    if (showIconDialog) {
        StyleOptionDialog(
            title = "Chọn $dialogKey",
            currentValue = iconType,
            colorHex = colorHex,
            isIconSetting = true,
            isLineSetting = false,
            onSelect = { onIconTypeSelected(it); showIconDialog = false },
            onDismiss = { showIconDialog = false }
        )
    }
}

@Composable
private fun SurveyLineCategoryCard(
    title: String,
    icon: ImageVector,
    colorHex: String,
    lineWidth: Float,
    lineStyle: String,
    showLabels: Boolean,
    showMeasureValue: Boolean,
    measureLabel: String,
    fontSize: Int,
    dialogKey: String,
    onColorSelected: (String) -> Unit,
    onLineStyleSelected: (String) -> Unit,
    onLineWidthChanged: () -> Unit,
    onShowLabelsChanged: (Boolean) -> Unit,
    onShowMeasureChanged: (Boolean) -> Unit,
    onFontSizeChanged: () -> Unit,
    isVisibleOnMap: Boolean = true,
    onVisibilityChanged: ((Boolean) -> Unit)? = null
) {
    var showColorPicker by remember { mutableStateOf(false) }
    var showStyleDialog by remember { mutableStateOf(false) }
    val parsedColor = remember(colorHex) {
        try { Color(android.graphics.Color.parseColor(colorHex)) } catch (_: Exception) { Color(0xFF1976D2) }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(0.6.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        modifier = Modifier.size(32.dp),
                        shape = RoundedCornerShape(8.dp),
                        color = parsedColor.copy(alpha = 0.14f)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(icon, null, modifier = Modifier.size(18.dp), tint = parsedColor)
                        }
                    }
                    Text(text = title, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                }

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        LineStylePreview(lineStyle, modifier = Modifier.width(26.dp).height(12.dp), colorHex = colorHex)
                        Text("${lineWidth.toInt()}px • Cỡ $fontSize", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).clickable { showColorPicker = true },
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                    border = BorderStroke(0.7.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(vertical = 6.dp, horizontal = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text("Màu đường", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Surface(
                            modifier = Modifier.size(22.dp),
                            shape = CircleShape,
                            color = parsedColor,
                            border = BorderStroke(1.5.dp, Color.White),
                            shadowElevation = 2.dp
                        ) {}
                    }
                }

                Surface(
                    modifier = Modifier.weight(1.3f).clip(RoundedCornerShape(10.dp)).clickable { showStyleDialog = true },
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                    border = BorderStroke(0.7.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(vertical = 6.dp, horizontal = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text("Kiểu nét", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            LineStylePreview(lineStyle, modifier = Modifier.width(24.dp).height(14.dp), colorHex = colorHex)
                            Text(lineStyle, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }

                Surface(
                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).clickable { onLineWidthChanged() },
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                    border = BorderStroke(0.7.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(vertical = 6.dp, horizontal = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text("Độ rộng", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("${lineWidth.toInt()}px", fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.primary)
                    }
                }

                Surface(
                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).clickable { onFontSizeChanged() },
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                    border = BorderStroke(0.7.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(vertical = 6.dp, horizontal = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text("Cỡ nhãn", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("${fontSize}sp", fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }

            if (onVisibilityChanged != null) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Hiển thị trên bản đồ", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    Switch(checked = isVisibleOnMap, onCheckedChange = onVisibilityChanged, modifier = Modifier.scale(0.75f).height(26.dp))
                }
            }

            CompactSwitchGrid(
                items = listOf(
                    CompactToggleOption("Hiện nhãn tên", showLabels, onShowLabelsChanged),
                    CompactToggleOption(measureLabel, showMeasureValue, onShowMeasureChanged)
                )
            )
        }
    }

    if (showColorPicker) {
        ColorPickerDialog(currentColorHex = colorHex, onColorSelected = { onColorSelected(it); showColorPicker = false }, onDismiss = { showColorPicker = false })
    }
    if (showStyleDialog) {
        StyleOptionDialog(
            title = dialogKey,
            currentValue = lineStyle,
            colorHex = colorHex,
            isIconSetting = false,
            isLineSetting = true,
            onSelect = { onLineStyleSelected(it); showStyleDialog = false },
            onDismiss = { showStyleDialog = false }
        )
    }
}

@Composable
private fun SurveyPolygonCategoryCard(
    title: String,
    icon: ImageVector,
    boundaryColorHex: String,
    fillColorHex: String,
    lineWidth: Float,
    lineStyle: String,
    showLabels: Boolean,
    showAreaValue: Boolean,
    fontSize: Int,
    onBoundaryColorSelected: (String) -> Unit,
    onFillColorSelected: (String) -> Unit,
    onLineStyleSelected: (String) -> Unit,
    onLineWidthChanged: () -> Unit,
    onShowLabelsChanged: (Boolean) -> Unit,
    onShowAreaChanged: (Boolean) -> Unit,
    onFontSizeChanged: () -> Unit,
    isVisibleOnMap: Boolean = true,
    onVisibilityChanged: ((Boolean) -> Unit)? = null
) {
    var showBoundaryColorPicker by remember { mutableStateOf(false) }
    var showFillColorPicker by remember { mutableStateOf(false) }
    var showStyleDialog by remember { mutableStateOf(false) }
    val boundaryColor = remember(boundaryColorHex) {
        try { Color(android.graphics.Color.parseColor(boundaryColorHex)) } catch (_: Exception) { Color(0xFF1976D2) }
    }
    val fillColor = remember(fillColorHex) {
        try { Color(android.graphics.Color.parseColor(fillColorHex)) } catch (_: Exception) { Color(0xFF388E3C) }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(0.6.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        modifier = Modifier.size(32.dp),
                        shape = RoundedCornerShape(8.dp),
                        color = boundaryColor.copy(alpha = 0.14f)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(icon, null, modifier = Modifier.size(18.dp), tint = boundaryColor)
                        }
                    }
                    Text(text = title, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                }

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            modifier = Modifier.size(14.dp),
                            shape = RoundedCornerShape(3.dp),
                            color = fillColor.copy(alpha = 0.45f),
                            border = BorderStroke(1.5.dp, boundaryColor)
                        ) {}
                        Text("${lineWidth.toInt()}px • Cỡ $fontSize", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).clickable { showBoundaryColorPicker = true },
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                    border = BorderStroke(0.7.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(vertical = 6.dp, horizontal = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text("Màu viền", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Surface(modifier = Modifier.size(22.dp), shape = CircleShape, color = boundaryColor, border = BorderStroke(1.5.dp, Color.White)) {}
                    }
                }

                Surface(
                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).clickable { showFillColorPicker = true },
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                    border = BorderStroke(0.7.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(vertical = 6.dp, horizontal = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text("Màu nền", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Surface(modifier = Modifier.size(22.dp), shape = CircleShape, color = fillColor, border = BorderStroke(1.5.dp, Color.White)) {}
                    }
                }

                Surface(
                    modifier = Modifier.weight(1.2f).clip(RoundedCornerShape(10.dp)).clickable { showStyleDialog = true },
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                    border = BorderStroke(0.7.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(vertical = 6.dp, horizontal = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text("Kiểu viền", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        LineStylePreview(lineStyle, modifier = Modifier.width(28.dp).height(14.dp), colorHex = boundaryColorHex)
                    }
                }

                Surface(
                    modifier = Modifier.weight(0.9f).clip(RoundedCornerShape(10.dp)).clickable { onLineWidthChanged() },
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                    border = BorderStroke(0.7.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(vertical = 6.dp, horizontal = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text("Độ rộng", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("${lineWidth.toInt()}px", fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.primary)
                    }
                }

                Surface(
                    modifier = Modifier.weight(0.9f).clip(RoundedCornerShape(10.dp)).clickable { onFontSizeChanged() },
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                    border = BorderStroke(0.7.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(vertical = 6.dp, horizontal = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text("Cỡ nhãn", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("${fontSize}sp", fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }

            if (onVisibilityChanged != null) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Hiển thị trên bản đồ", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    Switch(checked = isVisibleOnMap, onCheckedChange = onVisibilityChanged, modifier = Modifier.scale(0.75f).height(26.dp))
                }
            }

            CompactSwitchGrid(
                items = listOf(
                    CompactToggleOption("Hiện nhãn tên", showLabels, onShowLabelsChanged),
                    CompactToggleOption("Hiện diện tích", showAreaValue, onShowAreaChanged)
                )
            )
        }
    }

    if (showBoundaryColorPicker) {
        ColorPickerDialog(currentColorHex = boundaryColorHex, onColorSelected = { onBoundaryColorSelected(it); showBoundaryColorPicker = false }, onDismiss = { showBoundaryColorPicker = false })
    }
    if (showFillColorPicker) {
        ColorPickerDialog(currentColorHex = fillColorHex, onColorSelected = { onFillColorSelected(it); showFillColorPicker = false }, onDismiss = { showFillColorPicker = false })
    }
    if (showStyleDialog) {
        StyleOptionDialog(
            title = "Kiểu ranh giới (Vùng)",
            currentValue = lineStyle,
            colorHex = boundaryColorHex,
            isIconSetting = false,
            isLineSetting = true,
            onSelect = { onLineStyleSelected(it); showStyleDialog = false },
            onDismiss = { showStyleDialog = false }
        )
    }
}

@Composable
fun SettingGroupCard(
    title: String,
    subtitle: String? = null,
    icon: ImageVector,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(0.6.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    modifier = Modifier.size(30.dp),
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(icon, null, modifier = Modifier.size(17.dp), tint = MaterialTheme.colorScheme.primary)
                    }
                }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = title, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp, color = MaterialTheme.colorScheme.primary)
                    if (!subtitle.isNullOrBlank()) {
                        Text(text = subtitle, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                content()
            }
        }
    }
}

@Composable
fun SwitchItem(title: String, description: String? = null, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            if (description != null) {
                Text(description, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.scale(0.78f).height(28.dp)
        )
    }
}

@Composable
fun ValueItem(title: String, description: String? = null, value: String, onValueClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable { onValueClick() }
            .padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            if (description != null) {
                Text(description, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Surface(
            shape = RoundedCornerShape(8.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
            modifier = Modifier.widthIn(min = 60.dp),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.22f)
        ) {
            Text(
                value,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                textAlign = TextAlign.Center,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.primary,
                fontSize = 13.sp
            )
        }
    }
}

@Composable
fun DropdownItem(title: String, currentValue: String, onSelect: (String) -> Unit, colorHex: String? = null) {
    var showDialog by remember { mutableStateOf(false) }
    val isIconSetting = title.contains("biểu tượng")
    val isLineSetting = title.contains("vẽ") || title.contains("ranh giới")

    val previewColorHex = colorHex ?: when {
        title.contains("Hình ảnh") -> "#FF1976D2"
        title.contains("Sự vụ") -> "#FFD32F2F"
        title.contains("Động thực vật") -> "#FF2E7D32"
        title.contains("Tác động TN") -> "#FFFF3D00"
        title.contains("Điểm") -> "#FF7B1FA2"
        else -> "#FF1976D2"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable { showDialog = true }
            .padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(title, fontSize = 13.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
        Surface(
            shape = RoundedCornerShape(8.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.22f)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (isIconSetting) {
                    IconPreview(currentValue, modifier = Modifier.size(20.dp), colorHex = previewColorHex)
                } else if (isLineSetting) {
                    LineStylePreview(currentValue, modifier = Modifier.width(28.dp).height(14.dp), colorHex = previewColorHex)
                }
                Text(
                    currentValue,
                    textAlign = TextAlign.Center,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.primary,
                    fontSize = 13.sp
                )
                Icon(Icons.Default.ArrowDropDown, null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
            }
        }
    }

    if (showDialog) {
        StyleOptionDialog(
            title = title,
            currentValue = currentValue,
            colorHex = previewColorHex,
            isIconSetting = isIconSetting,
            isLineSetting = isLineSetting,
            onSelect = { onSelect(it); showDialog = false },
            onDismiss = { showDialog = false }
        )
    }
}

@Composable
private fun StyleOptionDialog(
    title: String,
    currentValue: String,
    colorHex: String,
    isIconSetting: Boolean,
    isLineSetting: Boolean,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val labelMap = remember {
        mapOf(
            "camera" to "camera (Chụp ảnh hiện trường gắn tọa độ)",
            "photo" to "photo (Ảnh phong cảnh)",
            "gallery" to "gallery (Bộ sưu tập ảnh)",
            "lens" to "lens (Ống kính ngắm)",
            "picture" to "picture (Khung ảnh Polaroid)",
            "pin" to "pin (Ghim vị trí)",
            "flag" to "flag (Cờ hiệu mốc giới)",
            "star" to "star (Ngôi sao mốc chuẩn)",
            "circle" to "circle (Vòng tròn đồng tâm)",
            "tree" to "tree (Cây mốc lâm nghiệp)",
            "a4" to "a4 (Biên bản A4)",
            "note" to "note (Sổ tay tuần tra)",
            "ledger" to "ledger (Khiên kiểm lâm)",
            "report" to "report (Bảng hồ sơ kiểm tra)",
            "contract" to "contract (Búa xử lý vi phạm)",
            "forest" to "forest (Quần thụ rừng)",
            "eco" to "eco (Lá cây rừng)",
            "nature" to "nature (Dấu chân động vật)",
            "grass" to "grass (Mầm cây tái sinh)",
            "warning" to "warning (Tam giác cảnh báo)",
            "fire" to "fire (Ngọn lửa cháy rừng)",
            "alert" to "alert (Sạt lở đất đá)",
            "storm" to "storm (Giông sét / Bão)",
            "flood" to "flood (Lũ quét / Ngập úng)",
            "map_pin" to "map-pin (Bản đồ hiện trạng rừng / Nền)",
            "compass" to "compass (La bàn số / Phương vị thực địa)",
            "crosshair" to "crosshair (Định vị GPS VN-2000/WGS84)",
            "route" to "route (Tuyến tuần tra / Tracklog)",
            "pentagon" to "pentagon (Khoanh vẽ lô rừng / Polygon)",
            "trees" to "trees (Hiện trạng rừng / Phân loại rừng)",
            "sprout" to "sprout (Trồng rừng mới / Tái sinh tự nhiên)",
            "ruler" to "ruler (Đo đếm lâm sinh D1.3, Hvn)",
            "leaf" to "leaf (Thực vật rừng / Lâm sản ngoài gỗ)",
            "paw_print" to "paw-print (Đa dạng sinh học / Động vật hoang dã)",
            "flame" to "flame (Cảnh báo cháy rừng / Hotspot)",
            "shield_alert" to "shield-alert (Báo cáo vi phạm phá rừng, lấn chiếm)",
            "axe" to "axe (Khai thác lâm sản / Tỉa thưa / Thực bì)",
            "binoculars" to "binoculars (Điểm quan sát / Chòi canh lửa)",
            "cloud_off" to "cloud-off (Làm việc ngoại tuyến Offline trong rừng)",
            "cloud_upload" to "cloud-upload (Đồng bộ dữ liệu lên máy chủ)",
            "layers" to "layers (Quản lý lớp bản đồ Tiểu khu / Vệ tinh)",
            "clipboard_list" to "clipboard-list (Biểu mẫu điều tra / Ô tiêu chuẩn OTC)",
            "book_open" to "book-open (Tra cứu văn bản pháp luật lâm nghiệp)",
            "solid" to "solid (Nét liền)",
            "dashed" to "dashed (Nét đứt vừa)",
            "dotted" to "dotted (Nét chấm tròn)",
            "dash_dot" to "dash_dot (Nét gạch chấm)",
            "long_dash" to "long_dash (Nét đứt dài)",
            "Auto" to "Tự động (Auto)",
            "m" to "Mét (m)",
            "km" to "Kilômét (km)",
            "m2" to "Mét vuông (m²)",
            "ha" to "Hecta (ha)"
        )
    }

    val options = when {
        title.contains("mã hóa") -> listOf("TCVN3", "VNI", "Unicode")
        title.contains("chiều dài") || title.contains("độ dài") -> listOf("Auto", "m", "km")
        title.contains("diện tích") -> listOf("Auto", "m2", "ha")
        title.contains("biểu tượng (Hình ảnh)") -> listOf("camera", "photo", "gallery", "lens", "picture", "map_pin", "binoculars")
        title.contains("biểu tượng (Sự vụ)") -> listOf("shield_alert", "axe", "clipboard_list", "book_open", "a4", "note", "ledger", "report", "contract")
        title.contains("biểu tượng (Động thực vật)") -> listOf("trees", "sprout", "leaf", "paw_print", "ruler", "tree", "forest", "eco", "nature", "grass")
        title.contains("biểu tượng (Tác động TN)") -> listOf("flame", "shield_alert", "binoculars", "warning", "fire", "alert", "storm", "flood")
        title.contains("biểu tượng") -> listOf(
            "pin", "map_pin", "compass", "crosshair", "route", "pentagon",
            "trees", "sprout", "ruler", "leaf", "paw_print", "flame",
            "shield_alert", "axe", "camera", "binoculars", "cloud_off",
            "cloud_upload", "layers", "clipboard_list", "book_open",
            "flag", "star", "circle", "tree"
        )
        title.contains("vẽ") || title.contains("ranh giới") -> listOf("solid", "dashed", "dotted", "dash_dot", "long_dash")
        title.contains("Lĩnh vực mặc định") -> listOf("Lâm nghiệp", "Đất đai")
        else -> emptyList()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontWeight = FontWeight.Bold, fontSize = 16.sp) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                options.forEach { opt ->
                    val isSelected = opt == currentValue
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onSelect(opt) },
                        shape = RoundedCornerShape(10.dp),
                        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                        border = BorderStroke(
                            1.dp,
                            if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (isIconSetting) {
                                    IconPreview(opt, modifier = Modifier.size(28.dp), colorHex = colorHex)
                                    Spacer(Modifier.width(12.dp))
                                } else if (isLineSetting) {
                                    LineStylePreview(opt, modifier = Modifier.width(44.dp).height(20.dp), colorHex = colorHex)
                                    Spacer(Modifier.width(12.dp))
                                }
                                Text(
                                    labelMap[opt] ?: opt,
                                    fontSize = 13.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                )
                            }
                            if (isSelected) {
                                Icon(Icons.Default.CheckCircle, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("ĐÓNG") } }
    )
}

@Composable
fun IconPreview(type: String, modifier: Modifier = Modifier, colorHex: String = "#FF1976D2") {
    val bmp = remember(type, colorHex) {
        com.baoverung.app.ui.map.createCustomIconBitmap(type, colorHex, 36)
    }
    Image(
        bitmap = bmp.asImageBitmap(),
        contentDescription = type,
        modifier = modifier
    )
}

@Composable
fun LineStylePreview(style: String, modifier: Modifier = Modifier, colorHex: String? = null) {
    val defaultPrimary = MaterialTheme.colorScheme.primary
    val strokeColor = remember(colorHex, defaultPrimary) {
        if (!colorHex.isNullOrBlank()) {
            try { Color(android.graphics.Color.parseColor(colorHex)) } catch (_: Exception) { defaultPrimary }
        } else defaultPrimary
    }
    Canvas(modifier = modifier) {
        val path = Path()
        path.moveTo(0f, size.height / 2)
        path.lineTo(size.width, size.height / 2)

        val pathEffect = when (style) {
            "dashed" -> PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
            "dotted" -> PathEffect.dashPathEffect(floatArrayOf(3f, 7f), 0f)
            "dash_dot" -> PathEffect.dashPathEffect(floatArrayOf(14f, 6f, 3f, 6f), 0f)
            "long_dash" -> PathEffect.dashPathEffect(floatArrayOf(22f, 8f), 0f)
            else -> null
        }

        drawPath(
            path = path,
            color = strokeColor,
            style = Stroke(width = 4.5f, pathEffect = pathEffect, cap = androidx.compose.ui.graphics.StrokeCap.Round)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColorPickerDialog(
    currentColorHex: String,
    onColorSelected: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = listOf(
        "#FF1976D2", "#FFD32F2F", "#FF388E3C", "#FFFBC02D",
        "#FF7B1FA2", "#FFFF3D00", "#FF2E7D32", "#FF00897B",
        "#FF9C27B0", "#FFE91E63", "#FF000000", "#FF607D8B"
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Chọn màu hiển thị", fontWeight = FontWeight.Bold, fontSize = 16.sp) },
        text = {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                colors.forEach { c ->
                    val isSelected = c.equals(currentColorHex, ignoreCase = true)
                    Surface(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .clickable { onColorSelected(c) },
                        shape = CircleShape,
                        color = Color(android.graphics.Color.parseColor(c)),
                        border = if (isSelected) BorderStroke(3.dp, MaterialTheme.colorScheme.primary)
                        else BorderStroke(1.dp, Color.LightGray)
                    ) {
                        if (isSelected) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.Check, null, tint = Color.White, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("ĐÓNG") } }
    )
}

@Composable
fun ColorItem(title: String, colorHex: String, onColorSelected: (String) -> Unit) {
    var showDialog by remember { mutableStateOf(false) }
    val color = try { Color(android.graphics.Color.parseColor(colorHex)) } catch (e: Exception) { Color.Gray }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable { showDialog = true }
            .padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(title, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        Surface(
            modifier = Modifier.size(32.dp),
            shape = RoundedCornerShape(8.dp),
            color = color,
            border = BorderStroke(2.dp, Color.White),
            shadowElevation = 2.dp
        ) {}
    }

    if (showDialog) {
        ColorPickerDialog(
            currentColorHex = colorHex,
            onColorSelected = { onColorSelected(it); showDialog = false },
            onDismiss = { showDialog = false }
        )
    }
}

fun showNumberDialog(context: android.content.Context, label: String, current: Int, min: Int, max: Int, onConfirm: (Int) -> Unit) {
    val input = android.widget.EditText(context)
    input.inputType = android.text.InputType.TYPE_CLASS_NUMBER
    input.setText(current.toString())
    input.setPadding(48, 32, 48, 32)

    android.app.AlertDialog.Builder(context)
        .setTitle("Chỉnh sửa $label")
        .setMessage("Nhập giá trị từ $min đến $max")
        .setView(input)
        .setPositiveButton("XÁC NHẬN") { dialog, _ ->
            val v = input.text.toString().toIntOrNull() ?: current
            onConfirm(v.coerceIn(min, max))
            dialog.dismiss()
        }
        .setNegativeButton("HỦY", null)
        .show()
}
