package com.example.dermax.ui.routine

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.example.dermax.R
import com.example.dermax.ai.ProductRecommender
import com.example.dermax.ai.Recommendation
import com.example.dermax.data.AppDatabase
import com.example.dermax.data.Db
import com.example.dermax.data.Money
import com.example.dermax.data.entity.Routine
import com.example.dermax.data.repository.RoutineBuilder
import com.example.dermax.databinding.FragmentRoutineBinding
import com.example.dermax.databinding.ItemRoutineStepBinding
import com.example.dermax.ui.common.tip
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class RoutineFragment : Fragment() {
    private var _binding: FragmentRoutineBinding? = null
    private val binding get() = _binding!!

    private val recommender = ProductRecommender()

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
     * Before showing, the routine is brought up to date: if the profile, the chosen concern (after a
     * scan) or the products changed since it was built, it is rebuilt automatically.
     * regenerate = true rebuilds even if nothing changed (long-press on the title).
     * Rebuilding keeps the ticked-off history of the steps.
     */
    private fun loadRoutine(regenerate: Boolean) {
        val appContext = requireContext().applicationContext
        viewLifecycleOwner.lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                val db = AppDatabase.getInstance(appContext)
                val user = db.userDao().getCurrent() ?: return@withContext null
                if (regenerate) RoutineBuilder.rebuild(appContext) else RoutineBuilder.syncIfNeeded(appContext)

                val routineDao = db.routineDao()
                Pair(routineDao.getSteps(user.id, Db.MORNING), routineDao.getSteps(user.id, Db.NIGHT))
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

    /**
     * Fills the two "Recommended Additions" cards from the user's profile, latest scan
     * and owned products. Cards without a suggestion are hidden.
     */
    private fun loadRecommendations() {
        val appContext = requireContext().applicationContext
        viewLifecycleOwner.lifecycleScope.launch {
            val recs = withContext(Dispatchers.IO) {
                val db = AppDatabase.getInstance(appContext)
                val user = db.userDao().getCurrent() ?: return@withContext emptyList()
                recommender.recommend(
                    user = user,
                    latestScan = db.skinScanDao().getLatestReal(user.id),
                    owned = db.productDao().getForRoutine(user.id),
                    max = 2
                )
            }
            val b = _binding ?: return@launch
            b.tvRecHeading.visibility = if (recs.isEmpty()) View.GONE else View.VISIBLE
            showRecommendation(recs.getOrNull(0), b.btnWhy1, b.tvRec1Tag, b.tvRec1Price, b.tvRec1Title, b.tvRec1Lookfor, b.tvWhy1)
            showRecommendation(recs.getOrNull(1), b.btnWhy2, b.tvRec2Tag, b.tvRec2Price, b.tvRec2Title, b.tvRec2Lookfor, b.tvWhy2)
        }
    }

    private fun showRecommendation(
        rec: Recommendation?,
        whyButton: View,
        tag: TextView,
        price: TextView,
        title: TextView,
        lookFor: TextView,
        why: TextView
    ) {
        // The "why" button sits directly inside the card, so its parent is the whole card.
        val card = whyButton.parent as ViewGroup
        if (rec == null) {
            card.visibility = View.GONE
            return
        }
        card.visibility = View.VISIBLE
        tag.text = rec.category
        price.visibility = View.GONE   // we suggest a category, not a priced product
        title.text = rec.title
        lookFor.text = "Look for: ${rec.lookFor}"
        why.text = rec.reason + "\n\nSuggested from your profile and latest scan. " +
                "This is skincare guidance, not medical advice."
        why.visibility = View.GONE

        // First child of the card = top row, its first child = the picture.
        val picture = (card.getChildAt(0) as ViewGroup).getChildAt(0) as ImageView
        picture.setImageResource(
            when (rec.category) {
                "Cleanser" -> R.drawable.ill_product_cleanser
                "Moisturizer", "Sunscreen" -> R.drawable.ill_product_cream
                else -> R.drawable.ill_product_serum
            }
        )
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

        // Recommended additions (filled from the profile, latest scan and owned products)
        expandOnClick(binding.btnWhy1, binding.tvWhy1)
        expandOnClick(binding.btnWhy2, binding.tvWhy2)
        loadRecommendations()

        // Testing shortcut: long-press the title to rebuild the routine (ticked history is kept).
        binding.tvTitle.setOnLongClickListener {
            loadRoutine(regenerate = true)
            true
        }

        // Tooltips (long-press to see them)
        binding.btnBack.tip("Go back")
        binding.btnAction.tip("Open the weekly plan")
        binding.btnWeeklyPlan.tip("Open the weekly checklist and reminders")
        binding.tabMorning.tip("Steps to do in the morning")
        binding.tabNight.tip("Steps to do at night")
        binding.tvTitle.tip("Long-press the title to rebuild the routine")
        binding.tvTailoredLine.tip("The skin concerns from your profile that this routine targets")
        binding.tvBudgetLine.tip("Your monthly budget and product preference from your profile")

        showBudgetLine()
        loadRoutine(regenerate = false)
    }

    // "Budget: Rs 10,000/mo • Local & International" from the saved profile
    private fun showBudgetLine() {
        val appContext = requireContext().applicationContext
        viewLifecycleOwner.lifecycleScope.launch {
            val user = withContext(Dispatchers.IO) { AppDatabase.getInstance(appContext).userDao().getCurrent() }
            val b = _binding ?: return@launch
            if (user == null) return@launch
            val origin = when (user.productPreference) {
                Db.LOCAL -> "Local"
                Db.INTERNATIONAL -> "International"
                else -> "Local & International"
            }
            b.tvBudgetLine.text = "Budget: ${Money.perMonth(user.budgetAmount)} • $origin"
            val concerns = user.concerns.split(",").map { it.trim().lowercase() }.filter { it.isNotBlank() }
            b.tvTailoredLine.text = if (concerns.isEmpty()) "Tailored for your skin"
            else "Tailored for " + concerns.joinToString(", ")
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}