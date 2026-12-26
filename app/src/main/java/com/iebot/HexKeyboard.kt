package com.iebot

import android.inputmethodservice.InputMethodService
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.Button

/** Крошечная клавиатура: печатает HEX-код по команде бота. Кнопка на ней возвращает обычную клавиатуру. */
class HexKeyboard : InputMethodService() {

    companion object {
        @Volatile
        var instance: HexKeyboard? = null
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
    }

    override fun onDestroy() {
        instance = null
        super.onDestroy()
    }

    override fun onCreateInputView(): View {
        val b = Button(this)
        b.text = "IE-бот: сменить клавиатуру"
        b.isAllCaps = false
        b.setOnClickListener {
            (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).showInputMethodPicker()
        }
        return b
    }

    override fun onEvaluateFullscreenMode(): Boolean = false

    /** Стирает старое значение, печатает новое и подтверждает. Только из главного потока. */
    fun type(text: String): Boolean {
        // клавиатура может быть скрыта после прошлого ввода, но связь с полем остаётся
        val ic = currentInputConnection ?: return false
        sendDownUpKeyEvents(KeyEvent.KEYCODE_MOVE_END)
        repeat(10) { sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL) }
        if (!ic.commitText(text, 1)) return false
        if (!ic.performEditorAction(EditorInfo.IME_ACTION_DONE)) sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER)
        requestHideSelf(0)
        return true
    }
}
