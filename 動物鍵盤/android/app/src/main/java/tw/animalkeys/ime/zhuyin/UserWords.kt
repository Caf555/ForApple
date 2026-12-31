package tw.animalkeys.ime.zhuyin

import java.io.File

/** 使用者常選的字詞。只存在手機裡，可以一鍵清除。 */
class UserWords(private val file: File?) {
    private class Item(val word: Word, var count: Int, var last: Long)

    private val items = LinkedHashMap<String, Item>()
    private var tick = 0L
    private var dirty = false
    private var stamp = 0L

    init { load() }

    private fun key(text: String, codes: List<Int>) = text + codes.joinToString(",", "|")

    fun learn(text: String, codes: List<Int>, base: Float = NEW) {
        val it = items.getOrPut(key(text, codes)) { Item(Word(text, codes, base), 0, 0) }
        it.count++; it.last = ++tick
        if (items.size > MAX) {
            // 滿了就淘汰最少用、最久沒用的
            items.entries.sortedWith(compareBy({ e -> e.value.count.coerceAtMost(3) }, { e -> e.value.last })).take(MAX / 10).forEach { e -> items.remove(e.key) }
        }
        dirty = true
    }

    /** 選過越多次加分越多，選兩次通常就會排到同音詞的最前面。 */
    private fun bonus(n: Int) = (.6f + .6f * n).coerceAtMost(4f)

    fun find(lex: Lexicon, q: List<Syllable>, from: Int, len: Int, emit: (Word) -> Unit) {
        for (i in items.values) {
            val w = i.word
            if (w.size != len) continue
            var cost = 0f
            for (k in 0 until len) {
                val c = lex.match(w.codes[k], q[from + k], len > 1, false)
                if (c < 0) { cost = -1f; break }
                cost += c
            }
            if (cost >= 0) emit(Word(w.text, w.codes, w.base + bonus(i.count) - cost, w.base))
        }
    }

    fun following(prefix: String, emit: (String, Float) -> Unit) {
        for (i in items.values) if (i.word.size > prefix.length && i.word.text.startsWith(prefix))
            emit(i.word.text.substring(prefix.length), NEW + 2 * bonus(i.count))
    }

    fun clear() { items.clear(); dirty = false; file?.delete(); stamp = 0 }

    /** 設定頁清除過學習資料時，檔案會和記憶體不同步。 */
    fun stale() = file != null && file.lastModified() != stamp
    fun reload() { items.clear(); dirty = false; load() }

    @Synchronized fun save() {
        val target = file ?: return
        if (!dirty) return
        dirty = false
        val tmp = File(target.path + ".tmp")
        tmp.writeText(items.values.joinToString("\n") { "${it.word.text}\t${it.word.codes.joinToString(",")}\t${it.count}\t${it.last}\t${it.word.base}" })
        tmp.renameTo(target)
        stamp = target.lastModified()
    }

    private fun load() {
        stamp = file?.lastModified() ?: 0
        val source = file?.takeIf { it.exists() } ?: return
        runCatching {
            source.forEachLine { l ->
                val p = l.split('\t')
                if (p.size != 5) return@forEachLine
                val codes = p[1].split(',').map { it.toInt() }
                if (codes.size != p[0].length) return@forEachLine
                items[key(p[0], codes)] = Item(Word(p[0], codes, p[4].toFloat()), p[2].toInt(), p[3].toLong())
                tick = maxOf(tick, p[3].toLong())
            }
        }
    }

    private companion object { const val MAX = 3000; const val NEW = -5.5f }
}
