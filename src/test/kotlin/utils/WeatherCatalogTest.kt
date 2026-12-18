package utils

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class WeatherCatalogTest {
    @Test
    fun normalizeAcceptsKnownWeatherOnly() {
        assertEquals("晴れ", WeatherCatalog.normalize("晴れ"))
        assertEquals("霧", WeatherCatalog.normalize(" 霧 "))
        assertNull(WeatherCatalog.normalize("台風"))
        assertNull(WeatherCatalog.normalize(""))
        assertNull(WeatherCatalog.normalize(null))
    }

    @Test
    fun windValuesAreTrimmedAndTruncatedToColumnLimits() {
        assertEquals("北東", WeatherCatalog.normalizeWindDirection(" 北東 "))
        assertEquals("あ".repeat(50), WeatherCatalog.normalizeWindDirection("あ".repeat(60)))
        assertEquals("3.5", WeatherCatalog.normalizeWindSpeed("3.5"))
        assertEquals("1".repeat(20), WeatherCatalog.normalizeWindSpeed("1".repeat(30)))
        assertNull(WeatherCatalog.normalizeWindSpeed("   "))
        assertNull(WeatherCatalog.normalizeWindDirection(null))
    }

    @Test
    fun temperatureIsTrimmedAndTruncatedToColumnLimit() {
        assertEquals("18", WeatherCatalog.normalizeTemperature(" 18 "))
        assertEquals("1".repeat(20), WeatherCatalog.normalizeTemperature("1".repeat(30)))
        assertNull(WeatherCatalog.normalizeTemperature("   "))
        assertNull(WeatherCatalog.normalizeTemperature(null))
    }
}
