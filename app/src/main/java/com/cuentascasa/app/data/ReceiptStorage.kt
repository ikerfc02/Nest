package com.cuentascasa.app.data

import android.content.Context
import android.net.Uri
import java.io.File
import java.util.UUID

/**
 * Stores attached receipt/invoice photos inside the app's private `files/receipts` folder.
 */
object ReceiptStorage {
    /** Copies the image at [sourceUri] into private app storage and returns its absolute path, or null on failure. */
    fun saveFromUri(context: Context, sourceUri: Uri): String? = runCatching {
        val dir = File(context.filesDir, "receipts").apply { mkdirs() }
        val target = File(dir, "${UUID.randomUUID()}.jpg")
        val input = context.contentResolver.openInputStream(sourceUri) ?: return null
        input.use { src -> target.outputStream().use { dst -> src.copyTo(dst) } }
        target.absolutePath
    }.getOrNull()

    /** Deletes a previously saved receipt file if it exists. */
    fun delete(path: String?) {
        if (path.isNullOrBlank()) return
        runCatching { File(path).delete() }
    }
}
