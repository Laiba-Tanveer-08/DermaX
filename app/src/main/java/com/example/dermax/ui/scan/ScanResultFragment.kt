package com.example.dermax.ui.scan

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.example.dermax.R
import com.example.dermax.auth.SessionManager
import com.example.dermax.data.Db
import com.example.dermax.ai.skin.SkinAnalysisResult
import com.example.dermax.data.entity.SkinScan
import com.example.dermax.data.repository.SkinAnalysisRepository
import com.example.dermax.databinding.FragmentScanResultBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Shows ONE saved scan: the real photo, the summary, one row per measured feature
 * (or "Not measured" with the reason) and the next steps.
 *
 * Which scan? ScanFragment passes its id in the arguments (ARG_SCAN_ID).
 * Without an id, the newest real scan of the current user is shown.
 */
class ScanResultFragment : Fragment() {
    private var _binding: FragmentScanResultBinding? = null
    private val binding get() = _binding!!

    // The scan currently on screen (needed by the delete button)
    private var shownScan: SkinScan? = null

    /** One line in the measurements card. */
    private data class Row(val label: String, val level: String, val detail: String, val strong: Boolean)

    private class Loaded(
        val scan: SkinScan,
        val result: SkinAnalysisResult?,
        val photo: Bitmap?,
        val profileConcerns: String
    )

    // ---- loading ----

