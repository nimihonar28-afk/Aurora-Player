package com.aurora.player.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.BitmapDrawable
import android.media.MediaMetadataRetriever
import android.os.Build
import android.util.Size
import coil.ImageLoader
import coil.decode.DataSource
import coil.fetch.DrawableResult
import coil.fetch.FetchResult
import coil.fetch.Fetcher
import coil.key.Keyer
import coil.request.Options
import java.io.IOException

/**
 * کاور را فقط از منابع محلی می‌خواند:
 * ۱) تصویر کوچک MediaStore (اندروید ۱۰+)  ۲) آدرس albumart  ۳) تصویر جاسازی‌شده در خود فایل
 */
class AlbumArtFetcher(private val data: AlbumArtKey, private val options: Options) : Fetcher {

    override suspend fun fetch(): FetchResult {
        val ctx = options.context
        val bitmap: Bitmap = loadThumb() ?: loadAlbumUri() ?: loadEmbedded()
            ?: throw IOException("No artwork")
        return DrawableResult(
            drawable = BitmapDrawable(ctx.resources, bitmap),
            isSampled = true,
            dataSource = DataSource.DISK,
        )
    }

    private fun loadThumb(): Bitmap? {
        if (Build.VERSION.SDK_INT < 29) return null
        return runCatching {
            options.context.contentResolver.loadThumbnail(data.songUri, Size(600, 600), null)
        }.getOrNull()
    }

    private fun loadAlbumUri(): Bitmap? {
        val uri = data.albumArtUri ?: return null
        return runCatching {
            options.context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
        }.getOrNull()
    }

    private fun loadEmbedded(): Bitmap? = runCatching {
        val r = MediaMetadataRetriever()
        try {
            r.setDataSource(options.context, data.songUri)
            val bytes = r.embeddedPicture ?: return@runCatching null
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= 600) sample *= 2
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
        } finally {
            runCatching { r.release() }
        }
    }.getOrNull()

    class Factory : Fetcher.Factory<AlbumArtKey> {
        override fun create(data: AlbumArtKey, options: Options, imageLoader: ImageLoader): Fetcher =
            AlbumArtFetcher(data, options)
    }
}

class AlbumArtKeyer : Keyer<AlbumArtKey> {
    override fun key(data: AlbumArtKey, options: Options): String = "art:${data.songUri}"
}
