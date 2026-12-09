package utils

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ProhibitedAreaActCatalogTest {
    @Test
    fun catalogContainsTheThreeRequiredPoints() {
        assertEquals(3, ProhibitedAreaActCatalog.all.size)
        val byCode = ProhibitedAreaActCatalog.all.associate { it.code to it.label }
        assertEquals(
            "飛行場所が、対象施設周辺のイエローゾーン（おおむね1,000m以内）に当たらないことを確認した",
            byCode["yellowZone"]
        )
        assertEquals(
            "例外として飛行させる場合は、飛行開始48時間前までに通報が必要であることを確認した",
            byCode["notify48h"]
        )
        assertEquals(
            "小型無人機等飛行禁止法は、100g未満の機体も対象であることを確認した",
            byCode["under100g"]
        )
    }

    @Test
    fun storeKeepsKnownCodesInCatalogOrderAndDropsUnknown() {
        assertEquals(
            "yellowZone,under100g",
            ProhibitedAreaActCatalog.store(listOf("under100g", "unknown", "yellowZone"))
        )
        assertNull(ProhibitedAreaActCatalog.store(listOf("unknown")))
        assertNull(ProhibitedAreaActCatalog.store(emptyList()))
        assertNull(ProhibitedAreaActCatalog.store(null))
    }

    @Test
    fun parseAndFormatRoundTrip() {
        assertEquals(
            setOf("yellowZone", "notify48h"),
            ProhibitedAreaActCatalog.parse("yellowZone, notify48h,unknown")
        )
        assertTrue(ProhibitedAreaActCatalog.parse(null).isEmpty())
        assertTrue(ProhibitedAreaActCatalog.parse("").isEmpty())
        val formatted = ProhibitedAreaActCatalog.format("notify48h,yellowZone")
        assertTrue(formatted.indexOf("イエローゾーン") < formatted.indexOf("48時間前"))
        assertEquals("", ProhibitedAreaActCatalog.format(null))
    }
}
