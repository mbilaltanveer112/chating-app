package com.example.data.local

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import com.example.util.MediaUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/**
 * Persists user-selected gallery chat wallpapers inside app-private storage
 * (`filesDir/wallpapers/`) so they remain readable across restarts after
 * Android Photo Picker URI grants expire.
 */
object ChatWallpaperStore {
    private const val WALLPAPERS_DIR = "wallpapers"
    private val SAFE_KEY_REGEX = Regex("^[a-zA-Z0-9._-]{1,64}$")

    fun isSafeKey(key: String?): Boolean =
        !key.isNullOrBlank() && !key.contains("..") && SAFE_KEY_REGEX.matches(key)

    fun resolveFile(context: Context, key: String?): File? {
        if (!isSafeKey(key)) return null
        val dir = File(context.applicationContext.filesDir, WALLPAPERS_DIR)
        val file = File(dir, key!!)
        return file.takeIf { it.exists() && it.isFile }
    }

    suspend fun importFromUri(context: Context, uri: Uri): String? = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val bitmap = MediaUtils.uriToBitmap(appContext, uri, maxDimension = 1600) ?: return@withContext null
        try {
            val dir = File(appContext.filesDir, WALLPAPERS_DIR).apply { mkdirs() }
            val shortId = UUID.randomUUID().toString().replace("-", "").take(10)
            val fileName = "wp_${System.currentTimeMillis()}_$shortId.jpg"
            val target = File(dir, fileName)
            FileOutputStream(target).use { out ->
                val saved = bitmap.compress(Bitmap.CompressFormat.JPEG, 88, out)
                if (!saved) {
                    target.delete()
                    return@withContext null
                }
            }
            fileName
        } catch (_: Exception) {
            null
        } finally {
            if (!bitmap.isRecycled) {
                bitmap.recycle()
            }
        }
    }

    suspend fun deleteByKey(context: Context, key: String?) = withContext(Dispatchers.IO) {
        if (!isSafeKey(key)) return@withContext
        runCatching {
            val file = File(File(context.applicationContext.filesDir, WALLPAPERS_DIR), key!!)
            if (file.exists()) file.delete()
        }
    }
}
