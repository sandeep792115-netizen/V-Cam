package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.LruCache
import android.util.Size
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Lightweight LRU thumbnail loader optimized for 2 GB RAM devices.
 */
object ThumbnailLoader {
    private val maxKb = (Runtime.getRuntime().maxMemory() / 1024L / 10L).toInt().coerceIn(4096, 16384)
    private val cache = object : LruCache<String, Bitmap>(maxKb) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount / 1024
    }

    suspend fun loadThumbnail(
        context: Context,
        uriString: String,
        isVideo: Boolean,
        targetSize: Int = 256
    ): Bitmap? = withContext(Dispatchers.IO) {
        val key = "$uriString#$targetSize"
        cache.get(key)?.let { return@withContext it }

        val uri = Uri.parse(uriString)
        val bmp = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && uri.scheme == "content") {
                context.contentResolver.loadThumbnail(uri, Size(targetSize, targetSize), null)
            } else if (isVideo) {
                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(context, uri)
                    retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                } finally {
                    retriever.release()
                }
            } else {
                decodeSampled(context, uri, targetSize)
            }
        }.getOrNull()

        if (bmp != null) {
            cache.put(key, bmp)
        }
        bmp
    }

    suspend fun loadFullPreviewBitmap(context: Context, uriString: String, maxDim: Int = 1600): Bitmap? =
        withContext(Dispatchers.IO) {
            val uri = Uri.parse(uriString)
            runCatching { decodeSampled(context, uri, maxDim) }.getOrNull()
        }

    private fun decodeSampled(context: Context, uri: Uri, reqSize: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, bounds)
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var inSampleSize = 1
        while (bounds.outWidth / inSampleSize > reqSize * 2 || bounds.outHeight / inSampleSize > reqSize * 2) {
            inSampleSize *= 2
        }
        val opts = BitmapFactory.Options().apply {
            this.inSampleSize = inSampleSize
            inPreferredConfig = Bitmap.Config.RGB_565 // 50% lower RAM usage!
        }
        return context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, opts)
        }
    }

    fun clear() = cache.evictAll()
}
