package io.github.machtvapps.machtunes.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide

class Feature(
    val key: String,
    val tag: String,
    val title: String,
    val facts: String?,
    val art: String?,
    val description: String? = null,
    val actions: List<Pair<String, () -> Unit>> = emptyList()
)

class Quick(val key: String, val title: String, val detail: String, val art: String?, val open: () -> Unit)

class Filter(
    val name: String,
    var detail: String?,
    val current: () -> Boolean = { false },
    val open: () -> Unit
)

fun View.roundCorners(radius: Float) {
    clipToOutline = true
    outlineProvider = object : ViewOutlineProvider() {
        override fun getOutline(view: View, outline: Outline) {
            outline.setRoundRect(0, 0, view.width, view.height, radius)
        }
    }
}

class Cover(context: Context, radiusDp: Float, private val letterSp: Float) : FrameLayout(context) {
    private val image = ImageView(context)
    private val initial = TextView(context)
    private val target = ArtTarget(image, initial)
    private var shown: String? = ""

    init {
        roundCorners(dpf(radiusDp))
        background = GradientDrawable().apply {
            cornerRadius = dpf(radiusDp)
            setColor(Look.ink(.12f))
        }
        initial.style(Look.extra(context), letterSp, Look.withAlpha(Color.WHITE, .92f))
        initial.gravity = Gravity.CENTER
        addView(initial, LayoutParams(-1, -1))
        image.scaleType = ImageView.ScaleType.CENTER_CROP
        addView(image, LayoutParams(-1, -1))
    }

    fun show(title: String, art: String?) {
        initial.initials(title, letterSp)
        if (art == shown) return
        shown = art
        Glide.with(context.applicationContext).load(art).into(target)
    }
}

class Backdrop(context: Context) : FrameLayout(context) {
    private val image = ImageView(context)
    private var shown: String? = ""

    init {
        image.scaleType = ImageView.ScaleType.CENTER_CROP
        addView(image, LayoutParams(-1, -1))
    }

    fun show(art: String?, sideways: Boolean, far: Float = .40f) {
        if (art != shown) {
            shown = art
            Glide.with(context.applicationContext).load(art).override(BLUR_PIXELS, BLUR_PIXELS).centerCrop().into(image)
        }
        if (childCount == 1) addView(ShadeView(context, Look.crust, .92f, far, sideways), LayoutParams(-1, -1))
    }

    private companion object {
        const val BLUR_PIXELS = 12
    }
}

class QuickRow(context: Context) : LinearLayout(context) {
    private val cover = Cover(context, 8f, 15f)
    private val title = TextView(context)
    private val detail = TextView(context)
    private val rest = Glow(context.dpf(12f), emptyList(), fill = Look.ink(.07f))
    private val fill = FocusFill(this, context.dpf(12f))
    private val fade = FocusFade(this, FocusZoom.FOCUS_MS) { t ->
        title.setTextColor(mix(Look.ink, Look.on, t))
        detail.setTextColor(mix(Look.secondary, Look.withAlpha(Look.on, .70f), t))
    }

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        isFocusable = true
        isFocusableInTouchMode = true
        setWillNotDraw(false)
        setPadding(dp(6), 0, dp(10), 0)
        addView(cover, LayoutParams(dp(34), dp(34)))
        val text = LinearLayout(context)
        text.orientation = VERTICAL
        addView(text, LayoutParams(0, -2, 1f).apply { leftMargin = dp(9) })
        title.style(Look.semi(context), 12f, Look.ink)
        title.maxLines = 1
        title.ellipsize = TextUtils.TruncateAt.END
        text.addView(title, LayoutParams(-1, -2))
        detail.style(Look.medium(context), 10.5f, Look.secondary)
        detail.maxLines = 1
        detail.ellipsize = TextUtils.TruncateAt.END
        text.addView(detail, LayoutParams(-1, -2))
    }

    var quick: Quick? = null
        private set

    fun bind(quick: Quick) {
        this.quick = quick
        title.text = quick.title
        detail.text = quick.detail
        cover.show(quick.title, quick.art)
        setOnClickListener { quick.open() }
    }

    override fun onFocusChanged(gainFocus: Boolean, direction: Int, previouslyFocusedRect: Rect?) {
        super.onFocusChanged(gainFocus, direction, previouslyFocusedRect)
        fade.set(gainFocus)
    }

    override fun onDraw(canvas: Canvas) {
        rest.alpha = ((1f - fade.t) * 255).toInt()
        rest.setBounds(0, 0, width, height)
        rest.draw(canvas)
        fill.draw(canvas, fade.t, Look.ink)
        super.onDraw(canvas)
    }
}

