package tw.animalkeys.ime.animal

import android.graphics.Canvas
import android.graphics.Path
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/** 啄木鳥與小雞：脖子像橡皮筋一樣伸長去啄按鍵，啄完就抬高下巴。兩者共用動作，只有外觀與掉落物不同。 */
class Bird(private val chick: Boolean) : Toon() {
    override val limbs = listOf(Limb(0, 18f, .95f) { spot.cx to spot.edge - 28 * spot.u })
    override val holdMs get() = 70L
    private val beak = if (chick) 16.5f else 23f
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

    private val main = if (chick) 0xFFFFDB6B.toInt() else 0xFF5F70A6.toInt()
    private val wing = if (chick) 0xFFF8C853.toInt() else 0xFF4A588A.toInt()
    private val belly = if (chick) 0xFFFFF0B8.toInt() else 0xFFFAF0E4.toInt()
    private val line = if (chick) 0xFFB57A24.toInt() else 0xFF323D66.toInt()
    private val bill = if (chick) 0xFFF59B4A.toInt() else 0xFFEBC06A.toInt()
    private val red = 0xFFE9604F.toInt()
    private val skullShape = Path()
    private val bodyShape = Path()

    override fun draw(c: Canvas, now: Long) {
        val u = spot.u
        val t = now - moodAt
        val a = limbs[0]
        val idle = idleFor(now) % 13000
        val breath = .4f * sin(now / 1100.0).toFloat()

        // 頭的位置與角度：平常下巴微抬，伸出去時嘴尖對準按鍵
        val ext = (a.length / (38 * u)).coerceIn(0f, 1f)
        var hx = a.px + swayX * u * (1 - ext); var hy = a.py + (breath + swayY + if (mood == Mood.BUSY) .6f * sin(now / 45.0).toFloat() else 0f) * u * (1 - ext)
        var ang = Math.toDegrees(atan2(a.y.toDouble(), abs(a.x).toDouble())).toFloat() * ext + (-7f - snub * 13 + swayX * face * 1.4f) * (1 - ext)
        if (ext < .05f && !a.busy) when {
            mood == Mood.SLEEP -> { hy += 6 * u; ang = 24f }
            idle in 3400..4700 -> ang += -11 * sin((idle - 3400) / 1300.0 * Math.PI).toFloat() // 歪頭斜眼看
            idle in 7000..9400 -> { // 懶懶地理毛
                val k = (sin((idle - 7000) / 2400.0 * Math.PI) * 1.8).coerceAtMost(1.0).toFloat()
                hy += 5 * u * k; ang += (66f + 5 * sin(now / 95.0).toFloat()) * k
            }
        }
        if (mood == Mood.DELETE && a.out && a.hit) { // 快速連啄
            val j = 4.5f * u * sin(now / 13.0).toFloat()
            val n = a.length.coerceAtLeast(1f)
            hx += a.x / n * j; hy += a.y / n * j
            chips(c, a.hx, a.hy, now)
        }
        if (a.out && a.hit) oval(c, a.hx, a.hy + 3 * u, 6 * u, 2.6f * u, 0x38000000)
        for ((i, g) in ghosts.withIndex()) {
            fill.color = main; fill.alpha = 22 + i * 16
            c.drawCircle(g[0], g[1], 10 * u, fill)
        }
        fill.alpha = 255

        val sx = spot.cx + swayX * .5f * u; val sy = spot.edge + (-13 + swayY) * u
        val len = hypot(hx - sx, hy - sy)
        val st = strain(a.length)
        val wave = if (a.snapping) len * .05f else if (a.out && a.hit) .8f * u * sin(now / 16.0).toFloat() * st else 0f
        band(sx, sy, hx, hy, 15.5f * u, 13.5f * u, (len * .07f).coerceAtMost(14 * u) * face * -ext, wave, now / 24f, st)
        val skin = mix(main, if (chick) 0xFFFFF0B0.toInt() else 0xFF93A3D6.toInt(), st * .7f)
        fun atBody(draw: () -> Unit) { c.save(); c.translate(spot.cx, spot.edge); c.scale(u, u); draw(); c.restore() }
        // 縮回途中頭被拖著跑，前後拉長；啄到時壓扁
        val sq = if (a.out && a.hit) .9f else if (a.snapping) 1.12f else 1f
        fun atHead(draw: () -> Unit) { c.save(); c.translate(hx, hy); c.scale(u * face, u); c.rotate(ang); c.scale(sq, 1 / sq); draw(); c.restore() }

        // 身體、脖子、頭先一起描邊，再一起填色，接縫處沒有線
        shapeBody(breath); shapeHead()
        atHead { crest(c, now) }
        atBody { tail(c); stroke(c, line, 1.9f, bodyShape) }
        atHead { stroke(c, line, 1.9f, skullShape) }
        drawBand(c, line, 1.9f * u)
        drawBand(c, skin)
        if (ext > .2f) gloss(c, mix(skin, WHITE, .4f), .26f)
        atBody { body(c, now, t) }
        if (ext < .3f) drawBand(c, main, 0f, SEG / 3)
        atHead { head(c, now) }
        atBody {
            if (mood == Mood.SECRET) { // 用翅膀遮住眼睛
                val k = (t / 220f).coerceAtMost(1f)
                wing(c, face * (13f - 8.6f * k), -11f - 18.5f * k, 6.2f + 2.4f * k, 10f, face * 22f)
            }
            if (mood == Mood.BUSY) stars(c, now)
            if (mood == Mood.CHEER) hearts(c, t, -face)
            if (mood == Mood.SLEEP) zzz(c, now)
        }
    }

