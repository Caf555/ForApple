package tw.animalkeys.ime.animal

import android.graphics.Canvas
import android.graphics.Path
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.sin

/** 章魚：軟趴趴地癱在鍵盤上，八隻觸手分區負責，快打時一起出動；刪除時噴墨。 */
class Octopus : Toon() {
    override val limbs = List(8) { i -> Limb(if (i < 4) -1 else 1, 24f, 1.35f) { spot.cx + (i - 3.5f) * 6.6f * spot.u to spot.edge + (if (i % 2 == 0) 3.4f else 1.4f) * spot.u } }
    // 快打時多停一下，讓好幾隻觸手同時留在鍵盤上
    override val holdMs get() = if (mood == Mood.BUSY) 260L else 100L
    /** 惱火變紅的程度 */
    private var heat = 0f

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
        clock = now; lastReach = now
        if (inks.size >= 6) inks.removeAt(0).let { if (!it.landed) it.onHit(it.x, it.y) }
        inks += Ink(x, y, now, onHit)
    }

    override fun step(now: Long, dt: Float) {
        super.step(now, dt)
        for (i in inks) if (!i.landed && now - i.at >= FLY) { i.landed = true; i.onHit(i.x, i.y) }
        inks.removeAll { now - it.at > FLY + FADE }
        heat += ((if (mood == Mood.BUSY) 1f else 0f) - heat) * (1 - exp(-dt / 260f))
    }

    override fun moving(now: Long) = super.moving(now) || inks.isNotEmpty() || heat > .03f

    // ------------------------------------------------------------ 繪製

    private val pale = 0xFFFFE1E8.toInt()
    private val ink = 0xFF3A2743.toInt()
    private val headShape = Path()

    override fun draw(c: Canvas, now: Long) {
        val u = spot.u
        val t = now - moodAt
        val body = mix(0xFFE394BE.toInt(), 0xFFEE7467.toInt(), heat)
        val line = mix(0xFF9A4A78.toInt(), 0xFF9A3434.toInt(), heat)
        val shade = mix(body, line, .22f)
        for (i in inks) splash(c, i, now)
        // 伸出去的觸手在最後面，連著身體的那一端會被頭蓋住
        for (i in ORDER) if (away(limbs[i])) { layout(i, t); contact(c, limbs[i], 7f); tentacle(c, i, body, line, 0); tentacle(c, i, body, line, 1) }
        // 收著的觸手和頭先一起描邊，再由後往前填色，整隻融成一體
        for (i in ORDER) if (!away(limbs[i])) { layout(i, t); drawBand(c, line, 1.9f * u) }
        c.save(); c.translate(spot.cx, spot.edge); c.scale(u, u)
        pose(c, now, t); shapeHead(now); stroke(c, line, 1.9f, headShape)
        c.restore()
        for (i in ORDER) if (!away(limbs[i])) {
            layout(i, t)
            drawBand(c, if (i % 2 == 0) shade else body)
            gloss(c, mix(if (i % 2 == 0) shade else body, WHITE, .32f), .2f, 6, SEG - 2)
        }
        c.save(); c.translate(spot.cx, spot.edge); c.scale(u, u)
        c.save(); pose(c, now, t); head(c, now, t, body, line); c.restore()
        if (mood == Mood.CHEER) hearts(c, t, -1)
        if (mood == Mood.SLEEP) zzz(c, now) else if (idleFor(now) > 3000) bubbles(c, now)
        c.restore()
        // 遮住眼睛的兩隻要蓋在臉上
        if (mood == Mood.SECRET) for (i in intArrayOf(2, 5)) { layout(i, t); drawBand(c, line, 1.9f * u); drawBand(c, body); for (n in 12 until SEG step 3) dot(c, bx[n], by[n], .9f * u, pale) }
    }

    private fun away(a: Limb) = a.length > 12 * spot.u

    private fun pose(c: Canvas, now: Long, t: Long) {
        val flop = sin(now / 1500.0).toFloat()
        val drop = when (mood) { Mood.SLEEP -> 4f; Mood.BUSY -> .5f * sin(now / 45.0).toFloat(); else -> 1.2f }
        val b = .018f * sin(now / if (mood == Mood.SLEEP) 1200.0 else 850.0).toFloat() + swayY * .014f
        c.translate(swayX, drop + swayY)
        c.rotate(3f + flop * 1.8f + swayX * 1.6f - snub * 6 * face)
        c.scale(1 - b, 1 + b)
    }

    /** 圓頂往一邊歪，像沒力氣撐住。 */
    private fun shapeHead(now: Long) {
        val f = 1.2f * sin(now / 1500.0 - .6).toFloat() + swayX * .5f
        headShape.rewind()
        headShape.moveTo(-15f, -4f)
        headShape.cubicTo(-14f, -12f, -20.6f, -15f, -19f, -26f)
        headShape.cubicTo(-17f + f, -45f, 14f + f, -47f, 18.6f, -28f)
        headShape.cubicTo(20.6f, -16f, 13.6f, -12f, 15f, -4f)
        headShape.quadTo(0f, 1.5f, -15f, -4f)
        headShape.close()
    }

    private fun head(c: Canvas, now: Long, t: Long, body: Int, line: Int) {
        shapeHead(now)
        paint(c, body, headShape)
        // 皮膚的斑點
        for (i in SPOTS.indices step 3) oval(c, SPOTS[i], SPOTS[i + 1], SPOTS[i + 2], SPOTS[i + 2] * .75f, mix(body, line, .2f))
        volume(c, -6f, -29f, 38f, headShape)
        oval(c, -8.6f, -35f, 3.6f, 2.2f, 0x80FFFFFF.toInt()); dot(c, -12.8f, -30.6f, 1.1f, 0x80FFFFFF.toInt())
        c.save()
        c.translate(lookX * 2.6f - face * snub * 3.4f, lookY * 1.6f - snub * 1.4f)
        blush(c, -11.6f, -11.6f, 3f, maxOf(snub, heat * .5f)); blush(c, 11.6f, -11.6f, 3f, maxOf(snub, heat * .5f))
        val cross = mood == Mood.BUSY || mood == Mood.DELETE
        for (s in intArrayOf(-1, 1)) {
            val x = s * 7.2f; val y = -18f
            when {
                snub > .55f -> shutEye(c, x, y, 3.9f, true, ink)
                mood == Mood.SLEEP || mood == Mood.SECRET || blinking(now) -> shutEye(c, x, y, 3.9f, false, ink)
                else -> eye(c, x, y, 4.5f, 5f, s, 0xFF7E6BC4.toInt(), mix(body, line, .16f), line, (lid + snub * .8f).coerceAtMost(1f), if (cross) -1.4f else .7f, lookX * 1.4f, lookY * 1.3f, .85f)
            }
        }
        if (mood == Mood.DELETE) { oval(c, 0f, -9f, 3.9f, 3.5f, line); oval(c, 0f, -8.8f, 2.9f, 2.6f, 0xFF6B2742.toInt()) }
        else { // 賭氣的嘟嘴
            val p = snub * .6f
            path.rewind(); path.moveTo(-2.7f - p, -8f); path.quadTo(-.6f, -11f - p, 2.7f, -8.6f)
            stroke(c, line, 1.15f)
            path.rewind(); path.moveTo(-1f, -6.5f); path.lineTo(1.2f, -6.6f); stroke(c, mix(body, line, .55f), .8f)
        }
        c.restore()
        if (mood == Mood.BUSY) vein(c, 21f, -40f, now)
    }

    /** 算出第 [i] 隻觸手的形狀，存在共用的橡皮筋陣列裡。 */
    private fun layout(i: Int, t: Long) {
        val u = spot.u
        val a = limbs[i]
        val col = i - 3.5f
        val sx = spot.cx + (col * 3.3f + swayX) * u
        val sy = spot.edge + (-8 + swayY) * u
        var px = a.px; var py = a.py
        var st = strain(a.length)
        var tip = 4f
        var curl = 0f
        if (!away(a)) {
            st = 0f
            // 癱在鍵盤邊緣，尾端懶懶地往外捲
            px += (1.2f * sin(clock / 900.0 + i * 1.7).toFloat()) * u
            curl = (if (col < 0) 2.6f else -2.6f) * u
            val k = (t / 220f).coerceAtMost(1f)
            if (mood == Mood.SECRET && (i == 2 || i == 5)) {
                val s = if (i == 2) -1 else 1
                px += (spot.cx + s * 7.4f * u - px) * k; py += (spot.edge - 17 * u - py) * k; tip = 9f; curl = s * 5 * u * k
            } else if (mood == Mood.CHEER && (i == 7 || i == 0)) { // 只抬最外側的，隨便晃兩下
                val s = if (i == 0) -1 else 1
                px += (s * 8f + 2.6f * sin(t / 90.0 + i).toFloat()) * u * k; py -= (if (i == 7) 27 else 13) * u * k; curl = s * 6 * u * k
            }
        }
        val len = hypot(px - sx, py - sy)
        val wave = when {
            !away(a) -> 0f
            a.snapping -> len * .06f
            else -> (len * .035f).coerceAtMost(5 * u)
        }
        band(sx, sy, px, py, (if (away(a)) 11f else 8.6f) * u, tip * 1.25f * u, if (away(a)) (len * .1f).coerceAtMost(17 * u) * (if (px < sx) -1 else 1) else curl, wave, clock / (if (a.snapping) 26f else 170f) + i, st)
    }

    private fun tentacle(c: Canvas, i: Int, body: Int, line: Int, pass: Int) {
        val u = spot.u
        val a = limbs[i]
        val st = strain(a.length)
        val skin = mix(body, 0xFFFFC9D6.toInt(), st * .55f)
        val sq = if (a.out && a.hit) 1.25f else if (a.snapping) .85f else 1f
        val x = bx[SEG]; val y = by[SEG]
        if (pass == 0) { oval(c, x, y, 6.6f * sq * u, 6f / sq * u, line); drawBand(c, line, 1.9f * u); return }
        drawBand(c, skin)
        gloss(c, mix(skin, WHITE, .4f), .26f)
        // 吸盤排在下緣；觸手拉長時間距跟著拉開
        for (n in 3 until SEG - 1 step 2) {
            val dx = bx[n + 1] - bx[n]; val dy = by[n + 1] - by[n]
            val m = hypot(dx, dy).coerceAtLeast(.01f) * if (dx < 0) -1 else 1
            dot(c, bx[n] - dy / m * bw[n] * .2f, by[n] + dx / m * bw[n] * .2f, bw[n] * .2f, pale)
        }
        oval(c, x, y, 5.7f * sq * u, 5.1f / sq * u, skin)
        oval(c, x, y, 3.8f * sq * u, 3.3f / sq * u, pale); oval(c, x, y, 1.7f * sq * u, 1.4f / sq * u, mix(skin, line, .6f))
    }

    private fun splash(c: Canvas, i: Ink, now: Long) {
        val u = spot.u
        val p = (now - i.at) / FLY.toFloat()
        val sx = spot.cx; val sy = spot.edge - 9 * u
        if (p < 1) {
            for (n in 0..5) {
                val k = (p * 1.3f - n * .06f).coerceIn(0f, 1f)
                dot(c, sx + (i.x - sx) * k, sy + (i.y - sy) * k - 14 * u * sin(k * Math.PI).toFloat(), (4.8f - n * .65f) * u, ink)
            }
            return
        }
        val q = ((now - i.at - FLY) / FADE.toFloat()).coerceIn(0f, 1f)
        fill.color = ink
        fill.alpha = (225 * (1 - q)).toInt()
        val grow = .7f + .3f * (q * 6).coerceAtMost(1f)
        path.rewind()
        for (n in 0..16) { // 不規則的墨漬邊緣
            val a = n * Math.PI * 2 / 16
            val d = (10 + 3.2f * sin(n * 2.4 + i.x).toFloat() + if (n % 4 == 1) 4 else 0) * u * grow
            val x = i.x + (cos(a) * d).toFloat(); val y = i.y + (sin(a) * d * .8).toFloat()
            if (n == 0) path.moveTo(x, y) else { val b = a - Math.PI / 16; path.quadTo(i.x + (cos(b) * d * 1.05).toFloat(), i.y + (sin(b) * d * .84).toFloat(), x, y) }
        }
        c.drawPath(path, fill)
        for (n in 0..3) c.drawCircle(i.x + (cos(n * 1.7 + 1) * 17 * grow).toFloat() * u, i.y + (sin(n * 1.7 + 1) * 13 * grow).toFloat() * u, (2f - n * .3f) * u, fill)
        fill.alpha = 255
    }

    private fun bubbles(c: Canvas, now: Long) {
        for (n in 0..2) {
            val p = ((now + n * 1700) % 5100) / 5100f
            if (p > .55f) continue
            val q = p / .55f
            val x = -21 - 3 * sin(q * 9.0 + n).toFloat(); val y = -12 - 32 * q; val s = 1.6f + 1.8f * q
            pen.color = 0x7FC4E8 or ((220 * (1 - q)).toInt() shl 24); pen.strokeWidth = .9f
            c.drawCircle(x, y, s, pen)
            dot(c, x - s * .35f, y - s * .35f, s * .22f, 0xFFFFFF or ((200 * (1 - q)).toInt() shl 24))
        }
    }

    /** 吸盤印與泡泡 */
    override fun drawTrail(c: Canvas, u: Float, alpha: Float, variant: Int) {
        val a = (alpha * 230).toInt().coerceIn(0, 255)
        pen.color = if (variant % 2 == 0) 0xFFE07FB2.toInt() else 0xFF6DB7DF.toInt()
        pen.alpha = a; pen.strokeWidth = 1.5f * u
        c.drawCircle(0f, 0f, 4.6f * u, pen)
        fill.color = pen.color; fill.alpha = a
        if (variant % 2 == 0) c.drawCircle(0f, 0f, 1.7f * u, fill) else c.drawCircle(-1.6f * u, -1.7f * u, 1.1f * u, fill)
        fill.alpha = 255; pen.alpha = 255
    }

    private companion object {
        const val FLY = 110L; const val FADE = 380L
        /** 由後往前：外側與偶數的在後面 */
        val ORDER = intArrayOf(0, 6, 2, 4, 7, 1, 5, 3)
        val SPOTS = floatArrayOf(9f, -35f, 2.2f, 13f, -30f, 1.4f, 5f, -38f, 1.2f, -14.4f, -22f, 1.2f)
    }
}
