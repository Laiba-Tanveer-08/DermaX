package com.example.dermax.ui.home

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import com.example.dermax.R
import com.example.dermax.databinding.FragmentHomeBinding

class HomeFragment : Fragment() {
    private var _binding: FragmentHomeBinding? = null
    private val binding get() = _binding!!

    private fun toast(message: String) {
        Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show()
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentHomeBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.btnStartAnalysis.setOnClickListener { findNavController().navigate(R.id.scanFragment) }
        binding.tileRoutine.setOnClickListener { findNavController().navigate(R.id.routineFragment) }
        binding.tileShelf.setOnClickListener { findNavController().navigate(R.id.productsFragment) }
        binding.tileScan.setOnClickListener { findNavController().navigate(R.id.productScanFragment) }
        binding.tileChat.setOnClickListener { findNavController().navigate(R.id.assistantFragment) }
        binding.btnWeeklyPlan.setOnClickListener { findNavController().navigate(R.id.weeklyPlanFragment) }
        binding.btnProgress.setOnClickListener { findNavController().navigate(R.id.progressFragment) }
        binding.cardFollowup.setOnClickListener { findNavController().navigate(R.id.assistantFragment) }
        binding.cardRescan.setOnClickListener { findNavController().navigate(R.id.rescanFragment) }
        binding.btnNotifications.setOnClickListener { toast("No new skin alerts today") }

        val steps = listOf(binding.stepCleanser, binding.stepSerum)
        fun updateCount() {
            binding.tvRoutineCount.text = "${steps.count { it.isSelected }}/${steps.size} AM Done"
        }
        steps.forEach { step ->
            step.setOnClickListener {
                step.isSelected = !step.isSelected
                updateCount()
            }
        }
        binding.stepCleanser.isSelected = true
        updateCount()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
