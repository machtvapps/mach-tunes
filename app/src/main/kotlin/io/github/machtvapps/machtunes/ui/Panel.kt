package io.github.machtvapps.machtunes.ui

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Shader
import android.text.Editable
import android.text.InputType
import android.text.TextPaint
import android.text.TextUtils
import android.text.TextWatcher
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.LinearInterpolator
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.view.animation.PathInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import io.github.machtvapps.machtunes.R
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

class PanelItem(
    val label: CharSequence,
    val value: (() -> CharSequence?)? = null,
    val checked: (() -> Boolean)? = null,
    val current: (() -> Boolean)? = null,
    val glyph: String? = null,
    val toggle: (() -> Boolean)? = null,
    val divider: Boolean = false,
    val fixed: Boolean = false,
    val favourite: (() -> Boolean)? = null,
    val onHold: ((PanelView) -> Unit)? = null,
    val view: View? = null,
    val enabled: (() -> Boolean)? = null,
    val onClick: (PanelView) -> Unit
)

class PanelPage(
    val title: CharSequence?,
    val text: CharSequence? = null,
    val view: View? = null,
    val searchable: Boolean = false,
    val header: View? = null,
    private val source: () -> List<PanelItem> = { emptyList() }
) {
    constructor(title: CharSequence?, items: List<PanelItem>, searchable: Boolean = false) : this(title, null, null, searchable, null, { items })

    val items: List<PanelItem> get() = source()

    fun shown(query: String): List<PanelItem> =
        if (!searchable || query.isEmpty()) items else items.filter { it.fixed || it.label.contains(query, ignoreCase = true) }
}

private val easeOut = PathInterpolator(0.215f, 0.61f, 0.355f, 1.0f)
private val easeIn = PathInterpolator(0.55f, 0.055f, 0.675f, 0.19f)

private fun blend(a: Int, b: Int, t: Float): Int = Color.argb(
    (Color.alpha(a) + (Color.alpha(b) - Color.alpha(a)) * t).toInt(),
    (Color.red(a) + (Color.red(b) - Color.red(a)) * t).toInt(),
    (Color.green(a) + (Color.green(b) - Color.green(a)) * t).toInt(),
    (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t).toInt()
)

