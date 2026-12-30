package com.tambal_ban.core.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.tambal_ban.R
import com.tambal_ban.TambalBanApp
import com.tambal_ban.auth.ui.LoginActivity
import com.tambal_ban.auth.ui.ProfileActivity
import com.tambal_ban.core.utils.AnalyticsHelper
import com.tambal_ban.map.ui.MainActivity
import com.tambal_ban.workshop.ui.WorkshopListActivity

/**
 * Base activity to handle Edge-to-Edge and Safe Area (Window Insets).
 */
abstract class BaseActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        AnalyticsHelper.logScreenView(this, getScreenName())
    }

    protected open fun getScreenName(): String = javaClass.simpleName

    /**
     * Apply window insets to the root view to respect Safe Area.
     * Call this in onCreate after setContentView.
     * Pass bottom = false when the bottom navigation is there: it pads itself.
     */
    protected fun applySafeArea(rootView: android.view.View, bottom: Boolean = true) {
        ViewCompat.setOnApplyWindowInsetsListener(rootView) { v, insets ->
            // With the keyboard open its height counts too, so fields and buttons stay above it.
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime())
            v.updatePadding(
                left = systemBars.left,
                top = systemBars.top,
                right = systemBars.right,
                bottom = if (bottom) systemBars.bottom else 0
            )
            insets
        }
    }

    /** Peta stays at the bottom of the stack; Daftar and Profil replace each other above it. */
    protected fun setupBottomNav(currentTab: Int) {
        val nav = findViewById<BottomNavigationView>(R.id.bottomNav)
        nav.selectedItemId = currentTab
        nav.setOnItemSelectedListener { item ->
            if (item.itemId == currentTab) return@setOnItemSelectedListener true
            val target = when (item.itemId) {
                R.id.nav_map -> MainActivity::class.java
                R.id.nav_list -> WorkshopListActivity::class.java
                else -> if ((application as TambalBanApp).authRepository.isLoggedIn()) ProfileActivity::class.java else LoginActivity::class.java
            }
            startActivity(Intent(this, target).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
            if (currentTab != R.id.nav_map && target != LoginActivity::class.java) finish()
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
            false // this screen keeps its own tab marked
        }
    }
}
