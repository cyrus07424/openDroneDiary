package utils

import com.opendronediary.model.Aircraft

object AircraftCsvExporter {
    val headers: List<String> = listOf(
        "登録記号",
        "製造者",
        "型式",
        "製造番号",
        "種類",
        "型式認証番号",
        "機体認証区分",
        "機体認証番号",
        "導入前の総飛行時間(分)",
        "点検間隔(時間)",
        "備考"
    )

    fun export(aircraft: List<Aircraft>): String {
        val body = aircraft.sortedBy { it.id }.joinToString("\n") { craft ->
            listOf(
                craft.registrationSymbol,
                craft.manufacturer,
                craft.modelName,
                craft.serialNumber,
                craft.category,
                craft.typeCertificateNumber,
                craft.aircraftCertificateClass,
                craft.aircraftCertificateNumber,
                craft.initialTotalMinutes.toString(),
                craft.maintenanceIntervalHours.toString(),
                craft.notes
            ).joinToString(",") { FlightLogCsvExporter.csvCell(it) }
        }
        val headerLine = headers.joinToString(",") { FlightLogCsvExporter.csvCell(it) }
        return "\uFEFF$headerLine\n$body\n"
    }
}
