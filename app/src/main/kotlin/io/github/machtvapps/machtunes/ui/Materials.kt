package io.github.machtvapps.machtunes.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import java.util.concurrent.Executors
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlin.random.Random

class MenuColors(
    val day: Boolean,
    val ink: Int,
    val secondary: Int,
    val chevron: Int,
    val separator: Int,
    val rowTop: Int,
    val rowBottom: Int,
    val rowBorder: Int,
    val rowHighlight: Int,
    val box: Int,
    val knob: Int,
    val focusFill: Int,
    val focusBox: Int,
    val focusInk: Int,
    val focusChevron: Int
)

val NIGHT_MENU = MenuColors(
    day = false,
    ink = 0xFFE8E9EC.toInt(),
    secondary = 0xFFAEAEB2.toInt(),
    chevron = 0xFF8E8E93.toInt(),
    separator = 0x1AE8E9EC,
    rowTop = 0x0FFFFFFF,
    rowBottom = 0x05FFFFFF,
    rowBorder = 0x14FFFFFF,
    rowHighlight = 0x14FFFFFF,
    box = 0x14FFFFFF,
    knob = 0xFF1C1C1E.toInt(),
    focusFill = 0xFFFFFFFF.toInt(),
    focusBox = 0xFFE5E5EA.toInt(),
    focusInk = 0xFF15171B.toInt(),
    focusChevron = 0xFF8E8E93.toInt()
)

val DAY_MENU = MenuColors(
    day = true,
    ink = 0xFF15171B.toInt(),
    secondary = 0xFF5D5D5D.toInt(),
    chevron = 0xFF6C6C70.toInt(),
    separator = 0x1A15171B,
    rowTop = 0x8CFFFFFF.toInt(),
    rowBottom = 0x8CFFFFFF.toInt(),
    rowBorder = 0xBFFFFFFF.toInt(),
    rowHighlight = 0xE6FFFFFF.toInt(),
    box = 0x0F15171B,
    knob = 0xFFFFFFFF.toInt(),
    focusFill = 0xFF15171B.toInt(),
    focusBox = 0xFF3A3A3C.toInt(),
    focusInk = 0xFFFFFFFF.toInt(),
    focusChevron = 0xFFAEAEB2.toInt()
)

val Look.menu: MenuColors get() = if (dark) NIGHT_MENU else DAY_MENU

const val MIRROR_BASE = 0xFF050608.toInt()
const val FROST_BASE = 0xFFECEEF1.toInt()

private const val MIRROR_GRAIN = 2f
private const val FROST_GRAIN = 6f
private const val LIGHT_STEP = 8

internal class Noise(private var state: Int) {
    fun next(): Float {
        state = state xor (state shl 13)
        state = state xor (state ushr 17)
        state = state xor (state shl 5)
        return (state ushr 8) / 16777216f
    }
}
private class Mottling(private val w: Int, private val h: Int) {
    private val gx = 12
    private val gy = 17
    private val grid = Random(7).let { random -> FloatArray(gx * gy) { random.nextFloat() } }

    private fun smooth(t: Float) = t * t * (3 - 2 * t)

    fun alpha(px: Float, py: Float): Float {
        val fy = ((py - 0.5f) / (h - 1).coerceAtLeast(1)).coerceIn(0f, 1f) * (gy - 1)
        val y0 = fy.toInt().coerceAtMost(gy - 2)
        val ty = smooth(fy - y0)
        val fx = ((px - 0.5f) / (w - 1).coerceAtLeast(1)).coerceIn(0f, 1f) * (gx - 1)
        val x0 = fx.toInt().coerceAtMost(gx - 2)
        val tx = smooth(fx - x0)
        val top = grid[y0 * gx + x0] + (grid[y0 * gx + x0 + 1] - grid[y0 * gx + x0]) * tx
        val bottom = grid[(y0 + 1) * gx + x0] + (grid[(y0 + 1) * gx + x0 + 1] - grid[(y0 + 1) * gx + x0]) * tx
        val v = top + (bottom - top) * ty
        return ((v * 0.55f - 0.12f) * 0.5f).coerceIn(0f, 1f)
    }
}

private fun toward(c: Float, target: Float, a: Float) = c + (target - c) * a

private fun glow(x: Float, y: Float, cx: Float, cy: Float, rx: Float, ry: Float): Float {
    val dx = (x - cx) / rx
    val dy = (y - cy) / ry
    return exp(-(dx * dx + dy * dy))
}

