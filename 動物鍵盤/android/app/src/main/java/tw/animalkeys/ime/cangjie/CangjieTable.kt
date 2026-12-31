package tw.animalkeys.ime.cangjie

import java.nio.ByteBuffer

/** 唯讀的倉頡碼表（三代、五代），由 字庫工具/build_cangjie.py 產生。同碼的字依常用程度排序。 */
class CangjieTable(buf: ByteBuffer) {
    private class Part(val codes: IntArray, val chars: IntArray, val ranks: ShortArray) {
        fun rank(i: Int) = ranks[i].toInt() and 0xFFFF
    }

    private val parts: List<Part>

    init {
        require(buf.getInt() == 0x434A3335) { "倉頡碼表格式不符" }
        parts = List(2) {
            val n = buf.getInt()
            val codes = IntArray(n); buf.asIntBuffer().get(codes); buf.position(buf.position() + n * 4)
            val chars = IntArray(n); buf.asIntBuffer().get(chars); buf.position(buf.position() + n * 4)
            val ranks = ShortArray(n); buf.asShortBuffer().get(ranks); buf.position(buf.position() + n * 2)
            Part(codes, chars, ranks)
        }
    }

    private fun pack(code: String): Int {
        var v = 0
        for (i in 0 until 6) v = v shl 5 or if (i < code.length) code[i] - 'a' + 1 else 0
        return v
    }

    private fun lower(a: IntArray, v: Int): Int {
        var lo = 0; var hi = a.size
        while (lo < hi) { val m = (lo + hi) ushr 1; if (a[m] < v) lo = m + 1 else hi = m }
        return lo
    }

    private fun Part.collect(from: Int, to: Int, limit: Int, ok: (Int) -> Boolean): List<String> =
        (from until to).filter { ok(codes[it]) }.sortedBy { rank(it) }.map { String(Character.toChars(chars[it])) }.distinct().take(limit)

    /** 編碼完全符合的字。 */
    fun exact(version: Int, code: String): List<String> {
        val p = parts[version]; val v = pack(code)
        return p.collect(lower(p.codes, v), lower(p.codes, v + 1), 200) { true }
    }

    /** 以 [code] 開頭、還沒打完的字，常用的在前面。 */
    fun longer(version: Int, code: String, limit: Int): List<String> {
        val p = parts[version]; val v = pack(code)
        return p.collect(lower(p.codes, v + 1), lower(p.codes, v + (1 shl (30 - 5 * code.length))), limit) { true }
    }

    /** 速成：只看頭尾兩碼。 */
    fun quick(version: Int, first: Char, last: Char): List<String> {
        val p = parts[version]; val v = pack(first.toString()); val z = last - 'a' + 1
        return p.collect(lower(p.codes, v), lower(p.codes, v + (1 shl 25)), 400) { c ->
            // 靠左對齊，去掉右邊的空位就是最後一碼；只有一碼的字不算
            var x = c
            while (x and 31 == 0) x = x ushr 5
            x > 31 && x and 31 == z
        }
    }

    /** 含萬用字元「*」的查詢，「*」代表任意幾碼（也可以是沒有）。 */
    fun wild(version: Int, pattern: String, limit: Int): List<String> {
        val p = parts[version]
        val head = pattern.substringBefore('*')
        val v = pack(head)
        val to = if (head.isEmpty()) p.codes.size else lower(p.codes, v + (1 shl (30 - 5 * head.length)))
        val q = IntArray(pattern.length) { if (pattern[it] == '*') 0 else pattern[it] - 'a' + 1 }
        return p.collect(if (head.isEmpty()) 0 else lower(p.codes, v), to, limit) { match(q, 0, it, 0) }
    }

    private fun match(q: IntArray, i: Int, code: Int, k: Int): Boolean {
        val c = if (k < 6) code ushr (25 - 5 * k) and 31 else 0
        if (i == q.size) return c == 0
        if (q[i] == 0) return match(q, i + 1, code, k) || (c != 0 && match(q, i, code, k + 1))
        return c == q[i] && match(q, i + 1, code, k + 1)
    }
}
