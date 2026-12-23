package com.baoverung.app.ui.waypoints

import java.io.File
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import android.content.Intent
import android.widget.Toast

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.baoverung.app.ui.components.DetailPhotoGallery
import android.net.Uri
import com.baoverung.app.data.local.entity.DailyJournalEntity
import com.baoverung.app.data.local.entity.PatrolLogEntity
import com.baoverung.app.data.local.entity.TrackLogEntity
import com.baoverung.app.data.local.entity.WaypointEntity
import com.baoverung.app.data.local.entity.PolygonEntity
import com.baoverung.app.data.model.GpsPoint
import com.baoverung.app.gis.CoordinateSystemConverter
import com.baoverung.app.gis.GisAreaCalculator
import com.baoverung.app.gis.SpatialExportFormat
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun EmptyDataTabGuide(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    guideText: String,
    actionLabel: String? = "VỀ MÀN HÌNH BẢN ĐỒ",
    onAction: (() -> Unit)? = null
) {
    Box(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
            ),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                    modifier = Modifier.size(64.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            modifier = Modifier.size(34.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Text(
                    text = title,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
                Text(
                    text = guideText,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    lineHeight = 18.sp
                )
                if (actionLabel != null && onAction != null) {
                    Spacer(modifier = Modifier.height(4.dp))
                    FilledTonalButton(
                        onClick = onAction,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        Icon(Icons.Default.Map, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(actionLabel, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
fun CardStatusIcons(
    isSynced: Boolean,
    isVisible: Boolean,
    onToggleVisibility: () -> Unit,
    onDelete: () -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        Surface(
            color = if (isSynced) Color(0xFF2E7D32).copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceVariant,
            shape = CircleShape
        ) {
            Icon(
                imageVector = if (isSynced) Icons.Default.CloudDone else Icons.Default.CloudQueue,
                contentDescription = if (isSynced) "Đã đồng bộ" else "Chờ đồng bộ",
                tint = if (isSynced) Color(0xFF2E7D32) else Color.Gray,
                modifier = Modifier.padding(4.dp).size(14.dp)
            )
        }
        IconButton(onClick = onToggleVisibility, modifier = Modifier.size(30.dp)) {
            Icon(
                imageVector = if (isVisible) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                contentDescription = "Ẩn/Hiện",
                tint = if (isVisible) MaterialTheme.colorScheme.primary else Color.Gray,
                modifier = Modifier.size(17.dp)
            )
        }
        IconButton(onClick = onDelete, modifier = Modifier.size(30.dp)) {
            Icon(
                imageVector = Icons.Default.DeleteOutline,
                contentDescription = "Xóa",
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(17.dp)
            )
        }
    }
}

@Composable
fun CardActionButtons(
    onEdit: () -> Unit = {},
    onDetail: () -> Unit,
    onReport: () -> Unit,
    onExportSpatial: (() -> Unit)? = null,
    onWord: (() -> Unit)? = null,
    onLocate: (() -> Unit)? = null,
    onNavigate: (() -> Unit)? = null,
    onOpenMap: (() -> Unit)? = null
) {
    Row(
        horizontalArrangement = Arrangement.End,
        modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        onLocate?.let {
            IconButton(onClick = it, modifier = Modifier.size(30.dp)) {
                Icon(Icons.Default.MyLocation, contentDescription = "Định vị trên bản đồ", tint = Color(0xFF00796B), modifier = Modifier.size(16.dp))
            }
        }
        IconButton(onClick = onEdit, modifier = Modifier.size(30.dp)) {
            Icon(Icons.Default.Edit, contentDescription = "Sửa", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
        }
        onReport.let {
            IconButton(onClick = it, modifier = Modifier.size(30.dp)) {
                Icon(Icons.Default.Email, contentDescription = "Báo cáo", tint = Color(0xFFC62828), modifier = Modifier.size(16.dp))
            }
        }
        onExportSpatial?.let {
            IconButton(onClick = it, modifier = Modifier.size(30.dp)) {
                Icon(Icons.Default.IosShare, contentDescription = "Xuất GIS", tint = Color(0xFF00897B), modifier = Modifier.size(16.dp))
            }
        }
        onWord?.let {
            IconButton(onClick = it, modifier = Modifier.size(30.dp)) {
                Icon(Icons.Default.Description, contentDescription = "Xuất Word", tint = Color(0xFF1565C0), modifier = Modifier.size(16.dp))
            }
        }
        TextButton(onClick = onDetail, modifier = Modifier.height(30.dp), contentPadding = PaddingValues(horizontal = 6.dp)) {
            Text("CHI TIẾT", fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }
        onNavigate?.let {
            Spacer(modifier = Modifier.width(4.dp))
            FilledTonalButton(onClick = it, modifier = Modifier.height(30.dp), shape = RoundedCornerShape(8.dp), contentPadding = PaddingValues(horizontal = 8.dp)) {
                Icon(Icons.Default.Navigation, null, modifier = Modifier.size(13.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("DẪN ĐƯỜNG", fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
            }
        }
        onOpenMap?.let {
            Spacer(modifier = Modifier.width(4.dp))
            FilledTonalButton(onClick = it, modifier = Modifier.height(30.dp), shape = RoundedCornerShape(8.dp), contentPadding = PaddingValues(horizontal = 8.dp)) {
                Icon(Icons.Default.Map, null, modifier = Modifier.size(13.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("MỞ ĐƯỜNG", fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
            }
        }
    }
}

@Composable
fun DailyJournalCard(
    journal: DailyJournalEntity,
    isVisible: Boolean = true,
    isGloballyVisible: Boolean = true,
    onDelete: (Long) -> Unit,
    onEdit: (Long) -> Unit,
    onExportWord: (DailyJournalEntity) -> Unit,
    onDetail: (DailyJournalEntity) -> Unit,
    onSendReport: (DailyJournalEntity) -> Unit,
    onUpdateColor: (Long, String) -> Unit = { _, _ -> },
    onLocate: (() -> Unit)? = null
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.3f)),
        border = if (!isGloballyVisible) BorderStroke(1.dp, Color.Red.copy(alpha = 0.5f)) else null
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("NHẬT KÝ NGÀY: ${journal.dateStr}", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = MaterialTheme.colorScheme.primary)
                    if (!isGloballyVisible) {
                        Text("ĐANG ẨN TOÀN CỤC", color = Color.Red, fontSize = 9.sp, fontWeight = FontWeight.Black)
                    }
                }
                CardStatusIcons(journal.isSynced, isVisible, {}, { onDelete(journal.id) })
            }
            Text(journal.content, maxLines = 3, fontSize = 12.sp, lineHeight = 18.sp, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            CardActionButtons(
                onEdit = { onEdit(journal.id) },
                onDetail = { onDetail(journal) },
                onReport = { onSendReport(journal) },
                onWord = { onExportWord(journal) },
                onLocate = onLocate
            )
        }
    }
}

@Composable
fun WaypointCard(
    wp: WaypointEntity,
    isVisible: Boolean,
    isGloballyVisible: Boolean = true,
    systemName: String = "VN2000",
    onToggleVisibility: (Long) -> Unit,
    onDelete: (Long) -> Unit,
    onNavigate: (GpsPoint) -> Unit,
    onDetail: (WaypointEntity) -> Unit,
    onSendWaypointReport: (WaypointEntity) -> Unit,
    onExportSpatial: ((WaypointEntity) -> Unit)? = null,
    onUpdateColor: (Long, String) -> Unit,
    onRename: (Long, String) -> Unit = { _, _ -> },
    onBack: () -> Unit,
    onLocate: (() -> Unit)? = null
) {
    Card(
        modifier = Modifier.fillMaxWidth().testTag("waypoint_card_${wp.id}"),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        border = if (!isGloballyVisible) BorderStroke(1.5.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)) else BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(modifier = Modifier.padding(14.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            val hasPhoto = !wp.photoPath.isNullOrEmpty() && wp.photoPath != "null"
            Box(modifier = Modifier.size(85.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
                if (hasPhoto) {
                    AsyncImage(model = wp.photoPath, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
                } else {
                    Icon(Icons.Default.Place, null, tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f), modifier = Modifier.align(Alignment.Center).size(36.dp))
                }
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(wp.title.ifEmpty { "Điểm không tên" }, fontWeight = FontWeight.Black, fontSize = 15.sp, color = MaterialTheme.colorScheme.primary)
                        if (!isGloballyVisible) Text("ĐANG ẨN TOÀN CỤC", color = Color.Red, fontSize = 9.sp, fontWeight = FontWeight.Black)
                    }
                    CardStatusIcons(wp.isSynced, isVisible, { onToggleVisibility(wp.id) }, { onDelete(wp.id) })
                }
                Surface(color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f), shape = RoundedCornerShape(6.dp)) {
                    val sysObj = CoordinateSystemConverter.SYSTEMS.find { it.name == systemName || it.id == systemName } ?: CoordinateSystemConverter.SYSTEMS[0]
                    val (vx, vy) = CoordinateSystemConverter.fromWgs84(wp.latitude, wp.longitude, sysObj)
                    Text("x=${String.format("%.0f", vx)}, y=${String.format("%.0f", vy)} ($systemName)", modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
                CardActionButtons(
                    onEdit = { onRename(wp.id, wp.title) },
                    onDetail = { onDetail(wp) },
                    onReport = { onSendWaypointReport(wp) },
                    onExportSpatial = onExportSpatial?.let { { it(wp) } },
                    onLocate = onLocate,
                    onNavigate = { onNavigate(GpsPoint(wp.latitude, wp.longitude)); onBack() }
                )
            }
        }
    }
}

@Composable
fun TrackLogCard(
    trk: TrackLogEntity,
    isVisible: Boolean,
    isGloballyVisible: Boolean = true,
    onToggleVisibility: (Long) -> Unit,
    onDelete: (Long) -> Unit,
    onPreview: (TrackLogEntity) -> Unit,
    onDetail: (TrackLogEntity) -> Unit,
    onSendTrackLogReport: (TrackLogEntity) -> Unit,
    onExportSpatial: ((TrackLogEntity) -> Unit)? = null,
    onUpdateColor: (Long, String) -> Unit,
    onRename: (Long, String) -> Unit = { _, _ -> },
    onBack: () -> Unit,
    onLocate: (() -> Unit)? = null
) {
    val dateFormat = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault())
    Card(
        modifier = Modifier.fillMaxWidth().testTag("tracklog_card_${trk.id}"),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(trk.title.ifEmpty { "Vệt đường thực địa" }, fontWeight = FontWeight.Black, fontSize = 15.sp, color = MaterialTheme.colorScheme.primary)
                    if (!isGloballyVisible) Text("ĐANG ẨN TOÀN CỤC", color = Color.Red, fontSize = 9.sp, fontWeight = FontWeight.Black)
                }
                CardStatusIcons(trk.isSynced, isVisible, { onToggleVisibility(trk.id) }, { onDelete(trk.id) })
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(6.dp)) {
                    Text(String.format("%.2f km", trk.totalDistanceMeters / 1000.0), modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp), fontWeight = FontWeight.Black, fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
                }
                Text("Bắt đầu: ${dateFormat.format(Date(trk.startTimeUtc))}", fontSize = 11.sp, color = Color.Gray)
            }
            CardActionButtons(
                onEdit = { onRename(trk.id, trk.title) },
                onDetail = { onDetail(trk) },
                onReport = { onSendTrackLogReport(trk) },
                onExportSpatial = onExportSpatial?.let { { it(trk) } },
                onLocate = onLocate,
                onOpenMap = { onPreview(trk); onBack() }
            )
        }
    }
}

@Composable
fun PatrolLogCard(
    pt: PatrolLogEntity,
    isVisible: Boolean,
    isGloballyVisible: Boolean = true,
    onToggleVisibility: (Long) -> Unit,
    onDelete: (Long) -> Unit,
    onEdit: (Long) -> Unit,
    onSendEmail: (PatrolLogEntity) -> Unit,
    onExportWord: (PatrolLogEntity) -> Unit,
    onDetail: (PatrolLogEntity) -> Unit,
    onUpdateColor: (Long, String) -> Unit = { _, _ -> },
    onRename: (Long, String) -> Unit = { _, _ -> },
    onNavigate: (GpsPoint) -> Unit = {},
    onBack: () -> Unit = {},
    onLocate: (() -> Unit)? = null
) {
    Card(
        modifier = Modifier.fillMaxWidth().testTag("patrol_card_${pt.id}"),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.3f))
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                val firstPhoto = pt.photoPath?.split("|")?.firstOrNull { it.isNotEmpty() && it != "null" }
                Box(modifier = Modifier.size(72.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f))) {
                    if (firstPhoto != null) {
                        AsyncImage(model = firstPhoto, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
                    } else {
                        Icon(Icons.Default.Book, null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.align(Alignment.Center).size(32.dp))
                    }
                }

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(pt.incidentType.ifBlank { "Sự vụ #${pt.id}" }, fontWeight = FontWeight.Black, fontSize = 15.sp, color = MaterialTheme.colorScheme.error)
                            if (!isGloballyVisible) Text("ĐANG ẨN TOÀN CỤC", color = Color.Red, fontSize = 9.sp, fontWeight = FontWeight.Black)
                        }
                        CardStatusIcons(pt.isSynced, isVisible, { onToggleVisibility(pt.id) }, { onDelete(pt.id) })
                    }

                    if (pt.leaderName.isNotBlank()) {
                        Text("Cán bộ: ${pt.leaderName}", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    if (pt.violationLocation.isNotBlank()) {
                        Text("Vị trí: ${pt.violationLocation}", fontSize = 11.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    }
                }
            }
            CardActionButtons(
                onEdit = { onEdit(pt.id) },
                onDetail = { onDetail(pt) },
                onReport = { onSendEmail(pt) },
                onWord = { onExportWord(pt) },
                onLocate = onLocate,
                onNavigate = { onNavigate(GpsPoint(pt.latitude, pt.longitude)); onBack() }
            )
        }
    }
}

@Composable
fun PolygonCard(
    poly: PolygonEntity,
    isVisible: Boolean,
    isGloballyVisible: Boolean = true,
    onToggleVisibility: (Long) -> Unit,
    onDelete: (Long) -> Unit,
    onNavigate: (GpsPoint) -> Unit,
    onDetail: (PolygonEntity) -> Unit,
    onSendReport: (PolygonEntity) -> Unit,
    onExportSpatial: ((PolygonEntity) -> Unit)? = null,
    onUpdateColor: (Long, String) -> Unit,
    onRename: (Long, String) -> Unit = { _, _ -> },
    onBack: () -> Unit,
    onLocate: (() -> Unit)? = null
) {
    Card(
        modifier = Modifier.fillMaxWidth().testTag("polygon_card_${poly.id}"),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.2f)),
        border = if (!isGloballyVisible) BorderStroke(1.dp, Color.Red.copy(alpha = 0.5f)) else null
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.SquareFoot, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(poly.title, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }
                    if (!isGloballyVisible) Text("ĐANG ẨN TOÀN CỤC", color = Color.Red, fontSize = 9.sp, fontWeight = FontWeight.Black)
                }
                CardStatusIcons(poly.isSynced, isVisible, { onToggleVisibility(poly.id) }, { onDelete(poly.id) })
            }
            Text("Diện tích: ${GisAreaCalculator.formatArea(poly.areaSquareMeters)}", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = MaterialTheme.colorScheme.primary)
            CardActionButtons(
                onEdit = { onRename(poly.id, poly.title) },
                onDetail = { onDetail(poly) },
                onReport = { onSendReport(poly) },
                onExportSpatial = onExportSpatial?.let { { it(poly) } },
                onLocate = onLocate,
                onNavigate = { onNavigate(GpsPoint(poly.centroidLat, poly.centroidLon)); onBack() }
            )
        }
    }
}

