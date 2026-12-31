package tw.animalkeys.ime.animal

import android.graphics.Canvas
import android.graphics.Color
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.sin

/** 變色龍：彈出舌頭黏按鍵，兩隻眼睛各看各的，身體慢慢變成按鍵那一區的顏色。 */
class Chameleon : Toon() {
    override val limbs = listOf(Limb(0, 17f, 48f) { spot.cx to spot.edge - 9 * spot.u })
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
        if (carrying && !limbs[0].out && limbs[0].length < 8 * spot.u) { carrying = false; chewUntil = now + 650 }
        hue += (goal - hue) * (1 - exp(-dt / 420f))
    }

    override fun moving(now: Long) = super.moving(now) || now < chewUntil || abs(goal - hue) > 1f

    // ------------------------------------------------------------ 繪製

    private val hsv = FloatArray(3)
    private fun tone(sat: Float, v: Float): Int {
        hsv[0] = if (mood == Mood.CHEER) (hue + (clock - moodAt) * .4f) % 360 else hue
        hsv[1] = sat; hsv[2] = v
        return Color.HSVToColor(hsv)
    }

    override fun draw(c: Canvas, now: Long) {
        val u = spot.u
        val t = now - moodAt
        val body = tone(.52f, .80f)
        val dark = tone(.62f, .38f)
        val pale = tone(.22f, .96f)
        val hop = when (mood) {
            Mood.CHEER -> -4f * abs(sin(t / 110.0)).toFloat() * (1 - t / 900f).coerceAtLeast(0f)
            Mood.BUSY -> .8f * sin(now / 45.0).toFloat()
            Mood.SLEEP -> 3f + .7f * sin(now / 900.0).toFloat()
            else -> .5f * sin(now / 900.0).toFloat()
        }
        c.save()
        c.translate(spot.cx, spot.edge); c.scale(u, u)
        tail(c, now, body, dark)
        c.save()
        c.translate(limbs[0].x / u * .012f, hop)
        head(c, now, body, dark, pale)
        c.restore()
        c.restore()
        tongue(c)
        c.save()
        c.translate(spot.cx, spot.edge); c.scale(u, u)
        hands(c, t, body, dark)
        c.restore()
        if (mood == Mood.BUSY) sweat(c, now)
        if (mood == Mood.SLEEP) zzz(c, now)
    }

    /** 尾巴是一圈會捲起、鬆開的螺旋。 */
    private fun tail(c: Canvas, now: Long, body: Int, dark: Int) {
        val turns = 1.45f + (if (mood == Mood.SLEEP) .2f else .28f * sin(now / 1100.0).toFloat())
        path.rewind()
        path.moveTo(9f, -3f)
        for (i in 0..26) {
            val k = i / 26f
            val a = PI * .62 - k * turns * 2 * PI
            val rad = 8.2f * (1 - k * .82f)
            path.lineTo(26f + (cos(a) * rad).toFloat(), -11f + (sin(a) * rad).toFloat())
        }
        stroke(c, dark, 6f); stroke(c, body, 3.6f)
    }

    private fun head(c: Canvas, now: Long, body: Int, dark: Int, pale: Int) {
        // 頭盔狀的頭冠
        path.rewind()
        path.moveTo(-15f, -11f)
        path.cubicTo(-17f, -24f, -9f, -29f, -4.5f, -39f)
        path.quadTo(0f, -45f, 4.5f, -39f)
        path.cubicTo(9f, -29f, 17f, -24f, 15f, -11f)
        path.cubicTo(13f, 1f, -13f, 1f, -15f, -11f)
        path.close()
        shape(c, body, dark)
        // 頭冠的條紋與淺色下巴
        path.rewind()
        path.moveTo(-3.6f, -34f); path.quadTo(0f, -36.6f, 3.6f, -34f)
        path.moveTo(-5.4f, -29f); path.quadTo(0f, -32f, 5.4f, -29f)
        path.moveTo(-5f, -24f); path.quadTo(0f, -26.6f, 5f, -24f)
        stroke(c, pale, 1.8f)
        oval(c, 0f, -5.8f, 10.5f, 4.6f, pale)
        dot(c, -2f, -14.6f, .8f, dark); dot(c, 2f, -14.6f, .8f, dark)
        mouth(c, now, dark)
        for (s in intArrayOf(-1, 1)) eye(c, now, s, body, dark, pale)
    }

    private fun mouth(c: Canvas, now: Long, dark: Int) {
        val chewing = now < chewUntil
        when {
            limbs[0].out || limbs[0].length > 6 * spot.u || mood == Mood.CHEER -> blob(c, 0f, -8.4f, 6.2f, 3.6f, 0xFF8E2F3C.toInt(), dark, .9f)
            else -> {
                val m = if (chewing) 2.2f * sin(now / 42.0).toFloat() else 0f
                path.rewind()
                path.moveTo(-10f, -10.4f)
                path.cubicTo(-5f, -6f + m, 5f, -6f - m, 10f, -10.4f)
                stroke(c, dark, 1.5f)
                if (chewing) { // 鼓起的臉頰
                    val s = if (now / 160 % 2 == 0L) -1 else 1
                    oval(c, s * 8f, -7f, 3.4f, 3f, 0x55E8788A)
                }
            }
        }
    }

    /** 砲塔般的眼睛：看目標時只有一隻跟過去，另一隻繼續自己亂轉。 */
    private fun eye(c: Canvas, now: Long, s: Int, body: Int, dark: Int, pale: Int) {
        val x = s * 13.4f; val y = -20f
        blob(c, x, y, 8f, 8f, body, dark)
        val shut = mood == Mood.SLEEP || mood == Mood.SECRET || (blinking(now) && s > 0) || (now % 4300 < 130 && s < 0)
        if (shut || mood == Mood.CHEER) {
            path.rewind(); shutEye(x, y, 4f, mood == Mood.CHEER)
            stroke(c, dark, 1.9f)
            return
        }
        dot(c, x, y, 5.6f, pale)
        val a = now / if (s < 0) 830.0 else 1170.0
        var dx = (cos(a * s) * 2.4).toFloat(); var dy = (sin(a * 1.3) * 2).toFloat()
        if (mood == Mood.BUSY) { dx = (cos(now / 60.0 * s) * 2.8).toFloat(); dy = (sin(now / 60.0) * 2.8).toFloat() }
        else if (s == face) { dx += (lookX * 2.9f - dx) * lookY; dy += (2.4f - dy) * lookY }
        dot(c, x + dx, y + dy, 2.7f, 0xFF27231F.toInt())
        dot(c, x + dx + .9f, y + dy - .9f, .9f, WHITE)
    }

    private fun hands(c: Canvas, t: Long, body: Int, dark: Int) {
        val k = (t / 180f).coerceAtMost(1f)
        for (s in intArrayOf(-1, 1)) {
            var x = s * 11.5f; var y = -.4f
            if (mood == Mood.SECRET) { x += s * 1.9f * k; y -= 19.4f * k }
            if (mood == Mood.CHEER) { x += s * 13f * k; y -= (22 + 3 * sin(clock / 60.0 + s).toFloat()) * k }
            // 變色龍的手像夾子，兩指對握
            val w = if (mood == Mood.SECRET) 1.35f else 1f
            blob(c, x - 2.6f * w, y, 3.1f * w, 4.4f * w, body, dark)
            blob(c, x + 2.6f * w, y, 3.1f * w, 4.4f * w, body, dark)
        }
    }

    private fun tongue(c: Canvas) {
        val a = limbs[0]
        val u = spot.u
        if (!a.out && a.length < 5 * u) return
        val sx = a.restX; val sy = a.restY
        val len = hypot(a.x, a.y)
        // 收回時微微下垂，像橡皮筋
        val sag = if (a.out) len * .03f else len * .13f
        path.rewind()
        path.moveTo(sx, sy)
        path.quadTo((sx + a.px) / 2, (sy + a.py) / 2 + sag, a.px, a.py)
        stroke(c, WINE, 5.4f * u); stroke(c, PINK, 3.2f * u)
        val sq = if (a.out && a.hit) 1.25f else 1f
        c.save()
        c.translate(a.px, a.py)
        c.scale(u, u)
        if (carrying && a.hit) { // 黏回來的字
            r.set(-6f, -6f, 6f, 6f)
            fill.color = WHITE; c.drawRoundRect(r, 2.5f, 2.5f, fill)
            path.rewind(); path.moveTo(-3f, -2.4f); path.lineTo(3f, -2.4f); path.moveTo(0f, -2.4f); path.lineTo(0f, 3.4f)
            stroke(c, 0xFF5B5B63.toInt(), 1.5f)
        }
        blob(c, 0f, 0f, 6f * sq, 5.4f / sq, PINK, WINE, 1.1f)
        oval(c, -1.6f, -1.6f, 1.9f, 1.3f, 0xAAFFFFFF.toInt())
        c.restore()
    }

    /** 彩色圓點 */
    override fun drawTrail(c: Canvas, u: Float, alpha: Float, variant: Int) {
        hsv[0] = (hue + variant * 1.3f) % 360; hsv[1] = .55f; hsv[2] = .88f
        fill.color = Color.HSVToColor(hsv)
        fill.alpha = (alpha * 235).toInt().coerceIn(0, 255)
        c.drawCircle(0f, 0f, (3.6f + variant % 4) * u, fill)
        fill.color = WHITE; fill.alpha = (alpha * 130).toInt().coerceIn(0, 255)
        c.drawCircle(-1.3f * u, -1.5f * u, 1.3f * u, fill)
        fill.alpha = 255
    }

    private companion object {
        const val GREEN = 105f
        const val PINK = 0xFFF08A9B.toInt(); const val WINE = 0xFF9C3B50.toInt()
    }
}
