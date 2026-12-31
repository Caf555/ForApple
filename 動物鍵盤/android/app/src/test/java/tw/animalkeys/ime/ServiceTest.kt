package tw.animalkeys.ime

import android.app.Activity
import android.text.InputType
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import tw.animalkeys.ime.core.*

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [26, 35])
class ServiceTest {
    private fun info(type: Int, ime: Int = 0) = EditorInfo().apply { inputType = type; imeOptions = ime }

    @Test fun 服務可以啟動並顯示鍵盤() {
        val s = Robolectric.buildService(AnimalImeService::class.java).create().get()
        val v = s.onCreateInputView() as KeyboardRoot
        for (t in listOf(InputType.TYPE_CLASS_TEXT, InputType.TYPE_CLASS_PHONE, InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD))
            s.onStartInputView(info(t), false)
        assertTrue(v.animals.secret)
        s.onFinishInputView(true)
    }

    @Test fun 依欄位選鍵盤() {
        val pw = FieldInfo.of(info(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD))
        assertTrue(pw.secret)
        assertTrue(FieldInfo.of(info(InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD)).secret)
        assertEquals(Mode.PHONE, FieldInfo.of(info(InputType.TYPE_CLASS_PHONE)).mode)
        assertEquals(Field.EMAIL, FieldInfo.of(info(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS)).field)
        assertEquals("搜尋", FieldInfo.of(info(InputType.TYPE_CLASS_TEXT, EditorInfo.IME_ACTION_SEARCH)).enterLabel)
        assertEquals("", FieldInfo.of(info(InputType.TYPE_CLASS_TEXT, EditorInfo.IME_ACTION_SEND or EditorInfo.IME_FLAG_NO_ENTER_ACTION)).enterLabel)
    }

    @Test fun 成對括號在真的輸入框裡游標居中() {
        val a = Robolectric.buildActivity(Activity::class.java).setup().get()
        val e = EditText(a)
        a.setContentView(e); e.requestFocus(); ShadowLooper.idleMainLooper()
        val ic = e.onCreateInputConnection(EditorInfo())!!
        ic.commitPairText("「", "」"); ShadowLooper.idleMainLooper()
        ic.commitText("好", 1)
        assertEquals("「好」", e.text.toString())
    }
}
