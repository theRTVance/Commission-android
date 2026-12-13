package com.rtvance.commission.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import com.rtvance.commission.domain.CLAUDE_MAX_EDGE
import com.rtvance.commission.domain.markupMaxEdge
import coil3.ImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.size.Size
import coil3.toBitmap
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Bitmaps for the markup editor: load at full size (the PWA uses naturalWidth), save as WebP at 0.85 like toBlob. */
object MarkupBitmaps {
    /** Set once from the device's heap size (see [markupMaxEdge]); a phone gets the Claude size, a weak tablet less. */
    @Volatile private var maxEdge = CLAUDE_MAX_EDGE

    fun configure(context: Context) {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as android.app.ActivityManager
        maxEdge = markupMaxEdge(am.memoryClass)
    }

    suspend fun fromUrl(context: Context, loader: ImageLoader, url: String): Bitmap? = withContext(Dispatchers.IO) {
        runCatching {
            val req = ImageRequest.Builder(context).data(url).size(Size.ORIGINAL).allowHardware(false).build()
            (loader.execute(req) as? SuccessResult)?.image?.toBitmap()?.let(::editable)
        }.getOrNull()
    }

    suspend fun fromBytes(bytes: ByteArray): Bitmap? = withContext(Dispatchers.IO) {
        runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.let(::editable) }.getOrNull()
    }

    /** A mutable ARGB copy, scaled down if absurdly large. */
    private fun editable(src: Bitmap): Bitmap {
        val long = maxOf(src.width, src.height)
        if (long <= maxEdge) return src.copy(Bitmap.Config.ARGB_8888, true)
        val f = maxEdge.toFloat() / long
        return Bitmap.createScaledBitmap(src, (src.width * f).toInt(), (src.height * f).toInt(), true)
            .let { if (it.isMutable && it.config == Bitmap.Config.ARGB_8888) it else it.copy(Bitmap.Config.ARGB_8888, true) }
    }

    suspend fun toWebp(bmp: Bitmap): ByteArray = withContext(Dispatchers.Default) {
        val out = ByteArrayOutputStream()
        @Suppress("DEPRECATION")
        val format = if (Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP
        bmp.compress(format, 85, out)
        out.toByteArray()
    }
}
