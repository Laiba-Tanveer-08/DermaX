package com.example.dermax.ui.scan

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import com.example.dermax.R
import com.example.dermax.databinding.FragmentScanResultBinding

class ScanResultFragment : Fragment() {
    private var _binding: FragmentScanResultBinding? = null
    private val binding get() = _binding!!

    private fun showZone(title: String, level: String, description: String) {
        binding.tvZoneTitle.text = title
        binding.tvZoneLevel.text = level
        binding.tvZoneDesc.text = description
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
        binding.zoneHydration.setOnClickListener {
            showZone("T-Zone • Hydration", "Good", "Hydration looks balanced. Keep using a light moisturizer.")
        }
        binding.zoneSpots.setOnClickListener {
            showZone("Left Cheek • Dark Spots", "Mild", "2 mild post-blemish dark spots detected. Gentle brightening recommended.")
        }
        binding.zoneTexture.setOnClickListener {
            showZone("Chin • Texture", "Smooth", "Texture looks mostly even in this area.")
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
