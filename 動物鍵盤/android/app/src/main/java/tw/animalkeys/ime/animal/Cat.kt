package tw.animalkeys.ime.animal

import android.graphics.Canvas
import android.graphics.Path
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.sin

/** 橘虎斑貓：懶洋洋地趴在鍵盤上緣，手臂像橡皮筋一樣伸去拍按鍵，拍完就別過頭裝沒事。 */
class Cat : Toon() {
    private fun arm(side: Int) = Limb(side, 22f, 1f) { spot.cx + (if (side < 0) -11.5f else 8.5f) * spot.u to spot.edge + (if (side < 0) -.5f else 1.5f) * spot.u }
    override val limbs = listOf(arm(-1), arm(1))
    init { last = 1 }

    override fun choose(x: Float, y: Float): Int {
        // 忙碌時左右手輪流；平常用比較近的那隻手
        val i = if (mood == Mood.BUSY) 1 - last else if (x < spot.cx) 0 else 1
        return if (limbs[i].out && !limbs[1 - i].out && mood != Mood.DELETE) 1 - i else i
    }

    // ------------------------------------------------------------ 繪製

    private val orange = 0xFFF5AE62.toInt()
    private val deep = 0xFFD98238.toInt()
    private val cream = 0xFFFFF4E4.toInt()
    private val line = 0xFF85502B.toInt()
    private val pink = 0xFFF29AA4.toInt()
    private val iris = 0xFFBFC653.toInt()
    private val headShape = Path()
    private val bodyShape = Path()

    /** 發呆時的小動作：打呵欠、舔手 */
    private fun yawn(now: Long): Float {
        val t = idleFor(now) % 13000 - 4200
        return if (t in 0..1900) sin(t / 1900.0 * Math.PI).toFloat() else 0f
    }
    private fun licking(now: Long) = idleFor(now) % 13000 in 8600..10800

    override fun draw(c: Canvas, now: Long) {
        val u = spot.u
        val t = now - moodAt
        c.save(); c.translate(spot.cx, spot.edge); c.scale(u, u)
        body(c, now)
        c.restore()
        // 伸出去的手從下巴底下出來；收著的手搭在前面
        for (a in limbs) if (behind(a)) arm(c, a, now, t, true, true) else if (tucked(a, now)) arm(c, a, now, t, true, false)
        c.save(); c.translate(spot.cx, spot.edge); c.scale(u, u)
        c.save()
        val drop = when (mood) { Mood.SLEEP -> 4.2f; Mood.BUSY -> .5f * sin(now / 50.0).toFloat(); else -> 1.6f }
        c.translate(-2f + swayX, -20f + drop + swayY + .5f * sin(now / 1100.0).toFloat())
        c.rotate(swayX * 1.5f - 2.5f - snub * 5 * face)
        c.scale(1 - swayY * .012f, 1 + swayY * .012f)
        head(c, now, t)
        c.restore()
        if (mood == Mood.CHEER) hearts(c, t, -1)
        if (mood == Mood.SLEEP) zzz(c, now)
        c.restore()
        for (a in limbs) if (!behind(a)) arm(c, a, now, t, !tucked(a, now), true)
    }

    /** 手收在下巴底下：手臂被臉蓋住，只有手掌露在前面 */
    private fun tucked(a: Limb, now: Long) = !behind(a) && mood != Mood.SECRET && !(mood == Mood.CHEER && a.side > 0)
    private fun behind(a: Limb) = mood != Mood.SECRET && a.length > 14 * spot.u

