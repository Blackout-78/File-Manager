package com.blackout.files

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Small picture previews for the icon on the left of a photo row. */
object Thumbs {
    private val cache = object : LruCache<String, Bitmap>(8 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    private fun key(f: File, px: Int) = "${f.path}|${f.lastModified()}|$px"

    fun cached(f: File, px: Int): Bitmap? = cache.get(key(f, px))

    /** Biggest power of two that still leaves the picture at least [target] pixels on its short side. */
    fun sampleSize(w: Int, h: Int, target: Int): Int {
        var s = 1
        val short = minOf(w, h)
        while (short / (s * 2) >= target) s *= 2
        return s
    }

    /** Reads a reduced copy of the photo, turned upright. Returns null if it cannot be read. */
    fun load(f: File, px: Int): Bitmap? = try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) null
        else {
            val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight, px) }
            val raw = BitmapFactory.decodeFile(f.path, opts)
            val deg = when (ExifInterface(f.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
            val out = if (raw != null && deg != 0f)
                Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, Matrix().apply { postRotate(deg) }, true)
            else raw
            if (out != null) cache.put(key(f, px), out)
            out
        }
    } catch (e: Throwable) {
        null
    }
}

/** A photo's own preview in place of the picture icon; the normal icon shows while it loads or if it fails. */
@Composable
fun PhotoThumb(st: UiState, f: File, box: Dp) {
    val px = with(LocalDensity.current) { box.roundToPx() }
    val bmp by produceState<Bitmap?>(Thumbs.cached(f, px), f, px) {
        if (value == null) value = withContext(Dispatchers.IO) { Thumbs.load(f, px) }
    }
    val b = bmp
    if (b == null) {
        TypeIcon(st, FileType.IMAGE, box)
    } else {
        Image(
            bitmap = b.asImageBitmap(),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(box).clip(if (st.roundIcons) CircleShape else RoundedCornerShape(box / 4))
        )
    }
}
