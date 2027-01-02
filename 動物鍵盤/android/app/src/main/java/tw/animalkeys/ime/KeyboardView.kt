package tw.animalkeys.ime

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.view.MotionEvent
import android.view.View
import tw.animalkeys.ime.core.*
import kotlin.math.abs
import kotlin.math.min

enum class Tool { SETTINGS, ANIMAL, SYMBOLS, KAOMOJI, WIDTH, HIDE }

/** 畫按鍵並處理觸控。動物畫在另一層，不會拖慢這裡。 */
@SuppressLint("ViewConstructor")
class KeyboardView(ctx: Context, private val host: Host) : View(ctx) {
    interface Host {
        fun onKey(key: Key)
        fun onText(text: String)
        fun onTool(tool: Tool)
        fun onTab(index: Int)
        fun onMoveCursor(step: Int)
        fun onGlobeLong()
        /** 手指碰到按鍵：給震動、聲音與動物用。 */
        fun onTouchKey(kind: Kind, x: Float, y: Float)
        fun onReleaseAll()
        fun onPopupChanged()
    }

    private class Slot(val key: Key, val hit: RectF, val face: RectF)
    private class Touch(val id: Int, val slot: Slot, val x0: Float) {
        var x = x0
        var done = false
        var popup: List<String>? = null
        var popupLeft = 0f
        var pick = 0
        var swipeAt = Float.NaN
        /** 符號條：按到第幾個、按下時的位置與捲動量、是否已變成捲動 */
        var item = -1
        var y0 = 0f
        var scroll0 = 0f
        var scrolling = false
        var longPress: Runnable? = null
    }

    private val d = resources.displayMetrics.density
    private var palette = Palette.light
    private var state = KeyboardState()
    private var layout = Layouts.build(state)
    private var slots: List<Slot> = emptyList()
    private var enterLabel = ""
    /** 密碼欄位不顯示按下的反應，避免旁人看出密碼。 */
    private var secret = false
    private var slotW = 0f
    private var slotLeft = false
    private val touches = ArrayList<Touch>()
    /** 數字模式左側符號條的捲動量 */
    private var sideScroll = 0f
    /** 符號頁、數字模式與數字欄位固定半形，不顯示「全／半」 */
    private val halfOnly get() = state.mode != Mode.ABC && state.mode != Mode.PANEL

    private var scale = 1f
    private var landscape = false
    /** 觸控校正（dp）：手指實際落點通常偏向目標的一側，判定前先往回修正 */
    private var fixX = 0f
    private var fixY = 0f
    /** 按鍵區高度。所有語言與版面都等高，切換時畫面不會跳動。 */
    val areaH get() = (if (landscape) 160 else 264) * d * scale
    /** 第 [i] 排上緣的位置 */
    fun rowTop(i: Int) = stripH + areaH * layout.top(i)
    val stripH = 58 * d
    /** 按鍵區下方的留白。和 Gboard 一樣高，手指習慣的位置才對得上。 */
    val bottomH = 9 * d
    /** 有候選字時，工具列讓給候選字 */
    var stripBusy = false
        set(v) { if (field != v) { field = v; invalidate() } }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bold = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    private val r = RectF()

    fun configure(palette: Palette, scale: Float, landscape: Boolean, animalWidth: Float, animalLeft: Boolean, enterLabel: String, secret: Boolean, fixX: Int = 0, fixY: Int = 0) {
        this.fixX = fixX * d; this.fixY = fixY * d
        this.palette = palette; this.scale = scale; this.landscape = landscape; this.slotW = animalWidth; this.slotLeft = animalLeft
        this.enterLabel = enterLabel; this.secret = secret
        setBackgroundColor(palette.bg)
        requestLayout(); relayout()
    }

    fun show(s: KeyboardState) {
        if (s == state) return
        if (s.mode != state.mode) sideScroll = 0f
        state = s
        layout = Layouts.build(s)
        relayout()
    }

