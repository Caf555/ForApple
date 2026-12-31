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

/** 橘虎斑貓：掛在鍵盤上緣，伸長手臂去拍按鍵。 */
class Cat : Animal {
    override val spot = Spot()
    override var mood = Mood.IDLE
        set(v) { if (field != v) { field = v; moodAt = clock } }
    private var moodAt = 0L
    private var clock = 0L

    private inner class Arm(val side: Int) {
        // 掌心相對於休息位置的座標
        var x = 0f; var y = 0f
        var tx = 0f; var ty = 0f
        var out = false
        var hit = false
        var held = false
        var holdUntil = 0L
        var onHit: ((Float, Float) -> Unit)? = null
        val restX get() = spot.cx + side * 12 * spot.u
        val restY get() = spot.edge - 1 * spot.u
        val length get() = hypot(x, y)

        fun step(now: Long, dt: Float) {
            if (out && hit && !held && now >= holdUntil) out = false
            val gx = if (out) tx - restX else 0f
            val gy = if (out) ty - restY else 0f
            // 伸出很快、收回慢一點，看起來像彈簧
            val k = 1 - exp(-dt / if (out) 22f else 62f)
            x += (gx - x) * k
            y += (gy - y) * k
            if (out && !hit && hypot(gx - x, gy - y) < 9 * spot.u) {
                hit = true
                holdUntil = now + 90
                onHit?.invoke(tx, ty)
            }
        }
    }

    private val arms = arrayOf(Arm(-1), Arm(1))
    private var last = 1
    private var lookX = 0f
    private var lookY = 0f

    override fun reach(x: Float, y: Float, now: Long, onHit: (Float, Float) -> Unit) {
        clock = now
        // 忙碌時左右手輪流；平常用比較近的那隻手
        var i = if (mood == Mood.BUSY) 1 - last else if (x < spot.cx) 0 else 1
        if (arms[i].out && !arms[1 - i].out && mood != Mood.DELETE) i = 1 - i
        arms.forEach { it.held = false }
        last = i
        arms[i].apply {
            // 上一拍還沒拍到就被叫去下一鍵：先補上那一拍的特效
            if (out && !hit) this.onHit?.invoke(tx, ty)
            tx = x; ty = y - 5 * spot.u
            out = true; hit = false; held = true
            this.onHit = onHit
        }
    }

    override fun release(now: Long) = arms.forEach { it.held = false }

    override fun step(now: Long, dt: Float) {
        clock = now
        arms.forEach { it.step(now, dt) }
        val a = arms[last]
        val busy = a.out
        val gx = if (busy) ((a.tx - spot.cx) / (120 * spot.u)).coerceIn(-1f, 1f) else 0f
        val gy = if (busy) 1f else 0f
        val k = 1 - exp(-dt / 60f)
        lookX += (gx - lookX) * k
        lookY += (gy - lookY) * k
    }

    override fun moving(now: Long) =
        arms.any { it.out || it.length > .6f * spot.u } || mood == Mood.BUSY ||
            now - moodAt < 700 || abs(lookX) + abs(lookY) > .03f

    // ------------------------------------------------------------ 繪製

