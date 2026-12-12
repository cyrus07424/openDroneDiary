package integration

import com.example.module
import com.opendronediary.database.DatabaseConfig
import com.opendronediary.model.DailyInspectionRecord
import com.opendronediary.model.MaintenanceInspectionRecord
import com.opendronediary.model.User
import com.opendronediary.model.UserSession
import com.opendronediary.repository.DailyInspectionRecordRepository
import com.opendronediary.repository.MaintenanceInspectionRecordRepository
import com.opendronediary.repository.UserRepository
import io.ktor.client.request.get
import io.ktor.client.request.post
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
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class InspectionCopyIntegrationTest {
    init {
        DatabaseConfig.initDatabase()
    }

    private fun testUser(stamp: Long, prefix: String): User = UserRepository().add(
        User(0, "${prefix}_$stamp", "hashed", "${prefix}_$stamp@example.com")
    )

    @Test
    fun `daily inspection copy duplicates content with today as the inspection date`() = testApplication {
        val stamp = System.nanoTime()
        val user = testUser(stamp, "dailycopy")
        application {
            module()
            routing {
                get("/test-daily-copy-session") {
                    call.sessions.set(UserSession(user.id, user.username))
                    call.respondText("ok")
                }
            }
        }
        val client = createClient { followRedirects = false }
        val cookie = client.get("/test-daily-copy-session").headers[HttpHeaders.SetCookie]
            ?.substringBefore(";") ?: error("セッションCookieが設定されませんでした")

        val source = DailyInspectionRecordRepository().add(
            DailyInspectionRecord(
                id = 0,
                inspectionDate = "2026-11-20",
                location = "複製元場所",
                inspectorName = "点検者",
                inspectionResult = "特記事項あり",
                userId = user.id,
                airframeResult = "normal",
                batteryResult = "abnormal"
            )
        )

        val list = client.get("/dailyinspections/ui") { headers.append(HttpHeaders.Cookie, cookie) }
        assertTrue(
            Regex("<form[^>]*action=\"/dailyinspections/ui/${source.id}/copy\"[^>]*method=\"post\"")
                .containsMatchIn(list.bodyAsText())
        )

        val copied = client.post("/dailyinspections/ui/${source.id}/copy") {
            headers.append(HttpHeaders.Cookie, cookie)
        }
        assertEquals(HttpStatusCode.Found, copied.status)

        val records = DailyInspectionRecordRepository().getAllByUserId(user.id)
        assertEquals(2, records.size)
        val copy = records.single { it.id != source.id }
        assertEquals(LocalDate.now().toString(), copy.inspectionDate)
        assertEquals("複製元場所", copy.location)
        assertEquals("点検者", copy.inspectorName)
        assertEquals("特記事項あり", copy.inspectionResult)
        assertEquals("normal", copy.airframeResult)
        assertEquals("abnormal", copy.batteryResult)
        assertTrue(
            copied.headers[HttpHeaders.Location]?.endsWith("/dailyinspections/ui/${copy.id}") == true
        )
    }

    @Test
    fun `maintenance inspection copy does not carry over total flight time`() = testApplication {
        val stamp = System.nanoTime()
        val user = testUser(stamp, "maintcopy")
        application {
            module()
            routing {
                get("/test-maint-copy-session") {
                    call.sessions.set(UserSession(user.id, user.username))
                    call.respondText("ok")
                }
            }
        }
        val client = createClient { followRedirects = false }
        val cookie = client.get("/test-maint-copy-session").headers[HttpHeaders.SetCookie]
            ?.substringBefore(";") ?: error("セッションCookieが設定されませんでした")

        val source = MaintenanceInspectionRecordRepository().add(
            MaintenanceInspectionRecord(
                id = 0,
                inspectionDate = "2026-11-20",
                location = "整備場所",
                inspectorName = "整備者",
                contentAndReason = "内容と理由",
                userId = user.id,
                totalFlightTime = "12:30",
                content = "内容",
                reason = "理由",
                replacedParts = "プロペラ",
                notes = "特記事項"
            )
        )

        val list = client.get("/maintenanceinspections/ui") { headers.append(HttpHeaders.Cookie, cookie) }
        assertTrue(
            Regex("<form[^>]*action=\"/maintenanceinspections/ui/${source.id}/copy\"[^>]*method=\"post\"")
                .containsMatchIn(list.bodyAsText())
        )

        val copied = client.post("/maintenanceinspections/ui/${source.id}/copy") {
            headers.append(HttpHeaders.Cookie, cookie)
        }
        assertEquals(HttpStatusCode.Found, copied.status)

        val records = MaintenanceInspectionRecordRepository().getAllByUserId(user.id)
        assertEquals(2, records.size)
        val copy = records.single { it.id != source.id }
        assertNotEquals(source.id, copy.id)
        assertEquals(LocalDate.now().toString(), copy.inspectionDate)
        assertEquals("整備場所", copy.location)
        assertEquals("整備者", copy.inspectorName)
        assertEquals("内容", copy.content)
        assertEquals("理由", copy.reason)
        assertEquals("プロペラ", copy.replacedParts)
        assertEquals("特記事項", copy.notes)
        assertNull(copy.totalFlightTime)
    }

    @Test
    fun `copying another users record returns not found`() = testApplication {
        val stamp = System.nanoTime()
        val owner = testUser(stamp, "copyowner")
        val other = testUser(stamp, "copyother")
        application {
            module()
            routing {
                get("/test-copy-other-session") {
                    call.sessions.set(UserSession(other.id, other.username))
                    call.respondText("ok")
                }
            }
        }
        val client = createClient { followRedirects = false }
        val cookie = client.get("/test-copy-other-session").headers[HttpHeaders.SetCookie]
            ?.substringBefore(";") ?: error("セッションCookieが設定されませんでした")

        val source = DailyInspectionRecordRepository().add(
            DailyInspectionRecord(
                id = 0,
                inspectionDate = "2026-11-20",
                location = "場所",
                inspectorName = "点検者",
                inspectionResult = "結果",
                userId = owner.id
            )
        )

        val response = client.post("/dailyinspections/ui/${source.id}/copy") {
            headers.append(HttpHeaders.Cookie, cookie)
        }
        assertEquals(HttpStatusCode.NotFound, response.status)
        assertEquals(1, DailyInspectionRecordRepository().getAllByUserId(owner.id).size)
        assertEquals(0, DailyInspectionRecordRepository().getAllByUserId(other.id).size)
    }
}
