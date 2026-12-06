package io.github.machtvapps.machtunes.podcast

import io.github.machtvapps.machtunes.library.Option

object AppleGenres {
    private val published: List<Pair<String, List<String>>> = listOf(
        "Arts" to listOf("Books", "Design", "Fashion & Beauty", "Food", "Performing Arts", "Visual Arts"),
        "Business" to listOf("Careers", "Entrepreneurship", "Investing", "Management", "Marketing", "Non-Profit"),
        "Comedy" to listOf("Comedy Interviews", "Improv", "Stand-Up"),
        "Education" to listOf("Courses", "How To", "Language Learning", "Self-Improvement"),
        "Fiction" to listOf("Comedy Fiction", "Drama", "Science Fiction"),
        "Government" to emptyList(),
        "Health & Fitness" to listOf("Alternative Health", "Fitness", "Medicine", "Mental Health", "Nutrition", "Sexuality"),
        "History" to emptyList(),
        "Kids & Family" to listOf("Education for Kids", "Parenting", "Pets & Animals", "Stories for Kids"),
        "Leisure" to listOf("Animation & Manga", "Automotive", "Aviation", "Crafts", "Games", "Hobbies", "Home & Garden", "Video Games"),
        "Music" to listOf("Music Commentary", "Music History", "Music Interviews"),
        "News" to listOf("Business News", "Daily News", "Entertainment News", "News Commentary", "Politics", "Sports News", "Tech News"),
        "Religion & Spirituality" to listOf("Buddhism", "Christianity", "Hinduism", "Islam", "Judaism", "Religion", "Spirituality"),
        "Science" to listOf(
            "Astronomy", "Chemistry", "Earth Sciences", "Life Sciences", "Mathematics", "Natural Sciences", "Nature", "Physics", "Social Sciences"
        ),
        "Society & Culture" to listOf("Documentary", "Personal Journals", "Philosophy", "Places & Travel", "Relationships"),
        "Sports" to listOf(
            "Baseball", "Basketball", "Cricket", "Fantasy Sports", "American Football", "Golf", "Hockey", "Rugby", "Running",
            "Football (Soccer)", "Swimming", "Tennis", "Volleyball", "Wilderness", "Wrestling"
        ),
        "Technology" to emptyList(),
        "True Crime" to emptyList(),
        "TV & Film" to listOf("After Shows", "Film History", "Film Interviews", "Film Reviews", "TV Reviews")
    )

    private val feedNames = mapOf("American Football" to "Football", "Football (Soccer)" to "Soccer")

    val all: List<Option> = published.flatMap { (parent, children) ->
        listOf(Option(parent, parent, 0)) + children.map { Option(feedNames[it] ?: it, "$parent: $it", 0) }
    }
}
