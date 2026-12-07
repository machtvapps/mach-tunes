package io.github.machtvapps.machtunes.store

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import io.github.machtvapps.machtunes.books.Book
import io.github.machtvapps.machtunes.books.packChapters
import io.github.machtvapps.machtunes.books.unpackChapters
import io.github.machtvapps.machtunes.podcast.Change
import io.github.machtvapps.machtunes.podcast.Episode
import io.github.machtvapps.machtunes.podcast.Play
import io.github.machtvapps.machtunes.podcast.Show
import io.github.machtvapps.machtunes.radio.Station

class Store private constructor(context: Context) : SQLiteOpenHelper(context, "machtunes.db", null, 13) {

    @Volatile
    var onChange: (() -> Unit)? = null

    private fun changed() {
        onChange?.invoke()
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE station (uuid TEXT PRIMARY KEY, name TEXT NOT NULL, url TEXT NOT NULL, favicon TEXT, " +
                "hls INTEGER NOT NULL, favourite_at INTEGER, played_at INTEGER, detail TEXT, country TEXT, codec TEXT, " +
                "bitrate INTEGER NOT NULL DEFAULT 0)"
        )
        createPodcasts(db)
        createSync(db)
        createBooks(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) createPodcasts(db)
        if (oldVersion < 3) createSync(db)
        if (oldVersion < 4) createBooks(db)
        if (oldVersion < 6) db.execSQL("ALTER TABLE station ADD COLUMN detail TEXT")
        if (oldVersion in 2..4) {
            db.execSQL("ALTER TABLE podcast ADD COLUMN categories TEXT")
            db.execSQL("UPDATE podcast SET refreshed_at = NULL")
        }
        if (oldVersion < 7) {
            db.execSQL("ALTER TABLE station ADD COLUMN country TEXT")
            db.execSQL("ALTER TABLE station ADD COLUMN codec TEXT")
            db.execSQL("ALTER TABLE station ADD COLUMN bitrate INTEGER NOT NULL DEFAULT 0")
        }
        if (oldVersion in 2..6) {
            db.execSQL("ALTER TABLE podcast ADD COLUMN description TEXT")
            db.execSQL("ALTER TABLE episode ADD COLUMN description TEXT")
            db.execSQL("UPDATE podcast SET refreshed_at = NULL")
        }
        if (oldVersion in 4..7) db.execSQL("ALTER TABLE book ADD COLUMN chapters TEXT")
        if (oldVersion in 4..6) {
            db.execSQL("ALTER TABLE book ADD COLUMN description TEXT")
            db.execSQL("ALTER TABLE book ADD COLUMN genres TEXT")
            db.execSQL("ALTER TABLE book ADD COLUMN translator TEXT")
        }
        if (oldVersion in 2..8) db.execSQL("UPDATE podcast SET refreshed_at = NULL")
        if (oldVersion in 3..9) createHeld(db)
        if (oldVersion in 2..10) {
            db.execSQL("ALTER TABLE podcast ADD COLUMN serial INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE episode ADD COLUMN notes TEXT")
            db.execSQL("ALTER TABLE episode ADD COLUMN chapters_url TEXT")
            db.execSQL("ALTER TABLE episode ADD COLUMN transcript_url TEXT")
            db.execSQL("ALTER TABLE episode ADD COLUMN transcript_type TEXT")
            db.execSQL("UPDATE podcast SET refreshed_at = NULL")
        }
        if (oldVersion in 2..11) {
            db.execSQL("ALTER TABLE podcast ADD COLUMN etag TEXT")
            db.execSQL("ALTER TABLE podcast ADD COLUMN modified TEXT")
        }
        if (oldVersion in 2..12) db.execSQL("ALTER TABLE podcast ADD COLUMN speed REAL")
    }

