package io.github.machtvapps.machtunes.music

import android.content.Context
import android.content.Intent
import io.github.machtvapps.machtunes.R
import io.github.machtvapps.machtunes.home.HomeChannels
import io.github.machtvapps.machtunes.library.Entry
import io.github.machtvapps.machtunes.library.Shape
import io.github.machtvapps.machtunes.net.Http
import io.github.machtvapps.machtunes.nowplaying.NowPlayingActivity
import io.github.machtvapps.machtunes.playback.Playback
import io.github.machtvapps.machtunes.store.Secrets
import io.github.machtvapps.machtunes.ui.CardListener
import io.github.machtvapps.machtunes.ui.MachActivity
import io.github.machtvapps.machtunes.ui.PanelForm
import io.github.machtvapps.machtunes.ui.PanelItem
import io.github.machtvapps.machtunes.ui.PanelPage
import java.io.IOException
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap
import kotlin.concurrent.thread

object Music {
    private const val PREFS = "machtunes_music"
    private var loaded = false
    private var server: MusicServer? = null
    private var client: Subsonic? = null

    @Synchronized
    fun server(context: Context): MusicServer? {
        if (!loaded) {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            server = prefs.getString("address", null)?.let { address ->
                MusicServer(
                    address,
                    prefs.getString("user", "").orEmpty(),
                    Secrets.open(prefs.getString("password", null)),
                    Secrets.open(prefs.getString("api_key", null)),
                    Auth.valueOf(prefs.getString("auth", null) ?: Auth.TOKEN.name)
                )
            }
            loaded = true
        }
        return server
    }

    fun connect(context: Context, address: String, user: String, password: String, apiKey: String) {
        val tidy = Subsonic.address(address)
        val auth = Subsonic.connect(tidy, user, password, apiKey, salt()) { Http.text(it) }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("address", tidy)
            .putString("user", user)
            .putString("password", Secrets.seal(password))
            .putString("api_key", Secrets.seal(apiKey))
            .putString("auth", auth.name)
            .remove("folder")
            .apply()
        forget()
        HomeChannels.musicChanged(context)
    }

    fun removeServer(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply()
        forget()
        HomeChannels.musicChanged(context)
    }

    @Synchronized
    fun forget() {
        loaded = false
        server = null
        client = null
    }

    @Synchronized
    fun client(context: Context): Subsonic {
        client?.let { return it }
        val app = context.applicationContext
        val made = Subsonic(
            server(context) ?: throw IOException("No music server is set"),
            salt(),
            MusicSettings.quality(context),
            MusicSettings.folder(context),
            { HomeChannels.musicChanged(app) }
        ) { Http.text(it) }
        client = made
        return made
    }

    private fun salt(): String {
        val bytes = ByteArray(8)
        SecureRandom().nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }
}

class MusicCards(private val activity: MachActivity, private val onChanged: () -> Unit) : CardListener {
    private val albums = ConcurrentHashMap<String, Album>()
    private val artists = ConcurrentHashMap<String, Artist>()
    private val playlists = ConcurrentHashMap<String, Playlist>()

    @Volatile
    private var tracks: List<Track> = emptyList()

    fun albums(found: List<Album>): List<Entry> = found.map {
        albums[it.id] = it
        Entry(ALBUM + it.id, it.name, it.art, subtitle = it.artist)
    }

    fun artists(found: List<Artist>): List<Entry> = found.map {
        artists[it.id] = it
        Entry(ARTIST + it.id, it.name, it.art, shape = Shape.ROUND)
    }

    fun playlists(found: List<Playlist>): List<Entry> = found.map {
        playlists[it.id] = it
        Entry(PLAYLIST + it.id, it.name, it.art)
    }

    fun tracks(found: List<Track>): List<Entry> {
        tracks = found
        return found.map { Entry(TRACK + it.id, it.title, it.art, subtitle = it.artist) }
    }

