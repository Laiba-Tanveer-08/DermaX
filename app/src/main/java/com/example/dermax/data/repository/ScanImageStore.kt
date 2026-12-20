package com.example.dermax.data.repository

import android.content.Context
import android.graphics.Bitmap
import java.io.File

/**
 * Keeps a permanent copy of each analysed face photo in the app's private storage.
 * Only the file PATH goes into SkinScans.imagePath, never the image itself (the database stays small).
 */
object ScanImageStore {

    private const val FOLDER = "scan_images"

    private fun folder(context: Context): File = File(context.filesDir, FOLDER).apply { mkdirs() }

    /** Saves [bitmap] as a JPEG. Returns the absolute path, or null if it could not be written. Call off the main thread. */
    fun save(context: Context, bitmap: Bitmap): String? = try {
        val file = File(folder(context), "scan_${System.currentTimeMillis()}.jpg")
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        file.absolutePath
    } catch (e: Exception) {
        null
    }

    /** Deletes the image only if it is one of OUR copies. */
    fun deleteIfOwned(context: Context, path: String?) {
        if (path.isNullOrBlank()) return
        try {
            val file = File(path)
            if (file.parentFile?.canonicalPath == folder(context).canonicalPath) file.delete()
        } catch (e: Exception) {
            // a leftover image is harmless
        }
    }
}
