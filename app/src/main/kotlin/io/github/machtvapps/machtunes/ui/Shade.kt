package io.github.machtvapps.machtunes.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Shader
import android.util.LruCache
import android.view.View
import kotlin.math.roundToInt

fun shadePixels(width: Int, height: Int, color: Int, near: Float, far: Float, sideways: Boolean): IntArray {
    val rgb = color and 0xFFFFFF
    val noise = Noise(0x2545F491)
    val pixels = IntArray(width * height)
    val span = ((if (sideways) width else height) - 1).coerceAtLeast(1).toFloat()
    for (y in 0 until height) {
        for (x in 0 until width) {
            val t = if (sideways) x / span else (height - 1 - y) / span
            val level = (near + (far - near) * t) * 255f + noise.next() + noise.next() - 1f
            pixels[y * width + x] = (level.roundToInt().coerceIn(0, 255) shl 24) or rgb
        }
    }
    return pixels
}

private const val STRIP = 64

private val strips = object : LruCache<String, Bitmap>(4 * 1024 * 1024) {
    override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
}

class ShadeView(context: Context, private val color: Int, private val near: Float, private val far: Float, private val sideways: Boolean) : View(context) {
    private val paint = Paint()

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        val length = if (sideways) w else h
        if (length <= 0) {
            paint.shader = null
            return
        }
        val key = "$length:$color:$near:$far:$sideways"
        val strip = strips.get(key) ?: run {
            val sw = if (sideways) length else STRIP
            val sh = if (sideways) STRIP else length
            Bitmap.createBitmap(shadePixels(sw, sh, color, near, far, sideways), sw, sh, Bitmap.Config.ARGB_8888).also { strips.put(key, it) }
        }
        paint.shader = if (sideways) BitmapShader(strip, Shader.TileMode.CLAMP, Shader.TileMode.REPEAT)
        else BitmapShader(strip, Shader.TileMode.REPEAT, Shader.TileMode.CLAMP)
    }

    override fun onDraw(canvas: Canvas) {
        if (paint.shader != null) canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
    }
}
