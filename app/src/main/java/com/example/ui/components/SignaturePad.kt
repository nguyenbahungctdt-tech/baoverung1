package com.baoverung.app.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Path as AndroidPath
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import coil.request.ImageRequest
import java.io.File
import java.io.FileOutputStream

data class PatrolSignaturePaths(
    val teamPath: String = "",
    val violatorPath: String = "",
    val creatorPath: String = ""
)

data class JournalSignaturePaths(
    val reviewerPath: String = "",
    val creatorPath: String = ""
)

fun saveSignatureBitmap(
    context: Context,
    strokes: List<List<Offset>>,
    canvasWidth: Float,
    canvasHeight: Float,
    filePrefix: String
): String? {
    if (strokes.isEmpty() || canvasWidth <= 0f || canvasHeight <= 0f) return null
    return try {
        val outWidth = 800
        val outHeight = 360
        val bitmap = Bitmap.createBitmap(outWidth, outHeight, Bitmap.Config.ARGB_8888)
        val androidCanvas = android.graphics.Canvas(bitmap)
        androidCanvas.drawColor(android.graphics.Color.TRANSPARENT)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF0F172A.toInt()
            style = Paint.Style.STROKE
            strokeWidth = 7f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF0F172A.toInt()
            style = Paint.Style.FILL
        }

        val scaleX = outWidth / canvasWidth
        val scaleY = outHeight / canvasHeight

        strokes.forEach { pts ->
            if (pts.isEmpty()) return@forEach
            if (pts.size == 1) {
                androidCanvas.drawCircle(pts[0].x * scaleX, pts[0].y * scaleY, 4f, dotPaint)
            } else {
                val path = AndroidPath()
                path.moveTo(pts[0].x * scaleX, pts[0].y * scaleY)
                for (i in 1 until pts.size) {
                    val prev = pts[i - 1]
                    val curr = pts[i]
                    val midX = ((prev.x + curr.x) * 0.5f) * scaleX
                    val midY = ((prev.y + curr.y) * 0.5f) * scaleY
                    path.quadTo(prev.x * scaleX, prev.y * scaleY, midX, midY)
                }
                val last = pts.last()
                path.lineTo(last.x * scaleX, last.y * scaleY)
                androidCanvas.drawPath(path, paint)
            }
        }

        val sigDir = File(context.filesDir, "signatures").apply { if (!exists()) mkdirs() }
        val file = File(sigDir, "${filePrefix}_${System.currentTimeMillis()}.png")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        bitmap.recycle()
        file.absolutePath
    } catch (e: Throwable) {
        e.printStackTrace()
        null
    }
}

@Composable
fun SignaturePadField(
    title: String,
    subtitle: String = "(Ký, ghi rõ họ tên)",
    signerName: String = "",
    signaturePath: String,
    filePrefix: String,
    onSignatureChanged: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var showPadDialog by remember { mutableStateOf(false) }
    val sigFile = remember(signaturePath) {
        signaturePath.trim().takeIf { it.isNotEmpty() }?.let { File(it) }?.takeIf { it.exists() && it.length() > 0L }
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = Color(0xFFF8FAFC),
        border = BorderStroke(1.dp, Color(0xFFCBD5E1))
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = title,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                color = Color(0xFF0F172A),
                textAlign = TextAlign.Center
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    fontSize = 10.sp,
                    fontStyle = FontStyle.Italic,
                    color = Color(0xFF64748B),
                    textAlign = TextAlign.Center
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(86.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.White)
                    .border(1.dp, Color(0xFFE2E8F0), RoundedCornerShape(8.dp))
                    .clickable { showPadDialog = true },
                contentAlignment = Alignment.Center
            ) {
                if (sigFile != null) {
                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(sigFile)
                            .memoryCacheKey(sigFile.absolutePath)
                            .diskCacheKey(sigFile.absolutePath)
                            .build(),
                        contentDescription = title,
                        modifier = Modifier.fillMaxSize().padding(6.dp),
                        contentScale = ContentScale.Fit
                    )
                } else {
                    Text(
                        text = "Chạm vào khung để ký bằng tay",
                        fontSize = 11.sp,
                        color = Color(0xFF94A3B8)
                    )
                }
            }

            if (signerName.isNotBlank()) {
                Text(
                    text = signerName,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    color = Color(0xFF1E293B),
                    textAlign = TextAlign.Center
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = { showPadDialog = true },
                    modifier = Modifier.height(34.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp)
                ) {
                    Icon(Icons.Default.Draw, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (sigFile != null) "Ký lại" else "Ký trên màn hình", fontSize = 11.sp)
                }

                if (sigFile != null || signaturePath.isNotBlank()) {
                    TextButton(
                        onClick = { onSignatureChanged("") },
                        modifier = Modifier.height(34.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        colors = ButtonDefaults.textButtonColors(contentColor = Color(0xFFDC2626))
                    ) {
                        Icon(Icons.Default.Clear, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Xóa chữ ký", fontSize = 11.sp)
                    }
                }
            }
        }
    }

    if (showPadDialog) {
        SignaturePadDialog(
            title = title,
            signerName = signerName,
            onDismiss = { showPadDialog = false },
            onSave = { strokes, w, h ->
                val saved = saveSignatureBitmap(context, strokes, w, h, filePrefix)
                if (saved != null) {
                    onSignatureChanged(saved)
                }
                showPadDialog = false
            }
        )
    }
}

