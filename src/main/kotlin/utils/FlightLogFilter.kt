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
    val pilotName: String? = null,
    val pilotId: Int? = null,
    val sort: FlightLogSort? = null
) {
    val isActive: Boolean
        get() = !fromDate.isNullOrBlank() || !toDate.isNullOrBlank() ||
            !keyword.isNullOrBlank() || aircraftId != null || !pilotName.isNullOrBlank() || pilotId != null || sort != null

    /** CSV出力へ絞り込み条件を引き継ぐためのクエリ文字列（条件がなければ空文字）。 */
    fun toQueryString(): String {
        val params = mutableListOf<Pair<String, String>>()
        fromDate?.trim()?.takeIf { it.isNotEmpty() }?.let { params += "fromDate" to it }
        toDate?.trim()?.takeIf { it.isNotEmpty() }?.let { params += "toDate" to it }
        keyword?.trim()?.takeIf { it.isNotEmpty() }?.let { params += "keyword" to it }
        aircraftId?.let { params += "aircraftId" to it.toString() }
        pilotId?.let { params += "pilotId" to it.toString() }
        pilotName?.trim()?.takeIf { it.isNotEmpty() }?.let { params += "pilotName" to it }
        sort?.let {
            params += "sort" to when (it) {
                FlightLogSort.DATE_DESC -> "date_desc"
                FlightLogSort.DATE_ASC -> "date_asc"
            }
        }
        return params.joinToString("&", prefix = if (params.isEmpty()) "" else "?") { (key, value) ->
            "$key=${java.net.URLEncoder.encode(value, Charsets.UTF_8)}"
        }
    }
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
        val pilot = criteria.pilotName?.trim()?.takeIf { it.isNotEmpty() }?.lowercase()
        val filtered = logs.filter { log ->
            (from == null || log.flightDate >= from) &&
                (to == null || log.flightDate <= to) &&
                (criteria.aircraftId == null || log.aircraftId == criteria.aircraftId) &&
                // pilotId が指定された場合は ID で判定し、氏名の表記ゆれ・改名・同名の影響を受けない（pilotName より優先）
                (if (criteria.pilotId != null) log.pilotId == criteria.pilotId
                 else pilot == null || log.pilotName?.trim()?.lowercase() == pilot) &&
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
