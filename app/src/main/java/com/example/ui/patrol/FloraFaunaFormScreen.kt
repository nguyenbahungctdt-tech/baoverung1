package com.baoverung.app.ui.patrol

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.BorderStroke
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
import com.baoverung.app.repository.ForestClassificationRepository
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FloraFaunaFormScreen(
    navController: NavController,
    currentLocation: GpsPoint?,
    userName: String,
    activeCoordSystemId: String = "VN2000_3",
    provinceName: String = "",
    editLogId: Long? = null,
    onSubmit: (
        vietnameseName: String,
        scientificName: String,
        protectionGroup: String,
        iucnStatus: String,
        appearance: String,
        features: String,
        count: String,
        density: String,
        treeHeight: String,
        diameterDbh: String,
        habitat: String,
        temp: String,
        humidity: String,
        canopy: String,
        surroundPlants: String,
        specimens: String,
        compartment: String,
        subCompartment: String,
        plot: String,
        forestCategory: String,
        forestOwner: String,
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

    // Form states
    var vietnameseName by remember { mutableStateOf("") }
    var scientificName by remember { mutableStateOf("") }
    var protectionGroup by remember { mutableStateOf("") }
    var showGroupDropdown by remember { mutableStateOf(false) }
    var iucnStatus by remember { mutableStateOf("") }

    var appearanceDescription by remember { mutableStateOf("") }
    var features by remember { mutableStateOf("") }
    var count by remember { mutableStateOf("") }
    var density by remember { mutableStateOf("") }
    var treeHeight by remember { mutableStateOf("") }
    var diameterDbh by remember { mutableStateOf("") }
    var habitatType by remember { mutableStateOf("") }
    var temperature by remember { mutableStateOf("") }
    var humidity by remember { mutableStateOf("") }
    var canopyCover by remember { mutableStateOf("") }
    var surroundingPlants by remember { mutableStateOf("") }
    var specimens by remember { mutableStateOf("") }

    var compartment by remember { mutableStateOf("") }
    var subCompartment by remember { mutableStateOf("") }
    var plot by remember { mutableStateOf("") }
    var forestCategory by remember { mutableStateOf("") }
    var showForestCategoryDropdown by remember { mutableStateOf(false) }
    var forestOwner by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }

    var selectedPhotoUris by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var selectedExtractPdfs by remember { mutableStateOf<List<java.io.File>>(emptyList()) }
    var signatureReviewerPath by remember { mutableStateOf("") }
    var signatureCreatorPath by remember { mutableStateOf("") }

    LaunchedEffect(editLogId) {
        if (editLogId != null) {
            val log = db.floraFaunaLogDao().getById(editLogId)
            if (log != null) {
                vietnameseName = log.vietnameseName
                scientificName = log.scientificName
                protectionGroup = log.protectionGroup
                iucnStatus = log.iucnStatus
                appearanceDescription = log.appearanceDescription
                features = log.features
                count = log.count
                density = log.density
                treeHeight = log.treeHeight
                diameterDbh = log.diameterDbh
                habitatType = log.habitatType
                temperature = log.temperature
                humidity = log.humidity
                canopyCover = log.canopyCover
                surroundingPlants = log.surroundingPlants
                specimens = log.specimens
                compartment = log.compartment
                subCompartment = log.subCompartment
                plot = log.plot
                forestCategory = log.forestCategory
                forestOwner = log.forestOwner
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
    val timeStr = if (currLoc != null) SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.getDefault()).format(Date(currLoc.timestampUtc)) else "Chưa có tọa độ"
    val currentSystem = CoordinateSystemConverter.SYSTEMS.find { it.id == activeCoordSystemId }
        ?: CoordinateSystemConverter.SYSTEMS.firstOrNull()
        ?: CoordinateSystemConverter.getActiveSystem(activeCoordSystemId)
    val (dX, dY) = if (currLoc != null) CoordinateSystemConverter.fromWgs84(currLoc.latitude, currLoc.longitude, currentSystem) else Pair(0.0, 0.0)
    val coordDisplay = if (currLoc != null) CoordinateSystemConverter.formatCoordinateDisplay(dX, dY, currentSystem, provinceName) else "Đang tìm GPS..."

    val accentColor = Color(0xFF0D9488)
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            JournalFormTopBar(
                title = if (editLogId != null) "CHỈNH SỬA ĐỘNG THỰC VẬT" else "NHẬT KÝ ĐỘNG THỰC VẬT RỪNG",
                subtitle = "Cán bộ: $userName • $timeStr",
                accentColor = Color(0xFF2DD4BF),
                onBack = onBack
            )
        },
        bottomBar = {
            JournalStickyBottomBar(
                accentColor = accentColor,
                onSaveLocal = {
                    if (currLoc == null && editLogId == null) {
                        android.widget.Toast.makeText(context, "Chưa có tọa độ thực địa!", android.widget.Toast.LENGTH_SHORT).show()
                        return@JournalStickyBottomBar
                    }
                    onSubmit(
                        vietnameseName, scientificName, protectionGroup, iucnStatus,
                        appearanceDescription, features, count, density, treeHeight, diameterDbh,
                        habitatType, temperature, humidity, canopyCover, surroundingPlants, specimens,
                        compartment, subCompartment, plot, forestCategory, forestOwner, notes,
                        selectedPhotoUris.map { it.toString() }, editLogId, false,
                        com.baoverung.app.ui.components.JournalSignaturePaths(signatureReviewerPath, signatureCreatorPath),
                        selectedExtractPdfs.map { it.absolutePath }
                    )
                    onBack()
                },
                onSaveAndReport = {
                    if (currLoc == null && editLogId == null) {
                        android.widget.Toast.makeText(context, "Chưa có tọa độ thực địa!", android.widget.Toast.LENGTH_SHORT).show()
                        return@JournalStickyBottomBar
                    }
                    onSubmit(
                        vietnameseName, scientificName, protectionGroup, iucnStatus,
                        appearanceDescription, features, count, density, treeHeight, diameterDbh,
                        habitatType, temperature, humidity, canopyCover, surroundingPlants, specimens,
                        compartment, subCompartment, plot, forestCategory, forestOwner, notes,
                        selectedPhotoUris.map { it.toString() }, editLogId, true,
                        com.baoverung.app.ui.components.JournalSignaturePaths(signatureReviewerPath, signatureCreatorPath),
                        selectedExtractPdfs.map { it.absolutePath }
                    )
                    onBack()
                }
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier.padding(paddingValues).padding(horizontal = 16.dp).verticalScroll(scrollState),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Spacer(modifier = Modifier.height(6.dp))

            JournalSectionCard(
                title = "1. VỊ TRÍ & TỌA ĐỘ HIỆN TRƯỜNG",
                icon = Icons.Default.LocationOn,
                accentColor = accentColor
            ) {
                Text(coordDisplay, fontWeight = FontWeight.Black, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface)
                if (currLoc != null) {
                    Text("Độ cao: ${String.format("%.1f m", currLoc.altitude)} • Thời gian: $timeStr", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            // Section 2: Địa danh rừng & Loại rừng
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
                    ForestClassificationRepository.THREE_FOREST_CATEGORIES.forEach { cat ->
                        DropdownMenuItem(text = { Text(cat) }, onClick = { forestCategory = cat; showForestCategoryDropdown = false })
                    }
                }
            }
            OutlinedTextField(value = forestOwner, onValueChange = { forestOwner = it }, label = { Text("Lâm phần") }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp))

            // Section 3: Tên loài & Danh mục bảo vệ NĐ 85/2025/NĐ-CP
            Text("3. TÊN LOÀI VÀ PHÂN NHÓM BẢO VỆ", fontWeight = FontWeight.Black, fontSize = 13.sp, color = MaterialTheme.colorScheme.primary)
            OutlinedTextField(value = vietnameseName, onValueChange = { vietnameseName = it }, label = { Text("Tên loài tiếng Việt") }, placeholder = { Text("Ví dụ: Voọc chà vá chân nâu, Bách xanh...") }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp))
            OutlinedTextField(value = scientificName, onValueChange = { scientificName = it }, label = { Text("Tên khoa học (Scientific Name)") }, placeholder = { Text("Ví dụ: Pygathrix nemaeus...") }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp))

            ExposedDropdownMenuBox(
                expanded = showGroupDropdown,
                onExpandedChange = { showGroupDropdown = !showGroupDropdown }
            ) {
                OutlinedTextField(
                    value = protectionGroup,
                    onValueChange = { protectionGroup = it },
                    label = { Text("Danh mục phân nhóm bảo vệ") },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = showGroupDropdown) },
                    modifier = Modifier.fillMaxWidth().menuAnchor(),
                    shape = RoundedCornerShape(12.dp)
                )
                ExposedDropdownMenu(
                    expanded = showGroupDropdown,
                    onDismissRequest = { showGroupDropdown = false }
                ) {
                    DropdownMenuItem(text = { Text("Để trống") }, onClick = { protectionGroup = ""; showGroupDropdown = false })
                    ForestClassificationRepository.SPECIES_PROTECTION_GROUPS.forEach { grp ->
                        DropdownMenuItem(
                            text = { Text(grp) },
                            onClick = {
                                protectionGroup = grp
                                showGroupDropdown = false
                            }
                        )
                    }
                }
            }
            OutlinedTextField(value = iucnStatus, onValueChange = { iucnStatus = it }, label = { Text("Tình trạng bảo tồn / Sách đỏ (IUCN)") }, placeholder = { Text("Ví dụ: CR, EN, VU, LC...") }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp))

            // Section 4: Đặc điểm sinh thái, hình thái & kích thước
            Text("4. ĐẶC ĐIỂM SINH THÁI VÀ HÌNH THÁI", fontWeight = FontWeight.Black, fontSize = 13.sp, color = MaterialTheme.colorScheme.primary)
            OutlinedTextField(value = appearanceDescription, onValueChange = { appearanceDescription = it }, label = { Text("Mô tả ngoại hình / hình thái") }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp))
            OutlinedTextField(value = features, onValueChange = { features = it }, label = { Text("Bộ phận đặc trưng / Dấu vết") }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = count, onValueChange = { count = it }, label = { Text("Số lượng cá thể") }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp))
                OutlinedTextField(value = density, onValueChange = { density = it }, label = { Text("Mật độ / Khối lượng") }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = treeHeight, onValueChange = { treeHeight = it }, label = { Text("Chiều cao vút ngọn (m)") }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp))
                OutlinedTextField(value = diameterDbh, onValueChange = { diameterDbh = it }, label = { Text("Đường kính D13 (cm)") }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp))
            }

            // Section 5: Sinh cảnh và môi trường sống
            Text("5. SINH CẢNH VÀ MÔI TRƯỜNG SỐNG", fontWeight = FontWeight.Black, fontSize = 13.sp, color = MaterialTheme.colorScheme.primary)
            OutlinedTextField(value = habitatType, onValueChange = { habitatType = it }, label = { Text("Loại sinh cảnh rừng") }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = temperature, onValueChange = { temperature = it }, label = { Text("Nhiệt độ (°C)") }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp))
                OutlinedTextField(value = humidity, onValueChange = { humidity = it }, label = { Text("Độ ẩm (%)") }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp))
            }
            OutlinedTextField(value = canopyCover, onValueChange = { canopyCover = it }, label = { Text("Độ tán che vòm lá (%)") }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp))
            OutlinedTextField(value = surroundingPlants, onValueChange = { surroundingPlants = it }, label = { Text("Thực vật đồng sinh / Các loài xung quanh") }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp))

            // Section 6: Mẫu vật & Ghi chú
            Text("6. MẪU VẬT & GHI CHÚ", fontWeight = FontWeight.Black, fontSize = 13.sp, color = MaterialTheme.colorScheme.primary)
            OutlinedTextField(value = specimens, onValueChange = { specimens = it }, label = { Text("Mẫu vật thu thập (lá, vỏ, dấu vết...)") }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp))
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
                filePrefix = "ff_reviewer",
                onSignatureChanged = { signatureReviewerPath = it }
            )
            com.baoverung.app.ui.components.SignaturePadField(
                title = "NGƯỜI LẬP BIÊN BẢN",
                signerName = userName,
                signaturePath = signatureCreatorPath,
                filePrefix = "ff_creator",
                onSignatureChanged = { signatureCreatorPath = it }
            )
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}
