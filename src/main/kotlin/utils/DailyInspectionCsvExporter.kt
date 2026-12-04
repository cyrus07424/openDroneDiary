package utils

import com.opendronediary.model.Aircraft
import com.opendronediary.model.DailyInspectionRecord

object DailyInspectionCsvExporter {
    val headers: List<String> = listOf("点検年月日", "場所", "実施者", "登録記号") +
        DailyInspectionChecklist.items.map { it.label } +
        listOf("特記事項")

    fun export(records: List<DailyInspectionRecord>, aircraftById: Map<Int, Aircraft>): String {
        val body = records.sortedWith(compareBy({ it.inspectionDate }, { it.id })).joinToString("\n") { record ->
            val aircraft = record.aircraftId?.let { aircraftById[it] }
            val values = record.checklistValues()
            val cells = listOf(
                record.inspectionDate,
                record.location,
                record.inspectorName,
                aircraft?.registrationSymbol
            ) + DailyInspectionChecklist.items.map { DailyInspectionChecklist.labelOf(values[it.field]) } +
                listOf(record.inspectionResult)
            cells.joinToString(",") { FlightLogCsvExporter.csvCell(it) }
        }
        val headerLine = headers.joinToString(",") { FlightLogCsvExporter.csvCell(it) }
        return "\uFEFF$headerLine\n$body\n"
    }
}
