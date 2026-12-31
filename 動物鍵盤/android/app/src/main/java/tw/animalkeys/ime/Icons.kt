package tw.animalkeys.ime

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF

/** 線條圖示，座標以 24×24 為準。 */
object Icons {
    enum class Icon { SHIFT, SHIFT_ON, SHIFT_LOCK, DELETE, ENTER, GLOBE, HIDE, GEAR, PAW, SYMBOLS, KAOMOJI, SPACE, PREV, NEXT }

    private val PADS = listOf(4.6f to 11f, 9f to 6f, 15f to 6f, 19.4f to 11f)
    private val path = Path()
    private val oval = RectF()
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND; strokeWidth = 1.8f
    }

    fun draw(c: Canvas, icon: Icon, cx: Float, cy: Float, size: Float, color: Int) {
        c.save()
        c.translate(cx - size / 2, cy - size / 2)
        c.scale(size / 24, size / 24)
        p.color = color
        p.style = Paint.Style.STROKE
        path.rewind()
        when (icon) {
            Icon.SHIFT, Icon.SHIFT_ON, Icon.SHIFT_LOCK -> {
                path.moveTo(12f, 4f); path.lineTo(20f, 12f); path.lineTo(16f, 12f); path.lineTo(16f, 17.5f)
                path.lineTo(8f, 17.5f); path.lineTo(8f, 12f); path.lineTo(4f, 12f); path.close()
                if (icon != Icon.SHIFT) p.style = Paint.Style.FILL_AND_STROKE
                if (icon == Icon.SHIFT_LOCK) { path.moveTo(8f, 21.5f); path.lineTo(16f, 21.5f) }
            }
            Icon.PAW -> {
                p.style = Paint.Style.FILL
                path.moveTo(12f, 11.5f); path.cubicTo(17f, 11.5f, 20f, 20.5f, 15.5f, 20.5f)
                path.quadTo(12f, 19f, 8.5f, 20.5f); path.cubicTo(4f, 20.5f, 7f, 11.5f, 12f, 11.5f)
                for ((x, y) in PADS) path.addCircle(x, y, 2.3f, Path.Direction.CW)
            }
            Icon.DELETE -> {
                path.moveTo(8f, 5f); path.lineTo(21f, 5f); path.lineTo(21f, 19f); path.lineTo(8f, 19f)
                path.lineTo(2.5f, 12f); path.close()
                path.moveTo(11.5f, 9.2f); path.lineTo(17f, 14.8f); path.moveTo(17f, 9.2f); path.lineTo(11.5f, 14.8f)
            }
            Icon.ENTER -> {
                path.moveTo(19f, 6f); path.lineTo(19f, 13f); path.lineTo(5f, 13f)
                path.moveTo(9.5f, 8.5f); path.lineTo(5f, 13f); path.lineTo(9.5f, 17.5f)
            }
            Icon.GLOBE -> {
                path.addCircle(12f, 12f, 8.6f, Path.Direction.CW)
                oval.set(8f, 3.4f, 16f, 20.6f); path.addOval(oval, Path.Direction.CW)
                path.moveTo(3.6f, 12f); path.lineTo(20.4f, 12f)
            }
            Icon.HIDE -> { path.moveTo(5f, 9f); path.lineTo(12f, 16f); path.lineTo(19f, 9f) }
            Icon.PREV -> { path.moveTo(15f, 5f); path.lineTo(8f, 12f); path.lineTo(15f, 19f) }
            Icon.NEXT -> { path.moveTo(9f, 5f); path.lineTo(16f, 12f); path.lineTo(9f, 19f) }
            Icon.GEAR -> {
                // 滑桿圖樣，表示「調整設定」
                for ((i, x) in floatArrayOf(15f, 8f, 13f).withIndex()) {
                    val y = 6f + i * 6
                    path.moveTo(3.5f, y); path.lineTo(x - 2.2f, y)
                    path.moveTo(x + 2.2f, y); path.lineTo(20.5f, y)
                    path.addCircle(x, y, 2.2f, Path.Direction.CW)
                }
            }
            Icon.SYMBOLS -> {
                path.moveTo(4f, 8f); path.lineTo(11f, 8f); path.moveTo(7.5f, 4.5f); path.lineTo(7.5f, 11.5f)
                path.moveTo(14f, 5.5f); path.lineTo(19.5f, 11f); path.moveTo(19.5f, 5.5f); path.lineTo(14f, 11f)
                path.moveTo(4f, 17f); path.lineTo(11f, 17f)
                path.moveTo(14f, 15f); path.lineTo(20f, 15f); path.moveTo(14f, 19f); path.lineTo(20f, 19f)
            }
            Icon.KAOMOJI -> {
                path.moveTo(4f, 11f); path.lineTo(6.5f, 8.5f); path.lineTo(9f, 11f)
                path.moveTo(15f, 11f); path.lineTo(17.5f, 8.5f); path.lineTo(20f, 11f)
                path.moveTo(8.5f, 15f); path.quadTo(12f, 19f, 15.5f, 15f)
            }
            Icon.SPACE -> {
                path.moveTo(4f, 11f); path.lineTo(4f, 15f); path.lineTo(20f, 15f); path.lineTo(20f, 11f)
            }
        }
        c.drawPath(path, p)
        c.restore()
    }
}
