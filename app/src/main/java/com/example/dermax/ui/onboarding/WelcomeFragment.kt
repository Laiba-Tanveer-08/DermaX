package com.example.dermax.ui.onboarding

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import com.example.dermax.R
import com.example.dermax.databinding.FragmentWelcomeBinding

class WelcomeFragment : Fragment() {
    private var _binding: FragmentWelcomeBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentWelcomeBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        // Demo only: real Google sign-in will be added with the backend.
        binding.btnGoogle.setOnClickListener { findNavController().navigate(R.id.profileSetupFragment) }
        binding.btnStart.setOnClickListener { findNavController().navigate(R.id.profileSetupFragment) }
        binding.btnSkipHome.setOnClickListener { findNavController().navigate(R.id.homeFragment) }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
