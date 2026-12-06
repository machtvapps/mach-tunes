package io.github.machtvapps.machtunes.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.text.TextUtils
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.bumptech.glide.request.target.DrawableImageViewTarget
import io.github.machtvapps.machtunes.library.Entry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import kotlin.math.abs
import kotlin.math.roundToInt

private const val WHITE = 0xFFFFFFFF.toInt()

fun categoryColor(name: String): Int {
    val hue = Math.floorMod(name.hashCode(), 360).toFloat()
    var light = .42f
    var colour = hsl(hue, .55f, light)
    while (contrastRatio(WHITE, colour) < 4.5f) {
        light -= .01f
        colour = hsl(hue, .55f, light)
    }
    return colour
}

private fun hsl(hue: Float, saturation: Float, light: Float): Int {
    val chroma = (1f - abs(2f * light - 1f)) * saturation
    val x = chroma * (1f - abs((hue / 60f) % 2f - 1f))
    val m = light - chroma / 2f
    val (r, g, b) = when {
        hue < 60f -> Triple(chroma, x, 0f)
        hue < 120f -> Triple(x, chroma, 0f)
        hue < 180f -> Triple(0f, chroma, x)
        hue < 240f -> Triple(0f, x, chroma)
        hue < 300f -> Triple(x, 0f, chroma)
        else -> Triple(chroma, 0f, x)
    }
    fun channel(v: Float) = ((v + m) * 255f).roundToInt().coerceIn(0, 255)
    return (0xFF shl 24) or (channel(r) shl 16) or (channel(g) shl 8) or channel(b)
}

object CategoryCovers {
    private val found = HashMap<String, String>()
    private val asking = HashMap<String, MutableList<(String) -> Unit>>()
    private val scope = MainScope()

    fun get(id: String, fetch: suspend () -> String?, ready: (String) -> Unit) {
        found[id]?.let {
            ready(it)
            return
        }
        asking[id]?.let {
            it += ready
            return
        }
        asking[id] = mutableListOf(ready)
        scope.launch {
            val url = try {
                withContext(Dispatchers.IO) { fetch() }.orEmpty().also { found[id] = it }
            } catch (e: IOException) {
                ""
            }
            asking.remove(id)?.forEach { it(url) }
        }
    }
}

class CategoryCard(context: Context) : FrameLayout(context) {
    private val face = FrameLayout(context)
    private val name = TextView(context)
    private val cover = ImageView(context)
    private val shown = object : DrawableImageViewTarget(cover) {
        override fun setResource(resource: Drawable?) {
            super.setResource(resource)
            cover.visibility = if (resource == null) INVISIBLE else VISIBLE
        }
    }
    private val zoom = FocusZoom(this, face, CARD_ZOOM, CARD_PRESSED) { dpf(12f) }
    private var bound: String? = null

    init {
        isFocusable = true
        isFocusableInTouchMode = true
        clipChildren = false
        setWillNotDraw(false)
        layoutParams = RecyclerView.LayoutParams(dp(WIDTH), dp(HEIGHT)).apply { rightMargin = dp(CARD_GAP) }
        addView(face, LayoutParams(-1, -1))
        face.roundCorners(dpf(12f))
        cover.rotation = TILT
        cover.scaleType = ImageView.ScaleType.CENTER_CROP
        cover.roundCorners(dpf(8f))
        face.addView(cover, LayoutParams(dp(COVER), dp(COVER), Gravity.END or Gravity.BOTTOM).apply {
            rightMargin = -dp(14)
            bottomMargin = -dp(18)
        })
        name.style(Look.semi(context), 15f, Color.WHITE)
        name.maxLines = 3
        name.ellipsize = TextUtils.TruncateAt.END
        name.setLineSpacing(0f, 1.05f)
        face.addView(name, LayoutParams(dp(NAME), -2, Gravity.START or Gravity.TOP).apply {
            leftMargin = dp(14)
            topMargin = dp(12)
        })
    }

    fun bind(entry: Entry) {
        bound = entry.id
        face.setBackgroundColor(categoryColor(entry.title))
        name.text = entry.title
        Glide.with(context.applicationContext).clear(shown)
        cover.visibility = INVISIBLE
        val fetch = entry.cover ?: return
        CategoryCovers.get(entry.id, fetch) { url ->
            if (bound == entry.id && url.isNotEmpty()) Glide.with(context.applicationContext).load(url).into(shown)
        }
    }

    override fun onFocusChanged(gainFocus: Boolean, direction: Int, previouslyFocusedRect: Rect?) {
        super.onFocusChanged(gainFocus, direction, previouslyFocusedRect)
        zoom.focus(gainFocus)
    }

    override fun setPressed(pressed: Boolean) {
        super.setPressed(pressed)
        zoom.press(pressed)
    }

    override fun onDraw(canvas: Canvas) {
        zoom.drawShadow(canvas)
        super.onDraw(canvas)
    }

    companion object {
        const val WIDTH = 190
        const val HEIGHT = 96
        private const val COVER = 76
        private const val NAME = 112
        private const val TILT = 20f
    }
}
