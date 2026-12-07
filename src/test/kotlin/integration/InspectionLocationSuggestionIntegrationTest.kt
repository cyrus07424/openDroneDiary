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
import routing.locationSuggestions
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class InspectionLocationSuggestionIntegrationTest {
    init {
        DatabaseConfig.initDatabase()
    }

    @Test
    fun `location suggestions are trimmed deduplicated and sorted`() {
        assertEquals(
            listOf("A飛行場", "B格納庫"),
            locationSuggestions(listOf(" B格納庫 ", "A飛行場", "B格納庫", "", "  "))
        )
        assertEquals(emptyList(), locationSuggestions(emptyList()))
    }

    @Test
    fun `inspection forms suggest past locations`() = testApplication {
        val stamp = System.nanoTime()
        val user = UserRepository().add(
            User(0, "location_suggest_$stamp", "hashed", "location_suggest_$stamp@example.com")
        )
        val daily = DailyInspectionRecordRepository().add(
            DailyInspectionRecord(
                id = 0,
                inspectionDate = "2026-12-07",
                location = "候補飛行場$stamp",
                inspectorName = "実施者",
                inspectionResult = "",
                userId = user.id
            )
        )
        val maintenance = MaintenanceInspectionRecordRepository().add(
            MaintenanceInspectionRecord(
                id = 0,
                inspectionDate = "2026-12-07",
                location = "候補格納庫$stamp",
                inspectorName = "実施者",
                contentAndReason = "定期点検",
                userId = user.id
            )
        )
        application {
            module()
            routing {
                get("/test-location-session") {
                    call.sessions.set(UserSession(user.id, user.username))
                    call.respondText("ok")
                }
            }
        }
        val client = createClient { followRedirects = false }
        val cookie = client.get("/test-location-session").headers[HttpHeaders.SetCookie]
            ?.substringBefore(";") ?: error("セッションCookieが設定されませんでした")

        val createCases = listOf(
            "/dailyinspections/ui" to ("daily-location-history" to "候補飛行場$stamp"),
            "/maintenanceinspections/ui" to ("maintenance-location-history" to "候補格納庫$stamp")
        )
        for ((path, expected) in createCases) {
            val (listId, location) = expected
            val response = client.get(path) { headers.append(HttpHeaders.Cookie, cookie) }
            assertEquals(HttpStatusCode.OK, response.status, "$path は200で表示されること")
            val body = response.bodyAsText()
            assertTrue(body.contains("""list="$listId""""), "$path の場所欄が datalist を参照すること")
            assertTrue(body.contains("""<datalist id="$listId">"""), "$path に datalist が表示されること")
            assertTrue(
                body.contains("""<option value="$location">"""),
                "$path に過去の場所が datalist の候補として含まれること"
            )
            assertTrue(body.contains("""name="location""""), "$path の場所欄が従来どおり location で送信されること")
        }

        // 編集画面でも候補提示があり、既存の場所が保持されること
        val editCases = listOf(
            "/dailyinspections/ui/${daily.id}" to ("daily-location-history-edit" to "候補飛行場$stamp"),
            "/maintenanceinspections/ui/${maintenance.id}" to ("maintenance-location-history-edit" to "候補格納庫$stamp")
        )
        for ((path, expected) in editCases) {
            val (listId, location) = expected
            val response = client.get(path) { headers.append(HttpHeaders.Cookie, cookie) }
            assertEquals(HttpStatusCode.OK, response.status, "$path は200で表示されること")
            val body = response.bodyAsText()
            assertTrue(body.contains("""list="$listId""""), "$path の場所欄が datalist を参照すること")
            assertTrue(
                body.contains("""<option value="$location">"""),
                "$path に過去の場所が datalist の候補として含まれること"
            )
            // datalist の option ではなく、name="location" の input 要素自体に既存値が入っていることを確認する
            val locationInput = Regex("""<input[^>]*name="location"[^>]*>""").find(body)?.value
            assertTrue(
                locationInput != null && locationInput.contains("""value="$location""""),
                "$path で既存の場所が場所欄に保持されること"
            )
        }
    }
}
