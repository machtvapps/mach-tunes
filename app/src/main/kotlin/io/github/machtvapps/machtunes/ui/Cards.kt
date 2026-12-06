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
import io.github.machtvapps.machtunes.library.Entry
import io.github.machtvapps.machtunes.library.Shape

interface Markable {
    var marked: Boolean
}

class ArtPlate(context: Context) : FrameLayout(context) {
    private val image = ImageView(context)
    private val initial = TextView(context)
    private val progressTrack = View(context)
    private val progressFill = View(context)
    private val art = ArtTarget(image, initial)

    private val plate = GradientDrawable().apply {
        cornerRadius = dpf(8f)
        setColor(Look.ink(.12f))
        setStroke(dp(1), Look.ink(.16f))
    }

    var round = false
        set(value) {
            if (field == value) return
            field = value
            plate.cornerRadius = if (value) dpf(SIZE / 2f) else dpf(8f)
            invalidateOutline()
        }

    init {
        clipToOutline = true
        outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                outline.setRoundRect(0, 0, view.width, view.height, if (round) view.width / 2f else dpf(8f))
            }
        }
        background = plate
        initial.style(Look.extra(context), 42f, Look.withAlpha(Color.WHITE, .92f))
        initial.gravity = Gravity.CENTER
        addView(initial, LayoutParams(-1, -1))
        image.scaleType = ImageView.ScaleType.CENTER_CROP
        addView(image, LayoutParams(-1, -1))
        progressTrack.setBackgroundColor(Color.argb(140, 0, 0, 0))
        addView(progressTrack, LayoutParams(-1, dp(3), Gravity.BOTTOM))
        progressFill.setBackgroundColor(Color.WHITE)
        addView(progressFill, LayoutParams(0, dp(3), Gravity.BOTTOM or Gravity.START))
    }

    fun bind(entry: Entry) {
        round = entry.shape == Shape.ROUND
        initial.initials(entry.title, 42f)
        val shown = if (entry.progress > 0f) VISIBLE else GONE
        progressTrack.visibility = shown
        progressFill.visibility = shown
        progressFill.layoutParams = (progressFill.layoutParams as LayoutParams).apply { width = (dp(SIZE) * entry.progress).toInt() }
        alpha = if (entry.dimmed) .45f else 1f
        val decade = entry.decade
        if (decade == null) {
            Glide.with(context.applicationContext).load(entry.artUrl).into(art)
        } else {
            Glide.with(context.applicationContext).clear(art)
            initial.visibility = INVISIBLE
            image.setImageDrawable(DecadeArt(context, decade))
        }
    }

    fun unbind() {
        Glide.with(context.applicationContext).clear(art)
    }

    companion object {
        const val SIZE = 96
    }
}

class ArtCard(context: Context) : LinearLayout(context), Markable {
    private val plate = ArtPlate(context)
    private val name = TextView(context)
    private val line = TextView(context)
    private val zoom = FocusZoom(this, plate, CARD_ZOOM, CARD_PRESSED) { if (plate.round) plate.width / 2f else dpf(8f) }
    private var centred = false

    override var marked = false
        set(value) {
            field = value
            zoom.focus(isFocused || value)
        }

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        isFocusable = true
        isFocusableInTouchMode = true
        clipChildren = false
        clipToPadding = false
        setWillNotDraw(false)
        layoutParams = RecyclerView.LayoutParams(dp(ArtPlate.SIZE), ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            rightMargin = dp(CARD_GAP)
        }
        addView(plate, LayoutParams(dp(ArtPlate.SIZE), dp(ArtPlate.SIZE)).apply {
            topMargin = dp(4)
            bottomMargin = dp(4)
        })
        name.style(Look.semi(context), 12f, Look.ink)
        name.maxLines = 1
        name.ellipsize = TextUtils.TruncateAt.END
        Look.shadow(name)
        addView(name, LayoutParams(-1, -2).apply { topMargin = dp(5) })
        line.style(Look.medium(context), 10.5f, Look.secondary)
        line.maxLines = 1
        line.ellipsize = TextUtils.TruncateAt.END
        Look.shadow(line)
        addView(line, LayoutParams(-1, -2).apply { topMargin = dp(1) })
    }

    var entry: Entry? = null
        private set

    fun bind(entry: Entry) {
        this.entry = entry
        marked = false
        centred = entry.shape == Shape.ROUND || entry.subtitle.isNullOrEmpty()
        val side = if (centred) Gravity.CENTER_HORIZONTAL else Gravity.START
        val inset = if (centred) 0 else dp(4)
        name.gravity = side
        line.gravity = side
        name.setPadding(inset, 0, 0, 0)
        line.setPadding(inset, 0, 0, 0)
        name.text = entry.title
        line.text = entry.subtitle
        line.visibility = if (entry.subtitle.isNullOrEmpty()) GONE else VISIBLE
        val shade = if (entry.dimmed) .45f else 1f
        name.alpha = shade
        line.alpha = shade
        plate.bind(entry)
        invalidate()
    }

    fun unbind() = plate.unbind()

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        invalidate()
    }

    override fun onFocusChanged(gainFocus: Boolean, direction: Int, previouslyFocusedRect: Rect?) {
        super.onFocusChanged(gainFocus, direction, previouslyFocusedRect)
        zoom.focus(gainFocus || marked)
    }

    override fun setPressed(pressed: Boolean) {
        super.setPressed(pressed)
        zoom.press(pressed)
    }

    override fun onDraw(canvas: Canvas) {
        zoom.drawShadow(canvas)
        super.onDraw(canvas)
    }
}

