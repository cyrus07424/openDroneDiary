package utils

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FlightTimeCalculatorTest {

    @Test
    fun testCalculateFlightDurationNormalFlight() {
        // Normal same-day flight
        val result = FlightTimeCalculator.calculateFlightDuration("10:30", "11:45")
        assertEquals("1時間15分", result)
    }
    
    @Test
    fun testCalculateFlightDurationExactHour() {
        val result = FlightTimeCalculator.calculateFlightDuration("10:00", "12:00")
        assertEquals("2時間", result)
    }
    
    @Test
    fun testCalculateFlightDurationMinutesOnly() {
        val result = FlightTimeCalculator.calculateFlightDuration("10:30", "10:45")
        assertEquals("15分", result)
    }
    
    @Test
    fun testCalculateFlightDurationCrossesMiddnight() {
        // Flight that crosses midnight
        val result = FlightTimeCalculator.calculateFlightDuration("23:30", "01:30")
        assertEquals("2時間", result)
    }
    
    @Test
    fun testCalculateFlightDurationZeroMinutes() {
        val result = FlightTimeCalculator.calculateFlightDuration("10:30", "10:30")
        assertEquals("0分", result)
    }
    
    @Test
    fun testCalculateFlightDurationInvalidInput() {
        // Null inputs
        assertNull(FlightTimeCalculator.calculateFlightDuration(null, "10:30"))
        assertNull(FlightTimeCalculator.calculateFlightDuration("10:30", null))
        assertNull(FlightTimeCalculator.calculateFlightDuration(null, null))
        
        // Empty inputs
        assertNull(FlightTimeCalculator.calculateFlightDuration("", "10:30"))
        assertNull(FlightTimeCalculator.calculateFlightDuration("10:30", ""))
        
        // Invalid format
        assertNull(FlightTimeCalculator.calculateFlightDuration("25:00", "10:30"))
        assertNull(FlightTimeCalculator.calculateFlightDuration("10:30", "25:00"))
        assertNull(FlightTimeCalculator.calculateFlightDuration("abc", "10:30"))
    }
    
    @Test
    fun testIsNextDayLanding() {
        assertTrue(FlightTimeCalculator.isNextDayLanding("23:50", "00:10"))
        assertFalse(FlightTimeCalculator.isNextDayLanding("10:00", "11:00"))
        assertFalse(FlightTimeCalculator.isNextDayLanding("10:00", "10:00"))
        assertFalse(FlightTimeCalculator.isNextDayLanding(null, "00:10"))
        assertFalse(FlightTimeCalculator.isNextDayLanding("23:50", null))
        assertFalse(FlightTimeCalculator.isNextDayLanding("abc", "00:10"))
    }

    @Test
    fun testLandingTimeDisplay() {
        assertEquals("00:10（翌日）", FlightTimeCalculator.landingTimeDisplay("23:50", "00:10"))
        assertEquals("11:00", FlightTimeCalculator.landingTimeDisplay("10:00", "11:00"))
        assertEquals("10:00", FlightTimeCalculator.landingTimeDisplay("10:00", "10:00"))
        assertNull(FlightTimeCalculator.landingTimeDisplay("23:50", null))
    }

    @Test
    fun testNetFlightDurationSubtractsPowerOffMinutes() {
        // 10:00-11:00 = 60分、電源停止10分を差し引いて正味50分
        assertEquals("50分", FlightTimeCalculator.netFlightDuration("10:00", "11:00", 10))
        // 電源停止なしは時刻差そのもの
        assertEquals("1時間", FlightTimeCalculator.netFlightDuration("10:00", "11:00", null))
        assertEquals("1時間", FlightTimeCalculator.netFlightDuration("10:00", "11:00", 0))
        // 日をまたぐ飛行でも差し引ける
        assertEquals("1時間50分", FlightTimeCalculator.netFlightDuration("23:30", "01:30", 10))
        // 電源停止が時刻差以上でも負にならない
        assertEquals("0分", FlightTimeCalculator.netFlightDuration("10:00", "10:30", 45))
        // 時刻が計算できない場合は null
        assertNull(FlightTimeCalculator.netFlightDuration(null, "11:00", 10))
        assertNull(FlightTimeCalculator.netFlightDuration("10:00", null, 10))
    }

    @Test
    fun testContinuousFlightNote() {
        assertEquals("連続飛行（電源停止 10分を含む）", FlightTimeCalculator.continuousFlightNote(true, 10))
        assertEquals("連続飛行", FlightTimeCalculator.continuousFlightNote(true, null))
        assertEquals("連続飛行", FlightTimeCalculator.continuousFlightNote(true, 0))
        assertNull(FlightTimeCalculator.continuousFlightNote(false, 10))
    }

    @Test
    fun testIsValidTimeFormat() {
        // Valid formats
        assertTrue(FlightTimeCalculator.isValidTimeFormat("10:30"))
        assertTrue(FlightTimeCalculator.isValidTimeFormat("00:00"))
        assertTrue(FlightTimeCalculator.isValidTimeFormat("23:59"))
        assertTrue(FlightTimeCalculator.isValidTimeFormat("09:05"))
        
        // Invalid formats
        assertFalse(FlightTimeCalculator.isValidTimeFormat(null))
        assertFalse(FlightTimeCalculator.isValidTimeFormat(""))
        assertFalse(FlightTimeCalculator.isValidTimeFormat("25:00"))
        assertFalse(FlightTimeCalculator.isValidTimeFormat("10:60"))
        assertFalse(FlightTimeCalculator.isValidTimeFormat("abc"))
        assertFalse(FlightTimeCalculator.isValidTimeFormat("10-30"))
        assertFalse(FlightTimeCalculator.isValidTimeFormat("10:3"))
    }
}