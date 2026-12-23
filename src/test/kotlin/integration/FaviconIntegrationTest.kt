package integration

import com.example.module
import com.opendronediary.database.DatabaseConfig
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.server.testing.testApplication
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FaviconIntegrationTest {
    init {
        DatabaseConfig.initDatabase()
    }

    @Test
    fun `favicon ico is served with icon content`() = testApplication {
        application { module() }
        val client = createClient { followRedirects = false }
        val response = client.get("/favicon.ico")
        assertEquals(HttpStatusCode.OK, response.status)
        assertTrue(
            response.headers["Content-Type"]?.contains("icon") == true,
            "favicon should be served as an icon: ${response.headers["Content-Type"]}"
        )
        val bytes = response.body<ByteArray>()
        assertTrue(bytes.size > 4, "favicon should not be empty")
        // ICO header: reserved (0), type (1 = icon), image count (>= 1)
        assertEquals(0, bytes[0].toInt())
        assertEquals(0, bytes[1].toInt())
        assertEquals(1, bytes[2].toInt())
        assertEquals(0, bytes[3].toInt())
        assertTrue(bytes[4].toInt() >= 1, "favicon should contain at least one image")
    }

    @Test
    fun `public pages link to the favicon`() = testApplication {
        application { module() }
        val client = createClient { followRedirects = false }
        for (page in listOf("/", "/login", "/register")) {
            val response = client.get(page)
            assertEquals(HttpStatusCode.OK, response.status, page)
            val body = response.bodyAsText()
            assertTrue(body.contains("rel=\"icon\""), "$page should link the favicon: ${body.take(500)}")
            assertTrue(body.contains("href=\"/favicon.ico\""), "$page should link /favicon.ico")
        }
    }

    @Test
    fun `error page links to the favicon`() = testApplication {
        application { module() }
        val client = createClient { followRedirects = false }
        val response = client.get("/no-such-page-for-favicon-test")
        assertEquals(HttpStatusCode.NotFound, response.status)
        val body = response.bodyAsText()
        assertTrue(body.contains("rel=\"icon\""), "error page should link the favicon")
        assertTrue(body.contains("href=\"/favicon.ico\""), "error page should link /favicon.ico")
    }
}
