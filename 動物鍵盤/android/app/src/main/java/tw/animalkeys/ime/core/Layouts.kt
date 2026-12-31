package tw.animalkeys.ime.core

import tw.animalkeys.ime.cangjie.Radicals

enum class Kind { TEXT, CODE, SPACE, SHIFT, DELETE, ENTER, GLOBE, WIDTH, TO_ABC, TO_SYM1, TO_SYM2, TO_CALC, TO_PANEL, SIDE, PREV, NEXT, BLANK }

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
    /** 用功能鍵的底色。 */
    val tinted: Boolean = false,
    /** 往下佔幾排；下面幾排的同一位置要放 BLANK。只有 SIDE（可上下捲動的符號條）會用到。 */
    val span: Int = 1,
    /** 長按開啟顏文字（倉頡的逗號鍵）。 */
    val face: Boolean = false,
)

/** [cols] 是一整排的總寬度；不足的排會置中。 */
class Layout(val cols: Float, val rows: List<List<Key>>)

/** 目前的語言。順序會存進設定，新增時只能加在最後。 */
enum class Lang(val label: String) {
    ZHUYIN("注音"), ENGLISH("English"), CANGJIE("倉頡");
    val chinese get() = this != ENGLISH
}
enum class Mode { ABC, SYM1, SYM2, CALC, PANEL, NUMBER, PHONE }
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
    /** 倉頡鍵盤用速成（只打頭尾兩碼） */
    val quick: Boolean = false,
)

object Layouts {
    fun build(s: KeyboardState): Layout = when (s.mode) {
        Mode.ABC -> when (s.lang) { Lang.ZHUYIN -> zhuyin(s); Lang.CANGJIE -> cangjie(s); Lang.ENGLISH -> abc(s) }
        Mode.SYM1 -> sym(s, "1234567890", "@#$" + "_&-+()/", if (s.lang.chinese) quotes(s) else keys(s, "*\"':;!?"), Kind.TO_SYM2)
        Mode.SYM2 -> sym(s, "~`|•√π÷×§…", "£¢€¥^°={}\\", keys(s, "%<>[]©✓"), Kind.TO_SYM1)
        Mode.CALC -> calc()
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
            Key(Kind.CODE, c.toString(), more = more, showHint = true)
        }
        fun each(x: String) = x.map { it.toString() }
        return Layout(10f, listOf(
            row("ㄅㄉˇˋㄓˊ˙ㄚㄞㄢ", each("1234567890")),
            row("ㄆㄊㄍㄐㄔㄗㄧㄛㄟㄣ", each("qwertyuiop")),
            row("ㄇㄋㄎㄑㄕㄘㄨㄜㄠㄤ", each("asdfghjkl:")),
            row("ㄈㄌㄏㄒㄖㄙㄩㄝㄡㄥ", each("zxcvbnm") + listOf("…", "!", "?").map { if (it == "…" && s.full) "……" else it }),
            listOf(
                Key(Kind.TO_SYM1, w = 1.45f), punctuation(s), Key(Kind.GLOBE),
                Key(Kind.SPACE, " ", 3.05f), Key(Kind.CODE, "ㄦ"), Key(Kind.DELETE), Key(Kind.ENTER, w = 1.5f),
            ),
        ))
    }

    /** 倉頡：最上排是數字，其餘位置與英文鍵盤相同，比照 Gboard。按 ⇧ 之後暫時變成大寫英文。 */
    private fun cangjie(s: KeyboardState): Layout {
        fun row(letters: String) = letters.map { c ->
            if (s.shift == Shift.OFF) Key(Kind.CODE, Radicals.of(c).toString(), more = listOf(c.toString(), c.uppercase()), showHint = true)
            else t(c.uppercase())
        }
        val marks = if (s.full) listOf("、", "？", "！", "：", "；", "「」", "『』", "……") else listOf(",", "?", "!", ":", ";", "'", "\"", "()")
        return Layout(10f, listOf(
            "1234567890".map { t(it.toString()) },
            row("qwertyuiop"),
            row("asdfghjkl"),
            listOf(Key(Kind.SHIFT, w = 1.5f)) + row("zxcvbnm") + Key(Kind.DELETE, w = 1.5f),
            listOf(
                Key(Kind.TO_SYM1, w = 1.5f), t(s.conv(",")).copy(tinted = true, face = true), Key(Kind.GLOBE),
                Key(Kind.SPACE, " ", 4f), t(s.conv("."), marks).copy(tinted = true), Key(Kind.ENTER, w = 1.5f),
            ),
        ))
    }

    /** 逗號、句號合在一鍵：點一下是逗號，長按是句號與其他標點。 */
    private fun punctuation(s: KeyboardState) =
        (if (s.full) t("，", listOf("。", "、", "？", "！", "：", "；", "「」", "……")) else t(",", listOf(".", "?", "!", ":", ";", "'", "\"", "()")))
            .copy(stacked = true)

    private fun keys(s: KeyboardState, r: String) = r.map { t(s.conv(it.toString())) }

    /** 中文符號頁的第三排：頓號與彎引號比照 Gboard，長按彎引號是臺灣慣用的直角引號。 */
    private fun quotes(s: KeyboardState) = listOf(
        t("、", listOf(s.conv("*"), "・")).copy(showHint = true),
        t("“", listOf("「", "『", "《", "（", "\"")).copy(showHint = true),
        t("”", listOf("」", "』", "》", "）", "'")).copy(showHint = true),
    ) + keys(s, ":;!?")

    private fun sym(s: KeyboardState, first: String, second: String, third: List<Key>, other: Kind) = Layout(10f, listOf(
        keys(s, first), keys(s, second),
        listOf(Key(other, w = 1.5f)) + third + Key(Kind.DELETE, w = 1.5f),
        bottom(s, Key(Kind.TO_ABC, w = 1.5f), Key(Kind.TO_CALC)),
    ))

    /** 數字模式：計算機式的大數字鍵，寬度比例取自 Gboard。一律半形，小數點與算式才能直接使用。 */
    private fun calc(): Layout {
        val side = Key(Kind.SIDE, w = 1.5f, more = listOf("+", "-", "*", "/", "(", ")", "<", ">", "^", ":", "$", "#"), span = 3)
        val gap = Key(Kind.BLANK, w = 1.5f)
        fun row(left: Key, digits: String, right: Key) = listOf(left) + digits.map { t(it.toString()).copy(w = 7 / 3f) } + right.copy(w = 1.5f, tinted = true)
        return Layout(10f, listOf(
            row(side, "123", t("%")),
            row(gap, "456", Key(Kind.SPACE, " ")),
            row(gap, "789", Key(Kind.DELETE)),
            listOf(
                Key(Kind.TO_ABC, w = 1.5f), t(",").copy(tinted = true), Key(Kind.TO_SYM1, w = 4 / 3f), t("0").copy(w = 7 / 3f),
                t("=").copy(w = 4 / 3f), t(".").copy(tinted = true), Key(Kind.ENTER, w = 1.5f),
            ),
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
        val tint = s.mode != Mode.ABC
        return listOf(
            first, left.copy(tinted = tint), second,
            Key(Kind.SPACE, if (s.full) Width.full(" ", s.wideAlnum) else " ", 4f),
            dot.copy(tinted = tint), Key(Kind.ENTER, w = 1.5f),
        )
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
