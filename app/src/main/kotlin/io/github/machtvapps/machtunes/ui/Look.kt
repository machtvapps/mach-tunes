package io.github.machtvapps.machtunes.ui

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.util.TypedValue
import android.view.View
import android.widget.TextView
import io.github.machtvapps.machtunes.R

object ThemeSetting {
    const val DARK = "dark"
    const val LIGHT = "light"

    fun isDark(stored: String?): Boolean = stored != LIGHT

    fun text(dark: Boolean): String = if (dark) DARK else LIGHT
}

object TabSetting {
    const val MUSIC = "music"
    const val RADIO = "radio"
    const val PODCASTS = "podcasts"
    const val BOOKS = "books"
    val ORDER = listOf(MUSIC, RADIO, PODCASTS, BOOKS)

    fun shown(hidden: Set<String>): List<String> = ORDER.filter { it !in hidden }
}

object Look {
    private const val PREFS = "machtunes_look"
    private const val KEY_THEME = "theme"
    private const val KEY_HIDDEN = "hidden_tabs"

    var dark = true
        private set

    var hidden: Set<String> = emptySet()
        private set

    private var medium: Typeface? = null
    private var semi: Typeface? = null
    private var bold: Typeface? = null
    private var extra: Typeface? = null
    private var icons: Typeface? = null

    fun load(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        dark = ThemeSetting.isDark(prefs.getString(KEY_THEME, null))
        hidden = prefs.getStringSet(KEY_HIDDEN, null).orEmpty().toSet()
    }

    fun setHidden(context: Context, tab: String, hide: Boolean) {
        hidden = if (hide) hidden + tab else hidden - tab
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putStringSet(KEY_HIDDEN, hidden).apply()
    }

    fun setDark(context: Context, value: Boolean) {
        dark = value
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_THEME, ThemeSetting.text(value)).apply()
        Glow.clearCache()
        Materials.clear()
        Materials.prepare(context)
    }

    val themeRes: Int get() = if (dark) R.style.MachTunes else R.style.MachTunes_Light

    val ink: Int get() = if (dark) Color.WHITE else Color.rgb(0x15, 0x17, 0x1B)
    val on: Int get() = if (dark) Color.rgb(0x15, 0x17, 0x1B) else Color.WHITE
    val crust: Int get() = if (dark) Color.rgb(0x0C, 0x0C, 0x0D) else Color.rgb(0xF4, 0xF5, 0xF7)

    fun ink(alpha: Float): Int = withAlpha(ink, alpha)

    val secondary: Int get() = ink(if (dark) .70f else .734f)

    fun withAlpha(color: Int, alpha: Float): Int =
        Color.argb((alpha * 255).toInt().coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))

    fun medium(context: Context): Typeface =
        medium ?: Typeface.createFromAsset(context.assets, "fonts/Inter-Medium.ttf").also { medium = it }

    fun semi(context: Context): Typeface =
        semi ?: Typeface.createFromAsset(context.assets, "fonts/Inter-SemiBold.ttf").also { semi = it }

    fun bold(context: Context): Typeface =
        bold ?: Typeface.createFromAsset(context.assets, "fonts/Inter-Bold.ttf").also { bold = it }

    fun extra(context: Context): Typeface =
        extra ?: Typeface.createFromAsset(context.assets, "fonts/Inter-ExtraBold.ttf").also { extra = it }

    fun icons(context: Context): Typeface =
        icons ?: Typeface.createFromAsset(context.assets, "fonts/CupertinoIcons.ttf").also { icons = it }

    fun shadow(view: TextView) {
        if (dark) {
            view.setShadowLayer(view.dpf(2f), 0f, view.dpf(1f), Color.argb(138, 0, 0, 0))
        } else {
            view.setShadowLayer(0f, 0f, 0f, 0)
        }
    }
}

fun Context.dpf(value: Float): Float =
    TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, resources.displayMetrics)

fun Context.dp(value: Float): Int = Math.round(dpf(value))
fun Context.dp(value: Int): Int = dp(value.toFloat())
fun View.dpf(value: Float): Float = context.dpf(value)
fun View.dp(value: Float): Int = context.dp(value)
fun View.dp(value: Int): Int = context.dp(value.toFloat())

fun TextView.style(typeface: Typeface, sizeDp: Float, color: Int) {
    this.typeface = typeface
    setTextSize(TypedValue.COMPLEX_UNIT_DIP, sizeDp)
    setTextColor(color)
    includeFontPadding = false
}
