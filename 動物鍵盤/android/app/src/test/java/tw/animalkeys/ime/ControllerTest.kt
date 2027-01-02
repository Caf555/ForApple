package tw.animalkeys.ime

import org.junit.Assert.*
import org.junit.Test
import tw.animalkeys.ime.core.*
import tw.animalkeys.ime.zhuyin.*

class ControllerTest {
    private class Fake : Sink {
        val out = StringBuilder(); var pos = 0; var cap = false; var enters = 0
        override fun commit(text: String) { under = ""; out.insert(pos, text); pos += text.length }
        override fun commitPair(open: String, close: String) { commit(open); out.insert(pos, close) }
        var under = ""
        override fun compose(text: String) { under = text }
        override fun finishCompose() { commit(under) }
        override fun delete() { if (pos > 0) out.deleteCharAt(--pos) }
        override fun enter() { enters++ }
        override fun moveCursor(step: Int) { pos = (pos + step).coerceIn(0, out.length) }
        override fun nextKeyboard() {}
        override fun wantsCapital() = cap
    }

    private val f = Fake()
    private val c = Controller(f) {}
    private var now = 10_000L
    private fun keys() = Layouts.build(c.state).rows.flatten()
    private fun tap(k: Kind, gap: Long = 1000) { now += gap; c.press(keys().firstOrNull { it.kind == k } ?: Key(k), now) }
    private fun tap(s: String) = s.forEach { ch -> now += 200; c.press(keys().first { it.text == ch.toString() }, now) }

    @Test fun 半形打字() { tap("hello"); tap(Kind.SPACE); tap("ok"); assertEquals("hello ok", f.out.toString()) }

    @Test fun 全半形切換() {
        tap("a,"); tap(Kind.WIDTH); tap("ａ，。"); tap(Kind.WIDTH); tap("b.")
        assertEquals("a,ａ，。b.", f.out.toString())
    }

    @Test fun 全形只換標點() {
        c.start(Mode.ABC, Field.TEXT, fullAlnum = false)
        tap(Kind.WIDTH); tap("a，"); tap(Kind.SPACE); tap(Kind.TO_SYM1); tap("1?")
        assertEquals("a， 1?", f.out.toString())
    }

    @Test fun 密碼與網址欄位用半形_離開後恢復() {
        tap(Kind.WIDTH); assertTrue(c.state.full)
        c.start(Mode.ABC, Field.TEXT, true, secret = true); assertFalse(c.state.full)
        c.start(Mode.ABC, Field.URL, true); assertFalse(c.state.full)
        c.start(Mode.ABC, Field.TEXT, true); assertTrue(c.state.full)
    }

    @Test fun 大寫一次與鎖定() {
        tap(Kind.SHIFT); tap("Ab")
        tap(Kind.SHIFT); tap(Kind.SHIFT, 100); assertEquals(Shift.LOCK, c.state.shift); tap("CD")
        tap(Kind.SHIFT); tap("e")
        assertEquals("AbCDe", f.out.toString())
    }

    @Test fun 句首自動大寫() {
        f.cap = true; c.start(Mode.ABC, Field.TEXT, true); assertEquals(Shift.ON, c.state.shift)
        f.cap = false; tap("H"); tap("i"); assertEquals("Hi", f.out.toString())
    }

    @Test fun 自動大寫可以手動取消() {
        f.cap = true; c.start(Mode.ABC, Field.TEXT, true)
        tap(Kind.SHIFT); assertEquals(Shift.OFF, c.state.shift)
    }

    @Test fun 成對括號游標在中間() { c.type("「」"); c.type("好"); assertEquals("「好」", f.out.toString()) }

    @Test fun 符號面板翻頁() {
        c.openPanel(5)
        tap(Kind.NEXT); assertEquals(1, c.state.page)
        tap(Kind.PREV); assertEquals(0, c.state.page)
        tap(Kind.TO_ABC); assertEquals(Mode.ABC, c.state.mode)
    }

    @Test fun 每種版面都不超寬_且都回得去() {
        val states = buildList {
            for (m in Mode.entries) for (full in listOf(false, true)) for (fd in Field.entries)
                if (m != Mode.PANEL) for (g in Lang.entries) add(KeyboardState(m, g, full = full, field = fd))
            for (t in Symbols.tabs.indices) for (p in 0 until Symbols.pages(t)) add(KeyboardState(Mode.PANEL, tab = t, page = p))
        }
        for (s in states) {
            val l = Layouts.build(s)
            assertEquals(if (s.mode == Mode.ABC) 5 else 4, l.rows.size)
            for (r in l.rows) assertTrue("$s 超寬", r.sumOf { it.w.toDouble() } <= l.cols + .01)
            val all = l.rows.flatten()
            assertTrue("$s 沒有刪除鍵", all.any { it.kind == Kind.DELETE })
            assertTrue("$s 沒有確認鍵", all.any { it.kind == Kind.ENTER })
            assertTrue(all.filter { it.kind == Kind.TEXT }.all { it.text.isNotEmpty() })
        }
    }