    private val orange = 0xFFF2A24B.toInt()
    private val stripe = 0xFFD47B27.toInt()
    private val cream = 0xFFFFF1DC.toInt()
    private val line = 0xFF6B4226.toInt()
    private val pink = 0xFFE8788A.toInt()
    private val ink = 0xFF3A2417.toInt()

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }
    private val path = Path()
    private val r = RectF()

    override fun draw(c: Canvas, now: Long) {
        val u = spot.u
        val t = now - moodAt
        val breath = sin(now / 900.0).toFloat()
        val hop = when (mood) {
            Mood.CHEER -> -4f * abs(sin(t / 110.0)).toFloat() * (1 - t / 900f).coerceAtLeast(0f)
            Mood.BUSY -> .9f * sin(now / 45.0).toFloat()
            Mood.SLEEP -> 3f + .8f * breath
            else -> .5f * breath
        }
        val lean = arms[last].x / u * .035f
        c.save()
        c.translate(spot.cx, spot.edge)
        c.scale(u, u)
        tail(c, now)
        c.restore()
        // 伸出去的手從下巴後面出來；掛著的手則搭在前面
        for (a in arms) if (behind(a)) drawArm(c, a, t)
        c.save()
        c.translate(spot.cx, spot.edge)
        c.scale(u, u)
        c.save()
        c.translate(lean, hop - 21f)
        c.rotate(lean * .9f)
        head(c, now, t)
        c.restore()
        c.restore()
        for (a in arms) if (!behind(a)) drawArm(c, a, t)
        if (mood == Mood.BUSY) sweat(c, now)
        if (mood == Mood.SLEEP) zzz(c, now)
    }

    private fun behind(a: Arm) = mood != Mood.SECRET && a.length > 14 * spot.u

    private fun tail(c: Canvas, now: Long) {
        val swing = if (mood == Mood.SLEEP) 0f else sin(now / if (mood == Mood.BUSY) 130.0 else 620.0).toFloat() * 4
        path.rewind()
        path.moveTo(15f, -4f)
        path.cubicTo(27f, -4f, 29f + swing * .4f, -16f, 25f + swing, -28f)
        stroke(c, line, 8.2f); stroke(c, orange, 5.6f)
        fill.color = cream
        c.drawCircle(25f + swing, -28f, 2.9f, fill)
    }

    private fun stroke(c: Canvas, color: Int, w: Float) {
        pen.color = color; pen.strokeWidth = w
        c.drawPath(path, pen)
    }

    private fun head(c: Canvas, now: Long, t: Long) {
        // 耳朵與頭：先描外框再填色
        val twitch = if (now % 5200 < 180) 1.6f else 0f
        path.rewind()
        path.moveTo(-18.5f, -4f)
        path.lineTo(-17f - twitch, -21f)
        path.quadTo(-15.5f, -22.5f, -13.5f, -21f)
        path.lineTo(-6f, -14.2f)
        path.quadTo(0f, -15.4f, 6f, -14.2f)
        path.lineTo(13.5f, -21f)
        path.quadTo(15.5f, -22.5f, 17f, -21f)
        path.lineTo(18.5f, -4f)
        path.cubicTo(23f, 10f, 13f, 16f, 0f, 16f)
        path.cubicTo(-13f, 16f, -23f, 10f, -18.5f, -4f)
        path.close()
        stroke(c, line, 2.6f)
        fill.color = orange
        c.drawPath(path, fill)
        // 耳內
        fill.color = pink
        for (s in intArrayOf(-1, 1)) {
            path.rewind()
            path.moveTo(s * 15.6f, -10f); path.lineTo(s * 15f, -18f); path.lineTo(s * 9.4f, -13.2f); path.close()
            c.drawPath(path, fill)
        }
        // 額頭與臉頰的虎斑
        path.rewind()
        path.moveTo(0f, -13f); path.lineTo(0f, -7.5f)
        path.moveTo(-5f, -12.4f); path.lineTo(-4f, -8.4f)
        path.moveTo(5f, -12.4f); path.lineTo(4f, -8.4f)
        for (s in intArrayOf(-1, 1)) {
            path.moveTo(s * 19f, 1.5f); path.lineTo(s * 15.4f, 2f)
            path.moveTo(s * 18.6f, 6f); path.lineTo(s * 15.4f, 5.6f)
        }
        stroke(c, stripe, 2.2f)

        // 密碼時臉轉到一旁
        val turn = if (mood == Mood.SECRET) -6f * (t / 180f).coerceAtMost(1f) else lookX * 2.4f
        c.save()
        c.translate(turn, lookY * 1.4f)
        fill.color = cream
        r.set(-10f, 2.5f, 10f, 14.5f)
        c.drawOval(r, fill)
        fill.color = 0x55E8788A
        c.drawCircle(-12f, 5.5f, 3f, fill)
        c.drawCircle(12f, 5.5f, 3f, fill)
        eyes(c, now)
        fill.color = pink
        path.rewind()
        path.moveTo(-2.3f, 3.6f); path.lineTo(2.3f, 3.6f); path.lineTo(0f, 6.2f); path.close()
        c.drawPath(path, fill)
        mouth(c, now)
        c.restore()
    }

    private fun eyes(c: Canvas, now: Long) {
        val blink = now % 3400 < 130 || now % 7900 in 300..420
        path.rewind()
        when {
            mood == Mood.CHEER -> for (s in intArrayOf(-1, 1)) { // ^ ^
                path.moveTo(s * 8f - 3.4f, .4f); path.quadTo(s * 8f, -5.4f, s * 8f + 3.4f, .4f)
            }
            mood == Mood.DELETE -> for (s in intArrayOf(-1, 1)) { // > <
                path.moveTo(s * 11f, -4.2f); path.lineTo(s * 5.4f, -1.2f); path.lineTo(s * 11f, 1.8f)
            }
            mood == Mood.SLEEP || mood == Mood.SECRET || blink -> for (s in intArrayOf(-1, 1)) {
                path.moveTo(s * 8f - 3.4f, -1.4f); path.quadTo(s * 8f, 1.8f, s * 8f + 3.4f, -1.4f)
            }
            else -> {
                val wide = if (mood == Mood.BUSY) .8f else 0f
                val dx = lookX * 1.5f
                val dy = lookY * 1.3f
                for (s in intArrayOf(-1, 1)) {
                    fill.color = 0xFFFFFFFF.toInt()
                    r.set(s * 8f - 4.3f - wide, -6.2f - wide, s * 8f + 4.3f + wide, 3.4f + wide)
                    c.drawOval(r, fill)
                    fill.color = ink
                    r.set(s * 8f - 3f + dx, -4.8f + dy, s * 8f + 3f + dx, 2.4f + dy)
                    c.drawOval(r, fill)
                    fill.color = 0xFFFFFFFF.toInt()
                    c.drawCircle(s * 8f + 1.1f + dx, -2.8f + dy, 1.15f, fill)
                }
                return
            }
        }
        stroke(c, ink, 1.9f)
    }

    private fun mouth(c: Canvas, now: Long) {
        if (mood == Mood.CHEER || mood == Mood.BUSY) {
            fill.color = 0xFF9C3B3B.toInt()
            r.set(-3f, 6.6f, 3f, if (mood == Mood.CHEER) 12.4f else 10.6f)
            c.drawOval(r, fill)
            return
        }
        path.rewind()
        path.moveTo(0f, 6.2f); path.quadTo(-.6f, 9.6f, -4.2f, 8.8f)
        path.moveTo(0f, 6.2f); path.quadTo(.6f, 9.6f, 4.2f, 8.8f)
        stroke(c, line, 1.3f)
        if (licking(now)) {
            fill.color = pink
            r.set(-2f, 8f, 2f, 12.4f + 1.4f * sin(now / 90.0).toFloat())
            c.drawOval(r, fill)
        }
    }

    /** 發呆 4 秒後，偶爾舔手。 */
    private fun licking(now: Long) = mood == Mood.IDLE && now - moodAt > 4000 && (now - moodAt) % 7000 in 4000..5600

    private fun drawArm(c: Canvas, a: Arm, t: Long) {
        val u = spot.u
        val sx = spot.cx + a.side * 11 * u
        val sy = spot.edge - 9 * u
        var px = a.restX + a.x
        var py = a.restY + a.y
        val resting = !a.out && a.length < 3 * u
        val inn = (t / 180f).coerceAtMost(1f)
        when {
            mood == Mood.SECRET -> { // 雙手遮眼
                px = spot.cx + (a.side * 8f - 6f) * u * inn + (1 - inn) * a.side * 12 * u
                py = a.restY - 21.5f * u * inn
            }
            mood == Mood.CHEER && resting -> {
                px += a.side * 11 * u
                py -= (24 + 3 * sin(clock / 60.0 + a.side).toFloat()) * u * (t / 120f).coerceAtMost(1f)
            }
            resting && a.side < 0 && licking(clock) -> {
                px += 7 * u
                py -= (8 + 2 * sin(clock / 90.0).toFloat()) * u
            }
        }
        if (mood == Mood.DELETE && a.out && a.hit) px += 3.2f * u * sin(clock / 28.0).toFloat()

        // 手臂：帶一點弧度的粗線，越長越細
        val len = hypot(px - sx, py - sy)
        val thin = (1 - len / (900 * u)).coerceIn(.72f, 1f)
        val bend = (len * .1f).coerceAtMost(16 * u) * a.side
        path.rewind()
        path.moveTo(sx, sy)
        val mx = (sx + px) / 2 + bend
        val my = (sy + py) / 2 - bend * a.side * .25f
        path.quadTo(mx, my, px, py)
        stroke(c, line, 11.4f * u * thin)
        stroke(c, orange, 8.6f * u * thin)
        if (len > 26 * u) { // 手臂上的虎斑，沿著曲線等距排列
            val n = (len / (17 * u)).toInt()
            path.rewind()
            for (i in 1 until n) {
                val k = i / n.toFloat()
                val q = 1 - k
                val x = q * q * sx + 2 * q * k * mx + k * k * px
                val y = q * q * sy + 2 * q * k * my + k * k * py
                val dx = q * (mx - sx) + k * (px - mx)
                val dy = q * (my - sy) + k * (py - my)
                val m = hypot(dx, dy).coerceAtLeast(.01f)
                val h = 3.1f * u * thin
                path.moveTo(x - dy / m * h, y + dx / m * h)
                path.lineTo(x - dy / m * h * .1f, y + dx / m * h * .1f)
            }
            stroke(c, stripe, 2.4f * u)
        }
        // 白襪子手掌，拍下去時會壓扁
        val squash = if (a.out && a.hit) 1.18f else 1f
        val ang = if (resting || mood == Mood.SECRET) 0f
        else (Math.toDegrees(kotlin.math.atan2((py - my).toDouble(), (px - mx).toDouble())).toFloat() - 90f)
        c.save()
        c.translate(px, py)
        c.rotate(ang)
        c.scale(u * squash, u / squash)
        r.set(-7.2f, -5.6f, 7.2f, 6.6f)
        fill.color = cream
        c.drawOval(r, fill)
        pen.color = line; pen.strokeWidth = 1.4f
        c.drawOval(r, pen)
        path.rewind()
        path.moveTo(-2.3f, 6f); path.lineTo(-2.3f, 2.8f)
        path.moveTo(2.3f, 6f); path.lineTo(2.3f, 2.8f)
        stroke(c, line, 1.2f)
        c.restore()
    }

    private fun sweat(c: Canvas, now: Long) {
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

    private fun zzz(c: Canvas, now: Long) {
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

    override fun drawTrail(c: Canvas, u: Float, alpha: Float, variant: Int) {
        fill.color = if (variant % 2 == 0) stripe else orange // 深淺底色都看得清楚
        fill.alpha = (alpha * 225).toInt().coerceIn(0, 255)
        r.set(-4.2f * u, -.8f * u, 4.2f * u, 5.6f * u)
        c.drawOval(r, fill)
        c.drawCircle(-5f * u, -2.4f * u, 1.7f * u, fill)
        c.drawCircle(-1.8f * u, -4.8f * u, 1.8f * u, fill)
        c.drawCircle(1.8f * u, -4.8f * u, 1.8f * u, fill)
        c.drawCircle(5f * u, -2.4f * u, 1.7f * u, fill)
        fill.alpha = 255
    }
}