class PanelRowView(context: Context) : View(context) {
    private var item: PanelItem? = null
    private var value: CharSequence? = null
    private var checked = false
    private var favourite = false
    private var lit = 0f
    private var switched = 0f
    private var focusAnimator: ValueAnimator? = null
    private var switchAnimator: ValueAnimator? = null
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = context.dpf(1f)
    }
    private val card = RowCard(context)
    private val labelPaint = textPaint(context)
    private val glyphPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Look.icons(context)
        textSize = context.dpf(20f)
        textAlign = Paint.Align.CENTER
    }
    private val tickPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Look.icons(context)
        textSize = context.dpf(24f)
        textAlign = Paint.Align.CENTER
    }

    init {
        isFocusable = true
        isFocusableInTouchMode = true
        layoutParams = RecyclerView.LayoutParams(-1, -2).apply { setMargins(dp(8), dp(3), dp(8), dp(3)) }
    }

    fun bind(next: PanelItem, animate: Boolean) {
        item = next
        value = next.value?.invoke()
        checked = next.checked?.invoke() == true
        favourite = next.favourite?.invoke() == true
        val usable = next.enabled?.invoke() != false
        isEnabled = usable
        isFocusable = usable
        isFocusableInTouchMode = usable
        alpha = if (usable) 1f else DISABLED_ALPHA
        val on = next.toggle?.invoke()
        switchAnimator?.cancel()
        if (on != null && animate) {
            switchAnimator = ValueAnimator.ofFloat(switched, if (on) 1f else 0f).apply {
                duration = FOCUS_MS
                interpolator = easeOut
                addUpdateListener {
                    switched = it.animatedValue as Float
                    invalidate()
                }
                start()
            }
        } else {
            switched = if (on == true) 1f else 0f
        }
        layoutParams.height = dp(height(next))
        requestLayout()
        invalidate()
    }

    override fun onFocusChanged(gainFocus: Boolean, direction: Int, previouslyFocusedRect: android.graphics.Rect?) {
        super.onFocusChanged(gainFocus, direction, previouslyFocusedRect)
        focusAnimator?.cancel()
        focusAnimator = ValueAnimator.ofFloat(lit, if (gainFocus) 1f else 0f).apply {
            duration = FOCUS_MS
            interpolator = easeOut
            addUpdateListener {
                lit = it.animatedValue as Float
                val scale = 1f + (ROW_ZOOM - 1f) * lit
                scaleX = scale
                scaleY = scale
                invalidate()
            }
            start()
        }
    }

    override fun onDraw(canvas: Canvas) {
        val row = item ?: return
        val m = Look.menu
        val d = dpf(1f)
        val w = width.toFloat()
        val h = height.toFloat()
        var top = 0f
        if (row.divider) {
            fill.shader = null
            fill.color = m.separator
            canvas.drawRect(6 * d, 10 * d, w - 6 * d, 11 * d, fill)
            top = DIVIDER * d
        }
        val middle = (top + h) / 2f
        val radius = 16 * d
        card.draw(canvas, top, w, h, radius, lit)
        val textColor = blend(m.ink, m.focusInk, lit)
        var x = 14 * d
        row.glyph?.let { glyph ->
            val box = 34 * d
            val boxTop = middle - box / 2f
            fill.color = blend(m.box, m.focusBox, lit)
            canvas.drawRoundRect(x, boxTop, x + box, boxTop + box, 10 * d, 10 * d, fill)
            glyphPaint.color = textColor
            canvas.drawText(glyph, x + box / 2f, baseline(glyphPaint, middle), glyphPaint)
            x += box + 12 * d
        }
        var right = w - 14 * d
        val shown = value
        when {
            row.toggle != null -> {
                drawSwitch(canvas, right, middle, d, m)
                right -= 54 * d
            }
            shown == Icons.CHEVRON -> {
                glyphPaint.color = blend(m.chevron, m.focusChevron, lit)
                canvas.drawText(Icons.CHEVRON, right - 10 * d, baseline(glyphPaint, middle), glyphPaint)
                right -= 28 * d
            }
            !shown.isNullOrEmpty() -> {
                labelPaint.color = textColor
                val text = TextUtils.ellipsize(shown, labelPaint, VALUE_MAX * d, TextUtils.TruncateAt.END)
                val width = labelPaint.measureText(text, 0, text.length)
                canvas.drawText(text, 0, text.length, right - width, baseline(labelPaint, middle), labelPaint)
                right -= width + 12 * d
            }
        }
        if (row.checked != null) {
            if (checked) {
                tickPaint.color = textColor
                canvas.drawText(Icons.CHECK, right - 12 * d, baseline(tickPaint, middle), tickPaint)
            }
            right -= 36 * d
        }
        if (row.favourite != null) {
            if (favourite) {
                glyphPaint.color = textColor
                canvas.drawText(Icons.heartFill.glyph, right - 10 * d, baseline(glyphPaint, middle), glyphPaint)
            }
            right -= 30 * d
        }
        labelPaint.color = textColor
        val text = TextUtils.ellipsize(row.label, labelPaint, right - x, TextUtils.TruncateAt.END)
        canvas.drawText(text, 0, text.length, x, baseline(labelPaint, middle), labelPaint)
    }

    private fun baseline(paint: Paint, middle: Float): Float {
        val metrics = paint.fontMetrics
        return middle - (metrics.ascent + metrics.descent) / 2f
    }

    private fun drawSwitch(canvas: Canvas, right: Float, middle: Float, d: Float, m: MenuColors) {
        val ink = blend(m.ink, m.focusInk, lit)
        val surface = blend(m.knob, m.focusFill, lit)
        val width = 42 * d
        val height = 24 * d
        val left = right - width
        val top = middle - height / 2f
        fill.shader = null
        fill.color = blend(Look.withAlpha(ink, 0x29 / 255f), ink, switched)
        canvas.drawRoundRect(left, top, right, top + height, 12 * d, 12 * d, fill)
        val half = d / 2f
        edge.color = blend(Look.withAlpha(ink, 0x14 / 255f), 0x2E000000, switched)
        canvas.drawRoundRect(left + half, top + half, right - half, top + height - half, 12 * d, 12 * d, edge)
        fill.color = blend(Look.withAlpha(ink, 0xC7 / 255f), surface, switched)
        val knob = 9 * d
        canvas.drawCircle(left + 3 * d + knob + (width - 6 * d - 2 * knob) * switched, middle, knob, fill)
    }

    companion object {
        const val FOCUS_MS = 90L
        const val ROW_ZOOM = 1.018f
        const val DISABLED_ALPHA = .38f
        private const val DIVIDER = 21
        const val VALUE_MAX = 150

        fun textPaint(context: Context): TextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Look.medium(context)
            textSize = context.dpf(14f)
            letterSpacing = .25f / 14f
        }

        fun height(item: PanelItem): Int {
            val row = when {
                item.glyph != null -> 56
                item.toggle != null || item.checked != null || item.current != null -> 46
                else -> 39
            }
            return if (item.divider) row + DIVIDER else row
        }
    }
}

