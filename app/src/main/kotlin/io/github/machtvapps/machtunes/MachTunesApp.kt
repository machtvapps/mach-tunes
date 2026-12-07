package io.github.machtvapps.machtunes

import android.app.Application
import android.graphics.Bitmap
import com.bumptech.glide.Glide
import com.bumptech.glide.Registry
import io.github.machtvapps.machtunes.home.HomeChannels
import io.github.machtvapps.machtunes.radio.Radio
import io.github.machtvapps.machtunes.ui.Look
import io.github.machtvapps.machtunes.ui.Materials
import io.github.machtvapps.machtunes.ui.SvgDecoder
import java.io.InputStream

class MachTunesApp : Application() {

    override fun onCreate() {
        super.onCreate()
        Look.load(this)
        Materials.prepare(this)
        Radio.prepare(this)
        HomeChannels.start(this)
        val glide = Glide.get(this)
        glide.registry.append(Registry.BUCKET_BITMAP, InputStream::class.java, Bitmap::class.java, SvgDecoder(glide.bitmapPool))
    }
}
