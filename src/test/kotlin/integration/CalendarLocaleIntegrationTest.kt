package integration

import com.example.module
import com.opendronediary.database.DatabaseConfig
import com.opendronediary.model.User
import com.opendronediary.model.UserSession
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
import kotlin.test.assertTrue

class CalendarLocaleIntegrationTest {
    init {
        DatabaseConfig.initDatabase()
    }

    @Test
    fun `calendar page loads the Japanese locale data for FullCalendar`() = testApplication {
        val stamp = System.nanoTime()
        val user = UserRepository().add(
            User(0, "calendar_$stamp", "hashed", "calendar_$stamp@example.com")
        )
        application {
            module()
            routing {
                get("/test-calendar-session") {
                    call.sessions.set(UserSession(user.id, user.username))
                    call.respondText("ok")
                }
            }
        }
        val client = createClient { followRedirects = false }
        val cookie = client.get("/test-calendar-session").headers[HttpHeaders.SetCookie]
            ?.substringBefore(";") ?: error("セッションCookieが設定されませんでした")

        val response = client.get("/flightlogs/ui/calendar") {
            headers.append(HttpHeaders.Cookie, cookie)
        }
        assertEquals(HttpStatusCode.OK, response.status)
        val body = response.bodyAsText()
        assertTrue(body.contains("fullcalendar@6.1.10/locales/ja.global.min.js"))
        assertTrue(body.contains("locale: 'ja'"))
    }
}