class RowCard(context: Context) {
    private val d = context.dpf(1f)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = d
    }
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth = d }
    private var shader: Shader? = null
    private var shaderTop = -1f
    private var shaderHeight = -1f
    private var shaderColors: MenuColors? = null

    fun draw(canvas: Canvas, top: Float, w: Float, h: Float, radius: Float, lit: Float) {
        val m = Look.menu
        val opacity = 1f - lit
        if (opacity > 0f) {
            if (shaderTop != top || shaderHeight != h || shaderColors !== m) {
                shader = LinearGradient(0f, top, 0f, h, m.rowTop, m.rowBottom, Shader.TileMode.CLAMP)
                shaderTop = top
                shaderHeight = h
                shaderColors = m
            }
            fill.shader = shader
            fill.alpha = (opacity * 255).roundToInt()
            canvas.drawRoundRect(0f, top, w, h, radius, radius, fill)
            fill.shader = null
            val half = d / 2f
            edge.color = Look.withAlpha(m.rowBorder, Color.alpha(m.rowBorder) / 255f * opacity)
            canvas.drawRoundRect(half, top + half, w - half, h - half, radius - half, radius - half, edge)
            line.color = Look.withAlpha(m.rowHighlight, Color.alpha(m.rowHighlight) / 255f * opacity)
            canvas.drawLine(radius, top + 1.5f * d, w - radius, top + 1.5f * d, line)
        }
        if (lit > 0f) {
            fill.color = Look.withAlpha(m.focusFill, lit)
            canvas.drawRoundRect(0f, top, w, h, radius, radius, fill)
        }
    }
}

class PanelField(context: Context, label: String, secret: Boolean) : LinearLayout(context) {
    val input = EditText(context)
    private val card = RowCard(context)
    private var lit = 0f
    private var focusAnimator: ValueAnimator? = null
    private val plate = object : FrameLayout(context) {
        init {
            setWillNotDraw(false)
        }

        override fun onDraw(canvas: Canvas) {
            card.draw(canvas, 0f, width.toFloat(), height.toFloat(), dpf(16f), lit)
            super.onDraw(canvas)
        }
    }

