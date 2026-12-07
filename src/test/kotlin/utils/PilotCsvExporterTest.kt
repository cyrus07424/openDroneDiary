package utils

import com.opendronediary.model.Pilot
import java.time.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals

class PilotCsvExporterTest {
    @Test
    fun exportsHeaderAndBomEvenWithoutRecords() {
        assertEquals(
            "\uFEFFパイロット氏名,技能証明番号,登録日時\n\n",
            PilotCsvExporter.export(emptyList())
        )
    }

    @Test
    fun sanitizesFormulaLikeCells() {
        val pilots = listOf(
            Pilot(id = 1, name = "=1+1", userId = 1, skillCertificateNumber = "@evil")
        )

        assertEquals(
            "\uFEFFパイロット氏名,技能証明番号,登録日時\n" +
                "'=1+1,'@evil,\n",
            PilotCsvExporter.export(pilots)
        )
    }

    @Test
    fun sortsRowsAndEscapesCellsWithNullFields() {
        val pilots = listOf(
            Pilot(id = 2, name = "second", userId = 1),
            Pilot(
                id = 1,
                name = "山田,太郎",
                userId = 1,
                skillCertificateNumber = "CERT-1",
                createdAt = LocalDateTime.of(2026, 1, 2, 3, 4, 5)
            )
        )

        assertEquals(
            "\uFEFFパイロット氏名,技能証明番号,登録日時\n" +
                "\"山田,太郎\",CERT-1,2026-01-02 12:04:05\n" +
                "second,,\n",
            PilotCsvExporter.export(pilots)
        )
    }
}
