package io.github.machtvapps.machtunes.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class InitialsTest {
    @Test
    fun aLeadingAcronymOrNumberIsShownWholeAndAnythingElseAsOneLetter() {
        assertEquals("BBC", Initials.of("BBC World Service"))
        assertEquals("LBC", Initials.of("  LBC Radio "))
        assertEquals("TMM", Initials.of("TMM 2"))
        assertEquals("80s", Initials.of("80s Rhythm"))
        assertEquals("95.8", Initials.of("95.8 Capital"))
        assertEquals("JAZZ", Initials.of("JAZZ FM"))
        assertEquals("T", Initials.of("talkSPORT"))
        assertEquals("H", Initials.of("Heart 80s"))
        assertEquals("R", Initials.of("RadioX UK"))
        assertEquals("C", Initials.of("CAPITAL - The UK's No.1"))
        assertEquals("B", Initials.of("(box) UK"))
        assertEquals("É", Initials.of("école de musique"))
        assertEquals("孙武", Initials.of("孙武"))
        assertEquals("A", Initials.of("A Tale of Two Cities"))
        assertEquals("-", Initials.of(" - "))
        assertEquals("", Initials.of(""))
    }

    @Test
    fun longerInitialsAreDrawnSmaller() {
        assertEquals(listOf(1f, .8f, .7f, .55f), listOf("T", "R1", "BBC", "JAZZ").map { Initials.scale(it) })
    }

    @Test
    fun anItemKeepsItsDeepPlate() {
        assertEquals(Initials.plate("LBC Radio"), Initials.plate(" lbc radio"))
        assertEquals(0xFF3F5378.toInt(), Initials.plate("LBC Radio"))
    }

    @Test
    fun aSearchableMenuKeepsItsFixedItemsAndThoseMatchingTheText() {
        fun item(label: String, fixed: Boolean = false) = PanelItem(label, fixed = fixed) { }
        val page = PanelPage("Countries", listOf(item("Any", true), item("France"), item("United Kingdom"), item("United States")), searchable = true)
        assertEquals(listOf("Any", "United Kingdom", "United States"), page.shown("unit").map { it.label })
        assertEquals(listOf("Any", "France"), page.shown("RAN").map { it.label })
        assertEquals(4, page.shown("").size)
        assertEquals(listOf("Any"), page.shown("zzz").map { it.label })
        assertEquals(2, PanelPage("Speed", listOf(item("1.0"), item("2.0"))).shown("1").size)
    }
}
