package tw.animalkeys.ime

import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.*
import tw.animalkeys.ime.animal.Species

/** 啟用引導、試打區與設定，全部在一頁。 */
class MainActivity : Activity() {
    private lateinit var prefs: Prefs
    private lateinit var pal: Palette
    private lateinit var box: LinearLayout
    private lateinit var step1: Button
    private lateinit var step2: Button
    private lateinit var status: TextView
    private val imm get() = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
    private val Int.dp get() = (this * resources.displayMetrics.density).toInt()

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        prefs = Prefs(this)
        val night = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        pal = Palette.of(prefs.tint == 1, night)
        box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(20.dp, 20.dp, 20.dp, 40.dp) }
        val scroll = ScrollView(this).apply { setBackgroundColor(pal.bg); addView(box); clipToPadding = false }
        scroll.setOnApplyWindowInsetsListener { v, i ->
            if (Build.VERSION.SDK_INT >= 30) {
                val s = i.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.ime() or WindowInsets.Type.displayCutout())
                v.setPadding(s.left, s.top, s.right, s.bottom)
                WindowInsets.CONSUMED
            } else v.onApplyWindowInsets(i)
        }
        setContentView(scroll)
        if (Build.VERSION.SDK_INT >= 30 && !night) {
            val light = android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            window.insetsController?.setSystemBarsAppearance(light, light)
        }
        build()
    }

    override fun onWindowFocusChanged(has: Boolean) { super.onWindowFocusChanged(has); if (has) refresh() }
    override fun onResume() { super.onResume(); refresh() }

    private fun refresh() {
        val enabled = imm.enabledInputMethodList.any { it.packageName == packageName }
        val using = Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
            ?.startsWith("$packageName/") == true
        status.text = when {
            !enabled -> "還差兩步就能使用"
            !using -> "還差一步：切換成動物鍵盤"
            else -> "設定完成，可以在下方試打"
        }
        mark(step1, if (enabled) "✓ 已在手機中開啟" else "1. 在手機中開啟動物鍵盤", !enabled)
        mark(step2, if (using) "✓ 正在使用動物鍵盤" else "2. 切換成動物鍵盤", enabled && !using)
    }

    private fun mark(b: Button, text: String, primary: Boolean) {
        b.text = text
        b.setTextColor(if (primary) pal.onAccent else pal.text)
        b.background = round(if (primary) pal.accent else pal.fn)
    }

    private fun build() {
        text("動物鍵盤", 28f, bold = true)
        status = text("", 16f, color = pal.hint)
        step1 = button { startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)) }
        step2 = button { imm.showInputMethodPicker() }
        text("開啟時，手機會提醒「這個輸入法可能會收集您輸入的文字」。這是 Android 對所有鍵盤的固定提醒；動物鍵盤沒有網路權限，打的字傳不出去。", 13f, color = pal.hint)

        title("試打")
        field("在這裡試打", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES, 2)
        field("密碼欄（動物會遮住眼睛）", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD, 1)

        title("動物")
        animals()
        choice("跟隨", listOf("每次", "偶爾", "休息"), prefs.pace.ordinal) { prefs.pace = Pace.entries[it] }
        text("偶爾：打幾個字才伸一次手，其他時候只用眼睛瞄。休息：一直睡覺，也比較省電。", 13f, color = pal.hint)
        choice("特效", listOf("全開", "只有動物", "關閉"), prefs.effects.ordinal) { prefs.effects = Effects.entries[it] }
        choice("位置", listOf("右上", "左上"), if (prefs.animalLeft) 1 else 0) { prefs.animalLeft = it == 1 }
        toggle("連打計數", "快打時顯示「×30」", prefs.combo) { prefs.combo = it }

        title("外觀")
        choice("配色", listOf("簡約灰藍", "貓咪暖色"), prefs.tint) { prefs.tint = it }
        choice("明暗", listOf("跟隨手機", "淺色", "深色"), prefs.theme) { prefs.theme = it }
        slider({ "鍵盤高度 ${prefs.height}%" }, 10, (prefs.height - 80) / 5) { prefs.height = 80 + it * 5 }

        title("觸控校正")
        text("常按到隔壁鍵時調整這裡。按錯時多半偏左，就往右調；多半偏下，就往上調。", 13f, color = pal.hint)
        slider({ "左右：" + shift(prefs.fixX, "往右", "往左") }, 20, prefs.fixX + 10) { prefs.fixX = it - 10 }
        slider({ "上下：" + shift(prefs.fixY, "往上", "往下") }, 24, prefs.fixY + 12) { prefs.fixY = it - 12 }

        title("打字")
        toggle("按鍵震動", null, prefs.haptic) { prefs.haptic = it }
        toggle("按鍵音", null, prefs.sound) { prefs.sound = it }
        toggle("英文句首自動大寫", null, prefs.autoCap) { prefs.autoCap = it }
        toggle("全形時，英文與數字也用全形", "關閉後只有標點變全形", prefs.fullAlnum) { prefs.fullAlnum = it }

        title("語言")
        toggle("注音", null, prefs.useZhuyin) { prefs.useZhuyin = it }
        toggle("倉頡", "關閉不用的語言，地球鍵切換時就會略過", prefs.useCangjie) { prefs.useCangjie = it }
        choice("倉頡碼表", listOf("三代", "五代"), prefs.cangjie) { prefs.cangjie = it }
        choice("倉頡打法", listOf("倉頡", "速成"), if (prefs.quick) 1 else 0) { prefs.quick = it == 1 }

        title("選字")
        toggle("聯想詞", "送出文字後，建議接下來的字", prefs.suggest) { prefs.suggest = it }
        toggle("記住我常選的字詞", "用於注音，只存在這支手機裡", prefs.learn) { prefs.learn = it }
        button {
            AlertDialog.Builder(this).setMessage("要清除鍵盤學過的所有字詞嗎？清除後無法復原。")
                .setPositiveButton("清除") { _, _ -> learnedFile(this).delete(); applied(); Toast.makeText(this, "已清除", Toast.LENGTH_SHORT).show() }
                .setNegativeButton("取消", null).show()
        }.also { mark(it, "清除學習資料", false) }

        title("操作方法")
        text("• 地球鍵：輪流切換注音、倉頡、英文；長按可換成其他鍵盤\n• 注音不打聲調也可以；空白鍵是一聲，再按一次送出\n• 選錯字：點候選字上方那排注音，就能改選那個字\n• 長按按鍵：輸入右上角的數字、字母或符號；英文字母長按是符號，例如 a 是 @\n• 注音的逗號鍵：點一下是逗號，長按是句號與其他標點\n• 倉頡：打完碼按空白鍵，送出第一個字；「重」是萬用字元，忘記的碼用它代替，例如「日重一」\n• 速成：只打頭尾兩碼，再選字\n• 計算機式的數字鍵：按 ?123，再按「1234」\n• 在空白鍵上左右滑：移動游標\n• 連按兩下 ⇧：鎖定大寫\n• 按上方工具列的「全／半」：切換全形與半形（?123 符號頁一律半形）\n• 按上方工具列的腳印：換一隻動物", 15f)

        title("關於")
        val v = packageManager.getPackageInfo(packageName, 0).versionName
        text("版本 $v\n注音詞庫來自「小麥注音」，倉頡碼表來自「倉頡三代補完計畫」與「倉頡五代補完計劃」（皆為 MIT 授權）。", 14f, color = pal.hint)
        button {
            AlertDialog.Builder(this).setTitle("授權聲明").setMessage(assets.open("licenses.txt").bufferedReader().use { it.readText() })
                .setPositiveButton("關閉", null).show()
        }.also { mark(it, "授權聲明", false) }
    }

    // ------------------------------------------------------------ 小元件

    private fun lp(top: Int) = LinearLayout.LayoutParams(-1, -2).apply { topMargin = top.dp }
    private fun round(color: Int, r: Int = 12) = GradientDrawable().apply { setColor(color); cornerRadius = r.dp.toFloat() }

    private fun text(s: String, size: Float, bold: Boolean = false, color: Int = pal.text) = TextView(this).apply {
        text = s; textSize = size; setTextColor(color); setLineSpacing(0f, 1.2f)
        if (bold) typeface = Typeface.DEFAULT_BOLD
        box.addView(this, lp(8))
    }

    private fun title(s: String) = TextView(this).apply {
        text = s; textSize = 18f; typeface = Typeface.DEFAULT_BOLD; setTextColor(pal.accent)
        box.addView(this, lp(28))
    }

    private fun button(onClick: () -> Unit) = Button(this).apply {
        isAllCaps = false; textSize = 17f; minHeight = 54.dp; stateListAnimator = null
        setOnClickListener { onClick() }
        box.addView(this, lp(10))
    }

    private fun field(hintText: String, type: Int, lines: Int) = EditText(this).apply {
        hint = hintText; textSize = 17f; inputType = type; minLines = lines
        imeOptions = EditorInfo.IME_FLAG_NO_FULLSCREEN
        setTextColor(pal.text); setHintTextColor(pal.hint)
        background = round(pal.key); setPadding(14.dp, 12.dp, 14.dp, 12.dp)
        box.addView(this, lp(10))
    }

    /** 設定改變後，若鍵盤正開著就立刻套用。 */
    private fun applied() { currentFocus?.let { imm.restartInput(it) } }

    @SuppressLint("UseSwitchCompatOrMaterialCode")
    private fun toggle(name: String, note: String?, on: Boolean, set: (Boolean) -> Unit) {
        val sw = Switch(this).apply {
            text = if (note == null) name else "$name\n$note"
            textSize = 16f; setTextColor(pal.text); isChecked = on; minHeight = 52.dp
            val states = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
            thumbTintList = ColorStateList(states, intArrayOf(pal.accent, pal.hint))
            trackTintList = ColorStateList(states, intArrayOf(pal.accent and 0x80FFFFFF.toInt(), pal.fn))
            setOnCheckedChangeListener { _, v -> set(v); applied() }
        }
        box.addView(sw, lp(4))
    }

    private fun choice(name: String, items: List<String>, now: Int, set: (Int) -> Unit) {
        val row = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        row.addView(TextView(this).apply { text = name; textSize = 16f; setTextColor(pal.text) }, LinearLayout.LayoutParams(72.dp, -2))
        val chips = ArrayList<TextView>()
        fun paint(sel: Int) = chips.forEachIndexed { i, t ->
            t.background = round(if (i == sel) pal.accent else pal.fn, 10)
            t.setTextColor(if (i == sel) pal.onAccent else pal.text)
            t.isSelected = i == sel
        }
        items.forEachIndexed { i, s ->
            val t = TextView(this).apply {
                text = s; textSize = 15f; gravity = Gravity.CENTER; minHeight = 48.dp
                isClickable = true; isFocusable = true
                setOnClickListener { set(i); paint(i); applied() }
            }
            chips += t
            row.addView(t, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = 6.dp })
        }
        paint(now)
        box.addView(row, lp(10))
    }

    /** 動物選單：直接畫出每隻動物的樣子。 */
    private fun animals() {
        val all: List<Species?> = Species.entries + null // null 是隨機
        val tiles = ArrayList<Pair<Int, LinearLayout>>()
        fun paint() = tiles.forEach { (id, v) ->
            val on = id == prefs.animal
            v.isSelected = on
            v.background = round(if (on) pal.fn else pal.key).apply { if (on) setStroke(2.dp, pal.accent) }
        }
        for (three in all.chunked(3)) {
            val row = LinearLayout(this)
            three.forEachIndexed { i, s ->
                val id = s?.ordinal ?: Prefs.RANDOM
                val tile = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; setPadding(0, 8.dp, 0, 10.dp)
                    isClickable = true; isFocusable = true
                    contentDescription = s?.label ?: "隨機"
                    if (s != null) addView(Portrait(s), LinearLayout.LayoutParams(-1, 64.dp))
                    else addView(TextView(this@MainActivity).apply { text = "？"; textSize = 34f; gravity = Gravity.CENTER; setTextColor(pal.accent) }, LinearLayout.LayoutParams(-1, 64.dp))
                    addView(TextView(this@MainActivity).apply { text = s?.label ?: "每次隨機"; textSize = 15f; gravity = Gravity.CENTER; setTextColor(pal.text) })
                    setOnClickListener { prefs.animal = id; paint(); applied() }
                }
                tiles += id to tile
                row.addView(tile, LinearLayout.LayoutParams(0, -2, 1f).apply { if (i > 0) marginStart = 8.dp })
            }
            box.addView(row, lp(8))
        }
        paint()
    }

    @SuppressLint("ViewConstructor")
    private inner class Portrait(s: Species) : View(this@MainActivity) {
        private val animal = s.create()
        override fun onDraw(c: Canvas) {
            animal.spot.cx = width / 2f; animal.spot.edge = height - 8.dp.toFloat(); animal.spot.u = resources.displayMetrics.density
            animal.draw(c, 1000)
        }
    }

    private fun shift(v: Int, plus: String, minus: String) = if (v == 0) "不調整" else "${if (v > 0) plus else minus} ${kotlin.math.abs(v)}"

    private fun slider(name: () -> String, steps: Int, now: Int, set: (Int) -> Unit) {
        val label = text(name(), 16f)
        val bar = SeekBar(this).apply {
            max = steps
            progress = now
            progressTintList = ColorStateList.valueOf(pal.accent)
            thumbTintList = ColorStateList.valueOf(pal.accent)
            setPadding(12.dp, 12.dp, 12.dp, 12.dp)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar, p: Int, user: Boolean) {
                    set(p)
                    label.text = name()
                }
                override fun onStartTrackingTouch(s: SeekBar) {}
                override fun onStopTrackingTouch(s: SeekBar) = applied()
            })
        }
        box.addView(bar, lp(0))
    }
}
