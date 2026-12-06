package io.github.machtvapps.machtunes.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.view.View

class ProgressLine(context: Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    var fraction = 0f
        set(value) {
            val next = value.coerceIn(0f, 1f)
            if (field == next) return
            field = next
            invalidate()
        }

    init {
        isFocusable = true
        isFocusableInTouchMode = true
    }

    override fun onFocusChanged(gainFocus: Boolean, direction: Int, previouslyFocusedRect: android.graphics.Rect?) {
        super.onFocusChanged(gainFocus, direction, previouslyFocusedRect)
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val knob = dpf(7f)
        val thick = dpf(if (isFocused) 6f else 4f)
        val left = knob
        val right = width - knob
        val middle = height / 2f
        val at = left + (right - left) * fraction
        paint.color = Look.ink(.22f)
        canvas.drawRoundRect(left, middle - thick / 2, right, middle + thick / 2, thick / 2, thick / 2, paint)
        paint.color = Look.ink
        canvas.drawRoundRect(left, middle - thick / 2, at, middle + thick / 2, thick / 2, thick / 2, paint)
        if (isFocused) canvas.drawCircle(at, middle, knob, paint)
    }
}
