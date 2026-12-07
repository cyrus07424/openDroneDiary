package utils

import org.junit.Test
import java.time.LocalDateTime
import kotlin.test.assertEquals

class DateTimeDisplayTest {
    @Test
    fun convertsUtcToJst() {
        assertEquals(
            "2026-12-01 12:13:33",
            DateTimeDisplay.formatUtcToJst(LocalDateTime.of(2026, 12, 1, 3, 13, 33))
        )
    }

    @Test
    fun crossesMidnightAndYearBoundary() {
        assertEquals(
            "2027-01-01 05:00:00",
            DateTimeDisplay.formatUtcToJst(LocalDateTime.of(2026, 12, 31, 20, 0, 0))
        )
    }

    @Test
    fun nullReturnsFallback() {
        assertEquals("", DateTimeDisplay.formatUtcToJst(null))
        assertEquals("不明", DateTimeDisplay.formatUtcToJst(null, "不明"))
    }
}
