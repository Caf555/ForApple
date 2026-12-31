package tw.animalkeys.ime

import android.graphics.Bitmap
import android.graphics.Canvas
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import tw.animalkeys.ime.animal.*

/** 每隻動物都必須遵守的規則。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class AnimalTest {
    private var now = 1000L
    private fun make(s: Species, left: Boolean = false) = s.create().apply { spot.cx = if (left) 74f else 694f; spot.edge = 118f; spot.u = 2f }
    private fun Animal.run(ms: Int) = repeat(ms / 16) { now += 16; step(now, 16f) }

    /** 放大五倍的動作總覽，給人檢查畫工。每列一隻動物，兩種底色。 */
    @Test fun 放大檢視() {
        val w = 400; val h = 330
        val names = listOf("平常", "拉長", "繃緊", "縮回", "彈到", "別過頭", "忙", "刪除", "歡呼", "睡", "遮眼")
        for (dark in listOf(true, false)) {
            val b = Bitmap.createBitmap(w * names.size, h * Species.entries.size, Bitmap.Config.ARGB_8888); val c = Canvas(b)
            c.drawColor(if (dark) 0xFF2A2A2C.toInt() else 0xFFEDEEF4.toInt())
            Species.entries.forEachIndexed { row, s ->
                names.forEachIndexed { col, n ->
                    val a = s.create().apply { spot.cx = w * .6f; spot.edge = 235f; spot.u = 5f }
                    now += 5000; a.step(now, 16f)
                    fun tap(ms: Int) { a.reach(-900f, 420f, now) { _, _ -> }; a.run(ms) }
                    when (n) {
                        "平常" -> { a.mood = Mood.IDLE; now -= now % 4700 - 900; a.step(now, 16f) }
                        "拉長" -> tap(32); "繃緊" -> tap(160)
                        "縮回" -> { tap(200); a.release(now); a.run(176) }
                        "彈到" -> { tap(200); a.release(now); a.run(304) }
                        "別過頭" -> { tap(100); a.release(now); a.run(1100) }
                        "忙" -> { a.mood = Mood.BUSY; a.run(400); a.reach(60f, 300f, now) { _, _ -> }; a.run(96) }
                        "刪除" -> { a.mood = Mood.DELETE; a.reach(90f, 300f, now) { _, _ -> }; a.run(130) }
                        "歡呼" -> { a.mood = Mood.CHEER; a.run(450) }
                        "睡" -> { a.mood = Mood.SLEEP; a.run(900) }
                        else -> { a.mood = Mood.SECRET; a.run(500) }
                    }
                    c.save(); c.clipRect(w * col, h * row, w * (col + 1), h * (row + 1)); c.translate((w * col).toFloat(), (h * row).toFloat())
                    c.drawRect(0f, 235f, w.toFloat(), h.toFloat(), android.graphics.Paint().apply { color = if (dark) 0xFF47464A.toInt() else -1 })
                    a.draw(c, now); c.restore()
                }
            }
            java.io.File("build/shots").mkdirs()
            java.io.File("build/shots/70_big_${if (dark) "dark" else "light"}.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    /** 設定環境變數 FRAMES=資料夾 時，輸出伸出與彈回的逐格動畫（每格 16 毫秒），用來檢查動態。 */
    @Test fun 逐格動畫() {
        val dir = java.io.File(System.getenv("FRAMES") ?: return).apply { mkdirs() }
        val w = 760; val h = 200; val u = 2f
        val zoo = Species.entries.map { it.create().apply { spot.cx = 660f; spot.edge = 100f; spot.u = u } }
        now += 100_000
        val gray = android.graphics.Paint().apply { color = 0xFF47464A.toInt() }
        for (f in 0 until 150) {
            now += 16
            val b = Bitmap.createBitmap(w, h * zoo.size, Bitmap.Config.ARGB_8888); val c = Canvas(b); c.drawColor(0xFF2A2A2C.toInt())
            zoo.forEachIndexed { i, a ->
                if (f == 15) a.reach(90f, 165f, now) { _, _ -> }
                if (f == 24) a.release(now)
                if (f == 70) a.reach(500f, 165f, now) { _, _ -> }
                if (f == 76) a.release(now)
                a.step(now, 16f)
                c.save(); c.translate(0f, (h * i).toFloat()); c.clipRect(0, 0, w, h)
                c.drawRect(0f, 104f, w.toFloat(), h - 8f, gray); a.draw(c, now); c.restore()
            }
            java.io.File(dir, "%03d.png".format(f)).outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    @Test fun 每個角落都碰得到_又快又準_而且只算一次() {
        for (s in Species.entries) for (left in listOf(false, true)) for (m in listOf(Mood.IDLE, Mood.BUSY, Mood.DELETE)) {
            val a = make(s, left); a.mood = m; var worst = 0L
            for (x in 20..748 step 91) for (y in 160..620 step 115) {
                var n = 0; var at = 0L; val t = now
                a.reach(x.toFloat(), y.toFloat(), now) { hx, hy ->
                    n++; at = now - t
                    assertTrue("$s $m 偏離按鍵 ($x,$y)→($hx,$hy)", kotlin.math.abs(hx - x) < 4 && kotlin.math.abs(hy - y) < 14)
                }
                a.run(160); a.release(now); a.run(800)
                assertEquals("$s $m 特效次數 ($x,$y)", 1, n); worst = maxOf(worst, at)
            }
            println("$s $m 最慢 ${worst}ms 碰到"); assertTrue("$s 太慢", worst <= 160)
            a.mood = Mood.IDLE; a.run(3000); assertFalse("$s 沒有回到休息狀態", a.moving(now))
        }
    }

    @Test fun 連續快打不漏掉任何一下() {
        for (s in Species.entries) for (m in listOf(Mood.BUSY, Mood.DELETE)) {
            val a = make(s); a.mood = m; var n = 0
            repeat(60) { a.reach(30f + it * 97 % 700, 160f + it * 61 % 440, now) { _, _ -> n++ }; a.run(32) }
            a.release(now); a.run(1500)
            assertEquals("$s $m", 60, n)
        }
    }

    @Test fun 畫得夠快() {
        val b = Bitmap.createBitmap(768, 640, Bitmap.Config.ARGB_8888); val c = Canvas(b)
        for (s in Species.entries) {
            val a = make(s); a.mood = Mood.BUSY
            fun round(): Long { val t = System.nanoTime(); repeat(120) { if (it % 6 == 0) a.reach(30f + it * 97 % 700, 160f + it * 61 % 440, now) { _, _ -> }; now += 16; a.step(now, 16f); a.draw(c, now) }; return (System.nanoTime() - t) / 120_000 }
            round(); val us = round()
            println("$s 每張 ${us}µs"); assertTrue("$s 畫一張要 $us µs", us < 8000)
        }
    }
}
