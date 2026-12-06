package io.github.machtvapps.machtunes.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import com.bumptech.glide.load.Options
import com.bumptech.glide.load.ResourceDecoder
import com.bumptech.glide.load.engine.Resource
import com.bumptech.glide.load.engine.bitmap_recycle.BitmapPool
import com.bumptech.glide.load.resource.bitmap.BitmapResource
import com.bumptech.glide.request.target.Target
import com.caverock.androidsvg.SVG
import com.caverock.androidsvg.SVGParseException
import java.io.IOException
import java.io.InputStream
import kotlin.math.roundToInt

class SvgDecoder(private val pool: BitmapPool) : ResourceDecoder<InputStream, Bitmap> {

    init {
        SVG.setInternalEntitiesEnabled(false)
    }

    override fun handles(source: InputStream, options: Options): Boolean = true

    override fun decode(source: InputStream, width: Int, height: Int, options: Options): Resource<Bitmap>? {
        val svg = try {
            SVG.getFromInputStream(source)
        } catch (e: SVGParseException) {
            throw IOException("Not an SVG picture", e)
        }
        if (svg.documentViewBox == null && svg.documentWidth > 0f && svg.documentHeight > 0f) {
            svg.setDocumentViewBox(0f, 0f, svg.documentWidth, svg.documentHeight)
        }
        val (wide, tall) = size(svg.documentAspectRatio, width, height)
        svg.documentWidth = wide.toFloat()
        svg.documentHeight = tall.toFloat()
        val bitmap = pool.get(wide, tall, Bitmap.Config.ARGB_8888)
        svg.renderToCanvas(Canvas(bitmap))
        return BitmapResource.obtain(bitmap, pool)
    }

    companion object {
        private const val ORIGINAL = 512

        fun size(aspect: Float, width: Int, height: Int): Pair<Int, Int> {
            val boxWide = if (width == Target.SIZE_ORIGINAL) ORIGINAL else width
            val boxTall = if (height == Target.SIZE_ORIGINAL) ORIGINAL else height
            if (aspect <= 0f) return boxWide to boxTall
            return if (boxWide / aspect <= boxTall) boxWide to (boxWide / aspect).roundToInt().coerceAtLeast(1)
            else (boxTall * aspect).roundToInt().coerceAtLeast(1) to boxTall
        }
    }
}
