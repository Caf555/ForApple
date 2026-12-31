package tw.animalkeys.ime.animal

import android.graphics.Canvas
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/** 啄木鳥與小雞：伸長脖子用嘴啄按鍵。兩者共用動作，只有外觀與掉落物不同。 */
class Bird(private val chick: Boolean) : Toon() {
    override val limbs = listOf(Limb(0, 18f, 58f) { spot.cx to spot.edge - 28 * spot.u })
    override val holdMs get() = 70L
    private val beak = if (chick) 17f else 24f
    /** 最近幾個頭的位置，快打時畫成殘影 */
    private val ghosts = ArrayDeque<FloatArray>()

    override fun choose(x: Float, y: Float) = 0

    /** 頭停在嘴尖剛好碰到按鍵的位置。 */
    override fun aim(l: Limb, x: Float, y: Float) {
        val dx = x - l.restX; val dy = y - l.restY
        val n = hypot(dx, dy).coerceAtLeast(1f)
        l.hx = x; l.hy = y
        l.tx = x - dx / n * beak * spot.u; l.ty = y - dy / n * beak * spot.u
    }

    override fun step(now: Long, dt: Float) {
        super.step(now, dt)
        if (mood == Mood.BUSY) { ghosts.addLast(floatArrayOf(limbs[0].px, limbs[0].py)); if (ghosts.size > 4) ghosts.removeFirst() } else ghosts.clear()
    }

    // ------------------------------------------------------------ 繪製

    private val main = if (chick) 0xFFFFD452.toInt() else 0xFF4C5C8C.toInt()
    private val wing = if (chick) 0xFFF6BD38.toInt() else 0xFF3A4770.toInt()
    private val belly = if (chick) 0xFFFFE795.toInt() else 0xFFF7EBDD.toInt()
    private val line = if (chick) 0xFF9A6418.toInt() else 0xFF262E4C.toInt()
    private val bill = if (chick) 0xFFF08A32.toInt() else 0xFFE3B455.toInt()
    private val ink = 0xFF2A2320.toInt()
    private val red = 0xFFE24B3F.toInt()

    override fun draw(c: Canvas, now: Long) {
        val u = spot.u
        val t = now - moodAt
        val a = limbs[0]
        val hop = when (mood) {
            Mood.CHEER -> -4f * abs(sin(t / 110.0)).toFloat() * (1 - t / 900f).coerceAtLeast(0f)
            Mood.BUSY -> .8f * sin(now / 40.0).toFloat()
            else -> .4f * sin(now / 900.0).toFloat()
        }
        // 頭的位置與角度：平常平視，伸出去時嘴尖對準按鍵
        val ext = (a.length / (38 * u)).coerceIn(0f, 1f)
        var hx = a.px; var hy = a.py + hop * u * (1 - ext)
        var ang = Math.toDegrees(atan2(a.y.toDouble(), abs(a.x).toDouble())).toFloat() * ext
        if (ext < .05f) when {
            mood == Mood.SLEEP -> { hy += 6 * u; ang = 26f }
            mood == Mood.IDLE && t > 3000 -> when ((now - moodAt) % 8000) {
                in 3000..3900 -> ang = -17f // 歪頭看
                in 5200..6800 -> { hy += 5 * u; hx += face * 2 * u; ang = 62f + 7 * sin(now / 60.0).toFloat() } // 理毛
            }
        }
        if (mood == Mood.DELETE && a.out && a.hit) { // 快速連啄
            val j = 4.5f * u * sin(now / 13.0).toFloat()
            val n = a.length.coerceAtLeast(1f)
            hx += a.x / n * j; hy += a.y / n * j
            chips(c, a.hx, a.hy, now)
        }
        for ((i, g) in ghosts.withIndex()) {
            fill.color = main; fill.alpha = 26 + i * 18
            c.drawCircle(g[0], g[1], 10 * u, fill)
        }
        fill.alpha = 255
        // 脖子伸長時從身體後面出來，平常則接在身體前面
        if (ext > .4f) neck(c, hx, hy, hop)
        c.save()
        c.translate(spot.cx, spot.edge); c.scale(u, u)
        body(c, now, hop)
        c.restore()
        if (ext <= .4f) neck(c, hx, hy, hop)
        c.save()
        c.translate(hx, hy); c.scale(u * face, u); c.rotate(ang)
        head(c, now, t)
        c.restore()

        c.save()
        c.translate(spot.cx, spot.edge); c.scale(u, u)
        if (mood == Mood.SECRET) { // 用翅膀遮住眼睛
            val k = (t / 180f).coerceAtMost(1f)
            wing(c, face * (13f - 8 * k), -12f - 17 * k, 5.8f + 2.6f * k, 9f, face * 24f)
        }
        c.restore()
        if (mood == Mood.BUSY) stars(c, now)
        if (mood == Mood.SLEEP) zzz(c, now)
    }

