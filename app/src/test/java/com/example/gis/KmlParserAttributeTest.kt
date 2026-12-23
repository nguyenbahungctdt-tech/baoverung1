package com.baoverung.app.gis

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class KmlParserAttributeTest {

    @Test
    fun parseMapInfoSavedObjectsHtmlTable_extractsColumnsAndDecodesTcvn3() {
        val html = """
            <![CDATA[
            <html><body>
            <h3>MapInfo Saved Objects</h3>
            <table border="1">
                <tr><td>TT</td><td>35444</td></tr>
                <tr><td>matinh</td><td>67</td></tr>
                <tr><td>xa</td><td>§¾k Wil</td></tr>
                <tr><td>tk</td><td>30</td></tr>
                <tr><td>khoanh</td><td>5</td></tr>
                <tr><td>lo</td><td>68</td></tr>
                <tr><td>tobando</td><td></td></tr>
                <tr><td>dtich</td><td>14.16</td></tr>
                <tr><td>ldlr</td><td>HG</td></tr>
                <tr><td>mdsd</td><td>SX</td></tr>
            </table>
            </body></html>
            ]]>
        """.trimIndent()

        val parsed = KmlParser.parseDescriptionAttributes(html)

        assertEquals("35444", parsed["TT"])
        assertEquals("67", parsed["matinh"])
        assertEquals("Đắk Wil", parsed["xa"])
        assertEquals("30", parsed["tk"])
        assertEquals("5", parsed["khoanh"])
        assertEquals("68", parsed["lo"])
        assertEquals("", parsed["tobando"])
        assertEquals("14.16", parsed["dtich"])
        assertEquals("HG", parsed["ldlr"])
        assertEquals("SX", parsed["mdsd"])
        assertFalse(parsed.containsKey("MapInfo Saved Objects"))
        assertEquals(
            listOf("TT", "matinh", "xa", "tk", "khoanh", "lo", "tobando", "dtich", "ldlr", "mdsd"),
            parsed.keys.toList()
        )
    }

    @Test
    fun expandHtmlDescriptionAttributes_replacesRawHtmlDescription() {
        val legacyAttrs = linkedMapOf(
            "Tên" to "Lô 68",
            "Mô tả" to "<table><tr><td>tk</td><td>30</td></tr><tr><td>lo</td><td>68</td></tr></table>"
        )
        val expanded = KmlParser.expandHtmlDescriptionAttributes(legacyAttrs)

        assertEquals("Lô 68", expanded["Tên"])
        assertEquals("30", expanded["tk"])
        assertEquals("68", expanded["lo"])
        assertFalse(expanded.containsKey("Mô tả"))
    }
}
