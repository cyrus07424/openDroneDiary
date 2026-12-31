package utils

/**
 * robots.txt for the application host.
 *
 * Only the public top page ("/") is meant to be indexed. Sign-in pages and
 * every signed-in application page are disallowed here, and those pages also
 * carry a "noindex, nofollow" robots meta tag as a second layer.
 */
object RobotsTxt {
    val content: String = """
        User-agent: *
        Allow: /${'$'}
        Disallow: /
    """.trimIndent() + "\n"
}
