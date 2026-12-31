package tw.animalkeys.ime.core

enum class Kind { TEXT, ZHUYIN, SPACE, SHIFT, DELETE, ENTER, GLOBE, WIDTH, TO_ABC, TO_SYM1, TO_SYM2, TO_PANEL, PREV, NEXT, BLANK }

/**
 * 一個按鍵。[text] 就是按下後會送出的文字（已經過大小寫與全半形轉換），
 * 所以鍵面顯示什麼，就輸出什麼。[more] 是長按的選項，第一個也會顯示在按鍵角落。
 */
data class Key(
    val kind: Kind,
    val text: String = "",
    val w: Float = 1f,
    val more: List<String> = emptyList(),
    val showHint: Boolean = false,
    /** 長按的第一個選項畫在主要文字的正上方（逗號／句號鍵）。 */
    val stacked: Boolean = false,
)

/** [cols] 是一整排的總寬度；不足的排會置中。 */
class Layout(val cols: Float, val rows: List<List<Key>>)

/** 目前的語言；倉頡會在第三階段加入。 */
enum class Lang { ZHUYIN, ENGLISH }
enum class Mode { ABC, SYM1, SYM2, PANEL, NUMBER, PHONE }
enum class Shift { OFF, ON, LOCK }
enum class Field { TEXT, URL, EMAIL }

data class KeyboardState(
    val mode: Mode = Mode.ABC,
    val lang: Lang = Lang.ENGLISH,
    val shift: Shift = Shift.OFF,
    val full: Boolean = false,
    val fullAlnum: Boolean = true,
    val field: Field = Field.TEXT,
    val tab: Int = 0,
    val page: Int = 0,
)

object Layouts {
    fun build(s: KeyboardState): Layout = when (s.mode) {
        Mode.ABC -> if (s.lang == Lang.ZHUYIN) zhuyin(s) else abc(s)
        Mode.SYM1 -> sym(s, listOf("1234567890", "@#$%&-+()/", "*\"':;!?"), Kind.TO_SYM2)
        Mode.SYM2 -> sym(s, listOf("~`|•√π÷×§…", "£¢€¥^°={}\\", "_<>[]©✓"), Kind.TO_SYM1)
        Mode.PANEL -> panel(s)
        Mode.NUMBER -> pad("-", ".", listOf(Key(Kind.TO_ABC), t("0"), t(","), Key(Kind.ENTER)))
        Mode.PHONE -> pad("+", "-", listOf(t("*", listOf(",", ";")), t("0", listOf("+")), t("#"), Key(Kind.ENTER)))
    }

    private fun t(text: String, more: List<String> = emptyList()) =
        Key(Kind.TEXT, text, more = more, showHint = more.size == 1)

    private fun KeyboardState.conv(x: String) = if (full) Width.full(x, wideAlnum) else x
    /** 中文模式的全形只換標點，數字與英文維持半形。 */
    private val KeyboardState.wideAlnum get() = fullAlnum && lang == Lang.ENGLISH

    private fun abc(s: KeyboardState): Layout {
        fun row(letters: String, hints: String) = letters.mapIndexed { i, c ->
            val ch = if (s.shift == Shift.OFF) c else c.uppercaseChar()
            t(s.conv(ch.toString()), listOf(s.conv(hints[i].toString())))
        }
        return Layout(10f, listOf(
            row("qwertyuiop", "1234567890"),
            row("asdfghjkl", "@#$%&-+()"),
            listOf(Key(Kind.SHIFT, w = 1.5f)) + row("zxcvbnm", "*\"':;!?") + Key(Kind.DELETE, w = 1.5f),
            bottom(s, Key(Kind.TO_SYM1, w = 1.5f), Key(Kind.GLOBE)),
        ))
    }

