package tw.animalkeys.ime.animal

import android.graphics.Canvas
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.sin

/** 章魚：八隻觸手分區負責，快打時一起出動；刪除時噴墨。 */
class Octopus : Toon() {
    override val limbs = List(8) { i -> Limb(if (i < 4) -1 else 1, 24f, 90f) { spot.cx + (i - 3.5f) * 5.4f * spot.u to spot.edge + 2 * spot.u } }
    // 快打時多停一下，讓好幾隻觸手同時留在鍵盤上
    override val holdMs get() = if (mood == Mood.BUSY) 260L else 100L
    /** 臉紅的程度 */
    private var blush = 0f

    private class Ink(val x: Float, val y: Float, val at: Long, val onHit: (Float, Float) -> Unit) { var landed = false }
    private val inks = ArrayList<Ink>()

    /** 依按鍵離自己多遠，決定由哪一隻負責；那隻正忙就找旁邊的。 */
    override fun choose(x: Float, y: Float): Int {
        val zone = (abs(x - spot.cx) / (340 * spot.u) * 8).toInt().coerceIn(0, 7)
        val want = if (face < 0) 7 - zone else zone
        return limbs.indices.minByOrNull { abs(it - want) + if (limbs[it].out) 100 else 0 }!!
    }

    override fun reach(x: Float, y: Float, now: Long, onHit: (Float, Float) -> Unit) {
        if (mood != Mood.DELETE) return super.reach(x, y, now, onHit)
        clock = now
        if (inks.size >= 6) inks.removeAt(0).let { if (!it.landed) it.onHit(it.x, it.y) }
        inks += Ink(x, y, now, onHit)
    }

    override fun step(now: Long, dt: Float) {
        super.step(now, dt)
        for (i in inks) if (!i.landed && now - i.at >= FLY) { i.landed = true; i.onHit(i.x, i.y) }
        inks.removeAll { now - it.at > FLY + FADE }
        val hot = if (mood == Mood.BUSY) 1f else 0f
        blush += (hot - blush) * (1 - exp(-dt / 260f))
    }

    override fun moving(now: Long) = super.moving(now) || inks.isNotEmpty() || blush > .03f

    // ------------------------------------------------------------ 繪製

    private val line = 0xFF6E2F55.toInt()
    private val pale = 0xFFFFDCE6.toInt()
    private val ink = 0xFF33203A.toInt()

    override fun draw(c: Canvas, now: Long) {
        val u = spot.u
        val t = now - moodAt
        val body = mix(0xFFD983B4.toInt(), 0xFFE8574F.toInt(), blush)
        val hop = when (mood) {
            Mood.CHEER -> -4f * abs(sin(t / 110.0)).toFloat() * (1 - t / 900f).coerceAtLeast(0f)
            Mood.BUSY -> .9f * sin(now / 40.0).toFloat()
            Mood.SLEEP -> 3.5f
            else -> 0f
        }
        val breath = 1 + .02f * sin(now / if (mood == Mood.SLEEP) 900.0 else 620.0).toFloat()
        // 伸出去或舉起來的觸手從身體後面出來
        fun behind(a: Limb) = out(a) || mood == Mood.CHEER
        limbs.forEachIndexed { i, a -> if (behind(a)) tentacle(c, i, a, t, body) }
        c.save()
        c.translate(spot.cx, spot.edge); c.scale(u, u)
        c.translate(0f, hop); c.scale(2 - breath, breath)
        head(c, now, body)
        c.restore()
        limbs.forEachIndexed { i, a -> if (!behind(a)) tentacle(c, i, a, t, body) }
        inks.forEach { ink(c, it, now) }
        if (mood == Mood.BUSY) steam(c, now)
        if (mood == Mood.SLEEP) zzz(c, now) else if (mood == Mood.IDLE && t > 2500) bubbles(c, now)
    }

    private fun out(a: Limb) = a.length > 12 * spot.u