    private fun load() {
        val appContext = requireContext().applicationContext
        val wantedId = arguments?.getLong(ARG_SCAN_ID, -1L) ?: -1L

        viewLifecycleOwner.lifecycleScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                val repo = SkinAnalysisRepository(appContext)
                val scan: SkinScan? =
                    if (wantedId > 0) repo.getScan(wantedId)
                    else repo.currentUser()?.let { repo.latestReal(it.id) }
                if (scan == null) return@withContext null
                Loaded(
                    scan,
                    repo.parse(scan),
                    scan.imagePath?.let { decodeScaled(it, 900) },
                    repo.currentUser()?.concerns.orEmpty()
                )
            }
            if (_binding == null) return@launch
            if (loaded == null) {
                binding.tvSummary.text = "This scan could not be found. Please take a new scan."
                binding.btnContinue.isEnabled = false
                return@launch
            }
            render(loaded)
        }
    }

    // Reads a downsized copy of the saved photo so a big image cannot crash the app.
    private fun decodeScaled(path: String, maxSide: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
        return BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
    }

    // ---- showing ----

    private fun render(l: Loaded) {
        val s = l.scan
        shownScan = s
        // Demo scans are not the user's pictures, so they get no delete button
        binding.btnDeleteScan.visibility = if (s.isSample) View.GONE else View.VISIBLE

        binding.tvTitle.text =
            if (s.isSample) "Sample Analysis" else getString(R.string.dx_ai_face_analysis)
        binding.tvScanDate.text = "Scanned on ${s.date}"

        if (l.photo != null) {
            binding.imgScan.setImageBitmap(l.photo)
            binding.imgScan.visibility = View.VISIBLE
        } else {
            binding.imgScan.visibility = View.GONE
        }

        binding.tvSummary.text = s.summary.ifBlank { "No summary is available for this scan." }

        val steps = s.advice.split("\n").map { it.trim() }.filter { it.isNotEmpty() }
        if (steps.isEmpty()) {
            binding.cardAdvice.visibility = View.GONE
        } else {
            binding.tvAdvice.text = steps.joinToString("\n\n") { "• $it" }
            binding.cardAdvice.visibility = View.VISIBLE
        }

        val rows = if (l.result != null) rowsFromResult(l.result) else rowsFromLegacy(s)
        binding.tvMetricsNote.text = when {
            l.result != null ->
                "Measured on your phone from this one photo (${s.analysisVersion}). " +
                        "Estimates only, not a diagnosis."
            s.isSample -> "Demo values, not measured from a photo."
            else -> "Older scan: only basic values were saved."
        }
        binding.layoutMetrics.removeAllViews()
        for (row in rows) addRow(row)

        preselectConcern(l)
    }

    // ---- Step 5: choose the ONE concern to work on first ----

    // Each chip on this screen and the concern word it stands for (same words as Db.CONCERNS).
    private fun chipConcerns(): List<Pair<Int, String>> = listOf(
        R.id.chip_dark_spots to "Dark spots",
        R.id.chip_blackheads to "Blackheads",
        R.id.chip_acne to "Acne",
        R.id.chip_comedones to "Comedones",
        R.id.chip_whiteheads to "Whiteheads",
        R.id.chip_texture to "Skin texture",
        R.id.chip_dryness to "Dryness & barrier"
    )

    /**
     * Ticks one chip so the user only has to confirm. Order of choice:
     *  1. the concern they chose before,
     *  2. the first concern from their profile,
     *  3. the strongest problem found in this scan.
     */
    private fun preselectConcern(l: Loaded) {
        val saved = SessionManager.targetConcern(requireContext())
        val fromProfile = l.profileConcerns.split(",")
            .map { it.trim() }
            .firstOrNull { it in Db.CONCERNS }
        val s = l.scan
        val fromScan = when (maxOf(s.acne, s.pigmentation, s.redness)) {
            0 -> null
            s.acne -> "Acne"
            s.pigmentation -> "Dark spots"
            else -> "Dryness & barrier"
        }
        val wanted = listOf(saved, fromProfile, fromScan, "Acne")
            .firstOrNull { !it.isNullOrBlank() && it in Db.CONCERNS } ?: "Acne"
        chipConcerns().firstOrNull { it.second == wanted }?.let { binding.chipGroupConcerns.check(it.first) }
    }

    private fun saveConcernAndContinue() {
        val checkedId = binding.chipGroupConcerns.checkedChipId
        val concern = chipConcerns().firstOrNull { it.first == checkedId }?.second
        if (concern == null) {
            Toast.makeText(requireContext(), "Please pick one concern to start with", Toast.LENGTH_SHORT).show()
            return
        }
        SessionManager.setTargetConcern(requireContext(), concern)
        findNavController().navigate(R.id.productsFragment)   // step 6: your current products
    }

    private fun rowsFromResult(r: SkinAnalysisResult): List<Row> = r.metrics.map { m ->
        if (m.analyzed && m.level != null) {
            val countText = if (m.count >= 0) " (${m.count} found)" else ""
            Row(m.label, m.level.label, m.detail + countText, strong = m.level.ordinal >= 2)
        } else {
            Row(m.label, "Not measured", m.note.ifBlank { m.detail }, strong = false)
        }
    }

    // Rows for demo / pre-engine scans that have no metricsJson.
    private fun rowsFromLegacy(s: SkinScan): List<Row> {
        fun level(v: Int) = when {
            v <= 33 -> "Low"
            v <= 66 -> "Mild"
            else -> "High"
        }
        return listOf(
            Row("Acne", level(s.acne), "", s.acne > 66),
            Row("Redness", level(s.redness), "", s.redness > 66),
            Row("Dark spots", level(s.pigmentation), "${s.darkSpotCount} spots", s.pigmentation > 66),
            Row("Pores", level(s.pores), "", s.pores > 66)
        )
    }

    // Builds one row in code (no extra layout file needed).
    private fun addRow(row: Row) {
        val ctx = requireContext()
        val density = resources.displayMetrics.density
        fun dp(v: Int) = (v * density).toInt()

        val container = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundResource(R.drawable.bg_dx_box_cream)
            setPadding(dp(12), dp(12), dp(12), dp(12))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(8) }
        }

        val left = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        left.addView(TextView(ctx).apply {
            text = row.label
            textSize = 14f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(ContextCompat.getColor(ctx, R.color.dx_text))
        })
        if (row.detail.isNotBlank()) {
            left.addView(TextView(ctx).apply {
                text = row.detail
                textSize = 12f
                alpha = 0.7f
                setTextColor(ContextCompat.getColor(ctx, R.color.dx_text))
            })
        }

        val level = TextView(ctx).apply {
            text = row.level
            textSize = 12f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(
                ContextCompat.getColor(ctx, if (row.strong) R.color.dx_coral_dark else R.color.dx_teal_dark)
            )
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { marginStart = dp(10) }
        }

        container.addView(left)
        container.addView(level)
        binding.layoutMetrics.addView(container)
    }

    // ---- lifecycle ----

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentScanResultBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.btnBack.setOnClickListener { findNavController().navigateUp() }
        binding.btnAction.setOnClickListener { findNavController().navigateUp() } // "rescan" = back to Scan
        // Step 5 -> step 6: save the chosen concern, then go to "My Products"
        binding.btnContinue.setOnClickListener { saveConcernAndContinue() }
        // Delete this scan (asks first). When it is gone there is nothing left to show here, so go back.
        binding.btnDeleteScan.setOnClickListener {
            shownScan?.let { scan -> ScanDeleteDialog.show(this, scan) { findNavController().navigateUp() } }
        }
        load()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        /** Argument key: id of the SkinScans row to show (Long). */
        const val ARG_SCAN_ID = "scanId"
    }
}