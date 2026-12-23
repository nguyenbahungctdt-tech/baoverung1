package com.baoverung.app.util

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.baoverung.app.data.local.entity.DailyJournalEntity
import com.baoverung.app.data.local.entity.FloraFaunaLogEntity
import com.baoverung.app.data.local.entity.NaturalImpactLogEntity
import com.baoverung.app.data.local.entity.PatrolLogEntity
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.util.zip.ZipFile

@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
@org.robolectric.annotation.Config(sdk = [36])
class JournalReportSyncTest {

    private fun readDocxDocumentXml(file: File): String {
        ZipFile(file).use { zip ->
            val entry = zip.getEntry("word/document.xml")
            assertNotNull("Missing word/document.xml in ${file.name}", entry)
            return zip.getInputStream(entry).bufferedReader(Charsets.UTF_8).use { it.readText() }
        }
    }

    private val forbiddenAutoTexts = listOf(
        "Theo kế hoạch tuần tra được duyệt",
        "Thời tiết bình thường",
        "Nghị định 146",
        "Chưa xác định",
        "ĐƠN VỊ KIỂM LÂM",
        "Dự án Bảo vệ Rừng - Đại Thành",
        "TK , Khoảnh , Lô",
        "tương đương 0.0 ha",
        "Đoàn đã tiến hành tuần tra theo đúng kế hoạch",
        "Lập biên bản ghi nhận",
        "Không đáng kể",
        "Thông thường",
        "Cán bộ Kiểm lâm",
        "Lâm phận chung"
    )

    @Test
    fun exportWithBlankOptionalFields_doesNotInjectFillerText() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val tempDir = File(ctx.cacheDir, "journal_sync_blank_${System.currentTimeMillis()}").apply { mkdirs() }

        val patrol = PatrolLogEntity(
            id = 1L,
            incidentType = "Khai thác trái phép",
            latitude = 11.94,
            longitude = 108.43,
            vn2000X = 547000.0,
            vn2000Y = 1320000.0,
            accuracy = 3f,
            satellitesCount = 10,
            leaderName = "Nguyễn Văn A",
            userEmail = "",
            forestCategory = "",
            legalBasis = ""
        )
        val flora = FloraFaunaLogEntity(
            id = 2L,
            officerName = "Nguyễn Văn A",
            latitude = 11.94,
            longitude = 108.43,
            vn2000X = 547000.0,
            vn2000Y = 1320000.0,
            accuracy = 3f,
            satellitesCount = 10,
            appearanceDescription = "Cây thông ba lá",
            features = "",
            count = "2",
            habitatType = "",
            userEmail = "",
            protectionGroup = ""
        )
        val impact = NaturalImpactLogEntity(
            id = 3L,
            officerName = "Nguyễn Văn A",
            latitude = 11.94,
            longitude = 108.43,
            vn2000X = 547000.0,
            vn2000Y = 1320000.0,
            accuracy = 3f,
            satellitesCount = 10,
            cause = "Sạt lở cục bộ",
            userEmail = "",
            impactType = "",
            fireSeverity = ""
        )
        val journal = DailyJournalEntity(
            id = 4L,
            dateStr = "2026-11-25",
            content = "Kiểm tra thực địa tuyến A",
            notes = "",
            userEmail = "",
            fireRiskLevel = ""
        )

        val files = listOfNotNull(
            WordExportHelper.exportPatrolLogToWord(ctx, patrol, "VN-2000", "", "", outputFile = File(tempDir, "p.docx")),
            WordExportHelper.exportFloraFaunaLogToWord(ctx, flora, "VN-2000", "", "", outputFile = File(tempDir, "f.docx")),
            WordExportHelper.exportNaturalImpactLogToWord(ctx, impact, "VN-2000", "", "", outputFile = File(tempDir, "n.docx")),
            WordExportHelper.exportDailyJournalToWord(ctx, journal, "VN-2000", "Nguyễn Văn A", "", "", outputFile = File(tempDir, "j.docx")),
            WordExportHelper.exportComprehensiveDailyReportToWord(
                context = ctx,
                dateStr = "25/11/2026",
                officerName = "Nguyễn Văn A",
                unitName = "",
                systemName = "VN-2000",
                patrols = listOf(patrol),
                ffLogs = listOf(flora),
                niLogs = listOf(impact),
                journal = journal,
                outputFile = File(tempDir, "comp.docx")
            )
        )
        assertTrue(files.size == 5)

