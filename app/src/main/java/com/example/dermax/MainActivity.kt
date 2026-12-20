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
import com.example.dermax.auth.SessionManager
import com.example.dermax.databinding.ActivityMainBinding

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding

    override fun onCreate(savedInstanceState: Bundle?) {

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(
                Color.TRANSPARENT,
                Color.TRANSPARENT
            ),
            navigationBarStyle = SystemBarStyle.light(
                Color.TRANSPARENT,
                Color.TRANSPARENT
            )
        )

        super.onCreate(savedInstanceState)

        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        applySystemBarPadding()
        setupBottomBar(savedInstanceState)
    }

    private fun applySystemBarPadding() {

        ViewCompat.setOnApplyWindowInsetsListener(binding.mainRoot) { view, insets ->

            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or
                        WindowInsetsCompat.Type.ime()
            )

            view.updatePadding(
                left = bars.left,
                top = bars.top,
                right = bars.right,
                bottom = bars.bottom
            )

            WindowInsetsCompat.CONSUMED
        }
    }

    private fun setupBottomBar(savedInstanceState: Bundle?) {

        val navHost = supportFragmentManager
            .findFragmentById(R.id.nav_host_fragment) as NavHostFragment

        val navController = navHost.navController

        // Open on the right screen: Welcome (not signed in), setup (signed in, setup not finished)
        // or Home (signed in, setup finished). Only on a fresh start, not after a screen rotation.
        if (savedInstanceState == null) {
            val graph = navController.navInflater.inflate(R.navigation.nav_graph)
            graph.setStartDestination(SessionManager.startDestination(this))
            navController.graph = graph
        }

        // Bottom navigation buttons and their destinations
        val tabs = mapOf<View, Int>(
            binding.navHome to R.id.homeFragment,
            binding.navProductScan to R.id.productScanFragment,
            binding.navProgress to R.id.progressFragment,
            binding.navProfile to R.id.settingsFragment
        )

        // Handle bottom navigation clicks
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

        // Center button opens face scanner
        binding.navFaceScan.setOnClickListener {

            if (navController.currentDestination?.id != R.id.scanFragment) {
                navController.navigate(R.id.scanFragment)
            }
        }

        // Hide bottom navigation during onboarding, camera and assistant screens
        val fullScreenDestinations = setOf(
            R.id.welcomeFragment,
            R.id.profileSetupFragment,
            R.id.budgetFragment,
            R.id.cameraFragment,
            R.id.assistantFragment
        )

        navController.addOnDestinationChangedListener { _, destination, _ ->

            binding.bottomNav.visibility =
                if (destination.id in fullScreenDestinations) {
                    View.GONE
                } else {
                    View.VISIBLE
                }

            tabs.forEach { (button, destinationId) ->
                button.isSelected = destination.id == destinationId
            }
        }
    }
}