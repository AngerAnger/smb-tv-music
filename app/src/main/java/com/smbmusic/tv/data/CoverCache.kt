package com.smbmusic.tv.data

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import jcifs.CIFSContext
import jcifs.smb.SmbFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 读取封面并解码成小图，内存里缓存最近用到的若干张；同时支持 smb:// 与 content:// */
object CoverCache {

    private const val MAX_BITMAPS = 80
    private const val TARGET_SIZE = 480

    private val cache = LruCache<String, ImageBitmap>(MAX_BITMAPS)

    fun peek(url: String?): ImageBitmap? = url?.let { cache.get(it) }

    suspend fun load(
        url: String,
        appContext: Context,
        smbContext: CIFSContext?,
    ): ImageBitmap? = withContext(Dispatchers.IO) {
        cache.get(url)?.let { return@withContext it }
        runCatching {
            val bytes = when {
                url.startsWith("smb://") -> {
                    val ctx = smbContext ?: return@runCatching null
                    SmbFile(url, ctx).getInputStream().use { it.readBytes() }
                }
                else -> appContext.contentResolver.openInputStream(Uri.parse(url))
                    ?.use { it.readBytes() }
                    ?: return@runCatching null
            }
            if (bytes.isEmpty()) return@runCatching null

            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)

            var sample = 1
            while (bounds.outWidth / (sample * 2) >= TARGET_SIZE) sample *= 2

            val options = BitmapFactory.Options().apply { inSampleSize = sample }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)?.asImageBitmap()
        }.getOrNull()?.also { cache.put(url, it) }
    }
}
