package com.example.dermax

import android.graphics.Color
import android.os.Bundle
import android.util.Log
import android.view.View
import android.widget.Toast
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.navigation.NavOptions
import androidx.navigation.fragment.NavHostFragment
import com.example.dermax.data.AppDatabase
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
        checkDatabase()
    }

    // Temporary test: remove this function once you see the message.
    private fun checkDatabase() {
        Thread {
            val db = AppDatabase.getInstance(applicationContext)
            db.openHelper.writableDatabase.query("SELECT COUNT(*) FROM Ingredients").use {
                if (it.moveToFirst()) {
                    val message = "Database connected: ${it.getInt(0)} ingredients"
                    Log.d("DermaX", message)
                    runOnUiThread { Toast.makeText(this, message, Toast.LENGTH_LONG).show() }
                }
            }
        }.start()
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

        // Connect bottom navigation buttons to their screens
        val tabs = mapOf<View, Int>(
            binding.navHome to R.id.homeFragment,
            binding.navSearch to R.id.productScanFragment,
            binding.navProgress to R.id.progressFragment,
            binding.navProfile to R.id.settingsFragment
        )

        // Handle normal navigation buttons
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

        // Center floating button opens skin scanner
        binding.navScanFab.setOnClickListener {

            if (navController.currentDestination?.id != R.id.scanFragment) {
                navController.navigate(R.id.scanFragment)
            }
        }

        // Screens without bottom navigation
        val fullScreen = setOf(
            R.id.profileSetupFragment,
            R.id.assistantFragment
        )

        navController.addOnDestinationChangedListener { _, destination, _ ->

            binding.bottomNavContainer.visibility =
                if (destination.id in fullScreen) View.GONE else View.VISIBLE

            tabs.forEach { (button, id) ->
                button.isSelected = destination.id == id
            }
        }
    }

}