    fun stationTimes(column: String, limit: Int): List<Pair<Station, Long>> {
        val list = ArrayList<Pair<Station, Long>>()
        readableDatabase.rawQuery(
            "SELECT ${STATION_COLUMNS.joinToString(", ")}, $column FROM station WHERE $column IS NOT NULL ORDER BY $column DESC LIMIT $limit",
            null
        ).use {
            while (it.moveToNext()) list.add(station(it) to it.getLong(STATION_COLUMNS.size))
        }
        return list
    }

    fun recentBooks(limit: Int): List<Book> = books("played_at IS NOT NULL AND position_ms > 0", null, "played_at DESC", limit.toString())

    fun subscriptionTimes(limit: Int): List<Pair<Show, Long>> {
        val list = ArrayList<Pair<Show, Long>>()
        readableDatabase.rawQuery(
            "SELECT feed, title, author, art, subscribed_at FROM podcast WHERE subscribed_at IS NOT NULL ORDER BY subscribed_at DESC LIMIT $limit",
            null
        ).use { while (it.moveToNext()) list.add(Show(it.getString(0), it.getString(1), it.getString(2), it.getString(3)) to it.getLong(4)) }
        return list
    }

    fun savedBookTimes(limit: Int): List<Pair<Book, Long>> {
        val times = HashMap<String, Long>()
        readableDatabase.rawQuery("SELECT id, saved_at FROM book WHERE saved_at IS NOT NULL ORDER BY saved_at DESC LIMIT $limit", null)
            .use { while (it.moveToNext()) times[it.getString(0)] = it.getLong(1) }
        return savedBooks().mapNotNull { book -> times[book.id]?.let { book to it } }
    }

    private fun createBooks(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE book (id TEXT PRIMARY KEY, title TEXT NOT NULL, author TEXT, art TEXT, thumb TEXT, language TEXT, " +
                "duration_ms INTEGER NOT NULL, position_ms INTEGER NOT NULL DEFAULT 0, finished INTEGER NOT NULL DEFAULT 0, " +
                "played_at INTEGER, saved_at INTEGER, description TEXT, genres TEXT, translator TEXT, chapters TEXT)"
        )
    }

    fun book(id: String): Book? = books("id = ?", arrayOf(id), null, null).firstOrNull()

    fun booksInProgress(limit: Int): List<Book> =
        books("position_ms > 0 AND finished = 0 AND played_at IS NOT NULL", null, "played_at DESC", limit.toString())

    fun savedBooks(): List<Book> = books("saved_at IS NOT NULL", null, "title COLLATE NOCASE ASC", null)

    fun saveBookProgress(book: Book, positionMs: Long, finished: Boolean, at: Long) {
        val values = ContentValues()
        values.put("position_ms", if (finished) 0 else positionMs)
        values.put("finished", if (finished) 1 else 0)
        values.put("played_at", at)
        writeBook(book, values)
    }

    fun setBookSaved(book: Book, saved: Boolean) {
        val values = ContentValues()
        if (saved) values.put("saved_at", System.currentTimeMillis()) else values.putNull("saved_at")
        writeBook(book, values)
    }

    fun removeShelfBooks() {
        writableDatabase.delete("book", "id LIKE ?", arrayOf(Book.SHELF + "%"))
        changed()
    }

