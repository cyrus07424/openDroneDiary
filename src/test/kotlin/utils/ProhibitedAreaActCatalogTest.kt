package utils

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ProhibitedAreaActCatalogTest {
    @Test
    fun catalogContainsTheThreeRequiredPoints() {
        val labels = ProhibitedAreaActCatalog.all.joinToString("\n") { it.label }
        assertEquals(3, ProhibitedAreaActCatalog.all.size)
        assertTrue(labels.contains("イエローゾーン"))
        assertTrue(labels.contains("1,000m"))
        assertTrue(labels.contains("48時間前"))
        assertTrue(labels.contains("100g未満"))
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
