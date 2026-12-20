package com.example.dermax.ui.onboarding

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.navigation.NavOptions
import androidx.navigation.fragment.findNavController
import com.example.dermax.R
import com.example.dermax.auth.SessionManager
import com.example.dermax.data.AppDatabase
import com.example.dermax.data.Money
import com.example.dermax.databinding.FragmentBudgetBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class BudgetFragment : Fragment() {

    private var _binding: FragmentBudgetBinding? = null
    private val binding get() = _binding!!

    private var selectedPreference: String = "BOTH"

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentBudgetBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.btnBack.setOnClickListener {
            findNavController().navigateUp()
        }

        // Last setup screen: save the budget, then go to Home (the face scan starts from Home).
        binding.btnStartScan.setOnClickListener {
            saveBudgetAndContinue(R.id.homeFragment)
        }

        val tiers = mapOf(
            binding.tierEssential to Money.TIER_ESSENTIAL,
            binding.tierBalanced to Money.TIER_BALANCED,
            binding.tierClinical to Money.TIER_CLINICAL
        )

        fun showBudget(value: Float) {
            binding.tvBudget.text = Money.rs(value)
            tiers.forEach { (tier, amount) ->
                tier.isSelected = amount == value
            }
        }

        tiers.forEach { (tier, amount) ->
            tier.setOnClickListener {
                binding.sliderBudget.value = amount
                showBudget(amount)
            }
        }

        binding.sliderBudget.addOnChangeListener { _, value, _ ->
            showBudget(value)
        }

        val options = listOf(
            binding.optionLocal to "LOCAL",
            binding.optionInternational to "INTERNATIONAL",
            binding.optionBoth to "BOTH"
        )

        options.forEach { (optionView, preference) ->
            optionView.setOnClickListener {
                selectedPreference = preference
                options.forEach { (viewOption, _) ->
                    viewOption.isSelected = viewOption == optionView
                }
            }
        }

        loadSavedBudget(::showBudget, options)
    }

    private fun loadSavedBudget(
        showBudget: (Float) -> Unit,
        options: List<Pair<View, String>>
    ) {
        val appContext = requireContext().applicationContext

        viewLifecycleOwner.lifecycleScope.launch {
            val user = withContext(Dispatchers.IO) {
                AppDatabase.getInstance(appContext).userDao().getCurrent()
            }

            if (_binding == null || user == null) return@launch

            val savedAmount = user.budgetAmount.coerceIn(
                binding.sliderBudget.valueFrom,
                binding.sliderBudget.valueTo
            )

            binding.sliderBudget.value = savedAmount
            showBudget(savedAmount)

            selectedPreference = user.productPreference
                .uppercase()
                .let {
                    if (it in listOf("LOCAL", "INTERNATIONAL", "BOTH")) it else "BOTH"
                }

            options.forEach { (optionView, preference) ->
                optionView.isSelected = preference == selectedPreference
            }
        }
    }

    private fun saveBudgetAndContinue(destinationId: Int) {
        val amount = binding.sliderBudget.value
        val preference = selectedPreference
        val appContext = requireContext().applicationContext

        binding.btnStartScan.isEnabled = false

        viewLifecycleOwner.lifecycleScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val userDao = AppDatabase.getInstance(appContext).userDao()
                    val currentUser = userDao.getCurrent()

                    if (currentUser != null) {
                        userDao.update(
                            currentUser.copy(
                                budget = Money.perMonth(amount),
                                budgetAmount = amount,
                                productPreference = preference
                            )
                        )
                    }
                }

                // The two setup screens are finished for this account.
                SessionManager.markOnboardingDone(appContext)

                if (_binding != null) {
                    // Remove the setup screens from the back stack so Back cannot return to them.
                    findNavController().navigate(
                        destinationId,
                        null,
                        NavOptions.Builder().setPopUpTo(R.id.profileSetupFragment, true).build()
                    )
                }
            } catch (exception: Exception) {
                if (_binding != null) {
                    binding.btnStartScan.isEnabled = true
                }
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}