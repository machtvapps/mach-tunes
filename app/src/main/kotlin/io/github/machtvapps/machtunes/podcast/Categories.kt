package io.github.machtvapps.machtunes.podcast

import io.github.machtvapps.machtunes.library.Option

object Categories {
    val APPLE = listOf(
        "Arts", "Business", "Comedy", "Education", "Fiction", "Government", "History", "Health & Fitness", "Kids & Family", "Leisure",
        "Music", "News", "Religion & Spirituality", "Science", "Society & Culture", "Sports", "Technology", "True Crime", "TV & Film"
    )

    fun browse(subscribed: List<Show>): List<Option> = options(subscribed, APPLE)

    fun options(subscribed: List<Show>, listed: List<String>): List<Option> {
        val counts = LinkedHashMap<String, Int>()
        for (show in subscribed) for (category in show.categories) counts[category] = (counts[category] ?: 0) + 1
        val own = counts.entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .map { Option(it.key, it.key, it.value) }
        val known = own.map { it.key.lowercase() }.toSet()
        return own + listed.filter { it.lowercase() !in known }.map { Option(it, it, 0) }
    }

    fun shows(subscribed: List<Show>, trending: List<Show>, category: String): List<Show> {
        val own = subscribed.filter { show -> show.categories.any { it.equals(category, ignoreCase = true) } }
        val feeds = own.map { it.feed }.toSet()
        return own + trending.filter { it.feed !in feeds }
    }
}