    private fun writeBook(book: Book, change: ContentValues) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val values = ContentValues()
            values.put("title", book.title)
            values.put("author", book.author)
            values.put("art", book.art)
            values.put("thumb", book.thumb)
            values.put("language", book.language)
            values.put("duration_ms", book.durationMs)
            if (book.description != null) values.put("description", book.description)
            if (book.genres.isNotEmpty()) values.put("genres", book.genres.joinToString("|"))
            if (book.translator != null) values.put("translator", book.translator)
            if (book.chapters.isNotEmpty()) values.put("chapters", packChapters(book.chapters))
            values.putAll(change)
            if (db.update("book", values, "id = ?", arrayOf(book.id)) == 0) {
                values.put("id", book.id)
                db.insert("book", null, values)
            }
            db.delete("book", "played_at IS NULL AND saved_at IS NULL", null)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        changed()
    }

    private fun books(where: String, args: Array<String>?, order: String?, limit: String?): List<Book> {
        val columns = arrayOf("id", "title", "author", "art", "thumb", "language", "duration_ms", "position_ms", "finished", "played_at", "saved_at",
            "description", "genres", "translator", "chapters")
        val list = ArrayList<Book>()
        readableDatabase.query("book", columns, where, args, null, null, order, limit).use { cursor ->
            while (cursor.moveToNext()) {
                list.add(
                    Book(
                        id = cursor.getString(0),
                        title = cursor.getString(1),
                        author = cursor.getString(2),
                        art = cursor.getString(3),
                        thumb = cursor.getString(4),
                        language = cursor.getString(5),
                        durationMs = cursor.getLong(6),
                        positionMs = cursor.getLong(7),
                        finished = cursor.getInt(8) == 1,
                        playedAt = if (cursor.isNull(9)) 0 else cursor.getLong(9),
                        saved = !cursor.isNull(10),
                        description = cursor.getString(11),
                        genres = cursor.getString(12).orEmpty().split('|').filter { it.isNotEmpty() },
                        translator = cursor.getString(13),
                        chapters = unpackChapters(cursor.getString(14))
                    )
                )
            }
        }
        return list
    }

    private fun createSync(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE sync_change (id INTEGER PRIMARY KEY AUTOINCREMENT, feed TEXT NOT NULL, subscribed INTEGER NOT NULL)")
        db.execSQL(
            "CREATE TABLE sync_play (feed TEXT NOT NULL, audio TEXT NOT NULL, position_s INTEGER NOT NULL, total_s INTEGER NOT NULL, " +
                "at_ms INTEGER NOT NULL, PRIMARY KEY (feed, audio))"
        )
        createHeld(db)
    }

    private fun createHeld(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE sync_held (feed TEXT NOT NULL, audio TEXT NOT NULL, position_s INTEGER NOT NULL, total_s INTEGER NOT NULL, " +
                "at_ms INTEGER NOT NULL, PRIMARY KEY (feed, audio))"
        )
    }

    private fun createPodcasts(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE podcast (feed TEXT PRIMARY KEY, title TEXT NOT NULL, author TEXT, art TEXT, " +
                "subscribed_at INTEGER, refreshed_at INTEGER, categories TEXT, description TEXT, serial INTEGER NOT NULL DEFAULT 0, " +
                "etag TEXT, modified TEXT, speed REAL)"
        )
        db.execSQL(
            "CREATE TABLE episode (feed TEXT NOT NULL, guid TEXT NOT NULL, title TEXT NOT NULL, audio TEXT NOT NULL, " +
                "published INTEGER NOT NULL, duration_ms INTEGER NOT NULL, art TEXT, position_ms INTEGER NOT NULL DEFAULT 0, " +
                "finished INTEGER NOT NULL DEFAULT 0, played_at INTEGER, description TEXT, notes TEXT, chapters_url TEXT, " +
                "transcript_url TEXT, transcript_type TEXT, PRIMARY KEY (feed, guid))"
        )
    }

    fun favourites(): List<Station> = stations("favourite_at IS NOT NULL", "favourite_at ASC", null)

    fun recents(limit: Int): List<Station> = stations("played_at IS NOT NULL", "played_at DESC", limit.toString())

    fun station(uuid: String): Station? = stations("uuid = ?", null, null, arrayOf(uuid)).firstOrNull()

    fun stationsWithoutDetails(): List<String> =
        readableDatabase.rawQuery("SELECT uuid FROM station WHERE codec IS NULL", null).use { cursor ->
            generateSequence { if (cursor.moveToNext()) cursor.getString(0) else null }.toList()
        }

    fun fillStationDetails(found: List<Station>) {
        for (station in found) {
            val values = ContentValues()
            if (station.country != null) values.put("country", station.country)
            if (station.codec != null) values.put("codec", station.codec)
            if (station.bitrate > 0) values.put("bitrate", station.bitrate)
            if (values.size() > 0) writableDatabase.update("station", values, "uuid = ?", arrayOf(station.uuid))
        }
    }

    fun isFavourite(uuid: String): Boolean =
        readableDatabase.rawQuery("SELECT 1 FROM station WHERE uuid = ? AND favourite_at IS NOT NULL", arrayOf(uuid)).use { it.moveToFirst() }

    fun setFavourite(station: Station, favourite: Boolean) = stamp(station, "favourite_at", if (favourite) System.currentTimeMillis() else null)

    fun markPlayed(station: Station) = stamp(station, "played_at", System.currentTimeMillis())

    private fun stamp(station: Station, column: String, time: Long?) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val insert = stationValues(station)
            insert.put("uuid", station.uuid)
            db.insertWithOnConflict("station", null, insert, SQLiteDatabase.CONFLICT_IGNORE)
            val update = stationValues(station)
            if (time == null) update.putNull(column) else update.put(column, time)
            db.update("station", update, "uuid = ?", arrayOf(station.uuid))
            db.delete("station", "favourite_at IS NULL AND played_at IS NULL", null)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        changed()
    }

    private fun stations(where: String, order: String?, limit: String?, args: Array<String>? = null): List<Station> {
        val list = ArrayList<Station>()
        readableDatabase.query("station", arrayOf(*STATION_COLUMNS), where, args, null, null, order, limit).use { cursor ->
            while (cursor.moveToNext()) list.add(station(cursor))
        }
        return list
    }

    private fun station(cursor: Cursor): Station = Station(
        cursor.getString(0), cursor.getString(1), cursor.getString(2), cursor.getString(3), cursor.getInt(4) == 1, cursor.getString(5),
        cursor.getString(6), cursor.getString(7), cursor.getInt(8)
    )

    private fun stationValues(station: Station): ContentValues {
        val values = ContentValues()
        values.put("name", station.name)
        values.put("url", station.url)
        values.put("favicon", station.favicon)
        values.put("hls", if (station.hls) 1 else 0)
        values.put("detail", station.detail)
        if (station.country != null) values.put("country", station.country)
        if (station.codec != null) values.put("codec", station.codec)
        if (station.bitrate > 0) values.put("bitrate", station.bitrate)
        return values
    }

    fun subscriptions(): List<Show> = shows("subscribed_at IS NOT NULL", null, "title COLLATE NOCASE ASC")

    fun show(feed: String): Show? = shows("feed = ?", arrayOf(feed), null).firstOrNull()

    fun isSubscribed(feed: String): Boolean =
        readableDatabase.rawQuery("SELECT 1 FROM podcast WHERE feed = ? AND subscribed_at IS NOT NULL", arrayOf(feed)).use { it.moveToFirst() }

    fun setSubscribed(show: Show, subscribed: Boolean) {
        saveShow(show)
        val values = ContentValues()
        if (subscribed) values.put("subscribed_at", System.currentTimeMillis()) else values.putNull("subscribed_at")
        writableDatabase.update("podcast", values, "feed = ?", arrayOf(show.feed))
        changed()
    }

    fun refreshedAt(feed: String): Long =
        readableDatabase.rawQuery("SELECT refreshed_at FROM podcast WHERE feed = ?", arrayOf(feed)).use {
            if (it.moveToFirst() && !it.isNull(0)) it.getLong(0) else 0
        }

    fun showSpeed(feed: String): Float? =
        readableDatabase.rawQuery("SELECT speed FROM podcast WHERE feed = ?", arrayOf(feed)).use {
            if (it.moveToFirst() && !it.isNull(0)) it.getFloat(0) else null
        }

    fun setShowSpeed(feed: String, speed: Float) {
        val values = ContentValues()
        values.put("speed", speed)
        writableDatabase.update("podcast", values, "feed = ?", arrayOf(feed))
    }

    fun validators(feed: String): Pair<String?, String?> =
        readableDatabase.rawQuery("SELECT etag, modified FROM podcast WHERE feed = ?", arrayOf(feed)).use {
            if (it.moveToFirst()) it.getString(0) to it.getString(1) else null to null
        }

    fun stampRefreshed(feed: String) {
        val values = ContentValues()
        values.put("refreshed_at", System.currentTimeMillis())
        writableDatabase.update("podcast", values, "feed = ?", arrayOf(feed))
    }

    fun saveFeed(show: Show, episodes: List<Episode>, etag: String?, modified: String?) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            saveShow(show)
            val stamp = ContentValues()
            stamp.put("refreshed_at", System.currentTimeMillis())
            stamp.put("serial", if (show.serial) 1 else 0)
            stamp.put("etag", etag)
            stamp.put("modified", modified)
            db.update("podcast", stamp, "feed = ?", arrayOf(show.feed))
            for (episode in episodes) {
                val values = ContentValues()
                values.put("title", episode.title)
                values.put("audio", episode.audio)
                values.put("published", episode.published)
                values.put("art", episode.art)
                if (episode.description != null) values.put("description", episode.description)
                values.put("notes", episode.notes)
                values.put("chapters_url", episode.chaptersUrl)
                values.put("transcript_url", episode.transcriptUrl)
                values.put("transcript_type", episode.transcriptType)
                if (episode.durationMs > 0) values.put("duration_ms", episode.durationMs)
                if (db.update("episode", values, "feed = ? AND guid = ?", arrayOf(show.feed, episode.guid)) == 0) {
                    values.put("duration_ms", episode.durationMs)
                    values.put("feed", show.feed)
                    values.put("guid", episode.guid)
                    db.insert("episode", null, values)
                }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        changed()
    }

    private fun saveShow(show: Show) {
        val db = writableDatabase
        val values = ContentValues()
        values.put("title", show.title)
        values.put("author", show.author)
        values.put("art", show.art)
        if (show.categories.isNotEmpty()) values.put("categories", show.categories.joinToString("|"))
        if (show.description != null) values.put("description", show.description)
        if (db.update("podcast", values, "feed = ?", arrayOf(show.feed)) == 0) {
            values.put("feed", show.feed)
            db.insert("podcast", null, values)
        }
    }

    fun episodes(feed: String): List<Episode> = episodes("e.feed = ?", arrayOf(feed), "e.published DESC", null)

    fun notes(feed: String, guid: String): String? =
        readableDatabase.rawQuery("SELECT notes FROM episode WHERE feed = ? AND guid = ?", arrayOf(feed, guid)).use {
            if (it.moveToFirst()) it.getString(0) else null
        }

    fun episode(feed: String, guid: String): Episode? = episodes("e.feed = ? AND e.guid = ?", arrayOf(feed, guid), null, null).firstOrNull()

    fun continueListening(limit: Int): List<Episode> =
        episodes("e.position_ms > 0 AND e.finished = 0", null, "e.played_at DESC", limit.toString())

    fun episodeTimes(limit: Int): List<Pair<Episode, Long>> {
        val times = HashMap<String, Long>()
        readableDatabase.rawQuery("SELECT feed, guid, played_at FROM episode WHERE position_ms > 0 AND finished = 0 AND played_at IS NOT NULL", null).use {
            while (it.moveToNext()) times[it.getString(0) + "|" + it.getString(1)] = it.getLong(2)
        }
        return continueListening(limit).mapNotNull { episode -> times[episode.feed + "|" + episode.guid]?.let { episode to it } }
    }

    fun newEpisodes(limit: Int): List<Episode> =
        episodes(
            "p.subscribed_at IS NOT NULL AND e.position_ms = 0 AND e.finished = 0 AND e.published = " +
                "(SELECT MAX(n.published) FROM episode n WHERE n.feed = e.feed AND n.position_ms = 0 AND n.finished = 0)",
            null,
            "e.published DESC",
            limit.toString()
        )

    fun saveProgress(feed: String, guid: String, positionMs: Long, finished: Boolean, durationMs: Long) {
        val values = ContentValues()
        if (durationMs > 0) values.put("duration_ms", durationMs)
        values.put("position_ms", positionMs)
        values.put("finished", if (finished) 1 else 0)
        values.put("played_at", System.currentTimeMillis())
        writableDatabase.update("episode", values, "feed = ? AND guid = ?", arrayOf(feed, guid))
        changed()
    }

    fun markPlayed(episodes: List<Episode>, finished: Boolean, atMs: Long) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            for (episode in episodes) {
                val values = ContentValues()
                values.put("position_ms", 0)
                values.put("finished", if (finished) 1 else 0)
                values.put("played_at", atMs)
                db.update("episode", values, "feed = ? AND guid = ?", arrayOf(episode.feed, episode.guid))
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        changed()
    }

    fun addChange(feed: String, subscribed: Boolean) {
        val values = ContentValues()
        values.put("feed", feed)
        values.put("subscribed", if (subscribed) 1 else 0)
        writableDatabase.insert("sync_change", null, values)
    }

    fun pendingChanges(): List<Change> {
        val list = ArrayList<Change>()
        readableDatabase.rawQuery("SELECT feed, subscribed FROM sync_change ORDER BY id ASC", null).use {
            while (it.moveToNext()) list.add(Change(it.getString(0), it.getInt(1) == 1))
        }
        return list
    }

    fun clearChanges(count: Int) {
        writableDatabase.execSQL("DELETE FROM sync_change WHERE id IN (SELECT id FROM sync_change ORDER BY id ASC LIMIT $count)")
    }

    fun addPlay(play: Play) {
        val values = ContentValues()
        values.put("feed", play.feed)
        values.put("audio", play.audio)
        values.put("position_s", play.positionS)
        values.put("total_s", play.totalS)
        values.put("at_ms", play.atMs)
        writableDatabase.insertWithOnConflict("sync_play", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun pendingPlays(): List<Play> {
        val list = ArrayList<Play>()
        readableDatabase.rawQuery("SELECT feed, audio, position_s, total_s, at_ms FROM sync_play", null).use {
            while (it.moveToNext()) list.add(Play(it.getString(0), it.getString(1), it.getLong(2), it.getLong(3), it.getLong(4)))
        }
        return list
    }

    fun clearPlays(plays: List<Play>) {
        val db = writableDatabase
        for (play in plays) {
            db.delete("sync_play", "feed = ? AND audio = ? AND at_ms = ?", arrayOf(play.feed, play.audio, play.atMs.toString()))
        }
    }

    fun holdPlay(play: Play) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val known = db.rawQuery("SELECT at_ms FROM sync_held WHERE feed = ? AND audio = ?", arrayOf(play.feed, play.audio)).use {
                if (it.moveToFirst()) it.getLong(0) else null
            }
            if (known == null || play.atMs > known) {
                val values = ContentValues()
                values.put("feed", play.feed)
                values.put("audio", play.audio)
                values.put("position_s", play.positionS)
                values.put("total_s", play.totalS)
                values.put("at_ms", play.atMs)
                db.insertWithOnConflict("sync_held", null, values, SQLiteDatabase.CONFLICT_REPLACE)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun heldPlays(): List<Play> {
        val list = ArrayList<Play>()
        readableDatabase.rawQuery("SELECT feed, audio, position_s, total_s, at_ms FROM sync_held", null).use {
            while (it.moveToNext()) list.add(Play(it.getString(0), it.getString(1), it.getLong(2), it.getLong(3), it.getLong(4)))
        }
        return list
    }

    fun dropHeld(plays: List<Play>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            for (play in plays) db.delete("sync_held", "feed = ? AND audio = ?", arrayOf(play.feed, play.audio))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun clearSync() {
        writableDatabase.delete("sync_change", null, null)
        writableDatabase.delete("sync_play", null, null)
        writableDatabase.delete("sync_held", null, null)
    }

    fun playedAt(feed: String, audio: String): Long? =
        readableDatabase.rawQuery("SELECT played_at FROM episode WHERE feed = ? AND audio = ?", arrayOf(feed, audio)).use {
            if (!it.moveToFirst()) null else if (it.isNull(0)) 0L else it.getLong(0)
        }

    fun setPositionByAudio(feed: String, audio: String, positionMs: Long, finished: Boolean, atMs: Long) {
        val values = ContentValues()
        values.put("position_ms", if (finished) 0 else positionMs)
        values.put("finished", if (finished) 1 else 0)
        values.put("played_at", atMs)
        writableDatabase.update("episode", values, "feed = ? AND audio = ?", arrayOf(feed, audio))
        changed()
    }

    fun unsubscribe(feed: String) {
        val values = ContentValues()
        values.putNull("subscribed_at")
        writableDatabase.update("podcast", values, "feed = ?", arrayOf(feed))
        changed()
    }

    fun renameFeed(from: String, to: String) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            if (show(to) == null) {
                val values = ContentValues()
                values.put("feed", to)
                db.update("podcast", values, "feed = ?", arrayOf(from))
                db.update("episode", values, "feed = ?", arrayOf(from))
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        changed()
    }

    private fun shows(where: String, args: Array<String>?, order: String?): List<Show> {
        val list = ArrayList<Show>()
        readableDatabase.query("podcast", arrayOf("feed", "title", "author", "art", "categories", "description", "serial"), where, args, null, null, order).use { cursor ->
            while (cursor.moveToNext()) {
                val categories = cursor.getString(4).orEmpty().split('|').filter { it.isNotEmpty() }
                list.add(Show(cursor.getString(0), cursor.getString(1), cursor.getString(2), cursor.getString(3), categories, cursor.getString(5), cursor.getInt(6) == 1))
            }
        }
        return list
    }

    private fun episodes(where: String, args: Array<String>?, order: String?, limit: String?): List<Episode> {
        val sql = StringBuilder(
            "SELECT e.feed, e.guid, e.title, e.audio, e.published, e.duration_ms, COALESCE(e.art, p.art), e.position_ms, e.finished, p.title, e.description, " +
                "e.chapters_url, e.transcript_url, e.transcript_type " +
                "FROM episode e JOIN podcast p ON p.feed = e.feed WHERE "
        ).append(where)
        if (order != null) sql.append(" ORDER BY ").append(order)
        if (limit != null) sql.append(" LIMIT ").append(limit)
        val list = ArrayList<Episode>()
        readableDatabase.rawQuery(sql.toString(), args).use { cursor: Cursor ->
            while (cursor.moveToNext()) {
                list.add(
                    Episode(
                        feed = cursor.getString(0),
                        guid = cursor.getString(1),
                        title = cursor.getString(2),
                        audio = cursor.getString(3),
                        published = cursor.getLong(4),
                        durationMs = cursor.getLong(5),
                        art = cursor.getString(6),
                        positionMs = cursor.getLong(7),
                        finished = cursor.getInt(8) == 1,
                        showTitle = cursor.getString(9),
                        description = cursor.getString(10),
                        chaptersUrl = cursor.getString(11),
                        transcriptUrl = cursor.getString(12),
                        transcriptType = cursor.getString(13)
                    )
                )
            }
        }
        return list
    }

    companion object {
        private val STATION_COLUMNS = arrayOf("uuid", "name", "url", "favicon", "hls", "detail", "country", "codec", "bitrate")

        @Volatile
        private var instance: Store? = null

        fun get(context: Context): Store =
            instance ?: synchronized(this) { instance ?: Store(context.applicationContext).also { instance = it } }
    }
}
