package io.github.machtvapps.machtunes.home

import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ProgressBar
import android.widget.TextView
import io.github.machtvapps.machtunes.R
import io.github.machtvapps.machtunes.books.Author
import io.github.machtvapps.machtunes.books.Books
import io.github.machtvapps.machtunes.books.Genres
import io.github.machtvapps.machtunes.library.Entry
import io.github.machtvapps.machtunes.library.Shape
import io.github.machtvapps.machtunes.ui.CardAdapter
import io.github.machtvapps.machtunes.ui.CardListener
import io.github.machtvapps.machtunes.ui.Look
import io.github.machtvapps.machtunes.ui.MachActivity
import io.github.machtvapps.machtunes.ui.RowList
import io.github.machtvapps.machtunes.ui.RowsAdapter
import io.github.machtvapps.machtunes.ui.dp
import io.github.machtvapps.machtunes.ui.style
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class BrowseActivity : MachActivity() {
    class Section(val title: String, val entries: List<Entry>)

    private lateinit var rows: RowList
    private lateinit var message: TextView
    private val adapter = RowsAdapter()
    private val options = object : CardListener {
        override fun onCardClicked(entry: Entry) {
            val parts = entry.id.split(SPLIT, limit = 2)
            if (parts.size == 2) GridActivity.start(this@BrowseActivity, parts[0], parts[1], entry.title)
        }

        override fun onCardMenu(entry: Entry) {
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val kind = intent.getStringExtra(EXTRA_KIND).orEmpty()
        val arg = intent.getStringExtra(EXTRA_ARG).orEmpty()

        rows = RowList(this, dp(12))
        rows.setPadding(0, dp(12), 0, dp(40))
        rows.adapter = adapter
        root.addView(rows, FrameLayout.LayoutParams(-1, -1).apply { topMargin = dp(62) })

        val title = TextView(this)
        title.style(Look.semi(this), 20f, Look.ink)
        title.text = intent.getStringExtra(EXTRA_TITLE)
        Look.shadow(title)
        root.addView(title, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.START).apply {
            leftMargin = dp(48)
            topMargin = dp(24)
        })

        message = TextView(this)
        message.style(Look.medium(this), 14f, Look.secondary)
        Look.shadow(message)
        message.visibility = View.GONE
        root.addView(message, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER))

        val spinner = ProgressBar(this)
        spinner.indeterminateTintList = ColorStateList.valueOf(Look.secondary)
        root.addView(spinner, FrameLayout.LayoutParams(dp(36), dp(36), Gravity.CENTER))

        scope.launch {
            try {
                val sections = withContext(Dispatchers.IO) { if (kind == AUTHORS) authorSections() else genreSections(arg) }
                adapter.rows = sections.filter { it.entries.isNotEmpty() }.flatMap { section ->
                    Packing.rows(section.entries, Packing.BUDGET).mapIndexed { place, chunk ->
                        val cards = CardAdapter(options)
                        cards.entries = chunk
                        RowsAdapter.Row(if (place == 0) section.title else "", cards)
                    }
                }
                if (adapter.rows.isEmpty()) say(getString(R.string.grid_empty)) else rows.post { rows.getChildAt(0)?.requestFocus() }
            } catch (e: IOException) {
                say(getString(R.string.grid_failed, e.message ?: e.javaClass.simpleName))
            }
            spinner.visibility = View.GONE
        }
    }

    private fun genreSections(only: String): List<Section> {
        val found = ArrayList<Section>()
        if (only.isEmpty() && Books.server(this) != null) {
            found.add(Section(getString(R.string.browse_server), serverEntries(GridActivity.BOOK_GENRES, grouped = true)))
        }
        if (Books.libriVox(this)) {
            for (group in Genres.groups) {
                if (only.isNotEmpty() && group.key != only) continue
                found.add(Section(if (only.isEmpty()) getString(group.titleRes) else "", group.genres.map { genre -> Entry(GridActivity.LIBRIVOX_GENRE + SPLIT + genre.name, genre.label, null, shape = Shape.CATEGORY, cover = { Books.genre(this, genre.name, COVER_PICK, 0).books.firstOrNull()?.thumb }) }))
            }
        }
        return found
    }

    private fun authorSections(): List<Section> {
        val found = ArrayList<Section>()
        if (Books.server(this) != null) {
            found.add(Section(getString(R.string.browse_server), serverEntries(GridActivity.BOOK_AUTHORS)))
        }
        if (Books.libriVox(this)) found.addAll(lettered(Books.authors()))
        return found
    }

    private fun serverEntries(kind: String, grouped: Boolean = false): List<Entry> =
        try {
            Books.filterOptions(this, kind).map { option ->
                if (grouped) {
                    Entry(GridActivity.BOOK_FILTER + SPLIT + option.key, option.name, null, shape = Shape.CATEGORY, cover = {
                        val parts = option.key.split(Books.SPLIT)
                        Books.shelf(this).page(parts[0], 0, 1, parts[1], parts[2]).first.firstOrNull()?.thumb
                    })
                } else {
                    Entry(GridActivity.BOOK_FILTER + SPLIT + option.key, option.name, null, shape = Shape.LABEL)
                }
            }
        } catch (e: IOException) {
            emptyList()
        }

    private fun say(text: String) {
        message.text = text
        message.visibility = View.VISIBLE
    }

    override fun focusFallback() {
        rows.getChildAt(0)?.requestFocus()
    }

    companion object {
        const val GENRES = "genres"
        const val AUTHORS = "authors"
        private const val SPLIT = "\u0001"
        private const val COVER_PICK = 10
        private const val EXTRA_KIND = "kind"
        private const val EXTRA_ARG = "arg"
        private const val EXTRA_TITLE = "title"

        fun initial(author: Author): String = author.last.first().let { if (it.isLetter()) it.uppercaseChar().toString() else "#" }

        fun listed(author: Author): String {
            val first = author.name.removeSuffix(author.last).trim()
            return if (first.isEmpty()) author.last else author.last + ", " + first
        }

        fun lettered(authors: List<Author>): List<Section> = authors.groupBy { initial(it) }.toSortedMap().map { (letter, named) ->
            Section(
                letter,
                named.map { Entry(GridActivity.LIBRIVOX_AUTHOR + SPLIT + it.last + Books.SPLIT + it.name, listed(it), null, subtitle = it.years, shape = Shape.LABEL) }
            )
        }

        fun start(context: Context, kind: String, arg: String, title: String) {
            context.startActivity(
                Intent(context, BrowseActivity::class.java)
                    .putExtra(EXTRA_KIND, kind)
                    .putExtra(EXTRA_ARG, arg)
                    .putExtra(EXTRA_TITLE, title)
            )
        }
    }
}
