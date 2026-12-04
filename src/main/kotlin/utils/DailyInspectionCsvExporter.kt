package utils

import com.opendronediary.model.Aircraft
import com.opendronediary.model.DailyInspectionRecord

object DailyInspectionCsvExporter {
    val headers: List<String> = listOf("点検年月日", "場所", "実施者", "登録記号") +
        DailyInspectionChecklist.items.map { it.label } +
        listOf("特記事項")

    fun export(records: List<DailyInspectionRecord>, aircraftById: Map<Int, Aircraft>): String {
        val body = records.sortedWith(dateComparator).joinToString("\n") { record ->
            val aircraft = record.aircraftId?.let { aircraftById[it] }
            val values = record.checklistValues()
            val cells = listOf(
                record.inspectionDate,
                record.location,
                record.inspectorName,
                aircraft?.registrationSymbol
            ) + DailyInspectionChecklist.items.map { DailyInspectionChecklist.labelOf(values[it.field]) } +
                listOf(record.inspectionResult)
            cells.joinToString(",") { FlightLogCsvExporter.csvCell(sanitize(it)) }
        }
        val headerLine = headers.joinToString(",") { FlightLogCsvExporter.csvCell(it) }
        return "\uFEFF$headerLine\n$body\n"
    }

    // 日付として解釈できる値は日付順に並べ、解釈できない値はその後に文字列順で並べる
    private val dateComparator: Comparator<DailyInspectionRecord> = Comparator { a, b ->
        val dateA = parseDate(a.inspectionDate)
        val dateB = parseDate(b.inspectionDate)
        when {
            dateA != null && dateB != null -> {
                val byDate = dateA.compareTo(dateB)
                if (byDate != 0) byDate else a.id.compareTo(b.id)
            }
            dateA != null -> -1
            dateB != null -> 1
            else -> {
                val byText = a.inspectionDate.compareTo(b.inspectionDate)
                if (byText != 0) byText else a.id.compareTo(b.id)
            }
        }
    }

    private val lenientFormatter: java.time.format.DateTimeFormatter =
        java.time.format.DateTimeFormatter.ofPattern("yyyy-M-d")

    private fun parseDate(value: String): java.time.LocalDate? {
        val text = value.trim()
        return try {
            java.time.LocalDate.parse(text)
        } catch (e: Exception) {
            try {
                java.time.LocalDate.parse(text, lenientFormatter)
            } catch (e2: Exception) {
                null
            }
        }
    }

    // 数式として解釈され得る先頭文字を持つ値は、文字列として扱わせるため ' を前置する
    private fun sanitize(value: String?): String? {
        if (value.isNullOrEmpty()) return value
        return if (value[0] in "=+-@\t\r") "'$value" else value
    }
}
