package integration

import com.example.module
import io.ktor.client.request.*
import io.ktor.http.*
import io.ktor.server.testing.*
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SecurityHeadersIntegrationTest {

    private fun assertSecurityHeaders(headers: Headers) {
        assertEquals("max-age=31536000; includeSubDomains", headers["Strict-Transport-Security"])
        assertEquals("nosniff", headers["X-Content-Type-Options"])
        assertEquals("DENY", headers["X-Frame-Options"])
        assertEquals("strict-origin-when-cross-origin", headers["Referrer-Policy"])
        val csp = headers["Content-Security-Policy-Report-Only"]
        assertTrue(csp != null && csp.contains("frame-ancestors 'none'") && csp.contains("https://cdn.jsdelivr.net"))
        assertNull(headers["Content-Security-Policy"])
    }

    @Test
    fun testTopPageHasSecurityHeaders() = testApplication {
        application { module() }
        val response = client.get("/")
        assertEquals(HttpStatusCode.OK, response.status)
        assertSecurityHeaders(response.headers)
    }

    @Test
    fun testErrorPageHasSecurityHeaders() = testApplication {
        application { module() }
        val response = client.get("/no-such-page-429")
        assertEquals(HttpStatusCode.NotFound, response.status)
        assertSecurityHeaders(response.headers)
    }
}
