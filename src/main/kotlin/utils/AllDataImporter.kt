package utils

import com.opendronediary.model.Aircraft
import com.opendronediary.model.DailyInspectionRecord
import com.opendronediary.model.FlightLog
import com.opendronediary.model.MaintenanceInspectionRecord
import com.opendronediary.model.Pilot
import com.opendronediary.service.AircraftService
import com.opendronediary.service.DailyInspectionRecordService
import com.opendronediary.service.DuplicateRegistrationException
import com.opendronediary.service.FlightLogService
import com.opendronediary.service.MaintenanceInspectionRecordService
import com.opendronediary.service.PilotService
import java.io.ByteArrayInputStream
import java.math.BigDecimal
import java.util.zip.ZipInputStream

/**
 * 全データの一括インポート（復元用）。AllDataExporter が出力したZIPを読み戻す。
 * userId は常に呼び出し側（セッションのユーザー）で設定し、CSV内の値は使わない。
 */
object AllDataImporter {
    const val AIRCRAFT_FILE = "aircraft.csv"
    const val PILOTS_FILE = "pilots.csv"
    const val FLIGHT_RECORDS_FILE = "flight-records.csv"
    const val DAILY_INSPECTIONS_FILE = "daily-inspections.csv"
    const val MAINTENANCE_INSPECTIONS_FILE = "maintenance-inspections.csv"

    val fileNames: List<String> = listOf(
        AIRCRAFT_FILE,
        PILOTS_FILE,
        FLIGHT_RECORDS_FILE,
        DAILY_INSPECTIONS_FILE,
        MAINTENANCE_INSPECTIONS_FILE
    )

    // ZIP爆弾対策として展開後の合計サイズに上限を設ける
    private const val MAX_TOTAL_BYTES = 100L * 1024 * 1024

    data class ImportError(val file: String, val row: Int, val reason: String)

    /** 行番号はヘッダー行を1行目とした CSV の行（レコード）番号。 */
    data class ParsedRow<T>(val row: Int, val value: T)

    data class ParseResult<T>(
        val rows: List<ParsedRow<T>> = emptyList(),
        val errors: List<ImportError> = emptyList()
    )

    /** 飛行記録・各点検は機体を登録記号で参照する中間表現。 */
    data class FlightLogImport(val registrationSymbol: String?, val log: FlightLog)
    data class DailyInspectionImport(val registrationSymbol: String?, val record: DailyInspectionRecord)
    data class MaintenanceInspectionImport(val registrationSymbol: String?, val record: MaintenanceInspectionRecord)

    data class KindCount(var imported: Int = 0, var skipped: Int = 0)

    data class ImportSummary(
        val counts: Map<String, KindCount>,
        val errors: List<ImportError>
    )

