package com.example.dermax.ui.products

import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.widget.TextViewCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.example.dermax.R
import com.example.dermax.ai.CompatibilityChecker
import com.example.dermax.ai.CompatibilityReport
import com.example.dermax.ai.OverallStatus
import com.example.dermax.ai.ProductInput
import com.example.dermax.data.AppDatabase
import com.example.dermax.data.Db
import com.example.dermax.data.entity.Product
import com.example.dermax.data.model.SavedProduct
import com.example.dermax.data.repository.ProductRepository
import com.example.dermax.databinding.FragmentShelfCheckBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Step 7: "Ingredient & Product Compatibility Check".
 *
 * Checks every product on the user's shelf (OWNED and SCANNED) with the same rule book the
 * Product Scan screen uses, against the user's sensitivities AND against the other products.
 * Each product gets a verdict that is saved in Products.verdict / verdictReason:
 *
 *   KEEP     -> used in the routine
 *   CAUTION  -> used in the routine, the user is told what to watch
 *   REPLACE  -> left out of the routine (it contains something the user reacts to)
 */
class ShelfCheckFragment : Fragment() {

    private var _binding: FragmentShelfCheckBinding? = null
    private val binding get() = _binding!!

    private val checker = CompatibilityChecker()

    private class Row(val product: Product, val verdict: String, val reason: String)

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentShelfCheckBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.btnBack.setOnClickListener { findNavController().navigateUp() }
        binding.btnContinue.setOnClickListener { findNavController().navigate(R.id.recommendFragment) }
        runCheck()
    }

    // ------------------------------------------------------------------
    // Check (background) and save the verdicts
    // ------------------------------------------------------------------

    private fun runCheck() {
        val appContext = requireContext().applicationContext

        viewLifecycleOwner.lifecycleScope.launch {

            val rows: List<Row> = withContext(Dispatchers.IO) {
                val db = AppDatabase.getInstance(appContext)
                val user = db.userDao().getCurrent() ?: return@withContext emptyList()
                val saved = ProductRepository(db).getSavedProducts(user.id)
                val sensitivities = user.sensitivities.split(",").map { it.trim() }.filter { it.isNotEmpty() }

                val inputs = saved.map { ProductInput(it.product.name, labelsOf(it)) }

                saved.mapIndexed { index, s ->
                    val report = checker.analyze(inputs, focusIndex = index, sensitivities = sensitivities)
                    val (verdict, reason) = verdictFor(s.product, report, sensitivities)
                    val updated = s.product.copy(verdict = verdict, verdictReason = reason)
                    db.productDao().update(updated)
                    Row(updated, verdict, reason)
                }
            }

            if (_binding == null) return@launch
            show(rows)
        }
    }

    // Ingredient labels of a saved product (same rule as the My Products screen)
    private fun labelsOf(saved: SavedProduct): List<String> =
        if (saved.ingredients.isNotEmpty()) saved.ingredients.map { it.displayLabel }
        else LabelParser.splitIngredients(saved.product.ingredients)

    /** Turns the checker's report into KEEP / CAUTION / REPLACE and a short reason. */
    private fun verdictFor(
        product: Product,
        report: CompatibilityReport,
        sensitivities: List<String>
    ): Pair<String, String> {

        // Contains something the user said they react to -> leave it out
        val trigger = sensitivities.firstOrNull { product.ingredients.contains(it, ignoreCase = true) }
        if (trigger != null) {
            return Db.REPLACE to "Contains $trigger, which you listed as a sensitivity."
        }
        if (report.findings.any { it.ruleId.startsWith("SENSITIVITY_") }) {
            val f = report.findings.first { it.ruleId.startsWith("SENSITIVITY_") }
            return Db.REPLACE to f.explanation
        }

        return when (report.status) {
            OverallStatus.KNOWN_INTERACTION, OverallStatus.POSSIBLE_IRRITATION -> {
                val f = report.findings.first()
                Db.CAUTION to (f.title + ". " + f.recommendation)
            }
            OverallStatus.NEEDS_CONTEXT ->
                Db.KEEP to "Fine to use. " + (report.findings.firstOrNull()?.recommendation ?: "")
            OverallStatus.NO_KNOWN_CONFLICT ->
                Db.KEEP to "No known conflict found."
            OverallStatus.NOT_ENOUGH_DATA ->
                Db.KEEP to "Not enough ingredient data to check. Add the ingredients to be sure."
        }.let { (v, r) -> v to r.trim() }
    }

    // ------------------------------------------------------------------
    // Show
    // ------------------------------------------------------------------

    private fun show(rows: List<Row>) {
        binding.listProducts.removeAllViews()
        binding.tvEmpty.visibility = if (rows.isEmpty()) View.VISIBLE else View.GONE

        val keep = rows.count { it.verdict == Db.KEEP }
        val caution = rows.count { it.verdict == Db.CAUTION }
        val replace = rows.count { it.verdict == Db.REPLACE }
        binding.tvSummary.text =
            if (rows.isEmpty()) "" else "Keep: $keep   •   Use with care: $caution   •   Replace: $replace"

        rows.forEach { addRow(it) }
    }

    private fun addRow(row: Row) {
        val ctx = requireContext()
        val density = resources.displayMetrics.density
        fun dp(v: Int) = (v * density).toInt()

        val card = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_dx_card)
            setPadding(dp(14), dp(12), dp(14), dp(12))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(10) }
        }

        val top = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val name = TextView(ctx).apply {
            text = row.product.name
            TextViewCompat.setTextAppearance(this, R.style.Text_DermaX_Subtitle)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val (label, colorRes) = when (row.verdict) {
            Db.REPLACE -> "Replace" to R.color.dx_coral_dark
            Db.CAUTION -> "Use with care" to R.color.dx_coral_dark
            else -> "Keep" to R.color.dx_teal_dark
        }
        val pill = TextView(ctx).apply {
            text = label
            TextViewCompat.setTextAppearance(this, R.style.Text_DermaX_Label)
            setTextColor(ContextCompat.getColor(ctx, colorRes))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { marginStart = dp(10) }
        }
        top.addView(name)
        top.addView(pill)

        val meta = TextView(ctx).apply {
            text = row.product.category
            TextViewCompat.setTextAppearance(this, R.style.Text_DermaX_Label)
        }
        val reason = TextView(ctx).apply {
            text = row.reason
            TextViewCompat.setTextAppearance(this, R.style.Text_DermaX_Body)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(6) }
        }

        card.addView(top)
        card.addView(meta)
        card.addView(reason)
        binding.listProducts.addView(card)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
