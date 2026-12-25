package com.bingwall

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

object WallpaperImageLoader {
    private val cache = object : LruCache<String, Bitmap>(12 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    suspend fun loadThumb(context: Context, entry: ManualEntry): Bitmap? {
        if (entry.startdate.isBlank()) return null
        val key = "thumb:${entry.startdate}"
        cache.get(key)?.let { return it }
        return withContext(Dispatchers.IO) {
            cache.get(key)?.let { return@withContext it }
            val bitmap = decodeThumb(context, entry)
            if (bitmap != null) cache.put(key, bitmap)
            bitmap
        }
    }

    suspend fun loadHero(context: Context, startdate: String): Bitmap? {
        val key = "hero:${startdate.ifBlank { "latest" }}"
        cache.get(key)?.let { return it }
        return withContext(Dispatchers.IO) {
            cache.get(key)?.let { return@withContext it }
            val bitmap = decodeHero(context, startdate)
            if (bitmap != null) cache.put(key, bitmap)
            bitmap
        }
    }

    private fun decodeThumb(context: Context, entry: ManualEntry): Bitmap? {
        return try {
            val thumb = ManualWallpaper.thumbSource(context, entry.startdate)
            if (thumb != null && thumb.isFile) {
                return decodeFile(thumb, 300)
            }
            if (entry.cached) {
                val cached = ManualWallpaper.findAnyCachedFile(context, entry.startdate)
                if (cached != null && cached.isFile) {
                    return decodeFile(cached, 300)
                }
            }
            if (!entry.hasRemote()) return null
            val dir = File(context.filesDir, "thumbs").apply { mkdirs() }
            val target = File(dir, "${entry.startdate.ifBlank { "img" }}.jpg")
            if (!target.isFile || target.length() < 1024L) {
                Http.download(
                    ManualStore.thumbUrl(entry),
                    target,
                    2L * 1024L * 1024L,
                    System.currentTimeMillis() + 15_000L,
                )
            }
            if (target.isFile && target.length() > 1024L) decodeFile(target, 300) else null
        } catch (_: Throwable) {
            null
        }
    }

    private fun decodeHero(context: Context, startdate: String): Bitmap? {
        return try {
            val latest = File(context.filesDir, "latest.jpg")
            if (latest.isFile && latest.length() > 1024L) {
                val state = State.load(context.filesDir)
                if (startdate.isBlank() || state.startdate == startdate) {
                    decodeFile(latest, 1080)?.let { return it }
                }
            }
            listOf(ManualWallpaper.findAnyCachedFile(context, startdate))
                .firstOrNull { it != null && it.isFile }
                ?.let { return decodeFile(it, 1080) }
            val dir = File(context.filesDir, "thumbs").apply { mkdirs() }
            val target = File(dir, "${startdate.ifBlank { "img" }}.jpg")
            if (target.isFile && target.length() > 1024L) {
                decodeFile(target, 1080)
            } else null
        } catch (_: Throwable) {
            null
        }
    }

    private fun decodeFile(file: File, maxWidth: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / sample > maxWidth * 2) sample *= 2
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        return BitmapFactory.decodeFile(file.absolutePath, opts)
    }
}
