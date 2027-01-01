package integration

import com.example.module
import com.opendronediary.database.DatabaseConfig
import com.opendronediary.model.User
import com.opendronediary.model.UserSession
import com.opendronediary.repository.UserRepository
import io.ktor.client.request.forms.formData
import io.ktor.client.request.forms.submitFormWithBinaryData
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.routing
import io.ktor.server.sessions.sessions
import io.ktor.server.sessions.set
import io.ktor.server.testing.testApplication
import org.junit.Test
import utils.AircraftCsvExporter
import utils.AllDataExporter
import utils.DailyInspectionCsvExporter
import utils.FlightLogCsvExporter
import utils.MaintenanceInspectionCsvExporter
import utils.PilotCsvExporter
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AllDataImportIntegrationTest {
    init {
        DatabaseConfig.initDatabase()
    }

    private fun csv(headers: List<String>, vararg rows: List<String>): String =
        "\uFEFF" + (listOf(headers) + rows).joinToString("\n", postfix = "\n") { row ->
            row.joinToString(",") { FlightLogCsvExporter.csvCell(it) }
        }

    private fun blankRow(headers: List<String>, vararg values: Pair<String, String>): List<String> {
        val map = values.toMap()
        return headers.map { map[it] ?: "" }
    }

    private fun buildZip(): ByteArray {
        val fh = FlightLogCsvExporter.headers
        val dh = DailyInspectionCsvExporter.headers
        val mh = MaintenanceInspectionCsvExporter.headers
        return AllDataExporter.zip(
            linkedMapOf(
                "aircraft.csv" to csv(
                    AircraftCsvExporter.headers,
                    blankRow(AircraftCsvExporter.headers, "登録記号" to "JA-IMP1", "製造者" to "DJI")
                ),
                "pilots.csv" to csv(PilotCsvExporter.headers, listOf("取込 太郎", "C-9", "2025-01-01 00:00")),
                "flight-records.csv" to csv(
                    fh,
                    blankRow(fh, "登録記号" to "JA-IMP1", "飛行年月日" to "2025-02-01", "飛行させた者の氏名" to "取込 太郎", "離陸時刻" to "10:00", "着陸時刻" to "10:20"),
                    blankRow(fh, "登録記号" to "NOPE", "飛行年月日" to "2025-02-02", "飛行させた者の氏名" to "取込 太郎"),
                    blankRow(fh, "登録記号" to "合計（2件）")
                ),
                "daily-inspections.csv" to csv(
                    dh,
                    blankRow(dh, "点検年月日" to "2025-02-01", "場所" to "校庭", "実施者" to "取込 太郎", "登録記号" to "ja-imp1", "機体全般" to "異常なし")
                ),
                "maintenance-inspections.csv" to csv(
                    mh,
                    blankRow(mh, "点検年月日" to "2025-02-03", "場所" to "校庭", "実施者" to "取込 太郎", "登録記号" to "JA-IMP1", "点検・修理・改造・整備の内容" to "清掃", "実施の理由" to "定期")
                )
            )
        )
    }

    @Test
    fun `import requires login imports data and skips duplicates on second post`() = testApplication {
        val stamp = System.nanoTime()
        val user = UserRepository().add(User(0, "allimport_$stamp", "hashed", "allimport_$stamp@example.com"))
        application {
            module()
            routing {
                get("/test-all-import-session") {
                    call.sessions.set(UserSession(user.id, user.username))
                    call.respondText("ok")
                }
            }
        }
        val client = createClient { followRedirects = false }
        val zip = buildZip()
        suspend fun post(cookie: String?, bytes: ByteArray, name: String = "export.zip") =
            client.submitFormWithBinaryData(
                "/import/all.zip",
                formData {
                    append("file", bytes, Headers.build {
                        append(HttpHeaders.ContentType, "application/zip")
                        append(HttpHeaders.ContentDisposition, "filename=\"$name\"")
                    })
                }
            ) { cookie?.let { headers.append(HttpHeaders.Cookie, it) } }

        assertEquals(HttpStatusCode.Unauthorized, post(null, zip).status, "未ログイン時は401になること")

        val cookie = client.get("/test-all-import-session").headers[HttpHeaders.SetCookie]
            ?.substringBefore(";") ?: error("セッションCookieが設定されませんでした")

        val dashboard = client.get("/dashboard") { headers.append(HttpHeaders.Cookie, cookie) }.bodyAsText()
        assertTrue(dashboard.contains("/import/all.zip") && dashboard.contains("multipart/form-data"))

        val first = post(cookie, zip)
        assertEquals(HttpStatusCode.OK, first.status)
        val firstBody = first.bodyAsText()
        assertTrue(firstBody.contains("インポート結果"))
        assertTrue(firstBody.contains("<td>機体</td><td>1件</td><td>0件</td>"), firstBody)
        assertTrue(firstBody.contains("<td>飛行記録</td><td>1件</td><td>0件</td>"), firstBody)
        assertTrue(firstBody.contains("<td>日常点検</td><td>1件</td><td>0件</td>"), firstBody)
        assertTrue(firstBody.contains("<td>点検整備</td><td>1件</td><td>0件</td>"), firstBody)
        assertTrue(firstBody.contains("NOPE"), "未登録の登録記号はエラーとして報告されること")

        val second = post(cookie, zip).bodyAsText()
        assertTrue(second.contains("<td>機体</td><td>0件</td><td>1件</td>"), second)
        assertTrue(second.contains("<td>パイロット</td><td>0件</td><td>1件</td>"), second)
        assertTrue(second.contains("<td>飛行記録</td><td>0件</td><td>1件</td>"), second)
        assertTrue(second.contains("<td>点検整備</td><td>0件</td><td>1件</td>"), second)

        val bad = post(cookie, "not a zip".toByteArray())
        assertEquals(HttpStatusCode.BadRequest, bad.status)
        assertTrue(bad.bodyAsText().isNotBlank())
    }
}
