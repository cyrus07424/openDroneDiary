package integration

import com.example.module
import com.opendronediary.database.DatabaseConfig
import com.opendronediary.model.User
import com.opendronediary.model.UserSession
import com.opendronediary.repository.AircraftRepository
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
import org.jetbrains.exposed.sql.transactions.transaction
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DashboardMaintenanceReminderIntegrationTest {
    init {
        DatabaseConfig.initDatabase()
    }

    @Test
    fun `dashboard highlights overdue aircraft and links to maintenance form`() = testApplication {
        val stamp = System.nanoTime()
        val user = UserRepository().add(
            User(0, "reminder_$stamp", "hashed", "reminder_$stamp@example.com")
        )
        application {
            module()
            routing {
                get("/test-reminder-session") {
                    call.sessions.set(UserSession(user.id, user.username))
                    call.respondText("ok")
                }
            }
        }
        val client = createClient { followRedirects = false }
        val cookie = client.get("/test-reminder-session").headers[HttpHeaders.SetCookie]
            ?.substringBefore(";") ?: error("セッションCookieが設定されませんでした")

        // 点検間隔20時間に対して初期総飛行時間25時間の機体は点検時期超過になる
        val symbol = "JU$stamp"
        val created = client.submitForm(url = "/aircraft/ui", formParameters = parameters {
            append("registrationSymbol", symbol)
            append("initialHours", "25")
            append("initialMinutes", "0")
            append("maintenanceIntervalHours", "20")
        }) {
            headers.append(HttpHeaders.Cookie, cookie)
        }
        assertEquals(HttpStatusCode.Found, created.status)
        val aircraftId = transaction { AircraftRepository().getAllByUserId(user.id).single().id }

        val dashboard = client.get("/dashboard") {
            headers.append(HttpHeaders.Cookie, cookie)
        }
        assertEquals(HttpStatusCode.OK, dashboard.status)
        val body = dashboard.bodyAsText()
        assertTrue(body.contains("alert alert-danger"))
        assertTrue(body.contains("点検時期を過ぎている機体があります"))
        assertTrue(body.contains("$symbol（点検時期を過ぎています）"))
        assertTrue(body.contains("点検整備を記録する"))
        // 表の行ボタンはアラートとは別に、機体ID付きリンクとして存在すること
        assertTrue(body.contains("/maintenanceinspections/ui?aircraftId=$aircraftId"))

        // 行ボタンからの遷移先では、その機体が作成フォームで初期選択される
        val maintenance = client.get("/maintenanceinspections/ui?aircraftId=$aircraftId") {
            headers.append(HttpHeaders.Cookie, cookie)
        }
        assertEquals(HttpStatusCode.OK, maintenance.status)
        val maintenanceBody = maintenance.bodyAsText()
        val optionTag = Regex("""<option[^>]*value="$aircraftId"[^>]*>""").find(maintenanceBody)?.value
        assertTrue(optionTag?.contains("selected") == true, "機体が初期選択されていません: $optionTag")
    }

    @Test
    fun `dashboard shows no reminder when no aircraft needs maintenance`() = testApplication {
        val stamp = System.nanoTime()
        val user = UserRepository().add(
            User(0, "reminderok_$stamp", "hashed", "reminderok_$stamp@example.com")
        )
        application {
            module()
            routing {
                get("/test-reminder-ok-session") {
                    call.sessions.set(UserSession(user.id, user.username))
                    call.respondText("ok")
                }
            }
        }
        val client = createClient { followRedirects = false }
        val cookie = client.get("/test-reminder-ok-session").headers[HttpHeaders.SetCookie]
            ?.substringBefore(";") ?: error("セッションCookieが設定されませんでした")

        // 点検間隔20時間に対して初期総飛行時間1時間の機体は点検時期に近くない
        val created = client.submitForm(url = "/aircraft/ui", formParameters = parameters {
            append("registrationSymbol", "JUOK$stamp")
            append("initialHours", "1")
            append("initialMinutes", "0")
            append("maintenanceIntervalHours", "20")
        }) {
            headers.append(HttpHeaders.Cookie, cookie)
        }
        assertEquals(HttpStatusCode.Found, created.status)

        val dashboard = client.get("/dashboard") {
            headers.append(HttpHeaders.Cookie, cookie)
        }
        assertEquals(HttpStatusCode.OK, dashboard.status)
        val body = dashboard.bodyAsText()
        assertFalse(body.contains("点検時期を過ぎている機体があります"))
        assertFalse(body.contains("まもなく点検時期の機体があります"))
        assertFalse(body.contains("/maintenanceinspections/ui?aircraftId="))
    }
}
