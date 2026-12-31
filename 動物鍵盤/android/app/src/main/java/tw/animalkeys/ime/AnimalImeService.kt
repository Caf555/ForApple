package tw.animalkeys.ime

import android.content.Intent
import android.inputmethodservice.InputMethodService
import android.media.AudioManager
import android.os.Build
import android.os.SystemClock
import android.text.InputType
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.ExtractedTextRequest
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputMethodManager
import tw.animalkeys.ime.animal.Species
import tw.animalkeys.ime.cangjie.CangjieComposer
import tw.animalkeys.ime.cangjie.CangjieTable
import tw.animalkeys.ime.core.*
import tw.animalkeys.ime.zhuyin.Composer
import tw.animalkeys.ime.zhuyin.Lexicon
import tw.animalkeys.ime.zhuyin.Suggester
import tw.animalkeys.ime.zhuyin.UserWords
import java.io.File
import java.nio.ByteBuffer
import kotlin.concurrent.thread

/** Android 的鍵盤服務：把系統事件接到 [Controller] 與畫面。 */
class AnimalImeService : InputMethodService(), KeyboardView.Host, CandidateView.Host, Sink {
    private lateinit var prefs: Prefs
    private var root: KeyboardRoot? = null
    private lateinit var user: UserWords
    private lateinit var composer: Composer
    private lateinit var cangjie: CangjieComposer
    private lateinit var suggester: Suggester
    private lateinit var controller: Controller
    private var lastKind: Any? = null

    override fun onCreate() {
        super.onCreate()
        prefs = Prefs(this)
        val lex = lazy { Lexicon(ByteBuffer.wrap(assets.open("zhuyin.bin").use { it.readBytes() })) }
        val table = lazy { CangjieTable(ByteBuffer.wrap(assets.open("cangjie.bin").use { it.readBytes() })) }
        thread(name = "lexicon") { if (prefs.useCangjie) table.value; lex.value }
        user = UserWords(learnedFile(this))
        suggester = Suggester(lex, user)
        composer = Composer(lex, user, suggester)
        cangjie = CangjieComposer(table, suggester)
        controller = Controller(this, mapOf(Lang.ZHUYIN to composer, Lang.CANGJIE to cangjie)) { showState() }
        controller.wantLang = Lang.entries.getOrElse(prefs.lang) { Lang.ZHUYIN }
    }

    override fun onCreateInputView(): View =
        KeyboardRoot(this, this, this).also { root = it; showState() }

    // 橫向時不要跳成整頁編輯畫面
    override fun onEvaluateFullscreenMode() = false

    override fun onStartInputView(info: EditorInfo, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        root?.keys?.cancelTouches()
        val f = FieldInfo.of(info)
        controller.autoCap = prefs.autoCap && !f.secret
        composer.learning = prefs.learn && !f.secret && info.imeOptions and EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING == 0
        suggester.on = prefs.suggest && !f.secret
        if (user.stale()) user.reload()
        cangjie.version = prefs.cangjie.coerceIn(0, 1)
        cangjie.quick = prefs.quick
        controller.configure(setOfNotNull(Lang.ZHUYIN.takeIf { prefs.useZhuyin }, Lang.CANGJIE.takeIf { prefs.useCangjie }), prefs.quick)
        val kind = Triple(f.mode, f.field, f.secret)
        if (!restarting || kind != lastKind) controller.start(f.mode, f.field, prefs.fullAlnum, f.secret)
        else controller.abandon()
        lastKind = kind
        root?.apply(prefs, f.enterLabel, f.secret)
        showState()
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        root?.keys?.cancelTouches()
        root?.reroll = true
        controller.abandon()
        user.save()
        prefs.lang = controller.wantLang.ordinal
        super.onFinishInputView(finishingInput)
    }

    override fun onUpdateSelection(os: Int, oe: Int, ns: Int, ne: Int, cs: Int, ce: Int) {
        super.onUpdateSelection(os, oe, ns, ne, cs, ce)
        controller.cursorMoved(ns, ne, cs, ce)
    }

    private fun showState() { root?.show(controller.state, controller.compose) }

    // ------------------------------------------------------------ 畫面事件

    override fun onKey(key: Key) {
        if (key.kind == Kind.ENTER && !controller.composing) root?.animals?.cheer()
        controller.press(key, SystemClock.uptimeMillis())
    }

    override fun onText(text: String) = controller.type(text)

    override fun onTool(tool: Tool) {
        feedback(View.NO_ID)
        when (tool) {
            Tool.SETTINGS -> startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            Tool.ANIMAL -> root?.run {
                prefs.animal = (animals.species.ordinal + 1) % Species.entries.size
                animals.change(Species.entries[prefs.animal]); animals.cheer()
            }
            Tool.SYMBOLS -> controller.openPanel(0)
            Tool.KAOMOJI -> controller.openPanel(Symbols.tabs.lastIndex)
            Tool.WIDTH -> controller.press(Key(Kind.WIDTH), SystemClock.uptimeMillis())
            Tool.HIDE -> requestHideSelf(0)
        }
    }

    override fun onTab(index: Int) { feedback(View.NO_ID); controller.openPanel(index) }
    override fun onMoveCursor(step: Int) = controller.moveCursor(step)

    override fun onCandidate(index: Int, x: Float, y: Float) {
        feedback(AudioManager.FX_KEYPRESS_STANDARD)
        root?.animals?.run { press(x, y, delete = false, repeatable = true); release() }
        controller.pick(index)
    }

    override fun onSegment(index: Int) { feedback(View.NO_ID); controller.focus(index) }
    override fun onDismiss() { feedback(View.NO_ID); controller.dismissSuggestions() }
    override fun onGlobeLong() = picker()

