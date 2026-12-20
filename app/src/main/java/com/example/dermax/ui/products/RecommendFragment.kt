package com.example.dermax.ui.products

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.widget.TextViewCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.navigation.NavOptions
import androidx.navigation.fragment.findNavController
import com.example.dermax.R
import com.example.dermax.ai.CatalogProduct
import com.example.dermax.ai.CompatibilityChecker
import com.example.dermax.ai.Pick
import com.example.dermax.ai.PickSection
import com.example.dermax.ai.ProductInput
import com.example.dermax.ai.ProductPicker
import com.example.dermax.ai.Severity
import com.example.dermax.auth.SessionManager
import com.example.dermax.data.AppDatabase
import com.example.dermax.data.Db
import com.example.dermax.data.Money
import com.example.dermax.data.entity.Product
import com.example.dermax.data.repository.ProductRepository
import com.example.dermax.data.repository.RoutineBuilder
import com.example.dermax.databinding.FragmentRecommendBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Step 9: product recommendations. The user CHOOSES the products, then the routine is built.
 *
 * Suggestions depend on: the concern chosen after the scan, the budget, Pakistani /
 * international / both, the user's sensitivities and the products already on the shelf
 * (see ai/ProductPicker.kt and ai/ProductCatalog.kt).
 *
 * "Build my routine" saves the chosen products (status PLANNED), rebuilds the routine from
 * the shelf + the chosen products, and opens the Routine screen.
 */
class RecommendFragment : Fragment() {

    private var _binding: FragmentRecommendBinding? = null
    private val binding get() = _binding!!

    private val picker = ProductPicker()
    private val checker = CompatibilityChecker()

    // What the user ticked (kept while the Pakistani / International / Both choice changes)
    private val chosen = linkedMapOf<String, CatalogProduct>()

    private var preference = Db.BOTH
    private var firstLoad = true
    private var loadJob: Job? = null
    private var building = false

    private class Loaded(
        val preference: String,
        val target: String,
        val sections: List<PickSection>,
        val notes: Map<String, String>
    )

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentRecommendBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.btnBack.setOnClickListener { findNavController().navigateUp() }

        binding.chipLocal.setOnClickListener { changePreference(Db.LOCAL) }
        binding.chipInternational.setOnClickListener { changePreference(Db.INTERNATIONAL) }
        binding.chipBoth.setOnClickListener { changePreference(Db.BOTH) }

        binding.btnBuild.setOnClickListener { buildRoutine() }

