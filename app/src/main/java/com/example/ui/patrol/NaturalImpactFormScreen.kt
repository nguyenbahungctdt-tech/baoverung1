package com.baoverung.app.ui.patrol

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import coil.compose.rememberAsyncImagePainter
import com.baoverung.app.data.model.GpsPoint
import com.baoverung.app.gis.CoordinateSystemConverter
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NaturalImpactFormScreen(
    navController: NavController,
    currentLocation: GpsPoint?,
    userName: String,
    activeCoordSystemId: String = "VN2000_3",
    provinceName: String = "",
    editLogId: Long? = null,
    onSubmit: (
        cause: String,
        otherCause: String,
        area: String,
        before: String,
        after: String,
        damage: String,
        time: String,
        photoPaths: List<String>,
        logId: Long?,
        shouldReport: Boolean
    ) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val db = remember { com.baoverung.app.data.local.AppDatabase.getDatabase(context) }
    val scrollState = rememberScrollState()

    val causes = listOf(
        "Cháy rừng do thời tiết/nắng nóng",
        "Cháy rừng do hoạt động con người",
        "Sạt lở đất đá rừng núi",
        "Gió bão, lốc xoáy làm gãy đổ rừng",
        "Lũ lụt, ngập úng rừng",
        "Sâu bệnh hại cây rừng",
        "Hạn hán kéo dài",
        "Khác"
    )

    var selectedCause by remember { mutableStateOf(causes[0]) }
    var otherCause by remember { mutableStateOf("") }
    var affectedArea by remember { mutableStateOf("") }
    var affectedAreaHa by remember { mutableStateOf("") }
    var statusBefore by remember { mutableStateOf("") }
    var statusAfter by remember { mutableStateOf("") }
    var resourceDamage by remember { mutableStateOf("") }
    var occurrenceTime by remember { mutableStateOf("") }

    var compartment by remember { mutableStateOf("") }
    var subCompartment by remember { mutableStateOf("") }
    var plot by remember { mutableStateOf("") }

    var selectedPhotoUris by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var showCauseDropdown by remember { mutableStateOf(false) }

    LaunchedEffect(editLogId) {
        if (editLogId != null) {
            val log = db.naturalImpactLogDao().getById(editLogId)
            if (log != null) {
                selectedCause = log.cause
                otherCause = log.otherCause
                affectedArea = log.affectedArea
                affectedAreaHa = if (log.affectedAreaHa > 0) log.affectedAreaHa.toString() else ""
                statusBefore = log.statusBefore
                statusAfter = log.statusAfter
                resourceDamage = log.resourceDamage
                occurrenceTime = log.occurrenceTime
                compartment = log.compartment
                subCompartment = log.subCompartment
                plot = log.plot
                selectedPhotoUris = log.photoPath?.split("|")?.filter { it.isNotEmpty() }?.map { Uri.parse(it) } ?: emptyList()
            }
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetMultipleContents()
    ) { uris: List<Uri> ->
        selectedPhotoUris = selectedPhotoUris + uris
    }

    val savedStateHandle = navController.currentBackStackEntry?.savedStateHandle
    LaunchedEffect(savedStateHandle) {
        savedStateHandle?.getLiveData<String>("captured_photo_uri")?.observeForever { uriString ->
            if (uriString != null) {
                selectedPhotoUris = selectedPhotoUris + Uri.parse(uriString)
                savedStateHandle.remove<String>("captured_photo_uri")
            }
        }
    }

    val currLoc = currentLocation
    val sysTimeStr = if (currLoc != null) SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.getDefault()).format(Date(currLoc.timestampUtc)) else "Chưa có tọa độ"
    val currentSystem = CoordinateSystemConverter.SYSTEMS.find { it.id == activeCoordSystemId } ?: CoordinateSystemConverter.SYSTEMS[2]
    val (dX, dY) = if (currLoc != null) CoordinateSystemConverter.fromWgs84(currLoc.latitude, currLoc.longitude, currentSystem) else Pair(0.0, 0.0)
    val coordDisplay = if (currLoc != null) CoordinateSystemConverter.formatCoordinateDisplay(dX, dY, currentSystem, provinceName) else "Đang tìm GPS..."

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("NHẬT KÝ TÁC ĐỘNG TỰ NHIÊN", fontWeight = FontWeight.Black, fontSize = 17.sp) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, null) }
                },
                actions = {
                    TextButton(
                        onClick = {
                            if (currLoc == null) {
                                android.widget.Toast.makeText(context, "Chưa có tọa độ thực địa!", android.widget.Toast.LENGTH_SHORT).show()
                                return@TextButton
                            }
                            onSubmit(selectedCause, otherCause, affectedArea, statusBefore, statusAfter, resourceDamage, occurrenceTime, selectedPhotoUris.map { it.toString() }, editLogId, false)
                            onBack()
                        },
                        modifier = Modifier.padding(end = 4.dp)
                    ) {
                        Text("LƯU MÁY", fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = {
                            if (currLoc == null) {
                                android.widget.Toast.makeText(context, "Chưa có tọa độ thực địa!", android.widget.Toast.LENGTH_SHORT).show()
                                return@Button
                            }
                            onSubmit(selectedCause, otherCause, affectedArea, statusBefore, statusAfter, resourceDamage, occurrenceTime, selectedPhotoUris.map { it.toString() }, editLogId, true)
                            onBack()
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.padding(end = 8.dp)
                    ) {
                        Icon(Icons.Default.Send, null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("BÁO CÁO", fontWeight = FontWeight.Black)
                    }
                }
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier.padding(paddingValues).padding(horizontal = 16.dp).verticalScroll(scrollState),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Spacer(modifier = Modifier.height(8.dp))

            // Section 1: Thời gian địa điểm
            Text("1. THỜI GIAN VÀ VỊ TRÍ PHÁT HIỆN", fontWeight = FontWeight.Black, fontSize = 13.sp, color = MaterialTheme.colorScheme.primary)
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = if (currLoc != null) 
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                    else MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f)
                ),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Cán bộ: $userName", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Text("Thời gian hệ thống: $sysTimeStr", fontSize = 12.sp)
                    Text(coordDisplay, fontWeight = FontWeight.Black, fontSize = 14.sp)
                    if (currLoc != null) {
                        Text("Độ cao: ${String.format("%.1f m", currLoc.altitude)}", fontSize = 12.sp)
                    }
                }
            }

            // Section 2: Địa danh rừng TK / K / Lô
            Text("2. ĐỊA DANH RỪNG (TIỂU KHU / KHOẢNH / LÔ)", fontWeight = FontWeight.Black, fontSize = 13.sp, color = MaterialTheme.colorScheme.primary)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = compartment, onValueChange = { compartment = it }, label = { Text("Tiểu khu (TK)") }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp))
                OutlinedTextField(value = subCompartment, onValueChange = { subCompartment = it }, label = { Text("Khoảnh (K)") }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp))
                OutlinedTextField(value = plot, onValueChange = { plot = it }, label = { Text("Lô (L)") }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp))
            }

            // Section 3: Nguyên nhân tự nhiên
            Text("3. NGUYÊN NHÂN TÁC ĐỘNG TỰ NHIÊN", fontWeight = FontWeight.Black, fontSize = 13.sp, color = MaterialTheme.colorScheme.primary)
            ExposedDropdownMenuBox(
                expanded = showCauseDropdown,
                onExpandedChange = { showCauseDropdown = !showCauseDropdown }
            ) {
                OutlinedTextField(
                    value = selectedCause,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Chọn nguyên nhân / Loại tác động") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = showCauseDropdown) },
                    modifier = Modifier.fillMaxWidth().menuAnchor(),
                    shape = RoundedCornerShape(12.dp)
                )
                ExposedDropdownMenu(
                    expanded = showCauseDropdown,
                    onDismissRequest = { showCauseDropdown = false }
                ) {
                    causes.forEach { cause ->
                        DropdownMenuItem(
                            text = { Text(cause) },
                            onClick = {
                                selectedCause = cause
                                showCauseDropdown = false
                            }
                        )
                    }
                }
            }
            if (selectedCause == "Khác") {
                OutlinedTextField(value = otherCause, onValueChange = { otherCause = it }, label = { Text("Thông tin nguyên nhân cụ thể") }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp))
            }

            // Section 4: Diện tích và hiện trạng biến động
            Text("4. DIỆN TÍCH VÀ BIẾN ĐỘNG RỪNG (HÉC-TA)", fontWeight = FontWeight.Black, fontSize = 13.sp, color = MaterialTheme.colorScheme.primary)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = affectedAreaHa, onValueChange = { affectedAreaHa = it; affectedArea = "$it ha" }, label = { Text("Diện tích (ha)") }, placeholder = { Text("Ví dụ: 2.5") }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp))
                OutlinedTextField(value = affectedArea, onValueChange = { affectedArea = it }, label = { Text("Mô tả diện tích") }, modifier = Modifier.weight(1.5f), shape = RoundedCornerShape(12.dp))
            }
            OutlinedTextField(value = statusBefore, onValueChange = { statusBefore = it }, label = { Text("Trạng thái rừng trước tác động (TXR, RNT...)") }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp))
            OutlinedTextField(value = statusAfter, onValueChange = { statusAfter = it }, label = { Text("Trạng thái rừng sau tác động (Cháy, đổ gãy...)") }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp))

            // Section 5: Mức độ thiệt hại về tài nguyên
            Text("5. THIỆT HẠI TÀI NGUYÊN RỪNG", fontWeight = FontWeight.Black, fontSize = 13.sp, color = MaterialTheme.colorScheme.primary)
            OutlinedTextField(value = resourceDamage, onValueChange = { resourceDamage = it }, label = { Text("Số lượng cây, trữ lượng gỗ thiệt hại (m³)") }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp))

            // Section 6: Thời điểm xảy ra
            Text("6. THỜI ĐIỂM XẢY RA THỰC TẾ", fontWeight = FontWeight.Black, fontSize = 13.sp, color = MaterialTheme.colorScheme.primary)
            OutlinedTextField(value = occurrenceTime, onValueChange = { occurrenceTime = it }, label = { Text("Thời điểm xảy ra (ví dụ: Khoảng 10h ngày 05/08)") }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp))

            // Photo Attachment
            Surface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                Column(modifier = Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    if (selectedPhotoUris.isNotEmpty()) {
                        androidx.compose.foundation.lazy.LazyRow(modifier = Modifier.fillMaxWidth().height(120.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(selectedPhotoUris.size) { index ->
                                Image(painter = rememberAsyncImagePainter(selectedPhotoUris[index]), contentDescription = null, modifier = Modifier.size(120.dp).clip(RoundedCornerShape(8.dp)), contentScale = ContentScale.Crop)
                            }
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { navController.navigate("camera_capture") }, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.CameraAlt, null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("CHỤP ẢNH")
                        }
                        OutlinedButton(onClick = { photoPickerLauncher.launch("image/*") }, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.PhotoLibrary, null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("CHỌN ẢNH")
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}