    override fun onCardClicked(entry: Entry) {
        val id = entry.id.substringAfter(':')
        when {
            entry.id.startsWith(ALBUM) -> albums[id]?.let { AlbumActivity.start(activity, AlbumActivity.ALBUM, it.id, it.name, it.art) }
            entry.id.startsWith(PLAYLIST) ->
                playlists[id]?.let { AlbumActivity.start(activity, AlbumActivity.PLAYLIST, it.id, it.name, it.art) }
            entry.id.startsWith(ARTIST) -> artists[id]?.let { ArtistActivity.start(activity, it.id, it.name, it.art) }
            else -> {
                val found = tracks
                val index = found.indexOfFirst { it.id == id }
                if (index >= 0) play(activity, found, index, false)
            }
        }
    }

    override fun onCardMenu(entry: Entry) {
        val id = entry.id.substringAfter(':')
        when {
            entry.id.startsWith(ALBUM) -> albums[id]?.let { album ->
                menu(album.name, album.starred, { it.setStarred(album, !album.starred) }, rated = Rated(album.id, album.rating) { albums[id] = album.copy(rating = it) }) {
                    albums[id] = album.copy(starred = !album.starred)
                }
            }
            entry.id.startsWith(ARTIST) -> artists[id]?.let { artist ->
                menu(artist.name, artist.starred, { it.setStarred(artist, !artist.starred) }) {
                    artists[id] = artist.copy(starred = !artist.starred)
                }
            }
            entry.id.startsWith(TRACK) -> tracks.firstOrNull { it.id == id }?.let { track ->
                menu(track.title, track.starred, { it.setStarred(track, !track.starred) }, track, Rated(track.id, track.rating) { rating ->
                    tracks = tracks.map { if (it.id == id) it.copy(rating = rating) else it }
                }) {
                    tracks = tracks.map { if (it.id == id) it.copy(starred = !track.starred) else it }
                }
            }
        }
    }

    private class Rated(val id: String, val current: Int, val changed: (Int) -> Unit)

    private fun ratePage(title: String, rated: Rated): PanelPage =
        PanelPage(activity.getString(R.string.menu_rate), (STARS downTo 0).map { stars ->
            PanelItem(if (stars == 0) activity.getString(R.string.rating_none) else "\u2605".repeat(stars), checked = { rated.current == stars }) { panel ->
                thread {
                    val problem = try {
                        Music.client(activity).setRating(rated.id, stars)
                        null
                    } catch (e: IOException) {
                        e.message ?: e.javaClass.simpleName
                    }
                    activity.runOnUiThread {
                        if (activity.isDestroyed) return@runOnUiThread
                        if (problem == null) {
                            rated.changed(stars)
                            activity.closePanelThen(onChanged)
                        } else {
                            panel.push(PanelPage(title, text = activity.getString(R.string.music_failed, problem)))
                        }
                    }
                }
            }
        })

    private fun menu(title: String, starred: Boolean, send: (Subsonic) -> Unit, track: Track? = null, rated: Rated? = null, done: () -> Unit) {
        val label = activity.getString(if (starred) R.string.menu_unfavourite else R.string.menu_favourite)
        val add = track?.let { song -> PanelItem(activity.getString(R.string.menu_add_playlist)) { panel -> panel.push(playlistPage(activity, song)) } }
        val rate = rated?.let { PanelItem(activity.getString(R.string.menu_rate)) { panel -> panel.push(ratePage(title, it)) } }
        activity.showPanel(
            PanelPage(title, listOfNotNull(add, rate) + listOf(PanelItem(label) { panel ->
                thread {
                    val problem = try {
                        send(Music.client(activity))
                        null
                    } catch (e: IOException) {
                        e.message ?: e.javaClass.simpleName
                    }
                    activity.runOnUiThread {
                        if (activity.isDestroyed) return@runOnUiThread
                        if (problem == null) {
                            done()
                            activity.closePanelThen(onChanged)
                        } else {
                            panel.push(PanelPage(title, text = activity.getString(R.string.music_failed, problem)))
                        }
                    }
                }
            })),
            under = activity.currentFocus
        )
    }

