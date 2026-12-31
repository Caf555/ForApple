package tw.animalkeys.ime

import org.junit.Assert.*
import org.junit.Test
import tw.animalkeys.ime.cangjie.*
import tw.animalkeys.ime.core.*
import tw.animalkeys.ime.zhuyin.*
import java.io.File
import java.nio.ByteBuffer

class CangjieTest {
    companion object {
        val table by lazy { CangjieTable(ByteBuffer.wrap(File("src/main/assets/cangjie.bin").readBytes())) }
        fun composer() = CangjieComposer(lazy { table }, Suggester(lazy { ZhuyinTest.lex }, UserWords(null)))
    }
    private val c = composer()
    private fun type(code: String) = code.forEach { assertEquals("", c.type(Radicals.of(it))) }
    private fun first(code: String): String { c.reset(); type(code); return c.view.candidates.firstOrNull() ?: "" }

    @Test fun 字母對應() {
        assertEquals("日月金木水火土竹戈十大中一弓人心手口尸廿山女田難卜重", ('a'..'z').joinToString("") { Radicals.of(it).toString() })
        for (ch in 'a'..'z') assertEquals(ch, Radicals.letter(Radicals.of(ch)))
        assertNull(Radicals.letter('貓'))
    }
    @Test fun 常用字() {
        for ((code, ch) in listOf("ab" to "明", "onf" to "你", "vnd" to "好", "hqi" to "我", "hapi" to "的", "amyo" to "是", "oiar" to "倉", "grmbc" to "頡", "yrcru" to "說", "grbg" to "臺", "evfn" to "灣", "an" to "門"))
            for (v in 0..1) { c.version = v; assertEquals("第 $v 版 $code", ch, first(code)) }
    }
    @Test fun 三代五代不同碼() {
        c.version = 0; assertEquals("面", first("mwyl")); assertEquals("非", first("lmyyy"))
        c.version = 1; assertEquals("面", first("mwsl")); assertEquals("非", first("lmsy"))
        assertNotEquals("面", first("mwyl"))
    }
    @Test fun 沒打完先列完全符合再列常用字() { type("a"); assertEquals("日", c.view.candidates[0]); assertTrue("是" in c.view.candidates.take(5)) }
    @Test fun 空白鍵送出第一個字並聯想() {
        type("ab"); assertEquals("日月", c.shown()); assertEquals("明", c.space())
        assertFalse(c.composing); assertTrue(c.view.suggesting); assertTrue(c.view.candidates.take(8).toString(), "天" in c.view.candidates.take(8))
    }
    @Test fun 查不到字時空白鍵不動作() { type("z"); assertEquals("", c.space()); assertTrue(c.composing); c.reset(); type("qqqqq"); assertEquals("", c.space()); assertEquals("手手手手手", c.shown()) }
    @Test fun 最多五碼() { type("yrcruab"); assertEquals("卜口金口山", c.shown()) }
    @Test fun 刪除() { type("ab"); c.delete(); assertEquals("日", c.shown()); c.delete(); assertFalse(c.composing); c.delete() }
    @Test fun 萬用字元() {
        type("yzu"); assertEquals("卜＊山", c.shown()); assertTrue("說" in c.view.candidates)
        assertTrue("*可以代表沒有碼", "明" in table.wild(0, "a*b", 200))
        assertTrue("明" in table.wild(0, "*b", 9999)); assertFalse("明" in table.wild(0, "*a", 9999))
        c.reset(); type("azz"); assertEquals("連續的萬用字元視為一個", "日＊", c.shown())
    }
    @Test fun 速成() {
        c.quick = true
        type("yu"); assertTrue("說" in c.view.candidates.take(9)); type("a"); assertEquals("卜山", c.shown())
        assertEquals("日", first("a")); assertTrue("明" in run { c.reset(); type("ab"); c.view.candidates.take(3) })
        assertFalse("只有一碼的字不算頭尾兩碼", "日" in table.quick(0, 'a', 'a'))
    }
    @Test fun 夠快() {
        val worst = "abcdefghijklmnopqrstuvwxy".maxOf { a -> val t = System.nanoTime(); first("$a"); c.reset(); type("z$a"); System.nanoTime() - t } / 1000
        println("倉頡單鍵（兩次查詢）最慢 ${worst}µs"); assertTrue(worst < 200_000)
    }

    // ------------------------------------------------------------ 與鍵盤整合

