package com.kmerhosting.app.platform

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.FileProvider
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import com.kmerhosting.app.ui.platform.PickedFile
import com.kmerhosting.shared.support.SupportLimits
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import kotlin.math.max
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Files that other apps may read for a moment. Emptied at sign-out. */
internal fun documents(context: Context) = File(context.cacheDir, "documents")

/**
 * Files chosen on the phone, opened, shared or saved. Without any storage permission: the customer picks
 * each file or place in Android's own window. Build it in `onCreate`: Android wants its windows declared early.
 */
class Files(private val activity: FragmentActivity) {
    private var wanted: List<String> = emptyList()
    private var onPicked: ((List<PickedFile>) -> Unit)? = null
    private val picker: ActivityResultLauncher<Array<String>> =
        activity.registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris -> picked(uris) }

    private val newDocument = NewDocument()
    private var toSave: Pair<ByteArray, (Boolean) -> Unit>? = null
    private val saver: ActivityResultLauncher<String> = activity.registerForActivityResult(newDocument) { uri -> save(uri) }

    /** Three files at most. One over 10 MB comes back empty: its size is known before reading it. */
    fun pick(types: List<String>, onPicked: (List<PickedFile>) -> Unit) {
        wanted = types
        this.onPicked = onPicked
        val shown = if ("image/jpeg" in types) types + HEIC else types
        quietly { picker.launch(shown.toTypedArray()) }
    }

    private fun picked(uris: List<Uri>) {
        val answer = onPicked ?: return
        onPicked = null
        if (uris.isEmpty()) return
        activity.lifecycleScope.launch {
            val files = withContext(Dispatchers.IO) { uris.take(SupportLimits.FILES).mapNotNull { runCatching { read(it) }.getOrNull() } }
            if (files.isNotEmpty()) answer(files)
        }
    }

    private fun read(uri: Uri): PickedFile? {
        val resolver = activity.contentResolver
        var name = uri.lastPathSegment?.substringAfterLast('/') ?: "file"
        var size = -1L
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { row ->
            if (row.moveToFirst()) {
                if (!row.isNull(0)) name = row.getString(0)
                if (!row.isNull(1)) size = row.getLong(1)
            }
        }
        val type = resolver.getType(uri).orEmpty()
        if (type in HEIC) return jpeg(uri)?.let { PickedFile(name.substringBeforeLast('.') + ".jpg", "image/jpeg", it) }
        val accepted = when {
            type in wanted -> type
            type.startsWith("text/") && "text/plain" in wanted -> "text/plain"
            else -> return null
        }
        if (size > SupportLimits.FILE_BYTES) return PickedFile(name, accepted, ByteArray(0))
        val bytes = resolver.openInputStream(uri)?.use { it.upTo(SupportLimits.FILE_BYTES) } ?: return PickedFile(name, accepted, ByteArray(0))
        return if (bytes.isEmpty()) null else PickedFile(name, accepted, bytes)
    }

    /** The whole content, or null past [limit]: some apps do not say the size of their files. */
    private fun InputStream.upTo(limit: Int): ByteArray? {
        val all = ByteArrayOutputStream()
        val part = ByteArray(64 * 1024)
        while (true) {
            val count = read(part)
            if (count < 0) return all.toByteArray()
            all.write(part, 0, count)
            if (all.size() > limit) return null
        }
    }

    /** Photos of recent phones, in a format the support team can open. */
    private fun jpeg(uri: Uri): ByteArray? {
        if (Build.VERSION.SDK_INT < 28) return null
        val picture = ImageDecoder.decodeBitmap(ImageDecoder.createSource(activity.contentResolver, uri)) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val side = max(info.size.width, info.size.height)
            if (side > LONGEST_SIDE) decoder.setTargetSize(max(1, info.size.width * LONGEST_SIDE / side), max(1, info.size.height * LONGEST_SIDE / side))
        }
        return ByteArrayOutputStream().also { picture.compress(Bitmap.CompressFormat.JPEG, 88, it) }.toByteArray()
    }

    /** Opens the file in the app the customer uses for it; without one, offers to share it. */
    fun open(name: String, type: String, bytes: ByteArray) = withFile(name, bytes) { uri ->
        val view = Intent(Intent.ACTION_VIEW).setDataAndType(uri, type).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        try {
            activity.startActivity(view)
        } catch (_: ActivityNotFoundException) {
            send(uri, type)
        }
    }

    fun share(name: String, type: String, bytes: ByteArray) = withFile(name, bytes) { send(it, type) }

    private fun send(uri: Uri, type: String) {
        val send = Intent(Intent.ACTION_SEND).setType(type).putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        // The chooser passes the right to read only through the clip.
        send.clipData = ClipData.newRawUri(null, uri)
        quietly { activity.startActivity(Intent.createChooser(send, null)) }
    }

    private fun withFile(name: String, bytes: ByteArray, use: (Uri) -> Unit) {
        activity.lifecycleScope.launch {
            val file = withContext(Dispatchers.IO) {
                val folder = documents(activity).apply { mkdirs() }
                runCatching { File(folder, safe(name)).apply { writeBytes(bytes) } }.getOrNull()
            } ?: return@launch
            use(FileProvider.getUriForFile(activity, "${activity.packageName}.files", file))
        }
    }

    /** A name given by a server or another app never leads out of the folder. */
    private fun safe(name: String) = name.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_").trimStart('.').takeLast(120).ifBlank { "file" }

    /** Lets the customer choose where to keep the file. [onDone] gets false when it was not written. */
    fun save(name: String, type: String, bytes: ByteArray, onDone: (Boolean) -> Unit) {
        toSave = bytes to onDone
        newDocument.type = type
        quietly { saver.launch(safe(name)) }
    }

    private fun save(uri: Uri?) {
        val (bytes, onDone) = toSave ?: return
        toSave = null
        // Closed without choosing a place: nothing to say.
        if (uri == null) return
        activity.lifecycleScope.launch {
            onDone(withContext(Dispatchers.IO) { runCatching { activity.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(bytes) } }.isSuccess })
        }
    }

    private inline fun quietly(block: () -> Unit) {
        try {
            block()
        } catch (_: ActivityNotFoundException) {
            // No application for this on the phone: the screen stays as it is.
        }
    }

    /** Android's contract fixes the type once for all; here each file brings its own. */
    private class NewDocument : ActivityResultContracts.CreateDocument("application/octet-stream") {
        var type = "application/octet-stream"
        override fun createIntent(context: Context, input: String): Intent = super.createIntent(context, input).setType(type)
    }

    private companion object {
        val HEIC = listOf("image/heic", "image/heif")
        const val LONGEST_SIDE = 4096
    }
}
