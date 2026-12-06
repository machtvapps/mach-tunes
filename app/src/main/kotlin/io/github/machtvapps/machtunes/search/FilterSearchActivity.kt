package io.github.machtvapps.machtunes.search

import android.content.res.ColorStateList
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import io.github.machtvapps.machtunes.R
import io.github.machtvapps.machtunes.library.Entry
import io.github.machtvapps.machtunes.library.Option
import io.github.machtvapps.machtunes.ui.ArtPlate
import io.github.machtvapps.machtunes.ui.CardAdapter
import io.github.machtvapps.machtunes.ui.CardListener
import io.github.machtvapps.machtunes.ui.Filter
import io.github.machtvapps.machtunes.ui.FilterCard
import io.github.machtvapps.machtunes.ui.GridList
import io.github.machtvapps.machtunes.ui.Look
import io.github.machtvapps.machtunes.ui.MachActivity
import io.github.machtvapps.machtunes.ui.PanelItem
import io.github.machtvapps.machtunes.ui.PanelPage
import io.github.machtvapps.machtunes.ui.PillStrip
import io.github.machtvapps.machtunes.ui.SearchField
import io.github.machtvapps.machtunes.ui.dp
import io.github.machtvapps.machtunes.ui.style
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class SearchFilter(val id: String, val labelRes: Int, val titleRes: Int, val any: Boolean = true, val options: suspend () -> List<Option>)

interface Favourites {
    fun has(filter: SearchFilter, option: Option): Boolean

    fun set(filter: SearchFilter, option: Option, on: Boolean)
}

abstract class FilterSearchActivity<T> : MachActivity() {
    abstract val hintRes: Int
    abstract val filters: List<SearchFilter>
    abstract val listener: CardListener
    open val combines: Boolean = false

    abstract suspend fun sources(text: String, set: Map<String, String>): List<Source<T>>

    abstract fun entries(items: List<T>): List<Entry>

    open fun order(filter: SearchFilter, options: List<Option>): List<Option> = options

    open val favourites: Favourites? = null

    open fun sticky(filter: SearchFilter): Boolean = false

    open fun shown(filter: SearchFilter, set: Map<String, String>, text: String): Boolean = true

    open fun restarted() {}

    open fun none(text: String, set: Map<String, String>): String = if (text.isNotEmpty()) getString(R.string.search_none, text) else getString(R.string.grid_empty)

