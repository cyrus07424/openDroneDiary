package utils

import com.opendronediary.model.Aircraft
import com.opendronediary.model.DailyInspectionRecord
import kotlin.test.Test
import kotlin.test.assertEquals

class DailyInspectionCsvExporterTest {
    @Test
    fun exportsHeaderAndBomEvenWithoutRecords() {
        assertEquals(
            "\uFEFF点検年月日,場所,実施者,登録記号,機体全般,プロペラ,フレーム,通信系統,推進系統,電源系統,自動制御系統,操縦装置,バッテリー・燃料,特記事項\n\n",
            DailyInspectionCsvExporter.export(emptyList(), emptyMap())
        )
    }

    @Test
    fun sortsRowsAndEscapesCellsWithChecklistLabels() {
        val records = listOf(
            record(2, "2026-02-01", "later"),
            record(1, "2026-01-01", "first, \"quoted\"", aircraftId = 7, airframe = "normal", battery = "abnormal", remarks = "note")
        )
        val aircraft = Aircraft(id = 7, registrationSymbol = "JU,1", userId = 1)

        assertEquals(
            "\uFEFF点検年月日,場所,実施者,登録記号,機体全般,プロペラ,フレーム,通信系統,推進系統,電源系統,自動制御系統,操縦装置,バッテリー・燃料,特記事項\n" +
                "2026-01-01,\"first, \"\"quoted\"\"\",inspector,\"JU,1\",異常なし,未記入,未記入,未記入,未記入,未記入,未記入,未記入,異常あり,note\n" +
                "2026-02-01,later,inspector,,未記入,未記入,未記入,未記入,未記入,未記入,未記入,未記入,未記入,\n",
            DailyInspectionCsvExporter.export(records, mapOf(7 to aircraft))
        )
    }

    @Test
    fun sortsByParsedDateAndSanitizesFormulaLikeCells() {
        val records = listOf(
            record(3, "not-a-date", "later"),
            record(2, "2026-10-01", "=1+1"),
            record(1, "2026-2-01", "feb")
        )

        assertEquals(
            "\uFEFF点検年月日,場所,実施者,登録記号,機体全般,プロペラ,フレーム,通信系統,推進系統,電源系統,自動制御系統,操縦装置,バッテリー・燃料,特記事項\n" +
                "2026-2-01,feb,inspector,,未記入,未記入,未記入,未記入,未記入,未記入,未記入,未記入,未記入,\n" +
                "2026-10-01,'=1+1,inspector,,未記入,未記入,未記入,未記入,未記入,未記入,未記入,未記入,未記入,\n" +
                "not-a-date,later,inspector,,未記入,未記入,未記入,未記入,未記入,未記入,未記入,未記入,未記入,\n",
            DailyInspectionCsvExporter.export(records, emptyMap())
        )
    }

    @Test
    fun exportsUnknownChecklistValueAsUnknownLabel() {
        val records = listOf(record(1, "2026-01-01", "loc", airframe = "maybe"))

        val csv = DailyInspectionCsvExporter.export(records, emptyMap())

        assertEquals(
            "\uFEFF点検年月日,場所,実施者,登録記号,機体全般,プロペラ,フレーム,通信系統,推進系統,電源系統,自動制御系統,操縦装置,バッテリー・燃料,特記事項\n" +
                "2026-01-01,loc,inspector,,不明な値,未記入,未記入,未記入,未記入,未記入,未記入,未記入,未記入,\n",
            csv
        )
    }

    private fun record(
        id: Int,
        date: String,
        location: String,
        aircraftId: Int? = null,
        airframe: String? = null,
        battery: String? = null,
        remarks: String = ""
    ) = DailyInspectionRecord(
        id = id,
        inspectionDate = date,
        location = location,
        inspectorName = "inspector",
        inspectionResult = remarks,
        userId = 1,
        aircraftId = aircraftId,
        airframeResult = airframe,
        batteryResult = battery
    )
}