    /** 尾巴與背先一起描邊再填色，連成一整塊。 */
    private fun body(c: Canvas, now: Long) {
        val slow = sin(now / if (mood == Mood.BUSY) 160.0 else 950.0).toFloat() * if (mood == Mood.SLEEP) .3f else 1f
        val tip = sin(now / if (mood == Mood.BUSY) 160.0 else 950.0 - 1.1).toFloat()
        // 尾巴：根部粗、尾端圓，尾尖慢半拍
        for (i in 0..SEG) {
            val k = i / SEG.toFloat()
            bx[i] = 18f + 11 * sin(k * 2.3f) + (slow * 2.4f * k + tip * 4.2f * k * k)
            by[i] = -5f - 27 * k - 3 * sin(k * 3.1f)
            bw[i] = 7.4f - 1.7f * k
        }
        bodyShape.rewind()
        val b = .5f * sin(now / 1100.0).toFloat()
        bodyShape.moveTo(-17f, 1f)
        bodyShape.cubicTo(-19f, -14f, -4f, -23f - b, 9f, -22f - b)
        bodyShape.cubicTo(22f, -21f - b, 27f, -9f, 24.5f, 1f)
        bodyShape.quadTo(4f, 3f, -17f, 1f); bodyShape.close()
        drawBand(c, line, 1.9f)
        stroke(c, line, 1.9f, bodyShape)
        drawBand(c, orange)
        paint(c, orange, bodyShape)
        gloss(c, mix(orange, WHITE, .4f), .22f, 3, SEG - 6)
        // 尾巴的環紋與奶油色尾尖
        for (i in intArrayOf(6, 10, 14)) { pen.color = deep; pen.strokeWidth = bw[i] * .92f; c.drawLine(bx[i], by[i], bx[i] + (bx[i + 1] - bx[i]) * .5f, by[i] + (by[i + 1] - by[i]) * .5f, pen) }
        drawBand(c, cream, -.4f, SEG - 3)
        volume(c, 4f, -18f, 32f, bodyShape)
        path.rewind()
        wedge(19.5f, -17.5f, 13.5f, -9f, 1.5f); wedge(24f, -10f, 17.6f, -5f, 1.4f); wedge(13.4f, -21f, 9.4f, -13f, 1.4f)
        paint(c, deep)
    }

    private fun head(c: Canvas, now: Long, t: Long) {
        val yawn = yawn(now)
        // 不耐煩或別過頭時耳朵往後壓，偶爾抖一下
        val ear = (if (now % 6100 < 150) 1.4f else 0f) + snub * 1.6f + (if (mood == Mood.BUSY || mood == Mood.DELETE) 2.6f else .7f) + yawn * 2
        val p = headShape
        p.rewind()
        p.moveTo(-17.4f, -4f)
        p.quadTo(-18.2f - ear * .5f, -13f, -16.8f - ear, -21.4f + ear * .5f)
        p.quadTo(-15.8f - ear, -23.4f + ear * .5f, -13.6f - ear * .7f, -22f + ear * .4f)
        p.quadTo(-9f, -18.6f, -6.4f, -14.6f)
        p.quadTo(0f, -16.2f, 6.4f, -14.6f)
        p.quadTo(9f, -18.6f, 13.6f + ear * .7f, -22f + ear * .4f)
        p.quadTo(15.8f + ear, -23.4f + ear * .5f, 16.8f + ear, -21.4f + ear * .5f)
        p.quadTo(18.2f + ear * .5f, -13f, 17.4f, -4f)
        // 臉頰的毛
        p.quadTo(19.6f, -.6f, 21.4f, 1.4f); p.quadTo(19.6f, 2.2f, 19f, 3f); p.quadTo(20.4f, 5f, 21.2f, 6.6f); p.quadTo(18.6f, 7f, 17f, 7.6f)
        p.cubicTo(13.4f, 13.4f, 7f, 15.4f, 0f, 15.4f)
        p.cubicTo(-7f, 15.4f, -13.4f, 13.4f, -17f, 7.6f)
        p.quadTo(-18.6f, 7f, -21.2f, 6.6f); p.quadTo(-20.4f, 5f, -19f, 3f); p.quadTo(-19.6f, 2.2f, -21.4f, 1.4f); p.quadTo(-19.6f, -.6f, -17.4f, -4f)
        p.close()
        stroke(c, line, 1.9f, p)
        paint(c, orange, p)
        // 耳朵內側與絨毛
        for (s in intArrayOf(-1, 1)) {
            path.rewind()
            path.moveTo(s * 15.9f, -9f); path.quadTo(s * (16.4f + ear * .4f), -14f, s * (15.4f + ear * .85f), -19.4f + ear * .45f)
            path.quadTo(s * 11.4f, -17f, s * 9f, -13f); path.close()
            paint(c, pink)
            path.rewind(); wedge(s * 11.6f, -10f, s * (13.6f + ear * .4f), -16.4f + ear * .3f, 1.6f); wedge(s * 13.6f, -9f, s * (15f + ear * .4f), -14f, 1.3f)
            paint(c, cream)
        }
        // 額頭的 M 字與臉頰的虎斑，尾端收尖
        path.rewind()
        wedge(0f, -14.8f, 0f, -7.6f, 1.5f)
        for (s in intArrayOf(-1, 1)) {
            wedge(s * 4.6f, -14.4f, s * 3.2f, -8.4f, 1.4f)
            wedge(s * 18.4f, -1.4f, s * 12.6f, .4f, 1.2f); wedge(s * 18.2f, 4.4f, s * 13.2f, 4.2f, 1.2f)
        }
        paint(c, deep)
        volume(c, -5f, -8f, 29f, p)

        // 五官會隨視線移動；別過頭或遮眼時整個轉開
        val turn = lookX * 2.6f - face * snub * 3.4f + (if (mood == Mood.SECRET) 5f * -face * (t / 180f).coerceAtMost(1f) else 0f)
        c.save()
        c.translate(turn, lookY * 1.5f - snub * 1.6f)
        oval(c, 0f, 9.4f, 8.6f, 5f, 0x99FFF4E4.toInt())
        oval(c, -3.4f, 7.6f, 4.6f, 3.7f, cream); oval(c, 3.4f, 7.6f, 4.6f, 3.7f, cream); oval(c, 0f, 10.8f + yawn * 2.6f, 3.6f, 2.7f, cream)
        blush(c, -12f, 5.2f, 3.2f, snub); blush(c, 12f, 5.2f, 3.2f, snub)
        eyes(c, now, yawn)
        mouth(c, now, yawn)
        path.rewind()
        path.moveTo(-1.9f, 3.9f); path.quadTo(0f, 3.1f, 1.9f, 3.9f); path.quadTo(1.3f, 5.7f, 0f, 6.1f); path.quadTo(-1.3f, 5.7f, -1.9f, 3.9f); path.close()
        paint(c, 0xFFE27C88.toInt())
        // 鬍鬚
        path.rewind()
        for (s in intArrayOf(-1, 1)) {
            path.moveTo(s * 8f, 7f); path.quadTo(s * 15f, 5.2f, s * 22f, 6.6f + .5f * sin(now / 700.0).toFloat())
            path.moveTo(s * 8f, 8.8f); path.quadTo(s * 14.6f, 9f, s * 20.6f, 11.4f)
        }
        stroke(c, 0xB0FFFFFF.toInt(), .8f)
        c.restore()
        if (mood == Mood.BUSY) { vein(c, 23f, -17f, now); sweat(c, now, -19f, -9f) }
    }

