package com.example.dermax.ui.home

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.example.dermax.R
import com.example.dermax.ai.ProgressCalculator
import com.example.dermax.data.AppDatabase
import com.example.dermax.data.entity.SkinScan
import com.example.dermax.data.entity.User
import com.example.dermax.ui.common.tip
import com.example.dermax.data.repository.RoutineTracker
import com.example.dermax.databinding.FragmentHomeBinding
import com.example.dermax.ui.routine.TodayStepRows
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.temporal.ChronoUnit

class HomeFragment : Fragment() {
    private var _binding: FragmentHomeBinding? = null
    private val binding get() = _binding!!

    private var rows: TodayStepRows? = null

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
        binding.tvSetReminders.setOnClickListener { findNavController().navigate(R.id.weeklyPlanFragment) }

        // Tooltips (long-press to see them)
        binding.btnNotifications.tip("Skin alerts and reminders")
        binding.btnStartAnalysis.tip("Take a new face scan to analyse your skin")
        binding.tileRoutine.tip("Your AI morning and night routine")
        binding.tileShelf.tip("Products you own, scanned or recommended")
        binding.tileScan.tip("Scan a product label to read its ingredients")
        binding.tileChat.tip("Ask the AI skincare assistant")
        binding.btnWeeklyPlan.tip("Open the weekly checklist and reminders")
        binding.btnProgress.tip("See how your skin changed between scans")
        binding.tvOverviewSub.tip("Numbers come from your latest real face scan. They are estimates, not a diagnosis")
        binding.tvBox1Value.tip("Overall skin health of your latest scan (higher is better)")
        binding.tvBox2Value.tip("Visible dark-spot level of your latest scan (lower is better)")
        binding.tvBox3Value.tip("Visible redness level of your latest scan (lower is better)")
        binding.tvRoutineCount.tip("Routine steps you ticked today")
        binding.tvSetReminders.tip("Turn on daily routine reminders")
        binding.cardFollowup.tip("Chat with the AI assistant about how your routine is going")
        binding.cardRescan.tip("When your next face scan is due. Tap to rescan")

        loadToday()
    }

    // "Current skin overview" + the two small cards, from the real saved data (no demo numbers).
    private fun showOverview(user: User?, latest: SkinScan?) {
        val b = _binding ?: return
        val today = LocalDate.now()

        b.tvBox1Label.text = "Skin health"
        b.tvBox2Label.text = "Dark spots"
        b.tvBox3Label.text = "Redness"
        fun pct(v: Int) = if (v > 0) "$v%" else "—"
        if (latest == null) {
            b.tvOverviewSub.text = "No scans yet • take your first scan"
            b.tvBox1Value.text = "—"
            b.tvBox2Value.text = "—"
            b.tvBox3Value.text = "—"
        } else {
            b.tvOverviewSub.text = "AI-estimated • scanned ${ProgressCalculator.shortDate(latest.date)}"
            b.tvBox1Value.text = pct(ProgressCalculator.healthOf(latest))
            b.tvBox2Value.text = pct(latest.pigmentation)
            b.tvBox3Value.text = pct(latest.redness)
        }

        // AI follow-up card: which day of the routine the user is on
        val start = user?.routineStartDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        b.tvFollowupSub.text = when {
            user == null -> "Finish your profile"
            start == null -> "Your routine is getting ready"
            else -> "Day ${ChronoUnit.DAYS.between(start, today) + 1} of your routine"
        }

        // Next rescan card: last real scan + the user's rescan interval
        b.tvRescanSub.text = if (user == null || latest == null) {
            "Take your first scan"
        } else {
            val last = runCatching { LocalDate.parse(latest.date) }.getOrNull()
            if (last == null) "Take a new scan" else {
                val due = last.plusDays(user.rescanIntervalDays.coerceAtLeast(1).toLong())
                val left = ChronoUnit.DAYS.between(today, due)
                val dueText = ProgressCalculator.shortDate(due.toString())
                when {
                    left > 1L -> "$dueText • $left days left"
                    left == 1L -> "$dueText • 1 day left"
                    left == 0L -> "Due today"
                    else -> "Overdue by ${-left} days"
                }
            }
        }
    }

    /**
     * "Today's routine" = the real saved routine (the same one as the Routine screen), only the steps
     * that are due today, with the ticks saved in the database.
     */
    private fun loadToday() {
        val appContext = requireContext().applicationContext
        viewLifecycleOwner.lifecycleScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                val plan = RoutineTracker.planFor(appContext, LocalDate.now())
                val remindersOn = plan.user?.let {
                    AppDatabase.getInstance(appContext).reminderDao().getEnabled(it.id).isNotEmpty()
                } ?: false
                val latestScan = plan.user?.let {
                    AppDatabase.getInstance(appContext).skinScanDao().getLatestReal(it.id)
                }
                Triple(plan, remindersOn, latestScan)
            }
            val b = _binding ?: return@launch
            val (plan, remindersOn, latestScan) = loaded
            val user = plan.user
            showOverview(user, latestScan)

            // Greeting: the real name (the demo profile has no real name)
            val first = user?.name?.trim()?.substringBefore(' ').orEmpty()
            if (first.isNotBlank() && !first.equals("Demo", ignoreCase = true)) {
                b.tvHello.text = "Hello $first! \uD83D\uDC4B"
            }

            b.tvSetReminders.visibility = if (user != null && !remindersOn) View.VISIBLE else View.GONE

            if (user == null || plan.isEmpty) {
                b.tvTodayEmpty.visibility = View.VISIBLE
                b.tvTodayEmpty.text = if (user == null) "Finish your profile to get a routine."
                else "No steps today. Open Routine to see your plan."
                b.tvLabelMorning.visibility = View.GONE
                b.tvLabelNight.visibility = View.GONE
                b.listTodayMorning.removeAllViews()
                b.listTodayNight.removeAllViews()
                b.tvRoutineCount.text = ""
                return@launch
            }

            b.tvTodayEmpty.visibility = View.GONE
            val shown = TodayStepRows(this@HomeFragment, user.id, LocalDate.now(), canTick = true) { updateCount() }
            rows = shown
            shown.show(b.listTodayMorning, plan.morning, night = false)
            shown.show(b.listTodayNight, plan.night, night = true)
            b.tvLabelMorning.visibility = if (plan.morning.isEmpty()) View.GONE else View.VISIBLE
            b.tvLabelNight.visibility = if (plan.night.isEmpty()) View.GONE else View.VISIBLE
            updateCount()
        }
    }

    private fun updateCount() {
        val b = _binding ?: return
        val all = rows?.rows.orEmpty()
        b.tvRoutineCount.text = "${all.count { it.step.completed }}/${all.size} Done"
    }

    override fun onDestroyView() {
        super.onDestroyView()
        rows = null
        _binding = null
    }
}