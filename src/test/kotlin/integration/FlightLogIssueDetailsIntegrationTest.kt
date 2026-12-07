package integration

import com.example.module
import com.opendronediary.database.DatabaseConfig
import com.opendronediary.model.User
import com.opendronediary.model.UserSession
import com.opendronediary.repository.FlightLogRepository
import com.opendronediary.repository.UserRepository
import io.ktor.client.request.forms.submitForm
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.parameters
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.routing
import io.ktor.server.sessions.sessions
import io.ktor.server.sessions.set
import io.ktor.server.testing.testApplication
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FlightLogIssueDetailsIntegrationTest {
    init {
        DatabaseConfig.initDatabase()
    }

    @Test
    fun `structured issue fields are saved and shown on the edit form`() = testApplication {
        val stamp = System.nanoTime()
        val user = UserRepository().add(
            User(0, "issue_$stamp", "hashed", "issue_$stamp@example.com")
        )
        application {
            module()
            routing {
                get("/test-issue-session") {
                    call.sessions.set(UserSession(user.id, user.username))
                    call.respondText("ok")
                }
            }
        }
        val client = createClient { followRedirects = false }
        val cookie = client.get("/test-issue-session").headers[HttpHeaders.SetCookie]
            ?.substringBefore(";") ?: error("セッションCookieが設定されませんでした")

        val created = client.submitForm(url = "/flightlogs/ui", formParameters = parameters {
            append("flightDate", "2026-12-07")
            append("pilotNameText", "操縦者")
            append("takeoffTime", "10:00")
            append("landingTime", "10:20")
            append("issuesAndResponses", "飛行中に異音を確認し着陸後に点検")
            append("issueOccurredDate", "2026-12-07")
            append("issueResolvedDate", "2026-12-08")
            append("issueConfirmer", "確認者太郎")
        }) {
            headers.append(HttpHeaders.Cookie, cookie)
        }
        assertEquals(HttpStatusCode.Found, created.status)

        val saved = FlightLogRepository().getAllByUserId(user.id).single()
        assertEquals("2026-12-07", saved.issueOccurredDate)
        assertEquals("2026-12-08", saved.issueResolvedDate)
        assertEquals("確認者太郎", saved.issueConfirmer)

        val edit = client.get("/flightlogs/ui/${saved.id}") {
            headers.append(HttpHeaders.Cookie, cookie)
        }
        assertEquals(HttpStatusCode.OK, edit.status)
        val body = edit.bodyAsText()
        assertTrue(body.contains("不具合事項・処置内容"))
        assertTrue(body.contains("確認者太郎"))
    }
}
