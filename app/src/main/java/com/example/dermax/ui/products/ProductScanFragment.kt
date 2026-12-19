package com.example.dermax.ui.products

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import com.example.dermax.databinding.FragmentProductScanBinding

class ProductScanFragment : Fragment() {
    private var _binding: FragmentProductScanBinding? = null
    private val binding get() = _binding!!

    private fun toast(message: String) {
        Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show()
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentProductScanBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.btnBack.setOnClickListener { findNavController().navigateUp() }
        binding.btnAction.setOnClickListener { toast("Camera will be added later") }
        binding.btnScanCamera.setOnClickListener { toast("Camera will be added later") }
        binding.btnUpload.setOnClickListener { toast("Image upload will be added later") }

        binding.sampleSerum.setOnClickListener {
            binding.tvScore.text = "92% Compatible"
            binding.tvFit.text = "Fits AM Routine"
            binding.tvProductName.text = "GlowBoost Niacinamide 5% + Zinc"
            binding.tvProductType.text = "Brightening & Pore-Balancing Serum"
            binding.tvSummary.text = "Well-suited for your combination skin and dark spot goals."
            binding.tvIngredient1.text = "Niacinamide 5% (Fades dark spots)"
            binding.tvIngredient2.text = "Zinc PCA (Balances T-zone)"
            binding.tvIngredient3.text = "Panthenol (Soothes barrier)"
            binding.tvCaution.text = "No alcohol, synthetic fragrance, or essential oils detected. Patch test first."
        }
        binding.sampleScrub.setOnClickListener {
            binding.tvScore.text = "38% Compatible"
            binding.tvFit.text = "Not recommended"
            binding.tvProductName.text = "Apricot Walnut Facial Scrub"
            binding.tvProductType.text = "Physical Exfoliating Scrub"
            binding.tvSummary.text = "Coarse grains and fragrance may irritate your skin."
            binding.tvIngredient1.text = "Walnut shell powder (Physical exfoliant)"
            binding.tvIngredient2.text = "Fragrance (Possible irritant)"
            binding.tvIngredient3.text = "Glycerin (Hydrates)"
            binding.tvCaution.text = "Contains fragrance and rough particles."
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
