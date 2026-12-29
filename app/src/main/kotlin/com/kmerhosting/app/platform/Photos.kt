package com.kmerhosting.app.platform

import android.content.ActivityNotFoundException
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.FileProvider
import androidx.fragment.app.FragmentActivity
import com.kmerhosting.app.ui.platform.PickedFile
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.concurrent.thread

/**
 * Profile picture, from the camera application or from the photo picker of Android: neither needs a permission.
 * Must be created in `onCreate`, before the activity is started: Android wants its result windows declared early.
 */
class Photos(private val activity: FragmentActivity) {
    private var waiting: ((PickedFile?) -> Unit)? = null
    private val shot get() = File(activity.cacheDir, "documents/photo.jpg")

    private val gallery = activity.registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> finish(uri) }
    private val camera = activity.registerForActivityResult(ActivityResultContracts.TakePicture()) { taken -> finish(if (taken) shotUri() else null) }

    /** Square, 320 px at most, in WebP. Null when the customer gives up or when the picture cannot be read. */
    fun pick(fromCamera: Boolean, onPicked: (PickedFile?) -> Unit) {
        waiting = onPicked
        try {
            if (fromCamera) {
                shot.parentFile?.mkdirs()
                camera.launch(shotUri())
            } else {
                gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }
        } catch (_: ActivityNotFoundException) {
            finish(null)
        }
    }

    private fun shotUri(): Uri = FileProvider.getUriForFile(activity, "${activity.packageName}.files", shot)

    private fun finish(uri: Uri?) {
        val answer = waiting
        waiting = null
        if (uri == null || answer == null) {
            shot.delete()
            answer?.invoke(null)
            return
        }
        thread(name = "photo") {
            val picture = try {
                reduce(uri)
            } catch (_: Exception) {
                null
            } catch (_: OutOfMemoryError) {
                null
            }
            shot.delete()
            activity.runOnUiThread { answer(picture) }
        }
    }

    private fun reduce(uri: Uri): PickedFile? {
        val resolver = activity.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        val shortest = minOf(bounds.outWidth, bounds.outHeight)
        if (shortest <= 0) return null
        // A camera picture is read at a fraction of its size, still twice as large as needed.
        var sample = 1
        while (shortest / (sample * 2) >= SIDE * 2) sample *= 2
        val source = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) } ?: return null
        // Some pictures say nothing about their orientation, or in a way Android does not read: they are upright.
        val orientation = runCatching { resolver.openInputStream(uri)?.use { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL) } }.getOrNull()

        val side = minOf(source.width, source.height)
        val scale = minOf(1f, SIDE.toFloat() / side)
        val upright = Matrix().apply {
            postScale(scale, scale)
            when (orientation) {
                ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> postScale(-1f, 1f)
                ExifInterface.ORIENTATION_ROTATE_180 -> postRotate(180f)
                ExifInterface.ORIENTATION_FLIP_VERTICAL -> postScale(1f, -1f)
                ExifInterface.ORIENTATION_TRANSPOSE -> { postRotate(90f); postScale(-1f, 1f) }
                ExifInterface.ORIENTATION_ROTATE_90 -> postRotate(90f)
                ExifInterface.ORIENTATION_TRANSVERSE -> { postRotate(-90f); postScale(-1f, 1f) }
                ExifInterface.ORIENTATION_ROTATE_270 -> postRotate(-90f)
            }
        }
        val square = Bitmap.createBitmap(source, (source.width - side) / 2, (source.height - side) / 2, side, side, upright, true)
        val bytes = ByteArrayOutputStream().use {
            @Suppress("DEPRECATION")
            square.compress(if (Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP, 88, it)
            it.toByteArray()
        }
        return PickedFile("photo.webp", "image/webp", bytes)
    }

    private companion object {
        const val SIDE = 320
    }
}
