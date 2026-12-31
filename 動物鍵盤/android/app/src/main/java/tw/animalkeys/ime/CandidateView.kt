package tw.animalkeys.ime

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.widget.OverScroller
import tw.animalkeys.ime.zhuyin.Compose
import kotlin.math.abs

/**
 * 候選字列。上面一小排是正在輸入的注音（點一下可以改選那個字），下面是候選字，可以左右滑。
 * 按 ﹀ 會展開成整頁。沒有候選字時完全透明，也不攔截觸控。
 */
@SuppressLint("ViewConstructor")
class CandidateView(ctx: Context, private val host: Host) : View(ctx) {
    interface Host {
        fun onCandidate(index: Int, x: Float, y: Float)
        fun onSegment(index: Int)
        fun onDismiss()
    }

    private class Cell(val index: Int, val r: RectF)

    private val d = resources.displayMetrics.density
    private var palette = Palette.light
    private var stripH = 0f
    private var slotW = 0f
    private var slotLeft = false
    private var data = Compose()
    private var cells: List<Cell> = emptyList()
    private var segs: List<Cell> = emptyList()
    private var contentW = 0f
    private var contentH = 0f
    var expanded = false; private set
    val active get() = data.active

    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bold = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    private val r = RectF()
    private val scroller = OverScroller(ctx)
    private var scroll = 0f
    private var velocity: VelocityTracker? = null
    private val slop = ViewConfiguration.get(ctx).scaledTouchSlop
    private var x0 = 0f; private var y0 = 0f; private var lastPos = 0f
    private var dragging = false
    private var pressed = -1

    private val rowTop get() = SEG_H * d
    private val left get() = if (slotLeft) slotW else 0f
    private val right get() = (if (slotLeft) width.toFloat() else width - slotW) - ARROW_W * d

    fun configure(p: Palette, stripH: Float, slotW: Float, slotLeft: Boolean) {
        palette = p; this.stripH = stripH; this.slotW = slotW; this.slotLeft = slotLeft
        expanded = false; layoutCells()
    }

    fun show(c: Compose) {
        if (c == data) return
        val changed = c.candidates != data.candidates
        data = c
        if (!c.active || c.suggesting) expanded = false
        if (changed) { scroll = 0f; scroller.forceFinished(true) }
        layoutCells()
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) = layoutCells()

    private fun size(s: String): Float {
        text.typeface = Typeface.DEFAULT
        text.textSize = 20 * d
        return (text.measureText(s) + 22 * d).coerceAtLeast(50 * d)
    }

    private fun layoutCells() {
        if (width == 0) return
        val out = ArrayList<Cell>(data.candidates.size)
        if (!expanded) {
            var x = 0f
            data.candidates.forEachIndexed { i, s -> val w = size(s); out += Cell(i, RectF(x, rowTop, x + w, stripH)); x += w }
            contentW = x
        } else {
            val h = 46 * d
            var x = 0f; var y = 0f; var from = 0
            // 每一排寬度補滿，格子看起來整齊
            fun fillRow() {
                if (from >= out.size) return
                val extra = (width - x) / (out.size - from)
                var px = 0f
                for (k in from until out.size) { val c = out[k].r; val w = c.width() + extra; c.set(px, c.top, px + w, c.bottom); px += w }
                from = out.size
            }
            data.candidates.forEachIndexed { i, s ->
                val w = size(s).coerceAtMost(width.toFloat())
                if (x + w > width) { fillRow(); x = 0f; y += h }
                out += Cell(i, RectF(x, y, x + w, y + h)); x += w
            }
            contentH = y + h
        }
        cells = out
        // 注音列：放不下時靠右對齊，讓最新輸入的看得到
        text.typeface = Typeface.DEFAULT
        text.textSize = 13.5f * d
        var x = 0f
        val s = data.segments.mapIndexed { i, t -> val w = (text.measureText(t) + 9 * d).coerceAtLeast(26 * d); Cell(i, RectF(x, 0f, x + w, rowTop + 2 * d)).also { x += w } }
        val room = right + ARROW_W * d - left - 6 * d
        val focus = data.focus
        val shift = when {
            x <= room -> 0f
            focus >= 0 -> (s[focus].r.centerX() - room / 2).coerceIn(0f, x - room)
            else -> x - room
        }
        s.forEach { it.r.offset(left + 4 * d - shift, 0f) }
        segs = s
        scroll = scroll.coerceIn(0f, maxScroll())
        invalidate()
    }

    private fun maxScroll() = (if (expanded) contentH - (height - stripH) else contentW - (right - left)).coerceAtLeast(0f)