private fun smoothstep(from: Float, to: Float, x: Float): Float {
    val t = ((x - from) / (to - from)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

private fun level(v: Float) = v.roundToInt().coerceIn(0, 255)

private fun light(day: Boolean, fx: Float, fy: Float, fw: Float, fh: Float, mottling: Mottling?, out: FloatArray) {
    val v = fy / fh
    var r: Float
    var g: Float
    var b: Float
    if (day) {
        r = 244f - 17f * v
        g = 245f - 15f * v
        b = 247f - 13f * v
        val ex = (fx - 0.5f * fw) / (1.4f * fw)
        val ey = (fy - 0.4f * fh) / fh
        val edgeA = ((sqrt(ex * ex + ey * ey) - 0.55f) / 0.45f).coerceIn(0f, 1f) * 0.16f
        r = toward(r, 140f, edgeA); g = toward(g, 150f, edgeA); b = toward(b, 168f, edgeA)
        val sx = (fx - fw) / (0.7f * fw)
        val sy = (fy - fh) / (0.6f * fh)
        val shadeA = (1f - sqrt(sx * sx + sy * sy) / 0.7f).coerceIn(0f, 1f) * 0.38f
        r = toward(r, 178f, shadeA); g = toward(g, 190f, shadeA); b = toward(b, 208f, shadeA)
        val kx = (fx - 0.18f * fw) / (0.8f * fw)
        val ky = fy / (0.6f * fh)
        val keyA = (1f - sqrt(kx * kx + ky * ky) / 0.7f).coerceIn(0f, 1f) * 0.95f
        r = toward(r, 255f, keyA); g = toward(g, 255f, keyA); b = toward(b, 255f, keyA)
        val frostA = mottling!!.alpha(fx, fy)
        r = toward(r, 255f, frostA); g = toward(g, 255f, frostA); b = toward(b, 255f, frostA)
    } else {
        r = 5f - 3f * v
        g = 6f - 4f * v
        b = 8f - 5f * v
        val lightA = glow(fx, fy, 0.42f * fw, -0.05f * fh, 0.55f * fw, 0.42f * fh) * 0.085f
        r = toward(r, 205f, lightA); g = toward(g, 215f, lightA); b = toward(b, 230f, lightA)
        val roomA = glow(fx, fy, 0.78f * fw, 0.95f * fh, 0.6f * fw, 0.35f * fh) * 0.03f
        r = toward(r, 170f, roomA); g = toward(g, 182f, roomA); b = toward(b, 200f, roomA)
        val ex = (fx - 0.5f * fw) / (0.75f * fw)
        val ey = (fy - 0.45f * fh) / (0.7f * fh)
        val edgeA = smoothstep(0.35f, 1.15f, sqrt(ex * ex + ey * ey)) * 0.75f
        r *= 1f - edgeA
        g *= 1f - edgeA
        b *= 1f - edgeA
    }
    out[0] = r
    out[1] = g
    out[2] = b
}

fun materialPixels(width: Int, height: Int, day: Boolean): IntArray {
    val w = width.coerceAtLeast(1)
    val h = height.coerceAtLeast(1)
    val fw = w.toFloat()
    val fh = h.toFloat()
    val mottling = if (day) Mottling(w, h) else null
    val gw = w / LIGHT_STEP + 2
    val gh = h / LIGHT_STEP + 2
    val grid = FloatArray(gw * gh * 3)
    val sample = FloatArray(3)
    for (j in 0 until gh) {
        for (i in 0 until gw) {
            light(day, i * LIGHT_STEP + 0.5f, j * LIGHT_STEP + 0.5f, fw, fh, mottling, sample)
            val k = (j * gw + i) * 3
            grid[k] = sample[0]
            grid[k + 1] = sample[1]
            grid[k + 2] = sample[2]
        }
    }
    val pixels = IntArray(w * h)
    val noise = Noise(if (day) 0x2F6E2B1 else 0x1B873593)
    val grain = if (day) FROST_GRAIN else MIRROR_GRAIN
    for (y in 0 until h) {
        val j = y / LIGHT_STEP
        val ty = (y % LIGHT_STEP) / LIGHT_STEP.toFloat()
        for (x in 0 until w) {
            val i = x / LIGHT_STEP
            val tx = (x % LIGHT_STEP) / LIGHT_STEP.toFloat()
            val k00 = (j * gw + i) * 3
            val k10 = k00 + 3
            val k01 = k00 + gw * 3
            val k11 = k01 + 3
            val n = (noise.next() - 0.5f) * grain + noise.next() + noise.next() - 1f
            var argb = 0xFF shl 24
            for (c in 0 until 3) {
                val top = grid[k00 + c] + (grid[k10 + c] - grid[k00 + c]) * tx
                val bottom = grid[k01 + c] + (grid[k11 + c] - grid[k01 + c]) * tx
                argb = argb or (level(top + (bottom - top) * ty + n) shl (16 - 8 * c))
            }
            pixels[y * w + x] = argb
        }
    }
    return pixels
}

object Materials {
    private val sheets = HashMap<Boolean, Bitmap>()
    private val rims = object : LruCache<String, RimLight>(24 * 1024 * 1024) {
        override fun sizeOf(key: String, value: RimLight): Int = value.bytes
    }
    private val shadows = object : LruCache<String, BakedShadow>(16 * 1024 * 1024) {
        override fun sizeOf(key: String, value: BakedShadow): Int = value.bytes
    }
    private val waiting = HashMap<String, MutableList<() -> Unit>>()
    private val worker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private var sheetWidth = 0
    private var sheetHeight = 0

    fun prepare(context: Context) {
        sheetWidth = context.dp(380)
        sheetHeight = context.resources.displayMetrics.heightPixels
        sheet(!Look.dark) {}
    }

    fun sheet(day: Boolean, ready: () -> Unit): Bitmap? {
        sheets[day]?.let { return it }
        val w = sheetWidth
        val h = sheetHeight
        if (w > 0) bake("sheet:$day", ready, { Bitmap.createBitmap(materialPixels(w, h, day), w, h, Bitmap.Config.ARGB_8888) }) { bitmap ->
            sheets[day] = bitmap.also { it.prepareToDraw() }
        }
        return null
    }

    fun rim(width: Int, height: Int, radius: Float, sheet: Boolean, d: Float, ready: () -> Unit): RimLight? {
        val key = "rim:${width}x$height:$radius:$sheet"
        rims.get(key)?.let { return it }
        bake(key, ready, { if (sheet) sidePanelRim(width, height, d) else RimLight(width, height, radius, d) }) { rims.put(key, it) }
        return null
    }

    fun shadow(width: Int, height: Int, radius: Float, blurDp: Float, d: Float, ready: () -> Unit): BakedShadow? {
        if (width <= 0 || height <= 0) return null
        val key = "shadow:${width}x$height:$radius:$blurDp"
        shadows.get(key)?.let { return it }
        bake(key, ready, { BakedShadow(width, height, radius, blurDp, d) }) { shadows.put(key, it) }
        return null
    }

    fun <T> later(work: () -> T, done: (T) -> Unit) {
        worker.execute {
            val result = work()
            main.post { done(result) }
        }
    }

    private fun <T> bake(key: String, ready: () -> Unit, work: () -> T, done: (T) -> Unit) {
        val queue = waiting[key]
        if (queue != null) {
            queue += ready
            return
        }
        waiting[key] = mutableListOf(ready)
        worker.execute {
            val result = work()
            main.post {
                done(result)
                waiting.remove(key)?.forEach { it() }
            }
        }
    }

    fun clear() = sheets.clear()
}

class Held<T : Any>(private val fetch: (Int, Int, Float) -> T?) {
    private var held: T? = null
    private var width = 0
    private var height = 0
    private var radius = 0f

    fun get(width: Int, height: Int, radius: Float): T? {
        if (held == null || width != this.width || height != this.height || radius != this.radius) {
            held = fetch(width, height, radius)
            this.width = width
            this.height = height
            this.radius = radius
        }
        return held
    }
}

class MenuSurface(private val d: Float, private val radius: Float, private val sheet: Boolean) : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val shape = Path()
    private val matrix = Matrix()
    private var opacity = 255
    private val redraw = { invalidateSelf() }
    private val rim = Held { w, h, r -> Materials.rim(w, h, r, sheet, d, redraw) }
    private var shaded: Bitmap? = null
    private var shader: BitmapShader? = null

    override fun onBoundsChange(bounds: Rect) {
        val r = radius
        val radii = if (sheet) floatArrayOf(r, r, 0f, 0f, 0f, 0f, r, r) else FloatArray(8) { r }
        shape.reset()
        shape.addRoundRect(RectF(bounds), radii, Path.Direction.CW)
    }

    override fun draw(canvas: Canvas) {
        val b = bounds
        val w = b.width()
        val h = b.height()
        if (w <= 0 || h <= 0) return
        val day = !Look.dark
        val material = Materials.sheet(day, redraw)
        if (material != null) {
            if (material !== shaded) {
                shaded = material
                shader = BitmapShader(material, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
            }
            matrix.setScale(w.toFloat() / material.width, h.toFloat() / material.height)
            matrix.postTranslate(b.left.toFloat(), b.top.toFloat())
            shader?.setLocalMatrix(matrix)
            paint.shader = shader
        } else {
            paint.shader = null
            paint.color = if (day) FROST_BASE else MIRROR_BASE
        }
        paint.alpha = opacity
        canvas.drawPath(shape, paint)
        val edge = rim.get(w, h, radius) ?: return
        canvas.save()
        canvas.clipRect(b)
        edge.draw(canvas, b.left.toFloat(), b.top.toFloat())
        canvas.restore()
    }

    override fun setAlpha(alpha: Int) {
        opacity = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        paint.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