    /** 標準（大千）排列，按鍵位置、角落符號與底排寬度比照 Gboard，換過來不必重新適應。 */
    private fun zhuyin(s: KeyboardState): Layout {
        fun row(z: String, hints: List<String>) = z.mapIndexed { i, c ->
            val h = hints[i]
            // 英文字母可以再往旁邊滑，選大寫
            val more = if (h[0] in 'a'..'z') listOf(h, h.uppercase()) else listOf(s.conv(h))
            Key(Kind.ZHUYIN, c.toString(), more = more, showHint = true)
        }
        fun each(x: String) = x.map { it.toString() }
        return Layout(10f, listOf(
            row("ㄅㄉˇˋㄓˊ˙ㄚㄞㄢ", each("1234567890")),
            row("ㄆㄊㄍㄐㄔㄗㄧㄛㄟㄣ", each("qwertyuiop")),
            row("ㄇㄋㄎㄑㄕㄘㄨㄜㄠㄤ", each("asdfghjkl:")),
            row("ㄈㄌㄏㄒㄖㄙㄩㄝㄡㄥ", each("zxcvbnm") + listOf("…", "!", "?").map { if (it == "…" && s.full) "……" else it }),
            listOf(
                Key(Kind.TO_SYM1, w = 1.45f), punctuation(s), Key(Kind.GLOBE),
                Key(Kind.SPACE, " ", 3.05f), Key(Kind.ZHUYIN, "ㄦ"), Key(Kind.DELETE), Key(Kind.ENTER, w = 1.5f),
            ),
        ))
    }

    /** 逗號、句號合在一鍵：點一下是逗號，長按是句號與其他標點。 */
    private fun punctuation(s: KeyboardState) =
        (if (s.full) t("，", listOf("。", "、", "？", "！", "：", "；", "「」", "……")) else t(",", listOf(".", "?", "!", ":", ";", "'", "\"", "()")))
            .copy(stacked = true)

    private fun sym(s: KeyboardState, rows: List<String>, other: Kind): Layout {
        fun keys(r: String) = r.map { t(s.conv(it.toString())) }
        return Layout(10f, listOf(
            keys(rows[0]), keys(rows[1]),
            listOf(Key(other, w = 1.5f)) + keys(rows[2]) + Key(Kind.DELETE, w = 1.5f),
            bottom(s, Key(Kind.TO_ABC, w = 1.5f), Key(Kind.TO_PANEL)),
        ))
    }

    private fun bottom(s: KeyboardState, first: Key, second: Key): List<Key> {
        val comma = if (s.full) t("，", listOf("、", "；", "：", "！", "？", "「", "」", "……"))
        else t(",", listOf("!", "?", ";", ":", "'", "\"", "(", ")"))
        val period = if (s.full) t("。", listOf("「」", "『』", "（）", "《》", "【】", "——", "・", "～"))
        else t(".", listOf("…", "-", "_", "/", "@", "()", "[]", "\"\""))
        val left = when {
            s.full || s.mode != Mode.ABC -> comma
            s.field == Field.EMAIL -> t("@", comma.more).copy(showHint = false)
            s.field == Field.URL -> t("/", listOf(":", "?", "&", "=", "#", "-", "_", ",")).copy(showHint = false)
            else -> comma
        }
        val dot = if (!s.full && s.mode == Mode.ABC && s.field != Field.TEXT)
            t(".", listOf(".com", ".com.tw", ".tw", ".net", ".org")) else period
        // 全／半形鍵只放在符號頁；字母頁的底排和 Gboard 相同，改由上方工具列切換
        val width = s.mode != Mode.ABC
        return listOf(first, left, second, Key(Kind.SPACE, if (s.full) Width.full(" ", s.wideAlnum) else " ", if (width) 3f else 4f)) +
            (if (width) listOf(Key(Kind.WIDTH)) else emptyList()) + listOf(dot, Key(Kind.ENTER, w = 1.5f))
    }

    private fun pad(a: String, b: String, last: List<Key>) = Layout(4f, listOf(
        listOf(t("1"), t("2"), t("3"), Key(Kind.DELETE)),
        listOf(t("4"), t("5"), t("6"), t(a)),
        listOf(t("7"), t("8"), t("9"), t(b)),
        last,
    ))

