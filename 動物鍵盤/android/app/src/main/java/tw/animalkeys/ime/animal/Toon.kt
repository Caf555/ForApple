package tw.animalkeys.ime.animal

import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin

/** 可以選的動物。順序會存進設定，新增時只能加在最後。 */
enum class Species(val label: String, val create: () -> Animal) {
    CAT("貓", ::Cat),
    CHAMELEON("變色龍", ::Chameleon),
    OCTOPUS("章魚", ::Octopus),
    WOODPECKER("啄木鳥", { Bird(chick = false) }),
    CHICK("小雞", { Bird(chick = true) }),
}

/**
 * 所有動物共用的骨架：像橡皮筋的伸縮部位、被拉扯的身體、慵懶傲嬌的神情，以及畫筆工具。
 *
 * 畫法的原則：同一隻動物的各部位先一起描外框、再一起填色，接縫處才不會有線，看起來是一整隻。
 */
abstract class Toon : Animal {
    override val spot = Spot()
    override var mood = Mood.IDLE
        set(v) { if (field != v) { field = v; moodAt = clock } }
    protected var moodAt = 0L
    protected var clock = 0L

    /**
     * 會伸出去碰按鍵的部位（手、舌頭、觸手、脖子），行為像橡皮筋：
     * 彈出去 → 繃緊停住 → 放開後越縮越快 → 回到原位時輕輕抖一下。
     * [x]、[y] 是相對於休息位置的座標。
     */
    protected inner class Limb(val side: Int, private val tauOut: Float, private val slow: Float, private val rest: () -> Pair<Float, Float>) {
        var x = 0f; var y = 0f
        var tx = 0f; var ty = 0f
        /** 真正碰到的位置，特效畫在這裡 */
        var hx = 0f; var hy = 0f
        var out = false
        var hit = false
        var held = false
        private var holdUntil = 0L
        /** 開始縮回的時間與位置；-1 表示不在縮回 */
        private var backAt = -1L
        private var bx = 0f; private var by = 0f
        /** 縮到底的時間，之後抖動逐漸停下 */
        private var homeAt = -1L
        var onHit: ((Float, Float) -> Unit)? = null
        val restX get() = rest().first
        val restY get() = rest().second
        val px get() = restX + x
        val py get() = restY + y
        val length get() = hypot(x, y)
        val snapping get() = backAt >= 0
        val busy get() = out || backAt >= 0 || homeAt >= 0

        fun launch() { out = true; hit = false; held = true; backAt = -1; homeAt = -1 }

        fun step(now: Long, dt: Float) {
            if (out && hit && !held && now >= holdUntil) { out = false; backAt = now; bx = x; by = y }
            if (out) {
                val gx = tx - restX; val gy = ty - restY
                val k = 1 - exp(-dt / tauOut)
                x += (gx - x) * k
                y += (gy - y) * k
                if (!hit && hypot(gx - x, gy - y) < 9 * spot.u) {
                    hit = true
                    holdUntil = now + holdMs
                    onHit?.invoke(hx, hy)
                }
                return
            }
            if (backAt >= 0) {
                val len = hypot(bx, by) / spot.u
                val p = (now - backAt) / ((95 + len * .28f) * slow)
                if (p < 1) { val q = 1 - p.pow(2.1f); x = bx * q; y = by * q; return }
                // 彈回原位：撞到身體，整隻跟著晃
                val n = len.coerceAtLeast(1f)
                kick(-bx / spot.u / n, -by / spot.u / n, (len / 90).coerceIn(.25f, 1f))
                backAt = -1; homeAt = now
            }
            if (homeAt >= 0) {
                val t = (now - homeAt).toFloat()
                if (t > 480) { homeAt = -1; x = 0f; y = 0f; return }
                val n = hypot(bx, by).coerceAtLeast(.01f)
                val a = (n * .06f).coerceAtMost(6.5f * spot.u) * exp(-t / 55) * sin(t / 26)
                x = -bx / n * a; y = -by / n * a
                return
            }
            x = 0f; y = 0f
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
    protected var lastReach = 0L

    // ---- 身體被拉扯、彈回時的晃動（單位 dp）
    protected var swayX = 0f
    protected var swayY = 0f
    private var vx = 0f
    private var vy = 0f
    private fun kick(dx: Float, dy: Float, power: Float) { vx += dx * power * .17f; vy += dy * power * .17f }

    // ---- 神情，都會平滑變化
    /** 眼皮垂下的程度：0 全開、1 閉上 */
    protected var lid = LAZY
    /** 「哼」：別過頭去的程度 */
    protected var snub = 0f

    /** 決定用哪一隻去按。 */
    protected abstract fun choose(x: Float, y: Float): Int
    protected open fun aim(l: Limb, x: Float, y: Float) { l.tx = x; l.ty = y - 5 * spot.u; l.hx = l.tx; l.hy = l.ty }

    override fun reach(x: Float, y: Float, now: Long, onHit: (Float, Float) -> Unit) {
        clock = now
        lastReach = now
        if (abs(x - spot.cx) > 6 * spot.u) face = if (x < spot.cx) -1 else 1
        val i = choose(x, y)
        limbs.forEach { it.held = false }
        last = i
        limbs[i].let {
            // 上一下還沒碰到就被叫去下一鍵：先補上那一下的特效
            if (it.out && !it.hit) it.onHit?.invoke(it.hx, it.hy)
            aim(it, x, y)
            it.launch()
            it.onHit = onHit
        }
    }

    /** 只用眼睛瞄一下按鍵的方向，不動手。 */
    override fun glance(x: Float, now: Long) { glanceX = x; glanceUntil = now + 320 }
    private var glanceX = 0f
    private var glanceUntil = 0L

    override fun release(now: Long) = limbs.forEach { it.held = false }

    /** 沒事做多久了 */
    protected fun idleFor(now: Long) = if (mood == Mood.IDLE) now - maxOf(moodAt, lastReach) else 0L

    override fun step(now: Long, dt: Float) {
        clock = now
        limbs.forEach { it.step(now, dt) }
        val a = limbs[last]
        fun ease(tau: Float) = 1 - exp(-dt / tau)
        val seeing = a.out || now < glanceUntil
        val seen = if (a.out) a.tx else glanceX
        lookX += ((if (seeing) ((seen - spot.cx) / (120 * spot.u)).coerceIn(-1f, 1f) else 0f) - lookX) * ease(60f)
        lookY += ((if (seeing) 1f else 0f) - lookY) * ease(60f)
        lid += ((when {
            mood == Mood.BUSY -> .3f
            mood == Mood.DELETE -> .55f
            a.out -> .22f
            else -> LAZY
        }) - lid) * ease(80f)
        // 按完停手之後，得意地別過頭去
        val away = mood == Mood.CHEER || (mood == Mood.IDLE && lastReach > 0 && now - lastReach in 520..1900)
        snub += ((if (away) 1f else 0f) - snub) * ease(110f)
        // 身體是有彈性的：伸出去時被拉過去，放開後彈回來晃一晃
        var pull = 0f; var gx = 0f; var gy = 0f
        for (l in limbs) if (l.length > pull) { pull = l.length; gx = l.x; gy = l.y }
        val s = if (pull < 8 * spot.u) 0f else (pull / (150 * spot.u)).coerceAtMost(1f) * 3.4f / pull
        gx *= s; gy *= s * .7f
        var left = dt
        while (left > 0) {
            val h = minOf(left, 4f); left -= h
            vx += ((gx - swayX) * .00055f - vx * .0125f) * h; vy += ((gy - swayY) * .00055f - vy * .0125f) * h
            swayX += vx * h; swayY += vy * h
        }
    }

    override fun moving(now: Long) =
        limbs.any { it.busy } || mood == Mood.BUSY || now - moodAt < 700 || (lastReach > 0 && now - lastReach < 2400) ||
            abs(lookX) + abs(lookY) + abs(swayX) + abs(swayY) + abs(vx) + abs(vy) > .04f

    // ------------------------------------------------------------ 畫筆

    protected val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    protected val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }
    protected val path = Path()
    private val clip = Path()
    protected val r = RectF()

    protected fun stroke(c: Canvas, color: Int, w: Float, p: Path = path) { pen.color = color; pen.strokeWidth = w; c.drawPath(p, pen) }
    protected fun paint(c: Canvas, color: Int, p: Path = path) { fill.color = color; c.drawPath(p, fill) }
    protected fun dot(c: Canvas, x: Float, y: Float, rad: Float, color: Int) { fill.color = color; c.drawCircle(x, y, rad, fill) }
    protected fun oval(c: Canvas, x: Float, y: Float, rx: Float, ry: Float, color: Int) {
        r.set(x - rx, y - ry, x + rx, y + ry)
        fill.color = color
        c.drawOval(r, fill)
    }

    /** 從左上打光的立體感：亮處偏白、邊緣偏暗，疊在已經填好的形狀上。 */
    private val sheen = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(0f, 0f, 1f, intArrayOf(0x5CFFFFFF, 0x00FFFFFF, 0x00401020, 0x3C401020), floatArrayOf(0f, .5f, .58f, 1f), Shader.TileMode.CLAMP)
    }
    private val light = Matrix()
    protected fun volume(c: Canvas, x: Float, y: Float, rad: Float, p: Path = path) {
        light.setScale(rad, rad); light.postTranslate(x, y)
        sheen.shader.setLocalMatrix(light)
        c.drawPath(p, sheen)
    }

