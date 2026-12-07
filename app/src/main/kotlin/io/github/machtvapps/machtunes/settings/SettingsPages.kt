package io.github.machtvapps.machtunes.settings

import android.app.Activity
import android.os.Build
import android.util.DisplayMetrics
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import io.github.machtvapps.machtunes.BuildConfig
import io.github.machtvapps.machtunes.R
import io.github.machtvapps.machtunes.books.Books
import io.github.machtvapps.machtunes.home.HomeChannels
import io.github.machtvapps.machtunes.home.MainActivity
import io.github.machtvapps.machtunes.music.Music
import io.github.machtvapps.machtunes.music.MusicFolder
import io.github.machtvapps.machtunes.music.MusicSettings
import io.github.machtvapps.machtunes.library.Option
import io.github.machtvapps.machtunes.podcast.Accounts
import io.github.machtvapps.machtunes.radio.Radio
import io.github.machtvapps.machtunes.radio.RadioSettings
import io.github.machtvapps.machtunes.ui.Icons
import io.github.machtvapps.machtunes.ui.Look
import io.github.machtvapps.machtunes.ui.PanelItem
import io.github.machtvapps.machtunes.ui.PanelPage
import io.github.machtvapps.machtunes.ui.PanelView
import io.github.machtvapps.machtunes.ui.TabSetting
import io.github.machtvapps.machtunes.ui.dp
import io.github.machtvapps.machtunes.ui.dpf
import io.github.machtvapps.machtunes.ui.menu
import io.github.machtvapps.machtunes.ui.roundCorners
import io.github.machtvapps.machtunes.ui.style
import java.io.IOException
import kotlin.concurrent.thread

object SettingsPages {

    fun root(activity: MainActivity): PanelPage = PanelPage(
        activity.getString(R.string.settings_title),
        listOf(
            PanelItem(activity.getString(R.string.pill_music), value = { Icons.CHEVRON }, glyph = Icons.MUSIC) { panel ->
                panel.push(music(activity, panel))
            },
            PanelItem(activity.getString(R.string.pill_radio), value = { Icons.CHEVRON }, glyph = Icons.RADIO) { panel ->
                panel.push(radio(activity))
            },
            PanelItem(activity.getString(R.string.pill_podcasts), value = { Icons.CHEVRON }, glyph = Icons.PODCAST) { panel ->
                panel.push(podcasts(activity))
            },
            PanelItem(activity.getString(R.string.pill_books), value = { Icons.CHEVRON }, glyph = Icons.BOOK) { panel ->
                panel.push(audiobooks(activity))
            },
            PanelItem(activity.getString(R.string.settings_appearance), value = { Icons.CHEVRON }, glyph = Icons.THEME) { panel ->
                panel.push(appearance(activity))
            },
            PanelItem(activity.getString(R.string.settings_about), value = { Icons.CHEVRON }, glyph = Icons.INFO, divider = true) { panel ->
                panel.push(about(activity))
            }
        )
    )

    private fun podcasts(activity: MainActivity): PanelPage = PanelPage(
        activity.getString(R.string.pill_podcasts),
        listOf(
            PanelItem(activity.getString(R.string.settings_import), value = { Icons.CHEVRON }, glyph = Icons.IMPORT) { panel ->
                panel.push(ImportPages.root(activity))
            },
            PanelItem(
                activity.getString(R.string.settings_index),
                value = { if (Accounts.index(activity) != null) activity.getString(R.string.index_set) else Icons.CHEVRON },
                glyph = Icons.KEY
            ) { panel -> panel.push(SettingsForms.index(activity)) },
            PanelItem(
                activity.getString(R.string.settings_sync),
                value = { Accounts.gpodder(activity)?.user ?: Icons.CHEVRON },
                glyph = Icons.SYNC
            ) { panel -> panel.push(SettingsForms.sync(activity)) }
        )
    )