    private fun eyes(c: Canvas, now: Long, yawn: Float) {
        val shut = mood == Mood.SLEEP || mood == Mood.SECRET || blinking(now) || yawn > .3f || licking(now)
        for (s in intArrayOf(-1, 1)) {
            val x = s * 7.7f; val y = -1f
            when {
                snub > .55f -> shutEye(c, x, y, 4f, true, INK)
                shut -> shutEye(c, x, y, 4f, false, INK)
                else -> eye(
                    c, x, y, 4.7f, 5f, s, iris, mix(orange, deep, .35f), line, (lid + snub * .8f).coerceAtMost(1f),
                    if (mood == Mood.BUSY || mood == Mood.DELETE) -1.3f else .55f, lookX * 1.5f, lookY * 1.3f,
                )
            }
        }
    }

    private fun mouth(c: Canvas, now: Long, yawn: Float) {
        if (yawn > .12f) { // 大呵欠
            oval(c, 0f, 8.6f + yawn * 1.6f, 1.8f + 2.4f * yawn, .8f + 4.2f * yawn, 0xFF93434A.toInt())
            oval(c, 0f, 10f + yawn * 3f, 1.2f + 1.4f * yawn, 1.6f * yawn, pink)
            return
        }
        // 嘴角一高一低，似笑非笑；不耐煩時兩邊都往下
        val cross = mood == Mood.BUSY || mood == Mood.DELETE
        val a = if (cross) 1.5f else -.6f; val b = if (cross) 1.5f else .5f
        path.rewind()
        path.moveTo(0f, 6f); path.lineTo(0f, 7.3f)
        path.quadTo(-1.2f, 9.7f - a * .4f, -4f, 8.4f + a)
        path.moveTo(0f, 7.3f); path.quadTo(1.2f, 9.7f - b * .4f, 4f, 8.4f + b)
        stroke(c, line, 1.05f)
        if (licking(now)) oval(c, -1f, 10f + .7f * sin(now / 130.0).toFloat(), 1.6f, 2.2f, pink)
    }

