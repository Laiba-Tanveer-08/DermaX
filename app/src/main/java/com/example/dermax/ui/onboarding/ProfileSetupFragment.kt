package com.example.dermax.ui.onboarding

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import com.example.dermax.R
import com.example.dermax.databinding.FragmentProfileSetupBinding

class ProfileSetupFragment : Fragment() {
    private var _binding: FragmentProfileSetupBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentProfileSetupBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.btnBack.setOnClickListener { findNavController().navigateUp() }
        binding.btnSkip.setOnClickListener { findNavController().navigate(R.id.homeFragment) }

        binding.btnNext.setOnClickListener {
            val fields = listOf(binding.etName, binding.etEmail, binding.etAge, binding.etLocation)
            val complete = fields.all { it.text.toString().isNotBlank() }
            binding.tvError.visibility = if (complete) View.GONE else View.VISIBLE
            if (complete) findNavController().navigate(R.id.budgetFragment)
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
