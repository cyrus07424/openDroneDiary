package utils

import com.opendronediary.model.Aircraft
import kotlin.test.Test
import kotlin.test.assertEquals

class AircraftCsvExporterTest {
    @Test
    fun exportsHeaderAndBomEvenWithoutRecords() {
        assertEquals(
            "\uFEFF登録記号,製造者,型式,製造番号,種類,型式認証番号,機体認証区分,機体認証番号,導入前の総飛行時間(分),点検間隔(時間),備考\n\n",
            AircraftCsvExporter.export(emptyList())
        )
    }

    @Test
    fun sortsRowsAndEscapesCellsWithNullFields() {
        val aircraft = listOf(
            Aircraft(id = 2, registrationSymbol = "second", userId = 1),
            Aircraft(
                id = 1,
                registrationSymbol = "JU,1",
                userId = 1,
                manufacturer = "maker",
                modelName = "model",
                serialNumber = "serial",
                category = "category",
                typeCertificateNumber = "type",
                aircraftCertificateClass = "class",
                aircraftCertificateNumber = "certificate",
                initialTotalMinutes = 90,
                maintenanceIntervalHours = 30,
                notes = "first, \"quoted\"\nnext"
            )
        )

        assertEquals(
            "\uFEFF登録記号,製造者,型式,製造番号,種類,型式認証番号,機体認証区分,機体認証番号,導入前の総飛行時間(分),点検間隔(時間),備考\n" +
                "\"JU,1\",maker,model,serial,category,type,class,certificate,90,30,\"first, \"\"quoted\"\"\nnext\"\n" +
                "second,,,,,,,,0,20,\n",
            AircraftCsvExporter.export(aircraft)
        )
    }
}
