package tw.animalkeys.ime.animal

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Path
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.sin

/** 變色龍：一臉睏倦地彈出舌頭黏按鍵，兩隻眼睛各看各的，身體慢慢變成按鍵那一區的顏色。 */
class Chameleon : Toon() {
    override val limbs = listOf(Limb(0, 17f, .8f) { spot.cx - 2 * spot.u to spot.edge - 9 * spot.u })
    override val holdMs get() = 60L
    private var hue = GREEN
    private var goal = GREEN
    /** 舌頭上黏著要吃掉的字 */
    private var carrying = false
    private var chewUntil = 0L

    override fun choose(x: Float, y: Float) = 0

    override fun aim(l: Limb, x: Float, y: Float) {
        super.aim(l, x, y)
        // 連發：每次都從嘴邊重新彈出，而不是在按鍵之間橫掃
        if (l.length > 20 * spot.u) { l.x *= .3f; l.y *= .3f }
        carrying = mood == Mood.DELETE
        goal = (GREEN + (abs(x - spot.cx) * .62f + (y - spot.edge) * .5f) / spot.u) % 360
    }

    override fun step(now: Long, dt: Float) {
        super.step(now, dt)
        if (carrying && !limbs[0].out && limbs[0].length < 8 * spot.u) { carrying = false; chewUntil = now + 900 }
        hue += (goal - hue) * (1 - exp(-dt / 420f))
    }

    override fun moving(now: Long) = super.moving(now) || now < chewUntil || abs(goal - hue) > 1f

    // ------------------------------------------------------------ 繪製

    private val hsv = FloatArray(3)
    private fun tone(sat: Float, v: Float, shift: Float = 0f): Int {
        hsv[0] = (hue + shift + if (mood == Mood.CHEER) (clock - moodAt) * .12f else 0f) % 360
        hsv[1] = sat; hsv[2] = v
        return Color.HSVToColor(hsv)
    }
    private val headShape = Path()
    private val bodyShape = Path()

    override fun draw(c: Canvas, now: Long) {
        val u = spot.u
        val t = now - moodAt
        val body = tone(.46f, .82f)
        val line = tone(.62f, .42f, 8f)
        val dark = tone(.56f, .64f, 10f)
        val pale = tone(.17f, .97f, -14f)
        c.save(); c.translate(spot.cx, spot.edge); c.scale(u, u)
        back(c, now, body, line, dark, pale)
        c.save()
        val drop = when (mood) { Mood.SLEEP -> 3.6f; Mood.BUSY -> .5f * sin(now / 50.0).toFloat(); else -> 1f }
        c.translate(-2f + swayX, drop + swayY + .4f * sin(now / 1200.0).toFloat())
        c.rotate(swayX * 1.3f - 2f - snub * 5 * face, 0f, -10f)
        c.scale(1 - swayY * .012f, 1 + swayY * .012f)
        head(c, now, body, line, dark, pale)
        c.restore()
        if (mood == Mood.CHEER) hearts(c, t, -1)
        if (mood == Mood.SLEEP) zzz(c, now)
        c.restore()
        tongue(c, now)
        c.save(); c.translate(spot.cx, spot.edge); c.scale(u, u)
        hands(c, t, body, line, pale)
        c.restore()
    }

