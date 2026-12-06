package io.github.machtvapps.machtunes.search

import android.content.Context
import com.bumptech.glide.Glide
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutionException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject

class Tile(val id: String, val title: String, val art: () -> List<String?>, val more: () -> List<String?>)

object BrowseArt {
    private const val SMALLEST = 120
    private const val AHEAD = 3
    private const val AT_ONCE = 8
    private const val PREFS = "machtunes_search"
    private const val KEY = "browse_art"
    private val chosen = ConcurrentHashMap<String, String>()
    private val checked = ConcurrentHashMap<String, Boolean>()
    private val lock = Mutex()
    @Volatile
    private var restored = false

    suspend fun single(context: Context, tile: Tile): String? = lock.withLock {
        val app = context.applicationContext
        restore(app)
        chosen[tile.id]?.let { return@withLock it }
        val used = HashSet(chosen.values)
        val url = claim(app, withContext(Dispatchers.IO) { urls(tile.art) }, used)
            ?: claim(app, withContext(Dispatchers.IO) { urls(tile.more) }, used)
        url?.let {
            chosen[tile.id] = it
            save(app)
        }
        url
    }

    suspend fun resolve(context: Context, tiles: List<Tile>): List<Pair<Tile, String?>> = lock.withLock { pick(context, tiles) }

    private suspend fun pick(context: Context, tiles: List<Tile>): List<Pair<Tile, String?>> = coroutineScope {
        val app = context.applicationContext
        restore(app)
        val used = HashSet<String>()
        val picked = arrayOfNulls<String>(tiles.size)
        for (place in tiles.indices) picked[place] = chosen[tiles[place].id]?.takeIf { used.add(it) }
        for (source in listOf(Tile::art, Tile::more)) {
            val missing = tiles.indices.filter { picked[it] == null }
            if (missing.isEmpty()) break
            val options = missing.map { place -> async(Dispatchers.IO) { urls(source.get(tiles[place])) } }.awaitAll()
            val gate = Semaphore(AT_ONCE)
            options.flatMap { it.take(AHEAD) }.distinct().filter { it !in used }
                .map { url -> async(Dispatchers.IO) { gate.withPermit { loads(app, url) } } }.awaitAll()
            for ((place, urls) in missing.zip(options)) picked[place] = claim(app, urls, used)
        }
        val placed = tiles.mapIndexed { place, tile ->
            picked[place]?.let { chosen[tile.id] = it }
            tile to picked[place]
        }
        save(app)
        placed
    }

    suspend fun stale(context: Context, placed: List<Pair<Tile, String?>>): Boolean {
        val app = context.applicationContext
        val gone = placed.filter { (_, url) -> url != null && !withContext(Dispatchers.IO) { loads(app, url) } }
        if (gone.isEmpty()) return false
        gone.forEach { (tile, _) -> chosen.remove(tile.id) }
        save(app)
        return true
    }

    private fun restore(context: Context) {
        if (restored) return
        restored = true
        val text = prefs(context).getString(KEY, null) ?: return
        try {
            val saved = JSONObject(text)
            saved.keys().forEach { id -> chosen.putIfAbsent(id, saved.getString(id)) }
        } catch (e: JSONException) {
        }
    }

    private fun save(context: Context) {
        prefs(context).edit().putString(KEY, JSONObject(chosen.toMap()).toString()).apply()
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private suspend fun claim(context: Context, urls: List<String>, used: MutableSet<String>): String? {
        val url = urls.firstOrNull { it !in used && withContext(Dispatchers.IO) { loads(context, it) } } ?: return null
        used.add(url)
        return url
    }

    private fun urls(source: () -> List<String?>): List<String> =
        try {
            source().filterNotNull().filter { it.isNotBlank() }.distinct()
        } catch (e: IOException) {
            emptyList()
        }

    private fun loads(context: Context, url: String): Boolean = checked.getOrPut(url) {
        try {
            val image = Glide.with(context).asBitmap().load(url).submit().get()
            image.width >= SMALLEST && image.height >= SMALLEST
        } catch (e: ExecutionException) {
            false
        } catch (e: InterruptedException) {
            false
        }
    }
}
