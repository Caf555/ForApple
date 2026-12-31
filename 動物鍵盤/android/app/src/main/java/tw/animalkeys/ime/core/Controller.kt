package tw.animalkeys.ime.core

/** 真正把文字送進 App 的一端。測試時可以換成假的。 */
interface Sink {
    fun commit(text: String)
    fun commitPair(open: String, close: String)
    fun delete()
    fun enter()
    fun moveCursor(step: Int)
    fun nextKeyboard()
    fun wantsCapital(): Boolean
}

/** 鍵盤的「大腦」：收到按鍵後決定送出什麼、版面怎麼換。 */
class Controller(private val sink: Sink, private val changed: () -> Unit) {
    var state = KeyboardState()
        private set(v) { if (field != v) { field = v; changed() } }
    var autoCap = true
    private var lastShift = -1000L
    /** 目前的大寫是自動判斷來的，不是使用者按的。 */
    private var shiftIsAuto = false

    /** 使用者在一般欄位選的全／半形。密碼、網址欄位一律先用半形，離開後恢復。 */
    private var wantFull = false
    private var allowFull = true

    fun start(mode: Mode, field: Field, fullAlnum: Boolean, secret: Boolean = false) {
        allowFull = !secret && field == Field.TEXT && mode == Mode.ABC
        state = state.copy(full = wantFull && allowFull, mode = mode, field = field, shift = Shift.OFF, fullAlnum = fullAlnum, tab = 0, page = 0)
        refreshCapital()
    }

    fun press(key: Key, now: Long) {
        when (key.kind) {
            Kind.TEXT -> type(key.text)
            Kind.SPACE -> sink.commit(key.text)
            Kind.SHIFT -> shift(now)
            Kind.DELETE -> sink.delete()
            Kind.ENTER -> sink.enter()
            Kind.GLOBE -> sink.nextKeyboard()
            Kind.WIDTH -> {
                state = state.copy(full = !state.full)
                if (allowFull) wantFull = state.full
                refreshCapital()
            }
            Kind.TO_ABC -> { state = state.copy(mode = Mode.ABC, shift = Shift.OFF); refreshCapital() }
            Kind.TO_SYM1 -> state = state.copy(mode = Mode.SYM1)
            Kind.TO_SYM2 -> state = state.copy(mode = Mode.SYM2)
            Kind.TO_PANEL -> openPanel(0)
            Kind.PREV -> state = state.copy(page = (state.page - 1).coerceAtLeast(0))
            Kind.NEXT -> state = state.copy(page = (state.page + 1).coerceAtMost(Symbols.pages(state.tab) - 1))
            Kind.BLANK -> {}
        }
    }

    fun type(text: String) {
        if (Symbols.isPair(text)) sink.commitPair(text.substring(0, 1), text.substring(1))
        else sink.commit(text)
        if (state.shift == Shift.ON) state = state.copy(shift = Shift.OFF)
    }

    fun openPanel(tab: Int) { state = state.copy(mode = Mode.PANEL, tab = tab, page = 0) }

    private fun shift(now: Long) {
        val next = when {
            state.shift == Shift.LOCK -> Shift.OFF
            now - lastShift < 350 -> Shift.LOCK
            state.shift == Shift.ON -> Shift.OFF
            else -> Shift.ON
        }
        lastShift = now
        shiftIsAuto = false
        state = state.copy(shift = next)
    }

    /** 句首自動大寫。打字後由系統的「游標已移動」通知來呼叫，按鍵當下不等 App 回應。 */
    fun refreshCapital() {
        if (state.mode != Mode.ABC || state.shift == Shift.LOCK) return
        if (state.shift == Shift.ON && !shiftIsAuto) return
        val cap = autoCap && !state.full && sink.wantsCapital()
        shiftIsAuto = cap
        state = state.copy(shift = if (cap) Shift.ON else Shift.OFF)
    }
}
