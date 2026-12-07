package integration

import com.example.module
import com.opendronediary.database.DatabaseConfig
import com.opendronediary.model.User
import com.opendronediary.model.UserSession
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

class FlightLogAircraftWarningIntegrationTest {
    init {
        DatabaseConfig.initDatabase()
    }

    @Test
    fun `flight log without aircraft shows an unassigned warning`() = testApplication {
        val stamp = System.nanoTime()
        val user = UserRepository().add(
            User(0, "acwarn_$stamp", "hashed", "acwarn_$stamp@example.com")
        )
        application {
            module()
            routing {
                get("/test-acwarn-session") {
                    call.sessions.set(UserSession(user.id, user.username))
                    call.respondText("ok")
                }
            }
        }
        val client = createClient { followRedirects = false }
        val cookie = client.get("/test-acwarn-session").headers[HttpHeaders.SetCookie]
            ?.substringBefore(";") ?: error("セッションCookieが設定されませんでした")

        // 機体を選択せずに飛行記録を作成する
        val created = client.submitForm(url = "/flightlogs/ui", formParameters = parameters {
            append("flightDate", "2026-12-07")
            append("pilotNameText", "操縦者")
            append("takeoffTime", "10:00")
            append("landingTime", "10:20")
        }) {
            headers.append(HttpHeaders.Cookie, cookie)
        }
        assertEquals(HttpStatusCode.Found, created.status)

        val list = client.get("/flightlogs/ui") {
            headers.append(HttpHeaders.Cookie, cookie)
        }
        assertEquals(HttpStatusCode.OK, list.status)
        val body = list.bodyAsText()
        // 一覧で機体未設定バッジが表示され、作成フォームにも未設定時の注意書きがある
        assertTrue(body.contains("機体未設定"))
        assertTrue(body.contains("様式1の機体別記載・総飛行時間の集計・機体別出力の対象外になります"))
    }
}
