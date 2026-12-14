package com.example.dermax.ui.routine

import android.graphics.Typeface
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import com.example.dermax.R
import com.example.dermax.databinding.FragmentRoutineBinding
import com.example.dermax.ui.common.PastelMeshView
import com.example.dermax.ui.common.applyTopSystemBarInset
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

class RoutineFragment : Fragment() {
    private var _binding: FragmentRoutineBinding? = null
    private val binding get() = _binding!!

    private data class TodoStep(
        val title: String,
        val subtitle: String,
        val iconRes: Int,
        val iconBgRes: Int,
        val isMorning: Boolean,
        var completed: Boolean
    )

    private var weekStartDate: LocalDate = LocalDate.of(2026, 2, 2)
    private var selectedDate: LocalDate = LocalDate.of(2026, 2, 4)

    private val todoSteps = mutableListOf(
        TodoStep(
            title = "Cleansing routine",
            subtitle = "Gentle foam cleanser",
            iconRes = R.drawable.ic_sun,
            iconBgRes = R.drawable.bg_circle_white,
            isMorning = true,
            completed = true
        ),
        TodoStep(
            title = "Apply toner",
            subtitle = "Hydrating toner",
            iconRes = R.drawable.ic_sun,
            iconBgRes = R.drawable.bg_circle_white,
            isMorning = true,
            completed = true
        ),
        TodoStep(
            title = "Use serum",
            subtitle = "Vitamin C serum",
            iconRes = R.drawable.ic_drop_serum,
            iconBgRes = R.drawable.bg_circle_mint_soft,
            isMorning = true,
            completed = false
        ),
        TodoStep(
            title = "Apply sunscreen",
            subtitle = "SPF 50+",
            iconRes = R.drawable.ic_heart_soft,
            iconBgRes = R.drawable.bg_circle_peach_soft,
            isMorning = true,
            completed = false
        ),
        TodoStep(
            title = "Moisturizer",
            subtitle = "Light gel cream",
            iconRes = R.drawable.ic_heart_soft,
            iconBgRes = R.drawable.bg_circle_peach_soft,
            isMorning = false,
            completed = false
        )
    )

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

        binding.meshBg.preset = PastelMeshView.Preset.ROUTINE
        binding.contentRoot.applyTopSystemBarInset(extraTopDp = 6)

        binding.btnBack.setOnClickListener {
            findNavController().navigateUp()
        }
        binding.btnPrevWeek.setOnClickListener {
            weekStartDate = weekStartDate.minusWeeks(1)
            selectedDate = weekStartDate.with(DayOfWeek.WEDNESDAY)
            renderWeekStrip()
        }
        binding.btnNextWeek.setOnClickListener {
            weekStartDate = weekStartDate.plusWeeks(1)
            selectedDate = weekStartDate.with(DayOfWeek.WEDNESDAY)
            renderWeekStrip()
        }

        renderWeekStrip()
        renderTodoList()
        updateCounters()
    }

    private fun renderWeekStrip() {
        val monthFormatter = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH)
        binding.tvMonthYear.text = selectedDate.format(monthFormatter)

        val container = binding.weekStripContainer
        container.removeAllViews()
        val inflater = LayoutInflater.from(requireContext())

        val darkColor = ContextCompat.getColor(requireContext(), R.color.text_dark)
        val greyColor = ContextCompat.getColor(requireContext(), R.color.text_grey)
        val whiteColor = ContextCompat.getColor(requireContext(), R.color.white)

        for (i in 0 until 7) {
            val date = weekStartDate.plusDays(i.toLong())
            val dayView = inflater.inflate(R.layout.item_schedule_day, container, false)
            val tvDayName = dayView.findViewById<TextView>(R.id.tv_day_name)
            val tvDayNum = dayView.findViewById<TextView>(R.id.tv_day_num)

            tvDayName.text = date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)
            tvDayNum.text = String.format(Locale.ENGLISH, "%02d", date.dayOfMonth)

            val isSelected = date == selectedDate
            if (isSelected) {
                tvDayName.setTextColor(darkColor)
                tvDayName.setTypeface(null, Typeface.BOLD)
                tvDayNum.setTextColor(whiteColor)
                tvDayNum.setBackgroundResource(R.drawable.bg_day_selected)
            } else {
                tvDayName.setTextColor(greyColor)
                tvDayName.setTypeface(null, Typeface.NORMAL)
                tvDayNum.setTextColor(darkColor)
                tvDayNum.background = null
            }

            dayView.setOnClickListener {
                selectedDate = date
                renderWeekStrip()
            }
            container.addView(dayView)
        }
    }

    private fun renderTodoList() {
        val container = binding.todoListContainer
        container.removeAllViews()
        val inflater = LayoutInflater.from(requireContext())

        todoSteps.forEach { step ->
            val itemView = inflater.inflate(R.layout.item_routine_todo, container, false)
            val cardRoot = itemView.findViewById<LinearLayout>(R.id.todo_card_root)
            val ivIcon = itemView.findViewById<ImageView>(R.id.iv_todo_icon)
            val tvTitle = itemView.findViewById<TextView>(R.id.tv_todo_title)
            val tvSubtitle = itemView.findViewById<TextView>(R.id.tv_todo_subtitle)
            val ivCheck = itemView.findViewById<ImageView>(R.id.iv_todo_check)

            tvTitle.text = step.title
            tvSubtitle.text = step.subtitle
            ivIcon.setImageResource(step.iconRes)
            ivIcon.setBackgroundResource(step.iconBgRes)

            applyTodoAppearance(cardRoot, ivCheck, step.completed)

            cardRoot.setOnClickListener {
                step.completed = !step.completed
                applyTodoAppearance(cardRoot, ivCheck, step.completed)
                updateCounters()
            }
            container.addView(itemView)
        }
    }

    private fun applyTodoAppearance(
        cardRoot: LinearLayout,
        ivCheck: ImageView,
        completed: Boolean
    ) {
        if (completed) {
            cardRoot.setBackgroundResource(R.drawable.bg_todo_completed)
            ivCheck.setBackgroundResource(R.drawable.bg_circle_coral)
            ivCheck.setImageResource(R.drawable.ic_check_white)
        } else {
            cardRoot.setBackgroundResource(R.drawable.bg_todo_pending)
            ivCheck.setBackgroundResource(R.drawable.bg_circle_unchecked)
            ivCheck.setImageDrawable(null)
        }
    }

    private fun updateCounters() {
        val morningDone = todoSteps.count { it.isMorning && it.completed }
        val morningTotal = todoSteps.count { it.isMorning }
        val totalDone = todoSteps.count { it.completed }

        binding.tvMorningCount.text = "$morningDone/$morningTotal"
        binding.tvNightCount.text = "${todoSteps.count { !it.isMorning && it.completed }}/3"
        binding.tvTodoCompletedCount.text = "$totalDone/${todoSteps.size} Completed"
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
