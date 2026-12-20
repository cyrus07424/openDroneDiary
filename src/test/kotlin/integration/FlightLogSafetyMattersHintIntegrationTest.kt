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

class FlightLogSafetyMattersHintIntegrationTest {
    init {
        DatabaseConfig.initDatabase()
    }

    @Test
    fun `create form shows weather hint and safety matter templates`() = testApplication {
        val stamp = System.nanoTime()
        val user = UserRepository().add(
            User(0, "safety_hint_$stamp", "hashed", "safety_hint_$stamp@example.com")
        )
        application {
            module()
            routing {
                get("/test-safety-hint-session") {
                    call.sessions.set(UserSession(user.id, user.username))
                    call.respondText("ok")
                }
            }
        }
        val client = createClient { followRedirects = false }
        val cookie = client.get("/test-safety-hint-session").headers[HttpHeaders.SetCookie]
            ?.substringBefore(";") ?: error("セッションCookieが設定されませんでした")

        val create = client.get("/flightlogs/ui") {
            headers.append(HttpHeaders.Cookie, cookie)
        }
        assertEquals(HttpStatusCode.OK, create.status)
        val body = create.bodyAsText()
        assertTrue(body.contains("""id="safetyMatters""""), "安全影響事項の入力欄に id があること")
        assertTrue(body.contains("当日の気象状況"), "気象を含む記載例のヒントがあること")
        assertTrue(body.contains("data-safety-template=\"飛行中に降雨があり、飛行を中止した\""), "降雨の記載例ボタンがあること")
        assertTrue(body.contains("data-safety-template=\"強風のため飛行を中止した\""), "強風の記載例ボタンがあること")
        assertTrue(body.contains("data-safety-template=\"飛行中の急な気象変化により飛行を中断した\""), "気象変化の記載例ボタンがあること")
    }
}
