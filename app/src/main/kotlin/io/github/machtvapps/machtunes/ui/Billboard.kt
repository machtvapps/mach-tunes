package io.github.machtvapps.machtunes.ui

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewTreeObserver
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import io.github.machtvapps.machtunes.R
import com.bumptech.glide.Glide
import com.bumptech.glide.load.engine.bitmap_recycle.BitmapPool
import com.bumptech.glide.load.resource.bitmap.BitmapTransformation
import com.bumptech.glide.load.resource.bitmap.CenterCrop
import com.bumptech.glide.load.resource.drawable.DrawableTransitionOptions
import java.security.MessageDigest

fun stepSlide(index: Int, size: Int, delta: Int): Int = if (size <= 0) 0 else ((index + delta) % size + size) % size

fun boxBlur(pixels: IntArray, width: Int, height: Int, radius: Int): IntArray {
    val out = pixels.copyOf()
    val scratch = IntArray(pixels.size)
    repeat(3) {
        boxPass(out, scratch, width, height, radius, true)
        boxPass(scratch, out, width, height, radius, false)
    }
    return out
}

private fun boxPass(source: IntArray, target: IntArray, width: Int, height: Int, radius: Int, across: Boolean) {
    val span = 2 * radius + 1
    for (y in 0 until height) {
        for (x in 0 until width) {
            var a = 0
            var r = 0
            var g = 0
            var b = 0
            for (k in -radius..radius) {
                val color = if (across) source[y * width + (x + k).coerceIn(0, width - 1)] else source[(y + k).coerceIn(0, height - 1) * width + x]
                a += color ushr 24
                r += (color shr 16) and 0xFF
                g += (color shr 8) and 0xFF
                b += color and 0xFF
            }
            target[y * width + x] = (a / span shl 24) or (r / span shl 16) or (g / span shl 8) or (b / span)
        }
    }
}

private class Blur(private val radius: Int) : BitmapTransformation() {
    override fun transform(pool: BitmapPool, toTransform: Bitmap, outWidth: Int, outHeight: Int): Bitmap {
        val w = toTransform.width
        val h = toTransform.height
        val pixels = IntArray(w * h)
        toTransform.getPixels(pixels, 0, w, 0, 0, w, h)
        return Bitmap.createBitmap(boxBlur(pixels, w, h, radius), w, h, Bitmap.Config.ARGB_8888)
    }

    override fun updateDiskCacheKey(messageDigest: MessageDigest) {
        messageDigest.update("billboard-blur-$radius".toByteArray())
    }

    override fun equals(other: Any?) = other is Blur && other.radius == radius

    override fun hashCode() = radius
}

class Billboard(context: Context) : FrameLayout(context) {
    private val card = FrameLayout(context)
    private val cover = Cover(context, 0f, 95f)
    private val backdrop = ImageView(context)
    private val tag = TextView(context)
    private val title = TextView(context)
    private val facts = TextView(context)
    private val description = TextView(context)
    private val note = TextView(context)
    private val spinner = ProgressBar(context)
    private val column = LinearLayout(context)
    private val buttons = PillStrip(context)
    private val dots = LinearLayout(context)
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val lit = FocusFade(this, FocusZoom.FOCUS_MS) {}
    private val handler = Handler(Looper.getMainLooper())
    private val focusWatch = ViewTreeObserver.OnGlobalFocusChangeListener { _, _ -> lit.set(hasFocus()) }
    private var slides: List<Feature> = emptyList()
    private var index = 0
    private val turn = object : Runnable {
        override fun run() {
            if (!hasFocus() && slides.size > 1) show(stepSlide(index, slides.size, 1))
            handler.postDelayed(this, TURN_MS)
        }
    }

    init {
        layoutParams = RecyclerView.LayoutParams(-1, dp(HEIGHT + 2 * GAP)).apply {
            leftMargin = dp(48 - GAP)
            rightMargin = dp(48 - GAP)
        }
        setWillNotDraw(false)
        clipChildren = false
        val surface = if (Look.dark) DARK_SURFACE else LIGHT_SURFACE
        card.roundCorners(dpf(CORNER))
        card.clipChildren = false
        card.background = GradientDrawable().apply {
            cornerRadius = dpf(CORNER)
            setColor(surface)
        }
        addView(card, LayoutParams(-1, -1).apply { setMargins(dp(GAP), dp(GAP), dp(GAP), dp(GAP)) })
        backdrop.scaleType = ImageView.ScaleType.FIT_XY
        card.addView(backdrop, LayoutParams(-1, -1))
        val scrim = View(context)
        scrim.background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, EASE.map { Look.withAlpha(surface, SCRIM_LEFT + (SCRIM_RIGHT - SCRIM_LEFT) * it) }.toIntArray())
        card.addView(scrim, LayoutParams(-1, -1))
        card.addView(cover, LayoutParams(dp(HEIGHT), -1, Gravity.END))
        val edge = View(context)
        edge.background = GradientDrawable().apply {
            cornerRadius = dpf(CORNER)
            setStroke(dp(1), Look.ink(.16f))
        }
        card.addView(edge, LayoutParams(-1, -1))