    init {
        orientation = VERTICAL
        setPadding(dp(8), dp(4), dp(8), dp(4))
        clipChildren = false
        clipToPadding = false
        val caption = TextView(context)
        caption.style(Look.medium(context), 12f, Look.menu.secondary)
        caption.text = label
        addView(caption, LayoutParams(-1, -2).apply { leftMargin = dp(14) })

        input.background = null
        input.isSingleLine = true
        input.inputType = InputType.TYPE_CLASS_TEXT or
            (if (secret) InputType.TYPE_TEXT_VARIATION_PASSWORD else InputType.TYPE_TEXT_VARIATION_URI) or
            InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        input.style(Look.medium(context), 14f, Look.menu.ink)
        input.letterSpacing = .25f / 14f
        input.imeOptions = EditorInfo.IME_ACTION_DONE or EditorInfo.IME_FLAG_NO_EXTRACT_UI
        input.showSoftInputOnFocus = false
        input.setPadding(dp(14), 0, dp(14), 0)
        input.gravity = Gravity.CENTER_VERTICAL
        input.setOnFocusChangeListener { _, focused -> light(focused) }
        val keyboard = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        input.setOnKeyListener { _, keyCode, event ->
            val direction = when (keyCode) {
                KeyEvent.KEYCODE_DPAD_UP -> View.FOCUS_UP
                KeyEvent.KEYCODE_DPAD_DOWN -> View.FOCUS_DOWN
                KeyEvent.KEYCODE_DPAD_LEFT -> View.FOCUS_LEFT
                KeyEvent.KEYCODE_DPAD_RIGHT -> View.FOCUS_RIGHT
                else -> null
            }
            if (direction != null) {
                if (event.action == KeyEvent.ACTION_DOWN) input.focusSearch(direction)?.requestFocus(direction)
                return@setOnKeyListener true
            }
            val confirm = keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER
            if (confirm && event.action == KeyEvent.ACTION_UP) {
                if (keyCode == KeyEvent.KEYCODE_ENTER) keyboard.hideSoftInputFromWindow(input.windowToken, 0) else keyboard.showSoftInput(input, 0)
                true
            } else {
                confirm
            }
        }
        input.setOnEditorActionListener { _, _, _ ->
            keyboard.hideSoftInputFromWindow(input.windowToken, 0)
            true
        }
        plate.addView(input, FrameLayout.LayoutParams(-1, -1))
        addView(plate, LayoutParams(-1, dp(46)).apply { topMargin = dp(5) })
    }

    private fun light(focused: Boolean) {
        focusAnimator?.cancel()
        focusAnimator = ValueAnimator.ofFloat(lit, if (focused) 1f else 0f).apply {
            duration = PanelRowView.FOCUS_MS
            interpolator = easeOut
            addUpdateListener {
                lit = it.animatedValue as Float
                val scale = 1f + (PanelRowView.ROW_ZOOM - 1f) * lit
                plate.scaleX = scale
                plate.scaleY = scale
                input.setTextColor(blend(Look.menu.ink, Look.menu.focusInk, lit))
                plate.invalidate()
            }
            start()
        }
    }

    var text: String
        get() = input.text.toString()
        set(value) = input.setText(value)
}

class PanelForm(private val context: Context) {
    private val fields = ArrayList<PanelField>()
    private val pills = PillStrip(context)
    private val states = ArrayList<Pair<Pill, () -> Boolean>>()
    private val status = TextView(context)

    init {
        pills.setPadding(context.dp(8), context.dp(14), context.dp(8), context.dp(4))
        status.style(Look.medium(context), 14f, Look.menu.ink)
        status.setLineSpacing(0f, 1.35f)
        status.setPadding(context.dp(22), context.dp(12), context.dp(22), context.dp(8))
        status.visibility = View.GONE
    }

    fun field(label: String, secret: Boolean, value: String): PanelField {
        val field = PanelField(context, label, secret)
        field.text = value
        fields.add(field)
        return field
    }

    fun pill(label: String, enabled: (() -> Boolean)? = null, action: (PanelView) -> Unit) {
        val pill = Pill(context, label, PillSize.LARGE)
        pill.setOnClickListener { view -> generateSequence(view.parent) { it.parent }.firstNotNullOfOrNull { it as? PanelView }?.let(action) }
        pills.addView(pill, LinearLayout.LayoutParams(-2, context.dp(PillSize.LARGE.height)).apply { if (pills.childCount > 0) leftMargin = context.dp(12) })
        enabled?.let { states.add(pill to it) }
        refresh()
    }

