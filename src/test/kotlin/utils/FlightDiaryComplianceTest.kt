package utils

import com.opendronediary.model.Aircraft
import com.opendronediary.model.FlightLog
import com.opendronediary.model.MaintenanceInspectionRecord
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FlightDiaryComplianceTest {
    @Test
    fun durationToMinutesParsesJapaneseAndClockFormats() {
        assertEquals(75, FlightTimeCalculator.durationToMinutes("1時間15分"))
        assertEquals(120, FlightTimeCalculator.durationToMinutes("2時間"))
        assertEquals(15, FlightTimeCalculator.durationToMinutes("15分"))
        assertEquals(90, FlightTimeCalculator.durationToMinutes("01:30"))
        assertEquals(90, FlightTimeCalculator.durationToMinutes("1:30"))
        assertEquals(90, FlightTimeCalculator.durationToMinutes("90"))
        assertNull(FlightTimeCalculator.durationToMinutes("  "))
        assertNull(FlightTimeCalculator.durationToMinutes("abc"))
        assertEquals("1時間15分", FlightTimeCalculator.formatMinutes(75))
        assertEquals("2時間", FlightTimeCalculator.formatMinutes(120))
        assertEquals("0分", FlightTimeCalculator.formatMinutes(0))
    }

    @Test
    fun specificFlightDropsNoneWhenAnotherCategoryIsSelected() {
        assertEquals("night", SpecificFlightCatalog.store(listOf("none", "night", "unknown")))
        assertEquals("none", SpecificFlightCatalog.store(listOf("none")))
        assertNull(SpecificFlightCatalog.store(listOf("unknown")))
        assertEquals("夜間飛行、目視外飛行", SpecificFlightCatalog.format("bvlos,night"))
        assertFalse(SpecificFlightCatalog.isSpecificFlight("none"))
        assertTrue(SpecificFlightCatalog.isSpecificFlight("night,none"))
    }

    @Test
    fun flightLogCsvMarksNextDayLanding() {
        val log = FlightLog(
            id = 1,
            userId = 1,
            flightDate = "2026-12-19",
            pilotName = "TEST-Muse",
            takeoffTime = "23:50",
            landingTime = "00:10",
            totalFlightTime = "20分"
        )
        val csv = FlightLogCsvExporter.export(listOf(log), emptyMap())
        val header = csv.trim().lines()[0].removePrefix("\uFEFF").split(",")
        val landingIdx = header.indexOf("着陸時刻")
        assertTrue(landingIdx >= 0, csv)
        val row = csv.trim().lines()[1].split(",")
        assertEquals("00:10（翌日）", row[landingIdx])
        val sameDay = log.copy(takeoffTime = "10:00", landingTime = "10:20")
        val csv2 = FlightLogCsvExporter.export(listOf(sameDay), emptyMap())
        assertEquals("10:20", csv2.trim().lines()[1].split(",")[landingIdx])
    }

    @Test
    fun checklistSummarizesKnownResultsOnly() {
        val values = mapOf(
            "airframeResult" to DailyInspectionChecklist.NORMAL,
            "propellerResult" to DailyInspectionChecklist.ABNORMAL,
            "frameResult" to "maybe"
        )
        assertEquals(listOf("プロペラ"), DailyInspectionChecklist.abnormalLabels(values))
        assertEquals(
            "機体全般: 異常なし / プロペラ: 異常あり / 特記: ゆるみ",
            DailyInspectionChecklist.summarize(values, "ゆるみ")
        )
        assertEquals("特記事項なし", DailyInspectionChecklist.summarize(emptyMap(), "  "))
    }

    @Test
    fun checklistResultLinesCoverAllItems() {
        val values = mapOf(
            "airframeResult" to DailyInspectionChecklist.NORMAL,
            "propellerResult" to DailyInspectionChecklist.ABNORMAL
        )
        val lines = DailyInspectionChecklist.resultLines(values)
        assertEquals(DailyInspectionChecklist.items.size, lines.size)
        assertEquals("機体全般: 異常なし", lines[0])
        assertEquals("プロペラ: 異常あり", lines[1])
        assertEquals("フレーム: 未記入", lines[2])
        assertEquals("バッテリー・燃料: 未記入", lines.last())
    }

    @Test
    fun checklistOverallLabelRequiresAllItemsNormal() {
        val allNormal = DailyInspectionChecklist.items.associate { it.field to DailyInspectionChecklist.NORMAL }
        assertEquals("異常なし", DailyInspectionChecklist.overallLabel(allNormal))

        val partial = mapOf("airframeResult" to DailyInspectionChecklist.NORMAL)
        assertEquals("未記入あり", DailyInspectionChecklist.overallLabel(partial))

        val withAbnormal = partial + ("propellerResult" to DailyInspectionChecklist.ABNORMAL)
        assertEquals("異常: プロペラ（未記入あり）", DailyInspectionChecklist.overallLabel(withAbnormal))

        val allKnownWithAbnormal = DailyInspectionChecklist.items.associate {
            it.field to if (it.field == "propellerResult") DailyInspectionChecklist.ABNORMAL else DailyInspectionChecklist.NORMAL
        }
        assertEquals("異常: プロペラ", DailyInspectionChecklist.overallLabel(allKnownWithAbnormal))

        assertNull(DailyInspectionChecklist.overallLabel(emptyMap()))
        assertNull(DailyInspectionChecklist.overallLabel(mapOf("airframeResult" to "  ")))
    }

    @Test
    fun checklistDistinguishesUnknownValueFromMissing() {
        val values = mapOf("airframeResult" to "maybe")
        assertEquals("不明な値", DailyInspectionChecklist.labelOf("maybe"))
        assertEquals("未記入", DailyInspectionChecklist.labelOf(null))
        assertEquals("未記入", DailyInspectionChecklist.labelOf(" "))
        assertEquals("不明な値あり", DailyInspectionChecklist.overallLabel(values))
        assertEquals("機体全般: 不明な値", DailyInspectionChecklist.resultLines(values)[0])
    }

    @Test
    fun snapshotCountsEarlierSameDayFlights() {
        val earlier = flight(id = 1, date = "2026-01-01", minutes = "30分")
        val laterSameDay = flight(id = 3, date = "2026-01-02", minutes = "15分")
        val others = listOf(earlier, laterSameDay)

        assertEquals(
            100,
            FlightHours.snapshotMinutes(60, others, 10, "2026-01-02", thisId = 2)
        )
        assertEquals(
            115,
            FlightHours.snapshotMinutes(60, others, 10, "2026-01-02", thisId = 0)
        )
    }

    @Test
    fun maintenanceStatusUsesIntervalAndFlightsAfterLastWork() {
        val aircraft = Aircraft(
            id = 7,
            registrationSymbol = "JU0001",
            userId = 1,
            initialTotalMinutes = 0,
            maintenanceIntervalHours = 20
        )
        val before = flight(id = 1, date = "2026-01-01", minutes = "10時間", aircraftId = 7)
        val after = flight(id = 2, date = "2026-02-01", minutes = "19時間", aircraftId = 7)
        val maintenance = MaintenanceInspectionRecord(
            id = 1,
            inspectionDate = "2026-01-15",
            location = "格納庫",
            inspectorName = "山田",
            contentAndReason = "定期",
            userId = 1,
            aircraftId = 7
        )

        val withRecord = FlightHours.statuses(listOf(aircraft), listOf(before, after), listOf(maintenance)).single()
        assertEquals("due_soon", withRecord.level)
        assertEquals(19 * 60, withRecord.minutesSinceMaintenance)
        assertEquals(29 * 60, withRecord.totalMinutes)

        val overdue = FlightHours.statuses(
            listOf(aircraft),
            listOf(after.copy(totalFlightTime = "21時間")),
            listOf(maintenance)
        ).single()
        assertEquals("overdue", overdue.level)

        val missing = FlightHours.statuses(listOf(aircraft), listOf(before), emptyList()).single()
        assertEquals("no_record", missing.level)
    }

    @Test
    fun csvCellSanitizesFormulaLikeValues() {
        assertEquals("'=1+1", FlightLogCsvExporter.csvCell("=1+1"))
        assertEquals("'+1+1", FlightLogCsvExporter.csvCell("+1+1"))
        assertEquals("'-1+1", FlightLogCsvExporter.csvCell("-1+1"))
        assertEquals("'@SUM(A1:A10)", FlightLogCsvExporter.csvCell("@SUM(A1:A10)"))
        assertEquals("plain", FlightLogCsvExporter.csvCell("plain"))
        assertEquals("", FlightLogCsvExporter.csvCell(null))
        assertEquals("", FlightLogCsvExporter.csvCell(""))
    }

    @Test
    fun csvEscapesCellsAndStartsWithBom() {
        assertEquals("\"a,b\"", FlightLogCsvExporter.csvCell("a,b"))
        assertEquals("\"say \"\"hi\"\"\"", FlightLogCsvExporter.csvCell("say \"hi\""))
        val csv = FlightLogCsvExporter.export(
            listOf(flight(id = 1, date = "2026-03-01", minutes = "15分", purpose = "調査,点検")),
            mapOf(1 to Aircraft(id = 1, registrationSymbol = "JU1", userId = 1, manufacturer = "Maker"))
        )
        assertTrue(csv.startsWith("\uFEFF登録記号,"))
        assertTrue(csv.contains("\"調査,点検\""))
        assertTrue(csv.contains("Maker"))
    }

    @Test
    fun csvAppendsTotalRowWithSummedFlightTime() {
        val csv = FlightLogCsvExporter.export(
            listOf(
                flight(id = 1, date = "2026-03-01", minutes = "1時間15分"),
                flight(id = 2, date = "2026-03-02", minutes = "45分"),
                flight(id = 3, date = "2026-03-03", minutes = "解釈できない値")
            ),
            emptyMap()
        )
        val lines = csv.trim().lines()
        assertEquals(5, lines.size)
        val totalCells = lines.last().split(",")
        assertEquals("合計（3件）", totalCells[0])
        assertEquals("2時間", totalCells[FlightLogCsvExporter.headers.indexOf("飛行時間")])
        // 合計行の他の列は空であること
        assertTrue(totalCells.withIndex().all { (index, cell) ->
            index == 0 || index == FlightLogCsvExporter.headers.indexOf("飛行時間") || cell.isEmpty()
        })
    }

    @Test
    fun csvHasNoTotalRowWhenEmpty() {
        val csv = FlightLogCsvExporter.export(emptyList(), emptyMap())
        assertTrue(!csv.contains("合計"))
    }

    @Test
    fun csvIncludesWeatherColumnsAtEnd() {
        val log = FlightLog(
            id = 1,
            flightDate = "2026-03-01",
            pilotName = "山田",
            userId = 1,
            weather = "晴れ",
            windDirection = "北東",
            windSpeed = "3.5",
            temperature = "18"
        )
        val csv = FlightLogCsvExporter.export(listOf(log), emptyMap())
        val lines = csv.trim().lines()
        assertTrue(lines[0].contains("天候,風向,風速,気温,連続飛行,電源停止時間（分）,"))
        assertTrue(lines[1].contains("晴れ,北東,3.5,18,,"))
    }

    @Test
    fun csvIncludesCoordinatesAndIssueDetailsAtEnd() {
        val log = FlightLog(
            id = 1,
            flightDate = "2026-03-01",
            pilotName = "山田",
            userId = 1,
            takeoffLatitude = java.math.BigDecimal("35.681200"),
            takeoffLongitude = java.math.BigDecimal("139.767100"),
            landingLatitude = java.math.BigDecimal("35.690000"),
            landingLongitude = java.math.BigDecimal("139.770000"),
            issuesAndResponses = "モーター異音のため交換",
            issueOccurredDate = "2026-03-01",
            issueResolvedDate = "2026-03-02",
            issueConfirmer = "佐藤"
        )
        val csv = FlightLogCsvExporter.export(listOf(log), emptyMap())
        val lines = csv.trim().lines()
        assertTrue(lines[0].endsWith("離陸場所緯度,離陸場所経度,着陸場所緯度,着陸場所経度,不具合発生年月日,不具合処置年月日,不具合確認者氏名"))
        assertTrue(lines[1].endsWith("35.681200,139.767100,35.690000,139.770000,2026-03-01,2026-03-02,佐藤"))
    }

    private fun flight(
        id: Int,
        date: String,
        minutes: String,
        aircraftId: Int = 1,
        purpose: String? = null
    ): FlightLog {
        return FlightLog(
            id = id,
            flightDate = date,
            pilotName = "山田",
            userId = 1,
            totalFlightTime = minutes,
            aircraftId = aircraftId,
            flightPurpose = purpose
        )
    }
}