    private fun radio(activity: MainActivity): PanelPage {
        val worldwide = activity.getString(R.string.radio_worldwide)
        val anyLanguage = activity.getString(R.string.languages_all)
        fun countryName(code: String) = if (code == RadioSettings.WORLDWIDE) worldwide else RadioSettings.countryName(code)
        fun languageName(language: String) = if (language == RadioSettings.ANY_LANGUAGE) anyLanguage else RadioSettings.languageName(language)
        return PanelPage(
            activity.getString(R.string.pill_radio),
            listOf(
                PanelItem(activity.getString(R.string.filter_country), value = { countryName(RadioSettings.country(activity)) }, glyph = Icons.FLAG) { panel ->
                    panel.push(listed(activity, panel, activity.getString(R.string.filter_country), RadioSettings.WORLDWIDE to worldwide, ::countryName,
                        { Radio.api.countries() }, { RadioSettings.country(activity) }) { RadioSettings.setCountry(activity, it) })
                },
                PanelItem(activity.getString(R.string.filter_language), value = { languageName(RadioSettings.language(activity)) }, glyph = Icons.LANGUAGE) { panel ->
                    panel.push(listed(activity, panel, activity.getString(R.string.filter_language), RadioSettings.ANY_LANGUAGE to anyLanguage, ::languageName,
                        { Radio.api.languages() }, { RadioSettings.language(activity) }) { RadioSettings.setLanguage(activity, it) })
                },
                choice(
                    activity.getString(R.string.radio_minimum),
                    RadioSettings.MINIMUMS.map { kbps -> (if (kbps == 0) activity.getString(R.string.radio_any_quality) else activity.getString(R.string.quality_kbps, kbps)) to kbps },
                    { RadioSettings.minimum(activity) },
                    Icons.waveform.glyph
                ) {
                    RadioSettings.setMinimum(activity, it)
                    activity.radioChanged()
                },
                PanelItem(activity.getString(R.string.radio_share_plays), toggle = { RadioSettings.sharePlays(activity) }, glyph = Icons.CHART) { panel ->
                    RadioSettings.setSharePlays(activity, !RadioSettings.sharePlays(activity))
                    panel.refresh()
                }
            )
        )
    }

    private fun listed(
        activity: MainActivity,
        panel: PanelView,
        title: String,
        first: Pair<String, String>,
        name: (String) -> String,
        load: () -> List<Option>,
        get: () -> String,
        set: (String) -> Unit
    ): PanelPage {
        val chosen = get()
        var options = listOf(first) + listOfNotNull((chosen to name(chosen)).takeIf { chosen != first.first })
        lateinit var page: PanelPage
        page = PanelPage(title, null, null, true, null) {
            options.map { (key, label) ->
                PanelItem(label, checked = { get() == key }) { inner ->
                    set(key)
                    activity.radioChanged()
                    inner.back()
                }
            }
        }
        thread {
            val found = try {
                load()
            } catch (e: IOException) {
                null
            }
            activity.runOnUiThread {
                if (found == null || activity.isDestroyed || !panel.shows(page)) return@runOnUiThread
                options = listOf(first) + found.map { it.key to it.name }
                panel.refresh()
                panel.focusRow(options.indexOfFirst { it.first == get() }.coerceAtLeast(0))
            }
        }
        return page
    }

    private fun audiobooks(activity: MainActivity): PanelPage = PanelPage(
        activity.getString(R.string.pill_books),
        listOf(
            PanelItem(activity.getString(R.string.settings_librivox), toggle = { Books.libriVox(activity) }, glyph = Icons.HEADPHONES) { panel ->
                Books.setLibriVox(activity, !Books.libriVox(activity))
                activity.booksChanged()
                panel.refresh()
            },
            choice(
                activity.getString(R.string.librivox_language),
                listOf(activity.getString(R.string.languages_all) to Books.ALL_LANGUAGES) + Books.libriVoxLanguages().map { it to it },
                { Books.libriVoxLanguage(activity) },
                Icons.LANGUAGE,
                { Books.libriVox(activity) }
            ) {
                Books.setLibriVoxLanguage(activity, it)
                activity.booksChanged()
            },
            PanelItem(
                activity.getString(R.string.settings_books),
                value = { Books.server(activity)?.user ?: Icons.CHEVRON },
                glyph = Icons.BOOK
            ) { panel -> panel.push(SettingsForms.books(activity)) }
        )
    )

    private fun appearance(activity: MainActivity): PanelPage = PanelPage(
        activity.getString(R.string.settings_appearance),
        listOf(activity.getString(R.string.theme_light) to false, activity.getString(R.string.theme_dark) to true).map { (name, dark) ->
            PanelItem(name, checked = { Look.dark == dark }) {
                if (dark != Look.dark) {
                    Look.setDark(activity, dark)
                    activity.recreate()
                }
            }
        } + listOf(
            TabSetting.MUSIC to R.string.show_music,
            TabSetting.RADIO to R.string.show_radio,
            TabSetting.PODCASTS to R.string.show_podcasts,
            TabSetting.BOOKS to R.string.show_audiobooks
        ).mapIndexed { index, (tab, name) ->
            PanelItem(activity.getString(name), toggle = { tab !in Look.hidden }, divider = index == 0) { panel ->
                Look.setHidden(activity, tab, tab !in Look.hidden)
                activity.tabsChanged()
                HomeChannels.musicChanged(activity)
                panel.refresh()
            }
        } + listOfNotNull(
            PanelItem(activity.getString(R.string.show_home_channels), toggle = { HomeChannels.enabled(activity) }, divider = true) { panel ->
                HomeChannels.setEnabled(activity, !HomeChannels.enabled(activity))
                panel.refresh()
            }.takeIf { Build.VERSION.SDK_INT >= Build.VERSION_CODES.O }
        )
    )

