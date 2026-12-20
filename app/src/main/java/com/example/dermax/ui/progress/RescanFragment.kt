package com.example.dermax.ui.progress

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import com.example.dermax.R
import com.example.dermax.databinding.FragmentRescanBinding

class RescanFragment : Fragment() {
    private var _binding: FragmentRescanBinding? = null
    private val binding get() = _binding!!

    private fun toast(message: String) {
        Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show()
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentRescanBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.btnBack.setOnClickListener { findNavController().navigateUp() }
        binding.btnAction.setOnClickListener { findNavController().navigate(R.id.homeFragment) }
        binding.btnCapture.setOnClickListener { findNavController().navigate(R.id.scanFragment) }
        binding.btnUpload.setOnClickListener { findNavController().navigate(R.id.scanFragment) }
        binding.btnSave.setOnClickListener { findNavController().navigate(R.id.routineFragment) }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