    @Test fun 英數與符號版面和Gboard相同() {
        fun rows(m: Mode, g: Lang = Lang.ENGLISH, full: Boolean = false) = Layouts.build(KeyboardState(m, g, full = full)).rows
        fun List<Key>.str() = joinToString("") { it.text }
        assertEquals(listOf("1234567890", "qwertyuiop", "asdfghjkl", "zxcvbnm", ", ."), rows(Mode.ABC).map { it.str() })
        for (g in Lang.entries) for (full in listOf(false, true)) {
            assertEquals("符號頁一律半形", listOf("1234567890", "@#$" + "_&-+()/", "*\"':;!?", ", ."), rows(Mode.SYM1, g, full).map { it.str() })
            assertEquals(listOf(Kind.TO_ABC, Kind.TEXT, Kind.TO_CALC, Kind.SPACE, Kind.TEXT, Kind.ENTER), rows(Mode.SYM1, g, full)[3].map { it.kind })
            assertEquals("，" !in rows(Mode.SYM2, g, full).flatten().map { it.text }, true)
        }
        // 切換時底排不動：每個版面的底排都從同一個高度開始，左下角與右下角的鍵一樣寬
        for (g in Lang.entries) for (m in listOf(Mode.ABC, Mode.SYM1, Mode.SYM2, Mode.CALC)) {
            val l = Layouts.build(KeyboardState(m, g))
            assertEquals(.8f, l.top(l.rows.lastIndex), .001f); assertEquals(1f, l.top(l.rows.size), .001f)
            assertEquals(1.5f, l.rows.last().first().w); assertEquals(1.5f, l.rows.last().last().w)
        }
    }

    @Test fun 所有半形符號都打得到() {
        val reach = listOf(Mode.ABC, Mode.SYM1, Mode.SYM2).flatMap { m ->
            listOf(Shift.OFF, Shift.ON).flatMap { s -> Layouts.build(KeyboardState(m, shift = s)).rows.flatten().flatMap { listOf(it.text) + it.more } }
        }.toSet()
        for (ch in ' '..'~') assertTrue("打不出 $ch", ch.toString() in reach)
    }

    @Test fun 注音模式的符號頁也打得到所有半形符號() {
        val reach = listOf(Mode.ABC, Mode.SYM1, Mode.SYM2).flatMap { m -> Layouts.build(KeyboardState(m, Lang.ZHUYIN)).rows.flatten().flatMap { listOf(it.text) + it.more } }.toSet()
        for (ch in ' '..'~') assertTrue("打不出 $ch", ch.toString() in reach)
    }

    @Test fun 數字模式配置和Gboard相同_且固定半形() {
        for (g in Lang.entries) for (full in listOf(false, true)) {
            val rows = Layouts.build(KeyboardState(Mode.CALC, g, full = full)).rows
            assertEquals(listOf("123%", "456 ", "789", ",0=."), rows.map { r -> r.joinToString("") { it.text } })
            assertEquals(listOf("+", "-", "*", "/"), rows[0][0].more.take(4))
            assertEquals(listOf(Kind.TO_ABC, Kind.TEXT, Kind.TO_SYM1, Kind.TEXT, Kind.TEXT, Kind.TEXT, Kind.ENTER), rows[3].map { it.kind })
            for (r in rows) assertEquals(10.0, r.sumOf { it.w.toDouble() }, .01)
        }
    }

    @Test fun 注音切到數字模式再返回() {
        val c = zhuyin(); c.tap("ㄋㄧˇ"); c.tap(Kind.TO_SYM1); c.tap(Kind.TO_CALC); c.tap("12.5")
        assertEquals("你12.5", f.out.toString())
        c.tap(Kind.TO_SYM1); assertEquals(Mode.SYM1, c.state.mode); c.tap(Kind.TO_CALC); c.tap(Kind.TO_ABC)
        assertEquals(Mode.ABC to Lang.ZHUYIN, c.state.mode to c.state.lang); assertTrue(c.state.full)
    }

    // ------------------------------------------------------------ 注音

