package integration

import com.example.module
import com.opendronediary.database.DatabaseConfig
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.server.testing.testApplication
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ErrorPageNavIntegrationTest {
    init {
        DatabaseConfig.initDatabase()
    }

    @Test
    fun `not found page links to the main features`() = testApplication {
        application { module() }
        val client = createClient { followRedirects = false }
        val response = client.get("/no-such-page-for-nav-test")
        assertEquals(HttpStatusCode.NotFound, response.status)
        val body = response.bodyAsText()
        assertTrue(body.contains("トップページに戻る"))
        assertTrue(body.contains("href=\"/dashboard\""))
        assertTrue(body.contains("href=\"/flightlogs/ui\""))
        assertTrue(body.contains("href=\"/dailyinspections/ui\""))
        assertTrue(body.contains("href=\"/maintenanceinspections/ui\""))
        assertTrue(body.contains("href=\"/aircraft/ui\""))
        assertTrue(body.contains("href=\"/pilots/ui\""))
    }
}
