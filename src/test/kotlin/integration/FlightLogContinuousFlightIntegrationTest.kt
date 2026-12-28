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
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FlightLogContinuousFlightIntegrationTest {
    init {
        DatabaseConfig.initDatabase()
    }

    @Test
    fun `continuous flight is saved with net flight time`() = testApplication {
        val stamp = System.nanoTime()
        val user = UserRepository().add(
            User(0, "cont_$stamp", "hashed", "cont_$stamp@example.com")
        )
        application {
            module()
            routing {
                get("/test-cont-session") {
                    call.sessions.set(UserSession(user.id, user.username))
                    call.respondText("ok")
                }
            }
        }
        val client = createClient { followRedirects = false }
        val cookie = client.get("/test-cont-session").headers[HttpHeaders.SetCookie]
            ?.substringBefore(";") ?: error("セッションCookieが設定されませんでした")

        val created = client.submitForm(url = "/flightlogs/ui", formParameters = parameters {
            append("flightDate", "2026-12-28")
            append("pilotNameText", "操縦者")
            append("takeoffTime", "10:00")
            append("landingTime", "11:00")
            append("continuousFlight", "1")
            append("powerOffMinutes", "10")
        }) {
            headers.append(HttpHeaders.Cookie, cookie)
        }
        assertEquals(HttpStatusCode.Found, created.status)

        val saved = FlightLogRepository().getAllByUserId(user.id).single()
        assertTrue(saved.continuousFlight)
        assertEquals(10, saved.powerOffMinutes)
        // 時刻差60分から電源停止10分を差し引いた正味飛行時間が記録される
        assertEquals("50分", saved.totalFlightTime)

        val edit = client.get("/flightlogs/ui/${saved.id}") {
            headers.append(HttpHeaders.Cookie, cookie)
        }
        assertEquals(HttpStatusCode.OK, edit.status)
        val body = edit.bodyAsText()
        assertTrue(body.contains("バッテリー交換等の電源停止を挟んだ連続飛行"))
        assertTrue(
            Regex("""<input\b(?=[^>]*\bname="powerOffMinutes")(?=[^>]*\bvalue="10")[^>]*>""").containsMatchIn(body)
        )

        val list = client.get("/flightlogs/ui") {
            headers.append(HttpHeaders.Cookie, cookie)
        }
        assertTrue(list.bodyAsText().contains("連続飛行（電源停止 10分を含む）"))
    }

    @Test
    fun `editing a continuous flight recalculates net time when total is unchanged`() = testApplication {
        val stamp = System.nanoTime()
        val user = UserRepository().add(
            User(0, "cont3_$stamp", "hashed", "cont3_$stamp@example.com")
        )
        application {
            module()
            routing {
                get("/test-cont3-session") {
                    call.sessions.set(UserSession(user.id, user.username))
                    call.respondText("ok")
                }
            }
        }
        val client = createClient { followRedirects = false }
        val cookie = client.get("/test-cont3-session").headers[HttpHeaders.SetCookie]
            ?.substringBefore(";") ?: error("セッションCookieが設定されませんでした")

        client.submitForm(url = "/flightlogs/ui", formParameters = parameters {
            append("flightDate", "2026-12-28")
            append("pilotNameText", "操縦者")
            append("takeoffTime", "10:00")
            append("landingTime", "11:00")
            append("continuousFlight", "1")
            append("powerOffMinutes", "10")
        }) {
            headers.append(HttpHeaders.Cookie, cookie)
        }
        val saved = FlightLogRepository().getAllByUserId(user.id).single()
        assertEquals("50分", saved.totalFlightTime)

        // 編集フォームの初期表示（保存済みの飛行時間）をそのまま送り、電源停止時間だけ変更する
        val updated = client.submitForm(url = "/flightlogs/ui/${saved.id}", formParameters = parameters {
            append("_method", "put")
            append("flightDate", "2026-12-28")
            append("pilotNameText", "操縦者")
            append("takeoffTime", "10:00")
            append("landingTime", "11:00")
            append("totalFlightTime", "50分")
            append("continuousFlight", "1")
            append("powerOffMinutes", "20")
        }) {
            headers.append(HttpHeaders.Cookie, cookie)
        }
        assertEquals(HttpStatusCode.Found, updated.status)
        val after = FlightLogRepository().getByIdAndUserId(saved.id, user.id)!!
        assertEquals(20, after.powerOffMinutes)
        assertEquals("40分", after.totalFlightTime)
    }

    @Test
    fun `power off minutes are not kept without continuous flight flag`() = testApplication {
        val stamp = System.nanoTime()
        val user = UserRepository().add(
            User(0, "cont2_$stamp", "hashed", "cont2_$stamp@example.com")
        )
        application {
            module()
            routing {
                get("/test-cont2-session") {
                    call.sessions.set(UserSession(user.id, user.username))
                    call.respondText("ok")
                }
            }
        }
        val client = createClient { followRedirects = false }
        val cookie = client.get("/test-cont2-session").headers[HttpHeaders.SetCookie]
            ?.substringBefore(";") ?: error("セッションCookieが設定されませんでした")

        val created = client.submitForm(url = "/flightlogs/ui", formParameters = parameters {
            append("flightDate", "2026-12-28")
            append("pilotNameText", "操縦者")
            append("takeoffTime", "10:00")
            append("landingTime", "11:00")
            append("powerOffMinutes", "10")
        }) {
            headers.append(HttpHeaders.Cookie, cookie)
        }
        assertEquals(HttpStatusCode.Found, created.status)

        val saved = FlightLogRepository().getAllByUserId(user.id).single()
        assertFalse(saved.continuousFlight)
        assertNull(saved.powerOffMinutes)
        assertEquals("1時間", saved.totalFlightTime)
    }
}
