package com.tambal_ban.map.ui

import android.Manifest
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.ext.junit.rules.ActivityScenarioRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.tambal_ban.R
import org.hamcrest.Matchers.allOf
import org.hamcrest.Matchers.anyOf
import org.junit.Rule
import org.junit.rules.ExternalResource
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MainActivityTest {

    // Without it the system's location question covers the screen on a fresh install
    @get:Rule(order = 0)
    val locationGranted = object : ExternalResource() {
        override fun before() {
            val instrumentation = InstrumentationRegistry.getInstrumentation()
            instrumentation.uiAutomation.grantRuntimePermission(
                instrumentation.targetContext.packageName, Manifest.permission.ACCESS_FINE_LOCATION
            )
            instrumentation.uiAutomation.grantRuntimePermission(
                instrumentation.targetContext.packageName, Manifest.permission.ACCESS_COARSE_LOCATION
            )
        }
    }

    @get:Rule(order = 1)
    val activityRule = ActivityScenarioRule(MainActivity::class.java)

    @Test
    fun mainScreen_keyViewsVisible() {
        onView(withId(R.id.mapView)).check(matches(isDisplayed()))
        onView(withId(R.id.bottomSheet)).check(matches(isDisplayed()))
    }

    @Test
    fun filters_visible() {
        onView(withId(R.id.chipPhone)).check(matches(isDisplayed()))
    }

    @Test
    fun mapView_visible() {
        onView(withId(R.id.mapView)).check(matches(isDisplayed()))
    }

    @Test
    fun myLocationFab_visible() {
        onView(withId(R.id.fabMyLocation)).check(matches(isDisplayed()))
    }

    @Test
    fun bottomSheet_visible() {
        onView(withId(R.id.bottomSheet)).check(matches(isDisplayed()))
    }

    @Test
    fun sheetTitle_visible() {
        onView(withId(R.id.tvSheetTitle)).check(matches(isDisplayed()))
    }

    @Test
    fun sheetContent_visible() {
        // The list, its skeleton or the empty notice, whichever the data allows
        onView(allOf(anyOf(withId(R.id.rvWorkshopsNearby), withId(R.id.shimmerView), withId(R.id.tvEmptyMessage)), isDisplayed()))
            .check(matches(isDisplayed()))
    }

    @Test
    fun bottomNav_opensListAndReturnsToMap() {
        onView(withId(R.id.nav_list)).perform(click())
        onView(withId(R.id.appBarLayout)).check(matches(isDisplayed()))
        onView(withId(R.id.nav_map)).perform(click())
        onView(withId(R.id.mapView)).check(matches(isDisplayed()))
    }
}
