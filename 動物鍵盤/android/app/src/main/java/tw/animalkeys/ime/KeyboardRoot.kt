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
import tw.animalkeys.ime.animal.Species
import tw.animalkeys.ime.core.KeyboardState
import tw.animalkeys.ime.zhuyin.Compose

/** 四層疊在一起：按鍵、候選字、動物、長按選單。 */
@SuppressLint("ViewConstructor")
class KeyboardRoot(ctx: Context, host: KeyboardView.Host, picks: CandidateView.Host, clock: () -> Long = SystemClock::uptimeMillis) : FrameLayout(ctx) {
    val keys = KeyboardView(ctx, host)
    val candidates = CandidateView(ctx, picks)
    val animals = AnimalView(ctx, clock)
    private val popup = object : View(ctx) {
        override fun onDraw(c: Canvas) = keys.drawPopup(c)
        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(event: MotionEvent) = false
    }
    private val d = resources.displayMetrics.density
    private var left = false
    private var accent = 0
    /** 設為「隨機」時，下次打開鍵盤要換一隻 */
    var reroll = true

    init {
        addView(keys, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        addView(candidates, LayoutParams(LayoutParams.MATCH_PARENT, 0))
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
        val palette = Palette.of(prefs.tint == 1, prefs.theme == 2 || (prefs.theme == 0 && night))
        val landscape = conf.orientation == Configuration.ORIENTATION_LANDSCAPE
        val on = prefs.effects != Effects.OFF
        if (prefs.animal in Species.entries.indices) animals.change(Species.entries[prefs.animal])
        else if (reroll) animals.change(Species.entries.random())
        reroll = false
        val saving = (context.getSystemService(Context.POWER_SERVICE) as PowerManager).isPowerSaveMode
        left = prefs.animalLeft
        accent = palette.accent
        setBackgroundColor(palette.bg)
        candidates.configure(palette, keys.stripH, if (on) SLOT * d else 0f, left)
        keys.configure(palette, prefs.height / 100f, landscape, if (on) SLOT * d else 0f, left, enterLabel, secret, prefs.fixX, prefs.fixY)
        animals.visibility = if (on) VISIBLE else GONE
        animals.particles = prefs.effects == Effects.FULL && !saving
        animals.showCombo = prefs.combo
        animals.pace = prefs.pace
        animals.secret = secret
        matchHeight()
        placeAnimal()
        animals.wake()
    }

    /** 上面幾層和按鍵一樣高。 */
    private fun matchHeight() {
        val h = keysHeight()
        for (v in listOf(candidates, animals, popup)) if (v.layoutParams.height != h) v.layoutParams = v.layoutParams.apply { height = h }
    }

    private fun keysHeight() = (keys.stripH + keys.areaH + keys.bottomH).toInt()

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        super.onLayout(changed, l, t, r, b)
        if (changed) placeAnimal()
    }

    private fun placeAnimal() {
        val w = keys.width
        if (w > 0) animals.place(if (left) SLOT * d / 2 else w - SLOT * d / 2, keys.stripH + 1 * d, accent)
    }

    fun show(s: KeyboardState, c: Compose) {
        keys.show(s)
        matchHeight()
        keys.stripBusy = c.active
        candidates.show(c)
    }
    fun popupChanged() = popup.invalidate()

    companion object { const val SLOT = 74 }
}
