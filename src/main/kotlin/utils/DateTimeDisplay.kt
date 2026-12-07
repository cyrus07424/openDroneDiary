package utils

import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * システム生成タイムスタンプの表示変換。
 * 作成日時などはサーバー側で UTC の LocalDateTime として保存されるため、
 * 画面・CSV への表示時に日本時間（UTC+9）へ変換する。
 */
object DateTimeDisplay {
    private val formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")

    /** UTC として保存された日時を日本時間の "yyyy-MM-dd HH:mm:ss" で返す。null の場合は fallback を返す。 */
    fun formatUtcToJst(value: LocalDateTime?, fallback: String = ""): String =
        value?.plusHours(9)?.format(formatter) ?: fallback
}
