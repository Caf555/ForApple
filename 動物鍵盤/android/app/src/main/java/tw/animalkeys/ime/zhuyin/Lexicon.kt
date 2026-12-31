package tw.animalkeys.ime.zhuyin

import java.nio.ByteBuffer

/** 一個候選詞。[codes] 是每個字的讀音編碼，[base] 是詞庫裡的原始分數，[score] 是加減分後的結果。 */
class Word(val text: String, val codes: List<Int>, val score: Float, val base: Float = score) {
    val size get() = text.length
}

/** 唯讀的內建詞庫，依讀音排序，用二分搜尋查詢。 */
class Lexicon(buf: ByteBuffer) {
    private class Block(val len: Int, val n: Int, val codes: ShortArray, val chars: CharArray, val scores: ShortArray, val byText: IntArray) {
        fun text(i: Int) = String(chars, i * len, len)
        fun word(i: Int, score: Float) = Word(text(i), List(len) { codes[i * len + it].toInt() }, score, scores[i] / 1000f)
    }

    private val blocks: List<Block>
    private val valid = HashSet<Int>()
    private val prefixes = HashSet<Int>()
    val maxLen: Int

    init {
        require(buf.getInt() == 0x5A595631) { "字庫檔格式不符" }
        maxLen = buf.getInt()
        blocks = (1..maxLen).map { len ->
            val n = buf.getInt()
            val codes = ShortArray(n * len); buf.asShortBuffer().get(codes); buf.position(buf.position() + codes.size * 2)
            val chars = CharArray(n * len); buf.asCharBuffer().get(chars); buf.position(buf.position() + chars.size * 2)
            val scores = ShortArray(n); buf.asShortBuffer().get(scores); buf.position(buf.position() + n * 2)
            val byText = IntArray(if (len > 1) n else 0); buf.asIntBuffer().get(byText); buf.position(buf.position() + byText.size * 4)
            Block(len, n, codes, chars, scores, byText)
        }
        for (c in blocks[0].codes) {
            val t = c.toInt() and 7.inv()
            valid += t
            prefixes += t; prefixes += t and 0x7F.inv(); prefixes += t and 0x1FF.inv()
        }
    }

    fun isValid(s: Syllable) = s.toneless in valid
    fun isPrefix(s: Syllable) = s.toneless in prefixes

    /**
     * 找出讀音符合 [q] 從 [from] 起 [len] 個音節的詞，逐一交給 [emit]。
     * [onlyBest] 時只交出目前為止最高分的，省去建立大量用不到的物件。
     * 沒打完的音節（例如只有聲母）會當作簡拼，配對所有開頭相同的讀音。
     */
    fun find(q: List<Syllable>, from: Int, len: Int, anyTone: Boolean = false, onlyBest: Boolean = false, emit: (Word) -> Unit) {
        if (len !in 1..maxLen) return
        val b = blocks[len - 1]
        val first = q[from]
        val wide = !isValid(first) || (len > 1 && first.bareInitial && first.tone == 0)
        // 第一個音節決定搜尋範圍，其餘逐筆比對
        val lo: Int; val hi: Int
        if (!wide) { lo = first.toneless; hi = lo + 8 }
        else { lo = first.toneless; hi = lo + if (first.fin != 0) 8 else if (first.med != 0) 128 else if (first.init != 0) 512 else 8 }
        var i = lower(b, lo)
        var top = Float.NEGATIVE_INFINITY
        while (i < b.n && b.codes[i * len] < hi) {
            if (onlyBest && b.scores[i] / 1000f <= top) { i++; continue }
            var cost = 0f
            for (k in 0 until len) {
                val c = match(b.codes[i * len + k].toInt(), q[from + k], len > 1, anyTone)
                if (c < 0) { cost = -1f; break }
                cost += c
            }
            if (cost >= 0) {
                val s = b.scores[i] / 1000f - cost
                if (!onlyBest || s > top) { top = s; emit(b.word(i, s)) }
            }
            i++
        }
    }

    private fun lower(b: Block, code: Int): Int {
        var lo = 0; var hi = b.n
        while (lo < hi) { val m = (lo + hi) ushr 1; if (b.codes[m * b.len] < code) lo = m + 1 else hi = m }
        return lo
    }

    /** 不符合回傳負數；符合時回傳扣分（越不確定扣越多）。 */
    internal fun match(code: Int, s: Syllable, multi: Boolean, anyTone: Boolean): Float {
        val t = code and 7
        var cost = 0f
        if (s.tone != 0 && t != s.tone) cost += if (s.soft) (if (multi) SOFT_TONE else SOFT_TONE_ONE) else if (anyTone) WRONG_TONE else return -1f
        if (code and 7.inv() == s.toneless) return cost
        val complete = isValid(s)
        if (complete && !(multi && s.bareInitial && s.tone == 0)) return -1f
        if (code shr 9 != s.init) return -1f
        if (s.med != 0 && (code shr 7 and 3) != s.med) return -1f
        if (s.fin != 0 && (code shr 3 and 15) != s.fin) return -1f
        return cost + if (complete) BARE else 0f
    }

    /** 以 [prefix] 開頭、更長的詞，回傳後面接的部分。 */
    fun following(prefix: String, emit: (String, Float) -> Unit) {
        for (b in blocks) {
            if (b.len <= prefix.length) continue
            var lo = 0; var hi = b.n
            while (lo < hi) { val m = (lo + hi) ushr 1; if (b.text(b.byText[m]) < prefix) lo = m + 1 else hi = m }
            while (lo < b.n) {
                val t = b.text(b.byText[lo])
                if (!t.startsWith(prefix)) break
                emit(t.substring(prefix.length), b.scores[b.byText[lo]] / 1000f)
                lo++
            }
        }
    }

    companion object {
        const val SOFT_TONE = 2.2f
        /** 單字時更嚴格：打「ㄇㄚ＋空白」應該先出現「媽」。 */
        const val SOFT_TONE_ONE = 4.5f
        const val WRONG_TONE = 6f
        const val BARE = 1.5f
    }
}
