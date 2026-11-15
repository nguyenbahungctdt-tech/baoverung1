package com.baoverung.app.ui.converter

import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.baoverung.app.gis.CoordinateSystem
import com.baoverung.app.gis.CoordinateSystemConverter
import com.baoverung.app.ui.components.SystemSelector
import java.io.BufferedReader
import java.io.File
import java.io.FileOutputStream
import java.io.InputStreamReader
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CoordinateConverterScreen(
    onBack: () -> Unit
) {
    var selectedTabIndex by remember { mutableIntStateOf(0) }
    val tabs = listOf(
        "Nhập tay" to Icons.Default.EditLocationAlt,
        "Danh sách" to Icons.Default.FormatListNumbered,
        "Tệp CSV" to Icons.Default.UploadFile
    )

    Scaffold(
        containerColor = Color(0xFF0B1120),
        topBar = {
            Surface(color = Color(0xFF0F172A), shadowElevation = 4.dp) {
                Column(modifier = Modifier.fillMaxWidth().statusBarsPadding()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Quay lại", tint = Color.White)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "CHUYỂN ĐỔI TỌA ĐỘ",
                                fontWeight = FontWeight.Black,
                                fontSize = 16.sp,
                                color = Color.White
                            )
                            Text(
                                "Quy đổi chuẩn VN-2000 ↔ WGS-84 (DD & DMS)",
                                fontSize = 11.sp,
                                color = Color(0xFF94A3B8)
                            )
                        }
                    }

                    // Segmented Pill Tab Bar
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFF1E293B),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            tabs.forEachIndexed { index, (title, icon) ->
                                val selected = selectedTabIndex == index
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (selected) Color(0xFF10B981) else Color.Transparent,
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable { selectedTabIndex = index }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            icon,
                                            contentDescription = null,
                                            tint = if (selected) Color.White else Color(0xFF94A3B8),
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Spacer(Modifier.width(5.dp))
                                        Text(
                                            text = title,
                                            fontSize = 11.5.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (selected) Color.White else Color(0xFFCBD5E1)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    ) { padding ->
        Box(modifier = Modifier.padding(padding).fillMaxSize()) {
            when (selectedTabIndex) {
                0 -> ManualConverter()
                1 -> ListConverter()
                2 -> FileConverter()
            }
        }
    }
}

@Composable
fun ManualConverter() {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    var inputX by remember { mutableStateOf("") }
    var inputY by remember { mutableStateOf("") }
    var sourceSystem by remember { mutableStateOf(CoordinateSystemConverter.SYSTEMS[1]) }
    var targetSystem by remember { mutableStateOf(CoordinateSystemConverter.SYSTEMS[0]) }

    var resultLat by remember { mutableStateOf("") }
    var resultLon by remember { mutableStateOf("") }
    var resultX by remember { mutableStateOf("") }
    var resultY by remember { mutableStateOf("") }
    var rawWgs84Lat by remember { mutableDoubleStateOf(0.0) }
    var rawWgs84Lon by remember { mutableDoubleStateOf(0.0) }

    fun performConvert() {
        val x = inputX.replace(",", ".").trim().toDoubleOrNull()
        val y = inputY.replace(",", ".").trim().toDoubleOrNull()
        if (x == null || y == null) {
            Toast.makeText(context, "Vui lòng nhập đầy đủ giá trị tọa độ hợp lệ", Toast.LENGTH_SHORT).show()
            return
        }
        val (lat, lon) = if (sourceSystem.projection == "WGS84") Pair(y, x)
        else CoordinateSystemConverter.toWgs84(x, y, sourceSystem)

        val (tx, ty) = CoordinateSystemConverter.fromWgs84(lat, lon, targetSystem)
        rawWgs84Lat = lat
        rawWgs84Lon = lon

        if (targetSystem.projection == "WGS84") {
            if (targetSystem.id == "WGS84_DMS") {
                resultLon = CoordinateSystemConverter.formatDecimalToDms(tx)
                resultLat = CoordinateSystemConverter.formatDecimalToDms(ty)
            } else {
                resultLon = String.format(Locale.US, "%.6f", tx)
                resultLat = String.format(Locale.US, "%.6f", ty)
            }
            resultX = ""; resultY = ""
        } else {
            resultX = String.format(Locale.US, "%.2f", tx)
            resultY = String.format(Locale.US, "%.2f", ty)
            resultLon = ""; resultLat = ""
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Card Hệ chiếu nguồn + Nhập liệu
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFF0F172A),
            border = BorderStroke(1.dp, Color(0xFF1E293B))
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text("HỆ CHIẾU NGUỒN (ĐẦU VÀO)", fontWeight = FontWeight.Bold, fontSize = 11.sp, color = Color(0xFF38BDF8), letterSpacing = 0.5.sp)
                    if (inputX.isNotEmpty() || inputY.isNotEmpty()) {
                        Text(
                            "Xóa",
                            fontSize = 11.sp,
                            color = Color(0xFFF87171),
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.clickable {
                                inputX = ""; inputY = ""; resultLat = ""; resultX = ""
                            }
                        )
                    }
                }
                SystemSelector(selected = sourceSystem, onSelect = { sourceSystem = it })

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = inputX,
                        onValueChange = { inputX = it },
                        label = { Text(if (sourceSystem.projection == "WGS84") "Kinh độ (Lon)" else "Tọa độ X (Easting)", fontSize = 11.sp) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = Color(0xFF38BDF8),
                            unfocusedBorderColor = Color(0xFF334155),
                            focusedLabelColor = Color(0xFF38BDF8),
                            unfocusedLabelColor = Color(0xFF94A3B8)
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = inputY,
                        onValueChange = { inputY = it },
                        label = { Text(if (sourceSystem.projection == "WGS84") "Vĩ độ (Lat)" else "Tọa độ Y (Northing)", fontSize = 11.sp) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = Color(0xFF38BDF8),
                            unfocusedBorderColor = Color(0xFF334155),
                            focusedLabelColor = Color(0xFF38BDF8),
                            unfocusedLabelColor = Color(0xFF94A3B8)
                        ),
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Nút Hoán đổi Hệ Nguồn <-> Hệ Đích
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            HorizontalDivider(color = Color(0xFF1E293B))
            Surface(
                shape = CircleShape,
                color = Color(0xFF10B981),
                shadowElevation = 6.dp,
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .clickable {
                        val tmp = sourceSystem
                        sourceSystem = targetSystem
                        targetSystem = tmp
                    }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.SwapVert, contentDescription = "Hoán đổi hệ chiếu", tint = Color.White, modifier = Modifier.size(22.dp))
                }
            }
        }

        // Card Hệ chiếu đích
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFF0F172A),
            border = BorderStroke(1.dp, Color(0xFF1E293B))
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("HỆ CHIẾU ĐÍCH (ĐẦU RA)", fontWeight = FontWeight.Bold, fontSize = 11.sp, color = Color(0xFF34D399), letterSpacing = 0.5.sp)
                SystemSelector(selected = targetSystem, onSelect = { targetSystem = it })
            }
        }

        // Nút Chuyển đổi nổi bật
        Button(
            onClick = { performConvert() },
            modifier = Modifier.fillMaxWidth().height(48.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981))
        ) {
            Icon(Icons.Default.Transform, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("CHUYỂN ĐỔI TỌA ĐỘ", fontWeight = FontWeight.Black, fontSize = 13.5.sp)
        }

        // Thẻ Kết quả
        if (resultLat.isNotEmpty() || resultX.isNotEmpty()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = Color(0xFF064E3B).copy(alpha = 0.4f),
                border = BorderStroke(1.5.dp, Color(0xFF10B981).copy(alpha = 0.5f))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("KẾT QUẢ CHUYỂN ĐỔI", fontWeight = FontWeight.Black, fontSize = 12.sp, color = Color(0xFF34D399))
                        val copyStr = if (resultLat.isNotEmpty()) "$rawWgs84Lat, $rawWgs84Lon" else "$resultX, $resultY"
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xFF10B981).copy(alpha = 0.2f),
                            modifier = Modifier.clickable {
                                clipboard.setText(AnnotatedString(copyStr))
                                Toast.makeText(context, "Đã sao chép tọa độ: $copyStr", Toast.LENGTH_SHORT).show()
                            }
                        ) {
                            Row(modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.ContentCopy, contentDescription = null, tint = Color(0xFF34D399), modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Sao chép", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF34D399))
                            }
                        }
                    }

                    if (resultLat.isNotEmpty()) {
                        val decimalLon = String.format(Locale.US, "%.6f", rawWgs84Lon)
                        val decimalLat = String.format(Locale.US, "%.6f", rawWgs84Lat)
                        val dmsLonStr = CoordinateSystemConverter.formatDecimalToDms(rawWgs84Lon)
                        val dmsLatStr = CoordinateSystemConverter.formatDecimalToDms(rawWgs84Lat)

                        Surface(shape = RoundedCornerShape(12.dp), color = Color(0xFF0F172A).copy(alpha = 0.7f)) {
                            Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("THẬP PHÂN (DECIMAL DEGREES)", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFF94A3B8))
                                Text("Vĩ độ (Lat):  $decimalLat", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color.White, fontFamily = FontFamily.Monospace)
                                Text("Kinh độ (Lon): $decimalLon", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color.White, fontFamily = FontFamily.Monospace)
                            }
                        }

                        Surface(shape = RoundedCornerShape(12.dp), color = Color(0xFF0F172A).copy(alpha = 0.7f)) {
                            Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("ĐỘ - PHÚT - GIÂY (DMS)", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFF94A3B8))
                                Text("Lat: $dmsLatStr", fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF38BDF8), fontFamily = FontFamily.Monospace)
                                Text("Lon: $dmsLonStr", fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF38BDF8), fontFamily = FontFamily.Monospace)
                            }
                        }
                    } else {
                        Surface(shape = RoundedCornerShape(12.dp), color = Color(0xFF0F172A).copy(alpha = 0.7f)) {
                            Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(targetSystem.name.uppercase(), fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFF94A3B8))
                                Text("X (Đông): $resultX m", fontSize = 17.sp, fontWeight = FontWeight.Black, color = Color.White, fontFamily = FontFamily.Monospace)
                                Text("Y (Bắc):  $resultY m", fontSize = 17.sp, fontWeight = FontWeight.Black, color = Color.White, fontFamily = FontFamily.Monospace)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ListConverter() {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var inputText by remember { mutableStateOf("") }
    var sourceSystem by remember { mutableStateOf(CoordinateSystemConverter.SYSTEMS[1]) }
    var targetSystem by remember { mutableStateOf(CoordinateSystemConverter.SYSTEMS[0]) }
    var results by remember { mutableStateOf<List<String>>(emptyList()) }

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = Color(0xFF0F172A),
            border = BorderStroke(1.dp, Color(0xFF1E293B))
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("NHẬP DANH SÁCH TỌA ĐỘ (MỖI DÒNG 1 CẶP X, Y)", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF38BDF8))
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    modifier = Modifier.fillMaxWidth().height(130.dp),
                    placeholder = { Text("Ví dụ:\n543210 1234567\n543220, 1234570", color = Color(0xFF64748B)) },
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedBorderColor = Color(0xFF38BDF8),
                        unfocusedBorderColor = Color(0xFF334155)
                    )
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Từ hệ:", fontSize = 11.sp, color = Color(0xFF94A3B8))
                        SystemSelector(sourceSystem) { sourceSystem = it }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Sang hệ:", fontSize = 11.sp, color = Color(0xFF94A3B8))
                        SystemSelector(targetSystem) { targetSystem = it }
                    }
                }
            }
        }

        Button(
            onClick = {
                val lines = inputText.split("\n")
                val res = mutableListOf<String>()
                lines.forEach { line ->
                    val parts = line.trim().split(Regex("[,\\s\\t]+"))
                    if (parts.size >= 2) {
                        val x = parts[0].toDoubleOrNull() ?: return@forEach
                        val y = parts[1].toDoubleOrNull() ?: return@forEach
                        val (lat, lon) = if (sourceSystem.projection == "WGS84") Pair(y, x)
                        else CoordinateSystemConverter.toWgs84(x, y, sourceSystem)
                        val (tx, ty) = CoordinateSystemConverter.fromWgs84(lat, lon, targetSystem)
                        val formatted = if (targetSystem.projection == "WGS84") {
                            if (targetSystem.id == "WGS84_DMS") {
                                "${CoordinateSystemConverter.formatDecimalToDms(tx)}, ${CoordinateSystemConverter.formatDecimalToDms(ty)}"
                            } else {
                                "${String.format(Locale.US, "%.6f", tx)}, ${String.format(Locale.US, "%.6f", ty)}"
                            }
                        } else {
                            "${String.format(Locale.US, "%.2f", tx)}, ${String.format(Locale.US, "%.2f", ty)}"
                        }
                        res.add(formatted)
                    }
                }
                results = res
            },
            modifier = Modifier.fillMaxWidth().height(46.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981))
        ) {
            Text("CHUYỂN ĐỔI HÀNG LOẠT", fontWeight = FontWeight.Bold)
        }

        if (results.isNotEmpty()) {
            Surface(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = Color(0xFF0F172A),
                border = BorderStroke(1.dp, Color(0xFF10B981).copy(alpha = 0.4f))
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("KẾT QUẢ (${results.size} ĐIỂM)", fontWeight = FontWeight.Bold, fontSize = 11.5.sp, color = Color(0xFF34D399))
                        Text(
                            "Sao chép tất cả",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF38BDF8),
                            modifier = Modifier.clickable {
                                clipboard.setText(AnnotatedString(results.joinToString("\n")))
                                Toast.makeText(context, "Đã sao chép ${results.size} dòng kết quả", Toast.LENGTH_SHORT).show()
                            }
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        itemsIndexed(results) { idx, item ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(Color(0xFF1E293B), RoundedCornerShape(8.dp))
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("#${idx + 1}", fontSize = 11.sp, color = Color(0xFF94A3B8), modifier = Modifier.width(30.dp))
                                Text(item, fontSize = 13.sp, color = Color.White, fontFamily = FontFamily.Monospace)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun FileConverter() {
    val context = LocalContext.current
    var selectedFileUri by remember { mutableStateOf<Uri?>(null) }
    var fileName by remember { mutableStateOf("") }
    var sourceSystem by remember { mutableStateOf(CoordinateSystemConverter.SYSTEMS[1]) }
    var targetSystem by remember { mutableStateOf(CoordinateSystemConverter.SYSTEMS[0]) }
    var processedCount by remember { mutableIntStateOf(0) }
    var exportPath by remember { mutableStateOf("") }

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let {
            selectedFileUri = it
            fileName = getFileName(context, it)
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFF0F172A),
            border = BorderStroke(1.dp, Color(0xFF1E293B))
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "Chọn tệp CSV / TXT chứa cột tọa độ để chuyển đổi hàng loạt và xuất thành tệp mới.",
                    fontSize = 12.5.sp,
                    color = Color(0xFFCBD5E1)
                )

                OutlinedButton(
                    onClick = { filePicker.launch("*/*") },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, Color(0xFF38BDF8).copy(alpha = 0.6f))
                ) {
                    Icon(Icons.Default.UploadFile, null, tint = Color(0xFF38BDF8))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(if (fileName.isEmpty()) "CHỌN TỆP TỪ BỘ NHỚ" else fileName, color = Color.White, fontWeight = FontWeight.SemiBold)
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Hệ nguồn:", fontSize = 11.sp, color = Color(0xFF94A3B8))
                        SystemSelector(sourceSystem) { sourceSystem = it }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Hệ đích:", fontSize = 11.sp, color = Color(0xFF94A3B8))
                        SystemSelector(targetSystem) { targetSystem = it }
                    }
                }
            }
        }

        Button(
            onClick = {
                selectedFileUri?.let { uri ->
                    val result = processFile(context, uri, sourceSystem, targetSystem)
                    processedCount = result.first
                    exportPath = result.second
                }
            },
            enabled = selectedFileUri != null,
            modifier = Modifier.fillMaxWidth().height(48.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981))
        ) {
            Text("CHUYỂN ĐỔI VÀ XUẤT FILE CSV", fontWeight = FontWeight.Black)
        }

        if (processedCount > 0) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color(0xFF064E3B).copy(alpha = 0.45f),
                border = BorderStroke(1.dp, Color(0xFF10B981))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("XUẤT FILE THÀNH CÔNG!", fontWeight = FontWeight.Black, color = Color(0xFF34D399), fontSize = 13.sp)
                    Text("Đã xử lý $processedCount điểm tọa độ.", color = Color.White, fontSize = 13.sp)
                    Text("Tên tệp: ${exportPath.substringAfterLast("/")}", fontSize = 12.sp, color = Color(0xFFCBD5E1))
                    Text("Đã lưu tại thư mục Download/BaoVeRung_Converted", fontSize = 11.sp, color = Color(0xFF94A3B8))
                }
            }
        }
    }
}

