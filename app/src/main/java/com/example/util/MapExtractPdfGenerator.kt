package com.baoverung.app.util

import android.content.Context
import android.graphics.*
import android.graphics.pdf.PdfDocument
import com.baoverung.app.data.model.GpsPoint
import com.baoverung.app.gis.CoordinateSystemConverter
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.hypot

data class MapExtractData(
    val title: String,
    val objectName: String = "",
    val subCompartment: String = "", // Lô
    val compartment: String = "",    // Khoảnh
    val subZone: String = "",        // Tiểu khu
    val forestOwner: String = "",    // Chủ rừng
    val administrativeLocation: String = "", // Xã, Huyện, Tỉnh
    val centerWgs84: GpsPoint,
    val centerVn2000: Pair<Double, Double>,
    val points: List<GpsPoint>,
    val scale: Int = 2000,           // 500, 1000, 2000, 5000
    val isLandscape: Boolean = true, // true = Khổ ngang, false = Khổ dọc
    val labelMode: Int = 0,          // 0 = Nhãn đơn, 1 = Nhãn kép phân số
    val labelSingleText: String = "",
    val labelFractionNumerator: String = "",
    val labelFractionDenominator: String = "",
    val infoTableTitle: String = "THÔNG TIN LÔ",
    val customInfoRows: List<Pair<String, String>> = emptyList(), // Tối đa 5 dòng tùy chọn
    val officerName: String = "",
    val department: String = "",
    val unit: String = "",
    val timestamp: Long = System.currentTimeMillis(),
    val coordinateSystemId: String = "VN2000",
    val centralMeridian: Double = 107.75,
    val zoneDegrees: Int = 3,
    val provinceName: String = "Lâm Đồng",
    val coordinateSystemName: String = "VN-2000",
    val areaSquareMeters: Double = 0.0,
    val perimeterMeters: Double = 0.0,
    val attributes: Map<String, String> = emptyMap(),
    val creatorSignaturePath: String = "",
    val departmentHeadSignaturePath: String = "",
    val leaderSignaturePath: String = ""
)

object MapExtractPdfGenerator {

    const val LABEL_SINGLE = 0
    const val LABEL_FRACTION = 1

    /**
     * Xuất tệp PDF Sơ đồ trích lục bản đồ chuẩn lâm nghiệp & địa chính (Hỗ trợ khổ A4 Ngang và Dọc).
     */
    fun generateMapExtractPdf(context: Context, data: MapExtractData, outputFile: File): Boolean {
        var pdfDoc: PdfDocument? = null
        return try {
            pdfDoc = PdfDocument()
            val pageWidth = if (data.isLandscape) 842 else 595
            val pageHeight = if (data.isLandscape) 595 else 842
            val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create()
            val page = pdfDoc.startPage(pageInfo)
            renderMapExtractToCanvas(page.canvas, data, pageWidth, pageHeight)
            pdfDoc.finishPage(page)

            outputFile.parentFile?.mkdirs()
            FileOutputStream(outputFile).use { out ->
                pdfDoc.writeTo(out)
            }
            true
        } catch (e: Throwable) {
            android.util.Log.e("MapExtractPdfGenerator", "Error generating map extract PDF: ${e.message}", e)
            false
        } finally {
            try { pdfDoc?.close() } catch (_: Throwable) {}
        }
    }

