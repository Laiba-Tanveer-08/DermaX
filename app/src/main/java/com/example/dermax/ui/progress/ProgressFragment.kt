package com.example.dermax.ui.progress

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import com.example.dermax.R
import com.example.dermax.databinding.FragmentProgressBinding

class ProgressFragment : Fragment() {
    private var _binding: FragmentProgressBinding? = null
    private val binding get() = _binding!!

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

        val filters = listOf(binding.filter30, binding.filter90, binding.filterAll)
        filters.forEach { filter ->
            filter.setOnClickListener { filters.forEach { it.isSelected = it == filter } }
        }
        binding.filter30.isSelected = true
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
