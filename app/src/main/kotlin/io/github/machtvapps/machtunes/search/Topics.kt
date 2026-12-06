package io.github.machtvapps.machtunes.search

import java.util.Locale

class Topic(
    val name: String,
    val station: String? = null,
    val music: List<String> = emptyList(),
    val podcast: String? = null,
    val book: String? = null
)

object Topics {
    val all = listOf(
        Topic("News", station = "news", podcast = "News"),
        Topic("Talk", station = "talk"),
        Topic("Sports", station = "sports", podcast = "Sports", book = "Sports & Recreation"),
        Topic("Comedy", station = "comedy", podcast = "Comedy", book = "Humorous Fiction"),
        Topic("Pop", station = "pop", music = listOf("Pop")),
        Topic("Rock", station = "rock", music = listOf("Rock")),
        Topic("Indie", station = "indie", music = listOf("Indie", "Indie Rock")),
        Topic("Alternative", station = "alternative", music = listOf("Alternative", "Alternative Rock")),
        Topic("Metal", station = "metal", music = listOf("Metal", "Heavy Metal")),
        Topic("Hip Hop", station = "hiphop", music = listOf("Hip-Hop", "Hip Hop", "Rap")),
        Topic("R&B", station = "rnb", music = listOf("R&B", "RnB", "Rhythm & Blues")),
        Topic("Soul", station = "soul", music = listOf("Soul")),
        Topic("Dance & Electronic", station = "electronic", music = listOf("Electronic", "Electronica", "Dance")),
        Topic("Chill", station = "chillout", music = listOf("Chillout", "Ambient", "Lounge")),
        Topic("Jazz", station = "jazz", music = listOf("Jazz")),
        Topic("Blues", station = "blues", music = listOf("Blues")),
        Topic("Classical", station = "classical", music = listOf("Classical")),
        Topic("Country", station = "country", music = listOf("Country")),
        Topic("Folk", station = "folk", music = listOf("Folk")),
        Topic("Reggae", station = "reggae", music = listOf("Reggae")),
        Topic("World Music", station = "world music", music = listOf("World", "World Music")),
        Topic("Christian & Gospel", station = "christian", music = listOf("Gospel", "Christian"), podcast = "Christianity"),
        Topic("History", podcast = "History", book = "History"),
        Topic("Science", podcast = "Science", book = "Science"),
        Topic("Technology", podcast = "Technology", book = "Technology & Engineering"),
        Topic("True Crime", podcast = "True Crime", book = "True Crime"),
        Topic("Mystery & Crime", book = "Crime & Mystery Fiction"),
        Topic("Philosophy", podcast = "Philosophy", book = "Philosophy"),
        Topic("Health & Fitness", podcast = "Health & Fitness", book = "Health & Fitness"),
        Topic("Business", podcast = "Business", book = "Business & Economics"),
        Topic("Kids & Family", podcast = "Kids & Family")
    )

    fun named(name: String): Topic? = all.firstOrNull { it.name == name }

    fun musicGenre(topic: Topic, genres: List<String>): String? {
        val wanted = topic.music.map(::plain)
        return genres.firstOrNull { plain(it) in wanted }
    }

    private fun plain(name: String): String = name.lowercase(Locale.ROOT).filter { it.isLetterOrDigit() }
}
