package utils

import com.opendronediary.model.Aircraft
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FlightHoursAttentionTest {
    private fun status(id: Int, minutesSince: Int, interval: Int = 1200, hasRecord: Boolean = true) =
        AircraftMaintenanceStatus(
            aircraft = Aircraft(id = id, registrationSymbol = "JU$id", userId = 1),
            totalMinutes = minutesSince,
            minutesSinceMaintenance = minutesSince,
            intervalMinutes = interval,
            lastMaintenanceDate = if (hasRecord) "2026-01-01" else null,
            hasMaintenanceRecord = hasRecord
        )

    @Test
    fun `attention includes only overdue and due soon sorted by remaining`() {
        val overdue = status(1, minutesSince = 1500) // remaining -300
        val dueSoon = status(2, minutesSince = 1150) // remaining 50
        val overdueMore = status(3, minutesSince = 2000) // remaining -800
        val ok = status(4, minutesSince = 100)
        val noRecord = status(5, minutesSince = 100, hasRecord = false)

        val result = FlightHours.attentionStatuses(listOf(overdue, dueSoon, overdueMore, ok, noRecord))

        assertEquals(listOf(3, 1, 2), result.map { it.aircraft.id })
        assertTrue(result.all { it.level == "overdue" || it.level == "due_soon" })
    }

    @Test
    fun `attention is empty when nothing is due`() {
        val result = FlightHours.attentionStatuses(
            listOf(status(1, minutesSince = 0), status(2, minutesSince = 100, hasRecord = false))
        )
        assertTrue(result.isEmpty())
    }
}
