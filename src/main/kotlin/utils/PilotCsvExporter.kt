package utils

import com.opendronediary.model.Pilot

object PilotCsvExporter {
    val headers: List<String> = listOf(
        "パイロット氏名",
        "技能証明番号",
        "登録日時"
    )

    fun export(pilots: List<Pilot>): String {
        val body = pilots.sortedBy { it.id }.joinToString("\n") { pilot ->
            listOf(
                pilot.name,
                pilot.skillCertificateNumber ?: "",
                pilot.createdAt?.toString()?.substring(0, 19)?.replace("T", " ") ?: ""
            ).joinToString(",") { FlightLogCsvExporter.csvCell(it) }
        }
        val headerLine = headers.joinToString(",") { FlightLogCsvExporter.csvCell(it) }
        return "\uFEFF$headerLine\n$body\n"
    }
}
