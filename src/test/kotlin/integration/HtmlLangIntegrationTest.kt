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

class HtmlLangIntegrationTest {
    init {
        DatabaseConfig.initDatabase()
    }

    @Test
    fun `public pages declare Japanese language`() = testApplication {
        application { module() }
        val client = createClient { followRedirects = false }
        for (page in listOf("/", "/login", "/register")) {
            val response = client.get(page)
            assertEquals(HttpStatusCode.OK, response.status, page)
            val body = response.bodyAsText()
            assertTrue(body.contains("<html lang=\"ja\">"), "$page should declare lang=ja: ${body.take(200)}")
        }
    }

    @Test
    fun `error page declares Japanese language`() = testApplication {
        application { module() }
        val client = createClient { followRedirects = false }
        val response = client.get("/no-such-page-for-lang-test")
        assertEquals(HttpStatusCode.NotFound, response.status)
        val body = response.bodyAsText()
        assertTrue(body.contains("<html lang=\"ja\">"), "error page should declare lang=ja: ${body.take(200)}")
    }
}