    override fun onTouchKey(kind: Kind, x: Float, y: Float) {
        feedback(when (kind) {
            Kind.DELETE -> AudioManager.FX_KEYPRESS_DELETE
            Kind.ENTER -> AudioManager.FX_KEYPRESS_RETURN
            Kind.SPACE -> AudioManager.FX_KEYPRESS_SPACEBAR
            else -> AudioManager.FX_KEYPRESS_STANDARD
        })
        root?.animals?.press(x, y, delete = kind == Kind.DELETE, repeatable = kind == Kind.DELETE)
    }

    override fun onReleaseAll() { root?.animals?.release() }
    override fun onPopupChanged() { root?.popupChanged() }

    private fun feedback(sound: Int) {
        if (prefs.haptic) root?.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        if (prefs.sound && sound != View.NO_ID)
            (getSystemService(AUDIO_SERVICE) as AudioManager).playSoundEffect(sound, .4f)
    }

    // ------------------------------------------------------------ 送出文字

    /** 終端機之類的 App 不接受整段文字，只能送按鍵。 */
    private val rawField get() = currentInputEditorInfo?.inputType == InputType.TYPE_NULL

    override fun commit(text: String) {
        val ic = currentInputConnection ?: return
        if (rawField && text.length == 1 && text[0].code < 128) sendKeyChar(text[0])
        else ic.commitText(text, 1)
    }

    override fun compose(text: String) { currentInputConnection?.setComposingText(text, 1) }
    override fun finishCompose() { currentInputConnection?.finishComposingText() }

    override fun commitPair(open: String, close: String) {
        val ic = currentInputConnection ?: return
        ic.commitPairText(open, close)
    }

    override fun delete() = sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)

    override fun enter() {
        if (!sendDefaultEditorAction(true)) sendKeyChar('\n')
    }

    override fun moveCursor(step: Int) {
        val ic = currentInputConnection ?: return
        // 已在頭尾就不送方向鍵，否則焦點會跳到別的欄位
        val near = if (step < 0) ic.getTextBeforeCursor(1, 0) else ic.getTextAfterCursor(1, 0)
        if (near.isNullOrEmpty()) return
        sendDownUpKeyEvents(if (step < 0) KeyEvent.KEYCODE_DPAD_LEFT else KeyEvent.KEYCODE_DPAD_RIGHT)
    }

    override fun nextKeyboard() {
        val switched = Build.VERSION.SDK_INT >= 28 && switchToNextInputMethod(false)
        if (!switched) picker()
    }

    private fun picker() = (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).showInputMethodPicker()

    override fun wantsCapital(): Boolean {
        val info = currentInputEditorInfo ?: return false
        if (info.inputType and InputType.TYPE_MASK_CLASS != InputType.TYPE_CLASS_TEXT) return false
        val caps = InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or InputType.TYPE_TEXT_FLAG_CAP_WORDS or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
        if (info.inputType and caps == 0) return false
        return (currentInputConnection?.getCursorCapsMode(info.inputType) ?: 0) != 0
    }
}

/** 學習資料放在「不備份」的資料夾，不會被上傳到雲端備份。 */
internal fun learnedFile(ctx: android.content.Context) = File(ctx.noBackupFilesDir, "learned.txt")

/** 送出一對括號，再把游標左移一格到中間。（commitText 的游標參數在一般輸入框無法停在新文字之前。） */
internal fun InputConnection.commitPairText(open: String, close: String) {
    commitText(open + close, 1)
    val t = getExtractedText(ExtractedTextRequest(), 0)
    if (t != null && t.selectionEnd >= close.length) {
        val pos = t.startOffset + t.selectionEnd - close.length
        if (setSelection(pos, pos)) return
    }
    // 少數 App 不提供游標位置，改送方向鍵
    sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_LEFT))
    sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_LEFT))
}

/** 從輸入欄位的資訊，決定用哪種鍵盤。 */
class FieldInfo(val mode: Mode, val field: Field, val secret: Boolean, val enterLabel: String) {
    companion object {
        fun of(info: EditorInfo): FieldInfo {
            val cls = info.inputType and InputType.TYPE_MASK_CLASS
            val v = info.inputType and InputType.TYPE_MASK_VARIATION
            val secret = when (cls) {
                InputType.TYPE_CLASS_TEXT -> v == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
                    v == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD || v == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD
                InputType.TYPE_CLASS_NUMBER -> v == InputType.TYPE_NUMBER_VARIATION_PASSWORD
                else -> false
            }
            val mode = when (cls) {
                InputType.TYPE_CLASS_NUMBER, InputType.TYPE_CLASS_DATETIME -> Mode.NUMBER
                InputType.TYPE_CLASS_PHONE -> Mode.PHONE
                else -> Mode.ABC
            }
            val field = when {
                cls != InputType.TYPE_CLASS_TEXT -> Field.TEXT
                v == InputType.TYPE_TEXT_VARIATION_URI -> Field.URL
                v == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS || v == InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS -> Field.EMAIL
                else -> Field.TEXT
            }
            val label = if (info.imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION != 0) "" else
                when (info.imeOptions and EditorInfo.IME_MASK_ACTION) {
                    EditorInfo.IME_ACTION_GO -> "前往"
                    EditorInfo.IME_ACTION_SEARCH -> "搜尋"
                    EditorInfo.IME_ACTION_SEND -> "傳送"
                    EditorInfo.IME_ACTION_NEXT -> "下一個"
                    EditorInfo.IME_ACTION_DONE -> "完成"
                    EditorInfo.IME_ACTION_PREVIOUS -> "上一個"
                    else -> ""
                }
            return FieldInfo(mode, field, secret, label)
        }
    }
}
