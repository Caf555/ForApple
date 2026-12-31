package tw.animalkeys.ime.core

/** 全形、半形轉換。純文字邏輯，不依賴 Android。 */
object Width {
    /** 全形狀態下，標點換成臺灣慣用的寫法，而不只是「變寬」。 */
    private val punct = mapOf(
        ',' to "，", '.' to "。", '?' to "？", '!' to "！", ':' to "：", ';' to "；",
        '(' to "（", ')' to "）", '[' to "【", ']' to "】", '{' to "『", '}' to "』",
        '<' to "《", '>' to "》", '"' to "「", '\'' to "」", '\\' to "、",
        '^' to "……", '_' to "——", '~' to "～", '-' to "－", '¥' to "￥", '¢' to "￠", '£' to "￡",
    )

    fun full(s: String, alnum: Boolean): String = buildString {
        for (c in s) append(
            punct[c] ?: when {
                c == ' ' -> if (alnum) "　" else " "
                c.isAsciiAlnum() -> if (alnum) wide(c) else c.toString()
                c in '!'..'~' -> wide(c)
                else -> c.toString()
            }
        )
    }

    private fun wide(c: Char) = (c.code + 0xFEE0).toChar().toString()
    private fun Char.isAsciiAlnum() = this in '0'..'9' || this in 'a'..'z' || this in 'A'..'Z'
}
