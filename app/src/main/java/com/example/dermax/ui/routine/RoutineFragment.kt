package com.example.dermax.ui.routine

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import com.example.dermax.R
import com.example.dermax.databinding.FragmentRoutineBinding

class RoutineFragment : Fragment() {
    private var _binding: FragmentRoutineBinding? = null
    private val binding get() = _binding!!

    private fun showMorning(morning: Boolean) {
        binding.tabMorning.isSelected = morning
        binding.tabNight.isSelected = !morning
        binding.listMorning.visibility = if (morning) View.VISIBLE else View.GONE
        binding.listNight.visibility = if (morning) View.GONE else View.VISIBLE
    }

    private fun expandOnClick(header: View, detail: View, arrow: View? = null) {
        header.setOnClickListener {
            val open = detail.visibility != View.VISIBLE
            detail.visibility = if (open) View.VISIBLE else View.GONE
            arrow?.rotation = if (open) 180f else 0f
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentRoutineBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.btnBack.setOnClickListener { findNavController().navigateUp() }
        binding.btnAction.setOnClickListener { findNavController().navigate(R.id.weeklyPlanFragment) }
        binding.btnWeeklyPlan.setOnClickListener { findNavController().navigate(R.id.weeklyPlanFragment) }

        binding.tabMorning.setOnClickListener { showMorning(true) }
        binding.tabNight.setOnClickListener { showMorning(false) }
        showMorning(true)

        expandOnClick(binding.stepAm1, binding.detailAm1, binding.arrowAm1)
        expandOnClick(binding.stepAm2, binding.detailAm2, binding.arrowAm2)
        expandOnClick(binding.stepAm3, binding.detailAm3, binding.arrowAm3)
        expandOnClick(binding.stepAm4, binding.detailAm4, binding.arrowAm4)
        expandOnClick(binding.stepPm1, binding.detailPm1, binding.arrowPm1)
        expandOnClick(binding.stepPm2, binding.detailPm2, binding.arrowPm2)
        expandOnClick(binding.stepPm3, binding.detailPm3, binding.arrowPm3)
        expandOnClick(binding.btnWhy1, binding.tvWhy1)
        expandOnClick(binding.btnWhy2, binding.tvWhy2)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
