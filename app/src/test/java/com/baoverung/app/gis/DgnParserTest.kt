package com.baoverung.app.gis

import com.baoverung.app.data.model.GisFeature
import com.baoverung.app.data.model.GisShapeType
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

@RunWith(RobolectricTestRunner::class)
class DgnParserTest {
    @Test
    fun parseSampleDgnAndVerifyFeatures() {
        val dgnFile = File("C:/Users/PC/.gemini/antigravity/brain/be5da2d9-2047-4bb6-be5d-c1a123134536/.user_uploaded/media_1793758706173_88a4d0f9.dgn")
        assert(dgnFile.exists()) { "Sample DGN file not found: ${dgnFile.absolutePath}" }

        val features: List<GisFeature> = DgnParser.parseDgn(dgnFile, layerId = 1L)

        println("==================================================")
        println("TEST RESULT: Total features parsed = ${features.size}")
        val counts = features.groupBy { it.shapeType }.mapValues { it.value.size }
        println("Shape type breakdown: $counts")

        val textFeatures = features.filter { it.shapeType == GisShapeType.POINT && !it.attributes["Nội dung"].isNullOrBlank() }
        println("Total text/point features with label: ${textFeatures.size}")
        textFeatures.take(15).forEach { tf ->
            println("  [${tf.attributes["Level"]}] '${tf.attributes["Nội dung"]}' at lat=${tf.points.firstOrNull()?.latitude}, lon=${tf.points.firstOrNull()?.longitude}")
        }

        val polyFeatures = features.filter { it.shapeType == GisShapeType.POLYGON }
        println("Total polygon features: ${polyFeatures.size}")

        val lineFeatures = features.filter { it.shapeType == GisShapeType.LINE }
        println("Total line features: ${lineFeatures.size}")
        println("==================================================")

        assert(features.isNotEmpty()) { "Parsed feature list is empty – DGN loading failed!" }
        assert(textFeatures.isNotEmpty()) { "Text features were not extracted!" }
    }

    @Test
    fun parseWorkspaceDgnV8WithPureKotlinCfbfFallback() {
        val candidates = listOf(
            File("GEOGIS/VIDU/DC1.dgn"),
            File("../GEOGIS/VIDU/DC1.dgn"),
            File("E:/New folder/bvr_android/GEOGIS/VIDU/DC1.dgn")
        )
        val dc1File = candidates.firstOrNull { it.exists() }
        assert(dc1File != null && dc1File.exists()) { "DC1.dgn sample file not found" }

        val headers = ArrayList<ByteArray>()
        val levels = ArrayList<ByteArray>()
        val graphics = ArrayList<ByteArray>()
        DgnParser.collectV8CfbfStreamsFallback(dc1File!!, headers, levels, graphics)

        assert(graphics.isNotEmpty()) { "Pure-Kotlin CFBF fallback collected 0 graphic streams for ${dc1File.name}" }

        val cfbfRaw = DgnParser.parseDgnV8FromCollectedStreams(1L, headers, levels, graphics)
        assert(cfbfRaw.isNotEmpty()) { "Pure-Kotlin CFBF decoded 0 raw features for ${dc1File.name}" }

        val features = DgnParser.parseDgn(dc1File, layerId = 1L, centralMeridian = 107.75, zoneDegrees = 3)
        assert(features.isNotEmpty()) { "DgnParser.parseDgn returned 0 features for ${dc1File.name}" }
        println("DC1.dgn CFBF fallback streams=${graphics.size}, raw=${cfbfRaw.size}, converted=${features.size}")
    }
}
