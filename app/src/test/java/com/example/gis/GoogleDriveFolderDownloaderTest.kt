package com.baoverung.app.gis

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GoogleDriveFolderDownloaderTest {

    @Test
    fun parseEmbeddedFolderHtml_extractsFolderTitleFilesAndSubfolders() {
        val html = """
            <!DOCTYPE html><html><head><title>bando_daithanh &amp; ranhgioi</title></head>
            <body><div class="flip-entries">
              <div class="flip-entry" id="entry-138NqaX6sorFApyxsk5YGvCpHjKZ1OHmm" tabindex="0" role="link">
                <div class="flip-entry-info">
                  <a href="https://drive.google.com/file/d/138NqaX6sorFApyxsk5YGvCpHjKZ1OHmm/view?usp=drive_web" target="_blank">
                    <div class="flip-entry-list-icon"></div>
                    <div class="flip-entry-title">bando2026.mbtiles</div>
                  </a>
                </div>
                <div class="flip-entry-last-modified"><div>Nov 16</div></div>
              </div>
              <div class="flip-entry" id="entry-FOLDER123_abc" tabindex="0" role="link">
                <div class="flip-entry-info">
                  <a href="https://drive.google.com/drive/folders/FOLDER123_abc?usp=drive_web" target="_blank">
                    <div class="flip-entry-title">Xa_Dai_Thanh</div>
                  </a>
                </div>
                <div class="flip-entry-last-modified"><div>Nov 18</div></div>
              </div>
            </div></body></html>
        """.trimIndent()

        val (title, items) = GoogleDriveFolderDownloader.parseEmbeddedFolderHtml(html)

        assertEquals("bando_daithanh & ranhgioi", title)
        assertEquals(2, items.size)
        assertEquals("138NqaX6sorFApyxsk5YGvCpHjKZ1OHmm", items[0].fileId)
        assertEquals("bando2026.mbtiles", items[0].name)
        assertEquals(false, items[0].isFolder)
        assertEquals("Nov 16", items[0].lastModifiedLabel)

        assertEquals("FOLDER123_abc", items[1].fileId)
        assertEquals("Xa_Dai_Thanh", items[1].name)
        assertTrue(items[1].isFolder)
        assertEquals("Nov 18", items[1].lastModifiedLabel)
    }

    @Test
    fun groupRawFilesToGisEntries_pairsCompanionFilesAndExcludesThemFromTopLevelList() {
        val rawFiles = listOf(
            GoogleDriveFolderDownloader.DriveRawFile("id_mb", "bando2026.mbtiles", false, "Nov 16"),
            GoogleDriveFolderDownloader.DriveRawFile("id_shp", "lo_rung.shp", false, "Nov 17", "Vector"),
            GoogleDriveFolderDownloader.DriveRawFile("id_dbf", "lo_rung.dbf", false, "Nov 17", "Vector"),
            GoogleDriveFolderDownloader.DriveRawFile("id_shx", "lo_rung.shx", false, "Nov 17", "Vector"),
            GoogleDriveFolderDownloader.DriveRawFile("id_prj", "lo_rung.prj", false, "Nov 17", "Vector"),
            GoogleDriveFolderDownloader.DriveRawFile("id_tab", "hien_trang.tab", false, "Nov 18", "MapInfo"),
            GoogleDriveFolderDownloader.DriveRawFile("id_dat", "hien_trang.dat", false, "Nov 18", "MapInfo"),
            GoogleDriveFolderDownloader.DriveRawFile("id_map", "hien_trang.map", false, "Nov 18", "MapInfo"),
            GoogleDriveFolderDownloader.DriveRawFile("id_id", "hien_trang.id", false, "Nov 18", "MapInfo"),
            GoogleDriveFolderDownloader.DriveRawFile("id_dgn", "mo_ta.dgn", false, "Nov 19", "MicroStation"),
            GoogleDriveFolderDownloader.DriveRawFile("id_txt", "mo_ta_famis.txt", false, "Nov 19", "MicroStation"),
            GoogleDriveFolderDownloader.DriveRawFile("id_zip", "bo_du_lieu.zip", false, "Nov 20")
        )

        val grouped = GoogleDriveFolderDownloader.groupRawFilesToGisEntries(rawFiles)

        assertEquals(5, grouped.size)

        val mb = grouped.first { it.name == "bando2026.mbtiles" }
        assertEquals("MBTILES", mb.detectedGisType)
        assertTrue(mb.companionFiles.isEmpty())

        val shp = grouped.first { it.name == "lo_rung.shp" }
        assertEquals("SHP", shp.detectedGisType)
        assertEquals(setOf("lo_rung.dbf", "lo_rung.shx", "lo_rung.prj"), shp.companionFiles.map { it.name }.toSet())

        val tab = grouped.first { it.name == "hien_trang.tab" }
        assertEquals("TAB", tab.detectedGisType)
        assertEquals(setOf("hien_trang.dat", "hien_trang.map", "hien_trang.id"), tab.companionFiles.map { it.name }.toSet())

        val dgn = grouped.first { it.name == "mo_ta.dgn" }
        assertEquals("DGN", dgn.detectedGisType)
        assertEquals(listOf("mo_ta_famis.txt"), dgn.companionFiles.map { it.name })

        val zip = grouped.first { it.name == "bo_du_lieu.zip" }
        assertEquals("ZIP", zip.detectedGisType)
    }

    @Test
    fun detectGisFileType_mapsAllSupportedExtensions() {
        assertEquals("MBTILES", GoogleDriveFolderDownloader.detectGisFileType("ban_do.MBTILES"))
        assertEquals("SHP", GoogleDriveFolderDownloader.detectGisFileType("ranh.shp"))
        assertEquals("TAB", GoogleDriveFolderDownloader.detectGisFileType("hientrang.tab"))
        assertEquals("MIF", GoogleDriveFolderDownloader.detectGisFileType("layer.mif"))
        assertEquals("GEOJSON", GoogleDriveFolderDownloader.detectGisFileType("points.geojson"))
        assertEquals("KML", GoogleDriveFolderDownloader.detectGisFileType("tuyen.kmz"))
        assertEquals("GPX", GoogleDriveFolderDownloader.detectGisFileType("track.gpx"))
        assertEquals("DXF", GoogleDriveFolderDownloader.detectGisFileType("cad.dxf"))
        assertEquals("DWG", GoogleDriveFolderDownloader.detectGisFileType("RANH.dwg"))
        assertEquals("DGN", GoogleDriveFolderDownloader.detectGisFileType("v7.dgn"))
        assertEquals("GTP", GoogleDriveFolderDownloader.detectGisFileType("file.gtp"))
        assertEquals("RASTER", GoogleDriveFolderDownloader.detectGisFileType("orthophoto.tif"))
        assertEquals("ZIP", GoogleDriveFolderDownloader.detectGisFileType("archive.zip"))
        assertNull(GoogleDriveFolderDownloader.detectGisFileType("readme.docx"))
    }

    @Test
    fun parseDriveConfirmDownloadUrl_parsesVirusWarningForm() {
        val html = """
            <html><body>
            <form id="download-form" action="https://drive.usercontent.google.com/download" method="get">
              <input type="hidden" name="id" value="138NqaX6sorFApyxsk5YGvCpHjKZ1OHmm">
              <input type="hidden" name="export" value="download">
              <input type="hidden" name="confirm" value="t">
              <input type="hidden" name="uuid" value="abc-123-xyz">
            </form>
            </body></html>
        """.trimIndent()

        val url = GoogleDriveFolderDownloader.parseDriveConfirmDownloadUrl(html, "138NqaX6sorFApyxsk5YGvCpHjKZ1OHmm")
        assertNotNull(url)
        assertTrue(url!!.contains("id=138NqaX6sorFApyxsk5YGvCpHjKZ1OHmm"))
        assertTrue(url.contains("confirm=t"))
        assertTrue(url.contains("uuid=abc-123-xyz"))
    }
}
