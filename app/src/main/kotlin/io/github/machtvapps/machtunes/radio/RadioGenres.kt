package io.github.machtvapps.machtunes.radio

class RadioGenre(val tag: String, val name: String)

object RadioGenres {
    val all: List<RadioGenre> = listOf(
        RadioGenre("news", "News"),
        RadioGenre("talk", "Talk"),
        RadioGenre("sports", "Sports"),
        RadioGenre("comedy", "Comedy"),
        RadioGenre("culture", "Culture"),
        RadioGenre("pop", "Pop"),
        RadioGenre("top 40", "Top 40"),
        RadioGenre("rock", "Rock"),
        RadioGenre("classic rock", "Classic Rock"),
        RadioGenre("alternative", "Alternative"),
        RadioGenre("indie", "Indie"),
        RadioGenre("metal", "Metal"),
        RadioGenre("classical", "Classical"),
        RadioGenre("jazz", "Jazz"),
        RadioGenre("blues", "Blues"),
        RadioGenre("soul", "Soul"),
        RadioGenre("funk", "Funk"),
        RadioGenre("disco", "Disco"),
        RadioGenre("hiphop", "Hip Hop"),
        RadioGenre("rnb", "R&B"),
        RadioGenre("reggae", "Reggae"),
        RadioGenre("dance", "Dance"),
        RadioGenre("house", "House"),
        RadioGenre("techno", "Techno"),
        RadioGenre("trance", "Trance"),
        RadioGenre("electronic", "Electronic"),
        RadioGenre("ambient", "Ambient"),
        RadioGenre("chillout", "Chillout"),
        RadioGenre("easy listening", "Easy Listening"),
        RadioGenre("oldies", "Oldies"),
        RadioGenre("70s", "70s"),
        RadioGenre("80s", "80s"),
        RadioGenre("90s", "90s"),
        RadioGenre("country", "Country"),
        RadioGenre("folk", "Folk"),
        RadioGenre("world music", "World Music"),
        RadioGenre("christian", "Christian"),
        RadioGenre("gospel", "Gospel")
    )

    val rows: List<RadioGenre> = listOf("news", "pop", "rock", "classical", "jazz").map { tag -> all.first { it.tag == tag } }
}
