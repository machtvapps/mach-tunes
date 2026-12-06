package io.github.machtvapps.machtunes.ui

import android.content.Context
import android.graphics.Canvas
import android.text.InputType
import android.view.Gravity
import android.view.KeyEvent
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout

class SearchField(context: Context, hintRes: Int) : FrameLayout(context) {
    val input = EditText(context)
    private val icon = IconDrawable(context, Icons.search, context.dpf(18f))
    private val rest = Glow(context.dpf(18f), emptyList(), fill = Look.ink(.10f), stroke = Look.ink(.22f), strokeWidth = context.dpf(1f))
    private val lit = Glow(
        context.dpf(18f),
        listOf(
            Glow.Layer(context.dpf(10f), context.dpf(2f), Look.ink(.06f)),
            Glow.Layer(context.dpf(4f), context.dpf(1f), Look.ink(.14f))
        ),
        fill = Look.crust,
        stroke = Look.ink,
        strokeWidth = context.dpf(2f)
    )

    init {
        setWillNotDraw(false)
        input.background = null
        input.style(Look.semi(context), 14f, Look.ink)
        input.setHintTextColor(Look.ink(.55f))
        input.setHint(hintRes)
        input.isSingleLine = true
        input.inputType = InputType.TYPE_CLASS_TEXT
        input.imeOptions = EditorInfo.IME_ACTION_SEARCH or EditorInfo.IME_FLAG_NO_EXTRACT_UI
        input.showSoftInputOnFocus = false
        input.setPadding(dp(44), 0, dp(18), 0)
        input.gravity = Gravity.CENTER_VERTICAL
        input.setOnFocusChangeListener { _, _ -> invalidate() }
        addView(input, LayoutParams(-1, -1))
    }

    override fun onDraw(canvas: Canvas) {
        val plate = if (input.isFocused) lit else rest
        plate.setBounds(dp(2), dp(2), width - dp(2), height - dp(2))
        plate.draw(canvas)
        icon.color = Look.ink(if (input.isFocused) 1f else .70f)
        icon.setBounds(dp(10), 0, dp(40), height)
        icon.draw(canvas)
        super.onDraw(canvas)
    }

    fun onSubmit(action: (String) -> Unit) {
        val keyboard = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        val submit = {
            keyboard.hideSoftInputFromWindow(input.windowToken, 0)
            action(input.text.toString().trim())
        }
        input.setOnKeyListener { _, keyCode, event ->
            val confirm = keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER
            if (confirm && event.action == KeyEvent.ACTION_UP) {
                if (keyCode == KeyEvent.KEYCODE_ENTER) submit() else keyboard.showSoftInput(input, 0)
                true
            } else {
                confirm
            }
        }
        input.setOnEditorActionListener { _, _, _ ->
            submit()
            true
        }
    }
}