    private fun zhuyin() = Controller(f, mapOf(Lang.ZHUYIN to Composer(lazy { ZhuyinTest.lex }, UserWords(null)))) {}.apply { wantLang = Lang.ZHUYIN; start(Mode.ABC, Field.TEXT, true) }
    private fun Controller.tap(s: String) = s.forEach { ch ->
        now += 200
        press(Layouts.build(state).rows.flatten().first { if (ch == ' ') it.kind == Kind.SPACE else it.text == ch.toString() }, now)
    }
    private fun Controller.tap(k: Kind) { now += 1000; press(Layouts.build(state).rows.flatten().first { it.kind == k }, now) }

    @Test fun 注音版面和Gboard相同() {
        val rows = Layouts.build(KeyboardState(lang = Lang.ZHUYIN, full = true)).rows
        assertEquals(listOf("ㄅㄉˇˋㄓˊ˙ㄚㄞㄢ", "ㄆㄊㄍㄐㄔㄗㄧㄛㄟㄣ", "ㄇㄋㄎㄑㄕㄘㄨㄜㄠㄤ", "ㄈㄌㄏㄒㄖㄙㄩㄝㄡㄥ"), rows.take(4).map { r -> r.joinToString("") { it.text } })
        assertEquals(listOf("1234567890", "qwertyuiop", "asdfghjkl：", "zxcvbnm……！？"), rows.take(4).map { r -> r.joinToString("") { it.more[0] } })
        assertEquals(listOf(Kind.TO_SYM1, Kind.TEXT, Kind.GLOBE, Kind.SPACE, Kind.CODE, Kind.DELETE, Kind.ENTER), rows[4].map { it.kind })
        assertEquals("，" to "。", rows[4][1].let { it.text to it.more[0] }); assertEquals("ㄦ", rows[4][4].text)
        assertEquals(10.0, rows[4].sumOf { it.w.toDouble() }, .01)
    }
    @Test fun 注音組字與送出() {
        val c = zhuyin(); c.tap("ㄋㄧˇㄏㄠˇ"); assertEquals("你好", f.under); assertEquals("", f.out.toString())
        c.tap("，"); assertEquals("你好，", f.out.toString()); assertFalse(c.composing)
    }
    @Test fun 組字中的確認鍵只送字() {
        val c = zhuyin(); c.tap("ㄋㄧˇ"); c.tap(Kind.ENTER); assertEquals("你", f.out.toString()); assertEquals(0, f.enters)
        c.tap(Kind.ENTER); assertEquals(1, f.enters)
    }
    @Test fun 切換語言會先送出並各自記住全半形() {
        val c = zhuyin(); assertTrue(c.state.full); c.tap("ㄋㄧˇ"); c.tap(Kind.GLOBE)
        assertEquals("你", f.out.toString()); assertEquals(Lang.ENGLISH, c.state.lang); assertFalse(c.state.full)
        c.tap("ok"); c.tap(Kind.GLOBE); assertTrue(c.state.full)
    }
    @Test fun 注音模式的數字與空白是半形() {
        val c = zhuyin(); c.tap(Kind.TO_SYM1); c.tap("12"); c.tap(Kind.TO_ABC); c.tap(" "); assertEquals("12 ", f.out.toString())
    }
    @Test fun 密碼欄位只能用英文() {
        val c = zhuyin(); c.start(Mode.ABC, Field.TEXT, true, secret = true)
        assertEquals(Lang.ENGLISH, c.state.lang); c.tap(Kind.GLOBE); assertEquals(Lang.ENGLISH, c.state.lang)
        c.start(Mode.ABC, Field.TEXT, true); assertEquals(Lang.ZHUYIN, c.state.lang)
    }
    @Test fun 收起鍵盤時文字留下且不重複() { val c = zhuyin(); c.tap("ㄋㄧˇ"); c.abandon(); c.abandon(); assertEquals("你", f.out.toString()); assertFalse(c.composing) }
    @Test fun 刪除到空會清掉底線() { val c = zhuyin(); c.tap("ㄋ"); c.tap(Kind.DELETE); assertEquals("", f.under); assertFalse(c.composing) }
    @Test fun 點輸入框裡的字可以改選() {
        val c = zhuyin(); c.tap("ㄋㄧˇㄏㄠˇ"); c.cursorMoved(6, 6, 5, 7); assertEquals(1, c.compose.focus)
        c.cursorMoved(7, 7, 5, 7); assertTrue(c.composing)
        c.cursorMoved(0, 0, 5, 7); assertFalse(c.composing); assertEquals("你好", f.out.toString())
    }
}
