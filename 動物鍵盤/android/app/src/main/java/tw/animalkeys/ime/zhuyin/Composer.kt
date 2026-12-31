package tw.animalkeys.ime.zhuyin

/** 給畫面用的狀態。[segments] 是每個音節的注音，[focus] 是正在改選的位置（-1 表示沒有）。 */
data class Compose(
    val segments: List<String> = emptyList(),
    val focus: Int = -1,
    val candidates: List<String> = emptyList(),
    val suggesting: Boolean = false,
) { val active get() = segments.isNotEmpty() || candidates.isNotEmpty() }

/**
 * 注音組字：把打進來的符號切成音節，組成最合理的句子，並處理改選、學習與聯想。
 * 不依賴 Android，可以直接測試。
 */
class Composer(source: Lazy<Lexicon>, private val user: UserWords) {
    /** 詞庫在背景載入，第一次真的打注音時才需要等它 */
    private val lex by source

    private class Choice(val from: Int, val word: Word) { val to get() = from + word.size }

    private val syl = ArrayList<Syllable>()
    private val fixed = ArrayList<Choice>()
    private var focus = -1
    /** 每個位置之前的最佳路徑 */
    private var back: Array<Choice?> = arrayOf(null)
    private var words: List<Word> = emptyList()
    private var suggestions: List<String> = emptyList()
    private var hasSentence = false
    /** 最近送出的文字，用來找聯想詞 */
    private var tail = ""
    /** 密碼或無痕欄位不學習 */
    var learning = true
    var suggest = true

    val composing get() = syl.isNotEmpty()
    var view = Compose(); private set

    // ------------------------------------------------------------ 輸入

    /** 打一個注音符號。回傳需要先送出的文字（句子太長時），通常是空字串。 */
    fun type(c: Char): String {
        suggestions = emptyList()
        val last = syl.lastOrNull()
        val joined = last?.plus(c)?.takeIf { it.tone != 0 || lex.isPrefix(it) }
        var out = ""
        if (joined != null) {
            syl[syl.lastIndex] = joined
            fixed.removeAll { it.to > syl.lastIndex }
        } else {
            if (Bpmf.TONE.indexOf(c, 2) > 0) return "" // 沒有音節可以加聲調
            if (syl.size >= MAX) out = commitHead()
            syl += Syllable.EMPTY.plus(c) ?: return out
        }
        focus = -1
        refresh()
        return out
    }

    fun delete() {
        if (syl.isEmpty()) return
        val last = syl.removeAt(syl.lastIndex)
        last.minus()?.let { syl += it }
        fixed.removeAll { it.to > syl.size || (it.to == syl.size && last.minus() != null) }
        focus = -1
        refresh()
    }

    /** 空白鍵：先當一聲；已經有聲調或音節沒打完時，送出整句。 */
    fun space(): String {
        val last = syl.lastOrNull() ?: return ""
        if (last.tone == 0 && lex.isValid(last) && focus < 0) {
            syl[syl.lastIndex] = last.copy(tone = 1, soft = true)
            fixed.removeAll { it.to > syl.lastIndex }
            refresh()
            return ""
        }
        return finish(sentence())
    }

    fun setFocus(i: Int) { if (composing) { focus = if (i == focus || i !in syl.indices) -1 else i; refresh() } }

    /** 左右移動改選位置。 */
    fun moveFocus(step: Int) {
        if (!composing) return
        focus = if (focus < 0) (if (step < 0) syl.lastIndex else 0) else (focus + step).coerceIn(0, syl.lastIndex)
        refresh()
    }

    /** 選第 [i] 個候選。回傳要送出的文字；還沒選完時是空字串。 */
    fun pick(i: Int): String {
        if (!composing) {
            val s = suggestions.getOrNull(i) ?: return ""
            remember(s); refresh()
            return s
        }
        var k = i
        if (hasSentence) { if (k == 0) return finish(sentence()); k-- }
        val w = words.getOrNull(k) ?: return finish(syl.joinToString("") { it.raw() })
        val at = focus.coerceAtLeast(0)
        fixed.removeAll { it.from < at + w.size && it.to > at }
        fixed += Choice(at, w)
        focus = at + w.size
        if (focus >= syl.size) { focus = -1; refresh(); return finish(sentence()) }
        refresh()
        return ""
    }

    /** 送出目前看到的內容（按 Enter、標點或切換鍵盤時）。 */
    fun commitShown(): String = if (composing) finish(shown()) else ""

    fun reset() { memo.clear(); syl.clear(); fixed.clear(); focus = -1; tail = ""; suggestions = emptyList(); refresh() }
    fun dismiss() { suggestions = emptyList(); if (!composing) refresh() }
    /** 游標移動或刪除後，前文已經不可靠。 */
    fun forgetTail() { tail = ""; dismiss() }

    // ------------------------------------------------------------ 組句

    /** 已算過的最佳詞。只有最後兩個音節附近會變，其餘沿用，打長句也不會變慢。 */
    private val memo = HashMap<Int, Word?>()

    private fun refresh() {
        memo.keys.removeAll { (it shr 8) + (it and 255) >= syl.size - 1 }
        solve()
        if (!composing) {
            words = emptyList(); hasSentence = false
            view = Compose(candidates = suggestions, suggesting = suggestions.isNotEmpty())
            return
        }
        val at = focus.coerceAtLeast(0)
        words = lookupAll(at)
        val s = sentence()
        hasSentence = focus < 0 && syl.size > 1 && words.none { it.size == syl.size && it === words.first() && it.text == s }
        val list = ArrayList<String>()
        if (hasSentence) list += s
        words.mapTo(list) { it.text }
        list += syl.joinToString("") { it.raw() }
        view = Compose(syl.map { it.toString() }, focus, list)
    }