        files.forEach { f ->
            val xml = readDocxDocumentXml(f)
            forbiddenAutoTexts.forEach { forbidden ->
                assertFalse("${f.name} injected forbidden filler: '$forbidden'", xml.contains(forbidden))
            }
        }
        tempDir.deleteRecursively()
    }

    @Test
    fun exportWithFullForestAndVolumeFields_preservesExactEnteredData() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val tempDir = File(ctx.cacheDir, "journal_sync_full_${System.currentTimeMillis()}").apply { mkdirs() }

        val patrol = PatrolLogEntity(
            id = 11L,
            incidentType = "Vận chuyển gỗ lậu",
            latitude = 11.95,
            longitude = 108.44,
            vn2000X = 548000.0,
            vn2000Y = 1321000.0,
            accuracy = 2f,
            satellitesCount = 12,
            leaderName = "Trần B",
            compartment = "120",
            subCompartment = "3",
            plot = "7b",
            forestCategory = "Rừng phòng hộ",
            forestOwner = "BQLR Đại Thành",
            confiscatedVolume = "2,4 m3 gỗ tròn",
            onSiteAction = "Tạm giữ phương tiện tại chốt",
            userEmail = ""
        )
        val journal = DailyJournalEntity(
            id = 12L,
            dateStr = "2026-11-25",
            content = "Tuần tra khoảnh 3 tiểu khu 120",
            userEmail = "",
            compartment = "120",
            subCompartment = "3",
            plot = "7b",
            forestCategory = "Rừng phòng hộ",
            forestOwner = "BQLR Đại Thành",
            patrolRoute = "Tuyến suối Đạ Nghịch",
            workVolume = "12 km đường rừng"
        )
        val impact = NaturalImpactLogEntity(
            id = 13L,
            officerName = "Trần B",
            latitude = 11.95,
            longitude = 108.44,
            vn2000X = 548000.0,
            vn2000Y = 1321000.0,
            accuracy = 2f,
            satellitesCount = 12,
            cause = "Gió bão",
            affectedAreaHa = 1.5,
            compartment = "120",
            subCompartment = "3",
            plot = "7b",
            forestCategory = "Rừng phòng hộ",
            damageVolume = "5 m3 gỗ gãy đổ",
            remediationProposal = "Khoanh nuôi tái sinh tự nhiên",
            userEmail = "",
            impactType = "Bão lũ",
            fireSeverity = "Trung bình"
        )

        val pDoc = readDocxDocumentXml(WordExportHelper.exportPatrolLogToWord(ctx, patrol, "VN-2000", "Trạm 1", outputFile = File(tempDir, "pf.docx"))!!)
        assertTrue(pDoc.contains("Vận chuyển gỗ lậu"))
        assertTrue(pDoc.contains("TK 120, Khoảnh 3, Lô 7b"))
        assertTrue(pDoc.contains("Rừng phòng hộ"))
        assertTrue(pDoc.contains("BQLR Đại Thành"))
        assertTrue(pDoc.contains("2,4 m3 gỗ tròn"))
        assertTrue(pDoc.contains("Tạm giữ phương tiện tại chốt"))

        val jDoc = readDocxDocumentXml(WordExportHelper.exportDailyJournalToWord(ctx, journal, "VN-2000", "Trần B", "Trạm 1", outputFile = File(tempDir, "jf.docx"))!!)
        assertTrue(jDoc.contains("TK 120, Khoảnh 3, Lô 7b"))
        assertTrue(jDoc.contains("Rừng phòng hộ"))
        assertTrue(jDoc.contains("Tuyến suối Đạ Nghịch"))
        assertTrue(jDoc.contains("12 km đường rừng"))

        val nDoc = readDocxDocumentXml(WordExportHelper.exportNaturalImpactLogToWord(ctx, impact, "VN-2000", "Trạm 1", outputFile = File(tempDir, "nf.docx"))!!)
        assertTrue(nDoc.contains("1.5 ha"))
        assertTrue(nDoc.contains("5 m3 gỗ gãy đổ"))
        assertTrue(nDoc.contains("Khoanh nuôi tái sinh tự nhiên"))

        tempDir.deleteRecursively()
    }

    private fun createDummySignaturePng(file: File): File {
        val bmp = android.graphics.Bitmap.createBitmap(120, 60, android.graphics.Bitmap.Config.ARGB_8888)
        bmp.eraseColor(android.graphics.Color.BLACK)
        java.io.FileOutputStream(file).use { out ->
            bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out)
        }
        bmp.recycle()
        return file
    }

    private fun hasPngMediaInDocx(file: File): Boolean {
        ZipFile(file).use { zip ->
            val entries = zip.entries()
            while (entries.hasMoreElements()) {
                val e = entries.nextElement()
                if (e.name.startsWith("word/media/") && e.name.endsWith(".png")) return true
            }
        }
        return false
    }

    @Test
    fun signaturesAndPatrolNaming_embedIntoWordAndMapExtractPdf() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val tempDir = File(ctx.cacheDir, "sig_test_${System.currentTimeMillis()}").apply { mkdirs() }
        val sigTeam = createDummySignaturePng(File(tempDir, "sig_team.png"))
        val sigViolator = createDummySignaturePng(File(tempDir, "sig_violator.png"))
        val sigCreator = createDummySignaturePng(File(tempDir, "sig_creator.png"))

        val defaultPatrolName = ReportNamingHelper.patrolWord("Trần Văn B", "2026-11-25", 99L)
        assertTrue(defaultPatrolName.startsWith("bienban_suvu_"))
        assertFalse(defaultPatrolName.contains("baocao", ignoreCase = true))

        val patrol = PatrolLogEntity(
            id = 99L,
            incidentType = "Phá rừng trái phép",
            latitude = 11.95,
            longitude = 108.44,
            vn2000X = 548000.0,
            vn2000Y = 1321000.0,
            accuracy = 2f,
            satellitesCount = 10,
            leaderName = "Trần Văn B",
            violatorName = "Nguyễn Văn C",
            userEmail = "",
            signatureTeamPath = sigTeam.absolutePath,
            signatureViolatorPath = sigViolator.absolutePath,
            signatureCreatorPath = sigCreator.absolutePath
        )
        val pFile = WordExportHelper.exportPatrolLogToWord(ctx, patrol, "VN-2000", "Trạm 1", outputFile = File(tempDir, defaultPatrolName))!!
        val pXml = readDocxDocumentXml(pFile)
        assertTrue(pXml.contains("ĐOÀN KIỂM TRA"))
        assertTrue(pXml.contains("CÁ NHÂN VI PHẠM"))
        assertTrue(pXml.contains("NGƯỜI LẬP BIÊN BẢN"))
        assertTrue(pXml.contains("Trần Văn B"))
        assertTrue(pXml.contains("Nguyễn Văn C"))
        assertTrue("Expected embedded PNG signature in patrol docx", hasPngMediaInDocx(pFile))

        val ff = FloraFaunaLogEntity(
            id = 55L,
            officerName = "Lê Thị D",
            latitude = 11.95,
            longitude = 108.44,
            vn2000X = 548000.0,
            vn2000Y = 1321000.0,
            accuracy = 2f,
            satellitesCount = 9,
            appearanceDescription = "Pơ mu",
            features = "",
            count = "3",
            habitatType = "",
            userEmail = "",
            signatureReviewerPath = sigTeam.absolutePath,
            signatureCreatorPath = sigCreator.absolutePath
        )
        val ffFile = WordExportHelper.exportFloraFaunaLogToWord(ctx, ff, "VN-2000", "Trạm 1", outputFile = File(tempDir, "ff_sig.docx"))!!
        val ffXml = readDocxDocumentXml(ffFile)
        assertTrue(ffXml.contains("ĐẠI DIỆN ĐƠN VỊ"))
        assertTrue(ffXml.contains("NGƯỜI LẬP BIÊN BẢN"))
        assertTrue(ffXml.contains("Lê Thị D"))
        assertTrue("Expected embedded PNG signature in flora-fauna docx", hasPngMediaInDocx(ffFile))

        val ni = NaturalImpactLogEntity(
            id = 66L,
            officerName = "Phạm Văn E",
            latitude = 11.95,
            longitude = 108.44,
            vn2000X = 548000.0,
            vn2000Y = 1321000.0,
            accuracy = 2f,
            satellitesCount = 9,
            cause = "Gió bão",
            userEmail = "",
            signatureReviewerPath = sigTeam.absolutePath,
            signatureCreatorPath = sigCreator.absolutePath
        )
        val niFile = WordExportHelper.exportNaturalImpactLogToWord(ctx, ni, "VN-2000", "Trạm 1", outputFile = File(tempDir, "ni_sig.docx"))!!
        val niXml = readDocxDocumentXml(niFile)
        assertTrue(niXml.contains("ĐẠI DIỆN ĐƠN VỊ"))
        assertTrue(niXml.contains("NGƯỜI LẬP BIÊN BẢN"))
        assertTrue(niXml.contains("Phạm Văn E"))
        assertTrue("Expected embedded PNG signature in natural-impact docx", hasPngMediaInDocx(niFile))

        val extractPts = listOf(
            com.baoverung.app.data.model.GpsPoint(11.94, 108.43),
            com.baoverung.app.data.model.GpsPoint(11.945, 108.435),
            com.baoverung.app.data.model.GpsPoint(11.942, 108.44)
        )
        val baseData = MapExtractData(
            title = "TRÍCH LỤC LÔ RỪNG",
            subCompartment = "7b",
            compartment = "3",
            subZone = "120",
            centerWgs84 = extractPts[0],
            centerVn2000 = 548000.0 to 1321000.0,
            points = extractPts,
            officerName = "Trần Văn B",
            creatorSignaturePath = sigCreator.absolutePath,
            departmentHeadSignaturePath = sigTeam.absolutePath,
            leaderSignaturePath = sigViolator.absolutePath
        )

        fun hasDarkSignaturePixels(bmp: android.graphics.Bitmap, centerX: Int, yTop: Int, halfW: Int, height: Int): Boolean {
            for (x in (centerX - halfW).coerceAtLeast(0)..(centerX + halfW).coerceAtMost(bmp.width - 1)) {
                for (y in yTop.coerceAtLeast(0) until (yTop + height).coerceAtMost(bmp.height)) {
                    val px = bmp.getPixel(x, y)
                    if (android.graphics.Color.red(px) < 40 && android.graphics.Color.green(px) < 40 && android.graphics.Color.blue(px) < 40) {
                        return true
                    }
                }
            }
            return false
        }

        // Landscape A4 canvas verification
        val landBmp = android.graphics.Bitmap.createBitmap(842, 595, android.graphics.Bitmap.Config.ARGB_8888)
        landBmp.eraseColor(android.graphics.Color.WHITE)
        MapExtractPdfGenerator.renderMapExtractToCanvas(android.graphics.Canvas(landBmp), baseData.copy(isLandscape = true), 842, 595)
        assertTrue("Missing creator signature on landscape extract", hasDarkSignaturePixels(landBmp, 120, 530, 40, 22))
        assertTrue("Missing dept signature on landscape extract", hasDarkSignaturePixels(landBmp, 421, 530, 40, 22))
        assertTrue("Missing leader signature on landscape extract", hasDarkSignaturePixels(landBmp, 710, 530, 40, 22))
        landBmp.recycle()

        // Portrait A4 canvas verification
        val portBmp = android.graphics.Bitmap.createBitmap(595, 842, android.graphics.Bitmap.Config.ARGB_8888)
        portBmp.eraseColor(android.graphics.Color.WHITE)
        MapExtractPdfGenerator.renderMapExtractToCanvas(android.graphics.Canvas(portBmp), baseData.copy(isLandscape = false), 595, 842)
        assertTrue("Missing creator signature on portrait extract", hasDarkSignaturePixels(portBmp, 100, 770, 40, 22))
        assertTrue("Missing dept signature on portrait extract", hasDarkSignaturePixels(portBmp, 297, 770, 40, 22))
        assertTrue("Missing leader signature on portrait extract", hasDarkSignaturePixels(portBmp, 495, 770, 40, 22))
        portBmp.recycle()

        // Unsigned canvas has blank signature slots
        val emptyBmp = android.graphics.Bitmap.createBitmap(842, 595, android.graphics.Bitmap.Config.ARGB_8888)
        emptyBmp.eraseColor(android.graphics.Color.WHITE)
        MapExtractPdfGenerator.renderMapExtractToCanvas(
            android.graphics.Canvas(emptyBmp),
            baseData.copy(isLandscape = true, creatorSignaturePath = "", departmentHeadSignaturePath = "", leaderSignaturePath = ""),
            842,
            595
        )
        assertFalse(hasDarkSignaturePixels(emptyBmp, 120, 530, 40, 22))
        assertFalse(hasDarkSignaturePixels(emptyBmp, 421, 530, 40, 22))
        assertFalse(hasDarkSignaturePixels(emptyBmp, 710, 530, 40, 22))
        emptyBmp.recycle()

        tempDir.deleteRecursively()
    }

    @Test
    fun mapExtractAttachmentHelper_resolvesAndDeduplicatesAcrossAllJournalTypes() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val tempDir = File(ctx.cacheDir, "extract_helper_${System.currentTimeMillis()}").apply { mkdirs() }
        try {
            val pdfA = File(tempDir, "So_Do_Trich_Luc_A.pdf").apply { writeText("%PDF-1.4 A") }
            val pdfB = File(tempDir, "So_Do_Trich_Luc_B.pdf").apply { writeText("%PDF-1.4 B") }
            File(tempDir, "So_Do_Trich_Luc_Unattached.pdf").apply { writeText("%PDF-1.4 U") }
            val missing = File(tempDir, "So_Do_Trich_Luc_Missing.pdf")

            val patrol = PatrolLogEntity(
                id = 1L, incidentType = "Phá rừng", latitude = 11.94, longitude = 108.43,
                vn2000X = 547000.0, vn2000Y = 1320000.0, accuracy = 3f, satellitesCount = 8,
                leaderName = "Nguyễn Văn A", userEmail = "",
                mapExtractPdfPath = "${pdfA.absolutePath}|${missing.absolutePath}"
            )
            val flora = FloraFaunaLogEntity(
                id = 2L, officerName = "Nguyễn Văn A", latitude = 11.94, longitude = 108.43,
                vn2000X = 547000.0, vn2000Y = 1320000.0, accuracy = 3f, satellitesCount = 8,
                appearanceDescription = "Thông ba lá", features = "", count = "1", habitatType = "",
                userEmail = "",
                mapExtractPdfPath = MapExtractAttachmentHelper.joinExtractPdfPaths(listOf(pdfA, pdfB))
            )
            val impact = NaturalImpactLogEntity(
                id = 3L, officerName = "Nguyễn Văn A", latitude = 11.94, longitude = 108.43,
                vn2000X = 547000.0, vn2000Y = 1320000.0, accuracy = 3f, satellitesCount = 8,
                cause = "Sạt lở", userEmail = "",
                mapExtractPdfPath = pdfB.absolutePath
            )
            val journal = DailyJournalEntity(
                id = 4L, dateStr = "2026-11-25", content = "Tuần tra", userEmail = "",
                mapExtractPdfPath = pdfA.absolutePath
            )

            val resolvedPatrol = MapExtractAttachmentHelper.resolveExtractPdfFiles(ctx, patrol.mapExtractPdfPath)
            assertTrue(resolvedPatrol.map { it.name } == listOf("So_Do_Trich_Luc_A.pdf"))

            val collected = MapExtractAttachmentHelper.collectExtractPdfsForJournals(
                context = ctx,
                patrols = listOf(patrol),
                floraFauna = listOf(flora),
                impacts = listOf(impact),
                journal = journal
            )
            assertTrue("Expected exactly 2 deduplicated extract PDFs", collected.map { it.name } == listOf("So_Do_Trich_Luc_A.pdf", "So_Do_Trich_Luc_B.pdf"))
            assertFalse(collected.any { it.name == "So_Do_Trich_Luc_Unattached.pdf" })
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun exportFilteredDailyReportPackage_attachesOnlySelectedExtractPdfs() = kotlinx.coroutines.runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val repo = com.baoverung.app.repository.SurveyRepository(ctx)
        val expDir = repo.getExportDirectory().apply { mkdirs() }
        val attachedPdf = File(expDir, "So_Do_Trich_Luc_UnitAttached_${System.currentTimeMillis()}.pdf")
        val unattachedPdf = File(expDir, "So_Do_Trich_Luc_UnitUnattached_${System.currentTimeMillis()}.pdf")
        val createdReportFiles = mutableListOf<File>()
        try {
            attachedPdf.writeText("%PDF-1.4 attached")
            unattachedPdf.writeText("%PDF-1.4 unattached")

            val patrolWithExtract = PatrolLogEntity(
                id = 101L, incidentType = "Khai thác", latitude = 11.94, longitude = 108.43,
                vn2000X = 547000.0, vn2000Y = 1320000.0, accuracy = 3f, satellitesCount = 9,
                leaderName = "Cán bộ A", userEmail = "",
                mapExtractPdfPath = attachedPdf.absolutePath
            )
            val pkgWith = repo.exportFilteredDailyReportPackage(
                waypoints = emptyList(),
                tracks = emptyList(),
                patrols = listOf(patrolWithExtract),
                polygons = emptyList(),
                date = "2026-11-25",
                floraFauna = emptyList(),
                impacts = emptyList(),
                journal = DailyJournalEntity(id = 102L, dateStr = "2026-11-25", content = "Nhật ký", userEmail = "")
            )
            createdReportFiles.addAll(pkgWith.allAttachmentFiles)
            assertTrue(pkgWith.mapExtractFiles.any { it.name == attachedPdf.name })
            assertTrue(pkgWith.allAttachmentFiles.any { it.name == attachedPdf.name })
            assertFalse(pkgWith.allAttachmentFiles.any { it.name == unattachedPdf.name })

            val patrolWithoutExtract = patrolWithExtract.copy(mapExtractPdfPath = "")
            val pkgWithout = repo.exportFilteredDailyReportPackage(
                waypoints = emptyList(),
                tracks = emptyList(),
                patrols = listOf(patrolWithoutExtract),
                polygons = emptyList(),
                date = "2026-11-25",
                floraFauna = emptyList(),
                impacts = emptyList(),
                journal = DailyJournalEntity(id = 102L, dateStr = "2026-11-25", content = "Nhật ký", userEmail = "")
            )
            createdReportFiles.addAll(pkgWithout.allAttachmentFiles)
            assertTrue(pkgWithout.mapExtractFiles.isEmpty())
            assertFalse(pkgWithout.allAttachmentFiles.any { it.name == attachedPdf.name })
            assertFalse(pkgWithout.allAttachmentFiles.any { it.name == unattachedPdf.name })
        } finally {
            attachedPdf.delete()
            unattachedPdf.delete()
            createdReportFiles.forEach { if (it.exists() && it != attachedPdf && it != unattachedPdf) it.delete() }
        }
    }

    @Test
    fun unifiedDepartmentLabelAndRemovedAdminFields_consistentAcrossWordExports() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val cacheDir = ctx.cacheDir
        val patrol = PatrolLogEntity(
            id = 501L,
            incidentType = "Khai thác lâm sản trái phép",
            latitude = 11.94,
            longitude = 108.43,
            vn2000X = 547000.0,
            vn2000Y = 1320000.0,
            accuracy = 3.0f,
            satellitesCount = 10,
            leaderName = "Nguyễn Văn Kiểm",
            confiscatedTools = "Cưa máy cầm tay",
            confiscatedVolume = "1.2 m3 gỗ",
            onSiteAction = "Tạm giữ tang vật",
            userEmail = "kiem@test.vn",
            province = "TỉnhTestSơn",
            district = "HuyệnTestBình",
            commune = "XãTestAn",
            forestOwner = "Lâm phần Đạ Nghịch",
            forestCategory = "Rừng phòng hộ"
        )
        val flora = FloraFaunaLogEntity(
            id = 502L,
            officerName = "Nguyễn Văn Kiểm",
            latitude = 11.94,
            longitude = 108.43,
            vn2000X = 547000.0,
            vn2000Y = 1320000.0,
            accuracy = 3.0f,
            satellitesCount = 10,
            appearanceDescription = "Thân gỗ lớn",
            features = "Lá kép",
            count = "2 cá thể",
            habitatType = "Rừng thường xanh",
            temperature = "24",
            humidity = "78",
            canopyCover = "75%",
            surroundingPlants = "Trúc, nứa",
            specimens = "Mẫu lá khô",
            notes = "Ghi nhận thực địa",
            userEmail = "kiem@test.vn",
            forestCategory = "Rừng đặc dụng",
            forestOwner = "Lâm phần Đạ Nghịch"
        )
        val impact = NaturalImpactLogEntity(
            id = 503L,
            officerName = "Nguyễn Văn Kiểm",
            latitude = 11.94,
            longitude = 108.43,
            vn2000X = 547000.0,
            vn2000Y = 1320000.0,
            accuracy = 3.0f,
            satellitesCount = 10,
            cause = "Sạt lở đất",
            affectedAreaHa = 0.8,
            statusBefore = "Rừng ổn định",
            statusAfter = "Sạt lở cục bộ",
            resourceDamage = "Đổ gãy cây tái sinh",
            damageVolume = "3 m3",
            notes = "Theo dõi tiếp",
            userEmail = "kiem@test.vn",
            impactType = "Sạt lở",
            forestCategory = "Rừng sản xuất",
            forestOwner = "Lâm phần Đạ Nghịch",
            remediationProposal = "Gia cố taluy và trồng bổ sung"
        )
        val journal = DailyJournalEntity(
            id = 504L,
            dateStr = "2026-11-25",
            content = "Tuần tra kiểm tra rừng",
            userEmail = "kiem@test.vn",
            province = "TỉnhTestSơn",
            district = "HuyệnTestBình",
            commune = "XãTestAn",
            forestOwner = "Lâm phần Đạ Nghịch",
            forestCategory = "Rừng phòng hộ"
        )

        val outFiles = listOf(
            File(cacheDir, "test_unified_patrol.docx"),
            File(cacheDir, "test_unified_ff.docx"),
            File(cacheDir, "test_unified_ni.docx"),
            File(cacheDir, "test_unified_dj.docx"),
            File(cacheDir, "test_unified_daily_comprehensive.docx")
        )
        try {
            WordExportHelper.exportPatrolLogToWord(ctx, patrol.copy(notes = "Đã lập biên bản ban đầu"), "VN-2000", "BQL RPH", "Đội BVR Số 2", outputFile = outFiles[0])
            WordExportHelper.exportFloraFaunaLogToWord(ctx, flora.copy(scientificName = "Pinus kesiya"), "VN-2000", "BQL RPH", "Đội BVR Số 2", outputFile = outFiles[1])
            WordExportHelper.exportNaturalImpactLogToWord(ctx, impact, "VN-2000", "BQL RPH", "Đội BVR Số 2", outputFile = outFiles[2])
            WordExportHelper.exportDailyJournalToWord(ctx, journal, "VN-2000", "Nguyễn Văn Kiểm", "BQL RPH", "Đội BVR Số 2", outputFile = outFiles[3])
            WordExportHelper.exportComprehensiveDailyReportToWord(
                context = ctx,
                dateStr = "25/11/2026",
                officerName = "Nguyễn Văn Kiểm",
                unitName = "BQL RPH",
                departmentName = "Đội BVR Số 2",
                systemName = "VN-2000",
                patrols = listOf(patrol),
                ffLogs = listOf(flora),
                niLogs = listOf(impact),
                journal = journal,
                outputFile = outFiles[4]
            )

            outFiles.forEach { file ->
                assertTrue("Expected Word file ${file.name} to exist", file.exists() && file.length() > 0L)
                val xml = readDocxDocumentXml(file)
                assertTrue("${file.name} must show department from profile", xml.contains("Đội BVR Số 2"))
                assertTrue("${file.name} must show Lâm phần label", xml.contains("Lâm phần"))
                assertTrue("${file.name} must show forestOwner value", xml.contains("Lâm phần Đạ Nghịch"))
                assertFalse("${file.name} must not contain old label 'Đơn vị quản lý / Chủ rừng'", xml.contains("Đơn vị quản lý / Chủ rừng"))
                assertFalse("${file.name} must not contain old label 'Bộ phận / Đơn vị quản lý'", xml.contains("Bộ phận / Đơn vị quản lý"))
                assertFalse("${file.name} must not contain 'Địa bàn hành chính'", xml.contains("Địa bàn hành chính"))
                assertFalse("${file.name} must not concatenate removed commune", xml.contains("XãTestAn"))
                assertFalse("${file.name} must not concatenate removed district", xml.contains("HuyệnTestBình"))
                assertFalse("${file.name} must not concatenate removed province", xml.contains("TỉnhTestSơn"))
            }

            val patrolXml = readDocxDocumentXml(outFiles[0])
            listOf(
                "I. THÔNG TIN CHUNG VÀ ĐOÀN KIỂM TRA",
                "II. VỊ TRÍ LÂM PHẦN VÀ TỌA ĐỘ THỰC ĐỊA",
                "III. NỘI DUNG VI PHẠM VÀ ĐỐI TƯỢNG LIÊN QUAN",
                "IV. HIỆN TRƯỜNG, TANG VẬT, KHỐI LƯỢNG VÀ BIỆN PHÁP XỬ LÝ",
                "Tang vật, phương tiện tạm giữ",
                "Khối lượng / Số lượng",
                "Biện pháp xử lý tại chỗ",
                "Cưa máy cầm tay"
            ).forEach { expected ->
                assertTrue("Patrol doc missing '$expected'", patrolXml.contains(expected))
            }

            val floraXml = readDocxDocumentXml(outFiles[1])
            listOf(
                "I. THÔNG TIN CHUNG ĐỢT ĐIỀU TRA",
                "II. VỊ TRÍ LÂM PHẦN VÀ TỌA ĐỘ THỰC ĐỊA",
                "III. ĐỊNH DANH LOÀI VÀ TÌNH TRẠNG BẢO TỒN",
                "IV. ĐẶC ĐIỂM HÌNH THÁI, SỐ LƯỢNG VÀ CHỈ TIÊU ĐO ĐẾM",
                "V. SINH THÁI, SINH CẢNH, MÔI TRƯỜNG, MẪU VẬT VÀ GHI CHÚ",
                "Đặc điểm hình thái nhận dạng",
                "Loại sinh cảnh rừng",
                "Nhiệt độ môi trường",
                "Độ ẩm không khí",
                "Độ tán che của vòm lá",
                "Thực vật đồng sinh / Sinh thái",
                "Mẫu vật thu thập",
                "Mẫu lá khô"
            ).forEach { expected ->
                assertTrue("FloraFauna doc missing '$expected'", floraXml.contains(expected))
            }

            val impactXml = readDocxDocumentXml(outFiles[2])
            listOf(
                "I. THÔNG TIN CHUNG VÀ THỜI ĐIỂM GHI NHẬN",
                "II. VỊ TRÍ LÂM PHẦN VÀ TỌA ĐỘ KHU VỰC ẢNH HƯỞNG",
                "III. PHÂN LOẠI TÁC ĐỘNG, NGUYÊN NHÂN, DIỆN TÍCH VÀ BIẾN ĐỘNG RỪNG",
                "IV. THIỆT HẠI TÀI NGUYÊN, KHỐI LƯỢNG, KHẮC PHỤC VÀ GHI CHÚ",
                "Nguyên nhân",
                "Diện tích rừng bị ảnh hưởng",
                "Trạng thái rừng trước tác động",
                "Trạng thái rừng sau tác động",
                "Thiệt hại tài nguyên rừng",
                "Khối lượng thiệt hại",
                "Rừng ổn định",
                "Sạt lở cục bộ"
            ).forEach { expected ->
                assertTrue("NaturalImpact doc missing '$expected'", impactXml.contains(expected))
            }

            val repo = com.baoverung.app.repository.SurveyRepository(ctx)
            val dailyPkg = kotlinx.coroutines.runBlocking {
                repo.exportFilteredDailyReportPackage(
                    waypoints = emptyList(),
                    tracks = emptyList(),
                    patrols = listOf(patrol),
                    polygons = emptyList(),
                    date = "2026-11-25",
                    floraFauna = listOf(flora),
                    impacts = listOf(impact),
                    journal = journal
                )
            }
            val gpxFiles = dailyPkg.allAttachmentFiles.filter { it.extension.equals("gpx", ignoreCase = true) }
            val jsonFiles = dailyPkg.allAttachmentFiles.filter { it.extension.equals("json", ignoreCase = true) }
            assertTrue("Expected exactly 1 GPX file in daily package, got ${gpxFiles.size}", gpxFiles.size == 1)
            assertTrue("Expected 0 JSON files in daily package, got ${jsonFiles.size}", jsonFiles.isEmpty())
            dailyPkg.allAttachmentFiles.forEach { if (it.exists()) it.delete() }
        } finally {
            outFiles.forEach { if (it.exists()) it.delete() }
        }
    }

    @Test
    fun satelliteTileHttpClient_prioritizesIpv4AndBuildsFallbackMirrors() {
        val ipv6 = java.net.InetAddress.getByAddress("mt1.google.com", ByteArray(16) { idx -> if (idx == 0) 0x20 else idx.toByte() })
        val ipv4 = java.net.InetAddress.getByAddress("mt1.google.com", byteArrayOf(142.toByte(), 250.toByte(), 72, 14))
        assertTrue(ipv6 is java.net.Inet6Address)
        assertTrue(ipv4 is java.net.Inet4Address)

        val prioritized = com.baoverung.app.gis.SatelliteTileHttpClient.prioritizeIpv4(listOf(ipv6, ipv4))
        assertTrue("IPv4 address must be ordered before IPv6", prioritized.first() is java.net.Inet4Address)
        assertTrue("IPv6 address should follow IPv4", prioritized.last() is java.net.Inet6Address)

        val urls = com.baoverung.app.gis.SatelliteTileHttpClient.buildCandidateUrls("Satellite", 16, 52100, 29400)
        assertTrue("Satellite mirrors must not be empty", urls.size >= 3)
        assertTrue("Expected mt*.google.com mirror", urls.any { it.contains("mt") && it.contains("google.com/vt/lyrs=s") })
        assertTrue("Expected khms*.google.com backup", urls.any { it.contains("khms") && it.contains("google.com/kh/") })
        assertTrue("Expected arcgisonline fallback", urls.any { it.contains("arcgisonline.com") })
    }
}
