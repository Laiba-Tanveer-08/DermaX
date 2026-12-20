package com.example.dermax.ui.routine

import android.view.LayoutInflater
import android.view.View
import android.widget.LinearLayout
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.example.dermax.R
import com.example.dermax.ai.RoutineSchedule
import com.example.dermax.data.repository.RoutineTracker
import com.example.dermax.data.repository.RoutineTracker.TodayStep
import com.example.dermax.databinding.ItemTodayStepBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

/**
 * Draws the tickable routine rows for one day and saves every tick.
 * Home ("Today's routine") and the Weekly plan both use it, so a tick made on one screen
 * is already there on the other.
 */
class TodayStepRows(
    private val fragment: Fragment,
    private val userId: Long,
    private val date: LocalDate,
    /** false for days in the future: the step is shown but cannot be ticked yet */
    private val canTick: Boolean,
    /** called after every tick, so the screen can refresh its counters */
    private val onChanged: () -> Unit
) {
    /** All rows drawn so far (morning and night), to read the counts from. */
    val rows = mutableListOf<Row>()

    class Row(val binding: ItemTodayStepBinding, var step: TodayStep, val night: Boolean, val canTick: Boolean) {
        fun render() {
            val r = step.routine
            binding.tvStepTitle.text = r.productName
            binding.tvStepSubtitle.text = when {
                step.completed -> "Completed" + if (step.completedAt.isNotBlank()) " at ${step.completedAt}" else ""
                !canTick -> listOf(r.category, RoutineSchedule.clock12(r.time), "Planned")
                    .filter { it.isNotBlank() }.joinToString(" • ")
                else -> listOf(r.category, RoutineSchedule.clock12(r.time))
                    .filter { it.isNotBlank() }.joinToString(" • ")
            }
            binding.root.isSelected = step.completed
            binding.root.alpha = if (canTick) 1f else 0.6f
        }
    }

    /** Replaces everything in [container] with one row per step. */
    fun show(container: LinearLayout, steps: List<TodayStep>, night: Boolean) {
        container.removeAllViews()
        val inflater = LayoutInflater.from(container.context)
        steps.forEach { step ->
            val binding = ItemTodayStepBinding.inflate(inflater, container, false)
            if (night) binding.ivStepIcon.setImageResource(R.drawable.ic_moon)
            val row = Row(binding, step, night, canTick)
            row.render()
            binding.root.setOnClickListener { toggle(row) }
            container.addView(binding.root)
            rows += row
        }
    }

    fun clear() = rows.clear()

    private fun toggle(row: Row) {
        if (!canTick) {
            Toast.makeText(fragment.requireContext(), "You can tick this step on the day.", Toast.LENGTH_SHORT).show()
            return
        }
        val before = row.step
        val wantDone = !before.completed
        val appContext = fragment.requireContext().applicationContext

        // Show the change straight away, then save it
        row.step = before.copy(completed = wantDone, completedAt = "")
        row.render()
        onChanged()

        fragment.viewLifecycleOwner.lifecycleScope.launch {
            val savedAt = try {
                // NonCancellable: the tick is saved even if the user leaves the screen right away
                withContext(NonCancellable + Dispatchers.IO) {
                    RoutineTracker.setCompleted(appContext, userId, before.routine.id, date, wantDone)
                }
            } catch (e: Exception) {
                null
            }
            if (savedAt == null) {
                row.step = before                       // could not save: put the old state back
                Toast.makeText(appContext, "Could not save. Please try again.", Toast.LENGTH_SHORT).show()
            } else {
                row.step = row.step.copy(completedAt = savedAt)
            }
            if (fragment.view != null) {
                row.render()
                onChanged()
            }
        }
    }
}
