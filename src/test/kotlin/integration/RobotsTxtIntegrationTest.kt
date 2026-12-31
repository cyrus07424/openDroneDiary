package integration

import com.example.module
import com.opendronediary.database.DatabaseConfig
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.server.testing.testApplication
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RobotsTxtIntegrationTest {
    init {
        DatabaseConfig.initDatabase()
    }

    @Test
    fun `robots txt allows only the top page`() = testApplication {
        application { module() }
        val client = createClient { followRedirects = false }
        val response = client.get("/robots.txt")
        assertEquals(HttpStatusCode.OK, response.status)
        assertTrue(
            response.headers["Content-Type"]?.contains("text/plain") == true,
            "robots.txt should be text/plain: ${response.headers["Content-Type"]}"
        )
        val body = response.bodyAsText()
        assertTrue(body.contains("User-agent: *"), "robots.txt should address all crawlers: $body")
        assertTrue(body.contains("Allow: /$"), "robots.txt should allow only the top page: $body")
        assertTrue(body.contains("Disallow: /"), "robots.txt should disallow the rest: $body")
    }

    @Test
    fun `top page is indexable but sign-in pages are noindex`() = testApplication {
        application { module() }
        val client = createClient { followRedirects = false }

        val top = client.get("/")
        assertEquals(HttpStatusCode.OK, top.status)
        val topBody = top.bodyAsText()
        assertTrue(topBody.contains("name=\"robots\" content=\"index, follow\""), "top page should be indexable")
        assertFalse(topBody.contains("noindex"), "top page should not be noindex")

        for (page in listOf("/login", "/register")) {
            val response = client.get(page)
            assertEquals(HttpStatusCode.OK, response.status, page)
            val body = response.bodyAsText()
            assertTrue(
                body.contains("name=\"robots\" content=\"noindex, nofollow\""),
                "$page should be noindex: ${body.take(1000)}"
            )
        }
    }
}
