package tw.animalkeys.ime.core

import tw.animalkeys.ime.zhuyin.Compose
import tw.animalkeys.ime.zhuyin.Typer

/** 真正把文字送進 App 的一端。測試時可以換成假的。 */
interface Sink {
    /** 顯示還沒確定的文字（底線），之後的 commit 會取代它。 */
    fun compose(text: String)
    /** 保留底線中的文字並結束組字。 */
    fun finishCompose()
    fun commit(text: String)
    fun commitPair(open: String, close: String)
    fun delete()
    fun enter()
    fun moveCursor(step: Int)
    fun nextKeyboard()
    fun wantsCapital(): Boolean
}

/** 鍵盤的「大腦」：收到按鍵後決定送出什麼、版面怎麼換。 */
class Controller(private val sink: Sink, private val typers: Map<Lang, Typer> = emptyMap(), private val changed: () -> Unit) {
    /** 目前語言的組字引擎，英文沒有 */
    private val composer get() = typers[state.lang]
    var state = KeyboardState()
        private set(v) { if (field != v) { field = v; changed() } }
    var autoCap = true
    /** 使用者偏好的語言；密碼、網址等欄位會暫時改用英文，不影響這個值。 */
    var wantLang = Lang.ENGLISH
    /** 地球鍵會輪流切換的語言 */
    private var langs = CYCLE.filter { it == Lang.ENGLISH || it in typers }
    val compose get() = composer?.view ?: Compose()
    val composing get() = composer?.composing == true
    private var lastShift = -1000L
    /** 目前的大寫是自動判斷來的，不是使用者按的。 */
    private var shiftIsAuto = false

    /** 使用者在一般欄位選的全／半形。密碼、網址欄位一律先用半形，離開後恢復。 */
    private val wantFull = Lang.entries.associateWith { it.chinese }.toMutableMap()
    private var allowFull = true
    private var secret = false

    /** 套用設定頁的選項。英文一定保留。 */
    fun configure(enabled: Set<Lang>, quick: Boolean) {
        langs = CYCLE.filter { it == Lang.ENGLISH || (it in enabled && it in typers) }
        if (wantLang !in langs) wantLang = langs.first()
        if (state.lang !in langs) { abandon(); state = state.copy(lang = wantLang, mode = Mode.ABC, full = allowFull && wantFull.getValue(wantLang)) }
        state = state.copy(quick = quick)
    }

    fun start(mode: Mode, field: Field, fullAlnum: Boolean, secret: Boolean = false) {
        typers.values.forEach { it.reset() }
        val plain = !secret && field == Field.TEXT
        this.secret = secret
        val lang = if (plain) wantLang else Lang.ENGLISH
        allowFull = !secret && field == Field.TEXT && mode == Mode.ABC
        state = state.copy(full = allowFull && wantFull.getValue(lang), lang = lang, mode = mode, field = field, shift = Shift.OFF, fullAlnum = fullAlnum, tab = 0, page = 0)
        refreshCapital()
        changed()
    }

    private fun switchLang() {
        if (secret || langs.size < 2) return sink.nextKeyboard()
        composer?.forgetTail()
        val lang = langs[(langs.indexOf(state.lang) + 1) % langs.size]
        if (state.field == Field.TEXT) wantLang = lang
        state = state.copy(lang = lang, mode = Mode.ABC, shift = Shift.OFF, full = wantFull.getValue(lang) && (allowFull || lang.chinese))
        refreshCapital()
    }

    /** 先送出 [text]（可能是空的），再更新底線中的文字。 */
    private fun sendComposed(text: String) {
        if (text.isNotEmpty()) sink.commit(text)
        if (composing || text.isEmpty()) sink.compose(composer!!.shown())
        changed()
    }

    /** 把組到一半的字送出去。 */
    fun flush() { if (composing) sendComposed(composer!!.commitShown()) }

    /** 輸入框換了或鍵盤收起：畫面上的字原樣留下，不再重送，以免訊息送出後又冒出舊字。沒打完的倉頡碼則清掉。 */
    fun abandon() {
        if (composing) { if (!composer!!.keepOnAbandon) sink.compose(""); sink.finishCompose() }
        composer?.reset(); changed()
    }

