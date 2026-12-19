package com.example.dermax.ui.scan

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.widget.TooltipCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.example.dermax.R
import com.example.dermax.data.AppDatabase
import com.example.dermax.data.entity.SkinScan
import com.example.dermax.databinding.FragmentScanResultBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ScanResultFragment : Fragment() {
    private var _binding: FragmentScanResultBinding? = null
    private val binding get() = _binding!!

    private var scan: SkinScan? = null

    private fun showZone(title: String, level: String, description: String) {
        binding.tvZoneTitle.text = title
        binding.tvZoneLevel.text = level
        binding.tvZoneDesc.text = description
    }

    // ---- Words for the numbers ----
    private fun levelFromPercent(value: Int) = when {
        value <= 33 -> "Low"
        value <= 66 -> "Mild"
        else -> "High"
    }

    private fun levelFromCount(count: Int) = when {
        count <= 5 -> "Low"
        count <= 12 -> "Mild"
        else -> "High"
    }

    private fun hydrationLevel(value: Int) = when {
        value >= 65 -> "Good"
        value >= 45 -> "Fair"
        else -> "Low"
    }

    private fun textureLabel(value: Int) = when {
        value >= 75 -> "Smooth"
        value >= 55 -> "Fair"
        else -> "Uneven"
    }

    // ---- The three tappable zones on the face ----
    private fun showHydrationZone(s: SkinScan) {
        val level = hydrationLevel(s.hydration)
        val text = when (level) {
            "Good" -> "Hydration looks balanced. Keep using a light moisturizer."
            "Fair" -> "Hydration is average. A hydrating serum or moisturizer can help."
            else -> "Skin looks dehydrated. Add a hydrating moisturizer to your routine."
        }
        showZone("T-Zone • Hydration", level, text)
    }

    private fun showSpotsZone(s: SkinScan) {
        showZone(
            "Dark Spots",
            levelFromPercent(s.pigmentation),
            "${s.darkSpotCount} dark spots detected. Daily sunscreen and gentle brightening are recommended."
        )
    }

    private fun showTextureZone(s: SkinScan) {
        showZone(
            "Skin Texture",
            textureLabel(s.texture),
            "Texture looks about ${s.texture}% even."
        )
    }

    // Fills the whole screen with the saved scan.
    private fun render(s: SkinScan) {
        binding.tvTitle.text =
            if (s.isSample) "Sample Analysis" else getString(R.string.dx_ai_face_analysis)

        binding.tvHealthScore.text = s.healthScore.toString()
        binding.tvHydrationValue.text = "${s.hydration}%"
        binding.tvTextureLabel.text = textureLabel(s.texture)

        binding.tvAcneLevel.text = levelFromPercent(s.acne)
        binding.tvComedonesLevel.text = levelFromCount(s.comedones)
        binding.tvBlackheadsLevel.text = levelFromCount(s.blackheads)
        binding.tvWhiteheadsLevel.text = levelFromCount(s.whiteheads)
        binding.tvDarkSpotsValue.text = "${s.darkSpotCount} spots"
        binding.tvTexturePercent.text = "${s.texture}% Even"

        showSpotsZone(s)
    }

    private fun loadLatestScan() {
        val appContext = requireContext().applicationContext
        viewLifecycleOwner.lifecycleScope.launch {
            val latest = withContext(Dispatchers.IO) {
                val db = AppDatabase.getInstance(appContext)
                val user = db.userDao().getCurrent() ?: return@withContext null
                db.skinScanDao().getLatest(user.id)
            }
            if (_binding == null || latest == null) return@launch
            scan = latest
            render(latest)
        }
    }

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
        binding.btnContinue.setOnClickListener { findNavController().navigate(R.id.productsFragment) }
        binding.btnAction.setOnClickListener { findNavController().navigateUp() }

        binding.zoneHydration.setOnClickListener { scan?.let { showHydrationZone(it) } }
        binding.zoneSpots.setOnClickListener { scan?.let { showSpotsZone(it) } }
        binding.zoneTexture.setOnClickListener { scan?.let { showTextureZone(it) } }

        // Tooltips (long-press to see them)
        TooltipCompat.setTooltipText(
            binding.tvTitle,
            "This is a demo result. The real AI skin model will be added later."
        )
        TooltipCompat.setTooltipText(binding.tvHealthScore, "Overall skin health. Higher is better.")
        TooltipCompat.setTooltipText(binding.tvHydrationValue, "How hydrated your skin looks. Higher is better.")
        TooltipCompat.setTooltipText(binding.tvAcneLevel, "Low, Mild or High, based on this scan")
        TooltipCompat.setTooltipText(binding.tvDarkSpotsValue, "Number of dark spots found on your face")
        TooltipCompat.setTooltipText(binding.zoneHydration, "Tap to see hydration details")
        TooltipCompat.setTooltipText(binding.zoneSpots, "Tap to see dark spot details")
        TooltipCompat.setTooltipText(binding.zoneTexture, "Tap to see texture details")

        loadLatestScan()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}