    fun refresh() {
        for ((pill, enabled) in states) {
            val usable = enabled()
            pill.isEnabled = usable
            pill.isFocusable = usable
            pill.isFocusableInTouchMode = usable
            pill.alpha = if (usable) 1f else PanelRowView.DISABLED_ALPHA
        }
    }

    fun say(text: CharSequence?) {
        status.text = text
        status.visibility = if (text.isNullOrEmpty()) View.GONE else View.VISIBLE
    }

    fun page(title: CharSequence, about: CharSequence?): PanelPage {
        val header = about?.let {
            TextView(context).apply {
                style(Look.medium(context), 14f, Look.menu.secondary)
                setLineSpacing(0f, 1.35f)
                setPadding(context.dp(14), 0, context.dp(14), context.dp(8))
                text = it
            }
        }
        val items = fields.map { PanelItem("", view = it) {} } + PanelItem("", view = pills) {} + PanelItem("", view = status) {}
        return PanelPage(title, null, null, false, header) { items }
    }
}

class PanelView(context: Context, private val anchor: Rect?, private val centred: Boolean, private val onClosed: () -> Unit) : FrameLayout(context) {
    private val sheet = anchor == null && !centred
    private val pad = if (centred) 24 else 8
    private val box = FrameLayout(context)
    private val column = LinearLayout(context)
    private val title = TextView(context)
    private val list = RecyclerView(context)
    private val search = SearchField(context, R.string.search_hint)
    private val headerBox = FrameLayout(context)
    private var query = ""
    private var clearing = false
    private val scroll = ScrollView(context)
    private val textBox = FrameLayout(context)
    private val text = TextView(context)
    private val stack = ArrayList<PanelPage>()
    private val positions = ArrayList<Int>()
    private val adapter = Adapter()
    private val rowPaint = PanelRowView.textPaint(context)
    private var turning: ValueAnimator? = null
    private var pending: (() -> Unit)? = null
    private var closing = false