    override fun onDraw(c: Canvas) {
        if (!data.active) return
        if (scroller.computeScrollOffset()) { scroll = scroller.currX.toFloat().coerceIn(0f, maxScroll()); postInvalidateOnAnimation() }
        fill.color = palette.bg
        c.drawRect(left, 0f, right + ARROW_W * d, stripH, fill)
        drawSegments(c)
        if (expanded) {
            fill.color = palette.bg
            c.drawRect(0f, stripH, width.toFloat(), height.toFloat(), fill)
            c.save(); c.clipRect(0f, stripH, width.toFloat(), height.toFloat()); c.translate(0f, stripH - scroll)
            for (k in cells) if (k.r.bottom > scroll && k.r.top < scroll + height) drawCell(c, k, 1.5f * d)
            c.restore()
        }
        if (!expanded) {
            c.save(); c.clipRect(left, rowTop, right, stripH); c.translate(left - scroll, 0f)
            for (k in cells) if (k.r.right > scroll && k.r.left < scroll + right - left) {
                drawCell(c, k, 0f)
                fill.color = palette.key
                if (palette.dark && k.index > 0) c.drawRect(k.r.left - .5f * d, rowTop + 8 * d, k.r.left + .5f * d, stripH - 8 * d, fill)
            }
            c.restore()
            if (scroll < maxScroll() - 1) { fill.color = palette.fn; c.drawRect(right, rowTop + 9 * d, right + d, stripH - 9 * d, fill) }
        }
        val cx = right + ARROW_W * d / 2
        val cy = (rowTop + stripH) / 2
        when {
            data.suggesting -> { // ×
                fill.color = palette.hint; fill.strokeWidth = 1.8f * d; fill.strokeCap = Paint.Cap.ROUND
                val s = 5 * d
                c.drawLine(cx - s, cy - s, cx + s, cy + s, fill); c.drawLine(cx + s, cy - s, cx - s, cy + s, fill)
            }
            expanded -> { c.save(); c.rotate(180f, cx, cy); Icons.draw(c, Icons.Icon.HIDE, cx, cy, 22 * d, palette.accent); c.restore() }
            else -> Icons.draw(c, Icons.Icon.HIDE, cx, cy, 22 * d, palette.hint)
        }
    }

    private fun drawSegments(c: Canvas) {
        text.textSize = 13.5f * d
        c.save(); c.clipRect(left, 0f, right + ARROW_W * d, stripH)
        if (data.suggesting) {
            text.typeface = Typeface.DEFAULT; text.color = palette.hint; text.textSize = 11.5f * d
            c.drawText("聯想", left + 21 * d, rowTop - 4.5f * d, text)
        }
        for (s in segs) {
            val on = s.index == data.focus
            if (on) {
                fill.color = palette.accent
                r.set(s.r.left + d, 1.5f * d, s.r.right - d, rowTop - .5f * d)
                c.drawRoundRect(r, 5 * d, 5 * d, fill)
            }
            text.typeface = if (on) bold else Typeface.DEFAULT
            text.color = if (on) palette.onAccent else palette.hint
            c.drawText(data.segments[s.index], s.r.centerX(), rowTop - 5 * d, text)
        }
        c.restore()
    }

    private fun drawCell(c: Canvas, k: Cell, gap: Float) {
        if (k.index == pressed) {
            fill.color = palette.pressed
            r.set(k.r); r.inset(2 * d, 2 * d); c.drawRoundRect(r, 8 * d, 8 * d, fill)
        } else if (gap > 0) {
            fill.color = palette.key
            r.set(k.r); r.inset(gap, gap); c.drawRoundRect(r, 6 * d, 6 * d, fill)
        }
        val s = data.candidates[k.index]
        val first = k.index == 0 && !data.suggesting
        text.typeface = if (first) bold else Typeface.DEFAULT
        text.color = if (first) palette.accent else palette.text
        text.textSize = 20 * d
        val w = text.measureText(s)
        if (w > k.r.width() - 8 * d) text.textSize *= (k.r.width() - 8 * d) / w
        c.drawText(s, k.r.centerX(), k.r.centerY() + text.textSize * .36f, text)
    }

    private fun cellAt(x: Float, y: Float): Int {
        if (expanded) {
            if (y < stripH) return -1
            val py = y - stripH + scroll
            return cells.firstOrNull { it.r.contains(x, py) }?.index ?: -1
        }
        if (y < rowTop || y > stripH || x < left || x >= right) return -1
        val px = x - left + scroll
        return cells.firstOrNull { px >= it.r.left && px < it.r.right }?.index ?: -1
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (!data.active) return false
                if (!expanded && (e.y > stripH || e.x < left || e.x > right + ARROW_W * d)) return false
                scroller.forceFinished(true)
                x0 = e.x; y0 = e.y; lastPos = if (expanded) e.y else e.x
                dragging = false; pressed = cellAt(e.x, e.y)
                velocity = VelocityTracker.obtain().apply { addMovement(e) }
            }
            MotionEvent.ACTION_MOVE -> {
                velocity?.addMovement(e)
                val pos = if (expanded) e.y else e.x
                if (!dragging && abs(pos - if (expanded) y0 else x0) > slop) { dragging = true; pressed = -1; lastPos = pos }
                if (dragging) { scroll = (scroll + lastPos - pos).coerceIn(0f, maxScroll()); lastPos = pos }
            }
            MotionEvent.ACTION_UP -> {
                if (dragging) velocity?.let {
                    it.addMovement(e); it.computeCurrentVelocity(1000)
                    val v = if (expanded) it.yVelocity else it.xVelocity
                    scroller.fling(scroll.toInt(), 0, -v.toInt(), 0, 0, maxScroll().toInt(), 0, 0)
                } else tap(e.x, e.y)
                end()
            }
            MotionEvent.ACTION_CANCEL -> end()
        }
        invalidate()
        return true
    }

    private fun end() { velocity?.recycle(); velocity = null; dragging = false; pressed = -1 }

    private fun tap(x: Float, y: Float) {
        val hit = cellAt(x, y)
        when {
            hit >= 0 -> host.onCandidate(hit, x, y)
            y < rowTop && !data.suggesting -> segs.firstOrNull { x >= it.r.left && x < it.r.right }?.let { host.onSegment(it.index) }
            x >= right && y in rowTop..stripH -> if (data.suggesting) host.onDismiss() else {
                expanded = !expanded; scroll = 0f; layoutCells()
            }
        }
    }

    private companion object { const val SEG_H = 20f; const val ARROW_W = 36f }
}
