package utils

import com.opendronediary.model.FlightLog

/**
 * 飛行記録一覧の絞り込み条件。いずれも未指定（null / 空）なら条件なしとして扱う。
 */
enum class FlightLogSort {
    DATE_DESC,
    DATE_ASC;

    companion object {
        fun fromParam(value: String?): FlightLogSort? = when (value?.trim()?.lowercase()) {
            "date_desc" -> DATE_DESC
            "date_asc" -> DATE_ASC
            else -> null
        }
    }
}

data class FlightLogFilterCriteria(
    val fromDate: String? = null,
    val toDate: String? = null,
    val keyword: String? = null,
    val aircraftId: Int? = null,
    val sort: FlightLogSort? = null
) {
    val isActive: Boolean
        get() = !fromDate.isNullOrBlank() || !toDate.isNullOrBlank() ||
            !keyword.isNullOrBlank() || aircraftId != null || sort != null
}

object FlightLogFilter {
    /**
     * 飛行日は ISO 形式（yyyy-MM-dd）の文字列のため、文字列比較で範囲判定できる。
     * キーワードは離陸場所・着陸場所・離着陸場所（旧項目）・操縦者名を対象に部分一致（大小区別なし）で判定する。
     */
    fun filter(logs: List<FlightLog>, criteria: FlightLogFilterCriteria): List<FlightLog> {
        val from = criteria.fromDate?.trim()?.takeIf { it.isNotEmpty() }
        val to = criteria.toDate?.trim()?.takeIf { it.isNotEmpty() }
        val keyword = criteria.keyword?.trim()?.takeIf { it.isNotEmpty() }?.lowercase()
        val filtered = logs.filter { log ->
            (from == null || log.flightDate >= from) &&
                (to == null || log.flightDate <= to) &&
                (criteria.aircraftId == null || log.aircraftId == criteria.aircraftId) &&
                (keyword == null || listOfNotNull(
                    log.takeoffLocation,
                    log.landingLocation,
                    log.takeoffLandingLocation,
                    log.pilotName
                ).any { it.lowercase().contains(keyword) })
        }
        return when (criteria.sort) {
            FlightLogSort.DATE_DESC -> filtered.sortedWith(compareByDescending<FlightLog> { it.flightDate }.thenByDescending { it.id })
            FlightLogSort.DATE_ASC -> filtered.sortedWith(compareBy<FlightLog> { it.flightDate }.thenBy { it.id })
            null -> filtered
        }
    }
}
