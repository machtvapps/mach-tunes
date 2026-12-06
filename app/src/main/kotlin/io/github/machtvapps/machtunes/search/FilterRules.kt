package io.github.machtvapps.machtunes.search

import java.io.IOException

class Source<T>(val fetch: suspend (page: Int) -> Pair<List<T>, Boolean>)

class Cursor(val source: Int, val page: Int)

suspend fun <T> step(sources: List<Source<T>>, at: Cursor): Pair<List<T>, Cursor?> {
    val (items, more) = sources[at.source].fetch(at.page)
    val next = when {
        more -> Cursor(at.source, at.page + 1)
        at.source + 1 < sources.size -> Cursor(at.source + 1, 0)
        else -> null
    }
    return items to next
}

fun <T> lenient(source: Source<T>): Source<T> = Source { page ->
    try {
        source.fetch(page)
    } catch (e: IOException) {
        emptyList<T>() to false
    }
}

fun choose(set: Map<String, String>, id: String, value: String, combines: Boolean, sticky: Set<String> = emptySet()): Map<String, String> {
    val kept = if (combines) set - id else set.filterKeys { it in sticky && it != id }
    return if (value.isEmpty()) kept else kept + (id to value)
}
