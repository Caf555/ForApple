package tw.animalkeys.ime.animal

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.sin

/** 可以選的動物。順序會存進設定，新增時只能加在最後。 */
enum class Species(val label: String, val create: () -> Animal) {
    CAT("貓", ::Cat),
    CHAMELEON("變色龍", ::Chameleon),
    OCTOPUS("章魚", ::Octopus),
    WOODPECKER("啄木鳥", { Bird(chick = false) }),
    CHICK("小雞", { Bird(chick = true) }),
}

/** 所有動物共用的骨架：伸縮的「手」、視線、畫筆，以及冒汗、打呼。 */
abstract class Toon : Animal {
    override val spot = Spot()
    override var mood = Mood.IDLE
        set(v) { if (field != v) { field = v; moodAt = clock } }
    protected var moodAt = 0L
    protected var clock = 0L

    /** 會伸出去碰按鍵的部位（手、舌頭、觸手、脖子）。[x]、[y] 是相對於休息位置的座標。 */
    protected inner class Limb(val side: Int, private val tauOut: Float, private val tauBack: Float, private val rest: () -> Pair<Float, Float>) {
        var x = 0f; var y = 0f
        var tx = 0f; var ty = 0f
        /** 真正碰到的位置，特效畫在這裡 */
        var hx = 0f; var hy = 0f
        var out = false
        var hit = false
        var held = false
        private var holdUntil = 0L
        var onHit: ((Float, Float) -> Unit)? = null
        val restX get() = rest().first
        val restY get() = rest().second
        val px get() = restX + x
        val py get() = restY + y
        val length get() = hypot(x, y)

        fun step(now: Long, dt: Float) {
            if (out && hit && !held && now >= holdUntil) out = false
            val gx = if (out) tx - restX else 0f
            val gy = if (out) ty - restY else 0f
            // 伸出很快、收回慢一點，看起來像彈簧
            val k = 1 - exp(-dt / if (out) tauOut else tauBack)
            x += (gx - x) * k
            y += (gy - y) * k
            if (out && !hit && hypot(gx - x, gy - y) < 9 * spot.u) {
                hit = true
                holdUntil = now + holdMs
                onHit?.invoke(hx, hy)
            }
        }
    }

    protected abstract val limbs: List<Limb>
    protected var last = 0
    protected var lookX = 0f
    protected var lookY = 0f
    /** 碰到按鍵後停留多久 */
    protected open val holdMs get() = 90L
    /** 目前面向哪一邊：-1 左、1 右 */
    protected var face = 0
        get() = if (field != 0) field else if (spot.cx > 150 * spot.u) -1 else 1

    /** 決定用哪一隻去按。 */
    protected abstract fun choose(x: Float, y: Float): Int
    protected open fun aim(l: Limb, x: Float, y: Float) { l.tx = x; l.ty = y - 5 * spot.u; l.hx = l.tx; l.hy = l.ty }

    override fun reach(x: Float, y: Float, now: Long, onHit: (Float, Float) -> Unit) {
        clock = now
        if (abs(x - spot.cx) > 6 * spot.u) face = if (x < spot.cx) -1 else 1
        val i = choose(x, y)
        limbs.forEach { it.held = false }
        last = i
        limbs[i].let {
            // 上一下還沒碰到就被叫去下一鍵：先補上那一下的特效
            if (it.out && !it.hit) it.onHit?.invoke(it.hx, it.hy)
            aim(it, x, y)
            it.out = true; it.hit = false; it.held = true
            it.onHit = onHit
        }
    }

    override fun release(now: Long) = limbs.forEach { it.held = false }

    override fun step(now: Long, dt: Float) {
        clock = now
        limbs.forEach { it.step(now, dt) }
        val a = limbs[last]
        val gx = if (a.out) ((a.tx - spot.cx) / (120 * spot.u)).coerceIn(-1f, 1f) else 0f
        val gy = if (a.out) 1f else 0f
        val k = 1 - exp(-dt / 60f)
        lookX += (gx - lookX) * k
        lookY += (gy - lookY) * k
    }

