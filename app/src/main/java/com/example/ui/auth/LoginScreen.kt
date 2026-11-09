package com.baoverung.app.ui.auth

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Forest
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Sync
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.net.Uri
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.launch
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.baoverung.app.R
import com.baoverung.app.data.model.UserSession

@Composable
fun LoginScreen(
    currentSession: UserSession,
    onLogin: (email: String, name: String, phone: String, unit: String, department: String, registrationKey: String, expiry: String, perms: String, autoGpx: Boolean, canSync: Boolean) -> Unit,
    onForceSync: () -> Unit,
    onResetSync: () -> Unit,
    onContinueOffline: () -> Unit,
    onLogout: () -> Unit
) {
    val context = LocalContext.current
    val androidId = remember { 
        android.provider.Settings.Secure.getString(context.contentResolver, android.provider.Settings.Secure.ANDROID_ID) ?: "unknown_device"
    }
    
    val units = listOf("Công ty TNHH MTV ĐTPT ĐẠI THÀNH", "Công ty TNHH MTV Lâm nghiệp Đức Hoà", "Khác")
    val companyDepartments = listOf(
        "Ban Giám Đốc",
        "Phòng QL,SD&PTR",
        "Phân Trường I",
        "Phân Trường II",
        "Phân Trường III",
        "Phân Trường IV",
        "Phân Trường V",
        "Phân Trường VI",
        "Khác"
    )
    val ducHoaDepartments = listOf(
        "Đội QLBVR số 1",
        "Đội QLBVR số 2",
        "Đội QLBVR số 3",
        "Đội QLBVR số 4",
        "Đội QLBVR số 5",
        "Đội cơ động",
        "Văn Phòng",
        "Khác"
    )

    val cloudRepo = remember { com.baoverung.app.repository.CloudSyncRepository() }

    // Suggestions (History-based hints)
    val prefs = remember { context.getSharedPreferences("baoverung_prefs", android.content.Context.MODE_PRIVATE) }
    val suggestName = remember { prefs.getString("last_name", "") ?: "" }
    val suggestEmail = remember { prefs.getString("last_email", "") ?: "" }
    val suggestPhone = remember { prefs.getString("last_phone", "") ?: "" }
    val suggestUnit = remember { prefs.getString("last_unit", "") ?: "" }
    val suggestDept = remember { prefs.getString("last_dept", "") ?: "" }
    val suggestKey = remember { prefs.getString("last_key", "") ?: "" }

    val scrollState = rememberScrollState()
    var emailInput by remember { mutableStateOf("") }
    var nameInput by remember { mutableStateOf("") }
    var phoneInput by remember { mutableStateOf("") }
    
    var unitInput by remember { mutableStateOf("") }
    var otherUnitInput by remember { mutableStateOf("") }
    var departmentInput by remember { mutableStateOf("") }
    var keyInput by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var isCheckingKey by remember { mutableStateOf(false) }
    var showUnitDropdown by remember { mutableStateOf(false) }
    var showDepartmentDropdown by remember { mutableStateOf(false) }


    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(scrollState)
            .testTag("login_screen_box"),
        contentAlignment = Alignment.TopCenter
    ) {
        // Decorative Forest Background (Simulated with a gradient)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(280.dp)
                .background(
                    androidx.compose.ui.graphics.Brush.verticalGradient(
                        colors = listOf(
                            MaterialTheme.colorScheme.primary,
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                            Color.Transparent
                        )
                    )
                )
        )

        Column(
            modifier = Modifier
                .padding(horizontal = 20.dp)
                .padding(top = 40.dp, bottom = 24.dp)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            // App Logo Icon with modern border
            Surface(
                modifier = Modifier.size(110.dp),
                shape = CircleShape,
                color = Color.White,
                border = BorderStroke(4.dp, MaterialTheme.colorScheme.surface),
                shadowElevation = 12.dp
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Image(
                        painter = painterResource(id = R.drawable.app_icon_forestry),
                        contentDescription = "Bảo vệ rừng",
                        modifier = Modifier
                            .size(85.dp)
                            .clip(CircleShape)
                    )
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "BẢO VỆ RỪNG",
                    fontWeight = FontWeight.Black,
                    fontSize = 26.sp,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    letterSpacing = 2.sp
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            if (currentSession.isLoggedIn) {
                // Logged In Card - Professional Look
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                "PHIÊN ĐĂNG NHẬP HOẠT ĐỘNG",
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                                fontWeight = FontWeight.Black,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }

                        Text(currentSession.displayName, fontWeight = FontWeight.ExtraBold, fontSize = 22.sp, color = MaterialTheme.colorScheme.primary)

                        Column(horizontalAlignment = Alignment.Start, verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                            Text("Họ tên: ${currentSession.displayName}", fontSize = 14.sp, fontWeight = FontWeight.Medium)
                            Text("Gmail: ${currentSession.email}", fontSize = 14.sp, fontWeight = FontWeight.Medium)
                            Text("Số điện thoại: ${currentSession.phoneNumber}", fontSize = 14.sp, fontWeight = FontWeight.Medium)
                            Text("Đơn vị: ${currentSession.unit}", fontSize = 14.sp, fontWeight = FontWeight.Medium)
                            Text("Bộ phận: ${currentSession.department}", fontSize = 14.sp, fontWeight = FontWeight.Medium)
                            Text("Quyền hạn: ${currentSession.permissions}", fontSize = 12.sp, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                        }

                        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), thickness = 0.5.dp)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Hạn sử dụng:", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                            Text(currentSession.expiryDate.ifEmpty { "Vĩnh viễn" }, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        }

                        // --- MỤC GOOGLE DRIVE TRONG LỚP HỒ SƠ (DƯỚI DÒNG HẠN SỬ DỤNG) ---
                        val userPrefs = remember { com.baoverung.app.data.local.UserPreferencesManager(context) }
                        GoogleDriveSection(prefs = userPrefs)
                        
                        Spacer(modifier = Modifier.height(12.dp))
                        
                        Button(
                            onClick = onForceSync,
                            modifier = Modifier.fillMaxWidth().height(54.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                        ) {
                            Icon(Icons.Default.CloudSync, null)
                            Spacer(modifier = Modifier.width(10.dp))
                            Text("ĐỒNG BỘ DỮ LIỆU", fontWeight = FontWeight.Bold)
                        }

                        OutlinedButton(
                            onClick = onResetSync,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                        ) {
                            Icon(Icons.Default.History, null)
                            Spacer(modifier = Modifier.width(10.dp))
                            Text("LÀM MỚI LỊCH SỬ")
                        }

                        TextButton(
                            onClick = onLogout,
                            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                        ) {
                            Text("Đăng xuất tài khoản", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            } else {
                // Registration Form - Forestry Theme
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(28.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 6.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Text(
                            "ĐĂNG KÝ THÔNG TIN CÁN BỘ",
                            fontWeight = FontWeight.Black,
                            fontSize = 16.sp,
                            color = MaterialTheme.colorScheme.primary,
                            letterSpacing = 0.5.sp
                        )

                        if (suggestName.isNotEmpty() || suggestEmail.isNotEmpty() || suggestPhone.isNotEmpty() || suggestKey.isNotEmpty()) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth().clickable {
                                    if (suggestName.isNotEmpty()) nameInput = suggestName
                                    if (suggestEmail.isNotEmpty()) emailInput = suggestEmail
                                    if (suggestPhone.isNotEmpty()) phoneInput = suggestPhone
                                    if (suggestUnit.isNotEmpty()) {
                                        if (units.contains(suggestUnit)) {
                                            unitInput = suggestUnit
                                        } else {
                                            unitInput = "Khác"
                                            otherUnitInput = suggestUnit
                                        }
                                    }
                                    if (suggestDept.isNotEmpty()) departmentInput = suggestDept
                                    if (suggestKey.isNotEmpty()) keyInput = suggestKey
                                }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.History, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Bấm vào đây để điền gợi ý lần trước", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }

                        OutlinedTextField(
                            value = nameInput,
                            onValueChange = { nameInput = it },
                            label = { Text("Họ tên cán bộ thực hiện") },
                            leadingIcon = { Icon(Icons.Default.Person, null, tint = MaterialTheme.colorScheme.primary) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            singleLine = true,
                            supportingText = { if (suggestName.isNotEmpty()) Text("Gợi ý: $suggestName", modifier = Modifier.clickable { nameInput = suggestName }) }
                        )

                        OutlinedTextField(
                            value = emailInput,
                            onValueChange = { emailInput = it },
                            label = { Text("Địa chỉ Gmail") },
                            leadingIcon = { Icon(Icons.Default.Email, null, tint = MaterialTheme.colorScheme.primary) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            singleLine = true,
                            supportingText = { if (suggestEmail.isNotEmpty()) Text("Gợi ý: $suggestEmail", modifier = Modifier.clickable { emailInput = suggestEmail }) }
                        )

                        OutlinedTextField(
                            value = phoneInput,
                            onValueChange = { input -> if (input.all { it.isDigit() } && input.length <= 10) phoneInput = input },
                            label = { Text("Số điện thoại liên lạc") },
                            leadingIcon = { Icon(Icons.Default.Phone, null, tint = MaterialTheme.colorScheme.primary) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            supportingText = { if (suggestPhone.isNotEmpty()) Text("Gợi ý: $suggestPhone", modifier = Modifier.clickable { phoneInput = suggestPhone }) }
                        )

                        @OptIn(ExperimentalMaterial3Api::class)
                        ExposedDropdownMenuBox(
                            expanded = showUnitDropdown,
                            onExpandedChange = { showUnitDropdown = !showUnitDropdown }
                        ) {
                            OutlinedTextField(
                                value = unitInput,
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("Đơn vị công tác") },
                                leadingIcon = { Icon(Icons.Default.Business, null, tint = MaterialTheme.colorScheme.primary) },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = showUnitDropdown) },
                                modifier = Modifier.fillMaxWidth().menuAnchor(),
                                shape = RoundedCornerShape(12.dp),
                                supportingText = { if (suggestUnit.isNotEmpty()) Text("Gợi ý: $suggestUnit", modifier = Modifier.clickable { unitInput = suggestUnit }) }
                            )
                            ExposedDropdownMenu(
                                expanded = showUnitDropdown,
                                onDismissRequest = { showUnitDropdown = false }
                            ) {
                                units.forEach { unit ->
                                    DropdownMenuItem(text = { Text(unit) }, onClick = { 
                                        if (unitInput != unit) {
                                            unitInput = unit
                                            departmentInput = ""
                                        }
                                        showUnitDropdown = false 
                                    })
                                }
                            }
                        }

                        if (unitInput == "Khác") {
                            OutlinedTextField(
                                value = otherUnitInput,
                                onValueChange = { otherUnitInput = it },
                                label = { Text("Nhập tên đơn vị công tác") },
                                leadingIcon = { Icon(Icons.Default.Business, null, tint = MaterialTheme.colorScheme.primary) },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                singleLine = true
                            )
                            
                            OutlinedTextField(
                                value = departmentInput,
                                onValueChange = { departmentInput = it },
                                label = { Text("Nhập bộ phận / Phân trường") },
                                leadingIcon = { Icon(Icons.Default.Forest, null, tint = MaterialTheme.colorScheme.primary) },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                singleLine = true
                            )
                        }

                        val currentDeptList = when (unitInput) {
                            "Công ty TNHH MTV ĐTPT ĐẠI THÀNH" -> companyDepartments
                            "Công ty TNHH MTV Lâm nghiệp Đức Hoà" -> ducHoaDepartments
                            else -> null
                        }

                        if (currentDeptList != null) {
                            @OptIn(ExperimentalMaterial3Api::class)
                            ExposedDropdownMenuBox(
                                expanded = showDepartmentDropdown,
                                onExpandedChange = { showDepartmentDropdown = !showDepartmentDropdown }
                            ) {
                                OutlinedTextField(
                                    value = departmentInput,
                                    onValueChange = {},
                                    readOnly = true,
                                    label = { Text("Bộ phận") },
                                    leadingIcon = { Icon(Icons.Default.Forest, null, tint = MaterialTheme.colorScheme.primary) },
                                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = showDepartmentDropdown) },
                                    modifier = Modifier.fillMaxWidth().menuAnchor(),
                                    shape = RoundedCornerShape(12.dp),
                                    supportingText = { if (suggestDept.isNotEmpty()) Text("Gợi ý: $suggestDept", modifier = Modifier.clickable { departmentInput = suggestDept }) }
                                )
                                ExposedDropdownMenu(
                                    expanded = showDepartmentDropdown,
                                    onDismissRequest = { showDepartmentDropdown = false }
                                ) {
                                    currentDeptList.forEach { dept ->
                                        DropdownMenuItem(text = { Text(dept) }, onClick = { departmentInput = dept; showDepartmentDropdown = false })
                                    }
                                }
                            }
                        }

                        OutlinedTextField(
                            value = keyInput,
                            onValueChange = { keyInput = it },
                            label = { Text("Mã kích hoạt") },
                            leadingIcon = { Icon(Icons.Default.VpnKey, null, tint = MaterialTheme.colorScheme.primary) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            singleLine = true,
                            supportingText = { if (suggestKey.isNotEmpty()) Text("Gợi ý: $suggestKey", modifier = Modifier.clickable { keyInput = suggestKey }) }
                        )

                        if (errorMessage != null) {
                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = errorMessage!!,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(12.dp),
                                    textAlign = TextAlign.Center
                                )
                            }
                        }

                        val scope = rememberCoroutineScope()
                        Button(
                            onClick = {
                                val finalUnit = if (unitInput == "Khác") otherUnitInput else unitInput
                                if (nameInput.isBlank() || emailInput.isBlank() || phoneInput.isBlank() || finalUnit.isBlank() || departmentInput.isBlank() || keyInput.isBlank()) {
                                    errorMessage = "Vui lòng nhập đầy đủ thông tin!"
                                } else {
                                    isCheckingKey = true
                                    errorMessage = null
                                    scope.launch {
                                        val userInfo = mapOf(
                                            "name" to nameInput,
                                            "email" to emailInput,
                                            "phone" to phoneInput,
                                            "unit" to finalUnit,
                                            "dept" to departmentInput
                                        )
                                        val validation = cloudRepo.verifyActivationKey(keyInput, androidId, isLogin = true, userInfo = userInfo)
                                        isCheckingKey = false
                                        if (validation.isValid) {
                                            onLogin(emailInput, nameInput, phoneInput, finalUnit, departmentInput, keyInput, validation.message ?: "N/A", validation.permissions, validation.autoGpx, validation.canSync)
                                        } else {
                                            errorMessage = validation.message
                                        }
                                    }
                                }
                            },
                            enabled = !isCheckingKey,
                            modifier = Modifier.fillMaxWidth().height(56.dp).testTag("login_submit_btn"),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                        ) {
                            if (isCheckingKey) {
                                CircularProgressIndicator(modifier = Modifier.size(24.dp), color = Color.White)
                            } else {
                                Icon(Icons.Default.CloudUpload, null)
                                Spacer(modifier = Modifier.width(10.dp))
                                Text("KÍCH HOẠT VÀ ĐĂNG KÝ", fontWeight = FontWeight.Black)
                            }
                        }

                        TextButton(
                            onClick = onContinueOffline,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.WifiOff, null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Dùng thử", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "Hệ thống quản lý dữ liệu Bảo vệ rừng",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Tác giả: Nguyễn Bá Hưng - 0983.407.464",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                )
            }
        }
    }
}