    /** 背與捲起的尾巴連成一整塊。 */
    private fun back(c: Canvas, now: Long, body: Int, line: Int, dark: Int, pale: Int) {
        // 尾巴：越往裡捲越細，會慢慢捲緊又鬆開
        val turns = 1.5f + if (mood == Mood.SLEEP) .25f else .22f * sin(now / 1500.0).toFloat()
        for (i in 0..SEG) {
            val k = i / SEG.toFloat()
            val a = PI * .62 - k * turns * 2 * PI
            val rad = 8.6f * (1 - k * .8f)
            val g = (k * 5).coerceAtMost(1f) // 從身體平順接到螺旋
            bx[i] = 17f + (26.4f + (cos(a) * rad).toFloat() - 17f) * g
            by[i] = -4f + (-11.4f + (sin(a) * rad).toFloat() + 4f) * g
            bw[i] = 6.4f * (1 - k * .66f)
        }
        val b = .5f * sin(now / 1200.0).toFloat()
        bodyShape.rewind()
        bodyShape.moveTo(-17f, 1f)
        bodyShape.cubicTo(-19f, -13f, -5f, -21f - b, 6f, -20f - b)
        bodyShape.cubicTo(17f, -18f - b, 22f, -9f, 21.5f, 1f)
        bodyShape.quadTo(2f, 3f, -17f, 1f); bodyShape.close()
        // 背脊的小鋸齒
        path.rewind()
        for (i in 0..4) { val x = 6.5f + i * 3.2f; val y = -20f - b + i * i * .62f + i * .5f; wedge(x - .8f, y + 2.4f, x + 1.8f, y - 2.8f, 2f) }
        stroke(c, line, 1.7f); paint(c, dark)
        drawBand(c, line, 1.8f); stroke(c, line, 1.8f, bodyShape)
        drawBand(c, body); paint(c, body, bodyShape)
        for (i in 4 until SEG step 3) { pen.color = dark; pen.strokeWidth = bw[i] * .42f; c.drawLine(bx[i], by[i], bx[i], by[i], pen) }
        volume(c, 3f, -17f, 28f, bodyShape)
        for (i in SPOTS.indices step 3) oval(c, SPOTS[i], SPOTS[i + 1], SPOTS[i + 2], SPOTS[i + 2] * .8f, pale and 0x90FFFFFF.toInt())
    }

    private fun head(c: Canvas, now: Long, body: Int, line: Int, dark: Int, pale: Int) {
        val p = headShape
        p.rewind()
        p.moveTo(-15f, -10f)
        p.cubicTo(-16.6f, -23f, -9.4f, -28f, -5.4f, -37f)
        p.cubicTo(-3f, -42.6f, 2.4f, -43.4f, 4.4f, -38f)
        p.cubicTo(8f, -28.6f, 16.6f, -23f, 15f, -10f)
        p.cubicTo(13f, .6f, -13f, .6f, -15f, -10f)
        p.close()
        // 頭與兩顆眼球先一起描邊、再一起填色，眼睛像從臉上長出來
        stroke(c, line, 1.9f, p)
        for (s in intArrayOf(-1, 1)) oval(c, s * 13.2f, -19.6f, 9f, 8.6f, line)
        paint(c, body, p)
        volume(c, -4f, -28f, 30f, p)
        for (s in intArrayOf(-1, 1)) dot(c, s * 13.2f, -19.6f, 7.8f, body)
        // 頭冠的脊線與鱗片
        path.rewind()
        path.moveTo(-1f, -38.6f); path.quadTo(-1.6f, -30f, 0f, -24f)
        stroke(c, dark, 1.3f)
        for (i in 0..3) { val y = -35f + i * 3.7f; val w = 1.6f + i * .8f; oval(c, -w - .6f, y, 1.15f, .85f, pale); oval(c, w - .4f, y, 1.15f, .85f, pale) }
        for (i in SCALES.indices step 2) for (s in intArrayOf(-1, 1)) dot(c, s * SCALES[i], SCALES[i + 1], .75f, dark)

        val turn = lookX * 1.8f - face * snub * 2.6f
        c.save()
        c.translate(turn, lookY * 1.2f - snub * 1.4f)
        oval(c, 0f, -5.6f, 10f, 4.2f, pale)
        dot(c, -1.9f, -14.4f, .7f, line); dot(c, 1.9f, -14.4f, .7f, line)
        blush(c, -7.4f, -11.4f, 2.7f, snub); blush(c, 7.4f, -11.4f, 2.7f, snub)
        mouth(c, now, line)
        c.restore()
        for (s in intArrayOf(-1, 1)) turret(c, now, s, body, line, dark)
        if (mood == Mood.BUSY) { vein(c, 14f, -36f, now); sweat(c, now, -21f, -28f) }
    }

