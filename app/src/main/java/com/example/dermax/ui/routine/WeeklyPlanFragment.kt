package com.example.dermax.ui.routine

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import com.example.dermax.R
import com.example.dermax.databinding.FragmentWeeklyPlanBinding
import com.example.dermax.databinding.ItemScheduleDayBinding
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

class WeeklyPlanFragment : Fragment() {
    private var _binding: FragmentWeeklyPlanBinding? = null
    private val binding get() = _binding!!

    private var selectedDate: LocalDate = LocalDate.now()

    private fun changeWeek(weeks: Long) {
        selectedDate = selectedDate.plusWeeks(weeks)
        renderWeek()
    }

    private fun renderWeek() {
        binding.tvMonthYear.text =
            selectedDate.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH))
        binding.weekStripContainer.removeAllViews()

        val monday = selectedDate.with(DayOfWeek.MONDAY)
        for (i in 0L..6L) {
            val date = monday.plusDays(i)
            val day = ItemScheduleDayBinding.inflate(layoutInflater, binding.weekStripContainer, false)
            day.tvDayName.text = date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)
            day.tvDayNum.text = date.dayOfMonth.toString()
            day.root.isSelected = date == selectedDate
            day.root.setOnClickListener {
                selectedDate = date
                renderWeek()
            }
            binding.weekStripContainer.addView(day.root)
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentWeeklyPlanBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.btnBack.setOnClickListener { findNavController().navigateUp() }
        binding.btnAction.setOnClickListener { findNavController().navigate(R.id.assistantFragment) }

        binding.btnPrevWeek.setOnClickListener { changeWeek(-1) }
        binding.btnNextWeek.setOnClickListener { changeWeek(1) }
        renderWeek()

        val morning = listOf(binding.todo1, binding.todo2, binding.todo3)
        val night = listOf(binding.todo4, binding.todo5)
        val all = morning + night
        fun updateCounts() {
            val done = all.count { it.isSelected }
            binding.tvMorningCount.text = "${morning.count { it.isSelected }}/${morning.size}"
            binding.tvNightCount.text = "${night.count { it.isSelected }}/${night.size}"
            binding.tvCompletedCount.text = "$done/${all.size} Completed"
            binding.progressDaily.progress = done * 100 / all.size
        }
        all.forEach { todo ->
            todo.setOnClickListener {
                todo.isSelected = !todo.isSelected
                updateCounts()
            }
        }
        binding.todo1.isSelected = true
        binding.todo2.isSelected = true
        updateCounts()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
