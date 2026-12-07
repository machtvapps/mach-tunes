package io.github.machtvapps.machtunes.home

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import android.os.ParcelFileDescriptor
import io.github.machtvapps.machtunes.music.Music
import io.github.machtvapps.machtunes.net.Http
import io.github.machtvapps.machtunes.ui.Initials
import io.github.machtvapps.machtunes.ui.Look
import java.io.FileNotFoundException
import java.io.IOException
import java.io.OutputStream
import kotlin.concurrent.thread

class HomeArt : ContentProvider() {

    override fun onCreate(): Boolean = true

    override fun getType(uri: Uri): String = if (uri.pathSegments.firstOrNull() == INITIALS) "image/png" else "image/*"

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        if (mode != "r") throw SecurityException("Home screen art is read-only")
        val context = context ?: throw FileNotFoundException(uri.toString())
        val segments = uri.pathSegments
        val write: (OutputStream) -> Unit = when (segments.firstOrNull()) {
            INITIALS -> {
                val title = uri.getQueryParameter("title").orEmpty()
                ({ out -> initials(context, title).compress(Bitmap.CompressFormat.PNG, 100, out) })
            }
            COVER -> {
                val id = segments.getOrNull(1) ?: throw FileNotFoundException(uri.toString())
                val url = try {
                    Music.client(context).cover(id)
                } catch (e: IOException) {
                    throw FileNotFoundException(e.message)
                }
                ({ out -> Http.open(url, credentials = true) { it.copyTo(out) } })
            }
            else -> throw FileNotFoundException(uri.toString())
        }
        val (read, written) = ParcelFileDescriptor.createPipe()
        thread {
            ParcelFileDescriptor.AutoCloseOutputStream(written).use { out ->
                try {
                    write(out)
                } catch (e: IOException) {
                }
            }
        }
        return read
    }

    private fun initials(context: Context, title: String): Bitmap {
        val bitmap = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Initials.plate(title))
        val letters = Initials.of(title)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.typeface = Look.extra(context)
        paint.color = Look.withAlpha(Color.WHITE, .92f)
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = LETTERS * Initials.scale(letters)
        val middle = SIZE / 2f - (paint.descent() + paint.ascent()) / 2f
        canvas.drawText(letters, SIZE / 2f, middle, paint)
        return bitmap
    }

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0

    private companion object {
        const val INITIALS = "initials"
        const val COVER = "cover"
        const val SIZE = 512
        const val LETTERS = 200f
    }
}