    override fun moving(now: Long) =
        limbs.any { it.out || it.length > .6f * spot.u } || mood == Mood.BUSY ||
            now - moodAt < 700 || abs(lookX) + abs(lookY) > .03f

    // ------------------------------------------------------------ 繪製工具

    protected val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    protected val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }
    protected val path = Path()
    protected val r = RectF()

    protected fun stroke(c: Canvas, color: Int, w: Float) {
        pen.color = color; pen.strokeWidth = w
        c.drawPath(path, pen)
    }

    protected fun dot(c: Canvas, x: Float, y: Float, rad: Float, color: Int) { fill.color = color; c.drawCircle(x, y, rad, fill) }

    protected fun oval(c: Canvas, x: Float, y: Float, rx: Float, ry: Float, color: Int) {
        r.set(x - rx, y - ry, x + rx, y + ry)
        fill.color = color
        c.drawOval(r, fill)
    }

    /** 先描外框再填色 */
    protected fun shape(c: Canvas, color: Int, line: Int, w: Float = 2.6f) { stroke(c, line, w); fill.color = color; c.drawPath(path, fill) }

    protected fun blob(c: Canvas, x: Float, y: Float, rx: Float, ry: Float, color: Int, line: Int, w: Float = 1.3f) {
        oval(c, x, y, rx + w, ry + w, line); oval(c, x, y, rx, ry, color)
    }

    /** 閉著的眼睛：[up] 時是開心的 ^，否則是睡著的 ⌣ */
    protected fun shutEye(x: Float, y: Float, w: Float, up: Boolean) {
        path.moveTo(x - w, if (up) y + w * .5f else y - w * .3f)
        path.quadTo(x, if (up) y - w * 1.1f else y + w * .8f, x + w, if (up) y + w * .5f else y - w * .3f)
    }

    protected fun blinking(now: Long) = now % 3400 < 130 || now % 7900 in 300..420

    protected fun sweat(c: Canvas, now: Long) {
        val u = spot.u
        for (i in 0..2) {
            val p = ((now + i * 210) % 620) / 620f
            val s = if (i % 2 == 0) -1 else 1
            val x = spot.cx + s * (19 + 9 * p) * u
            val y = spot.edge - (36 + 9 * sin(p * PI).toFloat() - 7 * p) * u
            fill.color = 0xFF58B4E8.toInt()
            fill.alpha = (255 * (1 - p)).toInt()
            path.rewind()
            path.moveTo(x, y - 3.6f * u)
            path.quadTo(x + 3.4f * u, y + 1.6f * u, x, y + 2.2f * u)
            path.quadTo(x - 3.4f * u, y + 1.6f * u, x, y - 3.6f * u)
            c.drawPath(path, fill)
        }
        fill.alpha = 255
    }

    protected fun zzz(c: Canvas, now: Long) {
        val u = spot.u
        for (i in 0..1) {
            val p = ((now + i * 1100) % 2200) / 2200f
            val s = (2f + 2.6f * p) * u
            val x = spot.cx - (17 + 9 * p) * u
            val y = spot.edge - (27 + 15 * p) * u
            path.rewind()
            path.moveTo(x - s, y - s); path.lineTo(x + s, y - s); path.lineTo(x - s, y + s); path.lineTo(x + s, y + s)
            pen.color = 0xFF9A8674.toInt(); pen.strokeWidth = 1.6f * u
            pen.alpha = (255 * sin(p * PI)).toInt()
            c.drawPath(path, pen)
        }
        pen.alpha = 255
    }

    protected companion object {
        const val WHITE = 0xFFFFFFFF.toInt()
        fun mix(a: Int, b: Int, t: Float): Int {
            fun ch(s: Int) = ((a ushr s and 255) + ((b ushr s and 255) - (a ushr s and 255)) * t).toInt() shl s
            return ch(24) or ch(16) or ch(8) or ch(0)
        }
    }
}
