package utils

import com.opendronediary.model.Aircraft
import com.opendronediary.model.DailyInspectionRecord
import com.opendronediary.model.FlightLog
import com.opendronediary.model.MaintenanceInspectionRecord
import com.opendronediary.model.Pilot
import org.junit.Test
import java.math.BigDecimal
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AllDataImporterTest {
    @Test
    fun `csv parser handles quotes commas newlines crlf and bom`() {
        val csv = "\uFEFFa,\"b,1\",\"c\"\"q\"\r\n\"x\ny\",,z\r\n\r\n"
        assertEquals(
            listOf(listOf("a", "b,1", "c\"q"), listOf("x\ny", "", "z")),
            AllDataImporter.parseCsv(csv)
        )
    }

    @Test
    fun `exported aircraft and pilots round trip`() {
        val craft = Aircraft(1, "JA123", 1, "DJI", "M3", "SN1", "回転翼", initialTotalMinutes = 90, maintenanceIntervalHours = 30, notes = "a,b\n=c")
        val parsedCraft = AllDataImporter.parseAircraft(AircraftCsvExporter.export(listOf(craft))).rows.single().value
        assertEquals(craft.copy(id = 0, userId = 0), parsedCraft)

        val pilot = Pilot(1, "山田 太郎", 1, "C-1")
        val parsedPilot = AllDataImporter.parsePilots(PilotCsvExporter.export(listOf(pilot))).rows.single().value
        assertEquals("山田 太郎", parsedPilot.name)
        assertEquals("C-1", parsedPilot.skillCertificateNumber)
    }

    @Test
    fun `exported flight logs round trip and total row is skipped`() {
        val craft = Aircraft(1, "JA123", 1)
        val specific = SpecificFlightCatalog.store(listOf("night", "did"))
        val acts = ProhibitedAreaActCatalog.store(ProhibitedAreaActCatalog.all.map { it.code })
        val log = FlightLog(
            1, "2025-01-02", pilotName = "山田", userId = 1, takeoffLocation = "A", landingLocation = "B",
            takeoffTime = "23:30", landingTime = "00:10", totalFlightTime = "40分", cumulativeFlightMinutes = 100,
            continuousFlight = true, powerOffMinutes = 5, takeoffLatitude = BigDecimal("-35.123"),
            specificFlight = specific, prohibitedAreaActChecks = acts, aircraftId = 1
        )
        val result = AllDataImporter.parseFlightLogs(FlightLogCsvExporter.export(listOf(log), mapOf(1 to craft)))
        assertTrue(result.errors.isEmpty(), result.errors.toString())
        val parsed = result.rows.single().value
        assertEquals("JA123", parsed.registrationSymbol)
        val p = parsed.log
        assertEquals("00:10", p.landingTime)
        assertEquals("40分", p.totalFlightTime)
        assertEquals(100, p.cumulativeFlightMinutes)
        assertTrue(p.continuousFlight)
        assertEquals(5, p.powerOffMinutes)
        assertEquals(BigDecimal("-35.123"), p.takeoffLatitude)
        assertEquals(specific, p.specificFlight)
        assertEquals(acts, p.prohibitedAreaActChecks)
    }

    @Test
    fun `exported inspections round trip`() {
        val craft = Aircraft(1, "JA123", 1)
        val daily = DailyInspectionRecord(
            1, "2025-01-02", "場所", "山田", "特記", 1, 1,
            airframeResult = "normal", propellerResult = "abnormal"
        )
        val d = AllDataImporter.parseDailyInspections(DailyInspectionCsvExporter.export(listOf(daily), mapOf(1 to craft))).rows.single().value
        assertEquals("JA123", d.registrationSymbol)
        assertEquals("normal", d.record.airframeResult)
        assertEquals("abnormal", d.record.propellerResult)
        assertEquals(null, d.record.frameResult)
        assertEquals("特記", d.record.inspectionResult)

        val maint = MaintenanceInspectionRecord(1, "2025-01-03", "場所", "山田", "x", 1, 1, "1時間", "交換", "劣化", "部品", "メモ")
        val m = AllDataImporter.parseMaintenanceInspections(MaintenanceInspectionCsvExporter.export(listOf(maint), mapOf(1 to craft))).rows.single().value
        assertEquals("交換（理由：劣化）", m.record.contentAndReason)
        assertEquals("部品", m.record.replacedParts)
    }

    @Test
    fun `wrong header and missing required values are reported`() {
        val bad = AllDataImporter.parsePilots("a,b,c\nx,y,z\n")
        assertTrue(bad.rows.isEmpty())
        assertEquals(1, bad.errors.single().row)

        val csv = PilotCsvExporter.headers.joinToString(",") + "\n,C-1,\n"
        val result = AllDataImporter.parsePilots(csv)
        assertTrue(result.rows.isEmpty())
        assertEquals(2, result.errors.single().row)
    }
}
