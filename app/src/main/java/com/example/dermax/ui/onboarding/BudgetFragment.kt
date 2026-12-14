package com.example.dermax.ui.onboarding

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import com.example.dermax.R
import com.example.dermax.databinding.FragmentBudgetBinding

class BudgetFragment : Fragment() {
    private var _binding: FragmentBudgetBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentBudgetBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.btnBack.setOnClickListener { findNavController().navigateUp() }
        binding.btnSkip.setOnClickListener { findNavController().navigate(R.id.homeFragment) }
        binding.btnStartScan.setOnClickListener { findNavController().navigate(R.id.scanFragment) }

        val tiers = mapOf(binding.tierEssential to 25f, binding.tierBalanced to 45f, binding.tierClinical to 100f)
        fun showBudget(value: Float) {
            binding.tvBudget.text = "$" + value.toInt()
            tiers.forEach { (tier, amount) -> tier.isSelected = amount == value }
        }
        tiers.forEach { (tier, amount) ->
            tier.setOnClickListener {
                binding.sliderBudget.value = amount
                showBudget(amount)
            }
        }
        binding.sliderBudget.addOnChangeListener { _, value, _ -> showBudget(value) }
        showBudget(binding.sliderBudget.value)

        val options = listOf(binding.optionLocal, binding.optionInternational, binding.optionBoth)
        options.forEach { option ->
            option.setOnClickListener { options.forEach { it.isSelected = it == option } }
        }
        binding.optionBoth.isSelected = true
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
