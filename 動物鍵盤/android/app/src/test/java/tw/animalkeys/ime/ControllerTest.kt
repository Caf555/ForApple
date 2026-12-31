package tw.animalkeys.ime

import org.junit.Assert.*
import org.junit.Test
import tw.animalkeys.ime.core.*

class ControllerTest {
    private class Fake : Sink {
        val out = StringBuilder(); var pos = 0; var cap = false; var enters = 0
        override fun commit(text: String) { out.insert(pos, text); pos += text.length }
        override fun commitPair(open: String, close: String) { commit(open); out.insert(pos, close) }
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
    private fun tap(k: Kind, gap: Long = 1000) { now += gap; c.press(keys().first { it.kind == k }, now) }
    private fun tap(s: String) = s.forEach { ch -> now += 200; c.press(keys().first { it.text == ch.toString() }, now) }

    @Test fun 半形打字() { tap("hello"); tap(Kind.SPACE); tap("ok"); assertEquals("hello ok", f.out.toString()) }

    @Test fun 全半形切換() {
        tap("a,"); tap(Kind.WIDTH); tap("ａ，。"); tap(Kind.WIDTH); tap("b.")
        assertEquals("a,ａ，。b.", f.out.toString())
    }

    @Test fun 全形只換標點() {
        c.start(Mode.ABC, Field.TEXT, fullAlnum = false)
        tap(Kind.WIDTH); tap("a，"); tap(Kind.SPACE); tap(Kind.TO_SYM1); tap("1？")
        assertEquals("a， 1？", f.out.toString())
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
                if (m != Mode.PANEL) add(KeyboardState(m, full = full, field = fd))
            for (t in Symbols.tabs.indices) for (p in 0 until Symbols.pages(t)) add(KeyboardState(Mode.PANEL, tab = t, page = p))
        }
        for (s in states) {
            val l = Layouts.build(s)
            assertEquals(4, l.rows.size)
            for (r in l.rows) assertTrue("$s 超寬", r.sumOf { it.w.toDouble() } <= l.cols + .01)
            val all = l.rows.flatten()
            assertTrue("$s 沒有刪除鍵", all.any { it.kind == Kind.DELETE })
            assertTrue("$s 沒有確認鍵", all.any { it.kind == Kind.ENTER })
            assertTrue(all.filter { it.kind == Kind.TEXT }.all { it.text.isNotEmpty() })
        }
    }

    @Test fun 所有半形符號都打得到() {
        val reach = listOf(Mode.ABC, Mode.SYM1, Mode.SYM2).flatMap { m ->
            listOf(Shift.OFF, Shift.ON).flatMap { s -> Layouts.build(KeyboardState(m, s)).rows.flatten().flatMap { listOf(it.text) + it.more } }
        }.toSet()
        for (ch in ' '..'~') assertTrue("打不出 $ch", ch.toString() in reach)
    }
}
