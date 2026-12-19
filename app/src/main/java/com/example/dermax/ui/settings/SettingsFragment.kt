package com.example.dermax.ui.settings

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.example.dermax.R
import com.example.dermax.data.AppDatabase
import com.example.dermax.databinding.FragmentSettingsBinding
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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

        binding.btnBack.setOnClickListener {
            findNavController().navigateUp()
        }

        binding.btnAction.setOnClickListener {
            findNavController().navigate(R.id.profileSetupFragment)
        }

        binding.btnEditProfile.setOnClickListener {
            val bundle = Bundle().apply {
                putBoolean("editMode", true)
            }

            findNavController().navigate(
                R.id.profileSetupFragment,
                bundle
            )
        }

        binding.rowWeekly.setOnClickListener {
            findNavController().navigate(R.id.weeklyPlanFragment)
        }

        binding.rowFollowups.setOnClickListener {
            findNavController().navigate(R.id.assistantFragment)
        }

        binding.rowRescan.setOnClickListener {
            findNavController().navigate(R.id.rescanFragment)
        }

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

        loadProfile()
    }

    private fun loadProfile() {
        val appContext = requireContext().applicationContext

        viewLifecycleOwner.lifecycleScope.launch {
            val user = withContext(Dispatchers.IO) {
                AppDatabase.getInstance(appContext).userDao().getCurrent()
            }

            if (_binding == null || user == null) return@launch

            binding.tvName.text = user.name
            val locationText = if (user.location.isNotBlank()) user.location else "Location not added"
            val ageText = if (user.age > 0) "Age ${user.age}" else "Age not added"
            binding.tvLocationAge.text = "$locationText • $ageText"
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
