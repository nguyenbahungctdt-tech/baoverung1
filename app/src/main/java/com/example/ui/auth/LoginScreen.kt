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
import androidx.compose.material.icons.filled.*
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.baoverung.app.R
import com.baoverung.app.data.model.UserSession

@Composable
fun LoginScreen(
    currentSession: UserSession,
    emailQueueSize: Int = 0,
    onSendPendingEmails: () -> Unit = {},
    onActivateKey: (key: String, onDone: (Boolean, String?) -> Unit) -> Unit = { _, cb -> cb(false, null) },
    onUpdateProfile: (name: String, email: String, phone: String, unit: String, dept: String, onDone: (Boolean, String) -> Unit) -> Unit = { _, _, _, _, _, cb -> cb(false, "") },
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
    val userPrefs = remember { com.baoverung.app.data.local.UserPreferencesManager(context) }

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
        // Modern Gradient Header Banner
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(210.dp)
                .background(
                    androidx.compose.ui.graphics.Brush.verticalGradient(
                        colors = listOf(
                            MaterialTheme.colorScheme.primary,
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.82f),
                            Color.Transparent
                        )
                    )
                )
        )

        Column(
            modifier = Modifier
                .padding(horizontal = 16.dp)
                .padding(top = 24.dp, bottom = 28.dp)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Compact Brand Header Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Surface(
                    modifier = Modifier.size(64.dp),
                    shape = CircleShape,
                    color = Color.White,
                    border = BorderStroke(2.5.dp, MaterialTheme.colorScheme.surface),
                    shadowElevation = 8.dp
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Image(
                            painter = painterResource(id = R.drawable.app_icon_forestry),
                            contentDescription = "Bảo vệ rừng",
                            modifier = Modifier
                                .size(52.dp)
                                .clip(CircleShape)
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "BẢO VỆ RỪNG",
                        fontWeight = FontWeight.Black,
                        fontSize = 20.sp,
                        color = Color.White,
                        letterSpacing = 1.2.sp
                    )
                    Text(
                        text = "Hồ sơ Cán bộ & Cấu hình Đồng bộ",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.White.copy(alpha = 0.9f)
                    )
                }

                Surface(
                    color = if (currentSession.isLoggedIn) Color(0xFF1B5E20).copy(alpha = 0.85f) else Color.Black.copy(alpha = 0.25f),
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.4f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = if (currentSession.isLoggedIn) Icons.Default.VerifiedUser else Icons.Default.WifiOff,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = if (currentSession.isLoggedIn) "Đã kích hoạt" else "Chưa đăng ký",
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp,
                            color = Color.White
                        )
                    }
                }
            }

            // =========================================================================
            // 1. THÔNG TIN CÁN BỘ / ĐĂNG KÝ TÀI KHOẢN
            // =========================================================================
            if (currentSession.isLoggedIn) {
                val isActivated = currentSession.isActivated()
                val profileMissing = isActivated && !currentSession.isProfileFilled()
                var isEditingProfile by remember(currentSession.registrationKey, profileMissing) {
                    mutableStateOf(profileMissing)
                }
                var editName by remember(currentSession.displayName) {
                    mutableStateOf(if (currentSession.displayName == "Khách") "" else currentSession.displayName)
                }
                var editEmail by remember(currentSession.email) {
                    mutableStateOf(if (currentSession.email == "khach@daithanhforest.vn") "" else currentSession.email)
                }
                var editPhone by remember(currentSession.phoneNumber) { mutableStateOf(currentSession.phoneNumber) }
                var editUnit by remember(currentSession.unit) {
                    mutableStateOf(if (currentSession.unit == "BQL/Công ty/ KL") "" else currentSession.unit)
                }
                var editDept by remember(currentSession.department) {
                    mutableStateOf(if (currentSession.department == "Trạm/Phân trường/Tổ/Đội") "" else currentSession.department)
                }
                var isSavingProfile by remember { mutableStateOf(false) }
                var profileFeedback by remember { mutableStateOf<String?>(null) }

                var inlineKeyInput by remember { mutableStateOf("") }
                var inlineKeyChecking by remember { mutableStateOf(false) }
                var inlineKeyError by remember { mutableStateOf<String?>(null) }

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Officer Header + Pencil Edit Icon
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                modifier = Modifier.size(46.dp),
                                shape = CircleShape,
                                color = if (isActivated) MaterialTheme.colorScheme.primaryContainer else Color(0x22F59E0B)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        if (isActivated) Icons.Default.Badge else Icons.Default.PersonOutline,
                                        contentDescription = null,
                                        tint = if (isActivated) MaterialTheme.colorScheme.primary else Color(0xFFF59E0B),
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = currentSession.effectiveName(),
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 17.sp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${currentSession.effectiveDepartment()} • ${currentSession.effectiveUnit()}",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (isActivated) {
                                IconButton(
                                    onClick = {
                                        isEditingProfile = !isEditingProfile
                                        profileFeedback = null
                                    }
                                ) {
                                    Icon(
                                        imageVector = if (isEditingProfile) Icons.Default.Close else Icons.Default.Edit,
                                        contentDescription = "Chỉnh sửa thông tin",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }

                        // Device & Key Status Strip
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (isActivated) Color(0x1810B981) else Color(0x18F59E0B),
                            border = BorderStroke(1.dp, if (isActivated) Color(0xFF10B981).copy(alpha = 0.4f) else Color(0xFFF59E0B).copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (isActivated) "KEY: ${currentSession.registrationKey}" else "CHẾ ĐỘ CƠ BẢN (Chưa kích hoạt Key)",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isActivated) Color(0xFF059669) else Color(0xFFD97706)
                                    )
                                    if (isActivated) {
                                        Text(
                                            text = "HSD: ${currentSession.expiryDate.ifEmpty { "Vĩnh viễn" }}",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Text(
                                    text = "ID thiết bị: $androidId",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        if (!isActivated) {
                            // Basic mode: show inline key activation box + default info
                            ProfileInfoRow(icon = Icons.Default.Person, label = "Tên mặc định", value = currentSession.effectiveName())
                            ProfileInfoRow(icon = Icons.Default.Business, label = "Đơn vị mặc định", value = currentSession.effectiveUnit())
                            ProfileInfoRow(icon = Icons.Default.Forest, label = "Bộ phận mặc định", value = currentSession.effectiveDepartment())

                            HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)

                            Text(
                                text = "Nhập mã Key để mở khóa toàn bộ tính năng (Nhật ký, Trích lục, Sửa đối tượng, Báo cáo Gmail, Drive, GIS đa định dạng):",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            OutlinedTextField(
                                value = inlineKeyInput,
                                onValueChange = {
                                    inlineKeyInput = it.uppercase()
                                    inlineKeyError = null
                                },
                                label = { Text("Mã Key kích hoạt") },
                                placeholder = { Text("VD: BVRXXXXXX") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            )
                            if (!inlineKeyError.isNullOrBlank()) {
                                Text(inlineKeyError!!, color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                            }
                            Button(
                                onClick = {
                                    val k = inlineKeyInput.trim()
                                    if (k.isEmpty()) {
                                        inlineKeyError = "Vui lòng nhập mã Key!"
                                        return@Button
                                    }
                                    inlineKeyChecking = true
                                    inlineKeyError = null
                                    onActivateKey(k) { ok, err ->
                                        inlineKeyChecking = false
                                        if (ok) {
                                            inlineKeyInput = ""
                                            Toast.makeText(context, "Kích hoạt Key thành công!", Toast.LENGTH_SHORT).show()
                                        } else {
                                            inlineKeyError = err ?: "Mã Key không hợp lệ!"
                                        }
                                    }
                                },
                                enabled = !inlineKeyChecking,
                                modifier = Modifier.fillMaxWidth().height(44.dp),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                if (inlineKeyChecking) {
                                    CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                                } else {
                                    Icon(Icons.Default.Key, null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("XÁC NHẬN MÃ KEY", fontWeight = FontWeight.Bold)
                                }
                            }
                        } else {
                            // Activated Mode: Reminder if profile not yet filled
                            if (profileMissing) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = Color(0x22F59E0B),
                                    border = BorderStroke(1.dp, Color(0xFFF59E0B)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(Icons.Default.WarningAmber, null, tint = Color(0xFFD97706), modifier = Modifier.size(20.dp))
                                        Text(
                                            text = "Bạn chưa điền đầy đủ thông tin hồ sơ. Vui lòng nhập và bấm Xác nhận để đồng bộ lên Web Quản trị.",
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }

                            HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)

                            if (isEditingProfile) {
                                OutlinedTextField(
                                    value = editName,
                                    onValueChange = { editName = it; profileFeedback = null },
                                    label = { Text("Tên cán bộ") },
                                    leadingIcon = { Icon(Icons.Default.Person, null) },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp)
                                )
                                OutlinedTextField(
                                    value = editEmail,
                                    onValueChange = { editEmail = it; profileFeedback = null },
                                    label = { Text("Gmail") },
                                    leadingIcon = { Icon(Icons.Default.Email, null) },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp)
                                )
                                OutlinedTextField(
                                    value = editPhone,
                                    onValueChange = { editPhone = it; profileFeedback = null },
                                    label = { Text("Số điện thoại") },
                                    leadingIcon = { Icon(Icons.Default.Phone, null) },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp)
                                )
                                OutlinedTextField(
                                    value = editUnit,
                                    onValueChange = { editUnit = it; profileFeedback = null },
                                    label = { Text("Đơn vị (BQL / Công ty / KL)") },
                                    leadingIcon = { Icon(Icons.Default.Business, null) },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp)
                                )
                                OutlinedTextField(
                                    value = editDept,
                                    onValueChange = { editDept = it; profileFeedback = null },
                                    label = { Text("Bộ phận (Trạm / Phân trường / Tổ / Đội)") },
                                    leadingIcon = { Icon(Icons.Default.Forest, null) },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp)
                                )
                                if (!profileFeedback.isNullOrBlank()) {
                                    Text(profileFeedback!!, color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (!profileMissing) {
                                        OutlinedButton(
                                            onClick = { isEditingProfile = false; profileFeedback = null },
                                            enabled = !isSavingProfile,
                                            modifier = Modifier.weight(1f).height(44.dp),
                                            shape = RoundedCornerShape(12.dp)
                                        ) {
                                            Text("HỦY")
                                        }
                                    }
                                    Button(
                                        onClick = {
                                            isSavingProfile = true
                                            profileFeedback = null
                                            onUpdateProfile(editName, editEmail, editPhone, editUnit, editDept) { ok, msg ->
                                                isSavingProfile = false
                                                if (ok) {
                                                    isEditingProfile = false
                                                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                                } else {
                                                    profileFeedback = msg
                                                }
                                            }
                                        },
                                        enabled = !isSavingProfile,
                                        modifier = Modifier.weight(1.5f).height(44.dp),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        if (isSavingProfile) {
                                            CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                                        } else {
                                            Icon(Icons.Default.CheckCircle, null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("XÁC NHẬN & ĐỒNG BỘ", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                        }
                                    }
                                }
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    ProfileInfoRow(icon = Icons.Default.Person, label = "Tên", value = currentSession.effectiveName())
                                    ProfileInfoRow(icon = Icons.Default.Email, label = "Gmail", value = currentSession.email.ifBlank { "Chưa cập nhật" })
                                    ProfileInfoRow(icon = Icons.Default.Phone, label = "Số điện thoại", value = currentSession.phoneNumber.ifBlank { "Chưa cập nhật" })
                                    ProfileInfoRow(icon = Icons.Default.Business, label = "Đơn vị", value = currentSession.effectiveUnit())
                                    ProfileInfoRow(icon = Icons.Default.Forest, label = "Bộ phận", value = currentSession.effectiveDepartment())
                                }
                            }

                            // Action Buttons Row
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = onForceSync,
                                    modifier = Modifier.weight(1.2f).height(42.dp),
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp)
                                ) {
                                    Icon(Icons.Default.CloudSync, null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("ĐỒNG BỘ", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                }

                                OutlinedButton(
                                    onClick = onResetSync,
                                    modifier = Modifier.weight(1f).height(42.dp),
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 8.dp)
                                ) {
                                    Icon(Icons.Default.History, null, modifier = Modifier.size(15.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("LÀM MỚI", fontWeight = FontWeight.SemiBold, fontSize = 11.sp)
                                }

                                OutlinedButton(
                                    onClick = onLogout,
                                    modifier = Modifier.height(42.dp),
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f)),
                                    contentPadding = PaddingValues(horizontal = 10.dp)
                                ) {
                                    Icon(Icons.Default.Logout, contentDescription = "Đăng xuất", modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            } else {
                // Registration Card
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.AppRegistration, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                            Text(
                                "ĐĂNG KÝ THÔNG TIN CÁN BỘ",
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }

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
                                    Text("Điền nhanh thông tin từ lần đăng nhập trước", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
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
                            singleLine = true
                        )

                        OutlinedTextField(
                            value = emailInput,
                            onValueChange = { emailInput = it },
                            label = { Text("Địa chỉ Gmail") },
                            leadingIcon = { Icon(Icons.Default.Email, null, tint = MaterialTheme.colorScheme.primary) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            singleLine = true
                        )

                        OutlinedTextField(
                            value = phoneInput,
                            onValueChange = { input -> if (input.all { it.isDigit() } && input.length <= 10) phoneInput = input },
                            label = { Text("Số điện thoại liên lạc") },
                            leadingIcon = { Icon(Icons.Default.Phone, null, tint = MaterialTheme.colorScheme.primary) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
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
                                shape = RoundedCornerShape(12.dp)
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
                                    shape = RoundedCornerShape(12.dp)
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
                            singleLine = true
                        )

                        if (errorMessage != null) {
                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = errorMessage!!,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(10.dp),
                                    textAlign = TextAlign.Center
                                )
                            }
                        }

                        val scope = rememberCoroutineScope()
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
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
                                modifier = Modifier.weight(1f).height(46.dp).testTag("login_submit_btn"),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                if (isCheckingKey) {
                                    CircularProgressIndicator(modifier = Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
                                } else {
                                    Icon(Icons.Default.CloudUpload, null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("KÍCH HOẠT & ĐĂNG KÝ", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                }
                            }

                            OutlinedButton(
                                onClick = onContinueOffline,
                                modifier = Modifier.height(46.dp),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Default.WifiOff, null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Dùng thử", fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }

            // =========================================================================
            // 2. ĐỒNG BỘ ĐÁM MÂY GOOGLE DRIVE (ĐỘC LẬP, RÕ RÀNG)
            // =========================================================================
            GoogleDriveSection(prefs = userPrefs)

            // =========================================================================
            // 3. CẤU HÌNH EMAIL NHẬN BÁO CÁO THỰC ĐỊA
            // =========================================================================
            var recipientEmailInput by remember { mutableStateOf(userPrefs.defaultRecipientEmail) }
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.MarkEmailRead, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                            Text(
                                "CẤU HÌNH BÁO CÁO EMAIL",
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Surface(
                            color = if (emailQueueSize > 0) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(
                                text = "Chờ gửi: $emailQueueSize",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (emailQueueSize > 0) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }

                    OutlinedTextField(
                        value = recipientEmailInput,
                        onValueChange = {
                            recipientEmailInput = it
                            userPrefs.defaultRecipientEmail = it
                        },
                        label = { Text("Email nhận báo cáo thực địa mặc định") },
                        leadingIcon = { Icon(Icons.Default.AlternateEmail, null, modifier = Modifier.size(18.dp)) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Tự động đính kèm tệp Word, GPX & ảnh hiện trường",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = onSendPendingEmails,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.height(38.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp)
                        ) {
                            Icon(Icons.Default.Send, null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("GỬI NGAY", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                }
            }

            // =========================================================================
            // 4. THÔNG TIN PHẦN MỀM & TÁC GIẢ
            // =========================================================================
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)),
                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    val logoCtx = LocalContext.current
                    val appLogoBitmap = remember(logoCtx) {
                        androidx.core.content.ContextCompat.getDrawable(logoCtx, R.mipmap.ic_launcher_round)
                            ?.toBitmap(128, 128)?.asImageBitmap()
                    }
                    Surface(
                        modifier = Modifier.size(46.dp),
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.08f)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (appLogoBitmap != null) {
                                Image(
                                    bitmap = appLogoBitmap,
                                    contentDescription = "Logo ứng dụng",
                                    modifier = Modifier
                                        .size(42.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                )
                            } else {
                                Icon(
                                    Icons.Default.VerifiedUser,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            "PHẦN MỀM CHUYÊN NGÀNH LÂM NGHIỆP",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            "Hệ thống tuần tra & GIS Bảo vệ rừng • v1.22",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            "Tác giả: Nguyễn Bá Hưng • ĐT: 0983.407.464",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileInfoRow(icon: ImageVector, label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.8f),
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = "$label:",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(72.dp)
        )
        Text(
            text = value.ifBlank { "—" },
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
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
                Toast.makeText(context, "Đã liên kết thư mục Google Drive thành công!", Toast.LENGTH_LONG).show()
            } catch (e: Exception) {
                Toast.makeText(context, "Lỗi cấp quyền thư mục: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
            }
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = RoundedCornerShape(18.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.CloudDone, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                    Text("SAO LƯU GOOGLE DRIVE", fontWeight = FontWeight.ExtraBold, fontSize = 13.sp, color = MaterialTheme.colorScheme.primary)
                }
                Surface(
                    color = if (isConnected || folderUri.isNotEmpty()) Color(0xFF2E7D32).copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        text = if (isConnected || folderUri.isNotEmpty()) "Đã kết nối" else "Chưa liên kết",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isConnected || folderUri.isNotEmpty()) Color(0xFF2E7D32) else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            if (isConnected || folderUri.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (googleEmail.isNotEmpty()) "Tài khoản: $googleEmail" else "Thư mục: Drive của tôi",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (lastSyncTime > 0) {
                            val formattedTime = java.text.SimpleDateFormat("HH:mm dd/MM/yyyy", java.util.Locale.getDefault()).format(java.util.Date(lastSyncTime))
                            Text("Đồng bộ gần nhất: $formattedTime", fontSize = 11.sp, color = Color(0xFF2E7D32))
                        } else {
                            Text("Tự động lưu gói báo cáo theo ngày", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Switch(
                        checked = isAutoSync,
                        onCheckedChange = { enabled ->
                            isAutoSync = enabled
                            prefs.isAutoDriveSyncEnabled = enabled
                            if (enabled) {
                                com.baoverung.app.service.GoogleDriveSyncWorker.schedulePeriodicSync(context)
                                Toast.makeText(context, "Đã bật tự động đồng bộ Drive", Toast.LENGTH_SHORT).show()
                            } else {
                                com.baoverung.app.service.GoogleDriveSyncWorker.cancelSync(context)
                                Toast.makeText(context, "Đã tắt tự động đồng bộ Drive", Toast.LENGTH_SHORT).show()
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
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("Đang đồng bộ dữ liệu lên Google Drive...", fontSize = 12.sp)
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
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
                            modifier = Modifier.weight(1.2f).height(40.dp),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp)
                        ) {
                            Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("ĐỒNG BỘ NGAY", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }

                        OutlinedButton(
                            onClick = { openTreeLauncher.launch(null) },
                            modifier = Modifier.weight(1f).height(40.dp),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp)
                        ) {
                            Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("ĐỔI THƯ MỤC", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            } else {
                Text(
                    text = "Chọn thư mục trên 'Drive của tôi' để tự động sao lưu báo cáo, quỹ đạo tuần tra và ảnh thực địa theo ngày.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedButton(
                    onClick = { openTreeLauncher.launch(null) },
                    modifier = Modifier.fillMaxWidth().height(42.dp),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Default.CreateNewFolder, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("LIÊN KẾT THƯ MỤC GOOGLE DRIVE", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