    /** 左右對稱、兩端尖的毛束或花紋。 */
    protected fun wedge(x0: Float, y0: Float, x1: Float, y1: Float, w: Float) {
        val n = hypot(x1 - x0, y1 - y0).coerceAtLeast(.01f)
        val ox = -(y1 - y0) / n * w; val oy = (x1 - x0) / n * w
        val mx = x0 + (x1 - x0) * .32f; val my = y0 + (y1 - y0) * .32f
        path.moveTo(x0, y0); path.quadTo(mx + ox, my + oy, x1, y1); path.quadTo(mx - ox, my - oy, x0, y0); path.close()
    }

    // ---- 橡皮筋：沿著中線的許多小段，每段粗細不同

    protected val bx = FloatArray(SEG + 1)
    protected val by = FloatArray(SEG + 1)
    protected val bw = FloatArray(SEG + 1)

    /** 拉得多長：0 沒拉、接近 1 拉到極限 */
    protected fun strain(len: Float) = 1 - 1 / (1 + len / (70 * spot.u))

    /**
     * 計算一條從 (sx,sy) 到 (px,py) 的橡皮筋。[base]、[tip] 是兩端的粗細；
     * 拉得越長中段越細（體積不變），[bow] 是整體彎度，[wave] 是抖動幅度（整條只有一個彎，多了會顯得刻意）。
     */
    protected fun band(sx: Float, sy: Float, px: Float, py: Float, base: Float, tip: Float, bow: Float, wave: Float, phase: Float, stretch: Float) {
        val dx = px - sx; val dy = py - sy
        val len = hypot(dx, dy).coerceAtLeast(.01f)
        val nx = -dy / len; val ny = dx / len
        val thin = 1 - .74f * stretch
        for (i in 0..SEG) {
            val k = i / SEG.toFloat()
            val o = bow * 4 * k * (1 - k) + wave * .8f * sin(k * 3.1f + phase) * sin(k * PI.toFloat())
            bx[i] = sx + dx * k + nx * o; by[i] = sy + dy * k + ny * o
            val even = base + (tip - base) * k
            // 兩端連著身體與手掌，拉不細；中段最細
            val end = maxOf((1 - k).pow(5), k.pow(7))
            bw[i] = even * (thin + (1 - .3f * stretch - thin) * end)
        }
    }

