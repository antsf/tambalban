package com.tambal_ban.auth.ui

import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.scrollTo
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.isNotClickable
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.rules.ActivityScenarioRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.tambal_ban.BuildConfig
import com.tambal_ban.R
import org.hamcrest.Matchers.allOf
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ProfileActivityTest {

    @get:Rule
    val activityRule = ActivityScenarioRule(ProfileActivity::class.java)

    @Test
    fun profileScreen_keyViewsVisible() {
        onView(withId(R.id.tvProfileName)).check(matches(isDisplayed()))
        onView(withId(R.id.tvProfileEmail)).check(matches(isDisplayed()))
        onView(withId(R.id.btnAccount)).check(matches(isDisplayed()))
    }

    @Test
    fun avatarView_visible() {
        onView(withId(R.id.avatarView)).check(matches(isDisplayed()))
    }

    @Test
    fun menuRows_visible() {
        onView(withId(R.id.btnPrivacy)).perform(scrollTo()).check(matches(isDisplayed()))
        onView(withId(R.id.btnRateUs)).perform(scrollTo()).check(matches(isDisplayed()))
        onView(withId(R.id.btnShareApp)).perform(scrollTo()).check(matches(isDisplayed()))
    }

    @Test
    fun themeToggle_visible() {
        onView(allOf(withId(R.id.rowSwitch), isDisplayed())).check(matches(isDisplayed()))
    }

    @Test
    fun appVersion_visibleAtTheEnd_notClickable() {
        onView(withId(R.id.tvAppVersion)).perform(scrollTo())
            .check(matches(isDisplayed()))
            .check(matches(withText("Tambal Ban Online versi ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")))
            .check(matches(isNotClickable()))
    }

    @Test
    fun identityCard_click_opensAccount() {
        onView(withId(R.id.btnAccount)).perform(click())
        onView(withId(R.id.btnEditAccount)).check(matches(isDisplayed()))
    }
}
