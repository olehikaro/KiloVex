package dev.oleghikaro.kilovex.data

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/**
 * Photo picker URIs are only readable for a short time, so picked photos are copied
 * into the app's private storage and the database keeps the link to that copy.
 */
object PhotoStore {
    private fun dir(context: Context) = File(context.filesDir, "photos")

    /** Returns the file:// URI of the private copy, or null if the photo could not be read. */
    suspend fun import(context: Context, source: Uri): String? = withContext(Dispatchers.IO) {
        val target = File(dir(context).apply { mkdirs() }, "${UUID.randomUUID()}.img")
        val copied = runCatching {
            context.contentResolver.openInputStream(source)?.use { input ->
                target.outputStream().use { input.copyTo(it) }
            } ?: 0L
        }.getOrDefault(0L)
        if (copied > 0L) Uri.fromFile(target).toString() else {
            target.delete()
            null
        }
    }

    /** Deletes a private copy; links that do not point into our photo folder are ignored. */
    suspend fun delete(context: Context, uri: String?) {
        withContext(Dispatchers.IO) {
            val path = uri?.let { Uri.parse(it) }?.takeIf { it.scheme == "file" }?.path ?: return@withContext
            val file = File(path)
            if (file.parentFile?.canonicalPath == dir(context).canonicalPath) file.delete()
        }
    }
}