    private fun panel(s: KeyboardState): Layout {
        val tab = Symbols.tabs[s.tab]
        val per = tab.cols * 3
        val keys = tab.items.drop(s.page * per).take(per).map { t(it) }
        val rows = (0 until 3).map { r ->
            val row = keys.drop(r * tab.cols).take(tab.cols)
            row + List(tab.cols - row.size) { Key(Kind.BLANK) }
        }
        val u = tab.cols / 10f
        return Layout(tab.cols.toFloat(), rows + listOf(listOf(
            Key(Kind.TO_ABC, w = 1.6f * u),
            Key(if (s.page > 0) Kind.PREV else Kind.BLANK, w = 1.4f * u),
            Key(Kind.SPACE, " ", 2.6f * u),
            Key(if (s.page < Symbols.pages(s.tab) - 1) Kind.NEXT else Kind.BLANK, w = 1.4f * u),
            Key(Kind.DELETE, w = 1.5f * u),
            Key(Kind.ENTER, w = 1.5f * u),
        )))
    }
}

object Symbols {
    class Tab(val name: String, val cols: Int, val items: List<String>)

    private fun w(s: String) = s.trim().split(Regex("\\s+"))

    val tabs = listOf(
        Tab("常用", 8, w("， 。 、 ？ ！ ： ； …… 「」 『』 （） 《》 —— ～ ・ ％ ＠ ＃ ＆ ＊ ★ ♥ ✓ →")),
        Tab("標點", 8, w("， 。 、 ； ： ？ ！ … …… — —— ～ ・ ‧ ． ﹏ ＿ ￣ ﹑ ﹐ ﹔ ﹖ ﹗ 々 〇 ※ § ＂ ＇ ｀ ／ ＼ ｜")),
        Tab("括號", 6, w("「」 『』 （） 《》 〈〉 【】 〔〕 ｛｝ ［］ 〖〗 “” ‘’ () [] {} <> \"\" '' 「 」 『 』 （ ） 《 》 〈 〉 【 】")),
        Tab("數學", 8, w("＋ － × ÷ ＝ ≠ ≒ ± < > ≤ ≥ √ ∞ π % ‰ ½ ⅓ ¼ ¾ ∠ ⊥ △ ∵ ∴ ∑ ∫ ∈ ∩ ∪ ⊂ ° ′ ″ ² ³ ⁿ α β γ θ λ μ σ φ ω Ω")),
        Tab("單位", 8, w("$ ￥ € £ ¢ ₩ ฿ % ℃ ℉ ° ㎜ ㎝ ㎞ ㎡ ㎎ ㎏ ㏄ ㏒ ㎥ 坪 斤 兩 錢 元 甲 吋 呎 № ℡ ™ © ®")),
        Tab("箭頭", 8, w("↑ ↓ ← → ↖ ↗ ↙ ↘ ↔ ↕ ⇒ ⇐ ⇔ ▲ ▼ ◀ ▶ △ ▽ ○ ● ◎ □ ■ ◇ ◆ ☆ ★ ♡ ♥ ♠ ♣ ♦ ♪ ♫ ☀ ☁ ☂ ☎ ✓ ✗ ① ② ③ ④ ⑤ ⑥ ⑦ ⑧ ⑨ ⑩")),
        Tab("顏文字", 3, w("^_^ >_< T_T XD (๑•̀ㅂ•́)و (｡•ㅅ•｡) (=^･ω･^=) (｡>﹏<｡) (╥﹏╥) (ಥ_ಥ) (≧▽≦) (｡･ω･｡) ヽ(✿ﾟ▽ﾟ)ノ (￣▽￣) (´･_･`) (°ロ°) (¬_¬) (ToT)/~~~ (*´∀`)~♥ (╯°□°)╯︵┻━┻ m(_ _)m orz (ง•̀_•́)ง (~￣▽￣)~".replace("m(_ _)m", "m(＿)m"))),
    )

    fun pages(tab: Int): Int = tabs[tab].let { (it.items.size + it.cols * 3 - 1) / (it.cols * 3) }

    /** 成對符號：一次輸入兩個，游標停在中間。 */
    private val pairs = setOf(
        "「」", "『』", "（）", "《》", "〈〉", "【】", "〔〕", "｛｝", "［］", "〖〗",
        "“”", "‘’", "()", "[]", "{}", "<>", "\"\"", "''",
    )

    fun isPair(s: String) = s in pairs
}