    private fun head(c: Canvas, now: Long, body: Int) {
        path.rewind()
        path.moveTo(-15.5f, -4f)
        path.cubicTo(-14f, -13f, -20f, -16f, -18.5f, -27f)
        path.cubicTo(-16f, -47f, 16f, -47f, 18.5f, -27f)
        path.cubicTo(20f, -16f, 14f, -13f, 15.5f, -4f)
        path.quadTo(0f, 3f, -15.5f, -4f)
        path.close()
        shape(c, body, line)
        // 額頭的斑點與反光
        fill.color = 0x55FFFFFF
        c.drawCircle(-9f, -34f, 2.6f, fill); c.drawCircle(-12.4f, -28.4f, 1.6f, fill); c.drawCircle(-3.4f, -37f, 1.5f, fill)
        val turn = if (mood == Mood.SECRET) 0f else lookX * 2.6f
        c.save()
        c.translate(turn, lookY * 1.6f)
        oval(c, -11.4f, -12.6f, 3.2f, 2.2f, 0x77F4546A); oval(c, 11.4f, -12.6f, 3.2f, 2.2f, 0x77F4546A)
        path.rewind()
        when {
            mood == Mood.CHEER -> { shutEye(-7f, -18f, 3.6f, true); shutEye(7f, -18f, 3.6f, true); stroke(c, ink, 1.9f) }
            mood == Mood.SLEEP || mood == Mood.SECRET || blinking(now) -> { shutEye(-7f, -18f, 3.6f, false); shutEye(7f, -18f, 3.6f, false); stroke(c, ink, 1.9f) }
            else -> for (s in intArrayOf(-1, 1)) {
                val w = if (mood == Mood.BUSY || mood == Mood.DELETE) .7f else 0f
                oval(c, s * 7f, -18.5f, 4.3f + w, 5f + w, WHITE)
                oval(c, s * 7f + lookX * 1.3f, -18f + lookY * 1.5f, 2.9f, 3.6f, ink)
                dot(c, s * 7f + 1f + lookX * 1.3f, -19.6f + lookY * 1.5f, 1.1f, WHITE)
            }
        }
        // 嘴巴：平常是小小的嘟嘴，噴墨時張大
        val o = if (mood == Mood.DELETE) 3.6f else if (mood == Mood.CHEER || mood == Mood.BUSY) 2.8f else 1.9f
        blob(c, 0f, -9.6f, o, o * .9f, 0xFF7A2C4C.toInt(), line, .9f)
        c.restore()
    }

    private val xs = FloatArray(N + 1)
    private val ys = FloatArray(N + 1)

    private fun tentacle(c: Canvas, i: Int, a: Limb, t: Long, body: Int) {
        val u = spot.u
        val far = out(a)
        val col = i - 3.5f
        val sx = spot.cx + col * 3.7f * u
        val sy = spot.edge - 6 * u
        var px = a.px; var py = a.py
        val k0 = (t / 180f).coerceAtMost(1f)
        if (!far) {
            px += 1.3f * u * sin(clock / 520.0 + i).toFloat()
            py += (if (i % 2 == 0) 1.5f else 0f) * u
            if (mood == Mood.SECRET && (i == 2 || i == 5)) { // 兩隻觸手遮住眼睛
                px += ((if (i == 2) -6.5f else 6.5f) * u + spot.cx - px) * k0
                py += (spot.edge - 18 * u - py) * k0
            }
            if (mood == Mood.CHEER) {
                // 左右各四隻往外展開，越外側舉得越高
                px += (col * 3f + (if (col < 0) -8 else 8)) * u * k0
                py -= (abs(col) * 9f - 2 + 3 * sin(clock / 60.0 + i).toFloat()) * u * k0
            }
        }
        val cover = mood == Mood.SECRET && (i == 2 || i == 5)
        val dx = px - sx; val dy = py - sy
        val len = hypot(dx, dy).coerceAtLeast(.01f)
        val wave = (len * .055f).coerceAtMost(7 * u)
        val bow = (len * .12f).coerceAtMost(20 * u) * if (dx < 0) -1 else 1
        for (n in 0..N) {
            val k = n / N.toFloat()
            val w = wave * sin(k * 6.6 + clock / 150.0 + i).toFloat() * sin(k * Math.PI).toFloat() + bow * k * (1 - k) * 2
            xs[n] = sx + dx * k - dy / len * w
            ys[n] = sy + dy * k + dx / len * w
        }
        val w0 = (if (far) 8.6f else 6.4f) * u
        val w1 = (if (cover) 8.5f else 4.4f) * u
        for (pass in 0..1) {
            pen.color = if (pass == 0) line else body
            for (n in 0 until N) {
                pen.strokeWidth = w0 + (w1 - w0) * n / N + if (pass == 0) 2.6f * u else 0f
                c.drawLine(xs[n], ys[n], xs[n + 1], ys[n + 1], pen)
            }
        }
        if (far) for (n in 2 until N) dot(c, xs[n], ys[n], (1.9f - .9f * n / N) * u, pale)
        if (far) { // 貼住按鍵的吸盤
            val s = if (a.out && a.hit) 1.2f else 1f
            c.save(); c.translate(px, py); c.scale(u, u)
            blob(c, 0f, 0f, 5.4f * s, 4.8f * s, body, line)
            dot(c, 0f, 0f, 3.2f * s, pale); dot(c, 0f, 0f, 1.4f, line)
            c.restore()
        }
    }

