package com.example.dermax.ui.routine

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.example.dermax.R
import com.example.dermax.ai.RoutineGenerator
import com.example.dermax.data.AppDatabase
import com.example.dermax.data.Db
import com.example.dermax.data.entity.Routine
import com.example.dermax.databinding.FragmentRoutineBinding
import com.example.dermax.databinding.ItemRoutineStepBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class RoutineFragment : Fragment() {
    private var _binding: FragmentRoutineBinding? = null
    private val binding get() = _binding!!

    private val generator = RoutineGenerator()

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

    /**
     * Loads the routine from the database and shows it.
     * If the user has no routine yet (or regenerate = true), it is generated
     * from the user's owned products and saved first.
     */
    private fun loadRoutine(regenerate: Boolean) {
        val appContext = requireContext().applicationContext
        viewLifecycleOwner.lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                val db = AppDatabase.getInstance(appContext)
                val user = db.userDao().getCurrent() ?: return@withContext null
                val routineDao = db.routineDao()

                var morning = routineDao.getSteps(user.id, Db.MORNING)
                var night = routineDao.getSteps(user.id, Db.NIGHT)

                if (regenerate || (morning.isEmpty() && night.isEmpty())) {
                    val owned = db.productDao().getForUser(user.id)
                    val generated = generator.generate(user, owned)
                    routineDao.clear(user.id, Db.MORNING)
                    routineDao.clear(user.id, Db.NIGHT)
                    generated.forEach { routineDao.insert(it) }
                    morning = routineDao.getSteps(user.id, Db.MORNING)
                    night = routineDao.getSteps(user.id, Db.NIGHT)
                }
                Pair(morning, night)
            } ?: return@launch

            // The screen may have been closed while we were loading
            val b = _binding ?: return@launch
            showSteps(b.listMorning, result.first)
            showSteps(b.listNight, result.second)

            if (regenerate) {
                Toast.makeText(appContext, "Routine regenerated", Toast.LENGTH_SHORT).show()
            }
        }
    }

    // Replaces the hard-coded rows of one list with rows built from the database.
    private fun showSteps(container: LinearLayout, steps: List<Routine>) {
        // Child 0 is the header (title + step count). Everything after it is removed.
        if (container.childCount > 1) {
            container.removeViews(1, container.childCount - 1)
        }
        val header = container.getChildAt(0) as ViewGroup
        (header.getChildAt(1) as TextView).text = "${steps.size} steps"

        steps.forEachIndexed { index, step ->
            container.addView(buildStepRow(container, index, step))
        }
    }

    private fun buildStepRow(parent: ViewGroup, index: Int, step: Routine): View {
        val row = ItemRoutineStepBinding.inflate(layoutInflater, parent, false)
        row.tvStepNumber.text = (index + 1).toString()
        row.tvStepNumber.setBackgroundResource(
            if (index % 2 == 0) R.drawable.bg_dx_circle_mint else R.drawable.bg_dx_circle_peach
        )
        row.tvStepName.text = step.productName
        row.tvStepMeta.text = metaText(step)
        row.tvStepDetail.text = detailText(step)
        expandOnClick(row.root, row.tvStepDetail, row.ivStepArrow)
        return row.root
    }

    // Example: "Serum • 3x per week (Mon, Wed, Fri) • 21:10"
    private fun metaText(step: Routine): String {
        val frequency = if (step.days == Db.DAILY) step.frequency
        else "${step.frequency} (${dayNames(step.days)})"
        return listOf(step.category, frequency, step.time)
            .filter { it.isNotBlank() }
            .joinToString(" • ")
    }

    // Text shown when the step is opened: why it is in the routine + how to use it.
    private fun detailText(step: Routine): String {
        val parts = mutableListOf(step.reason, step.instructions)
        if (step.productId == null) {
            parts += "You do not own this product yet. Add one in My Products."
        }
        return parts.filter { it.isNotBlank() }.joinToString("\n\n")
    }

    // "MON,WED,FRI" -> "Mon, Wed, Fri"
    private fun dayNames(days: String): String =
        days.split(",").joinToString(", ") { day ->
            day.trim().lowercase().replaceFirstChar { it.uppercase() }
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

        // Recommended additions (Part 5 will fill these in from the database)
        expandOnClick(binding.btnWhy1, binding.tvWhy1)
        expandOnClick(binding.btnWhy2, binding.tvWhy2)

        // TEMPORARY testing shortcut: long-press the title to rebuild the routine.
        // Warning: this also clears the ticked-off history of the old routine steps.
        binding.tvTitle.setOnLongClickListener {
            loadRoutine(regenerate = true)
            true
        }

        loadRoutine(regenerate = false)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}