    private var folders: List<MusicFolder> = emptyList()

    private fun music(activity: MainActivity, panel: PanelView): PanelPage {
        folders = emptyList()
        if (Music.server(activity) != null) {
            thread {
                val found = try {
                    Music.client(activity).folders()
                } catch (e: IOException) {
                    emptyList()
                }
                activity.runOnUiThread {
                    folders = found
                    panel.refresh()
                }
            }
        }
        return musicPage(activity)
    }

    private fun library(activity: MainActivity, found: List<MusicFolder>): PanelPage =
        PanelPage(activity.getString(R.string.settings_library), (listOf(null to activity.getString(R.string.library_all)) + found.map { it.id to it.name }).map { (id, name) ->
            PanelItem(name, checked = { MusicSettings.folder(activity) == id }) { panel ->
                MusicSettings.setFolder(activity, id)
                activity.musicChanged()
                panel.back()
            }
        })

    private fun musicPage(activity: MainActivity): PanelPage = PanelPage(activity.getString(R.string.pill_music), null, null, false, null) {
        val connected = { Music.server(activity) != null }
        listOf(
            PanelItem(
                activity.getString(R.string.settings_server),
                value = { Music.server(activity)?.user ?: Icons.CHEVRON },
                glyph = Icons.MUSIC
            ) { panel -> panel.push(SettingsForms.music(activity)) },
            choice(
                activity.getString(R.string.settings_quality),
                MusicSettings.QUALITIES.map { kbps ->
                    (if (kbps == 0) activity.getString(R.string.quality_original) else activity.getString(R.string.quality_kbps, kbps)) to kbps
                },
                { MusicSettings.quality(activity) },
                Icons.waveform.glyph,
                connected
            ) { MusicSettings.setQuality(activity, it) },
            PanelItem(
                activity.getString(R.string.settings_library),
                value = { folders.firstOrNull { it.id == MusicSettings.folder(activity) }?.name ?: activity.getString(R.string.library_all) },
                glyph = Icons.BOOK,
                enabled = { connected() && MusicSettings.canChooseLibrary(folders.size, MusicSettings.folder(activity)) }
            ) { panel -> panel.push(library(activity, folders)) },
            choice(
                activity.getString(R.string.settings_levelling),
                listOf(
                    activity.getString(R.string.levelling_off) to MusicSettings.OFF,
                    activity.getString(R.string.levelling_track) to MusicSettings.TRACK,
                    activity.getString(R.string.levelling_album) to MusicSettings.ALBUM
                ),
                { MusicSettings.levelling(activity) },
                Icons.LEVEL,
                connected
            ) { MusicSettings.setLevelling(activity, it) }
        )
    }