    private val out = StringBuilder(); private var under = ""; private var nexts = 0
    private val ctl = Controller(object : Sink {
        override fun compose(text: String) { under = text }
        override fun finishCompose() { out.append(under); under = "" }
        override fun commit(text: String) { under = ""; out.append(text) }
        override fun commitPair(open: String, close: String) { out.append(open + close) }
        override fun delete() {}
        override fun enter() { out.append('\n') }
        override fun moveCursor(step: Int) {}
        override fun nextKeyboard() { nexts++ }
        override fun wantsCapital() = false
    }, mapOf(Lang.ZHUYIN to Composer(lazy { ZhuyinTest.lex }, UserWords(null)), Lang.CANGJIE to c)) {}
    private var now = 0L
    private fun tap(k: Kind) { now += 1000; ctl.press(Layouts.build(ctl.state).rows.flatten().first { it.kind == k }, now) }
    private fun tap(s: String) = s.forEach { ch -> now += 1000; ctl.press(Layouts.build(ctl.state).rows.flatten().first { it.text == ch.toString() }, now) }

    @Test fun 版面和Gboard相同() {
        val rows = Layouts.build(KeyboardState(lang = Lang.CANGJIE, full = true)).rows
        assertEquals(listOf("1234567890", "手田水口廿卜山戈人心", "日尸木火土竹十大中", "重難金女月弓一"), rows.take(4).map { r -> r.joinToString("") { it.text } })
        assertEquals("qwertyuiopasdfghjklzxcvbnm", rows.flatten().filter { it.kind == Kind.CODE }.joinToString("") { it.more[0] })
        assertEquals(listOf(Kind.TO_SYM1, Kind.TEXT, Kind.GLOBE, Kind.SPACE, Kind.TEXT, Kind.ENTER), rows[4].map { it.kind })
        assertEquals("，。", rows[4][1].text + rows[4][4].text)
    }
    @Test fun 打字_標點_數字_確認鍵() {
        ctl.wantLang = Lang.CANGJIE; ctl.start(Mode.ABC, Field.TEXT, true)
        tap("人弓火"); assertEquals("人弓火", under); tap(Kind.SPACE); tap("女弓木"); tap("，")
        assertEquals("你好，", out.toString()); tap("2"); tap("日月"); tap(Kind.ENTER); assertEquals("你好，2明", out.toString())
        tap(Kind.ENTER); assertEquals("你好，2明\n", out.toString())
    }
    @Test fun 按大寫鍵可以直接打英文() {
        ctl.wantLang = Lang.CANGJIE; ctl.start(Mode.ABC, Field.TEXT, true)
        tap("日月"); tap(Kind.SHIFT); tap("Q"); assertEquals("明Q", out.toString()); assertEquals(Shift.OFF, ctl.state.shift); tap("手")
        assertEquals("手", under)
    }
    @Test fun 收起鍵盤時清掉沒打完的碼() {
        ctl.wantLang = Lang.CANGJIE; ctl.start(Mode.ABC, Field.TEXT, true)
        tap("日月"); ctl.abandon(); assertEquals("", out.toString()); assertEquals("", under); assertFalse(ctl.composing)
    }
    @Test fun 地球鍵輪流切換且可略過不用的語言() {
        ctl.start(Mode.ABC, Field.TEXT, true); ctl.configure(setOf(Lang.ZHUYIN, Lang.CANGJIE), false)
        val seen = List(4) { ctl.state.lang.also { tap(Kind.GLOBE) } }
        assertEquals(listOf(Lang.ENGLISH, Lang.ZHUYIN, Lang.CANGJIE, Lang.ENGLISH), seen)
        ctl.configure(setOf(Lang.CANGJIE), true); assertEquals(Lang.CANGJIE, ctl.state.lang); assertTrue(ctl.state.quick); assertTrue(ctl.state.full)
        tap(Kind.GLOBE); assertEquals(Lang.ENGLISH, ctl.state.lang); tap(Kind.GLOBE); assertEquals(Lang.CANGJIE, ctl.state.lang)
        ctl.configure(emptySet(), false); assertEquals(Lang.ENGLISH, ctl.state.lang); assertEquals(0, nexts)
        tap(Kind.GLOBE); assertEquals("只剩英文時改切到其他鍵盤", 1, nexts)
    }
    @Test fun 切換語言時先送出組到一半的字() {
        ctl.wantLang = Lang.CANGJIE; ctl.start(Mode.ABC, Field.TEXT, true)
        tap("日月"); tap(Kind.GLOBE); assertEquals("明", out.toString()); assertEquals(Lang.ENGLISH, ctl.state.lang); assertFalse(ctl.compose.active)
    }
}
