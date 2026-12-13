package com.example.dermax

import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.updateLayoutParams
import androidx.core.view.updatePadding
import androidx.navigation.NavController
import androidx.navigation.NavOptions
import androidx.navigation.fragment.NavHostFragment
import com.example.dermax.databinding.ActivityMainBinding

class MainActivity : AppCompatActivity() {
    private lateinit var binding: ActivityMainBinding
    private lateinit var navController: NavController

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = true
            isAppearanceLightNavigationBars = true
        }

        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val navHost = supportFragmentManager
            .findFragmentById(R.id.nav_host_fragment) as NavHostFragment
        navController = navHost.navController

        applyWindowInsets()
        setupBottomBar()
        observeDestinations()
    }

    private fun applyWindowInsets() {
        val baseFabMarginBottom = (16 * resources.displayMetrics.density).toInt()
        ViewCompat.setOnApplyWindowInsetsListener(binding.mainRoot) { _, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            // Keep top inset inside fragments' top bar area or host container while mesh extends edge-to-edge
            binding.navHostFragment.updatePadding(top = 0, bottom = 0)
            // Extend the frosted bottom nav bar cleanly behind the system gesture bar (no empty gap below!)
            binding.bottomNavBar.updatePadding(bottom = systemBars.bottom)
            binding.navScanFab.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                bottomMargin = baseFabMarginBottom + systemBars.bottom
            }
            insets
        }
    }

    private fun setupBottomBar() {
        binding.navHome.setOnClickListener { navigateTab(R.id.homeFragment) }
        binding.navSearch.setOnClickListener { navigateTab(R.id.ingredientsFragment) }
        binding.navScanFab.setOnClickListener { navigateTab(R.id.scanFragment) }
        binding.navProgress.setOnClickListener { navigateTab(R.id.progressFragment) }
        binding.navProfile.setOnClickListener { navigateTab(R.id.profileSetupFragment) }
    }

    private fun navigateTab(destinationId: Int) {
        try {
            if (navController.currentDestination?.id == destinationId) return
            val startDest = navController.graph.startDestinationId
            val options = NavOptions.Builder()
                .setLaunchSingleTop(true)
                .setRestoreState(true)
                .setPopUpTo(startDest, inclusive = false, saveState = true)
                .build()
            navController.navigate(destinationId, null, options)
        } catch (e: Exception) {
            Log.e("DermaXNav", "Failed navigating to destination $destinationId", e)
        }
    }

    private fun observeDestinations() {
        val activeColor = ContextCompat.getColor(this, R.color.coral_accent)
        val inactiveColor = ContextCompat.getColor(this, R.color.nav_icon_inactive)

        navController.addOnDestinationChangedListener { _, destination, _ ->
            binding.bottomNavContainer.visibility =
                if (destination.id == R.id.scanFragment) View.GONE else View.VISIBLE

            val isHome = destination.id == R.id.homeFragment
            binding.navHome.setImageResource(
                if (isHome) R.drawable.ic_nav_home_filled else R.drawable.ic_nav_home_outline
            )
            binding.navHome.imageTintList =
                ColorStateList.valueOf(if (isHome) activeColor else inactiveColor)

            binding.navSearch.imageTintList = ColorStateList.valueOf(
                if (destination.id == R.id.ingredientsFragment) activeColor else inactiveColor
            )
            binding.navProgress.imageTintList = ColorStateList.valueOf(
                if (destination.id == R.id.progressFragment) activeColor else inactiveColor
            )
            binding.navProfile.imageTintList = ColorStateList.valueOf(
                if (destination.id == R.id.profileSetupFragment) activeColor else inactiveColor
            )
        }
    }
}