    private fun ink(c: Canvas, i: Ink, now: Long) {
        val u = spot.u
        val p = (now - i.at) / FLY.toFloat()
        val sx = spot.cx; val sy = spot.edge - 9 * u
        if (p < 1) {
            for (n in 0..4) {
                val k = (p * 1.25f - n * .07f).coerceIn(0f, 1f)
                dot(c, sx + (i.x - sx) * k, sy + (i.y - sy) * k - 14 * u * sin(k * Math.PI).toFloat(), (4.6f - n * .7f) * u, ink)
            }
            return
        }
        val q = ((now - i.at - FLY) / FADE.toFloat()).coerceIn(0f, 1f)
        fill.color = ink
        fill.alpha = (235 * (1 - q)).toInt()
        val grow = .75f + .25f * (q * 6).coerceAtMost(1f)
        c.drawCircle(i.x, i.y, 9.5f * u * grow, fill)
        for (n in 0..6) {
            val a = n * .9
            val d = (11 + n % 3 * 3) * u * grow
            c.drawCircle(i.x + (cos(a) * d).toFloat(), i.y + (sin(a) * d * .8).toFloat(), (3.6f - n % 3) * u, fill)
        }
        fill.alpha = 255
    }

    private fun steam(c: Canvas, now: Long) {
        val u = spot.u
        for (n in 0..3) {
            val p = ((now + n * 150) % 600) / 600f
            val s = if (n % 2 == 0) -1 else 1
            fill.color = 0xFFE9E3EA.toInt(); fill.alpha = (190 * (1 - p)).toInt()
            c.drawCircle(spot.cx + s * (19 + 9 * p) * u, spot.edge - (30 + 10 * p) * u, (2 + 3 * p) * u, fill)
        }
        fill.alpha = 255
    }

    private fun bubbles(c: Canvas, now: Long) {
        val u = spot.u
        for (n in 0..2) {
            val p = ((now + n * 1300) % 3900) / 3900f
            if (p > .55f) continue
            val q = p / .55f
            pen.color = 0xFF7FC4E8.toInt(); pen.alpha = (230 * (1 - q)).toInt(); pen.strokeWidth = 1.2f * u
            c.drawCircle(spot.cx + (22 + 3 * sin(q * 9.0 + n).toFloat()) * u, spot.edge - (12 + 34 * q) * u, (1.8f + 1.8f * q) * u, pen)
        }
        pen.alpha = 255
    }

    /** 吸盤印與泡泡 */
    override fun drawTrail(c: Canvas, u: Float, alpha: Float, variant: Int) {
        val a = (alpha * 230).toInt().coerceIn(0, 255)
        pen.color = if (variant % 2 == 0) 0xFFE07FB2.toInt() else 0xFF6DB7DF.toInt()
        pen.alpha = a; pen.strokeWidth = 1.7f * u
        c.drawCircle(0f, 0f, 4.6f * u, pen)
        fill.color = pen.color; fill.alpha = a
        if (variant % 2 == 0) c.drawCircle(0f, 0f, 1.7f * u, fill) else c.drawCircle(-1.6f * u, -1.7f * u, 1.1f * u, fill)
        fill.alpha = 255; pen.alpha = 255
    }

    private companion object { const val N = 12; const val FLY = 110L; const val FADE = 380L }
}