class FilterCard(context: Context, private val filter: Filter) : LinearLayout(context) {
    private val name = TextView(context)
    private val detail = TextView(context)
    private val rest = Glow(context.dpf(12f), emptyList(), fill = Look.ink(.07f), stroke = Look.ink(.16f), strokeWidth = context.dpf(1f))
    private val chosen = Glow(context.dpf(12f), emptyList(), fill = Look.ink(.16f), stroke = Look.secondary, strokeWidth = context.dpf(2f))
    private val fill = FocusFill(this, context.dpf(12f))
    private val fade = FocusFade(this, FocusZoom.FOCUS_MS) { t ->
        name.setTextColor(mix(Look.ink, Look.on, t))
        detail.setTextColor(mix(Look.secondary, Look.withAlpha(Look.on, .70f), t))
    }

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER_VERTICAL
        isFocusable = true
        isFocusableInTouchMode = true
        setWillNotDraw(false)
        setPadding(dp(12), 0, dp(10), 0)
        name.style(Look.semi(context), 15f, Look.ink)
        name.maxLines = 1
        name.ellipsize = TextUtils.TruncateAt.END
        name.text = filter.name
        addView(name, LayoutParams(-1, -2))
        detail.style(Look.medium(context), 12f, Look.secondary)
        detail.maxLines = 1
        detail.ellipsize = TextUtils.TruncateAt.END
        detail.text = filter.detail
        if (!filter.detail.isNullOrEmpty()) addView(detail, LayoutParams(-1, -2))
        setOnClickListener {
            filter.open()
            val strip = parent as? ViewGroup ?: return@setOnClickListener
            for (place in 0 until strip.childCount) strip.getChildAt(place).invalidate()
        }
    }

    fun refresh() {
        detail.text = filter.detail
        invalidate()
    }

    override fun onFocusChanged(gainFocus: Boolean, direction: Int, previouslyFocusedRect: Rect?) {
        super.onFocusChanged(gainFocus, direction, previouslyFocusedRect)
        fade.set(gainFocus)
    }

    override fun onDraw(canvas: Canvas) {
        val plate = if (filter.current()) chosen else rest
        plate.alpha = ((1f - fade.t) * 255).toInt()
        plate.setBounds(0, 0, width, height)
        plate.draw(canvas)
        fill.draw(canvas, fade.t, Look.ink)
        super.onDraw(canvas)
    }
}

class FilterStrip(context: Context, filters: List<Filter>) : PillStrip(context) {
    init {
        setPadding(dp(48), dp(4), dp(48), dp(14))
        layoutParams = RecyclerView.LayoutParams(-1, -2)
        filters.forEachIndexed { place, filter ->
            addView(FilterCard(context, filter), LayoutParams(dp(116), dp(50)).apply { if (place > 0) leftMargin = dp(24) })
        }
    }
}

class TabHeader(context: Context, val chips: ChipStrip?, val top: View?, private val billboard: Billboard? = null) : LinearLayout(context) {
    init {
        orientation = VERTICAL
        clipChildren = false
        clipToPadding = false
        layoutParams = RecyclerView.LayoutParams(-1, -2)
        for (view in listOfNotNull(billboard, chips, top)) {
            if (view === chips) {
                chips.setPadding(dp(48), billboard?.let { dp(14) - it.gapBelow } ?: dp(4), dp(48), dp(14))
                addView(chips, LayoutParams(-1, -2))
                continue
            }
            val wanted = view.layoutParams as MarginLayoutParams
            addView(view, LayoutParams(wanted.width, wanted.height).apply {
                leftMargin = wanted.leftMargin
                rightMargin = wanted.rightMargin
                topMargin = wanted.topMargin
                bottomMargin = wanted.bottomMargin
            })
        }
    }

    override fun focusSearch(focused: View?, direction: Int): View? {
        val from = when (direction) {
            FOCUS_DOWN -> billboard
            FOCUS_UP -> top
            else -> null
        }
        val next = super.focusSearch(focused, direction)
        if (chips != null && from != null && from.hasFocus() && (next == null || !isInside(next, from))) return chips
        return next
    }

    private fun isInside(view: View, parent: View): Boolean {
        var at: View? = view
        while (at != null) {
            if (at === parent) return true
            at = at.parent as? View
        }
        return false

    }
}

