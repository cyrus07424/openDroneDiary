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

class RequiredMarkIntegrationTest {
    init {
        DatabaseConfig.initDatabase()
    }

    @Test
    fun `create forms show required badges on required field labels`() = testApplication {
        val stamp = System.nanoTime()
        val user = UserRepository().add(
            User(0, "required_$stamp", "hashed", "required_$stamp@example.com")
        )
        application {
            module()
            routing {
                get("/test-required-session") {
                    call.sessions.set(UserSession(user.id, user.username))
                    call.respondText("ok")
                }
            }
        }
        val client = createClient { followRedirects = false }
        val cookie = client.get("/test-required-session").headers[HttpHeaders.SetCookie]
            ?.substringBefore(";") ?: error("セッションCookieが設定されませんでした")

        val pages = listOf(
            "/aircraft/ui",
            "/pilots/ui",
            "/dailyinspections/ui",
            "/flightlogs/ui",
            "/maintenanceinspections/ui"
        )
        for (path in pages) {
            val response = client.get(path) { headers.append(HttpHeaders.Cookie, cookie) }
            assertEquals(HttpStatusCode.OK, response.status, "$path は200で表示されること")
            val body = response.bodyAsText()
            assertTrue(body.contains("badge bg-danger"), "$path に必須バッジが表示されること")
            assertTrue(body.contains(">必須<"), "$path に「必須」の文言が表示されること")
        }
    }
}