    internal fun renderMapExtractToCanvas(canvas: Canvas, data: MapExtractData, pageWidth: Int, pageHeight: Int) {
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            style = Paint.Style.STROKE
            strokeWidth = 1f
        }
        val thickStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(30, 30, 30)
            style = Paint.Style.STROKE
            strokeWidth = 1.5f
        }
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(18, 53, 91)
            textSize = if (data.isLandscape) 14.5f else 13.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(60, 60, 60)
            textSize = 9.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val nationalTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 9.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val mottoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.DKGRAY
            textSize = 8.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.ITALIC)
            textAlign = Paint.Align.CENTER
        }

        // 1. KHUNG VIỀN TRANG A4
        canvas.drawRect(20f, 20f, pageWidth - 20f, pageHeight - 20f, thickStrokePaint)
        canvas.drawRect(23f, 23f, pageWidth - 23f, pageHeight - 23f, strokePaint)

        // 2. KHUNG TIÊU NGỮ VÀ TIÊU ĐỀ
        val headerCenter = pageWidth / 2f
        canvas.drawText("CỘNG HÒA XÃ HỘI CHỦ NGHĨA VIỆT NAM", headerCenter, 40f, nationalTitlePaint)
        canvas.drawText("Độc lập - Tự do - Hạnh phúc", headerCenter, 52f, mottoPaint)
        canvas.drawLine(headerCenter - 65f, 56f, headerCenter + 65f, 56f, strokePaint)

        val displayTitle = data.title.ifBlank { "SƠ ĐỒ TRÍCH LỤC BẢN ĐỒ LÂM NGHIỆP" }.uppercase(Locale.getDefault())
        canvas.drawText(displayTitle, headerCenter, 72f, titlePaint)

        val subText = buildString {
            if (data.subCompartment.isNotBlank()) append("Lô: ${data.subCompartment}   ")
            if (data.compartment.isNotBlank()) append("Khoảnh: ${data.compartment}   ")
            if (data.subZone.isNotBlank()) append("Tiểu khu: ${data.subZone}   ")
            if (data.administrativeLocation.isNotBlank()) append("Địa danh: ${data.administrativeLocation}")
        }.ifBlank { "Tỷ lệ: 1:${data.scale} - Hệ chiếu: ${data.coordinateSystemName}" }
        canvas.drawText(subText, headerCenter, 85f, subtitlePaint)

        // 3. VẼ BỐ CỤC THEO HƯỚNG GIẤY (NGANG HOẶC DỌC)
        if (data.isLandscape) {
            // --- BỐ CỤC KHỔ NGANG (842 x 595) ---
            val mapLeft = 32f
            val mapTop = 95f
            val mapRight = 505f
            val mapBottom = 485f

            val tableLeft = 515f
            val tableTop = 95f
            val tableRight = pageWidth - 32f

            canvas.drawRect(mapLeft, mapTop, mapRight, mapBottom, thickStrokePaint)
            drawMapContents(canvas, data, mapLeft, mapTop, mapRight, mapBottom)
            drawVertexAndInfoTables(canvas, data, tableLeft, tableTop, tableRight)

            // Ghi chú chân trang
            val dateFmt = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault())
            val dateStr = dateFmt.format(Date(data.timestamp))
            val footerNote = "Bản đồ được trích lục bởi cán bộ: ${data.officerName.ifBlank { "Cán bộ chuyên trách" }}${if (data.department.isNotBlank()) ", bộ phận: ${data.department}" else ""}${if (data.unit.isNotBlank()) ", đơn vị: ${data.unit}" else ""}. Ngày trích lục: $dateStr. Hệ chiếu: ${data.coordinateSystemName}."

            val notePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(40, 40, 40)
                textSize = 8f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.ITALIC)
            }
            canvas.drawText(footerNote, 32f, 502f, notePaint)

            // Khung chữ ký 3 bên (kèm nét ký nếu có)
            drawSignatures(
                canvas = canvas,
                col1 = 120f,
                col2 = 421f,
                col3 = 710f,
                top = 514f,
                officerName = data.officerName,
                creatorSigPath = data.creatorSignaturePath,
                deptSigPath = data.departmentHeadSignaturePath,
                leaderSigPath = data.leaderSignaturePath
            )
        } else {
            // --- BỐ CỤC KHỔ DỌC (595 x 842) ---
            val mapLeft = 32f
            val mapTop = 95f
            val mapRight = pageWidth - 32f
            val mapBottom = 480f

            canvas.drawRect(mapLeft, mapTop, mapRight, mapBottom, thickStrokePaint)
            drawMapContents(canvas, data, mapLeft, mapTop, mapRight, mapBottom)

            // Hai bảng đặt cạnh nhau ở nửa dưới
            val colW = (pageWidth - 64f - 10f) / 2f
            val table1Left = 32f
            val table1Right = table1Left + colW
            val table2Left = table1Right + 10f
            val table2Right = pageWidth - 32f

            val tableTop = 492f
            drawVertexTableOnly(canvas, data, table1Left, tableTop, table1Right)
            drawInfoTableOnly(canvas, data, table2Left, tableTop, table2Right)

            // Ghi chú chân trang
            val dateFmt = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault())
            val dateStr = dateFmt.format(Date(data.timestamp))
            val footerNote = "Bản đồ được trích lục bởi cán bộ: ${data.officerName.ifBlank { "Cán bộ chuyên trách" }}${if (data.department.isNotBlank()) ", bộ phận: ${data.department}" else ""}${if (data.unit.isNotBlank()) ", đơn vị: ${data.unit}" else ""}. Ngày: $dateStr. Hệ chiếu: ${data.coordinateSystemName}."

            val notePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(40, 40, 40)
                textSize = 7.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.ITALIC)
            }
            canvas.drawText(footerNote, 32f, 742f, notePaint)

            // Khung chữ ký 3 bên (kèm nét ký nếu có)
            drawSignatures(
                canvas = canvas,
                col1 = 100f,
                col2 = 297f,
                col3 = 495f,
                top = 754f,
                officerName = data.officerName,
                creatorSigPath = data.creatorSignaturePath,
                deptSigPath = data.departmentHeadSignaturePath,
                leaderSigPath = data.leaderSignaturePath
            )
        }
    }

    private fun drawSignatureImage(
        canvas: Canvas,
        centerX: Float,
        imgTop: Float,
        maxW: Float,
        maxH: Float,
        signaturePath: String
    ) {
        val file = signaturePath.trim().takeIf { it.isNotEmpty() }?.let { File(it) }?.takeIf { it.exists() && it.length() > 0L } ?: return
        try {
            val bmp = BitmapFactory.decodeFile(file.absolutePath) ?: return
            if (bmp.width > 0 && bmp.height > 0) {
                val scale = minOf(maxW / bmp.width.toFloat(), maxH / bmp.height.toFloat())
                val drawW = bmp.width * scale
                val drawH = bmp.height * scale
                val left = centerX - drawW / 2f
                val top = imgTop + (maxH - drawH) / 2f
                val dst = RectF(left, top, left + drawW, top + drawH)
                val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                canvas.drawBitmap(bmp, null, dst, paint)
            }
            bmp.recycle()
        } catch (_: Throwable) {
        }
    }

    private fun drawSignatures(
        canvas: Canvas,
        col1: Float,
        col2: Float,
        col3: Float,
        top: Float,
        officerName: String,
        creatorSigPath: String = "",
        deptSigPath: String = "",
        leaderSigPath: String = ""
    ) {
        val sigTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 8.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val sigSubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.DKGRAY
            textSize = 7.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.ITALIC)
            textAlign = Paint.Align.CENTER
        }

        canvas.drawText("NGƯỜI TRÍCH LỤC", col1, top, sigTitlePaint)
        canvas.drawText("(Ký, ghi rõ họ tên)", col1, top + 11f, sigSubPaint)
        drawSignatureImage(canvas, col1, top + 13f, 92f, 28f, creatorSigPath)
        if (officerName.isNotBlank()) {
            canvas.drawText(officerName, col1, top + 50f, sigTitlePaint)
        }

        canvas.drawText("PHỤ TRÁCH BỘ PHẬN", col2, top, sigTitlePaint)
        canvas.drawText("(Ký, ghi rõ họ tên)", col2, top + 11f, sigSubPaint)
        drawSignatureImage(canvas, col2, top + 13f, 92f, 28f, deptSigPath)

        canvas.drawText("LÃNH ĐẠO ĐƠN VỊ", col3, top, sigTitlePaint)
        canvas.drawText("(Ký, đóng dấu)", col3, top + 11f, sigSubPaint)
        drawSignatureImage(canvas, col3, top + 13f, 92f, 28f, leaderSigPath)
    }

    private fun drawMapContents(
        canvas: Canvas,
        data: MapExtractData,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float
    ) {
        val width = right - left
        val height = bottom - top

        val activeSys = CoordinateSystemConverter.getActiveSystem(data.coordinateSystemId, data.centralMeridian, data.zoneDegrees, data.provinceName)

        val planarPoints: List<Pair<Double, Double>> = if (data.points.isNotEmpty()) {
            data.points.map { pt ->
                CoordinateSystemConverter.fromWgs84(pt.latitude, pt.longitude, activeSys)
            }
        } else {
            listOf(data.centerVn2000)
        }

        val minX = planarPoints.minOf { it.first }
        val maxX = planarPoints.maxOf { it.first }
        val minY = planarPoints.minOf { it.second }
        val maxY = planarPoints.maxOf { it.second }

        val geomWidthMeters = (maxX - minX).coerceAtLeast(10.0)
        val geomHeightMeters = (maxY - minY).coerceAtLeast(10.0)

        val padding = 35f
        val renderW = width - padding * 2
        val renderH = height - padding * 2

        val scaleX = renderW / geomWidthMeters
        val scaleY = renderH / geomHeightMeters
        val renderScale = kotlin.math.min(scaleX, scaleY).toFloat()

        val centerX = (minX + maxX) / 2.0
        val centerY = (minY + maxY) / 2.0
        val boxCenterPixelX = left + width / 2f
        val boxCenterPixelY = top + height / 2f

        fun toCanvasPoint(x: Double, y: Double): PointF {
            val px = boxCenterPixelX + ((x - centerX) * renderScale).toFloat()
            val py = boxCenterPixelY - ((y - centerY) * renderScale).toFloat()
            return PointF(px, py)
        }

        // Lưới tọa độ Kilomet VN-2000
        val gridLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(225, 230, 235)
            strokeWidth = 0.8f
            pathEffect = DashPathEffect(floatArrayOf(4f, 4f), 0f)
        }
        val gridTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(120, 130, 140)
            textSize = 7f
        }

        var gridStepMeters = when {
            data.scale <= 500 -> 50.0
            data.scale <= 1000 -> 100.0
            data.scale <= 2000 -> 200.0
            else -> 500.0
        }
        while (((maxX - minX) / gridStepMeters > 25.0 || (maxY - minY) / gridStepMeters > 25.0) && gridStepMeters < 1_000_000.0) {
            gridStepMeters *= 2.0
        }

        val startGridX = kotlin.math.floor(minX / gridStepMeters) * gridStepMeters
        var curGx = startGridX
        var guardX = 0
        while (curGx <= maxX + gridStepMeters && guardX++ < 40) {
            val pt = toCanvasPoint(curGx, centerY)
            if (pt.x in (left + 15f)..(right - 15f)) {
                canvas.drawLine(pt.x, top, pt.x, bottom, gridLinePaint)
                canvas.drawText("${curGx.toLong()}", pt.x - 14f, top + 8f, gridTextPaint)
                canvas.drawText("${curGx.toLong()}", pt.x - 14f, bottom - 3f, gridTextPaint)
            }
            curGx += gridStepMeters
        }

        val startGridY = kotlin.math.floor(minY / gridStepMeters) * gridStepMeters
        var curGy = startGridY
        var guardY = 0
        while (curGy <= maxY + gridStepMeters && guardY++ < 40) {
            val pt = toCanvasPoint(centerX, curGy)
            if (pt.y in (top + 15f)..(bottom - 15f)) {
                canvas.drawLine(left, pt.y, right, pt.y, gridLinePaint)
                canvas.drawText("${curGy.toLong()}", left + 2f, pt.y - 2f, gridTextPaint)
                canvas.drawText("${curGy.toLong()}", right - 38f, pt.y - 2f, gridTextPaint)
            }
            curGy += gridStepMeters
        }

        // Vẽ đa giác ranh giới
        if (planarPoints.size >= 3) {
            val polyPath = Path()
            val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(45, 46, 125, 50)
                style = Paint.Style.FILL
            }
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(46, 125, 50)
                style = Paint.Style.STROKE
                strokeWidth = 2.2f
            }

            val p0 = toCanvasPoint(planarPoints[0].first, planarPoints[0].second)
            polyPath.moveTo(p0.x, p0.y)
            for (i in 1 until planarPoints.size) {
                val pi = toCanvasPoint(planarPoints[i].first, planarPoints[i].second)
                polyPath.lineTo(pi.x, pi.y)
            }
            polyPath.close()

            canvas.drawPath(polyPath, fillPaint)
            canvas.drawPath(polyPath, borderPaint)

            // Vẽ các đỉnh ranh giới và số thứ tự
            val vertexPointPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(213, 0, 0)
                style = Paint.Style.FILL
            }
            val vertexBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                style = Paint.Style.STROKE
                strokeWidth = 1.2f
            }
            val vertexTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(180, 0, 0)
                textSize = 8.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }

            for (i in planarPoints.indices) {
                val pi = toCanvasPoint(planarPoints[i].first, planarPoints[i].second)
                canvas.drawCircle(pi.x, pi.y, 4f, vertexPointPaint)
                canvas.drawCircle(pi.x, pi.y, 4f, vertexBorderPaint)
                canvas.drawText("${i + 1}", pi.x + 6f, pi.y - 4f, vertexTextPaint)
            }

            // Vẽ nhãn tại tâm đối tượng
            val centerCanvasPt = toCanvasPoint(centerX, centerY)
            drawObjectLabel(canvas, data, centerCanvasPt.x, centerCanvasPt.y)

        } else if (planarPoints.size == 2) {
            val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(21, 101, 192)
                strokeWidth = 3f
                style = Paint.Style.STROKE
            }
            val p0 = toCanvasPoint(planarPoints[0].first, planarPoints[0].second)
            val p1 = toCanvasPoint(planarPoints[1].first, planarPoints[1].second)
            canvas.drawLine(p0.x, p0.y, p1.x, p1.y, linePaint)
        } else {
            val p0 = toCanvasPoint(planarPoints[0].first, planarPoints[0].second)
            val ptPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.RED
                style = Paint.Style.FILL
            }
            canvas.drawCircle(p0.x, p0.y, 6f, ptPaint)
        }

        // Kim chỉ Bắc
        drawNorthArrow(canvas, right - 32f, top + 32f)

        // Thước tỷ lệ thanh
        drawScaleBar(canvas, left + 14f, bottom - 18f, data.scale, renderScale)
    }

    private fun drawObjectLabel(canvas: Canvas, data: MapExtractData, cx: Float, cy: Float) {
        val labelBoxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(230, 255, 255, 255)
            style = Paint.Style.FILL
        }
        val labelBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(46, 125, 50)
            style = Paint.Style.STROKE
            strokeWidth = 1f
        }
        val textBoldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(27, 94, 32)
            textSize = 9.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val textRegularPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(40, 40, 40)
            textSize = 8.5f
            textAlign = Paint.Align.CENTER
        }
        val fractionLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(46, 125, 50)
            strokeWidth = 1.2f
        }

        if (data.labelMode == LABEL_FRACTION) {
            // NHÃN KÉP PHÂN SỐ (Tử số / Mẫu số)
            val numText = data.labelFractionNumerator.ifBlank {
                buildString {
                    append(if (data.subCompartment.isNotBlank()) "Lô ${data.subCompartment}" else data.objectName.ifBlank { "Lô rừng" })
                    if (data.compartment.isNotBlank()) append(" - K.${data.compartment}")
                    if (data.subZone.isNotBlank()) append(" - TK.${data.subZone}")
                }
            }
            val areaHa = data.areaSquareMeters / 10000.0
            val denText = data.labelFractionDenominator.ifBlank {
                if (areaHa >= 0.01) String.format(Locale.US, "%.2f ha", areaHa) else "${data.areaSquareMeters.toLong()} m²"
            }

            val maxTextW = kotlin.math.max(textBoldPaint.measureText(numText), textRegularPaint.measureText(denText))
            val boxW = maxTextW + 18f
            val boxH = 34f
            val r = RectF(cx - boxW / 2, cy - boxH / 2, cx + boxW / 2, cy + boxH / 2)

            canvas.drawRoundRect(r, 4f, 4f, labelBoxPaint)
            canvas.drawRoundRect(r, 4f, 4f, labelBorderPaint)

            // Vẽ tử số
            canvas.drawText(numText, cx, cy - 3f, textBoldPaint)
            // Đường gạch ngang phân số
            canvas.drawLine(cx - boxW / 2 + 6f, cy + 1f, cx + boxW / 2 - 6f, cy + 1f, fractionLinePaint)
            // Vẽ mẫu số
            canvas.drawText(denText, cx, cy + 12f, textRegularPaint)
        } else {
            // NHÃN ĐƠN (Single Label)
            val singleLabel = data.labelSingleText.ifBlank {
                data.subCompartment.ifBlank { data.objectName.ifBlank { "Lô đối tượng" } }
            }
            val textW = textBoldPaint.measureText(singleLabel)
            val boxW = textW + 16f
            val boxH = 20f
            val r = RectF(cx - boxW / 2, cy - boxH / 2, cx + boxW / 2, cy + boxH / 2)

            canvas.drawRoundRect(r, 4f, 4f, labelBoxPaint)
            canvas.drawRoundRect(r, 4f, 4f, labelBorderPaint)
            canvas.drawText(singleLabel, cx, cy + 4f, textBoldPaint)
        }
    }

    private fun drawNorthArrow(canvas: Canvas, cx: Float, cy: Float) {
        val arrowPaintDark = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; style = Paint.Style.FILL }
        val arrowPaintLight = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.LTGRAY; style = Paint.Style.FILL }
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK; textSize = 9f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD); textAlign = Paint.Align.CENTER
        }
        val len = 18f
        val wing = 5.5f

        val pathLeft = Path().apply { moveTo(cx, cy - len); lineTo(cx - wing, cy + 5f); lineTo(cx, cy); close() }
        val pathRight = Path().apply { moveTo(cx, cy - len); lineTo(cx + wing, cy + 5f); lineTo(cx, cy); close() }

        canvas.drawPath(pathLeft, arrowPaintDark)
        canvas.drawPath(pathRight, arrowPaintLight)
        canvas.drawText("B", cx, cy - len - 3f, textPaint)
    }

    private fun drawScaleBar(canvas: Canvas, startX: Float, y: Float, nominalScale: Int, renderScale: Float) {
        val barPaintBlack = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; style = Paint.Style.FILL }
        val barPaintWhite = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; style = Paint.Style.FILL }
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; textSize = 7f; textAlign = Paint.Align.CENTER }
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; textSize = 8f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }

        val segmentMeters = when {
            nominalScale <= 500 -> 25f
            nominalScale <= 1000 -> 50f
            nominalScale <= 2000 -> 100f
            else -> 250f
        }
        val segPixel = segmentMeters * renderScale
        val barHeight = 3.5f

        canvas.drawText("Tỷ lệ 1:$nominalScale", startX, y - 7f, titlePaint)
        canvas.drawRect(startX, y, startX + segPixel, y + barHeight, barPaintBlack)
        canvas.drawRect(startX + segPixel, y, startX + segPixel * 2, y + barHeight, barPaintWhite)
        canvas.drawRect(startX + segPixel, y, startX + segPixel * 2, y + barHeight, Paint().apply {
            style = Paint.Style.STROKE; strokeWidth = 0.8f; color = Color.BLACK
        })

        canvas.drawText("0", startX, y + barHeight + 7f, textPaint)
        canvas.drawText("${segmentMeters.toInt()}m", startX + segPixel, y + barHeight + 7f, textPaint)
        canvas.drawText("${(segmentMeters * 2).toInt()}m", startX + segPixel * 2, y + barHeight + 7f, textPaint)
    }

    private fun drawVertexAndInfoTables(
        canvas: Canvas,
        data: MapExtractData,
        left: Float,
        top: Float,
        right: Float
    ) {
        var curY = top
        curY = drawVertexTableOnly(canvas, data, left, curY, right)
        curY += 10f
        drawInfoTableOnly(canvas, data, left, curY, right)
    }

    private fun drawVertexTableOnly(
        canvas: Canvas,
        data: MapExtractData,
        left: Float,
        top: Float,
        right: Float
    ): Float {
        val width = right - left
        var curY = top

        val tableHeaderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(230, 240, 250); style = Paint.Style.FILL }
        val tableBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(180, 190, 200); style = Paint.Style.STROKE; strokeWidth = 0.8f }
        val sectionTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(18, 53, 91); textSize = 8.5f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }
        val headerTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(20, 40, 70); textSize = 7.5f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD); textAlign = Paint.Align.CENTER }
        val cellTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; textSize = 7f; textAlign = Paint.Align.CENTER }

        canvas.drawText("BẢNG KÊ TỌA ĐỘ ĐỈNH RANH (VN-2000)", left, curY - 2f, sectionTitlePaint)

        val colSttW = 24f
        val colXw = (width - colSttW) / 3f
        val colYw = (width - colSttW) / 3f
        val colDw = width - colSttW - colXw - colYw

        val colSttX = left + colSttW
        val colXx = colSttX + colXw
        val colYx = colXx + colYw
        val rowH = 13f

        canvas.drawRect(left, curY, right, curY + rowH, tableHeaderPaint)
        canvas.drawRect(left, curY, right, curY + rowH, tableBorderPaint)
        canvas.drawText("Đỉnh", left + colSttW / 2f, curY + 9f, headerTextPaint)
        canvas.drawText("Tọa độ X (m)", colSttX + colXw / 2f, curY + 9f, headerTextPaint)
        canvas.drawText("Tọa độ Y (m)", colXx + colYw / 2f, curY + 9f, headerTextPaint)
        canvas.drawText("Cạnh d (m)", colYx + colDw / 2f, curY + 9f, headerTextPaint)

        curY += rowH

        val activeSys = CoordinateSystemConverter.getActiveSystem(data.coordinateSystemId, data.centralMeridian, data.zoneDegrees, data.provinceName)

        val planarPoints = data.points.map { pt ->
            CoordinateSystemConverter.fromWgs84(pt.latitude, pt.longitude, activeSys)
        }

        val maxRows = if (data.isLandscape) 10.coerceAtMost(planarPoints.size) else 12.coerceAtMost(planarPoints.size)
        for (i in 0 until maxRows) {
            val (px, py) = planarPoints[i]
            val nextIdx = (i + 1) % planarPoints.size
            val (nx, ny) = planarPoints[nextIdx]
            val dist = hypot(nx - px, ny - py)

            val rowBg = if (i % 2 == 0) Color.WHITE else Color.rgb(248, 250, 252)
            canvas.drawRect(left, curY, right, curY + rowH, Paint().apply { color = rowBg; style = Paint.Style.FILL })
            canvas.drawRect(left, curY, right, curY + rowH, tableBorderPaint)

            canvas.drawText("${i + 1}", left + colSttW / 2f, curY + 9f, cellTextPaint)
            canvas.drawText(String.format(Locale.US, "%.2f", px), colSttX + colXw / 2f, curY + 9f, cellTextPaint)
            canvas.drawText(String.format(Locale.US, "%.2f", py), colXx + colYw / 2f, curY + 9f, cellTextPaint)
            canvas.drawText(String.format(Locale.US, "%.1f", dist), colYx + colDw / 2f, curY + 9f, cellTextPaint)

            curY += rowH
        }

        if (planarPoints.size > maxRows) {
            canvas.drawRect(left, curY, right, curY + rowH, tableBorderPaint)
            canvas.drawText("... và ${planarPoints.size - maxRows} đỉnh ranh giới khác", left + width / 2f, curY + 9f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.GRAY; textSize = 7f; textAlign = Paint.Align.CENTER
            })
            curY += rowH
        }

        return curY
    }

    private fun drawInfoTableOnly(
        canvas: Canvas,
        data: MapExtractData,
        left: Float,
        top: Float,
        right: Float
    ): Float {
        var curY = top
        val tableBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(180, 190, 200); style = Paint.Style.STROKE; strokeWidth = 0.8f }
        val sectionTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(18, 53, 91); textSize = 8.5f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }
        val cellTextLeftPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; textSize = 7.5f }
        val cellBoldLeftPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(30, 30, 30); textSize = 7.5f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD) }

        // Tiêu đề bảng: THÔNG TIN LÔ (hoặc tiêu đề người dùng đã tùy chỉnh)
        val titleText = data.infoTableTitle.ifBlank { "THÔNG TIN LÔ" }.uppercase(Locale.getDefault())
        canvas.drawText(titleText, left, curY - 2f, sectionTitlePaint)

        val areaHa = data.areaSquareMeters / 10000.0
        val areaText = if (areaHa >= 0.01) "${String.format(Locale.US, "%.2f", areaHa)} ha (${data.areaSquareMeters.toLong()} m²)" else "${data.areaSquareMeters.toLong()} m²"

        val attrRows = mutableListOf<Pair<String, String>>()

        // Nếu có dòng tùy chọn từ người dùng
        if (data.customInfoRows.isNotEmpty()) {
            data.customInfoRows.forEach { (lbl, valStr) ->
                if (lbl.isNotBlank()) {
                    attrRows.add(lbl to valStr)
                }
            }
        } else {
            // Mặc định
            attrRows.add("Tiểu khu / Khoảnh" to "${data.subZone.ifBlank { "--" }} / ${data.compartment.ifBlank { "--" }}")
            attrRows.add("Số hiệu Lô rừng" to data.subCompartment.ifBlank { data.objectName.ifBlank { "--" } })
            attrRows.add("Diện tích trích lục" to areaText)
            attrRows.add("Chu vi ranh giới" to "${data.perimeterMeters.toLong()} m")
            attrRows.add("Chủ rừng / Quản lý" to data.forestOwner.ifBlank { "Ban QLR / UBND Xã" })
            attrRows.add("Địa danh hành chính" to data.administrativeLocation.ifBlank { "--" })
        }

        val rowH = 13.5f
        val attrCol1W = 95f
        for ((label, value) in attrRows) {
            canvas.drawRect(left, curY, right, curY + rowH, Paint().apply { color = Color.rgb(250, 252, 255); style = Paint.Style.FILL })
            canvas.drawRect(left, curY, right, curY + rowH, tableBorderPaint)

            canvas.drawText(label, left + 5f, curY + 9.5f, cellBoldLeftPaint)
            canvas.drawText(value, left + attrCol1W + 5f, curY + 9.5f, cellTextLeftPaint)
            curY += rowH
        }

        return curY
    }
}