    private fun arm(c: Canvas, a: Limb, now: Long, t: Long, sleeve: Boolean, hand: Boolean) {
        val u = spot.u
        val s = a.side
        val sx = spot.cx + (s * 9.5f - 1 + swayX * .7f) * u
        val sy = spot.edge + (-8f + swayY) * u
        var px = a.px; var py = a.py
        val near = a.length < 14 * u
        val k = (t / 220f).coerceAtMost(1f)
        var pads = false
        when {
            mood == Mood.SECRET -> { // 雙手遮眼
                px += (s * 7.6f - 4f * face - (a.restX - spot.cx) / u - 2f) * u * k
                py = a.restY + (spot.edge - 20f * u - a.restY) * k
            }
            mood == Mood.CHEER && near && s > 0 -> { // 只肯舉一隻手，隨便揮兩下
                px += (15 + 3 * sin(t / 85.0).toFloat()) * u * k; py -= 25 * u * k; pads = true
            }
            near && s < 0 && licking(now) -> { px += 7.5f * u; py -= (8.6f + 1.3f * sin(now / 130.0).toFloat()) * u }
        }
        if (mood == Mood.DELETE && a.out && a.hit) px += 3f * u * sin(now / 28.0).toFloat()

        val dx = px - sx; val dy = py - sy
        val len = kotlin.math.hypot(dx, dy)
        val st = strain(a.length)
        if (hand) contact(c, a, 8.5f)
        // 縮回時整條手臂抖動，像放開的橡皮筋
        val wave = if (a.snapping) len * .045f else if (a.out && a.hit) .9f * u * sin(now / 17.0).toFloat() * st else 0f
        band(sx, sy, px, py, 12f * u, 10.4f * u, (len * .06f).coerceAtMost(13 * u) * s * (1 - st * .5f), wave, now / 24f, st)
        val skin = mix(orange, 0xFFFFD9A8.toInt(), st * .7f)

        // 手掌：壓下去變扁，縮回途中被拉長
        val squash = if (a.out && a.hit) 1.2f else if (a.snapping) .84f else 1f + swayY * .02f
        val ang = if (near || mood == Mood.SECRET) (if (mood == Mood.CHEER && s > 0) 160f else s * -4f)
        else Math.toDegrees(atan2((by[SEG] - by[SEG - 3]).toDouble(), (bx[SEG] - bx[SEG - 3]).toDouble())).toFloat() - 90f
        fun paw(draw: () -> Unit) { c.save(); c.translate(px, py); c.rotate(ang); c.scale(u * squash, u / squash); draw(); c.restore() }
        if (hand) paw { pawShape(); stroke(c, line, 1.9f) }
        if (sleeve) {
            drawBand(c, line, 1.9f * u)
            drawBand(c, skin)
            gloss(c, mix(skin, WHITE, .45f))
        }
        // 虎斑數量固定，手臂拉長時間距就跟著拉開
        if (sleeve && len > 20 * u) for (i in intArrayOf(5, 8, 11, 14, 17)) {
            val ddx = bx[i + 1] - bx[i]; val ddy = by[i + 1] - by[i]
            val n = kotlin.math.hypot(ddx, ddy).coerceAtLeast(.01f)
            val h = bw[i] * .44f
            pen.color = mix(deep, skin, st * .35f); pen.strokeWidth = 1.7f * u * (1 + st * .6f)
            c.drawLine(bx[i] - ddy / n * h, by[i] + ddx / n * h, bx[i] - ddy / n * h * -.2f, by[i] + ddx / n * h * -.2f, pen)
        }
        if (hand) paw {
            pawShape(); paint(c, cream)
            // 白襪子往手臂漸層
            oval(c, 0f, -5.4f, 5f, 2.6f, 0x80FFF4E4.toInt())
            volume(c, -2f, -3f, 13f)
            if (pads) { // 舉手時露出肉球
                oval(c, 0f, 1f, 2.8f, 2.2f, pink); for (i in -1..1) dot(c, i * 3.2f, 4.4f - abs(i) * .7f, 1.15f, pink)
            } else {
                path.rewind(); path.moveTo(-2.3f, 6.4f); path.quadTo(-2.6f, 4.4f, -2.1f, 3f); path.moveTo(2.3f, 6.4f); path.quadTo(2.6f, 4.4f, 2.1f, 3f)
                stroke(c, line, .95f)
            }
        }
    }

    /** 有三個圓圓腳趾的手掌 */
    private fun pawShape() {
        path.rewind()
        path.moveTo(-5.2f, -5.6f)
        path.cubicTo(-7.4f, -2.6f, -8f, 1f, -7f, 3.4f)
        path.cubicTo(-6.6f, 6.6f, -3f, 7f, -2.3f, 5.9f)
        path.cubicTo(-1.4f, 7.7f, 1.4f, 7.7f, 2.3f, 5.9f)
        path.cubicTo(3f, 7f, 6.6f, 6.6f, 7f, 3.4f)
        path.cubicTo(8f, 1f, 7.4f, -2.6f, 5.2f, -5.6f)
        path.close()
    }

    override fun drawTrail(c: Canvas, u: Float, alpha: Float, variant: Int) {
        fill.color = if (variant % 2 == 0) deep else orange // 深淺底色都看得清楚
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
