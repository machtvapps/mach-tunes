package io.github.machtvapps.machtunes.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

private const val FIRST = 1900
private const val LAST = 2020
private const val CREAM = 0xFFF3E9D2.toInt()
private const val WHITE = 0xFFFFFFFF.toInt()
private const val INK = 0xFF1C1C1E.toInt()

class DecadeArt(context: Context, private val start: Int) : Drawable() {
    private val bitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Look.extra(context)
        color = decadeInk(start)
        textAlign = Paint.Align.CENTER
    }
    private val label = decadeLabel(start)

    override fun draw(canvas: Canvas) {
        val b = bounds
        if (b.width() <= 0) return
        val side = b.width()
        val bitmap = drawn.getOrPut(designed(start) to side) {
            Bitmap.createBitmap(decadePixels(start, side), side, side, Bitmap.Config.ARGB_8888)
        }
        canvas.drawBitmap(bitmap, null, b, bitmapPaint)
        text.textSize = (if (label.length > 3) 26f else 32f) * side / ArtPlate.SIZE
        canvas.drawText(label, b.exactCenterX(), b.exactCenterY() - (text.ascent() + text.descent()) / 2f, text)
    }

    override fun setAlpha(alpha: Int) {
        bitmapPaint.alpha = alpha
        text.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        bitmapPaint.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.OPAQUE

    private companion object {
        val drawn = HashMap<Pair<Int, Int>, Bitmap>()
    }
}

private fun designed(start: Int): Int = start.coerceIn(FIRST, LAST) / 10 * 10

fun decadeLabel(start: Int): String = if (start in 1930..1999) "${start % 100}s" else "${start}s"

fun decadeInk(start: Int): Int = when (designed(start)) {
    1900, 1990 -> INK
    1910, 1940 -> CREAM
    else -> WHITE
}

fun decadePixels(start: Int, size: Int): IntArray {
    val decade = designed(start)
    val noise = Noise(0x5EED + decade)
    val confetti = if (decade == 1990) Confetti(Noise(0xC0FFEE)) else null
    return IntArray(size * size) { i ->
        val u = (i % size + .5f) / size
        val v = (i / size + .5f) / size
        val colour = when (decade) {
            1900 -> nouveau(u, v)
            1910 -> if (((u + v) * 8f).mod(1f) < .18f) 0x77764D else 0x4E5232
            1920 -> deco(u, v)
            1930 -> streamline(u, v)
            1940 -> if (((v + abs(u - .5f)) * 5f).mod(1f) < .28f) 0xA83232 else 0x23304F
            1950 -> polka(u, v)
            1960 -> sunburst(u, v)
            1970 -> rainbow(u, v)
            1980 -> synth(u, v, noise)
            1990 -> confetti!!.at(u, v)
            2000 -> gloss(u, v, noise)
            2010 -> if (hypot(u - .72f, v - .7f) < .42f) 0x1F9C7A else 0xD9553F
            else -> mesh(u, v, noise)
        }
        colour or (0xFF shl 24)
    }
}

private fun nouveau(u: Float, v: Float): Int {
    for (k in 0 until 3) {
        val curve = .3f + .2f * k + .12f * sin(u * 2f * PI.toFloat() * 1.2f + k * 1.7f)
        if (abs(v - curve) < .014f) return 0xB08D5E
    }
    return 0xE3CFA8
}

private fun deco(u: Float, v: Float): Int {
    val r = hypot(u - .5f, v - 1.05f)
    if (r in .30f..0.335f) return 0x8A6A1E
    if (r < .30f) return 0x141414
    val angle = atan2(1.05f - v, u - .5f)
    return if (floor(angle / (PI.toFloat() / 14f)).toInt() % 2 == 0) 0x8A6A1E else 0x141414
}

private fun streamline(u: Float, v: Float): Int {
    for (line in listOf(.70f, .78f, .86f)) {
        if (abs(v - line) < .016f && u in .42f..0.95f) return 0x7E8AA3
    }
    return 0x1E2B4A
}

