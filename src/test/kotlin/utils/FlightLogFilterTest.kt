package utils

import com.opendronediary.model.FlightLog
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FlightLogFilterTest {
    private val logs = listOf(
        FlightLog(
            id = 1, flightDate = "2026-01-05", pilotName = "山田太郎", userId = 1,
            takeoffLocation = "東京テスト場", landingLocation = "東京テスト場", aircraftId = 10
        ),
        FlightLog(
            id = 2, flightDate = "2026-02-10", pilotName = "佐藤花子", userId = 1,
            takeoffLocation = "Osaka Field", landingLocation = "Osaka Field", aircraftId = 20
        ),
        FlightLog(
            id = 3, flightDate = "2026-03-15", pilotName = "山田太郎", userId = 1,
            takeoffLandingLocation = "旧形式の場所", aircraftId = null
        )
    )

    @Test
    fun noCriteriaReturnsAll() {
        val criteria = FlightLogFilterCriteria()
        assertFalse(criteria.isActive)
        assertEquals(listOf(1, 2, 3), FlightLogFilter.filter(logs, criteria).map { it.id })
    }

    @Test
    fun filtersByDateRangeInclusive() {
        val criteria = FlightLogFilterCriteria(fromDate = "2026-02-01", toDate = "2026-03-15")
        assertTrue(criteria.isActive)
        assertEquals(listOf(2, 3), FlightLogFilter.filter(logs, criteria).map { it.id })
    }

    @Test
    fun filtersByKeywordAcrossLocationsAndPilotCaseInsensitive() {
        assertEquals(
            listOf(1),
            FlightLogFilter.filter(logs, FlightLogFilterCriteria(keyword = "東京")).map { it.id }
        )
        assertEquals(
            listOf(2),
            FlightLogFilter.filter(logs, FlightLogFilterCriteria(keyword = "osaka")).map { it.id }
        )
        assertEquals(
            listOf(1, 3),
            FlightLogFilter.filter(logs, FlightLogFilterCriteria(keyword = "山田")).map { it.id }
        )
        assertEquals(
            listOf(3),
            FlightLogFilter.filter(logs, FlightLogFilterCriteria(keyword = "旧形式")).map { it.id }
        )
    }

    @Test
    fun filtersByAircraftAndCombinedConditions() {
        assertEquals(
            listOf(2),
            FlightLogFilter.filter(logs, FlightLogFilterCriteria(aircraftId = 20)).map { it.id }
        )
        assertEquals(
            emptyList(),
            FlightLogFilter.filter(
                logs,
                FlightLogFilterCriteria(keyword = "山田", aircraftId = 20)
            ).map { it.id }
        )
    }

    @Test
    fun sortsByFlightDate() {
        assertEquals(
            listOf(3, 2, 1),
            FlightLogFilter.filter(logs, FlightLogFilterCriteria(sort = FlightLogSort.DATE_DESC)).map { it.id }
        )
        assertEquals(
            listOf(1, 2, 3),
            FlightLogFilter.filter(logs, FlightLogFilterCriteria(sort = FlightLogSort.DATE_ASC)).map { it.id }
        )
        // 未指定・不正なパラメータでは入力順を維持する
        assertEquals(listOf(1, 2, 3), FlightLogFilter.filter(logs, FlightLogFilterCriteria()).map { it.id })
        assertEquals(FlightLogSort.DATE_DESC, FlightLogSort.fromParam("date_desc"))
        assertEquals(FlightLogSort.DATE_ASC, FlightLogSort.fromParam(" DATE_ASC "))
        assertEquals(null, FlightLogSort.fromParam("unknown"))
        assertEquals(null, FlightLogSort.fromParam(null))
        assertTrue(FlightLogFilterCriteria(sort = FlightLogSort.DATE_ASC).isActive)
    }

    @Test
    fun filtersByPilotNameExactMatch() {
        assertEquals(
            listOf(1, 3),
            FlightLogFilter.filter(logs, FlightLogFilterCriteria(pilotName = "山田太郎")).map { it.id }
        )
        // 前後の空白は無視し、部分一致では絞り込まない（操縦者の特定が目的のため完全一致）
        assertEquals(
            listOf(2),
            FlightLogFilter.filter(logs, FlightLogFilterCriteria(pilotName = " 佐藤花子 ")).map { it.id }
        )
        assertEquals(
            emptyList(),
            FlightLogFilter.filter(logs, FlightLogFilterCriteria(pilotName = "山田")).map { it.id }
        )
        assertTrue(FlightLogFilterCriteria(pilotName = "山田太郎").isActive)
    }

    @Test
    fun filtersByPilotIdTakingPrecedenceOverName() {
        val idLogs = listOf(
            FlightLog(id = 11, flightDate = "2026-01-05", pilotName = "改名後の氏名", pilotId = 7, userId = 1),
            FlightLog(id = 12, flightDate = "2026-01-06", pilotName = "改名後の氏名", pilotId = 8, userId = 1),
            FlightLog(id = 13, flightDate = "2026-01-07", pilotName = "改名後の氏名", pilotId = null, userId = 1)
        )
        // 同名でも pilotId が異なる記録や pilotId なしの記録は含まれない
        assertEquals(
            listOf(11),
            FlightLogFilter.filter(idLogs, FlightLogFilterCriteria(pilotId = 7)).map { it.id }
        )
        // pilotId があれば pilotName より優先される（改名後も過去の記録を拾える）
        assertEquals(
            listOf(11),
            FlightLogFilter.filter(idLogs, FlightLogFilterCriteria(pilotId = 7, pilotName = "存在しない氏名")).map { it.id }
        )
        assertTrue(FlightLogFilterCriteria(pilotId = 7).isActive)
        assertTrue(FlightLogFilterCriteria(pilotId = 7).toQueryString().contains("pilotId=7"))
    }

    @Test
    fun queryStringCarriesFilterCriteria() {
        val criteria = FlightLogFilterCriteria(pilotName = "山田太郎", aircraftId = 10, sort = FlightLogSort.DATE_ASC)
        val query = criteria.toQueryString()
        assertTrue(query.startsWith("?"))
        assertTrue(query.contains("aircraftId=10"))
        assertTrue(query.contains("sort=date_asc"))
        assertTrue(query.contains("pilotName="))
        assertEquals("", FlightLogFilterCriteria().toQueryString())
    }

    @Test
    fun blankCriteriaAreIgnored() {
        val criteria = FlightLogFilterCriteria(fromDate = " ", keyword = "  ")
        assertFalse(criteria.isActive)
        assertEquals(3, FlightLogFilter.filter(logs, criteria).size)
    }
}
