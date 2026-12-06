package io.github.machtvapps.machtunes.ui

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.util.LruCache
import kotlin.math.ceil
import kotlin.math.max

class Glow(
    private val radius: Float,
    private val layers: List<Layer>,
    private val fill: Int = 0,
    private val stroke: Int = 0,
    private val strokeWidth: Float = 0f,
    private val strokeOffset: Float = 0f
) : Drawable() {

    data class Layer(val blur: Float, val spread: Float, val color: Int, val dy: Float = 0f)

    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val margin: Int = ceil(
        max(
            layers.maxOfOrNull { it.blur * 1.5f + it.spread + it.dy } ?: 0f,
            strokeOffset + strokeWidth
        ).toDouble()
    ).toInt() + 2

    override fun draw(canvas: Canvas) {
        val b = bounds
        if (b.width() <= 0 || b.height() <= 0) return
        val key = "${b.width()}x${b.height()}:$radius:$fill:$stroke:$strokeWidth:$strokeOffset:${layers.hashCode()}"
        val bitmap = cache.get(key) ?: render(b.width(), b.height()).also { cache.put(key, it) }
        canvas.drawBitmap(bitmap, (b.left - margin).toFloat(), (b.top - margin).toFloat(), paint)
    }

    private fun render(w: Int, h: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(w + margin * 2, h + margin * 2, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val m = margin.toFloat()
        val box = RectF(m, m, m + w, m + h)
        for (layer in layers) {
            p.style = Paint.Style.FILL
            p.color = layer.color
            p.maskFilter = if (layer.blur > 0f) BlurMaskFilter(layer.blur * 0.87f, BlurMaskFilter.Blur.NORMAL) else null
            val r = RectF(box)
            r.inset(-layer.spread, -layer.spread)
            r.offset(0f, layer.dy)
            canvas.drawRoundRect(r, radius + layer.spread, radius + layer.spread, p)
        }
        p.maskFilter = null
        if (fill != 0) {
            p.style = Paint.Style.FILL
            p.color = fill
            canvas.drawRoundRect(box, radius, radius, p)
        }
        if (stroke != 0 && strokeWidth > 0f) {
            p.style = Paint.Style.STROKE
            p.strokeWidth = strokeWidth
            p.color = stroke
            val r = RectF(box)
            val out = strokeOffset + strokeWidth / 2f
            r.inset(-out, -out)
            canvas.drawRoundRect(r, radius + out, radius + out, p)
        }
        return bitmap
    }

    override fun setAlpha(alpha: Int) {
        paint.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        paint.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT

    companion object {
        private val cache = object : LruCache<String, Bitmap>(24 * 1024 * 1024) {
            override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
        }

        fun clearCache() = cache.evictAll()

        fun pillFocus(d: Float, radius: Float, ink: Int = Look.ink): Glow = Glow(
            radius = radius,
            layers = listOf(
                Layer(10 * d, 2 * d, Look.withAlpha(ink, .06f)),
                Layer(4 * d, 1 * d, Look.withAlpha(ink, .14f))
            ),
            fill = ink
        )
    }
}
