package integration

import com.example.module
import com.opendronediary.database.DatabaseConfig
import com.opendronediary.model.Pilot
import com.opendronediary.model.User
import com.opendronediary.model.UserSession
import com.opendronediary.repository.PilotRepository
import com.opendronediary.repository.UserRepository
import com.opendronediary.service.PilotService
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
import kotlin.test.assertTrue

class PilotFlightLogLinksIntegrationTest {
    init {
        DatabaseConfig.initDatabase()
    }

    @Test
    fun `pilot list and edit pages link to flight logs filtered by pilot`() = testApplication {
        val stamp = System.nanoTime()
        val user = UserRepository().add(
            User(0, "pilotlink_$stamp", "hashed", "pilotlink_$stamp@example.com")
        )
        val pilot = PilotService(PilotRepository()).add(
            Pilot(id = 0, name = "リンク操縦者$stamp", userId = user.id)
        )
        application {
            module()
            routing {
                get("/test-pilot-link-session") {
                    call.sessions.set(UserSession(user.id, user.username))
                    call.respondText("ok")
                }
            }
        }
        val client = createClient { followRedirects = false }
        val cookie = client.get("/test-pilot-link-session").headers[HttpHeaders.SetCookie]
            ?.substringBefore(";") ?: error("セッションCookieが設定されませんでした")

        suspend fun fetch(path: String): String {
            val response = client.get(path) { headers.append(HttpHeaders.Cookie, cookie) }
            assertEquals(HttpStatusCode.OK, response.status, "$path は200で表示されること")
            return response.bodyAsText()
        }

        val encoded = java.net.URLEncoder.encode(pilot.name, Charsets.UTF_8)
        val expectedListLink = "/flightlogs/ui?pilotName=$encoded"
        val expectedCsvLink = "/flightlogs/export.csv?pilotName=$encoded"

        val list = fetch("/pilots/ui")
        assertTrue(list.contains(expectedListLink), "パイロット一覧に操縦者で絞り込んだ飛行記録へのリンクがあること")
        assertTrue(list.contains(expectedCsvLink), "パイロット一覧に操縦者の飛行記録CSVへのリンクがあること")

        val edit = fetch("/pilots/ui/${pilot.id}")
        assertTrue(edit.contains(expectedListLink), "パイロット編集画面に操縦者で絞り込んだ飛行記録へのリンクがあること")
        assertTrue(edit.contains(expectedCsvLink), "パイロット編集画面に操縦者の飛行記録CSVへのリンクがあること")
        assertTrue(edit.contains("この操縦者の飛行記録"), "パイロット編集画面に導線の文言があること")
    }
}
