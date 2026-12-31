package tw.animalkeys.ime.zhuyin

/** 注音符號與編碼。編碼方式必須和 字庫工具/build_zhuyin.py 一致。 */
object Bpmf {
    const val INIT = " ㄅㄆㄇㄈㄉㄊㄋㄌㄍㄎㄏㄐㄑㄒㄓㄔㄕㄖㄗㄘㄙ"
    const val MED = " ㄧㄨㄩ"
    const val FIN = " ㄚㄛㄜㄝㄞㄟㄠㄡㄢㄣㄤㄥㄦ"
    const val TONE = "  ˊˇˋ˙"
}

/**
 * 正在輸入的一個音節。[tone] 為 0 表示還沒打聲調。
 * [soft] 表示一聲是由空白鍵補上的：優先找一聲，但仍允許其他聲調，不打聲調的人也能用空白鍵。
 */
data class Syllable(val init: Int = 0, val med: Int = 0, val fin: Int = 0, val tone: Int = 0, val soft: Boolean = false) {
    val toneless get() = init shl 9 or (med shl 7) or (fin shl 3)
    /** 只打了一個可獨立成音的聲母（ㄓㄔㄕㄖㄗㄘㄙ），也可能是簡拼。 */
    val bareInitial get() = med == 0 && fin == 0

    override fun toString() = buildString {
        if (init > 0) append(Bpmf.INIT[init])
        if (med > 0) append(Bpmf.MED[med])
        if (fin > 0) append(Bpmf.FIN[fin])
        if (tone > 1) append(Bpmf.TONE[tone]) else if (tone == 1) append('ˉ')
    }

    /** 加上一個符號；位置不合（應該另起一個音節）時回傳 null。 */
    fun plus(c: Char): Syllable? {
        val t = Bpmf.TONE.indexOf(c, 2)
        if (t > 0) return copy(tone = t, soft = false)
        if (tone != 0) return null
        Bpmf.INIT.indexOf(c).let { if (it > 0) return if (this == EMPTY) copy(init = it) else null }
        Bpmf.MED.indexOf(c).let { if (it > 0) return if (med == 0 && fin == 0) copy(med = it) else null }
        Bpmf.FIN.indexOf(c).let { if (it > 0) return if (fin == 0) copy(fin = it) else null }
        return null
    }

    /** 刪掉最後一個符號；刪光時回傳 null。 */
    fun minus(): Syllable? = when {
        tone != 0 -> copy(tone = 0, soft = false)
        fin != 0 -> copy(fin = 0)
        med != 0 -> copy(med = 0)
        else -> EMPTY
    }.takeIf { it != EMPTY }

    companion object { val EMPTY = Syllable() }
}
