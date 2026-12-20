package utils

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SafetyMatterTemplatesTest {
    @Test
    fun `templates cover weather related examples`() {
        assertEquals(3, SafetyMatterTemplates.all.size)
        assertTrue(SafetyMatterTemplates.all.any { it.contains("降雨") })
        assertTrue(SafetyMatterTemplates.all.any { it.contains("強風") })
        assertTrue(SafetyMatterTemplates.all.any { it.contains("気象変化") })
        assertTrue(SafetyMatterTemplates.all.all { it.isNotBlank() })
    }
}
