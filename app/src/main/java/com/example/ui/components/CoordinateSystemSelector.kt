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
                modifier = Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 16.dp, vertical = 24.dp),
                contentAlignment = Alignment.Center
            ) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(0.78f),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 10.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(14.dp)
                    ) {
                        // Header gọn
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                Icons.Default.Public,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                "Chọn hệ chiếu tọa độ",
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            IconButton(
                                onClick = { showDialog = false },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "Đóng", modifier = Modifier.size(18.dp))
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        // Banner tóm tắt 1 dòng gọn
                        val detailText = when (currentSelected.projection) {
                            "WGS84" -> "EPSG:4326 • Địa lý Quốc tế"
                            "UTM" -> "${currentSelected.id} • KTT ${currentSelected.centralMeridian}° • Múi 6°"
                            else -> "KTT ${currentSelected.centralMeridian}° • Múi ${currentSelected.zoneDegrees}°"
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "${currentSelected.name} ($detailText)",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        // 3 Mode Tabs dạng segmented gọn
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(3.dp),
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                listOf(
                                    0 to "VN-2000 3°",
                                    1 to "VN-2000 6°",
                                    2 to "WGS-84 / UTM"
                                ).forEach { (tabIdx, label) ->
                                    val isTabSelected = modeTab == tabIdx
                                    Surface(
                                        color = if (isTabSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .clickable { modeTab = tabIdx }
                                    ) {
                                        Text(
                                            text = label,
                                            fontSize = 11.5.sp,
                                            fontWeight = if (isTabSelected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (isTabSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                            textAlign = TextAlign.Center,
                                            maxLines = 1,
                                            modifier = Modifier.padding(vertical = 7.dp, horizontal = 4.dp)
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        // Search + Custom KTT Row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                placeholder = {
                                    Text(
                                        if (modeTab == 2) "Tìm hệ chiếu..." else "Tìm tỉnh hoặc KTT...",
                                        fontSize = 12.sp
                                    )
                                },
                                leadingIcon = { Icon(Icons.Default.Search, null, modifier = Modifier.size(16.dp)) },
                                trailingIcon = {
                                    if (searchQuery.isNotEmpty()) {
                                        IconButton(onClick = { searchQuery = "" }, modifier = Modifier.size(28.dp)) {
                                            Icon(Icons.Default.Clear, null, modifier = Modifier.size(15.dp))
                                        }
                                    }
                                },
                                singleLine = true,
                                textStyle = LocalTextStyle.current.copy(fontSize = 13.sp),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(if (modeTab != 2) 1.5f else 1f)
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
                                    textStyle = LocalTextStyle.current.copy(fontSize = 13.sp),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.weight(0.65f)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        // List of Coordinate Systems (compact rows)
                        LazyColumn(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            items(filteredSystems, key = { it.id }) { sys ->
                                val isSelected = sys.id == currentSelected.id ||
                                    (sys.projection == currentSelected.projection &&
                                        sys.centralMeridian == currentSelected.centralMeridian &&
                                        sys.zoneDegrees == currentSelected.zoneDegrees &&
                                        sys.name == currentSelected.name)
                                Surface(
                                    color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(
                                        if (isSelected) 1.2.dp else 0.5.dp,
                                        if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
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
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = if (isSelected) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                                            contentDescription = null,
                                            tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = sys.name,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                            fontSize = 13.sp,
                                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        val badgeText = when (sys.projection) {
                                            "WGS84" -> "EPSG:4326"
                                            "UTM" -> "${sys.centralMeridian}° • 6°"
                                            else -> "${sys.centralMeridian}° • ${sys.zoneDegrees}°"
                                        }
                                        Surface(
                                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f),
                                            shape = RoundedCornerShape(6.dp)
                                        ) {
                                            Text(
                                                text = badgeText,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            TextButton(onClick = { showDialog = false }) {
                                Text("Hủy", fontWeight = FontWeight.SemiBold)
                            }
                            Button(
                                onClick = {
                                    onSelect(currentSelected)
                                    showDialog = false
                                },
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                            ) {
                                Icon(Icons.Default.Check, null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Áp dụng", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}
