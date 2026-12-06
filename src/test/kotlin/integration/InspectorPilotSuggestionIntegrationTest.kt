package integration

import com.example.module
import com.opendronediary.database.DatabaseConfig
import com.opendronediary.model.DailyInspectionRecord
import com.opendronediary.model.MaintenanceInspectionRecord
import com.opendronediary.model.Pilot
import com.opendronediary.model.User
import com.opendronediary.model.UserSession
import com.opendronediary.repository.DailyInspectionRecordRepository
import com.opendronediary.repository.MaintenanceInspectionRecordRepository
import com.opendronediary.repository.PilotRepository
import com.opendronediary.repository.UserRepository
import com.opendronediary.service.PilotService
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

class InspectorPilotSuggestionIntegrationTest {
    init {
        DatabaseConfig.initDatabase()
    }

    @Test
    fun `inspection create forms suggest registered pilot names for inspector`() = testApplication {
        val stamp = System.nanoTime()
        val user = UserRepository().add(
            User(0, "inspector_suggest_$stamp", "hashed", "inspector_suggest_$stamp@example.com")
        )
        PilotService(PilotRepository()).add(
            Pilot(id = 0, name = "候補パイロット$stamp", userId = user.id)
        )
        application {
            module()
            routing {
                get("/test-inspector-session") {
                    call.sessions.set(UserSession(user.id, user.username))
                    call.respondText("ok")
                }
            }
        }
        val client = createClient { followRedirects = false }
        val cookie = client.get("/test-inspector-session").headers[HttpHeaders.SetCookie]
            ?.substringBefore(";") ?: error("セッションCookieが設定されませんでした")

        val cases = listOf(
            "/dailyinspections/ui" to "daily-inspector-pilots",
            "/maintenanceinspections/ui" to "maintenance-inspector-pilots"
        )
        for ((path, listId) in cases) {
            val response = client.get(path) { headers.append(HttpHeaders.Cookie, cookie) }
            assertEquals(HttpStatusCode.OK, response.status, "$path は200で表示されること")
            val body = response.bodyAsText()
            assertTrue(body.contains("""list="$listId""""), "$path の実施者欄が datalist を参照すること")
            assertTrue(body.contains("""<datalist id="$listId">"""), "$path に datalist が表示されること")
            assertTrue(
                body.contains("""<option value="候補パイロット$stamp">"""),
                "$path に登録済みパイロット名が datalist の候補として含まれること"
            )
            assertTrue(body.contains("""name="inspectorName""""), "$path の実施者欄が従来どおり inspectorName で送信されること")
        }

        // 編集画面でも候補提示があり、既存の実施者名（未登録の氏名を含む）が保持されること
        val daily = DailyInspectionRecordRepository().add(
            DailyInspectionRecord(
                id = 0,
                inspectionDate = "2026-12-06",
                location = "点検場所",
                inspectorName = "未登録の実施者$stamp",
                inspectionResult = "",
                userId = user.id
            )
        )
        val maintenance = MaintenanceInspectionRecordRepository().add(
            MaintenanceInspectionRecord(
                id = 0,
                inspectionDate = "2026-12-06",
                location = "点検場所",
                inspectorName = "候補パイロット$stamp",
                contentAndReason = "定期点検",
                userId = user.id
            )
        )
        val editCases = listOf(
            "/dailyinspections/ui/${daily.id}" to ("daily-inspector-pilots-edit" to "未登録の実施者$stamp"),
            "/maintenanceinspections/ui/${maintenance.id}" to ("maintenance-inspector-pilots-edit" to "候補パイロット$stamp")
        )
        for ((path, expected) in editCases) {
            val (listId, inspector) = expected
            val response = client.get(path) { headers.append(HttpHeaders.Cookie, cookie) }
            assertEquals(HttpStatusCode.OK, response.status, "$path は200で表示されること")
            val body = response.bodyAsText()
            assertTrue(body.contains("""list="$listId""""), "$path の実施者欄が datalist を参照すること")
            assertTrue(
                body.contains("""<option value="候補パイロット$stamp">"""),
                "$path に登録済みパイロット名が datalist の候補として含まれること"
            )
            assertTrue(body.contains("""value="$inspector""""), "$path で既存の実施者名が保持されること")
        }
    }
}