private fun polka(u: Float, v: Float): Int {
    val row = floor(v * 5f)
    val shift = if (row.toInt() % 2 == 0) 0f else .5f
    val cx = (floor(u * 5f + shift) + .5f - shift) / 5f
    val cy = (row + .5f) / 5f
    return if (hypot(u - cx, v - cy) < .055f) 0xC2477E else 0x1E8C82
}

private fun sunburst(u: Float, v: Float): Int {
    val r = hypot(u - .5f, v - .5f)
    if (r < .16f) return 0x4B2A7A
    val angle = atan2(v - .5f, u - .5f) + PI.toFloat()
    return if (floor(angle / (PI.toFloat() / 9f)).toInt() % 2 == 0) 0xC4501A else 0xA3245E
}

private fun rainbow(u: Float, v: Float): Int = when (floor(hypot(u, v - 1f) * 6f).toInt()) {
    2 -> 0xB5801F
    3 -> 0xA8521F
    4 -> 0x7A3320
    else -> 0x4A2F1C
}

private fun synth(u: Float, v: Float, noise: Noise): Int {
    val horizon = .62f
    if (v < horizon) {
        val sun = hypot(u - .5f, v - horizon)
        if (sun < .3f && ((horizon - v) * 22f).mod(1f) > .22f) return blend(0xC84A2A, 0xB0246E, (horizon - v) / .3f, noise)
        return blend(0x140B2E, 0x2A1052, v / horizon, noise)
    }
    val depth = (v - horizon) / (1f - horizon)
    val across = (u - .5f) / (depth + .05f)
    val lineV = depth > .08f && ((1f / (depth + .08f)) * 1.2f).mod(1f) < .12f + .3f * depth
    val lineU = (across * 2.5f).mod(1f) < .06f + .06f * depth
    return if (lineU || lineV) 0x178892 else 0x140B2E
}

private class Confetti(noise: Noise) {
    private class Piece(val x: Float, val y: Float, val angle: Float, val colour: Int)

    private val pieces = List(16) {
        Piece(noise.next(), noise.next(), noise.next() * PI.toFloat(), listOf(0x1F8C8C, 0x9E7BD0, 0xE8B820)[it % 3])
    }

    fun at(u: Float, v: Float): Int {
        for (piece in pieces) {
            val dx = u - piece.x
            val dy = v - piece.y
            val along = dx * cos(piece.angle) + dy * sin(piece.angle)
            val side = -dx * sin(piece.angle) + dy * cos(piece.angle)
            if (abs(along) < .07f && abs(side) < .02f) return piece.colour
        }
        return 0xF2EEE4
    }
}

private fun gloss(u: Float, v: Float, noise: Noise): Int {
    val base = blend(0x2E8EC4, 0x145C99, v, noise)
    val inGloss = ((u - .5f) / .6f).let { it * it } + ((v - .18f) / .28f).let { it * it } < 1f
    return if (inGloss) blend(base, 0xFFFFFF, .10f, noise) else base
}

private fun mesh(u: Float, v: Float, noise: Noise): Int {
    val a = exp(-(hypot(u - .15f, v - .2f) / .45f).let { it * it })
    val b = exp(-(hypot(u - .85f, v - .35f) / .45f).let { it * it })
    val c = exp(-(hypot(u - .45f, v - .95f) / .45f).let { it * it })
    val sum = a + b + c + 1e-4f
    fun channel(shift: Int) = (((0x6A4BE0 shr shift) and 0xFF) * a + ((0xC83F8F shr shift) and 0xFF) * b + ((0x2C7FD0 shr shift) and 0xFF) * c) / sum
    return dithered(channel(16), channel(8), channel(0), noise)
}

private fun blend(from: Int, to: Int, t: Float, noise: Noise): Int {
    val k = t.coerceIn(0f, 1f)
    fun channel(shift: Int): Float {
        val a = (from shr shift) and 0xFF
        val b = (to shr shift) and 0xFF
        return a + (b - a) * k
    }
    return dithered(channel(16), channel(8), channel(0), noise)
}

private fun dithered(r: Float, g: Float, b: Float, noise: Noise): Int {
    fun level(c: Float) = (c + noise.next() + noise.next() - 1f).roundToInt().coerceIn(0, 255)
    return (level(r) shl 16) or (level(g) shl 8) or level(b)
}