    private fun mouth(c: Canvas, now: Long, line: Int) {
        val a = limbs[0]
        if (a.out || a.length > 6 * spot.u) {
            oval(c, 0f, -8.6f, 5.6f, 3.5f, line); oval(c, 0f, -8.3f, 4.6f, 2.7f, 0xFF8E2F3C.toInt())
            return
        }
        val chew = if (now < chewUntil) 1.7f * sin(now / 60.0).toFloat() else 0f
        // 長長的嘴，一邊嘴角微微上揚
        path.rewind()
        path.moveTo(-10f, -9.4f)
        path.cubicTo(-5f, -7.4f + chew, 3f, -6.6f - chew, 9.6f, -11.2f)
        path.moveTo(9.6f, -11.2f); path.quadTo(10.6f, -11.6f, 10.8f, -12.6f)
        stroke(c, line, 1.15f)
        if (now < chewUntil) oval(c, (if (now / 260 % 2 == 0L) -1 else 1) * 7.6f, -7.6f, 3f, 2.6f, 0x4DF2647A)
    }

    /** 砲塔般的眼睛：看目標時只有一隻懶懶地跟過去，另一隻繼續看別的地方。 */
    private fun turret(c: Canvas, now: Long, s: Int, body: Int, line: Int, dark: Int) {
        val x = s * 13.2f; val y = -19.6f
        path.rewind(); path.addCircle(x, y, 7.8f, Path.Direction.CW)
        volume(c, x - 2, y - 2.6f, 11f)
        pen.color = dark; pen.strokeWidth = .8f; c.drawCircle(x, y, 6.3f, pen)
        val shut = mood == Mood.SLEEP || mood == Mood.SECRET || (blinking(now) && s > 0) || (now % 6100 < 190 && s < 0)
        if (snub > .55f) return shutEye(c, x, y, 4f, true, line)
        if (shut) return shutEye(c, x, y, 4f, false, line)
        val slow = now / if (s < 0) 1500.0 else 2100.0
        var dx = (cos(slow * s) * 1.7).toFloat(); var dy = (sin(slow * 1.3) * 1.1).toFloat()
        var l = lid + if (s == face) 0f else .1f
        if (mood == Mood.BUSY) { dx = (cos(now / 75.0 * s) * 2.1).toFloat(); dy = (sin(now / 75.0) * 1.8).toFloat(); l = if (s == face) .12f else .42f }
        else if (s == face) { dx += (lookX * 2f - dx) * lookY; dy += (1.8f - dy) * lookY }
        eye(c, x, y, 5f, 5f, s, 0xFFF2D27A.toInt(), body, line, l.coerceAtMost(.9f), if (mood == Mood.DELETE) -1f else .5f, dx, dy, .8f)
    }

    private fun hands(c: Canvas, t: Long, body: Int, line: Int, pale: Int) {
        val k = (t / 220f).coerceAtMost(1f)
        for (s in intArrayOf(-1, 1)) {
            var x = -2f + s * 11.5f + swayX * .3f; var y = if (s > 0) 1f else -.2f
            val wave = mood == Mood.CHEER && s > 0
            if (mood == Mood.SECRET) { x += s * 1.7f * k; y -= 19.6f * k }
            if (wave) { x += (15f + 2.4f * sin(t / 85.0).toFloat()) * k; y -= 23 * k }
            val w = if (mood == Mood.SECRET) 1.35f else 1f
            c.save(); c.translate(x, y); c.rotate(s * -7f + if (wave) 25f else 0f); c.scale(w, w)
            // 前臂與像夾子的兩指
            if (!wave && mood != Mood.SECRET) { pen.color = line; pen.strokeWidth = 7.8f; c.drawLine(-s * 1f, -6f, 0f, -1f, pen) }
            for (pass in 0..1) for (q in intArrayOf(-1, 1)) { val e = if (pass == 0) .95f else 0f; oval(c, q * 2.4f, .6f, 2.9f + e, 4.3f + e, if (pass == 0) line else body) }
            if (!wave && mood != Mood.SECRET) { pen.color = body; pen.strokeWidth = 6f; c.drawLine(-s * 1f, -6f, 0f, -1f, pen) }
            oval(c, -2.8f, -.6f, 1.1f, 1.6f, pale and 0xA0FFFFFF.toInt()); oval(c, 1.8f, -.6f, 1.1f, 1.6f, pale and 0xA0FFFFFF.toInt())
            path.rewind(); path.moveTo(0f, 4f); path.lineTo(0f, 1.4f); stroke(c, line, .9f)
            c.restore()
        }
    }

