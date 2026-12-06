package io.github.machtvapps.machtunes.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.view.View

fun playIcon(playing: Boolean): Icon = if (playing) Icons.pause else Icons.play

class PlayButton(context: Context) : View(context) {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private var glyph = IconDrawable(context, playIcon(false), context.dpf(ICON))

    var playing = false
        set(value) {
            if (field == value) return
            field = value
            glyph = IconDrawable(context, playIcon(value), context.dpf(ICON))
            invalidate()
        }

    init {
        isFocusable = true
        isFocusableInTouchMode = true
    }

    override fun onFocusChanged(focused: Boolean, direction: Int, previouslyFocusedRect: android.graphics.Rect?) {
        super.onFocusChanged(focused, direction, previouslyFocusedRect)
        Status.animate(this)
    }

    override fun setPressed(pressed: Boolean) {
        super.setPressed(pressed)
        Status.animate(this)
    }

    override fun onDraw(canvas: Canvas) {
        val cx = width / 2f
        val cy = height / 2f
        fill.color = Look.ink
        canvas.drawCircle(cx, cy, minOf(cx, cy), fill)
        glyph.color = Look.on
        glyph.setBounds(0, 0, width, height)
        glyph.draw(canvas)
    }

    companion object {
        const val SIZE = 56
        private const val ICON = 26f
    }
}
