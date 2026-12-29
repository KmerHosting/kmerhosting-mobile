package com.kmerhosting.app.platform

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.URL
import java.security.MessageDigest
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Profile pictures from the web, kept in memory and in the cache of the phone. Their address changes with the picture. */
object RemoteImages {
    private const val LARGEST = 5 * 1024 * 1024
    private const val SIDE = 640
    private val memory = LruCache<String, Bitmap>(16)

    private fun folder(context: Context) = File(context.cacheDir, "pictures")

    internal fun ready(url: String): Bitmap? = memory.get(url)

    internal suspend fun load(context: Context, url: String): Bitmap? = withContext(Dispatchers.IO) {
        val file = File(folder(context), MessageDigest.getInstance("SHA-256").digest(url.toByteArray()).joinToString("") { "%02x".format(it.toInt() and 255) })
        // No picture is a normal answer: the initials are shown instead.
        runCatching {
            val saved = if (file.exists()) decode(file.readBytes()) else null
            saved ?: download(url)?.let { bytes ->
                decode(bytes)?.also {
                    file.parentFile?.mkdirs()
                    file.writeBytes(bytes)
                }
            }
        }.getOrNull()?.also { memory.put(url, it) }
    }

    /** Sign-out: nothing of the customer stays on the phone. */
    fun clear(context: Context) {
        memory.evictAll()
        folder(context).deleteRecursively()
    }

    private fun download(url: String): ByteArray? {
        val connection = URL(url).openConnection() as? HttpsURLConnection ?: return null
        return try {
            connection.connectTimeout = 10_000
            connection.readTimeout = 10_000
            if (connection.responseCode != 200 || connection.contentLengthLong > LARGEST) return null
            connection.inputStream.use { input ->
                val bytes = ByteArrayOutputStream()
                val part = ByteArray(16 * 1024)
                while (true) {
                    val size = input.read(part)
                    if (size < 0) break
                    bytes.write(part, 0, size)
                    if (bytes.size() > LARGEST) return null
                }
                bytes.toByteArray()
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun decode(bytes: ByteArray): Bitmap? {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
        val shortest = minOf(options.outWidth, options.outHeight)
        if (shortest <= 0) return null
        var sample = 1
        while (shortest / (sample * 2) >= SIDE / 2) sample *= 2
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
    }
}

/** Null until the picture is there, or when there is none. Only https addresses are opened. */
@Composable
fun rememberRemoteImage(url: String?): Painter? {
    val address = url?.takeIf { it.startsWith("https://") }
    val context = LocalContext.current.applicationContext
    var bitmap by remember(address) { mutableStateOf(address?.let(RemoteImages::ready)) }
    LaunchedEffect(address) {
        if (address != null && bitmap == null) bitmap = RemoteImages.load(context, address)
    }
    val shown = bitmap
    return remember(shown) { shown?.let { BitmapPainter(it.asImageBitmap()) } }
}
