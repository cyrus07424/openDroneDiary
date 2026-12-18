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
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FlightLogWeatherIntegrationTest {
    init {
        DatabaseConfig.initDatabase()
    }

    @Test
    fun `weather fields are saved and shown on the edit form`() = testApplication {
        val stamp = System.nanoTime()
        val user = UserRepository().add(
            User(0, "weather_$stamp", "hashed", "weather_$stamp@example.com")
        )
        application {
            module()
            routing {
                get("/test-weather-session") {
                    call.sessions.set(UserSession(user.id, user.username))
                    call.respondText("ok")
                }
            }
        }
        val client = createClient { followRedirects = false }
        val cookie = client.get("/test-weather-session").headers[HttpHeaders.SetCookie]
            ?.substringBefore(";") ?: error("セッションCookieが設定されませんでした")

        val created = client.submitForm(url = "/flightlogs/ui", formParameters = parameters {
            append("flightDate", "2026-12-11")
            append("pilotNameText", "操縦者")
            append("takeoffTime", "10:00")
            append("landingTime", "10:20")
            append("weather", "晴れ")
            append("windDirection", "北東")
            append("windSpeed", "3.5")
            append("temperature", "21")
        }) {
            headers.append(HttpHeaders.Cookie, cookie)
        }
        assertEquals(HttpStatusCode.Found, created.status)

        val saved = FlightLogRepository().getAllByUserId(user.id).single()
        assertEquals("晴れ", saved.weather)
        assertEquals("北東", saved.windDirection)
        assertEquals("3.5", saved.windSpeed)
        assertEquals("21", saved.temperature)

        val edit = client.get("/flightlogs/ui/${saved.id}") {
            headers.append(HttpHeaders.Cookie, cookie)
        }
        assertEquals(HttpStatusCode.OK, edit.status)
        val body = edit.bodyAsText()
        assertTrue(body.contains("天候（任意）"))
        assertTrue(body.contains("北東"))
        assertTrue(body.contains("3.5"))
        assertTrue(body.contains("気温 ℃（任意）"))
        assertTrue(
            Regex("""<input\b(?=[^>]*\bname="temperature")(?=[^>]*\bvalue="21")[^>]*>""").containsMatchIn(body)
        )
    }

    @Test
    fun `unknown weather value is not saved`() = testApplication {
        val stamp = System.nanoTime()
        val user = UserRepository().add(
            User(0, "weather2_$stamp", "hashed", "weather2_$stamp@example.com")
        )
        application {
            module()
            routing {
                get("/test-weather2-session") {
                    call.sessions.set(UserSession(user.id, user.username))
                    call.respondText("ok")
                }
            }
        }
        val client = createClient { followRedirects = false }
        val cookie = client.get("/test-weather2-session").headers[HttpHeaders.SetCookie]
            ?.substringBefore(";") ?: error("セッションCookieが設定されませんでした")

        val created = client.submitForm(url = "/flightlogs/ui", formParameters = parameters {
            append("flightDate", "2026-12-11")
            append("pilotNameText", "操縦者")
            append("takeoffTime", "10:00")
            append("landingTime", "10:20")
            append("weather", "台風")
        }) {
            headers.append(HttpHeaders.Cookie, cookie)
        }
        assertEquals(HttpStatusCode.Found, created.status)

        val saved = FlightLogRepository().getAllByUserId(user.id).single()
        assertNull(saved.weather)
    }
}
