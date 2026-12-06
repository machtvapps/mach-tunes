package io.github.machtvapps.machtunes.home

import io.github.machtvapps.machtunes.podcast.Categories
import io.github.machtvapps.machtunes.podcast.Show
import io.github.machtvapps.machtunes.radio.Narrow
import io.github.machtvapps.machtunes.radio.Narrows
import io.github.machtvapps.machtunes.radio.RadioGenre
import io.github.machtvapps.machtunes.radio.RadioGenres

fun backChip(kindChip: Int): Int = kindChip.coerceAtLeast(0)

fun backToChips(rowPosition: Int, inChips: Boolean): Boolean = rowPosition > 0 || (rowPosition == 0 && !inChips)

class Source(val set: Boolean, val down: Boolean, val downRes: Int)

class EmptyNote(val texts: List<Int>, val offer: Boolean)

fun emptyNote(sources: List<Source>, emptyRes: Int, unsetRes: Int): EmptyNote {
    val down = sources.filter { it.set && it.down }.map { it.downRes }
    return when {
        down.isNotEmpty() -> EmptyNote(down, false)
        sources.none { it.set } -> EmptyNote(listOf(unsetRes), true)
        else -> EmptyNote(listOf(emptyRes), false)
    }
}

fun <T> blend(history: List<T>, discovery: List<T>, count: Int, key: (T) -> String): List<T> {
    val mine = history.distinctBy(key).take(count)
    val held = mine.map(key).toSet()
    return mine + discovery.filter { key(it) !in held }.distinctBy(key).take(count - mine.size)
}

fun radioGenrePicks(saved: List<Narrow>, limit: Int): List<RadioGenre> =
    fill(saved.filter { it.kind == Narrows.GENRE }.map { RadioGenre(it.key, it.name) }, RadioGenres.rows, { it.tag }, limit)

val PODCAST_DEFAULTS = listOf("News", "Comedy", "Society & Culture", "True Crime", "Technology")

fun podcastGenrePicks(subscribed: List<Show>, limit: Int): List<String> =
    Categories.options(subscribed, PODCAST_DEFAULTS).take(limit).map { it.key }

class RestCache<K, V : Any> {
    private val kept = HashMap<K, V>()

    fun get(key: K, build: () -> V?): V? = kept[key] ?: build()?.also { kept[key] = it }

    fun peek(key: K): V? = kept[key]

    fun clear(vararg keys: K) {
        for (key in keys) kept.remove(key)
    }
}
