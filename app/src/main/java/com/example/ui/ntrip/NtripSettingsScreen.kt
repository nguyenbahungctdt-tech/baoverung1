package com.baoverung.app.ui.ntrip

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.baoverung.app.gnss.rtcm.NtripConfig
import com.baoverung.app.gnss.rtcm.NtripStatus

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NtripSettingsScreen(
    currentConfig: NtripConfig,
    ntripStatus: NtripStatus = NtripStatus.Disconnected,
    onSaveConfig: (NtripConfig) -> Unit,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
    onBack: () -> Unit
) {
    var host by remember { mutableStateOf(currentConfig.host) }
    var portText by remember { mutableStateOf(currentConfig.port.toString()) }
    var mountpoint by remember { mutableStateOf(currentConfig.mountpoint) }
    var username by remember { mutableStateOf(currentConfig.username) }
    var password by remember { mutableStateOf(currentConfig.password) }
    var enableDgps by remember { mutableStateOf(currentConfig.enableDgps) }
    var showPassword by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Cấu hình RTK / Vi sai Base (RTCM3)", fontWeight = FontWeight.Bold, fontSize = 18.sp) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Quay lại")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color(0xFF1B5E20),
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White
                )
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .background(Color(0xFFF5F5F5))
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Status Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text("Trạng thái kết nối Base", fontSize = 14.sp, color = Color.Gray)
                        Spacer(modifier = Modifier.height(4.dp))
                        val (statusText, statusColor) = when (ntripStatus) {
                            is NtripStatus.Connected -> Pair("Đã kết nối (${ntripStatus.mountpoint})", Color(0xFF2E7D32))
                            is NtripStatus.Connecting -> Pair("Đang kết nối...", Color(0xFFF57F17))
                            is NtripStatus.Error -> Pair(ntripStatus.message, Color(0xFFC62828))
                            is NtripStatus.Disconnected -> Pair("Chưa kết nối", Color(0xFF757575))
                        }
                        Text(statusText, fontWeight = FontWeight.Bold, color = statusColor, fontSize = 15.sp)
                    }

                    if (ntripStatus is NtripStatus.Connected) {
                        Button(
                            onClick = onDisconnect,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFC62828))
                        ) {
                            Text("Ngắt kết nối")
                        }
                    } else {
                        Button(
                            onClick = {
                                val p = portText.toIntOrNull() ?: 2101
                                val cfg = NtripConfig(
                                    host = host,
                                    port = p,
                                    mountpoint = mountpoint,
                                    username = username,
                                    password = password,
                                    enableDgps = enableDgps
                                )
                                onSaveConfig(cfg)
                                onConnect()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E7D32))
                        ) {
                            Text("Kết nối")
                        }
                    }
                }
            }

            // Enable DGPS Switch Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Bật Hiệu chỉnh Vi sai Pha (DGPS / RTK)", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text(
                            "Tăng độ chính xác từ 3-5m xuống 0.5m-1m dưới tán rừng bằng dữ liệu RTCM3",
                            fontSize = 12.sp,
                            color = Color.Gray
                        )
                    }
                    Switch(
                        checked = enableDgps,
                        onCheckedChange = { enableDgps = it }
                    )
                }
            }

            // NTRIP Caster Server Settings Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Thông số Trạm Caster NTRIP / CORS", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color(0xFF1B5E20))

                    OutlinedTextField(
                        value = host,
                        onValueChange = { host = it },
                        label = { Text("Địa chỉ IP / Caster Domain") },
                        leadingIcon = { Icon(Icons.Default.Dns, contentDescription = null) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )

                    OutlinedTextField(
                        value = portText,
                        onValueChange = { portText = it },
                        label = { Text("Cổng (Port)") },
                        leadingIcon = { Icon(Icons.Default.Numbers, contentDescription = null) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )

                    OutlinedTextField(
                        value = mountpoint,
                        onValueChange = { mountpoint = it },
                        label = { Text("Điểm kết nối (Mountpoint - VD: VRS_RTCM32)") },
                        leadingIcon = { Icon(Icons.Default.CellTower, contentDescription = null) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )

                    OutlinedTextField(
                        value = username,
                        onValueChange = { username = it },
                        label = { Text("Tên tài khoản (Username)") },
                        leadingIcon = { Icon(Icons.Default.Person, contentDescription = null) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )

                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("Mật khẩu (Password)") },
                        leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
                        trailingIcon = {
                            IconButton(onClick = { showPassword = !showPassword }) {
                                Icon(
                                    imageVector = if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = null
                                )
                            }
                        },
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Button(
                        onClick = {
                            val p = portText.toIntOrNull() ?: 2101
                            val cfg = NtripConfig(
                                host = host,
                                port = p,
                                mountpoint = mountpoint,
                                username = username,
                                password = password,
                                enableDgps = enableDgps
                            )
                            onSaveConfig(cfg)
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1B5E20)),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Icon(Icons.Default.Save, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("LƯU CẤU HÌNH", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