    private val strip = Path()
    private val ox = FloatArray(SEG + 1)
    private val oy = FloatArray(SEG + 1)

    /** 計算中線往旁邊 [k] 倍粗細（再加 [extra]）的那條線 */
    private fun offset(k: Float, extra: Float, from: Int, to: Int) {
        for (i in from..to) {
            val p = maxOf(i - 1, 0); val q = minOf(i + 1, SEG)
            val dx = bx[q] - bx[p]; val dy = by[q] - by[p]
            val n = hypot(dx, dy).coerceAtLeast(.001f)
            val o = bw[i] * k + extra
            ox[i] = bx[i] - dy / n * o; oy[i] = by[i] + dx / n * o
        }
    }
    /** 用圓滑曲線把 ox、oy 串起來 */
    private fun run(p: Path, from: Int, to: Int) {
        val d = if (to > from) 1 else -1
        var i = from + d
        while (i != to) { p.quadTo(ox[i], oy[i], (ox[i] + ox[i + d]) / 2, (oy[i] + oy[i + d]) / 2); i += d }
        p.lineTo(ox[to], oy[to])
    }

    /** 把整條橡皮筋當成一個平滑的形狀填色，兩端是圓的 */
    protected fun drawBand(c: Canvas, color: Int, extra: Float = 0f, from: Int = 0, to: Int = SEG) {
        strip.rewind()
        offset(.5f, extra / 2, from, to); strip.moveTo(ox[from], oy[from]); run(strip, from, to)
        offset(-.5f, -extra / 2, from, to); strip.lineTo(ox[to], oy[to]); run(strip, to, from)
        strip.close()
        fill.color = color
        c.drawPath(strip, fill)
        c.drawCircle(bx[from], by[from], (bw[from] + extra) / 2, fill)
        c.drawCircle(bx[to], by[to], (bw[to] + extra) / 2, fill)
    }

