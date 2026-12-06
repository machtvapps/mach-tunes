package io.github.machtvapps.machtunes.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.view.Gravity
import android.view.View
import android.view.animation.PathInterpolator
import android.widget.LinearLayout
import android.widget.TextView

enum class PillSize(val height: Int, val padding: Int) {
    COMPACT(36, 18),
    GLYPH(36, 12),
    LARGE(48, 24)
}

class Capsule(private val host: View, private val radius: Float) {
    private val d = host.dpf(1f)
    private val fill = FocusFill(host, radius)
    private val restFill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = d
    }
    private val redraw = { host.invalidate() }
    private val restShadow = Held { w, h, r -> Materials.shadow(w, h, r, REST_BLUR, d, redraw) }

    fun draw(canvas: Canvas, lit: Boolean, t: Float) {
        val w = host.width
        val h = host.height
        val rest = if (lit) 1f - t else 0f
        if (rest > 0f && w > 0) {
            restShadow.get(w, h, radius)?.draw(canvas, 0f, REST_DROP * d, (REST_SHADOW_ALPHA * rest).toInt() shl 24)
            restFill.color = Look.ink(REST_FILL * rest)
            canvas.drawRoundRect(0f, 0f, w.toFloat(), h.toFloat(), radius, radius, restFill)
            val half = d / 2f
            edge.color = Look.ink(REST_EDGE * rest)
            canvas.drawRoundRect(half, half, w - half, h - half, radius - half, radius - half, edge)
        }
        fill.draw(canvas, t, Look.ink)
    }

    private companion object {
        const val REST_FILL = 0x38 / 255f
        const val REST_EDGE = 0x59 / 255f
        const val REST_BLUR = 4f
        const val REST_DROP = 2f
        const val REST_SHADOW_ALPHA = 0x42
    }
}

class Pill(context: Context, label: String, size: PillSize = PillSize.COMPACT) : TextView(context) {
    private val capsule = Capsule(this, context.dpf(size.height / 2f))
    private val fade = FocusFade(this, FocusZoom.FOCUS_MS) { restyle() }

    var lit = size == PillSize.LARGE
        set(value) {
            field = value
            restyle()
        }

    init {
        text = label
        gravity = Gravity.CENTER
        isFocusable = true
        isFocusableInTouchMode = true
        maxLines = 1
        setWillNotDraw(false)
        val side = dp(size.padding)
        setPadding(side, 0, side, 0)
        when (size) {
            PillSize.LARGE -> {
                style(Look.bold(context), 16f, Look.ink)
                letterSpacing = .3f / 16f
            }
            PillSize.GLYPH -> style(Look.icons(context), 20f, Look.ink)
            PillSize.COMPACT -> {
                style(Look.semi(context), 15f, Look.ink)
                letterSpacing = .3f / 15f
            }
        }
        layoutParams = LinearLayout.LayoutParams(-2, dp(size.height))
        restyle()
    }

    override fun onFocusChanged(focused: Boolean, direction: Int, previouslyFocusedRect: android.graphics.Rect?) {
        super.onFocusChanged(focused, direction, previouslyFocusedRect)
        fade.set(focused)
    }

    private fun restyle() {
        val t = fade.t
        setTextColor(mix(if (lit) Look.ink else Look.ink(IDLE_INK), Look.on, t))
        if (Look.dark && !lit && t < .5f) Look.shadow(this) else setShadowLayer(0f, 0f, 0f, 0)
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        capsule.draw(canvas, lit, fade.t)
        super.onDraw(canvas)
    }

    private companion object {
        const val IDLE_INK = 0xB3 / 255f
    }
}

class CornerButton(context: Context, icon: Icon, radiusDp: Float = 8f, private val iconDp: Float = 20f) : View(context) {
    private val glow = Glow.pillFocus(context.dpf(1f), context.dpf(radiusDp))
    private var drawable = IconDrawable(context, icon, context.dpf(iconDp))

    var icon: Icon = icon
        set(value) {
            if (field === value) return
            field = value
            drawable = IconDrawable(context, value, context.dpf(iconDp))
            invalidate()
        }

    var active = true
        set(value) {
            field = value
            invalidate()
        }

    init {
        isFocusable = true
        isFocusableInTouchMode = true
    }

    override fun onFocusChanged(focused: Boolean, direction: Int, previouslyFocusedRect: android.graphics.Rect?) {
        super.onFocusChanged(focused, direction, previouslyFocusedRect)
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        if (isFocused) {
            glow.setBounds(0, 0, width, height)
            glow.draw(canvas)
        }
        drawable.color = when {
            isFocused && active -> Look.on
            isFocused -> Look.withAlpha(Look.on, .45f)
            active -> Look.ink
            else -> Look.ink(.40f)
        }
        drawable.setBounds(0, 0, width, height)
        drawable.draw(canvas)
    }
}

open class PillStrip(context: Context) : LinearLayout(context) {
    init {
        orientation = HORIZONTAL
        clipChildren = false
        clipToPadding = false
        isFocusable = true
        descendantFocusability = FOCUS_AFTER_DESCENDANTS
    }

    override fun addFocusables(views: ArrayList<View>, direction: Int, focusableMode: Int) {
        if (!hasFocus() && (direction == FOCUS_UP || direction == FOCUS_DOWN)) {
            if (childCount > 0) views.add(this)
        } else {
            super.addFocusables(views, direction, focusableMode)
        }
    }

    override fun onRequestFocusInDescendants(direction: Int, previouslyFocusedRect: android.graphics.Rect?): Boolean {
        for (place in 0 until childCount) if (getChildAt(place).requestFocus()) return true
        return false
    }
}

class TopBar(context: Context) : LinearLayout(context) {
    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        clipChildren = false
        clipToPadding = false
    }

    fun addPill(label: String, onChosen: () -> Unit): Pill {
        val pill = Pill(context, label)
        pill.setOnClickListener { onChosen() }
        addView(pill, LayoutParams(-2, dp(PillSize.COMPACT.height)).apply { if (childCount > 0) leftMargin = dp(8) })
        return pill
    }
}

internal object Status {
    const val ZOOM = 1.08f
    const val PRESSED = .92f
    const val MS = 150L
    val easeOut = PathInterpolator(.215f, .61f, .355f, 1f)

    fun animate(view: View) {
        val target = when {
            view.isPressed -> PRESSED
            view.isFocused -> ZOOM
            else -> 1f
        }
        view.animate().scaleX(target).scaleY(target).setDuration(MS).setInterpolator(easeOut)
    }
}
