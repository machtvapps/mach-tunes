package io.github.machtvapps.machtunes.ui

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

private val LINEAR = FloatArray(256) {
    val v = it / 255f
    if (v <= 0.04045f) v / 12.92f else ((v + 0.055f) / 1.055f).toDouble().pow(2.4).toFloat()
}

fun luminance(r: Int, g: Int, b: Int): Float = 0.2126f * LINEAR[r] + 0.7152f * LINEAR[g] + 0.0722f * LINEAR[b]

private fun luminanceOf(color: Int): Float = luminance((color shr 16) and 0xFF, (color shr 8) and 0xFF, color and 0xFF)

fun contrastRatio(a: Int, b: Int): Float {
    val la = luminanceOf(a)
    val lb = luminanceOf(b)
    return (max(la, lb) + 0.05f) / (min(la, lb) + 0.05f)
}

fun over(ink: Int, base: Int): Int {
    val k = (ink ushr 24) / 255f
    fun mix(shift: Int): Int {
        val c = (base shr shift) and 0xFF
        val i = (ink shr shift) and 0xFF
        return (c + (i - c) * k).roundToInt()
    }
    return (0xFF shl 24) or (mix(16) shl 16) or (mix(8) shl 8) or mix(0)
}

fun scrimAlpha(pixels: IntArray, ratio: Float, floor: Int = 0): Int {
    val limit = 1.05f / ratio - 0.05f
    return lowest(floor) { alpha ->
        pixels.all { luminanceOf(over(alpha shl 24, it)) <= limit }
    }
}

private fun lowest(floor: Int, passes: (Int) -> Boolean): Int {
    var lo = floor
    var hi = 255
    while (lo < hi) {
        val mid = (lo + hi) / 2
        if (passes(mid)) hi = mid else lo = mid + 1
    }
    return lo
}

fun blurPx(logicalBlur: Float, density: Float): Float {
    if (logicalBlur <= 0f) return 0f
    val sigmaPx = (logicalBlur * 0.57735f + 0.5f) * density
    return (sigmaPx - 0.5f) / 0.57735f
}

class BakedShadow(width: Int, height: Int, radius: Float, blurDp: Float, d: Float) {
    private val blur = blurPx(blurDp, d)
    private val pad = ceil(blur * 1.8).toInt()
    private val bitmap = Bitmap.createBitmap(width + 2 * pad, height + 2 * pad, Bitmap.Config.ALPHA_8).also {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF000000.toInt()
            maskFilter = BlurMaskFilter(blur, BlurMaskFilter.Blur.NORMAL)
        }
        Canvas(it).drawRoundRect(pad.toFloat(), pad.toFloat(), (pad + width).toFloat(), (pad + height).toFloat(), radius, radius, paint)
        it.prepareToDraw()
    }
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    val bytes: Int get() = bitmap.byteCount

    fun draw(canvas: Canvas, left: Float, top: Float, color: Int) {
        paint.color = color
        canvas.drawBitmap(bitmap, left - pad, top - pad, paint)
    }
}

private const val RIM_WIDTH = 1f
private const val RIM_ALPHA = 0.5f
private val RIM_LIGHT_X = cos(Math.toRadians(45.0)).toFloat()
private val RIM_LIGHT_Y = sin(Math.toRadians(45.0)).toFloat()

class RimLight(width: Int, height: Int, radius: Float, d: Float) {
    private val bitmap: Bitmap
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.ADD) }

    init {
        val w = width.toFloat()
        val h = height.toFloat()
        val stroke = RIM_WIDTH * d
        val outline = Path().apply { addRoundRect(0f, 0f, w, h, radius, radius, Path.Direction.CW) }
        val mask = Bitmap.createBitmap(width, height, Bitmap.Config.ALPHA_8)
        Canvas(mask).apply {
            clipPath(outline)
            drawPath(outline, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 2 * stroke
                maskFilter = BlurMaskFilter(stroke / 2f, BlurMaskFilter.Blur.NORMAL)
            })
        }
        val pixels = IntArray(width * height)
        mask.getPixels(pixels, 0, width, 0, 0, width, height)
        mask.recycle()
        val halfW = w / 2f
        val halfH = h / 2f
        val gradRadius = min(radius * 1.5f, min(halfW, halfH))
        val normal = FloatArray(2)
        for (y in 0 until height) {
            for (x in 0 until width) {
                val i = y * width + x
                val coverage = pixels[i] ushr 24
                if (coverage == 0) continue
                edgeNormal(x + 0.5f - halfW, y + 0.5f - halfH, halfW, halfH, gradRadius, normal)
                val intensity = abs(normal[0] * RIM_LIGHT_X + normal[1] * RIM_LIGHT_Y)
                pixels[i] = ((coverage * intensity * RIM_ALPHA).roundToInt() shl 24) or 0xFFFFFF
            }
        }
        bitmap = Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
        bitmap.prepareToDraw()
    }

    val bytes: Int get() = bitmap.byteCount

    fun draw(canvas: Canvas, left: Float, top: Float) {
        canvas.drawBitmap(bitmap, left, top, paint)
    }
}

private const val SHEET_RADIUS = 32f

fun sidePanelRim(width: Int, height: Int, d: Float): RimLight =
    RimLight(width + ceil(SHEET_RADIUS * d).toInt(), height, SHEET_RADIUS * d, d)

internal fun edgeNormal(px: Float, py: Float, halfW: Float, halfH: Float, gradRadius: Float, out: FloatArray) {
    val cx = abs(px) - (halfW - gradRadius)
    val cy = abs(py) - (halfH - gradRadius)
    val len = sqrt(max(cx, 0f) * max(cx, 0f) + max(cy, 0f) * max(cy, 0f))
    val gx: Float
    val gy: Float
    if (len > 0f) {
        gx = max(cx, 0f) / len
        gy = max(cy, 0f) / len
    } else {
        gx = if (cx >= cy) 1f else 0f
        gy = 1f - gx
    }
    out[0] = if (px < 0f) -gx else gx
    out[1] = if (py < 0f) -gy else gy
}