    /** ZIPを読み、既知のCSVファイル名→CSVテキストのMapを返す。ZIPでなければ空。 */
    fun readZip(bytes: ByteArray): Map<String, String> {
        val result = linkedMapOf<String, String>()
        var total = 0L
        try {
            ZipInputStream(ByteArrayInputStream(bytes), Charsets.UTF_8).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    if (entry.isDirectory) continue
                    val name = entry.name.substringAfterLast('/')
                    val content = zip.readNBytes((MAX_TOTAL_BYTES - total + 1).coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
                    total += content.size
                    if (total > MAX_TOTAL_BYTES) return emptyMap()
                    if (name in fileNames) {
                        result[name] = content.toString(Charsets.UTF_8)
                    }
                    zip.closeEntry()
                }
            }
        } catch (e: java.io.IOException) {
            return emptyMap()
        } catch (e: IllegalArgumentException) {
            return emptyMap()
        }
        return result
    }

    /** ダブルクォート囲み・クォート内のカンマ/改行/"" エスケープ・CRLF・BOM に対応した CSV パーサ。空行は読み飛ばす。 */
    fun parseCsv(text: String): List<List<String>> {
        val input = text.removePrefix("\uFEFF")
        val records = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val cell = StringBuilder()
        var inQuotes = false
        var i = 0
        fun endRecord() {
            row.add(cell.toString())
            cell.setLength(0)
            if (!(row.size == 1 && row[0].isEmpty())) records.add(row)
            row = mutableListOf()
        }
        while (i < input.length) {
            val c = input[i]
            if (inQuotes) {
                if (c == '"') {
                    if (i + 1 < input.length && input[i + 1] == '"') {
                        cell.append('"')
                        i++
                    } else {
                        inQuotes = false
                    }
                } else {
                    cell.append(c)
                }
            } else {
                when (c) {
                    '"' -> inQuotes = true
                    ',' -> {
                        row.add(cell.toString())
                        cell.setLength(0)
                    }
                    '\r' -> {
                        if (i + 1 < input.length && input[i + 1] == '\n') i++
                        endRecord()
                    }
                    '\n' -> endRecord()
                    else -> cell.append(c)
                }
            }
            i++
        }
        if (cell.isNotEmpty() || row.isNotEmpty()) endRecord()
        return records
    }

    // エクスポート時に数式対策で前置された ' を取り除き、空白は null にする
    private fun clean(value: String?): String? {
        var text = value ?: return null
        if (text.length >= 2 && text[0] == '\'' && text[1] in "=+-@\t\r") text = text.substring(1)
        return text.trim().ifEmpty { null }
    }

    /** ヘッダーが想定と異なれば null とエラー、一致すればデータ行を返す。 */
    private fun readRows(file: String, csv: String, expected: List<String>): Pair<List<Pair<Int, List<String>>>?, List<ImportError>> {
        val records = parseCsv(csv)
        val header = records.firstOrNull()?.map { it.trim() }
        if (header != expected) {
            return null to listOf(ImportError(file, 1, "ヘッダーが想定と異なるため、このファイルは取り込みません"))
        }
        return records.drop(1).mapIndexed { index, cells -> (index + 2) to cells } to emptyList()
    }

    private inline fun <T> parseRows(
        file: String,
        csv: String,
        expected: List<String>,
        convert: (cells: List<String?>) -> T
    ): ParseResult<T> {
        val (rows, headerErrors) = readRows(file, csv, expected)
        if (rows == null) return ParseResult(errors = headerErrors)
        val parsed = mutableListOf<ParsedRow<T>>()
        val errors = mutableListOf<ImportError>()
        for ((row, raw) in rows) {
            val cells = List(expected.size) { clean(raw.getOrNull(it)) }
            try {
                parsed += ParsedRow(row, convert(cells))
            } catch (e: RowException) {
                errors += ImportError(file, row, e.message ?: "不正な行です")
            }
        }
        return ParseResult(parsed, errors)
    }

    private class RowException(message: String) : RuntimeException(message)

    private fun required(value: String?, name: String): String = value ?: throw RowException("必須項目「$name」が空です")

    private fun intOrNull(value: String?, name: String): Int? =
        value?.let { it.toIntOrNull() ?: throw RowException("「$name」が数値として解釈できません: $it") }

    private fun decimalOrNull(value: String?, name: String): BigDecimal? =
        value?.let { it.toBigDecimalOrNull() ?: throw RowException("「$name」が数値として解釈できません: $it") }

    fun parseAircraft(csv: String): ParseResult<Aircraft> =
        parseRows(AIRCRAFT_FILE, csv, AircraftCsvExporter.headers) { c ->
            Aircraft(
                id = 0,
                registrationSymbol = required(c[0], "登録記号"),
                userId = 0,
                manufacturer = c[1],
                modelName = c[2],
                serialNumber = c[3],
                category = c[4],
                typeCertificateNumber = c[5],
                aircraftCertificateClass = c[6],
                aircraftCertificateNumber = c[7],
                initialTotalMinutes = intOrNull(c[8], "導入前の総飛行時間(分)") ?: 0,
                maintenanceIntervalHours = intOrNull(c[9], "点検間隔(時間)") ?: 20,
                notes = c[10]
            )
        }

    /** 登録日時は無視する。 */
    fun parsePilots(csv: String): ParseResult<Pilot> =
        parseRows(PILOTS_FILE, csv, PilotCsvExporter.headers) { c ->
            Pilot(id = 0, name = required(c[0], "パイロット氏名"), userId = 0, skillCertificateNumber = c[1])
        }

    fun parseFlightLogs(csv: String): ParseResult<FlightLogImport> {
        val h = FlightLogCsvExporter.headers
        fun idx(name: String) = h.indexOf(name)
        val result = parseRows(FLIGHT_RECORDS_FILE, csv, h) { c ->
            if (c[0]?.startsWith("合計（") == true) return@parseRows null
            val takeoffTime = c[idx("離陸時刻")]
            val cumulativeText = c[idx("製造後の総飛行時間")]
            val cumulative = cumulativeText?.let {
                FlightTimeCalculator.durationToMinutes(it)
                    ?: throw RowException("「製造後の総飛行時間」が解釈できません: $it")
            }
            val specificCell = c[idx("飛行禁止空域・飛行の方法")]
            val actCell = c[idx("小型無人機等飛行禁止法の確認")]
            val specific = specificCell?.let { cell ->
                SpecificFlightCatalog.store(SpecificFlightCatalog.all.filter { cell.contains(it.label) }.map { it.code })
            }
            val acts = actCell?.let { cell ->
                ProhibitedAreaActCatalog.store(ProhibitedAreaActCatalog.all.filter { cell.contains(it.label) }.map { it.code })
            }
            FlightLogImport(
                registrationSymbol = c[0],
                log = FlightLog(
                    id = 0,
                    flightDate = required(c[idx("飛行年月日")], "飛行年月日"),
                    pilotName = required(c[idx("飛行させた者の氏名")], "飛行させた者の氏名"),
                    skillCertificateNumber = c[idx("技能証明番号")],
                    flightPurpose = c[idx("飛行の目的")],
                    flightRoute = c[idx("飛行の経路")],
                    specificFlight = specific,
                    prohibitedAreaActChecks = acts,
                    takeoffLocation = c[idx("離陸場所")],
                    takeoffTime = takeoffTime,
                    landingLocation = c[idx("着陸場所")],
                    landingTime = c[idx("着陸時刻")]?.removeSuffix("（翌日）")?.trim()?.ifEmpty { null },
                    totalFlightTime = c[idx("飛行時間")],
                    cumulativeFlightMinutes = cumulative,
                    safetyMatters = c[idx("飛行の安全に影響のあった事項")],
                    issuesAndResponses = c[idx("不具合及びその対応")],
                    permissionNumber = c[idx("飛行許可・承認番号")],
                    flightSummary = c[idx("飛行概要")],
                    weather = c[idx("天候")],
                    windDirection = c[idx("風向")],
                    windSpeed = c[idx("風速")],
                    temperature = c[idx("気温")],
                    continuousFlight = c[idx("連続飛行")] == "該当",
                    powerOffMinutes = intOrNull(c[idx("電源停止時間（分）")], "電源停止時間（分）"),
                    takeoffLatitude = decimalOrNull(c[idx("離陸場所緯度")], "離陸場所緯度"),
                    takeoffLongitude = decimalOrNull(c[idx("離陸場所経度")], "離陸場所経度"),
                    landingLatitude = decimalOrNull(c[idx("着陸場所緯度")], "着陸場所緯度"),
                    landingLongitude = decimalOrNull(c[idx("着陸場所経度")], "着陸場所経度"),
                    issueOccurredDate = c[idx("不具合発生年月日")],
                    issueResolvedDate = c[idx("不具合処置年月日")],
                    issueConfirmer = c[idx("不具合確認者氏名")],
                    userId = 0
                )
            )
        }
        // 合計行は null として返しているので除外する
        return ParseResult(
            result.rows.mapNotNull { r -> r.value?.let { ParsedRow(r.row, it) } },
            result.errors
        )
    }

    fun parseDailyInspections(csv: String): ParseResult<DailyInspectionImport> =
        parseRows(DAILY_INSPECTIONS_FILE, csv, DailyInspectionCsvExporter.headers) { c ->
            val values = DailyInspectionChecklist.items.mapIndexed { i, item ->
                item.field to when (c[4 + i]) {
                    "異常なし" -> DailyInspectionChecklist.NORMAL
                    "異常あり" -> DailyInspectionChecklist.ABNORMAL
                    else -> null
                }
            }.toMap()
            DailyInspectionImport(
                registrationSymbol = c[3],
                record = DailyInspectionRecord(
                    id = 0,
                    inspectionDate = required(c[0], "点検年月日"),
                    location = required(c[1], "場所"),
                    inspectorName = required(c[2], "実施者"),
                    inspectionResult = c[4 + DailyInspectionChecklist.items.size] ?: "",
                    userId = 0,
                    airframeResult = values["airframeResult"],
                    propellerResult = values["propellerResult"],
                    frameResult = values["frameResult"],
                    communicationResult = values["communicationResult"],
                    propulsionResult = values["propulsionResult"],
                    powerResult = values["powerResult"],
                    automaticControlResult = values["automaticControlResult"],
                    controllerResult = values["controllerResult"],
                    batteryResult = values["batteryResult"]
                )
            )
        }

    fun parseMaintenanceInspections(csv: String): ParseResult<MaintenanceInspectionImport> =
        parseRows(MAINTENANCE_INSPECTIONS_FILE, csv, MaintenanceInspectionCsvExporter.headers) { c ->
            val content = required(c[5], "点検・修理・改造・整備の内容")
            val reason = c[6]
            MaintenanceInspectionImport(
                registrationSymbol = c[3],
                record = MaintenanceInspectionRecord(
                    id = 0,
                    inspectionDate = required(c[0], "点検年月日"),
                    location = required(c[1], "場所"),
                    inspectorName = required(c[2], "実施者"),
                    contentAndReason = if (reason != null) "$content（理由：$reason）" else content,
                    userId = 0,
                    totalFlightTime = c[4],
                    content = content,
                    reason = reason,
                    replacedParts = c[7],
                    notes = c[8]
                )
            )
        }

    /**
     * 解析済みのCSVを機体→パイロット→飛行記録→日常点検→点検整備の順に保存する。
     * 既存データと重複する行はスキップし、問題のある行はエラーとして集める。
     */
    fun importAll(
        userId: Int,
        files: Map<String, String>,
        aircraftService: AircraftService,
        pilotService: PilotService,
        flightLogService: FlightLogService,
        dailyInspectionRecordService: DailyInspectionRecordService,
        maintenanceInspectionRecordService: MaintenanceInspectionRecordService
    ): ImportSummary {
        val counts = linkedMapOf(
            "機体" to KindCount(),
            "パイロット" to KindCount(),
            "飛行記録" to KindCount(),
            "日常点検" to KindCount(),
            "点検整備" to KindCount()
        )
        val errors = mutableListOf<ImportError>()

        // 機体: 登録記号（大文字化）→ID。取り込み済みの機体も参照できるよう更新していく
        val aircraftIds = aircraftService.getAllByUserId(userId)
            .associate { it.registrationSymbol.trim().uppercase() to it.id }
            .toMutableMap()
        files[AIRCRAFT_FILE]?.let { csv ->
            val parsed = parseAircraft(csv)
            errors += parsed.errors
            for ((row, craft) in parsed.rows) {
                val key = craft.registrationSymbol.trim().uppercase()
                if (key in aircraftIds) {
                    counts.getValue("機体").skipped++
                    continue
                }
                try {
                    val saved = aircraftService.add(craft.copy(userId = userId))
                    aircraftIds[key] = saved.id
                    counts.getValue("機体").imported++
                } catch (e: DuplicateRegistrationException) {
                    counts.getValue("機体").skipped++
                }
            }
        }

        files[PILOTS_FILE]?.let { csv ->
            val parsed = parsePilots(csv)
            errors += parsed.errors
            val known = pilotService.getAllByUserId(userId)
                .map { it.name to it.skillCertificateNumber.orEmpty() }.toMutableSet()
            for ((_, pilot) in parsed.rows) {
                if (!known.add(pilot.name to pilot.skillCertificateNumber.orEmpty())) {
                    counts.getValue("パイロット").skipped++
                } else {
                    pilotService.add(pilot.copy(userId = userId))
                    counts.getValue("パイロット").imported++
                }
            }
        }

        fun resolveAircraft(file: String, row: Int, symbol: String?): Pair<Boolean, Int?> {
            if (symbol == null) return true to null
            val id = aircraftIds[symbol.trim().uppercase()]
            if (id == null) {
                errors += ImportError(file, row, "登録記号「$symbol」の機体が登録されていません")
                return false to null
            }
            return true to id
        }

        files[FLIGHT_RECORDS_FILE]?.let { csv ->
            val parsed = parseFlightLogs(csv)
            errors += parsed.errors
            val known = flightLogService.getAllByUserId(userId)
                .map { listOf(it.flightDate, it.pilotName, it.takeoffTime ?: it.takeoffLandingTime, it.aircraftId) }
                .toMutableSet()
            for ((row, item) in parsed.rows) {
                val (ok, aircraftId) = resolveAircraft(FLIGHT_RECORDS_FILE, row, item.registrationSymbol)
                if (!ok) continue
                val log = item.log
                if (!known.add(listOf(log.flightDate, log.pilotName, log.takeoffTime, aircraftId))) {
                    counts.getValue("飛行記録").skipped++
                } else {
                    flightLogService.add(log.copy(userId = userId, aircraftId = aircraftId))
                    counts.getValue("飛行記録").imported++
                }
            }
        }

        files[DAILY_INSPECTIONS_FILE]?.let { csv ->
            val parsed = parseDailyInspections(csv)
            errors += parsed.errors
            val known = dailyInspectionRecordService.getAllByUserId(userId)
                .map { listOf(it.inspectionDate, it.inspectorName, it.aircraftId) }.toMutableSet()
            for ((row, item) in parsed.rows) {
                val (ok, aircraftId) = resolveAircraft(DAILY_INSPECTIONS_FILE, row, item.registrationSymbol)
                if (!ok) continue
                val record = item.record
                if (!known.add(listOf(record.inspectionDate, record.inspectorName, aircraftId))) {
                    counts.getValue("日常点検").skipped++
                } else {
                    dailyInspectionRecordService.add(record.copy(userId = userId, aircraftId = aircraftId))
                    counts.getValue("日常点検").imported++
                }
            }
        }

        files[MAINTENANCE_INSPECTIONS_FILE]?.let { csv ->
            val parsed = parseMaintenanceInspections(csv)
            errors += parsed.errors
            val known = maintenanceInspectionRecordService.getAllByUserId(userId)
                .map { listOf(it.inspectionDate, it.inspectorName, it.aircraftId, it.content ?: it.contentAndReason) }
                .toMutableSet()
            for ((row, item) in parsed.rows) {
                val (ok, aircraftId) = resolveAircraft(MAINTENANCE_INSPECTIONS_FILE, row, item.registrationSymbol)
                if (!ok) continue
                val record = item.record
                if (!known.add(listOf(record.inspectionDate, record.inspectorName, aircraftId, record.content))) {
                    counts.getValue("点検整備").skipped++
                } else {
                    maintenanceInspectionRecordService.add(record.copy(userId = userId, aircraftId = aircraftId))
                    counts.getValue("点検整備").imported++
                }
            }
        }

        return ImportSummary(counts, errors)
    }
}
