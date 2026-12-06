package io.github.machtvapps.machtunes.ui

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide

class LineRow(context: Context) : LinearLayout(context) {
    private val title = TextView(context)
    private val meta = TextView(context)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val card = RowCard(context)
    private val glyph = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Look.icons(context)
        textSize = context.dpf(18f)
        textAlign = Paint.Align.CENTER
    }
    private val fade = FocusFade(this, ROW_MS) { t ->
        val scale = 1f + (ROW_ZOOM - 1f) * t
        scaleX = scale
        scaleY = scale
        restyle()
    }
    private var fraction = 0f
    private var dimmed = false
    private var current = false

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER_VERTICAL
        isFocusable = true
        isFocusableInTouchMode = true
        setWillNotDraw(false)
        setPadding(dp(16), 0, dp(16), 0)
        layoutParams = RecyclerView.LayoutParams(-1, dp(54)).apply { setMargins(0, dp(3), 0, dp(3)) }
        title.style(Look.semi(context), 14f, Look.ink)
        title.maxLines = 1
        title.ellipsize = TextUtils.TruncateAt.END
        addView(title, LayoutParams(-1, -2))
        meta.style(Look.medium(context), 11.5f, Look.secondary)
        meta.maxLines = 1
        meta.ellipsize = TextUtils.TruncateAt.END
        addView(meta, LayoutParams(-1, -2).apply { topMargin = dp(3) })
    }

    fun bind(name: CharSequence, detail: CharSequence, progress: Float, faded: Boolean, playing: Boolean = false) {
        title.text = name
        meta.text = detail
        meta.visibility = if (detail.isEmpty()) GONE else VISIBLE
        fraction = progress
        dimmed = faded
        current = playing
        setPadding(dp(16), 0, dp(if (playing) 44 else 16), 0)
        restyle()
    }

    fun act(click: () -> Unit, menu: (() -> Unit)? = null) {
        setOnClickListener { click() }
        if (menu == null) setOnKeyListener(null) else onPressOrHold(click, menu)
    }

    override fun onFocusChanged(gainFocus: Boolean, direction: Int, previouslyFocusedRect: Rect?) {
        super.onFocusChanged(gainFocus, direction, previouslyFocusedRect)
        fade.set(gainFocus)
        restyle()
    }

    private fun restyle() {
        val t = fade.t
        val m = Look.menu
        title.setTextColor(mix(m.ink, m.focusInk, t))
        meta.setTextColor(mix(m.secondary, Look.withAlpha(m.focusInk, .70f), t))
        alpha = if (dimmed && !isFocused) .45f else 1f
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val d = dpf(1f)
        val t = fade.t
        val m = Look.menu
        val radius = RADIUS * d
        card.draw(canvas, 0f, width.toFloat(), height.toFloat(), radius, t)
        if (current) {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = d
            paint.color = Look.withAlpha(m.ink, .45f * (1f - t))
            canvas.drawRoundRect(d / 2, d / 2, width - d / 2, height - d / 2, radius - d / 2, radius - d / 2, paint)
            paint.style = Paint.Style.FILL
            glyph.color = mix(m.ink, m.focusInk, t)
            val metrics = glyph.fontMetrics
            canvas.drawText(Icons.waveform.glyph, width - 26 * d, height / 2f - (metrics.ascent + metrics.descent) / 2f, glyph)
        }
        if (fraction > 0f) {
            val left = 16 * d
            val right = width - 16 * d
            val y = height - 5 * d
            paint.color = if (isFocused) Look.withAlpha(m.focusInk, .25f) else Look.withAlpha(m.ink, .20f)
            canvas.drawRect(left, y, right, y + 2 * d, paint)
            paint.color = if (isFocused) m.focusInk else m.ink
            canvas.drawRect(left, y, left + (right - left) * fraction, y + 2 * d, paint)
        }
        super.onDraw(canvas)
    }

    private companion object {
        const val ROW_MS = 90L
        const val ROW_ZOOM = 1.018f
        const val RADIUS = 16f
    }
}

