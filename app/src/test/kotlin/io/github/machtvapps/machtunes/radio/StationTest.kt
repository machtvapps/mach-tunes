package io.github.machtvapps.machtunes.radio

import org.json.JSONObject
import io.github.machtvapps.machtunes.library.Option
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StationTest {
    private fun json(vararg pairs: Pair<String, Any?>): JSONObject {
        val json = JSONObject()
        json.put("stationuuid", "595687e1-9fa0-49d7-8cb7-d6ed63f6d8b3")
        json.put("name", "Example FM")
        json.put("url", "http://example.org/listen.pls")
        json.put("url_resolved", "https://example.org/live.aac")
        json.put("favicon", "https://example.org/logo.png")
        json.put("hls", 0)
        json.put("lastcheckok", 1)
        pairs.forEach { (key, value) -> json.put(key, value) }
        return json
    }

    @Test
    fun readsAStation() {
        val station = Station.fromJson(json())!!
        assertEquals("595687e1-9fa0-49d7-8cb7-d6ed63f6d8b3", station.uuid)
        assertEquals("Example FM", station.name)
        assertEquals("https://example.org/live.aac", station.url)
        assertEquals("https://example.org/logo.png", station.favicon)
        assertFalse(station.hls)
    }

    @Test
    fun anEmptyFaviconIsNone() {
        assertNull(Station.fromJson(json("favicon" to ""))!!.favicon)
    }

    @Test
    fun anEmptyResolvedAddressFallsBackToTheStationAddress() {
        assertEquals("http://example.org/listen.pls", Station.fromJson(json("url_resolved" to ""))!!.url)
    }

    @Test
    fun aStationWithNoUsableAddressIsDropped() {
        assertNull(Station.fromJson(json("url_resolved" to "", "url" to "")))
        assertNull(Station.fromJson(json("url_resolved" to "mms://example.org/live", "url" to "")))
    }

    @Test
    fun aStationThatFailedItsLastCheckIsDropped() {
        assertNull(Station.fromJson(json("lastcheckok" to 0)))
    }

    @Test
    fun aStationWithNoNameOrIdIsDropped() {
        assertNull(Station.fromJson(json("name" to "  ")))
        assertNull(Station.fromJson(json("stationuuid" to "")))
    }

    @Test
    fun theHlsMarkIsRead() {
        assertTrue(Station.fromJson(json("hls" to 1))!!.hls)
    }

    @Test
    fun aListKeepsOrderAndDropsRepeatsAndBrokenStations() {
        val text = "[" + listOf(
            json("stationuuid" to "a", "name" to "A"),
            json("stationuuid" to "b", "name" to "B", "lastcheckok" to 0),
            json("stationuuid" to "a", "name" to "A again"),
            json("stationuuid" to "c", "name" to "C")
        ).joinToString(",") + "]"
        assertEquals(listOf("A", "C"), Station.parseList(text).map { it.name })
    }

    @Test
    fun theSecondLineIsTheFirstTwoTagsOrElseThePlace() {
        assertEquals("80s · National", Station.fromJson(json("tags" to "80s, national,pop,public radio", "state" to "London"))!!.detail)
        assertEquals("London", Station.fromJson(json("tags" to " , ", "state" to " London "))!!.detail)
        assertNull(Station.fromJson(json("tags" to "", "state" to ""))!!.detail)
        assertNull(Station.fromJson(json())!!.detail)
        assertEquals("Hits · Dab+", Station.fromJson(json("name" to "CAPITAL - No.1", "tags" to "capital,capital fm,hits,dab+"))!!.detail)
    }

    @Test
    fun onlyLanguagesWithACodeAreListedAndTheirNamesAreCapitalised() {
        val listed = RadioApi.languages(
            """[{"name":"english","iso_639":"en","stationcount":11500},{"name":"american english","iso_639":null,"stationcount":430},
                {"name":"german","iso_639":"de","stationcount":4018},{"name":"","iso_639":"xx","stationcount":3},{"name":"romania","stationcount":143}]"""
        )
        assertEquals(listOf("english", "german"), listed.map { it.key })
        assertEquals(listOf("English", "German"), listed.map { it.name })
        assertEquals(11500, listed[0].count)
    }

    @Test
    fun anEmptyFilterIsLeftOutOfARequest() {
        assertEquals(listOf("tag" to "jazz", "offset" to "0"), RadioApi.filters("tag" to "jazz", "countrycode" to "", "offset" to "0").toList())
    }

    @Test
    fun everyGenreIsListedOnceAndTheRowsComeFromTheList() {
        assertEquals(RadioGenres.all.size, RadioGenres.all.map { it.tag }.toSet().size)
        assertEquals(listOf("News", "Pop", "Rock", "Classical", "Jazz"), RadioGenres.rows.map { it.name })
    }

    @Test
    fun stationFiltersCombineAndUnsetOnesAreLeftOut() {
        assertEquals(
            listOf("countrycode" to "FR", "tag" to "jazz", "tagExact" to "true"),
            RadioApi.narrowed("", "FR", "jazz").toList()
        )
        assertEquals(listOf("name" to "fip"), RadioApi.narrowed("fip", "", "").toList())
        assertTrue(RadioApi.narrowed("", "", "").isEmpty())
    }

    @Test
    fun aLanguageMatchesOnlyAsAWholeWord() {
        assertTrue(RadioApi.speaks("british english,english", "english"))
        assertTrue(RadioApi.speaks("English, Malay", "malay"))
        assertTrue(!RadioApi.speaks("malayalam", "malay"))
        assertTrue(!RadioApi.speaks("", "english"))
        assertTrue(RadioApi.speaks("", ""))
    }

    @Test
    fun aMinimumQualityKeepsStationsThatGiveNoBitrate() {
        assertTrue(RadioApi.meets(0, 128))
        assertTrue(RadioApi.meets(128, 128))
        assertTrue(!RadioApi.meets(96, 128))
    }

    @Test
    fun filteredStationsStillReportHowManyTheDirectorySent() {
        val found = RadioApi.kept(
            """[{"stationuuid":"a","name":"A","url":"http://a","language":"malayalam","bitrate":128},
                {"stationuuid":"b","name":"B","url":"http://b","language":"english,malay","bitrate":0},
                {"stationuuid":"c","name":"C","url":"http://c","language":"malay","bitrate":32}]""",
            "malay",
            64
        )
        assertEquals(listOf("b"), found.stations.map { it.uuid })
        assertEquals(3, found.raw)
    }

    @Test
    fun favouriteFiltersAreKeptInOrderAndListedFirst() {
        val jazz = Narrow(Narrows.GENRE, "jazz", "Jazz")
        val france = Narrow(Narrows.COUNTRY, "FR", "France")
        val held = Narrows.changed(Narrows.changed(emptyList(), jazz, true), france, true)
        val read = Narrows.parse(Narrows.pack(held))
        assertEquals(listOf("jazz" to "Jazz", "FR" to "France"), read.map { it.key to it.name })
        assertEquals(listOf("FR"), Narrows.changed(read, jazz, false).map { it.key })
        assertEquals(2, Narrows.changed(read, jazz, true).size)
        assertTrue(Narrows.parse(null).isEmpty())
        assertTrue(Narrows.parse("not json").isEmpty())
        val options = listOf("AU", "DE", "FR", "GB").map { Option(it, it, 1) }
        assertEquals(listOf("GB", "DE", "AU", "FR"), Narrows.first(options, listOf("GB", "DE")).map { it.key })
    }

    @Test
    fun readsCountryCodecAndBitrate() {
        val station = Station.fromJson(
            json("country" to "The United Kingdom Of Great Britain And Northern Ireland", "countrycode" to "GB", "codec" to "AAC+", "bitrate" to 101)
        )!!
        assertEquals(java.util.Locale.Builder().setRegion("GB").build().displayCountry, station.country)
        assertEquals("AAC+", station.codec)
        assertEquals(101, station.bitrate)
    }

    @Test
    fun aStationWithoutCountryOrCodecHasNone() {
        val station = Station.fromJson(json())!!
        assertNull(station.country)
        assertNull(station.codec)
        assertEquals(0, station.bitrate)
    }

    @Test
    fun stationsAreLookedUpByTheirIdsInOneRequest() {
        assertEquals("/json/stations/byuuid?uuids=a1,b2", RadioApi.byUuidPath(listOf("a1", "b2")))
    }
}
