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
