package io.github.machtvapps.machtunes.search

import android.content.Context
import android.content.Intent
import android.os.Bundle
import io.github.machtvapps.machtunes.R
import io.github.machtvapps.machtunes.library.Entry
import io.github.machtvapps.machtunes.library.Option
import io.github.machtvapps.machtunes.podcast.Accounts
import io.github.machtvapps.machtunes.podcast.AppleGenres
import io.github.machtvapps.machtunes.podcast.Episode
import io.github.machtvapps.machtunes.podcast.EpisodeCards
import io.github.machtvapps.machtunes.podcast.IndexKey
import io.github.machtvapps.machtunes.podcast.Podcasts
import io.github.machtvapps.machtunes.podcast.Show
import io.github.machtvapps.machtunes.podcast.ShowCards
import io.github.machtvapps.machtunes.podcast.mergeShows
import io.github.machtvapps.machtunes.store.Store
import io.github.machtvapps.machtunes.ui.CardListener
import io.github.machtvapps.machtunes.ui.PanelPage
import java.io.IOException
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal sealed interface PodcastHit

internal class ShowHit(val show: Show) : PodcastHit

internal class EpisodeHit(val episode: Episode) : PodcastHit

internal class PodcastSearchActivity : FilterSearchActivity<PodcastHit>() {
    private val key: IndexKey? by lazy { Accounts.index(this) }
    private val shows = ShowCards(this) { }
    private val episodes = EpisodeCards(this) { }
    private val found = HashMap<String, Episode>()
    private var holding: Job? = null

    override val hintRes = R.string.search_hint

    override val filters: List<SearchFilter> by lazy {
        val key = key
        if (key == null) {
            listOf(SearchFilter(CATEGORY, R.string.filter_category, R.string.filter_categories) { AppleGenres.all })
        } else {
            listOf(
                SearchFilter(TYPE, R.string.filter_type, R.string.filter_type, any = false) {
                    listOf(Option(SHOWS, getString(R.string.filter_shows), 0), Option(EPISODES, getString(R.string.filter_episodes), 0))
                },
                SearchFilter(CATEGORY, R.string.filter_category, R.string.filter_categories) { Podcasts.indexCategories(key).map { Option(it, it, 0) } },
                SearchFilter(LANGUAGE, R.string.filter_language, R.string.filter_languages) { languages(Podcasts.indexTrending(key, "", "", TRENDING)) }
            )
        }
    }

    override val listener = object : CardListener {
        override fun onCardClicked(entry: Entry) {
            val episode = found[entry.id]
            if (episode == null) shows.onCardClicked(entry) else held(episode) { EpisodeCards.play(this@PodcastSearchActivity, episode) }
        }

        override fun onCardMenu(entry: Entry) {
            val episode = found[entry.id]
            if (episode == null) shows.onCardMenu(entry) else held(episode) { episodes.onCardMenu(entry) }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (key != null) preset(TYPE, SHOWS, getString(R.string.filter_shows))
    }

    override fun sticky(filter: SearchFilter): Boolean = filter.id == TYPE

    override fun shown(filter: SearchFilter, set: Map<String, String>, text: String): Boolean = filter.id == TYPE || set[TYPE] != EPISODES

    override suspend fun sources(text: String, set: Map<String, String>): List<Source<PodcastHit>> {
        val key = key
        val category = set[CATEGORY].orEmpty()
        val language = set[LANGUAGE].orEmpty()
        if (set[TYPE] == EPISODES) {
            if (text.isEmpty() || key == null) return emptyList()
            return listOf(once { Podcasts.indexPeople(key, text).map { EpisodeHit(it) } })
        }
        return listOf(once {
            val list = when {
                text.isNotEmpty() -> searchShows(key, text)
                key != null -> Podcasts.indexTrending(key, category, language, TRENDING)
                category.isNotEmpty() -> Podcasts.appleGenre(category)
                else -> Podcasts.gpodderTop()
            }
            list.map { ShowHit(it) }
        })
    }

    override fun entries(items: List<PodcastHit>): List<Entry> = items.map { hit ->
        when (hit) {
            is ShowHit -> shows.entries(listOf(hit.show)).first()
            is EpisodeHit -> episodes.entries(listOf(hit.episode)).first().also { found[it.id] = hit.episode }
        }
    }

    override fun none(text: String, set: Map<String, String>): String =
        if (set[TYPE] == EPISODES && text.isEmpty()) getString(R.string.episodes_need_text) else super.none(text, set)

    private fun once(fetch: suspend () -> List<PodcastHit>) = Source { _ -> fetch() to false }

    private suspend fun searchShows(key: IndexKey?, text: String): List<Show> = coroutineScope {
        fun attempt(call: () -> List<Show>): List<Show>? = try {
            call()
        } catch (e: IOException) {
            null
        }
        val apple = async { attempt { Podcasts.appleSearch(text) } }
        val gpodder = async { attempt { Podcasts.search(text) } }
        val index = async { if (key == null) emptyList() else attempt { Podcasts.indexSearch(key, text) } }
        val (fromApple, fromGpodder, fromIndex) = Triple(apple.await(), gpodder.await(), index.await())
        if (fromApple == null && fromGpodder == null && fromIndex == null) throw IOException(getString(R.string.search_unreachable))
        mergeShows(mergeShows(fromApple.orEmpty(), fromGpodder.orEmpty()), fromIndex.orEmpty())
    }

    private fun languages(trending: List<Show>): List<Option> =
        trending.mapNotNull { it.language?.trim()?.lowercase()?.ifEmpty { null } }
            .groupingBy { it }.eachCount().entries.sortedByDescending { it.value }
            .map { (code, count) -> Option(code, Locale.forLanguageTag(code).displayName.ifEmpty { code }, count) }

    private fun held(episode: Episode, then: () -> Unit) {
        if (Store.get(this).episode(episode.feed, episode.guid) != null) {
            then()
            return
        }
        if (holding?.isActive == true) return
        holding = scope.launch {
            working(true)
            try {
                withContext(Dispatchers.IO) {
                    Podcasts.refresh(this@PodcastSearchActivity, Show(episode.feed, episode.showTitle ?: episode.feed, null, episode.art))
                }
                then()
            } catch (e: IOException) {
                showPanel(PanelPage(episode.title, text = getString(R.string.grid_failed, e.message ?: e.javaClass.simpleName)))
            } finally {
                working(false)
            }
        }
    }

    companion object {
        private const val TYPE = "type"
        private const val CATEGORY = "category"
        private const val LANGUAGE = "language"
        private const val SHOWS = "shows"
        private const val EPISODES = "episodes"
        private const val TRENDING = 1000

        fun start(context: Context) {
            context.startActivity(Intent(context, PodcastSearchActivity::class.java))
        }
    }
}
