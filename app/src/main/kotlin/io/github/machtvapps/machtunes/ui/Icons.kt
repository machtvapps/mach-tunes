package io.github.machtvapps.machtunes.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.Drawable

class Icon(val glyph: String)

object Icons {
    val cog = Icon("\uf43c")
    val search = Icon("\uf4a5")
    val play = Icon("\uf488")
    val pause = Icon("\uf478")
    val previous = Icon("\uf57b")
    val next = Icon("\uf682")
    val heart = Icon("\uf442")
    val heartFill = Icon("\uf443")
    val waveform = Icon("\uf894")
    val shuffle = Icon("\uf4a9")
    val repeat = Icon("\uf7bf")
    val repeatOne = Icon("\uf7c0")
    val bookmark = Icon("\uf3e9")
    val bookmarkFill = Icon("\uf3ea")
    val plus = Icon("\uf489")
    val lyrics = Icon("\uf795")
    val notes = Icon("\uf638")
    val chapters = Icon("\uf6e8")
    val sleep = Icon("\uf71c")
    val sleepFill = Icon("\uf71d")
    const val CHEVRON = "\uf3d3"
    const val CHECK = "\uf3fd"
    const val THEME = "\uf5f0"
    const val LEVEL = "\uf7eb"
    const val INFO = "\uf44c"
    const val SYNC = "\uf4e3"
    const val KEY = "\uf4c8"
    const val IMPORT = "\uf874"
    const val MUSIC = "\uf46c"
    const val BOOK = "\uf3e7"
    const val HEADPHONES = "\uf6bb"
    const val PODCAST = "\uf4dc"
    const val RADIO = "\uf63c"
    const val FLAG = "\uf42c"
    const val CHART = "\uf5c5"
    const val LANGUAGE = "\uf68d"
}

class IconDrawable(context: Context, icon: Icon, sizePx: Float) : Drawable() {
    private val glyph = icon.glyph
    private val box = Rect()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Look.icons(context)
        textSize = sizePx
        getTextBounds(glyph, 0, glyph.length, box)
    }

    var color: Int
        get() = paint.color
        set(value) {
            paint.color = value
            invalidateSelf()
        }

    override fun draw(canvas: Canvas) {
        val b = bounds
        canvas.drawText(glyph, b.exactCenterX() - box.exactCenterX(), b.exactCenterY() - box.exactCenterY(), paint)
    }

    override fun setAlpha(alpha: Int) {
        paint.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        paint.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