private fun getFileName(context: Context, uri: Uri): String {
    var name = ""
    context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
        val nameIndex = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
        if (cursor.moveToFirst()) name = cursor.getString(nameIndex)
    }
    return name
}

private fun processFile(context: Context, uri: Uri, source: CoordinateSystem, target: CoordinateSystem): Pair<Int, String> {
    var count = 0
    val outputDir = File(context.getExternalFilesDir(null), "Converted")
    outputDir.mkdirs()
    val outFileName = "Converted_${System.currentTimeMillis()}.csv"
    val outputFile = File(outputDir, outFileName)

    try {
        val inputStream = context.contentResolver.openInputStream(uri)
        val reader = BufferedReader(InputStreamReader(inputStream))
        val writer = FileOutputStream(outputFile).bufferedWriter()

        val header = reader.readLine()
        if (header != null) {
            writer.write("$header,Converted_X,Converted_Y\n")
        }

        reader.forEachLine { line ->
            val parts = line.split(Regex("[,\\t]"))
            if (parts.size >= 2) {
                val x = parts.find { it.trim().toDoubleOrNull() != null }?.trim()?.toDouble() ?: return@forEachLine
                val y = parts.findLast { it.trim().toDoubleOrNull() != null }?.trim()?.toDouble() ?: return@forEachLine

                val (lat, lon) = if (source.projection == "WGS84") Pair(y, x)
                else CoordinateSystemConverter.toWgs84(x, y, source)
                val (tx, ty) = CoordinateSystemConverter.fromWgs84(lat, lon, target)

                val formattedX = if (target.id == "WGS84_DMS") CoordinateSystemConverter.formatDecimalToDms(tx)
                else String.format(Locale.US, "%.6f", tx)
                val formattedY = if (target.id == "WGS84_DMS") CoordinateSystemConverter.formatDecimalToDms(ty)
                else String.format(Locale.US, "%.6f", ty)

                writer.write("$line,$formattedX,$formattedY\n")
                count++
            }
        }
        writer.close()
        reader.close()

        // Đồng bộ sang thư mục công khai Download/BaoVeRung_Converted
        if (count > 0 && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            val values = android.content.ContentValues().apply {
                put(android.provider.MediaStore.Downloads.DISPLAY_NAME, outFileName)
                put(android.provider.MediaStore.Downloads.MIME_TYPE, "text/csv")
                put(android.provider.MediaStore.Downloads.RELATIVE_PATH, android.os.Environment.DIRECTORY_DOWNLOADS + "/BaoVeRung_Converted")
            }
            context.contentResolver.insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)?.let { outUri ->
                context.contentResolver.openOutputStream(outUri)?.use { os ->
                    outputFile.inputStream().use { ins -> ins.copyTo(os) }
                }
            }
        }
    } catch (e: Exception) {
        e.printStackTrace()
    }

    return Pair(count, outputFile.absolutePath)
}