class LabelCard(context: Context) : LinearLayout(context) {
    private val name = TextView(context)
    private val line = TextView(context)
    private val rest = Glow(context.dpf(12f), emptyList(), fill = Look.ink(.07f), stroke = Look.ink(.16f), strokeWidth = context.dpf(1f))
    private val fill = FocusFill(this, context.dpf(12f))
    private val fade = FocusFade(this, FocusZoom.FOCUS_MS) { tint() }

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER_VERTICAL
        isFocusable = true
        isFocusableInTouchMode = true
        setWillNotDraw(false)
        setPadding(dp(14), 0, dp(12), 0)
        layoutParams = RecyclerView.LayoutParams(dp(WIDTH), dp(60)).apply { rightMargin = dp(CARD_GAP) }
        name.style(Look.semi(context), 15f, Look.ink)
        name.maxLines = 2
        name.ellipsize = TextUtils.TruncateAt.END
        name.setLineSpacing(0f, 1.1f)
        addView(name, LayoutParams(-1, -2))
        line.style(Look.medium(context), 12f, Look.secondary)
        line.maxLines = 1
        addView(line, LayoutParams(-1, -2).apply { topMargin = dp(1) })
    }

    var entry: Entry? = null
        private set

    fun bind(entry: Entry) {
        this.entry = entry
        name.text = entry.title
        line.text = entry.subtitle
        line.visibility = if (entry.subtitle.isNullOrEmpty()) GONE else VISIBLE
        tint()
    }

    private fun tint() {
        val t = fade.t
        name.setTextColor(mix(Look.ink, Look.on, t))
        line.setTextColor(mix(Look.secondary, Look.withAlpha(Look.on, .70f), t))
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

    companion object {
        const val WIDTH = 164
    }
}

class MoreCard(context: Context) : FrameLayout(context) {
    val label = TextView(context)
    private val box = Glow(context.dpf(8f), emptyList(), fill = Look.ink(.10f), stroke = Look.ink(.22f), strokeWidth = context.dpf(1f))
    private val zoom = FocusZoom(this, this, CARD_ZOOM, CARD_PRESSED) { dpf(8f) }

    init {
        isFocusable = true
        isFocusableInTouchMode = true
        setWillNotDraw(false)
        layoutParams = RecyclerView.LayoutParams(dp(96), dp(96)).apply {
            topMargin = dp(4)
            rightMargin = dp(CARD_GAP)
        }
        label.style(Look.semi(context), 12f, Look.ink)
        addView(label, LayoutParams(-2, -2, Gravity.CENTER))
    }

    override fun onFocusChanged(gainFocus: Boolean, direction: Int, previouslyFocusedRect: Rect?) {
        super.onFocusChanged(gainFocus, direction, previouslyFocusedRect)
        zoom.focus(gainFocus)
    }

    override fun setPressed(pressed: Boolean) {
        super.setPressed(pressed)
        zoom.press(pressed)
    }

    override fun onDraw(canvas: Canvas) {
        zoom.drawShadow(canvas)
        box.setBounds(0, 0, width, height)
        box.draw(canvas)
        super.onDraw(canvas)
    }
}

const val CARD_GAP = 24
const val CARD_ZOOM = 1.12f
const val CARD_PRESSED = .97f

interface CardListener {
    fun onCardClicked(entry: Entry)
    fun onCardMenu(entry: Entry)
}

