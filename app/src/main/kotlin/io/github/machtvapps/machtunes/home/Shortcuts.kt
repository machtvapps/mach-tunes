package io.github.machtvapps.machtunes.home

class Timed<T>(val item: T, val at: Long)

const val SHORTCUTS = 8

fun <T> latest(timed: List<Timed<T>>, untimed: List<T>, key: (T) -> String, limit: Int): List<T> =
    fill(timed.sortedByDescending { it.at }.map { it.item }, untimed, key, limit)

fun <T> fill(first: List<T>, then: List<T>, key: (T) -> String, limit: Int): List<T> {
    val seen = HashSet<String>()
    return (first + then).filter { seen.add(key(it)) }.take(limit)
}

fun <T> unshown(items: List<T>, shown: Set<String>, key: (T) -> String): List<T> = items.filterNot { key(it) in shown }
