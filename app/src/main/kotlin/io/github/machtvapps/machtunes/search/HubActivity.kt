package io.github.machtvapps.machtunes.search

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
import io.github.machtvapps.machtunes.books.BookCards
import io.github.machtvapps.machtunes.books.Books
import io.github.machtvapps.machtunes.library.Entry
import io.github.machtvapps.machtunes.music.Music
import io.github.machtvapps.machtunes.music.MusicCards
import io.github.machtvapps.machtunes.podcast.Podcasts
import io.github.machtvapps.machtunes.podcast.ShowCards
import io.github.machtvapps.machtunes.radio.Radio
import io.github.machtvapps.machtunes.radio.RadioSettings
import io.github.machtvapps.machtunes.radio.StationCards
import io.github.machtvapps.machtunes.ui.CardAdapter
import io.github.machtvapps.machtunes.ui.CardListener
import io.github.machtvapps.machtunes.ui.Look
import io.github.machtvapps.machtunes.ui.MachActivity
import io.github.machtvapps.machtunes.ui.RowList
import io.github.machtvapps.machtunes.ui.RowsAdapter
import io.github.machtvapps.machtunes.ui.TabSetting
import io.github.machtvapps.machtunes.ui.dp
import io.github.machtvapps.machtunes.ui.style
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.launch

class HubActivity : MachActivity() {
    private lateinit var rows: RowList
    private lateinit var message: TextView
    private val adapter = RowsAdapter()
    private val stations = StationCards(this) { }
    private val shows = ShowCards(this) { }
    private val music = MusicCards(this) { }
    private val books = BookCards(this) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val topic = Topics.named(intent.getStringExtra(EXTRA_TOPIC).orEmpty())

        rows = RowList(this, dp(12))
        rows.setPadding(0, dp(12), 0, dp(40))
        rows.adapter = adapter
        root.addView(rows, FrameLayout.LayoutParams(-1, -1).apply { topMargin = dp(78) })

        val title = TextView(this)
        title.style(Look.bold(this), 34f, Look.ink)
        title.text = topic?.name
        Look.shadow(title)
        root.addView(title, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.START).apply {
            leftMargin = dp(48)
            topMargin = dp(22)
        })

        message = TextView(this)
        message.style(Look.medium(this), 14f, Look.secondary)
        Look.shadow(message)
        message.visibility = View.GONE
        root.addView(message, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER))

        val spinner = ProgressBar(this)
        spinner.indeterminateTintList = ColorStateList.valueOf(Look.secondary)
        root.addView(spinner, FrameLayout.LayoutParams(dp(36), dp(36), Gravity.CENTER))

        if (topic == null) {
            spinner.visibility = View.GONE
            return
        }
        scope.launch {
            val app = this@HubActivity
            val foundStations = async(Dispatchers.IO) {
                fetch { if (topic.station == null || !shows(TabSetting.RADIO)) null else Radio.api.tag(topic.station, RadioSettings.country(app), SHELF).stations }
            }
            val foundAlbums = async(Dispatchers.IO) {
                fetch {
                    if (topic.music.isEmpty() || !shows(TabSetting.MUSIC) || Music.server(app) == null) {
                        null
                    } else {
                        val client = Music.client(app)
                        Topics.musicGenre(topic, client.genres().map { it.key })?.let { client.genreAlbums(it, SHELF, 0) }
                    }
                }
            }
            val foundShows = async(Dispatchers.IO) {
                fetch { if (topic.podcast == null || !shows(TabSetting.PODCASTS)) null else Podcasts.appleGenre(topic.podcast).take(SHELF) }
            }
            val foundBooks = async(Dispatchers.IO) {
                fetch { if (topic.book == null || !shows(TabSetting.BOOKS) || !Books.libriVox(app)) null else Books.genre(app, topic.book, SHELF, 0).books }
            }
            val built = ArrayList<RowsAdapter.Row>()
            foundStations.await()?.takeIf { it.isNotEmpty() }?.let { built.add(row(R.string.row_stations, stations.entries(it), stations)) }
            foundAlbums.await()?.takeIf { it.isNotEmpty() }?.let { built.add(row(R.string.row_albums, music.albums(it), music)) }
            foundShows.await()?.takeIf { it.isNotEmpty() }?.let { built.add(row(R.string.row_podcasts, shows.entries(it), shows)) }
            foundBooks.await()?.takeIf { it.isNotEmpty() }?.let { built.add(row(R.string.row_librivox, books.entries(it), books)) }
            spinner.visibility = View.GONE
            adapter.rows = built
            if (built.isEmpty()) {
                message.text = getString(R.string.grid_empty)
                message.visibility = View.VISIBLE
            } else {
                rows.post { rows.getChildAt(0)?.requestFocus() }
            }
        }
    }

    private fun shows(tab: String): Boolean = tab !in Look.hidden

    private fun <T> fetch(load: () -> List<T>?): List<T>? =
        try {
            load()
        } catch (e: IOException) {
            null
        }

    private fun row(titleRes: Int, entries: List<Entry>, listener: CardListener): RowsAdapter.Row {
        val cards = CardAdapter(listener)
        cards.entries = entries
        return RowsAdapter.Row(getString(titleRes), cards)
    }

    override fun focusFallback() {
        rows.getChildAt(0)?.requestFocus()
    }

    companion object {
        private const val EXTRA_TOPIC = "topic"
        private const val SHELF = 20

        fun start(context: Context, topic: String) {
            context.startActivity(Intent(context, HubActivity::class.java).putExtra(EXTRA_TOPIC, topic))
        }
    }
}
