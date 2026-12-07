package integration

import com.example.module
import com.opendronediary.database.DatabaseConfig
import com.opendronediary.model.User
import com.opendronediary.repository.UserRepository
import io.ktor.client.request.forms.submitForm
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.http.parameters
import io.ktor.server.testing.testApplication
import org.junit.Test
import org.mindrot.jbcrypt.BCrypt
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LoginErrorMessageIntegrationTest {
    init {
        DatabaseConfig.initDatabase()
    }

    @Test
    fun `failed login shows only the field level error message`() = testApplication {
        val stamp = System.nanoTime()
        val email = "login_error_$stamp@example.com"
        UserRepository().add(
            User(0, "login_error_$stamp", BCrypt.hashpw("CorrectPass123!", BCrypt.gensalt()), email)
        )
        application { module() }
        val client = createClient { followRedirects = false }
        val response = client.submitForm(url = "/login", formParameters = parameters {
            append("email", email)
            append("password", "WrongPass123!")
        })
        assertEquals(HttpStatusCode.Unauthorized, response.status)
        val body = response.bodyAsText()
        // 入力欄直下のメッセージのみが表示され、バナー側の文言は併記されない
        assertTrue(body.contains("メールアドレスとパスワードを確認してください。"))
        assertFalse(body.contains("メールアドレスまたはパスワードが間違っています。"))
    }
}