    /** 毛茸茸的橢圓：小雞用波浪邊，啄木鳥用平滑邊 */
    private fun fluff(p: Path, x: Float, y: Float, rx: Float, ry: Float, n: Int, puff: Float) {
        p.rewind()
        if (!chick) { r.set(x - rx, y - ry, x + rx, y + ry); p.addOval(r, Path.Direction.CW); return }
        for (i in 0..n) {
            val a = i * 2 * Math.PI / n; val m = a - Math.PI / n
            val px = x + (cos(a) * rx).toFloat(); val py = y + (sin(a) * ry).toFloat()
            if (i == 0) p.moveTo(px, py) else p.quadTo(x + (cos(m) * (rx + puff)).toFloat(), y + (sin(m) * (ry + puff)).toFloat(), px, py)
        }
        p.close()
    }
    private fun shapeBody(b: Float) = fluff(bodyShape, swayX * .4f, -9.6f - b * .5f, 14.6f, 12.4f + b * .6f, 15, 1.7f)
    private fun shapeHead() = fluff(skullShape, 0f, 0f, 10.8f, 10.3f, 12, 1.5f)

    private fun tail(c: Canvas) {
        if (chick) return
        path.rewind()
        for (i in 0..2) wedge(-face * 7f, -8f + i * 2f, -face * (26f - i * 2.4f), -13f + i * 4.6f, 3.4f)
        stroke(c, line, 1.8f); paint(c, wing)
    }

