package io.github.machtvapps.machtunes.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CategoryTest {
    private val names = listOf(
        "Action & Adventure Fiction", "Classics (Greek & Latin Antiquity)", "Crime & Mystery Fiction", "Detective Fiction",
        "Epistolary Fiction", "Erotica", "Travel Fiction", "Family Life", "Fantastic Fiction", "Myths, Legends & Fairy Tales",
        "Horror & Supernatural Fiction", "Gothic Fiction", "Science Fiction", "Fantasy Fiction", "Jazz", "Rock", "News",
        "Comedy", "True Crime", "History", "Technology", "Society & Culture"
    )

    @Test
    fun aNameAlwaysGetsTheSameColour() {
        for (name in names) assertEquals(categoryColor(name), categoryColor(name))
    }

    @Test
    fun whiteTextMeetsFourAndAHalfToOneOnEveryColour() {
        for (name in names) assertTrue(name, contrastRatio(0xFFFFFFFF.toInt(), categoryColor(name)) >= 4.5f)
    }

    @Test
    fun coloursAreOpaqueAndVaryAcrossNames() {
        val colours = names.map { categoryColor(it) }
        assertTrue(colours.all { it ushr 24 == 0xFF })
        assertTrue(colours.toSet().size >= names.size - 2)
    }
}