class CardAdapter(private val listener: CardListener) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
    private var items: List<Entry> = emptyList()
    var entries: List<Entry>
        get() = items
        set(value) {
            items = value
            notifyDataSetChanged()
        }
    var moreLabel: String? = null

    fun append(more: List<Entry>) {
        if (more.isEmpty()) return
        val start = items.size
        items = items + more
        notifyItemRangeInserted(start, more.size)
    }
    var onMore: (() -> Unit)? = null

    class Holder(view: View) : RecyclerView.ViewHolder(view)

    private val hasMore: Boolean get() = moreLabel != null && entries.isNotEmpty()

    override fun getItemViewType(position: Int): Int = when {
        position >= entries.size -> MORE
        entries[position].shape == Shape.LABEL -> LABEL
        entries[position].shape == Shape.CATEGORY -> CATEGORY
        else -> CARD
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder = Holder(
        when (viewType) {
            MORE -> MoreCard(parent.context)
            LABEL -> LabelCard(parent.context)
            CATEGORY -> CategoryCard(parent.context)
            else -> ArtCard(parent.context)
        }
    )

    override fun getItemCount(): Int = entries.size + if (hasMore) 1 else 0

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        val card = holder.itemView
        if (card is MoreCard) {
            card.label.text = moreLabel
            card.setOnClickListener { onMore?.invoke() }
            return
        }
        val entry = entries[position]
        when (card) {
            is LabelCard -> card.bind(entry)
            is CategoryCard -> card.bind(entry)
            is ArtCard -> card.bind(entry)
        }
        card.onPressOrHold({ listener.onCardClicked(entry) }, { listener.onCardMenu(entry) })
        card.setOnClickListener { listener.onCardClicked(entry) }
    }

    override fun onViewRecycled(holder: RecyclerView.ViewHolder) {
        val card = holder.itemView
        if (card is ArtCard) card.unbind()
    }

    private companion object {
        const val CARD = 0
        const val MORE = 1
        const val LABEL = 2
        const val CATEGORY = 3
    }
}

class RowView(context: Context) : LinearLayout(context) {
    val title = TextView(context)
    val cards = CardRow(context)

    init {
        orientation = VERTICAL
        clipChildren = false
        clipToPadding = false
        layoutParams = RecyclerView.LayoutParams(-1, -2)
        title.style(Look.semi(context), 14f, Look.ink)
        title.maxLines = 1
        title.ellipsize = TextUtils.TruncateAt.END
        Look.shadow(title)
        addView(title, LayoutParams(-1, -2).apply {
            leftMargin = dp(48)
            rightMargin = dp(48)
        })
        addView(cards, LayoutParams(-1, -2))
    }
}

class RowsAdapter : RecyclerView.Adapter<RowsAdapter.Holder>() {
    class Row(val title: String, val adapter: CardAdapter)

    class Holder(view: View) : RecyclerView.ViewHolder(view)

    private var built: View? = null
    val headerView: View? get() = built
    var header: (() -> View)? = null
        set(value) {
            field = value
            built = null
        }
    private var held: List<Row> = emptyList()
    var rows: List<Row>
        get() = held
        set(value) {
            held = value
            notifyDataSetChanged()
        }

    fun replaceRows(value: List<Row>) {
        val old = held.size
        held = value
        notifyItemRangeRemoved(lead, old)
        notifyItemRangeInserted(lead, value.size)
    }

    private val lead: Int get() = if (header != null) 1 else 0

    override fun getItemViewType(position: Int): Int = if (position < lead) HEADER else ROW

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder =
        Holder(
            if (viewType == HEADER) {
                FrameLayout(parent.context).apply {
                    clipChildren = false
                    layoutParams = RecyclerView.LayoutParams(-1, -2)
                }
            } else {
                RowView(parent.context)
            }
        )

    override fun getItemCount(): Int = lead + rows.size

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val view = holder.itemView as? RowView
        if (view == null) {
            val frame = holder.itemView as FrameLayout
            val wanted = built ?: header?.invoke()?.also { built = it } ?: return
            if (wanted.parent !== frame) {
                (wanted.parent as? ViewGroup)?.removeView(wanted)
                frame.removeAllViews()
                frame.addView(wanted, FrameLayout.LayoutParams(-1, -2))
            }
            return
        }
        val row = rows[position - lead]
        view.title.text = row.title
        view.title.visibility = if (row.title.isEmpty()) View.GONE else View.VISIBLE
        view.cards.lastPosition = 0
        view.cards.swapAdapter(row.adapter, false)
    }

    private companion object {
        const val ROW = 0
        const val HEADER = 1
    }
}
