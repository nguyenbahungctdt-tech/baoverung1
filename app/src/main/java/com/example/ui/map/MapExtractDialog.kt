package com.baoverung.app.ui.map

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.content.FileProvider
import com.baoverung.app.data.model.GpsPoint
import com.baoverung.app.data.model.UserSession
import com.baoverung.app.gis.CoordinateSystemConverter
import com.baoverung.app.gis.GisAreaCalculator
import com.baoverung.app.util.MapExtractData
import com.baoverung.app.util.MapExtractPdfGenerator
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MapExtractDialog(
    candidate: MapClickCandidate,
    userSession: UserSession,
    activeCoordinateSystem: String,
    centralMeridian: Double = 107.75,
    zoneDegrees: Int = 3,
    provinceName: String = "Lâm Đồng",
    exportDirectory: File,
    onDismiss: () -> Unit,
    onPdfGenerated: (File, MapExtractData) -> Unit = { _, _ -> }
) {
    val context = LocalContext.current

    // Trích xuất điểm hình học từ candidate
    val points: List<GpsPoint> = remember(candidate) {
        when (candidate) {
            is MapClickCandidate.Gis -> candidate.feature.points
            is MapClickCandidate.Polygon -> candidate.poly.points
            is MapClickCandidate.Track -> if (candidate.trk.fullPoints.isNotEmpty()) candidate.trk.fullPoints else candidate.trk.sampledPoints
            is MapClickCandidate.Waypoint -> listOf(GpsPoint(candidate.entity.latitude, candidate.entity.longitude))
            is MapClickCandidate.Patrol -> listOf(GpsPoint(candidate.entity.latitude, candidate.entity.longitude))
            is MapClickCandidate.FloraFauna -> listOf(GpsPoint(candidate.entity.latitude, candidate.entity.longitude))
            is MapClickCandidate.NaturalImpact -> listOf(GpsPoint(candidate.entity.latitude, candidate.entity.longitude))
        }
    }

    // Tính tâm tọa độ (Centroid)
    val centerPt = remember(points) {
        if (points.isNotEmpty()) {
            val avgLat = points.map { it.latitude }.average()
            val avgLon = points.map { it.longitude }.average()
            GpsPoint(avgLat, avgLon)
        } else {
            GpsPoint(0.0, 0.0)
        }
    }

    val activeSys = remember(activeCoordinateSystem, centralMeridian, zoneDegrees, provinceName) {
        CoordinateSystemConverter.getActiveSystem(activeCoordinateSystem, centralMeridian, zoneDegrees, provinceName)
    }

    val centerVn2000 = remember(centerPt, activeSys) {
        CoordinateSystemConverter.fromWgs84(centerPt.latitude, centerPt.longitude, activeSys)
    }

    // Trích xuất thuộc tính
    val attributes: Map<String, String> = remember(candidate) {
        when (candidate) {
            is MapClickCandidate.Gis -> candidate.feature.attributes
            is MapClickCandidate.Polygon -> mapOf("title" to candidate.poly.title, "area" to "${candidate.poly.areaSquareMeters}")
            is MapClickCandidate.Track -> mapOf("title" to candidate.trk.title, "distance" to "${candidate.trk.totalDistanceMeters}")
            is MapClickCandidate.Waypoint -> mapOf("title" to candidate.entity.title, "description" to candidate.entity.description)
            is MapClickCandidate.Patrol -> mapOf("incidentType" to candidate.entity.incidentType, "action" to candidate.entity.onSiteAction, "TK" to candidate.entity.compartment, "Khoanh" to candidate.entity.subCompartment, "Lo" to candidate.entity.plot)
            is MapClickCandidate.FloraFauna -> mapOf("name" to candidate.entity.vietnameseName, "sciName" to candidate.entity.scientificName)
            is MapClickCandidate.NaturalImpact -> mapOf("impactType" to candidate.entity.impactType, "cause" to candidate.entity.cause, "TK" to candidate.entity.compartment, "Khoanh" to candidate.entity.subCompartment, "Lo" to candidate.entity.plot)
        }
    }

    val attributeKeys = remember(attributes) { attributes.keys.toList() }

    // Tự động tìm Lô, Khoảnh, Tiểu khu từ thuộc tính
    val autoLoKey = remember(attributes) {
        attributeKeys.firstOrNull { it.equals("Lo", ignoreCase = true) || it.equals("Lô", ignoreCase = true) || it.contains("Plot", ignoreCase = true) } ?: ""
    }
    val autoLo = remember(attributes, autoLoKey) {
        if (autoLoKey.isNotEmpty()) attributes[autoLoKey] ?: ""
        else attributes["Lo"] ?: attributes["lo"] ?: attributes["LO"] ?: attributes["Lô"] ?: attributes["SubCompartment"] ?: ""
    }
    val autoKhoanh = remember(attributes) {
        attributes["Khoanh"] ?: attributes["khoanh"] ?: attributes["KHOANH"] ?: attributes["Khoảnh"] ?: attributes["Compartment"] ?: ""
    }
    val autoTK = remember(attributes) {
        attributes["TK"] ?: attributes["tk"] ?: attributes["TieuKhu"] ?: attributes["tieukhu"] ?: attributes["Tiểu khu"] ?: attributes["Zone"] ?: ""
    }
    val autoForestOwner = remember(attributes) {
        attributes["ChuRung"] ?: attributes["churung"] ?: attributes["Chủ rừng"] ?: attributes["Owner"] ?: ""
    }
    val autoLocation = remember(attributes) {
        attributes["Xa"] ?: attributes["DiaDanh"] ?: attributes["Huyen"] ?: ""
    }

    val autoTitle = remember(candidate, autoLo) {
        val baseName = when (candidate) {
            is MapClickCandidate.Gis -> if (autoLo.isNotBlank()) "LÔ $autoLo (${candidate.layerName})" else candidate.layerName
            is MapClickCandidate.Polygon -> candidate.poly.title
            is MapClickCandidate.Track -> candidate.trk.title
            is MapClickCandidate.Waypoint -> candidate.entity.title
            else -> "Đối tượng thực địa"
        }
        "SƠ ĐỒ TRÍCH LỤC BẢN ĐỒ - $baseName"
    }

    // Tính diện tích và chu vi
    val areaSqMeters = remember(points) {
        if (points.size >= 3) GisAreaCalculator.calculatePolygonArea(points) else 0.0
    }
    val perimeterMeters = remember(points) {
        if (points.size >= 3) GisAreaCalculator.calculatePolygonPerimeter(points) else if (points.size >= 2) GisAreaCalculator.calculatePathLength(points) else 0.0
    }
    val areaHa = remember(areaSqMeters) { areaSqMeters / 10000.0 }
    val areaFormatted = remember(areaHa, areaSqMeters) {
        if (areaHa >= 0.01) String.format(Locale.US, "%.2f ha", areaHa) else "${areaSqMeters.toLong()} m²"
    }

    // State các tab: 0 = Tự động, 1 = Tùy chọn
    var selectedTab by remember { mutableIntStateOf(0) }

    // --- CẤU HÌNH CHUNG ---
    // Khổ giấy A4: true = Khổ ngang, false = Khổ dọc
    var isLandscape by remember { mutableStateOf(true) }
    // Tỷ lệ trích lục: 500, 1000, 2000, 5000 (mặc định 2000)
    var selectedScale by remember { mutableIntStateOf(2000) }

    // --- STATE CHẾ ĐỘ TỰ ĐỘNG ---
    // Nhãn hiển thị tự động: theo kiểu đơn chọn cột
    var autoLabelColumn by remember(attributeKeys, autoLoKey) {
        mutableStateOf(if (autoLoKey.isNotEmpty()) autoLoKey else (attributeKeys.firstOrNull() ?: ""))
    }
    // 5 dòng theo cột bất kỳ theo bảng thuộc tính (mặc định gợi ý hoặc rỗng)
    val defaultAutoRows = remember(attributeKeys) {
        val remaining = attributeKeys.filter { it != autoLoKey }
        List(5) { i -> if (i < remaining.size) remaining[i] else "" }
    }
    var autoRowCol0 by remember { mutableStateOf(defaultAutoRows[0]) }
    var autoRowCol1 by remember { mutableStateOf(defaultAutoRows[1]) }
    var autoRowCol2 by remember { mutableStateOf(defaultAutoRows[2]) }
    var autoRowCol3 by remember { mutableStateOf(defaultAutoRows[3]) }
    var autoRowCol4 by remember { mutableStateOf(defaultAutoRows[4]) }

    // --- STATE CHẾ ĐỘ TÙY CHỌN ---
    var customTitle by remember { mutableStateOf(autoTitle) }
    var customInfoTableTitle by remember { mutableStateOf("THÔNG TIN LÔ") }

    // Nhãn trên bản đồ tùy chọn: 0 = Nhãn đơn, 1 = Nhãn kép phân số
    var customLabelMode by remember { mutableIntStateOf(1) } // Mặc định nhãn kép phân số cho tùy chọn
    var customSingleLabelSourceByCol by remember { mutableStateOf(autoLoKey.isNotEmpty()) }
    var customSingleLabelCol by remember { mutableStateOf(if (autoLoKey.isNotEmpty()) autoLoKey else (attributeKeys.firstOrNull() ?: "")) }
    var customSingleLabelText by remember { mutableStateOf(if (autoLo.isNotBlank()) "Lô $autoLo" else "Lô đối tượng") }

    // Tử số và mẫu số phân số
    val defaultNumerator = remember(autoLo, autoKhoanh, autoTK) {
        buildString {
            append(if (autoLo.isNotBlank()) "Lô $autoLo" else "Lô đối tượng")
            if (autoKhoanh.isNotBlank()) append(" - K.$autoKhoanh")
            if (autoTK.isNotBlank()) append(" - TK.$autoTK")
        }
    }
    var numeratorSourceByCol by remember { mutableStateOf(false) }
    var numeratorCol by remember { mutableStateOf(attributeKeys.firstOrNull() ?: "") }
    var numeratorText by remember { mutableStateOf(defaultNumerator) }

    var denominatorSourceByCol by remember { mutableStateOf(false) }
    var denominatorCol by remember { mutableStateOf(attributeKeys.firstOrNull() ?: "") }
    var denominatorText by remember { mutableStateOf(areaFormatted) }

    // Số hiệu Lô: chọn cột hay tự nhập
    var loSourceByCol by remember { mutableStateOf(autoLoKey.isNotEmpty()) }
    var loColSelected by remember { mutableStateOf(if (autoLoKey.isNotEmpty()) autoLoKey else (attributeKeys.firstOrNull() ?: "")) }
    var loInputText by remember { mutableStateOf(autoLo) }

    var khoanhInput by remember { mutableStateOf(autoKhoanh) }
    var tkInput by remember { mutableStateOf(autoTK) }
    var forestOwnerInput by remember { mutableStateOf(autoForestOwner) }
    var locationInput by remember { mutableStateOf(autoLocation) }

    // 5 dòng tùy chọn (Hiện/Ẩn, Nguồn: Cột hay Tự nhập, Label, Value)
    class CustomRowState(
        val enabled: MutableState<Boolean>,
        val isColumnSource: MutableState<Boolean>,
        val selectedCol: MutableState<String>,
        val customLabel: MutableState<String>,
        val customVal: MutableState<String>
    )

    val customRows = remember {
        listOf(
            CustomRowState(mutableStateOf(true), mutableStateOf(false), mutableStateOf(attributeKeys.getOrNull(0) ?: ""), mutableStateOf("Trạng thái rừng"), mutableStateOf("")),
            CustomRowState(mutableStateOf(true), mutableStateOf(false), mutableStateOf(attributeKeys.getOrNull(1) ?: ""), mutableStateOf("Loài cây / Quy hoạch"), mutableStateOf("")),
            CustomRowState(mutableStateOf(true), mutableStateOf(false), mutableStateOf(attributeKeys.getOrNull(2) ?: ""), mutableStateOf("Mục đích sử dụng"), mutableStateOf("")),
            CustomRowState(mutableStateOf(false), mutableStateOf(false), mutableStateOf(attributeKeys.getOrNull(3) ?: ""), mutableStateOf("Dòng ghi chú 4"), mutableStateOf("")),
            CustomRowState(mutableStateOf(false), mutableStateOf(false), mutableStateOf(attributeKeys.getOrNull(4) ?: ""), mutableStateOf("Dòng ghi chú 5"), mutableStateOf(""))
        )
    }

    // Ghi chú chân bản đồ
    var officerInput by remember { mutableStateOf(userSession.effectiveName()) }
    var departmentInput by remember { mutableStateOf(userSession.effectiveDepartment()) }
    var unitInput by remember { mutableStateOf(userSession.effectiveUnit()) }

    // Chữ ký vẽ nét trực tiếp trên màn hình cho bản vẽ Trích lục
    var creatorSignaturePath by remember { mutableStateOf("") }
    var deptHeadSignaturePath by remember { mutableStateOf("") }
    var leaderSignaturePath by remember { mutableStateOf("") }

    // Dialog kết quả xuất file thành công
    var generatedPdfFile by remember { mutableStateOf<File?>(null) }
    var showSuccessDialog by remember { mutableStateOf(false) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth(0.98f)
                .fillMaxHeight(0.94f)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp)
            ) {
                // Header Dialog
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        Icons.Default.Map,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "TRÍCH LỤC SƠ ĐỒ BẢN ĐỒ",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Đóng", tint = Color.Gray)
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Tabs: Chế độ Tự động (0) vs Tùy chọn (1)
                TabRow(
                    selectedTabIndex = selectedTab,
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        text = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.AutoMode, null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Tự động (Chuẩn)", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        text = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Tune, null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Tùy chọn chi tiết", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Form cuộn nội dung
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                ) {
                    // --- MỤC 1: CẤU HÌNH KHỔ GIẤY VÀ TỶ LỆ ---
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(
                                text = "KHỔ GIẤY A4 & TỶ LỆ TRÍCH LỤC:",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.height(6.dp))

                            // Khổ giấy A4 (Ngang / Dọc)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                FilterChip(
                                    selected = isLandscape,
                                    onClick = { isLandscape = true },
                                    label = { Text("Khổ Ngang (A4)", fontSize = 11.sp, fontWeight = FontWeight.SemiBold) },
                                    leadingIcon = if (isLandscape) { { Icon(Icons.Default.Check, null, modifier = Modifier.size(14.dp)) } } else null
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                FilterChip(
                                    selected = !isLandscape,
                                    onClick = { isLandscape = false },
                                    label = { Text("Khổ Dọc (A4)", fontSize = 11.sp, fontWeight = FontWeight.SemiBold) },
                                    leadingIcon = if (!isLandscape) { { Icon(Icons.Default.Check, null, modifier = Modifier.size(14.dp)) } } else null
                                )
                            }

                            Spacer(modifier = Modifier.height(6.dp))

                            // Tỷ lệ trích lục
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(500, 1000, 2000, 5000).forEach { sc ->
                                    FilterChip(
                                        selected = selectedScale == sc,
                                        onClick = { selectedScale = sc },
                                        label = { Text("1:$sc", fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                                        leadingIcon = if (selectedScale == sc) { { Icon(Icons.Default.Check, null, modifier = Modifier.size(13.dp)) } } else null,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    if (selectedTab == 0) {
                        // ==========================================
                        // --- CHẾ ĐỘ 0: TỰ ĐỘNG (CHUẨN HÓA) ---
                        // ==========================================
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.2f)),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    text = "THÔNG TIN ĐỐI TƯỢNG TỰ ĐỘNG",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text("• Tiêu đề: $autoTitle", fontSize = 11.sp)
                                Text("• Vị trí tâm (VN-2000): X = ${String.format(Locale.US, "%.2f", centerVn2000.first)}, Y = ${String.format(Locale.US, "%.2f", centerVn2000.second)}", fontSize = 11.sp)
                                Text("• Lô: ${autoLo.ifBlank { "--" }} | Khoảnh: ${autoKhoanh.ifBlank { "--" }} | Tiểu khu: ${autoTK.ifBlank { "--" }}", fontSize = 11.sp)
                                Text("• Diện tích: $areaFormatted | Chu vi: ${perimeterMeters.toLong()} m", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // CHỌN NHÃN HIỂN THỊ TRÊN BẢN ĐỒ: THEO KIỂU ĐƠN CHỌN CỘT
                        Text(
                            text = "NHÃN TRÊN BẢN ĐỒ (KIỂU ĐƠN CHỌN CỘT):",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(4.dp))

                        if (attributeKeys.isNotEmpty()) {
                            var expandedLabelDrop by remember { mutableStateOf(false) }
                            Box(modifier = Modifier.fillMaxWidth()) {
                                OutlinedButton(
                                    onClick = { expandedLabelDrop = true },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        val displayVal = attributes[autoLabelColumn] ?: ""
                                        Text(
                                            text = if (autoLabelColumn.isNotBlank()) "Cột: $autoLabelColumn ($displayVal)" else "Chọn cột thuộc tính làm nhãn",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                        Icon(Icons.Default.ArrowDropDown, null)
                                    }
                                }
                                DropdownMenu(
                                    expanded = expandedLabelDrop,
                                    onDismissRequest = { expandedLabelDrop = false }
                                ) {
                                    attributeKeys.forEach { colKey ->
                                        DropdownMenuItem(
                                            text = { Text("$colKey: ${attributes[colKey]}", fontSize = 12.sp) },
                                            onClick = {
                                                autoLabelColumn = colKey
                                                expandedLabelDrop = false
                                            }
                                        )
                                    }
                                }
                            }
                        } else {
                            Text("• Nhãn tự động theo tên Lô: ${autoLo.ifBlank { "Lô đối tượng" }}", fontSize = 11.sp, color = Color.Gray)
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        // BẢNG THÔNG TIN LÔ (LỰA CHỌN THÊM 5 DÒNG THEO CỘT BẤT KỲ)
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = "BẢNG THÔNG TIN LÔ",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("(Kèm tối đa 5 dòng theo cột thuộc tính, hoặc bỏ qua)", fontSize = 10.sp, color = Color.Gray)
                                }

                                Spacer(modifier = Modifier.height(6.dp))

                                val autoRowCols = listOf(
                                    autoRowCol0 to { v: String -> autoRowCol0 = v },
                                    autoRowCol1 to { v: String -> autoRowCol1 = v },
                                    autoRowCol2 to { v: String -> autoRowCol2 = v },
                                    autoRowCol3 to { v: String -> autoRowCol3 = v },
                                    autoRowCol4 to { v: String -> autoRowCol4 = v }
                                )

                                autoRowCols.forEachIndexed { idx, (currentCol, setCol) ->
                                    var expandedRowDrop by remember { mutableStateOf(false) }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)
                                    ) {
                                        Text("Dòng ${idx + 1}:", fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(48.dp))
                                        Box(modifier = Modifier.weight(1f)) {
                                            OutlinedButton(
                                                onClick = { expandedRowDrop = true },
                                                modifier = Modifier.fillMaxWidth().height(36.dp),
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                                shape = RoundedCornerShape(4.dp)
                                            ) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    val previewVal = if (currentCol.isNotBlank()) attributes[currentCol] ?: "" else ""
                                                    Text(
                                                        text = if (currentCol.isNotBlank()) "$currentCol: $previewVal" else "-- [Bỏ qua dòng này] --",
                                                        fontSize = 10.sp,
                                                        color = if (currentCol.isNotBlank()) MaterialTheme.colorScheme.onSurface else Color.Gray
                                                    )
                                                    Icon(Icons.Default.ArrowDropDown, null, modifier = Modifier.size(16.dp))
                                                }
                                            }
                                            DropdownMenu(
                                                expanded = expandedRowDrop,
                                                onDismissRequest = { expandedRowDrop = false }
                                            ) {
                                                DropdownMenuItem(
                                                    text = { Text("-- [Bỏ qua dòng này] --", fontSize = 11.sp, color = Color.Gray) },
                                                    onClick = {
                                                        setCol("")
                                                        expandedRowDrop = false
                                                    }
                                                )
                                                attributeKeys.forEach { colKey ->
                                                    DropdownMenuItem(
                                                        text = { Text("$colKey: ${attributes[colKey]}", fontSize = 11.sp) },
                                                        onClick = {
                                                            setCol(colKey)
                                                            expandedRowDrop = false
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                    } else {
                        // ==========================================
                        // --- CHẾ ĐỘ 1: TÙY CHỌN CHI TIẾT ---
                        // ==========================================
                        OutlinedTextField(
                            value = customTitle,
                            onValueChange = { customTitle = it },
                            label = { Text("Tiêu đề sơ đồ trích lục", fontSize = 11.sp) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        OutlinedTextField(
                            value = customInfoTableTitle,
                            onValueChange = { customInfoTableTitle = it },
                            label = { Text("Tiêu đề bảng thuộc tính (Mặc định: THÔNG TIN LÔ)", fontSize = 11.sp) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        // CHỌN CHẾ ĐỘ NHÃN: ĐƠN HOẶC KÉP PHÂN SỐ
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    text = "CHẾ ĐỘ HIỂN THỊ NHÃN TRÊN BẢN ĐỒ:",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    FilterChip(
                                        selected = customLabelMode == 0,
                                        onClick = { customLabelMode = 0 },
                                        label = { Text("Kiểu đơn", fontSize = 11.sp) },
                                        leadingIcon = if (customLabelMode == 0) { { Icon(Icons.Default.Check, null, modifier = Modifier.size(14.dp)) } } else null
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    FilterChip(
                                        selected = customLabelMode == 1,
                                        onClick = { customLabelMode = 1 },
                                        label = { Text("Kiểu kép phân số (Tử / Mẫu)", fontSize = 11.sp) },
                                        leadingIcon = if (customLabelMode == 1) { { Icon(Icons.Default.Check, null, modifier = Modifier.size(14.dp)) } } else null
                                    )
                                }

                                Spacer(modifier = Modifier.height(6.dp))

                                if (customLabelMode == 0) {
                                    // CẤU HÌNH NHÃN ĐƠN
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text("Nguồn nhãn:", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        RadioButton(
                                            selected = customSingleLabelSourceByCol,
                                            onClick = { customSingleLabelSourceByCol = true }
                                        )
                                        Text("Từ cột", fontSize = 11.sp)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        RadioButton(
                                            selected = !customSingleLabelSourceByCol,
                                            onClick = { customSingleLabelSourceByCol = false }
                                        )
                                        Text("Tự nhập", fontSize = 11.sp)
                                    }

                                    if (customSingleLabelSourceByCol && attributeKeys.isNotEmpty()) {
                                        var expandedSingleDrop by remember { mutableStateOf(false) }
                                        Box(modifier = Modifier.fillMaxWidth()) {
                                            OutlinedButton(
                                                onClick = { expandedSingleDrop = true },
                                                modifier = Modifier.fillMaxWidth().height(38.dp)
                                            ) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text("Cột: $customSingleLabelCol (${attributes[customSingleLabelCol] ?: ""})", fontSize = 11.sp)
                                                    Icon(Icons.Default.ArrowDropDown, null)
                                                }
                                            }
                                            DropdownMenu(
                                                expanded = expandedSingleDrop,
                                                onDismissRequest = { expandedSingleDrop = false }
                                            ) {
                                                attributeKeys.forEach { colKey ->
                                                    DropdownMenuItem(
                                                        text = { Text("$colKey: ${attributes[colKey]}", fontSize = 11.sp) },
                                                        onClick = {
                                                            customSingleLabelCol = colKey
                                                            expandedSingleDrop = false
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                    } else {
                                        OutlinedTextField(
                                            value = customSingleLabelText,
                                            onValueChange = { customSingleLabelText = it },
                                            label = { Text("Nội dung nhãn đơn", fontSize = 10.sp) },
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                } else {
                                    // CẤU HÌNH NHÃN KÉP PHÂN SỐ
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        // Tử số
                                        Text("• Tử số phân số (ở trên gạch ngang):", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            RadioButton(selected = !numeratorSourceByCol, onClick = { numeratorSourceByCol = false })
                                            Text("Tự nhập", fontSize = 10.sp)
                                            Spacer(modifier = Modifier.width(6.dp))
                                            RadioButton(selected = numeratorSourceByCol, onClick = { numeratorSourceByCol = true })
                                            Text("Theo cột", fontSize = 10.sp)
                                        }
                                        if (numeratorSourceByCol && attributeKeys.isNotEmpty()) {
                                            var expNumDrop by remember { mutableStateOf(false) }
                                            Box(modifier = Modifier.fillMaxWidth()) {
                                                OutlinedButton(onClick = { expNumDrop = true }, modifier = Modifier.fillMaxWidth().height(34.dp)) {
                                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                        Text("Cột: $numeratorCol (${attributes[numeratorCol] ?: ""})", fontSize = 10.sp)
                                                        Icon(Icons.Default.ArrowDropDown, null)
                                                    }
                                                }
                                                DropdownMenu(expanded = expNumDrop, onDismissRequest = { expNumDrop = false }) {
                                                    attributeKeys.forEach { colKey ->
                                                        DropdownMenuItem(text = { Text("$colKey: ${attributes[colKey]}", fontSize = 11.sp) }, onClick = { numeratorCol = colKey; expNumDrop = false })
                                                    }
                                                }
                                            }
                                        } else {
                                            OutlinedTextField(
                                                value = numeratorText,
                                                onValueChange = { numeratorText = it },
                                                label = { Text("Nhập tử số (VD: Lô 1 - K2 - TK10)", fontSize = 10.sp) },
                                                singleLine = true,
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        }

                                        Spacer(modifier = Modifier.height(2.dp))

                                        // Mẫu số
                                        Text("• Mẫu số phân số (ở dưới gạch ngang):", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            RadioButton(selected = !denominatorSourceByCol, onClick = { denominatorSourceByCol = false })
                                            Text("Tự nhập", fontSize = 10.sp)
                                            Spacer(modifier = Modifier.width(6.dp))
                                            RadioButton(selected = denominatorSourceByCol, onClick = { denominatorSourceByCol = true })
                                            Text("Theo cột", fontSize = 10.sp)
                                        }
                                        if (denominatorSourceByCol && attributeKeys.isNotEmpty()) {
                                            var expDenDrop by remember { mutableStateOf(false) }
                                            Box(modifier = Modifier.fillMaxWidth()) {
                                                OutlinedButton(onClick = { expDenDrop = true }, modifier = Modifier.fillMaxWidth().height(34.dp)) {
                                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                        Text("Cột: $denominatorCol (${attributes[denominatorCol] ?: ""})", fontSize = 10.sp)
                                                        Icon(Icons.Default.ArrowDropDown, null)
                                                    }
                                                }
                                                DropdownMenu(expanded = expDenDrop, onDismissRequest = { expDenDrop = false }) {
                                                    attributeKeys.forEach { colKey ->
                                                        DropdownMenuItem(text = { Text("$colKey: ${attributes[colKey]}", fontSize = 11.sp) }, onClick = { denominatorCol = colKey; expDenDrop = false })
                                                    }
                                                }
                                            }
                                        } else {
                                            OutlinedTextField(
                                                value = denominatorText,
                                                onValueChange = { denominatorText = it },
                                                label = { Text("Nhập mẫu số (VD: Diện tích ha / m²)", fontSize = 10.sp) },
                                                singleLine = true,
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        }

                                        // Hộp xem trước nhãn phân số
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(top = 4.dp)
                                                .background(Color(0xFFE8F5E9), RoundedCornerShape(4.dp))
                                                .border(1.dp, Color(0xFF2E7D32), RoundedCornerShape(4.dp))
                                                .padding(6.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                val effNum = if (numeratorSourceByCol) attributes[numeratorCol] ?: "" else numeratorText
                                                val effDen = if (denominatorSourceByCol) attributes[denominatorCol] ?: "" else denominatorText
                                                Text(effNum.ifBlank { "Tử số" }, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1B5E20))
                                                Divider(color = Color(0xFF2E7D32), thickness = 1.dp, modifier = Modifier.width(120.dp).padding(vertical = 2.dp))
                                                Text(effDen.ifBlank { "Mẫu số" }, fontSize = 10.sp, color = Color(0xFF1B5E20))
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // SỐ HIỆU LÔ, KHOẢNH, TIỂU KHU
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text("SỐ HIỆU LÔ, KHOẢNH, TIỂU KHU:", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                Spacer(modifier = Modifier.height(4.dp))

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("Lô:", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(36.dp))
                                    RadioButton(selected = loSourceByCol, onClick = { loSourceByCol = true })
                                    Text("Theo cột", fontSize = 10.sp)
                                    Spacer(modifier = Modifier.width(4.dp))
                                    RadioButton(selected = !loSourceByCol, onClick = { loSourceByCol = false })
                                    Text("Nhập tay", fontSize = 10.sp)
                                }
                                if (loSourceByCol && attributeKeys.isNotEmpty()) {
                                    var expLoDrop by remember { mutableStateOf(false) }
                                    Box(modifier = Modifier.fillMaxWidth()) {
                                        OutlinedButton(onClick = { expLoDrop = true }, modifier = Modifier.fillMaxWidth().height(36.dp)) {
                                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                Text("Cột Lô: $loColSelected (${attributes[loColSelected] ?: ""})", fontSize = 10.sp)
                                                Icon(Icons.Default.ArrowDropDown, null)
                                            }
                                        }
                                        DropdownMenu(expanded = expLoDrop, onDismissRequest = { expLoDrop = false }) {
                                            attributeKeys.forEach { colKey ->
                                                DropdownMenuItem(text = { Text("$colKey: ${attributes[colKey]}", fontSize = 11.sp) }, onClick = { loColSelected = colKey; expLoDrop = false })
                                            }
                                        }
                                    }
                                } else {
                                    OutlinedTextField(
                                        value = loInputText,
                                        onValueChange = { loInputText = it },
                                        label = { Text("Số hiệu Lô", fontSize = 10.sp) },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }

                                Spacer(modifier = Modifier.height(4.dp))

                                Row(modifier = Modifier.fillMaxWidth()) {
                                    OutlinedTextField(
                                        value = khoanhInput,
                                        onValueChange = { khoanhInput = it },
                                        label = { Text("Khoảnh", fontSize = 10.sp) },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    OutlinedTextField(
                                        value = tkInput,
                                        onValueChange = { tkInput = it },
                                        label = { Text("Tiểu khu", fontSize = 10.sp) },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                }

                                Spacer(modifier = Modifier.height(4.dp))

                                OutlinedTextField(
                                    value = forestOwnerInput,
                                    onValueChange = { forestOwnerInput = it },
                                    label = { Text("Chủ rừng / Đơn vị quản lý", fontSize = 10.sp) },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )

                                Spacer(modifier = Modifier.height(4.dp))

                                OutlinedTextField(
                                    value = locationInput,
                                    onValueChange = { locationInput = it },
                                    label = { Text("Địa danh hành chính (Xã, Huyện, Tỉnh)", fontSize = 10.sp) },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // 5 DÒNG CHI TIẾT TÙY CHỌN (BẬT/TẮT DÒNG, CHỌN NGUỒN HOẶC NHẬP TAY)
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    text = "5 DÒNG CHI TIẾT BẢNG THUỘC TÍNH:",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.height(4.dp))

                                customRows.forEachIndexed { idx, rowState ->
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 4.dp)
                                            .background(if (rowState.enabled.value) MaterialTheme.colorScheme.surface else Color.Transparent, RoundedCornerShape(6.dp))
                                            .border(0.5.dp, if (rowState.enabled.value) MaterialTheme.colorScheme.outlineVariant else Color.Transparent, RoundedCornerShape(6.dp))
                                            .padding(6.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Checkbox(
                                                checked = rowState.enabled.value,
                                                onCheckedChange = { rowState.enabled.value = it },
                                                modifier = Modifier.size(24.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = "Dòng ${idx + 1}",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (rowState.enabled.value) MaterialTheme.colorScheme.primary else Color.Gray
                                            )
                                            Spacer(modifier = Modifier.weight(1f))
                                            if (rowState.enabled.value) {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    RadioButton(
                                                        selected = rowState.isColumnSource.value,
                                                        onClick = { rowState.isColumnSource.value = true }
                                                    )
                                                    Text("Theo cột", fontSize = 10.sp)
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    RadioButton(
                                                        selected = !rowState.isColumnSource.value,
                                                        onClick = { rowState.isColumnSource.value = false }
                                                    )
                                                    Text("Tự nhập", fontSize = 10.sp)
                                                }
                                            }
                                        }

                                        if (rowState.enabled.value) {
                                            Spacer(modifier = Modifier.height(4.dp))
                                            if (rowState.isColumnSource.value && attributeKeys.isNotEmpty()) {
                                                var expRowDrop by remember { mutableStateOf(false) }
                                                Box(modifier = Modifier.fillMaxWidth()) {
                                                    OutlinedButton(onClick = { expRowDrop = true }, modifier = Modifier.fillMaxWidth().height(34.dp)) {
                                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                            val k = rowState.selectedCol.value
                                                            Text(if (k.isNotBlank()) "$k: ${attributes[k] ?: ""}" else "Chọn cột thuộc tính", fontSize = 10.sp)
                                                            Icon(Icons.Default.ArrowDropDown, null)
                                                        }
                                                    }
                                                    DropdownMenu(expanded = expRowDrop, onDismissRequest = { expRowDrop = false }) {
                                                        attributeKeys.forEach { colKey ->
                                                            DropdownMenuItem(
                                                                text = { Text("$colKey: ${attributes[colKey]}", fontSize = 11.sp) },
                                                                onClick = {
                                                                    rowState.selectedCol.value = colKey
                                                                    expRowDrop = false
                                                                }
                                                            )
                                                        }
                                                    }
                                                }
                                            } else {
                                                Row(modifier = Modifier.fillMaxWidth()) {
                                                    OutlinedTextField(
                                                        value = rowState.customLabel.value,
                                                        onValueChange = { rowState.customLabel.value = it },
                                                        label = { Text("Tiêu đề", fontSize = 9.sp) },
                                                        singleLine = true,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    OutlinedTextField(
                                                        value = rowState.customVal.value,
                                                        onValueChange = { rowState.customVal.value = it },
                                                        label = { Text("Giá trị", fontSize = 9.sp) },
                                                        singleLine = true,
                                                        modifier = Modifier.weight(1.4f)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // GHI CHÚ CHÂN BẢN ĐỒ
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(
                                text = "THÔNG TIN GHI CHÚ CHÂN BẢN ĐỒ:",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.height(4.dp))

                            Row(modifier = Modifier.fillMaxWidth()) {
                                OutlinedTextField(
                                    value = officerInput,
                                    onValueChange = { officerInput = it },
                                    label = { Text("Cán bộ trích lục", fontSize = 10.sp) },
                                    singleLine = true,
                                    modifier = Modifier.weight(1.2f)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                OutlinedTextField(
                                    value = departmentInput,
                                    onValueChange = { departmentInput = it },
                                    label = { Text("Bộ phận", fontSize = 10.sp) },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            Spacer(modifier = Modifier.height(4.dp))

                            OutlinedTextField(
                                value = unitInput,
                                onValueChange = { unitInput = it },
                                label = { Text("Đơn vị (Hạt KL / Ban QLR)", fontSize = 10.sp) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )

                            Spacer(modifier = Modifier.height(4.dp))

                            Text(
                                text = "• Hệ chiếu: ${activeSys.name} (KTT: ${activeSys.centralMeridian}° - Múi ${activeSys.zoneDegrees}°)",
                                fontSize = 10.sp,
                                color = Color.Gray
                            )
                            val todayFmt = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date())
                            Text(
                                text = "• Thời điểm xuất sơ đồ: $todayFmt",
                                fontSize = 10.sp,
                                color = Color.Gray
                            )
                        }
                    }

                    // KHỐI CHỮ KÝ TRÍCH LỤC (VẼ NÉT TRỰC TIẾP TRÊN MÀN HÌNH)
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.28f)),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "CHỮ KÝ TRÍCH LỤC (VẼ NÉT TRÊN MÀN HÌNH):",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            com.baoverung.app.ui.components.SignaturePadField(
                                title = "NGƯỜI TRÍCH LỤC",
                                signerName = officerInput,
                                signaturePath = creatorSignaturePath,
                                filePrefix = "extract_creator",
                                onSignatureChanged = { creatorSignaturePath = it }
                            )
                            com.baoverung.app.ui.components.SignaturePadField(
                                title = "PHỤ TRÁCH BỘ PHẬN",
                                signaturePath = deptHeadSignaturePath,
                                filePrefix = "extract_dept",
                                onSignatureChanged = { deptHeadSignaturePath = it }
                            )
                            com.baoverung.app.ui.components.SignaturePadField(
                                title = "LÃNH ĐẠO ĐƠN VỊ",
                                subtitle = "(Ký, đóng dấu)",
                                signaturePath = leaderSignaturePath,
                                filePrefix = "extract_leader",
                                onSignatureChanged = { leaderSignaturePath = it }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // NÚT HỦY & NÚT XUẤT SƠ ĐỒ
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.height(40.dp)
                    ) {
                        Text("HỦY BỎ", fontSize = 12.sp)
                    }

                    Spacer(modifier = Modifier.width(10.dp))

                    Button(
                        onClick = {
                            val activeTitle = if (selectedTab == 0) autoTitle else customTitle.ifBlank { autoTitle }
                            val activeLo = if (selectedTab == 0) autoLo else {
                                if (loSourceByCol) attributes[loColSelected] ?: autoLo else loInputText.ifBlank { autoLo }
                            }
                            val activeKhoanh = if (selectedTab == 0) autoKhoanh else khoanhInput
                            val activeTK = if (selectedTab == 0) autoTK else tkInput
                            val activeForestOwner = if (selectedTab == 0) autoForestOwner else forestOwnerInput
                            val activeLoc = if (selectedTab == 0) autoLocation else locationInput
                            val infoTitle = if (selectedTab == 0) "THÔNG TIN LÔ" else customInfoTableTitle.ifBlank { "THÔNG TIN LÔ" }

                            // Chuẩn bị nhãn
                            val activeLabelMode = if (selectedTab == 0) {
                                MapExtractPdfGenerator.LABEL_SINGLE
                            } else {
                                if (customLabelMode == 1) MapExtractPdfGenerator.LABEL_FRACTION else MapExtractPdfGenerator.LABEL_SINGLE
                            }

                            val singleText = if (selectedTab == 0) {
                                if (autoLabelColumn.isNotBlank()) attributes[autoLabelColumn] ?: autoLo else autoLo
                            } else {
                                if (customSingleLabelSourceByCol) attributes[customSingleLabelCol] ?: customSingleLabelText else customSingleLabelText
                            }

                            val fracNum = if (selectedTab == 1 && customLabelMode == 1) {
                                if (numeratorSourceByCol) attributes[numeratorCol] ?: numeratorText else numeratorText
                            } else ""

                            val fracDen = if (selectedTab == 1 && customLabelMode == 1) {
                                if (denominatorSourceByCol) attributes[denominatorCol] ?: denominatorText else denominatorText
                            } else ""

                            // Chuẩn bị 5 dòng tùy chọn
                            val exportRows = mutableListOf<Pair<String, String>>()
                            if (selectedTab == 0) {
                                val selectedCols = listOf(autoRowCol0, autoRowCol1, autoRowCol2, autoRowCol3, autoRowCol4).filter { it.isNotBlank() }
                                selectedCols.forEach { colKey ->
                                    val valStr = attributes[colKey] ?: ""
                                    exportRows.add(colKey to valStr)
                                }
                            } else {
                                customRows.forEach { r ->
                                    if (r.enabled.value) {
                                        if (r.isColumnSource.value && r.selectedCol.value.isNotBlank()) {
                                            val col = r.selectedCol.value
                                            exportRows.add(col to (attributes[col] ?: ""))
                                        } else if (r.customLabel.value.isNotBlank()) {
                                            exportRows.add(r.customLabel.value to r.customVal.value)
                                        }
                                    }
                                }
                            }

                            val extractData = MapExtractData(
                                title = activeTitle,
                                objectName = when (candidate) {
                                    is MapClickCandidate.Gis -> candidate.layerName
                                    is MapClickCandidate.Polygon -> candidate.poly.title
                                    is MapClickCandidate.Track -> candidate.trk.title
                                    is MapClickCandidate.Waypoint -> candidate.entity.title
                                    else -> "Đối tượng"
                                },
                                subCompartment = activeLo,
                                compartment = activeKhoanh,
                                subZone = activeTK,
                                forestOwner = activeForestOwner,
                                administrativeLocation = activeLoc,
                                centerWgs84 = centerPt,
                                centerVn2000 = centerVn2000,
                                points = points,
                                scale = selectedScale,
                                isLandscape = isLandscape,
                                labelMode = activeLabelMode,
                                labelSingleText = singleText,
                                labelFractionNumerator = fracNum,
                                labelFractionDenominator = fracDen,
                                infoTableTitle = infoTitle,
                                customInfoRows = exportRows,
                                officerName = officerInput,
                                department = departmentInput,
                                unit = unitInput,
                                timestamp = System.currentTimeMillis(),
                                coordinateSystemId = activeCoordinateSystem,
                                centralMeridian = centralMeridian,
                                zoneDegrees = zoneDegrees,
                                provinceName = provinceName,
                                coordinateSystemName = activeSys.name,
                                areaSquareMeters = areaSqMeters,
                                perimeterMeters = perimeterMeters,
                                attributes = attributes,
                                creatorSignaturePath = creatorSignaturePath,
                                departmentHeadSignaturePath = deptHeadSignaturePath,
                                leaderSignaturePath = leaderSignaturePath
                            )

                            val rawNormalized = java.text.Normalizer.normalize(activeTitle, java.text.Normalizer.Form.NFD)
                                .replace("\\p{InCombiningDiacriticalMarks}+".toRegex(), "")
                                .replace("đ", "d").replace("Đ", "D")
                            val safeTitle = rawNormalized.replace("[^a-zA-Z0-9_-]+".toRegex(), "_").trim('_').take(30).ifBlank { "TrichLuc" }
                            val cleanOfficer = com.baoverung.app.util.ReportNamingHelper.cleanOfficerName(officerInput)
                            val dateStr = SimpleDateFormat("dd_MM_yyyy", Locale.US).format(Date())
                            val fileName = "So_Do_Trich_Luc_${safeTitle}_${cleanOfficer}_$dateStr.pdf"
                            exportDirectory.mkdirs()
                            val outFile = File(exportDirectory, fileName)

                            val success = MapExtractPdfGenerator.generateMapExtractPdf(context, extractData, outFile)
                            if (success && outFile.exists() && outFile.length() > 0) {
                                // Tự động sao chép sang thư mục công khai Download/BaoVeRung để người dùng thấy ngay
                                try {
                                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                                        val values = android.content.ContentValues().apply {
                                            put(android.provider.MediaStore.Downloads.DISPLAY_NAME, fileName)
                                            put(android.provider.MediaStore.Downloads.MIME_TYPE, "application/pdf")
                                            put(android.provider.MediaStore.Downloads.RELATIVE_PATH, android.os.Environment.DIRECTORY_DOWNLOADS + "/BaoVeRung")
                                        }
                                        val uri = context.contentResolver.insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                                        if (uri != null) {
                                            context.contentResolver.openOutputStream(uri)?.use { os ->
                                                outFile.inputStream().use { ins -> ins.copyTo(os) }
                                            }
                                        }
                                    } else {
                                        val pubDl = File(android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS), "BaoVeRung")
                                        pubDl.mkdirs()
                                        outFile.copyTo(File(pubDl, fileName), overwrite = true)
                                    }
                                } catch (e: Exception) {
                                    android.util.Log.w("MapExtractDialog", "Không thể copy ra Downloads: ${e.message}")
                                }
                                generatedPdfFile = outFile
                                showSuccessDialog = true
                                Toast.makeText(context, "Đã tạo PDF tại Download/BaoVeRung/$fileName", Toast.LENGTH_LONG).show()
                                onPdfGenerated(outFile, extractData)
                            } else {
                                Toast.makeText(context, "Lỗi khi tạo tệp PDF trích lục bản đồ!", Toast.LENGTH_LONG).show()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        modifier = Modifier.height(40.dp)
                    ) {
                        Icon(Icons.Default.PictureAsPdf, null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("XUẤT SƠ ĐỒ (PDF)", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    // DIALOG THÔNG BÁO XUẤT PDF THÀNH CÔNG
    if (showSuccessDialog && generatedPdfFile != null) {
        val file = generatedPdfFile!!
        AlertDialog(
            onDismissRequest = {
                showSuccessDialog = false
                onDismiss()
            },
            icon = {
                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFF2E7D32), modifier = Modifier.size(36.dp))
            },
            title = {
                Text("ĐÃ XUẤT SƠ ĐỒ TRÍCH LỤC!", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            },
            text = {
                Column {
                    Text("Tệp sơ đồ trích lục bản đồ định dạng PDF chuẩn A4 (${if (isLandscape) "Khổ ngang" else "Khổ dọc"}, Tỷ lệ 1:$selectedScale) đã được tạo thành công:", fontSize = 12.sp)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(file.name, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text("Dung lượng: ${file.length() / 1024} KB. Đã lưu tại thư mục xuất và sẵn sàng mở xem, chia sẻ, lưu trữ trong tab Trích Lục.", fontSize = 11.sp, color = Color.Gray)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        try {
                            val uri = FileProvider.getUriForFile(
                                context,
                                "${context.packageName}.fileprovider",
                                file
                            )
                            val intent = Intent(Intent.ACTION_VIEW).apply {
                                setDataAndType(uri, "application/pdf")
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(Intent.createChooser(intent, "Mở sơ đồ trích lục bản đồ"))
                        } catch (e: Exception) {
                            Toast.makeText(context, "Không có ứng dụng đọc PDF phù hợp", Toast.LENGTH_SHORT).show()
                        }
                    }
                ) {
                    Icon(Icons.Default.Visibility, null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Xem File")
                }
            },
            dismissButton = {
                Row {
                    OutlinedButton(
                        onClick = {
                            try {
                                val uri = FileProvider.getUriForFile(
                                    context,
                                    "${context.packageName}.fileprovider",
                                    file
                                )
                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "application/pdf"
                                    putExtra(Intent.EXTRA_STREAM, uri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                context.startActivity(Intent.createChooser(shareIntent, "Chia sẻ sơ đồ trích lục"))
                            } catch (_: Exception) {}
                        }
                    ) {
                        Icon(Icons.Default.Share, null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Chia sẻ")
                    }

                    Spacer(modifier = Modifier.width(6.dp))

                    TextButton(
                        onClick = {
                            showSuccessDialog = false
                            onDismiss()
                        }
                    ) {
                        Text("Đóng")
                    }
                }
            }
        )
    }
}