    private fun body(c: Canvas, now: Long, t: Long) {
        paint(c, main, bodyShape)
        oval(c, face * 2.6f, -7.4f, 9.6f, 9.4f, mix(main, belly, .55f)); oval(c, face * 2.9f, -6.8f, 8.4f, 8.4f, belly)
        if (!chick) for (i in SPECKS.indices step 2) { path.rewind(); wedge(face * SPECKS[i], SPECKS[i + 1], face * SPECKS[i], SPECKS[i + 1] + 2.8f, .9f); paint(c, 0xFFD3BFA6.toInt()) }
        volume(c, -4f, -15f, 24f, bodyShape)
        for (s in intArrayOf(-1, 1)) {
            if (mood == Mood.SECRET && s == face) continue
            val k = (t / 220f).coerceAtMost(1f)
            when {
                mood == Mood.CHEER && s != face -> wing(c, s * (13f + 5 * k), -10f - 7 * k, 5.6f, 10f, s * (-9f - (75 + 14 * sin(now / 85.0).toFloat()) * k)) // 只肯揮一邊
                mood == Mood.CHEER -> wing(c, s * 8.4f, -8.4f, 5.8f, 9.6f, s * 34f) // 另一邊抱胸
                else -> wing(c, s * 12.4f, -9f + swayY * .5f, 5.4f, 9.8f, s * -9f + if (mood == Mood.BUSY) s * 6 * sin(now / 55.0).toFloat() else s * swayX * -1.2f)
            }
        }
        // 抓住鍵盤邊緣的腳
        path.rewind()
        for (s in intArrayOf(-1, 1)) for (k in -1..1) { path.moveTo(s * 5.4f, .6f); path.quadTo(s * 5.4f + k * 2.2f, 1.4f, s * 5.4f + k * 2.7f, 4f) }
        stroke(c, mix(bill, line, .75f), 2.6f); stroke(c, bill, 1.5f)
    }

    /** 收攏的翅膀：水滴形，末端是一層層的羽毛 */
    private fun wing(c: Canvas, x: Float, y: Float, w: Float, h: Float, deg: Float) {
        c.save(); c.translate(x, y); c.rotate(deg)
        path.rewind()
        path.moveTo(0f, -h)
        path.cubicTo(w * 1.3f, -h, w * 1.25f, h * .2f, w * .75f, h * .62f)
        path.quadTo(w * .5f, h * .95f, w * .26f, h * .74f); path.quadTo(0f, h * 1.22f, -w * .24f, h * .74f); path.quadTo(-w * .5f, h * .95f, -w * .75f, h * .6f)
        path.cubicTo(-w * 1.25f, h * .2f, -w * 1.3f, -h, 0f, -h); path.close()
        stroke(c, line, 1.7f); paint(c, wing)
        volume(c, -w * .3f, -h * .5f, h * 1.7f)
        path.rewind()
        for (i in 0..1) { val q = h * (.02f + i * .32f); path.moveTo(-w * .62f, q); path.quadTo(-w * .3f, q + 2.4f, 0f, q); path.quadTo(w * .3f, q + 2.4f, w * .62f, q) }
        stroke(c, mix(wing, WHITE, .42f), 1f)
        c.restore()
    }

    /** 頭頂的羽冠，在頭後面 */
    private fun crest(c: Canvas, now: Long) {
        val f = 1.1f * sin(now / 800.0).toFloat() + snub * -1.5f + if (mood == Mood.BUSY) -2f else 0f
        path.rewind()
        if (chick) {
            wedge(-1f, -8f, -6.6f + f, -15.4f, 1.6f); wedge(0f, -8f, .6f + f, -17f, 1.7f); wedge(1f, -8f, 6.6f + f, -14.4f, 1.5f)
            stroke(c, line, 1.8f); paint(c, main)
        } else {
            wedge(4f, -6f, -2.4f + f, -17.4f - f * .4f, 4f); wedge(0f, -5f, -10.4f + f, -15.6f, 4.2f); wedge(-3f, -3f, -14.8f + f * .6f, -10f, 4f); wedge(-4f, 0f, -14.6f, -3.4f, 3.2f)
            stroke(c, line, 1.9f); paint(c, red)
            path.rewind(); wedge(2f, -8f, -2.6f + f, -15.4f, 1.1f); wedge(-3f, -7f, -9.4f + f, -14f, 1.1f); paint(c, 0xFFF79A85.toInt())
        }
    }

