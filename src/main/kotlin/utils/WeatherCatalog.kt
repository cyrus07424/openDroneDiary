package utils

/** 飛行記録で選択できる天候の選択肢と、その正規化。 */
object WeatherCatalog {
    val all: List<String> = listOf("晴れ", "曇り", "雨", "雪", "霧", "その他")

    /** 選択肢にある値だけを保存対象にし、それ以外（未選択含む）は null にする。前後の空白は取り除く。 */
    fun normalize(value: String?): String? = value?.trim()?.takeIf { it in all }

    /** 風向の列長（50文字）に合わせて切り詰める。空白のみの値は null にする。 */
    fun normalizeWindDirection(value: String?): String? =
        value?.trim()?.ifEmpty { null }?.take(50)

    /** 風速の列長（20文字）に合わせて切り詰める。空白のみの値は null にする。 */
    fun normalizeWindSpeed(value: String?): String? =
        value?.trim()?.ifEmpty { null }?.take(20)

    /** 気温の列長（20文字）に合わせて切り詰める。空白のみの値は null にする。 */
    fun normalizeTemperature(value: String?): String? =
        value?.trim()?.ifEmpty { null }?.take(20)
}