    fun pick(i: Int) { composer?.let { sendComposed(it.pick(i)) } }
    fun focus(i: Int) { composer?.let { it.setFocus(i); changed() } }
    fun dismissSuggestions() { composer?.dismiss(); changed() }

    /** 在空白鍵上滑動：組字中移動改選位置，平常移動游標。 */
    fun moveCursor(step: Int) {
        if (composing) { composer!!.moveFocus(step); changed() } else { composer?.forgetTail(); sink.moveCursor(step); changed() }
    }

    /** 使用者點了輸入框。[cs]、[ce] 是底線文字的範圍，沒有時為 -1。 */
    fun cursorMoved(start: Int, end: Int, cs: Int, ce: Int) {
        if (composing && cs >= 0) {
            if (start == end && start in cs until ce) {
                val i = (start - cs).coerceAtMost(composer!!.view.segments.lastIndex)
                if (composer!!.view.focus != i) { composer!!.setFocus(i); changed() }
            } else if (start < cs || end > ce) {
                // 游標跑到別處：剛才的字已經在輸入框裡，直接定下來
                sink.finishCompose(); composer!!.reset(); changed()
            }
        }
        refreshCapital()
    }

    fun press(key: Key, now: Long) {
        // 組字中：空白、刪除、確認鍵先交給組字處理，其他按鍵則先送出目前的字
        if (composing) when (key.kind) {
            Kind.CODE, Kind.SHIFT, Kind.BLANK, Kind.SIDE -> {}
            Kind.SPACE -> return sendComposed(composer!!.space())
            Kind.DELETE -> { composer!!.delete(); return sendComposed("") }
            Kind.ENTER -> return sendComposed(composer!!.commitShown())
            else -> flush()
        }
        when (key.kind) {
            Kind.CODE -> { val c = composer ?: return; sendComposed(c.type(key.text[0])); return }
            Kind.DELETE, Kind.ENTER, Kind.SPACE, Kind.TEXT -> composer?.forgetTail()
            else -> composer?.dismiss()
        }
        if (composer != null) changed()
        when (key.kind) {
            Kind.CODE -> {}
            Kind.TEXT -> type(key.text)
            Kind.SPACE -> sink.commit(key.text)
            Kind.SHIFT -> shift(now)
            Kind.DELETE -> sink.delete()
            Kind.ENTER -> sink.enter()
            Kind.GLOBE -> switchLang()
            Kind.WIDTH -> {
                state = state.copy(full = !state.full)
                if (allowFull) wantFull[state.lang] = state.full
                refreshCapital()
            }
            Kind.TO_ABC -> { state = state.copy(mode = Mode.ABC, shift = Shift.OFF); refreshCapital() }
            Kind.TO_SYM1 -> state = state.copy(mode = Mode.SYM1)
            Kind.TO_SYM2 -> state = state.copy(mode = Mode.SYM2)
            Kind.TO_CALC -> state = state.copy(mode = Mode.CALC)
            Kind.TO_PANEL -> openPanel(0)
            Kind.PREV -> state = state.copy(page = (state.page - 1).coerceAtLeast(0))
            Kind.NEXT -> state = state.copy(page = (state.page + 1).coerceAtMost(Symbols.pages(state.tab) - 1))
            Kind.BLANK, Kind.SIDE -> {}
        }
    }

    fun type(text: String) {
        flush()
        composer?.forgetTail()
        if (Symbols.isPair(text)) sink.commitPair(text.substring(0, 1), text.substring(1))
        else sink.commit(text)
        if (state.shift == Shift.ON) state = state.copy(shift = Shift.OFF)
    }

    fun openPanel(tab: Int) { flush(); composer?.dismiss(); state = state.copy(mode = Mode.PANEL, tab = tab, page = 0) }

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
        if (state.lang != Lang.ENGLISH) { shiftIsAuto = false; return }
        if (state.mode != Mode.ABC || state.shift == Shift.LOCK) return
        if (state.shift == Shift.ON && !shiftIsAuto) return
        val cap = autoCap && !state.full && sink.wantsCapital()
        shiftIsAuto = cap
        state = state.copy(shift = if (cap) Shift.ON else Shift.OFF)
    }

    private companion object { val CYCLE = listOf(Lang.ZHUYIN, Lang.CANGJIE, Lang.ENGLISH) }
}
