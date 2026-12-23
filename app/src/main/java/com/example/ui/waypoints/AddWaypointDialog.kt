package com.baoverung.app.ui.waypoints

import androidx.compose.foundation.background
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.baoverung.app.data.model.GpsPoint
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import com.baoverung.app.gis.CoordinateSystem
import com.baoverung.app.gis.CoordinateSystemConverter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddWaypointDialog(
    currentLocation: GpsPoint?,
    mapCenterLocation: GpsPoint,
    centralMeridian: Double,
    zoneDegrees: Int,
    activeCoordSystemId: String = "VN2000_3",
    provinceName: String = "",
    initialPickedLocation: GpsPoint? = null,
    onSaveWaypoint: (title: String, description: String, lat: Double, lon: Double, shouldReport: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var mode by remember(initialPickedLocation) { mutableIntStateOf(if (initialPickedLocation != null) 3 else 0) } // 0: GPS, 1: Map Center, 2: Manual, 3: Picked on map
    
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    
    // Manual inputs
    var manualX by remember { mutableStateOf("") }
    var manualY by remember { mutableStateOf("") }
    var isVn2000Input by remember { mutableStateOf(true) }
    var manualLat by remember { mutableStateOf("") }
    var manualLon by remember { mutableStateOf("") }

    var overrideCm by remember { mutableDoubleStateOf(centralMeridian) }
    var overrideZd by remember { mutableIntStateOf(zoneDegrees) }
    var selectedProvName by remember { mutableStateOf(provinceName) }
    var showProvDropdown by remember { mutableStateOf(false) }

    val currLoc = currentLocation ?: GpsPoint(11.9404, 108.4378, 1480.0, 0f, 3.5f, 14)
    
    val activeLat: Double
    val activeLon: Double
    
    when (mode) {
        0 -> {
            activeLat = currLoc.latitude
            activeLon = currLoc.longitude
        }
        1 -> {
            activeLat = mapCenterLocation.latitude
            activeLon = mapCenterLocation.longitude
        }
        3 -> {
            val picked = initialPickedLocation ?: mapCenterLocation
            activeLat = picked.latitude
            activeLon = picked.longitude
        }
        else -> {
            if (isVn2000Input) {
                val x = manualX.toDoubleOrNull() ?: 0.0
                val y = manualY.toDoubleOrNull() ?: 0.0
                val (lat, lon) = CoordinateSystemConverter.vn2000ToWgs84(x, y, overrideCm, overrideZd)
                activeLat = lat
                activeLon = lon
            } else {
                activeLat = manualLat.toDoubleOrNull() ?: 0.0
                activeLon = manualLon.toDoubleOrNull() ?: 0.0
            }
        }
    }

    val currentSystem = CoordinateSystemConverter.SYSTEMS.find { it.id == activeCoordSystemId }
        ?: CoordinateSystemConverter.SYSTEMS[2]

    // Calculate current coordinates based on active system (or overridden system if manual)
    val displaySystem = if (mode == 2 && isVn2000Input) {
        CoordinateSystem("TEMP", "Manual VN2000", "VN2000", overrideCm, overrideZd)
    } else {
        currentSystem
    }

    val (dX, dY) = CoordinateSystemConverter.fromWgs84(activeLat, activeLon, displaySystem)

    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.93f)
                .wrapContentHeight(),
            shape = RoundedCornerShape(24.dp),
            color = Color(0xFF0F172A),
            border = androidx.compose.foundation.BorderStroke(1.5.dp, Color(0xFF10B981).copy(alpha = 0.5f)),
            shadowElevation = 16.dp
        ) {
            Column(
                modifier = Modifier
                    .padding(18.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header gọn gàng
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFF10B981).copy(alpha = 0.16f),
                            modifier = Modifier.size(36.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.AddLocationAlt, contentDescription = null, tint = Color(0xFF34D399), modifier = Modifier.size(20.dp))
                            }
                        }
                        Column {
                            Text("ĐÁNH DẤU ĐIỂM THỰC ĐỊA", fontWeight = FontWeight.Black, fontSize = 15.sp, color = Color.White)
                            Text(
                                text = if (mode == 3) "Tọa độ tại vị trí vừa ấn giữ trên bản đồ" else "Ghi nhận tọa độ chuẩn VN-2000 & WGS-84",
                                fontSize = 11.sp,
                                color = Color(0xFF94A3B8)
                            )
                        }
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Đóng", tint = Color(0xFF94A3B8), modifier = Modifier.size(20.dp))
                    }
                }

                // Segmented Mode Selector
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFF1E293B),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(modifier = Modifier.padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        val modes = if (initialPickedLocation != null) {
                            listOf(3 to "Điểm chọn", 0 to "GPS", 1 to "Tâm", 2 to "Nhập tay")
                        } else {
                            listOf(0 to "Vị trí GPS", 1 to "Tâm bản đồ", 2 to "Nhập tay")
                        }
                        modes.forEach { (modeId, label) ->
                            val selected = mode == modeId
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) Color(0xFF10B981) else Color.Transparent,
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { mode = modeId }
                            ) {
                                Box(
                                    modifier = Modifier.padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = label,
                                        fontSize = 11.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selected) Color.White else Color(0xFFCBD5E1)
                                    )
                                }
                            }
                        }
                    }
                }

                if (mode == 2) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFF1E293B),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF334155))
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilterChip(
                                    selected = isVn2000Input,
                                    onClick = { isVn2000Input = true },
                                    label = { Text("Tọa độ phẳng (X, Y)", fontSize = 11.sp) },
                                    modifier = Modifier.weight(1f)
                                )
                                FilterChip(
                                    selected = !isVn2000Input,
                                    onClick = { isVn2000Input = false },
                                    label = { Text("WGS-84 (Lat, Lon)", fontSize = 11.sp) },
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            if (isVn2000Input) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = manualX,
                                        onValueChange = { manualX = it },
                                        label = { Text("X (Đông)", fontSize = 11.sp) },
                                        modifier = Modifier.weight(1f),
                                        singleLine = true,
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedTextColor = Color.White,
                                            unfocusedTextColor = Color.White,
                                            focusedBorderColor = Color(0xFF34D399),
                                            unfocusedBorderColor = Color(0xFF475569)
                                        )
                                    )
                                    OutlinedTextField(
                                        value = manualY,
                                        onValueChange = { manualY = it },
                                        label = { Text("Y (Bắc)", fontSize = 11.sp) },
                                        modifier = Modifier.weight(1f),
                                        singleLine = true,
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedTextColor = Color.White,
                                            unfocusedTextColor = Color.White,
                                            focusedBorderColor = Color(0xFF34D399),
                                            unfocusedBorderColor = Color(0xFF475569)
                                        )
                                    )
                                }

                                val systems = CoordinateSystemConverter.SYSTEMS
                                var searchQuery by remember { mutableStateOf("") }
                                val filteredSystems = remember(searchQuery) {
                                    systems.filter { it.name.contains(searchQuery, ignoreCase = true) || it.id.contains(searchQuery, ignoreCase = true) }
                                }

                                OutlinedButton(
                                    onClick = { showProvDropdown = true },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(10.dp),
                                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF475569)),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    val currentSystemName = CoordinateSystemConverter.SYSTEMS.find { it.centralMeridian == overrideCm && it.zoneDegrees == overrideZd }?.name ?: currentSystem.name
                                    Text(
                                        text = if (selectedProvName.isEmpty()) currentSystemName else selectedProvName,
                                        fontSize = 11.sp,
                                        color = Color(0xFF38BDF8),
                                        modifier = Modifier.weight(1f)
                                    )
                                    Icon(Icons.Default.ArrowDropDown, contentDescription = null, tint = Color(0xFF38BDF8))
                                }

                                if (showProvDropdown) {
                                    AlertDialog(
                                        onDismissRequest = { showProvDropdown = false },
                                        title = { Text("CHỌN HỆ CHIẾU", fontWeight = FontWeight.Bold, fontSize = 15.sp) },
                                        text = {
                                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                                OutlinedTextField(
                                                    value = searchQuery,
                                                    onValueChange = { searchQuery = it },
                                                    placeholder = { Text("Tìm tỉnh / kinh tuyến...") },
                                                    modifier = Modifier.fillMaxWidth(),
                                                    leadingIcon = { Icon(Icons.Default.Search, null) },
                                                    singleLine = true
                                                )
                                                LazyColumn(modifier = Modifier.heightIn(max = 280.dp)) {
                                                    items(filteredSystems) { sys ->
                                                        ListItem(
                                                            headlineContent = { Text(sys.name, fontSize = 12.sp) },
                                                            modifier = Modifier.clickable {
                                                                selectedProvName = sys.name.substringAfterLast("+ ").trim()
                                                                overrideCm = sys.centralMeridian
                                                                overrideZd = sys.zoneDegrees
                                                                showProvDropdown = false
                                                            }
                                                        )
                                                    }
                                                }
                                            }
                                        },
                                        confirmButton = {
                                            TextButton(onClick = { showProvDropdown = false }) { Text("ĐÓNG") }
                                        }
                                    )
                                }
                            } else {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = manualLat,
                                        onValueChange = { manualLat = it },
                                        label = { Text("Vĩ độ (Lat)", fontSize = 11.sp) },
                                        modifier = Modifier.weight(1f),
                                        singleLine = true,
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedTextColor = Color.White,
                                            unfocusedTextColor = Color.White,
                                            focusedBorderColor = Color(0xFF38BDF8),
                                            unfocusedBorderColor = Color(0xFF475569)
                                        )
                                    )
                                    OutlinedTextField(
                                        value = manualLon,
                                        onValueChange = { manualLon = it },
                                        label = { Text("Kinh độ (Lon)", fontSize = 11.sp) },
                                        modifier = Modifier.weight(1f),
                                        singleLine = true,
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedTextColor = Color.White,
                                            unfocusedTextColor = Color.White,
                                            focusedBorderColor = Color(0xFF38BDF8),
                                            unfocusedBorderColor = Color(0xFF475569)
                                        )
                                    )
                                }
                            }
                        }
                    }
                }

                // Thẻ Tọa độ ghi nhận (Gọn gàng, nổi bật)
                Surface(
                    color = Color(0xFF064E3B).copy(alpha = 0.45f),
                    shape = RoundedCornerShape(14.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF10B981).copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("TỌA ĐỘ GHI NHẬN", fontWeight = FontWeight.Bold, fontSize = 10.sp, color = Color(0xFF34D399), letterSpacing = 0.5.sp)
                        val coordDisplay = CoordinateSystemConverter.formatCoordinateDisplay(dX, dY, displaySystem, if (mode == 2) selectedProvName else provinceName)
                        Text(
                            text = coordDisplay,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 13.5.sp,
                            color = Color.White
                        )
                        Text(
                            text = "WGS-84: ${String.format(java.util.Locale.US, "%.6f, %.6f", activeLat, activeLon)}",
                            fontSize = 11.sp,
                            color = Color(0xFF94A3B8)
                        )
                    }
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Tên điểm khảo sát *", fontSize = 12.sp) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedLabelColor = Color(0xFF34D399),
                        unfocusedLabelColor = Color(0xFF94A3B8),
                        focusedBorderColor = Color(0xFF10B981),
                        unfocusedBorderColor = Color(0xFF334155)
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("waypoint_title_input")
                )

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Ghi chú thực địa (Không bắt buộc)", fontSize = 12.sp) },
                    minLines = 2,
                    maxLines = 3,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedLabelColor = Color(0xFF34D399),
                        unfocusedLabelColor = Color(0xFF94A3B8),
                        focusedBorderColor = Color(0xFF10B981),
                        unfocusedBorderColor = Color(0xFF334155)
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("waypoint_desc_input")
                )

                // Hàng nút hành động cân đối
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            onSaveWaypoint(title, description, activeLat, activeLon, false)
                            onDismiss()
                        },
                        modifier = Modifier.weight(1f).height(44.dp).testTag("save_local_waypoint_btn"),
                        shape = RoundedCornerShape(12.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF475569)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                    ) {
                        Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("LƯU MÁY", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = {
                            onSaveWaypoint(title, description, activeLat, activeLon, true)
                            onDismiss()
                        },
                        modifier = Modifier.weight(1.25f).height(44.dp).testTag("save_report_waypoint_btn"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981))
                    ) {
                        Icon(Icons.Default.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("LƯU & BÁO CÁO", fontSize = 11.5.sp, fontWeight = FontWeight.Black)
                    }
                }
            }
        }
    }
}
