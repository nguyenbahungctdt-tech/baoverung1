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
        impactType: String,
        cause: String,
        otherCause: String,
        fireSeverity: String,
        area: String,
        areaHa: Double,
        before: String,
        after: String,
        damage: String,
        damageVolume: String,
        time: String,
        compartment: String,
        subCompartment: String,
        plot: String,
        forestCategory: String,
        forestOwner: String,
        remediationProposal: String,
        notes: String,
        photoPaths: List<String>,
        logId: Long?,
        shouldReport: Boolean,
        signatures: com.baoverung.app.ui.components.JournalSignaturePaths,
        selectedExtractPdfPaths: List<String>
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
    val impactTypes = listOf("Cháy rừng", "Sạt lở đất", "Bão lũ / Gió gãy đổ", "Sâu bệnh hại", "Hạn hán", "Khác")
    val severityLevels = listOf("Nhẹ", "Trung bình", "Nặng", "Rất nghiêm trọng")

    var impactType by remember { mutableStateOf("") }
    var showImpactTypeDropdown by remember { mutableStateOf(false) }
    var selectedCause by remember { mutableStateOf("") }
    var otherCause by remember { mutableStateOf("") }
    var fireSeverity by remember { mutableStateOf("") }
    var showSeverityDropdown by remember { mutableStateOf(false) }
    var affectedArea by remember { mutableStateOf("") }
    var affectedAreaHa by remember { mutableStateOf("") }
    var statusBefore by remember { mutableStateOf("") }
    var statusAfter by remember { mutableStateOf("") }
    var resourceDamage by remember { mutableStateOf("") }
    var damageVolume by remember { mutableStateOf("") }
    var occurrenceTime by remember { mutableStateOf("") }

    var compartment by remember { mutableStateOf("") }
    var subCompartment by remember { mutableStateOf("") }
    var plot by remember { mutableStateOf("") }
    var forestCategory by remember { mutableStateOf("") }
    var showForestCategoryDropdown by remember { mutableStateOf(false) }
    var forestOwner by remember { mutableStateOf("") }
    var remediationProposal by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }

    var selectedPhotoUris by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var selectedExtractPdfs by remember { mutableStateOf<List<java.io.File>>(emptyList()) }
    var signatureReviewerPath by remember { mutableStateOf("") }
    var signatureCreatorPath by remember { mutableStateOf("") }
    var showCauseDropdown by remember { mutableStateOf(false) }

    LaunchedEffect(editLogId) {
        if (editLogId != null) {
            val log = db.naturalImpactLogDao().getById(editLogId)
            if (log != null) {
                impactType = log.impactType
                selectedCause = log.cause
                otherCause = log.otherCause
                fireSeverity = log.fireSeverity
                affectedArea = log.affectedArea
                affectedAreaHa = if (log.affectedAreaHa > 0) log.affectedAreaHa.toString() else ""
                statusBefore = log.statusBefore
                statusAfter = log.statusAfter
                resourceDamage = log.resourceDamage
                damageVolume = log.damageVolume
                occurrenceTime = log.occurrenceTime
                compartment = log.compartment
                subCompartment = log.subCompartment
                plot = log.plot
                forestCategory = log.forestCategory.ifEmpty { log.damagedForestType }
                forestOwner = log.forestOwner
                remediationProposal = log.remediationProposal
                notes = log.notes
                selectedPhotoUris = log.photoPath?.split("|")?.filter { it.isNotEmpty() }?.map { Uri.parse(it) } ?: emptyList()
                selectedExtractPdfs = com.baoverung.app.util.MapExtractAttachmentHelper.resolveExtractPdfFiles(context, log.mapExtractPdfPath)
                signatureReviewerPath = log.signatureReviewerPath
                signatureCreatorPath = log.signatureCreatorPath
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
    val currentSystem = CoordinateSystemConverter.SYSTEMS.find { it.id == activeCoordSystemId }
        ?: CoordinateSystemConverter.SYSTEMS.firstOrNull()
        ?: CoordinateSystemConverter.getActiveSystem(activeCoordSystemId)
    val (dX, dY) = if (currLoc != null) CoordinateSystemConverter.fromWgs84(currLoc.latitude, currLoc.longitude, currentSystem) else Pair(0.0, 0.0)
    val coordDisplay = if (currLoc != null) CoordinateSystemConverter.formatCoordinateDisplay(dX, dY, currentSystem, provinceName) else "Đang tìm GPS..."

    fun dispatchSubmit(shouldReport: Boolean) {
        if (currLoc == null && editLogId == null) {
            android.widget.Toast.makeText(context, "Chưa có tọa độ thực địa!", android.widget.Toast.LENGTH_SHORT).show()
            return
        }
        val parsedHa = affectedAreaHa.trim().replace(',', '.').toDoubleOrNull() ?: 0.0
        onSubmit(
            impactType, selectedCause, otherCause, fireSeverity, affectedArea, parsedHa,
            statusBefore, statusAfter, resourceDamage, damageVolume, occurrenceTime,
            compartment, subCompartment, plot, forestCategory, forestOwner, remediationProposal, notes,
            selectedPhotoUris.map { it.toString() }, editLogId, shouldReport,
            com.baoverung.app.ui.components.JournalSignaturePaths(signatureReviewerPath, signatureCreatorPath),
            selectedExtractPdfs.map { it.absolutePath }
        )
        onBack()
    }

    val accentColor = Color(0xFFD97706)
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            JournalFormTopBar(
                title = if (editLogId != null) "CHỈNH SỬA TÁC ĐỘNG TỰ NHIÊN" else "NHẬT KÝ TÁC ĐỘNG TỰ NHIÊN",
                subtitle = "Cán bộ: $userName • $sysTimeStr",
                accentColor = Color(0xFFFBBF24),
                onBack = onBack
            )
        },
        bottomBar = {
            JournalStickyBottomBar(
                accentColor = accentColor,
                onSaveLocal = { dispatchSubmit(false) },
                onSaveAndReport = { dispatchSubmit(true) }
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier.padding(paddingValues).padding(horizontal = 16.dp).verticalScroll(scrollState),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Spacer(modifier = Modifier.height(6.dp))

            JournalSectionCard(
                title = "1. VỊ TRÍ & TỌA ĐỘ PHÁT HIỆN",
                icon = Icons.Default.LocationOn,
                accentColor = accentColor
            ) {
                Text(coordDisplay, fontWeight = FontWeight.Black, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface)
                if (currLoc != null) {
                    Text("Độ cao: ${String.format("%.1f m", currLoc.altitude)} • Hệ thống: $sysTimeStr", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            // Section 2: Địa danh & Hiện trạng rừng
            Text("2. ĐỊA DANH & HIỆN TRẠNG RỪNG", fontWeight = FontWeight.Black, fontSize = 13.sp, color = MaterialTheme.colorScheme.primary)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = compartment, onValueChange = { compartment = it }, label = { Text("Tiểu khu (TK)") }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp))
                OutlinedTextField(value = subCompartment, onValueChange = { subCompartment = it }, label = { Text("Khoảnh (K)") }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp))
                OutlinedTextField(value = plot, onValueChange = { plot = it }, label = { Text("Lô (L)") }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp))
            }
            ExposedDropdownMenuBox(
                expanded = showForestCategoryDropdown,
                onExpandedChange = { showForestCategoryDropdown = !showForestCategoryDropdown }
            ) {
                OutlinedTextField(
                    value = forestCategory,
                    onValueChange = { forestCategory = it },
                    label = { Text("Loại rừng (Đặc dụng / Phòng hộ / Sản xuất)") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = showForestCategoryDropdown) },
                    modifier = Modifier.fillMaxWidth().menuAnchor(),
                    shape = RoundedCornerShape(12.dp)
                )
                ExposedDropdownMenu(
                    expanded = showForestCategoryDropdown,
                    onDismissRequest = { showForestCategoryDropdown = false }
                ) {
                    DropdownMenuItem(text = { Text("Để trống") }, onClick = { forestCategory = ""; showForestCategoryDropdown = false })
                    com.baoverung.app.repository.ForestClassificationRepository.THREE_FOREST_CATEGORIES.forEach { cat ->
                        DropdownMenuItem(text = { Text(cat) }, onClick = { forestCategory = cat; showForestCategoryDropdown = false })
                    }
                }
            }
            OutlinedTextField(value = forestOwner, onValueChange = { forestOwner = it }, label = { Text("Lâm phần") }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp))

            // Section 3: Loại hình & Nguyên nhân tự nhiên
            Text("3. LOẠI HÌNH & NGUYÊN NHÂN TÁC ĐỘNG", fontWeight = FontWeight.Black, fontSize = 13.sp, color = MaterialTheme.colorScheme.primary)
            ExposedDropdownMenuBox(
                expanded = showImpactTypeDropdown,
                onExpandedChange = { showImpactTypeDropdown = !showImpactTypeDropdown }
            ) {
                OutlinedTextField(
                    value = impactType,
                    onValueChange = { impactType = it },
                    label = { Text("Loại hình tác động") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = showImpactTypeDropdown) },
                    modifier = Modifier.fillMaxWidth().menuAnchor(),
                    shape = RoundedCornerShape(12.dp)
                )
                ExposedDropdownMenu(
                    expanded = showImpactTypeDropdown,
                    onDismissRequest = { showImpactTypeDropdown = false }
                ) {
                    DropdownMenuItem(text = { Text("Để trống") }, onClick = { impactType = ""; showImpactTypeDropdown = false })
                    impactTypes.forEach { item ->
                        DropdownMenuItem(text = { Text(item) }, onClick = { impactType = item; showImpactTypeDropdown = false })
                    }
                }
            }
            ExposedDropdownMenuBox(
                expanded = showCauseDropdown,
                onExpandedChange = { showCauseDropdown = !showCauseDropdown }
            ) {
                OutlinedTextField(
                    value = selectedCause,
                    onValueChange = { selectedCause = it },
                    label = { Text("Nguyên nhân chi tiết") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = showCauseDropdown) },
                    modifier = Modifier.fillMaxWidth().menuAnchor(),
                    shape = RoundedCornerShape(12.dp)
                )
                ExposedDropdownMenu(
                    expanded = showCauseDropdown,
                    onDismissRequest = { showCauseDropdown = false }
                ) {
                    DropdownMenuItem(text = { Text("Để trống") }, onClick = { selectedCause = ""; showCauseDropdown = false })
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
            ExposedDropdownMenuBox(
                expanded = showSeverityDropdown,
                onExpandedChange = { showSeverityDropdown = !showSeverityDropdown }
            ) {
                OutlinedTextField(
                    value = fireSeverity,
                    onValueChange = { fireSeverity = it },
                    label = { Text("Mức độ / Cấp độ thiệt hại") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = showSeverityDropdown) },
                    modifier = Modifier.fillMaxWidth().menuAnchor(),
                    shape = RoundedCornerShape(12.dp)
                )
                ExposedDropdownMenu(
                    expanded = showSeverityDropdown,
                    onDismissRequest = { showSeverityDropdown = false }
                ) {
                    DropdownMenuItem(text = { Text("Để trống") }, onClick = { fireSeverity = ""; showSeverityDropdown = false })
                    severityLevels.forEach { level ->
                        DropdownMenuItem(text = { Text(level) }, onClick = { fireSeverity = level; showSeverityDropdown = false })
                    }
                }
            }

            // Section 4: Diện tích và hiện trạng biến động
            Text("4. DIỆN TÍCH VÀ BIẾN ĐỘNG RỪNG", fontWeight = FontWeight.Black, fontSize = 13.sp, color = MaterialTheme.colorScheme.primary)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = affectedAreaHa, onValueChange = { affectedAreaHa = it }, label = { Text("Diện tích (ha)") }, placeholder = { Text("Ví dụ: 2.5") }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp))
                OutlinedTextField(value = affectedArea, onValueChange = { affectedArea = it }, label = { Text("Mô tả diện tích") }, modifier = Modifier.weight(1.5f), shape = RoundedCornerShape(12.dp))
            }
            OutlinedTextField(value = statusBefore, onValueChange = { statusBefore = it }, label = { Text("Trạng thái rừng trước tác động") }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp))
            OutlinedTextField(value = statusAfter, onValueChange = { statusAfter = it }, label = { Text("Trạng thái rừng sau tác động") }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp))

            // Section 5: Mức độ thiệt hại & Khối lượng
            Text("5. THIỆT HẠI TÀI NGUYÊN & KHỐI LƯỢNG", fontWeight = FontWeight.Black, fontSize = 13.sp, color = MaterialTheme.colorScheme.primary)
            OutlinedTextField(value = resourceDamage, onValueChange = { resourceDamage = it }, label = { Text("Số lượng cây, mức độ thiệt hại tài nguyên") }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp))
            OutlinedTextField(value = damageVolume, onValueChange = { damageVolume = it }, label = { Text("Khối lượng / Trữ lượng thiệt hại (m³, ster...)") }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp))

            // Section 6: Thời điểm, khắc phục & Ghi chú
            Text("6. THỜI ĐIỂM, KHẮC PHỤC & GHI CHÚ", fontWeight = FontWeight.Black, fontSize = 13.sp, color = MaterialTheme.colorScheme.primary)
            OutlinedTextField(value = occurrenceTime, onValueChange = { occurrenceTime = it }, label = { Text("Thời điểm xảy ra (ví dụ: Khoảng 10h ngày 05/08)") }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp))
            OutlinedTextField(value = remediationProposal, onValueChange = { remediationProposal = it }, label = { Text("Đề xuất biện pháp khắc phục") }, minLines = 2, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp))
            OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Ghi chú bổ sung") }, minLines = 2, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp))

            JournalPhotoAttachmentCard(
                selectedPhotoUris = selectedPhotoUris,
                accentColor = accentColor,
                onCaptureClick = { navController.navigate("camera_capture") },
                onPickClick = { photoPickerLauncher.launch("image/*") }
            )

            JournalMapExtractAttachmentCard(
                selectedExtractPdfs = selectedExtractPdfs,
                onSelectedChanged = { selectedExtractPdfs = it }
            )

            // 2 ô ký vẽ nét
            Text("CHỮ KÝ XÁC NHẬN (VẼ NÉT TRÊN MÀN HÌNH)", fontWeight = FontWeight.Black, fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
            com.baoverung.app.ui.components.SignaturePadField(
                title = "ĐẠI DIỆN ĐƠN VỊ",
                signaturePath = signatureReviewerPath,
                filePrefix = "ni_reviewer",
                onSignatureChanged = { signatureReviewerPath = it }
            )
            com.baoverung.app.ui.components.SignaturePadField(
                title = "NGƯỜI LẬP BIÊN BẢN",
                signerName = userName,
                signaturePath = signatureCreatorPath,
                filePrefix = "ni_creator",
                onSignatureChanged = { signatureCreatorPath = it }
            )
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}
