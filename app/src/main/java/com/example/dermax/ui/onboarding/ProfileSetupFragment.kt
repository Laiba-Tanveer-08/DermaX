package com.example.dermax.ui.onboarding

import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.util.Patterns
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.example.dermax.R
import com.example.dermax.data.AppDatabase
import com.example.dermax.data.entity.User
import com.example.dermax.databinding.FragmentProfileSetupBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ProfileSetupFragment : Fragment() {

    private var _binding: FragmentProfileSetupBinding? = null
    private val binding get() = _binding!!

    private val isEditMode: Boolean
        get() = arguments?.getBoolean("editMode", false) == true

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentProfileSetupBinding.inflate(
            inflater, container, false
        )
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.btnBack.setOnClickListener {
            findNavController().navigateUp()
        }

        if (isEditMode) {
            binding.btnNext.text = "Save Changes"
        }

        // During first-time setup there is no screen behind this one, so the back button
        // would do nothing. Hide it (it stays visible when opened from Settings).
        if (findNavController().previousBackStackEntry == null) {
            binding.btnBack.visibility = View.INVISIBLE
        }

        updateWelcome(binding.etName.text.toString())

        binding.etName.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                updateWelcome(s?.toString().orEmpty())
            }
        })

        loadSavedProfile()

        binding.btnNext.setOnClickListener {
            saveProfile()
        }
    }

    private fun updateWelcome(name: String) {
        val clean = name.trim()
        binding.tvWelcome.text = if (clean.isEmpty()) "Welcome!" else "Welcome, $clean!"
    }

    private fun loadSavedProfile() {
        val appContext = requireContext().applicationContext

        viewLifecycleOwner.lifecycleScope.launch {
            val user = withContext(Dispatchers.IO) {
                AppDatabase.getInstance(appContext)
                    .userDao()
                    .getCurrent()
            }

            if (_binding == null || user == null) return@launch

            binding.etName.setText(user.name)
            binding.etEmail.setText(user.email)

            if (user.age > 0) {
                binding.etAge.setText(user.age.toString())
            }

            binding.etLocation.setText(user.location)
        }
    }

    private fun saveProfile() {
        val name = binding.etName.text.toString().trim()
        val email = binding.etEmail.text.toString().trim()
        val ageText = binding.etAge.text.toString().trim()
        val location = binding.etLocation.text.toString().trim()
        val age = ageText.toIntOrNull()

        val valid = name.isNotBlank() &&
                email.isNotBlank() &&
                Patterns.EMAIL_ADDRESS.matcher(email).matches() &&
                age != null &&
                age in 1..120 &&
                location.isNotBlank()

        if (!valid) {
            binding.tvError.visibility = View.VISIBLE
            return
        }

        binding.tvError.visibility = View.GONE
        binding.btnNext.isEnabled = false

        val appContext = requireContext().applicationContext

        viewLifecycleOwner.lifecycleScope.launch {
            try {
                withContext(Dispatchers.IO) {

                    val userDao = AppDatabase.getInstance(appContext)
                        .userDao()

                    val currentUser = userDao.getCurrent()

                    if (currentUser == null) {
                        userDao.insert(
                            User(
                                name = name,
                                email = email,
                                age = age!!,
                                location = location
                            )
                        )
                    } else {
                        userDao.update(
                            currentUser.copy(
                                name = name,
                                email = email,
                                age = age!!,
                                location = location
                            )
                        )
                    }
                }

                if (_binding != null) {
                    if (isEditMode) {
                        findNavController().navigateUp()
                    } else {
                        findNavController().navigate(R.id.budgetFragment)
                    }
                }

            } catch (exception: Exception) {
                if (_binding != null) {
                    binding.tvError.visibility = View.VISIBLE
                    binding.btnNext.isEnabled = true
                }
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}