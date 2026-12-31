package tw.animalkeys.ime.cangjie

import tw.animalkeys.ime.zhuyin.Compose
import tw.animalkeys.ime.zhuyin.Suggester
import tw.animalkeys.ime.zhuyin.Typer

/** 倉頡字母與英文鍵的對應，依 a 到 z 排列。 */
object Radicals {
    private const val ALL = "日月金木水火土竹戈十大中一弓人心手口尸廿山女田難卜重"
    fun of(letter: Char) = ALL[letter - 'a']
    fun letter(radical: Char) = ALL.indexOf(radical).let { if (it < 0) null else 'a' + it }
}

/** 倉頡與速成組字。字的順序固定不變，熟手才能靠記憶盲打。 */
class CangjieComposer(source: Lazy<CangjieTable>, private val next: Suggester) : Typer {
    private val table by source
    private val code = StringBuilder()
    /** 0 三代、1 五代 */
    var version = 0
    /** 速成：只打頭尾兩碼 */
    var quick = false

    override val composing get() = code.isNotEmpty()
    override val keepOnAbandon get() = false
    override var view = Compose(); private set

    /** [c] 是鍵面上的倉頡字母。「重」沒有對應的字根，當作萬用字元。 */
    override fun type(c: Char): String {
        val letter = Radicals.letter(c) ?: return ""
        val ch = if (letter == 'z') '*' else letter
        // 滿碼後多打的不理會，和一般倉頡輸入法相同
        if (code.length >= (if (quick) 2 else 5) || (ch == '*' && code.endsWith("*"))) return ""
        next.clear()
        code.append(ch)
        refresh()
        return ""
    }

    override fun delete() { if (composing) { code.setLength(code.length - 1); refresh() } }

    /** 空白鍵送出第一個字；查不到字時不動作，留著讓使用者修改。 */
    override fun space() = if (view.candidates.isEmpty()) "" else pick(0)

    override fun pick(i: Int): String {
        val s = view.candidates.getOrNull(i) ?: return ""
        code.setLength(0)
        next.remember(s)
        refresh()
        return s
    }

    override fun commitShown(): String {
        if (!composing) return ""
        if (view.candidates.isNotEmpty()) return pick(0)
        return shown().also { reset() }
    }

    override fun shown() = code.map { label(it) }.joinToString("")
    override fun reset() { code.setLength(0); next.forget(); refresh() }
    override fun dismiss() { next.clear(); if (!composing) refresh() }
    override fun forgetTail() { next.forget(); if (!composing) refresh() }

    private fun label(c: Char) = if (c == '*') '＊' else Radicals.of(c)

    private fun refresh() {
        view = if (composing) Compose(code.map { label(it).toString() }, candidates = lookup(code.toString()))
        else Compose(candidates = next.list, suggesting = next.list.isNotEmpty())
    }

    private fun lookup(c: String): List<String> = when {
        '*' in c -> if (c == "*") emptyList() else table.wild(version, c, 200)
        quick && c.length == 2 -> table.quick(version, c[0], c[1])
        // 完全符合的在前，後面接還沒打完就能先選的常用字
        else -> (table.exact(version, c) + table.longer(version, c, 40)).distinct()
    }
}
