package io.github.machtvapps.machtunes.settings

import io.github.machtvapps.machtunes.R
import io.github.machtvapps.machtunes.books.Books
import io.github.machtvapps.machtunes.home.MainActivity
import io.github.machtvapps.machtunes.music.Music
import io.github.machtvapps.machtunes.podcast.Accounts
import io.github.machtvapps.machtunes.podcast.IndexKey
import io.github.machtvapps.machtunes.podcast.PodcastRefresh
import io.github.machtvapps.machtunes.podcast.Podcasts
import io.github.machtvapps.machtunes.store.Store
import io.github.machtvapps.machtunes.ui.PanelForm
import io.github.machtvapps.machtunes.ui.PanelPage
import java.io.IOException
import kotlin.concurrent.thread

object SettingsForms {

    fun sync(activity: MainActivity): PanelPage {
        val form = PanelForm(activity)
        val account = Accounts.gpodder(activity)
        val server = form.field(activity.getString(R.string.sync_server), false, account?.server ?: Accounts.DEFAULT_SERVER)
        val user = form.field(activity.getString(R.string.sync_user), false, account?.user.orEmpty())
        val password = form.field(activity.getString(R.string.sync_password), true, account?.password.orEmpty())
        form.pill(activity.getString(R.string.form_save)) {
            val address = address(activity, form, server.text, user.text.isNotBlank(), R.string.sync_incomplete) ?: return@pill
            Accounts.setGpodder(activity, address, user.text.trim(), password.text)
            test(activity, form, R.string.sync_failed, activity::podcastsChanged) {
                Podcasts.sync(activity)
                val shows = Store.get(activity).subscriptions().size
                Thread { PodcastRefresh.run(activity.applicationContext) }.start()
                activity.resources.getQuantityString(R.plurals.sync_connected, shows, shows) + plain(activity, address)
            }
        }
        form.pill(activity.getString(R.string.form_remove), { Accounts.gpodder(activity) != null }) { panel ->
            Accounts.removeGpodder(activity)
            activity.podcastsChanged()
            panel.back()
        }
        Accounts.syncProblem(activity)?.let { form.say(activity.getString(R.string.sync_failed, it)) }
        return form.page(activity.getString(R.string.settings_sync), activity.getString(R.string.sync_about))
    }

    fun music(activity: MainActivity): PanelPage {
        val form = PanelForm(activity)
        val stored = Music.server(activity)
        val server = form.field(activity.getString(R.string.sync_server), false, stored?.address ?: "https://")
        val user = form.field(activity.getString(R.string.sync_user), false, stored?.user.orEmpty())
        val password = form.field(activity.getString(R.string.sync_password), true, stored?.password.orEmpty())
        val key = form.field(activity.getString(R.string.music_key), true, stored?.apiKey.orEmpty())
        form.pill(activity.getString(R.string.form_save)) {
            val name = user.text.trim()
            val secret = password.text
            val token = key.text.trim()
            val address = address(activity, form, server.text, name.isNotEmpty() || token.isNotEmpty(), R.string.music_incomplete) ?: return@pill
            test(activity, form, R.string.music_failed, activity::musicChanged) {
                Music.connect(activity, address, name, secret, token)
                activity.getString(R.string.music_connected) + plain(activity, address)
            }
        }
        form.pill(activity.getString(R.string.form_remove), { Music.server(activity) != null }) { panel ->
            Music.removeServer(activity)
            activity.musicChanged()
            panel.back()
        }
        return form.page(activity.getString(R.string.settings_music), activity.getString(R.string.music_about))
    }

    fun books(activity: MainActivity): PanelPage {
        val form = PanelForm(activity)
        val stored = Books.server(activity)
        val server = form.field(activity.getString(R.string.sync_server), false, stored?.address ?: "https://")
        val user = form.field(activity.getString(R.string.sync_user), false, stored?.user.orEmpty())
        val password = form.field(activity.getString(R.string.sync_password), true, stored?.password.orEmpty())
        form.pill(activity.getString(R.string.form_save)) {
            val name = user.text.trim()
            val secret = password.text
            val address = address(activity, form, server.text, name.isNotEmpty(), R.string.sync_incomplete) ?: return@pill
            test(activity, form, R.string.book_failed, activity::booksChanged) {
                val libraries = Books.connect(activity, address, name, secret)
                activity.resources.getQuantityString(R.plurals.books_connected, libraries, libraries) + plain(activity, address)
            }
        }
        form.pill(activity.getString(R.string.form_remove), { Books.server(activity) != null }) { panel ->
            Books.removeServer(activity)
            activity.booksChanged()
            panel.back()
        }
        return form.page(activity.getString(R.string.settings_books), activity.getString(R.string.books_about))
    }

    fun index(activity: MainActivity): PanelPage {
        val form = PanelForm(activity)
        val stored = Accounts.index(activity)
        val key = form.field(activity.getString(R.string.index_key), false, stored?.key.orEmpty())
        val secret = form.field(activity.getString(R.string.index_secret), true, stored?.secret.orEmpty())
        form.pill(activity.getString(R.string.form_save)) {
            val typedKey = key.text.trim()
            val typedSecret = secret.text.trim()
            if (typedKey.isEmpty() || typedSecret.isEmpty()) {
                form.say(activity.getString(R.string.index_incomplete))
                return@pill
            }
            Accounts.setIndex(activity, typedKey, typedSecret)
            test(activity, form, R.string.index_failed, activity::podcastsChanged) {
                Podcasts.indexTrending(IndexKey(typedKey, typedSecret), "", "", 20)
                activity.getString(R.string.index_connected)
            }
        }
        form.pill(activity.getString(R.string.form_remove), { Accounts.index(activity) != null }) { panel ->
            Accounts.removeIndex(activity)
            activity.podcastsChanged()
            panel.back()
        }
        return form.page(activity.getString(R.string.settings_index), activity.getString(R.string.index_about))
    }

    private fun test(activity: MainActivity, form: PanelForm, failure: Int, changed: () -> Unit, attempt: () -> String) {
        form.say(activity.getString(R.string.form_testing))
        thread {
            val said = try {
                attempt()
            } catch (e: IOException) {
                activity.getString(failure, e.message ?: e.javaClass.simpleName)
            }
            activity.runOnUiThread {
                if (activity.isDestroyed) return@runOnUiThread
                form.say(said)
                form.refresh()
                changed()
            }
        }
    }

    private fun address(activity: MainActivity, form: PanelForm, typed: String, signed: Boolean, incomplete: Int): String? {
        val server = typed.trim()
        val named = server.removePrefix("https://").removePrefix("http://")
        if (named == server || named.isEmpty() || !signed) {
            form.say(activity.getString(incomplete))
            return null
        }
        return server
    }

    private fun plain(activity: MainActivity, server: String): String =
        if (server.startsWith("http://")) "\n" + activity.getString(R.string.sync_plain_http) else ""
}
