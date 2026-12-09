package utils

/**
 * 小型無人機等飛行禁止法の飛行前確認項目。
 * 航空法の項目（様式1）とは別に、飛行のたびに確認するための選択項目。
 * あくまで飛行前の確認を促すもので、法令への適合を判定するものではない。
 */
object ProhibitedAreaActCatalog {
    data class Item(val code: String, val label: String)

    val all: List<Item> = listOf(
        Item(
            "yellowZone",
            "飛行場所が、対象施設周辺のイエローゾーン（おおむね1,000m以内）に当たらないことを確認した"
        ),
        Item(
            "notify48h",
            "例外として飛行させる場合は、飛行開始48時間前までに通報が必要であることを確認した"
        ),
        Item(
            "under100g",
            "小型無人機等飛行禁止法は、100g未満の機体も対象であることを確認した"
        )
    )

    private val byCode = all.associateBy { it.code }

    fun parse(stored: String?): Set<String> {
        if (stored.isNullOrBlank()) return emptySet()
        return stored.split(',')
            .map { it.trim() }
            .filter { it in byCode }
            .toSet()
    }

    fun store(codes: Collection<String>?): String? {
        if (codes.isNullOrEmpty()) return null
        val known = codes.map { it.trim() }.filter { it in byCode }.distinct()
        if (known.isEmpty()) return null
        // 保存順はカタログの並びにそろえる
        return all.map { it.code }.filter { it in known }.joinToString(",")
    }

    fun format(stored: String?): String {
        val codes = parse(stored)
        if (codes.isEmpty()) return ""
        return all.filter { it.code in codes }.joinToString("、") { it.label }
    }
}
