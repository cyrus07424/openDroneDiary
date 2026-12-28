package utils

import java.time.LocalTime
import java.time.format.DateTimeParseException

object FlightTimeCalculator {
    
    /**
     * Calculate flight duration between takeoff and landing times
     * @param takeoffTime Time in HH:MM format
     * @param landingTime Time in HH:MM format
     * @return Flight duration as a formatted string or null if calculation failed
     */
    fun calculateFlightDuration(takeoffTime: String?, landingTime: String?): String? {
        if (takeoffTime.isNullOrEmpty() || landingTime.isNullOrEmpty()) {
            return null
        }
        
        return try {
            val takeoff = LocalTime.parse(takeoffTime)
            val landing = LocalTime.parse(landingTime)
            
            val totalMinutes = if (landing.isBefore(takeoff)) {
                // Handle next day landing (flight crosses midnight)
                // Calculate minutes from takeoff to midnight (24:00) + minutes from midnight to landing
                val minutesToMidnight = (24 * 60) - (takeoff.hour * 60 + takeoff.minute)
                val minutesFromMidnight = landing.hour * 60 + landing.minute
                minutesToMidnight + minutesFromMidnight
            } else {
                // Same day calculation
                val takeoffMinutes = takeoff.hour * 60 + takeoff.minute
                val landingMinutes = landing.hour * 60 + landing.minute
                landingMinutes - takeoffMinutes
            }
            
            val hours = totalMinutes / 60
            val minutes = totalMinutes % 60
            
            when {
                hours > 0 && minutes > 0 -> "${hours}時間${minutes}分"
                hours > 0 -> "${hours}時間"
                minutes > 0 -> "${minutes}分"
                else -> "0分"
            }
        } catch (e: DateTimeParseException) {
            null
        }
    }
    
    /**
     * 正味飛行時間。離陸〜着陸の時刻差から電源停止時間（分）を差し引く。
     * 電源停止時間が時刻差以上でも負にはせず0分とする。計算できない場合は null。
     */
    fun netFlightDuration(takeoffTime: String?, landingTime: String?, powerOffMinutes: Int?): String? {
        val gross = calculateFlightDuration(takeoffTime, landingTime) ?: return null
        val grossMinutes = durationToMinutes(gross) ?: return null
        val off = (powerOffMinutes ?: 0).coerceAtLeast(0)
        return formatMinutes((grossMinutes - off).coerceAtLeast(0))
    }

    /** 連続飛行の注記文。連続飛行でない場合は null。 */
    fun continuousFlightNote(continuousFlight: Boolean, powerOffMinutes: Int?): String? {
        if (!continuousFlight) return null
        return if (powerOffMinutes != null && powerOffMinutes > 0) {
            "連続飛行（電源停止 ${powerOffMinutes}分を含む）"
        } else {
            "連続飛行"
        }
    }

    /**
     * 着陸時刻が離陸時刻より前であれば、日をまたいだ飛行（着陸は翌日）とみなす。
     * 飛行時間の計算（calculateFlightDuration）と同じ判定を使う。
     */
    fun isNextDayLanding(takeoffTime: String?, landingTime: String?): Boolean {
        if (takeoffTime.isNullOrEmpty() || landingTime.isNullOrEmpty()) return false
        return try {
            LocalTime.parse(landingTime).isBefore(LocalTime.parse(takeoffTime))
        } catch (e: DateTimeParseException) {
            false
        }
    }

    /**
     * 表示用の着陸時刻。日をまたいだ飛行では「HH:MM（翌日）」と表示し、
     * 取扱要領の「日をまたいだ飛行を行った場合は、それがわかるように記入する」に対応する。
     */
    fun landingTimeDisplay(takeoffTime: String?, landingTime: String?): String? {
        if (landingTime.isNullOrEmpty()) return landingTime
        return if (isNextDayLanding(takeoffTime, landingTime)) "$landingTime（翌日）" else landingTime
    }

    /**
     * Validate time format (HH:MM)
     * @param time Time string to validate
     * @return true if valid format, false otherwise
     */
    fun isValidTimeFormat(time: String?): Boolean {
        if (time.isNullOrEmpty()) return false
        
        return try {
            LocalTime.parse(time)
            true
        } catch (e: DateTimeParseException) {
            false
        }
    }

    /**
     * 「1時間15分」「2時間」「15分」「01:30」を分に変換する。
     */
    fun durationToMinutes(duration: String?): Int? {
        if (duration.isNullOrBlank()) return null
        val text = duration.trim()
        val hourMinute = Regex("""^(?:(\d+)\s*時間)?\s*(?:(\d+)\s*分)?$""").matchEntire(text)
        if (hourMinute != null && (hourMinute.groupValues[1].isNotEmpty() || hourMinute.groupValues[2].isNotEmpty())) {
            val hours = hourMinute.groupValues[1].toIntOrNull() ?: 0
            val minutes = hourMinute.groupValues[2].toIntOrNull() ?: 0
            return hours * 60 + minutes
        }
        val clock = Regex("""^(\d{1,3}):(\d{2})$""").matchEntire(text)
        if (clock != null) {
            val hours = clock.groupValues[1].toIntOrNull() ?: return null
            val minutes = clock.groupValues[2].toIntOrNull() ?: return null
            if (minutes > 59) return null
            return hours * 60 + minutes
        }
        return text.toIntOrNull()
    }

    fun formatMinutes(totalMinutes: Int): String {
        val safe = totalMinutes.coerceAtLeast(0)
        val hours = safe / 60
        val minutes = safe % 60
        return when {
            hours > 0 && minutes > 0 -> "${hours}時間${minutes}分"
            hours > 0 -> "${hours}時間"
            else -> "${minutes}分"
        }
    }
}