        updateButton()
        load()
    }

    private fun changePreference(value: String) {
        if (preference == value) return
        preference = value
        load()
    }

    // ------------------------------------------------------------------
    // Load suggestions (background)
    // ------------------------------------------------------------------

    private fun load() {
        val appContext = requireContext().applicationContext
        val wasFirst = firstLoad
        val wanted = preference

        loadJob?.cancel()
        loadJob = viewLifecycleOwner.lifecycleScope.launch {

            val data: Loaded = withContext(Dispatchers.IO) {
                val db = AppDatabase.getInstance(appContext)
                val user = db.userDao().getCurrent() ?: return@withContext null
                val shelf = ProductRepository(db).getSavedProducts(user.id)
                    .filter { it.product.verdict != Db.REPLACE }

                // First time on this screen: start from the choice made in the budget step
                val pref = if (wasFirst && user.productPreference in listOf(Db.LOCAL, Db.INTERNATIONAL, Db.BOTH)) {
                    user.productPreference
                } else {
                    wanted
                }
                val target = SessionManager.targetConcern(appContext)
                val sections = picker.pick(user, target, shelf.map { it.product }, pref)

                // Compare each suggestion with the products the user keeps
                val sensitivities = user.sensitivities.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                val shelfInputs = shelf.map { s ->
                    ProductInput(
                        s.product.name,
                        if (s.ingredients.isNotEmpty()) s.ingredients.map { it.displayLabel }
                        else LabelParser.splitIngredients(s.product.ingredients)
                    )
                }
                val notes = HashMap<String, String>()
                sections.flatMap { it.picks }.forEach { pick ->
                    notes[pick.product.id] = fitNote(pick.product, shelfInputs, sensitivities)
                }
                Loaded(pref, target, sections, notes)
            } ?: return@launch

            if (_binding == null) return@launch
            firstLoad = false
            preference = data.preference
            binding.chipGroupOrigin.check(
                when (preference) {
                    Db.LOCAL -> R.id.chip_local
                    Db.INTERNATIONAL -> R.id.chip_international
                    else -> R.id.chip_both
                }
            )
            show(data)
        }
    }

    private fun fitNote(p: CatalogProduct, shelf: List<ProductInput>, sensitivities: List<String>): String {
        if (p.keyIngredients.isEmpty()) {
            return "Ingredients are not listed here. Read the label before you buy."
        }
        val report = checker.analyze(
            listOf(ProductInput(p.name, p.keyIngredients)) + shelf,
            focusIndex = 0,
            sensitivities = sensitivities
        )
        val worry = report.findings.firstOrNull {
            it.severity == Severity.KNOWN_INTERACTION || it.severity == Severity.POSSIBLE_IRRITATION
        }
        return if (worry != null) "Tip: " + worry.recommendation
        else "No known conflict with your products."
    }

    // ------------------------------------------------------------------
    // Show
    // ------------------------------------------------------------------

    private fun show(data: Loaded) {
        binding.tvIntro.text =
            if (data.target.isBlank()) "Tick the products you want in your routine."
            else "Your first focus is ${data.target}. Tick the products you want in your routine."

        binding.listSections.removeAllViews()
        data.sections.forEach { section ->
            binding.listSections.addView(sectionTitle(section.title))
            if (section.picks.isEmpty()) {
                binding.listSections.addView(plainText(section.emptyMessage))
            } else {
                section.picks.forEach { pick ->
                    binding.listSections.addView(pickCard(pick, data.notes[pick.product.id].orEmpty()))
                }
            }
        }
        if (data.sections.isEmpty()) {
            binding.listSections.addView(
                plainText("Your shelf already covers the basics. You can build your routine now.")
            )
        }
        updateButton()
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun sectionTitle(text: String) = TextView(requireContext()).apply {
        this.text = text
        TextViewCompat.setTextAppearance(this, R.style.Text_DermaX_Subtitle)
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(16); bottomMargin = dp(8) }
    }

    private fun plainText(text: String) = TextView(requireContext()).apply {
        this.text = text
        TextViewCompat.setTextAppearance(this, R.style.Text_DermaX_Caption)
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(6) }
    }

    private fun pickCard(pick: Pick, fitNote: String): View {
        val ctx = requireContext()
        val p = pick.product

        val card = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundResource(R.drawable.bg_dx_card)
            setPadding(dp(12), dp(12), dp(12), dp(12))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(10) }
        }

        val box = CheckBox(ctx).apply {
            isChecked = chosen.containsKey(p.id)
            contentDescription = "Choose ${p.name}"
            setOnCheckedChangeListener { _, checked ->
                if (checked) chosen[p.id] = p else chosen.remove(p.id)
                updateButton()
            }
        }

        val column = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }

        fun line(text: String, style: Int, top: Int = 3, colorRes: Int? = null) {
            column.addView(TextView(ctx).apply {
                this.text = text
                TextViewCompat.setTextAppearance(this, style)
                if (colorRes != null) setTextColor(ContextCompat.getColor(ctx, colorRes))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(top) }
            })
        }

        val origin = if (p.origin == Db.LOCAL) "Pakistani" else "International"
        val price = Money.tierWord(p.priceTier)
        line("${p.brand} ${p.name}", R.style.Text_DermaX_Subtitle, top = 0)
        line("${p.category}  •  $origin  •  $price", R.style.Text_DermaX_Label)
        line(pick.reason, R.style.Text_DermaX_Body, top = 6)
        if (p.keyIngredients.isNotEmpty()) {
            line("Key ingredients: ${p.keyIngredients.joinToString(", ")}", R.style.Text_DermaX_Caption)
        }
        if (fitNote.isNotBlank()) line(fitNote, R.style.Text_DermaX_Caption)
        if (pick.overBudget) {
            line("A little above your budget.", R.style.Text_DermaX_Caption, colorRes = R.color.dx_coral_dark)
        }

        card.addView(box)
        card.addView(column)
        card.setOnClickListener { box.isChecked = !box.isChecked }
        return card
    }

    private fun updateButton() {
        if (_binding == null) return
        binding.btnBuild.text =
            if (chosen.isEmpty()) "Build my routine" else "Build my routine (${chosen.size} chosen)"
    }

    // ------------------------------------------------------------------
    // Save the choices and build the routine
    // ------------------------------------------------------------------

    private fun buildRoutine() {
        if (building) return
        building = true
        binding.btnBuild.isEnabled = false

        val appContext = requireContext().applicationContext
        val picked = chosen.values.toList()

        viewLifecycleOwner.lifecycleScope.launch {

            val ok = try {
                // NonCancellable: leaving the screen must not stop the save half way
                withContext(Dispatchers.IO + NonCancellable) {
                    val db = AppDatabase.getInstance(appContext)
                    val user = db.userDao().getCurrent() ?: return@withContext false
                    val repo = ProductRepository(db)

                    // Choices from an earlier visit are replaced by the new ones
                    db.productDao().getByStatus(user.id, Db.PLANNED).forEach { repo.deleteProduct(it.id) }

                    picked.forEach { c ->
                        repo.saveProduct(
                            Product(
                                userId = user.id,
                                name = "${c.brand} ${c.name}",
                                brand = c.brand,
                                category = c.category,
                                ingredients = "",   // filled in by the repository
                                source = Db.SRC_CATALOG,
                                status = Db.PLANNED,
                                origin = c.origin,
                                whyRecommended = c.note
                            ),
                            c.keyIngredients
                        )
                    }
                    RoutineBuilder.rebuild(appContext)
                }
            } catch (e: Exception) {
                false
            }

            building = false
            if (_binding == null) return@launch
            binding.btnBuild.isEnabled = true

            if (!ok) {
                Toast.makeText(requireContext(), "Could not build the routine. Please try again.", Toast.LENGTH_SHORT).show()
                return@launch
            }

            // The back button from the routine goes Home, not back through the setup steps
            findNavController().navigate(
                R.id.routineFragment,
                null,
                NavOptions.Builder().setPopUpTo(R.id.homeFragment, false).build()
            )
        }
    }

    override fun onDestroyView() {
        loadJob?.cancel()
        super.onDestroyView()
        _binding = null
    }
}
