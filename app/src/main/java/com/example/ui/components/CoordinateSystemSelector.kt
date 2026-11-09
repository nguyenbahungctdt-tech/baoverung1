package com.baoverung.app.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            shape = RoundedCornerShape(10.dp)
        ) {
            Text(selected.name, maxLines = 1, modifier = Modifier.weight(1f), textAlign = TextAlign.Left, fontSize = 14.sp)
            Icon(Icons.Default.ArrowDropDown, null)
        }
    }

    if (showDialog) {
        var searchQuery by remember { mutableStateOf("") }
        val filteredSystems = remember(searchQuery) {
            CoordinateSystemConverter.SYSTEMS.filter { 
                it.name.contains(searchQuery, ignoreCase = true) || it.id.contains(searchQuery, ignoreCase = true)
            }
        }

        val groupedSystems = remember(filteredSystems) {
            filteredSystems.groupBy { 
                when {
                    it.projection == "WGS84" -> "Hệ chiếu Quốc tế (WGS 84)"
                    it.projection == "VN2000" && it.zoneDegrees == 3 -> "VN2000 Múi 3° (Theo Tỉnh)"
                    it.projection == "VN2000" && it.zoneDegrees == 6 -> "VN2000 Múi 6° (Toàn quốc)"
                    it.projection == "UTM" -> "Hệ lưới chiếu UTM WGS 84"
                    it.projection == "HN72" -> "Hệ chiếu HN-72 (Krasovsky)"
                    else -> "Hệ chiếu VN-2000 & Khác"
                }
            }
        }

        Dialog(
            onDismissRequest = { showDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp),
                contentAlignment = Alignment.Center
            ) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth(0.94f)
                        .fillMaxHeight(0.82f),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 10.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(18.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                Icons.Default.Public,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("CHỌN HỆ CHIẾU", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                Text("Tổng số: ${CoordinateSystemConverter.SYSTEMS.size} hệ chiếu", fontSize = 11.sp, color = MaterialTheme.colorScheme.primary)
                            }
                            IconButton(onClick = { showDialog = false }) {
                                Icon(Icons.Default.Close, contentDescription = "Đóng")
                            }
                        }

                        HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))

                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("Tìm kiếm (Tên, Mã EPSG)...", fontSize = 13.sp) },
                            modifier = Modifier.fillMaxWidth(),
                            leadingIcon = { Icon(Icons.Default.Search, null) },
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(onClick = { searchQuery = "" }) {
                                        Icon(Icons.Default.Clear, null)
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp)
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        LazyColumn(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        ) {
                            groupedSystems.forEach { (header, systems) ->
                                item(key = "header_$header") {
                                    Surface(
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                        shape = RoundedCornerShape(6.dp),
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                                    ) {
                                        Text(
                                            text = "$header (${systems.size})",
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                                itemsIndexed(systems, key = { index, sys -> "${sys.id}_${sys.name}_$index" }) { index, sys ->
                                    val isSelected = sys.id == selected.id || (sys.name == selected.name && sys.centralMeridian == selected.centralMeridian)
                                    ListItem(
                                        headlineContent = { 
                                            Text(
                                                sys.name, 
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                                fontSize = 13.sp
                                            ) 
                                        },
                                        supportingContent = {
                                            Text("ID: ${sys.id} | CM: ${sys.centralMeridian}° | Zone: ${sys.zoneDegrees}°", fontSize = 11.sp)
                                        },
                                        leadingContent = { 
                                            Icon(
                                                if (sys.projection == "WGS84") Icons.Default.Public else Icons.Default.Map, 
                                                null,
                                                tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                                            ) 
                                        },
                                        trailingContent = {
                                            if (isSelected) {
                                                Icon(Icons.Default.Check, null, tint = MaterialTheme.colorScheme.primary)
                                            }
                                        },
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable { 
                                                onSelect(sys)
                                                showDialog = false 
                                            }
                                    )
                                }
                            }
                        }

                        HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))

                        Row(
                            horizontalArrangement = Arrangement.End,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Button(
                                onClick = { showDialog = false },
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("ĐÓNG")
                            }
                        }
                    }
                }
            }
        }
    }
}