    private fun body(c: Canvas, now: Long, hop: Float) {
        // 尾巴
        path.rewind()
        path.moveTo(-face * 8f, -10f); path.lineTo(-face * 25f, -13f); path.lineTo(-face * 23f, -6.5f); path.lineTo(-face * 8f, -2f); path.close()
        if (!chick) shape(c, wing, line)
        c.save()
        c.translate(0f, hop)
        blob(c, 0f, -9.5f, 14f, 12.5f, main, line)
        oval(c, face * 2.5f, -7.6f, 9f, 9.4f, belly)
        if (!chick) for (i in 0..2) oval(c, face * 2.5f + (i - 1) * 4.4f, -6f + i % 2 * 3f, .9f, 1.6f, 0xFFC9B49C.toInt())
        for (s in intArrayOf(-1, 1)) {
            if (mood == Mood.SECRET && s == face) continue
            if (mood == Mood.CHEER) wing(c, s * 17f, -17f, 5.4f, 9.5f, s * (62f + 28 * sin(now / 45.0).toFloat()))
            else wing(c, s * 12.6f, -9.4f, 5.2f, 9.2f, s * -10f + if (mood == Mood.BUSY) s * 9 * sin(now / 50.0).toFloat() else 0f)
        }
        c.restore()
        // 抓住鍵盤邊緣的腳
        path.rewind()
        for (s in intArrayOf(-1, 1)) for (k in -1..1) { path.moveTo(s * 5.4f, 1f); path.lineTo(s * 5.4f + k * 2.6f, 4.2f) }
        stroke(c, line, 2.9f); stroke(c, bill, 1.6f)
    }

    private fun wing(c: Canvas, x: Float, y: Float, w: Float, h: Float, deg: Float) {
        c.save(); c.translate(x, y); c.rotate(deg)
        blob(c, 0f, 0f, w, h, wing, line)
        path.rewind()
        path.moveTo(-w * .4f, h * .2f); path.lineTo(-w * .2f, h * .62f); path.moveTo(w * .3f, h * .1f); path.lineTo(w * .3f, h * .56f)
        stroke(c, if (chick) 0xFFFFE795.toInt() else 0xFFE8EAF4.toInt(), 1.5f)
        c.restore()
    }

    private fun neck(c: Canvas, hx: Float, hy: Float, hop: Float) {
        val u = spot.u
        val sx = spot.cx; val sy = spot.edge + (hop - 14) * u
        val len = hypot(hx - sx, hy - sy)
        val thin = (1 - len / (620 * u)).coerceIn(.62f, 1f)
        path.rewind()
        path.moveTo(sx, sy)
        val bow = (len * .1f).coerceAtMost(18 * u)
        path.quadTo((sx + hx) / 2, (sy + hy) / 2 - bow * .7f, hx, hy)
        stroke(c, line, 13.4f * u * thin); stroke(c, main, 10.8f * u * thin)
        // 脖子前側的淺色條紋
        if (len > 30 * u) stroke(c, belly, 3f * u * thin)
    }

    /** 朝右畫；朝左時由外面翻轉。 */
    private fun head(c: Canvas, now: Long, t: Long) {
        if (chick) { // 三根呆毛
            path.rewind()
            path.moveTo(-1f, -9f); path.quadTo(-2f, -14f, -6f, -15.5f)
            path.moveTo(0f, -9f); path.quadTo(0f, -15f, 1f, -17f)
            path.moveTo(1f, -9f); path.quadTo(4f, -14f, 6.5f, -14f)
            stroke(c, line, 3f); stroke(c, main, 1.5f)
        } else { // 紅色冠羽
            path.rewind()
            path.moveTo(5f, -9f); path.quadTo(0f, -17.5f, -8f, -16.5f); path.lineTo(-6.6f, -13f)
            path.lineTo(-14f, -11.4f); path.lineTo(-10.6f, -8f); path.lineTo(-14.6f, -3.6f); path.lineTo(-8f, -2f); path.close()
            shape(c, red, line)
        }
        // 嘴：張開時分成上下兩片
        val open = if (mood == Mood.CHEER) 3f else 0f
        val b = beak
        path.rewind(); path.moveTo(7f, 1f); path.lineTo(b - 2, 1f + open); path.lineTo(7f, 5.2f + open); path.close()
        shape(c, mix(bill, line, .22f), line, 2f)
        path.rewind(); path.moveTo(7f, -3.6f); path.quadTo(b - 7, -3f, b, .8f - open); path.lineTo(7f, 1.6f); path.close()
        shape(c, bill, line, 2f)
        blob(c, 0f, 0f, 10.6f, 10.2f, main, line)
        if (chick) oval(c, 5.6f, 4.4f, 2.4f, 1.7f, 0x88F4746A.toInt()) else {
            oval(c, 3f, .8f, 7.2f, 7f, belly)
            path.rewind(); path.moveTo(1f, 7.4f); path.quadTo(5f, 6f, 9f, 3.4f)
            stroke(c, red, 2.4f)
        }
        val ex = 3.6f; val ey = -2.2f
        path.rewind()
        when {
            mood == Mood.CHEER -> { shutEye(ex, ey, 3f, true); stroke(c, ink, 1.9f) }
            mood == Mood.SLEEP || mood == Mood.SECRET || blinking(now) -> { shutEye(ex, ey, 3f, false); stroke(c, ink, 1.9f) }
            mood == Mood.DELETE -> { path.moveTo(ex - 2.6f, ey - 2.6f); path.lineTo(ex + 2.2f, ey); path.lineTo(ex - 2.6f, ey + 2.6f); stroke(c, ink, 1.9f) }
            else -> {
                val w = if (mood == Mood.BUSY) .7f else 0f
                dot(c, ex, ey, 3.9f + w, WHITE); dot(c, ex + .7f, ey + .3f, 2.7f, ink); dot(c, ex + 1.5f, ey - .8f, 1f, WHITE)
            }
        }
    }