@Composable
fun SignaturePadDialog(
    title: String,
    signerName: String = "",
    onDismiss: () -> Unit,
    onSave: (strokes: List<List<Offset>>, width: Float, height: Float) -> Unit
) {
    val strokes = remember { mutableStateListOf<List<Offset>>() }
    var currentStroke by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var redrawTick by remember { mutableIntStateOf(0) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false)
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .padding(8.dp),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "KÝ TÊN: $title",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = MaterialTheme.colorScheme.primary
                )
                if (signerName.isNotBlank()) {
                    Text(
                        text = "Họ tên: $signerName",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color(0xFF334155)
                    )
                }
                Text(
                    text = "Dùng ngón tay vẽ trực tiếp nét chữ ký vào khung trắng bên dưới",
                    fontSize = 11.sp,
                    color = Color.Gray
                )

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(240.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.White)
                        .border(1.5.dp, Color(0xFF64748B), RoundedCornerShape(12.dp))
                        .onSizeChanged { canvasSize = it }
                ) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(Unit) {
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    down.consume()
                                    val pts = mutableListOf(down.position)
                                    currentStroke = pts.toList()
                                    redrawTick++

                                    while (true) {
                                        val event = awaitPointerEvent()
                                        val dragChange = event.changes.firstOrNull { it.id == down.id }
                                            ?: event.changes.firstOrNull()
                                        if (dragChange == null || !dragChange.pressed) {
                                            dragChange?.consume()
                                            break
                                        }
                                        dragChange.consume()
                                        pts.add(dragChange.position)
                                        currentStroke = pts.toList()
                                        redrawTick++
                                    }

                                    if (pts.isNotEmpty()) {
                                        strokes.add(pts.toList())
                                    }
                                    currentStroke = emptyList()
                                    redrawTick++
                                }
                            }
                    ) {
                        @Suppress("UNUSED_EXPRESSION")
                        redrawTick

                        // Baseline guide
                        val guideY = size.height * 0.78f
                        drawLine(
                            color = Color(0xFFE2E8F0),
                            start = Offset(24f, guideY),
                            end = Offset(size.width - 24f, guideY),
                            strokeWidth = 2f
                        )

                        fun drawSingleStroke(pts: List<Offset>) {
                            if (pts.isEmpty()) return
                            if (pts.size == 1) {
                                drawCircle(
                                    color = Color(0xFF0F172A),
                                    radius = 3.5f,
                                    center = pts[0]
                                )
                            } else {
                                val path = Path().apply {
                                    moveTo(pts[0].x, pts[0].y)
                                    for (i in 1 until pts.size) {
                                        val prev = pts[i - 1]
                                        val curr = pts[i]
                                        quadraticTo(
                                            prev.x,
                                            prev.y,
                                            (prev.x + curr.x) * 0.5f,
                                            (prev.y + curr.y) * 0.5f
                                        )
                                    }
                                    lineTo(pts.last().x, pts.last().y)
                                }
                                drawPath(
                                    path = path,
                                    color = Color(0xFF0F172A),
                                    style = Stroke(width = 6f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                                )
                            }
                        }

                        strokes.forEach { drawSingleStroke(it) }
                        if (currentStroke.isNotEmpty()) {
                            drawSingleStroke(currentStroke)
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            if (strokes.isNotEmpty()) {
                                strokes.removeAt(strokes.lastIndex)
                                redrawTick++
                            }
                        },
                        enabled = strokes.isNotEmpty(),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Hoàn tác", fontSize = 11.sp)
                    }
                    OutlinedButton(
                        onClick = {
                            strokes.clear()
                            currentStroke = emptyList()
                            redrawTick++
                        },
                        enabled = strokes.isNotEmpty(),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Clear, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Xóa hết", fontSize = 11.sp)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("HỦY")
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = {
                            onSave(
                                strokes.toList(),
                                canvasSize.width.toFloat(),
                                canvasSize.height.toFloat()
                            )
                        },
                        enabled = strokes.isNotEmpty()
                    ) {
                        Text("LƯU CHỮ KÝ", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
