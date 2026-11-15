package com.baoverung.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.baoverung.app.gis.CoordinateSystem
import com.baoverung.app.gis.CoordinateSystemConverter

@Composable
fun SystemSelector(selected: CoordinateSystem, onSelect: (CoordinateSystem) -> Unit) {
    var showDialog by remember { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxWidth()) {
        OutlinedButton(
            onClick = { showDialog = true },
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
            shape = RoundedCornerShape(10.dp)
        ) {
            Icon(
                if (selected.projection == "WGS84") Icons.Default.Public else Icons.Default.Map,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                selected.name,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.Left,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
            Icon(Icons.Default.ArrowDropDown, null)
        }
    }

    if (showDialog) {
        var currentSelected by remember(selected) { mutableStateOf(selected) }
        var searchQuery by remember { mutableStateOf("") }
        var customCmText by remember(selected) {
            mutableStateOf(if (selected.centralMeridian > 0.0) selected.centralMeridian.toString() else "107.75")
        }

        // modeTab: 0 = VN-2000 Múi 3°, 1 = VN-2000 Múi 6°, 2 = WGS-84 & Quốc tế
        var modeTab by remember(selected) {
            mutableIntStateOf(
                when {
                    selected.projection == "WGS84" || selected.projection == "UTM" || selected.centralMeridian == 0.0 -> 2
                    selected.zoneDegrees == 6 -> 1
                    else -> 0
                }
            )
        }

        val allSystems = remember { CoordinateSystemConverter.SYSTEMS }
        val filteredSystems = remember(allSystems, modeTab, searchQuery) {
            val baseList = when (modeTab) {
                2 -> allSystems.filter { it.projection == "WGS84" || it.projection == "UTM" || it.centralMeridian == 0.0 }
                1 -> allSystems.filter { it.projection == "VN2000" && it.zoneDegrees == 6 }
                else -> allSystems.filter { it.projection == "VN2000" && it.zoneDegrees == 3 }
            }
            if (searchQuery.isBlank()) baseList
            else {
                val q = searchQuery.trim().lowercase()
                baseList.filter {
                    it.name.lowercase().contains(q) ||
                    it.id.lowercase().contains(q) ||
                    it.centralMeridian.toString().contains(q)
                }
            }
        }

        Dialog(
            onDismissRequest = { showDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier.fillMaxSize().safeDrawingPadding().padding(14.dp),
                contentAlignment = Alignment.Center
            ) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth(0.95f)
                        .fillMaxHeight(0.86f),
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 12.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(18.dp)
                    ) {
                        // Header
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = CircleShape,
                                modifier = Modifier.size(38.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        Icons.Default.Public,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("CHỌN HỆ CHIẾU TỌA ĐỘ", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                                Text(
                                    "Phân nhóm chuẩn VN-2000 & Quốc tế (${allSystems.size} hệ chiếu)",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(onClick = { showDialog = false }) {
                                Icon(Icons.Default.Close, contentDescription = "Đóng")
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // Live Summary Banner
                        Surface(
                            color = Color(0xFF1B3A24),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, Color(0xFF4CAF50).copy(alpha = 0.6f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    "THÔNG SỐ HỆ CHIẾU ĐANG CHỌN",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFFA5D6A7)
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    currentSelected.name,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.White
                                )
                                val detailText = when (currentSelected.projection) {
                                    "WGS84" -> "EPSG:4326 • Tọa độ Địa lý Quốc tế (Kinh độ / Vĩ độ)"
                                    "UTM" -> "${currentSelected.id} • Kinh tuyến trục (L₀): ${currentSelected.centralMeridian}° • Múi 6° (k₀ = 0.9996)"
                                    else -> {
                                        val k0 = if (currentSelected.zoneDegrees == 3) "0.9999" else "0.9996"
                                        "Kinh tuyến trục (L₀): ${currentSelected.centralMeridian}° • Múi chiếu: ${currentSelected.zoneDegrees}° (k₀ = $k0)"
                                    }
                                }
                                Text(
                                    detailText,
                                    fontSize = 11.sp,
                                    color = Color(0xFFFFF59D),
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // 3 Mode Tabs
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(
                                0 to "VN-2000 Múi 3°",
                                1 to "VN-2000 Múi 6°",
                                2 to "WGS-84 & Quốc tế"
                            ).forEach { (tabIdx, label) ->
                                val isTabSelected = modeTab == tabIdx
                                Surface(
                                    color = if (isTabSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable { modeTab = tabIdx }
                                ) {
                                    Text(
                                        text = label,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isTabSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.padding(vertical = 9.dp, horizontal = 4.dp)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        // Search + Custom KTT Row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                placeholder = {
                                    Text(
                                        if (modeTab == 2) "Tìm hệ tọa độ Quốc tế..." else "Tìm tỉnh/TP hoặc KTT (VD: Lâm Đồng, 107.75)...",
                                        fontSize = 11.sp
                                    )
                                },
                                leadingIcon = { Icon(Icons.Default.Search, null, modifier = Modifier.size(18.dp)) },
                                trailingIcon = {
                                    if (searchQuery.isNotEmpty()) {
                                        IconButton(onClick = { searchQuery = "" }) {
                                            Icon(Icons.Default.Clear, null, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                },
                                singleLine = true,
                                modifier = Modifier.weight(if (modeTab != 2) 1.4f else 1f)
                            )
                            if (modeTab != 2) {
                                OutlinedTextField(
                                    value = customCmText,
                                    onValueChange = { txt ->
                                        customCmText = txt
                                        txt.replace(',', '.').toDoubleOrNull()?.let { v ->
                                            if (v in 100.0..112.0) {
                                                val zd = if (modeTab == 1) 6 else 3
                                                val matched = allSystems.find {
                                                    it.projection == "VN2000" && it.centralMeridian == v && it.zoneDegrees == zd
                                                }
                                                currentSelected = matched ?: CoordinateSystem(
                                                    id = "VN2000_CUSTOM_${v}_${zd}",
                                                    name = "VN-2000 Tùy chỉnh (KTT $v° - Múi $zd°)",
                                                    projection = "VN2000",
                                                    centralMeridian = v,
                                                    zoneDegrees = zd
                                                )
                                            }
                                        }
                                    },
                                    label = { Text("KTT (°)", fontSize = 10.sp) },
                                    singleLine = true,
                                    modifier = Modifier.weight(0.65f)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        // List of Coordinate Systems
                        LazyColumn(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(filteredSystems, key = { it.id }) { sys ->
                                val isSelected = sys.id == currentSelected.id ||
                                    (sys.projection == currentSelected.projection &&
                                        sys.centralMeridian == currentSelected.centralMeridian &&
                                        sys.zoneDegrees == currentSelected.zoneDegrees &&
                                        sys.name == currentSelected.name)
                                Surface(
                                    color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(
                                        if (isSelected) 1.5.dp else 0.5.dp,
                                        if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            currentSelected = sys
                                            if (sys.centralMeridian > 0.0) {
                                                customCmText = sys.centralMeridian.toString()
                                            }
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        RadioButton(
                                            selected = isSelected,
                                            onClick = {
                                                currentSelected = sys
                                                if (sys.centralMeridian > 0.0) {
                                                    customCmText = sys.centralMeridian.toString()
                                                }
                                            }
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = sys.name,
                                                fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                                fontSize = 13.sp,
                                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                            )
                                            val subText = when (sys.projection) {
                                                "WGS84" -> "Tọa độ Địa lý Quốc tế (WGS-84)"
                                                "UTM" -> "Lưới chiếu Quốc tế UTM WGS-84 • KTT: ${sys.centralMeridian}° • Múi 6°"
                                                else -> "Kinh tuyến trục: ${sys.centralMeridian}° • Múi chiếu ${sys.zoneDegrees}°"
                                            }
                                            Text(
                                                text = subText,
                                                fontSize = 11.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        if (sys.centralMeridian > 0.0) {
                                            Surface(
                                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                                                shape = RoundedCornerShape(6.dp)
                                            ) {
                                                Text(
                                                    text = "${sys.centralMeridian}°",
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedButton(
                                onClick = { showDialog = false },
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("HỦY")
                            }
                            Button(
                                onClick = {
                                    onSelect(currentSelected)
                                    showDialog = false
                                },
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(Icons.Default.Check, null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("ÁP DỤNG HỆ CHIẾU", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}