class DetailView(activity: MachActivity, private val cover: Int = COVER) : FrameLayout(activity) {
    val list: RecyclerView = object : RecyclerView(context) {
        override fun focusSearch(focused: View?, direction: Int): View? {
            val next = super.focusSearch(focused, direction)
            return if (direction == FOCUS_DOWN && next == null) focused else next
        }
    }
    val buttons = LinearLayout(context)
    val extras = LinearLayout(context)
    private val image = ImageView(context)
    private val initial = TextView(context)
    private val art = ArtTarget(image, initial)
    private val title = TextView(context)
    private val subtitle = TextView(context)
    private val meta = TextView(context)
    private val description = TextView(context)
    private val message = TextView(context)
    private val spinner = ProgressBar(context)
    private var shownArt: String? = ""

    private val texts = LinearLayout(context)
    private val listFrame = FrameLayout(context)
    private val textScroll = ScrollView(context)
    private val longText = TextView(context)
    val quietParts: List<View> get() = listOf(bar, extras, buttons, listFrame)
    private val backdrop = Backdrop(context)
    val bar = ShellBar(activity, null)
    private val listLeft = 48 + cover + LIST_GAP

    fun addRound(icon: Icon, action: () -> Unit): CornerButton {
        val button = CornerButton(context, icon, radiusDp = 20f, iconDp = 20f)
        button.setOnClickListener { action() }
        buttons.addView(button, LinearLayout.LayoutParams(dp(40), dp(40)).apply { rightMargin = dp(12) })
        return button
    }

    fun setPlay(button: PlayButton) {
        buttons.addView(button, LinearLayout.LayoutParams(dp(PlayButton.SIZE), dp(PlayButton.SIZE)).apply { leftMargin = dp(4) })
    }

    var steady = false
        set(value) {
            field = value
            texts.minimumHeight = if (value) dp(TEXTS_HEIGHT) else 0
        }

