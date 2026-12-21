package integration

import com.example.module
import com.opendronediary.database.DatabaseConfig
import com.opendronediary.model.FlightLog
import com.opendronediary.model.User
import com.opendronediary.model.UserSession
import com.opendronediary.repository.FlightLogRepository
import com.opendronediary.repository.UserRepository
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.routing
import io.ktor.server.sessions.sessions
import io.ktor.server.sessions.set
import io.ktor.server.testing.testApplication
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FlightLogFilterIntegrationTest {
    init {
        DatabaseConfig.initDatabase()
    }

    @Test
    fun `flight log list filters by keyword and date range`() = testApplication {
        val stamp = System.nanoTime()
        val user = UserRepository().add(
            User(0, "filter_$stamp", "hashed", "filter_$stamp@example.com")
        )
        val repository = FlightLogRepository()
        repository.add(
            FlightLog(
                id = 0, flightDate = "2026-01-05", pilotName = "操縦者A", userId = user.id,
                takeoffLocation = "Alpha飛行場", landingLocation = "Alpha飛行場"
            )
        )
        repository.add(
            FlightLog(
                id = 0, flightDate = "2026-02-10", pilotName = "操縦者B", userId = user.id,
                takeoffLocation = "Beta飛行場", landingLocation = "Beta飛行場"
            )
        )
        application {
            module()
            routing {
                get("/test-filter-session") {
                    call.sessions.set(UserSession(user.id, user.username))
                    call.respondText("ok")
                }
            }
        }
        val client = createClient { followRedirects = false }
        val cookie = client.get("/test-filter-session").headers[HttpHeaders.SetCookie]
            ?.substringBefore(";") ?: error("セッションCookieが設定されませんでした")

        suspend fun fetch(path: String): String {
            val response = client.get(path) { headers.append(HttpHeaders.Cookie, cookie) }
            assertEquals(HttpStatusCode.OK, response.status, "$path は200で表示されること")
            return response.bodyAsText()
        }

        val all = fetch("/flightlogs/ui")
        assertTrue(all.contains("絞り込む"), "絞り込みフォームが表示されること")
        assertTrue(all.contains("Alpha飛行場") && all.contains("Beta飛行場"), "未絞り込みでは全件表示されること")

        val byKeyword = fetch("/flightlogs/ui?keyword=Alpha")
        assertTrue(byKeyword.contains("Alpha飛行場"), "キーワード一致の記録が表示されること")
        assertFalse(byKeyword.contains("Beta飛行場"), "キーワード不一致の記録が表示されないこと")
        assertTrue(byKeyword.contains("1 件表示（全 2 件）"), "件数表示が絞り込み結果を反映すること")

        val byDate = fetch("/flightlogs/ui?fromDate=2026-02-01&toDate=2026-02-28")
        assertTrue(byDate.contains("Beta飛行場"), "日付範囲内の記録が表示されること")
        assertFalse(byDate.contains("Alpha飛行場"), "日付範囲外の記録が表示されないこと")

        val sortedAsc = fetch("/flightlogs/ui?sort=date_asc")
        assertTrue(sortedAsc.contains("並び順"), "並び替えの選択欄が表示されること")
        assertTrue(
            sortedAsc.indexOf("Alpha飛行場") < sortedAsc.indexOf("Beta飛行場"),
            "date_asc では古い飛行日の記録が先に表示されること"
        )
        val sortedDesc = fetch("/flightlogs/ui?sort=date_desc")
        assertTrue(
            sortedDesc.indexOf("Beta飛行場") < sortedDesc.indexOf("Alpha飛行場"),
            "date_desc では新しい飛行日の記録が先に表示されること"
        )

        val noMatch = fetch("/flightlogs/ui?keyword=存在しない場所")
        assertTrue(noMatch.contains("条件に一致する飛行記録がありません"), "一致なしの案内が表示されること")

        val byPilot = fetch("/flightlogs/ui?pilotName=${java.net.URLEncoder.encode("操縦者A", Charsets.UTF_8)}")
        assertTrue(byPilot.contains("Alpha飛行場"), "操縦者一致の記録が表示されること")
        assertFalse(byPilot.contains("Beta飛行場"), "操縦者不一致の記録が表示されないこと")
        assertTrue(byPilot.contains("操縦者"), "操縦者の選択欄が表示されること")
        assertTrue(byPilot.contains("/flightlogs/export.csv?"), "CSVボタンが絞り込み条件を引き継ぐこと")
        assertTrue(byPilot.contains("pilotName="), "CSVボタンの引き継ぎに操縦者条件が含まれること")

        val pilotCsv = fetch("/flightlogs/export.csv?pilotName=${java.net.URLEncoder.encode("操縦者A", Charsets.UTF_8)}")
        assertTrue(pilotCsv.contains("操縦者A"), "操縦者で絞り込んだCSVに一致記録が含まれること")
        assertFalse(pilotCsv.contains("操縦者B"), "操縦者で絞り込んだCSVに不一致記録が含まれないこと")
    }
}
