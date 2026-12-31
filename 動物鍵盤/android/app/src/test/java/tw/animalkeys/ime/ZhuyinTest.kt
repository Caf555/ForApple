package tw.animalkeys.ime

import org.junit.Assert.*
import org.junit.Test
import tw.animalkeys.ime.zhuyin.*
import java.io.File
import java.nio.ByteBuffer

class ZhuyinTest {
    companion object {
        val lex by lazy { Lexicon(ByteBuffer.wrap(File("src/main/assets/zhuyin.bin").readBytes())) }
    }
    private val user = UserWords(null)
    private val c = Composer(lazy { lex }, user)
    private fun type(s: String): String = s.map { if (it == ' ') c.space() else c.type(it).ifEmpty { "" } }.joinToString("")

    @Test fun 有聲調() { type("ㄋㄧˇㄏㄠˇ"); assertEquals("你好", c.shown()); assertEquals("你好", c.pick(0)) }
    @Test fun 沒有聲調() { type("ㄐㄧㄣㄊㄧㄢㄊㄧㄢㄑㄧㄏㄣㄏㄠ"); assertEquals("今天天氣很好", c.shown()) }
    @Test fun 空白鍵當一聲() {
        type("ㄇㄚ "); assertEquals("媽", c.shown()); assertEquals("媽", c.space())
        type("ㄊㄧㄢ ㄑㄧˋ"); assertEquals("天氣", c.space())
    }
    @Test fun 不打聲調的人按兩次空白也正確() { type("ㄋㄧㄏㄠ "); assertEquals("你好", c.shown()); assertEquals("你好", c.space()) }
    @Test fun 只打聲母() {
        type("ㄋㄏ"); assertEquals("ㄋㄏ", c.shown())
        assertTrue(c.view.candidates.take(3).toString(), "你好" in c.view.candidates.take(12))
        assertEquals("ㄋㄏ", c.commitShown())
    }
    @Test fun 沒打完的音節先保留注音() { type("ㄋㄧˇㄏ"); assertEquals("你ㄏ", c.shown()) }
    @Test fun 切音節() {
        type("ㄒㄧㄢ"); assertEquals(1, c.view.segments.size); c.reset()
        type("ㄒㄧ ㄢ "); assertEquals("西安", c.shown()); c.reset()
        type("ㄧㄡㄧㄡ"); assertEquals(2, c.view.segments.size)
    }
    @Test fun 刪除() {
        type("ㄋㄧˇㄏㄠˇ"); c.delete(); assertEquals(listOf("ㄋㄧˇ", "ㄏㄠ"), c.view.segments)
        repeat(5) { c.delete() }; assertFalse(c.composing); assertEquals("", c.shown())
    }
    @Test fun 改選中間的字() {
        type("ㄊㄚㄗㄞˋㄐㄧㄚ "); assertEquals("他在家", c.shown())
        c.setFocus(0); val i = c.view.candidates.indexOf("她"); assertTrue(i >= 0)
        assertEquals("", c.pick(i)); assertEquals("她在家", c.shown()); assertEquals("她在家", c.commitShown())
    }
    @Test fun 逐字選完自動送出並學會新詞() {
        type("ㄧㄡˋㄒㄧㄤˊ")
        assertEquals("", c.pick(c.view.candidates.indexOf("宥")))
        assertEquals("宥翔", c.pick(c.view.candidates.indexOf("翔")))
        type("ㄧㄡˋㄒㄧㄤˊ"); assertTrue(c.view.candidates.take(3).toString(), "宥翔" in c.view.candidates.take(3))
        c.pick(c.view.candidates.indexOf("宥翔"))
        type("ㄧㄡˋㄒㄧㄤˊ"); assertEquals("宥翔", c.shown())
    }
    @Test fun 常選的字往前排() {
        repeat(3) { type("ㄊㄚ"); c.pick(c.view.candidates.indexOf("她")); c.reset() }
        type("ㄊㄚ"); assertEquals("她", c.view.candidates[0])
    }
    @Test fun 關閉學習就不記() {
        c.learning = false
        repeat(3) { type("ㄊㄚ"); c.pick(c.view.candidates.indexOf("她")); c.reset() }
        type("ㄊㄚ"); assertEquals("他", c.view.candidates[0])
    }
    @Test fun 聯想詞() {
        type("ㄊㄞˊㄨㄢ"); c.commitShown()
        assertTrue(c.view.suggesting); println("臺灣/台灣 → ${c.view.candidates.take(8)}")
        val s = c.view.candidates[0]; assertEquals(s, c.pick(0))
    }
    @Test fun 太長會先送出前面() {
        val out = "ㄨㄛˇ".repeat(25).let { type(it) } + c.commitShown()
        assertEquals(25, out.length)
    }
    @Test fun 學習資料可以存取與清除() {
        val f = File.createTempFile("user", ".txt")
        UserWords(f).apply { learn("宥翔", listOf(1, 2)); save() }
        assertEquals(1, f.readLines().size)
        UserWords(f).apply { var n = 0; following("宥") { t, _ -> if (t == "翔") n++ }; assertEquals(1, n); clear() }
        assertFalse(f.exists())
    }

    /** 每一種讀音都打得出來，而且不會被切錯。 */
    @Test fun 所有讀音都能輸入() {
        val bad = ArrayList<String>()
        for (i in 0..21) for (m in 0..3) for (f in 0..13) for (t in listOf(0, 2, 3, 4, 5)) {
            val s = Syllable(i, m, f, t)
            if (s.toneless == 0 || !lex.isValid(s)) continue
            c.reset(); type(s.toString())
            if (c.view.segments != listOf(s.toString())) bad += s.toString()
        }
        assertTrue(bad.toString(), bad.isEmpty())
    }

    @Test fun 整句選字準確度() {
        val lines = File("src/test/resources/sentences.txt").readLines().filter { it.isNotBlank() }
        for (mode in listOf("有聲調", "沒聲調")) {
            var ok = 0; var all = 0; var full = 0; val times = ArrayList<Long>(); val miss = ArrayList<String>()
            for (l in lines) {
                val (text, z) = l.split('\t')
                c.reset()
                val t0 = System.nanoTime()
                for (s in z.split(' ')) for (ch in s + if (s.last() in "ˊˇˋ˙") "" else " ") {
                    if (mode == "沒聲調" && (ch == ' ' || ch in "ˊˇˋ˙")) continue
                    val a = System.nanoTime(); if (ch == ' ') c.space() else c.type(ch); times += System.nanoTime() - a
                }
                val r = c.shown()
                all += text.length; ok += text.indices.count { r.getOrNull(it) == text[it] }
                if (r == text) full++ else miss += "$text → $r"
            }
            println("$mode：字 ${ok * 100 / all}%（$ok/$all）整句 $full/${lines.size} 每鍵中位 ${times.sorted()[times.size / 2] / 1000}µs、99% ${times.sorted()[times.size * 99 / 100] / 1000}µs")
            miss.forEach { println("   $it") }
            if (mode == "有聲調") assertTrue(ok * 100 / all >= 90) else assertTrue(ok * 100 / all >= 75)
        }
    }
}
