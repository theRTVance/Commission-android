package com.rtvance.commission.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import com.rtvance.commission.data.repo.PhotoFile
import com.rtvance.commission.domain.sampleSize
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Decodes a picked/captured image, applies EXIF rotation, scales the long edge to [maxEdge], and
 * re-encodes as JPEG. Phone photos are several MB; the server converts to WebP anyway.
 */
object ImageDownscaler {
    /** One photo is decoded at a time: picking five from the gallery used to decode all five at once, several MB each, on a tablet already near its memory limit. */
    private val one = Mutex()

    suspend fun load(context: Context, uri: Uri, name: String, maxEdge: Int = 1600): PhotoFile? =
        withContext(Dispatchers.IO) {
            one.withLock { decode(context, uri, name, maxEdge) }
        }

    private fun decode(context: Context, uri: Uri, name: String, maxEdge: Int): PhotoFile? =
            runCatching {
                val resolver = context.contentResolver
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null

                val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight, maxEdge) }
                var bmp = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) } ?: return@runCatching null

                val orientation = resolver.openInputStream(uri)?.use {
                    ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
                } ?: ExifInterface.ORIENTATION_NORMAL
                val matrix = Matrix()
                when (orientation) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
                    ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
                    ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
                    ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
                    ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
                }
                val long = maxOf(bmp.width, bmp.height)
                if (long > maxEdge) {
                    val f = maxEdge.toFloat() / long
                    matrix.postScale(f, f)
                }
                if (!matrix.isIdentity) {
                    val out = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, matrix, true)
                    if (out !== bmp) bmp.recycle()
                    bmp = out
                }
                val bytes = ByteArrayOutputStream().also { bmp.compress(Bitmap.CompressFormat.JPEG, 85, it) }.toByteArray()
                bmp.recycle()
                PhotoFile(name, bytes)
            }.getOrNull()
}