    override fun onMeasure(w: Int, h: Int) =
        setMeasuredDimension(MeasureSpec.getSize(w), (stripH + areaH + bottomH).toInt())

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) = relayout()

    private fun relayout() {
        if (width == 0) return
        val side = 2 * d
        val unit = (width - side * 2) / layout.cols
        slots = layout.rows.flatMapIndexed { ri, row ->
            var x = side + (layout.cols - row.sumOf { it.w.toDouble() }.toFloat()) * unit / 2
            val y = rowTop(ri)
            val last = ri == layout.rows.lastIndex
            row.mapIndexed { i, k ->
                val x1 = x + k.w * unit
                // 觸控範圍延伸到邊緣，按鍵之間沒有死角
                val end = rowTop(ri + k.span)
                val face = RectF(x + 2.3f * d, y + 3 * d, x1 - 2.3f * d, if (layout.slim && !last) y + (end - y) * .76f else end - 3 * d)
                // 觸控的分界在兩排按鍵空隙的正中間
                val hit = RectF(if (i == 0) 0f else x, y, if (i == row.lastIndex) width.toFloat() else x1, if (last) end else (face.bottom + end + 3 * d) / 2)
                x = x1
                Slot(k, hit, face)
            }
        }
        invalidate()
    }

    // ---------------------------------------------------------------- 繪製

    override fun onDraw(c: Canvas) {
        if (stripBusy) Unit else if (state.mode == Mode.PANEL) drawTabs(c) else drawTools(c)
        for (s in slots) if (s.key.kind != Kind.BLANK) drawKey(c, s)
    }

    private fun stripRange(): Pair<Float, Float> =
        if (slotLeft) slotW to width.toFloat() else 0f to width - slotW

    private fun drawTools(c: Canvas) {
        val a = stripRange().first
        tools.forEachIndexed { i, tool ->
            val x = a + toolW * (i + .5f)
            val icon = when (tool) {
                Tool.SETTINGS -> Icons.Icon.GEAR
                Tool.ANIMAL -> Icons.Icon.PAW
                Tool.SYMBOLS -> Icons.Icon.SYMBOLS
                Tool.KAOMOJI -> Icons.Icon.KAOMOJI
                Tool.HIDE -> Icons.Icon.HIDE
                Tool.WIDTH -> { if (!halfOnly) drawWidthKey(c, x, stripH / 2); return@forEachIndexed }
            }
            Icons.draw(c, icon, x, stripH / 2, 22 * d, palette.hint)
        }
    }

    /** 關閉特效時沒有動物可換，就不顯示那個按鈕 */
    private val tools get() = if (slotW > 0) Tool.entries else Tool.entries - Tool.ANIMAL
    private val toolW get() = stripRange().let { (a, b) -> min((b - a) / tools.size, 64 * d) }

    private fun drawTabs(c: Canvas) {
        val (a, b) = stripRange()
        val w = (b - a) / Symbols.tabs.size
        text.typeface = bold
        Symbols.tabs.forEachIndexed { i, t ->
            val x = a + w * (i + .5f)
            text.color = if (i == state.tab) palette.accent else palette.hint
            fit(t.name, 14 * d, w - 3 * d)
            c.drawText(t.name, x, stripH / 2 + text.textSize * .36f, text)
            if (i == state.tab) {
                fill.color = palette.accent
                r.set(x - 11 * d, stripH - 11 * d, x + 11 * d, stripH - 8.5f * d)
                c.drawRoundRect(r, d, d, fill)
            }
        }
    }

    private fun drawKey(c: Canvas, s: Slot) {
        val k = s.key
        val f = s.face
        if (k.kind == Kind.SIDE) return drawSide(c, s)
        val down = !secret && touches.any { !it.done && it.slot.key === k }
        val toSymbols = k.kind == Kind.TO_SYM1 && state.mode == Mode.CALC
        val action = k.kind == Kind.ENTER
        val plain = !k.stacked && !k.tinted && (toSymbols || k.kind == Kind.TO_CALC || k.kind == Kind.TEXT || k.kind == Kind.SPACE || k.kind == Kind.CODE || k.kind == Kind.GLOBE)
        val pill = action || (k.kind == Kind.TO_SYM1 && !toSymbols) || k.kind == Kind.TO_ABC
        val round = if (pill) min(f.height() / 2, 24 * d) else 8 * d
        fill.color = palette.shadow
        r.set(f.left, f.top + 1.4f * d, f.right, f.bottom + 1.4f * d)
        if (palette.shadow != 0) c.drawRoundRect(r, round, round, fill)
        fill.color = when {
            down -> palette.pressed
            action -> palette.action
            plain -> palette.key
            else -> palette.fn
        }
        r.set(f)
        if (down) r.offset(0f, 1.2f * d)
        c.drawRoundRect(r, round, round, fill)
        val cx = r.centerX()
        val cy = r.centerY()
        val fg = if (action) palette.onAction else palette.text
        fun icon(i: Icons.Icon) = Icons.draw(c, i, cx, cy, 21 * d, fg)
        when (k.kind) {
            Kind.TEXT -> if (k.stacked) {
                label(c, k.more[0], cx, r.top + r.height() * .28f, 21 * d, r.width(), fg)
                label(c, k.text, cx, r.top + r.height() * .70f, 21 * d, r.width(), fg)
            } else if (k.face) {
                Icons.draw(c, Icons.Icon.KAOMOJI, cx, r.top + r.height() * .27f, 15 * d, fg)
                label(c, k.text, cx, r.top + r.height() * .70f, 21 * d, r.width(), fg)
            } else {
                if (k.showHint) {
                    text.typeface = Typeface.DEFAULT
                    text.color = palette.hint
                    text.textSize = 10.5f * d
                    c.drawText(k.more[0], r.right - 7.5f * d, r.top + 11.5f * d, text)
                }
                label(c, k.text, cx, cy, if (k.text.length > 2) 17 * d else if (state.mode == Mode.CALC && k.text[0].isDigit()) 28 * d else 22 * d, r.width() - 4 * d, fg)
            }
            Kind.CODE -> {
                if (k.showHint) {
                    text.typeface = Typeface.DEFAULT
                    text.color = palette.hint
                    text.textSize = 12.5f * d
                    c.drawText(k.more[0], r.right - 2.5f * d - text.measureText(k.more[0]) / 2, r.top + 12.5f * d, text)
                }
                if (k.text[0] in "ˊˇˋ˙") tone(c, k.text, cx, cy, fg)
                else glyph(c, k.text, cx, cy, if (k.showHint) 17.4f * d else 22 * d, fg)
            }
            Kind.SPACE -> if (state.mode == Mode.ABC || (layout.slim && !state.lang.chinese)) label(c, if (state.quick && state.lang == Lang.CANGJIE) "速成" else state.lang.label, cx, cy, 13 * d, r.width() - 6 * d, palette.hint) else icon(Icons.Icon.SPACE)
            Kind.SHIFT -> Icons.draw(
                c, when (state.shift) { Shift.OFF -> Icons.Icon.SHIFT; Shift.ON -> Icons.Icon.SHIFT_ON; Shift.LOCK -> Icons.Icon.SHIFT_LOCK },
                cx, cy, 21 * d, if (state.shift == Shift.OFF) fg else palette.accent,
            )
            Kind.DELETE -> icon(Icons.Icon.DELETE)
            Kind.ENTER -> if (enterLabel.isEmpty()) icon(Icons.Icon.ENTER) else label(c, enterLabel, cx, cy, 15 * d, r.width() - 6 * d, fg)
            Kind.GLOBE -> icon(Icons.Icon.GLOBE)
            Kind.WIDTH -> drawWidthKey(c, cx, cy)
            Kind.TO_ABC -> label(c, if (state.lang.chinese) "返回" else "ABC", cx, cy, 15 * d, r.width() - 6 * d, fg)
            Kind.TO_SYM1 -> label(c, if (toSymbols) "!?#" else "?123", cx, cy, 15 * d, r.width() - 6 * d, fg)
            Kind.TO_SYM2 -> label(c, "=\\<", cx, cy, 15 * d, r.width() - 6 * d, fg)
            Kind.TO_CALC -> { label(c, "1 2", cx, cy - 7 * d, 14 * d, r.width(), fg); label(c, "3 4", cx, cy + 7 * d, 14 * d, r.width(), fg) }
            Kind.TO_PANEL -> icon(Icons.Icon.SYMBOLS)
            Kind.PREV -> icon(Icons.Icon.PREV)
            Kind.NEXT -> icon(Icons.Icon.NEXT)
            Kind.BLANK, Kind.SIDE -> {}
        }
    }

    // 符號條一次露出 4 個多一點，看得出下面還有
    private fun sideItemH(s: Slot) = s.face.height() / 4.4f
    private fun sideMax(s: Slot) = sideItemH(s) * s.key.more.size - s.face.height()

    private fun drawSide(c: Canvas, s: Slot) {
        val f = s.face
        val h = sideItemH(s)
        fill.color = palette.fn
        c.drawRoundRect(f, 8 * d, 8 * d, fill)
        c.save()
        c.clipRect(f)
        val pressed = if (secret) null else touches.firstOrNull { !it.done && !it.scrolling && it.slot === s }
        s.key.more.forEachIndexed { i, item ->
            val y = f.top + h * i - sideScroll
            if (y + h < f.top || y > f.bottom) return@forEachIndexed
            if (pressed?.item == i) {
                fill.color = palette.pressed
                r.set(f.left + 3 * d, y + 2 * d, f.right - 3 * d, y + h - 2 * d)
                c.drawRoundRect(r, 6 * d, 6 * d, fill)
            }
            label(c, item, f.centerX(), y + h / 2, 20 * d, f.width(), palette.text)
        }
        c.restore()
        val track = f.height() - 16 * d
        val bar = track * f.height() / (h * s.key.more.size)
        val top = f.top + 8 * d + (track - bar) * sideScroll / sideMax(s)
        fill.color = palette.hint
        r.set(f.right - 3.5f * d, top, f.right - 2 * d, top + bar)
        c.drawRoundRect(r, d, d, fill)
    }

    /** 「全／半」鍵：目前狀態用主色大字，另一個用灰色小字。 */
    private fun drawWidthKey(c: Canvas, cx: Float, cy: Float) {
        val on = if (state.full) "全" else "半"
        val off = if (state.full) "半" else "全"
        text.typeface = bold
        text.color = palette.accent
        text.textSize = 17 * d
        c.drawText(on, cx - 5 * d, cy + 5 * d, text)
        text.typeface = Typeface.DEFAULT
        text.color = palette.hint
        text.textSize = 10 * d
        c.drawText(off, cx + 9.5f * d, cy + 8 * d, text)
    }

    private fun fit(s: String, size: Float, maxW: Float) {
        text.textSize = size
        val w = text.measureText(s)
        if (w > maxW) text.textSize = size * maxW / w
    }

    private fun label(c: Canvas, s: String, x: Float, y: Float, size: Float, maxW: Float, color: Int) {
        text.typeface = Typeface.DEFAULT
        text.color = color
        fit(s, size, maxW)
        c.drawText(s, x, y + text.textSize * .36f, text)
    }

    /** 聲調符號在字型裡又小又偏高，稍微放大並依實際筆畫置中。 */
    private fun tone(c: Canvas, s: String, x: Float, y: Float, color: Int) {
        text.typeface = bold
        text.color = color
        text.textSize = 28 * d
        text.getTextBounds(s, 0, s.length, bounds)
        c.drawText(s, x + text.measureText(s) / 2 - bounds.exactCenterX(), y - bounds.exactCenterY(), text)
    }
    private val bounds = android.graphics.Rect()

    /** 注音與倉頡字母。每支手機的字型高低不同，所以實際量過再置中，同一排的字仍維持對齊。 */
    private fun glyph(c: Canvas, s: String, x: Float, y: Float, size: Float, color: Int) {
        text.typeface = Typeface.DEFAULT
        text.color = color
        text.textSize = size
        c.drawText(s, x, y - size * (if (s[0] in 'ㄅ'..'ㄩ') zhuyinMid else hanMid), text)
    }
    private val zhuyinMid by lazy { middle("ㄅㄆㄇㄓㄖㄙ") }
    private val hanMid by lazy { middle("田口日木金") }

    /** 字的中線相對於基線的位置（以字級為 1，往上是負的）。 */
    private fun middle(sample: String): Float {
        val p = Paint().apply { typeface = Typeface.DEFAULT; textSize = 200f }
        p.getTextBounds(sample, 0, sample.length, bounds)
        return bounds.exactCenterY() / 200f
    }

    /** 長按選單，由最上層呼叫，才不會被動物蓋住。 */
    fun drawPopup(c: Canvas) {
        val t = touches.firstOrNull { !it.done && it.popup != null } ?: return
        val items = t.popup!!
        val w = cellW(items.size)
        val h = 46 * d
        val top = popupTop(t)
        r.set(t.popupLeft - 4 * d, top - 3 * d, t.popupLeft + w * items.size + 4 * d, top + h + 3 * d)
        // 外圈用底色隔開，才不會和後面的按鍵混在一起
        fill.color = palette.bg
        r.inset(-3 * d, -3 * d); c.drawRoundRect(r, 14 * d, 14 * d, fill); r.inset(3 * d, 3 * d)
        fill.color = palette.key
        c.drawRoundRect(r, 11 * d, 11 * d, fill)
        items.forEachIndexed { i, s ->
            val x = t.popupLeft + w * i
            if (i == t.pick) {
                fill.color = palette.accent
                r.set(x, top, x + w, top + h)
                c.drawRoundRect(r, 9 * d, 9 * d, fill)
            }
            label(c, s, x + w / 2, top + h / 2, 21 * d, w - 5 * d, if (i == t.pick) palette.onAccent else palette.text)
        }
    }

    private fun cellW(n: Int) = min(44 * d, (width - 12 * d) / n)
    private fun popupTop(t: Touch) = (t.slot.face.top - 50 * d).coerceAtLeast(3 * d)

    // ---------------------------------------------------------------- 觸控

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                // 兩手快打時，後一鍵按下就先送出前一鍵，順序不會亂
                touches.filter { !it.done }.forEach { finish(it) }
                val i = e.actionIndex
                down(e.getPointerId(i), e.getX(i), e.getY(i))
            }
            MotionEvent.ACTION_MOVE -> for (t in touches) {
                val i = e.findPointerIndex(t.id)
                if (i >= 0 && !t.done) move(t, e.getX(i), e.getY(i))
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                val id = e.getPointerId(e.actionIndex)
                touches.firstOrNull { it.id == id }?.let { t ->
                    if (!t.done) finish(t)
                    touches.remove(t)
                }
                if (touches.isEmpty()) host.onReleaseAll()
            }
            MotionEvent.ACTION_CANCEL -> cancelTouches()
        }
        invalidate()
        return true
    }

    fun cancelTouches() {
        touches.forEach { it.longPress?.let(::removeCallbacks); it.done = true }
        touches.clear()
        host.onReleaseAll()
        host.onPopupChanged()
    }

    private fun down(id: Int, x: Float, rawY: Float) {
        if (rawY < stripH) return stripTap(x)
        val y = (rawY - fixY).coerceIn(stripH, stripH + areaH - 1)
        val tx = (x + fixX).coerceIn(0f, width - 1f)
        val s = slots.firstOrNull { y < it.hit.bottom && tx < it.hit.right } ?: return
        if (s.key.kind == Kind.BLANK) return
        val t = Touch(id, s, x)
        touches.add(t)
        var ty = s.face.centerY()
        if (s.key.kind == Kind.SIDE) {
            t.y0 = rawY; t.scroll0 = sideScroll
            t.item = ((y - s.face.top + sideScroll) / sideItemH(s)).toInt().coerceIn(0, s.key.more.lastIndex)
            ty = y.coerceIn(s.face.top, s.face.bottom)
        }
        host.onTouchKey(s.key.kind, s.face.centerX(), ty)
        when (s.key.kind) {
            Kind.SHIFT -> { t.done = true; host.onKey(s.key) }
            Kind.DELETE -> { host.onKey(s.key); repeatDelete(t, 0) }
            Kind.GLOBE -> later(t, 420) { t.done = true; host.onGlobeLong() }
            Kind.TEXT, Kind.CODE -> if (s.key.face) later(t, 420) { t.done = true; host.onTool(Tool.KAOMOJI) } else if (s.key.more.isNotEmpty()) later(t, 330) { openPopup(t) }
            else -> {}
        }
    }

    private fun stripTap(x: Float) {
        val (a, b) = stripRange()
        if (x < a || x > b) return
        if (state.mode == Mode.PANEL) {
            host.onTab(((x - a) / (b - a) * Symbols.tabs.size).toInt().coerceIn(0, Symbols.tabs.size - 1))
            return
        }
        val tool = tools.getOrNull(((x - a) / toolW).toInt()) ?: return
        if (tool != Tool.WIDTH || !halfOnly) host.onTool(tool)
    }

    private inline fun later(t: Touch, ms: Long, crossinline block: () -> Unit) {
        val run = Runnable { if (!t.done) { block(); invalidate() } }
        t.longPress = run
        postDelayed(run, ms)
    }

    private fun repeatDelete(t: Touch, n: Int) {
        val wait = when { n == 0 -> 400L; n < 12 -> 75L; else -> 38L }
        later(t, wait) {
            host.onTouchKey(Kind.DELETE, t.slot.face.centerX(), t.slot.face.centerY())
            host.onKey(t.slot.key)
            repeatDelete(t, n + 1)
        }
    }

    private fun openPopup(t: Touch) {
        val items = t.slot.key.more
        val total = cellW(items.size) * items.size
        t.popup = items
        t.popupLeft = (t.slot.face.centerX() - cellW(items.size) / 2).coerceIn(6 * d, width - 6 * d - total)
        host.onPopupChanged()
    }

    private fun move(t: Touch, x: Float, y: Float) {
        t.x = x
        if (t.slot.key.kind == Kind.SIDE) {
            if (abs(y - t.y0) > 8 * d) t.scrolling = true
            if (t.scrolling) sideScroll = (t.scroll0 + t.y0 - y).coerceIn(0f, sideMax(t.slot))
            return
        }
        if (t.popup != null) {
            // 手指沒有明顯移動前，維持選第一個
            if (abs(x - t.x0) > 9 * d || t.pick != 0) {
                t.pick = ((x - t.popupLeft) / cellW(t.popup!!.size)).toInt().coerceIn(0, t.popup!!.size - 1)
                host.onPopupChanged()
            }
        } else if (t.slot.key.kind == Kind.SPACE) {
            if (t.swipeAt.isNaN()) { if (abs(x - t.x0) > 20 * d) t.swipeAt = x else return }
            val step = 12 * d
            while (x - t.swipeAt > step) { t.swipeAt += step; host.onMoveCursor(1) }
            while (x - t.swipeAt < -step) { t.swipeAt -= step; host.onMoveCursor(-1) }
        }
    }

    private fun finish(t: Touch) {
        t.done = true
        t.longPress?.let(::removeCallbacks)
        val popup = t.popup
        when {
            popup != null -> { host.onText(popup[t.pick]); host.onPopupChanged() }
            t.slot.key.kind == Kind.SIDE -> if (!t.scrolling) host.onText(t.slot.key.more[t.item])
            t.slot.key.kind == Kind.DELETE || !t.swipeAt.isNaN() -> {}
            else -> host.onKey(t.slot.key)
        }
    }

    override fun onDetachedFromWindow() { cancelTouches(); super.onDetachedFromWindow() }
}