    init {
        clipChildren = false
        addView(backdrop, LayoutParams(-1, -1))
        list.layoutManager = AlignLayoutManager(context, RecyclerView.VERTICAL, dp(LIST_TOP))
        list.itemAnimator = null
        list.clipToPadding = false
        list.overScrollMode = View.OVER_SCROLL_NEVER
        list.setPadding(dp(ZOOM_ROOM), dp(LIST_TOP), dp(ZOOM_ROOM), dp(40))
        listFrame.addView(list, LayoutParams(-1, -1))
        longText.style(Look.medium(context), 16f, Look.ink)
        longText.setLineSpacing(0f, 1.3f)
        Look.shadow(longText)
        textScroll.isFocusable = true
        textScroll.isVerticalScrollBarEnabled = false
        textScroll.overScrollMode = View.OVER_SCROLL_NEVER
        textScroll.setPadding(dp(ZOOM_ROOM), dp(LIST_TOP), dp(ZOOM_ROOM), dp(40))
        textScroll.clipToPadding = false
        textScroll.visibility = View.GONE
        textScroll.addView(longText, LayoutParams(-1, -2))
        listFrame.addView(textScroll, LayoutParams(-1, -1))
        addView(listFrame, LayoutParams(dp(ROW_WIDTH + 2 * ZOOM_ROOM), -1, Gravity.TOP or Gravity.END).apply {
            rightMargin = dp(48 - ZOOM_ROOM)
            topMargin = dp(ShellBar.HEIGHT + LIST_GAP_TOP)
        })

        val plate = FrameLayout(context)
        val corner = dpf(16f)
        plate.clipToOutline = true
        plate.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                outline.setRoundRect(0, 0, view.width, view.height, corner)
            }
        }
        plate.background = GradientDrawable().apply {
            cornerRadius = corner
            setColor(Look.ink(.12f))
            setStroke(dp(1), Look.ink(.16f))
        }
        addView(plate, LayoutParams(dp(cover), dp(cover), Gravity.TOP or Gravity.START).apply {
            leftMargin = dp(48)
            topMargin = dp(ShellBar.HEIGHT + 24)
        })
        initial.style(Look.extra(context), letters, Look.withAlpha(Color.WHITE, .92f))
        initial.gravity = Gravity.CENTER
        plate.addView(initial, LayoutParams(-1, -1))
        image.scaleType = ImageView.ScaleType.CENTER_CROP
        plate.addView(image, LayoutParams(-1, -1))

        val column = LinearLayout(context)
        column.orientation = LinearLayout.VERTICAL
        column.clipChildren = false
        column.clipToPadding = false
        addView(column, LayoutParams(dp(COLUMN), -2, Gravity.TOP or Gravity.START).apply {
            leftMargin = dp(48)
            topMargin = dp(ShellBar.HEIGHT + 24 + cover + 14)
        })
        title.style(Look.extra(context), 18f, Look.ink)
        title.maxLines = 2
        title.ellipsize = TextUtils.TruncateAt.END
        title.setLineSpacing(0f, 1.1f)
        Look.shadow(title)
        texts.orientation = LinearLayout.VERTICAL
        column.addView(texts, LinearLayout.LayoutParams(-1, -2))
        texts.addView(title, LinearLayout.LayoutParams(-1, -2))
        subtitle.style(Look.medium(context), 13f, Look.secondary)
        subtitle.maxLines = 1
        subtitle.ellipsize = TextUtils.TruncateAt.END
        Look.shadow(subtitle)
        texts.addView(subtitle, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(4) })
        meta.style(Look.medium(context), 12f, Look.secondary)
        meta.maxLines = 2
        meta.ellipsize = TextUtils.TruncateAt.END
        Look.shadow(meta)
        texts.addView(meta, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(3) })
        description.style(Look.medium(context), 14f, Look.secondary)
        description.maxLines = 3
        description.ellipsize = TextUtils.TruncateAt.END
        description.setLineSpacing(0f, 1.15f)
        description.visibility = View.GONE
        Look.shadow(description)
        column.addView(description, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
        extras.orientation = LinearLayout.VERTICAL
        extras.clipChildren = false
        extras.clipToPadding = false
        column.addView(extras, LinearLayout.LayoutParams(-1, -2))
        buttons.orientation = LinearLayout.HORIZONTAL
        buttons.gravity = Gravity.CENTER_VERTICAL
        buttons.clipChildren = false
        buttons.clipToPadding = false
        column.addView(buttons, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(14) })

        message.style(Look.medium(context), 14f, Look.secondary)
        message.gravity = Gravity.CENTER
        Look.shadow(message)
        message.visibility = View.GONE
        addView(message, LayoutParams(-2, -2, Gravity.CENTER).apply { leftMargin = dp(listLeft) })

        spinner.indeterminateTintList = ColorStateList.valueOf(Look.secondary)
        spinner.visibility = View.GONE
        addView(spinner, LayoutParams(dp(36), dp(36), Gravity.CENTER).apply { leftMargin = dp(listLeft) })

        addView(bar, LayoutParams(-1, dp(ShellBar.HEIGHT), Gravity.TOP))
    }

    fun head(name: CharSequence, line: CharSequence?, detail: CharSequence?, art: String?) {
        title.text = name
        subtitle.text = line
        subtitle.visibility = if (line.isNullOrEmpty() || line.toString() == name.toString()) View.GONE else View.VISIBLE
        meta.text = detail
        meta.visibility = if (detail.isNullOrEmpty()) View.GONE else View.VISIBLE
        initial.initials(name.toString(), letters)
        if (art != shownArt) {
            shownArt = art
            Glide.with(context.applicationContext).load(art).into(this.art)
            backdrop.show(art, true, BACKDROP_FAR)
        }
    }

    fun about(text: String?) {
        description.text = text
        description.visibility = if (text.isNullOrEmpty()) View.GONE else View.VISIBLE
    }

    fun showText(text: CharSequence?) {
        if (text == null) {
            if (textScroll.visibility == View.GONE) return
            val focused = textScroll.isFocused
            textScroll.visibility = View.GONE
            list.visibility = View.VISIBLE
            if (focused) list.getChildAt(0)?.requestFocus()
            return
        }
        if (longText.text.toString() != text.toString()) {
            longText.text = text
            textScroll.scrollTo(0, 0)
        }
        list.visibility = View.GONE
        textScroll.visibility = View.VISIBLE
    }

    fun say(text: CharSequence?) {
        message.text = text
        message.visibility = if (text == null) View.GONE else View.VISIBLE
    }

    var busy: Boolean
        get() = spinner.visibility == View.VISIBLE
        set(value) {
            spinner.visibility = if (value) View.VISIBLE else View.GONE
        }

    private val letters: Float get() = 84f * cover / COVER

    companion object {
        const val COVER = 200
        const val LARGE_COVER = 224
        private const val LIST_GAP = 52
        private const val LIST_TOP = 6
        private const val LIST_GAP_TOP = 15
        private const val ZOOM_ROOM = 16
        private const val ROW_WIDTH = 480
        private const val COLUMN = 336
        private const val TEXTS_HEIGHT = 92
        private const val BACKDROP_FAR = .85f
    }
}
