package com.baoverung.app.ui.patrol

import android.content.Intent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.Color
import androidx.navigation.NavController
import com.baoverung.app.repository.ForestClassificationRepository
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DailyJournalFormScreen(
    navController: NavController,
    userEmail: String,
    userName: String,
    editJournalId: Long? = null,
    onSaveJournal: (dateStr: String, content: String, notes: String, weather: String, team: String, compartment: String, color: String) -> Unit,
    onGetLinkedData: suspend (String) -> String,
    onGetJournalById: suspend (Long) -> com.baoverung.app.data.local.entity.DailyJournalEntity?,
    onGetAutoWeather: () -> String,
    onExportWord: (com.baoverung.app.data.local.entity.DailyJournalEntity) -> Unit,
    onSendGmail: (com.baoverung.app.data.local.entity.DailyJournalEntity) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scrollState = rememberScrollState()

    var dateStr by remember { mutableStateOf(SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())) }
    val displayDate = remember(dateStr) { 
        try {
            val date = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).parse(dateStr)
            SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(date!!)
        } catch (e: Exception) { dateStr }
    }

    var content by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var weather by remember { mutableStateOf("") }
    var fireRiskLevel by remember { mutableStateOf(ForestClassificationRepository.FIRE_RISK_LEVELS[0]) }
    var showRiskDropdown by remember { mutableStateOf(false) }

    var patrolTeam by remember { mutableStateOf("") }
    var patrolCompartment by remember { mutableStateOf("") }
    var province by remember { mutableStateOf("") }
    var district by remember { mutableStateOf("") }
    var commune by remember { mutableStateOf("") }
    var forestOwner by remember { mutableStateOf("") }

    var displayColorHex by remember { mutableStateOf("#FF1976D2") }
    var linkedDataSummary by remember { mutableStateOf("Đang tải dữ liệu liên quan...") }
    var isLoaded by remember { mutableStateOf(false) }

    LaunchedEffect(editJournalId) {
        if (editJournalId != null && !isLoaded) {
            val journal = onGetJournalById(editJournalId)
            if (journal != null) {
                dateStr = journal.dateStr
                content = journal.content
                notes = journal.notes
                weather = journal.weather
                fireRiskLevel = journal.fireRiskLevel.ifEmpty { ForestClassificationRepository.FIRE_RISK_LEVELS[0] }
                patrolTeam = journal.patrolTeam
                patrolCompartment = journal.patrolCompartment
                province = journal.province
                district = journal.district
                commune = journal.commune
                forestOwner = journal.forestOwner
                displayColorHex = journal.displayColorHex
            }
            isLoaded = true
        } else if (editJournalId == null) {
            if (weather.isEmpty()) weather = onGetAutoWeather()
            isLoaded = true
        }
    }

    LaunchedEffect(dateStr) {
        linkedDataSummary = onGetLinkedData(dateStr)
    }

    val currentJournalEntity = com.baoverung.app.data.local.entity.DailyJournalEntity(
        id = editJournalId ?: 0L,
        dateStr = dateStr,
        content = content,
        notes = notes,
        userEmail = userEmail,
        linkedDataJson = linkedDataSummary,
        weather = weather,
        fireRiskLevel = fireRiskLevel,
        patrolTeam = patrolTeam,
        patrolCompartment = patrolCompartment,
        province = province,
        district = district,
        commune = commune,
        forestOwner = forestOwner,
        displayColorHex = displayColorHex
    )

    val accentColor = Color(0xFF059669)

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            JournalFormTopBar(
                title = if (editJournalId != null) "CHỈNH SỬA NHẬT KÝ" else "NHẬT KÝ TUẦN TRA HẰNG NGÀY",
                subtitle = "$displayDate • Người lập: $userName",
                accentColor = Color(0xFF34D399),
                onBack = onBack
            )
        },
        bottomBar = {
            JournalStickyBottomBar(
                accentColor = accentColor,
                onSaveLocal = {
                    onSaveJournal(dateStr, content, notes, weather, patrolTeam, patrolCompartment, displayColorHex)
                    onBack()
                },
                onSaveAndReport = {
                    onSaveJournal(dateStr, content, notes, weather, patrolTeam, patrolCompartment, displayColorHex)
                    onSendGmail(currentJournalEntity)
                    onBack()
                }
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(horizontal = 16.dp)
                .verticalScroll(scrollState),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Spacer(modifier = Modifier.height(6.dp))

            JournalSectionCard(
                title = "THÔNG TIN CHUNG & THỜI TIẾT",
                icon = Icons.Default.Cloud,
                accentColor = accentColor
            ) {
                // Weather & Fire Risk
                OutlinedTextField(
                    value = weather,
                    onValueChange = { weather = it },
                    label = { Text("Tình hình thời tiết & Nhiệt độ") },
                    modifier = Modifier.fillMaxWidth(),
                    leadingIcon = { Icon(Icons.Default.Cloud, contentDescription = null) },
                    shape = RoundedCornerShape(12.dp),
                    trailingIcon = {
                        IconButton(onClick = { weather = onGetAutoWeather() }) {
                            Icon(Icons.Default.Refresh, contentDescription = "Cập nhật")
                        }
                    }
                )

                ExposedDropdownMenuBox(
                    expanded = showRiskDropdown,
                    onExpandedChange = { showRiskDropdown = !showRiskDropdown }
                ) {
                    OutlinedTextField(
                        value = fireRiskLevel,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Cấp dự báo cháy rừng (PCCR)") },
                        leadingIcon = { Icon(Icons.Default.LocalFireDepartment, contentDescription = null, tint = Color(0xFFD32F2F)) },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = showRiskDropdown) },
                        modifier = Modifier.fillMaxWidth().menuAnchor(),
                        shape = RoundedCornerShape(12.dp)
                    )
                    ExposedDropdownMenu(
                        expanded = showRiskDropdown,
                        onDismissRequest = { showRiskDropdown = false }
                    ) {
                        ForestClassificationRepository.FIRE_RISK_LEVELS.forEach { level ->
                            DropdownMenuItem(
                                text = { Text(level) },
                                onClick = {
                                    fireRiskLevel = level
                                    showRiskDropdown = false
                                }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = patrolTeam,
                    onValueChange = { patrolTeam = it },
                    label = { Text("Thành phần đoàn tuần tra") },
                    placeholder = { Text("Ví dụ: Hạt kiểm lâm, Trạm BVR số 1...") },
                    modifier = Modifier.fillMaxWidth(),
                    leadingIcon = { Icon(Icons.Default.Group, contentDescription = null) },
                    shape = RoundedCornerShape(12.dp)
                )

                OutlinedTextField(
                    value = patrolCompartment,
                    onValueChange = { patrolCompartment = it },
                    label = { Text("Địa bàn (Tiểu khu / Khoảnh / Lô)") },
                    placeholder = { Text("Ví dụ: TK 120, Khoảnh 2, Lô 1, 2, 3...") },
                    modifier = Modifier.fillMaxWidth(),
                    leadingIcon = { Icon(Icons.Default.Map, contentDescription = null) },
                    shape = RoundedCornerShape(12.dp)
                )
            }

            // Linked Data Auto-Summary
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text("DỮ LIỆU TỰ ĐỘNG KÈM THEO TRONG NGÀY", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.height(8.dp))
                    if (linkedDataSummary.isEmpty() || linkedDataSummary.startsWith("Đang tải")) {
                        Text("Không có dữ liệu thực địa nào được ghi nhận trong hôm nay.", fontSize = 12.sp, fontStyle = androidx.compose.ui.text.font.FontStyle.Italic)
                    } else {
                        Text(linkedDataSummary, fontSize = 12.sp, lineHeight = 18.sp)
                    }
                }
            }

            // Main Content Field
            OutlinedTextField(
                value = content,
                onValueChange = { content = it },
                label = { Text("Nội dung nhật ký công việc *") },
                placeholder = { Text("Nhập chi tiết các hoạt động tuần tra, kiểm tra rừng đã thực hiện...") },
                modifier = Modifier.fillMaxWidth().heightIn(min = 150.dp),
                minLines = 6,
                shape = RoundedCornerShape(12.dp)
            )

            // Notes Field
            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("Ghi chú bổ sung & Đề xuất") },
                modifier = Modifier.fillMaxWidth(),
                leadingIcon = { Icon(Icons.Default.Note, contentDescription = null) },
                shape = RoundedCornerShape(12.dp)
            )

            // Color Picker
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f))
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text("Màu sắc định dạng nhật ký", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        val colors = listOf("#FF1976D2", "#FFD32F2F", "#FF388E3C", "#FFFBC02D", "#FF7B1FA2", "#FFFF3D00")
                        colors.forEach { colorStr ->
                            Surface(
                                onClick = { displayColorHex = colorStr },
                                shape = CircleShape,
                                color = Color(android.graphics.Color.parseColor(colorStr)),
                                modifier = Modifier.size(36.dp),
                                border = if (displayColorHex == colorStr) BorderStroke(3.dp, MaterialTheme.colorScheme.primary) else null
                            ) {}
                        }
                    }
                }
            }

            // Sơ đồ trích lục bản đồ (PDF) đính kèm
            val exportDir = remember(context) {
                val dir = java.io.File(android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOCUMENTS), "BaoVeRung")
                if (!dir.exists()) dir.mkdirs()
                dir
            }
            val mapExtractPdfs = remember(exportDir) {
                exportDir.listFiles { f -> f.name.startsWith("So_Do_Trich_Luc_") && f.extension.equals("pdf", ignoreCase = true) }?.sortedByDescending { it.lastModified() } ?: emptyList()
            }
            val activeExtractPdf = mapExtractPdfs.firstOrNull()

            if (activeExtractPdf != null) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.4f)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.PictureAsPdf, contentDescription = null, tint = Color(0xFFC62828), modifier = Modifier.size(28.dp))
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("SƠ ĐỒ TRÍCH LỤC ĐÍNH KÈM", fontWeight = FontWeight.Bold, fontSize = 11.sp, color = MaterialTheme.colorScheme.primary)
                            Text(activeExtractPdf.name, fontSize = 11.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                        }
                        IconButton(
                            onClick = {
                                try {
                                    val uri = androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", activeExtractPdf)
                                    val intent = Intent(Intent.ACTION_VIEW).apply {
                                        setDataAndType(uri, "application/pdf")
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(Intent.createChooser(intent, "Xem sơ đồ trích lục"))
                                } catch (_: Exception) {
                                    android.widget.Toast.makeText(context, "Không có ứng dụng đọc PDF phù hợp", android.widget.Toast.LENGTH_SHORT).show()
                                }
                            }
                        ) {
                            Icon(Icons.Default.Visibility, contentDescription = "Xem", tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
            }

            // Quick Actions: Export and Share
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { onExportWord(currentJournalEntity) },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Icon(Icons.Default.Description, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("XUẤT WORD", fontSize = 12.sp)
                }

                Button(
                    onClick = { onSendGmail(currentJournalEntity) },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFC62828)),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Icon(Icons.Default.Email, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("BÁO CÁO GMAIL", fontSize = 12.sp)
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            
            Text(
                "Lưu ý: Bạn có thể xuất file Word và gửi trực tiếp qua Gmail cho lãnh đạo theo cấu hình đã mặc định sẵn nội dung và các file kèm theo.",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 16.sp
            )
        }
    }
}
