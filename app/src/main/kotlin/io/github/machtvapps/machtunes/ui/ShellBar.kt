package io.github.machtvapps.machtunes.ui

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import io.github.machtvapps.machtunes.R
import io.github.machtvapps.machtunes.nowplaying.NowPlayingActivity
import io.github.machtvapps.machtunes.playback.Item
import io.github.machtvapps.machtunes.search.SearchActivity

enum class Destination { HOME, SEARCH, LIBRARY }

fun playCardLines(item: Item, stationLabel: String, playingFromLabel: String, playingFrom: String?): Pair<String, String?> {
    if (playingFrom != null) return playingFromLabel to playingFrom
    val second = item.episode?.showTitle ?: item.track?.artist ?: item.book?.author ?: if (item.station != null) stationLabel else null
    return item.title to second
}

class PlayCard(context: Context) : LinearLayout(context) {
    private val capsule = Capsule(this, context.dpf(PillSize.COMPACT.height / 2f))
    private val fade = FocusFade(this, FocusZoom.FOCUS_MS) { restyle() }
    private val cover = Cover(context, 6f, 12f)
    private val title = TextView(context)
    private val detail = TextView(context)
    private val glyph = IconDrawable(context, Icons.waveform, context.dpf(16f))

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        isFocusable = true
        isFocusableInTouchMode = true
        setWillNotDraw(false)
        setPadding(dp(4), 0, dp(36), 0)
        addView(cover, LayoutParams(dp(28), dp(28)))
        val texts = LinearLayout(context)
        texts.orientation = VERTICAL
        addView(texts, LayoutParams(-2, -2).apply { leftMargin = dp(8) })
        title.style(Look.semi(context), 13f, Look.ink)
        detail.style(Look.medium(context), 11f, Look.ink)
        for (line in listOf(title, detail)) {
            line.maxLines = 1
            line.maxWidth = dp(TEXT_MAX)
            line.ellipsize = TextUtils.TruncateAt.END
            texts.addView(line, LayoutParams(-2, -2))
        }
        restyle()
    }

    fun show(lines: Pair<String, String?>, coverTitle: String, art: String?) {
        title.text = lines.first
        detail.text = lines.second
        detail.visibility = if (lines.second.isNullOrEmpty()) GONE else VISIBLE
        cover.show(coverTitle, art)
    }

    private fun restyle() {
        val ink = mix(Look.ink, Look.on, fade.t)
        title.setTextColor(ink)
        detail.setTextColor(Look.withAlpha(ink, .75f))
        invalidate()
    }

    override fun onFocusChanged(focused: Boolean, direction: Int, previouslyFocusedRect: android.graphics.Rect?) {
        super.onFocusChanged(focused, direction, previouslyFocusedRect)
        fade.set(focused)
    }

    override fun onDraw(canvas: Canvas) {
        capsule.draw(canvas, true, fade.t)
        glyph.color = mix(Look.ink, Look.on, fade.t)
        glyph.setBounds(width - dp(30), 0, width - dp(10), height)
        glyph.draw(canvas)
        super.onDraw(canvas)
    }

    private companion object {
        const val TEXT_MAX = 136
    }
}

class ShellBar(private val activity: MachActivity, here: Destination?) : FrameLayout(activity) {
    private val logo = ImageView(activity)
    val card = PlayCard(activity)
    private val bar = TopBar(activity)
    val home: Pill
    val search: Pill
    val library: Pill
    val cog = Pill(activity, Icons.cog.glyph, PillSize.GLYPH)

    init {
        clipChildren = false
        clipToPadding = false
        setPadding(dp(48), 0, dp(48), 0)

        logo.setImageResource(if (Look.dark) R.drawable.mach_mark else R.drawable.mach_mark_light)
        logo.scaleType = ImageView.ScaleType.FIT_CENTER
        addView(logo, LayoutParams(dp(32), dp(32), Gravity.START or Gravity.TOP).apply { topMargin = dp(12) })

        card.id = View.generateViewId()
        card.setOnClickListener { activity.startActivity(Intent(activity, NowPlayingActivity::class.java)) }
        card.visibility = GONE
        addView(card, LayoutParams(-2, dp(PillSize.COMPACT.height), Gravity.START or Gravity.TOP).apply { topMargin = dp(PILL_TOP) })

        home = bar.addPill(activity.getString(R.string.pill_home)) { Shell.go(activity, Shell.HOME) }
        search = bar.addPill(activity.getString(R.string.pill_search)) {
            if (here != Destination.SEARCH) activity.startActivity(Intent(activity, SearchActivity::class.java))
        }
        library = bar.addPill(activity.getString(R.string.pill_library)) { Shell.go(activity, Shell.LIBRARY) }
        for (pill in listOf(home, search, library)) pill.id = View.generateViewId()
        home.lit = here == Destination.HOME
        search.lit = here == Destination.SEARCH
        library.lit = here == Destination.LIBRARY
        addView(bar, LayoutParams(-2, dp(PillSize.COMPACT.height), Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply { topMargin = dp(PILL_TOP) })

        cog.id = View.generateViewId()
        cog.setOnClickListener { Shell.go(activity, Shell.SETTINGS) }
        addView(cog, LayoutParams(-2, dp(PillSize.GLYPH.height), Gravity.END or Gravity.TOP).apply { topMargin = dp(PILL_TOP) })

        card.nextFocusLeftId = card.id
        card.nextFocusRightId = home.id
        library.nextFocusRightId = cog.id
        cog.nextFocusLeftId = library.id
        cog.nextFocusRightId = cog.id
        wire()
    }

    fun pill(here: Destination): Pill = when (here) {
        Destination.HOME -> home
        Destination.SEARCH -> search
        Destination.LIBRARY -> library
    }

    fun lane(): Pair<Int, Int> = left + bar.left - dp(LANE_REACH) to left + bar.right + dp(LANE_REACH)

    fun contains(view: View): Boolean {
        var at: View? = view
        while (at != null) {
            if (at === this) return true
            at = at.parent as? View
        }
        return false
    }

    fun bind(item: Item?, playingFrom: String? = null) {
        val shown = item != null
        if (!shown && card.hasFocus()) home.requestFocus()
        if (item != null) {
            card.show(
                playCardLines(item, activity.getString(R.string.kind_station), activity.getString(R.string.card_playing_from), playingFrom),
                item.title,
                item.art
            )
        }
        card.visibility = if (shown) VISIBLE else GONE
        logo.visibility = if (shown) GONE else VISIBLE
        wire()
    }

    private fun wire() {
        home.nextFocusLeftId = if (card.visibility == VISIBLE) card.id else home.id
    }

    companion object {
        const val HEIGHT = 56
        private const val LANE_REACH = 128
        private const val PILL_TOP = 10
    }
}
