package utils

import com.opendronediary.model.Aircraft
import com.opendronediary.model.FlightLog

/**
 * 様式1（飛行記録）に寄せたCSV。Excelで文字化けしないようBOM付きUTF-8を前提にする。
 */
object FlightLogCsvExporter {
    val headers: List<String> = listOf(
        "登録記号",
        "種類",
        "製造者",
        "型式",
        "製造番号",
        "型式認証書番号",
        "機体認証の区分",
        "機体認証書番号",
        "飛行年月日",
        "飛行させた者の氏名",
        "技能証明番号",
        "飛行の目的",
        "飛行の経路",
        "飛行禁止空域・飛行の方法",
        "小型無人機等飛行禁止法の確認",
        "離陸場所",
        "離陸時刻",
        "着陸場所",
        "着陸時刻",
        "飛行時間",
        "製造後の総飛行時間",
        "飛行の安全に影響のあった事項",
        "不具合及びその対応",
        "飛行許可・承認番号",
        "飛行概要",
        "天候",
        "風向",
        "風速",
        "気温",
        "連続飛行",
        "電源停止時間（分）",
        "離陸場所緯度",
        "離陸場所経度",
        "着陸場所緯度",
        "着陸場所経度",
        "不具合発生年月日",
        "不具合処置年月日",
        "不具合確認者氏名"
    )

    fun export(logs: List<FlightLog>, aircraftById: Map<Int, Aircraft>): String {
        val body = logs.sortedWith(compareBy({ it.flightDate }, { it.id })).joinToString("\n") { log ->
            val aircraft = log.aircraftId?.let { aircraftById[it] }
            val takeoff = log.takeoffLocation ?: log.takeoffLandingLocation
            val landing = log.landingLocation ?: log.takeoffLandingLocation
            val duration = log.totalFlightTime ?: log.flightDuration
            val cumulative = log.cumulativeFlightMinutes?.let { FlightTimeCalculator.formatMinutes(it) }
            listOf(
                aircraft?.registrationSymbol,
                aircraft?.category,
                aircraft?.manufacturer,
                aircraft?.modelName,
                aircraft?.serialNumber,
                aircraft?.typeCertificateNumber,
                aircraft?.aircraftCertificateClass,
                aircraft?.aircraftCertificateNumber,
                log.flightDate,
                log.pilotName,
                log.skillCertificateNumber,
                log.flightPurpose,
                log.flightRoute,
                SpecificFlightCatalog.format(log.specificFlight).ifBlank { null },
                ProhibitedAreaActCatalog.format(log.prohibitedAreaActChecks).ifBlank { null },
                takeoff,
                log.takeoffTime ?: log.takeoffLandingTime,
                landing,
                FlightTimeCalculator.landingTimeDisplay(log.takeoffTime, log.landingTime),
                duration,
                cumulative,
                log.safetyMatters,
                log.issuesAndResponses,
                log.permissionNumber,
                log.flightSummary,
                log.weather,
                log.windDirection,
                log.windSpeed,
                log.temperature,
                if (log.continuousFlight) "該当" else null,
                log.powerOffMinutes?.toString(),
                log.takeoffLatitude?.toPlainString(),
                log.takeoffLongitude?.toPlainString(),
                log.landingLatitude?.toPlainString(),
                log.landingLongitude?.toPlainString(),
                log.issueOccurredDate,
                log.issueResolvedDate,
                log.issueConfirmer
            ).joinToString(",") { csvCell(it) }
        }
        val headerLine = headers.joinToString(",") { csvCell(it) }
        val totalLine = totalRow(logs)
        return if (totalLine != null) {
            "\uFEFF$headerLine\n$body\n$totalLine\n"
        } else {
            "\uFEFF$headerLine\n$body\n"
        }
    }

    /**
     * 末尾の合計行。先頭列に「合計（N件）」と記し、「飛行時間」列に各行の飛行時間の合計を置く。
     * 飛行時間が解釈できない行は合計から除く。記録が0件の場合は合計行を出さない。
     */
    private fun totalRow(logs: List<FlightLog>): String? {
        if (logs.isEmpty()) return null
        val totalMinutes = logs.sumOf { log ->
            FlightTimeCalculator.durationToMinutes(log.totalFlightTime ?: log.flightDuration) ?: 0
        }
        val cells = MutableList<String?>(headers.size) { null }
        cells[0] = "合計（${logs.size}件）"
        cells[headers.indexOf("飛行時間")] = FlightTimeCalculator.formatMinutes(totalMinutes)
        return cells.joinToString(",") { csvCell(it) }
    }

    fun csvCell(value: String?): String {
        val sanitized = sanitizeFormula(value ?: "")
        val escaped = sanitized.replace("\"", "\"\"")
        return if (sanitized.contains(',') || sanitized.contains('"') || sanitized.contains('\n') || sanitized.contains('\r')) {
            "\"$escaped\""
        } else {
            escaped
        }
    }

    // 数式として解釈され得る先頭文字を持つ値は、文字列として扱わせるため ' を前置する。
    // 全てのCSV出力はこのヘルパーを経由するため、ここで一括して対策する
    private fun sanitizeFormula(text: String): String {
        if (text.isEmpty()) return text
        return if (text[0] in "=+-@\t\r") "'$text" else text
    }
}
