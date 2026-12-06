package io.github.machtvapps.machtunes.books

import io.github.machtvapps.machtunes.R

class Genre(val name: String, val label: String = name)

class GenreGroup(val key: String, val titleRes: Int, val genres: List<Genre>, val row: List<String>)

object Genres {
    private fun plain(vararg names: String): List<Genre> = names.map { Genre(it) }

    private fun under(parent: String, vararg names: String): List<Genre> = names.map { Genre(it, "$parent: $it") }

    val groups: List<GenreGroup> = listOf(
        GenreGroup(
            "fiction",
            R.string.group_fiction,
            plain(
                "Action & Adventure Fiction",
                "Classics (Greek & Latin Antiquity)",
                "Asian Antiquity",
                "Crime & Mystery Fiction",
                "Detective Fiction",
                "Culture & Heritage Fiction",
                "Epistolary Fiction",
                "Erotica",
                "Travel Fiction",
                "Family Life",
                "Fantastic Fiction",
                "Myths, Legends & Fairy Tales",
                "Horror & Supernatural Fiction",
                "Gothic Fiction",
                "Science Fiction",
                "Fantasy Fiction",
                "Fictional Biographies & Memoirs",
                "General Fiction",
                "Historical Fiction",
                "Humorous Fiction",
                "Literary Fiction",
                "Nature & Animal Fiction",
                "Nautical & Marine Fiction",
                "Religious Fiction",
                "Christian Fiction",
                "Romance",
                "Sagas",
                "Satire",
                "Short Stories",
                "Sports Fiction",
                "Suspense, Espionage, Political & Thrillers",
                "War & Military Fiction",
                "Westerns"
            ),
            listOf("Literary Fiction", "Crime & Mystery Fiction", "Historical Fiction", "Science Fiction")
        ),
        GenreGroup(
            "nonfiction",
            R.string.group_nonfiction,
            plain("War & Military", "Animals", "Art, Design & Architecture", "Bibles") +
                under(
                    "Bibles",
                    "American Standard Version",
                    "World English Bible",
                    "King James Version",
                    "Weymouth New Testament",
                    "Douay-Rheims Version",
                    "Young's Literal Translation"
                ) +
                plain("Biography & Autobiography", "Memoirs", "Business & Economics", "Crafts & Hobbies", "Education", "Language learning") +
                plain("Essays & Short Works", "Family & Relationships", "Health & Fitness", "History") +
                under("History", "Antiquity", "Middle Ages/Middle History", "Early Modern", "Modern (19th C)", "Modern (20th C)") +
                plain("House & Home", "Cooking", "Gardening", "Humor", "Law", "Literary Collections", "Essays", "Short non-fiction", "Letters") +
                plain("Literary Criticism", "Mathematics", "Medical", "Music", "Nature", "Performing Arts", "Philosophy") +
                under("Philosophy", "Ancient", "Medieval", "Modern", "Contemporary", "Atheism & Agnosticism") +
                plain("Political Science", "Psychology", "Reference", "Religion") +
                plain("Christianity - Commentary", "Christianity - Biographies", "Christianity - Other", "Other religions", "Science") +
                under("Science", "Astronomy, Physics & Mechanics", "Chemistry", "Earth Sciences", "Life Sciences") +
                plain("Self-Help", "Social Science (Culture & Anthropology)", "Sports & Recreation", "Games", "Technology & Engineering") +
                plain("Transportation", "Travel & Geography", "Exploration", "True Crime", "Writing & Linguistics", "Periodicals & Magazines"),
            listOf("History", "Biography & Autobiography", "Science", "Philosophy")
        ),
        GenreGroup(
            "poetry",
            R.string.group_poetry,
            plain("Poetry", "Ballads", "Elegies & Odes", "Epics", "Free Verse", "Lyric", "Narratives", "Sonnets"),
            listOf("Poetry")
        ),
        GenreGroup(
            "plays",
            R.string.group_plays,
            plain("Plays", "Comedy", "Drama", "Tragedy", "Dramatic Readings"),
            listOf("Plays", "Dramatic Readings")
        ),
        GenreGroup(
            "children",
            R.string.group_children,
            plain("Children's Fiction") +
                under("Children's Fiction", "Action & Adventure", "Animals & Nature", "Family", "Historical", "School", "Short works") +
                plain("Children's Non-fiction") +
                under("Children's Non-fiction", "Arts", "Biography"),
            listOf("Children's Fiction", "Children's Non-fiction")
        )
    )

    fun group(key: String): GenreGroup? = groups.firstOrNull { it.key == key }
}