    /** 朝右畫；朝左時由外面翻轉。 */
    private fun head(c: Canvas, now: Long) {
        paint(c, main, skullShape)
        // 嘴：上喙略長，歡呼時微張
        val open = if (mood == Mood.CHEER) 1.6f else 0f
        val b = beak; val edge = mix(bill, line, .7f)
        path.rewind(); path.moveTo(6.4f, 1.4f); path.quadTo(b * .6f, 1.8f + open, b - 2.6f, 1.5f + open); path.quadTo(b * .55f, 5f + open, 6.4f, 5.4f); path.close()
        stroke(c, edge, 1.5f); paint(c, mix(bill, line, .25f))
        path.rewind(); path.moveTo(6.4f, -3.8f); path.cubicTo(b * .5f, -4.2f, b * .8f, -1.4f, b, 1.4f - open); path.quadTo(b * .6f, 1.4f - open * .4f, 6.4f, 2f); path.close()
        stroke(c, edge, 1.5f); paint(c, bill)
        path.rewind(); path.moveTo(8.4f, -2f); path.quadTo(b * .55f, -2.2f, b * .78f, -.4f); stroke(c, mix(bill, WHITE, .5f), .9f)
        if (!chick) {
            // 淺色的臉與紅色頰紋，邊緣柔和
            oval(c, 2.6f, 1f, 7.8f, 7.6f, mix(main, belly, .5f)); oval(c, 2.9f, 1.1f, 6.8f, 6.7f, belly)
            path.rewind(); wedge(10f, 3.6f, 0f, 7.6f, 1.7f); paint(c, red)
        }
        volume(c, -2.6f, -4.6f, 18f, skullShape)
        blush(c, 5.4f, 4.6f, 2.5f, snub * if (chick) 1f else .7f)
        val ex = if (chick) 2f else 3.6f; val ey = if (chick) -2.4f else -1.8f
        val lids = if (chick) mix(main, line, .18f) else mix(belly, main, .4f)
        val cross = mood == Mood.BUSY || mood == Mood.DELETE
        when {
            snub > .55f -> shutEye(c, ex, ey, 3f, true, INK, 1.5f)
            mood == Mood.SLEEP || mood == Mood.SECRET || blinking(now) -> shutEye(c, ex, ey, 3f, false, INK, 1.5f)
            else -> eye(c, ex, ey, 3.7f, 3.9f, -1, if (chick) 0xFF9A6A3A.toInt() else 0xFFD9A441.toInt(), lids, if (chick) mix(line, INK, .4f) else line, (lid + snub * .8f).coerceAtMost(1f), if (cross) -1.1f else .4f, .8f, lookY * .7f, .8f)
        }
        if (cross || snub > .2f) { // 挑起的眉毛
            path.rewind(); path.moveTo(ex - 3f, ey - 6.2f); path.quadTo(ex + .4f, ey - 6.4f, ex + 3.2f, ey - 4.4f); stroke(c, mix(line, INK, .3f), 1.2f)
        }
    }

    private fun stars(c: Canvas, now: Long) {
        for (i in 0..2) {
            val a = now / 170.0 + i * 2.094
            val x = (cos(a) * 20).toFloat(); val y = -36 + sin(a).toFloat() * 4.5f; val s = 3.2f + sin(a).toFloat() * .7f
            path.rewind()
            for (k in 0 until 10) {
                val b = k * Math.PI / 5 - Math.PI / 2; val q = if (k % 2 == 0) s else s * .5f
                val px = x + (cos(b) * q).toFloat(); val py = y + (sin(b) * q).toFloat()
                if (k == 0) path.moveTo(px, py) else path.lineTo(px, py)
            }
            path.close()
            stroke(c, 0xFFF5C33B.toInt(), .9f); paint(c, 0xFFF5C33B.toInt())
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
            r.set(-2.8f * u, -1.3f * u, 2.8f * u, 1.3f * u); c.drawRoundRect(r, .8f * u, .8f * u, fill)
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
                pen.color = 0xFFC9A46A.toInt(); pen.alpha = a; pen.strokeWidth = 1.1f * u; c.drawPath(path, pen)
                fill.color = 0xFFFFF6E3.toInt()
            } else {
                r.set(-4f * u, -1.5f * u, 4f * u, 1.5f * u); path.addRoundRect(r, u, u, Path.Direction.CW)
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

    private companion object { val SPECKS = floatArrayOf(-1.6f, -8f, 3f, -9.4f, 6.6f, -7f, 1f, -4f, 5f, -3.4f) }
}
