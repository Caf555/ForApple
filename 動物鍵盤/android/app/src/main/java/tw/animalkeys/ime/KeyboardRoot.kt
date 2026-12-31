package tw.animalkeys.ime

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import android.widget.FrameLayout
import tw.animalkeys.ime.animal.AnimalView
import tw.animalkeys.ime.animal.Cat
import tw.animalkeys.ime.core.KeyboardState

/** 三層疊在一起：按鍵、動物、長按選單。 */
@SuppressLint("ViewConstructor")
class KeyboardRoot(ctx: Context, host: KeyboardView.Host, clock: () -> Long = SystemClock::uptimeMillis) : FrameLayout(ctx) {
    val keys = KeyboardView(ctx, host)
    val animals = AnimalView(ctx, Cat(), clock)
    private val popup = object : View(ctx) {
        override fun onDraw(c: Canvas) = keys.drawPopup(c)
        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(event: MotionEvent) = false
    }
    private val d = resources.displayMetrics.density
    private var left = false
    private var accent = 0

    init {
        addView(keys, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        addView(animals, LayoutParams(LayoutParams.MATCH_PARENT, 0))
        addView(popup, LayoutParams(LayoutParams.MATCH_PARENT, 0))
        // 新版 Android 的鍵盤會延伸到導覽列底下，要自己讓出空間
        setOnApplyWindowInsetsListener { v, insets ->
            if (Build.VERSION.SDK_INT >= 30) {
                val b = insets.getInsets(WindowInsets.Type.systemBars())
                v.setPadding(b.left, 0, b.right, b.bottom)
            }
            insets
        }
    }

    override fun onAttachedToWindow() { super.onAttachedToWindow(); requestApplyInsets() }

    fun apply(prefs: Prefs, enterLabel: String, secret: Boolean) {
        val conf = resources.configuration
        val night = conf.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        val palette = if (prefs.theme == 2 || (prefs.theme == 0 && night)) Palette.dark else Palette.light
        val landscape = conf.orientation == Configuration.ORIENTATION_LANDSCAPE
        val rowH = (if (landscape) 40 else 53) * d * prefs.height / 100f
        val on = prefs.effects != Effects.OFF
        val saving = (context.getSystemService(Context.POWER_SERVICE) as PowerManager).isPowerSaveMode
        left = prefs.animalLeft
        accent = palette.accent
        setBackgroundColor(palette.bg)
        keys.configure(palette, rowH, if (on) SLOT * d else 0f, left, enterLabel, secret)
        animals.visibility = if (on) VISIBLE else GONE
        animals.particles = prefs.effects == Effects.FULL && !saving
        animals.showCombo = prefs.combo
        animals.secret = secret
        popup.layoutParams = popup.layoutParams.apply { height = keysHeight() }
        animals.layoutParams = animals.layoutParams.apply { height = keysHeight() }
        placeAnimal()
        animals.wake()
    }

    private fun keysHeight() = (keys.stripH + keys.rowH * 4 + 4 * d).toInt()

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        super.onLayout(changed, l, t, r, b)
        if (changed) placeAnimal()
    }

    private fun placeAnimal() {
        val w = keys.width
        if (w > 0) animals.place(if (left) SLOT * d / 2 else w - SLOT * d / 2, keys.stripH + 1 * d, accent)
    }

    fun show(s: KeyboardState) = keys.show(s)
    fun popupChanged() = popup.invalidate()

    companion object { const val SLOT = 74 }
}
