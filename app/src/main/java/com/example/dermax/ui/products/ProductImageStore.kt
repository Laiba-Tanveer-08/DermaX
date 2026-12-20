package com.example.dermax.ui.products

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import java.io.File

/**
 * Keeps a permanent copy of the scanned label photo.
 *
 * Why: the camera photo is stored in the app CACHE, which Android may clear at any time,
 * and a gallery Uri may stop working later. A copy in filesDir stays until we delete it.
 * Only the file path is stored in Products.imagePath.
 */
object ProductImageStore {

    private const val FOLDER = "product_images"

    private fun folder(context: Context): File =
        File(context.filesDir, FOLDER).apply { mkdirs() }

    /** Copies the image behind [uri] into the app's private storage. Returns the path or null. Call off the main thread. */
    fun saveCopy(context: Context, uri: Uri): String? {
        return try {
            val target = File(folder(context), "product_${System.currentTimeMillis()}.jpg")
            context.contentResolver.openInputStream(uri)?.use { input ->
                target.outputStream().use { output -> input.copyTo(output) }
            } ?: return null
            target.absolutePath
        } catch (e: Exception) {
            null
        }
    }

    /** Deletes the image only if it is one of OUR copies. */
    fun deleteIfOwned(context: Context, path: String?) {
        if (path.isNullOrBlank()) return
        try {
            val file = File(path)
            if (file.parentFile?.canonicalPath == folder(context).canonicalPath) {
                file.delete()
            }
        } catch (e: Exception) {
            // ignore: a leftover image is harmless
        }
    }

    /** Loads a small, correctly rotated bitmap for a list row. Call off the main thread. */
    fun loadThumbnail(path: String?, sizePx: Int): Bitmap? {
        if (path.isNullOrBlank()) return null
        val file = File(path)
        if (!file.exists()) return null

        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, bounds)

            var sample = 1
            while (bounds.outWidth / (sample * 2) >= sizePx && bounds.outHeight / (sample * 2) >= sizePx) {
                sample *= 2
            }

            val options = BitmapFactory.Options().apply { inSampleSize = sample }
            val bitmap = BitmapFactory.decodeFile(path, options) ?: return null

            val rotation = when (
                ExifInterface(path).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            ) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }

            if (rotation == 0f) bitmap
            else Bitmap.createBitmap(
                bitmap, 0, 0, bitmap.width, bitmap.height,
                Matrix().apply { postRotate(rotation) }, true
            )
        } catch (e: Exception) {
            null
        }
    }
}
