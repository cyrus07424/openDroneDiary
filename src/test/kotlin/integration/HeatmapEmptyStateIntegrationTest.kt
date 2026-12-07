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
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class HeatmapEmptyStateIntegrationTest {
    init {
        DatabaseConfig.initDatabase()
    }

    @Test
    fun `heatmap without coordinate data shows the empty state message only once`() = testApplication {
        val stamp = System.nanoTime()
        val user = UserRepository().add(
            User(0, "heatmap_$stamp", "hashed", "heatmap_$stamp@example.com")
        )
        application {
            module()
            routing {
                get("/test-heatmap-session") {
                    call.sessions.set(UserSession(user.id, user.username))
                    call.respondText("ok")
                }
            }
        }
        val client = createClient { followRedirects = false }
        val cookie = client.get("/test-heatmap-session").headers[HttpHeaders.SetCookie]
            ?.substringBefore(";") ?: error("セッションCookieが設定されませんでした")

        val response = client.get("/flightlogs/ui/heatmap") {
            headers.append(HttpHeaders.Cookie, cookie)
        }
        assertEquals(HttpStatusCode.OK, response.status)
        val body = response.bodyAsText()
        // 空状態の案内はサーバー側のアラートのみで、地図ポップアップでは重ねて表示しない
        assertTrue(body.contains("座標データが登録された飛行記録がありません。地図上で座標入力を行った飛行記録を作成すると、ここにヒートマップが表示されます。"))
        assertFalse(body.contains("openPopup"))
    }
}
