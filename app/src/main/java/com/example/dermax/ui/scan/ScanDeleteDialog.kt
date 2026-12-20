package com.example.dermax.ui.scan

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.example.dermax.R
import com.example.dermax.data.entity.SkinScan
import com.example.dermax.data.repository.SkinAnalysisRepository
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * The "Delete Skin Analysis?" question, shared by the Scan result screen and the Progress scan history.
 * The dialog shows the photo and the date of the scan, so the user can see WHICH one is being deleted.
 * Cancel does nothing. Delete removes only that scan (see SkinAnalysisRepository.deleteScan).
 */
object ScanDeleteDialog {

    /** "21 Dec 2026, 09:30" (old scans without an exact time show only the date). */
    fun whenText(scan: SkinScan): String =
        if (scan.createdAt > 0) SimpleDateFormat("d MMM yyyy, HH:mm", Locale.getDefault()).format(Date(scan.createdAt))
        else scan.date

    /** [onDeleted] runs after the scan is really gone, so the screen can refresh at once. */
    fun show(fragment: Fragment, scan: SkinScan, onDeleted: () -> Unit) {
        val context = fragment.requireContext()
        val appContext = context.applicationContext
        val density = context.resources.displayMetrics.density
        fun dp(v: Int) = (v * density).toInt()

        val photo = ImageView(context).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            visibility = View.GONE   // shown as soon as the photo is read; stays hidden if the file is missing
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        val label = TextView(context).apply {
            text = "Scan from ${whenText(scan)}"
            textSize = 13f
            gravity = Gravity.CENTER
            setTextColor(ContextCompat.getColor(context, R.color.dx_text))
        }
        val content = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(24), dp(4), dp(24), 0)
            addView(photo, LinearLayout.LayoutParams(dp(120), dp(120)))
            addView(label, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(8) })
        }

        MaterialAlertDialogBuilder(context)
            .setTitle("Delete Skin Analysis?")
            .setMessage("Are you sure you want to delete this skin analysis picture and its associated result?")
            .setView(content)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Delete") { _, _ -> delete(fragment, appContext, scan, onDeleted) }
            .show()

        fragment.viewLifecycleOwner.lifecycleScope.launch {
            val bitmap = withContext(Dispatchers.IO) { readSmall(scan.imagePath, 360) }
            if (bitmap != null) {
                photo.setImageBitmap(bitmap)
                photo.visibility = View.VISIBLE
            }
        }
    }

    private fun delete(fragment: Fragment, appContext: Context, scan: SkinScan, onDeleted: () -> Unit) {
        fragment.viewLifecycleOwner.lifecycleScope.launch {
            val result = runCatching { SkinAnalysisRepository(appContext).deleteScan(scan) }
            if (result.isFailure) {
                Toast.makeText(appContext, "Could not delete the skin analysis. Please try again.", Toast.LENGTH_LONG).show()
                return@launch
            }
            Toast.makeText(appContext, "Skin analysis deleted", Toast.LENGTH_SHORT).show()
            if (fragment.view != null) onDeleted()
        }
    }

    // A small copy of the saved photo. Returns null (no crash) when the file is missing or unreadable.
    private fun readSmall(path: String?, maxSide: Int): Bitmap? = runCatching {
        if (path.isNullOrBlank() || !File(path).exists()) return@runCatching null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
        BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
    }.getOrNull()
}