    init {
        clipChildren = false
        clipToPadding = false
        alpha = 0f
        box.clipChildren = false
        box.clipToPadding = false
        if (sheet || centred) {
            val barrier = View(context)
            barrier.setBackgroundColor(0x8A000000.toInt())
            addView(barrier, LayoutParams(-1, -1))
        }
        if (sheet) {
            box.background = MenuSurface(dpf(1f), dpf(32f), sheet = true)
            box.setPadding(dp(16), dp(16), dp(16), dp(16))
            addView(box, LayoutParams(dp(380), -1, Gravity.END))
        } else {
            box.background = MenuSurface(dpf(1f), dpf(20f), sheet = false)
            box.setPadding(dp(pad), dp(pad), dp(pad), dp(pad))
            addView(box, LayoutParams(dp(300), -2, if (centred) Gravity.CENTER else Gravity.TOP or Gravity.START))
        }

        column.orientation = LinearLayout.VERTICAL
        box.addView(column, LayoutParams(-1, if (sheet) -1 else -2))

        title.style(Look.semi(context), 20f, Look.menu.ink)
        title.letterSpacing = .1f / 20f
        title.maxLines = 2
        title.ellipsize = TextUtils.TruncateAt.END
        column.addView(title, LinearLayout.LayoutParams(-1, -2).apply { setMargins(dp(14), dp(13), dp(8), dp(12)) })

        val hairline = View(context)
        hairline.setBackgroundColor(Look.menu.separator)
        column.addView(hairline, LinearLayout.LayoutParams(-1, dp(1)).apply { setMargins(dp(8), 0, dp(8), dp(8)) })

        search.visibility = View.GONE
        search.onSubmit { list.getChildAt(0)?.requestFocus() }
        search.input.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(text: CharSequence?, start: Int, count: Int, after: Int) {
            }

            override fun onTextChanged(text: CharSequence?, start: Int, before: Int, count: Int) {
            }

            override fun afterTextChanged(text: Editable?) {
                if (!clearing) narrow(text.toString().trim())
            }
        })
        column.addView(search, LinearLayout.LayoutParams(-1, dp(36)).apply { setMargins(dp(4), 0, dp(4), dp(8)) })

        list.layoutManager = LinearLayoutManager(context)
        list.adapter = adapter
        list.itemAnimator = null
        list.overScrollMode = View.OVER_SCROLL_NEVER
        column.addView(headerBox, LinearLayout.LayoutParams(-1, -2))
        column.addView(list, LinearLayout.LayoutParams(-1, -2))

        text.style(Look.medium(context), 14f, Look.menu.secondary)
        text.setLineSpacing(0f, 1.35f)
        text.setPadding(dp(14), dp(6), dp(14), dp(6))
        scroll.isFocusable = true
        scroll.isVerticalScrollBarEnabled = false
        textBox.addView(scroll, LayoutParams(-1, -1))
        column.addView(textBox, LinearLayout.LayoutParams(-1, -2))
    }

    fun open(page: PanelPage) {
        settle()
        closing = false
        stack.clear()
        positions.clear()
        stack.add(page)
        show(page, firstChecked(page))
        animate().cancel()
        animate().alpha(1f).setDuration(150).setInterpolator(easeOut)
    }

    fun push(page: PanelPage) {
        if (stack.isEmpty()) {
            open(page)
            return
        }
        settle()
        positions.add(focusedPosition())
        stack.add(page)
        turn(true) { show(page, firstChecked(page)) }
    }

    fun back() {
        settle()
        if (stack.size <= 1) {
            close()
            return
        }
        stack.removeAt(stack.size - 1)
        val page = stack.last()
        val position = positions.removeAt(positions.size - 1)
        turn(false) { show(page, position) }
    }

    fun close() {
        if (closing) return
        closing = true
        settle()
        stack.clear()
        positions.clear()
        animate().cancel()
        animate().alpha(0f).setDuration(150).setInterpolator(easeOut).withEndAction(onClosed)
    }

    private fun narrow(text: String) {
        val page = stack.lastOrNull() ?: return
        query = text
        adapter.items = page.shown(query)
        adapter.notifyDataSetChanged()
        list.scrollToPosition(0)
    }

    fun shows(page: PanelPage): Boolean = stack.lastOrNull() === page

    fun focusRow(position: Int) {
        list.scrollToPosition(position)
        list.post { list.findViewHolderForAdapterPosition(position)?.itemView?.requestFocus() }
    }

    fun refresh() {
        val page = stack.lastOrNull() ?: return
        val items = page.shown(query)
        if (items.size != adapter.items.size) {
            show(page, focusedPosition().coerceAtMost((items.size - 1).coerceAtLeast(0)))
            return
        }
        adapter.items = items
        for (index in 0 until list.childCount) {
            val row = list.getChildAt(index) as? PanelRowView ?: continue
            val position = list.getChildAdapterPosition(row)
            if (position in items.indices) {
                val item = items[position]
                row.bind(item, true)
                row.setOnClickListener { item.onClick(this) }
            }
        }
    }

    private fun turn(forward: Boolean, change: () -> Unit) {
        pending = change
        val shift = column.width.toFloat()
        val animator = ValueAnimator.ofFloat(0f, 1f)
        animator.duration = if (forward) 140 else 110
        animator.interpolator = LinearInterpolator()
        animator.addUpdateListener {
            val progress = it.animatedValue as Float
            val t = if (forward) progress else 1f - progress
            if (if (forward) t >= .45f else t <= .45f) flush()
            if (forward == (pending == null)) {
                column.alpha = easeOut.getInterpolation(span(t, .45f, 1f))
                column.translationX = .04f * shift * (1f - easeOut.getInterpolation(span(t, .25f, 1f)))
            } else {
                column.alpha = 1f - easeIn.getInterpolation(span(t, 0f, .4f))
                column.translationX = -.02f * shift * easeIn.getInterpolation(span(t, 0f, .5f))
            }
        }
        animator.addListener(object : AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: Animator) {
                if (turning === animation) settle()
            }
        })
        turning = animator
        animator.start()
    }

    private fun span(t: Float, from: Float, to: Float): Float = ((t - from) / (to - from)).coerceIn(0f, 1f)

    private fun flush() {
        val change = pending ?: return
        pending = null
        change()
    }

    private fun settle() {
        val animator = turning
        turning = null
        animator?.cancel()
        flush()
        column.alpha = 1f
        column.translationX = 0f
    }

    private fun firstChecked(page: PanelPage): Int =
        page.items.indexOfFirst { (it.checked ?: it.current)?.invoke() == true }.coerceAtLeast(0)

    private fun focusedPosition(): Int {
        val focused = list.focusedChild ?: return 0
        return list.getChildAdapterPosition(focused).coerceAtLeast(0)
    }

    private fun fitWidth(page: PanelPage, items: List<PanelItem>): Int {
        if (page.view != null) return -2
        if (page.text != null) return dp(300)
        var widest = title.paint.measureText(page.title?.toString().orEmpty()) + dp(22)
        for (item in items) {
            var width = rowPaint.measureText(item.label.toString()) + dp(28 + 16)
            if (item.glyph != null) width += dp(46)
            if (item.checked != null) width += dp(36)
            val value = item.value?.invoke()
            when {
                item.toggle != null -> width += dp(54)
                value == Icons.CHEVRON -> width += dp(28)
                !value.isNullOrEmpty() ->
                    width += dp(12) + min(rowPaint.measureText(value.toString()), dpf(PanelRowView.VALUE_MAX.toFloat()))
            }
            if (width > widest) widest = width
        }
        return (ceil(widest).toInt() + dp(2 * pad)).coerceIn(dp(280), dp(300))
    }

    private fun show(page: PanelPage, position: Int) {
        title.text = page.title ?: ""
        query = ""
        clearing = true
        search.input.setText("")
        clearing = false
        search.visibility = if (page.searchable) View.VISIBLE else View.GONE
        headerBox.removeAllViews()
        page.header?.let { header ->
            (header.parent as? ViewGroup)?.removeView(header)
            headerBox.addView(header)
        }
        headerBox.visibility = if (page.header != null) View.VISIBLE else View.GONE
        val items = page.items
        val width = when {
            sheet -> 0
            centred -> dp(CENTRED_WIDTH)
            else -> fitWidth(page, items)
        }
        val inner = if (width > 0) width - dp(2 * pad) else 0
        val wanted = items.sumOf { space(it, inner) }
        val body = page.view ?: if (page.text != null) text else null
        var maxBody = 0
        if (!sheet) {
            box.layoutParams = box.layoutParams.apply { this.width = width }
            title.measure(
                if (width > 0) MeasureSpec.makeMeasureSpec(width - dp(2 * pad + 22), MeasureSpec.EXACTLY)
                else MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED),
                MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
            )
            maxBody = resources.displayMetrics.heightPixels - dp(85) - title.measuredHeight
            if (centred) maxBody = min(maxBody, items.take(CENTRED_ROWS).sumOf { space(it, inner) })
        }
        adapter.items = items
        adapter.notifyDataSetChanged()
        list.visibility = if (items.isEmpty()) View.GONE else View.VISIBLE
        list.layoutParams = when {
            body != null -> LinearLayout.LayoutParams(-1, wanted)
            sheet -> LinearLayout.LayoutParams(-1, 0, 1f)
            else -> LinearLayout.LayoutParams(-1, if (page.searchable) maxBody else min(wanted, maxBody))
        }
        if (body == null) {
            textBox.visibility = View.GONE
        } else {
            textBox.visibility = View.VISIBLE
            text.text = page.text
            if (scroll.getChildAt(0) !== body) {
                scroll.removeAllViews()
                scroll.addView(body)
            }
            textBox.layoutParams = when {
                sheet -> LinearLayout.LayoutParams(-1, 0, 1f)
                page.view != null -> LinearLayout.LayoutParams(-2, -2)
                else -> LinearLayout.LayoutParams(-1, maxBody - wanted)
            }
            scroll.scrollTo(0, 0)
        }
        anchor?.let { place(it) }
        if (items.isEmpty()) {
            scroll.requestFocus()
        } else {
            list.scrollToPosition(position)
            list.post {
                (list.findViewHolderForAdapterPosition(position)?.itemView ?: list.getChildAt(0))?.requestFocus()
            }
        }
    }

    private fun space(item: PanelItem, width: Int): Int {
        val view = item.view ?: return dp(PanelRowView.height(item) + 6)
        view.measure(
            if (width > 0) MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY) else MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED),
            MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
        )
        return view.measuredHeight
    }

    private fun place(anchor: Rect) {
        val params = box.layoutParams as LayoutParams
        box.measure(
            MeasureSpec.makeMeasureSpec(params.width, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
        )
        val screen = resources.displayMetrics
        val side = dp(40)
        val edge = dp(20)
        val gap = dp(10)
        val below = anchor.bottom + gap
        params.leftMargin = anchor.left.coerceIn(side, max(side, screen.widthPixels - params.width - side))
        params.topMargin = if (below + box.measuredHeight <= screen.heightPixels - edge) {
            below
        } else {
            max(edge, anchor.top - gap - box.measuredHeight)
        }
        box.layoutParams = params
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (closing) return true
        if (event.action == KeyEvent.ACTION_DOWN) {
            when (event.keyCode) {
                KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_ESCAPE -> {
                    back()
                    return true
                }
                KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> if (findFocus() is PanelRowView) return true
                KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN -> if (textBox.visibility == View.VISIBLE && adapter.items.isEmpty()) {
                    val step = dp(80)
                    scroll.smoothScrollBy(0, if (event.keyCode == KeyEvent.KEYCODE_DPAD_UP) -step else step)
                    return true
                }
            }
        } else if (event.action == KeyEvent.ACTION_UP) {
            when (event.keyCode) {
                KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_ESCAPE -> return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    override fun focusSearch(focused: View?, direction: Int): View? {
        val next = super.focusSearch(focused, direction) ?: return focused
        var parent = next.parent
        while (parent != null) {
            if (parent === this) return next
            parent = parent.parent
        }
        return focused
    }

    private inner class Adapter : RecyclerView.Adapter<Holder>() {
        var items: List<PanelItem> = emptyList()

        override fun getItemViewType(position: Int): Int = if (items[position].view != null) VIEW else ROW

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder = Holder(
            if (viewType == VIEW) FrameLayout(parent.context).apply { layoutParams = RecyclerView.LayoutParams(-1, -2) }
            else PanelRowView(parent.context)
        )

        override fun getItemCount(): Int = items.size

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val item = items[position]
            val view = item.view
            if (view != null) {
                val box = holder.itemView as FrameLayout
                if (view.parent !== box) {
                    (view.parent as? ViewGroup)?.removeView(view)
                    box.removeAllViews()
                    box.addView(view)
                }
                return
            }
            val row = holder.itemView as PanelRowView
            row.bind(item, false)
            row.setOnClickListener { item.onClick(this@PanelView) }
            row.onPressOrHold(
                { items.getOrNull(holder.bindingAdapterPosition)?.let { it.onClick(this@PanelView) } },
                { items.getOrNull(holder.bindingAdapterPosition)?.let { (it.onHold ?: it.onClick)(this@PanelView) } }
            )
        }
    }

    private class Holder(view: View) : RecyclerView.ViewHolder(view)

    private companion object {
        const val CENTRED_WIDTH = 340
        const val CENTRED_ROWS = 7
        const val ROW = 0
        const val VIEW = 1
    }
}
