package com.example.dermax.ui.settings

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import com.example.dermax.R
import com.example.dermax.databinding.FragmentSettingsBinding
import com.google.android.material.dialog.MaterialAlertDialogBuilder

class SettingsFragment : Fragment() {
    private var _binding: FragmentSettingsBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentSettingsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.btnBack.setOnClickListener { findNavController().navigateUp() }
        binding.btnAction.setOnClickListener { findNavController().navigate(R.id.profileSetupFragment) }
        binding.btnEditProfile.setOnClickListener { findNavController().navigate(R.id.profileSetupFragment) }
        binding.rowWeekly.setOnClickListener { findNavController().navigate(R.id.weeklyPlanFragment) }
        binding.rowFollowups.setOnClickListener { findNavController().navigate(R.id.assistantFragment) }
        binding.rowRescan.setOnClickListener { findNavController().navigate(R.id.rescanFragment) }

        binding.btnLogout.setOnClickListener {
            MaterialAlertDialogBuilder(requireContext())
                .setTitle("Log out of DermaX?")
                .setMessage("You can sign in again at any time.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Log Out") { _, _ ->
                    findNavController().navigate(R.id.action_logout)
                }
                .show()
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
