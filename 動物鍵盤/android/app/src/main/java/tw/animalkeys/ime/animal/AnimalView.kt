package tw.animalkeys.ime.animal

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import tw.animalkeys.ime.Pace
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** 動物與特效的透明圖層。不接收觸控，按鍵永遠不必等它。 */
@SuppressLint("ViewConstructor")
class AnimalView(ctx: Context, private val clock: () -> Long = SystemClock::uptimeMillis) : View(ctx) {
    private class Bit(
        val kind: Int, var x: Float, var y: Float, val vx: Float, var vy: Float,
        val born: Long, val life: Float, val rot: Float, val v: Int,
    )

    var species = Species.CAT; private set
    private var animal = species.create()
    private val d = resources.displayMetrics.density
    private val bits = ArrayList<Bit>()
    private val rnd = Random(7)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val num = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-black", Typeface.ITALIC)
    }

    /** 掉落物、漣漪、煙火 */
    var particles = true
    var showCombo = true
    var secret = false
        set(v) { field = v; settle(clock()) }
    /** 手機設定「移除動畫」時，動物只靜靜待著。 */
    private val still get() = !ValueAnimator.areAnimatorsEnabled()

    /** 多常跟著按鍵動 */
    var pace = Pace.ALWAYS
    /** 「偶爾」時，再按幾下才動一次 */
    private var skip = 1

    private var last = 0L
    private var pressedAt = 0L
    private var combo = 0
    private var comboAt = 0L
    private val recent = ArrayDeque<Long>()
    private var cheerUntil = 0L
    private var deleteUntil = 0L
    private var awakeAt = 0L
    private var accent = 0

    /** 換一隻動物，位置沿用。 */
    fun change(s: Species) {
        if (s == species) return
        val old = animal.spot
        species = s
        animal = s.create().also { it.spot.cx = old.cx; it.spot.edge = old.edge; it.spot.u = old.u }
        bits.clear()
        settle(clock())
        invalidate()
    }

    fun place(cx: Float, edge: Float, accent: Int) {
        animal.spot.cx = cx; animal.spot.edge = edge; animal.spot.u = d
        this.accent = accent
        invalidate()
    }

    /** 鍵盤打開時重新開始。 */
    fun wake() {
        bits.clear(); recent.clear(); combo = 0; cheerUntil = 0; deleteUntil = 0
        awakeAt = clock(); last = awakeAt; pressedAt = awakeAt
        settle(awakeAt)
        invalidate()
    }

    fun press(x: Float, y: Float, delete: Boolean, repeatable: Boolean) {
        if (visibility != VISIBLE || secret || still || pace == Pace.REST) return
        val now = clock()
        if (now - pressedAt > 400 && bits.isEmpty()) last = now
        if (pace == Pace.SOMETIMES) {
            // 不計連打、不惱火，悠哉地挑幾下來按
            combo = 0; recent.clear(); pressedAt = now
            if (--skip > 0) { animal.glance(x, now); settle(now); invalidate(); return }
            skip = rnd.nextInt(4, 9)
        }
        if (delete) { deleteUntil = now + 450; combo = 0; recent.clear() } else {
            deleteUntil = 0
            if (pace == Pace.ALWAYS) {
                combo = if (now - pressedAt < 1200) combo + 1 else 1
                comboAt = now
                recent.addLast(now)
            }
            if (combo == 50 || (combo > 0 && combo % 100 == 0)) firework(now)
        }
        while (recent.isNotEmpty() && now - recent.first() > 1500) recent.removeFirst()
        pressedAt = now
        settle(now)
        animal.reach(x, y, now) { hx, hy -> hit(hx, hy, now, !repeatable) }
        invalidate()
    }

    fun release() { animal.release(clock()); if (visibility == VISIBLE && pace != Pace.REST) invalidate() }

    fun cheer() {
        if (secret || still || pace == Pace.REST) return
        cheerUntil = clock() + 900
        settle(clock())
        invalidate()
    }

    private fun hit(x: Float, y: Float, now: Long, trail: Boolean) {
        if (!particles) return
        bits += Bit(RING, x, y, 0f, 0f, now, 300f, 0f, 0)
        if (trail && bits.count { it.kind == TRAIL } < 26) {
            bits += Bit(TRAIL, x + rnd.nextInt(-9, 10) * d, y + rnd.nextInt(-3, 6) * d,
                rnd.nextInt(-8, 9) * d / 1000, 14 * d / 1000, now, 1100f, rnd.nextInt(-35, 36).toFloat(), rnd.nextInt(100))
        }
    }

    private fun firework(now: Long) {
        if (!particles || !showCombo) return
        val cx = animal.spot.cx
        repeat(22) {
            val a = it * 2 * Math.PI / 22
            val s = (70 + rnd.nextInt(70)) * d / 1000
            bits += Bit(SPARK, cx, animal.spot.edge - 24 * d, (cos(a) * s).toFloat(), (sin(a) * s).toFloat(), now, 800f, 0f, it)
        }
    }

    private fun settle(now: Long) {
        animal.mood = when {
            secret -> Mood.SECRET
            pace == Pace.REST -> Mood.SLEEP
            now < cheerUntil -> Mood.CHEER
            now < deleteUntil -> Mood.DELETE
            recent.size >= 7 && now - pressedAt < 700 -> Mood.BUSY
            now - pressedAt > 14000 -> Mood.SLEEP
            else -> Mood.IDLE
        }
    }

    override fun onDraw(c: Canvas) {
        val now = clock()
        val dt = (now - last).coerceIn(0, 48).toFloat()
        last = now
        settle(now)
        animal.step(now, dt)

        val it = bits.iterator()
        while (it.hasNext()) {
            val b = it.next()
            val p = (now - b.born) / b.life
            if (p >= 1) { it.remove(); continue }
            b.x += b.vx * dt; b.y += b.vy * dt
            when (b.kind) {
                RING -> {
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = 3 * d * (1 - p)
                    paint.color = accent
                    paint.alpha = (190 * (1 - p)).toInt()
                    c.drawCircle(b.x, b.y, (9 + 19 * p) * d, paint)
                }
                TRAIL -> {
                    c.save()
                    c.translate(b.x, b.y); c.rotate(b.rot)
                    animal.drawTrail(c, d * (.85f + .15f * (1 - p)), if (p < .35f) 1f else (1 - p) / .65f, b.v)
                    c.restore()
                }
                SPARK -> {
                    b.vy += 90 * d / 1e6f * dt
                    paint.style = Paint.Style.FILL
                    paint.color = COLORS[b.v % COLORS.size]
                    paint.alpha = (255 * (1 - p)).toInt()
                    c.drawCircle(b.x, b.y, (2.6f - 1.2f * p) * d, paint)
                }
            }
        }
        drawCombo(c, now)
        animal.draw(c, now)
        schedule(now)
    }

    private fun drawCombo(c: Canvas, now: Long) {
        if (!showCombo || !particles || secret || combo < 10) return
        val age = now - comboAt
        if (age > 1200) return
        num.color = accent
        num.alpha = (255 * (1 - (age - 700).coerceAtLeast(0) / 500f)).toInt().coerceIn(0, 255)
        num.textSize = (if (age < 90) 16f - age / 30f else 13f) * d
        c.drawText("×$combo", animal.spot.cx, 12 * d, num)
    }

    /** 有動作時全速重畫；發呆時每秒約 20 張；睡著幾秒後完全停止，不耗電。 */
    private fun schedule(now: Long) {
        if (visibility != VISIBLE || still) return
        when {
            animal.moving(now) || bits.isNotEmpty() || now < cheerUntil || now < deleteUntil ||
                (combo >= 10 && now - comboAt < 1200) -> postInvalidateOnAnimation()
            now - pressedAt < (if (pace == Pace.REST) 6000 else 20000) -> postInvalidateDelayed(if (animal.mood == Mood.SECRET) 400 else 50)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent) = false

    private companion object {
        const val RING = 0; const val TRAIL = 1; const val SPARK = 2
        val COLORS = intArrayOf(0xFFE4572E.toInt(), 0xFFF3A712.toInt(), 0xFF3FA796.toInt(), 0xFF5B8DEF.toInt(), 0xFFD95D9B.toInt())
    }
}
