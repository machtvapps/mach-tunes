package io.github.machtvapps.machtunes.search

import android.content.Context
import android.content.Intent
import android.os.Bundle
import io.github.machtvapps.machtunes.R
import io.github.machtvapps.machtunes.library.Entry
import io.github.machtvapps.machtunes.library.Option
import io.github.machtvapps.machtunes.radio.Narrow
import io.github.machtvapps.machtunes.radio.Narrows
import io.github.machtvapps.machtunes.radio.Radio
import io.github.machtvapps.machtunes.radio.RadioGenres
import io.github.machtvapps.machtunes.radio.RadioSettings
import io.github.machtvapps.machtunes.radio.Station
import io.github.machtvapps.machtunes.radio.StationCards
import io.github.machtvapps.machtunes.ui.CardListener

class StationSearchActivity : FilterSearchActivity<Station>() {
    private val stations = StationCards(this) { }
    override val hintRes = R.string.search_stations
    override val listener: CardListener = stations
    override val combines = true
    override val filters = listOf(
        SearchFilter(Narrows.COUNTRY, R.string.filter_country, R.string.filter_countries) { Radio.api.countries() },
        SearchFilter(Narrows.GENRE, R.string.filter_genre, R.string.filter_genres) { RadioGenres.all.map { Option(it.tag, it.name, 0) } },
        SearchFilter(Narrows.LANGUAGE, R.string.filter_language, R.string.filter_languages) { Radio.api.languages() }
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val country = RadioSettings.country(this)
        if (country != RadioSettings.WORLDWIDE) preset(Narrows.COUNTRY, country, RadioSettings.countryName(country))
        val language = RadioSettings.language(this)
        if (language != RadioSettings.ANY_LANGUAGE) preset(Narrows.LANGUAGE, language, RadioSettings.languageName(language))
        val kind = intent.getStringExtra(EXTRA_KIND)
        if (filters.any { it.id == kind }) preset(kind!!, intent.getStringExtra(EXTRA_KEY).orEmpty(), intent.getStringExtra(EXTRA_NAME).orEmpty())
    }

    override suspend fun sources(text: String, set: Map<String, String>): List<Source<Station>> = listOf(Source { page ->
        val found = Radio.api.find(
            text, set[Narrows.COUNTRY].orEmpty(), set[Narrows.GENRE].orEmpty(), set[Narrows.LANGUAGE].orEmpty(), PAGE, page * PAGE
        )
        found.stations to (found.raw >= PAGE)
    })

    override fun entries(items: List<Station>): List<Entry> = stations.entries(items)

    override fun order(filter: SearchFilter, options: List<Option>): List<Option> = Narrows.first(options, Narrows.keys(this, filter.id))

    override val favourites = object : Favourites {
        override fun has(filter: SearchFilter, option: Option): Boolean = Narrows.has(this@StationSearchActivity, filter.id, option.key)

        override fun set(filter: SearchFilter, option: Option, on: Boolean) =
            Narrows.set(this@StationSearchActivity, Narrow(filter.id, option.key, option.name), on)
    }

    override fun none(text: String, set: Map<String, String>): String = getString(R.string.stations_none)

    companion object {
        private const val EXTRA_KIND = "kind"
        private const val EXTRA_KEY = "key"
        private const val EXTRA_NAME = "name"
        private const val PAGE = 100

        fun start(context: Context, narrow: Narrow? = null) {
            context.startActivity(
                Intent(context, StationSearchActivity::class.java)
                    .putExtra(EXTRA_KIND, narrow?.kind)
                    .putExtra(EXTRA_KEY, narrow?.key)
                    .putExtra(EXTRA_NAME, narrow?.name)
            )
        }
    }
}