@Composable
fun NaturalImpactLogCard(
    log: com.baoverung.app.data.local.entity.NaturalImpactLogEntity,
    isVisible: Boolean,
    isGloballyVisible: Boolean = true,
    onToggleVisibility: (Long) -> Unit,
    onDelete: (Long) -> Unit,
    onEdit: (Long) -> Unit,
    onReport: (com.baoverung.app.data.local.entity.NaturalImpactLogEntity) -> Unit,
    onExportWord: (com.baoverung.app.data.local.entity.NaturalImpactLogEntity) -> Unit,
    onDetail: (com.baoverung.app.data.local.entity.NaturalImpactLogEntity) -> Unit,
    onUpdateColor: (Long, String) -> Unit = { _, _ -> },
    onNavigate: (GpsPoint) -> Unit = {},
    onBack: () -> Unit = {},
    onLocate: (() -> Unit)? = null
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        border = if (!isGloballyVisible) BorderStroke(1.dp, Color.Red.copy(alpha = 0.5f)) else BorderStroke(1.dp, Color(0xFFFBC02D).copy(alpha = 0.3f))
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                val firstPhoto = log.photoPath?.split("|")?.firstOrNull { it.isNotEmpty() && it != "null" }
                Box(modifier = Modifier.size(72.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFFFFF9C4))) {
                    if (firstPhoto != null) {
                        AsyncImage(model = firstPhoto, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
                    } else {
                        Icon(Icons.Default.Warning, null, tint = Color(0xFFFBC02D), modifier = Modifier.align(Alignment.Center).size(32.dp))
                    }
                }

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                        Column(modifier = Modifier.weight(1f)) {
                            val cause = if(log.cause=="Khác") log.otherCause else log.cause
                            val displayCause = listOf(log.impactType, cause).filter { it.isNotBlank() }.joinToString(" - ").ifBlank { "Tác động TN #${log.id}" }
                            Text(displayCause, fontWeight = FontWeight.Black, fontSize = 15.sp, color = Color(0xFFF57F17), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                            if (!isGloballyVisible) Text("ĐANG ẨN TOÀN CỤC", color = Color.Red, fontSize = 9.sp, fontWeight = FontWeight.Black)
                        }
                        CardStatusIcons(log.isSynced, isVisible, { onToggleVisibility(log.id) }, { onDelete(log.id) })
                    }
                    val areaLabel = if (log.affectedArea.isNotBlank()) log.affectedArea else if (log.affectedAreaHa > 0) "${log.affectedAreaHa} ha" else ""
                    if (areaLabel.isNotBlank()) {
                        Text("Diện tích: $areaLabel", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            CardActionButtons(
                onEdit = { onEdit(log.id) },
                onDetail = { onDetail(log) },
                onReport = { onReport(log) },
                onWord = { onExportWord(log) },
                onLocate = onLocate,
                onNavigate = { onNavigate(GpsPoint(log.latitude, log.longitude)); onBack() }
            )
        }
    }
}

@Composable
fun FloraFaunaLogCard(
    log: com.baoverung.app.data.local.entity.FloraFaunaLogEntity,
    isVisible: Boolean,
    isGloballyVisible: Boolean = true,
    onToggleVisibility: (Long) -> Unit,
    onDelete: (Long) -> Unit,
    onEdit: (Long) -> Unit,
    onReport: (com.baoverung.app.data.local.entity.FloraFaunaLogEntity) -> Unit,
    onExportWord: (com.baoverung.app.data.local.entity.FloraFaunaLogEntity) -> Unit,
    onDetail: (com.baoverung.app.data.local.entity.FloraFaunaLogEntity) -> Unit,
    onUpdateColor: (Long, String) -> Unit = { _, _ -> },
    onNavigate: (GpsPoint) -> Unit = {},
    onBack: () -> Unit = {},
    onLocate: (() -> Unit)? = null
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        border = if (!isGloballyVisible) BorderStroke(1.dp, Color.Red.copy(alpha = 0.5f)) else BorderStroke(1.dp, Color(0xFF2E7D32).copy(alpha = 0.3f))
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                val firstPhoto = log.photoPath?.split("|")?.firstOrNull { it.isNotEmpty() && it != "null" }
                Box(modifier = Modifier.size(72.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFFE8F5E9))) {
                    if (firstPhoto != null) {
                        AsyncImage(model = firstPhoto, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
                    } else {
                        Icon(Icons.Default.Eco, null, tint = Color(0xFF2E7D32), modifier = Modifier.align(Alignment.Center).size(32.dp))
                    }
                }

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                        Column(modifier = Modifier.weight(1f)) {
                            val ffTitle = log.vietnameseName.ifBlank { log.scientificName.ifBlank { log.appearanceDescription } }.ifBlank { "ĐTV #${log.id}" }
                            Text(ffTitle, fontWeight = FontWeight.Black, fontSize = 15.sp, color = Color(0xFF2E7D32), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                            if (!isGloballyVisible) Text("ĐANG ẨN TOÀN CỤC", color = Color.Red, fontSize = 9.sp, fontWeight = FontWeight.Black)
                        }
                        CardStatusIcons(log.isSynced, isVisible, { onToggleVisibility(log.id) }, { onDelete(log.id) })
                    }
                    if (log.count.isNotBlank()) {
                        Text("Số lượng: ${log.count}", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            CardActionButtons(
                onEdit = { onEdit(log.id) },
                onDetail = { onDetail(log) },
                onReport = { onReport(log) },
                onWord = { onExportWord(log) },
                onLocate = onLocate,
                onNavigate = { onNavigate(GpsPoint(log.latitude, log.longitude)); onBack() }
            )
        }
    }
}

@Composable
fun RenameDialog(
    initialTitle: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var text by remember { mutableStateOf(initialTitle) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Đổi tên dữ liệu", fontWeight = FontWeight.Bold) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text("Tên mới") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(text); onDismiss() }) { Text("ĐỒNG Ý") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("HỦY") }
        }
    )
}