    private lateinit var field: SearchField
    private lateinit var grid: GridList
    private lateinit var message: TextView
    private lateinit var spinner: ProgressBar
    private lateinit var adapter: CardAdapter
    private val cards = HashMap<String, FilterCard>()
    private val details = HashMap<String, Filter>()
    private val fetched = HashMap<String, List<Option>>()
    private var set: Map<String, String> = emptyMap()
    private val names = HashMap<String, String>()
    private var text = ""
    private var cursor: Cursor? = null
    private var shown = HashSet<String>()
    private var loading: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        adapter = CardAdapter(listener)
        grid = GridList(this, dp(12), ArtPlate.SIZE)
        grid.adapter = adapter
        grid.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                val last = (grid.layoutManager as GridLayoutManager).findLastVisibleItemPosition()
                if (last >= adapter.itemCount - NEAR_END) load(false)
            }
        })
        root.addView(grid, FrameLayout.LayoutParams(-1, -1).apply { topMargin = dp(88) })

        val head = LinearLayout(this)
        head.orientation = LinearLayout.HORIZONTAL
        head.gravity = Gravity.CENTER_VERTICAL
        head.clipChildren = false
        head.clipToPadding = false
        head.setPadding(0, dp(20), 0, dp(20))
        root.addView(head, FrameLayout.LayoutParams(-1, dp(90), Gravity.TOP).apply {
            leftMargin = dp(48)
            rightMargin = dp(48)
            topMargin = dp(2)
        })
        field = SearchField(this, hintRes)
        field.onSubmit {
            text = it
            if (!combines) keepSticky()
            restart(true)
        }
        head.addView(field, LinearLayout.LayoutParams(0, dp(36), 1f))
        val strip = PillStrip(this)
        head.addView(strip, LinearLayout.LayoutParams(-2, -1).apply { if (filters.isNotEmpty()) leftMargin = dp(14) })
        filters.forEachIndexed { place, filter ->
            val detail = Filter(getString(filter.labelRes), getString(R.string.filter_any), { set.containsKey(filter.id) }) { open(filter) }
            val card = FilterCard(this, detail)
            details[filter.id] = detail
            cards[filter.id] = card
            val narrow = filters.size > WIDE_LIMIT
            strip.addView(card, LinearLayout.LayoutParams(dp(if (narrow) 116 else 132), dp(50)).apply { if (place > 0) leftMargin = dp(if (narrow) 16 else 24) })
        }
        refreshCards()

        message = TextView(this)
        message.style(Look.medium(this), 14f, Look.secondary)
        Look.shadow(message)
        message.visibility = View.GONE
        root.addView(message, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER))

        spinner = ProgressBar(this)
        spinner.indeterminateTintList = ColorStateList.valueOf(Look.secondary)
        spinner.visibility = View.GONE
        root.addView(spinner, FrameLayout.LayoutParams(dp(36), dp(36), Gravity.CENTER))
    }

    override fun onPostCreate(savedInstanceState: Bundle?) {
        super.onPostCreate(savedInstanceState)
        field.input.requestFocus()
        restart(set.isNotEmpty())
    }

    protected fun preset(id: String, value: String, name: String) {
        set = choose(set, id, value, combines, stickyIds())
        names[id] = name
        refreshCards()
    }

    private fun stickyIds(): Set<String> = filters.filter { sticky(it) }.map { it.id }.toSet()

    private fun keepSticky() {
        val kept = stickyIds()
        set = set.filterKeys { it in kept }
        names.keys.retainAll(kept)
        refreshCards()
    }

    private fun refreshCards() {
        for (filter in filters) {
            details.getValue(filter.id).detail = names[filter.id]?.takeIf { set.containsKey(filter.id) } ?: getString(R.string.filter_any)
            val card = cards.getValue(filter.id)
            card.visibility = if (shown(filter, set, text)) View.VISIBLE else View.GONE
            card.refresh()
        }
    }

    private fun open(filter: SearchFilter) {
        val held = fetched[filter.id]
        if (held != null) {
            menu(filter, held)
            return
        }
        scope.launch {
            try {
                val found = withContext(Dispatchers.IO) { filter.options() }
                fetched[filter.id] = found
                menu(filter, found)
            } catch (e: IOException) {
                say(getString(R.string.grid_failed, e.message ?: e.javaClass.simpleName))
            }
        }
    }

    private fun menu(filter: SearchFilter, options: List<Option>) {
        val any = PanelItem(getString(R.string.filter_any), current = { !set.containsKey(filter.id) }, fixed = true) { picked(filter, "", "") }
        val saved = favourites
        val listed = order(filter, options).map { option ->
            PanelItem(
                option.name,
                current = { set[filter.id] == option.key },
                favourite = saved?.let { { it.has(filter, option) } },
                onHold = saved?.let { kept ->
                    { panel ->
                        kept.set(filter, option, !kept.has(filter, option))
                        panel.refresh()
                    }
                }
            ) { picked(filter, option.key, option.name) }
        }
        showPanel(PanelPage(getString(filter.titleRes), (if (filter.any) listOf(any) else emptyList()) + listed, searchable = true), centred = true)
    }

    private fun picked(filter: SearchFilter, key: String, name: String) {
        closePanelThen {
            if (!combines && !sticky(filter)) {
                text = ""
                field.input.setText("")
            }
            set = choose(set, filter.id, key, combines, stickyIds())
            names.keys.retainAll(set.keys + filter.id)
            names[filter.id] = name
            refreshCards()
            restart(false)
        }
    }

    private fun restart(focusResults: Boolean) {
        loading?.cancel()
        loading = null
        cursor = Cursor(0, 0)
        shown = HashSet()
        restarted()
        adapter.entries = emptyList()
        message.visibility = View.GONE
        load(focusResults)
    }

    private fun load(focusResults: Boolean) {
        val from = cursor ?: return
        if (loading?.isActive == true) return
        val first = adapter.itemCount == 0
        val text = text
        val set = set
        if (first) spinner.visibility = View.VISIBLE
        loading = scope.launch {
            var at: Cursor? = from
            var added = 0
            try {
                val sources = withContext(Dispatchers.IO) { sources(text, set) }
                if (sources.isEmpty()) {
                    at = null
                    cursor = null
                }
                while (isActive && at != null && added < WANT) {
                    val (items, next) = withContext(Dispatchers.IO) { step(sources, at!!) }
                    val fresh = entries(items).filter { shown.add(it.id) }
                    if (adapter.itemCount == 0) adapter.entries = fresh else adapter.append(fresh)
                    added += fresh.size
                    at = next
                    cursor = next
                }
                if (adapter.itemCount == 0) say(none(text, set))
                else if (first && focusResults) grid.post { grid.getChildAt(0)?.requestFocus() }
            } catch (e: IOException) {
                cursor = null
                if (adapter.itemCount == 0) say(getString(R.string.grid_failed, e.message ?: e.javaClass.simpleName))
            }
            spinner.visibility = View.GONE
        }
    }

    protected fun working(on: Boolean) {
        spinner.visibility = if (on) View.VISIBLE else View.GONE
    }

    protected fun say(text: String) {
        message.text = text
        message.visibility = View.VISIBLE
    }

    override fun focusFallback() {
        field.input.requestFocus()
    }

    private companion object {
        const val WANT = 48
        const val WIDE_LIMIT = 4
        const val NEAR_END = 12
    }
}
