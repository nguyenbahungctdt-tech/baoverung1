package com.baoverung.app.repository

import org.junit.Assert.assertEquals
import org.junit.Test

class ForestClassificationPaletteTest {

    @Test
    fun tt16AndTt33DistinguishByMaldLrAndLdlr() {
        // MALDLR 35: TT16 = HG (#FFD0FF), TT33 = RKB (#FFA0D0)
        val tt16ById = ForestClassificationRepository.getForestTypeTt16ByCode("35")
        val tt16ByFloat = ForestClassificationRepository.getForestTypeTt16ByCode("35.0")
        val tt16ByCode = ForestClassificationRepository.getForestTypeTt16ByCode("hg")
        assertEquals("HG", tt16ById?.code)
        assertEquals("#FFD0FF", tt16ById?.hex)
        assertEquals("#FFD0FF", tt16ByFloat?.hex)
        assertEquals("#FFD0FF", tt16ByCode?.hex)

        val tt33ById = ForestClassificationRepository.getForestTypeTt33ByCode("35")
        val tt33ByCode = ForestClassificationRepository.getForestTypeTt33ByCode("RKB")
        assertEquals("RKB", tt33ById?.code)
        assertEquals("#FFA0D0", tt33ById?.hex)
        assertEquals("#FFA0D0", tt33ByCode?.hex)

        // TT16 55 codes, TT33 101 codes
        assertEquals(55, ForestClassificationRepository.getForestTypesTt16().size)
        assertEquals(101, ForestClassificationRepository.getForestTypesTt33().size)
    }

    @Test
    fun landTypeTt08AndTcvn11565LookupByCodeAndId() {
        // Đất đai 92 mã
        assertEquals(92, ForestClassificationRepository.getLandTypes().size)
        assertEquals("#B4FFB4", ForestClassificationRepository.getLandTypeByCode("17")?.hex)
        assertEquals("#B4FFB4", ForestClassificationRepository.getLandTypeByCode("rsx")?.hex)

        // TT08/2024 67 mã
        assertEquals(67, ForestClassificationRepository.getLandTypesTt08().size)
        assertEquals("#B4FFB4", ForestClassificationRepository.getLandTypeTt08ByCode("19")?.hex)
        assertEquals("#B4FFB4", ForestClassificationRepository.getLandTypeTt08ByCode("RSX")?.hex)

        // TCVN 11565:2016 21 nhóm
        assertEquals(21, ForestClassificationRepository.getForestTypesTcvn().size)
        assertEquals("#267300", ForestClassificationRepository.getForestTypeTcvnByCode("TXG")?.hex)
        assertEquals("#00E6A9", ForestClassificationRepository.getForestTypeTcvnByCode("35")?.hex) // MALDLR 35 TT16 -> HG -> #00E6A9
    }
}