        column.orientation = LinearLayout.VERTICAL
        card.addView(column, LayoutParams(dp(TEXT_WIDTH), -2, Gravity.START or Gravity.BOTTOM).apply { leftMargin = dp(PAD) })
        tag.style(Look.bold(context), 11f, Look.secondary)
        tag.letterSpacing = .1f
        title.style(Look.extra(context), 34f, Look.ink)
        facts.style(Look.medium(context), 14f, Look.ink(.85f))
        description.style(Look.medium(context), 14f, Look.secondary)
        description.setLineSpacing(0f, 1.2f)
        note.style(Look.semi(context), 20f, Look.ink)
        note.setLineSpacing(0f, 1.15f)
        for ((view, lines) in listOf(tag to 1, title to 1, facts to 1, description to 2, note to 3)) {
            view.maxLines = lines
            view.ellipsize = TextUtils.TruncateAt.END
        }
        column.addView(tag, LinearLayout.LayoutParams(-1, -2))
        column.addView(title, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6) })
        column.addView(facts, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6) })
        column.addView(description, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
        column.addView(note, LinearLayout.LayoutParams(-1, -2))

        val row = LinearLayout(context)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.clipChildren = false
        row.addView(buttons, LinearLayout.LayoutParams(-2, -2))
        dots.orientation = LinearLayout.HORIZONTAL
        row.addView(dots, LinearLayout.LayoutParams(-2, dp(DOT)).apply { leftMargin = dp(DOTS_GAP) })
        card.addView(row, LayoutParams(-2, -2, Gravity.START or Gravity.BOTTOM).apply {
            leftMargin = dp(PAD)
            bottomMargin = dp(ROW_BOTTOM)
        })
        spinner.indeterminateTintList = ColorStateList.valueOf(Look.secondary)
        card.addView(spinner, LayoutParams(dp(36), dp(36), Gravity.CENTER))
    }

    val gapBelow: Int get() = dp(GAP)

    val focusedPlace: Int get() = buttons.indexOfChild(buttons.focusedChild)

    fun focusPlace(place: Int) {
        (buttons.getChildAt(place) ?: buttons.getChildAt(0))?.requestFocus()
    }

    fun set(features: List<Feature>) {
        val key = slides.getOrNull(index)?.key
        slides = features
        val position = features.indexOfFirst { it.key == key }
        show(position.coerceAtLeast(0), if (position >= 0) buttons.indexOfChild(buttons.focusedChild).coerceAtLeast(0) else 0)
    }

    fun hold(text: String?, actions: List<Pair<String, () -> Unit>>, loading: Boolean) {
        slides = emptyList()
        index = 0
        for (view in listOf(tag, title, facts, description, cover)) view.visibility = GONE
        note.text = text
        note.visibility = if (text.isNullOrEmpty() || loading) GONE else VISIBLE
        spinner.visibility = if (loading) VISIBLE else GONE
        Glide.with(backdrop).load(R.drawable.banner).override(BANNER_WIDTH, BANNER_HEIGHT).transform(CenterCrop(), Blur(BANNER_BLUR))
            .disallowHardwareConfig().transition(DrawableTransitionOptions.withCrossFade(BLEND_MS)).into(backdrop)
        place(if (loading) emptyList() else actions, 0)
        dots.removeAllViews()
    }

    private fun place(actions: List<Pair<String, () -> Unit>>, place: Int) {
        val focused = buttons.hasFocus()
        buttons.removeAllViews()
        actions.forEachIndexed { at, (label, action) ->
            val pill = Pill(context, label, PillSize.LARGE)
            pill.setOnClickListener { action() }
            pill.setOnKeyListener { _, keyCode, event ->
                val delta = when {
                    keyCode == KeyEvent.KEYCODE_DPAD_LEFT && at == 0 -> -1
                    keyCode == KeyEvent.KEYCODE_DPAD_RIGHT && at == actions.lastIndex -> 1
                    else -> 0
                }
                if (delta == 0) return@setOnKeyListener false
                if (event.action == KeyEvent.ACTION_DOWN && slides.size > 1) {
                    show(stepSlide(index, slides.size, delta))
                    restartTurn()
                }
                true
            }
            buttons.addView(pill, LinearLayout.LayoutParams(-2, dp(PillSize.LARGE.height)).apply { if (at > 0) leftMargin = dp(16) })
        }
        (column.layoutParams as MarginLayoutParams).bottomMargin = dp(ROW_BOTTOM + if (actions.isEmpty()) 0 else PillSize.LARGE.height + TEXT_GAP)
        column.requestLayout()
        if (focused) focusPlace(place)
    }

    private fun show(position: Int, place: Int = 0) {
        val slide = slides.getOrNull(position) ?: return
        index = position
        for (view in listOf(tag, title, cover)) view.visibility = VISIBLE
        note.visibility = GONE
        spinner.visibility = GONE
        tag.text = slide.tag.uppercase()
        title.text = slide.title
        facts.text = slide.facts
        description.text = slide.description
        description.visibility = if (slide.description.isNullOrEmpty()) GONE else VISIBLE
        facts.visibility = when {
            !slide.facts.isNullOrEmpty() -> VISIBLE
            description.visibility == GONE -> INVISIBLE
            else -> GONE
        }
        cover.show(slide.title, slide.art)
        val plate = ColorDrawable(Initials.plate(slide.title))
        Glide.with(backdrop).load(slide.art).override(SAMPLE_WIDTH, SAMPLE_HEIGHT).transform(CenterCrop(), Blur(BLUR))
            .disallowHardwareConfig().fallback(plate).error(plate).transition(DrawableTransitionOptions.withCrossFade(BLEND_MS)).into(backdrop)
        place(slide.actions, place)
        dots.removeAllViews()
        if (slides.size > 1) {
            for (place in slides.indices) {
                val dot = View(context)
                dot.background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(if (place == position) Look.ink else Look.ink(.40f))
                }
                dots.addView(dot, LinearLayout.LayoutParams(dp(DOT), dp(DOT)).apply { if (place > 0) leftMargin = dp(DOT_STEP - DOT) })
            }
        }
    }

    override fun dispatchDraw(canvas: Canvas) {
        super.dispatchDraw(canvas)
        val t = lit.t
        if (t <= 0f) return
        val line = dpf(RING)
        ring.strokeWidth = line
        ring.color = Look.ink
        ring.alpha = (255 * t).toInt()
        val r = dpf(CORNER + GAP) - line / 2f
        canvas.drawRoundRect(line / 2f, line / 2f, width - line / 2f, height - line / 2f, r, r, ring)
    }

    private fun restartTurn() {
        handler.removeCallbacks(turn)
        if (isAttachedToWindow && windowVisibility == VISIBLE) handler.postDelayed(turn, TURN_MS)
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        restartTurn()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        viewTreeObserver.addOnGlobalFocusChangeListener(focusWatch)
        restartTurn()
    }

    override fun onDetachedFromWindow() {
        viewTreeObserver.removeOnGlobalFocusChangeListener(focusWatch)
        handler.removeCallbacks(turn)
        super.onDetachedFromWindow()
    }

    private companion object {
        const val HEIGHT = 240
        const val GAP = 6
        const val SAMPLE_WIDTH = 216
        const val SAMPLE_HEIGHT = 60
        const val BLUR = 12
        const val BANNER_WIDTH = 432
        const val BANNER_HEIGHT = 120
        const val BANNER_BLUR = 2
        const val BLEND_MS = 200
        const val SCRIM_LEFT = .86f
        const val SCRIM_RIGHT = .40f
        val EASE = listOf(0f, .156f, .5f, .844f, 1f)
        const val CORNER = 16f
        const val RING = 3f
        const val PAD = 32
        const val TEXT_WIDTH = 520
        const val ROW_BOTTOM = 30
        const val TEXT_GAP = 16
        const val DOT = 8
        const val DOT_STEP = 14
        const val DOTS_GAP = 20

        const val TURN_MS = 8_000L
        val DARK_SURFACE = Color.rgb(0x1B, 0x1B, 0x1D)
        val LIGHT_SURFACE = Color.rgb(0xF4, 0xF4, 0xF6)
    }
}