@Composable
fun SpatialExportDialog(
    item: Any,
    onConfirm: (SpatialExportFormat) -> Unit,
    onDismiss: () -> Unit
) {
    val title = when (item) {
        is TrackLogEntity -> "Tracklog: ${item.title.ifEmpty { "Vệt đường" }}"
        is PolygonEntity -> "Vùng: ${item.title.ifEmpty { "Vùng diện tích" }}"
        is WaypointEntity -> "Điểm: ${item.title.ifEmpty { "Điểm khảo sát" }}"
        else -> "Dữ liệu thực địa"
    }

    var selectedFormat by remember { mutableStateOf(SpatialExportFormat.GEOJSON) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text("XUẤT DỮ LIỆU KHÔNG GIAN", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = MaterialTheme.colorScheme.primary)
                Spacer(modifier = Modifier.height(4.dp))
                Text(title, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Chọn định dạng xuất dữ liệu:", fontSize = 13.sp, fontWeight = FontWeight.Medium)

                SpatialExportFormat.entries.forEach { format ->
                    Surface(
                        onClick = { selectedFormat = format },
                        shape = RoundedCornerShape(8.dp),
                        color = if (selectedFormat == format) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = (selectedFormat == format),
                                onClick = { selectedFormat = format }
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = format.displayName,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    color = if (selectedFormat == format) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Định dạng file .${format.extension}",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.outline
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                onConfirm(selectedFormat)
                onDismiss()
            }) {
                Text("XUẤT DỮ LIỆU", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("HỦY") }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WaypointsAndTracksScreen(
    waypoints: List<WaypointEntity>,
    trackLogs: List<TrackLogEntity>,
    patrolLogs: List<PatrolLogEntity>,
    floraFaunaLogs: List<com.baoverung.app.data.local.entity.FloraFaunaLogEntity> = emptyList(),
    naturalImpactLogs: List<com.baoverung.app.data.local.entity.NaturalImpactLogEntity> = emptyList(),
    polygons: List<PolygonEntity> = emptyList(),
    dailyJournals: List<DailyJournalEntity> = emptyList(),
    hiddenWaypointIds: Set<Long> = emptySet(),
    hiddenTrackLogIds: Set<Long> = emptySet(),
    hiddenPatrolLogIds: Set<Long> = emptySet(),
    hiddenFloraFaunaIds: Set<Long> = emptySet(),
    hiddenNaturalImpactIds: Set<Long> = emptySet(),
    hiddenPolygonIds: Set<Long> = emptySet(),
    // Global Visibility States
    showImagesGlobal: Boolean = true,
    showPointsGlobal: Boolean = true,
    showTracklogsGlobal: Boolean = true,
    showLinesGlobal: Boolean = true,
    showPolygonsGlobal: Boolean = true,
    showIncidentsGlobal: Boolean = true,
    showDailyJournalsGlobal: Boolean = true,
    showFloraFaunaGlobal: Boolean = true,
    showNaturalImpactGlobal: Boolean = true,
    showEditedDataGlobal: Boolean = true,
    onToggleWaypointVisibility: (Long) -> Unit = {},
    onToggleTrackLogVisibility: (Long) -> Unit = {},
    onTogglePatrolLogVisibility: (Long) -> Unit = {},
    onToggleFloraFaunaVisibility: (Long) -> Unit = {},
    onToggleNaturalImpactVisibility: (Long) -> Unit = {},
    onTogglePolygonVisibility: (Long) -> Unit = {},
    onSetAllWaypointsVisible: (Boolean) -> Unit = {},
    onSetAllTrackLogsVisible: (Boolean) -> Unit = {},
    onSetAllPatrolLogsVisible: (Boolean) -> Unit = {},
    onSetAllFloraFaunaVisible: (Boolean) -> Unit = {},
    onSetAllNaturalImpactVisible: (Boolean) -> Unit = {},
    onUpdateWaypointColor: (Long, String) -> Unit = { _, _ -> },
    onUpdateTrackLogColor: (Long, String) -> Unit = { _, _ -> },
    onUpdatePolygonColor: (Long, String) -> Unit = { _, _ -> },
    onUpdateWaypointTitle: (Long, String) -> Unit = { _, _ -> },
    onUpdateTrackLogTitle: (Long, String) -> Unit = { _, _ -> },
    onUpdatePolygonTitle: (Long, String) -> Unit = { _, _ -> },
    onUpdatePatrolLogColor: (Long, String) -> Unit = { _, _ -> },
    onUpdatePatrolLogTitle: (Long, String) -> Unit = { _, _ -> },
    onUpdateDailyJournalColor: (Long, String) -> Unit = { _, _ -> },
    onUpdateFloraFaunaColor: (Long, String) -> Unit = { _, _ -> },
    onUpdateNaturalImpactColor: (Long, String) -> Unit = { _, _ -> },
    onDeleteWaypoint: (Long) -> Unit,
    onDeleteTrackLog: (Long) -> Unit,
    onDeletePatrolLog: (Long) -> Unit,
    onDeleteFloraFaunaLog: (Long) -> Unit = {},
    onDeleteNaturalImpactLog: (Long) -> Unit = {},
    onDeletePolygon: (Long) -> Unit = {},
    onDeleteDailyJournal: (Long) -> Unit = {},
    onEditDailyJournal: (Long) -> Unit = {},
    onSendDailyJournalReport: (DailyJournalEntity) -> Unit = {},
    onEditPatrolLog: (Long) -> Unit = {},
    onEditFloraFaunaLog: (Long) -> Unit = {},
    onEditNaturalImpactLog: (Long) -> Unit = {},
    onSendWaypointReport: (WaypointEntity) -> Unit = {},
    onSendTrackLogReport: (TrackLogEntity) -> Unit = {},
    onSendPolygonReport: (PolygonEntity) -> Unit = {},
    onSendFloraFaunaReport: (com.baoverung.app.data.local.entity.FloraFaunaLogEntity) -> Unit = {},
    onSendNaturalImpactReport: (com.baoverung.app.data.local.entity.NaturalImpactLogEntity) -> Unit = {},
    onSendDailyReportByDate: (String) -> Unit = {},
    onDeleteAllDataByDate: (String) -> Unit = {},
    onExportSpatialData: (Any, SpatialExportFormat) -> Unit = { _, _ -> },
    onLocateItem: (Any) -> Unit = {},
    onNavigateToPoint: (GpsPoint) -> Unit,
    onPreviewTrackLog: (TrackLogEntity) -> Unit = {},
    onSendEmailPatrolLog: (PatrolLogEntity) -> Unit = {},
    onExportDailyJournalWord: (DailyJournalEntity) -> Unit = {},
    onExportPatrolLogWord: (PatrolLogEntity) -> Unit = {},
    onExportFloraFaunaWord: (com.baoverung.app.data.local.entity.FloraFaunaLogEntity) -> Unit = {},
    onExportNaturalImpactWord: (com.baoverung.app.data.local.entity.NaturalImpactLogEntity) -> Unit = {},
    onOpenSurveySettings: () -> Unit = {},
    onBack: () -> Unit,
    activeCoordSystemId: String = "VN2000",
    vn2000CentralMeridian: Double = 107.75,
    vn2000ZoneDegrees: Int = 3,
    exportDirectory: File? = null
) {
    val activeSystemObj = remember(activeCoordSystemId, vn2000CentralMeridian, vn2000ZoneDegrees) {
        CoordinateSystemConverter.getActiveSystem(activeCoordSystemId, vn2000CentralMeridian, vn2000ZoneDegrees)
    }
    val activeSystemName = activeSystemObj.name

    val context = LocalContext.current
    val effectiveExportDirectory = remember(exportDirectory) {
        exportDirectory ?: run {
            val publicDir = File(android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOCUMENTS), "BaoVeRung")
            if (publicDir.exists() || publicDir.mkdirs()) publicDir else File(context.getExternalFilesDir(null), "exports").apply { mkdirs() }
        }
    }

    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf(
        "THEO NGÀY" to Icons.Default.CalendarToday,
        "HÌNH ẢNH" to Icons.Default.PhotoCamera,
        "ĐIỂM" to Icons.Default.LocationOn,
        "TRACKLOG" to Icons.Default.DirectionsWalk,
        "ĐƯỜNG (VỆT)" to Icons.Default.Route,
        "VÙNG" to Icons.Default.Category,
        "SỰ VỤ" to Icons.Default.WarningAmber,
        "ĐỘNG THỰC VẬT" to Icons.Default.Pets,
        "TÁC ĐỘNG TN" to Icons.Default.Thunderstorm,
        "HẰNG NGÀY" to Icons.Default.EventNote,
        "TRÍCH LỤC" to Icons.Default.PictureAsPdf,
        "ĐÃ SỬA" to Icons.Default.DesignServices
    )
    var selectedTrackForDetail by remember { mutableStateOf<TrackLogEntity?>(null) }
    var selectedWaypointForDetail by remember { mutableStateOf<WaypointEntity?>(null) }
    var selectedPatrolForDetail by remember { mutableStateOf<PatrolLogEntity?>(null) }
    var selectedPolygonForDetail by remember { mutableStateOf<PolygonEntity?>(null) }
    var selectedJournalForDetail by remember { mutableStateOf<DailyJournalEntity?>(null) }
    var selectedFloraFaunaForDetail by remember { mutableStateOf<com.baoverung.app.data.local.entity.FloraFaunaLogEntity?>(null) }
    var selectedNaturalImpactForDetail by remember { mutableStateOf<com.baoverung.app.data.local.entity.NaturalImpactLogEntity?>(null) }

    var renameItem by remember { mutableStateOf<Pair<Long, String>?>(null) } 
    var renameType by remember { mutableStateOf("") } 
    var exportSpatialTarget by remember { mutableStateOf<Any?>(null) }
    val expandedDates = remember { mutableStateMapOf<String, Boolean>() }
    var pendingDeleteDate by remember { mutableStateOf<Pair<String, Int>?>(null) }

    LaunchedEffect(selectedTab) {
        if (selectedTab != 0) {
            expandedDates.clear()
        }
    }

    val dateFormat = remember { SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Surface(
                color = Color(0xFF0F172A),
                shadowElevation = 4.dp
            ) {
                Column(modifier = Modifier.fillMaxWidth().statusBarsPadding()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.Default.ArrowBack, contentDescription = "Quay lại", tint = Color.White)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text("QUẢN LÝ DỮ LIỆU THỰC ĐỊA", fontWeight = FontWeight.Black, fontSize = 15.sp, color = Color.White)
                            val totalCount = waypoints.size + trackLogs.size + polygons.size + patrolLogs.size + floraFaunaLogs.size + naturalImpactLogs.size
                            Text("$totalCount đối tượng đã lưu • Chạm để xem hoặc bật/tắt", fontSize = 10.5.sp, color = Color(0xFF94A3B8))
                        }
                        IconButton(onClick = onOpenSurveySettings) {
                            Icon(
                                imageVector = Icons.Default.Settings,
                                contentDescription = "Cài đặt dữ liệu khảo sát",
                                tint = Color(0xFF34D399)
                            )
                        }
                    }

                    androidx.compose.foundation.lazy.LazyRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(tabs.size) { index ->
                            val (title, icon) = tabs[index]
                            val isSelected = selectedTab == index
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (isSelected) Color(0xFF10B981) else Color(0xFF1E293B),
                                border = if (isSelected) null else androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF334155)),
                                modifier = Modifier.clickable { selectedTab = index }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        icon,
                                        contentDescription = title,
                                        tint = if (isSelected) Color.White else Color(0xFF94A3B8),
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        title,
                                        fontSize = 11.sp,
                                        fontWeight = if (isSelected) FontWeight.Black else FontWeight.SemiBold,
                                        color = if (isSelected) Color.White else Color(0xFFCBD5E1)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    ) { paddingValues ->
        Column(modifier = Modifier.fillMaxSize().padding(paddingValues)) {
            Spacer(modifier = Modifier.height(6.dp))
            
            when (selectedTab) {
                0 -> { // THEO NGÀY
                    val allItemsByDate = remember(waypoints, trackLogs, patrolLogs, polygons, floraFaunaLogs, naturalImpactLogs, dailyJournals) {
                        val map = mutableMapOf<String, MutableList<Any>>()
                        val dateFmt = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault())
                        val isoFmt = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
                        fun itemTimestamp(obj: Any): Long = when (obj) {
                            is WaypointEntity -> obj.timestampUtc
                            is TrackLogEntity -> obj.startTimeUtc
                            is PatrolLogEntity -> obj.discoveryTimeUtc
                            is com.baoverung.app.data.local.entity.FloraFaunaLogEntity -> obj.timestampUtc
                            is com.baoverung.app.data.local.entity.NaturalImpactLogEntity -> obj.timestampUtc
                            is PolygonEntity -> obj.timestampUtc
                            is DailyJournalEntity -> obj.timestampUtc
                            else -> 0L
                        }
                        waypoints.forEach { map.getOrPut(dateFmt.format(Date(it.timestampUtc))) { mutableListOf() }.add(it) }
                        trackLogs.forEach { map.getOrPut(dateFmt.format(Date(it.startTimeUtc))) { mutableListOf() }.add(it) }
                        patrolLogs.forEach { map.getOrPut(dateFmt.format(Date(it.discoveryTimeUtc))) { mutableListOf() }.add(it) }
                        floraFaunaLogs.forEach { map.getOrPut(dateFmt.format(Date(it.timestampUtc))) { mutableListOf() }.add(it) }
                        naturalImpactLogs.forEach { map.getOrPut(dateFmt.format(Date(it.timestampUtc))) { mutableListOf() }.add(it) }
                        polygons.forEach { map.getOrPut(dateFmt.format(Date(it.timestampUtc))) { mutableListOf() }.add(it) }
                        dailyJournals.forEach { journal ->
                            val dateKey = try {
                                when {
                                    journal.dateStr.matches(Regex("\\d{4}-\\d{2}-\\d{2}")) ->
                                        isoFmt.parse(journal.dateStr)?.let { dateFmt.format(it) }
                                    journal.dateStr.matches(Regex("\\d{2}/\\d{2}/\\d{4}")) -> journal.dateStr
                                    else -> null
                                }
                            } catch (_: Exception) { null } ?: dateFmt.format(Date(journal.timestampUtc))
                            map.getOrPut(dateKey) { mutableListOf() }.add(journal)
                        }
                        map.entries
                            .map { entry -> entry.key to entry.value.sortedByDescending { itemTimestamp(it) } }
                            .sortedByDescending { (key, _) ->
                                try { dateFmt.parse(key)?.time ?: 0L } catch (_: Exception) { 0L }
                            }
                    }
                    if (allItemsByDate.isEmpty()) {
                        EmptyDataTabGuide(
                            icon = Icons.Default.CalendarToday,
                            title = "CHƯA CÓ DỮ LIỆU THỰC ĐỊA THEO NGÀY",
                            guideText = "Để thu thập dữ liệu theo ngày:\n1. Tại màn hình Bản đồ, sử dụng các công cụ Chụp ảnh, Lưu điểm (+), Ghi Tracklog, Đo vẽ Đường/Vùng hoặc Lập biên bản tuần tra.\n2. Hệ thống sẽ tự động phân loại toàn bộ dữ liệu theo từng ngày tại đây để bạn xem lại và gửi Báo cáo tổng hợp ngày.",
                            onAction = onBack
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
                            contentPadding = PaddingValues(vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            allItemsByDate.forEach { (date, items) ->
                                val isExpanded = expandedDates[date] == true
                                item(key = "header_$date") {
                                    Surface(
                                        color = if (isExpanded) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
                                                else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(
                                            1.dp,
                                            if (isExpanded) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                                            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable { expandedDates[date] = !isExpanded }
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(start = 8.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(
                                                modifier = Modifier.weight(1f),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Icon(
                                                    imageVector = if (isExpanded) Icons.Default.KeyboardArrowDown else Icons.Default.KeyboardArrowRight,
                                                    contentDescription = if (isExpanded) "Thu gọn" else "Mở rộng",
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(22.dp)
                                                )
                                                Text(
                                                    text = "NGÀY $date (${items.size} mục)",
                                                    fontWeight = FontWeight.ExtraBold,
                                                    fontSize = 13.sp,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                                            ) {
                                                IconButton(
                                                    onClick = { onSendDailyReportByDate(date) },
                                                    modifier = Modifier.size(36.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.AutoMirrored.Filled.Send,
                                                        contentDescription = "Báo cáo toàn bộ dữ liệu ngày $date",
                                                        tint = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.size(19.dp)
                                                    )
                                                }
                                                IconButton(
                                                    onClick = { pendingDeleteDate = date to items.size },
                                                    modifier = Modifier.size(36.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.DeleteSweep,
                                                        contentDescription = "Xóa toàn bộ dữ liệu ngày $date",
                                                        tint = MaterialTheme.colorScheme.error,
                                                        modifier = Modifier.size(20.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                                if (isExpanded) {
                                    val dayGeoItem = items.firstOrNull { obj ->
                                        (obj is WaypointEntity && (obj.latitude != 0.0 || obj.longitude != 0.0)) ||
                                            (obj is PatrolLogEntity && (obj.latitude != 0.0 || obj.longitude != 0.0)) ||
                                            (obj is com.baoverung.app.data.local.entity.FloraFaunaLogEntity && (obj.latitude != 0.0 || obj.longitude != 0.0)) ||
                                            (obj is com.baoverung.app.data.local.entity.NaturalImpactLogEntity && (obj.latitude != 0.0 || obj.longitude != 0.0)) ||
                                            (obj is PolygonEntity && (obj.centroidLat != 0.0 || obj.centroidLon != 0.0)) ||
                                            obj is TrackLogEntity
                                    }
                                    items(items) { item ->
                                        when (item) {
                                            is WaypointEntity -> WaypointCard(item, !hiddenWaypointIds.contains(item.id), if (!item.photoPath.isNullOrEmpty()) showImagesGlobal else showPointsGlobal, activeSystemName, onToggleWaypointVisibility, onDeleteWaypoint, onNavigateToPoint, { selectedWaypointForDetail = it }, onSendWaypointReport, { exportSpatialTarget = it }, onUpdateWaypointColor, { id, title -> renameItem = id to title; renameType = "WAYPOINT" }, onBack) { onLocateItem(item) }
                                            is TrackLogEntity -> TrackLogCard(item, !hiddenTrackLogIds.contains(item.id), if (item.category == "GPX") showTracklogsGlobal else showLinesGlobal, onToggleTrackLogVisibility, onDeleteTrackLog, onPreviewTrackLog, { selectedTrackForDetail = it }, onSendTrackLogReport, { exportSpatialTarget = it }, onUpdateTrackLogColor, { id, title -> renameItem = id to title; renameType = "TRACK" }, onBack) { onLocateItem(item) }
                                            is PatrolLogEntity -> PatrolLogCard(item, !hiddenPatrolLogIds.contains(item.id), showIncidentsGlobal, onTogglePatrolLogVisibility, onDeletePatrolLog, onEditPatrolLog, onSendEmailPatrolLog, onExportPatrolLogWord, { selectedPatrolForDetail = it }, onUpdatePatrolLogColor, { id, title -> renameItem = id to title; renameType = "PATROL" }, onNavigateToPoint, onBack) { onLocateItem(item) }
                                            is com.baoverung.app.data.local.entity.FloraFaunaLogEntity -> FloraFaunaLogCard(item, !hiddenFloraFaunaIds.contains(item.id), showFloraFaunaGlobal, onToggleFloraFaunaVisibility, onDeleteFloraFaunaLog, onEditFloraFaunaLog, onSendFloraFaunaReport, onExportFloraFaunaWord, { selectedFloraFaunaForDetail = it }, onUpdateFloraFaunaColor, onNavigateToPoint, onBack) { onLocateItem(item) }
                                            is com.baoverung.app.data.local.entity.NaturalImpactLogEntity -> NaturalImpactLogCard(item, !hiddenNaturalImpactIds.contains(item.id), showNaturalImpactGlobal, onToggleNaturalImpactVisibility, onDeleteNaturalImpactLog, onEditNaturalImpactLog, onSendNaturalImpactReport, onExportNaturalImpactWord, { selectedNaturalImpactForDetail = it }, onUpdateNaturalImpactColor, onNavigateToPoint, onBack) { onLocateItem(item) }
                                            is PolygonEntity -> PolygonCard(item, !hiddenPolygonIds.contains(item.id), showPolygonsGlobal, onTogglePolygonVisibility, onDeletePolygon, onNavigateToPoint, { selectedPolygonForDetail = it }, onSendPolygonReport, { exportSpatialTarget = it }, onUpdatePolygonColor, { id, title -> renameItem = id to title; renameType = "POLYGON" }, onBack) { onLocateItem(item) }
                                            is DailyJournalEntity -> DailyJournalCard(item, true, showDailyJournalsGlobal, onDeleteDailyJournal, onEditDailyJournal, onExportDailyJournalWord, { selectedJournalForDetail = it }, onSendDailyJournalReport, onUpdateDailyJournalColor, onLocate = dayGeoItem?.let { geo -> { onLocateItem(geo) } })
                                        }
                                    }
                                }
                            }
                        }
                    }

                    pendingDeleteDate?.let { (dateToDelete, itemCount) ->
                        AlertDialog(
                            onDismissRequest = { pendingDeleteDate = null },
                            icon = { Icon(Icons.Default.DeleteSweep, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                            title = { Text("Xóa toàn bộ dữ liệu ngày $dateToDelete?", fontWeight = FontWeight.Bold) },
                            text = {
                                Text("Bạn có chắc chắn muốn xóa toàn bộ $itemCount mục dữ liệu (bao gồm điểm, hình ảnh, tracklog, đường/vùng và nhật ký) của ngày $dateToDelete không? Hành động này không thể hoàn tác.")
                            },
                            confirmButton = {
                                TextButton(
                                    onClick = {
                                        expandedDates.remove(dateToDelete)
                                        pendingDeleteDate = null
                                        onDeleteAllDataByDate(dateToDelete)
                                    },
                                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                                ) {
                                    Text("XÓA TẤT CẢ", fontWeight = FontWeight.Bold)
                                }
                            },
                            dismissButton = {
                                TextButton(onClick = { pendingDeleteDate = null }) {
                                    Text("HỦY")
                                }
                            }
                        )
                    }
                }
                1 -> { // HÌNH ẢNH
                    val photoWaypoints = waypoints.filter { !it.photoPath.isNullOrEmpty() }.sortedByDescending { it.timestampUtc }
                    if (photoWaypoints.isEmpty()) {
                        EmptyDataTabGuide(
                            icon = Icons.Default.PhotoCamera,
                            title = "CHƯA CÓ HÌNH ẢNH HIỆN TRƯỜNG NÀO",
                            guideText = "Để chụp ảnh hiện trường gắn tọa độ:\n1. Mở màn hình Bản đồ.\n2. Nhấn nút Camera (Chụp ảnh) ở góc dưới bên phải màn hình.\n3. Ảnh chụp sẽ tự động đóng dấu tọa độ VN-2000, độ cao, góc hướng nhìn và lưu vào mục này.",
                            onAction = onBack
                        )
                    } else {
                        LazyColumn(modifier = Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(photoWaypoints) { wp -> WaypointCard(wp, !hiddenWaypointIds.contains(wp.id), showImagesGlobal, activeSystemName, onToggleWaypointVisibility, onDeleteWaypoint, onNavigateToPoint, { selectedWaypointForDetail = it }, onSendWaypointReport, { exportSpatialTarget = it }, onUpdateWaypointColor, { id, title -> renameItem = id to title; renameType = "WAYPOINT" }, onBack) { onLocateItem(wp) } }
                        }
                    }
                }
                2 -> { // ĐIỂM
                    val simplePoints = waypoints.filter { it.photoPath.isNullOrEmpty() }
                    if (simplePoints.isEmpty()) {
                        EmptyDataTabGuide(
                            icon = Icons.Default.LocationOn,
                            title = "CHƯA CÓ ĐIỂM KHẢO SÁT NÀO",
                            guideText = "Để tạo điểm tọa độ khảo sát:\n1. Mở màn hình Bản đồ và di chuyển tâm bản đồ hoặc định vị GPS tới vị trí cần lấy mốc.\n2. Nhấn công cụ dấu (+) ở góc dưới bên phải và chọn Lưu Điểm.\n3. Điểm đã lưu có thể dùng để dẫn đường, xuất tọa độ GIS hoặc gửi báo cáo.",
                            onAction = onBack
                        )
                    } else {
                        LazyColumn(modifier = Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(simplePoints) { wp -> WaypointCard(wp, !hiddenWaypointIds.contains(wp.id), showPointsGlobal, activeSystemName, onToggleWaypointVisibility, onDeleteWaypoint, onNavigateToPoint, { selectedWaypointForDetail = it }, onSendWaypointReport, { exportSpatialTarget = it }, onUpdateWaypointColor, { id, title -> renameItem = id to title; renameType = "WAYPOINT" }, onBack) { onLocateItem(wp) } }
                        }
                    }
                }
                3 -> { // TRACKLOG
                    val gpxTracks = trackLogs.filter { it.category == "GPX" }.sortedByDescending { it.startTimeUtc }
                    if (gpxTracks.isEmpty()) {
                        EmptyDataTabGuide(
                            icon = Icons.Default.DirectionsWalk,
                            title = "CHƯA CÓ TUYẾN TRACKLOG TUẦN TRA NÀO",
                            guideText = "Để ghi nhận lộ trình tuần tra tự động (Tracklog):\n1. Mở màn hình Bản đồ và bật định vị GPS.\n2. Nhấn công cụ dấu (+) -> chọn Ghi Tracklog (hoặc biểu tượng bước chân) để bắt đầu ghi vệt di chuyển thực địa.\n3. Khi kết thúc tuần tra, nhấn Dừng & Lưu để quản lý và xuất file GPX/KML/SHP tại đây.",
                            onAction = onBack
                        )
                    } else {
                        LazyColumn(modifier = Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(gpxTracks) { trk -> TrackLogCard(trk, !hiddenTrackLogIds.contains(trk.id), showTracklogsGlobal, onToggleTrackLogVisibility, onDeleteTrackLog, onPreviewTrackLog, { selectedTrackForDetail = it }, onSendTrackLogReport, { exportSpatialTarget = it }, onUpdateTrackLogColor, { id, title -> renameItem = id to title; renameType = "TRACK" }, onBack) { onLocateItem(trk) } }
                        }
                    }
                }
                4 -> { // ĐƯỜNG (VỆT) - Không hiển thị file GIS đã sửa (chỉ lưu ở tab ĐÃ SỬA)
                    val lineTracks = trackLogs.filter {
                        it.category == "LINE" &&
                            !it.title.startsWith("Gis ", ignoreCase = true) &&
                            !it.title.startsWith("GIS_")
                    }.sortedByDescending { it.startTimeUtc }
                    if (lineTracks.isEmpty()) {
                        EmptyDataTabGuide(
                            icon = Icons.Default.Route,
                            title = "CHƯA CÓ TUYẾN ĐƯỜNG ĐO VẼ NÀO",
                            guideText = "Để đo khoảng cách và tạo tuyến đường trên bản đồ:\n1. Mở màn hình Bản đồ -> nhấn công cụ dấu (+) ở góc dưới bên phải.\n2. Chọn công cụ Đo khoảng cách / Vẽ đường và chạm các điểm đỉnh trên bản đồ.\n3. Nhấn nút Lưu trên bảng thông số đo để lưu tuyến đường vào danh sách này.",
                            onAction = onBack
                        )
                    } else {
                        LazyColumn(modifier = Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(lineTracks) { trk -> TrackLogCard(trk, !hiddenTrackLogIds.contains(trk.id), showLinesGlobal, onToggleTrackLogVisibility, onDeleteTrackLog, onPreviewTrackLog, { selectedTrackForDetail = it }, onSendTrackLogReport, { exportSpatialTarget = it }, onUpdateTrackLogColor, { id, title -> renameItem = id to title; renameType = "TRACK" }, onBack) { onLocateItem(trk) } }
                        }
                    }
                }
                5 -> { // VÙNG - Không hiển thị vùng đã sửa hoặc file GIS đã sửa (chỉ lưu ở tab ĐÃ SỬA)
                    val sortedPolygons = polygons.filter {
                        !it.title.startsWith("Gis ", ignoreCase = true) &&
                            !it.title.startsWith("GIS_") &&
                            !it.title.contains("Đã sửa", ignoreCase = true) &&
                            !it.description.contains("Đã sửa", ignoreCase = true) &&
                            !it.description.contains("[ĐÃ SỬA]", ignoreCase = true) &&
                            !it.description.contains("Dữ liệu GIS đã sửa", ignoreCase = true) &&
                            !it.description.contains("Dữ liệu sửa từ GIS", ignoreCase = true)
                    }.sortedByDescending { it.timestampUtc }
                    if (sortedPolygons.isEmpty()) {
                        EmptyDataTabGuide(
                            icon = Icons.Default.Category,
                            title = "CHƯA CÓ VÙNG DIỆN TÍCH NÀO",
                            guideText = "Để đo khoanh vẽ lô rừng / vùng diện tích:\n1. Mở màn hình Bản đồ -> nhấn công cụ dấu (+) ở góc dưới bên phải.\n2. Chọn Đo diện tích (chấm điểm trên bản đồ) hoặc Đo diện tích GPX (đi thực địa quanh lô).\n3. Nhấn nút Lưu trên khung kết quả đo để lưu vùng diện tích (ha, m²) kèm thông tin Tiểu khu / Khoảnh / Lô.",
                            onAction = onBack
                        )
                    } else {
                        LazyColumn(modifier = Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(sortedPolygons) { poly -> PolygonCard(poly, !hiddenPolygonIds.contains(poly.id), showPolygonsGlobal, onTogglePolygonVisibility, onDeletePolygon, onNavigateToPoint, { selectedPolygonForDetail = it }, onSendPolygonReport, { exportSpatialTarget = it }, onUpdatePolygonColor, { id, title -> renameItem = id to title; renameType = "POLYGON" }, onBack) { onLocateItem(poly) } }
                        }
                    }
                }
                6 -> { // SỰ VỤ
                    val sortedPatrols = patrolLogs.sortedByDescending { it.discoveryTimeUtc }
                    if (sortedPatrols.isEmpty()) {
                        EmptyDataTabGuide(
                            icon = Icons.Default.WarningAmber,
                            title = "CHƯA CÓ NHẬT KÝ SỰ VỤ / VI PHẠM NÀO",
                            guideText = "Để lập biên bản ghi nhận sự vụ kiểm tra rừng:\n1. Tại màn hình Bản đồ, nhấn nút Sự vụ (hoặc mở từ cụm công cụ góc dưới bên phải).\n2. Điền thông tin loại vi phạm, địa điểm, người vi phạm, tang vật và đính kèm ảnh hiện trường.\n3. Nhấn Lưu để quản lý, xuất biểu mẫu Word hoặc gửi báo cáo nhanh qua Email.",
                            onAction = onBack
                        )
                    } else {
                        LazyColumn(modifier = Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(sortedPatrols) { pt -> PatrolLogCard(pt, !hiddenPatrolLogIds.contains(pt.id), showIncidentsGlobal, onTogglePatrolLogVisibility, onDeletePatrolLog, onEditPatrolLog, onSendEmailPatrolLog, onExportPatrolLogWord, { selectedPatrolForDetail = it }, onUpdatePatrolLogColor, { id, title -> renameItem = id to title; renameType = "PATROL" }, onNavigateToPoint, onBack) { onLocateItem(pt) } }
                        }
                    }
                }
                7 -> { // ĐỘNG THỰC VẬT
                    val sortedFloraFauna = floraFaunaLogs.sortedByDescending { it.timestampUtc }
                    if (sortedFloraFauna.isEmpty()) {
                        EmptyDataTabGuide(
                            icon = Icons.Default.Pets,
                            title = "CHƯA CÓ PHIẾU ĐIỀU TRA ĐỘNG THỰC VẬT",
                            guideText = "Để ghi nhận loài động vật, thực vật rừng ngoài thực địa:\n1. Tại màn hình Bản đồ, nhấn công cụ ĐTV (Động thực vật) ở góc dưới bên phải.\n2. Nhập mô tả đặc điểm nhận dạng, số lượng cá thể, dạng sinh cảnh và chụp ảnh mẫu vật.\n3. Nhấn Lưu để tổng hợp dữ liệu đa dạng sinh học và xuất phiếu báo cáo Word.",
                            onAction = onBack
                        )
                    } else {
                        LazyColumn(modifier = Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(sortedFloraFauna) { log -> FloraFaunaLogCard(log, !hiddenFloraFaunaIds.contains(log.id), showFloraFaunaGlobal, onToggleFloraFaunaVisibility, onDeleteFloraFaunaLog, onEditFloraFaunaLog, onSendFloraFaunaReport, onExportFloraFaunaWord, { selectedFloraFaunaForDetail = it }, onUpdateFloraFaunaColor, onNavigateToPoint, onBack) { onLocateItem(log) } }
                        }
                    }
                }
                8 -> { // TÁC ĐỘNG TN
                    val sortedNaturalImpacts = naturalImpactLogs.sortedByDescending { it.timestampUtc }
                    if (sortedNaturalImpacts.isEmpty()) {
                        EmptyDataTabGuide(
                            icon = Icons.Default.Thunderstorm,
                            title = "CHƯA CÓ GHI NHẬN TÁC ĐỘNG TỰ NHIÊN",
                            guideText = "Để ghi nhận thiệt hại rừng do thiên tai, sạt lở, cháy rừng hoặc sâu bệnh:\n1. Tại màn hình Bản đồ, nhấn công cụ Tác động TN ở góc dưới bên phải.\n2. Chọn nguyên nhân tác động, nhập diện tích ảnh hưởng, hiện trạng trước/sau và chụp ảnh hiện trường.\n3. Nhấn Lưu để lưu trữ vị trí trên bản đồ và xuất báo cáo Word/Email.",
                            onAction = onBack
                        )
                    } else {
                        LazyColumn(modifier = Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(sortedNaturalImpacts) { log -> NaturalImpactLogCard(log, !hiddenNaturalImpactIds.contains(log.id), showNaturalImpactGlobal, onToggleNaturalImpactVisibility, onDeleteNaturalImpactLog, onEditNaturalImpactLog, onSendNaturalImpactReport, onExportNaturalImpactWord, { selectedNaturalImpactForDetail = it }, onUpdateNaturalImpactColor, onNavigateToPoint, onBack) { onLocateItem(log) } }
                        }
                    }
                }
                9 -> { // HẰNG NGÀY
                    val sortedJournals = dailyJournals.sortedByDescending { it.timestampUtc }
                    if (sortedJournals.isEmpty()) {
                        EmptyDataTabGuide(
                            icon = Icons.Default.EventNote,
                            title = "CHƯA CÓ SỔ NHẬT KÝ HẰNG NGÀY",
                            guideText = "Để ghi chép nhật ký công tác bảo vệ rừng hằng ngày:\n1. Tại màn hình Bản đồ, nhấn công cụ Nhật ký ở góc dưới bên phải.\n2. Nhập nội dung công việc trong ngày, kết quả tuần tra và ghi chú cần thiết.\n3. Nhấn Lưu để quản lý sổ nhật ký theo ngày, xuất file Word hoặc gửi báo cáo.",
                            onAction = onBack
                        )
                    } else {
                        val dateFmtLocal = remember { SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()) }
                        val isoFmtLocal = remember { SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()) }
                        LazyColumn(modifier = Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(sortedJournals) { journal ->
                                val targetDayKey = remember(journal.id, journal.dateStr, journal.timestampUtc) {
                                    when {
                                        journal.dateStr.matches(Regex("\\d{4}-\\d{2}-\\d{2}")) ->
                                            runCatching { isoFmtLocal.parse(journal.dateStr)?.let { dateFmtLocal.format(it) } }.getOrNull()
                                        journal.dateStr.matches(Regex("\\d{2}/\\d{2}/\\d{4}")) -> journal.dateStr
                                        else -> null
                                    } ?: dateFmtLocal.format(Date(journal.timestampUtc))
                                }
                                val dayGeo = remember(targetDayKey, waypoints, patrolLogs, floraFaunaLogs, naturalImpactLogs, polygons, trackLogs) {
                                    waypoints.firstOrNull { dateFmtLocal.format(Date(it.timestampUtc)) == targetDayKey && (it.latitude != 0.0 || it.longitude != 0.0) }
                                        ?: patrolLogs.firstOrNull { dateFmtLocal.format(Date(it.discoveryTimeUtc)) == targetDayKey && (it.latitude != 0.0 || it.longitude != 0.0) }
                                        ?: floraFaunaLogs.firstOrNull { dateFmtLocal.format(Date(it.timestampUtc)) == targetDayKey && (it.latitude != 0.0 || it.longitude != 0.0) }
                                        ?: naturalImpactLogs.firstOrNull { dateFmtLocal.format(Date(it.timestampUtc)) == targetDayKey && (it.latitude != 0.0 || it.longitude != 0.0) }
                                        ?: polygons.firstOrNull { dateFmtLocal.format(Date(it.timestampUtc)) == targetDayKey && (it.centroidLat != 0.0 || it.centroidLon != 0.0) }
                                        ?: trackLogs.firstOrNull { dateFmtLocal.format(Date(it.startTimeUtc)) == targetDayKey }
                                }
                                DailyJournalCard(
                                    journal = journal,
                                    isVisible = true,
                                    isGloballyVisible = showDailyJournalsGlobal,
                                    onDelete = onDeleteDailyJournal,
                                    onEdit = onEditDailyJournal,
                                    onExportWord = onExportDailyJournalWord,
                                    onDetail = { selectedJournalForDetail = it },
                                    onSendReport = onSendDailyJournalReport,
                                    onUpdateColor = onUpdateDailyJournalColor,
                                    onLocate = dayGeo?.let { geo -> { onLocateItem(geo) } }
                                )
                            }
                        }
                    }
                }
                10 -> { // TRÍCH LỤC
                    MapExtractsListTab(
                        exportDirectory = effectiveExportDirectory,
                        onNavigateBack = onBack
                    )
                }
                11 -> { // ĐÃ SỬA (QUẢN LÝ DỮ LIỆU ĐÃ CHỈNH SỬA)
                    val editedPolygons = polygons.filter {
                        it.title.contains("Đã sửa", ignoreCase = true) ||
                            it.title.startsWith("GIS_") ||
                            it.description.contains("Đã sửa", ignoreCase = true) ||
                            it.description.contains("Dữ liệu sửa từ GIS", ignoreCase = true)
                    }
                                    val editedTracks = trackLogs.filter {
                                        it.title.contains("Đã sửa", ignoreCase = true) ||
                                            it.title.startsWith("GIS_") ||
                                            it.category == "EDITED_LINE" ||
                                            it.category == "EDITED_GIS_LINE"
                                    }
                    val combinedList: List<Any> = remember(editedPolygons, editedTracks) {
                        (editedPolygons + editedTracks).sortedByDescending {
                            when (it) {
                                is PolygonEntity -> it.timestampUtc
                                is TrackLogEntity -> it.startTimeUtc
                                else -> 0L
                            }
                        }
                    }

                    if (combinedList.isEmpty()) {
                        EmptyDataTabGuide(
                            icon = Icons.Default.DesignServices,
                            title = "CHƯA CÓ ĐỐI TƯỢNG ĐÃ CHỈNH SỬA",
                            guideText = "Để chỉnh sửa hình học đối tượng:\n1. Trên màn hình Bản đồ, chạm vào Tuyến đường, Đa giác hoặc đối tượng GIS.\n2. Chọn nút Sửa đỉnh (Chỉnh sửa hình học), kéo dịch chuyển/thêm/xóa các đỉnh và nhấn Lưu.\n3. Đối tượng sau khi sửa từ GIS sẽ tự động được ẩn trên bản đồ và hiển thị tại đây để bạn bật/tắt (👁️).",
                            onAction = onBack
                        )
                    } else {
                        LazyColumn(modifier = Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            item {
                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Default.Info, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            "Đối tượng sửa từ GIS mặc định ẩn trên bản đồ. Nhấn vào biểu tượng 👁️ trên thẻ để hiển thị.",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }

                            items(combinedList) { item ->
                                when (item) {
                                    is PolygonEntity -> PolygonCard(
                                        poly = item,
                                        isVisible = !hiddenPolygonIds.contains(item.id),
                                        isGloballyVisible = showPolygonsGlobal,
                                        onToggleVisibility = onTogglePolygonVisibility,
                                        onDelete = onDeletePolygon,
                                        onNavigate = onNavigateToPoint,
                                        onDetail = { selectedPolygonForDetail = it },
                                        onSendReport = onSendPolygonReport,
                                        onExportSpatial = { exportSpatialTarget = it },
                                        onUpdateColor = onUpdatePolygonColor,
                                        onRename = { id, title -> renameItem = id to title; renameType = "POLYGON" },
                                        onBack = onBack,
                                        onLocate = { onLocateItem(item) }
                                    )
                                    is TrackLogEntity -> TrackLogCard(
                                        trk = item,
                                        isVisible = !hiddenTrackLogIds.contains(item.id),
                                        isGloballyVisible = if (item.category == "GPX") showTracklogsGlobal else showLinesGlobal,
                                        onToggleVisibility = onToggleTrackLogVisibility,
                                        onDelete = onDeleteTrackLog,
                                        onPreview = onPreviewTrackLog,
                                        onDetail = { selectedTrackForDetail = it },
                                        onSendTrackLogReport = onSendTrackLogReport,
                                        onExportSpatial = { exportSpatialTarget = it },
                                        onUpdateColor = onUpdateTrackLogColor,
                                        onRename = { id, title -> renameItem = id to title; renameType = "TRACK" },
                                        onBack = onBack,
                                        onLocate = { onLocateItem(item) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Dialogs
        if (exportSpatialTarget != null) {
            SpatialExportDialog(
                item = exportSpatialTarget!!,
                onConfirm = { format ->
                    onExportSpatialData(exportSpatialTarget!!, format)
                },
                onDismiss = { exportSpatialTarget = null }
            )
        }

        if (selectedPolygonForDetail != null) {
            val poly = selectedPolygonForDetail!!
            val currentSysObj = CoordinateSystemConverter.SYSTEMS.find { it.id == activeCoordSystemId } ?: CoordinateSystemConverter.SYSTEMS[0]
            val (vx, vy) = CoordinateSystemConverter.fromWgs84(poly.centroidLat, poly.centroidLon, currentSysObj)
            
            AlertDialog(onDismissRequest = { selectedPolygonForDetail = null }, title = { Text("CHI TIẾT VÙNG DIỆN TÍCH", fontWeight = FontWeight.Bold) },
                text = { Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(poly.title, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        Text(poly.description); HorizontalDivider()
                        Text("Diện tích: ${GisAreaCalculator.formatArea(poly.areaSquareMeters)}", fontWeight = FontWeight.Bold)
                        Text("Tọa độ tâm phẳng: x=${String.format("%.1f", vx)}, y=${String.format("%.1f", vy)} ($activeSystemName)", color = MaterialTheme.colorScheme.secondary)
                        Text("Thời gian: ${dateFormat.format(Date(poly.timestampUtc))}")
                    }
                },
                confirmButton = { Button(onClick = { onNavigateToPoint(GpsPoint(poly.centroidLat, poly.centroidLon)); selectedPolygonForDetail = null; onBack() }) { Text("DẪN ĐƯỜNG") } },
                dismissButton = { TextButton(onClick = { selectedPolygonForDetail = null }) { Text("ĐÓNG") } }
            )
        }

        if (selectedWaypointForDetail != null) {
            val wp = selectedWaypointForDetail!!
            val isPhoto = !wp.photoPath.isNullOrEmpty() && wp.photoPath != "null"
            val (vx, vy) = CoordinateSystemConverter.fromWgs84(wp.latitude, wp.longitude, activeSystemObj)
            AlertDialog(
                onDismissRequest = { selectedWaypointForDetail = null },
                title = { Text(if (isPhoto) "CHI TIẾT HÌNH ẢNH THỰC ĐỊA" else "CHI TIẾT ĐIỂM KHẢO SÁT", fontWeight = FontWeight.Bold) },
                text = { Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (isPhoto) { DetailPhotoGallery(photoPath = wp.photoPath) }
                        Text(wp.title, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        if (wp.description.isNotBlank()) Text(wp.description)
                        HorizontalDivider()
                        Text("Tọa độ phẳng: x=${String.format("%.2f", vx)}, y=${String.format("%.2f", vy)} ($activeSystemName)", fontWeight = FontWeight.Bold)
                        Text("Thời gian: ${dateFormat.format(Date(wp.timestampUtc))}")
                    }
                },
                confirmButton = {
                    Button(onClick = { onNavigateToPoint(GpsPoint(wp.latitude, wp.longitude)); selectedWaypointForDetail = null; onBack() }) {
                        Icon(Icons.Default.Navigation, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("DẪN ĐƯỜNG")
                    }
                },
                dismissButton = { TextButton(onClick = { selectedWaypointForDetail = null }) { Text("ĐÓNG") } }
            )
        }

        if (selectedPatrolForDetail != null) {
            val pt = selectedPatrolForDetail!!
            val (vx, vy) = CoordinateSystemConverter.fromWgs84(pt.latitude, pt.longitude, activeSystemObj)
            val tkKhLo = listOfNotNull(
                pt.compartment.trim().takeIf { it.isNotEmpty() }?.let { "TK $it" },
                pt.subCompartment.trim().takeIf { it.isNotEmpty() }?.let { "Khoảnh $it" },
                pt.plot.trim().takeIf { it.isNotEmpty() }?.let { "Lô $it" }
            ).joinToString(", ")
            AlertDialog(onDismissRequest = { selectedPatrolForDetail = null }, title = { Text("CHI TIẾT NHẬT KÝ TUẦN TRA", fontWeight = FontWeight.Bold) },
                text = { Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (!pt.photoPath.isNullOrBlank()) { DetailPhotoGallery(photoPath = pt.photoPath) }
                        Text(pt.incidentType, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.error)
                        if (pt.leaderName.isNotBlank()) Text("Cán bộ: ${pt.leaderName}")
                        if (pt.violationLocation.isNotBlank()) Text("Địa điểm: ${pt.violationLocation}")
                        if (tkKhLo.isNotBlank()) Text("Tiểu khu / Khoảnh / Lô: $tkKhLo")
                        if (pt.forestCategory.isNotBlank()) Text("Loại rừng: ${pt.forestCategory}")
                        if (pt.forestOwner.isNotBlank()) Text("Lâm phần: ${pt.forestOwner}")
                        if (pt.confiscatedTools.isNotBlank()) Text("Tang vật: ${pt.confiscatedTools}")
                        if (pt.confiscatedVolume.isNotBlank()) Text("Khối lượng: ${pt.confiscatedVolume}")
                        if (pt.onSiteAction.isNotBlank()) Text("Xử lý: ${pt.onSiteAction}")
                        if (pt.notes.isNotBlank()) Text("Ghi chú: ${pt.notes}")
                        if (pt.mapExtractPdfPath.isNotBlank()) {
                            val names = pt.mapExtractPdfPath.split("|").filter { it.isNotBlank() }.joinToString(", ") { java.io.File(it).name }
                            Text("Sơ đồ trích lục: $names", color = MaterialTheme.colorScheme.primary)
                        }
                        Text("Thời gian: ${dateFormat.format(Date(pt.discoveryTimeUtc))}"); HorizontalDivider()
                        Text("Tọa độ phẳng: x=${String.format("%.2f", vx)}, y=${String.format("%.2f", vy)} ($activeSystemName)")
                    }
                },
                confirmButton = {
                    Button(onClick = { onNavigateToPoint(GpsPoint(pt.latitude, pt.longitude)); selectedPatrolForDetail = null; onBack() }) {
                        Icon(Icons.Default.Navigation, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("DẪN ĐƯỜNG")
                    }
                },
                dismissButton = { TextButton(onClick = { selectedPatrolForDetail = null }) { Text("ĐÓNG") } }
            )
        }

        if (selectedFloraFaunaForDetail != null) {
            val log = selectedFloraFaunaForDetail!!
            val (vx, vy) = CoordinateSystemConverter.fromWgs84(log.latitude, log.longitude, activeSystemObj)
            val tkKhLo = listOfNotNull(
                log.compartment.trim().takeIf { it.isNotEmpty() }?.let { "TK $it" },
                log.subCompartment.trim().takeIf { it.isNotEmpty() }?.let { "Khoảnh $it" },
                log.plot.trim().takeIf { it.isNotEmpty() }?.let { "Lô $it" }
            ).joinToString(", ")
            AlertDialog(onDismissRequest = { selectedFloraFaunaForDetail = null }, title = { Text("CHI TIẾT ĐỘNG THỰC VẬT", fontWeight = FontWeight.Bold) },
                text = { Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (!log.photoPath.isNullOrBlank()) { DetailPhotoGallery(photoPath = log.photoPath) }
                        val spTitle = log.vietnameseName.ifBlank { log.appearanceDescription }
                        if (spTitle.isNotBlank()) Text(spTitle, fontWeight = FontWeight.Bold, color = Color(0xFF2E7D32))
                        if (log.scientificName.isNotBlank()) Text("Tên khoa học: ${log.scientificName}")
                        if (log.protectionGroup.isNotBlank()) Text("Phân nhóm: ${log.protectionGroup}")
                        if (log.forestCategory.isNotBlank()) Text("Loại rừng: ${log.forestCategory}")
                        if (log.forestOwner.isNotBlank()) Text("Lâm phần: ${log.forestOwner}")
                        if (tkKhLo.isNotBlank()) Text("Tiểu khu / Khoảnh / Lô: $tkKhLo")
                        if (log.count.isNotBlank()) Text("Số lượng: ${log.count}")
                        if (log.density.isNotBlank()) Text("Mật độ: ${log.density}")
                        if (log.habitatType.isNotBlank()) Text("Sinh cảnh: ${log.habitatType}")
                        if (log.notes.isNotBlank()) Text("Ghi chú: ${log.notes}")
                        if (log.mapExtractPdfPath.isNotBlank()) {
                            val names = log.mapExtractPdfPath.split("|").filter { it.isNotBlank() }.joinToString(", ") { java.io.File(it).name }
                            Text("Sơ đồ trích lục: $names", color = MaterialTheme.colorScheme.primary)
                        }
                        HorizontalDivider()
                        if (log.officerName.isNotBlank()) Text("Cán bộ: ${log.officerName}")
                        Text("Thời gian: ${dateFormat.format(Date(log.timestampUtc))}")
                        Text("Tọa độ phẳng: x=${String.format("%.1f", vx)}, y=${String.format("%.1f", vy)} ($activeSystemName)")
                    }
                },
                confirmButton = {
                    Button(onClick = { onNavigateToPoint(GpsPoint(log.latitude, log.longitude)); selectedFloraFaunaForDetail = null; onBack() }) {
                        Icon(Icons.Default.Navigation, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("DẪN ĐƯỜNG")
                    }
                },
                dismissButton = { TextButton(onClick = { selectedFloraFaunaForDetail = null }) { Text("ĐÓNG") } }
            )
        }

        if (selectedNaturalImpactForDetail != null) {
            val log = selectedNaturalImpactForDetail!!
            val (vx, vy) = CoordinateSystemConverter.fromWgs84(log.latitude, log.longitude, activeSystemObj)
            val tkKhLo = listOfNotNull(
                log.compartment.trim().takeIf { it.isNotEmpty() }?.let { "TK $it" },
                log.subCompartment.trim().takeIf { it.isNotEmpty() }?.let { "Khoảnh $it" },
                log.plot.trim().takeIf { it.isNotEmpty() }?.let { "Lô $it" }
            ).joinToString(", ")
            AlertDialog(onDismissRequest = { selectedNaturalImpactForDetail = null }, title = { Text("CHI TIẾT TÁC ĐỘNG TỰ NHIÊN", fontWeight = FontWeight.Bold) },
                text = { Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (!log.photoPath.isNullOrBlank()) { DetailPhotoGallery(photoPath = log.photoPath) }
                        val causeText = if (log.cause == "Khác") log.otherCause else log.cause
                        if (log.impactType.isNotBlank()) Text("Loại hình: ${log.impactType}", fontWeight = FontWeight.Bold, color = Color(0xFFF57F17))
                        if (causeText.isNotBlank()) Text("Nguyên nhân: $causeText", fontWeight = FontWeight.Bold, color = Color(0xFFF57F17))
                        if (log.fireSeverity.isNotBlank()) Text("Mức độ: ${log.fireSeverity}")
                        if (log.forestCategory.isNotBlank()) Text("Loại rừng: ${log.forestCategory}")
                        if (log.forestOwner.isNotBlank()) Text("Lâm phần: ${log.forestOwner}")
                        if (tkKhLo.isNotBlank()) Text("Tiểu khu / Khoảnh / Lô: $tkKhLo")
                        if (log.affectedAreaHa > 0) Text("Diện tích: ${log.affectedAreaHa} ha")
                        if (log.affectedArea.isNotBlank()) Text("Mô tả diện tích: ${log.affectedArea}")
                        if (log.resourceDamage.isNotBlank()) Text("Thiệt hại: ${log.resourceDamage}")
                        if (log.damageVolume.isNotBlank()) Text("Khối lượng thiệt hại: ${log.damageVolume}")
                        if (log.remediationProposal.isNotBlank()) Text("Khắc phục: ${log.remediationProposal}")
                        if (log.mapExtractPdfPath.isNotBlank()) {
                            val names = log.mapExtractPdfPath.split("|").filter { it.isNotBlank() }.joinToString(", ") { java.io.File(it).name }
                            Text("Sơ đồ trích lục: $names", color = MaterialTheme.colorScheme.primary)
                        }
                        HorizontalDivider()
                        if (log.officerName.isNotBlank()) Text("Cán bộ: ${log.officerName}")
                        Text("Thời gian: ${dateFormat.format(Date(log.timestampUtc))}")
                        Text("Tọa độ phẳng: x=${String.format("%.1f", vx)}, y=${String.format("%.1f", vy)} ($activeSystemName)")
                    }
                },
                confirmButton = {
                    Button(onClick = { onNavigateToPoint(GpsPoint(log.latitude, log.longitude)); selectedNaturalImpactForDetail = null; onBack() }) {
                        Icon(Icons.Default.Navigation, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("DẪN ĐƯỜNG")
                    }
                },
                dismissButton = { TextButton(onClick = { selectedNaturalImpactForDetail = null }) { Text("ĐÓNG") } }
            )
        }

        if (selectedJournalForDetail != null) {
            val journal = selectedJournalForDetail!!
            AlertDialog(onDismissRequest = { selectedJournalForDetail = null }, title = { Text("CHI TIẾT NHẬT KÝ HẰNG NGÀY", fontWeight = FontWeight.Bold) },
                text = { Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Ngày: ${journal.dateStr}", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        if (journal.forestOwner.isNotBlank()) Text("Lâm phần: ${journal.forestOwner}")
                        Text(journal.content); HorizontalDivider()
                        if (journal.notes.isNotEmpty()) Text("Ghi chú: ${journal.notes}")
                        if (journal.mapExtractPdfPath.isNotBlank()) {
                            val names = journal.mapExtractPdfPath.split("|").filter { it.isNotBlank() }.joinToString(", ") { java.io.File(it).name }
                            Text("Sơ đồ trích lục: $names", color = MaterialTheme.colorScheme.primary)
                        }
                    }
                },
                confirmButton = { Button(onClick = { onExportDailyJournalWord(journal); selectedJournalForDetail = null }) { Text("XUẤT WORD") } },
                dismissButton = { TextButton(onClick = { selectedJournalForDetail = null }) { Text("ĐÓNG") } }
            )
        }

        if (selectedTrackForDetail != null) {
            val trk = selectedTrackForDetail!!
            val sampledPoints = remember(trk.sampledPointsJson) {
                if (trk.sampledPointsJson.isNullOrEmpty()) emptyList()
                else {
                    try {
                        val array = org.json.JSONArray(trk.sampledPointsJson)
                        val list = mutableListOf<Map<String, Any>>()
                        for (i in 0 until array.length()) {
                            val obj = array.getJSONObject(i)
                            val map = mutableMapOf<String, Any>()
                            map["vn2000X"] = obj.optDouble("vn2000X", 0.0)
                            map["vn2000Y"] = obj.optDouble("vn2000Y", 0.0)
                            list.add(map)
                        }
                        list
                    } catch (e: Exception) { emptyList<Map<String, Any>>() }
                }
            }
            
            AlertDialog(onDismissRequest = { selectedTrackForDetail = null }, title = { Text("CHI TIẾT TRACKLOG", fontWeight = FontWeight.Bold) },
                text = { Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Tên: ${trk.title}", fontWeight = FontWeight.Bold)
                        Text("Chiều dài: ${String.format("%.2f km", trk.totalDistanceMeters / 1000.0)}")
                        Text("Thời gian: ${dateFormat.format(Date(trk.startTimeUtc))}")
                        
                        if (sampledPoints.isNotEmpty()) {
                            HorizontalDivider()
                            Text("TỌA ĐỘ MẪU ($activeSystemName):", fontWeight = FontWeight.Black, fontSize = 11.sp, color = MaterialTheme.colorScheme.primary)
                            sampledPoints.forEachIndexed { index, pt ->
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("${index + 1}.", fontWeight = FontWeight.Bold, fontSize = 10.sp, modifier = Modifier.width(20.dp))
                                    Text("x: ${String.format("%.1f", pt["vn2000X"])}", fontSize = 10.sp, modifier = Modifier.weight(1f))
                                    Text("y: ${String.format("%.1f", pt["vn2000Y"])}", fontSize = 10.sp, modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                },
                confirmButton = { Button(onClick = { onPreviewTrackLog(trk); selectedTrackForDetail = null; onBack() }) { Text("MỞ ĐƯỜNG") } },
                dismissButton = { TextButton(onClick = { selectedTrackForDetail = null }) { Text("ĐÓNG") } }
            )
        }
        
        renameItem?.let { (id, title) ->
            RenameDialog(initialTitle = title, onConfirm = { newTitle ->
                when (renameType) {
                    "WAYPOINT" -> onUpdateWaypointTitle(id, newTitle); "TRACK" -> onUpdateTrackLogTitle(id, newTitle)
                    "POLYGON" -> onUpdatePolygonTitle(id, newTitle); "PATROL" -> onUpdatePatrolLogTitle(id, newTitle)
                }
                renameItem = null
            }, onDismiss = { renameItem = null })
        }
    }
}


@Composable
fun MapExtractsListTab(
    exportDirectory: File,
    onNavigateBack: () -> Unit = {}
) {
    val context = LocalContext.current
    var refreshKey by remember { mutableIntStateOf(0) }
    var fileToDelete by remember { mutableStateOf<File?>(null) }
    var fileDetailTarget by remember { mutableStateOf<File?>(null) }

    val pdfFiles = remember(exportDirectory, refreshKey) {
        try {
            if (exportDirectory.exists()) {
                exportDirectory.listFiles { file ->
                    file.isFile && file.name.endsWith(".pdf", ignoreCase = true)
                }?.sortedByDescending { it.lastModified() } ?: emptyList()
            } else {
                emptyList()
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    val dateFormat = remember { SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()) }

    if (pdfFiles.isEmpty()) {
        EmptyDataTabGuide(
            icon = Icons.Default.PictureAsPdf,
            title = "CHƯA CÓ FILE TRÍCH LỤC SƠ ĐỒ NÀO",
            guideText = "Để trích lục sơ đồ PDF hiện trường:\n1. Mở màn hình Bản đồ.\n2. Chạm vào đối tượng cần trích lục (lô GIS, Vùng diện tích, Tuyến đường hoặc Điểm).\n3. Nhấn biểu tượng Trích Lục (PDF) trên bảng thông tin để cấu hình khung tên, tỷ lệ và xuất file PDF.",
            onAction = onNavigateBack
        )
    } else {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "DANH SÁCH FILE TRÍCH LỤC (${pdfFiles.size} tệp)",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    IconButton(onClick = { refreshKey++ }, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Default.Refresh, contentDescription = "Làm mới", modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }

            items(pdfFiles, key = { it.absolutePath }) { file ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    ),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp),
                    border = BorderStroke(0.6.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color(0xFFD32F2F).copy(alpha = 0.12f),
                                modifier = Modifier.size(40.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.PictureAsPdf,
                                        contentDescription = null,
                                        tint = Color(0xFFD32F2F),
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.width(10.dp))

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = file.name,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 2,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    val sizeKb = file.length() / 1024
                                    Text(
                                        text = "${sizeKb} KB",
                                        fontSize = 10.sp,
                                        color = Color.Gray,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text("•", fontSize = 10.sp, color = Color.Gray)
                                    Text(
                                        text = dateFormat.format(Date(file.lastModified())),
                                        fontSize = 10.sp,
                                        color = Color.Gray
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        Spacer(modifier = Modifier.height(6.dp))

                        // 4 Thao tác: Xem, Chia sẻ, Chi tiết/Sửa, Xóa
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // 1. Mở Xem PDF
                            TextButton(
                                onClick = {
                                    try {
                                        val uri = FileProvider.getUriForFile(
                                            context,
                                            "${context.packageName}.fileprovider",
                                            file
                                        )
                                        val intent = Intent(Intent.ACTION_VIEW).apply {
                                            setDataAndType(uri, "application/pdf")
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        context.startActivity(Intent.createChooser(intent, "Mở file sơ đồ trích lục"))
                                    } catch (e: Exception) {
                                        Toast.makeText(context, "Không có ứng dụng đọc PDF phù hợp", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Xem", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }

                            // 2. Chia sẻ PDF
                            TextButton(
                                onClick = {
                                    try {
                                        val uri = FileProvider.getUriForFile(
                                            context,
                                            "${context.packageName}.fileprovider",
                                            file
                                        )
                                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                            type = "application/pdf"
                                            putExtra(Intent.EXTRA_STREAM, uri)
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        context.startActivity(Intent.createChooser(shareIntent, "Chia sẻ sơ đồ trích lục"))
                                    } catch (e: Exception) {
                                        Toast.makeText(context, "Lỗi khi chia sẻ file", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Chia sẻ", fontSize = 11.sp)
                            }

                            // 3. Chi tiết / Hướng dẫn sửa
                            TextButton(
                                onClick = { fileDetailTarget = file },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Icon(Icons.Default.Info, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Chi tiết", fontSize = 11.sp)
                            }

                            // 4. Xóa
                            IconButton(
                                onClick = { fileToDelete = file },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = "Xóa", tint = Color(0xFFD32F2F), modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    // Dialog xác nhận xóa
    if (fileToDelete != null) {
        val target = fileToDelete!!
        AlertDialog(
            onDismissRequest = { fileToDelete = null },
            icon = { Icon(Icons.Default.DeleteForever, null, tint = Color(0xFFD32F2F), modifier = Modifier.size(32.dp)) },
            title = { Text("Xác nhận xóa tệp PDF?", fontWeight = FontWeight.Bold, fontSize = 15.sp) },
            text = { Text("Bạn có chắc chắn muốn xóa vĩnh viễn tệp '${target.name}'?", fontSize = 12.sp) },
            confirmButton = {
                Button(
                    onClick = {
                        try {
                            if (target.exists()) target.delete()
                            refreshKey++
                            Toast.makeText(context, "Đã xóa file thành công", Toast.LENGTH_SHORT).show()
                        } catch (e: Exception) {
                            Toast.makeText(context, "Lỗi xóa file: ${e.message}", Toast.LENGTH_SHORT).show()
                        }
                        fileToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD32F2F))
                ) {
                    Text("XÓA")
                }
            },
            dismissButton = {
                TextButton(onClick = { fileToDelete = null }) { Text("HỦY") }
            }
        )
    }

    // Dialog thông tin chi tiết / Hướng dẫn sửa lại
    if (fileDetailTarget != null) {
        val f = fileDetailTarget!!
        AlertDialog(
            onDismissRequest = { fileDetailTarget = null },
            title = { Text("THÔNG TIN TỆP TRÍCH LỤC", fontWeight = FontWeight.Bold, fontSize = 15.sp) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("• Tên tệp: ${f.name}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Text("• Đường dẫn: ${f.absolutePath}", fontSize = 11.sp, color = Color.Gray)
                    Text("• Dung lượng: ${f.length() / 1024} KB", fontSize = 11.sp)
                    Text("• Thời điểm tạo: ${dateFormat.format(Date(f.lastModified()))}", fontSize = 11.sp)
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                    Text(
                        text = "💡 Để sửa lại hoặc trích xuất phiên bản mới:\nQuay lại màn hình Bản đồ -> Nhấn chọn đối tượng -> Bấm biểu tượng Trích Lục (PDF) để điều chỉnh tham số (khổ giấy, tỷ lệ, nhãn, dòng thuộc tính) và xuất lại.",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    fileDetailTarget = null
                    onNavigateBack()
                }) {
                    Text("VÀO BẢN ĐỒ")
                }
            },
            dismissButton = {
                TextButton(onClick = { fileDetailTarget = null }) { Text("ĐÓNG") }
            }
        )
    }
}
