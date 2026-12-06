package io.github.machtvapps.machtunes.podcast

import java.io.IOException
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class GpodderSyncTest {
    private class FakeStore : SyncStore {
        override var merged = false
        override var subscriptionsSince = 0L
        override var playsSince = 0L
        val feeds = LinkedHashSet<String>()
        val changes = ArrayList<Change>()
        val plays = ArrayList<Play>()
        val episodes = HashMap<Pair<String, String>, Long>()
        val positions = HashMap<Pair<String, String>, Pair<Long, Boolean>>()

        override fun subscriptions(): List<String> = feeds.toList()
        override fun subscribe(show: Show) {
            feeds.add(show.feed)
        }
        override fun unsubscribe(feed: String) {
            feeds.remove(feed)
        }
        override fun renameFeed(from: String, to: String) {
            if (feeds.remove(from)) feeds.add(to)
        }
        override fun pendingChanges(): List<Change> = changes.toList()
        override fun clearChanges(count: Int) {
            repeat(count) { changes.removeAt(0) }
        }
        override fun pendingPlays(): List<Play> = plays.toList()
        override fun clearPlays(plays: List<Play>) {
            this.plays.removeAll(plays)
        }
        override fun playedAt(feed: String, audio: String): Long? = episodes[feed to audio]
        override fun setPosition(feed: String, audio: String, positionMs: Long, finished: Boolean, atMs: Long) {
            positions[feed to audio] = positionMs to finished
            episodes[feed to audio] = atMs
        }
        val held = LinkedHashMap<Pair<String, String>, Play>()
        override fun holdPlay(play: Play) {
            val known = held[play.feed to play.audio]
            if (known == null || play.atMs > known.atMs) held[play.feed to play.audio] = play
        }
        override fun heldPlays(): List<Play> = held.values.toList()
        override fun dropHeld(plays: List<Play>) {
            plays.forEach { held.remove(it.feed to it.audio) }
        }
    }

    private class FakeCalls : GpodderCalls {
        var remote = listOf<Show>()
        var changes = RemoteChanges(emptyList(), emptyList(), 0)
        var remotePlays = RemotePlays(emptyList(), 0)
        var renamed = listOf<Pair<String, String>>()
        var uploadTimestamp = 100L
        var fail = false
        val uploads = ArrayList<Pair<List<String>, List<String>>>()
        val uploadedPlays = ArrayList<Play>()
        val sinceAsked = ArrayList<Long>()

        private fun check() {
            if (fail) throw IOException("The server is not answering")
        }
        override fun allSubscriptions(): List<Show> {
            check()
            return remote
        }
        override fun changes(since: Long): RemoteChanges {
            check()
            sinceAsked.add(since)
            return changes
        }
        override fun upload(add: List<String>, remove: List<String>): UploadResult {
            check()
            uploads.add(add to remove)
            return UploadResult(uploadTimestamp, renamed)
        }
        override fun plays(since: Long): RemotePlays {
            check()
            return remotePlays
        }
        override fun uploadPlays(plays: List<Play>) {
            check()
            uploadedPlays.addAll(plays)
        }
    }

    private fun show(feed: String) = Show(feed, feed, null, null)

    @Test
    fun theFirstConnectionMergesBothWays() {
        val store = FakeStore()
        store.feeds.addAll(listOf("here", "both"))
        val calls = FakeCalls()
        calls.remote = listOf(show("both"), show("there"))
        GpodderSync(store, calls).run()
        assertEquals(setOf("here", "both", "there"), store.feeds)
        assertEquals(listOf(listOf("here") to emptyList<String>()), calls.uploads)
        assertTrue(store.merged)
        assertEquals(100L, store.subscriptionsSince)
    }

    @Test
    fun aRemoteRemoveUnsubscribesHereAndARemoteAddSubscribes() {
        val store = FakeStore()
        store.merged = true
        store.subscriptionsSince = 100
        store.feeds.addAll(listOf("keep", "drop"))
        val calls = FakeCalls()
        calls.changes = RemoteChanges(listOf("new"), listOf("drop"), 200)
        GpodderSync(store, calls).run()
        assertEquals(setOf("keep", "new"), store.feeds)
        assertEquals(listOf(100L), calls.sinceAsked)
        assertEquals(200L, store.subscriptionsSince)
        assertTrue(calls.uploads.isEmpty())
    }

    @Test
    fun localChangesAreUploadedAndThenForgotten() {
        val store = FakeStore()
        store.merged = true
        store.feeds.add("added")
        store.changes.addAll(listOf(Change("added", true), Change("removed", false)))
        val calls = FakeCalls()
        GpodderSync(store, calls).run()
        assertEquals(listOf(listOf("added") to listOf("removed")), calls.uploads)
        assertTrue(store.changes.isEmpty())
    }

    @Test
    fun theSameFeedIsNeverSentAsBothAddedAndRemoved() {
        val (add, remove) = GpodderSync.compress(
            listOf(Change("a", true), Change("a", false), Change("b", false), Change("b", true), Change("c", true))
        )
        assertEquals(listOf("b", "c"), add)
        assertEquals(listOf("a"), remove)
    }

    @Test
    fun addressesTheServerRewroteAreAppliedHere() {
        val store = FakeStore()
        store.merged = true
        store.feeds.add("http://example.org/feed ")
        store.changes.add(Change("http://example.org/feed ", true))
        val calls = FakeCalls()
        calls.renamed = listOf("http://example.org/feed " to "http://example.org/feed")
        GpodderSync(store, calls).run()
        assertEquals(setOf("http://example.org/feed"), store.feeds)
    }

    @Test
    fun aNewerRemotePositionMovesTheResumePointAndAnOlderOneDoesNot() {
        val store = FakeStore()
        store.merged = true
        store.feeds.add("feed")
        store.episodes["feed" to "newer.mp3"] = 1_000
        store.episodes["feed" to "older.mp3"] = 5_000
        val calls = FakeCalls()
        calls.remotePlays = RemotePlays(
            listOf(
                Play("feed", "newer.mp3", 120, 600, 2_000),
                Play("feed", "older.mp3", 300, 600, 4_000),
                Play("feed", "unknown.mp3", 10, 600, 9_000)
            ),
            77
        )
        GpodderSync(store, calls).run()
        assertEquals(mapOf(("feed" to "newer.mp3") to (120_000L to false)), store.positions)
        assertEquals(listOf(Play("feed", "unknown.mp3", 10, 600, 9_000)), store.heldPlays())
        assertEquals(77L, store.playsSince)
    }

    private fun syncedWithPlays(vararg plays: Play): FakeStore {
        val store = FakeStore()
        store.merged = true
        store.feeds.add("feed")
        val calls = FakeCalls()
        calls.remotePlays = RemotePlays(plays.toList(), 5)
        GpodderSync(store, calls).run()
        return store
    }

    @Test
    fun aPositionForASubscribedFeedIsHeldUntilItsEpisodeArrives() {
        val store = syncedWithPlays(Play("feed", "new.mp3", 300, 600, 9_000))
        assertTrue(store.positions.isEmpty())
        store.episodes["feed" to "new.mp3"] = 0
        assertTrue(applyHeld(store))
        assertEquals(mapOf(("feed" to "new.mp3") to (300_000L to false)), store.positions)
        assertTrue(store.heldPlays().isEmpty())
    }

    @Test
    fun aPositionForAFeedNotSubscribedIsNotHeld() {
        val store = syncedWithPlays(Play("other", "x.mp3", 300, 600, 9_000))
        assertTrue(store.heldPlays().isEmpty())
    }

    @Test
    fun aHeldPositionIsDroppedOnceItsFeedIsUnsubscribed() {
        val store = syncedWithPlays(Play("feed", "new.mp3", 300, 600, 9_000))
        store.feeds.remove("feed")
        store.episodes["feed" to "new.mp3"] = 0
        assertFalse(applyHeld(store))
        assertTrue(store.positions.isEmpty())
        assertTrue(store.heldPlays().isEmpty())
    }

    @Test
    fun aHeldPositionOlderThanTheLocalOneIsDropped() {
        val store = syncedWithPlays(Play("feed", "new.mp3", 300, 600, 9_000))
        store.episodes["feed" to "new.mp3"] = 10_000
        assertFalse(applyHeld(store))
        assertTrue(store.positions.isEmpty())
        assertTrue(store.heldPlays().isEmpty())
    }

    @Test
    fun aHeldPositionWhoseEpisodeIsStillMissingStaysHeld() {
        val store = syncedWithPlays(Play("feed", "new.mp3", 300, 600, 9_000))
        assertFalse(applyHeld(store))
        assertEquals(1, store.heldPlays().size)
    }

    @Test
    fun anOlderPlayDoesNotReplaceANewerHeldOne() {
        val store = syncedWithPlays(Play("feed", "new.mp3", 300, 600, 9_000), Play("feed", "new.mp3", 100, 600, 8_000))
        assertEquals(listOf(Play("feed", "new.mp3", 300, 600, 9_000)), store.heldPlays())
    }

    @Test
    fun runReportsWhetherAnythingChanged() {
        val quiet = FakeStore()
        quiet.merged = true
        assertFalse(GpodderSync(quiet, FakeCalls()).run())
        val busy = FakeStore()
        busy.merged = true
        val calls = FakeCalls()
        calls.changes = RemoteChanges(listOf("added"), emptyList(), 3)
        assertTrue(GpodderSync(busy, calls).run())
    }

    @Test
    fun aRemotePositionAtTheEndMarksTheEpisodeFinished() {
        val store = FakeStore()
        store.merged = true
        store.episodes["feed" to "a.mp3"] = 0
        val calls = FakeCalls()
        calls.remotePlays = RemotePlays(listOf(Play("feed", "a.mp3", 600, 600, 10)), 1)
        GpodderSync(store, calls).run()
        assertEquals(600_000L to true, store.positions["feed" to "a.mp3"])
    }

    @Test
    fun localPositionsAreUploadedAndThenForgotten() {
        val store = FakeStore()
        store.merged = true
        val play = Play("feed", "a.mp3", 600, 600, 10)
        store.plays.add(play)
        val calls = FakeCalls()
        GpodderSync(store, calls).run()
        assertEquals(listOf(play), calls.uploadedPlays)
        assertTrue(store.plays.isEmpty())
    }

    @Test
    fun aFailedCallChangesNothing() {
        val store = FakeStore()
        store.merged = true
        store.subscriptionsSince = 100
        store.feeds.add("keep")
        store.changes.add(Change("keep", true))
        store.plays.add(Play("feed", "a.mp3", 5, 600, 10))
        val calls = FakeCalls()
        calls.fail = true
        try {
            GpodderSync(store, calls).run()
            fail("expected a failure")
        } catch (e: IOException) {
            assertEquals("The server is not answering", e.message)
        }
        assertEquals(setOf("keep"), store.feeds)
        assertEquals(1, store.changes.size)
        assertEquals(1, store.plays.size)
        assertEquals(100L, store.subscriptionsSince)
        assertFalse(store.positions.isNotEmpty())
    }

    @Test
    fun readsAndWritesTheDocumentedShapes() {
        val changes = GpodderJson.changes("{\"add\": [\"http://example.com/feed.rss\"], \"remove\": [\"http://example.net/foo.xml\"], \"timestamp\": 12347}")
        assertEquals(listOf("http://example.com/feed.rss"), changes.add)
        assertEquals(listOf("http://example.net/foo.xml"), changes.remove)
        assertEquals(12347L, changes.timestamp)

        val upload = GpodderJson.uploadResult(
            "{\"timestamp\": 1337, \"update_urls\": [[\"http://example.org/podcast.rss \", \"http://example.org/podcast.rss\"], [\"ftp://x\", \"\"]]}"
        )
        assertEquals(1337L, upload.timestamp)
        assertEquals(listOf("http://example.org/podcast.rss " to "http://example.org/podcast.rss"), upload.renamed)

        val body = JSONObject(GpodderJson.uploadBody(listOf("a"), listOf("b")))
        assertEquals("a", body.getJSONArray("add").getString(0))
        assertEquals("b", body.getJSONArray("remove").getString(0))

        val plays = GpodderJson.plays(
            "{\"actions\": [" +
                "{\"podcast\": \"http://example.org/podcast.php\", \"episode\": \"http://ftp.example.org/foo.ogg\", \"action\": \"play\", " +
                "\"started\": 15, \"position\": 120, \"total\": 500, \"timestamp\": \"2009-12-12T09:00:00\"}," +
                "{\"podcast\": \"http://example.com/feed.rss\", \"episode\": \"http://example.com/files/s01e20.mp3\", \"action\": \"download\", " +
                "\"timestamp\": \"2009-12-12T09:00:00\"}], \"timestamp\": 12345}"
        )
        assertEquals(12345L, plays.timestamp)
        assertEquals(listOf(Play("http://example.org/podcast.php", "http://ftp.example.org/foo.ogg", 120, 500, 1260608400000)), plays.plays)

        val sent = JSONArray(GpodderJson.playsBody(listOf(Play("feed", "a.mp3", 600, 600, 1260608400000), Play("feed", "b.mp3", 30, 0, 0)), "machtunes-1"))
        val first = sent.getJSONObject(0)
        assertEquals("play", first.getString("action"))
        assertEquals("machtunes-1", first.getString("device"))
        assertEquals("2009-12-12T09:00:00Z", first.getString("timestamp"))
        assertEquals(600L, first.getLong("position"))
        assertEquals(600L, first.getLong("total"))
        assertFalse(sent.getJSONObject(1).has("total"))
        assertFalse(sent.getJSONObject(1).has("started"))
    }

    @Test
    fun readsTimesWithAndWithoutTheZone() {
        assertEquals(1260608400000, GpodderJson.time("2009-12-12T09:00:00"))
        assertEquals(1260608400000, GpodderJson.time("2009-12-12T09:00:00Z"))
        assertEquals(0L, GpodderJson.time("yesterday"))
    }
}
