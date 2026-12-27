package integration

import com.example.module
import com.opendronediary.database.DatabaseConfig
import com.opendronediary.model.User
import com.opendronediary.model.UserSession
import com.opendronediary.repository.UserRepository
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsBytes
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
import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AllDataExportIntegrationTest {
    init {
        DatabaseConfig.initDatabase()
    }

    @Test
    fun `all data export requires login and returns a zip with all csv files`() = testApplication {
        val stamp = System.nanoTime()
        val user = UserRepository().add(
            User(0, "allexport_$stamp", "hashed", "allexport_$stamp@example.com")
        )
        application {
            module()
            routing {
                get("/test-all-export-session") {
                    call.sessions.set(UserSession(user.id, user.username))
                    call.respondText("ok")
                }
            }
        }
        val client = createClient { followRedirects = false }

        val unauthenticated = client.get("/export/all.zip")
        assertEquals(HttpStatusCode.Unauthorized, unauthenticated.status, "未ログイン時は401になること")

        val cookie = client.get("/test-all-export-session").headers[HttpHeaders.SetCookie]
            ?.substringBefore(";") ?: error("セッションCookieが設定されませんでした")

        val dashboard = client.get("/dashboard") { headers.append(HttpHeaders.Cookie, cookie) }
        assertEquals(HttpStatusCode.OK, dashboard.status, "ダッシュボードは200で表示されること")
        assertTrue(dashboard.bodyAsText().contains("/export/all.zip"), "ダッシュボードに全データZIPへのリンクがあること")

        val response = client.get("/export/all.zip") { headers.append(HttpHeaders.Cookie, cookie) }
        assertEquals(HttpStatusCode.OK, response.status, "一括エクスポートは200で返ること")
        val names = mutableListOf<String>()
        ZipInputStream(ByteArrayInputStream(response.bodyAsBytes()), Charsets.UTF_8).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                names += entry.name
                zip.closeEntry()
            }
        }
        assertEquals(
            listOf("aircraft.csv", "pilots.csv", "flight-records.csv", "daily-inspections.csv", "maintenance-inspections.csv"),
            names,
            "ZIPに全5種のCSVが含まれること"
        )
    }
}