    /** 沿著橡皮筋上緣的反光 */
    protected fun gloss(c: Canvas, color: Int, at: Float = .24f, from: Int = 1, to: Int = SEG - 1) {
        offset(at * if (bx[to] < bx[from]) 1 else -1, 0f, from, to)
        strip.rewind(); strip.moveTo(ox[from], oy[from]); run(strip, from, to)
        stroke(c, color, bw[(from + to) / 2] * .17f, strip)
    }

    /** 碰到按鍵時落在鍵面上的影子 */
    protected fun contact(c: Canvas, l: Limb, size: Float) {
        if (l.out && l.hit) oval(c, l.px, l.py + 5 * spot.u, size * spot.u, size * .5f * spot.u, 0x38000000)
    }

    // ---- 神情

    protected fun blinking(now: Long) = now % 4700 < 170 || now % 11300 in 400..560

    /** 閉著的眼睛：[up] 時是得意的 ^，否則是睡著的 ⌣ */
    protected fun shutEye(c: Canvas, x: Float, y: Float, w: Float, up: Boolean, color: Int, thick: Float = 1.6f) {
        path.rewind()
        path.moveTo(x - w, if (up) y + w * .35f else y - w * .1f)
        path.quadTo(x, if (up) y - w * .75f else y + w * .85f, x + w, if (up) y + w * .35f else y - w * .1f)
        stroke(c, color, thick)
    }

    /**
     * 半睜的眼睛。[side] 是哪一邊的眼睛（-1 左、1 右），[droop] 正值是眼尾下垂的慵懶，負值是眉頭下壓的不耐煩。
     */
    protected fun eye(
        c: Canvas, x: Float, y: Float, rx: Float, ry: Float, side: Int, iris: Int, skin: Int, line: Int,
        lid: Float, droop: Float, dx: Float, dy: Float, slit: Float = .62f,
    ) {
        if (lid > .93f) return shutEye(c, x, y + ry * .2f, rx, false, line)
        r.set(x - rx, y - ry, x + rx, y + ry)
        clip.rewind(); clip.addOval(r, Path.Direction.CW)
        val top = y - ry + 2 * ry * lid
        val l = top + droop * side * -1; val rr = top + droop * side
        c.save()
        c.clipPath(clip)
        oval(c, x, y, rx, ry, 0xFFFFFBF4.toInt())
        val ix = x + dx; val iy = y + dy + ry * .12f
        oval(c, ix, iy, rx * .84f, ry * .86f, mix(iris, 0xFF2A1A10.toInt(), .42f))
        oval(c, ix, iy + ry * .12f, rx * .72f, ry * .7f, iris)
        oval(c, ix, iy + ry * .04f, rx * .84f * slit * .72f, ry * .6f, INK)
        dot(c, ix + rx * .3f, maxOf(iy - ry * .3f, top + ry * .28f), rx * .22f, WHITE)
        dot(c, ix - rx * .3f, iy + ry * .42f, rx * .11f, 0xCCFFFFFF.toInt())
        // 眼皮，以及它落在眼球上的影子
        path.rewind()
        path.moveTo(x - rx - 1, y - ry - 1); path.lineTo(x + rx + 1, y - ry - 1); path.lineTo(x + rx + 1, rr + ry * .2f)
        path.quadTo(x, top + ry * .42f, x - rx - 1, l + ry * .2f); path.close()
        paint(c, 0x40301810)
        path.rewind()
        path.moveTo(x - rx - 1, y - ry - 1); path.lineTo(x + rx + 1, y - ry - 1); path.lineTo(x + rx + 1, rr)
        path.quadTo(x, top + ry * .2f, x - rx - 1, l); path.close()
        paint(c, skin)
        c.restore()
        r.set(x - rx, y - ry, x + rx, y + ry)
        pen.color = mix(skin, line, .2f); pen.strokeWidth = .7f
        c.drawOval(r, pen)
        // 眼線：眼尾微微外翹
        path.rewind()
        path.moveTo(x - rx * 1.02f, l); path.quadTo(x, top + ry * .2f, x + rx * 1.02f, rr)
        val ex = x + side * rx * 1.02f; val ey = if (side < 0) l else rr
        path.moveTo(ex, ey); path.lineTo(ex + side * 1.5f, ey - .9f)
        stroke(c, line, 1.35f)
    }