@Composable
fun GoogleDriveSection(prefs: com.baoverung.app.data.local.UserPreferencesManager) {
    val context = LocalContext.current
    var isConnected by remember { mutableStateOf(prefs.isGoogleDriveConnected) }
    var googleEmail by remember { mutableStateOf(prefs.googleDriveEmail) }
    var folderUri by remember { mutableStateOf(prefs.googleDriveFolderUri) }
    var isAutoSync by remember { mutableStateOf(prefs.isAutoDriveSyncEnabled) }
    var lastSyncTime by remember { mutableStateOf(prefs.lastDriveSyncTimestamp) }
    val coroutineScope = rememberCoroutineScope()
    val repository = remember { com.baoverung.app.repository.SurveyRepository(context) }
    var isProcessing by remember { mutableStateOf(false) }

    val openTreeLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        uri?.let { targetUri ->
            try {
                val takeFlags = android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                context.contentResolver.takePersistableUriPermission(targetUri, takeFlags)
                prefs.googleDriveFolderUri = targetUri.toString()
                folderUri = targetUri.toString()
                isConnected = true
                prefs.isGoogleDriveConnected = true
                if (prefs.isAutoDriveSyncEnabled) {
                    com.baoverung.app.service.GoogleDriveSyncWorker.schedulePeriodicSync(context)
                }
                Toast.makeText(context, "Đã chọn và cấp quyền tự động ghi vào thư mục Google Drive thành công!", Toast.LENGTH_LONG).show()
            } catch (e: Exception) {
                Toast.makeText(context, "Lỗi cấp quyền thư mục: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
            }
        }
    }

    val createZipDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri: Uri? ->
        uri?.let { targetUri ->
            coroutineScope.launch {
                isProcessing = true
                try {
                    val fullPkg = repository.exportFullDailyReportPackage()
                    val zipFile = fullPkg.zipFile
                    if (zipFile != null && zipFile.exists()) {
                        context.contentResolver.openOutputStream(targetUri)?.use { output ->
                            zipFile.inputStream().use { input -> input.copyTo(output) }
                            output.flush()
                        }
                        val now = System.currentTimeMillis()
                        prefs.lastDriveSyncTimestamp = now
                        lastSyncTime = now
                        Toast.makeText(context, "Đã đẩy thành công Gói báo cáo đầy đủ tệp ZIP (${fullPkg.allAttachmentFiles.size} tệp Word, GPX, Ảnh thực địa) lên Google Drive!", Toast.LENGTH_LONG).show()
                    }
                } catch (e: Exception) {
                    Toast.makeText(context, "Lỗi khi đẩy tệp ZIP: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
                } finally {
                    isProcessing = false
                }
            }
        }
    }

    val openDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        uri?.let { targetUri ->
            coroutineScope.launch {
                isProcessing = true
                try {
                    val jsonString = context.contentResolver.openInputStream(targetUri)?.use { input ->
                        input.bufferedReader().readText()
                    }
                    if (!jsonString.isNullOrEmpty()) {
                        val count = repository.importAllDataFromJsonString(jsonString)
                        val now = System.currentTimeMillis()
                        prefs.lastDriveSyncTimestamp = now
                        lastSyncTime = now
                        Toast.makeText(context, "Đã khôi phục $count bản ghi từ Google Drive!", Toast.LENGTH_LONG).show()
                    }
                } catch (e: Exception) {
                    Toast.makeText(context, "Lỗi khi đọc dữ liệu: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
                } finally {
                    isProcessing = false
                }
            }
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.CloudUpload, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(6.dp))
                Text("GOOGLE DRIVE", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = MaterialTheme.colorScheme.primary)
            }

            if (isConnected || folderUri.isNotEmpty()) {
                Text(
                    text = if (googleEmail.isNotEmpty()) "Tài khoản: $googleEmail" else "Đã liên kết Drive của tôi",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (lastSyncTime > 0) {
                    val formattedTime = java.text.SimpleDateFormat("HH:mm:ss dd/MM/yyyy", java.util.Locale.getDefault()).format(java.util.Date(lastSyncTime))
                    Text("Lần cập nhật gần nhất: $formattedTime", fontSize = 11.sp, color = Color(0xFF2E7D32))
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Tự động đồng bộ báo cáo định kỳ", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        Text("Tự động lưu trên Drive", fontSize = 10.sp, color = MaterialTheme.colorScheme.outline)
                    }
                    Switch(
                        checked = isAutoSync,
                        onCheckedChange = { enabled ->
                            isAutoSync = enabled
                            prefs.isAutoDriveSyncEnabled = enabled
                            if (enabled) {
                                com.baoverung.app.service.GoogleDriveSyncWorker.schedulePeriodicSync(context)
                                Toast.makeText(context, "Đã bật chế độ tự động đồng bộ", Toast.LENGTH_SHORT).show()
                            } else {
                                com.baoverung.app.service.GoogleDriveSyncWorker.cancelSync(context)
                                Toast.makeText(context, "Đã tắt tự động đồng bộ", Toast.LENGTH_SHORT).show()
                            }
                        }
                    )
                }

                if (isProcessing) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.fillMaxWidth().padding(4.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Đang đồng bộ", fontSize = 11.sp)
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Button(
                            onClick = {
                                if (folderUri.isEmpty()) {
                                    openTreeLauncher.launch(null)
                                } else {
                                    coroutineScope.launch {
                                        isProcessing = true
                                        try {
                                            val result = repository.uploadReportPackageToDriveFolder(folderUri)
                                            val now = System.currentTimeMillis()
                                            prefs.lastDriveSyncTimestamp = now
                                            lastSyncTime = now
                                            Toast.makeText(context, result.details, Toast.LENGTH_LONG).show()
                                        } catch (e: Exception) {
                                            Toast.makeText(context, "Lỗi đồng bộ: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
                                        } finally {
                                            isProcessing = false
                                        }
                                    }
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("ĐỒNG BỘ CẬP NHẬT", fontSize = 10.sp)
                        }

                        OutlinedButton(
                            onClick = { openTreeLauncher.launch(null) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("ĐỔI THƯ MỤC DRIVE", fontSize = 10.sp)
                        }
                    }
                }
            } else {
                Text(
                    text = "Bấm bên dưới để chọn thư mục 'Drive của tôi'. Tự động tạo thư mục theo ngày (YYYY-MM-DD), đồng bộ đầy đủ dữ liệu khảo sát có gắn tên cán bộ và quét kiểm tra chống trùng lặp.",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.outline
                )

                Button(
                    onClick = { openTreeLauncher.launch(null) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Folder, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("CHỌN THƯ MỤC 'DRIVE CỦA TÔI'", fontSize = 11.sp)
                }
            }
        }
    }
}
