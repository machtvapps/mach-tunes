package io.github.machtvapps.machtunes.home

import android.content.Intent
import android.media.tv.TvContract
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.machtvapps.machtunes.music.Music
import io.github.machtvapps.machtunes.music.Subsonic
import io.github.machtvapps.machtunes.ui.Look
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PublishedChannelsTest {
    private val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext
    private val resolver = app.contentResolver

    private fun channels(): Map<String, Long> {
        val columns = arrayOf(TvContract.Channels._ID, TvContract.Channels.COLUMN_INTERNAL_PROVIDER_ID)
        val found = LinkedHashMap<String, Long>()
        resolver.query(TvContract.Channels.CONTENT_URI, columns, null, null, null)!!.use { cursor ->
            while (cursor.moveToNext()) found[cursor.getString(1)] = cursor.getLong(0)
        }
        return found
    }

    private fun published(channelId: Long): List<Pair<String, String>> {
        val columns = arrayOf(TvContract.PreviewPrograms.COLUMN_INTENT_URI, TvContract.PreviewPrograms.COLUMN_POSTER_ART_URI, TvContract.PreviewPrograms.COLUMN_WEIGHT)
        val rows = mutableListOf<Triple<String, String, Int>>()
        resolver.query(TvContract.buildPreviewProgramsUriForChannel(channelId), columns, null, null, null)!!.use { cursor ->
            while (cursor.moveToNext()) rows += Triple(cursor.getString(0), cursor.getString(1), cursor.getInt(2))
        }
        return rows.sortedByDescending { it.third }.map { (intentUri, poster) ->
            Intent.parseUri(intentUri, Intent.URI_INTENT_SCHEME).getStringExtra(CardLink.EXTRA).orEmpty() to poster
        }
    }

    private fun expected(channel: HomeChannel): List<Pair<String, String>> {
        val posters = Posters(HomeChannels.authority(app), Music.server(app)?.let { Subsonic.address(it.address) })
        return channelPrograms(channel, HomeChannels.sources(app), Look.hidden, posters).map { it.link to it.poster }
    }

    @Test
    fun homeScreenRowsMatchTheApp() {
        HomeChannels.localChanged(app)
        HomeChannel.entries.forEach { channel ->
            var rows = emptyList<Pair<String, String>>()
            val deadline = System.currentTimeMillis() + 10_000
            do {
                rows = channels()[channel.key]?.let(::published).orEmpty()
                if (rows == expected(channel)) break
                Thread.sleep(250)
            } while (System.currentTimeMillis() < deadline)
            assertEquals(expected(channel), rows)
        }
        assertEquals(HomeChannel.entries.map { it.key }.toSet(), channels().keys)
    }
}
