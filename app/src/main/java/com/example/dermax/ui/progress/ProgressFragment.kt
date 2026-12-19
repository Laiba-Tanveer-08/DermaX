package com.example.dermax.ui.progress

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.widget.TooltipCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.example.dermax.R
import com.example.dermax.ai.ProgressCalculator
import com.example.dermax.ai.ProgressCalculator.Range
import com.example.dermax.data.AppDatabase
import com.example.dermax.data.entity.SkinScan
import com.example.dermax.databinding.FragmentProgressBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max

class ProgressFragment : Fragment() {
    private var _binding: FragmentProgressBinding? = null
    private val binding get() = _binding!!

    private var range = Range.LAST_30
    private var loadJob: Job? = null

    // Everything the screen needs, prepared in the background.
    private class ProgressData(
        val scans: List<SkinScan>,          // oldest first
        val comparison: ProgressCalculator.Comparison?,
        val beforePhoto: Bitmap?,
        val afterPhoto: Bitmap?
    )

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentProgressBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.btnBack.setOnClickListener { findNavController().navigateUp() }
        binding.btnAction.setOnClickListener { findNavController().navigate(R.id.scanFragment) }
        binding.btnRescan.setOnClickListener { findNavController().navigate(R.id.rescanFragment) }

        // Time filters: tapping one reloads the screen for that period.
        val filters = mapOf(
            binding.filter30 to Range.LAST_30,
            binding.filter90 to Range.LAST_90,
            binding.filterAll to Range.ALL
        )
        filters.forEach { (filterView, filterRange) ->
            filterView.setOnClickListener {
                range = filterRange
                filters.keys.forEach { it.isSelected = it == filterView }
                loadProgress()
            }
        }
        binding.filter30.isSelected = true

        // Tooltips (long-press to see them)
        TooltipCompat.setTooltipText(binding.btnAction, "Take a new face scan")
        TooltipCompat.setTooltipText(binding.btnBack, "Go back")
        TooltipCompat.setTooltipText(binding.filter30, "Show scans from the last 30 days")
        TooltipCompat.setTooltipText(binding.filter90, "Show scans from the last 3 months")
        TooltipCompat.setTooltipText(binding.filterAll, "Show every saved scan")

        // Routine adherence is not calculated yet, so hide the old sample number.
        binding.tvAdherence.visibility = View.GONE

        loadProgress()
    }

    // Reads the saved scans in the background, then fills the screen.
    private fun loadProgress() {
        loadJob?.cancel()
        val appContext = requireContext().applicationContext
        val selectedRange = range

        loadJob = viewLifecycleOwner.lifecycleScope.launch {
            val data = withContext(Dispatchers.IO) {
                val db = AppDatabase.getInstance(appContext)
                val user = db.userDao().getCurrent()
                if (user == null) {
                    ProgressData(emptyList(), null, null, null)
                } else {
                    val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                    val scans = ProgressCalculator.filter(
                        db.skinScanDao().getForUser(user.id), today, selectedRange
                    )
                    val comparison = ProgressCalculator.compare(scans)
                    ProgressData(
                        scans,
                        comparison,
                        comparison?.before?.imagePath?.let { loadThumbnail(it) },
                        (comparison?.after ?: scans.lastOrNull())?.imagePath?.let { loadThumbnail(it) }
                    )
                }
            }
            if (_binding == null) return@launch
            showProgress(data)
        }
    }

    private fun showProgress(data: ProgressData) {
        val scans = data.scans
        val comparison = data.comparison
        val latest = scans.lastOrNull()

        // Before / after cards
        if (comparison != null) {
            binding.tvComparisonDates.text = ProgressCalculator.comparisonTitle(comparison)
            binding.tvComparisonBadge.text = ProgressCalculator.badgeText(comparison)
            binding.tvBeforeDate.text = ProgressCalculator.shortDate(comparison.before.date)
            binding.tvBeforeStats.text = ProgressCalculator.statsLine(comparison.before)
        } else {
            binding.tvComparisonDates.text =
                if (latest == null) "No scans in this period" else "Only one scan so far"
            binding.tvComparisonBadge.text = "—"
            binding.tvBeforeDate.text = "—"
            binding.tvBeforeStats.text = "No earlier scan"
        }
        binding.tvAfterDate.text = latest?.let { ProgressCalculator.shortDate(it.date) } ?: "—"
        binding.tvAfterStats.text = latest?.let { ProgressCalculator.statsLine(it) } ?: "Take a scan"
        showPhoto(binding.imgBefore, data.beforePhoto)
        showPhoto(binding.imgAfter, data.afterPhoto)

        // Trend chart: one pair of bars (hydration, visible spots) per scan
        binding.tvTrendBadge.text = comparison?.trend?.label ?: "No trend yet"
        binding.tvTrendSubtitle.text = when (scans.size) {
            0 -> "Hydration and visible spots per scan"
            1 -> "Hydration and visible spots, 1 scan"
            else -> "Hydration and visible spots across ${scans.size} scans"
        }
        binding.layoutBars.removeAllViews()
        ProgressCalculator.barScans(scans).forEach { addBarColumn(it) }

        // Summary text
        binding.tvSummary.text = ProgressCalculator.summaryText(scans, comparison)
    }

    private fun showPhoto(imageView: ImageView, bitmap: Bitmap?) {
        if (bitmap != null) imageView.setImageBitmap(bitmap)
        else imageView.setImageResource(R.drawable.ill_scan_face)
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    // One column = two bars (teal = hydration, coral = visible spots) and a date under them.
    private fun addBarColumn(scan: SkinScan) {
        val context = requireContext()

        fun bar(percent: Int, backgroundRes: Int) = View(context).apply {
            setBackgroundResource(backgroundRes)
            layoutParams = LinearLayout.LayoutParams(dp(10), max(dp(4), dp(percent))).apply {
                marginEnd = dp(3)
            }
        }

        val bars = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.BOTTOM
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(100))
            addView(bar(scan.hydration, R.drawable.bg_dx_bar_teal))
            addView(bar(scan.pigmentation, R.drawable.bg_dx_bar_coral))
        }
        val label = TextView(context).apply {
            setTextAppearance(R.style.Text_DermaX_Label)
            text = ProgressCalculator.shortDate(scan.date)
            setPadding(0, dp(6), 0, 0)
        }
        val column = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            addView(bars)
            addView(label)
        }
        binding.layoutBars.addView(column)
    }

    // Loads a small copy of a saved scan photo, turned upright using its EXIF tag.
    private fun loadThumbnail(path: String): Bitmap? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        val options = BitmapFactory.Options().apply {
            inSampleSize = max(1, max(bounds.outWidth, bounds.outHeight) / 600)
        }
        val bitmap = BitmapFactory.decodeFile(path, options) ?: return@runCatching null

        val degrees = when (
            ExifInterface(path).getAttributeInt(
                ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL
            )
        ) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        if (degrees == 0f) bitmap
        else Bitmap.createBitmap(
            bitmap, 0, 0, bitmap.width, bitmap.height,
            Matrix().apply { postRotate(degrees) }, true
        )
    }.getOrNull()

    override fun onDestroyView() {
        super.onDestroyView()
        loadJob?.cancel()
        _binding = null
    }
}