    private fun about(activity: Activity): PanelPage {
        val menu = Look.menu
        var found: Release? = null
        var allow = false
        var busy = false
        lateinit var page: PanelPage

        val message = TextView(activity)
        message.style(Look.semi(activity), 14f, menu.ink)
        val heading = TextView(activity)
        heading.style(Look.semi(activity), 14f, menu.ink)
        heading.setText(R.string.about_notes)
        val notes = TextView(activity)
        notes.style(Look.medium(activity), 14f, menu.secondary)
        notes.setLineSpacing(0f, 1.35f)
        val status = LinearLayout(activity)
        status.orientation = LinearLayout.VERTICAL
        status.setPadding(activity.dp(22), 0, activity.dp(22), 0)
        status.addView(message, LinearLayout.LayoutParams(-1, -2).apply { setMargins(0, activity.dp(6), 0, activity.dp(6)) })
        status.addView(heading, LinearLayout.LayoutParams(-1, -2).apply { topMargin = activity.dp(6) })
        status.addView(notes, LinearLayout.LayoutParams(-1, -2).apply { setMargins(0, activity.dp(4), 0, activity.dp(8)) })

        fun say(text: String?) {
            message.text = text
            message.visibility = if (text == null) View.GONE else View.VISIBLE
            val written = found?.notes.orEmpty()
            notes.text = written
            heading.visibility = if (written.isEmpty()) View.GONE else View.VISIBLE
            notes.visibility = heading.visibility
        }
        say(null)

        fun check(panel: PanelView) {
            if (busy) return
            busy = true
            say(activity.getString(R.string.about_checking))
            thread {
                val latest = try {
                    Updates.latest()
                } catch (e: IOException) {
                    null
                }
                activity.runOnUiThread {
                    busy = false
                    when {
                        latest == null -> say(activity.getString(R.string.about_failed))
                        Updates.isNewer(latest.version, BuildConfig.VERSION_NAME) -> {
                            found = latest
                            say(activity.getString(R.string.about_available, latest.version))
                            if (!activity.isDestroyed && panel.shows(page)) {
                                panel.refresh()
                                panel.focusRow(2)
                            }
                        }
                        else -> say(activity.getString(R.string.about_current))
                    }
                }
            }
        }

        fun download(panel: PanelView) {
            val release = found ?: return
            if (busy) return
            val apk = release.apk
            if (apk == null) {
                say(activity.getString(R.string.about_no_apk, release.version))
                return
            }
            if (!Updates.mayInstall(activity)) {
                allow = true
                say(activity.getString(R.string.about_allow))
                panel.refresh()
                panel.focusRow(3)
                return
            }
            busy = true
            say(activity.getString(R.string.about_downloading))
            thread {
                val file = try {
                    Updates.download(activity, apk)
                } catch (e: IOException) {
                    null
                }
                activity.runOnUiThread {
                    busy = false
                    when {
                        file == null -> say(activity.getString(R.string.about_download_failed))
                        !Updates.install(activity, file) -> say(activity.getString(R.string.about_cannot_install))
                        else -> say(activity.getString(R.string.about_available, release.version))
                    }
                }
            }
        }

        val header = LinearLayout(activity)
        header.orientation = LinearLayout.VERTICAL
        header.setPadding(activity.dp(8), activity.dp(4), activity.dp(8), activity.dp(12))
        val top = LinearLayout(activity)
        top.orientation = LinearLayout.HORIZONTAL
        top.gravity = Gravity.CENTER_VERTICAL
        val icon = ImageView(activity)
        icon.setImageDrawable(activity.resources.getDrawableForDensity(R.mipmap.icon, DisplayMetrics.DENSITY_XXXHIGH, activity.theme))
        icon.roundCorners(activity.dpf(12f))
        top.addView(icon, LinearLayout.LayoutParams(activity.dp(72), activity.dp(72)))
        val names = LinearLayout(activity)
        names.orientation = LinearLayout.VERTICAL
        val name = TextView(activity)
        name.style(Look.medium(activity), 24f, menu.ink)
        name.setText(R.string.app_name)
        names.addView(name, LinearLayout.LayoutParams(-2, -2))
        val version = TextView(activity)
        version.style(Look.medium(activity), 14f, menu.secondary)
        version.text = "v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"
        names.addView(version, LinearLayout.LayoutParams(-2, -2))
        val by = TextView(activity)
        by.style(Look.medium(activity), 12f, menu.secondary)
        by.setText(R.string.about_by)
        names.addView(by, LinearLayout.LayoutParams(-2, -2).apply { topMargin = activity.dp(18) })
        top.addView(names, LinearLayout.LayoutParams(-2, -2).apply { leftMargin = activity.dp(24) })
        header.addView(top)
        val text = TextView(activity)
        text.style(Look.medium(activity), 14f, menu.secondary)
        text.setLineSpacing(0f, 1.35f)
        text.text = activity.getString(R.string.about_description) + "\n\n" + activity.getString(R.string.about_source, Updates.REPOSITORY)
        header.addView(text, LinearLayout.LayoutParams(-1, -2).apply { topMargin = activity.dp(16) })

        page = PanelPage(activity.getString(R.string.settings_about), header = header) {
            buildList {
                add(PanelItem(activity.getString(R.string.about_check), glyph = Icons.SYNC) { panel -> check(panel) })
                add(PanelItem("", view = status) {})
                if (found != null) add(PanelItem(activity.getString(R.string.about_download), glyph = Icons.IMPORT) { panel -> download(panel) })
                if (allow && !Updates.mayInstall(activity)) add(PanelItem(activity.getString(R.string.about_allow_installs), glyph = Icons.KEY) {
                    if (!Updates.askToAllow(activity)) say(activity.getString(R.string.about_cannot_install))
                })
            }
        }
        return page
    }

    private fun <T> choice(
        label: String,
        options: List<Pair<String, T>>,
        get: () -> T,
        glyph: String,
        enabled: (() -> Boolean)? = null,
        set: (T) -> Unit
    ): PanelItem =
        PanelItem(label, value = { options.firstOrNull { it.second == get() }?.first ?: "" }, glyph = glyph, enabled = enabled) { panel ->
            panel.push(
                PanelPage(label, options.map { (name, value) ->
                    PanelItem(name, checked = { get() == value }) { inner ->
                        set(value)
                        inner.back()
                    }
                })
            )
        }
}