    /** 臉紅：淡淡的粉紅加兩道斜線 */
    protected fun blush(c: Canvas, x: Float, y: Float, w: Float, amount: Float) {
        val a = (40 + 95 * amount).toInt()
        oval(c, x, y, w, w * .62f, 0xF2647A or (a shl 24))
        if (amount < .15f) return
        path.rewind()
        path.moveTo(x - w * .1f, y - w * .3f); path.lineTo(x - w * .4f, y + w * .3f)
        path.moveTo(x + w * .45f, y - w * .3f); path.lineTo(x + w * .15f, y + w * .3f)
        stroke(c, 0xE2506A or ((170 * amount).toInt() shl 24), .75f)
    }

    /** 不耐煩的青筋：漫畫裡四個角往內凹的記號 */
    protected fun vein(c: Canvas, x: Float, y: Float, now: Long) {
        val s = 3f + .4f * sin(now / 90.0).toFloat()
        c.save(); c.translate(x, y); c.rotate(12f)
        path.rewind()
        for (i in 0..3) {
            val a = if (i % 3 == 0) s else -s; val b = if (i < 2) s else -s
            path.moveTo(a * .4f, b * 1.4f); path.quadTo(a * .4f, b * .4f, a * 1.4f, b * .4f)
        }
        stroke(c, 0xFFEE5B4F.toInt(), 1.5f)
        c.restore()
    }

    /** 送出訊息時，嘴上不說但偷偷冒出的愛心 */
    protected fun heart(c: Canvas, x: Float, y: Float, s: Float, alpha: Float) {
        path.rewind()
        path.moveTo(x, y + s); path.cubicTo(x - s * 1.7f, y - s * .2f, x - s * .8f, y - s * 1.3f, x, y - s * .4f)
        path.cubicTo(x + s * .8f, y - s * 1.3f, x + s * 1.7f, y - s * .2f, x, y + s); path.close()
        paint(c, 0xF0607A or ((alpha.coerceIn(0f, 1f) * 255).toInt() shl 24))
    }

    protected fun hearts(c: Canvas, t: Long, side: Int) {
        for (i in 0..1) {
            val p = (t - 120 - i * 260) / 620f
            if (p in 0f..1f) heart(c, side * (21f + 5 * p + i * 5), -27f - 13 * p, 2.3f + p, 1.2f - p)
        }
    }

    protected fun sweat(c: Canvas, now: Long, x: Float, y: Float) {
        val p = (now % 900) / 900f
        fill.color = 0xFF7CC4EE.toInt(); fill.alpha = (235 * (1 - p * p)).toInt()
        val yy = y + 7 * p
        path.rewind()
        path.moveTo(x, yy - 3.4f); path.quadTo(x + 3f, yy + 1.4f, x, yy + 2f); path.quadTo(x - 3f, yy + 1.4f, x, yy - 3.4f)
        c.drawPath(path, fill)
        fill.alpha = 255
    }

    protected fun zzz(c: Canvas, now: Long) {
        for (i in 0..1) {
            val p = ((now + i * 1300) % 2600) / 2600f
            val s = 1.8f + 2.4f * p
            val x = -17 - 9 * p + 1.5f * sin(p * 9); val y = -28 - 14 * p
            path.rewind()
            path.moveTo(x - s, y - s); path.lineTo(x + s, y - s); path.lineTo(x - s, y + s); path.lineTo(x + s, y + s)
            stroke(c, 0x9A8674 or ((255 * sin(p * PI)).toInt() shl 24), 1.4f)
        }
    }

    protected companion object {
        const val SEG = 22
        const val LAZY = .46f
        const val WHITE = 0xFFFFFFFF.toInt()
        const val INK = 0xFF33251F.toInt()
        fun mix(a: Int, b: Int, t: Float): Int {
            fun ch(s: Int) = ((a ushr s and 255) + ((b ushr s and 255) - (a ushr s and 255)) * t).toInt() shl s
            return ch(24) or ch(16) or ch(8) or ch(0)
        }
    }
}