    companion object {
        private const val ALBUM = "album:"
        private const val ARTIST = "artist:"
        private const val PLAYLIST = "playlist:"
        private const val TRACK = "track:"
        private const val STARS = 5

        fun playFetched(activity: MachActivity, title: String, fetch: (Subsonic) -> List<Track>) {
            thread {
                val result = try {
                    Result.success(fetch(Music.client(activity)))
                } catch (e: IOException) {
                    Result.failure(e)
                }
                activity.runOnUiThread {
                    if (activity.isDestroyed) return@runOnUiThread
                    val songs = result.getOrNull()
                    val problem = result.exceptionOrNull()
                    when {
                        problem != null -> activity.showPanel(PanelPage(title, text = activity.getString(R.string.music_failed, problem.message ?: problem.javaClass.simpleName)))
                        songs.isNullOrEmpty() -> activity.showPanel(PanelPage(title, text = activity.getString(R.string.album_empty)))
                        else -> play(activity, songs, 0, false)
                    }
                }
            }
        }

        fun playlistPage(activity: MachActivity, track: Track): PanelPage {
            var found: List<Playlist> = emptyList()
            lateinit var page: PanelPage
            page = PanelPage(activity.getString(R.string.menu_add_playlist), null, null, false, null) {
                listOf(PanelItem(activity.getString(R.string.menu_new_playlist)) { panel -> panel.push(newPlaylist(activity, track)) }) +
                    found.map { list ->
                        PanelItem(list.name) { panel ->
                            thread {
                                val problem = try {
                                    Music.client(activity).addToPlaylist(list.id, track.id)
                                    null
                                } catch (e: IOException) {
                                    e.message ?: e.javaClass.simpleName
                                }
                                activity.runOnUiThread {
                                    if (activity.isDestroyed) return@runOnUiThread
                                    val text = if (problem == null) activity.getString(R.string.playlist_added, list.name) else activity.getString(R.string.music_failed, problem)
                                    panel.push(PanelPage(list.name, text = text))
                                }
                            }
                        }
                    }
            }
            thread {
                val lists = try {
                    editablePlaylists(Music.client(activity).playlists(), Music.server(activity)?.user.orEmpty())
                } catch (e: IOException) {
                    emptyList()
                }
                activity.runOnUiThread {
                    found = lists
                    activity.refreshPanel()
                }
            }
            return page
        }

        private fun newPlaylist(activity: MachActivity, track: Track): PanelPage {
            val form = PanelForm(activity)
            val name = form.field(activity.getString(R.string.playlist_name), false, "")
            form.pill(activity.getString(R.string.playlist_create)) { panel ->
                val named = name.text.trim()
                if (named.isEmpty()) {
                    panel.push(PanelPage(activity.getString(R.string.menu_new_playlist), text = activity.getString(R.string.playlist_unnamed)))
                    return@pill
                }
                thread {
                    val problem = try {
                        Music.client(activity).createPlaylist(named, track.id)
                        null
                    } catch (e: IOException) {
                        e.message ?: e.javaClass.simpleName
                    }
                    activity.runOnUiThread {
                        if (activity.isDestroyed) return@runOnUiThread
                        val text = if (problem == null) activity.getString(R.string.playlist_added, named) else activity.getString(R.string.music_failed, problem)
                        panel.push(PanelPage(named, text = text))
                    }
                }
            }
            return form.page(activity.getString(R.string.menu_new_playlist), null)
        }

        fun play(activity: MachActivity, tracks: List<Track>, index: Int, shuffle: Boolean) {
            val player = activity.player ?: return
            Playback.play(player, tracks, index, shuffle)
            activity.startActivity(Intent(activity, NowPlayingActivity::class.java))
        }
    }
}
