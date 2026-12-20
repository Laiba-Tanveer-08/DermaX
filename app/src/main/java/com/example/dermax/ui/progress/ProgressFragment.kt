package com.example.dermax.ui.progress

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.Typeface
import android.media.ExifInterface
import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.example.dermax.R
import com.example.dermax.ai.ProgressCalculator
import com.example.dermax.ai.ProgressCalculator.Range
import com.example.dermax.ai.RoutineSchedule
import com.example.dermax.data.AppDatabase
import com.example.dermax.data.entity.SkinScan
import com.example.dermax.data.repository.RoutineBuilder
import com.example.dermax.databinding.FragmentProgressBinding
import com.example.dermax.ui.common.tip
import com.example.dermax.ui.scan.ScanDeleteDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.time.LocalDate
import java.time.LocalTime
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
        val afterPhoto: Bitmap?,
        val rangeNote: String?,             // why this filter may look like another one
        val adherence: RoutineSchedule.Adherence?,
        val history: List<SkinScan> = emptyList()   // EVERY real scan, newest first (not only the selected period)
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
        // "Run scheduled rescan" goes straight to the real face scan
        binding.btnRescan.setOnClickListener { findNavController().navigate(R.id.scanFragment) }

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

        // Clear the design-time sample texts from the layout until the real data is loaded
        binding.tvComparisonDates.text = "Loading…"
        binding.tvComparisonBadge.text = "—"
        binding.tvBeforeDate.text = "—"
        binding.tvAfterDate.text = "—"
        binding.tvBeforeStats.text = ""
        binding.tvAfterStats.text = ""
        binding.tvTrendBadge.text = "—"
        binding.tvTrendSubtitle.text = "Loading…"
        binding.tvAdherence.text = "Routine adherence —"
        binding.tvSummary.text = ""

        // Tooltips (long-press to see them)
        binding.btnAction.tip("Take a new face scan")
        binding.btnBack.tip("Go back")
        binding.filter30.tip("Show scans from the last 30 days")
        binding.filter90.tip("Show scans from the last 3 months")
        binding.filterAll.tip("Show every saved scan")
        binding.tvPeriod.tip("The dates and number of scans in the selected time filter")
        binding.tvComparisonDates.tip("Your first scan in this period compared with your latest scan")
        binding.tvComparisonBadge.tip("Change in overall skin health between the first and the latest scan. Health is 100 minus the average of acne, redness and dark-spot levels")
        binding.imgBefore.tip("Photo of your first scan in this period")
        binding.imgAfter.tip("Photo of your latest scan")
        binding.tvBeforeStats.tip("Skin health and visible spots of the first scan. Higher health is better, lower spots is better")
        binding.tvAfterStats.tip("Skin health and visible spots of the latest scan")
        binding.tvTrendBadge.tip("Overall direction: Improving, Stable or Needs attention, based on skin health change")
        binding.tvTrendSubtitle.tip("The chart shows one pair of bars per scan (or per week / month when you have many scans). Long-press a pair of bars for its numbers")
        binding.layoutBars.tip("Teal bar = skin health (higher is better). Coral bar = visible spots (lower is better)")
        binding.tvAdherence.tip("How many planned routine steps you ticked in this period")
        binding.tvSummary.tip("A plain summary of your scans and routine for this period. Not medical advice")
        binding.btnRescan.tip("Take your next scan to add a new point to this progress")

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
                    ProgressData(emptyList(), null, null, null, null, null)
                } else {
                    val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                    // Real scans only: the demo rows (sample photo, 78% / 86%) are not part of the user's progress
                    val allScans = db.skinScanDao().getRealForUser(user.id)
                    val scans = ProgressCalculator.filter(allScans, today, selectedRange)
                    val comparison = ProgressCalculator.compare(scans)

                    // Routine adherence for the same period, from the saved daily ticks
                    val todayDate = LocalDate.now()
                    val routineStart = listOfNotNull(
                        runCatching { LocalDate.parse(user.routineStartDate) }.getOrNull(),
                        RoutineBuilder.trackingStart(appContext, user.id)
                    ).maxByOrNull { it.toEpochDay() }
                    val from = selectedRange.days?.let { todayDate.minusDays(it.toLong()) }
                        ?: routineStart ?: todayDate
                    val adherence = RoutineSchedule.adherence(
                        routines = db.routineDao().getAllForUser(user.id),
                        logs = db.routineLogDao().getCompletedBetween(user.id, from.toString(), todayDate.toString()),
                        from = from, to = todayDate, today = todayDate,
                        nowMinutes = LocalTime.now().let { it.hour * 60 + it.minute },
                        routineStart = routineStart
                    )

                    ProgressData(
                        scans,
                        comparison,
                        comparison?.before?.imagePath?.let { loadThumbnail(it) },
                        (comparison?.after ?: scans.lastOrNull())?.imagePath?.let { loadThumbnail(it) },
                        ProgressCalculator.rangeNote(allScans, today, selectedRange),
                        adherence,
                        allScans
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

        // Which period is on screen, and why it may look like another filter
        binding.tvPeriod.text = ProgressCalculator.periodLine(scans)
            ?: "No scans in ${rangeName(range)}"
        binding.tvRangeNote.text = data.rangeNote.orEmpty()
        binding.tvRangeNote.visibility = if (data.rangeNote == null) View.GONE else View.VISIBLE

        // Trend chart: one pair of bars (skin health, visible spots) per scan, or per week / month
        binding.tvTrendBadge.text = comparison?.trend?.label ?: "No trend yet"
        binding.tvTrendSubtitle.text = when (scans.size) {
            0 -> "Skin health and visible spots per scan"
            1 -> "Skin health and visible spots, 1 scan"
            else -> "Skin health and visible spots across ${scans.size} scans"
        }
        binding.layoutBars.removeAllViews()
        ProgressCalculator.columns(scans, range).forEach { addBarColumn(it) }

        // Routine adherence (from the daily ticks) + summary text
        val adherence = data.adherence
        val percent = adherence?.percent
        binding.tvAdherence.visibility = View.VISIBLE
        binding.tvAdherence.text = if (percent == null) "Routine: no steps due yet" else "Routine adherence $percent%"
        val adherenceLine = if (adherence == null || percent == null) {
            "Tick your steps on Home or the Weekly Plan to track how well you follow your routine."
        } else {
            "You completed ${adherence.done} of ${adherence.planned} planned routine steps in ${rangeName(range)}."
        }
        binding.tvSummary.text = ProgressCalculator.summaryText(scans, comparison) + "\n\n" + adherenceLine

        showHistory(data.history)
    }

    // ---- Scan history: one row per saved scan, with a bin button ----

    private fun showHistory(scans: List<SkinScan>) {
        binding.layoutHistory.removeAllViews()
        binding.cardHistory.visibility = if (scans.isEmpty()) View.GONE else View.VISIBLE
        scans.forEach { addHistoryRow(it) }
    }

    private fun addHistoryRow(scan: SkinScan) {
        val context = requireContext()
        val whenText = ScanDeleteDialog.whenText(scan)

        val photo = ImageView(context).apply {
            setImageResource(R.drawable.ill_scan_face)   // placeholder; also what stays if the photo file is missing
            scaleType = ImageView.ScaleType.CENTER_CROP
            layoutParams = LinearLayout.LayoutParams(dp(56), dp(56))
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        val title = TextView(context).apply {
            text = whenText
            textSize = 14f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(ContextCompat.getColor(context, R.color.dx_text))
        }
        val subtitle = TextView(context).apply {
            text = when (scan.imageSource) {
                "CAMERA" -> "Camera photo"
                "GALLERY" -> "Gallery photo"
                else -> "Saved scan"
            }
            textSize = 12f
            alpha = 0.7f
            setTextColor(ContextCompat.getColor(context, R.color.dx_text))
        }
        val texts = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(12)
                marginEnd = dp(8)
            }
            addView(title)
            addView(subtitle)
        }
        // Same bin button as My Products
        val delete = ImageButton(context).apply {
            setBackgroundResource(R.drawable.bg_dx_circle_peach)
            setImageResource(R.drawable.ic_dx_delete)
            contentDescription = "Delete skin analysis from $whenText"
            layoutParams = LinearLayout.LayoutParams(dp(40), dp(40))
            setOnClickListener {
                // After a delete, reload so the history, before/after photos, chart and summary all update
                ScanDeleteDialog.show(this@ProgressFragment, scan) { loadProgress() }
            }
        }
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundResource(R.drawable.bg_dx_box_cream)
            setPadding(dp(10), dp(10), dp(10), dp(10))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(8) }
            addView(photo)
            addView(texts)
            addView(delete)
        }
        binding.layoutHistory.addView(row)

        // Read the small photo in the background; a missing file just keeps the placeholder
        viewLifecycleOwner.lifecycleScope.launch {
            val bitmap = withContext(Dispatchers.IO) { scan.imagePath?.let { loadThumbnail(it, 160) } }
            if (_binding != null && bitmap != null) photo.setImageBitmap(bitmap)
        }
    }

    private fun rangeName(range: Range) = when (range) {
        Range.LAST_30 -> "the last 30 days"
        Range.LAST_90 -> "the last 3 months"
        Range.ALL -> "all time"
    }

    private fun showPhoto(imageView: ImageView, bitmap: Bitmap?) {
        if (bitmap != null) imageView.setImageBitmap(bitmap)
        else imageView.setImageResource(R.drawable.ill_scan_face)
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    // One column = two bars (teal = hydration, coral = visible spots) and a date under them.
    private fun addBarColumn(column: ProgressCalculator.BarColumn) {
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
            addView(bar(column.health, R.drawable.bg_dx_bar_teal))
            addView(bar(column.spots, R.drawable.bg_dx_bar_coral))
        }
        val label = TextView(context).apply {
            setTextAppearance(R.style.Text_DermaX_Label)
            text = column.label
            setPadding(0, dp(6), 0, 0)
            gravity = Gravity.CENTER
            textAlignment = View.TEXT_ALIGNMENT_CENTER
        }
        val columnView = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            addView(bars)
            addView(label)
        }
        if (column.detail.isNotBlank()) columnView.tip(column.detail)
        binding.layoutBars.addView(columnView)
    }

    // Loads a small copy of a saved scan photo, turned upright using its EXIF tag.
    private fun loadThumbnail(path: String, maxSide: Int = 600): Bitmap? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        val options = BitmapFactory.Options().apply {
            inSampleSize = max(1, max(bounds.outWidth, bounds.outHeight) / maxSide)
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