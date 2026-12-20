package com.example.dermax.ui.onboarding

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.navigation.NavOptions
import androidx.navigation.fragment.findNavController
import com.example.dermax.R
import com.example.dermax.auth.GoogleSignInHelper
import com.example.dermax.auth.SessionManager
import com.example.dermax.data.AppDatabase
import com.example.dermax.data.entity.User
import com.example.dermax.databinding.FragmentWelcomeBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class WelcomeFragment : Fragment() {
    private var _binding: FragmentWelcomeBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentWelcomeBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        // The ONLY way into the app: sign in with a Google account.
        binding.btnGoogle.setOnClickListener { signInWithGoogle() }
    }

    private fun signInWithGoogle() {
        binding.btnGoogle.isEnabled = false
        val activity = requireActivity()
        val appContext = activity.applicationContext

        viewLifecycleOwner.lifecycleScope.launch {
            when (val result = GoogleSignInHelper().signIn(activity)) {
                is GoogleSignInHelper.SignInResult.Success -> {
                    withContext(Dispatchers.IO) { saveAccount(appContext, result.account) }
                    SessionManager.setSignedIn(appContext, result.account.email)
                    if (_binding == null) return@launch
                    openNextScreen()
                }

                is GoogleSignInHelper.SignInResult.Cancelled -> {
                    if (_binding != null) binding.btnGoogle.isEnabled = true
                }

                is GoogleSignInHelper.SignInResult.Failure -> {
                    if (_binding == null) return@launch
                    binding.btnGoogle.isEnabled = true
                    Toast.makeText(appContext, result.message, Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    // Puts the Google name and email into the Users table (the profile screen shows them).
    private suspend fun saveAccount(appContext: android.content.Context, account: GoogleSignInHelper.GoogleAccount) {
        val userDao = AppDatabase.getInstance(appContext).userDao()
        val current = userDao.getCurrent()

        when {
            current == null ->
                userDao.insert(User(name = account.name, email = account.email))

            // Same account signing in again: keep everything the person already entered.
            current.email.equals(account.email, ignoreCase = true) -> Unit

            // First sign-in (the demo user) or a different account: use the Google details.
            else -> userDao.update(
                current.copy(name = account.name, email = account.email, age = 0, location = "")
            )
        }
    }

    // New account -> setup screens. Account that already finished the setup -> Home.
    private fun openNextScreen() {
        val destination =
            if (SessionManager.isOnboardingDone(requireContext())) R.id.homeFragment
            else R.id.profileSetupFragment

        findNavController().navigate(
            destination,
            null,
            NavOptions.Builder().setPopUpTo(R.id.welcomeFragment, true).build()
        )
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}