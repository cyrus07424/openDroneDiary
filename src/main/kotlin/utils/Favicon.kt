package utils

import io.ktor.http.ContentType

/**
 * LP と同一の favicon（src/main/resources/favicon.ico）を配信するためのホルダー。
 */
object Favicon {
    val iconBytes: ByteArray by lazy {
        val stream = Favicon::class.java.classLoader.getResourceAsStream("favicon.ico")
            ?: error("favicon.ico resource is missing")
        stream.use { it.readBytes() }
    }

    val contentType: ContentType = ContentType.parse("image/x-icon")
}