    /** 動態規劃：找出分數總和最高的斷詞方式。使用者改選過的地方固定不動。 */
    private fun solve() {
        val n = syl.size
        val best = FloatArray(n + 1) { Float.NEGATIVE_INFINITY }
        back = arrayOfNulls(n + 1)
        best[0] = 0f
        for (i in 0 until n) {
            if (best[i] == Float.NEGATIVE_INFINITY) continue
            for (len in 1..minOf(lex.maxLen, n - i)) {
                val hit = fixed.firstOrNull { it.from < i + len && it.to > i }
                val w = when {
                    hit == null -> memo.getOrPut(i shl 8 or len) { bestWord(i, len) }
                    hit.from == i && hit.word.size == len -> hit.word
                    else -> null
                } ?: continue
                val s = best[i] + w.score
                if (s > best[i + len]) { best[i + len] = s; back[i + len] = Choice(i, w) }
            }
        }
    }

    private fun bestWord(from: Int, len: Int): Word? {
        var top: Word? = null
        // 沒打聲調時，句尾的ㄇㄚ多半是「嗎」而不是「馬」
        val ending = len == 1 && from == syl.lastIndex && from >= 2 && syl[from].tone == 0
        each(from, len, onlyBest = !ending) { val w = if (ending && it.text[0] in PARTICLES) Word(it.text, it.codes, it.score + 1f) else it
            if (top == null || w.score > top!!.score) top = w }
        if (top == null && len == 1) {
            // 這個聲調沒有字：先忽略聲調找，再不行就保留注音
            lex.find(syl, from, 1, anyTone = true) { if (top == null || it.score > top!!.score) top = it }
            if (top == null) top = Word(syl[from].raw(), listOf(0), -12f)
        }
        return top
    }

    private fun each(from: Int, len: Int, onlyBest: Boolean = false, emit: (Word) -> Unit) {
        lex.find(syl, from, len, onlyBest = onlyBest, emit = emit)
        user.find(lex, syl, from, len, emit)
    }

    private fun lookupAll(at: Int): List<Word> {
        val out = ArrayList<Word>()
        val seen = HashSet<String>()
        val vague = (at until syl.size).any { !lex.isValid(syl[it]) || (syl[it].bareInitial && syl[it].tone == 0) }
        for (len in minOf(lex.maxLen, syl.size - at) downTo 1) {
            val l = ArrayList<Word>()
            each(at, len) { l += it }
            if (len == 1 && l.isEmpty()) lex.find(syl, at, 1, anyTone = true) { l += it }
            l.sortByDescending { it.score }
            var n = 0
            for (w in l) {
                if (n >= if (len > 1 && vague) 24 else 300) break
                if (seen.add(w.text)) { out += w; n++ }
            }
        }
        return out
    }

    private fun path(end: Int): List<Choice> {
        val p = ArrayList<Choice>()
        var e = end
        while (e > 0) { val c = back[e] ?: break; p += c; e = c.from }
        return p.asReversed()
    }

    private fun sentence() = path(syl.size).joinToString("") { it.word.text }

    /** 輸入框裡顯示的內容：還沒打完的最後一個音節保留注音，避免畫面一直跳字。 */
    fun shown(): String {
        if (syl.isEmpty()) return ""
        val open = syl.map { !lex.isValid(it) }
        if (open.all { it }) return syl.joinToString("") { it.raw() }
        if (open.last()) return path(syl.size - 1).joinToString("") { it.word.text } + syl.last().raw()
        return sentence()
    }

    private fun Syllable.raw() = if (tone == 1) copy(tone = 0).toString() else toString()

    // ------------------------------------------------------------ 送出、學習、聯想

    private fun finish(text: String): String {
        if (learning) {
            for (c in fixed) user.learn(c.word.text, c.word.codes, c.word.base)
            // 連續改選的短字詞視為一個新詞（例如人名）
            val run = fixed.sortedBy { it.from }
            var i = 0
            while (i < run.size) {
                var j = i
                while (j + 1 < run.size && run[j + 1].from == run[j].to) j++
                val part = run.subList(i, j + 1)
                if (part.size > 1 && part.sumOf { it.word.size } <= 4)
                    user.learn(part.joinToString("") { it.word.text }, part.flatMap { it.word.codes })
                i = j + 1
            }
        }
        syl.clear(); fixed.clear(); focus = -1; memo.clear()
        remember(text)
        refresh()
        return text
    }

    /** 句子太長時，先送出最前面的詞。 */
    private fun commitHead(): String {
        val c = path(syl.size).first()
        val n = c.word.size
        repeat(n) { syl.removeAt(0) }
        memo.clear()
        val keep = fixed.filter { it.from >= n }.map { Choice(it.from - n, it.word) }
        fixed.clear(); fixed += keep
        return c.word.text
    }

    private fun remember(text: String) {
        tail = (tail + text).takeLast(4)
        suggestions = if (!suggest) emptyList() else {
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

    private companion object { const val MAX = 20; const val PARTICLES = "嗎呢吧了啊喔啦" }
}