    private fun tongue(c: Canvas, now: Long) {
        val a = limbs[0]
        val u = spot.u
        if (!a.out && a.length < 7 * u) return
        val sx = a.restX + swayX * u; val sy = a.restY + swayY * u
        val len = hypot(a.px - sx, a.py - sy)
        val st = strain(a.length)
        contact(c, a, 7.5f)
        val wave = if (a.snapping) len * .05f else if (a.hit) .8f * u * sin(now / 15.0).toFloat() * st else 0f
        band(sx, sy, a.px, a.py, 6.4f * u, 7.4f * u, if (a.snapping) len * -.05f * face else 0f, wave, now / 22f, st)
        val skin = mix(PINK, 0xFFFFC3CA.toInt(), st * .6f)
        val sq = if (a.out && a.hit) 1.3f else if (a.snapping) .86f else 1f
        val ang = Math.toDegrees(kotlin.math.atan2(a.py - sy, a.px - sx).toDouble()).toFloat() - 90f
        fun tip(draw: () -> Unit) { c.save(); c.translate(a.px, a.py); c.rotate(if (a.out && a.hit) 0f else ang); c.scale(u * sq, u / sq); draw(); c.restore() }
        if (carrying && a.hit) { // 黏回來的字
            c.save(); c.translate(a.px, a.py); c.scale(u, u); c.rotate(12f)
            r.set(-6.4f, -6.4f, 6.4f, 6.4f)
            fill.color = 0xFFF7F4F0.toInt(); c.drawRoundRect(r, 2.6f, 2.6f, fill)
            path.rewind(); path.moveTo(-3f, -2.6f); path.lineTo(3f, -2.6f); path.moveTo(0f, -2.6f); path.lineTo(0f, 3.6f); stroke(c, 0xFF77727A.toInt(), 1.3f)
            c.restore()
        }
        tip { oval(c, 0f, 0f, 6.8f, 6.2f, WINE) }
        drawBand(c, WINE, 1.8f * u)
        drawBand(c, skin)
        gloss(c, 0xFFFFD9DD.toInt())
        tip { oval(c, 0f, 0f, 5.9f, 5.3f, skin); oval(c, 0f, 1f, 3.6f, 2.6f, 0x4D9C3B50); oval(c, -2f, -2f, 1.9f, 1.2f, 0xCCFFFFFF.toInt()) }
    }

    /** 彩色圓點 */
    override fun drawTrail(c: Canvas, u: Float, alpha: Float, variant: Int) {
        hsv[0] = (hue + variant * 1.3f) % 360; hsv[1] = .5f; hsv[2] = .9f
        fill.color = Color.HSVToColor(hsv)
        fill.alpha = (alpha * 235).toInt().coerceIn(0, 255)
        c.drawCircle(0f, 0f, (3.6f + variant % 4) * u, fill)
        fill.color = WHITE; fill.alpha = (alpha * 130).toInt().coerceIn(0, 255)
        c.drawCircle(-1.3f * u, -1.5f * u, 1.3f * u, fill)
        fill.alpha = 255
    }

    private companion object {
        const val GREEN = 105f
        const val PINK = 0xFFF28D9D.toInt(); const val WINE = 0xFFA8475B.toInt()
        val SPOTS = floatArrayOf(10f, -13f, 1.7f, 14.6f, -9f, 1.4f, 7f, -7.4f, 1.3f, 16.6f, -4.4f, 1.5f, 11f, -3.6f, 1.1f)
        val SCALES = floatArrayOf(5.6f, -25f, 7.6f, -28f, 4.4f, -20.6f, 3.6f, -17.4f)
    }
}