    private fun star(c: Canvas, x: Float, y: Float, s: Float) {
        path.rewind()
        for (i in 0 until 10) {
            val a = i * Math.PI / 5 - Math.PI / 2
            val q = if (i % 2 == 0) s else s * .46f
            val px = x + (cos(a) * q).toFloat(); val py = y + (sin(a) * q).toFloat()
            if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
        }
        path.close()
        fill.color = 0xFFF5C33B.toInt(); c.drawPath(path, fill)
    }

    private fun stars(c: Canvas, now: Long) {
        val u = spot.u
        for (i in 0..2) {
            val a = now / 170.0 + i * 2.094
            star(c, spot.cx + (cos(a) * 21).toFloat() * u, spot.edge + (-37 + sin(a).toFloat() * 4.5f) * u, (3.4f + sin(a).toFloat() * .7f) * u)
        }
    }

    /** 飛散的木屑（小雞是蛋殼碎片） */
    private fun chips(c: Canvas, x: Float, y: Float, now: Long) {
        val u = spot.u
        for (i in 0..6) {
            val p = ((now + i * 43) % 300) / 300f
            val a = -Math.PI * (.12 + .76 * i / 6)
            val d = (6 + 20 * p) * u
            fill.color = if (chick) 0xFFFFF6E3.toInt() else if (i % 2 == 0) 0xFFC98F55.toInt() else 0xFFE3B982.toInt()
            fill.alpha = (255 * (1 - p)).toInt()
            c.save(); c.translate(x + (cos(a) * d).toFloat(), y + (sin(a) * d).toFloat() + 16 * u * p * p); c.rotate(i * 47f + p * 200)
            r.set(-2.8f * u, -1.3f * u, 2.8f * u, 1.3f * u); c.drawRect(r, fill)
            c.restore()
        }
        fill.alpha = 255
    }

    /** 啄木鳥掉羽毛與木屑；小雞掉蛋殼與黃絨毛 */
    override fun drawTrail(c: Canvas, u: Float, alpha: Float, variant: Int) {
        val a = (alpha * 235).toInt().coerceIn(0, 255)
        path.rewind()
        if (variant % 3 == 0) {
            if (chick) { // 鋸齒邊的蛋殼
                path.moveTo(-5f * u, 0f); path.lineTo(-3f * u, -2.4f * u); path.lineTo(-1f * u, .2f * u); path.lineTo(1.2f * u, -2.4f * u)
                path.lineTo(3f * u, .2f * u); path.lineTo(5f * u, -1.6f * u); path.cubicTo(5f * u, 6f * u, -5f * u, 6f * u, -5f * u, 0f)
                pen.color = 0xFFC9A46A.toInt(); pen.alpha = a; pen.strokeWidth = 1.3f * u; c.drawPath(path, pen)
                fill.color = 0xFFFFF6E3.toInt()
            } else {
                path.addRect(-4f * u, -1.5f * u, 4f * u, 1.5f * u, android.graphics.Path.Direction.CW)
                fill.color = 0xFFC98F55.toInt()
            }
            fill.alpha = a; c.drawPath(path, fill)
        } else {
            path.moveTo(0f, -7f * u); path.quadTo(5f * u, -1f * u, 0f, 5f * u); path.quadTo(-5f * u, -1f * u, 0f, -7f * u)
            fill.color = if (chick) 0xFFFFCB3D.toInt() else if (variant % 3 == 1) red else 0xFF7287C4.toInt()
            fill.alpha = a; c.drawPath(path, fill)
            pen.color = WHITE; pen.alpha = a * 3 / 4; pen.strokeWidth = .9f * u
            c.drawLine(0f, -4f * u, 0f, 7f * u, pen)
        }
        fill.alpha = 255; pen.alpha = 255
    }
}
