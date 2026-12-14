package com.example.dermax

import android.graphics.Color
import android.os.Bundle
import android.view.View
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.navigation.NavOptions
import androidx.navigation.fragment.NavHostFragment
import com.example.dermax.databinding.ActivityMainBinding

class MainActivity : AppCompatActivity() {
    private lateinit var binding: ActivityMainBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        )
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        applySystemBarPadding()
        setupBottomBar()
    }

    // Keeps every screen clear of the status bar, navigation bar and keyboard.
    private fun applySystemBarPadding() {
        ViewCompat.setOnApplyWindowInsetsListener(binding.mainRoot) { view, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime()
            )
            view.updatePadding(left = bars.left, top = bars.top, right = bars.right, bottom = bars.bottom)
            WindowInsetsCompat.CONSUMED
        }
    }

    private fun setupBottomBar() {
        val navHost = supportFragmentManager
            .findFragmentById(R.id.nav_host_fragment) as NavHostFragment
        val navController = navHost.navController

        // Bottom bar button -> screen it opens
        val tabs = mapOf(
            binding.navHome to R.id.homeFragment,
            binding.navProductScan to R.id.productScanFragment,
            binding.navFaceScan to R.id.scanFragment,
            binding.navProgress to R.id.progressFragment,
            binding.navProfile to R.id.settingsFragment
        )
        tabs.forEach { (button, destination) ->
            button.setOnClickListener {
                if (navController.currentDestination?.id != destination) {
                    val options = NavOptions.Builder()
                        .setLaunchSingleTop(true)
                        .setPopUpTo(R.id.homeFragment, false)
                        .build()
                    navController.navigate(destination, null, options)
                }
            }
        }

        // These screens are shown without the bottom bar.
        val fullScreen = setOf(
            R.id.welcomeFragment,
            R.id.profileSetupFragment,
            R.id.budgetFragment,
            R.id.assistantFragment
        )
        navController.addOnDestinationChangedListener { _, destination, _ ->
            binding.bottomNav.visibility =
                if (destination.id in fullScreen) View.GONE else View.VISIBLE
            tabs.forEach { (button, id) -> button.isSelected = destination.id == id }
        }
    }
}
