package io.github.machtvapps.machtunes.ui

import android.graphics.drawable.Drawable
import android.util.TypedValue
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import com.bumptech.glide.request.target.DrawableImageViewTarget

object Initials {
    private val plates = intArrayOf(
        0xFF3F5378.toInt(), 0xFF2F6B66.toInt(), 0xFF4C6B3C.toInt(), 0xFF8A6A2F.toInt(),
        0xFF8A4B38.toInt(), 0xFF6E3F66.toInt(), 0xFF4B4585.toInt(), 0xFF4A5F6B.toInt()
    )
    private val gaps = Regex("\\s+")

    private const val LONGEST = 4

    fun of(title: String): String {
        val word = title.trim().split(gaps).first().trim { !it.isLetterOrDigit() }
        val whole = word.codePointCount(0, word.length) in 2..LONGEST &&
            (word.first().isDigit() || word.all { it.isLetterOrDigit() } && word.any { it.isLetter() } && word.none { it.isLowerCase() })
        if (whole) return word
        val first = title.codePoints().filter { Character.isLetterOrDigit(it) }.findFirst()
        return if (first.isPresent) String(Character.toChars(first.asInt)).uppercase() else title.trim().take(1)
    }

    fun scale(letters: String): Float = when (letters.codePointCount(0, letters.length)) {
        0, 1 -> 1f
        2 -> .8f
        3 -> .7f
        else -> .55f
    }

    fun plate(title: String): Int = plates[Math.floorMod(title.trim().lowercase().hashCode(), plates.size)]
}

fun TextView.initials(title: String, sizeDp: Float) {
    val letters = Initials.of(title)
    text = letters
    setTextSize(TypedValue.COMPLEX_UNIT_DIP, sizeDp * Initials.scale(letters))
    setBackgroundColor(Initials.plate(title))
}

class ArtTarget(image: ImageView, private val initial: View) : DrawableImageViewTarget(image) {
    override fun setResource(resource: Drawable?) {
        super.setResource(resource)
        if (resource != null) initial.visibility = View.INVISIBLE
    }

    override fun onLoadStarted(placeholder: Drawable?) {
        super.onLoadStarted(placeholder)
        initial.visibility = View.INVISIBLE
    }

    override fun onLoadFailed(errorDrawable: Drawable?) {
        super.onLoadFailed(errorDrawable)
        initial.visibility = View.VISIBLE
    }
}
