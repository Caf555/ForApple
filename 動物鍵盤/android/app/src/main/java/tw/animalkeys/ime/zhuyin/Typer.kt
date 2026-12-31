package tw.animalkeys.ime.zhuyin

/** 組字引擎的共同介面，注音與倉頡各有一個實作。回傳的字串是要立刻送出的文字，通常是空的。 */
interface Typer {
    val composing: Boolean
    val view: Compose
    fun type(c: Char): String
    fun delete()
    fun space(): String
    fun pick(i: Int): String
    fun setFocus(i: Int) {}
    fun moveFocus(step: Int) {}
    /** 輸入框裡底線顯示的內容 */
    fun shown(): String
    /** 按標點或確認鍵時，把組到一半的內容定下來 */
    fun commitShown(): String
    /** 中途離開時，底線中的內容本身就是可用的文字嗎？（倉頡碼不是） */
    val keepOnAbandon: Boolean
    fun reset()
    fun dismiss()
    fun forgetTail()
}

/** 聯想詞：依最近送出的文字，建議接下來的字。 */
class Suggester(source: Lazy<Lexicon>, private val user: UserWords) {
    private val lex by source
    private var tail = ""
    var on = true
    var list: List<String> = emptyList(); private set

    fun remember(text: String) {
        tail = (tail + text).takeLast(4)
        list = if (!on) emptyList() else {
            val found = LinkedHashMap<String, Float>()
            // 越長的前文越可靠，排前面
            for (k in tail.length downTo 1) {
                val add: (String, Float) -> Unit = { s, v -> found[s] = maxOf(found[s] ?: -99f, v + k * 3) }
                lex.following(tail.takeLast(k), add)
                user.following(tail.takeLast(k), add)
            }
            found.entries.filter { it.value > -5f }.sortedByDescending { it.value }.take(24).map { it.key }
        }
    }

    fun clear() { list = emptyList() }
    fun forget() { tail = ""; clear() }
}
