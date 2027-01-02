package tw.animalkeys.ime

import android.content.Context

enum class Effects { FULL, ANIMAL_ONLY, OFF }

/** 動物多常跟著按鍵動：每次、偶爾、休息（一直睡） */
enum class Pace { ALWAYS, SOMETIMES, REST }

class Prefs(ctx: Context) {
    private val sp = ctx.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var effects: Effects
        get() = Effects.entries[sp.getInt("effects", 0).coerceIn(0, 2)]
        set(v) = sp.edit().putInt("effects", v.ordinal).apply()
    /** 選了哪隻動物（Species 的順序）；[RANDOM] 表示每次打開鍵盤隨機出現 */
    var animal by Num("animal", 0)
    var pace: Pace
        get() = Pace.entries[sp.getInt("pace", 0).coerceIn(0, 2)]
        set(v) = sp.edit().putInt("pace", v.ordinal).apply()
    var animalLeft by Bool("animalLeft", false)
    var combo by Bool("combo", true)
    var haptic by Bool("haptic", true)
    var sound by Bool("sound", false)
    var autoCap by Bool("autoCap", true)
    var fullAlnum by Bool("fullAlnum", true)
    var learn by Bool("learn", true)
    var suggest by Bool("suggest", true)
    var useZhuyin by Bool("useZhuyin", true)
    var useCangjie by Bool("useCangjie", true)
    /** 倉頡碼表：0 三代、1 五代 */
    var cangjie by Num("cangjie", 0)
    /** 速成：只打頭尾兩碼 */
    var quick by Bool("quick", false)
    /** 上次使用的語言（Lang 的順序） */
    var lang by Num("lang", 0)
    /** 0 簡約灰藍、1 貓咪暖色 */
    var tint by Num("tint", 0)
    /** 0 跟隨手機、1 淺色、2 深色 */
    var theme by Num("theme", 0)
    /** 鍵盤高度百分比 */
    var height by Num("height", 100)

    /** 觸控校正，單位 dp：正值表示按到的位置往右、往上修正 */
    var fixX by Num("fixX", 3)
    var fixY by Num("fixY", 5)

    companion object { const val RANDOM = 99 }

    private inner class Bool(val k: String, val d: Boolean) {
        operator fun getValue(t: Any?, p: kotlin.reflect.KProperty<*>) = sp.getBoolean(k, d)
        operator fun setValue(t: Any?, p: kotlin.reflect.KProperty<*>, v: Boolean) = sp.edit().putBoolean(k, v).apply()
    }

    private inner class Num(val k: String, val d: Int) {
        operator fun getValue(t: Any?, p: kotlin.reflect.KProperty<*>) = sp.getInt(k, d)
        operator fun setValue(t: Any?, p: kotlin.reflect.KProperty<*>, v: Int) = sp.edit().putInt(k, v).apply()
    }
}
