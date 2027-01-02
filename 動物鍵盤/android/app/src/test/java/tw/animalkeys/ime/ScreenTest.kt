package tw.animalkeys.ime

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import tw.animalkeys.ime.animal.Species
import tw.animalkeys.ime.core.*
import tw.animalkeys.ime.zhuyin.*
import java.io.File

/** 用真正的繪圖引擎畫出鍵盤，存成 PNG 供人檢查，同時驗證觸控。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "zh-rTW-w384dp-h800dp-xhdpi")
class ScreenTest : KeyboardView.Host, CandidateView.Host {
    private var now = 100_000L
    private val typed = StringBuilder()
    private val sink = object : Sink {
        override fun commit(text: String) { typed.append(text) }
        override fun compose(text: String) {}
        override fun finishCompose() {}
        override fun commitPair(open: String, close: String) { typed.append(open + close) }
        override fun delete() { if (typed.isNotEmpty()) typed.deleteCharAt(typed.length - 1) }
        override fun enter() {}
        override fun moveCursor(step: Int) { typed.append(if (step > 0) "→" else "←") }
        override fun nextKeyboard() {}
        override fun wantsCapital() = false
    }
    private lateinit var root: KeyboardRoot
    private val ctl = Controller(sink, mapOf(Lang.ZHUYIN to Composer(lazy { ZhuyinTest.lex }, UserWords(null)), Lang.CANGJIE to CangjieTest.composer())) { refresh() }
    private fun refresh() { if (::root.isInitialized) root.show(ctl.state, ctl.compose) }

    override fun onKey(key: Key) { if (key.kind == Kind.ENTER) root.animals.cheer(); ctl.press(key, now) }
    override fun onText(text: String) = ctl.type(text)
    override fun onTool(tool: Tool) { if (tool == Tool.KAOMOJI) ctl.openPanel(6) else typed.append("<$tool>") }
    override fun onTab(index: Int) = ctl.openPanel(index)
    override fun onMoveCursor(step: Int) = ctl.moveCursor(step)
    override fun onCandidate(index: Int, x: Float, y: Float) { root.animals.press(x, y, false, true); root.animals.release(); ctl.pick(index) }
    override fun onSegment(index: Int) = ctl.focus(index)
    override fun onDismiss() = ctl.dismissSuggestions()
    override fun onGlobeLong() {}
    override fun onTouchKey(kind: Kind, x: Float, y: Float) = root.animals.press(x, y, kind == Kind.DELETE, kind == Kind.DELETE)
    override fun onReleaseAll() = root.animals.release()
    override fun onPopupChanged() = root.popupChanged()

    private lateinit var prefs: Prefs
    private fun open(enter: String = "傳送", secret: Boolean = false, setup: Prefs.() -> Unit = {}) {
        val a = Robolectric.buildActivity(Activity::class.java).setup().get()
        prefs = Prefs(a).apply(setup)
        root = KeyboardRoot(a, this, this) { now }
        a.setContentView(root, ViewGroup.LayoutParams(-1, -2))
        root.apply(prefs, enter, secret)
        root.show(ctl.state, ctl.compose)
        lay()
    }

    private fun lay() {
        val w = root.resources.displayMetrics.widthPixels
        root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, 0))
        root.layout(0, 0, w, root.measuredHeight)
    }

    private fun frame(ms: Int): Bitmap {
        lay()
        val b = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        repeat((ms / 16).coerceAtLeast(1)) { now += 16; b.eraseColor(0); root.draw(Canvas(b)) }
        return b
    }

    private fun shot(name: String, ms: Int = 16) {
        val f = File("build/shots/$name.png"); f.parentFile!!.mkdirs()
        f.outputStream().use { frame(ms).compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun touch(action: Int, x: Float, y: Float) {
        val e = MotionEvent.obtain(now, now, action, x, y, 0)
        root.dispatchTouchEvent(e); e.recycle()
    }

    /** 找到按鍵的中心：依版面重新計算，不依賴內部變數。 */
    private fun at(match: (Key) -> Boolean): Pair<Float, Float> {
        val d = root.resources.displayMetrics.density
        val l = Layouts.build(ctl.state)
        val u = (root.width - 4 * d) / l.cols
        l.rows.forEachIndexed { r, row ->
            var x = 2 * d + (l.cols - row.sumOf { it.w.toDouble() }.toFloat()) * u / 2
            for (k in row) { if (match(k)) return x + k.w * u / 2 to (root.keys.rowTop(r) + root.keys.rowTop(r + 1)) / 2; x += k.w * u }
        }
        error("找不到按鍵")
    }

    private fun down(s: String) = at { it.text == s }.let { (x, y) -> touch(MotionEvent.ACTION_DOWN, x, y) }
    private fun up(s: String) = at { it.text == s }.let { (x, y) -> touch(MotionEvent.ACTION_UP, x, y) }
    private fun tap(s: String, ms: Int = 64) { down(s); frame(ms); up(s); frame(48) }

    @Test fun 畫面截圖() {
        open()
        shot("01_idle", 600)
        down("g"); shot("02_reach", 96); up("g"); shot("03_after", 400)
        for (ch in "helloworldcat") tap(ch.toString(), 48)
        down("a"); shot("04_busy", 80); up("a")
        at { it.kind == Kind.DELETE }.let { (x, y) -> touch(MotionEvent.ACTION_DOWN, x, y); shot("05_delete", 160); touch(MotionEvent.ACTION_UP, x, y) }
        frame(1500)
        at { it.kind == Kind.ENTER }.let { (x, y) -> touch(MotionEvent.ACTION_DOWN, x, y); frame(48); touch(MotionEvent.ACTION_UP, x, y); shot("06_cheer", 280) }
        frame(18000); shot("07_sleep")
    }

    /** 每隻動物的主要動作各拍一張。 */
    @Test fun 每隻動物的動作() {
        for (s in Species.entries) for (left in listOf(false, true)) {
            val n = "6${s.ordinal}${if (left) "L" else ""}"
            open { animal = s.ordinal; animalLeft = left; theme = if (left) 1 else 2 }
            assertEquals(s, root.animals.species)
            shot("${n}_0idle", 600)
            down("a"); shot("${n}_1reach", 96); up("a"); frame(700)
            if (left) continue
            down("o"); shot("${n}_2near", 96); up("o")
            for (ch in "helloworldcat") tap(ch.toString(), 32)
            down("d"); shot("${n}_3busy", 64); up("d"); frame(1500)
            at { it.kind == Kind.DELETE }.let { (x, y) -> touch(MotionEvent.ACTION_DOWN, x, y); shot("${n}_4delete", 144); touch(MotionEvent.ACTION_UP, x, y) }
            shot("${n}_5deleted", 48); frame(1500)
            root.animals.cheer(); shot("${n}_6cheer", 300)
            now += 16000; shot("${n}_7sleep", 900)
            open(secret = true) { theme = 2 }; shot("${n}_8secret", 400)
        }
    }

    @Test fun 每隻動物在密碼欄位都不會動() {
        for (s in Species.entries) {
            open(secret = true) { animal = s.ordinal }
            val top = (root.keys.stripH + 10 * root.resources.displayMetrics.density).toInt()
            fun area(b: Bitmap) = Bitmap.createBitmap(b, 0, top, b.width, b.height - top)
            val before = area(frame(400))
            for (k in "qpm") { down("$k"); assertTrue("$s 透露了按鍵", before.sameAs(area(frame(64)))); up("$k") }
            root.animals.cheer(); assertTrue(before.sameAs(area(frame(64))))
        }
    }

    @Test fun 工具列可以換動物_關閉特效時不顯示() {
        open(); val d = root.resources.displayMetrics.density
        click(51 * d * 1.5f, 29 * d); assertEquals("<ANIMAL>", typed.toString())
        typed.clear(); open { effects = Effects.OFF }
        for (i in 0..4) click(64 * d * (i + .5f), 29 * d)
        assertFalse(typed.toString(), "ANIMAL" in typed)
    }

    @Test fun 切換版面時鍵盤高度不變() {
        open(); val h = root.measuredHeight
        for (g in Lang.entries) { ctl.wantLang = g; ctl.start(Mode.ABC, Field.TEXT, true)
            for (k in listOf(Kind.TO_SYM1, Kind.TO_SYM2, Kind.TO_CALC, Kind.TO_PANEL, Kind.TO_ABC)) { ctl.press(Key(k), now); lay(); assertEquals("$g $k", h, root.measuredHeight) } }
        open { theme = 2 }
        ctl.wantLang = Lang.ENGLISH; ctl.start(Mode.ABC, Field.TEXT, true); shot("80_en", 200)
        ctl.press(Key(Kind.TO_SYM1), now); shot("81_sym", 200); ctl.press(Key(Kind.TO_CALC), now); shot("82_calc", 200)
        ctl.wantLang = Lang.ZHUYIN; ctl.start(Mode.ABC, Field.TEXT, true); ctl.press(Key(Kind.TO_SYM1), now); shot("83_sym_zh", 200)
    }

    @Test fun 動物跟隨的頻率() {
        fun reaches(p: Pace): Int {
            open { pace = p; theme = 2 }; var n = 0
            val top = root.keys.rowTop(2).toInt(); val bottom = root.keys.rowTop(4).toInt()
            repeat(40) {
                // 直接跳過等待的時間，只畫需要的動物圖層
                fun steps(k: Int) { val layer = Canvas(Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)); repeat(k) { now += 16; root.animals.draw(layer) } }
                now += 1500; steps(2); down("s"); steps(7)
                // 手伸到時會蓋住 s 鍵正中央
                val layer = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888); root.animals.draw(Canvas(layer))
                if ((top until bottom).any { y -> layer.getPixel(at { it.text == "s" }.first.toInt(), y) ushr 24 > 200 }) n++
                up("s"); steps(20)
            }
            return n
        }
        assertEquals(40, reaches(Pace.ALWAYS))
        val some = reaches(Pace.SOMETIMES); assertTrue("偶爾：40 下動了 $some 下", some in 5..10)
        assertEquals(0, reaches(Pace.REST)); shot("84_rest", 300)
    }

    @Test fun 隨機動物只在重新打開時更換() {
        open { animal = Prefs.RANDOM }
        val first = root.animals.species
        repeat(20) { root.apply(prefs, "", false); assertEquals(first, root.animals.species) }
        val seen = List(60) { root.reroll = true; root.apply(prefs, "", false); root.animals.species }.toSet()
        assertEquals(Species.entries.toSet(), seen)
    }

    @Test fun 其他畫面() {
        open(secret = true); shot("08_secret", 500)
        val before = frame(16); down("q"); val after = frame(100); up("q")
        // 貓會呼吸、擺尾巴，所以只比對按鍵區
        val top = (root.keys.stripH + 10 * root.resources.displayMetrics.density).toInt()
        fun area(b: Bitmap) = Bitmap.createBitmap(b, 0, top, b.width, b.height - top)
        assertTrue("密碼欄位按鍵後，按鍵區不該有任何變化", area(before).sameAs(area(after)))
        open(enter = "") { theme = 2 }
        ctl.press(Key(Kind.WIDTH), now); down("ｋ"); shot("09_dark_full", 96); up("ｋ")
        ctl.press(Key(Kind.GLOBE), now); frame(16); down("，"); ShadowLooper.idleMainLooper(400, java.util.concurrent.TimeUnit.MILLISECONDS); shot("10_popup", 200); up("，")
        open { theme = 1; animalLeft = true }
        ctl.press(Key(Kind.WIDTH), now)
        ctl.press(Key(Kind.TO_SYM1), now); shot("11_sym1", 300)
        ctl.press(Key(Kind.TO_SYM2), now); shot("12_sym2", 300)
        for (i in Symbols.tabs.indices) { ctl.openPanel(i); shot("13_panel$i", 300) }
        ctl.start(Mode.NUMBER, Field.TEXT, true); shot("14_number", 300)
    }

    private fun click(x: Float, y: Float) { touch(MotionEvent.ACTION_DOWN, x, y); touch(MotionEvent.ACTION_UP, x, y) }

    @Test fun 注音畫面() {
        ctl.wantLang = Lang.ZHUYIN; ctl.start(Mode.ABC, Field.TEXT, true)
        open { theme = 2 }; val d = root.resources.displayMetrics.density
        shot("30_zhuyin", 400)
        for (ch in "ㄐㄧㄣㄊㄧㄢㄊㄧㄢㄑㄧˋㄏㄣˇㄏㄠ") tap(ch.toString(), 32); shot("30b_typing")
        down("ˇ"); shot("31_compose", 96); up("ˇ")
        frame(1500); click(100 * d, 8 * d); assertTrue(ctl.compose.focus >= 0); shot("32_focus", 200)
        click(root.width - 90 * d, 40 * d); shot("33_expanded", 200); assertTrue(root.candidates.expanded)
        click(root.width - 90 * d, 40 * d); ctl.press(Key(Kind.ENTER), now); shot("34_suggest", 200)
        assertEquals("今天天氣很好", typed.toString())
        open { theme = 1; animalLeft = true }
        ctl.dismissSuggestions(); for (ch in "ㄕˋ") tap(ch.toString(), 32); shot("35_dark", 800)
        ctl.flush(); ctl.dismissSuggestions(); ctl.press(Key(Kind.TO_SYM1), now); shot("36_sym_zh", 400)
        open { theme = 2 }; shot("37_sym_zh_dark", 400)
        ctl.press(Key(Kind.TO_CALC), now); shot("38_calc", 400); down("5"); shot("39_calc_press", 96); up("5")
        open { theme = 1 }; shot("40_calc_light", 400)
    }

    @Test fun 倉頡畫面() {
        ctl.wantLang = Lang.CANGJIE; ctl.start(Mode.ABC, Field.TEXT, true)
        open(enter = "") { theme = 2 }; shot("50_cangjie", 400)
        for (ch in "人戈日") tap(ch.toString(), 48)
        down("口"); shot("51_cangjie_typing", 96); up("口"); at { it.kind == Kind.SPACE }.let { (x, y) -> click(x, y) }
        assertEquals("倉", typed.toString()); shot("52_cangjie_suggest", 900)
        ctl.dismissSuggestions(); for (ch in "日重一") tap(ch.toString(), 48); shot("53_cangjie_wild", 900)
        ctl.press(Key(Kind.DELETE), now); ctl.press(Key(Kind.DELETE), now); ctl.press(Key(Kind.DELETE), now); frame(16)
        val n = typed.length
        down("，"); ShadowLooper.idleMainLooper(500, java.util.concurrent.TimeUnit.MILLISECONDS); frame(16)
        assertEquals(Mode.PANEL, ctl.state.mode); assertEquals("長按不該打出逗號", n, typed.length)
        root.keys.cancelTouches(); ctl.press(Key(Kind.TO_ABC), now); ctl.press(Key(Kind.SHIFT), now); shot("54_cangjie_shift", 300)
        open { theme = 1; animalLeft = true }; ctl.press(Key(Kind.SHIFT), now); ctl.configure(Lang.entries.toSet(), true); shot("55_quick_light", 300)
    }

    @Test fun 數字模式的符號條可以點也可以捲() {
        open(); ctl.press(Key(Kind.TO_CALC), now); frame(16)
        val d = root.resources.displayMetrics.density
        val h = (root.keys.rowTop(3) - root.keys.rowTop(0) - 6 * d) / 4.4f
        val x = 25 * d; val top = root.keys.stripH + 3 * d
        for (i in 0..3) click(x, top + h * (i + .5f))
        assertEquals("+-*/", typed.toString())
        touch(MotionEvent.ACTION_DOWN, x, top + h * 3.5f); touch(MotionEvent.ACTION_MOVE, x, top + h * 1.5f); touch(MotionEvent.ACTION_UP, x, top + h * 1.5f)
        assertEquals("捲動時不該打出字", "+-*/", typed.toString())
        click(x, top + h * 2.5f); assertEquals("+-*/(", typed.toString())
        click(x, top + h * 3.5f); assertEquals("+-*/()", typed.toString())
        for (n in "1204567890=.,%") tap(n.toString())
        assertEquals("+-*/()1204567890=.,%", typed.toString())
    }

    @Test fun 觸控校正會把偏左偏下的落點修回來() {
        open { fixX = 3; fixY = 5 }; val d = root.resources.displayMetrics.density
        val (x, y) = at { it.text == "h" }; val half = (root.width / 10) / 2f; val hh = (root.keys.rowTop(1) - root.keys.rowTop(0)) / 2
        click(x - half - 2 * d, y); assertEquals("稍微偏左仍算 h", "h", typed.toString())
        click(x, y + hh + 4 * d); assertEquals("稍微偏下仍算 h", "hh", typed.toString())
        click(x - half - 5 * d, y); assertEquals("真的按到 g 還是 g", "hhg", typed.toString())
        // 四個角落與最邊緣都還是按得到
        typed.clear(); click(1f, root.keys.stripH + 1); click(root.width - 1f, root.keys.stripH + 1); assertEquals("10", typed.toString())
        val n = typed.length; at { it.text == "." }.let { (px, _) -> click(px, root.height - 2f) }; assertEquals("10.", typed.toString()); assertEquals(n + 1, typed.length)
    }

    /** 字偏離按鍵中心會讓人按到隔壁，所以直接量畫出來的像素。 */
    @Test fun 按鍵上的字要在正中央() {
        for ((lang, chars) in listOf(Lang.ZHUYIN to "ㄅㄉㄓㄚㄢㄊㄔㄇㄎㄘㄈㄖㄙˇˋˊ˙", Lang.CANGJIE to "田水口山日木大中金女月")) {
            ctl.wantLang = lang; ctl.start(Mode.ABC, Field.TEXT, true)
            open { theme = 2; effects = Effects.OFF }; val d = root.resources.displayMetrics.density
            val b = frame(16)
            for (ch in chars) {
                val (cx, cy) = at { it.text == "$ch" }
                var x0 = 9999; var x1 = 0; var y0 = 9999; var y1 = 0
                // 只看中央一塊，避開右上角的小字（所以不選角落是 g、y 這種有尾巴的鍵）
                for (y in (cy - 10.5f * d).toInt()..(cy + 18 * d).toInt()) for (x in (cx - 11 * d).toInt()..(cx + 11 * d).toInt())
                    if (b.getPixel(x, y) and 0xFF > 0xA0) { x0 = minOf(x0, x); x1 = maxOf(x1, x); y0 = minOf(y0, y); y1 = maxOf(y1, y) }
                val dx = ((x0 + x1) / 2f - cx) / d; val dy = ((y0 + y1) / 2f - cy) / d
                println("置中 $ch 左右 %.1f 上下 %.1f 高 %.1f".format(dx, dy, (y1 - y0) / d))
                assertTrue("$ch 上下偏了 $dy", kotlin.math.abs(dy) <= 1.5f); assertTrue("$ch 左右偏了 $dx", kotlin.math.abs(dx) <= 1.5f)
            }
        }
    }

    @Test fun 候選字可以滑動且不會誤觸() {
        ctl.wantLang = Lang.ZHUYIN; ctl.start(Mode.ABC, Field.TEXT, true); open(); val d = root.resources.displayMetrics.density
        for (ch in "ㄕˋ") tap(ch.toString())
        touch(MotionEvent.ACTION_DOWN, 200 * d, 40 * d)
        for (i in 1..8) touch(MotionEvent.ACTION_MOVE, (200 - i * 20) * d, 40 * d)
        touch(MotionEvent.ACTION_UP, 40 * d, 40 * d)
        assertEquals("", typed.toString()); assertTrue(ctl.composing)
        click(20 * d, 40 * d); assertEquals(1, typed.length); assertNotEquals("是", typed.toString())
    }

    @Test fun 觸控行為() {
        open()
        tap("h"); tap("i"); assertEquals("hi", typed.toString())
        // 長按輸入角落符號
        down("q"); ShadowLooper.idleMainLooper(400, java.util.concurrent.TimeUnit.MILLISECONDS); up("q")
        assertEquals("hi%", typed.toString())
        // 空白鍵滑動移動游標，不會多打空白
        val (x, y) = at { it.kind == Kind.SPACE }
        val d = root.resources.displayMetrics.density
        touch(MotionEvent.ACTION_DOWN, x, y); touch(MotionEvent.ACTION_MOVE, x + 22 * d, y)
        touch(MotionEvent.ACTION_MOVE, x + 47 * d, y); touch(MotionEvent.ACTION_UP, x + 47 * d, y)
        assertEquals("hi%→→", typed.toString())
        // 長按刪除會連續刪
        val (dx, dy) = at { it.kind == Kind.DELETE }
        touch(MotionEvent.ACTION_DOWN, dx, dy)
        repeat(20) { ShadowLooper.idleMainLooper(75, java.util.concurrent.TimeUnit.MILLISECONDS) }
        touch(MotionEvent.ACTION_UP, dx, dy)
        assertEquals("", typed.toString())
        // 邊緣也按得到（A 左側的空隙算 A）
        touch(MotionEvent.ACTION_DOWN, 1f, (root.keys.rowTop(2) + root.keys.rowTop(3)) / 2); touch(MotionEvent.ACTION_UP, 1f, 0f)
        assertEquals("a", typed.toString())
    }

    @Test fun 兩手快打順序不亂() {
        open()
        val (x1, y1) = at { it.text == "t" }; val (x2, y2) = at { it.text == "o" }
        val p = Array(2) { i -> MotionEvent.PointerProperties().apply { id = i } }
        val c = arrayOf(MotionEvent.PointerCoords().apply { x = x1; y = y1 }, MotionEvent.PointerCoords().apply { x = x2; y = y2 })
        fun send(a: Int, n: Int) = MotionEvent.obtain(now, now, a, n, p, c, 0, 0, 1f, 1f, 0, 0, 0, 0).let { root.dispatchTouchEvent(it); it.recycle() }
        send(MotionEvent.ACTION_DOWN, 1)
        send(MotionEvent.ACTION_POINTER_DOWN or (1 shl 8), 2)
        send(MotionEvent.ACTION_POINTER_UP or (1 shl 8), 2)
        send(MotionEvent.ACTION_UP, 1)
        assertEquals("to", typed.toString())
    }

    @Test fun 設定頁() {
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val v = (a.findViewById<ViewGroup>(android.R.id.content)).getChildAt(0) as ViewGroup
        val w = a.resources.displayMetrics.widthPixels
        val box = v.getChildAt(0)
        box.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), 0); box.layout(0, 0, w, box.measuredHeight)
        val b = Bitmap.createBitmap(w, box.measuredHeight, Bitmap.Config.ARGB_8888)
        b.eraseColor(Palette.light.bg); box.draw(Canvas(b))
        File("build/shots").mkdirs()
        File("build/shots/20_settings.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
